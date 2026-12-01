package com.gaorfan.gplayerpromax

import android.content.Context
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import java.io.File
import kotlin.math.sqrt

/**
 * V7.0 On-Device Offline ASR + VAD Engine (`Sherpa-ONNX 2.0.3` + `SenseVoice-Small INT8` + `Silero VAD`).
 *
 * Runs 100% offline on phone CPU (ARM64 INT8 quantized):
 * - Automatically segments 20s 16kHz mono PCM windows into exact speech utterances via Silero VAD
 * - Recognizes ZH / EN / JA / KO / YUE with automatic language ID & ITN punctuation via SenseVoice
 * - Produces millisecond-aligned speech segments ready for real-time translation & display
 */
internal class OnDeviceAsrEngine(private val context: Context) {

    data class RecognizedSegment(
        val startMs: Long,
        val endMs: Long,
        val text: String,
        val detectedLang: String
    )

    companion object {
        private const val SAMPLE_RATE = 16_000
        private const val VAD_WINDOW_SAMPLES = 512
        private val SENSEVOICE_TAG_REGEX = Regex("<\\|[^|>]+\\|>")

        internal fun cleanSenseVoiceText(raw: String): String {
            return SENSEVOICE_TAG_REGEX.replace(raw, "")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        internal fun parseSenseVoiceLang(rawLang: String, text: String): String {
            val cleaned = rawLang.replace("<|", "").replace("|>", "").trim().lowercase()
            return when {
                cleaned == "zh" || cleaned == "yue" -> "zh"
                cleaned == "en" -> "en"
                cleaned == "ja" -> "ja"
                cleaned == "ko" -> "ko"
                else -> OfflineNmtTranslator.detectLanguageHeuristic(text)
            }
        }
    }

    private val engineLock = Any()
    private var recognizer: OfflineRecognizer? = null
    private var activeLangMode: String = ""
    private var vadModelPath: String? = null

    fun ensureInitialized(sourceLang: String): Boolean {
        val normalized = when (sourceLang) {
            AiSubtitleConfig.SRC_ZH, AiSubtitleConfig.SRC_EN, AiSubtitleConfig.SRC_JA -> sourceLang
            else -> "auto"
        }
        synchronized(engineLock) {
            if (recognizer != null && activeLangMode == normalized && vadModelPath != null) {
                return true
            }
            val asrDir = AiModelAssetExtractor.ensureDirExtracted(
                context = context,
                relativeDir = "asr/sensevoice",
                requiredFiles = listOf("model.int8.onnx", "tokens.txt")
            ) ?: return false
            val vadDir = AiModelAssetExtractor.ensureDirExtracted(
                context = context,
                relativeDir = "vad",
                requiredFiles = listOf("silero_vad.onnx")
            ) ?: return false

            val modelFile = File(asrDir, "model.int8.onnx")
            val tokensFile = File(asrDir, "tokens.txt")
            val vadFile = File(vadDir, "silero_vad.onnx")
            if (!modelFile.isFile || !tokensFile.isFile || !vadFile.isFile) return false

            runCatching { recognizer?.release() }
            recognizer = null

            return runCatching {
                val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
                val svConfig = OfflineSenseVoiceModelConfig(
                    model = modelFile.absolutePath,
                    language = normalized,
                    useInverseTextNormalization = true
                )
                val modelConfig = OfflineModelConfig(
                    senseVoice = svConfig,
                    tokens = tokensFile.absolutePath,
                    numThreads = threads,
                    debug = false,
                    provider = "cpu"
                )
                val recConfig = OfflineRecognizerConfig(modelConfig = modelConfig)
                recognizer = OfflineRecognizer(assetManager = null, config = recConfig)
                activeLangMode = normalized
                vadModelPath = vadFile.absolutePath
                true
            }.getOrDefault(false)
        }
    }

    /**
     * Segments [window] with Silero VAD and transcribes each speech utterance via SenseVoice INT8.
     */
    fun transcribeWindow(
        window: LocalAudioWindowExtractor.AudioWindow,
        sourceLang: String,
        isCancelled: () -> Boolean
    ): List<RecognizedSegment> {
        if (isCancelled() || window.samples.isEmpty()) return emptyList()
        if (!ensureInitialized(sourceLang)) return emptyList()

        val rec: OfflineRecognizer
        val vadPath: String
        synchronized(engineLock) {
            rec = recognizer ?: return emptyList()
            vadPath = vadModelPath ?: return emptyList()
        }

        val speechInput = normalizeSpeechGain(window.samples)
        val speechSpans = detectSpeechSpans(vadPath, speechInput, window.startMs, isCancelled)
        val segmentsToDecode = if (speechSpans.isNotEmpty()) {
            speechSpans
        } else if (computeRms(speechInput) >= 0.015f && speechInput.size >= SAMPLE_RATE / 2) {
            // Whisper-quiet dialogue fallback: decode directly in <= 7s sub-chunks
            splitFallbackSpans(speechInput, window.startMs)
        } else {
            emptyList()
        }

        val results = ArrayList<RecognizedSegment>(segmentsToDecode.size)
        for ((segStartMs, segSamples) in segmentsToDecode) {
            if (isCancelled()) break
            if (segSamples.size < SAMPLE_RATE / 4) continue // skip < 250ms clicks
            val segDurationMs = (segSamples.size * 1000L / SAMPLE_RATE).coerceAtLeast(400L)
            val decoded = runCatching {
                synchronized(engineLock) {
                    val stream = rec.createStream()
                    try {
                        stream.acceptWaveform(segSamples, SAMPLE_RATE)
                        rec.decode(stream)
                        rec.getResult(stream)
                    } finally {
                        stream.release()
                    }
                }
            }.getOrNull() ?: continue

            var text = cleanSenseVoiceText(decoded.text)
            if (text.isBlank() || isNoiseHallucination(text)) continue
            val detectedLang = parseSenseVoiceLang(decoded.lang, text)
            if (detectedLang == "zh") {
                text = ZhSimplifiedConverter.toSimplified(text, context)
            }
            results += RecognizedSegment(
                startMs = segStartMs,
                endMs = segStartMs + segDurationMs,
                text = text,
                detectedLang = detectedLang
            )
        }
        return results
    }

    fun release() {
        synchronized(engineLock) {
            runCatching { recognizer?.release() }
            recognizer = null
            activeLangMode = ""
        }
    }

    private fun detectSpeechSpans(
        vadPath: String,
        samples: FloatArray,
        windowStartMs: Long,
        isCancelled: () -> Boolean
    ): List<Pair<Long, FloatArray>> {
        val out = ArrayList<Pair<Long, FloatArray>>()
        var vad: Vad? = null
        try {
            val silero = SileroVadModelConfig(
                model = vadPath,
                threshold = 0.38f,
                minSilenceDuration = 0.30f,
                minSpeechDuration = 0.22f,
                windowSize = VAD_WINDOW_SAMPLES,
                maxSpeechDuration = 7.5f
            )
            val vadConfig = VadModelConfig(
                sileroVadModelConfig = silero,
                sampleRate = SAMPLE_RATE,
                numThreads = 2,
                provider = "cpu",
                debug = false
            )
            vad = Vad(assetManager = null, config = vadConfig)
            var offset = 0
            while (offset < samples.size && !isCancelled()) {
                val end = (offset + VAD_WINDOW_SAMPLES).coerceAtMost(samples.size)
                val chunk = if (end - offset == VAD_WINDOW_SAMPLES) {
                    samples.copyOfRange(offset, end)
                } else {
                    FloatArray(VAD_WINDOW_SAMPLES).also { padded ->
                        System.arraycopy(samples, offset, padded, 0, end - offset)
                    }
                }
                vad.acceptWaveform(chunk)
                while (!vad.empty()) {
                    val seg = vad.front()
                    vad.pop()
                    // Add 220ms pre-roll and 220ms post-roll padding from the full window so
                    // leading/trailing consonants and syllables are never clipped by VAD boundaries!
                    val padSamples = (SAMPLE_RATE * 220L / 1000L).toInt()
                    val rawStart = seg.start.toInt().coerceIn(0, samples.size)
                    val rawEnd = (rawStart + seg.samples.size).coerceIn(rawStart, samples.size)
                    val paddedStart = (rawStart - padSamples).coerceAtLeast(0)
                    val paddedEnd = (rawEnd + padSamples).coerceAtMost(samples.size)
                    val paddedSamples = if (paddedEnd > paddedStart) {
                        samples.copyOfRange(paddedStart, paddedEnd)
                    } else seg.samples
                    val startMs = windowStartMs + (paddedStart * 1000L / SAMPLE_RATE)
                    out += startMs to paddedSamples
                }
                offset = end
            }
            if (!isCancelled()) {
                vad.flush()
                while (!vad.empty()) {
                    val seg = vad.front()
                    vad.pop()
                    // Add 220ms pre-roll and 220ms post-roll padding from the full window so
                    // leading/trailing consonants and syllables are never clipped by VAD boundaries!
                    val padSamples = (SAMPLE_RATE * 220L / 1000L).toInt()
                    val rawStart = seg.start.toInt().coerceIn(0, samples.size)
                    val rawEnd = (rawStart + seg.samples.size).coerceIn(rawStart, samples.size)
                    val paddedStart = (rawStart - padSamples).coerceAtLeast(0)
                    val paddedEnd = (rawEnd + padSamples).coerceAtMost(samples.size)
                    val paddedSamples = if (paddedEnd > paddedStart) {
                        samples.copyOfRange(paddedStart, paddedEnd)
                    } else seg.samples
                    val startMs = windowStartMs + (paddedStart * 1000L / SAMPLE_RATE)
                    out += startMs to paddedSamples
                }
            }
        } catch (_: Throwable) {
            return emptyList()
        } finally {
            runCatching { vad?.release() }
        }
        return out
    }

    private fun splitFallbackSpans(samples: FloatArray, windowStartMs: Long): List<Pair<Long, FloatArray>> {
        val chunkSamples = SAMPLE_RATE * 7
        val list = ArrayList<Pair<Long, FloatArray>>()
        var offset = 0
        while (offset < samples.size) {
            val end = (offset + chunkSamples).coerceAtMost(samples.size)
            val slice = samples.copyOfRange(offset, end)
            if (computeRms(slice) >= 0.010f) {
                list += (windowStartMs + offset * 1000L / SAMPLE_RATE) to slice
            }
            offset = end
        }
        return list
    }

    private fun computeRms(samples: FloatArray): Float {
        if (samples.isEmpty()) return 0f
        var sumSq = 0.0
        var count = 0
        var i = 0
        while (i < samples.size) {
            val s = samples[i].toDouble()
            sumSq += s * s
            count++
            i += 4
        }
        return if (count > 0) sqrt(sumSq / count).toFloat() else 0f
    }

    /**
     * Gently normalizes quiet speech windows (e.g., -35 dB Radeon ReLive or whisper dialogue)
     * toward ~0.12 RMS while clamping peaks cleanly at 0.96 so VAD and SenseVoice never miss words.
     */
    private fun normalizeSpeechGain(samples: FloatArray): FloatArray {
        val rms = computeRms(samples)
        if (rms < 0.004f || rms >= 0.11f) return samples
        var peak = 0f
        var i = 0
        while (i < samples.size) {
            val a = kotlin.math.abs(samples[i])
            if (a > peak) peak = a
            i += 4
        }
        if (peak <= 0.002f) return samples
        val targetGain = (0.12f / rms).coerceAtMost(0.95f / peak).coerceIn(1.0f, 8.0f)
        if (targetGain <= 1.08f) return samples
        return FloatArray(samples.size) { idx -> (samples[idx] * targetGain).coerceIn(-0.98f, 0.98f) }
    }

    private fun isNoiseHallucination(text: String): Boolean {
        val stripped = text.replace(Regex("[\\s\\p{P}\\p{S}]"), "")
        if (stripped.isEmpty()) return true
        val lower = text.trim().lowercase()
        return lower == "thank you" || lower == "thanks for watching" ||
            lower == "thank you for watching" || lower == "uh" || lower == "um"
    }
}
