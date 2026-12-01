package com.gaorfan.gplayerpromax

import android.graphics.drawable.Drawable
import android.view.View
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure geometry logic for collapsing header scroll physics (unit-testable).
 */
internal object HeaderScrollGeometry {
    /**
     * Computes the next header translationY in [-collapsibleHeight, 0] given a scroll delta [dy].
     * When near the very top of the list ([totalScrollOffset] < [collapsibleHeight]),
     * locks the header 1:1 with the top of the list so no dead gap ever opens above row 0.
     */
    fun nextTranslationY(
        currentTranslationY: Float,
        dy: Int,
        totalScrollOffset: Int,
        collapsibleHeight: Float
    ): Float {
        if (collapsibleHeight <= 1f) return 0f
        if (totalScrollOffset <= 0) return 0f
        val proposed = (currentTranslationY - dy).coerceIn(-collapsibleHeight, 0f)
        // Never tuck further than the list has actually scrolled away from top.
        val minAllowed = -totalScrollOffset.toFloat().coerceAtMost(collapsibleHeight)
        return proposed.coerceAtLeast(minAllowed)
    }

    /** Computes backdrop opacity (0 at top of list, smoothly 1 once scrolled > thresholdPx). */
    fun backdropAlpha(totalScrollOffset: Int, thresholdPx: Float): Float {
        if (thresholdPx <= 0f) return if (totalScrollOffset > 0) 1f else 0f
        return (totalScrollOffset / thresholdPx).coerceIn(0f, 1f)
    }

    /** Computes top status-bar scrim opacity as the header slides away. */
    fun statusBarScrimAlpha(translationY: Float, collapsibleHeight: Float): Float {
        if (collapsibleHeight <= 1f) return 0f
        return (-translationY / collapsibleHeight).coerceIn(0f, 1f)
    }

    /** Decides the snap target when touch scrolling settles mid-transition. */
    fun snapTarget(translationY: Float, collapsibleHeight: Float, totalScrollOffset: Int): Float? {
        if (collapsibleHeight <= 1f) return null
        if (totalScrollOffset < collapsibleHeight * 0.95f) return null
        if (abs(translationY) < 1f || abs(translationY + collapsibleHeight) < 1f) return null
        val visibleFraction = 1f + (translationY / collapsibleHeight)
        return if (visibleFraction >= 0.45f) 0f else -collapsibleHeight
    }
}

/**
 * Pure-GPU 120Hz collapsing top chrome controller for MainActivity.
 *
 * - Scrolls the entire top chrome (app bar + search + section bar) smoothly up off-screen
 *   as the user browses down, unlocking a 100% edge-to-edge full-screen poster wall.
 * - Glides smoothly back down the instant the user scrolls upward, with a clean solid-tinted
 *   header backdrop so thumbnails underneath never clash with header text.
 * - Never calls requestLayout() during scroll; uses exclusively GPU translationY + alpha
 *   and critically-damped AndroidX SpringAnimation for touch-release settling.
 */
internal class HomeHeaderScrollController(
    private val headerView: View,
    private val headerBackdropDrawable: Drawable?,
    private val statusBarScrim: View,
    private val recycler: RecyclerView,
    private val onVisibleHeaderBottomChanged: (Int) -> Unit = {}
) {
    private val density = headerView.resources.displayMetrics.density
    private var currentTranslationY = 0f
    private var currentBackdropAlpha = 0f
    private var snapSpring: SpringAnimation? = null
    private var enabled = true

    private val scrollListener = object : RecyclerView.OnScrollListener() {
        override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
            if (!enabled || headerView.visibility != View.VISIBLE) return
            val collapsible = collapsibleHeight()
            if (collapsible <= 1f) return
            if (dy != 0) cancelSnap()
            val offset = recyclerView.computeVerticalScrollOffset().coerceAtLeast(0)
            val next = HeaderScrollGeometry.nextTranslationY(
                currentTranslationY = currentTranslationY,
                dy = dy,
                totalScrollOffset = offset,
                collapsibleHeight = collapsible
            )
            applyState(next, offset, collapsible)
        }

        override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
            if (!enabled || headerView.visibility != View.VISIBLE) return
            if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                val collapsible = collapsibleHeight()
                val offset = recyclerView.computeVerticalScrollOffset().coerceAtLeast(0)
                val target = HeaderScrollGeometry.snapTarget(currentTranslationY, collapsible, offset)
                if (target != null) animateTo(target)
            } else if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
                cancelSnap()
            }
        }
    }

    fun attach() {
        headerBackdropDrawable?.alpha = 0
        recycler.addOnScrollListener(scrollListener)
    }

    fun detach() {
        cancelSnap()
        recycler.removeOnScrollListener(scrollListener)
    }

    fun setEnabled(active: Boolean) {
        enabled = active
        if (!active) {
            cancelSnap()
            applyState(0f, 0, collapsibleHeight())
        }
    }

    fun resetExpanded(animate: Boolean = false) {
        cancelSnap()
        val collapsible = collapsibleHeight()
        val offset = recycler.computeVerticalScrollOffset().coerceAtLeast(0)
        if (!animate || abs(currentTranslationY) < 2f) {
            applyState(0f, offset, collapsible)
        } else {
            animateTo(0f)
        }
    }

    fun syncForScrollOffset() {
        val collapsible = collapsibleHeight()
        val offset = recycler.computeVerticalScrollOffset().coerceAtLeast(0)
        val clamped = currentTranslationY.coerceIn(-offset.toFloat().coerceAtMost(collapsible), 0f)
        applyState(clamped, offset, collapsible)
    }

    fun currentOffsetY(): Float = currentTranslationY

    fun currentBackdropAlpha(): Float = currentBackdropAlpha

    private fun collapsibleHeight(): Float = headerView.height.toFloat().coerceAtLeast(0f)

    private fun applyState(translationY: Float, scrollOffset: Int, collapsible: Float) {
        currentTranslationY = translationY
        headerView.translationY = translationY
        val threshold = 18f * density
        val nextBackdrop = HeaderScrollGeometry.backdropAlpha(scrollOffset, threshold)
        if (abs(nextBackdrop - currentBackdropAlpha) > 0.005f || (nextBackdrop == 0f && currentBackdropAlpha != 0f)) {
            currentBackdropAlpha = nextBackdrop
            headerBackdropDrawable?.alpha = (nextBackdrop * 255f).roundToInt().coerceIn(0, 255)
            headerView.invalidate()
        }
        statusBarScrim.alpha = HeaderScrollGeometry.statusBarScrimAlpha(translationY, collapsible)
        val visibleBottom = (collapsible + translationY).roundToInt().coerceAtLeast(0)
        onVisibleHeaderBottomChanged(visibleBottom)
    }

    private fun animateTo(targetY: Float) {
        cancelSnap()
        val holder = FloatValueHolder(currentTranslationY)
        snapSpring = SpringAnimation(holder).apply {
            spring = SpringForce(targetY).apply {
                stiffness = 620f
                dampingRatio = SpringForce.DAMPING_RATIO_NO_BOUNCY
            }
            addUpdateListener { _, value, _ ->
                val offset = recycler.computeVerticalScrollOffset().coerceAtLeast(0)
                applyState(value, offset, collapsibleHeight())
            }
            start()
        }
    }

    private fun cancelSnap() {
        snapSpring?.cancel()
        snapSpring = null
    }
}
