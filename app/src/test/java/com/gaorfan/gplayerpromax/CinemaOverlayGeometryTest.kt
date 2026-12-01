package com.gaorfan.gplayerpromax

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CinemaOverlayGeometryTest {
    @Test fun landscapeCutoutReducesAvailableControlWidthNotPreviewSize() {
        val full = cinemaOverlayGeometry(32, 869, 869, 400)
        val inset = cinemaOverlayGeometry(32, 815, 869, 400)
        assertEquals(full.previewWidth, inset.previewWidth)
        assertEquals(full.previewHeight, inset.previewHeight)
        assertEquals(232, inset.previewWidth)
        assertEquals(131, inset.previewHeight)
    }

    @Test fun narrowScreenPreservesRoomForTheControlsAtLargestMargin() {
        val screen = cinemaOverlayGeometry(52, 320, 320, 720)
        assertTrue(320 - 2 * screen.side >= 284)
        assertTrue(screen.side > 0)
    }

    @Test fun veryShortLandscapeKeepsPreviewSixteenByNine() {
        val screen = cinemaOverlayGeometry(32, 640, 640, 190)
        assertTrue(screen.previewHeight <= 88)
        assertTrue(kotlin.math.abs(screen.previewWidth * 9 / 16.0 - screen.previewHeight) <= 1)
    }
}
