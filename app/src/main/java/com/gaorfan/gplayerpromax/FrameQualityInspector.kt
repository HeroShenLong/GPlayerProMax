package com.gaorfan.gplayerpromax

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.max
import kotlin.math.min

/**
 * Ultra-fast luminance sampler (< 0.1ms) that detects black / blank / uninitialized video frames.
 * Samples an interior 6x6 grid (skipping top/bottom 14% letterbox bars) so dark cinematic
 * scenes with visible highlights are kept while true black/empty frames are rejected.
 */
internal object FrameQualityInspector {

    data class Stats(val meanLuma: Float, val peakLuma: Int, val range: Int)

    fun analyze(bitmap: Bitmap): Stats {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return Stats(0f, 0, 0)
        val xStart = (w * 0.12f).toInt().coerceIn(0, w - 1)
        val xEnd = (w * 0.88f).toInt().coerceIn(xStart, w - 1)
        val yStart = (h * 0.14f).toInt().coerceIn(0, h - 1)
        val yEnd = (h * 0.86f).toInt().coerceIn(yStart, h - 1)
        val cols = 6
        val rows = 6
        var sum = 0L
        var count = 0
        var minL = 255
        var maxL = 0
        for (r in 0 until rows) {
            val y = if (rows == 1) yStart else yStart + (yEnd - yStart) * r / (rows - 1)
            for (c in 0 until cols) {
                val x = if (cols == 1) xStart else xStart + (xEnd - xStart) * c / (cols - 1)
                val px = bitmap.getPixel(x, y)
                val luma = (77 * Color.red(px) + 150 * Color.green(px) + 29 * Color.blue(px)) shr 8
                sum += luma
                minL = min(minL, luma)
                maxL = max(maxL, luma)
                count++
            }
        }
        val mean = if (count > 0) sum.toFloat() / count else 0f
        return Stats(mean, maxL, (maxL - minL).coerceAtLeast(0))
    }

    /** True when the frame is effectively pure black / uninitialized blank output. */
    fun isMostlyBlack(bitmap: Bitmap?): Boolean {
        if (bitmap == null || bitmap.isRecycled || bitmap.width <= 1 || bitmap.height <= 1) return true
        val stats = analyze(bitmap)
        return isMostlyBlackStats(stats)
    }

    internal fun isMostlyBlackStats(stats: Stats): Boolean {
        return stats.meanLuma < 10.5f && stats.peakLuma < 26 && stats.range < 18
    }
}
