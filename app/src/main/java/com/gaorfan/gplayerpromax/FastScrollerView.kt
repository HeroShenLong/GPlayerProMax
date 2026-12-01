package com.gaorfan.gplayerpromax

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.recyclerview.widget.RecyclerView
import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlin.math.roundToInt

/** The overlay is laid out inside the list; all header touches bypass this view. */
class FastScrollerView(context: Context, private val recycler: RecyclerView) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val track = RectF()
    private val thumb = RectF()
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val thumbColor = ContextCompat.getColor(context, R.color.native_ink_secondary)
    private val activeThumbColor = ContextCompat.getColor(context, R.color.native_amber)
    private val trackColor = ContextCompat.getColor(context, R.color.native_hairline)
    private val labelColor = ContextCompat.getColor(context, R.color.native_ink)
    private val bubbleColor = ContextCompat.getColor(context, R.color.native_well)
    private var interactive = true
    private var pointerId = MotionEvent.INVALID_POINTER_ID
    private var downY = 0f
    private var thumbOffset = 0f
    private var dragging = false
    private var trackTopInset = 0f
    private var trackBottomInset = 0f

    fun setVerticalInsets(topPx: Int, bottomPx: Int) {
        val top = topPx.toFloat().coerceAtLeast(0f)
        val bottom = bottomPx.toFloat().coerceAtLeast(0f)
        if (trackTopInset != top || trackBottomInset != bottom) {
            trackTopInset = top
            trackBottomInset = bottom
            invalidate()
        }
    }

    private val scrollListener = object : RecyclerView.OnScrollListener() {
        override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
            invalidate()
        }
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        recycler.addOnScrollListener(scrollListener)
    }

    override fun onDetachedFromWindow() {
        recycler.removeOnScrollListener(scrollListener)
        endDrag()
        super.onDetachedFromWindow()
    }

    fun setMode(visible: Boolean, draggable: Boolean) {
        interactive = draggable
        if (!visible || !draggable) endDrag()
        visibility = if (visible) VISIBLE else GONE
        invalidate()
    }

    private fun updateBounds(): Boolean {
        if (recycler.visibility != VISIBLE || height < dp(50f)) return false
        val extent = recycler.computeVerticalScrollExtent()
        val range = recycler.computeVerticalScrollRange()
        if (extent <= 0 || range <= extent) return false
        val x = width - dp(5f)
        val topEdge = (trackTopInset + dp(8f)).coerceAtMost(height - dp(60f))
        val bottomEdge = (height - trackBottomInset - dp(8f)).coerceAtLeast(topEdge + dp(40f))
        track.set(x - dp(1f), topEdge, x + dp(1f), bottomEdge)
        val sliderHeight = (track.height() * extent / range).coerceIn(dp(30f), track.height())
        val progress = recycler.computeVerticalScrollOffset().toFloat() / (range - extent)
        val top = track.top + (track.height() - sliderHeight) * progress.coerceIn(0f, 1f)
        val halfWidth = dp(if (dragging) 4f else 2.5f)
        thumb.set(x - halfWidth, top, x + halfWidth, top + sliderHeight)
        return true
    }

    override fun onDraw(canvas: Canvas) {
        if (!updateBounds()) return
        paint.color = trackColor
        paint.alpha = 115
        canvas.drawRoundRect(track, dp(2f), dp(2f), paint)
        paint.color = if (dragging) activeThumbColor else thumbColor
        paint.alpha = if (dragging) 240 else 120
        canvas.drawRoundRect(thumb, dp(4f), dp(4f), paint)
        if (dragging) {
            val rect = RectF(width - dp(68f), (thumb.centerY() - dp(16f)).coerceIn(0f, height - dp(32f)),
                width - dp(17f), 0f)
            rect.bottom = rect.top + dp(32f)
            paint.color = bubbleColor
            canvas.drawRoundRect(rect, dp(12f), dp(12f), paint)
            paint.color = labelColor
            paint.textSize = dp(12f)
            paint.textAlign = Paint.Align.CENTER
            val fraction = (thumb.top - track.top) / (track.height() - thumb.height()).coerceAtLeast(1f)
            canvas.drawText("${(fraction * 100).roundToInt().coerceIn(0, 100)}%", rect.centerX(),
                rect.centerY() - (paint.ascent() + paint.descent()) / 2f, paint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!interactive) return false
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            if (!updateBounds() || !isFastScrollThumbHit(
                    event.x, event.y, thumb.left, thumb.top, thumb.right, thumb.bottom, resources.displayMetrics.density
                )
            ) return false
            pointerId = event.getPointerId(0)
            downY = event.y
            thumbOffset = (downY - thumb.top).coerceIn(0f, thumb.height())
            return true
        }
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            val handled = pointerId != MotionEvent.INVALID_POINTER_ID
            endDrag()
            return handled
        }
        val pointer = event.findPointerIndex(pointerId)
        if (pointer < 0) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val y = event.getY(pointer)
                if (!dragging && abs(y - downY) > touchSlop) {
                    dragging = true
                    recycler.stopScroll()
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                if (dragging) scrollTo(y)
            }
            MotionEvent.ACTION_POINTER_UP -> if (event.actionIndex == pointer) endDrag()
        }
        return true
    }

    private fun scrollTo(y: Float) {
        if (!updateBounds()) return
        val progress = fastScrollFraction(y, thumbOffset, track.top, track.height() - thumb.height())
        val maxOffset = recycler.computeVerticalScrollRange() - recycler.computeVerticalScrollExtent()
        recycler.scrollBy(0, (maxOffset * progress).roundToInt() - recycler.computeVerticalScrollOffset())
        invalidate()
    }

    private fun endDrag() {
        pointerId = MotionEvent.INVALID_POINTER_ID
        if (dragging) parent?.requestDisallowInterceptTouchEvent(false)
        dragging = false
        invalidate()
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}
