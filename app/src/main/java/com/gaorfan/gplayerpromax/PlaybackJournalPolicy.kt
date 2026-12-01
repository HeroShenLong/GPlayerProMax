package com.gaorfan.gplayerpromax

internal data class JournalProgress(val positionMs: Long, val durationMs: Long, val finished: Boolean) {
    val resumable: Boolean get() = !finished && positionMs > 0L && positionMs < durationMs
}

/** Media that did not really start must not displace an older unfinished record. */
internal fun journalProgress(position: Long, duration: Long, finished: Boolean): JournalProgress? {
    if (duration <= 0L) return null
    if (finished) return JournalProgress(duration, duration, true)
    val bounded = position.coerceIn(0, duration - 1)
    if (bounded < minOf(1_000L, maxOf(1L, duration / 2))) return null
    return JournalProgress(bounded, duration, false)
}

internal fun sameBookmarkTime(first: Long, second: Long): Boolean =
    kotlin.math.abs(first.coerceAtLeast(0L) - second.coerceAtLeast(0L)) <= 750L

internal fun journalMediaIdentity(uri: String, pcId: String?, sharedPath: String?): String =
    if (!pcId.isNullOrBlank() && !sharedPath.isNullOrBlank()) "pc/${pcId.length}:$pcId/$sharedPath" else uri

internal fun playbackStartPosition(explicit: Long?, remember: Boolean, remembered: () -> Long): Long =
    explicit ?: if (remember) remembered().coerceAtLeast(0L) else 0L
