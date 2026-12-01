package com.gaorfan.gplayerpromax

import android.content.Context
import android.net.Uri
import kotlin.math.max

class PlaybackMemory(context: Context) {
    private val prefs = context.getSharedPreferences("playback_memory", Context.MODE_PRIVATE)

    fun save(uri: Uri, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0L) return
        val safePosition = when {
            positionMs < 5000L -> 0L
            durationMs - positionMs < 8000L -> 0L
            else -> max(0L, positionMs)
        }
        prefs.edit().putLong(uri.toString(), safePosition).apply()
    }

    fun get(uri: Uri): Long = prefs.getLong(uri.toString(), 0L)
}
