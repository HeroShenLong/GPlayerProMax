package com.gaorfan.gplayerpromax

import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer

/**
 * Hardware Audio FX engine for GPlayer Pro Max V5.0.
 * Provides real-time LoudnessEnhancer (100%..200% boost) and 5-band Equalizer presets
 * bound directly to ExoPlayer's active audioSessionId.
 */
internal class AudioFxController {

    enum class Preset(val id: Int, val label: String, val subtitle: String, val bandCurve: FloatArray) {
        FLAT(0, "原声均衡", "保持视频原始频响，无额外染色", floatArrayOf(0f, 0f, 0f, 0f, 0f)),
        CINEMA(1, "影院环绕", "增强低频冲击与高频空间通透感", floatArrayOf(0.55f, 0.25f, -0.10f, 0.30f, 0.50f)),
        VOICE(2, "清晰人声", "突出对白中频，嘈杂环境更易听清", floatArrayOf(-0.25f, 0.15f, 0.65f, 0.55f, 0.10f)),
        NIGHT(3, "深夜护耳", "压低刺耳低音爆破，轻柔保留清晰人声", floatArrayOf(-0.55f, -0.20f, 0.45f, 0.35f, -0.20f)),
        BASS(4, "震撼低音", "强化节奏与低频下潜，适合音乐与动作片", floatArrayOf(0.85f, 0.50f, 0.05f, 0.15f, 0.25f));

        companion object {
            fun fromId(id: Int): Preset = entries.firstOrNull { it.id == id } ?: FLAT
        }
    }

    private var boundSessionId: Int = 0
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var equalizer: Equalizer? = null

    var boostPercent: Int = 100
        private set
    var preset: Preset = Preset.FLAT
        private set

    fun bindSession(audioSessionId: Int, boostPct: Int, presetId: Int) {
        boostPercent = boostPct.coerceIn(100, 200)
        preset = Preset.fromId(presetId)
        if (audioSessionId <= 0) return
        if (boundSessionId != audioSessionId) {
            release()
            boundSessionId = audioSessionId
        }
        applyBoost(boostPercent)
        applyPreset(preset)
    }

    fun applyBoost(percent: Int) {
        boostPercent = percent.coerceIn(100, 200)
        if (boundSessionId <= 0) return
        val gainMb = boostPercentToGainMillibels(boostPercent)
        if (gainMb <= 0) {
            runCatching { loudnessEnhancer?.enabled = false }
            return
        }
        runCatching {
            val enhancer = loudnessEnhancer ?: LoudnessEnhancer(boundSessionId).also { loudnessEnhancer = it }
            enhancer.setTargetGain(gainMb)
            enhancer.enabled = true
        }
    }

    fun applyPreset(target: Preset) {
        preset = target
        if (boundSessionId <= 0) return
        if (target == Preset.FLAT) {
            runCatching { equalizer?.enabled = false }
            return
        }
        runCatching {
            val eq = equalizer ?: Equalizer(0, boundSessionId).also { equalizer = it }
            val bandCount = eq.numberOfBands.toInt().coerceAtLeast(1)
            val range = eq.bandLevelRange
            val minLevel = range[0].toInt()
            val maxLevel = range[1].toInt()
            val halfSpan = minOf(maxLevel, -minLevel).coerceAtLeast(300)
            val curve = target.bandCurve
            for (band in 0 until bandCount) {
                val frac = if (bandCount == 1) 0f else band.toFloat() / (bandCount - 1).toFloat()
                val curvePos = frac * (curve.lastIndex)
                val lo = curvePos.toInt().coerceIn(0, curve.lastIndex)
                val hi = (lo + 1).coerceIn(0, curve.lastIndex)
                val interp = curve[lo] + (curve[hi] - curve[lo]) * (curvePos - lo)
                val level = (interp * halfSpan * 0.72f).toInt().coerceIn(minLevel, maxLevel).toShort()
                eq.setBandLevel(band.toShort(), level)
            }
            eq.enabled = true
        }
    }

    fun release() {
        runCatching { loudnessEnhancer?.release() }
        runCatching { equalizer?.release() }
        loudnessEnhancer = null
        equalizer = null
        boundSessionId = 0
    }

    companion object {
        /** Maps 100%..200% boost smoothly to 0..1800 mB (0..+18 dB). */
        fun boostPercentToGainMillibels(percent: Int): Int {
            val clamped = percent.coerceIn(100, 200)
            return ((clamped - 100) * 18)
        }
    }
}
