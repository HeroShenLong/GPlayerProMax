package com.gaorfan.gplayerpromax

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import android.widget.ImageView
import java.lang.ref.WeakReference
import java.util.concurrent.Executors

/**
 * Flicker-free process cover cache for albums, videos, and continue-watching cards.
 * - Uses R.id.tag_cover_key to skip redundant rebinds so scrolling never flashes placeholders.
 * - Dynamically scales LRU capacity (up to 96 MB on flagship phones) to avoid scroll eviction.
 */
internal object LocalCoverCache {
    private val workers = Executors.newFixedThreadPool(4)
    private val cacheBytes: Int = run {
        val sixth = (Runtime.getRuntime().maxMemory() / 6L).coerceIn(32L * 1024L * 1024L, 96L * 1024L * 1024L)
        sixth.toInt()
    }
    private val covers = object : LruCache<String, Bitmap>(cacheBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1)
    }

    internal fun keyFor(item: VideoItem): String = "${item.uri}|${item.dateModifiedSeconds}|${item.sizeBytes}"

    internal fun putCachedBitmap(key: String, bitmap: Bitmap) {
        covers.put(key, bitmap)
    }

    internal fun getCachedBitmap(key: String): Bitmap? = covers.get(key)

    fun bind(context: Context, view: ImageView, item: VideoItem) {
        val key = keyFor(item)
        val cached = covers.get(key)
        // Already displaying this exact cover -> zero-flicker no-op!
        if (cached != null && view.getTag(R.id.tag_cover_key) == key) {
            if (view.alpha < 1f) {
                view.animate().cancel()
                view.alpha = 1f
            }
            return
        }

        val token = Any()
        view.setTag(R.id.tag_cover_token, token)
        view.animate().cancel()

        if (cached != null) {
            view.setTag(R.id.tag_cover_key, key)
            render(view, cached, animate = false)
            return
        }

        // Only replace with placeholder when switching to a different uncached key
        if (view.getTag(R.id.tag_cover_key) != key) {
            view.setTag(R.id.tag_cover_key, null)
            view.alpha = 1f
            view.scaleType = ImageView.ScaleType.CENTER_INSIDE
            view.setImageResource(R.drawable.ic_native_placeholder)
        }

        val reference = WeakReference(view)
        val resolver = context.applicationContext.contentResolver
        workers.execute {
            val thumb = covers.get(key) ?: runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    resolver.loadThumbnail(item.uri, Size(480, 320), null)
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Video.Thumbnails.getThumbnail(
                        resolver, item.id,
                        MediaStore.Video.Thumbnails.MINI_KIND, null
                    )
                }
            }.getOrNull()?.also { covers.put(key, it) } ?: return@execute
            val target = reference.get() ?: return@execute
            target.post {
                if (target.getTag(R.id.tag_cover_token) === token) {
                    val alreadyMatched = target.getTag(R.id.tag_cover_key) == key
                    target.setTag(R.id.tag_cover_key, key)
                    render(target, thumb, animate = !alreadyMatched)
                }
            }
        }
    }

    fun bindUri(context: Context, view: ImageView, uriString: String) {
        val key = "uri:$uriString"
        val cached = covers.get(key)
        if (cached != null && view.getTag(R.id.tag_cover_key) == key) {
            if (view.alpha < 1f) {
                view.animate().cancel()
                view.alpha = 1f
            }
            return
        }

        val token = Any()
        view.setTag(R.id.tag_cover_token, token)
        view.animate().cancel()

        if (cached != null) {
            view.setTag(R.id.tag_cover_key, key)
            render(view, cached, animate = false)
            return
        }

        view.setTag(R.id.tag_cover_key, null)
        view.alpha = 1f
        view.scaleType = ImageView.ScaleType.CENTER_INSIDE
        view.setImageResource(R.drawable.ic_native_placeholder)
        val parsed = runCatching { Uri.parse(uriString) }.getOrNull() ?: return
        if (parsed.scheme == "http" || parsed.scheme == "https") return
        val reference = WeakReference(view)
        val appCtx = context.applicationContext
        workers.execute {
            val thumb = covers.get(key) ?: runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    appCtx.contentResolver.loadThumbnail(parsed, Size(480, 270), null)
                } else {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(appCtx, parsed)
                        retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    } finally {
                        runCatching { retriever.release() }
                    }
                }
            }.getOrNull()?.also { covers.put(key, it) } ?: return@execute
            val target = reference.get() ?: return@execute
            target.post {
                if (target.getTag(R.id.tag_cover_token) === token) {
                    target.setTag(R.id.tag_cover_key, key)
                    render(target, thumb, animate = true)
                }
            }
        }
    }

    private fun render(view: ImageView, bitmap: Bitmap, animate: Boolean) {
        view.scaleType = ImageView.ScaleType.CENTER_CROP
        view.setImageBitmap(bitmap)
        if (animate) {
            view.alpha = 0f
            view.animate()
                .alpha(1f)
                .setDuration(135L)
                .setInterpolator(SpringMotion.FLUID_OUT)
                .start()
        } else {
            view.alpha = 1f
        }
    }
}
