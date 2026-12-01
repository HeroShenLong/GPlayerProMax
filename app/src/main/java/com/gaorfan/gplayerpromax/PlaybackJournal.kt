package com.gaorfan.gplayerpromax

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

internal data class JournalMedia(val uri: String, val pcId: String? = null) {
    private val parsed = Uri.parse(uri)
    val isComputer: Boolean get() = parsed.scheme == "http" || parsed.scheme == "https"
    private val sharedPath: String? =
        if (isComputer && parsed.path?.endsWith("/media") == true) parsed.getQueryParameter("path") else null
    val key: String = journalMediaIdentity(uri, pcId, sharedPath)

    /** Only move a saved address to another IP when both records name the same paired computer. */
    fun uriFor(paired: PcConnection?): String? = when {
        !isComputer || pcId.isNullOrBlank() -> uri
        paired?.id == pcId -> PcMediaServerClient.rebaseUrl(uri, paired.url)
        else -> null
    }

    companion object {
        fun from(uri: Uri, settings: AppSettings): JournalMedia {
            val text = uri.toString()
            val baseUrl = PcMediaServerClient.serverBaseUrlFor(text)
            val id = settings.pairedComputer?.takeIf { it.url == baseUrl }?.id
            return JournalMedia(text, id)
        }
    }
}

internal data class JournalEntry(
    val media: JournalMedia, val title: String, val collection: String,
    val progress: JournalProgress, val lastWatched: Long
)

internal class PlaybackJournal(context: Context) {
    private val prefs = context.getSharedPreferences("gplayer_playback_journal", Context.MODE_PRIVATE)

    fun entries(): List<JournalEntry> = synchronized(lock) { readEntries() }

    fun checkpoint(media: JournalMedia, title: String, collection: String, progress: JournalProgress) = synchronized(lock) {
        val previous = readEntries()
        val earlier = previous.firstOrNull { it.media.key == media.key }
        if (earlier?.media == media && earlier.progress == progress) return@synchronized
        val updated = JournalEntry(media, title.take(500), collection.take(240), progress, System.currentTimeMillis())
        writeEntries((listOf(updated) + previous.filterNot { it.media.key == media.key }).take(MAX_HISTORY))
    }

    fun remove(key: String) = synchronized(lock) { writeEntries(readEntries().filterNot { it.media.key == key }) }
    fun clearHistory() = synchronized(lock) { prefs.edit().remove(HISTORY).apply() }

    fun bookmarks(media: JournalMedia): List<Long> = synchronized(lock) { readMarks()[media.key].orEmpty() }

    fun addBookmark(media: JournalMedia, position: Long): Boolean = synchronized(lock) {
        val marks = readMarks()
        val previous = marks.remove(media.key).orEmpty()
        if (previous.any { sameBookmarkTime(it, position) }) return@synchronized false
        // Each video retains the latest created bookmarks; the UI presents them sorted by time.
        marks[media.key] = (previous + position.coerceAtLeast(0)).takeLast(MAX_MARKS_PER_VIDEO)
        writeMarks(marks)
        true
    }

    fun removeBookmark(media: JournalMedia, position: Long) = synchronized(lock) {
        val marks = readMarks()
        val remaining = marks.remove(media.key).orEmpty().filterNot { it == position }
        if (remaining.isNotEmpty()) marks[media.key] = remaining
        writeMarks(marks)
    }

    private fun readEntries(): List<JournalEntry> {
        val array = arrayFor(HISTORY)
        return (0 until minOf(array.length(), MAX_HISTORY)).mapNotNull { index ->
            runCatching {
                val obj = array.getJSONObject(index)
                val uri = obj.getString("uri")
                if (uri.isBlank()) return@runCatching null
                val media = JournalMedia(uri, obj.optString("pc").takeIf(String::isNotBlank))
                val progress = journalProgress(obj.getLong("position"), obj.getLong("duration"), obj.optBoolean("finished"))
                    ?: return@runCatching null
                JournalEntry(media, obj.getString("title"), obj.optString("collection"), progress, obj.optLong("updated"))
            }.getOrNull()
        }.distinctBy { it.media.key }
    }

    private fun writeEntries(entries: List<JournalEntry>) {
        val result = JSONArray()
        entries.forEach { entry ->
            result.put(JSONObject()
                .put("uri", entry.media.uri).put("pc", entry.media.pcId.orEmpty())
                .put("title", entry.title).put("collection", entry.collection)
                .put("position", entry.progress.positionMs).put("duration", entry.progress.durationMs)
                .put("finished", entry.progress.finished).put("updated", entry.lastWatched))
        }
        prefs.edit().putString(HISTORY, result.toString()).apply()
    }

    private fun readMarks(): LinkedHashMap<String, List<Long>> {
        val array = arrayFor(MARKS)
        val result = linkedMapOf<String, List<Long>>()
        for (i in 0 until minOf(array.length(), MAX_MEDIA_WITH_MARKS)) {
            val item = array.optJSONObject(i) ?: continue
            val key = item.optString("key")
            val points = item.optJSONArray("positions") ?: continue
            if (key.isBlank()) continue
            result[key] = (0 until minOf(points.length(), MAX_MARKS_PER_VIDEO))
                .map { points.optLong(it, -1L) }.filter { it >= 0 }
        }
        return result
    }

    private fun writeMarks(marks: LinkedHashMap<String, List<Long>>) {
        val list = JSONArray()
        marks.entries.toList().takeLast(MAX_MEDIA_WITH_MARKS).forEach { (key, times) ->
            list.put(JSONObject().put("key", key).put("positions", JSONArray(times)))
        }
        prefs.edit().putString(MARKS, list.toString()).apply()
    }

    private fun arrayFor(key: String): JSONArray =
        runCatching { JSONArray(prefs.getString(key, "[]")) }.getOrElse { JSONArray() }

    companion object {
        private val lock = Any()
        const val MAX_HISTORY = 60
        private const val HISTORY = "history_v1"
        private const val MARKS = "bookmarks_v1"
        private const val MAX_MEDIA_WITH_MARKS = 100
        private const val MAX_MARKS_PER_VIDEO = 24
    }
}
