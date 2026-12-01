package com.gaorfan.gplayerpromax

import android.content.res.Configuration
import android.graphics.Outline
import android.view.View
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import kotlin.math.max
import kotlin.math.min

/**
 * V6.3 Choreographed 120Hz Cinema Rotation & Resize Animator for PlayerActivity.
 *
 * Works seamlessly on top of PlayerView's live GPU `TextureView` (video never pauses,
 * never blacks out, and keeps rendering at 60fps throughout the transition!):
 * 1. Pre-rotation lift: smoothly fades HUD and gently tucks viewport with rounded cinema
 *    corners before committing `requestedOrientation`.
 * 2. Post-rotation 120Hz Spring morph: intercepts the first pre-draw frame after orientation
 *    flip, computes geometric aspect continuity + subtle kinetic tilt, and springs live video
 *    into the new full-screen cinema stage while gliding HUD chrome back in with staggered timing.
 */
internal class CinemaRotationAnimator(private val root: View) {

    private var lastOrientation: Int = Configuration.ORIENTATION_UNDEFINED
    private var lastWidthPx: Int = 0
    private var lastHeightPx: Int = 0
    private var pendingButtonToggle: Boolean = false
    private var pendingGoingLandscape: Boolean = true

    private var morphSpring: SpringAnimation? = null
    private var preDrawListener: ViewTreeObserver.OnPreDrawListener? = null
    private var cornerRadiusPx: Float = 0f
    private var activeStageView: View? = null
    private var savedOutlineProvider: ViewOutlineProvider? = null
    private var savedClipToOutline: Boolean = false

    private val roundedStageOutline = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, cornerRadiusPx.coerceAtLeast(0f))
        }
    }

    fun captureCurrentState(orientation: Int, widthPx: Int, heightPx: Int) {
        lastOrientation = orientation
        if (widthPx > 0 && heightPx > 0) {
            lastWidthPx = widthPx
            lastHeightPx = heightPx
        }
    }

    /**
     * Phase 1 (Button-triggered Portrait <-> Landscape):
     * Softly fades HUD chrome and lifts/tucks the live video viewport for 85ms,
     * then commits the orientation change cleanly.
     */
    fun beginToggleTransition(
        goingLandscape: Boolean,
        stageView: View,
        hudViews: List<View?>,
        enabled: Boolean,
        onCommitOrientation: () -> Unit
    ) {
        cancel()
        pendingGoingLandscape = goingLandscape
        pendingButtonToggle = true
        captureCurrentState(
            root.resources.configuration.orientation,
            root.width.takeIf { it > 0 } ?: root.resources.displayMetrics.widthPixels,
            root.height.takeIf { it > 0 } ?: root.resources.displayMetrics.heightPixels
        )
        if (!enabled) {
            onCommitOrientation()
            return
        }

        val density = root.resources.displayMetrics.density
        hudViews.filterNotNull().forEach { hud ->
            if (hud.visibility == View.VISIBLE) {
                hud.animate().cancel()
                hud.animate().alpha(0f).setDuration(80L).start()
            }
        }

        attachRoundedStage(stageView, radiusPx = 18f * density)
        stageView.animate().cancel()
        stageView.pivotX = stageView.width / 2f
        stageView.pivotY = stageView.height / 2f
        stageView.animate()
            .scaleX(0.93f)
            .scaleY(0.93f)
            .rotation(if (goingLandscape) 5f else -5f)
            .setDuration(85L)
            .setInterpolator(SpringMotion.FLUID_IN)
            .withEndAction { onCommitOrientation() }
            .start()
    }

    /**
     * Phase 2 (Runs automatically on `onConfigurationChanged` for BOTH button tap & sensor rotation):
     * Intercepts the very first frame of the newly rotated window and drives a silky 120Hz Spring
     * morph of the live playing video into full screen + staggered Liquid-Glass HUD reveal.
     */
    fun onOrientationChanged(
        newOrientation: Int,
        stageView: View,
        topHud: View?,
        topRightHud: View?,
        bottomHud: View?,
        lockHud: View?,
        enabled: Boolean
    ) {
        val prevOrientation = lastOrientation
        val prevW = lastWidthPx
        val prevH = lastHeightPx
        val fromButton = pendingButtonToggle
        pendingButtonToggle = false

        val isLandscapeNow = newOrientation == Configuration.ORIENTATION_LANDSCAPE
        val orientationFlipped = prevOrientation != Configuration.ORIENTATION_UNDEFINED && prevOrientation != newOrientation
        if (!enabled || (!orientationFlipped && !fromButton)) {
            resetStage(stageView)
            captureCurrentState(
                newOrientation,
                root.resources.displayMetrics.widthPixels,
                root.resources.displayMetrics.heightPixels
            )
            return
        }

        cancel()
        val density = root.resources.displayMetrics.density
        val startRadius = 24f * density
        val startRotation = computeStartTiltDegrees(goingLandscape = isLandscapeNow, fromButton = fromButton)

        // Pre-hide HUD cleanly before first pre-draw so there's zero single-frame layout jump
        val huds = listOfNotNull(topHud, topRightHud, bottomHud, lockHud).filter { it.visibility == View.VISIBLE }
        huds.forEach { it.alpha = 0f }

        val listener = ViewTreeObserver.OnPreDrawListener {
            detachPreDraw()
            val newW = root.width.takeIf { it > 0 } ?: root.resources.displayMetrics.widthPixels
            val newH = root.height.takeIf { it > 0 } ?: root.resources.displayMetrics.heightPixels
            val startScale = computeContinuityScale(prevW, prevH, newW, newH)
            captureCurrentState(newOrientation, newW, newH)

            attachRoundedStage(stageView, radiusPx = startRadius)
            stageView.pivotX = stageView.width / 2f
            stageView.pivotY = stageView.height / 2f
            stageView.scaleX = startScale
            stageView.scaleY = startScale
            stageView.rotation = startRotation

            val holder = FloatValueHolder(0f)
            morphSpring = SpringAnimation(holder).apply {
                spring = SpringForce(1000f).apply {
                    stiffness = 320f
                    dampingRatio = 0.85f
                }
                minimumVisibleChange = 0.5f
                addUpdateListener { _, value, _ ->
                    val p = (value / 1000f).coerceIn(0f, 1.15f)
                    val clamped = p.coerceIn(0f, 1f)
                    val s = startScale + (1f - startScale) * p
                    stageView.scaleX = s
                    stageView.scaleY = s
                    stageView.rotation = startRotation * (1f - p)
                    cornerRadiusPx = startRadius * (1f - clamped)
                    stageView.invalidateOutline()
                }
                addEndListener { anim, _, _, _ ->
                    if (morphSpring === anim) {
                        morphSpring = null
                        resetStage(stageView)
                    }
                }
                start()
            }

            // Staggered Liquid-Glass HUD glide-in after viewport starts opening
            animateHudGlide(topHud, fromY = -16f * density, delayMs = 70L)
            animateHudGlide(topRightHud, fromY = -12f * density, delayMs = 95L)
            animateHudGlide(lockHud, fromY = -10f * density, delayMs = 110L)
            animateHudGlide(bottomHud, fromY = 20f * density, delayMs = 85L)
            true
        }
        preDrawListener = listener
        root.viewTreeObserver.addOnPreDrawListener(listener)
    }

    /** Crisp micro-spring pulse when cycling video aspect ratio (Fit / Zoom / Fill). */
    fun pulseResize(stageView: View, enabled: Boolean) {
        if (!enabled) return
        stageView.animate().cancel()
        stageView.scaleX = 0.965f
        stageView.scaleY = 0.965f
        stageView.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(230L)
            .setInterpolator(SpringMotion.SPRING_SNAPPY)
            .start()
    }

    fun cancel() {
        detachPreDraw()
        morphSpring?.cancel()
        morphSpring = null
        activeStageView?.let(::resetStage)
    }

    private fun animateHudGlide(view: View?, fromY: Float, delayMs: Long) {
        if (view == null || view.visibility != View.VISIBLE) return
        view.animate().cancel()
        view.alpha = 0f
        view.translationY = fromY
        view.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(delayMs)
            .setDuration(240L)
            .setInterpolator(SpringMotion.FLUID_OUT)
            .start()
    }

    private fun attachRoundedStage(stageView: View, radiusPx: Float) {
        if (activeStageView !== stageView) {
            activeStageView?.let(::resetStage)
            activeStageView = stageView
            savedOutlineProvider = stageView.outlineProvider
            savedClipToOutline = stageView.clipToOutline
        }
        cornerRadiusPx = radiusPx
        stageView.outlineProvider = roundedStageOutline
        stageView.clipToOutline = true
        stageView.invalidateOutline()
    }

    private fun resetStage(stageView: View) {
        stageView.animate().cancel()
        stageView.scaleX = 1f
        stageView.scaleY = 1f
        stageView.rotation = 0f
        if (activeStageView === stageView) {
            stageView.outlineProvider = savedOutlineProvider
            stageView.clipToOutline = savedClipToOutline
            activeStageView = null
            savedOutlineProvider = null
            cornerRadiusPx = 0f
        }
    }

    private fun detachPreDraw() {
        preDrawListener?.let {
            if (root.viewTreeObserver.isAlive) root.viewTreeObserver.removeOnPreDrawListener(it)
        }
        preDrawListener = null
    }

    companion object {
        internal fun computeContinuityScale(prevW: Int, prevH: Int, newW: Int, newH: Int): Float {
            if (prevW <= 0 || prevH <= 0 || newW <= 0 || newH <= 0) return 0.78f
            val prevMin = min(prevW, prevH).toFloat()
            val newMax = max(newW, newH).toFloat()
            return (prevMin / newMax + 0.24f).coerceIn(0.68f, 0.90f)
        }

        internal fun computeStartTiltDegrees(goingLandscape: Boolean, fromButton: Boolean): Float {
            val magnitude = if (fromButton) 20f else 15f
            return if (goingLandscape) -magnitude else magnitude
        }
    }
}
