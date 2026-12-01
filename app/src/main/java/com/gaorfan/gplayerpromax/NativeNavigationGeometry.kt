package com.gaorfan.gplayerpromax

internal data class NavigationDockBounds(val left: Int, val width: Int)

/** Measures the floating tab capsule inside horizontal cutouts and page margins. */
internal fun nativeNavigationBounds(
    containerWidth: Int,
    leftInset: Int,
    rightInset: Int,
    sideMargin: Int,
    maxWidth: Int
): NavigationDockBounds {
    val usable = (containerWidth - leftInset - rightInset - sideMargin * 2).coerceAtLeast(0)
    val width = minOf(usable, maxWidth)
    val left = leftInset + sideMargin + (usable - width) / 2
    return NavigationDockBounds(left, width)
}
