package com.gaorfan.gplayerpromax

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs

/**
 * Flicker-free Liquid Glass Floating Bottom Dock.
 *
 * Uses pure self-contained GPU gradients + specular edge rim + real AndroidX SpringAnimation
 * for the sliding active indicator pill. Deliberately avoids cross-tree RecyclerView.draw()
 * backdrop recording during scroll, eliminating HWUI/Skia RenderNode flicker at 120Hz.
 */
class NativeGlassNavigation @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private val capsule = RectF()
    private val selection = RectF()
    private val outlinePath = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimWidth = resources.getDimension(R.dimen.native_hairline_width)
    private val well = color(R.color.native_well)
    private val activePillFill = color(R.color.native_amber_soft)
    private val activePillRim = color(R.color.native_chip_active_stroke)
    private var glassFill: Shader? = null
    private var specularSheen: Shader? = null
    private var causticSweep: Shader? = null
    private var pillSpecular: Shader? = null
    private var edge: Shader? = null
    private val grainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LiveFrostedGlassSampler.frostGrainShader()
    }
    private var backdropSampler: LiveFrostedGlassSampler? = null
    private var selectedId = View.NO_ID
    private var indicatorLeft = Float.NaN
    private var indicatorWidth = Float.NaN
    private var springLeft: SpringAnimation? = null
    private var springWidth: SpringAnimation? = null

    init {
        setWillNotDraw(false)
        clipChildren = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, view.height / 2f)
                outline.alpha = 0.28f
            }
        }
        clipToOutline = true
        elevation = 12f * resources.displayMetrics.density
    }

    /** Links the sibling poster-wall container (`videoListArea`) for true live frosted glass blur. */
    fun linkBackdrop(backdropSource: View, list: RecyclerView) {
        backdropSampler?.detach()
        backdropSampler = LiveFrostedGlassSampler(
            glassView = this,
            backdropSource = backdropSource,
            downscale = 6f,
            blurRadius = 6,
            onBackdropUpdated = { invalidate() }
        ).also { it.attach(list) }
    }

    fun linkBackdrop(list: RecyclerView) {
        linkBackdrop(list, list)
    }

    fun refreshBackdrop() {
        backdropSampler?.markDirty()
        if (visibility == VISIBLE) invalidate()
    }

    fun setActiveTab(id: Int, animate: Boolean) {
        if (selectedId == id) return
        val previous = findViewById<View>(selectedId)
        val startLeft = if (indicatorLeft.isNaN()) previous?.left?.toFloat() else indicatorLeft
        val startWidth = if (indicatorWidth.isNaN()) previous?.width?.toFloat() else indicatorWidth
        selectedId = id
        cancelSprings()
        val current = findViewById<View>(selectedId)
        if (animate && isLaidOut && isShown && startLeft != null && startWidth != null && current != null) {
            val targetLeft = current.left.toFloat()
            val targetWidth = current.width.toFloat()
            current.animate().cancel()
            current.scaleX = 0.93f
            current.scaleY = 0.93f
            current.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(240L)
                .setInterpolator(SpringMotion.SPRING_SNAPPY)
                .start()

            indicatorLeft = startLeft
            indicatorWidth = startWidth
            springLeft = SpringAnimation(FloatValueHolder(startLeft)).apply {
                spring = SpringForce(targetLeft).apply {
                    stiffness = 560f
                    dampingRatio = 0.84f
                }
                addUpdateListener { _, value, _ ->
                    indicatorLeft = value
                    invalidate()
                }
                start()
            }
            if (abs(targetWidth - startWidth) > 0.5f) {
                springWidth = SpringAnimation(FloatValueHolder(startWidth)).apply {
                    spring = SpringForce(targetWidth).apply {
                        stiffness = 560f
                        dampingRatio = 0.86f
                    }
                    addUpdateListener { _, value, _ ->
                        indicatorWidth = value
                        invalidate()
                    }
                    start()
                }
            } else {
                indicatorWidth = targetWidth
            }
        } else {
            indicatorLeft = Float.NaN
            indicatorWidth = Float.NaN
        }
        invalidate()
    }

    private fun cancelSprings() {
        springLeft?.cancel()
        springWidth?.cancel()
        springLeft = null
        springWidth = null
    }

    override fun onDetachedFromWindow() {
        cancelSprings()
        backdropSampler?.detach()
        backdropSampler = null
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        cancelSprings()
        indicatorLeft = Float.NaN
        indicatorWidth = Float.NaN
        if (w == 0 || h == 0) return
        capsule.set(rimWidth / 2f, rimWidth / 2f, w - rimWidth / 2f, h - rimWidth / 2f)
        outlinePath.reset()
        outlinePath.addRoundRect(capsule, h / 2f, h / 2f, Path.Direction.CW)
        glassFill = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            color(R.color.native_glass_top),
            color(R.color.native_glass_fallback),
            Shader.TileMode.CLAMP
        )
        specularSheen = LinearGradient(
            0f, 0f, 0f, h * 0.48f,
            color(R.color.native_glass_edge),
            0x00FFFFFF,
            Shader.TileMode.CLAMP
        )
        causticSweep = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            intArrayOf(0x28FFFFFF, 0x06FFFFFF, 0x1EFFFFFF, 0x00FFFFFF),
            floatArrayOf(0f, 0.35f, 0.68f, 1f),
            Shader.TileMode.CLAMP
        )
        pillSpecular = LinearGradient(
            0f, 0f, 0f, h * 0.55f,
            0x4CFFF3D4,
            0x00FFF3D4,
            Shader.TileMode.CLAMP
        )
        edge = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(
                color(R.color.native_glass_edge),
                color(R.color.native_card_stroke),
                color(R.color.native_glass_edge_bottom)
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return
        val radius = height / 2f
        val save = canvas.save()
        canvas.clipPath(outlinePath)

        // 1. Real live Gaussian-blurred video poster wall shining through the glass dock
        val hasLiveBackdrop = backdropSampler?.drawBlurredBackdrop(canvas, capsule, alpha = 255) == true

        // 2. Translucent frosted glass frost veil (lighter when real live blur is underneath so colors glow!)
        paint.alpha = if (hasLiveBackdrop) 148 else 235
        paint.style = Paint.Style.FILL
        paint.shader = glassFill
        canvas.drawRoundRect(capsule, radius, radius, paint)

        // 3. Tactile etched micro-frost grain texture
        grainPaint.alpha = 215
        canvas.drawRoundRect(capsule, radius, radius, grainPaint)

        // 4. Diagonal refractive caustic glass sweep
        paint.shader = causticSweep
        paint.alpha = 185
        canvas.drawRoundRect(capsule, radius, radius, paint)

        // 5. Top curved liquid meniscus specular sheen
        paint.shader = specularSheen
        paint.alpha = 115
        canvas.drawRoundRect(capsule, radius, radius, paint)
        paint.alpha = 255
        paint.shader = null

        // Spring-driven Liquid Glass lens capsule on active tab
        val child = findViewById<View>(selectedId)
        if (child != null && child.width > 0) {
            val left = if (indicatorLeft.isNaN()) child.left.toFloat() else indicatorLeft
            val w = if (indicatorWidth.isNaN()) child.width.toFloat() else indicatorWidth
            val pillLeft = (left + rimWidth).coerceAtLeast(paddingLeft.toFloat())
            val pillRight = (left + w - rimWidth).coerceAtMost((width - paddingRight).toFloat())
            if (pillRight > pillLeft) {
                selection.set(pillLeft, paddingTop.toFloat(), pillRight, (height - paddingBottom).toFloat())
                paint.color = activePillFill
                canvas.drawRoundRect(selection, radius, radius, paint)
                paint.shader = pillSpecular
                paint.alpha = 165
                canvas.drawRoundRect(selection, radius, radius, paint)
                paint.shader = null
                paint.alpha = 255
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = rimWidth * 1.2f
                paint.color = activePillRim
                canvas.drawRoundRect(selection, radius, radius, paint)
                paint.style = Paint.Style.FILL
            }
        }
        canvas.restoreToCount(save)

        // Crisp luminous prismatic glass rim
        paint.alpha = 255
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = rimWidth * 1.35f
        paint.shader = edge
        canvas.drawRoundRect(capsule, radius, radius, paint)
        paint.shader = null
        paint.style = Paint.Style.FILL
    }

    private fun color(id: Int): Int = ContextCompat.getColor(context, id)
}
