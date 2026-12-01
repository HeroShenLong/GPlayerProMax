package com.gaorfan.gplayerpromax

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

/**
 * V6.2 Unified Obsidian Cinema 12-Frame Storyboard Scene Wall.
 * Matches the floating 26dp Bento Glass design language with swipe-down dismissal,
 * glowing active-frame highlight, and adaptive 3x4 / 4x3 scene grid.
 */
internal class StoryboardSheet(
    private val activity: Activity,
    private val durationMs: Long,
    private val currentPositionMs: Long,
    private val frameLoader: (Long) -> Bitmap?,
    private val onJumpTo: (Long) -> Unit,
    private val onDismissed: () -> Unit
) {
    private var dialog: Dialog? = null
    private val cancelled = AtomicBoolean(false)
    private val executor: ExecutorService = Executors.newFixedThreadPool(3)

    fun show() {
        if (activity.isFinishing || activity.isDestroyed || durationMs <= 0L) return
        val d = Dialog(activity)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog = d
        val root = buildRootView(dismiss = { dismiss() }, loadAsync = true, isShowing = { d.isShowing })

        d.setContentView(root)
        d.setCanceledOnTouchOutside(true)
        d.setOnDismissListener {
            cancelled.set(true)
            runCatching { executor.shutdownNow() }
            onDismissed()
        }
        d.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            setDimAmount(0.38f)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            LiquidGlass.applyWindowGlassBlur(activity, this, surfaceBlurDp = 40, behindBlurDp = 24)
        }
        d.show()
        val landscape = activity.resources.configuration.screenWidthDp > activity.resources.configuration.screenHeightDp
        val margin = dp(10)
        val width = min(activity.resources.displayMetrics.widthPixels - margin * 2, dp(if (landscape) 640 else 440))
        d.window?.apply {
            setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
            attributes = attributes.apply { y = margin }
        }

        root.translationY = dp(48).toFloat()
        root.alpha = 0f
        root.animate()
            .translationY(0f)
            .alpha(1f)
            .setDuration(260L)
            .setInterpolator(SpringMotion.SPRING_GENTLE)
            .start()
    }

    /** Package-internal builder for Robolectric visual audit screenshots. */
    internal fun buildPreviewView(syncThumbnails: List<Bitmap> = emptyList()): View {
        return buildRootView(dismiss = {}, loadAsync = false, isShowing = { true }, previewBitmaps = syncThumbnails)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildRootView(
        dismiss: () -> Unit,
        loadAsync: Boolean,
        isShowing: () -> Boolean,
        previewBitmaps: List<Bitmap> = emptyList()
    ): LinearLayout {
        val landscape = activity.resources.configuration.screenWidthDp > activity.resources.configuration.screenHeightDp
        val cols = if (landscape) 4 else 3
        val rows = if (landscape) 3 else 4
        val totalFrames = cols * rows
        val timestamps = storyboardTimestamps(durationMs, totalFrames)

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_cinema_tool_sheet)
            setPadding(dp(14), dp(10), dp(14), dp(14))
        }

        val headerZone = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        headerZone.addView(View(activity).apply {
            setBackgroundResource(R.drawable.bg_native_grabber)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(36), dp(4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(10)
        })

        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val titleLine = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        titleLine.addView(TextView(activity).apply {
            text = "场景缩略图墙"
            setTextColor(ContextCompat.getColor(activity, R.color.native_cinema_ink))
            textSize = 18f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        })
        titleLine.addView(TextView(activity).apply {
            text = "${totalFrames} 帧"
            textSize = 10.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            fontFeatureSettings = "tnum"
            setTextColor(ContextCompat.getColor(activity, R.color.native_playhead_dark))
            setBackgroundResource(R.drawable.bg_v5_quick_chip_accent)
            setPadding(dp(7), dp(1), dp(7), dp(1))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(8)
        })
        titleCol.addView(titleLine)
        titleCol.addView(TextView(activity).apply {
            text = "点击任意画面瞬间跳转 · 总长 ${TimeFormat.formatDuration(durationMs)}"
            setTextColor(ContextCompat.getColor(activity, R.color.native_cinema_secondary))
            textSize = 12f
            fontFeatureSettings = "tnum"
            setPadding(0, dp(2), 0, 0)
        })
        header.addView(titleCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val closeBtn = ImageButton(activity).apply {
            setBackgroundResource(R.drawable.bg_cinema_tool_close)
            setImageResource(R.drawable.ic_native_close)
            setColorFilter(ContextCompat.getColor(activity, R.color.native_cinema_ink))
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = "关闭场景墙"
            SpringMotion.attachSpringPress(this, 0.90f)
            setOnClickListener { dismiss() }
        }
        header.addView(closeBtn, LinearLayout.LayoutParams(dp(36), dp(36)))
        headerZone.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })

        var dragStartY = 0f
        headerZone.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { dragStartY = ev.rawY; true }
                MotionEvent.ACTION_MOVE -> {
                    root.translationY = (ev.rawY - dragStartY).coerceAtLeast(0f)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (root.translationY > dp(68)) dismiss()
                    else root.animate().translationY(0f).setDuration(220L).setInterpolator(SpringMotion.SPRING_SNAPPY).start()
                    true
                }
                else -> false
            }
        }
        root.addView(headerZone)

        val grid = GridLayout(activity).apply {
            columnCount = cols
            rowCount = rows
        }
        val nearestIndex = timestamps.indices.minByOrNull { kotlin.math.abs(timestamps[it] - currentPositionMs) } ?: -1
        val cellHeight = dp(if (landscape) 72 else 78)

        timestamps.forEachIndexed { idx, timeMs ->
            val isNearest = idx == nearestIndex
            val cell = GlassBottomSheet.RoundedClipFrame(activity, dp(12).toFloat()).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(12).toFloat()
                    setColor(0xFF141822.toInt())
                }
                isClickable = true
                isFocusable = true
                SpringMotion.attachSpringPress(this, 0.94f)
                setOnClickListener {
                    runCatching { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
                    dismiss()
                    onJumpTo(timeMs)
                }
            }
            val img = ImageView(activity).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                previewBitmaps.getOrNull(idx)?.let { setImageBitmap(it) }
            }
            cell.addView(img, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

            // Overlay stroke on top of thumbnail so rounded border & active golden ring are always crisp
            cell.addView(View(activity).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(12).toFloat()
                    setColor(Color.TRANSPARENT)
                    setStroke(
                        dp(if (isNearest) 2 else 1),
                        if (isNearest) 0xFFF3B954.toInt() else 0x2AFFFFFF
                    )
                }
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

            if (isNearest) {
                cell.addView(TextView(activity).apply {
                    text = "当前"
                    textSize = 9.5f
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    setTextColor(0xFF111114.toInt())
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(999).toFloat()
                        setColor(0xFFF3B954.toInt())
                    }
                    setPadding(dp(6), dp(1), dp(6), dp(1))
                }, FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.START
                ).apply { setMargins(dp(5), dp(5), dp(5), dp(5)) })
            }

            val label = TextView(activity).apply {
                text = TimeFormat.formatDuration(timeMs)
                textSize = 10f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                fontFeatureSettings = "tnum"
                setTextColor(if (isNearest) 0xFFF5C163.toInt() else 0xFFF8FBFF.toInt())
                setBackgroundResource(R.drawable.bg_cinema_preview_time)
                setPadding(dp(6), dp(1), dp(6), dp(1))
            }
            cell.addView(label, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.END
            ).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })

            val lp = GridLayout.LayoutParams().apply {
                width = 0
                height = cellHeight
                columnSpec = GridLayout.spec(idx % cols, 1f)
                rowSpec = GridLayout.spec(idx / cols)
                setMargins(dp(3), dp(3), dp(3), dp(3))
            }
            grid.addView(cell, lp)

            if (loadAsync) {
                executor.execute {
                    if (cancelled.get()) return@execute
                    val bmp = runCatching { frameLoader(timeMs) }.getOrNull() ?: return@execute
                    if (cancelled.get()) {
                        runCatching { bmp.recycle() }
                        return@execute
                    }
                    img.post {
                        if (cancelled.get() || !isShowing()) return@post
                        img.setImageBitmap(bmp)
                        img.alpha = 0f
                        img.animate()
                            .alpha(1f)
                            .setDuration(200L)
                            .setInterpolator(SpringMotion.FLUID_OUT)
                            .start()
                    }
                }
            }
        }

        root.addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return root
    }

    fun dismiss() {
        cancelled.set(true)
        runCatching { executor.shutdownNow() }
        dialog?.dismiss()
        dialog = null
    }

    private fun dp(v: Int): Int = (v * activity.resources.displayMetrics.density + 0.5f).toInt()

    companion object {
        fun storyboardTimestamps(durationMs: Long, count: Int): List<Long> {
            if (durationMs <= 0L || count <= 0) return emptyList()
            val step = durationMs.toDouble() / (count + 1)
            return (1..count).map { idx -> (step * idx).toLong().coerceIn(0L, (durationMs - 1L).coerceAtLeast(0L)) }
        }
    }
}
