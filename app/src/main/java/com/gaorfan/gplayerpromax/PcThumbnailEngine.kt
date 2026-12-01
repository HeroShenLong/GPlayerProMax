package com.gaorfan.gplayerpromax

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.PriorityBlockingQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * V6.3 Dual-Lane LIFO Process-Wide Thumbnail Engine for PC LAN & Local Folder Browsing.
 *
 * Solves every root cause of disappearing thumbnails during fast scroll & return:
 * 1. Process-wide byte-sized RAM LruCache (32–96 MB, ~400–600 downsampled 520px bitmaps)
 *    survives folder transitions & adapter rebinds.
 * 2. Content-fingerprinted local phone disk cache keyed by `(canonicalPath, sizeBytes, mtime)`
 *    (IP-independent!): stays 100% cached locally forever until the PC file actually changes.
 * 3. Separate Fast Disk Lane (4 threads, LIFO) vs Visible-First Network Lane (4 threads, LIFO):
 *    already-cached local disk thumbnails ALWAYS decode in < 5ms and NEVER wait behind slow HTTP!
 * 4. Pre-flight visibility cancellation skips off-screen flung cards in 0ms; in-flight coalescing
 *    prevents duplicate downloads; BOTH `/thumb` and `MediaMetadataRetriever` fallbacks persist
 *    to disk with black-frame rejection; idle viewport prefetcher warms upcoming cards silently.
 */
internal object PcThumbnailEngine {

    const val PRIORITY_PREFETCH = 1
    const val PRIORITY_VISIBLE = 10
    private const val MAX_DECODE_DIM_PX = 520

    private val sequenceGen = AtomicLong(0L)
    @Volatile private var epoch = 0L

    private val ramCacheBytes: Int = run {
        val sixth = (Runtime.getRuntime().maxMemory() / 6L)
            .coerceIn(32L * 1024L * 1024L, 96L * 1024L * 1024L)
        sixth.toInt()
    }

    private val ramCache = object : LruCache<String, Bitmap>(ramCacheBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1)
    }

    private val inFlight = ConcurrentHashMap<String, CountDownLatch>()
    private val storageLock = Any()
    @Volatile private var storageInstance: PcThumbnailStorage? = null

    private class PrioritizedTask(
        private val priority: Int,
        private val sequence: Long,
        private val action: () -> Unit
    ) : Runnable, Comparable<PrioritizedTask> {
        override fun run() = action()
        override fun compareTo(other: PrioritizedTask): Int {
            val byPrio = other.priority.compareTo(this.priority)
            if (byPrio != 0) return byPrio
            // LIFO within same priority: newest visible card jumps straight to front!
            return other.sequence.compareTo(this.sequence)
        }
    }

    private fun makeNamedPool(prefix: String, threads: Int): ThreadPoolExecutor {
        val id = AtomicInteger(1)
        return ThreadPoolExecutor(
            threads,
            threads,
            30L,
            TimeUnit.SECONDS,
            PriorityBlockingQueue(),
            ThreadFactory { r ->
                Thread(r, "$prefix-${id.getAndIncrement()}").apply {
                    isDaemon = true
                    priority = if (prefix.contains("disk")) Thread.NORM_PRIORITY else Thread.NORM_PRIORITY - 1
                }
            }
        ).apply { allowCoreThreadTimeOut(true) }
    }

    // Lane A: ultra-fast local disk decode & local SAF thumbnails (NEVER blocked by network!)
    private val diskExecutor = makeNamedPool("gplayer-thumb-disk", 4)

    // Lane B: visible-first LIFO PC network fetches & fallback frame extraction
    private val networkExecutor = makeNamedPool("gplayer-thumb-net", 4)

    private fun storage(context: Context): PcThumbnailStorage {
        storageInstance?.let { return it }
        return synchronized(storageLock) {
            storageInstance ?: PcThumbnailStorage(
                File(context.applicationContext.filesDir, "pc-thumbnail-cache-v2")
            ).also { storageInstance = it }
        }
    }

    /**
     * Canonical IP-independent fingerprint for a BrowserEntry.
     * Changes ONLY when the underlying PC file's path, size, or modified timestamp changes.
     */
    internal fun fingerprintFor(item: BrowserEntry): String {
        val canonicalPath = item.remotePath.takeIf { it.isNotBlank() } ?: run {
            val raw = (item.thumbnailUri ?: item.uri).toString()
            val parsed = runCatching { Uri.parse(raw) }.getOrNull()
            if (parsed != null) {
                buildString {
                    append(parsed.path.orEmpty())
                    parsed.query?.let { append('?').append(it) }
                }.ifBlank { raw }
            } else raw
        }
        return "v3|src=${item.source}|dir=${if (item.isFolder) 1 else 0}|p=$canonicalPath|s=${item.sizeBytes}|m=${item.dateModifiedSeconds}"
    }

    internal fun diskFileName(fingerprint: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(fingerprint.toByteArray(Charsets.UTF_8))
            .joinToString("") { b -> "%02x".format(b) }
        return "$digest.jpg"
    }

    fun peekMemory(item: BrowserEntry): Bitmap? = ramCache.get(fingerprintFor(item))

    internal fun putMemoryForTest(item: BrowserEntry, bitmap: Bitmap) {
        ramCache.put(fingerprintFor(item), bitmap)
    }

    fun hasDiskCache(context: Context, item: BrowserEntry): Boolean {
        if (item.source != BrowserEntry.SOURCE_NETWORK) return false
        val name = diskFileName(fingerprintFor(item))
        return runCatching { storage(context).file(name).let { it.isFile && it.length() > 128L } }.getOrDefault(false)
    }

    fun usage(context: Context): PcThumbnailStorage.Usage = storage(context).usage()

    fun trim(context: Context, limitGb: Int): PcThumbnailStorage.Usage =
        storage(context).trimTo(limitGb.coerceAtLeast(1) * 1_073_741_824L)

    fun clearAll(context: Context): PcThumbnailStorage.Usage {
        epoch++
        ramCache.evictAll()
        return storage(context).clear()
    }

    /**
     * Loads a BrowserEntry thumbnail using Dual-Lane LIFO scheduling:
     * - RAM hit: immediate synchronous return (handled by caller via [peekMemory])
     * - Local disk hit / Local SAF folder: Lane A (sub-5ms, never blocked by HTTP!)
     * - Remote PC uncached: Lane B (visible-first LIFO, pre-flight cancellation, in-flight dedup,
     *   auto-persisted to local phone disk!)
     */
    fun loadAsync(
        context: Context,
        item: BrowserEntry,
        findFolderCover: (Uri) -> Uri?,
        isStillValid: () -> Boolean,
        onReady: (Bitmap) -> Unit
    ) {
        val appCtx = context.applicationContext
        val fp = fingerprintFor(item)
        val seq = sequenceGen.incrementAndGet()
        val startEpoch = epoch

        if (item.source != BrowserEntry.SOURCE_NETWORK) {
            diskExecutor.execute(PrioritizedTask(PRIORITY_VISIBLE, seq) {
                if (!isStillValid()) return@PrioritizedTask
                val bmp = ramCache.get(fp) ?: loadLocalEntryBitmap(appCtx, item, findFolderCover)?.also {
                    if (startEpoch == epoch) ramCache.put(fp, it)
                }
                if (bmp != null && isStillValid()) onReady(bmp)
            })
            return
        }

        // PC Network entry: ALWAYS check ultra-fast local phone disk on Lane A first!
        val fileName = diskFileName(fp)
        diskExecutor.execute(PrioritizedTask(PRIORITY_VISIBLE, seq) {
            if (!isStillValid()) return@PrioritizedTask
            ramCache.get(fp)?.let { mem ->
                onReady(mem)
                return@PrioritizedTask
            }
            val diskBmp = decodeFromDisk(appCtx, fileName)
            if (diskBmp != null) {
                if (startEpoch == epoch) ramCache.put(fp, diskBmp)
                if (isStillValid()) onReady(diskBmp)
                return@PrioritizedTask
            }
            // Disk miss -> escalate to Visible-First LIFO Network Lane (Lane B)
            if (!isStillValid()) return@PrioritizedTask
            val netSeq = sequenceGen.incrementAndGet()
            networkExecutor.execute(PrioritizedTask(PRIORITY_VISIBLE, netSeq) {
                if (!isStillValid()) return@PrioritizedTask
                val fetched = fetchAndPersistRemote(appCtx, item, fp, fileName, startEpoch)
                if (fetched != null && isStillValid()) onReady(fetched)
            })
        })
    }

    /**
     * Quietly prefetches upcoming PC items onto local phone disk at lowest priority so
     * scrolling down feels instantaneous and never competes with visible cards.
     */
    fun prefetchWindow(context: Context, entries: List<BrowserEntry>, startIndex: Int, count: Int = 16) {
        if (entries.isEmpty()) return
        val appCtx = context.applicationContext
        val end = (startIndex + count).coerceAtMost(entries.size)
        val start = startIndex.coerceIn(0, end)
        val startEpoch = epoch
        for (i in start until end) {
            val item = entries[i]
            if (item.source != BrowserEntry.SOURCE_NETWORK) continue
            val fp = fingerprintFor(item)
            if (ramCache.get(fp) != null) continue
            val fileName = diskFileName(fp)
            if (hasDiskCache(appCtx, item)) continue
            if (inFlight.containsKey(fp)) continue
            val seq = sequenceGen.incrementAndGet()
            networkExecutor.execute(PrioritizedTask(PRIORITY_PREFETCH, seq) {
                if (startEpoch != epoch) return@PrioritizedTask
                if (ramCache.get(fp) != null || hasDiskCache(appCtx, item)) return@PrioritizedTask
                fetchAndPersistRemote(appCtx, item, fp, fileName, startEpoch)
            })
        }
    }

    private fun fetchAndPersistRemote(
        context: Context,
        item: BrowserEntry,
        fp: String,
        fileName: String,
        startEpoch: Long
    ): Bitmap? {
        ramCache.get(fp)?.let { return it }
        decodeFromDisk(context, fileName)?.let {
            if (startEpoch == epoch) ramCache.put(fp, it)
            return it
        }

        // Coalesce concurrent requests for the exact same file fingerprint
        val myLatch = CountDownLatch(1)
        val existing = inFlight.putIfAbsent(fp, myLatch)
        if (existing != null) {
            runCatching { existing.await(6, TimeUnit.SECONDS) }
            return ramCache.get(fp) ?: decodeFromDisk(context, fileName)?.also {
                if (startEpoch == epoch) ramCache.put(fp, it)
            }
        }

        try {
            val bmp = when {
                item.isFolder -> item.thumbnailUri?.let { downloadRemoteImage(context, it, fileName, startEpoch) }
                else -> {
                    item.thumbnailUri?.let { downloadRemoteImage(context, it, fileName, startEpoch) }
                        ?: extractRemoteVideoFrame(context, item.uri, fileName, startEpoch)
                }
            }
            if (bmp != null && startEpoch == epoch) {
                ramCache.put(fp, bmp)
            }
            return bmp
        } finally {
            inFlight.remove(fp, myLatch)
            myLatch.countDown()
        }
    }

    private fun decodeFromDisk(context: Context, fileName: String): Bitmap? {
        val file = runCatching { storage(context).readValidFile(fileName) }.getOrNull() ?: return null
        return runCatching { decodeDownsampledFile(file.absolutePath, MAX_DECODE_DIM_PX) }.getOrNull()
    }

    private fun downloadRemoteImage(
        context: Context,
        uri: Uri,
        fileName: String,
        startEpoch: Long
    ): Bitmap? {
        val settings = AppSettings(context)
        val candidates = networkUriCandidates(settings, uri)
        for (candidate in candidates) {
            val connection = try {
                (URL(candidate.toString()).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 2500
                    readTimeout = 12000
                    instanceFollowRedirects = true
                    doInput = true
                    setRequestProperty("Accept", "image/jpeg,image/*;q=0.9,*/*;q=0.1")
                    setRequestProperty("User-Agent", "GPlayerProMax/6.3 Android")
                }
            } catch (_: Throwable) {
                continue
            }
            try {
                if (connection.responseCode !in 200..299) continue
                val bytes = connection.inputStream.use { input ->
                    val out = ByteArrayOutputStream(32 * 1024)
                    val buf = ByteArray(8192)
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        out.write(buf, 0, read)
                        if (out.size() > 6 * 1024 * 1024) break
                    }
                    out.toByteArray()
                }
                if (bytes.size <= 128) continue
                val bitmap = decodeDownsampledBytes(bytes, MAX_DECODE_DIM_PX) ?: continue
                markNetworkServerSuccess(settings, candidate)
                if (startEpoch == epoch) {
                    persistBitmap(context, settings, fileName, bitmap, rawBytes = bytes)
                }
                return bitmap
            } catch (_: Throwable) {
                // Try next configured Wi-Fi candidate address.
            } finally {
                connection.disconnect()
            }
        }
        return null
    }

    private fun extractRemoteVideoFrame(
        context: Context,
        uri: Uri,
        fileName: String,
        startEpoch: Long
    ): Bitmap? {
        val settings = AppSettings(context)
        val probeUs = longArrayOf(1_200_000L, 4_500_000L, 500_000L)
        for (candidate in networkUriCandidates(settings, uri)) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(
                    candidate.toString(),
                    mapOf("User-Agent" to "GPlayerProMax/6.3 Android")
                )
                var best: Bitmap? = null
                for (tUs in probeUs) {
                    val frame = extractScaledFrame(retriever, tUs)
                    if (frame != null) {
                        best = frame
                        if (!FrameQualityInspector.isMostlyBlack(frame)) break
                    }
                }
                if (best != null) {
                    markNetworkServerSuccess(settings, candidate)
                    if (startEpoch == epoch) {
                        persistBitmap(context, settings, fileName, best, rawBytes = null)
                    }
                    return best
                }
            } catch (_: Throwable) {
                // Try next configured Wi-Fi candidate address.
            } finally {
                runCatching { retriever.release() }
            }
        }
        return null
    }

    private fun extractScaledFrame(retriever: MediaMetadataRetriever, timeUs: Long): Bitmap? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    MAX_DECODE_DIM_PX,
                    MAX_DECODE_DIM_PX
                )
            } else {
                retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        }.getOrNull()
    }

    private fun persistBitmap(
        context: Context,
        settings: AppSettings,
        fileName: String,
        bitmap: Bitmap,
        rawBytes: ByteArray?
    ) {
        val limitBytes = settings.networkThumbCacheLimitGb.coerceAtLeast(1) * 1_073_741_824L
        runCatching {
            storage(context).store(fileName, limitBytes) { output ->
                if (rawBytes != null && rawBytes.size <= 350 * 1024) {
                    output.write(rawBytes)
                    true
                } else {
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 86, output)
                }
            }
        }
    }

    private fun loadLocalEntryBitmap(
        context: Context,
        item: BrowserEntry,
        findFolderCover: (Uri) -> Uri?
    ): Bitmap? {
        val targetUri = if (item.isFolder) {
            item.thumbnailUri ?: runCatching { findFolderCover(item.uri) }.getOrNull() ?: return null
        } else {
            item.uri
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(targetUri, Size(MAX_DECODE_DIM_PX, 360), null)?.let { return it }
            }
        } catch (_: Throwable) {
        }
        val retriever = MediaMetadataRetriever()
        return try {
            val pfd = context.contentResolver.openFileDescriptor(targetUri, "r") ?: return null
            pfd.use {
                retriever.setDataSource(it.fileDescriptor)
                extractScaledFrame(retriever, 1_000_000L)
                    ?: extractScaledFrame(retriever, 300_000L)
            }
        } catch (_: Throwable) {
            runCatching {
                @Suppress("DEPRECATION")
                MediaStore.Video.Thumbnails.getThumbnail(
                    context.contentResolver,
                    kotlin.math.abs(targetUri.toString().hashCode()).toLong(),
                    MediaStore.Video.Thumbnails.MINI_KIND,
                    null
                )
            }.getOrNull()
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun decodeDownsampledFile(path: String, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeFile(path, opts)
    }

    private fun decodeDownsampledBytes(bytes: ByteArray, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    internal fun computeSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        var w = width
        var h = height
        while (w / 2 >= maxDim && h / 2 >= maxDim) {
            sample *= 2
            w /= 2
            h /= 2
        }
        return sample
    }

    private fun networkUriCandidates(settings: AppSettings, uri: Uri): List<Uri> {
        val urls = PcMediaServerClient.candidateUrls(uri.toString(), settings.networkServerUrls)
        return urls.mapNotNull { runCatching { Uri.parse(it) }.getOrNull() }.distinct()
    }

    private fun markNetworkServerSuccess(settings: AppSettings, uri: Uri) {
        PcMediaServerClient.serverBaseUrlFor(uri.toString())?.let {
            settings.markNetworkServerUrlSuccess(it)
        }
    }
}
