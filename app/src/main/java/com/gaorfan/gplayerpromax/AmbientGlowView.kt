package com.gaorfan.gplayerpromax

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/**
 * Cinema Ambient Glow (Ambilight / YouTube Ambient Mode) for GPlayer Pro Max V5.0.
 * Samples low-res dominant colors from the active video TextureView and radiates a subtle,
 * temporally smoothed halo into letterbox/pillarbox margins on OLED screens.
 */
class AmbientGlowView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var topR = 24f
    private var topG = 32f
    private var topB = 48f
    private var bottomR = 24f
    private var bottomG = 32f
    private var bottomB = 48f
    private var glowEnabled = false

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun setGlowEnabled(enabled: Boolean) {
        if (glowEnabled == enabled) return
        glowEnabled = enabled
        visibility = if (enabled) VISIBLE else GONE
        invalidate()
    }

    /** Samples a tiny bitmap (e.g. 24x14) and smoothly blends top & bottom aura colors. */
    fun updateFromSample(sample: Bitmap) {
        if (!glowEnabled || sample.width <= 0 || sample.height <= 0) return
        val w = sample.width
        val h = sample.height
        val pixels = IntArray(w * h)
        sample.getPixels(pixels, 0, w, 0, 0, w, h)

        var tR = 0L; var tG = 0L; var tB = 0L; var tCount = 0
        var bR = 0L; var bG = 0L; var bB = 0L; var bCount = 0
        val mid = h / 2
        for (y in 0 until h) {
            for (x in 0 until w) {
                val c = pixels[y * w + x]
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                if (y < mid) {
                    tR += r; tG += g; tB += b; tCount++
                } else {
                    bR += r; bG += g; bB += b; bCount++
                }
            }
        }
        if (tCount > 0) {
            val alpha = 0.22f
            topR += ((tR / tCount) - topR) * alpha
            topG += ((tG / tCount) - topG) * alpha
            topB += ((tB / tCount) - topB) * alpha
        }
        if (bCount > 0) {
            val alpha = 0.22f
            bottomR += ((bR / bCount) - bottomR) * alpha
            bottomG += ((bG / bCount) - bottomG) * alpha
            bottomB += ((bB / bCount) - bottomB) * alpha
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (!glowEnabled) return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val topColor = Color.argb(122, topR.toInt().coerceIn(0, 255), topG.toInt().coerceIn(0, 255), topB.toInt().coerceIn(0, 255))
        val bottomColor = Color.argb(122, bottomR.toInt().coerceIn(0, 255), bottomG.toInt().coerceIn(0, 255), bottomB.toInt().coerceIn(0, 255))
        val radius = maxOf(w, h) * 0.72f

        paint.shader = RadialGradient(
            w * 0.5f, h * 0.18f, radius,
            intArrayOf(topColor, Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)

        paint.shader = RadialGradient(
            w * 0.5f, h * 0.82f, radius,
            intArrayOf(bottomColor, Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
    }
}
