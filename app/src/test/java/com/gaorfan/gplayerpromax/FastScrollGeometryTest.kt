package com.gaorfan.gplayerpromax

import org.junit.Assert.*
import org.junit.Test

class FastScrollGeometryTest {
    @Test fun acceptsOnlyTheVisibleThumbAndItsSmallTouchAllowance() {
        fun hit(x: Float, y: Float) = isFastScrollThumbHit(x, y, 62f, 150f, 67f, 220f, 1f)
        assertTrue(hit(65f, 175f))
        assertFalse(hit(65f, 45f))
        assertFalse(hit(45f, 175f))
        assertFalse(hit(66f, 300f))
    }

    @Test fun grabbingTheMiddleOfTheThumbDoesNotChangeScrollPosition() {
        assertEquals(0.5f, fastScrollFraction(130f, 20f, 10f, 200f), 0.001f)
        assertEquals(0f, fastScrollFraction(4f, 20f, 10f, 200f), 0f)
        assertEquals(1f, fastScrollFraction(999f, 20f, 10f, 200f), 0f)
    }
}
