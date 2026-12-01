package com.gaorfan.gplayerpromax

/** Duration-aware horizontal seek sensitivity used by the player and unit tests. */
object SmartSeekPolicy {
    fun ratio(durationMs: Long, flexiblePercent: Int): Double {
        val durationSeconds = durationMs.coerceAtLeast(0L) / 1000L
        return when {
            durationSeconds <= 60L -> flexiblePercent.coerceIn(5, 300) / 100.0
            durationSeconds <= 5L * 60L -> 0.50
            durationSeconds <= 15L * 60L -> 0.30
            durationSeconds <= 45L * 60L -> 0.18
            durationSeconds <= 120L * 60L -> 0.10
            else -> 0.06
        }.coerceIn(0.05, 3.0)
    }

    fun label(durationMs: Long, flexiblePercent: Int): String {
        val durationSeconds = durationMs.coerceAtLeast(0L) / 1000L
        return when {
            durationSeconds <= 60L -> "短视频·灵活 ${flexiblePercent.coerceIn(5, 300)}%"
            durationSeconds <= 5L * 60L -> "快"
            durationSeconds <= 15L * 60L -> "中快"
            durationSeconds <= 45L * 60L -> "中"
            durationSeconds <= 120L * 60L -> "慢"
            else -> "长视频·精细"
        }
    }
}
