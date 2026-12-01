package com.gaorfan.gplayerpromax

import kotlin.math.roundToInt

internal data class CinemaOverlayGeometry(
    val side: Int,
    val top: Int,
    val bottom: Int,
    val previewWidth: Int,
    val previewHeight: Int
)

/** All inputs and outputs are in dp; the caller applies system insets to the controls only. */
internal fun cinemaOverlayGeometry(
    configuredMargin: Int,
    safeWidth: Int,
    fullWidth: Int,
    fullHeight: Int
): CinemaOverlayGeometry {
    val requestedEdge = (8.0 + (configuredMargin.coerceIn(18, 52) - 18) * 0.68).roundToInt()
    // Leave room for four 48dp controls and a single line of timestamps.
    val side = requestedEdge.coerceAtMost(((safeWidth - 284) / 2).coerceAtLeast(4))
    val widthLimit = (fullWidth - 24).coerceAtLeast(1)
    val heightLimit = (fullHeight * 0.46).roundToInt().coerceAtLeast(1)
    val previewWidth = minOf(232, widthLimit, (heightLimit * 16 / 9).coerceAtLeast(1))
    return CinemaOverlayGeometry(
        side = side,
        top = (requestedEdge * 0.5).roundToInt().coerceAtLeast(6),
        bottom = (requestedEdge * 0.4).roundToInt().coerceAtLeast(4),
        previewWidth = previewWidth,
        previewHeight = (previewWidth * 9.0 / 16).roundToInt().coerceAtLeast(1)
    )
}
