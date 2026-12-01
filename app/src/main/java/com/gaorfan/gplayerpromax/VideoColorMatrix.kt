package com.gaorfan.gplayerpromax

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.view.View

/**
 * Hardware-accelerated GPU ColorMatrix presets for GPlayer Pro Max V6.0.
 * Tailored for flagship OLED displays (including Xiaomi 17 Pro Max Real-RGB M10 panel).
 */
internal object VideoColorMatrix {

    fun buildMatrix(filterIndex: Int): ColorMatrix? = when (filterIndex) {
        1 -> { // OLED 鲜艳增强 (Vibrant OLED Cinema)
            val sat = ColorMatrix().apply { setSaturation(1.24f) }
            val contrast = contrastMatrix(1.07f, -4f)
            sat.postConcat(contrast)
            sat
        }
        2 -> { // 深夜暖光护眼 (Warm Eye-Care Night)
            ColorMatrix(
                floatArrayOf(
                    1.04f, 0f, 0f, 0f, 6f,
                    0f, 0.96f, 0f, 0f, 0f,
                    0f, 0f, 0.78f, 0f, -4f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }
        3 -> { // 暗部通透影院 (Shadow Lift & Clarity)
            contrastMatrix(1.10f, 12f)
        }
        4 -> { // 复古电影胶片 (Vintage Cinema Film)
            val sat = ColorMatrix().apply { setSaturation(0.86f) }
            val tone = ColorMatrix(
                floatArrayOf(
                    1.08f, 0.04f, 0f, 0f, 4f,
                    0.02f, 1.01f, 0.02f, 0f, 2f,
                    0f, 0.03f, 0.90f, 0f, 6f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            sat.postConcat(tone)
            sat
        }
        5 -> { // 黑白艺术电影 (Silver Gelatin Monochrome)
            val gray = ColorMatrix().apply { setSaturation(0f) }
            val contrast = contrastMatrix(1.18f, -8f)
            gray.postConcat(contrast)
            gray
        }
        else -> null
    }

    private fun contrastMatrix(scale: Float, brightnessOffset: Float): ColorMatrix {
        val translate = (-0.5f * scale + 0.5f) * 255f + brightnessOffset
        return ColorMatrix(
            floatArrayOf(
                scale, 0f, 0f, 0f, translate,
                0f, scale, 0f, 0f, translate,
                0f, 0f, scale, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }

    fun applyToView(view: View, filterIndex: Int) {
        val matrix = buildMatrix(filterIndex)
        if (matrix == null) {
            view.setLayerType(View.LAYER_TYPE_NONE, null)
        } else {
            val paint = Paint().apply {
                colorFilter = ColorMatrixColorFilter(matrix)
            }
            view.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
        }
    }
}
