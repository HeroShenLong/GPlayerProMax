package com.gaorfan.gplayerpromax

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * V7.1 Flagship Optical AI Real-Time Subtitle Renderer.
 *
 * Key V7.1 upgrades:
 * - Zero-jaggedness **multi-pass vector optical halo** replacing muddy Android `setShadowLayer`
 *   double-rasterization: soft layered translucent round-join strokes + slight downward optical
 *   depth + razor-sharp subpixel-anti-aliased text fill blend cleanly over any 4K HDR video frame.
 * - Supports all 8 modern streaming & cinema presets (Apple TV+, Netflix 4K, Infuse Pro, IMAX
 *   Laser Gold, Criterion Serif, Disney+ Bilingual, 4K Streaming Bar, Pearl Frost).
 * - Interactive, tappable floating **Live Detected-Language Micro-Pill** (`识别为：中文 · 点此切日语 ▾`)
 *   so users can spot any misdetected language instantly and lock the true spoken language in 1 tap.
 */
class AiSubtitleOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private val density = context.resources.displayMetrics.density
    private val pillRow: LinearLayout
    private val statusPill: TextView
    private val langPill: TextView
    private val subtitleCard: LiquidGlassSubtitleCard
    private val line1Row: LinearLayout
    private val line2Row: LinearLayout
    private val line1Tag: TextView
    private val line2Tag: TextView
    private val line1Text: OpticalSubtitleTextView
    private val line2Text: OpticalSubtitleTextView

    private var currentStyle: AiSubtitleConfig.ResolvedStyle =
        AiSubtitleConfig.resolveStyle(AppSettings(context))
    private var currentCue: AiSubtitleCue? = null
    private var controlsVisibleLiftPx: Int = 0
    private var lastRenderedKey: String = ""
    private var onLanguagePillClick: (() -> Unit)? = null

    /** When true, adapts sizing and padding for miniature live-preview cards inside Bento sheets. */
    internal var previewCompactMode: Boolean = false

    init {
        clipChildren = false
        clipToPadding = false
        // Overlay root must stay non-clickable so video tap/double-tap/swipe gestures always pass through.
        // Only the small interactive `langPill` captures taps!
        isClickable = false
        isFocusable = false

        val stack = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }

        pillRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            clipChildren = false
            clipToPadding = false
        }

        statusPill = TextView(context).apply {
            textSize = 11f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            fontFeatureSettings = "tnum"
            setTextColor(0xFFF1DFB4.toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(0xA8101522.toInt())
                setStroke(dp(1), 0x3CE8C87A)
            }
            setPadding(dp(11), dp(4), dp(11), dp(4))
            visibility = View.GONE
        }

        langPill = TextView(context).apply {
            textSize = 11f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(0xFFEAF2FF.toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(0xB412192B.toInt())
                setStroke(dp(1), 0x488CD4FF)
            }
            setPadding(dp(11), dp(4), dp(11), dp(4))
            isClickable = true
            isFocusable = true
            visibility = View.GONE
            SpringMotion.attachSpringPress(this, 0.94f)
            setOnClickListener { view ->
                runCatching { view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
                onLanguagePillClick?.invoke()
            }
        }

        pillRow.addView(statusPill, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(6) })
        pillRow.addView(langPill, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        stack.addView(pillRow, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(7) })

        subtitleCard = LiquidGlassSubtitleCard(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            clipChildren = false
            clipToPadding = false
            visibility = View.GONE
        }

        line1Row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            clipChildren = false
            clipToPadding = false
        }
        line1Tag = buildMicroTag()
        line1Text = OpticalSubtitleTextView(context).apply {
            gravity = Gravity.CENTER
            letterSpacing = 0.015f
            setLineSpacing(dp(2).toFloat(), 1.07f)
        }
        line1Row.addView(line1Tag, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(7) })
        line1Row.addView(line1Text, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        line2Row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            clipChildren = false
            clipToPadding = false
            visibility = View.GONE
        }
        line2Tag = buildMicroTag()
        line2Text = OpticalSubtitleTextView(context).apply {
            gravity = Gravity.CENTER
            letterSpacing = 0.012f
            setLineSpacing(dp(1).toFloat(), 1.05f)
        }
        line2Row.addView(line2Tag, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(7) })
        line2Row.addView(line2Text, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        subtitleCard.addView(line1Row, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        subtitleCard.addView(line2Row, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(2) })

        stack.addView(subtitleCard, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        addView(stack, LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ))
        applyStyle(currentStyle)
    }

    fun setOnLanguagePillClickListener(listener: (() -> Unit)?) {
        onLanguagePillClick = listener
    }

    internal fun applyStyle(style: AiSubtitleConfig.ResolvedStyle) {
        currentStyle = style
        val hasBg = Color.alpha(style.bgColorWithAlpha) > 8
        subtitleCard.updateGlassAppearance(
            fillColor = style.bgColorWithAlpha,
            borderColor = style.borderColor,
            cornerRadiusDp = style.cornerRadiusDp,
            liquidSheen = style.liquidGlassSheen
        )
        val padH = if (hasBg) dp(15) else dp(6)
        val padV = if (hasBg) dp(8) else dp(2)
        subtitleCard.setPadding(padH, padV, padH, padV)

        val effectiveSp = if (previewCompactMode) (style.fontSizeSp * 0.78f).coerceIn(11.5f, 17f) else style.fontSizeSp.toFloat()
        line1Text.setTextSize(TypedValue.COMPLEX_UNIT_SP, effectiveSp)
        line2Text.setTextSize(TypedValue.COMPLEX_UNIT_SP, (effectiveSp * 0.78f).coerceAtLeast(10f))

        line1Text.typeface = if (style.useSerifFont) {
            Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        } else {
            Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        line2Text.typeface = if (style.useSerifFont) {
            Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        } else {
            Typeface.create("sans-serif", Typeface.NORMAL)
        }

        line1Text.setTextColor(style.primaryColor)
        line2Text.setTextColor(style.secondaryColor)

        val haloStrength = if (hasBg) 0.78f else 1.0f
        line1Text.configureOpticalHalo(style.outlineMode, scale = 1.0f * haloStrength)
        line2Text.configureOpticalHalo(style.outlineMode, scale = 0.84f * haloStrength)

        updatePositionMargins()
        renderCue(currentCue, force = true)
    }

    /** Automatically lifts subtitles smoothly when Cinema bottom controls appear. */
    fun setControlsLiftPx(liftPx: Int, animate: Boolean = true) {
        if (controlsVisibleLiftPx == liftPx) return
        controlsVisibleLiftPx = liftPx
        val targetShift = -liftPx.toFloat()
        if (animate && isLaidOut) {
            animate().cancel()
            animate()
                .translationY(targetShift)
                .setDuration(200L)
                .setInterpolator(SpringMotion.FLUID_OUT)
                .start()
        } else {
            animate().cancel()
            translationY = targetShift
        }
    }

    fun setStatusBadge(message: String?) {
        if (message.isNullOrBlank()) {
            statusPill.visibility = View.GONE
        } else {
            statusPill.text = message
            statusPill.visibility = View.VISIBLE
        }
    }

    /**
     * Shows or hides the interactive live detected-language pill (`识别为：中文 · 点此纠偏 ▾`)
     * right above the subtitle so users can switch Japanese/English/Chinese in 1 tap.
     */
    fun setDetectedLanguagePill(label: String?, emphasized: Boolean = false) {
        if (label.isNullOrBlank() || previewCompactMode) {
            langPill.visibility = View.GONE
            return
        }
        langPill.text = label
        langPill.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(999).toFloat()
            setColor(if (emphasized) 0xCC162038.toInt() else 0x8F0E1422.toInt())
            setStroke(dp(1), if (emphasized) 0x72F3B954 else 0x3D9CD5FF)
        }
        langPill.setTextColor(if (emphasized) 0xFFF5D488.toInt() else 0xFFDDE8FA.toInt())
        langPill.alpha = if (emphasized) 1f else 0.86f
        langPill.visibility = View.VISIBLE
    }

    internal fun setCue(cue: AiSubtitleCue?) {
        renderCue(cue, force = false)
    }

    internal fun clearAll() {
        currentCue = null
        lastRenderedKey = ""
        subtitleCard.visibility = View.GONE
        statusPill.visibility = View.GONE
        langPill.visibility = View.GONE
    }

    private fun renderCue(cue: AiSubtitleCue?, force: Boolean) {
        currentCue = cue
        if (cue == null || (cue.originalText.isBlank() && cue.translatedText.isBlank())) {
            if (lastRenderedKey.isNotEmpty() || force) {
                lastRenderedKey = ""
                subtitleCard.visibility = View.GONE
            }
            return
        }

        val orig = cue.originalText.trim()
        val trans = cue.translatedText.trim()
        val hasBoth = orig.isNotEmpty() && trans.isNotEmpty() && !orig.equals(trans, ignoreCase = true)
        val isLandscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE ||
            width > height
        val isOrigZh = OfflineNmtTranslator.normalizeLangCode(cue.detectedLang) == "zh"
        val isTransZh = cue.targetLang == AiSubtitleConfig.TGT_ZH

        val (rawTop, topBadge, rawBottom, bottomBadge) = when (currentStyle.bilingualMode) {
            AiSubtitleConfig.DISPLAY_TRANSLATION_ONLY -> {
                Quad(trans.ifEmpty { orig }, if (trans.isNotEmpty()) "译" else "原", "", "")
            }
            AiSubtitleConfig.DISPLAY_ORIGINAL_ONLY -> {
                Quad(orig.ifEmpty { trans }, "原", "", "")
            }
            AiSubtitleConfig.DISPLAY_BILINGUAL_ORIG_TOP -> {
                if (hasBoth) Quad(orig, "原", trans, "译")
                else Quad(orig.ifEmpty { trans }, "原", "", "")
            }
            else -> { // DISPLAY_BILINGUAL_TRANS_TOP (default)
                if (hasBoth) Quad(trans, "译", orig, "原")
                else Quad(trans.ifEmpty { orig }, if (trans.isNotEmpty()) "译" else "原", "", "")
            }
        }
        val topText = CinemaSubtitleFormatter.formatForDisplay(
            raw = rawTop,
            isChinese = if (topBadge == "译") isTransZh else isOrigZh,
            isLandscape = isLandscape,
            compactPreview = previewCompactMode
        )
        val bottomText = if (rawBottom.isNotEmpty()) {
            CinemaSubtitleFormatter.formatForDisplay(
                raw = rawBottom,
                isChinese = if (bottomBadge == "译") isTransZh else isOrigZh,
                isLandscape = isLandscape,
                compactPreview = previewCompactMode
            )
        } else ""

        val key = "$topText|$bottomText|${currentStyle.preset.id}|${currentStyle.fontSizeSp}|${currentStyle.bilingualMode}|${currentStyle.outlineMode}"
        if (!force && key == lastRenderedKey && subtitleCard.visibility == View.VISIBLE) return
        lastRenderedKey = key

        line1Text.text = topText
        line1Tag.text = topBadge
        line1Tag.visibility = if (currentStyle.showLangTags && topBadge.isNotEmpty()) View.VISIBLE else View.GONE
        styleTag(line1Tag, isTrans = topBadge == "译")

        if (bottomText.isNotEmpty()) {
            line2Text.text = bottomText
            line2Tag.text = bottomBadge
            line2Tag.visibility = if (currentStyle.showLangTags && bottomBadge.isNotEmpty()) View.VISIBLE else View.GONE
            styleTag(line2Tag, isTrans = bottomBadge == "译")
            line2Row.visibility = View.VISIBLE
        } else {
            line2Row.visibility = View.GONE
        }

        val wasHidden = subtitleCard.visibility != View.VISIBLE
        subtitleCard.visibility = View.VISIBLE
        if (wasHidden && isLaidOut) {
            subtitleCard.alpha = 0f
            subtitleCard.animate().alpha(1f).setDuration(120L).start()
        } else {
            subtitleCard.alpha = 1f
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (h != oldh || w != oldw) {
            updatePositionMargins()
        }
    }

    private fun updatePositionMargins() {
        if (previewCompactMode) {
            val bottomPx = (dp(4) + ((currentStyle.bottomOffsetPct - 5).coerceIn(0, 17) * 0.65f * density).roundToInt())
                .coerceIn(dp(4), dp(15))
            setPadding(dp(10), dp(4), dp(10), bottomPx)
            return
        }
        val h = height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        val w = width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val bottomMarginPx = (h * (currentStyle.bottomOffsetPct / 100f)).roundToInt().coerceAtLeast(dp(14))
        val sidePad = (w * 0.055f).roundToInt().coerceIn(dp(16), dp(48))
        setPadding(sidePad, 0, sidePad, bottomMarginPx)
    }

    private fun buildMicroTag(): TextView = TextView(context).apply {
        textSize = 9.5f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        gravity = Gravity.CENTER
        setPadding(dp(5), dp(1), dp(5), dp(1))
        visibility = View.GONE
    }

    private fun styleTag(tv: TextView, isTrans: Boolean) {
        tv.setTextColor(if (isTrans) 0xFF10131C.toInt() else 0xFFEAF2FF.toInt())
        tv.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(5).toFloat()
            setColor(if (isTrans) 0xFFF1DFB4.toInt() else 0x36FFFFFF)
        }
    }

    private fun dp(value: Int): Int = (value * density + 0.5f).toInt()

    private data class Quad(val a: String, val b: String, val c: String, val d: String)

    /**
     * Optical cinema subtitle TextView:
     * Completely eliminates Android's jagged hardware `setShadowLayer` artifact by painting
     * concentric, subpixel-anti-aliased round-join translucent halo strokes with gentle downward
     * optical depth beneath the razor-sharp filled glyph pass.
     */
    private class OpticalSubtitleTextView(context: Context) : TextView(context) {
        private val d = context.resources.displayMetrics.density
        private var outlineMode: Int = AiSubtitleConfig.OUTLINE_SHADOW
        private var haloScale: Float = 1.0f
        private var drawingHalo = false

        init {
            // Generous halo room so soft optical feathering NEVER clips to a sharp box edge
            setPadding((5f * d).roundToInt(), (2.5f * d).roundToInt(), (5f * d).roundToInt(), (3.5f * d).roundToInt())
            paint.isAntiAlias = true
            paint.isSubpixelText = true
            paint.isLinearText = true
            // Ensure Android's low-precision hardware shadow layer is strictly OFF
            setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
        }

        fun configureOpticalHalo(mode: Int, scale: Float) {
            outlineMode = mode
            haloScale = scale.coerceIn(0.4f, 1.2f)
            setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
            invalidate()
        }

        override fun invalidate() {
            if (!drawingHalo) super.invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            paint.isAntiAlias = true
            paint.isSubpixelText = true
            paint.strokeJoin = Paint.Join.ROUND
            paint.strokeCap = Paint.Cap.ROUND

            if (outlineMode != AiSubtitleConfig.OUTLINE_NONE) {
                val origColor = currentTextColor
                drawingHalo = true

                val passWidths = if (outlineMode == AiSubtitleConfig.OUTLINE_STRONG) {
                    floatArrayOf(4.6f, 2.9f, 2.25f, 1.45f)
                } else {
                    floatArrayOf(4.6f, 2.9f, 1.95f, 1.05f)
                }
                val passColors = if (outlineMode == AiSubtitleConfig.OUTLINE_STRONG) {
                    intArrayOf(0x2604060A, 0x4504060A, 0x8004060A.toInt(), 0xCA04060A.toInt())
                } else {
                    intArrayOf(0x2604060A, 0x4504060A, 0x5204060A, 0x7A04060A)
                }
                val passShiftY = floatArrayOf(1.05f, 1.05f, 0f, 0f)

                for (i in passWidths.indices) {
                    val shiftY = passShiftY[i] * d * haloScale
                    if (shiftY != 0f) {
                        canvas.save()
                        canvas.translate(0f, shiftY)
                    }
                    paint.style = Paint.Style.STROKE
                    paint.strokeJoin = Paint.Join.ROUND
                    paint.strokeCap = Paint.Cap.ROUND
                    paint.strokeWidth = passWidths[i] * haloScale * d
                    setTextColor(passColors[i])
                    super.onDraw(canvas)
                    if (shiftY != 0f) {
                        canvas.restore()
                    }
                }

                // Restore crisp fill pass
                paint.style = Paint.Style.FILL
                paint.strokeWidth = 0f
                setTextColor(origColor)
                drawingHalo = false
            }

            // Final Pass: Razor-sharp subpixel-anti-aliased typography fill
            super.onDraw(canvas)
        }
    }

    /** Translucent Liquid-Glass pill background with refined top specular meniscus highlight. */
    private class LiquidGlassSubtitleCard(context: Context) : LinearLayout(context) {
        private val density = context.resources.displayMetrics.density
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.75f * density
        }
        private val rect = RectF()
        private var fillColor: Int = 0x9E0B0F1A.toInt()
        private var borderColor: Int = 0x3AFFFFFF
        private var cornerRadiusDp: Float = 16f
        private var liquidSheen: Boolean = true

        init {
            setWillNotDraw(false)
        }

        fun updateGlassAppearance(
            fillColor: Int,
            borderColor: Int,
            cornerRadiusDp: Float,
            liquidSheen: Boolean
        ) {
            this.fillColor = fillColor
            this.borderColor = borderColor
            this.cornerRadiusDp = cornerRadiusDp
            this.liquidSheen = liquidSheen
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val alpha = Color.alpha(fillColor)
            if (alpha > 8 && width > 0 && height > 0) {
                val r = cornerRadiusDp * density
                val inset = borderPaint.strokeWidth / 2f
                rect.set(inset, inset, width - inset, height - inset)
                fillPaint.color = fillColor
                canvas.drawRoundRect(rect, r, r, fillPaint)

                if (liquidSheen) {
                    sheenPaint.shader = LinearGradient(
                        0f, rect.top, 0f, rect.top + rect.height() * 0.42f,
                        0x20FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP
                    )
                    canvas.drawRoundRect(rect, r, r, sheenPaint)
                    sheenPaint.shader = null
                }

                if (Color.alpha(borderColor) > 4) {
                    borderPaint.color = borderColor
                    canvas.drawRoundRect(rect, r, r, borderPaint)
                }
            }
            super.onDraw(canvas)
        }
    }
}
