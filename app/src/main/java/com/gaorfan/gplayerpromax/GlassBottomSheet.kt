package com.gaorfan.gplayerpromax

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Unified V6.2 Floating Bento Glass Sheet System.
 *
 * Replaces all legacy AlertDialogs and hand-coded flat dialogs with one cohesive,
 * theme-aware floating sheet language matching the homepage:
 * - Floating 26dp rounded glass container with subtle side/bottom margins & top specular hairline
 * - Full-header drag-to-dismiss with spring snap-back + circular close button
 * - Enforced MaxHeightScrollView so long option lists never overflow screen bounds
 * - Rich Bento primitives: Media preview header, 2x2 KPI stat tiles, Quick-action squircle deck,
 *   Compact inline pill row, Segmented filter bar, Tinted-badge grouped rows, and Danger cards.
 */
internal object GlassBottomSheet {

    // Semantic icon badge accents (vibrant in Obsidian Dark, rich in Warm Light)
    const val TINT_AMBER = 0xFFF3B954.toInt()
    const val TINT_INDIGO = 0xFF6E8BFF.toInt()
    const val TINT_EMERALD = 0xFF3ECF8E.toInt()
    const val TINT_CORAL = 0xFFFF8A5B.toInt()
    const val TINT_CYAN = 0xFF38BDF8.toInt()
    const val TINT_VIOLET = 0xFFA78BFA.toInt()
    const val TINT_ROSE = 0xFFF472B6.toInt()
    const val TINT_SLATE = 0xFF94A3B8.toInt()
    const val TINT_DANGER = 0xFFFF6B5B.toInt()

    data class Option(
        val title: String,
        val subtitle: String = "",
        val danger: Boolean = false
    )

    data class MediaHeader(
        val coverItem: VideoItem? = null,
        val coverUri: String? = null,
        val coverBitmap: android.graphics.Bitmap? = null,
        val title: String,
        val badges: List<String> = emptyList(),
        val subtitle: String = ""
    )

    data class QuickTile(
        val iconRes: Int,
        val label: String,
        val tintColor: Int = TINT_AMBER,
        val accent: Boolean = false,
        val dismissOnClick: Boolean = true,
        val onClick: () -> Unit
    )

    data class InlinePill(
        val label: String,
        val iconRes: Int? = null,
        val selected: Boolean = false,
        val dismissOnClick: Boolean = true,
        val onClick: () -> Unit
    )

    data class StatTile(
        val label: String,
        val value: String,
        val detail: String = "",
        val iconRes: Int,
        val tintColor: Int
    )

    data class SegmentTabs(
        val labels: List<String>,
        val selectedIndex: Int,
        val onSelect: (Int) -> Unit
    )

    data class MenuRow(
        val title: String,
        val subtitle: String = "",
        val iconRes: Int? = null,
        val tintColor: Int = TINT_AMBER,
        val trailingValue: String = "",
        val progressFraction: Float? = null,
        val selected: Boolean = false,
        val danger: Boolean = false,
        val clickable: Boolean = true,
        val showChevron: Boolean = clickable,
        val dismissOnClick: Boolean = true,
        val onClick: (() -> Unit)? = null
    )

    data class MenuSection(
        val label: String = "",
        val rows: List<MenuRow>
    )

    data class BentoMenuSpec(
        val title: String = "",
        val subtitle: String = "",
        val mediaHeader: MediaHeader? = null,
        val segments: SegmentTabs? = null,
        val stats: List<StatTile> = emptyList(),
        val quickTiles: List<QuickTile> = emptyList(),
        val inlinePillsLabel: String = "",
        val inlinePills: List<InlinePill> = emptyList(),
        val sections: List<MenuSection> = emptyList(),
        val dangerAction: MenuRow? = null,
        val emptyMessage: String = ""
    )

    fun showChoices(
        activity: Activity,
        title: String,
        subtitle: String = "",
        options: List<Option>,
        selectedIndex: Int = -1,
        neutralAction: Pair<String, () -> Unit>? = null,
        onSelected: (Int) -> Unit
    ): Dialog? {
        if (activity.isFinishing || activity.isDestroyed) return null
        val (dialog, root) = createBaseSheet(activity, title, subtitle)
        val content = buildChoicesContent(activity, options, selectedIndex, neutralAction, { dialog.dismiss() }, onSelected)
        root.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        showStyledDialog(activity, dialog, root)
        return dialog
    }

    fun showBentoMenu(activity: Activity, spec: BentoMenuSpec): Dialog? {
        if (activity.isFinishing || activity.isDestroyed) return null
        val headerTitle = if (spec.mediaHeader != null) "" else spec.title
        val headerSub = if (spec.mediaHeader != null) "" else spec.subtitle
        val (dialog, root) = createBaseSheet(activity, headerTitle, headerSub, showTitleRow = spec.mediaHeader == null)
        val body = buildBentoMenuContent(activity, spec) { dialog.dismiss() }
        root.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        showStyledDialog(activity, dialog, root)
        return dialog
    }

    fun showConfirm(
        activity: Activity,
        title: String,
        message: String,
        confirmLabel: String,
        danger: Boolean = false,
        onConfirm: () -> Unit
    ): Dialog? {
        if (activity.isFinishing || activity.isDestroyed) return null
        val (dialog, root) = createBaseSheet(activity, title, message)
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val cancelBtn = buildActionPill(activity, "取消", primary = false, danger = false) {
            dialog.dismiss()
        }
        val confirmBtn = buildActionPill(activity, confirmLabel, primary = !danger, danger = danger) {
            dialog.dismiss()
            onConfirm()
        }
        row.addView(cancelBtn, LinearLayout.LayoutParams(0, dp(activity, 46), 1f).apply {
            marginEnd = dp(activity, 10)
        })
        row.addView(confirmBtn, LinearLayout.LayoutParams(0, dp(activity, 46), 1f))
        root.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(activity, 10)
        })
        showStyledDialog(activity, dialog, root)
        return dialog
    }

    fun showInput(
        activity: Activity,
        title: String,
        message: String,
        initialValue: String,
        hint: String,
        confirmLabel: String,
        multiline: Boolean = false,
        inputType: Int = InputType.TYPE_CLASS_TEXT,
        neutralAction: Pair<String, () -> Unit>? = null,
        onConfirm: (String) -> Unit
    ): Dialog? {
        if (activity.isFinishing || activity.isDestroyed) return null
        val (dialog, root) = createBaseSheet(activity, title, message)

        val input = EditText(activity).apply {
            setText(initialValue)
            this.hint = hint
            setTextColor(ContextCompat.getColor(activity, R.color.native_ink))
            setHintTextColor(ContextCompat.getColor(activity, R.color.native_ink_quiet))
            textSize = 14.5f
            setBackgroundResource(R.drawable.bg_settings_cluster)
            setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12))
            this.inputType = inputType
            if (multiline) {
                isSingleLine = false
                minLines = 3
                maxLines = 6
                gravity = Gravity.TOP or Gravity.START
            } else {
                isSingleLine = true
                setSelectAllOnFocus(true)
                selectAll()
            }
        }
        root.addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(activity, 2)
            bottomMargin = dp(activity, 12)
        })

        val buttonRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        if (neutralAction != null) {
            val (nLabel, nAction) = neutralAction
            buttonRow.addView(buildActionPill(activity, nLabel, primary = false, danger = false) {
                dialog.dismiss()
                nAction()
            }, LinearLayout.LayoutParams(0, dp(activity, 46), 1f).apply { marginEnd = dp(activity, 8) })
        } else {
            buttonRow.addView(buildActionPill(activity, "取消", primary = false, danger = false) {
                dialog.dismiss()
            }, LinearLayout.LayoutParams(0, dp(activity, 46), 1f).apply { marginEnd = dp(activity, 8) })
        }
        buttonRow.addView(buildActionPill(activity, confirmLabel, primary = true, danger = false) {
            val text = input.text?.toString().orEmpty()
            dialog.dismiss()
            onConfirm(text)
        }, LinearLayout.LayoutParams(0, dp(activity, 46), 1f))
        root.addView(buttonRow)

        showStyledDialog(activity, dialog, root, focusInput = input)
        return dialog
    }

    /** Package-internal builder for Robolectric visual audit rendering of sheets. */
    internal fun buildPreviewBentoSheetView(activity: Activity, spec: BentoMenuSpec): View {
        val headerTitle = if (spec.mediaHeader != null) "" else spec.title
        val headerSub = if (spec.mediaHeader != null) "" else spec.subtitle
        val (_, root) = createBaseSheet(activity, headerTitle, headerSub, showTitleRow = spec.mediaHeader == null)
        val body = buildBentoMenuContent(activity, spec) {}
        root.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return root
    }

    internal fun buildPreviewChoicesSheetView(
        activity: Activity,
        title: String,
        subtitle: String,
        options: List<Option>,
        selectedIndex: Int
    ): View {
        val (_, root) = createBaseSheet(activity, title, subtitle)
        val body = buildChoicesContent(activity, options, selectedIndex, null, {}, {})
        root.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return root
    }

    private fun buildChoicesContent(
        activity: Activity,
        options: List<Option>,
        selectedIndex: Int,
        neutralAction: Pair<String, () -> Unit>?,
        dismiss: () -> Unit,
        onSelected: (Int) -> Unit
    ): View {
        val wrap = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val list = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val maxScroll = (activity.resources.displayMetrics.heightPixels * 0.56f).roundToInt()
        val scroll = MaxHeightScrollView(activity, maxScroll).apply {
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            isVerticalScrollBarEnabled = false
            addView(list)
        }

        options.forEachIndexed { index, option ->
            val selected = index == selectedIndex
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12))
                setBackgroundResource(if (selected) R.drawable.bg_bento_tile_accent else R.drawable.bg_bento_tile)
                isClickable = true
                isFocusable = true
                minimumHeight = dp(activity, 52)
                setOnClickListener {
                    runCatching { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
                    dismiss()
                    onSelected(index)
                }
            }

            val textCol = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
            textCol.addView(TextView(activity).apply {
                text = option.title
                textSize = 15f
                typeface = Typeface.create(if (selected) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
                setTextColor(ContextCompat.getColor(
                    activity,
                    when {
                        option.danger -> R.color.native_error
                        selected -> R.color.native_amber_text
                        else -> R.color.native_ink
                    }
                ))
            })
            if (option.subtitle.isNotBlank()) {
                textCol.addView(TextView(activity).apply {
                    text = option.subtitle
                    textSize = 12f
                    setPadding(0, dp(activity, 2), 0, 0)
                    setTextColor(ContextCompat.getColor(activity, R.color.native_ink_secondary))
                })
            }
            row.addView(textCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            // Radio / check indicator circle
            val indicatorSize = dp(activity, 22)
            val indicator = FrameLayout(activity).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    if (selected) {
                        setColor(ContextCompat.getColor(activity, R.color.native_amber))
                    } else {
                        setColor(Color.TRANSPARENT)
                        setStroke(dp(activity, 1), ContextCompat.getColor(activity, R.color.native_hairline))
                    }
                }
            }
            if (selected) {
                indicator.addView(ImageView(activity).apply {
                    setImageResource(R.drawable.ic_native_check)
                    setColorFilter(0xFF111114.toInt())
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }, FrameLayout.LayoutParams(dp(activity, 13), dp(activity, 13), Gravity.CENTER))
            }
            row.addView(indicator, LinearLayout.LayoutParams(indicatorSize, indicatorSize).apply {
                marginStart = dp(activity, 12)
            })

            list.addView(row, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(activity, 6)
            })
        }

        wrap.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        if (neutralAction != null) {
            val (label, action) = neutralAction
            wrap.addView(buildActionPill(activity, label, primary = false, danger = false) {
                dismiss()
                action()
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 44)).apply {
                topMargin = dp(activity, 6)
            })
        }
        return wrap
    }

    private fun buildBentoMenuContent(
        activity: Activity,
        spec: BentoMenuSpec,
        dismiss: () -> Unit
    ): View {
        val body = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val maxScroll = (activity.resources.displayMetrics.heightPixels * 0.68f).roundToInt()
        val scroll = MaxHeightScrollView(activity, maxScroll).apply {
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            isVerticalScrollBarEnabled = false
            addView(body)
        }

        // 1. Optional Media Preview Header (Thumbnail + Title + Metadata Pills)
        spec.mediaHeader?.let { media ->
            val headerCard = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(activity, 10), dp(activity, 10), dp(activity, 10), dp(activity, 10))
                setBackgroundResource(R.drawable.bg_settings_cluster)
            }
            val thumbFrame = RoundedClipFrame(activity, dp(activity, 10).toFloat()).apply {
                setBackgroundResource(R.drawable.bg_native_media_cover)
            }
            val thumb = ImageView(activity).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageResource(R.drawable.ic_native_placeholder)
            }
            thumbFrame.addView(thumb, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            if (media.coverBitmap != null) {
                thumb.setImageBitmap(media.coverBitmap)
            } else if (media.coverItem != null) {
                LocalCoverCache.bind(activity, thumb, media.coverItem)
            } else if (!media.coverUri.isNullOrBlank()) {
                LocalCoverCache.bindUri(activity, thumb, media.coverUri)
            }
            headerCard.addView(thumbFrame, LinearLayout.LayoutParams(dp(activity, 84), dp(activity, 56)).apply {
                marginEnd = dp(activity, 12)
            })

            val infoCol = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
            infoCol.addView(TextView(activity).apply {
                text = media.title
                textSize = 14.5f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(ContextCompat.getColor(activity, R.color.native_ink))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            if (media.subtitle.isNotBlank()) {
                infoCol.addView(TextView(activity).apply {
                    text = media.subtitle
                    textSize = 11.5f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(ContextCompat.getColor(activity, R.color.native_ink_secondary))
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(activity, 2)
                })
            }
            if (media.badges.isNotEmpty()) {
                val metaRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                media.badges.take(4).forEach { badge ->
                    val isUhd = MediaInfoInspector.isUltraHd(badge)
                    metaRow.addView(TextView(activity).apply {
                        text = badge
                        textSize = 10f
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        fontFeatureSettings = "tnum"
                        maxLines = 1
                        setPadding(dp(activity, 6), dp(activity, 1), dp(activity, 6), dp(activity, 1))
                        setBackgroundResource(if (isUhd) R.drawable.bg_v5_quick_chip_accent else R.drawable.bg_setting_value_pill)
                        setTextColor(ContextCompat.getColor(activity, if (isUhd) R.color.native_amber_text else R.color.native_ink_secondary))
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = dp(activity, 5)
                    })
                }
                infoCol.addView(metaRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(activity, 5)
                })
            }
            headerCard.addView(infoCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            // Close button right inside media header
            val closeBtn = buildCloseCircle(activity) { dismiss() }
            headerCard.addView(closeBtn, LinearLayout.LayoutParams(dp(activity, 32), dp(activity, 32)).apply {
                marginStart = dp(activity, 8)
                gravity = Gravity.TOP
            })

            body.addView(headerCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(activity, 10)
            })
        }

        // 2. Optional Segmented Filter Bar (e.g. All / Unfinished in History)
        spec.segments?.let { seg ->
            val segBox = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(activity, 4), dp(activity, 4), dp(activity, 4), dp(activity, 4))
                setBackgroundResource(R.drawable.bg_settings_cluster)
            }
            seg.labels.forEachIndexed { idx, label ->
                val active = idx == seg.selectedIndex
                val tab = TextView(activity).apply {
                    text = label
                    gravity = Gravity.CENTER
                    textSize = 13f
                    typeface = Typeface.create(if (active) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
                    setTextColor(ContextCompat.getColor(activity, if (active) R.color.native_amber_text else R.color.native_ink_secondary))
                    setBackgroundResource(if (active) R.drawable.bg_bento_tile_accent else android.R.color.transparent)
                    setOnClickListener {
                        if (!active) {
                            runCatching { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
                            dismiss()
                            seg.onSelect(idx)
                        }
                    }
                }
                segBox.addView(tab, LinearLayout.LayoutParams(0, dp(activity, 34), 1f))
            }
            body.addView(segBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(activity, 10)
            })
        }

        // 3. Optional 2x2 Bento KPI Stats Grid
        if (spec.stats.isNotEmpty()) {
            spec.stats.chunked(2).forEach { pair ->
                val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                pair.forEachIndexed { idx, stat ->
                    val card = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(activity, 13), dp(activity, 12), dp(activity, 13), dp(activity, 12))
                        setBackgroundResource(R.drawable.bg_settings_cluster)
                    }
                    val topLine = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    topLine.addView(buildTintedIconBadge(activity, stat.iconRes, stat.tintColor, sizeDp = 28, iconDp = 15))
                    topLine.addView(TextView(activity).apply {
                        text = stat.label
                        textSize = 12f
                        setTextColor(ContextCompat.getColor(activity, R.color.native_ink_secondary))
                        setPadding(dp(activity, 8), 0, 0, 0)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    })
                    card.addView(topLine)
                    card.addView(TextView(activity).apply {
                        text = stat.value
                        textSize = 19f
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        fontFeatureSettings = "tnum"
                        setTextColor(ContextCompat.getColor(activity, R.color.native_ink))
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setPadding(0, dp(activity, 8), 0, 0)
                    })
                    if (stat.detail.isNotBlank()) {
                        card.addView(TextView(activity).apply {
                            text = stat.detail
                            textSize = 11f
                            fontFeatureSettings = "tnum"
                            setTextColor(ContextCompat.getColor(activity, R.color.native_ink_secondary))
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                            setPadding(0, dp(activity, 2), 0, 0)
                        })
                    }
                    row.addView(card, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                        if (idx > 0) marginStart = dp(activity, 8)
                    })
                }
                body.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(activity, 8)
                })
            }
        }

        // 4. Optional Quick-Action Squircle Tile Row (2 to 4 tiles)
        if (spec.quickTiles.isNotEmpty()) {
            val tileRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
            spec.quickTiles.forEachIndexed { idx, tile ->
                val tileView = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(dp(activity, 6), dp(activity, 11), dp(activity, 6), dp(activity, 10))
                    setBackgroundResource(if (tile.accent) R.drawable.bg_bento_tile_accent else R.drawable.bg_bento_tile)
                    isClickable = true
                    isFocusable = true
                    SpringMotion.attachSpringPress(this, 0.94f)
                    setOnClickListener {
                        runCatching { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
                        if (tile.dismissOnClick) dismiss()
                        tile.onClick()
                    }
                }
                tileView.addView(buildTintedIconBadge(
                    activity, tile.iconRes, tile.tintColor,
                    sizeDp = 32, iconDp = 17, solidAccent = tile.accent
                ))
                tileView.addView(TextView(activity).apply {
                    text = tile.label
                    textSize = 12f
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(ContextCompat.getColor(activity, if (tile.accent) R.color.native_amber_text else R.color.native_ink))
                    setPadding(0, dp(activity, 6), 0, 0)
                })
                tileRow.addView(tileView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = dp(activity, 7)
                })
            }
            body.addView(tileRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(activity, 10)
            })
        }

        // 5. Optional Compact Inline Pill Strip (e.g. [置顶] [↑ 上移] [↓ 下移])
        if (spec.inlinePills.isNotEmpty()) {
            if (spec.inlinePillsLabel.isNotBlank()) {
                body.addView(buildGroupLabel(activity, spec.inlinePillsLabel))
            }
            val pillRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
            spec.inlinePills.forEachIndexed { idx, pill ->
                val pillBtn = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                    setPadding(dp(activity, 8), dp(activity, 9), dp(activity, 8), dp(activity, 9))
                    setBackgroundResource(if (pill.selected) R.drawable.bg_bento_tile_accent else R.drawable.bg_bento_tile)
                    isClickable = true
                    isFocusable = true
                    SpringMotion.attachSpringPress(this, 0.95f)
                    setOnClickListener {
                        runCatching { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
                        if (pill.dismissOnClick) dismiss()
                        pill.onClick()
                    }
                }
                if (pill.iconRes != null) {
                    pillBtn.addView(ImageView(activity).apply {
                        setImageResource(pill.iconRes)
                        setColorFilter(ContextCompat.getColor(activity, if (pill.selected) R.color.native_amber_text else R.color.native_ink_secondary))
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }, LinearLayout.LayoutParams(dp(activity, 15), dp(activity, 15)).apply { marginEnd = dp(activity, 5) })
                }
                pillBtn.addView(TextView(activity).apply {
                    text = pill.label
                    textSize = 12.5f
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    setTextColor(ContextCompat.getColor(activity, if (pill.selected) R.color.native_amber_text else R.color.native_ink))
                    maxLines = 1
                })
                pillRow.addView(pillBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = dp(activity, 7)
                })
            }
            body.addView(pillRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(activity, 10)
            })
        }

        // 6. Empty State Placeholder
        if (spec.emptyMessage.isNotBlank() && spec.sections.all { it.rows.isEmpty() }) {
            body.addView(TextView(activity).apply {
                text = spec.emptyMessage
                textSize = 13.5f
                gravity = Gravity.CENTER
                setPadding(dp(activity, 16), dp(activity, 24), dp(activity, 16), dp(activity, 24))
                setTextColor(ContextCompat.getColor(activity, R.color.native_ink_secondary))
                setBackgroundResource(R.drawable.bg_settings_cluster)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(activity, 8)
            })
        }

        // 7. Grouped Bento Sections
        spec.sections.forEach { section ->
            if (section.rows.isEmpty()) return@forEach
            if (section.label.isNotBlank()) {
                body.addView(buildGroupLabel(activity, section.label))
            }
            val groupCard = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_settings_cluster)
                clipToOutline = true
            }
            section.rows.forEachIndexed { idx, rowSpec ->
                if (idx > 0) {
                    groupCard.addView(View(activity).apply {
                        setBackgroundColor(ContextCompat.getColor(activity, R.color.native_hairline))
                        alpha = 0.65f
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply {
                        marginStart = dp(activity, if (rowSpec.iconRes != null) 58 else 14)
                        marginEnd = dp(activity, 14)
                    })
                }
                groupCard.addView(buildMenuRowView(activity, rowSpec, dismiss))
            }
            body.addView(groupCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(activity, 10)
            })
        }

        // 8. Isolated Danger Card
        spec.dangerAction?.let { danger ->
            val dangerRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12))
                setBackgroundResource(R.drawable.bg_bento_danger)
                isClickable = true
                isFocusable = true
                SpringMotion.attachSpringPress(this, 0.97f)
                setOnClickListener {
                    runCatching { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
                    if (danger.dismissOnClick) dismiss()
                    danger.onClick?.invoke()
                }
            }
            if (danger.iconRes != null) {
                dangerRow.addView(buildTintedIconBadge(activity, danger.iconRes, TINT_DANGER, sizeDp = 32, iconDp = 16),
                    LinearLayout.LayoutParams(dp(activity, 32), dp(activity, 32)).apply { marginEnd = dp(activity, 12) })
            }
            val col = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
            col.addView(TextView(activity).apply {
                text = danger.title
                textSize = 14.5f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(ContextCompat.getColor(activity, R.color.native_error))
            })
            if (danger.subtitle.isNotBlank()) {
                col.addView(TextView(activity).apply {
                    text = danger.subtitle
                    textSize = 11.5f
                    setTextColor(ContextCompat.getColor(activity, R.color.native_ink_secondary))
                })
            }
            dangerRow.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            body.addView(dangerRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(activity, 2)
            })
        }

        return scroll
    }

    private fun buildMenuRowView(activity: Activity, spec: MenuRow, dismiss: () -> Unit): View {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(activity, 13), dp(activity, 11), dp(activity, 13), dp(activity, 11))
            minimumHeight = dp(activity, 54)
            if (spec.clickable && spec.onClick != null) {
                foreground = ContextCompat.getDrawable(activity, R.drawable.bg_native_tab_press)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    runCatching { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
                    if (spec.dismissOnClick) dismiss()
                    spec.onClick.invoke()
                }
            }
        }
        if (spec.iconRes != null) {
            val badgeTint = if (spec.danger) TINT_DANGER else spec.tintColor
            row.addView(buildTintedIconBadge(activity, spec.iconRes, badgeTint, sizeDp = 34, iconDp = 17, solidAccent = spec.selected),
                LinearLayout.LayoutParams(dp(activity, 34), dp(activity, 34)).apply { marginEnd = dp(activity, 12) })
        }
        val col = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        col.addView(TextView(activity).apply {
            text = spec.title
            textSize = 14.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(ContextCompat.getColor(activity, when {
                spec.danger -> R.color.native_error
                spec.selected -> R.color.native_amber_text
                else -> R.color.native_ink
            }))
        })
        if (spec.subtitle.isNotBlank()) {
            col.addView(TextView(activity).apply {
                text = spec.subtitle
                textSize = 12f
                fontFeatureSettings = "tnum"
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, dp(activity, 2), 0, 0)
                setTextColor(ContextCompat.getColor(activity, R.color.native_ink_secondary))
            })
        }
        if (spec.progressFraction != null) {
            col.addView(ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 1000
                progress = (spec.progressFraction * 1000f).roundToInt().coerceIn(0, 1000)
                progressDrawable = ContextCompat.getDrawable(activity, R.drawable.bg_continue_watching_progress)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 3)).apply {
                topMargin = dp(activity, 6)
            })
        }
        row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        if (spec.trailingValue.isNotBlank()) {
            row.addView(TextView(activity).apply {
                text = spec.trailingValue
                textSize = 11.5f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                fontFeatureSettings = "tnum"
                setBackgroundResource(if (spec.selected) R.drawable.bg_v5_quick_chip_accent else R.drawable.bg_setting_value_pill)
                setTextColor(ContextCompat.getColor(activity, if (spec.selected) R.color.native_amber_text else R.color.native_ink_secondary))
                setPadding(dp(activity, 9), dp(activity, 3), dp(activity, 9), dp(activity, 3))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(activity, 8)
            })
        }

        if (spec.selected) {
            row.addView(ImageView(activity).apply {
                setImageResource(R.drawable.ic_native_check)
                setColorFilter(ContextCompat.getColor(activity, R.color.native_amber))
            }, LinearLayout.LayoutParams(dp(activity, 17), dp(activity, 17)).apply {
                marginStart = dp(activity, 7)
            })
        } else if (spec.showChevron && spec.clickable) {
            row.addView(ImageView(activity).apply {
                setImageResource(R.drawable.ic_chevron_right)
                setColorFilter(ContextCompat.getColor(activity, R.color.native_ink_quiet))
            }, LinearLayout.LayoutParams(dp(activity, 15), dp(activity, 15)).apply {
                marginStart = dp(activity, 6)
            })
        }
        return row
    }

    internal fun buildTintedIconBadge(
        context: Context,
        iconRes: Int,
        tintColor: Int,
        sizeDp: Int = 34,
        iconDp: Int = 18,
        solidAccent: Boolean = false
    ): FrameLayout {
        val density = context.resources.displayMetrics.density
        val sizePx = (sizeDp * density + 0.5f).toInt()
        val iconPx = (iconDp * density + 0.5f).toInt()
        val radiusPx = (sizeDp * 0.30f * density)
        val r = Color.red(tintColor)
        val g = Color.green(tintColor)
        val b = Color.blue(tintColor)
        val dark = AppThemeHelper.isNightActive(context)
        val bgColor = if (solidAccent) tintColor else Color.argb(if (dark) 42 else 30, r, g, b)
        val fgColor = if (solidAccent) 0xFF111114.toInt() else if (dark) tintColor else darkenForLightMode(tintColor)
        return FrameLayout(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(bgColor)
            }
            addView(ImageView(context).apply {
                setImageResource(iconRes)
                setColorFilter(fgColor)
                scaleType = ImageView.ScaleType.FIT_CENTER
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, FrameLayout.LayoutParams(iconPx, iconPx, Gravity.CENTER))
        }.also {
            it.layoutParams = LinearLayout.LayoutParams(sizePx, sizePx)
        }
    }

    private fun darkenForLightMode(color: Int): Int {
        val r = (Color.red(color) * 0.72f).roundToInt().coerceIn(0, 255)
        val g = (Color.green(color) * 0.72f).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(color) * 0.72f).roundToInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun buildGroupLabel(activity: Activity, label: String): TextView = TextView(activity).apply {
        text = label
        textSize = 12f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(ContextCompat.getColor(activity, R.color.native_ink_secondary))
        setPadding(dp(activity, 6), dp(activity, 2), dp(activity, 6), dp(activity, 6))
        ViewCompat.setAccessibilityHeading(this, true)
    }

    private fun buildCloseCircle(activity: Activity, onClick: () -> Unit): ImageButton = ImageButton(activity).apply {
        setBackgroundResource(R.drawable.bg_native_circle)
        setImageResource(R.drawable.ic_native_close)
        setColorFilter(ContextCompat.getColor(activity, R.color.native_ink_secondary))
        scaleType = ImageView.ScaleType.CENTER
        contentDescription = "关闭"
        SpringMotion.attachSpringPress(this, 0.90f)
        setOnClickListener {
            runCatching { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
            onClick()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createBaseSheet(
        activity: Activity,
        title: String,
        subtitle: String,
        showTitleRow: Boolean = true
    ): Pair<Dialog, LinearLayout> {
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(activity, 16), dp(activity, 10), dp(activity, 16), dp(activity, 16))
            setBackgroundResource(R.drawable.bg_native_sheet)
        }

        // Full-header drag-to-dismiss zone
        val headerZone = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val handle = View(activity).apply {
            setBackgroundResource(R.drawable.bg_native_grabber)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        headerZone.addView(handle, LinearLayout.LayoutParams(dp(activity, 36), dp(activity, 4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(activity, if (showTitleRow) 12 else 10)
        })

        if (showTitleRow) {
            val titleRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val titleCol = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
            titleCol.addView(TextView(activity).apply {
                text = title
                setTextColor(ContextCompat.getColor(activity, R.color.native_ink))
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                textSize = 18.5f
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                ViewCompat.setAccessibilityHeading(this, true)
            })
            if (subtitle.isNotBlank()) {
                titleCol.addView(TextView(activity).apply {
                    text = subtitle
                    setTextColor(ContextCompat.getColor(activity, R.color.native_ink_secondary))
                    textSize = 12.5f
                    setPadding(0, dp(activity, 2), 0, 0)
                })
            }
            titleRow.addView(titleCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(activity, 4)
                marginEnd = dp(activity, 8)
            })
            titleRow.addView(buildCloseCircle(activity) { dialog.dismiss() }, LinearLayout.LayoutParams(dp(activity, 34), dp(activity, 34)))
            headerZone.addView(titleRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(activity, 12)
            })
        }

        var dragStartY = 0f
        headerZone.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { dragStartY = ev.rawY; true }
                MotionEvent.ACTION_MOVE -> {
                    val dy = (ev.rawY - dragStartY).coerceAtLeast(0f)
                    root.translationY = dy
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (root.translationY > dp(activity, 72)) dialog.dismiss()
                    else root.animate().translationY(0f).setDuration(220L).setInterpolator(SpringMotion.SPRING_SNAPPY).start()
                    true
                }
                else -> false
            }
        }
        root.addView(headerZone)
        return dialog to root
    }

    private fun buildActionPill(
        activity: Activity,
        label: String,
        primary: Boolean,
        danger: Boolean,
        onClick: () -> Unit
    ): TextView {
        return TextView(activity).apply {
            text = label
            gravity = Gravity.CENTER
            textSize = 14.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            when {
                primary -> {
                    setBackgroundResource(R.drawable.bg_cinema_tool_confirm)
                    setTextColor(0xFF111114.toInt())
                }
                danger -> {
                    setBackgroundResource(R.drawable.bg_bento_danger)
                    setTextColor(ContextCompat.getColor(activity, R.color.native_error))
                }
                else -> {
                    setBackgroundResource(R.drawable.bg_bento_tile)
                    setTextColor(ContextCompat.getColor(activity, R.color.native_ink))
                }
            }
            SpringMotion.attachSpringPress(this, 0.95f)
            setOnClickListener {
                runCatching { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
                onClick()
            }
        }
    }

    private fun showStyledDialog(
        activity: Activity,
        dialog: Dialog,
        root: View,
        focusInput: EditText? = null
    ) {
        dialog.setContentView(root)
        dialog.setCanceledOnTouchOutside(true)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            setDimAmount(if (AppThemeHelper.isNightActive(activity)) 0.48f else 0.24f)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            LiquidGlass.applyWindowGlassBlur(activity, this, surfaceBlurDp = 38, behindBlurDp = 24)
            if (focusInput != null) {
                setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
            }
        }
        dialog.show()
        val margin = dp(activity, 10)
        val width = min(activity.resources.displayMetrics.widthPixels - margin * 2, dp(activity, 560))
        dialog.window?.apply {
            setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
            attributes = attributes.apply { y = margin }
        }

        // Smooth spring slide-up entrance
        root.translationY = dp(activity, 48).toFloat()
        root.alpha = 0f
        root.animate()
            .translationY(0f)
            .alpha(1f)
            .setDuration(260L)
            .setInterpolator(SpringMotion.SPRING_GENTLE)
            .start()
        focusInput?.post { focusInput.requestFocus() }
    }

    private fun dp(activity: Context, value: Int): Int =
        (value * activity.resources.displayMetrics.density + 0.5f).toInt()

    /** FrameLayout that clips children cleanly to rounded corners on both GPU & software Canvas. */
    internal class RoundedClipFrame(
        context: Context,
        private val radiusPx: Float
    ) : FrameLayout(context) {
        private val clipPath = android.graphics.Path()
        private val clipRect = android.graphics.RectF()

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            clipRect.set(0f, 0f, w.toFloat(), h.toFloat())
            clipPath.reset()
            clipPath.addRoundRect(clipRect, radiusPx, radiusPx, android.graphics.Path.Direction.CW)
        }

        override fun dispatchDraw(canvas: android.graphics.Canvas) {
            val save = canvas.save()
            canvas.clipPath(clipPath)
            super.dispatchDraw(canvas)
            canvas.restoreToCount(save)
        }
    }

    /** ScrollView that strictly enforces [maxHeightPx] so sheets stay comfortably framed on screen. */
    private class MaxHeightScrollView(context: Context, private val maxHeightPx: Int) : ScrollView(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val capped = if (maxHeightPx > 0) {
                MeasureSpec.makeMeasureSpec(maxHeightPx, MeasureSpec.AT_MOST)
            } else heightMeasureSpec
            super.onMeasure(widthMeasureSpec, capped)
        }
    }
}
