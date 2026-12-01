package com.gaorfan.gplayerpromax

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeNavigationGeometryTest {
    @Test fun fiveTabsKeepTouchRoomOnNarrowPhones() {
        val narrow = nativeNavigationBounds(320, 0, 0, 12, 560)
        assertEquals(12, narrow.left)
        assertEquals(296, narrow.width)
        assertTrue((narrow.width - 8) / 5 >= 44)
    }

    @Test fun landscapeCutoutsDoNotMoveTheCapsuleOverTheSafeEdge() {
        val dock = nativeNavigationBounds(869, 42, 0, 20, 560)
        assertEquals(560, dock.width)
        assertEquals(175, dock.left)
        assertTrue(dock.left >= 62)
    }

    @Test fun measuredDockKeepsEqualWhitespaceInsideOppositeInsets() {
        val dock = nativeNavigationBounds(402, 10, 24, 20, 560)
        assertEquals(20, dock.left - 10)
        assertEquals(20, 402 - 24 - dock.left - dock.width)
    }
}
