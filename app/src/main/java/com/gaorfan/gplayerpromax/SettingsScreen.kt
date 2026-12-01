package com.gaorfan.gplayerpromax

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import java.util.Locale
import kotlin.math.roundToInt

internal data class SettingItem(
    val title: String,
    val description: String,
    val keywords: String = "",
    val value: () -> String = { "" },
    val checked: (() -> Boolean)? = null,
    val destructive: Boolean = false,
    val icon: Int? = null,
    val tintColor: Int = GlassBottomSheet.TINT_AMBER,
    val run: () -> Unit
)

internal data class SettingGroup(val title: String, val items: List<SettingItem>)

internal data class SettingSection(
    val title: String,
    val subtitle: String,
    val icon: Int,
    val area: String,
    val groups: List<SettingGroup>,
    val tintColor: Int = GlassBottomSheet.TINT_AMBER
)

/**
 * V6.2 Redesigned Bento Glass Settings Experience.
 * Features:
 * - Compact brand identity hero card
 * - Semantic tinted squircle icon badges across shortcuts & categories (iOS 26 / HyperOS 3 inspired)
 * - Frosted value pills & modern 48x28dp pill switches
 * - Smooth Shared-X-Axis slide-fade transitions between Settings root and subpages
 */
internal class SettingsScreen(
    private val activity: Activity,
    private val root: View,
    private val sections: List<SettingSection>,
    private val quickItems: List<SettingItem>,
    private val onClose: () -> Unit
) {
    private val scroll = root.findViewById<ScrollView>(R.id.settingsScroll)
    private val content = root.findViewById<LinearLayout>(R.id.settingsContent)
    private val title = root.findViewById<TextView>(R.id.settingsScreenTitle)
    private val search = root.findViewById<EditText>(R.id.settingsSearchInput)
    private val searchRow = root.findViewById<View>(R.id.settingsSearchRow)
    private val clearSearch = root.findViewById<View>(R.id.settingsClearSearch)
    private var currentSection: SettingSection? = null
    private var rootScroll = 0
    private var oneColumnShortcuts = false
    private var ignoreSearch = false
    private val valueBindings = mutableListOf<() -> Unit>()
    private val index = sections.flatMap { section ->
        section.groups.flatMap { group ->
            group.items.map { item -> SearchEntry(item, "${section.title} · ${group.title}") }
        }
    }

    private data class SearchEntry(val item: SettingItem, val path: String)

    init {
        val navUp = root.findViewById<View>(R.id.settingsNavigateUp)
        val doneBtn = root.findViewById<View>(R.id.settingsDone)
        SpringMotion.attachSpringPress(navUp, 0.90f)
        SpringMotion.attachSpringPress(doneBtn, 0.93f)
        navUp.setOnClickListener {
            runCatching { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
            if (!goBack()) close()
        }
        doneBtn.setOnClickListener {
            runCatching { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
            close()
        }
        clearSearch.setOnClickListener { search.text.clear() }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (!ignoreSearch && currentSection == null) render(0, slideDirection = 0)
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        search.setOnEditorActionListener { _, action, _ ->
            if (action != EditorInfo.IME_ACTION_SEARCH) return@setOnEditorActionListener false
            hideKeyboard()
            true
        }
        root.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            if (right - left != oldRight - oldLeft) {
                val inset = maxOf(dp(14), (right - left - dp(660)) / 2)
                content.setPadding(inset, content.paddingTop, inset, content.paddingBottom)
                searchRow.layoutParams = (searchRow.layoutParams as LinearLayout.LayoutParams).apply {
                    marginStart = inset
                    marginEnd = inset
                }
                val oneColumn = activity.resources.configuration.fontScale >= 1.4f && right - left < dp(420)
                if (oneColumn != oneColumnShortcuts) {
                    oneColumnShortcuts = oneColumn
                    if (root.isVisible && currentSection == null && search.text.isBlank()) render(scroll.scrollY, slideDirection = 0)
                }
            }
        }
    }

    fun open() {
        currentSection = null
        rootScroll = 0
        ignoreSearch = true
        search.text.clear()
        ignoreSearch = false
        search.clearFocus()
        render(0, slideDirection = 0)
    }

    internal fun openSectionForAudit(sectionIndex: Int) {
        currentSection = sections.getOrNull(sectionIndex)
        render(0, slideDirection = 0)
    }

    fun hideKeyboard() {
        WindowCompat.getInsetsController(activity.window, search).hide(WindowInsetsCompat.Type.ime())
        search.clearFocus()
    }

    fun goBack(): Boolean {
        if (currentSection != null) {
            currentSection = null
            render(rootScroll, slideDirection = -1)
            return true
        }
        if (search.text.isNotEmpty() || search.hasFocus()) {
            hideKeyboard()
            search.text.clear()
            return true
        }
        return false
    }

    fun updateValues() {
        valueBindings.forEach { it() }
    }

    private fun close() {
        hideKeyboard()
        onClose()
    }

    private fun render(position: Int, slideDirection: Int) {
        val section = currentSection
        val query = search.text.toString()
        title.text = section?.title ?: "设置"
        searchRow.isVisible = section == null
        clearSearch.isVisible = query.isNotBlank()
        content.removeAllViews()
        valueBindings.clear()
        when {
            section != null -> {
                renderSectionBanner(section)
                section.groups.forEach { group ->
                    val container = cluster(group.title)
                    group.items.forEach { appendRow(container, it) }
                }
            }
            query.isNotBlank() -> renderResults(query)
            else -> renderHome()
        }
        scroll.post { scroll.scrollTo(0, position) }

        if (slideDirection != 0 && AppSettings(activity).uiAnimationEnabled) {
            val shift = dp(if (slideDirection > 0) 24 else -24).toFloat()
            content.animate().cancel()
            content.alpha = 0.15f
            content.translationX = shift
            content.animate()
                .alpha(1f)
                .translationX(0f)
                .setDuration(220L)
                .setInterpolator(SpringMotion.FLUID_OUT)
                .start()
        } else {
            content.animate().cancel()
            content.alpha = 1f
            content.translationX = 0f
        }
    }

    private fun renderHome() {
        renderBrandBanner()
        renderShortcuts()
        sections.groupBy { it.area }.forEach { (label, categories) ->
            val panel = cluster(label)
            categories.forEach { section ->
                appendRow(
                    panel = panel,
                    item = SettingItem(section.title, section.subtitle) {
                        hideKeyboard()
                        rootScroll = scroll.scrollY
                        currentSection = section
                        render(0, slideDirection = 1)
                    },
                    icon = section.icon,
                    tintColor = section.tintColor
                )
            }
        }
    }

    private fun renderBrandBanner() {
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_settings_cluster)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        val iconWrap = GlassBottomSheet.RoundedClipFrame(activity, dp(11).toFloat())
        val icon = NativeBrandMarkView(activity).apply {
            setImageResource(R.drawable.brand_v5_header)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
        iconWrap.addView(icon, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        card.addView(iconWrap, LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(12) })

        val col = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val titleRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        titleRow.addView(TextView(activity).apply {
            text = activity.getString(R.string.app_name)
            textSize = 15.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(color(R.color.text_primary))
        })
        titleRow.addView(TextView(activity).apply {
            text = "7.3"
            textSize = 10f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            fontFeatureSettings = "tnum"
            setTextColor(color(R.color.native_amber_text))
            setBackgroundResource(R.drawable.bg_v5_quick_chip_accent)
            setPadding(dp(7), dp(1), dp(7), dp(1))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(7)
        })
        col.addView(titleRow)
        col.addView(TextView(activity).apply {
            text = "120Hz HyperFluid 影院引擎 · 双核硬/软解"
            textSize = 11.5f
            setTextColor(color(R.color.text_secondary))
            setPadding(0, dp(2), 0, 0)
        })
        card.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        content.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(8)
        })
    }

    private fun renderSectionBanner(section: SettingSection) {
        val banner = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_settings_cluster)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        banner.addView(
            GlassBottomSheet.buildTintedIconBadge(activity, section.icon, section.tintColor, sizeDp = 40, iconDp = 20),
            LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(12) }
        )
        val col = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        col.addView(TextView(activity).apply {
            text = section.title
            textSize = 16f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(color(R.color.text_primary))
        })
        col.addView(TextView(activity).apply {
            text = section.subtitle
            textSize = 12f
            setTextColor(color(R.color.text_secondary))
            setPadding(0, dp(2), 0, 0)
        })
        banner.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        content.addView(banner, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(8)
        })
    }

    private fun renderShortcuts() {
        addHeading("常用快捷")
        val rows = quickItems.chunked(if (oneColumnShortcuts) 1 else 2)
        rows.forEach { items ->
            val line = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                content.addView(this, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
            }
            items.forEachIndexed { index, item ->
                val tile = activity.layoutInflater.inflate(R.layout.settings_shortcut, line, false)
                val iconFrame = tile.findViewById<FrameLayout>(R.id.shortcutIconFrame)
                val iconView = tile.findViewById<ImageView>(R.id.shortcutIcon)
                val label = tile.findViewById<TextView>(R.id.shortcutLabel)
                val value = tile.findViewById<TextView>(R.id.shortcutValue)
                if (item.icon != null) {
                    applyIconBadgeStyle(iconFrame, iconView, item.icon, item.tintColor, cornerDp = 8.5f)
                } else {
                    iconFrame.isVisible = false
                }
                label.text = item.title
                fun bind() {
                    value.text = item.value()
                    tile.contentDescription = "${item.title}，${value.text}"
                }
                bind()
                valueBindings.add(::bind)
                SpringMotion.attachCardPress(tile, 0.965f)
                tile.setOnClickListener {
                    runCatching { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
                    if (search.hasFocus()) hideKeyboard()
                    item.run()
                    updateValues()
                }
                line.addView(tile, LinearLayout.LayoutParams(0, -1, 1f).apply {
                    if (index > 0) marginStart = dp(8)
                })
            }
        }
    }

    private fun renderResults(query: String) {
        val results = index.mapNotNull { entry ->
            settingSearchScore(query, entry.item.title, "${entry.item.keywords} ${entry.item.description} ${entry.path}")
                ?.let { score -> entry to score }
        }.sortedByDescending { it.second }
        val panel = cluster(if (results.isEmpty()) "搜索结果" else "搜索结果 · ${results.size}")
        if (results.isEmpty()) {
            appendRow(panel, SettingItem("没有匹配的设置", "试试「继续观看」「解码」「行数」或「缓存」。") {}, enabled = false)
        } else {
            results.forEach { (entry, _) -> appendRow(panel, entry.item, context = entry.path) }
        }
    }

    private fun cluster(label: String): LinearLayout {
        addHeading(label)
        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_settings_cluster)
            clipToOutline = true
            content.addView(this, LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(10)
            })
        }
    }

    private fun addHeading(label: String) {
        content.addView(TextView(activity).apply {
            text = label
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(color(R.color.text_secondary))
            setPadding(dp(6), dp(8), dp(6), dp(6))
            ViewCompat.setAccessibilityHeading(this, true)
        }, LinearLayout.LayoutParams(-1, -2))
    }

    private fun appendRow(
        panel: LinearLayout,
        item: SettingItem,
        icon: Int? = null,
        tintColor: Int = GlassBottomSheet.TINT_AMBER,
        context: String? = null,
        enabled: Boolean = true
    ) {
        if (panel.childCount > 0) panel.addView(View(activity).apply {
            setBackgroundColor(color(R.color.outline))
            alpha = 0.65f
        }, LinearLayout.LayoutParams(-1, 1).apply {
            marginStart = dp(if (icon != null) 62 else 14)
            marginEnd = dp(14)
        })
        val row = activity.layoutInflater.inflate(R.layout.settings_item, panel, false)
        val label = row.findViewById<TextView>(R.id.settingLabel)
        val subtitle = row.findViewById<TextView>(R.id.settingSubtitle)
        val value = row.findViewById<TextView>(R.id.settingValue)
        val toggle = row.findViewById<Switch>(R.id.settingSwitch)
        val arrow = row.findViewById<View>(R.id.settingChevron)
        val iconFrame = row.findViewById<FrameLayout>(R.id.settingIconFrame)
        val iconView = row.findViewById<ImageView>(R.id.settingIcon)

        label.text = item.title
        if (item.destructive) label.setTextColor(color(R.color.native_error))
        subtitle.text = context ?: item.description
        subtitle.isVisible = subtitle.text.isNotBlank()
        if (icon != null) {
            iconFrame.isVisible = true
            applyIconBadgeStyle(iconFrame, iconView, icon, tintColor, cornerDp = 10.5f)
        }
        toggle.isVisible = item.checked != null
        toggle.isClickable = false
        toggle.isFocusable = false
        arrow.isVisible = enabled && item.checked == null
        fun bind() {
            val current = item.value()
            value.isVisible = item.checked == null && current.isNotBlank()
            value.text = current
            item.checked?.let { toggle.isChecked = it() }
            row.contentDescription = listOf(item.title, subtitle.text.takeIf { subtitle.isVisible }, current)
                .filterNotNull().filter { it.isNotBlank() }.joinToString("，")
        }
        if (enabled) {
            row.isFocusable = true
            row.setOnClickListener {
                runCatching { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
                if (search.hasFocus()) hideKeyboard()
                item.run()
                updateValues()
            }
        }
        bind()
        valueBindings.add(::bind)
        panel.addView(row)
    }

    private fun applyIconBadgeStyle(frame: FrameLayout, img: ImageView, iconRes: Int, tint: Int, cornerDp: Float) {
        val dark = AppThemeHelper.isNightActive(activity)
        val r = Color.red(tint)
        val g = Color.green(tint)
        val b = Color.blue(tint)
        frame.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = cornerDp * activity.resources.displayMetrics.density
            setColor(Color.argb(if (dark) 42 else 30, r, g, b))
        }
        val fg = if (dark) tint else Color.rgb((r * 0.72f).roundToInt(), (g * 0.72f).roundToInt(), (b * 0.72f).roundToInt())
        img.setImageResource(iconRes)
        img.setColorFilter(fg)
    }

    private fun color(id: Int) = ContextCompat.getColor(activity, id)
    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density + 0.5f).toInt()
}

internal fun settingSearchScore(query: String, title: String, terms: String): Int? {
    fun normalize(value: String) = value.lowercase(Locale.ROOT).filter(Char::isLetterOrDigit)
    val tokens = query.trim().split(Regex("\\s+")).map(::normalize).filter(String::isNotEmpty)
    if (tokens.isEmpty()) return null
    val name = normalize(title)
    val body = normalize(terms)
    if (tokens.any { it !in name && it !in body }) return null
    val joined = tokens.joinToString("")
    return when {
        name == joined -> 100
        name.startsWith(joined) -> 80
        joined in name -> 60
        else -> tokens.count { it in name } * 10
    }
}
