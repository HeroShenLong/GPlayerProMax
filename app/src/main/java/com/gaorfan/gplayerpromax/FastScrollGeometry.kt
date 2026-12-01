package com.gaorfan.gplayerpromax

internal fun isFastScrollThumbHit(
    x: Float, y: Float, left: Float, top: Float, right: Float, bottom: Float, density: Float
): Boolean = x in (left - 7f * density)..(right + 5f * density) &&
    y in (top - 6f * density)..(bottom + 6f * density)

internal fun fastScrollFraction(y: Float, grabOffset: Float, trackTop: Float, travel: Float): Float =
    ((y - trackTop - grabOffset) / travel.coerceAtLeast(1f)).coerceIn(0f, 1f)
