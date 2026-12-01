package com.gaorfan.gplayerpromax

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView

class AlbumAdapter(
    private val context: Context,
    private val onClick: (VideoAlbum, View) -> Unit,
    private val onLongClick: ((VideoAlbum, Int) -> Boolean)? = null
) : RecyclerView.Adapter<AlbumAdapter.AlbumHolder>() {

    private val items = mutableListOf<VideoAlbum>()

    init {
        setHasStableIds(true)
    }

    override fun getItemId(position: Int): Long = items[position].bucketId.hashCode().toLong()

    fun submitList(newItems: List<VideoAlbum>) {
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
                oldList[oldPos].bucketId == newItems[newPos].bucketId
            override fun areContentsTheSame(oldPos: Int, newPos: Int): Boolean =
                oldList[oldPos] == newItems[newPos]
        }, false)
        items.clear()
        items.addAll(newItems)
        diff.dispatchUpdatesTo(this)
    }

    fun currentItems(): List<VideoAlbum> = items.toList()

    fun moveItem(fromPosition: Int, toPosition: Int) {
        if (fromPosition !in items.indices || toPosition !in items.indices) return
        val item = items.removeAt(fromPosition)
        items.add(toPosition, item)
        notifyItemMoved(fromPosition, toPosition)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AlbumHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_album, parent, false)
        SpringMotion.attachCardPress(view, 0.975f)
        return AlbumHolder(view)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: AlbumHolder, position: Int) {
        SpringMotion.resetTransform(holder.itemView)
        holder.bind(items[position])
    }

    override fun onViewRecycled(holder: AlbumHolder) {
        SpringMotion.resetTransform(holder.itemView)
        super.onViewRecycled(holder)
    }

    inner class AlbumHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val thumbImage: ImageView = itemView.findViewById(R.id.thumbImage)
        private val albumNameText: TextView = itemView.findViewById(R.id.albumNameText)
        private val albumInfoText: TextView = itemView.findViewById(R.id.albumInfoText)
        private val albumCountBadge: TextView? = itemView.findViewById(R.id.albumCountBadge)

        fun bind(album: VideoAlbum) {
            itemView.tag = album.bucketId
            itemView.setOnClickListener { onClick(album, itemView) }
            if (onLongClick != null) {
                itemView.setOnLongClickListener {
                    val pos = bindingAdapterPosition
                    if (pos != RecyclerView.NO_POSITION) {
                        onLongClick.invoke(album, pos)
                    } else {
                        false
                    }
                }
            } else {
                itemView.setOnLongClickListener(null)
            }
            albumNameText.text = album.name
            albumCountBadge?.text = "${album.count} 视频"
            val durationPart = album.totalDurationMs.takeIf { it > 0L }?.let(TimeFormat::formatDuration)
            albumInfoText.text = listOfNotNull(
                TimeFormat.formatSize(album.totalSizeBytes),
                durationPart
            ).joinToString(" · ")
            LocalCoverCache.bind(context, thumbImage, album.cover)
        }
    }
}
