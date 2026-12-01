package com.gaorfan.gplayerpromax

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RandomCycleTrackerTest {
    @Test
    fun doesNotRepeatBeforeTheEligibleCycleIsComplete() {
        val tracker = RandomCycleTracker()
        val videos = listOf("a", "b", "c")
        tracker.begin("folder-a")
        tracker.markPlayed("a")

        assertEquals(listOf(1, 2), tracker.nextCandidates(videos, "a"))
        tracker.markPlayed("b")
        assertEquals(listOf(2), tracker.nextCandidates(videos, "b"))

        tracker.markPlayed("c")
        // The cycle resets here, but the video that just ended is not repeated immediately.
        assertEquals(listOf(0, 1), tracker.nextCandidates(videos, "c"))
    }

    @Test
    fun changingFolderClearsThePreviousCycle() {
        val tracker = RandomCycleTracker()
        tracker.begin("folder-a")
        tracker.markPlayed("a")
        tracker.begin("folder-b")

        assertEquals(listOf(0), tracker.nextCandidates(listOf("a", "b"), "b"))
        tracker.clear()
        assertTrue(tracker.nextCandidates(listOf("a", "b"), null).isNotEmpty())
    }

    @Test
    fun excludedVideosDoNotBreakCycleReset() {
        val tracker = RandomCycleTracker()
        val videos = listOf("a", "b", "c")
        tracker.begin("folder-a")
        tracker.markPlayed("a")
        assertEquals(listOf(1), tracker.nextCandidates(videos, "a", excludedUris = setOf("c")))
        tracker.markPlayed("b")
        assertTrue(
            tracker.nextCandidates(videos, "b", excludedUris = setOf("c"))
                .all { videos[it] != "c" }
        )
    }

    @Test
    fun allPersistentExclusionsFallBackToAnotherVideoInsteadOfRepeatingCurrent() {
        val tracker = RandomCycleTracker()
        tracker.begin("folder-a")
        tracker.markPlayed("a")

        assertEquals(listOf(1), tracker.nextCandidates(
            listOf("a", "b"),
            currentUri = "a",
            excludedUris = setOf("b")
        ))
    }

    @Test
    fun smartSeekUsesFlexibleSpeedForShortVideosAndSlowsDownAsTheyGetLonger() {
        assertEquals(3.0, SmartSeekPolicy.ratio(60_000L, 300), 0.0001)
        assertEquals(0.50, SmartSeekPolicy.ratio(5 * 60_000L, 300), 0.0001)
        assertEquals(0.18, SmartSeekPolicy.ratio(45 * 60_000L, 300), 0.0001)
        assertEquals(0.06, SmartSeekPolicy.ratio(121 * 60_000L, 300), 0.0001)
        assertTrue(SmartSeekPolicy.label(30_000L, 300).contains("300%"))
    }
}
