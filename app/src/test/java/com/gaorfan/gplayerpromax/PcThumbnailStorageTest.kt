package com.gaorfan.gplayerpromax

import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PcThumbnailStorageTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun storesCountsAndTrimsOldestThumbnail() {
        val dir = temporary.newFolder()
        val storage = PcThumbnailStorage(dir)
        val older = "a".repeat(64) + ".jpg"
        val newer = "b".repeat(64) + ".jpg"
        storage.store(older, 100L) { it.write(ByteArray(12)); true }
        assertTrue(storage.file(older).setLastModified(1_000L))
        storage.store(newer, 20L) { it.write(ByteArray(16)); true }
        assertFalse(storage.file(older).exists())
        assertTrue(storage.file(newer).exists())
        assertEquals(PcThumbnailStorage.Usage(1, 16), storage.usage())
    }

    @Test fun clearOnlyRemovesRecognizedThumbnailFiles() {
        val dir = temporary.newFolder()
        val keep = File(dir, "unrelated.jpg").apply { writeBytes(byteArrayOf(1)) }
        val index = File(dir, "history.json").apply { writeText("{}") }
        val thumb = File(dir, "c".repeat(64) + ".jpg").apply { createNewFile() }
        val storage = PcThumbnailStorage(dir)
        assertEquals(PcThumbnailStorage.Usage(1, 0), storage.usage())
        assertEquals(PcThumbnailStorage.Usage(0, 0), storage.clear())
        assertFalse(thumb.exists())
        assertTrue(keep.exists())
        assertTrue(index.exists())
    }
}
