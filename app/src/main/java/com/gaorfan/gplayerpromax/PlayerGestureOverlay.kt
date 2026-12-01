package com.gaorfan.gplayerpromax

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Unified Cinema Micro-Interaction & Gesture HUD Overlay for GPlayer Pro Max V5.0.
 * Renders at 60/120fps directly on GPU canvas with zero layout thrashing:
 * 1. YouTube/Infuse-style double-tap luminous ripple arcs + running chevrons + cumulative seconds
 * 2. Liquid-glass Brightness & Volume capsule HUDs with dynamic vector icons and smooth fill bars
 * 3. Animated pulsing Long-Press Fast-Forward pill at top center
 * 4. Center Play/Pause frosted disc burst animation
 * 5. Floating Screenshot Preview toast card
 */
class PlayerGestureOverlay @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val rect = RectF()
    private val path = Path()

    // 1. Double-tap ripple state
    private var rippleActive = false
    private var rippleIsRight = true
    private var rippleLabel = ""
    private var rippleStartMs = 0L
    private var rippleDurationMs = 760L
    private var rippleOriginX = 0f
    private var rippleOriginY = 0f

    // 2. Brightness / Volume Glass Capsule HUD
    private var meterMode = MeterMode.NONE
    private var meterValue = 0f // 0..1 (or up to 2.0 when boosted!)
    private var meterLabel = ""
    private var meterAlpha = 0f
    private var meterHideDeadlineMs = 0L

    // 3. Long-press fast-forward pill
    private var holdSpeedActive = false
    private var holdSpeedText = ""
    private var holdSpeedStartMs = 0L

    // 4. Center play/pause burst
    private var burstActive = false
    private var burstIsPlaying = true
    private var burstStartMs = 0L

    // 5. Screenshot toast preview
    private var shotBitmap: Bitmap? = null
    private var shotStartMs = 0L
    private var shotActive = false

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (needsAnimationTick()) {
                invalidate()
                postOnAnimation(this)
            }
        }
    }

    enum class MeterMode { NONE, BRIGHTNESS, VOLUME }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun showDoubleTapSeek(isRight: Boolean, totalSeconds: Int, touchX: Float, touchY: Float) {
        rippleActive = true
        rippleIsRight = isRight
        rippleLabel = if (isRight) "+${totalSeconds}s" else "-${totalSeconds}s"
        rippleOriginX = touchX
        rippleOriginY = touchY
        rippleStartMs = SystemClock.uptimeMillis()
        ensureTicking()
    }

    fun showBrightnessHud(fraction: Float) {
        meterMode = MeterMode.BRIGHTNESS
        meterValue = fraction.coerceIn(0f, 1f)
        meterLabel = "${(meterValue * 100).toInt()}%"
        meterAlpha = 1f
        meterHideDeadlineMs = SystemClock.uptimeMillis() + 950L
        ensureTicking()
    }

    fun showVolumeHud(fraction: Float, boostedPercent: Int? = null) {
        meterMode = MeterMode.VOLUME
        meterValue = fraction.coerceIn(0f, 2f)
        meterLabel = if (boostedPercent != null && boostedPercent > 100) "${boostedPercent}%" else "${(fraction.coerceIn(0f, 1f) * 100).toInt()}%"
        meterAlpha = 1f
        meterHideDeadlineMs = SystemClock.uptimeMillis() + 950L
        ensureTicking()
    }

    fun setHoldSpeed(active: Boolean, speedLabel: String = "") {
        if (holdSpeedActive == active && (!active || holdSpeedText == speedLabel)) return
        holdSpeedActive = active
        holdSpeedText = speedLabel
        if (active) holdSpeedStartMs = SystemClock.uptimeMillis()
        ensureTicking()
    }

    fun showPlayPauseBurst(nowPlaying: Boolean) {
        burstActive = true
        burstIsPlaying = nowPlaying
        burstStartMs = SystemClock.uptimeMillis()
        ensureTicking()
    }

    fun showScreenshotPreview(bitmap: Bitmap) {
        shotBitmap = bitmap
        shotStartMs = SystemClock.uptimeMillis()
        shotActive = true
        ensureTicking()
    }

    fun clearAll() {
        rippleActive = false
        meterMode = MeterMode.NONE
        meterAlpha = 0f
        holdSpeedActive = false
        burstActive = false
        shotActive = false
        shotBitmap = null
        removeCallbacks(tickRunnable)
        invalidate()
    }

    private fun ensureTicking() {
        removeCallbacks(tickRunnable)
        invalidate()
        postOnAnimation(tickRunnable)
    }

    private fun needsAnimationTick(): Boolean {
        val now = SystemClock.uptimeMillis()
        if (rippleActive && now - rippleStartMs >= rippleDurationMs) rippleActive = false
        if (burstActive && now - burstStartMs >= 580L) burstActive = false
        if (shotActive && now - shotStartMs >= 2600L) {
            shotActive = false
            shotBitmap = null
        }
        if (meterMode != MeterMode.NONE && now > meterHideDeadlineMs) {
            val fadeElapsed = now - meterHideDeadlineMs
            meterAlpha = (1f - fadeElapsed / 220f).coerceIn(0f, 1f)
            if (meterAlpha <= 0f) meterMode = MeterMode.NONE
        }
        return rippleActive || meterMode != MeterMode.NONE || holdSpeedActive || burstActive || shotActive
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val now = SystemClock.uptimeMillis()

        if (rippleActive) drawDoubleTapRipple(canvas, w, h, now)
        if (meterMode != MeterMode.NONE && meterAlpha > 0f) drawMeterHud(canvas, w, h)
        if (holdSpeedActive) drawHoldSpeedPill(canvas, w, now)
        if (burstActive) drawPlayPauseBurst(canvas, w, h, now)
        if (shotActive) drawScreenshotToast(canvas, w, h, now)
    }

    private fun drawDoubleTapRipple(canvas: Canvas, w: Float, h: Float, now: Long) {
        val progress = ((now - rippleStartMs).toFloat() / rippleDurationMs).coerceIn(0f, 1f)
        val fade = when {
            progress < 0.14f -> progress / 0.14f
            progress > 0.68f -> (1f - progress) / 0.32f
            else -> 1f
        }.coerceIn(0f, 1f)

        // Side curved luminous field
        val arcWidth = w * 0.42f
        val save = canvas.save()
        path.reset()
        if (rippleIsRight) {
            path.addOval(w - arcWidth * 1.15f, -h * 0.12f, w + arcWidth * 0.95f, h * 1.12f, Path.Direction.CW)
        } else {
            path.addOval(-arcWidth * 0.95f, -h * 0.12f, arcWidth * 1.15f, h * 1.12f, Path.Direction.CW)
        }
        canvas.clipPath(path)

        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.color = Color.argb((38 * fade).toInt(), 243, 185, 84)
        canvas.drawPaint(paint)

        // Expanding touch ripple ring
        val maxR = min(w, h) * 0.48f
        val r = maxR * (0.25f + 0.85f * SpringMotion.FLUID_OUT.getInterpolation(progress))
        paint.shader = RadialGradient(
            rippleOriginX, rippleOriginY, r.coerceAtLeast(1f),
            intArrayOf(Color.argb((85 * fade).toInt(), 255, 224, 150), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(rippleOriginX, rippleOriginY, r, paint)
        paint.shader = null
        canvas.restoreToCount(save)

        // Animated triple chevrons + time text
        val cx = if (rippleIsRight) w * 0.79f else w * 0.21f
        val cy = h * 0.50f
        val chevronSize = 9f * density
        val spacing = 12f * density
        strokePaint.strokeWidth = 2.4f * density

        for (i in 0..2) {
            val wave = ((progress * 2.6f - i * 0.18f) % 1f).let { if (it < 0f) it + 1f else it }
            val alpha = (fade * (0.35f + 0.65f * sin(wave * PI).toFloat())).coerceIn(0f, 1f)
            strokePaint.color = Color.argb((255 * alpha).toInt(), 255, 240, 200)
            val offset = (i - 1) * spacing * (if (rippleIsRight) 1f else -1f)
            val x = cx + offset
            path.reset()
            if (rippleIsRight) {
                path.moveTo(x - chevronSize * 0.4f, cy - chevronSize * 0.7f)
                path.lineTo(x + chevronSize * 0.5f, cy)
                path.lineTo(x - chevronSize * 0.4f, cy + chevronSize * 0.7f)
            } else {
                path.moveTo(x + chevronSize * 0.4f, cy - chevronSize * 0.7f)
                path.lineTo(x - chevronSize * 0.5f, cy)
                path.lineTo(x + chevronSize * 0.4f, cy + chevronSize * 0.7f)
            }
            canvas.drawPath(path, strokePaint)
        }

        textPaint.textSize = 15f * density
        textPaint.color = Color.argb((250 * fade).toInt(), 255, 255, 255)
        canvas.drawText(rippleLabel, cx, cy + 32f * density, textPaint)
    }

    private fun drawMeterHud(canvas: Canvas, w: Float, h: Float) {
        val pillW = 196f * density
        val pillH = 48f * density
        val left = (w - pillW) / 2f
        val top = (h * 0.16f).coerceIn(58f * density, 112f * density)
        rect.set(left, top, left + pillW, top + pillH)
        val radius = pillH / 2f

        // Frosted obsidian glass pill
        paint.style = Paint.Style.FILL
        paint.color = Color.argb((216 * meterAlpha).toInt(), 16, 19, 27)
        canvas.drawRoundRect(rect, radius, radius, paint)

        strokePaint.strokeWidth = 1f * density
        strokePaint.color = Color.argb((66 * meterAlpha).toInt(), 255, 255, 255)
        canvas.drawRoundRect(rect, radius, radius, strokePaint)

        // Icon on left
        val iconCx = left + 25f * density
        val iconCy = top + pillH / 2f
        if (meterMode == MeterMode.BRIGHTNESS) {
            drawSunIcon(canvas, iconCx, iconCy, 7.5f * density, meterAlpha)
        } else {
            drawSpeakerIcon(canvas, iconCx, iconCy, 8f * density, meterValue, meterAlpha)
        }

        // Liquid progress bar
        val barLeft = left + 46f * density
        val barRight = left + pillW - 50f * density
        val barH = 6f * density
        val barTop = iconCy - barH / 2f
        rect.set(barLeft, barTop, barRight, barTop + barH)
        paint.color = Color.argb((60 * meterAlpha).toInt(), 255, 255, 255)
        canvas.drawRoundRect(rect, barH / 2f, barH / 2f, paint)

        val normFill = meterValue.coerceIn(0f, 1f)
        val isBoost = meterMode == MeterMode.VOLUME && meterValue > 1.01f
        val fillRight = barLeft + (barRight - barLeft) * normFill
        if (fillRight > barLeft) {
            rect.set(barLeft, barTop, fillRight, barTop + barH)
            paint.color = if (isBoost) Color.argb((255 * meterAlpha).toInt(), 255, 134, 92)
            else Color.argb((255 * meterAlpha).toInt(), 243, 185, 84)
            canvas.drawRoundRect(rect, barH / 2f, barH / 2f, paint)
        }

        // Percentage readout
        textPaint.textSize = 12.5f * density
        textPaint.color = Color.argb((245 * meterAlpha).toInt(), 245, 247, 252)
        val textX = left + pillW - 25f * density
        val baseline = iconCy - (textPaint.ascent() + textPaint.descent()) / 2f
        canvas.drawText(meterLabel, textX, baseline, textPaint)
    }

    private fun drawSunIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, alpha: Float) {
        val a = (245 * alpha).toInt()
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(a, 245, 193, 99)
        canvas.drawCircle(cx, cy, r * 0.52f, paint)
        strokePaint.strokeWidth = 1.6f * density
        strokePaint.color = Color.argb(a, 245, 193, 99)
        for (i in 0 until 8) {
            val angle = i * PI / 4.0 + meterValue * 1.1
            val x1 = cx + cos(angle).toFloat() * r * 0.82f
            val y1 = cy + sin(angle).toFloat() * r * 0.82f
            val x2 = cx + cos(angle).toFloat() * r * 1.18f
            val y2 = cy + sin(angle).toFloat() * r * 1.18f
            canvas.drawLine(x1, y1, x2, y2, strokePaint)
        }
    }

    private fun drawSpeakerIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, level: Float, alpha: Float) {
        val a = (245 * alpha).toInt()
        paint.style = Paint.Style.FILL
        paint.color = if (level > 1.01f) Color.argb(a, 255, 146, 102) else Color.argb(a, 245, 247, 252)
        path.reset()
        path.moveTo(cx - r * 0.75f, cy - r * 0.35f)
        path.lineTo(cx - r * 0.3f, cy - r * 0.35f)
        path.lineTo(cx + r * 0.25f, cy - r * 0.82f)
        path.lineTo(cx + r * 0.25f, cy + r * 0.82f)
        path.lineTo(cx - r * 0.3f, cy + r * 0.35f)
        path.lineTo(cx - r * 0.75f, cy + r * 0.35f)
        path.close()
        canvas.drawPath(path, paint)

        strokePaint.strokeWidth = 1.6f * density
        strokePaint.color = paint.color
        if (level <= 0.01f) {
            canvas.drawLine(cx + r * 0.48f, cy - r * 0.35f, cx + r * 1.05f, cy + r * 0.35f, strokePaint)
            canvas.drawLine(cx + r * 1.05f, cy - r * 0.35f, cx + r * 0.48f, cy + r * 0.35f, strokePaint)
        } else {
            val arc1 = RectF(cx + r * 0.1f, cy - r * 0.48f, cx + r * 0.82f, cy + r * 0.48f)
            canvas.drawArc(arc1, -48f, 96f, false, strokePaint)
            if (level > 0.45f) {
                val arc2 = RectF(cx + r * 0.2f, cy - r * 0.85f, cx + r * 1.18f, cy + r * 0.85f)
                canvas.drawArc(arc2, -48f, 96f, false, strokePaint)
            }
        }
    }

    private fun drawHoldSpeedPill(canvas: Canvas, w: Float, now: Long) {
        val elapsed = (now - holdSpeedStartMs).coerceAtLeast(0L)
        // Compact, rock-steady FIXED size capsule (zero pulsing/scale bounce!)
        val pillW = 104f * density
        val pillH = 27f * density
        val cx = w / 2f
        val top = 36f * density

        rect.set(cx - pillW / 2f, top, cx + pillW / 2f, top + pillH)
        paint.style = Paint.Style.FILL
        paint.color = 0xC410141F.toInt()
        canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, paint)

        strokePaint.strokeWidth = 0.85f * density
        strokePaint.color = 0x58F3B954
        canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, strokePaint)

        // Subtle running mini amber chevrons (fixed geometry inside capsule)
        val phase = ((elapsed % 720L) / 720f)
        val arrowY = top + pillH / 2f
        val baseX = cx - pillW / 2f + 15f * density
        strokePaint.strokeWidth = 1.6f * density
        for (i in 0..2) {
            val p = ((phase - i * 0.22f) + 1f) % 1f
            val a = (0.35f + 0.65f * sin(p * PI).toFloat()).coerceIn(0.28f, 1f)
            strokePaint.color = Color.argb((255 * a).toInt(), 245, 193, 99)
            val ax = baseX + i * 5.2f * density
            path.reset()
            path.moveTo(ax - 2.1f * density, arrowY - 3.3f * density)
            path.lineTo(ax + 2.2f * density, arrowY)
            path.lineTo(ax - 2.1f * density, arrowY + 3.3f * density)
            canvas.drawPath(path, strokePaint)
        }

        textPaint.textSize = 11.2f * density
        textPaint.color = 0xFFF7F8FC.toInt()
        val baseline = arrowY - (textPaint.ascent() + textPaint.descent()) / 2f
        canvas.drawText(holdSpeedText, cx + 11.5f * density, baseline, textPaint)
    }

    private fun drawPlayPauseBurst(canvas: Canvas, w: Float, h: Float, now: Long) {
        if (holdSpeedActive || (meterMode != MeterMode.NONE && meterAlpha > 0.1f)) return
        val elapsed = (now - burstStartMs).coerceAtLeast(0L)
        val total = 580f
        if (elapsed >= total) return

        val enterFrac = (elapsed / 130f).coerceIn(0f, 1f)
        val exitFrac = ((elapsed - 400f) / 180f).coerceIn(0f, 1f)
        val enterEase = SpringMotion.FLUID_OUT.getInterpolation(enterFrac)
        val alpha = (enterEase * (1f - exitFrac)).coerceIn(0f, 1f)
        if (alpha <= 0.01f) return

        val label = if (burstIsPlaying) "继续播放" else "已暂停"
        textPaint.textSize = 11.5f * density
        val textW = textPaint.measureText(label)
        val iconSize = 8.5f * density
        val iconGap = 7f * density
        val padH = 13f * density
        val pillH = 31f * density
        val pillW = padH * 2f + iconSize * 1.4f + iconGap + textW

        val cx = w / 2f
        val baseTop = (h * 0.125f).coerceIn(44f * density, 86f * density)
        val driftY = (1f - enterEase) * (-5f * density) + exitFrac * (-4f * density)
        val top = baseTop + driftY
        val cy = top + pillH / 2f
        val scale = 0.92f + 0.08f * enterEase

        canvas.save()
        canvas.scale(scale, scale, cx, cy)

        rect.set(cx - pillW / 2f, top, cx + pillW / 2f, top + pillH)
        val r = pillH / 2f

        // Whisper-quiet frosted dark glass pill (compact, zero center-frame obstruction)
        paint.style = Paint.Style.FILL
        paint.color = Color.argb((206 * alpha).toInt(), 16, 19, 27)
        canvas.drawRoundRect(rect, r, r, paint)

        strokePaint.strokeWidth = 0.8f * density
        strokePaint.color = Color.argb((60 * alpha).toInt(), 255, 255, 255)
        canvas.drawRoundRect(rect, r, r, strokePaint)

        // Crisp petite Play / Pause glyph
        val contentLeft = cx - pillW / 2f + padH
        val iconCx = contentLeft + iconSize * 0.65f
        paint.color = if (burstIsPlaying) {
            Color.argb((248 * alpha).toInt(), 245, 193, 99)
        } else {
            Color.argb((245 * alpha).toInt(), 245, 247, 252)
        }
        if (burstIsPlaying) {
            path.reset()
            path.moveTo(iconCx - iconSize * 0.42f, cy - iconSize * 0.56f)
            path.lineTo(iconCx + iconSize * 0.60f, cy)
            path.lineTo(iconCx - iconSize * 0.42f, cy + iconSize * 0.56f)
            path.close()
            canvas.drawPath(path, paint)
        } else {
            val barW = iconSize * 0.34f
            val barH = iconSize * 1.06f
            val gap = iconSize * 0.20f
            rect.set(iconCx - gap - barW, cy - barH / 2f, iconCx - gap, cy + barH / 2f)
            canvas.drawRoundRect(rect, 1.5f * density, 1.5f * density, paint)
            rect.set(iconCx + gap, cy - barH / 2f, iconCx + gap + barW, cy + barH / 2f)
            canvas.drawRoundRect(rect, 1.5f * density, 1.5f * density, paint)
        }

        // Concise status label
        val oldAlign = textPaint.textAlign
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = Color.argb((244 * alpha).toInt(), 245, 247, 252)
        val textX = contentLeft + iconSize * 1.4f + iconGap
        val baseline = cy - (textPaint.ascent() + textPaint.descent()) / 2f
        canvas.drawText(label, textX, baseline, textPaint)
        textPaint.textAlign = oldAlign

        canvas.restore()
    }

    private fun drawScreenshotToast(canvas: Canvas, w: Float, h: Float, now: Long) {
        val bmp = shotBitmap ?: return
        val elapsed = (now - shotStartMs).coerceAtLeast(0L)
        val enter = SpringMotion.SPRING_SNAPPY.getInterpolation((elapsed / 260f).coerceIn(0f, 1f))
        val exit = if (elapsed > 2200L) ((2600L - elapsed) / 400f).coerceIn(0f, 1f) else 1f
        val alpha = (enter * exit).coerceIn(0f, 1f)

        val cardW = 136f * density
        val cardH = 98f * density
        val slideOffset = (1f - enter) * 32f * density + (1f - exit) * 24f * density
        val left = w - cardW - 20f * density + slideOffset
        val top = h - cardH - 108f * density

        rect.set(left, top, left + cardW, top + cardH)
        paint.style = Paint.Style.FILL
        paint.color = Color.argb((235 * alpha).toInt(), 16, 19, 27)
        canvas.drawRoundRect(rect, 14f * density, 14f * density, paint)

        strokePaint.strokeWidth = 1f * density
        strokePaint.color = Color.argb((110 * alpha).toInt(), 243, 185, 84)
        canvas.drawRoundRect(rect, 14f * density, 14f * density, strokePaint)

        // Draw preview thumbnail
        val thumbPad = 6f * density
        val thumbRect = RectF(left + thumbPad, top + thumbPad, left + cardW - thumbPad, top + cardH - 24f * density)
        val save = canvas.save()
        path.reset()
        path.addRoundRect(thumbRect, 9f * density, 9f * density, Path.Direction.CW)
        canvas.clipPath(path)
        paint.alpha = (255 * alpha).toInt()
        canvas.drawBitmap(bmp, null, thumbRect, paint)
        paint.alpha = 255
        canvas.restoreToCount(save)

        textPaint.textSize = 11f * density
        textPaint.color = Color.argb((245 * alpha).toInt(), 245, 193, 99)
        canvas.drawText("已高清截帧保存", left + cardW / 2f, top + cardH - 8f * density, textPaint)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tickRunnable)
        super.onDetachedFromWindow()
    }
}
