package com.gaorfan.gplayerpromax

internal fun parsePlaybackTime(input: String): Long? {
    val parts = input.trim().replace('：', ':').split(':')
    if (parts.size !in 1..3 || parts.any { it.isEmpty() || it.length > 8 || it.any { c -> c !in '0'..'9' } }) {
        return null
    }
    val numbers = parts.map(String::toLong)
    if (numbers.drop(1).any { it > 59L }) return null
    return numbers.fold(0L) { total, part -> total * 60L + part } * 1_000L
}

internal class SegmentRepeat {
    var startMs: Long? = null
        private set
    var endMs: Long? = null
        private set
    private var retryAfterMs = 0L

    fun startAt(positionMs: Long) {
        startMs = positionMs.coerceAtLeast(0)
        endMs = null
        retryAfterMs = 0
    }

    fun endAt(positionMs: Long): Boolean {
        val start = startMs ?: return false
        if (positionMs - start < 1_000L) return false
        endMs = positionMs
        retryAfterMs = 0
        return true
    }

    fun nextSeek(positionMs: Long, nowMs: Long): Long? {
        val end = endMs ?: return null
        if (positionMs < end - 250L) retryAfterMs = 0L
        if (positionMs < end || nowMs < retryAfterMs) return null
        retryAfterMs = nowMs + 2_000L
        return startMs
    }

    fun clear() {
        startMs = null
        endMs = null
        retryAfterMs = 0L
    }
}
