package com.gaorfan.gplayerpromax

/**
 * Pure policy for V6.0 Smart Intro / Outro Auto-Skip.
 * Prevents skipping short clips or infinite-looping near the end.
 */
internal object IntroOutroPolicy {

    /**
     * Returns target start position in ms if intro skip should apply, or null if untouched.
     * Only triggers when starting from the beginning (savedPositionMs <= 1500ms) and video
     * is safely longer than introSkip + 30s.
     */
    fun introTargetMs(savedPositionMs: Long, durationMs: Long, introSkipSeconds: Int): Long? {
        if (introSkipSeconds <= 0 || savedPositionMs > 1_500L) return null
        val skipMs = introSkipSeconds * 1_000L
        if (durationMs > 0L && durationMs <= skipMs + 30_000L) return null
        return skipMs
    }

    /**
     * Returns true when the playback position has entered the outro auto-advance zone.
     * Requires video length > outroSkip + 45s so short clips play to completion naturally.
     */
    fun shouldTriggerOutroSkip(positionMs: Long, durationMs: Long, outroSkipSeconds: Int): Boolean {
        if (outroSkipSeconds <= 0 || durationMs <= 0L) return false
        val outroMs = outroSkipSeconds * 1_000L
        if (durationMs <= outroMs + 45_000L) return false
        return positionMs >= durationMs - outroMs
    }
}
