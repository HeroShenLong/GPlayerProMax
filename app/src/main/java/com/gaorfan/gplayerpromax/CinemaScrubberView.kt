package com.gaorfan.gplayerpromax

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure geometry helpers for CinemaScrubberView, kept package-internal for unit testing.
 */
internal object ScrubberGeometry {
    fun fractionForX(x: Float, trackLeft: Float, trackRight: Float): Float {
        val span = (trackRight - trackLeft).coerceAtLeast(1f)
        return ((x - trackLeft) / span).coerceIn(0f, 1f)
    }

    fun progressForFraction(fraction: Float, max: Int = 1000): Int =
        (fraction.coerceIn(0f, 1f) * max).roundToInt().coerceIn(0, max)

    fun precisionMultiplierForVerticalOffset(dyPx: Float, density: Float): Pair<Float, String> {
        val dp = abs(dyPx) / density.coerceAtLeast(1f)
        return when {
            dp >= 110f -> 0.12f to "极精细 0.12×"
            dp >= 56f -> 0.35f to "精调 0.35×"
            else -> 1.0f to ""
        }
    }
}

/**
 * Flagship Cinema Timeline Scrubber for GPlayer Pro Max V5.0.
 * Features:
 * - Elastic track expansion & glowing thumb pop when touched
 * - Buffered progress track for LAN/PC streaming
 * - Golden bookmark markers directly on the timeline
 * - A-B segment repeat highlighted span directly on the timeline
 * - Infuse-style vertical precision scrubbing (pull finger away vertically for fine seek!)
 */
class CinemaScrubberView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface Listener {
        fun onScrubStart(progress: Int)
        fun onScrubMove(progress: Int, precisionLabel: String)
        fun onScrubEnd(progress: Int)
    }

    var listener: Listener? = null
    var max: Int = 1000
    var progress: Int = 0
        set(value) {
            val clamped = value.coerceIn(0, max)
            if (field != clamped) {
                field = clamped
                invalidate()
            }
        }
    var bufferedProgress: Int = 0
        set(value) {
            val clamped = value.coerceIn(0, max)
            if (field != clamped) {
                field = clamped
                invalidate()
            }
        }
    var isScrubbing: Boolean = false
        private set

    private var bookmarkFractions: List<Float> = emptyList()
    private var segmentStartFraction: Float? = null
    private var segmentEndFraction: Float? = null

    private var expandFraction = 0f
    private var expandAnimator: ValueAnimator? = null
    private var lastTouchX = 0f
    private var downY = 0f
    private var scrubbedFraction = 0f
    private var currentPrecisionLabel = ""

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bufferedPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bookmarkPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val segmentPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var progressShader: LinearGradient? = null

    private val density = resources.displayMetrics.density
    private val sidePad = 10f * density

    init {
        isClickable = true
        isFocusable = true
        trackPaint.color = 0x48FFFFFF
        bufferedPaint.color = 0x72FFFFFF
        glowPaint.color = 0x55F3B954
        thumbPaint.color = 0xFFFFF8EC.toInt()
        bookmarkPaint.color = 0xFFFFE09A.toInt()
        segmentPaint.color = 0x99F3B954.toInt()
    }

    fun setBookmarks(positionsMs: List<Long>, durationMs: Long) {
        bookmarkFractions = if (durationMs <= 0L) emptyList()
        else positionsMs.map { (it.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) }
        invalidate()
    }

    fun setSegmentRepeat(startMs: Long?, endMs: Long?, durationMs: Long) {
        if (durationMs <= 0L || startMs == null) {
            segmentStartFraction = null
            segmentEndFraction = null
        } else {
            segmentStartFraction = (startMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            segmentEndFraction = endMs?.let { (it.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) }
        }
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0) {
            progressShader = LinearGradient(
                sidePad, 0f, (w - sidePad).coerceAtLeast(sidePad + 1f), 0f,
                intArrayOf(0xFFE0922C.toInt(), 0xFFF5C15C.toInt(), 0xFFFFDDA0.toInt()),
                floatArrayOf(0f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
            progressPaint.shader = progressShader
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= sidePad * 2f || h <= 0f) return

        val left = sidePad
        val right = w - sidePad
        val span = right - left
        val cy = h / 2f

        val trackHeight = (3.5f + 4.0f * expandFraction) * density
        val radius = trackHeight / 2f
        val top = cy - radius
        val bottom = cy + radius

        // Base track
        rect.set(left, top, right, bottom)
        canvas.drawRoundRect(rect, radius, radius, trackPaint)

        // Buffered span
        val bufFrac = (bufferedProgress.toFloat() / max.coerceAtLeast(1)).coerceIn(0f, 1f)
        if (bufFrac > 0f) {
            rect.set(left, top, left + span * bufFrac, bottom)
            canvas.drawRoundRect(rect, radius, radius, bufferedPaint)
        }

        // A-B segment loop highlight
        val segA = segmentStartFraction
        val segB = segmentEndFraction
        if (segA != null) {
            val ax = left + span * segA
            if (segB != null && segB > segA) {
                val bx = left + span * segB
                rect.set(ax, top - 1.5f * density, bx, bottom + 1.5f * density)
                canvas.drawRoundRect(rect, radius + density, radius + density, segmentPaint)
            }
            // Anchor tick for A (and B if set)
            bookmarkPaint.color = 0xFFFFD166.toInt()
            canvas.drawCircle(ax, cy, (3.2f + expandFraction) * density, bookmarkPaint)
            if (segB != null) {
                canvas.drawCircle(left + span * segB, cy, (3.2f + expandFraction) * density, bookmarkPaint)
            }
        }

        // Active amber gradient progress
        val frac = (progress.toFloat() / max.coerceAtLeast(1)).coerceIn(0f, 1f)
        val playheadX = left + span * frac
        if (frac > 0f) {
            rect.set(left, top, playheadX, bottom)
            canvas.drawRoundRect(rect, radius, radius, progressPaint)
        }

        // Bookmark markers
        if (bookmarkFractions.isNotEmpty()) {
            bookmarkPaint.color = 0xFFFFF1C7.toInt()
            val markRadius = (2.2f + 0.9f * expandFraction) * density
            for (mark in bookmarkFractions) {
                val mx = left + span * mark
                canvas.drawCircle(mx, cy, markRadius, bookmarkPaint)
            }
        }

        // Playhead glow halo + crisp thumb
        val haloRadius = (6.5f + 7.5f * expandFraction) * density
        glowPaint.alpha = (55 + (95 * expandFraction).toInt()).coerceIn(0, 255)
        canvas.drawCircle(playheadX, cy, haloRadius, glowPaint)

        val thumbRadius = (4.8f + 3.2f * expandFraction) * density
        canvas.drawCircle(playheadX, cy, thumbRadius, thumbPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return false
        val left = sidePad
        val right = (width - sidePad).coerceAtLeast(left + 1f)
        val span = (right - left).coerceAtLeast(1f)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                isScrubbing = true
                lastTouchX = event.x
                downY = event.y
                scrubbedFraction = ScrubberGeometry.fractionForX(event.x, left, right)
                progress = ScrubberGeometry.progressForFraction(scrubbedFraction, max)
                currentPrecisionLabel = ""
                animateExpand(1f)
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                listener?.onScrubStart(progress)
                listener?.onScrubMove(progress, "")
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (!isScrubbing) return false
                val dx = event.x - lastTouchX
                lastTouchX = event.x
                val (mult, label) = ScrubberGeometry.precisionMultiplierForVerticalOffset(event.y - downY, density)
                if (label != currentPrecisionLabel) {
                    currentPrecisionLabel = label
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                scrubbedFraction = if (mult >= 0.99f) {
                    ScrubberGeometry.fractionForX(event.x, left, right)
                } else {
                    (scrubbedFraction + (dx / span) * mult).coerceIn(0f, 1f)
                }
                progress = ScrubberGeometry.progressForFraction(scrubbedFraction, max)
                listener?.onScrubMove(progress, label)
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!isScrubbing) return false
                isScrubbing = false
                parent?.requestDisallowInterceptTouchEvent(false)
                animateExpand(0f)
                listener?.onScrubEnd(progress)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun animateExpand(target: Float) {
        expandAnimator?.cancel()
        expandAnimator = ValueAnimator.ofFloat(expandFraction, target).apply {
            duration = if (target > expandFraction) 190L else 240L
            interpolator = if (target > expandFraction) SpringMotion.SPRING_SNAPPY else SpringMotion.FLUID_OUT
            addUpdateListener {
                expandFraction = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        expandAnimator?.cancel()
        super.onDetachedFromWindow()
    }
}
