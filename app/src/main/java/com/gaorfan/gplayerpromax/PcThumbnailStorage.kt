package com.gaorfan.gplayerpromax

import java.io.File
import java.io.OutputStream

internal class PcThumbnailStorage(private val directory: File) {
    data class Usage(val files: Int, val bytes: Long)

    private val cacheName = Regex("[0-9a-f]{64}\\.jpg")
    private var knownBytes: Long? = null

    fun file(name: String): File {
        require(cacheName.matches(name))
        return File(directory, name)
    }

    /**
     * Returns an existing valid cache file (> 128 bytes) and refreshes its LRU timestamp
     * so actively browsed PC folders stay hot on local phone storage.
     */
    fun readValidFile(name: String): File? {
        val target = file(name)
        if (!target.isFile) return null
        val len = target.length()
        if (len <= 128L) {
            runCatching { target.delete() }
            return null
        }
        val now = System.currentTimeMillis()
        if (now - target.lastModified() > 60_000L) {
            runCatching { target.setLastModified(now) }
        }
        return target
    }

    @Synchronized
    fun usage(): Usage {
        val files = thumbnails()
        return Usage(files.size, files.sumOf(File::length)).also { knownBytes = it.bytes }
    }

    @Synchronized
    fun store(name: String, limit: Long, write: (OutputStream) -> Boolean) {
        val target = file(name)
        if (target.isFile && target.length() > 0L) return
        if (!directory.isDirectory && !directory.mkdirs()) return
        val previous = knownBytes ?: usage().bytes
        val temp = File.createTempFile("gplayer-thumb-", ".tmp", directory)
        try {
            if (!temp.outputStream().use(write) || temp.length() <= 0L) return
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) return
            knownBytes = previous + target.length()
            if ((knownBytes ?: 0L) > limit) trimTo(limit)
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    @Synchronized
    fun trimTo(limit: Long): Usage {
        val files = thumbnails()
        var bytes = files.sumOf(File::length)
        var count = files.size
        if (bytes > limit) {
            for (file in files.sortedBy(File::lastModified)) {
                val size = file.length()
                if (file.delete()) {
                    bytes -= size
                    count--
                }
                if (bytes <= limit) break
            }
        }
        return Usage(count, bytes).also { knownBytes = it.bytes }
    }

    @Synchronized
    fun clear(): Usage {
        thumbnails().forEach(File::delete)
        return usage()
    }

    private fun thumbnails(): List<File> = directory.listFiles { file ->
        file.isFile && cacheName.matches(file.name)
    }?.toList().orEmpty()
}
