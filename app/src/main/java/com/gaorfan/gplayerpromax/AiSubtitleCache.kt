package com.gaorfan.gplayerpromax

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/**
 * Persistent local cache + standard `.srt` exporter for AI-generated real-time subtitles.
 * Keyed by canonical video fingerprint + source/target language so rewatching any video
 * loads previously recognized & translated subtitles in 0ms without re-running inference.
 */
internal class AiSubtitleCache(context: Context) {

    private val cacheDir = File(context.applicationContext.filesDir, "ai-subtitles-cache-v1")

    fun cacheKey(mediaIdentity: String, sourceLang: String, targetLang: String): String {
        val raw = "v3|$mediaIdentity|src=$sourceLang|tgt=$targetLang"
        return MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { b -> "%02x".format(b) }
    }

    @Synchronized
    fun load(key: String): List<AiSubtitleCue> {
        val file = File(cacheDir, "$key.json")
        if (!file.isFile || file.length() <= 2L) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            val out = ArrayList<AiSubtitleCue>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val start = obj.optLong("s", -1L)
                val end = obj.optLong("e", -1L)
                val orig = obj.optString("o", "")
                val trans = obj.optString("t", "")
                if (start >= 0L && end > start && (orig.isNotBlank() || trans.isNotBlank())) {
                    out += AiSubtitleCue(
                        startMs = start,
                        endMs = end,
                        originalText = orig,
                        translatedText = trans,
                        detectedLang = obj.optString("dl", ""),
                        targetLang = obj.optString("tl", "")
                    )
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun save(key: String, cues: List<AiSubtitleCue>) {
        if (cues.isEmpty()) return
        runCatching {
            if (!cacheDir.isDirectory) cacheDir.mkdirs()
            val arr = JSONArray()
            for (c in cues) {
                arr.put(JSONObject().apply {
                    put("s", c.startMs)
                    put("e", c.endMs)
                    put("o", c.originalText)
                    if (c.translatedText.isNotEmpty()) put("t", c.translatedText)
                    if (c.detectedLang.isNotEmpty()) put("dl", c.detectedLang)
                    if (c.targetLang.isNotEmpty()) put("tl", c.targetLang)
                })
            }
            val target = File(cacheDir, "$key.json")
            val tmp = File(cacheDir, "$key.tmp")
            tmp.writeText(arr.toString(), Charsets.UTF_8)
            if (target.exists()) target.delete()
            tmp.renameTo(target)
        }
    }

    @Synchronized
    fun delete(key: String): Boolean {
        if (key.isBlank()) return false
        return File(cacheDir, "$key.json").delete()
    }

    @Synchronized
    fun clearAll(): Int {
        val files = cacheDir.listFiles().orEmpty()
        var deleted = 0
        files.forEach { if (it.delete()) deleted++ }
        return deleted
    }

    companion object {
        /** Formats cues into universal UTF-8 SubRip (.srt) text. */
        fun toSrt(cues: List<AiSubtitleCue>, bilingualMode: Int = AiSubtitleConfig.DISPLAY_BILINGUAL_TRANS_TOP): String {
            val sb = StringBuilder(cues.size * 96)
            cues.sortedBy { it.startMs }.forEachIndexed { idx, cue ->
                sb.append(idx + 1).append("\r\n")
                sb.append(formatSrtTime(cue.startMs)).append(" --> ").append(formatSrtTime(cue.endMs)).append("\r\n")
                val orig = cue.originalText.trim()
                val trans = cue.translatedText.trim()
                val hasBoth = orig.isNotEmpty() && trans.isNotEmpty() && !orig.equals(trans, ignoreCase = true)
                when (bilingualMode) {
                    AiSubtitleConfig.DISPLAY_TRANSLATION_ONLY -> sb.append(trans.ifEmpty { orig }).append("\r\n")
                    AiSubtitleConfig.DISPLAY_ORIGINAL_ONLY -> sb.append(orig.ifEmpty { trans }).append("\r\n")
                    AiSubtitleConfig.DISPLAY_BILINGUAL_ORIG_TOP -> {
                        if (hasBoth) sb.append(orig).append("\r\n").append(trans).append("\r\n")
                        else sb.append(orig.ifEmpty { trans }).append("\r\n")
                    }
                    else -> {
                        if (hasBoth) sb.append(trans).append("\r\n").append(orig).append("\r\n")
                        else sb.append(trans.ifEmpty { orig }).append("\r\n")
                    }
                }
                sb.append("\r\n")
            }
            return sb.toString()
        }

        internal fun formatSrtTime(ms: Long): String {
            val safe = ms.coerceAtLeast(0L)
            val h = safe / 3_600_000L
            val m = (safe % 3_600_000L) / 60_000L
            val s = (safe % 60_000L) / 1_000L
            val millis = safe % 1_000L
            return String.format(Locale.US, "%02d:%02d:%02d,%03d", h, m, s, millis)
        }

        /** Exports generated subtitles to phone Downloads/GPlayerSubtitles/ as a `.srt` file. */
        fun exportSrtToDownloads(
            context: Context,
            videoTitle: String,
            cues: List<AiSubtitleCue>,
            bilingualMode: Int
        ): String? {
            if (cues.isEmpty()) return null
            val safeStem = videoTitle.substringBeforeLast('.')
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .trim()
                .ifBlank { "GPlayer_Subtitle" }
                .take(80)
            val fileName = "${safeStem}_AI.srt"
            val srtBytes = toSrt(cues, bilingualMode).toByteArray(Charsets.UTF_8)
            return runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, "application/x-subrip")
                        put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/GPlayerSubtitles")
                    }
                    val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: return null
                    context.contentResolver.openOutputStream(uri)?.use { it.write(srtBytes) }
                    "Downloads/GPlayerSubtitles/$fileName"
                } else {
                    val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), "GPlayerSubtitles")
                    dir.mkdirs()
                    val out = File(dir, fileName)
                    out.writeBytes(srtBytes)
                    out.absolutePath
                }
            }.getOrNull()
        }
    }
}
