package com.gaorfan.gplayerpromax

import android.animation.TimeInterpolator
import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.PathInterpolator
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Physics-based damped harmonic spring curves and scroll-safe tactile interaction helpers.
 * Runs natively on Choreographer frames at 60/90/120Hz.
 */
internal object SpringMotion {

    /** Smooth iOS/HyperOS-style emphasized ease-out curve for overlays and sheets. */
    val FLUID_OUT: TimeInterpolator = PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f)

    /** Snappy ease-in for disappearing chrome. */
    val FLUID_IN: TimeInterpolator = PathInterpolator(0.4f, 0.0f, 1.0f, 1.0f)

    /** Critically-damped smooth curve for structural transitions (zero chaotic wobble). */
    val FLUID_STANDARD: TimeInterpolator = PathInterpolator(0.2f, 0.9f, 0.25f, 1.0f)

    /** Subtle spring curve with controlled settle for buttons and pills. */
    val SPRING_SNAPPY: TimeInterpolator = DampedSpringInterpolator(dampingRatio = 0.80f, omega = 14.5f)

    /** Gentle luxury spring curve for floating sheets. */
    val SPRING_GENTLE: TimeInterpolator = DampedSpringInterpolator(dampingRatio = 0.88f, omega = 12.0f)

    class DampedSpringInterpolator(
        private val dampingRatio: Float = 0.80f,
        private val omega: Float = 13.5f
    ) : TimeInterpolator {
        override fun getInterpolation(t: Float): Float {
            if (t <= 0f) return 0f
            if (t >= 1f) return 1f
            val zeta = dampingRatio.coerceIn(0.15f, 0.99f)
            val wd = omega * sqrt(1f - zeta * zeta)
            val decay = exp(-zeta * omega * t)
            return 1f - decay * (cos(wd * t) + (zeta * omega / wd) * sin(wd * t))
        }
    }

    /**
     * Attaches immediate tactile press-scale feedback for standalone buttons (non-scrolling).
     */
    @SuppressLint("ClickableViewAccessibility")
    fun attachSpringPress(view: View, pressedScale: Float = 0.94f) {
        view.setOnTouchListener { target, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    target.animate().cancel()
                    target.animate()
                        .scaleX(pressedScale)
                        .scaleY(pressedScale)
                        .setDuration(85L)
                        .setInterpolator(FLUID_OUT)
                        .start()
                }
                MotionEvent.ACTION_UP -> {
                    target.animate().cancel()
                    target.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(220L)
                        .setInterpolator(SPRING_SNAPPY)
                        .start()
                }
                MotionEvent.ACTION_CANCEL -> {
                    target.animate().cancel()
                    target.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(140L)
                        .setInterpolator(FLUID_OUT)
                        .start()
                }
            }
            false
        }
    }

    /**
     * Scroll-safe card press feedback for RecyclerView items (modeled after iOS delaysContentTouches):
     * - Waits 75ms before depressing so fast vertical drags NEVER shrink or wobble scrolling cards.
     * - Cancels immediately on finger movement > touchSlop or RecyclerView touch interception.
     * - Never uses underdamped bounce on ACTION_CANCEL, preventing scroll-jank flicker.
     */
    @SuppressLint("ClickableViewAccessibility")
    fun attachCardPress(view: View, pressedScale: Float = 0.975f) {
        val touchSlop = ViewConfiguration.get(view.context).scaledTouchSlop.toFloat()
        var downX = 0f
        var downY = 0f
        var depressed = false
        var pendingDepress: Runnable? = null

        fun cancelPending(target: View) {
            pendingDepress?.let { target.removeCallbacks(it) }
            pendingDepress = null
        }

        fun restore(target: View, crisp: Boolean) {
            cancelPending(target)
            if (!depressed && target.scaleX == 1f && target.scaleY == 1f) return
            depressed = false
            target.animate().cancel()
            target.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(if (crisp) 180L else 110L)
                .setInterpolator(FLUID_OUT)
                .start()
        }

        view.setOnTouchListener { target, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    depressed = false
                    cancelPending(target)
                    val task = Runnable {
                        depressed = true
                        target.animate().cancel()
                        target.animate()
                            .scaleX(pressedScale)
                            .scaleY(pressedScale)
                            .setDuration(90L)
                            .setInterpolator(FLUID_OUT)
                            .start()
                    }
                    pendingDepress = task
                    target.postDelayed(task, 75L)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(event.x - downX) > touchSlop || abs(event.y - downY) > touchSlop) {
                        restore(target, crisp = false)
                    }
                }
                MotionEvent.ACTION_UP -> restore(target, crisp = true)
                MotionEvent.ACTION_CANCEL -> restore(target, crisp = false)
            }
            false
        }
    }

    /** Resets any in-flight view transform cleanly (safe for RecyclerView ViewHolder recycling). */
    fun resetTransform(view: View) {
        view.animate().cancel()
        if (view.alpha != 1f) view.alpha = 1f
        if (view.scaleX != 1f) view.scaleX = 1f
        if (view.scaleY != 1f) view.scaleY = 1f
        if (view.translationX != 0f) view.translationX = 0f
        if (view.translationY != 0f) view.translationY = 0f
    }

    /** Animates a control panel into visibility with fade + gentle vertical translation. */
    fun animateShow(view: View, fromTranslationYDp: Float = 0f, durationMs: Long = 220L) {
        val density = view.resources.displayMetrics.density
        view.animate().cancel()
        if (view.visibility != View.VISIBLE) {
            view.alpha = 0f
            view.translationY = fromTranslationYDp * density
            view.visibility = View.VISIBLE
        }
        view.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(durationMs)
            .setInterpolator(FLUID_OUT)
            .withEndAction(null)
            .start()
    }

    /** Animates a control panel out of visibility cleanly. */
    fun animateHide(view: View, toTranslationYDp: Float = 0f, durationMs: Long = 170L, gone: Boolean = true) {
        if (view.visibility != View.VISIBLE) return
        val density = view.resources.displayMetrics.density
        view.animate().cancel()
        view.animate()
            .alpha(0f)
            .translationY(toTranslationYDp * density)
            .setDuration(durationMs)
            .setInterpolator(FLUID_IN)
            .withEndAction {
                view.visibility = if (gone) View.GONE else View.INVISIBLE
                view.alpha = 1f
                view.translationY = 0f
            }
            .start()
    }
}
