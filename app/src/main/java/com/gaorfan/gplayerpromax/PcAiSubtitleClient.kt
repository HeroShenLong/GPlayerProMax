package com.gaorfan.gplayerpromax

import android.net.Uri
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Client for Scheme-C PC Server AI Subtitle endpoints:
 * - `GET /api/ai-subtitles/capabilities`: checks PC `ffmpeg` & desktop AI worker readiness
 * - `GET /api/ai-subtitles/audio-chunk`: fetches ultra-fast 16kHz mono PCM slices (~640KB / 20s)
 *   for PC 4K MKV videos so the phone's bundled SenseVoice runs at 30x speed without video I/O
 * - `GET /api/ai-subtitles/window`: requests full desktop/GPU AI recognition + translation when
 *   the user has enabled `pc-server/ai_subtitle_worker.py`
 * - `POST /api/ai-subtitles/transcribe-pcm`: offloads local phone video PCM to PC AI worker
 */
internal object PcAiSubtitleClient {

    data class Capabilities(
        val baseUrl: String,
        val ffmpegAvailable: Boolean,
        val aiWorkerAvailable: Boolean,
        val probedAtMs: Long
    )

    @Volatile private var cachedCap: Capabilities? = null

    fun probeCapabilities(candidateBaseUrls: List<String>, force: Boolean = false): Capabilities? {
        val now = SystemClock.elapsedRealtime()
        cachedCap?.let { existing ->
            if (!force && now - existing.probedAtMs < 25_000L && candidateBaseUrls.contains(existing.baseUrl)) {
                return existing
            }
        }
        for (rawBase in candidateBaseUrls.distinct()) {
            val base = runCatching { PcMediaServerClient.normalizeServerUrl(rawBase) }.getOrNull() ?: continue
            val conn = try {
                (URL("${base}api/ai-subtitles/capabilities").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 900
                    readTimeout = 1500
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/json")
                }
            } catch (_: Throwable) {
                continue
            }
            try {
                if (conn.responseCode !in 200..299) continue
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val json = JSONObject(body)
                return Capabilities(
                    baseUrl = base,
                    ffmpegAvailable = json.optBoolean("ffmpegAvailable", false),
                    aiWorkerAvailable = json.optBoolean("aiWorkerAvailable", false),
                    probedAtMs = now
                ).also { cachedCap = it }
            } catch (_: Throwable) {
                // Try next server URL
            } finally {
                conn.disconnect()
            }
        }
        return null
    }

    /**
     * Fetches a tiny 16kHz mono PCM16LE slice from the PC server's `ffmpeg` endpoint (~80ms).
     */
    fun fetchPcAudioWindow(
        mediaUri: Uri,
        startMs: Long,
        durationMs: Long,
        serverUrls: List<String>,
        isCancelled: () -> Boolean
    ): LocalAudioWindowExtractor.AudioWindow? {
        if (isCancelled()) return null
        val pathParam = mediaUri.getQueryParameter("path")?.takeIf { it.isNotBlank() } ?: return null
        val encodedPath = runCatching { URLEncoder.encode(pathParam, "UTF-8") }.getOrDefault(pathParam)
        val baseCandidates = buildList {
            PcMediaServerClient.serverBaseUrlFor(mediaUri.toString())?.let { add(it) }
            addAll(serverUrls)
        }.mapNotNull { runCatching { PcMediaServerClient.normalizeServerUrl(it) }.getOrNull() }.distinct()

        for (base in baseCandidates) {
            if (isCancelled()) return null
            val url = "${base}api/ai-subtitles/audio-chunk?path=$encodedPath&startMs=${startMs.coerceAtLeast(0L)}&durationMs=${durationMs.coerceIn(2000L, 35_000L)}"
            val conn = try {
                (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 2000
                    readTimeout = 12_000
                    requestMethod = "GET"
                }
            } catch (_: Throwable) {
                continue
            }
            try {
                if (conn.responseCode !in 200..299) continue
                val bytes = conn.inputStream.use { input ->
                    val out = ByteArrayOutputStream(640 * 1024)
                    val buf = ByteArray(16 * 1024)
                    while (!isCancelled()) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        if (out.size() > 2 * 1024 * 1024) break
                    }
                    out.toByteArray()
                }
                if (isCancelled() || bytes.size < 3200) return null
                val floats = LocalAudioWindowExtractor.pcm16LeBytesToFloats(bytes)
                val actualEndMs = startMs + (floats.size * 1000L / LocalAudioWindowExtractor.TARGET_SAMPLE_RATE)
                return LocalAudioWindowExtractor.AudioWindow(startMs, actualEndMs, floats)
            } catch (_: Throwable) {
                // Try next server candidate
            } finally {
                conn.disconnect()
            }
        }
        return null
    }

    /** Requests PC full desktop/GPU AI recognition + translation for a window of a PC video. */
    fun fetchPcAiSubtitlesWindow(
        baseUrl: String,
        mediaUri: Uri,
        startMs: Long,
        durationMs: Long,
        sourceLang: String,
        targetLang: String,
        isCancelled: () -> Boolean
    ): List<AiSubtitleCue>? {
        if (isCancelled()) return null
        val pathParam = mediaUri.getQueryParameter("path")?.takeIf { it.isNotBlank() } ?: return null
        val encodedPath = runCatching { URLEncoder.encode(pathParam, "UTF-8") }.getOrDefault(pathParam)
        val url = "${baseUrl}api/ai-subtitles/window?path=$encodedPath&startMs=${startMs.coerceAtLeast(0L)}&durationMs=$durationMs&lang=$sourceLang&targetLang=$targetLang"
        val conn = try {
            (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 2000
                readTimeout = 42_000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
            }
        } catch (_: Throwable) {
            return null
        }
        return try {
            if (conn.responseCode !in 200..299) return null
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseCuesJson(body, targetLang)
        } catch (_: Throwable) {
            null
        } finally {
            conn.disconnect()
        }
    }

    /** Offloads a local phone video's 16kHz PCM window to the PC AI worker when connected. */
    fun offloadLocalPcmToPc(
        baseUrl: String,
        window: LocalAudioWindowExtractor.AudioWindow,
        sourceLang: String,
        targetLang: String,
        isCancelled: () -> Boolean
    ): List<AiSubtitleCue>? {
        if (isCancelled() || window.samples.isEmpty()) return null
        val pcmBytes = ByteArray(window.samples.size * 2)
        var bi = 0
        for (s in window.samples) {
            val v = (s * 32767f).toInt().coerceIn(-32768, 32767)
            pcmBytes[bi++] = (v and 0xFF).toByte()
            pcmBytes[bi++] = ((v shr 8) and 0xFF).toByte()
        }
        val url = "${baseUrl}api/ai-subtitles/transcribe-pcm?startMs=${window.startMs}&lang=$sourceLang&targetLang=$targetLang"
        val conn = try {
            (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 2000
                readTimeout = 42_000
                requestMethod = "POST"
                doOutput = true
                setFixedLengthStreamingMode(pcmBytes.size)
                setRequestProperty("Content-Type", "application/octet-stream")
                setRequestProperty("Accept", "application/json")
            }
        } catch (_: Throwable) {
            return null
        }
        return try {
            conn.outputStream.use { it.write(pcmBytes) }
            if (conn.responseCode !in 200..299) return null
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseCuesJson(body, targetLang)
        } catch (_: Throwable) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun parseCuesJson(body: String, fallbackTargetLang: String): List<AiSubtitleCue>? {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val arr: JSONArray = root.optJSONArray("cues") ?: return emptyList()
        val out = ArrayList<AiSubtitleCue>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val s = obj.optLong("startMs", -1L)
            val e = obj.optLong("endMs", -1L)
            val orig = obj.optString("text", "").trim()
            val trans = obj.optString("translated", "").trim()
            if (s >= 0L && e > s && (orig.isNotBlank() || trans.isNotBlank())) {
                out += AiSubtitleCue(
                    startMs = s,
                    endMs = e,
                    originalText = orig,
                    translatedText = trans,
                    detectedLang = obj.optString("lang", ""),
                    targetLang = obj.optString("targetLang", fallbackTargetLang)
                )
            }
        }
        return out
    }
}
