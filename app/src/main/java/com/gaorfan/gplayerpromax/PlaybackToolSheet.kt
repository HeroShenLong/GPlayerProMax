package com.gaorfan.gplayerpromax

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.AttributeSet
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.roundToInt

internal data class PlaybackQuickTile(
    val label: String,
    val icon: Int,
    val tintColor: Int = GlassBottomSheet.TINT_AMBER,
    val active: Boolean = false,
    val keepOpen: Boolean = false,
    val action: () -> Unit
)

internal data class PlaybackSpeedChip(
    val label: String,
    val selected: Boolean,
    val opensSubpage: Boolean = false,
    val keepOpen: Boolean = false,
    val action: () -> Unit
)

internal data class PlaybackToolRow(
    val title: String,
    val detail: String = "",
    val icon: Int? = null,
    val tintColor: Int = GlassBottomSheet.TINT_AMBER,
    val badge: String = "",
    val selected: Boolean = false,
    val opensPage: Boolean = false,
    val keepOpen: Boolean = false,
    val interactive: Boolean = true,
    val action: () -> Unit = {}
)

internal data class PlaybackToolGroup(val label: String, val rows: List<PlaybackToolRow>)

internal data class PlaybackToolForm(
    val inputType: Int,
    val hint: String,
    val initialValue: String,
    val confirmLabel: String,
    /** Return an inline error or null on success. */
    val submit: (String) -> String?
)

internal data class PlaybackToolPage(
    val title: String,
    val subtitle: String = "",
    val quickTiles: List<PlaybackQuickTile> = emptyList(),
    val tileColumns: Int = 4,
    val speedChips: List<PlaybackSpeedChip> = emptyList(),
    val speedBarTitle: String = "快捷倍速",
    val groups: List<PlaybackToolGroup> = emptyList(),
    val form: PlaybackToolForm? = null,
    val scrollToSelected: Boolean = false,
    val customHeaderBuilder: ((Context) -> View)? = null
)

/**
 * V6.2 Obsidian Cinema Bento Control Center Sheet.
 *
 * Features:
 * - 4-column tactile quick-action & live-toggle squircle tiles at top
 * - Instant horizontal playback speed pill strip
 * - Grouped frosted Bento cards with tinted squircle icon badges & right-aligned value pills
 * - Smooth Shared-X-Axis slide transitions between main sheet and subpages
 * - Full-header swipe-down-to-dismiss with spring snap-back
 */
internal class PlaybackToolSheet(
    private val activity: ComponentActivity,
    private val onDismiss: () -> Unit
) {
    private data class History(val page: PlaybackToolPage, val scroll: android.os.Parcelable?)

    private var dialog: ComponentDialog? = null
    private var page: PlaybackToolPage? = null
    private var root: View? = null
    private var shuttingDown = false
    private val parents = ArrayDeque<History>()

    val isShowing: Boolean get() = dialog?.isShowing == true

    fun open(next: PlaybackToolPage) {
        if (activity.isFinishing || activity.isDestroyed || shuttingDown) return
        if (isShowing) {
            page?.let {
                val scroll = root?.findViewById<PlaybackToolList>(R.id.playbackToolList)
                    ?.layoutManager?.onSaveInstanceState()
                parents.addLast(History(it, scroll))
            }
            hideKeyboard()
            page = next
            render(next, slideDirection = 1)
            return
        }

        parents.clear()
        page = next
        val sheet = ComponentDialog(activity)
        val content = activity.layoutInflater.inflate(R.layout.playback_tool_sheet, null)
        dialog = sheet
        root = content
        sheet.requestWindowFeature(Window.FEATURE_NO_TITLE)
        sheet.setContentView(content)
        sheet.setCanceledOnTouchOutside(true)
        sheet.onBackPressedDispatcher.addCallback(sheet, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goBack()
        })
        sheet.setOnDismissListener {
            if (dialog !== sheet) return@setOnDismissListener
            dialog = null
            root = null
            page = null
            parents.clear()
            if (!shuttingDown && !activity.isFinishing && !activity.isDestroyed) onDismiss()
        }
        sheet.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.36f)
            setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            LiquidGlass.applyWindowGlassBlur(activity, this, surfaceBlurDp = 42, behindBlurDp = 26)
        }
        val closeBtn = content.findViewById<View>(R.id.playbackToolClose)
        val backBtn = content.findViewById<View>(R.id.playbackToolBack)
        SpringMotion.attachSpringPress(closeBtn, 0.90f)
        SpringMotion.attachSpringPress(backBtn, 0.90f)
        closeBtn.setOnClickListener { dismiss() }
        backBtn.setOnClickListener { goBack() }
        attachSwipeToDismiss(content)
        render(next, slideDirection = 0)
        sheet.show()
        resize()
        content.translationY = dp(48).toFloat()
        content.alpha = 0f
        content.animate()
            .translationY(0f)
            .alpha(1f)
            .setDuration(260L)
            .setInterpolator(SpringMotion.SPRING_GENTLE)
            .start()
        configureKeyboard(next, requestKeyboard = next.form != null)
    }

    /** Package-internal builder for Robolectric visual audit screenshots. */
    internal fun buildPreviewView(previewPage: PlaybackToolPage): View {
        val content = activity.layoutInflater.inflate(R.layout.playback_tool_sheet, null)
        root = content
        page = previewPage
        render(previewPage, slideDirection = 0)
        val config = activity.resources.configuration
        val landscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
        val bounds = playbackToolGeometry(config.screenWidthDp, config.screenHeightDp, landscape)
        content.findViewById<PlaybackToolList>(R.id.playbackToolList).heightCap = dp(bounds.listHeight)
        return content
    }

    fun resize() {
        val window = dialog?.window ?: return
        val content = root ?: return
        val config = activity.resources.configuration
        val landscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
        val bounds = playbackToolGeometry(config.screenWidthDp, config.screenHeightDp, landscape)
        val list = content.findViewById<PlaybackToolList>(R.id.playbackToolList)
        list.heightCap = dp(bounds.listHeight)
        window.setLayout(dp(bounds.width), ViewGroup.LayoutParams.WRAP_CONTENT)
        window.attributes = window.attributes.apply { y = dp(bounds.bottomGap) }
    }

    /** Updates the currently visible page in-place while preserving scroll position. */
    fun replaceCurrent(next: PlaybackToolPage) {
        if (!isShowing || activity.isFinishing || activity.isDestroyed || shuttingDown) return
        val scroll = root?.findViewById<PlaybackToolList>(R.id.playbackToolList)
            ?.layoutManager?.onSaveInstanceState()
        page = next
        render(next, savedScroll = scroll, slideDirection = 0)
    }

    fun dismiss() {
        hideKeyboard()
        dialog?.dismiss()
    }

    fun shutdown() {
        shuttingDown = true
        dismiss()
    }

    private fun goBack() {
        val previous = parents.removeLastOrNull()
        if (previous == null) {
            dismiss()
        } else {
            hideKeyboard()
            page = previous.page
            render(previous.page, previous.scroll, slideDirection = -1)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachSwipeToDismiss(content: View) {
        val dragZone = content.findViewById<View>(R.id.playbackToolDragZone) ?: return
        var startY = 0f
        dragZone.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { startY = ev.rawY; true }
                MotionEvent.ACTION_MOVE -> {
                    content.translationY = (ev.rawY - startY).coerceAtLeast(0f)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (content.translationY > dp(68)) dismiss()
                    else content.animate().translationY(0f).setDuration(220L).setInterpolator(SpringMotion.SPRING_SNAPPY).start()
                    true
                }
                else -> false
            }
        }
    }

    private fun render(
        current: PlaybackToolPage,
        savedScroll: android.os.Parcelable? = null,
        slideDirection: Int = 0
    ) {
        val content = root ?: return
        val title = content.findViewById<TextView>(R.id.playbackToolTitle)
        title.text = current.title
        ViewCompat.setAccessibilityHeading(title, true)
        ViewCompat.setAccessibilityPaneTitle(content, current.title)
        content.findViewById<View>(R.id.playbackToolBack).isVisible = parents.isNotEmpty()
        content.findViewById<TextView>(R.id.playbackToolSubtitle).apply {
            text = current.subtitle
            isVisible = current.subtitle.isNotBlank()
        }

        val list = content.findViewById<PlaybackToolList>(R.id.playbackToolList)
        val formView = content.findViewById<View>(R.id.playbackToolForm)
        val form = current.form
        list.isVisible = form == null
        formView.isVisible = form != null
        if (form == null) {
            val items = buildList {
                current.customHeaderBuilder?.let { add(ToolBlock.CustomHeader(it)) }
                if (current.quickTiles.isNotEmpty()) add(ToolBlock.TileGrid(current.quickTiles, current.tileColumns.coerceIn(2, 4)))
                if (current.speedChips.isNotEmpty()) add(ToolBlock.SpeedBar(current.speedBarTitle, current.speedChips))
                current.groups.forEach { group ->
                    if (group.rows.isNotEmpty()) {
                        if (group.rows.size > 14) {
                            if (group.label.isNotBlank()) add(ToolBlock.GroupHeader(group.label))
                            group.rows.forEachIndexed { idx, row ->
                                add(ToolBlock.VirtualRow(row, isFirst = idx == 0, isLast = idx == group.rows.lastIndex))
                            }
                        } else {
                            add(ToolBlock.GroupCard(group.label, group.rows))
                        }
                    }
                }
            }
            val adapter = BentoBlockAdapter(items) { row ->
                if (!row.interactive) return@BentoBlockAdapter
                if (!row.opensPage && !row.keepOpen) dismiss()
                row.action()
            }
            val manager = LinearLayoutManager(activity)
            list.layoutManager = manager
            list.adapter = adapter
            if (savedScroll != null) {
                manager.onRestoreInstanceState(savedScroll)
            } else if (current.scrollToSelected) {
                val selectedIdx = items.indexOfFirst { block ->
                    when (block) {
                        is ToolBlock.VirtualRow -> block.row.selected
                        is ToolBlock.GroupCard -> block.rows.any { it.selected }
                        else -> false
                    }
                }
                if (selectedIdx > 0) manager.scrollToPositionWithOffset(selectedIdx, dp(48))
            }
        } else {
            list.adapter = null
            val input = content.findViewById<EditText>(R.id.playbackToolInput)
            val error = content.findViewById<TextView>(R.id.playbackToolError)
            val confirm = content.findViewById<TextView>(R.id.playbackToolConfirm)
            input.inputType = form.inputType
            input.setSingleLine(true)
            input.hint = form.hint
            input.contentDescription = form.hint
            input.setText(form.initialValue)
            error.isVisible = false
            confirm.text = form.confirmLabel
            val submit: () -> Unit = {
                val result = form.submit(input.text.toString().trim())
                if (result == null) dismiss()
                else {
                    error.text = result
                    error.isVisible = true
                    input.requestFocus()
                }
            }
            confirm.setOnClickListener { submit() }
            input.setOnEditorActionListener { _, action, _ ->
                if (action != EditorInfo.IME_ACTION_DONE) false
                else { submit(); true }
            }
        }
        resize()
        if (isShowing) configureKeyboard(current, requestKeyboard = form != null)

        val animTarget = if (form == null) list else formView
        if (slideDirection != 0 && AppSettings(activity).uiAnimationEnabled) {
            val shift = dp(if (slideDirection > 0) 24 else -24).toFloat()
            animTarget.animate().cancel()
            animTarget.alpha = 0.15f
            animTarget.translationX = shift
            animTarget.animate()
                .alpha(1f)
                .translationX(0f)
                .setDuration(210L)
                .setInterpolator(SpringMotion.FLUID_OUT)
                .start()
        } else {
            animTarget.animate().cancel()
            animTarget.alpha = 1f
            animTarget.translationX = 0f
        }
    }

    private fun configureKeyboard(current: PlaybackToolPage, requestKeyboard: Boolean) {
        val window = dialog?.window ?: return
        window.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                if (current.form == null) WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                else WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
        )
        val content = root ?: return
        val controller = WindowCompat.getInsetsController(window, content)
        if (current.form == null) controller.hide(WindowInsetsCompat.Type.systemBars())
        else {
            controller.hide(WindowInsetsCompat.Type.statusBars())
            if (requestKeyboard) content.post {
                if (page !== current || !isShowing) return@post
                content.findViewById<EditText>(R.id.playbackToolInput).apply {
                    requestFocus()
                    selectAll()
                }
                controller.show(WindowInsetsCompat.Type.ime())
            }
        }
    }

    private fun hideKeyboard() {
        val window = dialog?.window ?: return
        val content = root ?: return
        if (page?.form != null) {
            WindowCompat.getInsetsController(window, content).hide(WindowInsetsCompat.Type.ime())
        }
    }

    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density).roundToInt()

    private sealed interface ToolBlock {
        data class CustomHeader(val builder: (Context) -> View) : ToolBlock
        data class TileGrid(val tiles: List<PlaybackQuickTile>, val columns: Int = 4) : ToolBlock
        data class SpeedBar(val title: String, val chips: List<PlaybackSpeedChip>) : ToolBlock
        data class GroupCard(val label: String, val rows: List<PlaybackToolRow>) : ToolBlock
        data class GroupHeader(val label: String) : ToolBlock
        data class VirtualRow(val row: PlaybackToolRow, val isFirst: Boolean, val isLast: Boolean) : ToolBlock
    }

    private inner class BentoBlockAdapter(
        private val blocks: List<ToolBlock>,
        private val onRowAction: (PlaybackToolRow) -> Unit
    ) : RecyclerView.Adapter<BentoBlockAdapter.BlockHolder>() {

        override fun getItemCount(): Int = blocks.size
        override fun getItemViewType(position: Int): Int = when (blocks[position]) {
            is ToolBlock.TileGrid -> 0
            is ToolBlock.SpeedBar -> 1
            is ToolBlock.GroupCard -> 2
            is ToolBlock.GroupHeader -> 3
            is ToolBlock.VirtualRow -> 4
            is ToolBlock.CustomHeader -> 5
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BlockHolder {
            val container = LinearLayout(parent.context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            return BlockHolder(container)
        }

        override fun onBindViewHolder(holder: BlockHolder, position: Int) {
            val host = holder.container
            host.removeAllViews()
            when (val block = blocks[position]) {
                is ToolBlock.CustomHeader -> {
                    val custom = block.builder(activity)
                    host.addView(custom, LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(10) })
                }
                is ToolBlock.TileGrid -> bindTileGrid(host, block.tiles, block.columns)
                is ToolBlock.SpeedBar -> bindSpeedBar(host, block.title, block.chips)
                is ToolBlock.GroupCard -> bindGroupCard(host, block.label, block.rows)
                is ToolBlock.GroupHeader -> bindGroupHeader(host, block.label)
                is ToolBlock.VirtualRow -> bindVirtualRow(host, block)
            }
        }

        private fun bindTileGrid(host: LinearLayout, tiles: List<PlaybackQuickTile>, columns: Int) {
            val cols = columns.coerceIn(2, 4)
            tiles.chunked(cols).forEachIndexed { rowIdx, rowTiles ->
                val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                rowTiles.forEachIndexed { colIdx, tile ->
                    val card = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        setBackgroundResource(R.drawable.bg_cinema_bento_tile)
                        isSelected = tile.active
                        setPadding(dp(4), dp(10), dp(4), dp(9))
                        isClickable = true
                        isFocusable = true
                        SpringMotion.attachSpringPress(this, 0.93f)
                        setOnClickListener {
                            runCatching { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
                            if (!tile.keepOpen) dismiss()
                            tile.action()
                        }
                    }
                    card.addView(buildCinemaIconBadge(tile.icon, tile.tintColor, active = tile.active, sizeDp = 30, iconDp = 16))
                    card.addView(TextView(activity).apply {
                        text = tile.label
                        textSize = 11.5f
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        gravity = Gravity.CENTER
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setTextColor(ContextCompat.getColor(
                            activity,
                            if (tile.active) R.color.native_playhead_dark else R.color.native_cinema_ink
                        ))
                        setPadding(0, dp(6), 0, 0)
                    })
                    row.addView(card, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (colIdx > 0) marginStart = dp(7)
                    })
                }
                host.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = if (rowIdx < (tiles.size - 1) / cols) dp(7) else dp(10)
                })
            }
        }

        private fun bindSpeedBar(host: LinearLayout, title: String, chips: List<PlaybackSpeedChip>) {
            if (title.isNotBlank()) {
                host.addView(TextView(activity).apply {
                    text = title
                    textSize = 11.5f
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    setTextColor(ContextCompat.getColor(activity, R.color.native_cinema_secondary))
                    setPadding(dp(4), 0, dp(4), dp(6))
                })
            }
            val strip = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            chips.forEachIndexed { idx, chip ->
                val pill = TextView(activity).apply {
                    text = chip.label
                    textSize = 12f
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    fontFeatureSettings = "tnum"
                    gravity = Gravity.CENTER
                    maxLines = 1
                    setBackgroundResource(R.drawable.bg_cinema_bento_tile)
                    isSelected = chip.selected
                    setTextColor(ContextCompat.getColor(
                        activity,
                        if (chip.selected) R.color.native_playhead_dark else R.color.native_cinema_ink
                    ))
                    setPadding(dp(2), dp(8), dp(2), dp(8))
                    isClickable = true
                    isFocusable = true
                    SpringMotion.attachSpringPress(this, 0.94f)
                    setOnClickListener {
                        runCatching { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
                        if (!chip.opensSubpage && !chip.keepOpen) dismiss()
                        chip.action()
                    }
                }
                strip.addView(pill, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = dp(6)
                })
            }
            host.addView(strip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            })
        }

        private fun bindGroupCard(host: LinearLayout, label: String, rows: List<PlaybackToolRow>) {
            if (label.isNotBlank()) {
                host.addView(TextView(activity).apply {
                    text = label
                    textSize = 11.5f
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    setTextColor(ContextCompat.getColor(activity, R.color.native_cinema_secondary))
                    setPadding(dp(4), dp(2), dp(4), dp(6))
                    ViewCompat.setAccessibilityHeading(this, true)
                })
            }
            val card = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_cinema_bento_group)
                clipToOutline = true
            }
            rows.forEachIndexed { idx, rowSpec ->
                if (idx > 0) {
                    card.addView(View(activity).apply {
                        setBackgroundColor(0x1CFFFFFF)
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply {
                        marginStart = dp(if (rowSpec.icon != null) 55 else 14)
                        marginEnd = dp(14)
                    })
                }
                val itemView = activity.layoutInflater.inflate(R.layout.item_playback_tool, card, false)
                bindRowView(itemView, rowSpec)
                card.addView(itemView)
            }
            host.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            })
        }

        private fun bindGroupHeader(host: LinearLayout, label: String) {
            host.addView(TextView(activity).apply {
                text = label
                textSize = 11.5f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(ContextCompat.getColor(activity, R.color.native_cinema_secondary))
                setPadding(dp(4), dp(2), dp(4), dp(6))
                ViewCompat.setAccessibilityHeading(this, true)
            })
        }

        private fun bindVirtualRow(host: LinearLayout, block: ToolBlock.VirtualRow) {
            val r = dp(16).toFloat()
            val topR = if (block.isFirst) r else 0f
            val botR = if (block.isLast) r else 0f
            val card = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadii = floatArrayOf(topR, topR, topR, topR, botR, botR, botR, botR)
                    setColor(ContextCompat.getColor(activity, R.color.native_cinema_bento_group))
                }
                clipToOutline = true
            }
            if (!block.isFirst) {
                card.addView(View(activity).apply {
                    setBackgroundColor(0x1CFFFFFF)
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply {
                    marginStart = dp(if (block.row.icon != null) 55 else 14)
                    marginEnd = dp(14)
                })
            }
            val itemView = activity.layoutInflater.inflate(R.layout.item_playback_tool, card, false)
            bindRowView(itemView, block.row)
            card.addView(itemView)
            host.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                if (block.isLast) bottomMargin = dp(10)
            })
        }

        private fun bindRowView(view: View, row: PlaybackToolRow) {
            val iconFrame = view.findViewById<FrameLayout>(R.id.playbackToolIconFrame)
            val icon = view.findViewById<ImageView>(R.id.playbackToolRowIcon)
            val title = view.findViewById<TextView>(R.id.playbackToolRowTitle)
            val detail = view.findViewById<TextView>(R.id.playbackToolRowDetail)
            val badge = view.findViewById<TextView>(R.id.playbackToolRowBadge)
            val trailing = view.findViewById<ImageView>(R.id.playbackToolRowTrailing)

            title.text = row.title
            title.setTextColor(ContextCompat.getColor(
                activity,
                if (row.selected) R.color.native_playhead_dark else R.color.native_cinema_ink
            ))

            if (row.badge.isNotBlank()) {
                badge.text = row.badge
                badge.isVisible = true
                detail.text = row.detail
                detail.isVisible = row.detail.isNotBlank()
            } else if (!row.interactive && row.detail.isNotBlank()) {
                // Telemetry / Media Info key-value layout
                badge.text = row.detail
                badge.isVisible = true
                badge.maxWidth = dp(210)
                detail.isVisible = false
            } else {
                badge.isVisible = false
                detail.text = row.detail
                detail.isVisible = row.detail.isNotBlank()
            }

            if (row.icon != null) {
                iconFrame.isVisible = true
                val r = Color.red(row.tintColor)
                val g = Color.green(row.tintColor)
                val b = Color.blue(row.tintColor)
                iconFrame.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(9).toFloat()
                    setColor(if (row.selected) row.tintColor else Color.argb(46, r, g, b))
                }
                icon.setImageResource(row.icon)
                icon.setColorFilter(if (row.selected) 0xFF111114.toInt() else row.tintColor)
            } else {
                iconFrame.isVisible = false
            }

            trailing.isVisible = row.selected || (row.opensPage && row.interactive)
            if (row.selected) {
                trailing.setImageResource(R.drawable.ic_native_check)
                trailing.setColorFilter(ContextCompat.getColor(activity, R.color.native_playhead_dark))
            } else if (row.opensPage) {
                trailing.setImageResource(R.drawable.ic_chevron_right)
                trailing.setColorFilter(ContextCompat.getColor(activity, R.color.native_cinema_secondary))
            }

            view.isSelected = row.selected
            view.isClickable = row.interactive
            view.isFocusable = row.interactive
            if (row.interactive) {
                view.setOnClickListener {
                    runCatching { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
                    onRowAction(row)
                }
            } else {
                view.setOnClickListener(null)
            }
        }

        private fun buildCinemaIconBadge(iconRes: Int, tint: Int, active: Boolean, sizeDp: Int, iconDp: Int): FrameLayout {
            val r = Color.red(tint)
            val g = Color.green(tint)
            val b = Color.blue(tint)
            return FrameLayout(activity).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp((sizeDp * 0.30f).roundToInt()).toFloat()
                    setColor(if (active) 0xFFF3B954.toInt() else Color.argb(46, r, g, b))
                }
                addView(ImageView(activity).apply {
                    setImageResource(iconRes)
                    setColorFilter(if (active) 0xFF111114.toInt() else tint)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }, FrameLayout.LayoutParams(dp(iconDp), dp(iconDp), Gravity.CENTER))
            }.also {
                it.layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
            }
        }

        inner class BlockHolder(val container: LinearLayout) : RecyclerView.ViewHolder(container)
    }
}

class PlaybackToolList @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : RecyclerView(context, attrs) {
    var heightCap = Int.MAX_VALUE
        set(value) {
            if (value == field) return
            field = value
            requestLayout()
        }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val mode = MeasureSpec.getMode(heightSpec)
        val height = if (mode == MeasureSpec.UNSPECIFIED) heightCap else minOf(heightCap, MeasureSpec.getSize(heightSpec))
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(height, if (mode == MeasureSpec.EXACTLY) mode else MeasureSpec.AT_MOST))
    }
}
