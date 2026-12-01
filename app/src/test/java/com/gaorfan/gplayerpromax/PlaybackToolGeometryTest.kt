package com.gaorfan.gplayerpromax

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackToolGeometryTest {
    @Test fun portraitSheetLeavesItsSideGutters() {
        val sheet = playbackToolGeometry(320, 720, false)
        assertEquals(296, sheet.width)
        assertTrue(sheet.listHeight >= 3 * 54)
        assertTrue(sheet.listHeight + sheet.bottomGap + 92 < 720)
    }

    @Test fun landscapeSheetDoesNotCoverTheWholeVideo() {
        val sheet = playbackToolGeometry(869, 400, true)
        assertEquals(560, sheet.width)
        assertTrue(sheet.listHeight + sheet.bottomGap + 92 <= 320)
        assertTrue(sheet.listHeight >= 2 * 54)
    }

    @Test fun tabletToolQueueStillHasAHeightCap() {
        val sheet = playbackToolGeometry(1440, 960, true)
        assertEquals(560, sheet.width)
        assertEquals(480, sheet.listHeight)
    }
}
