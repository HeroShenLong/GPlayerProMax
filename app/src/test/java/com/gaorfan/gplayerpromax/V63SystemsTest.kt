package com.gaorfan.gplayerpromax

import android.graphics.Bitmap
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V63SystemsTest {

    @Test
    fun sortPolicyReversesAllOrderableVideoAndAlbumDimensions() {
        for (field in SortPolicy.VideoField.entries) {
            val descMode = SortPolicy.toVideoSortMode(field, descending = true)
            val ascMode = SortPolicy.toVideoSortMode(field, descending = false)
            if (field.reversible) {
                assertNotEquals("Reversible video field $field must have distinct asc/desc modes", descMode, ascMode)
                assertEquals(ascMode, SortPolicy.flipVideoSort(descMode))
                assertEquals(descMode, SortPolicy.flipVideoSort(ascMode))
                assertTrue(SortPolicy.parseVideoSort(descMode).descending)
                assertFalse(SortPolicy.parseVideoSort(ascMode).descending)
            } else {
                assertEquals(descMode, SortPolicy.flipVideoSort(descMode))
            }
            assertTrue(SortPolicy.videoShortLabel(descMode).isNotBlank())
            assertTrue(SortPolicy.videoLongHint(ascMode).isNotBlank())
        }

        for (field in SortPolicy.AlbumField.entries) {
            val descMode = SortPolicy.toAlbumSortMode(field, descending = true)
            val ascMode = SortPolicy.toAlbumSortMode(field, descending = false)
            if (field.reversible) {
                assertNotEquals("Reversible album field $field must have distinct asc/desc modes", descMode, ascMode)
                assertEquals(ascMode, SortPolicy.flipAlbumSort(descMode))
                assertEquals(descMode, SortPolicy.flipAlbumSort(ascMode))
                assertTrue(SortPolicy.parseAlbumSort(descMode).descending)
                assertFalse(SortPolicy.parseAlbumSort(ascMode).descending)
            } else {
                assertEquals(descMode, SortPolicy.flipAlbumSort(descMode))
            }
            assertTrue(SortPolicy.albumShortLabel(descMode).isNotBlank())
        }
    }

    @Test
    fun pcThumbnailFingerprintSurvivesIpChangesAndInvalidatesOnFileModification() {
        val base = BrowserEntry(
            uri = Uri.parse("http://192.168.31.10:8787/media?path=Movies/A.mp4"),
            name = "A.mp4",
            isFolder = false,
            source = BrowserEntry.SOURCE_NETWORK,
            displayPath = "Movies",
            remotePath = "Movies/A.mp4",
            thumbnailUri = Uri.parse("http://192.168.31.10:8787/thumb?path=Movies/A.mp4"),
            sizeBytes = 512_000_000L,
            dateModifiedSeconds = 1_760_000_000L
        )
        val newIpSameFile = base.copy(
            uri = Uri.parse("http://192.168.31.88:8787/media?path=Movies/A.mp4"),
            thumbnailUri = Uri.parse("http://192.168.31.88:8787/thumb?path=Movies/A.mp4")
        )
        val modifiedSize = base.copy(sizeBytes = 513_000_000L)
        val modifiedTime = base.copy(dateModifiedSeconds = 1_760_000_999L)

        val fpBase = PcThumbnailEngine.fingerprintFor(base)
        assertEquals(
            "DHCP IP change must hit identical local disk thumbnail",
            PcThumbnailEngine.diskFileName(fpBase),
            PcThumbnailEngine.diskFileName(PcThumbnailEngine.fingerprintFor(newIpSameFile))
        )
        assertNotEquals(
            "File size change must invalidate cached disk thumbnail",
            PcThumbnailEngine.diskFileName(fpBase),
            PcThumbnailEngine.diskFileName(PcThumbnailEngine.fingerprintFor(modifiedSize))
        )
        assertNotEquals(
            "File mtime change must invalidate cached disk thumbnail",
            PcThumbnailEngine.diskFileName(fpBase),
            PcThumbnailEngine.diskFileName(PcThumbnailEngine.fingerprintFor(modifiedTime))
        )
        assertEquals(4, PcThumbnailEngine.computeSampleSize(3840, 2160, 520))
        assertEquals(1, PcThumbnailEngine.computeSampleSize(480, 270, 520))
    }

    @Test
    fun pcThumbnailStorageRejectsCorruptStubsAndReadsValidFiles() {
        val dir = File(RuntimeEnvironment.getApplication().cacheDir, "v63-thumb-storage-test").apply {
            deleteRecursively()
            mkdirs()
        }
        val storage = PcThumbnailStorage(dir)
        val validName = PcThumbnailEngine.diskFileName("v3|valid")
        val corruptName = PcThumbnailEngine.diskFileName("v3|corrupt")

        // Write a tiny corrupt 16-byte stub -> readValidFile must reject & delete it
        storage.file(corruptName).writeBytes(ByteArray(16) { 1 })
        assertNull(storage.readValidFile(corruptName))
        assertFalse(storage.file(corruptName).exists())

        // Atomic store of a valid >128-byte payload succeeds and reads back cleanly
        storage.store(validName, limit = 10 * 1024 * 1024L) { out ->
            out.write(ByteArray(2048) { 0x42 })
            true
        }
        val stored = storage.readValidFile(validName)
        assertNotNull(stored)
        assertEquals(2048L, stored!!.length())
        dir.deleteRecursively()
    }

    @Test
    fun frameQualityInspectorDistinguishesBlackFramesFromDarkCinemaScenes() {
        assertTrue(FrameQualityInspector.isMostlyBlackStats(FrameQualityInspector.Stats(2.0f, 6, 4)))
        assertTrue(FrameQualityInspector.isMostlyBlackStats(FrameQualityInspector.Stats(9.5f, 20, 12)))
        assertFalse(
            "Dark scene with bright highlights must not be rejected as black",
            FrameQualityInspector.isMostlyBlackStats(FrameQualityInspector.Stats(8.5f, 160, 155))
        )
        assertFalse(FrameQualityInspector.isMostlyBlackStats(FrameQualityInspector.Stats(82.0f, 220, 180)))
    }

    @Test
    fun seekPreviewEngineFindsNearestFilmstripFrameAndIsolatesMediaSwitch() {
        val engine = SeekPreviewEngine(RuntimeEnvironment.getApplication())
        val uriA = "content://media/external/video/media/901"
        val bmp5s = Bitmap.createBitmap(16, 9, Bitmap.Config.RGB_565)
        val bmp15s = Bitmap.createBitmap(16, 9, Bitmap.Config.RGB_565)
        val bmp25s = Bitmap.createBitmap(16, 9, Bitmap.Config.RGB_565)

        engine.putFrameForTest(uriA, 5_000L, bmp5s)
        engine.putFrameForTest(uriA, 15_000L, bmp15s)
        engine.putFrameForTest(uriA, 25_000L, bmp25s)

        assertSame(bmp5s, engine.findNearestFrame(uriA, 6_200L))
        assertSame(bmp15s, engine.findNearestFrame(uriA, 13_400L))
        assertSame(bmp25s, engine.findNearestFrame(uriA, 40_000L))

        // Switching media must strictly clear previous video frames
        engine.resetForMedia(Uri.parse("content://media/external/video/media/902"))
        assertNull(engine.findNearestFrame(uriA, 15_000L))
        engine.shutdown()
    }

    @Test
    fun cinemaRotationAnimatorComputesValidContinuityScaleAndOpposingTilt() {
        val scale = CinemaRotationAnimator.computeContinuityScale(1200, 2608, 2608, 1200)
        assertTrue("Continuity scale must be in [0.68, 0.90], got $scale", scale in 0.68f..0.90f)
        val tiltToLand = CinemaRotationAnimator.computeStartTiltDegrees(goingLandscape = true, fromButton = true)
        val tiltToPort = CinemaRotationAnimator.computeStartTiltDegrees(goingLandscape = false, fromButton = true)
        assertTrue("Opposite rotation directions must have opposite tilt signs", tiltToLand * tiltToPort < 0f)
    }
}
