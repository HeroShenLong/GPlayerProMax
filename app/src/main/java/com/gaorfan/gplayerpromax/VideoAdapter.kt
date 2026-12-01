package com.gaorfan.gplayerpromax

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView

class VideoAdapter(
    private val context: Context,
    private val onClick: (VideoItem, Int) -> Unit,
    private val onLongClick: ((VideoItem, Int) -> Unit)? = null,
    private val isSelected: ((VideoItem) -> Boolean)? = null
) : RecyclerView.Adapter<VideoAdapter.VideoHolder>() {

    private val items = mutableListOf<VideoItem>()
    private val settings = AppSettings(context)
    private val playbackMemory = PlaybackMemory(context)

    init {
        setHasStableIds(true)
    }

    var viewMode: Int = AppSettings.VIEW_GRID_3
        set(value) {
            if (field == value) return
            field = value
            notifyDataSetChanged()
        }

    override fun getItemId(position: Int): Long {
        val item = items[position]
        return item.uri.toString().hashCode().toLong() * 31L + item.id
    }

    fun submitList(newItems: List<VideoItem>) {
        if (items.isEmpty() || newItems.isEmpty()) {
            items.clear()
            items.addAll(newItems)
            notifyDataSetChanged()
            return
        }
        val oldList = items.toList()
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize(): Int = oldList.size
            override fun getNewListSize(): Int = newItems.size
            override fun areItemsTheSame(oldPos: Int, newPos: Int): Boolean =
                oldList[oldPos].uri == newItems[newPos].uri
            override fun areContentsTheSame(oldPos: Int, newPos: Int): Boolean =
                oldList[oldPos] == newItems[newPos]
        }, false)
        items.clear()
        items.addAll(newItems)
        diff.dispatchUpdatesTo(this)
    }

    fun currentItems(): List<VideoItem> = items.toList()

    override fun getItemViewType(position: Int): Int {
        return if (viewMode == AppSettings.VIEW_LIST) VIEW_TYPE_LIST else VIEW_TYPE_GRID
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VideoHolder {
        val layout = if (viewType == VIEW_TYPE_LIST) R.layout.item_video else R.layout.item_video_grid
        val view = LayoutInflater.from(parent.context).inflate(layout, parent, false)
        SpringMotion.attachCardPress(view, 0.975f)
        return VideoHolder(view)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VideoHolder, position: Int) {
        SpringMotion.resetTransform(holder.itemView)
        holder.bind(items[position])
    }

    override fun onViewRecycled(holder: VideoHolder) {
        SpringMotion.resetTransform(holder.itemView)
        super.onViewRecycled(holder)
    }

    inner class VideoHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val thumbContainer = itemView.findViewById<View>(R.id.thumbContainer) as? ThumbnailFrame
        private val thumbImage: ImageView = itemView.findViewById(R.id.thumbImage)
        private val nameText: TextView = itemView.findViewById(R.id.nameText)
        private val infoText: TextView = itemView.findViewById(R.id.infoText)
        private val qualityBadge: TextView? = itemView.findViewById(R.id.qualityBadge)
        private val favBadge: View? = itemView.findViewById(R.id.favBadge)
        private val watchedProgressBar: ProgressBar? = itemView.findViewById(R.id.watchedProgressBar)

        fun bind(item: VideoItem) {
            itemView.setOnClickListener {
                val pos = bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) onClick(item, pos)
            }
            itemView.setOnLongClickListener {
                val pos = bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION && onLongClick != null) {
                    onLongClick.invoke(item, pos)
                    true
                } else {
                    false
                }
            }
            val selected = isSelected?.invoke(item) == true
            itemView.alpha = if (selected) 0.72f else 1f
            itemView.scaleX = if (selected) 0.975f else 1f
            itemView.scaleY = if (selected) 0.975f else 1f
            nameText.text = if (selected) "✓ ${item.name}" else item.name

            // Resolution quality badge (4K / 2K / 1080P / 720P)
            val badge = MediaInfoInspector.qualityBadge(item.width, item.height)
            qualityBadge?.let { qv ->
                if (badge != null) {
                    qv.text = badge
                    val uhd = MediaInfoInspector.isUltraHd(badge)
                    qv.setBackgroundResource(if (uhd) R.drawable.bg_v5_badge_4k else R.drawable.bg_v5_badge_duration)
                    qv.setTextColor(ContextCompat.getColor(context, if (uhd) R.color.native_badge_4k else R.color.native_badge_hd))
                    qv.visibility = View.VISIBLE
                } else {
                    qv.visibility = View.GONE
                }
            }

            // Favorite badge
            favBadge?.visibility = if (settings.isFavorite(item.uri.toString())) View.VISIBLE else View.GONE

            // Watched progress bar on thumbnail
            watchedProgressBar?.let { bar ->
                val savedMs = playbackMemory.get(item.uri)
                if (savedMs > 0L && item.durationMs > 0L) {
                    val pct = ((savedMs * 1000L) / item.durationMs).toInt().coerceIn(20, 1000)
                    bar.progress = pct
                    bar.visibility = View.VISIBLE
                } else {
                    bar.visibility = View.GONE
                }
            }

            if (viewMode == AppSettings.VIEW_LIST) {
                val parts = mutableListOf(item.bucketName, TimeFormat.formatDuration(item.durationMs), TimeFormat.formatSize(item.sizeBytes))
                if (badge != null) parts.add(0, badge)
                infoText.text = parts.filter(String::isNotBlank).joinToString(" · ")
                nameText.visibility = View.VISIBLE
                infoText.visibility = View.VISIBLE
            } else {
                infoText.text = TimeFormat.formatDuration(item.durationMs)
                nameText.visibility = if (settings.gridShowName) View.VISIBLE else View.GONE
                applyGridRatio()
            }

            LocalCoverCache.bind(context, thumbImage, item)
        }

        private fun applyGridRatio() {
            thumbContainer?.heightRatio = when (settings.gridThumbRatio) {
                AppSettings.GRID_RATIO_1_1 -> 1f
                AppSettings.GRID_RATIO_FILL -> 1.25f
                else -> 9f / 16f
            }
        }
    }

    companion object {
        private const val VIEW_TYPE_LIST = 0
        private const val VIEW_TYPE_GRID = 1
    }
}
