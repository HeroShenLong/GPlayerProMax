package com.gaorfan.gplayerpromax

import org.junit.Assert.*
import org.junit.Test

class PlaybackToolsTest {
    @Test fun parsesSecondsMinutesAndHours() {
        assertEquals(90_000L, parsePlaybackTime(" 90 "))
        assertEquals(90_000L, parsePlaybackTime("1:30"))
        assertEquals(3_723_000L, parsePlaybackTime("01：02：03"))
        assertEquals(4_200_000L, parsePlaybackTime("70:00"))
    }

    @Test fun rejectsAmbiguousOrInvalidTime() {
        listOf("", "-4", "1:60", "1::20", "1:00:60", "1:2:3:4", "99999999999999").forEach {
            assertNull("Should reject $it", parsePlaybackTime(it))
        }
    }

    @Test fun segmentRequiresOrderedPointsAndASecondBetweenThem() {
        val repeat = SegmentRepeat()
        assertFalse(repeat.endAt(9_000L))
        repeat.startAt(4_000L)
        assertFalse(repeat.endAt(3_000L))
        assertFalse(repeat.endAt(4_999L))
        assertTrue(repeat.endAt(5_000L))
    }

    @Test fun repeatDoesNotHammerBackendWhileSeekIsPending() {
        val repeat = SegmentRepeat()
        repeat.startAt(1_000L)
        repeat.endAt(5_000L)
        assertNull(repeat.nextSeek(4_999L, 100L))
        assertEquals(1_000L, repeat.nextSeek(5_000L, 200L))
        assertNull(repeat.nextSeek(5_050L, 400L))
        assertNull(repeat.nextSeek(1_050L, 500L))
        assertEquals(1_000L, repeat.nextSeek(5_000L, 700L))
        repeat.clear()
        assertNull(repeat.nextSeek(5_000L, 3_000L))
    }

    @Test fun extensionOptionKeepsTheRestOfTheNameIntact() {
        assertEquals("作品.v2", pcDisplayName("作品.v2.mkv", true))
        assertEquals("作品.v2.mkv", pcDisplayName("作品.v2.mkv", false))
        assertEquals(".hidden", pcDisplayName(".hidden", true))
        assertEquals("无后缀", pcDisplayName("无后缀", true))
    }
}
