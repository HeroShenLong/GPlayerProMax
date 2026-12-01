package com.gaorfan.gplayerpromax

import android.content.Context
import android.util.AttributeSet
import android.widget.FrameLayout
import kotlin.math.roundToInt

/** Sizes thumbnails from their measured column width, including margins and insets. */
class ThumbnailFrame @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {
    var heightRatio = 9f / 16f
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY || width == 0) {
            heightMeasureSpec
        } else {
            val desired = (width * heightRatio).roundToInt()
            MeasureSpec.makeMeasureSpec(resolveSize(desired, heightMeasureSpec), MeasureSpec.EXACTLY)
        }
        super.onMeasure(widthMeasureSpec, height)
    }
}
