package com.gaorfan.gplayerpromax

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder
import kotlin.math.min

/**
 * Ahead-of-Time Local Audio Window Extractor (Route 1 Core).
 *
 * Uses Android's hardware-accelerated `MediaExtractor + MediaCodec` on the audio track ONLY
 * (zero video frame decoding!) to extract any `[startMs, startMs + durationMs]` slice at
 * 20x–50x real-time speed, downmixing multi-channel audio (2ch/5.1/7.1) to mono and
 * resampling cleanly to exact 16,000 Hz `FloatArray` PCM (`[-1f, 1f]`) for Silero VAD & SenseVoice.
 */
internal object LocalAudioWindowExtractor {

    const val TARGET_SAMPLE_RATE = 16_000

    data class AudioWindow(
        val startMs: Long,
        val endMs: Long,
        val samples: FloatArray
    )

    fun extractWindow(
        context: Context,
        uri: Uri,
        startMs: Long,
        durationMs: Long,
        isCancelled: () -> Boolean
    ): AudioWindow? {
        if (isCancelled() || durationMs <= 0L) return null
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) return null
            val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return null
            extractor.selectTrack(audioTrackIndex)

            val safeStartUs = startMs.coerceAtLeast(0L) * 1000L
            val endUs = safeStartUs + durationMs * 1000L
            extractor.seekTo(safeStartUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(audioFormat, null, null, 0)
                start()
            }

            var srcSampleRate = audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
            var srcChannels = audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            var pcmEncoding = if (audioFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                audioFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else {
                AudioFormat.ENCODING_PCM_16BIT
            }

            val expectedSamples = ((durationMs * TARGET_SAMPLE_RATE) / 1000L).toInt().coerceIn(1600, 640_000)
            val monoBuilder = FloatList(expectedSamples + 8192)
            var actualStartMs = startMs
            var capturedStart = false
            var lastPtsMs = startMs

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone && !isCancelled()) {
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000L)
                    if (inIndex >= 0) {
                        val inBuf = codec.getInputBuffer(inIndex) ?: continue
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        val sampleTimeUs = extractor.sampleTime
                        if (sampleSize < 0 || sampleTimeUs > endUs + 350_000L) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, sampleSize, sampleTimeUs, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            srcSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            srcChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                    }
                    outIndex >= 0 -> {
                        val ptsUs = bufferInfo.presentationTimeUs
                        if (bufferInfo.size > 0 && ptsUs >= safeStartUs - 80_000L && ptsUs <= endUs + 150_000L) {
                            val outBuf = codec.getOutputBuffer(outIndex)
                            if (outBuf != null) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                val slice = outBuf.slice().order(ByteOrder.LITTLE_ENDIAN)
                                val monoChunk = decodePcmToMonoFloats(slice, srcChannels, pcmEncoding)
                                val resampled = if (srcSampleRate == TARGET_SAMPLE_RATE) {
                                    monoChunk
                                } else {
                                    resampleLinear(monoChunk, srcSampleRate, TARGET_SAMPLE_RATE)
                                }
                                if (!capturedStart) {
                                    actualStartMs = (ptsUs / 1000L).coerceAtLeast(0L)
                                    capturedStart = true
                                }
                                monoBuilder.appendAll(resampled)
                                lastPtsMs = (ptsUs / 1000L) + (resampled.size * 1000L / TARGET_SAMPLE_RATE)
                            }
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0 || ptsUs > endUs + 200_000L) {
                            outputDone = true
                        }
                    }
                }
            }

            if (isCancelled() || monoBuilder.size == 0) return null
            return AudioWindow(
                startMs = actualStartMs,
                endMs = lastPtsMs.coerceAtLeast(actualStartMs + 100L),
                samples = monoBuilder.toArray()
            )
        } catch (_: Throwable) {
            return null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /** Converts signed 16-bit little-endian 16kHz mono PCM bytes (from PC ffmpeg) to FloatArray[-1,1]. */
    fun pcm16LeBytesToFloats(bytes: ByteArray, length: Int = bytes.size): FloatArray {
        val sampleCount = (length / 2).coerceAtLeast(0)
        val out = FloatArray(sampleCount)
        var bi = 0
        for (i in 0 until sampleCount) {
            val lo = bytes[bi].toInt() and 0xFF
            val hi = bytes[bi + 1].toInt()
            val sample = (hi shl 8) or lo
            out[i] = (sample / 32768f).coerceIn(-1f, 1f)
            bi += 2
        }
        return out
    }

    internal fun decodePcmToMonoFloats(
        buf: java.nio.ByteBuffer,
        channels: Int,
        pcmEncoding: Int
    ): FloatArray {
        val safeCh = channels.coerceAtLeast(1)
        return if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
            val floatBuf = buf.asFloatBuffer()
            val frames = floatBuf.remaining() / safeCh
            val out = FloatArray(frames)
            for (f in 0 until frames) {
                var sum = 0f
                for (c in 0 until safeCh) sum += floatBuf.get()
                out[f] = (sum / safeCh).coerceIn(-1f, 1f)
            }
            out
        } else {
            val shortBuf = buf.asShortBuffer()
            val frames = shortBuf.remaining() / safeCh
            val out = FloatArray(frames)
            for (f in 0 until frames) {
                var sum = 0f
                for (c in 0 until safeCh) sum += shortBuf.get().toFloat()
                out[f] = (sum / (safeCh * 32768f)).coerceIn(-1f, 1f)
            }
            out
        }
    }

    internal fun resampleLinear(input: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
        if (input.isEmpty() || srcRate <= 0 || dstRate <= 0 || srcRate == dstRate) return input
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = (input.size / ratio).toInt().coerceAtLeast(1)
        val out = FloatArray(outLen)
        val lastIdx = input.lastIndex
        for (i in 0 until outLen) {
            val pos = i * ratio
            val idx = pos.toInt().coerceAtMost(lastIdx)
            val next = min(idx + 1, lastIdx)
            val frac = (pos - idx).toFloat()
            out[i] = input[idx] * (1f - frac) + input[next] * frac
        }
        return out
    }

    private class FloatList(initialCapacity: Int) {
        private var data = FloatArray(initialCapacity.coerceAtLeast(1024))
        var size: Int = 0
            private set

        fun appendAll(src: FloatArray) {
            if (src.isEmpty()) return
            val needed = size + src.size
            if (needed > data.size) {
                val nextCap = maxOf(needed, data.size + data.size / 2)
                data = data.copyOf(nextCap)
            }
            System.arraycopy(src, 0, data, size, src.size)
            size = needed
        }

        fun toArray(): FloatArray = data.copyOf(size)
    }
}
