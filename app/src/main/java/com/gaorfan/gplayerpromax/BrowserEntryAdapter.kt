package com.gaorfan.gplayerpromax

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

/**
 * Browser adapter for PC LAN shares & Local SAF folders.
 * Backed by [PcThumbnailEngine] (process-wide RAM cache + content-fingerprinted local disk cache
 * + dual-lane LIFO priority executors + idle viewport prefetcher) so thumbnails NEVER vanish
 * during fast scrolling or folder re-entry.
 */
class BrowserEntryAdapter(
    private val context: Context,
    private val onClick: (BrowserEntry, Int, View) -> Unit,
    private val showFileInfo: () -> Boolean = { true },
    private val findFolderCover: (Uri) -> Uri? = { null },
    private val onPcVideoOptions: (BrowserEntry) -> Unit
) : RecyclerView.Adapter<BrowserEntryAdapter.EntryHolder>() {

    private val items = mutableListOf<BrowserEntry>()
    private val settings = AppSettings(context)
    private var attachedRecycler: RecyclerView? = null

    private val idlePrefetchListener = object : RecyclerView.OnScrollListener() {
        override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
            if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                prefetchAroundViewport(recyclerView)
            }
        }
    }

    init {
        setHasStableIds(true)
    }

    override fun getItemId(position: Int): Long {
        val item = items[position]
        return (item.remotePath.ifBlank { item.uri.toString() }).hashCode().toLong()
    }

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        super.onAttachedToRecyclerView(recyclerView)
        attachedRecycler = recyclerView
        recyclerView.addOnScrollListener(idlePrefetchListener)
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        recyclerView.removeOnScrollListener(idlePrefetchListener)
        if (attachedRecycler === recyclerView) attachedRecycler = null
        super.onDetachedFromRecyclerView(recyclerView)
    }

    internal fun peekCachedThumbnail(entry: BrowserEntry): Bitmap? = PcThumbnailEngine.peekMemory(entry)

    internal fun thumbnailUsage(): PcThumbnailStorage.Usage = PcThumbnailEngine.usage(context)

    internal fun trimThumbnailCache(): PcThumbnailStorage.Usage =
        PcThumbnailEngine.trim(context, settings.networkThumbCacheLimitGb)

    internal fun clearThumbnailCache(): PcThumbnailStorage.Usage = PcThumbnailEngine.clearAll(context)

    fun submitList(newItems: List<BrowserEntry>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
        // Quietly pre-warm initial screen + next 16 PC items into local phone disk cache
        if (items.isNotEmpty() && items.first().source == BrowserEntry.SOURCE_NETWORK) {
            PcThumbnailEngine.prefetchWindow(context, items.toList(), startIndex = 0, count = 20)
        }
    }

    fun currentItems(): List<BrowserEntry> = items.toList()

    fun refreshCard(entry: BrowserEntry) {
        val index = items.indexOfFirst { it.uri == entry.uri }
        if (index >= 0) notifyItemChanged(index)
    }

    private fun prefetchAroundViewport(recyclerView: RecyclerView) {
        val lm = recyclerView.layoutManager as? LinearLayoutManager ?: return
        val last = lm.findLastVisibleItemPosition()
        if (last >= 0 && last < items.size) {
            PcThumbnailEngine.prefetchWindow(context, items.toList(), startIndex = last + 1, count = 16)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EntryHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_browser_entry, parent, false)
        SpringMotion.attachCardPress(view, 0.975f)
        return EntryHolder(view)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: EntryHolder, position: Int) {
        SpringMotion.resetTransform(holder.itemView)
        holder.bind(items[position])
    }

    override fun onViewRecycled(holder: EntryHolder) {
        SpringMotion.resetTransform(holder.itemView)
        holder.cancelPendingBind()
        super.onViewRecycled(holder)
    }

    inner class EntryHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val thumbImage: ImageView = itemView.findViewById(R.id.entryThumbImage)
        private val nameText: TextView = itemView.findViewById(R.id.entryNameText)
        private val infoText: TextView = itemView.findViewById(R.id.entryInfoText)
        private val typeText: TextView = itemView.findViewById(R.id.entryTypeText)
        private val watchedProgressBar: android.widget.ProgressBar? = itemView.findViewById(R.id.watchedProgressBar)
        private val playbackMemory = PlaybackMemory(context)

        fun cancelPendingBind() {
            // Invalidates any off-screen HTTP request immediately before it starts network I/O!
            thumbImage.setTag(R.id.tag_cover_token, null)
        }

        fun bind(item: BrowserEntry) {
            val pc = item.source == BrowserEntry.SOURCE_NETWORK
            itemView.tag = item.remotePath.ifBlank { item.uri.toString() }
            itemView.setOnClickListener {
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) onClick(item, position, itemView)
            }
            itemView.setOnLongClickListener(if (pc && !item.isFolder) View.OnLongClickListener {
                val position = bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION) return@OnLongClickListener false
                onPcVideoOptions(item)
                true
            } else null)
            itemView.isLongClickable = pc && !item.isFolder

            val hideExtension = pc && !item.isFolder && settings.option(PlayerOption.PC_EXTENSION) == 1
            nameText.text = pcDisplayName(item.name, hideExtension)
            nameText.maxLines = when {
                !pc -> 1
                item.isFolder -> settings.option(PlayerOption.PC_FOLDER_LINES) + 1
                else -> settings.pcNameLinesOverride(item) ?: (settings.option(PlayerOption.PC_VIDEO_LINES) + 1)
            }
            typeText.visibility = if (item.isFolder) View.VISIBLE else View.GONE
            typeText.text = "文件夹"

            watchedProgressBar?.let { bar ->
                val savedMs = if (!item.isFolder) playbackMemory.get(item.uri) else 0L
                if (savedMs > 0L) {
                    bar.progress = 320
                    bar.visibility = View.VISIBLE
                } else {
                    bar.visibility = View.GONE
                }
            }

            val details = cardDetails(item, pc)
            infoText.text = details
            infoText.visibility = if (details.isNotBlank()) View.VISIBLE else View.GONE

            val previewScale = if (pc && settings.option(PlayerOption.PC_THUMBNAILS) == 1) {
                ImageView.ScaleType.FIT_CENTER
            } else {
                ImageView.ScaleType.CENTER_CROP
            }
            val stableKey = PcThumbnailEngine.fingerprintFor(item)
            val cachedBitmap = PcThumbnailEngine.peekMemory(item)

            // Fast-path 1: Exact same thumbnail already shown on this ImageView -> 0ms zero-flicker no-op
            if (cachedBitmap != null && thumbImage.getTag(R.id.tag_cover_key) == stableKey) {
                if (thumbImage.alpha < 1f) {
                    thumbImage.animate().cancel()
                    thumbImage.alpha = 1f
                }
                thumbImage.scaleType = previewScale
                return
            }

            val bindingToken = Any()
            thumbImage.setTag(R.id.tag_cover_token, bindingToken)
            thumbImage.animate().cancel()

            // Fast-path 2: In process-wide RAM cache -> instant 0ms bind, zero placeholder flash!
            if (cachedBitmap != null) {
                thumbImage.setTag(R.id.tag_cover_key, stableKey)
                thumbImage.scaleType = previewScale
                thumbImage.setImageBitmap(cachedBitmap)
                thumbImage.alpha = 1f
                return
            }

            // Different uncached item -> show crisp placeholder while Lane A (Disk) or Lane B (Net) loads
            if (thumbImage.getTag(R.id.tag_cover_key) != stableKey) {
                thumbImage.setTag(R.id.tag_cover_key, null)
                thumbImage.alpha = 1f
                thumbImage.scaleType = ImageView.ScaleType.CENTER_INSIDE
                thumbImage.setImageResource(
                    if (item.isFolder) R.drawable.ic_native_folder_placeholder else R.drawable.ic_native_placeholder
                )
            }

            val hadDiskHit = PcThumbnailEngine.hasDiskCache(context, item)
            PcThumbnailEngine.loadAsync(
                context = context,
                item = item,
                findFolderCover = findFolderCover,
                isStillValid = { thumbImage.getTag(R.id.tag_cover_token) === bindingToken },
                onReady = { bitmap ->
                    thumbImage.post {
                        if (thumbImage.getTag(R.id.tag_cover_token) === bindingToken) {
                            val alreadyBound = thumbImage.getTag(R.id.tag_cover_key) == stableKey
                            thumbImage.setTag(R.id.tag_cover_key, stableKey)
                            thumbImage.scaleType = previewScale
                            thumbImage.setImageBitmap(bitmap)
                            if (!alreadyBound && !hadDiskHit) {
                                thumbImage.alpha = 0f
                                thumbImage.animate()
                                    .alpha(1f)
                                    .setDuration(120L)
                                    .setInterpolator(SpringMotion.FLUID_OUT)
                                    .start()
                            } else {
                                thumbImage.alpha = 1f
                            }
                        }
                    }
                }
            )
        }
    }

    private fun cardDetails(item: BrowserEntry, pc: Boolean): String {
        val option = if (pc) settings.option(PlayerOption.PC_DETAILS) else 0
        if (option == 4 || (option == 0 && !showFileInfo())) return ""
        val size = item.sizeBytes.takeIf { it > 0L }?.let(TimeFormat::formatSize).orEmpty()
        val date = item.dateModifiedSeconds.takeIf { it > 0L }?.let(TimeFormat::formatDate).orEmpty()
        val folder = item.displayPath.ifBlank { item.remotePath.substringBeforeLast('/', "") }
        return when (option) {
            1 -> size
            2 -> listOf(size, date).filter(String::isNotBlank).joinToString(" · ")
            3 -> folder
            else -> listOf(size, date, item.displayPath).filter(String::isNotBlank).joinToString(" · ")
                .ifBlank { if (item.isFolder) "浏览文件夹" else "可播放视频" }
        }
    }
}
