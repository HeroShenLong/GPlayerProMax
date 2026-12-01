package com.gaorfan.gplayerpromax

import kotlin.math.roundToInt

internal data class PlaybackToolGeometry(val width: Int, val listHeight: Int, val bottomGap: Int)

internal fun playbackToolGeometry(screenWidth: Int, screenHeight: Int, landscape: Boolean): PlaybackToolGeometry {
    val fullHeight = screenHeight.coerceAtLeast(1)
    val preferred = (fullHeight * if (landscape) 0.76 else 0.70).roundToInt()
    return PlaybackToolGeometry(
        width = (screenWidth - if (landscape) 36 else 24).coerceIn(1, 560),
        listHeight = (preferred - 92).coerceIn(64, 480),
        bottomGap = if (landscape) 10 else 14
    )
}
