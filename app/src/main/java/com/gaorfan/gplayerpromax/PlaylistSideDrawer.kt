package com.gaorfan.gplayerpromax

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

/**
 * V6.2 Floating Obsidian Bento Side Playlist Drawer inside PlayerActivity.
 * - Matches the unified 26dp floating glass aesthetic with proper system/cutout safe insets
 * - Supports swipe-right-to-close gesture with spring snap-back
 * - Active episode highlighted with glowing molten-amber pill & "播放中" badge
 */
internal class PlaylistSideDrawer(
    private val context: Context,
    private val host: FrameLayout,
    private val onSelectIndex: (Int) -> Unit,
    private val onVisibilityChanged: (Boolean) -> Unit
) {
    private val density = context.resources.displayMetrics.density
    private var container: FrameLayout? = null
    private var panel: LinearLayout? = null
    private var titleView: TextView? = null
    private var subtitleView: TextView? = null
    private var recyclerView: RecyclerView? = null
    private var scrimView: View? = null

    val isOpen: Boolean get() = container?.visibility == View.VISIBLE

    fun open(albumTitle: String, titles: List<String>, activeIndex: Int) {
        ensureViews()
        val root = container ?: return
        val drawer = panel ?: return
        val scrim = scrimView ?: return
        val list = recyclerView ?: return

        applySafeInsets(drawer)
        titleView?.text = albumTitle.ifBlank { "播放队列" }
        subtitleView?.text = "共 ${titles.size} 集 · 第 ${activeIndex + 1} 集播放中"
        val adapter = EpisodeAdapter(titles, activeIndex) { index ->
            close()
            onSelectIndex(index)
        }
        list.adapter = adapter
        list.scrollToPosition((activeIndex - 2).coerceAtLeast(0))

        val drawerWidth = minOf((host.width * 0.72f).toInt().coerceAtLeast(dp(264)), dp(340))
        drawer.layoutParams = (drawer.layoutParams as FrameLayout.LayoutParams).apply {
            width = drawerWidth
        }

        root.visibility = View.VISIBLE
        scrim.alpha = 0f
        scrim.animate().alpha(1f).setDuration(220L).start()
        LiquidGlass.setBackdropBlur(host.findViewById(R.id.playerView), enabled = true, radiusDp = 18f)

        drawer.translationX = drawerWidth.toFloat()
        drawer.animate()
            .translationX(0f)
            .setDuration(290L)
            .setInterpolator(SpringMotion.SPRING_GENTLE)
            .start()
        onVisibilityChanged(true)
    }

    /** Package-internal synchronous opener for Robolectric visual audit screenshots. */
    internal fun openImmediateForAudit(albumTitle: String, titles: List<String>, activeIndex: Int) {
        ensureViews()
        val root = container ?: return
        val drawer = panel ?: return
        val scrim = scrimView ?: return
        val list = recyclerView ?: return
        applySafeInsets(drawer)
        titleView?.text = albumTitle.ifBlank { "播放队列" }
        subtitleView?.text = "共 ${titles.size} 集 · 第 ${activeIndex + 1} 集播放中"
        list.adapter = EpisodeAdapter(titles, activeIndex) {}
        list.scrollToPosition((activeIndex - 2).coerceAtLeast(0))
        val drawerWidth = minOf((host.width * 0.72f).toInt().coerceAtLeast(dp(264)), dp(340))
        drawer.layoutParams = (drawer.layoutParams as FrameLayout.LayoutParams).apply { width = drawerWidth }
        root.visibility = View.VISIBLE
        scrim.alpha = 1f
        drawer.translationX = 0f
    }

    fun close() {
        val root = container ?: return
        if (root.visibility != View.VISIBLE) return
        val drawer = panel ?: return
        val scrim = scrimView ?: return
        scrim.animate().alpha(0f).setDuration(180L).start()
        drawer.animate()
            .translationX(drawer.width.toFloat().coerceAtLeast(dp(300).toFloat()))
            .setDuration(200L)
            .setInterpolator(SpringMotion.FLUID_IN)
            .withEndAction {
                root.visibility = View.GONE
                drawer.translationX = 0f
                LiquidGlass.setBackdropBlur(host.findViewById(R.id.playerView), enabled = false)
                onVisibilityChanged(false)
            }
            .start()
    }

    private fun applySafeInsets(drawer: View) {
        val insets = ViewCompat.getRootWindowInsets(host)?.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        )
        val topPad = (insets?.top ?: 0) + dp(18)
        val bottomPad = (insets?.bottom ?: 0) + dp(16)
        val endPad = (insets?.right ?: 0) + dp(14)
        drawer.setPadding(dp(14), topPad, endPad, bottomPad)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun ensureViews() {
        if (container != null) return
        val root = FrameLayout(context).apply {
            visibility = View.GONE
        }
        val scrim = View(context).apply {
            setBackgroundColor(0x70000000)
            isClickable = true
            setOnClickListener { close() }
        }
        root.addView(scrim, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val drawer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_cinema_drawer_panel)
            setPadding(dp(14), dp(22), dp(14), dp(18))
            isClickable = true
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val tvTitle = TextView(context).apply {
            textSize = 17.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(ContextCompat.getColor(context, R.color.native_cinema_ink))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val tvSub = TextView(context).apply {
            textSize = 12f
            fontFeatureSettings = "tnum"
            setTextColor(ContextCompat.getColor(context, R.color.native_playhead_dark))
            maxLines = 1
            setPadding(0, dp(2), 0, 0)
        }
        titleBox.addView(tvTitle)
        titleBox.addView(tvSub)
        header.addView(titleBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(8)
        })

        val closeBtn = ImageButton(context).apply {
            setBackgroundResource(R.drawable.bg_cinema_tool_close)
            setImageResource(R.drawable.ic_native_close)
            setColorFilter(ContextCompat.getColor(context, R.color.native_cinema_ink))
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = "关闭选集抽屉"
            SpringMotion.attachSpringPress(this, 0.90f)
            setOnClickListener { close() }
        }
        header.addView(closeBtn, LinearLayout.LayoutParams(dp(36), dp(36)))

        // Swipe-right on header to dismiss smoothly
        var dragStartX = 0f
        header.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { dragStartX = ev.rawX; true }
                MotionEvent.ACTION_MOVE -> {
                    drawer.translationX = (ev.rawX - dragStartX).coerceAtLeast(0f)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (drawer.translationX > dp(64)) close()
                    else drawer.animate().translationX(0f).setDuration(220L).setInterpolator(SpringMotion.SPRING_SNAPPY).start()
                    true
                }
                else -> false
            }
        }

        drawer.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(12)
        })

        val rv = RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context)
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            clipToPadding = false
        }
        drawer.addView(rv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        root.addView(drawer, FrameLayout.LayoutParams(dp(300), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END).apply {
            topMargin = dp(8)
            bottomMargin = dp(8)
        })
        host.addView(root, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        container = root
        panel = drawer
        scrimView = scrim
        titleView = tvTitle
        subtitleView = tvSub
        recyclerView = rv
    }

    private fun dp(v: Int): Int = (v * density + 0.5f).toInt()

    private inner class EpisodeAdapter(
        private val titles: List<String>,
        private val activeIndex: Int,
        private val onClick: (Int) -> Unit
    ) : RecyclerView.Adapter<EpisodeAdapter.Holder>() {

        override fun getItemCount(): Int = titles.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val row = LinearLayout(parent.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(11), dp(11), dp(11), dp(11))
                setBackgroundResource(R.drawable.bg_cinema_bento_tile)
                isClickable = true
                isFocusable = true
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(6)
                }
            }
            val num = TextView(parent.context).apply {
                textSize = 11.5f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                fontFeatureSettings = "tnum"
                gravity = Gravity.CENTER
            }
            val label = TextView(parent.context).apply {
                textSize = 13.5f
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            }
            val playingPill = TextView(parent.context).apply {
                text = "播放中"
                textSize = 10f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(0xFF111114.toInt())
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(999).toFloat()
                    setColor(0xFFF3B954.toInt())
                }
                setPadding(dp(7), dp(2), dp(7), dp(2))
                visibility = View.GONE
            }
            row.addView(num, LinearLayout.LayoutParams(dp(26), dp(26)).apply {
                marginEnd = dp(10)
            })
            row.addView(label, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(playingPill, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(8)
            })
            return Holder(row, num, label, playingPill)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val active = position == activeIndex
            holder.itemView.isSelected = active
            holder.num.text = if (active) "▶" else "${position + 1}"
            holder.num.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(8).toFloat()
                setColor(if (active) 0x38F3B954 else 0x1AFFFFFF)
            }
            holder.num.setTextColor(
                ContextCompat.getColor(
                    context,
                    if (active) R.color.native_playhead_dark else R.color.native_cinema_secondary
                )
            )
            holder.label.text = titles[position]
            holder.label.typeface = Typeface.create(if (active) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
            holder.label.setTextColor(
                ContextCompat.getColor(
                    context,
                    if (active) R.color.native_playhead_dark else R.color.native_cinema_ink
                )
            )
            holder.playingPill.visibility = if (active) View.VISIBLE else View.GONE
            holder.itemView.setOnClickListener {
                runCatching { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
                onClick(position)
            }
        }

        inner class Holder(
            view: View,
            val num: TextView,
            val label: TextView,
            val playingPill: TextView
        ) : RecyclerView.ViewHolder(view)
    }
}
