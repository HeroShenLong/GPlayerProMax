package com.gaorfan.gplayerpromax

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import kotlin.math.max

/**
 * Single-row Title + Inline Count layout.
 * Always measures the trailing count view first so multi-digit counts (e.g. "15", "128")
 * NEVER wrap vertically, then grants the title view exact remaining width to ellipsize cleanly
 * while hugging tightly next to short titles.
 */
class TitleCountLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : ViewGroup(context, attrs) {

    private val gapPx = (6f * resources.displayMetrics.density).toInt()
    private val endGapPx = (8f * resources.displayMetrics.density).toInt()
    private val countBaselineLiftPx = (2f * resources.displayMetrics.density).toInt()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val maxWidth = MeasureSpec.getSize(widthMeasureSpec)
        val title = getChildAt(0)
        val count = if (childCount > 1) getChildAt(1) else null

        var countW = 0
        var countH = 0
        if (count != null && count.visibility != View.GONE) {
            count.measure(
                MeasureSpec.makeMeasureSpec(maxWidth, MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            )
            countW = count.measuredWidth
            countH = count.measuredHeight
        }

        val reserved = if (countW > 0) countW + gapPx + endGapPx else endGapPx
        val titleMaxW = (maxWidth - reserved).coerceAtLeast(0)
        var titleW = 0
        var titleH = 0
        if (title != null && title.visibility != View.GONE) {
            title.measure(
                MeasureSpec.makeMeasureSpec(titleMaxW, MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            )
            titleW = title.measuredWidth
            titleH = title.measuredHeight
        }

        val desiredW = titleW + if (countW > 0) gapPx + countW else 0
        val finalW = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) {
            maxWidth
        } else {
            minOf(desiredW, maxWidth)
        }
        val finalH = max(titleH, countH)
        setMeasuredDimension(finalW, resolveSize(finalH, heightMeasureSpec))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val h = b - t
        val title = getChildAt(0)
        val count = if (childCount > 1) getChildAt(1) else null

        var cursorX = 0
        if (title != null && title.visibility != View.GONE) {
            val top = (h - title.measuredHeight) / 2
            title.layout(0, top, title.measuredWidth, top + title.measuredHeight)
            cursorX = title.measuredWidth
        }
        if (count != null && count.visibility != View.GONE) {
            val left = cursorX + gapPx
            val bottom = (h - countBaselineLiftPx).coerceAtLeast(count.measuredHeight)
            val top = (bottom - count.measuredHeight).coerceAtLeast(0)
            count.layout(left, top, left + count.measuredWidth, top + count.measuredHeight)
        }
    }
}
