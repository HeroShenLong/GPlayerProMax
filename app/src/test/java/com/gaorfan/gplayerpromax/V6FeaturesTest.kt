package com.gaorfan.gplayerpromax

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V6FeaturesTest {

    @Test
    fun containerMorphGeometryPreservesAspectRatioWithoutStretching() {
        assertEquals(10f, ContainerMorphGeometry.lerp(10f, 50f, 0f), 0.0001f)
        assertEquals(30f, ContainerMorphGeometry.lerp(10f, 50f, 0.5f), 0.0001f)
        assertEquals(50f, ContainerMorphGeometry.lerp(10f, 50f, 1f), 0.0001f)

        // Landscape 16:9 bitmap (1600x900) drawn into portrait full-screen (400x800, aspect 0.5)
        // must crop width cleanly so source aspect == destination aspect (0.5), zero stretching!
        val portraitCrop = ContainerMorphGeometry.centerCropBounds(1600, 900, 400f, 800f)
        val portraitAspect = portraitCrop.width.toFloat() / portraitCrop.height.toFloat()
        assertEquals(0.5f, portraitAspect, 0.01f)
        assertEquals(0, portraitCrop.top)
        assertEquals(900, portraitCrop.bottom)

        // Tall portrait screenshot (400x800) collapsing into landscape album card (200x120, aspect 1.667)
        // must crop height cleanly so source aspect == destination aspect, zero pancake squashing!
        val cardCrop = ContainerMorphGeometry.centerCropBounds(400, 800, 200f, 120f)
        val cardAspect = cardCrop.width.toFloat() / cardCrop.height.toFloat()
        assertEquals(200f / 120f, cardAspect, 0.02f)
        assertEquals(0, cardCrop.left)
        assertEquals(400, cardCrop.right)
    }

    @Test
    fun collapsingHeaderScrollGeometryLocksToTopAndSnapsCleanly() {
        val headerH = 200f
        // At top (offset 0), header must stay at 0
        assertEquals(0f, HeaderScrollGeometry.nextTranslationY(0f, 0, 0, headerH), 0.01f)
        // Scrolling down 60px from top moves header exactly -60px (1:1 lock with row 0)
        assertEquals(-60f, HeaderScrollGeometry.nextTranslationY(0f, 60, 60, headerH), 0.01f)
        // Scrolling down past headerH fully tucks header at -200px
        assertEquals(-200f, HeaderScrollGeometry.nextTranslationY(-60f, 240, 300, headerH), 0.01f)
        // Scrolling back up 90px while mid-list reveals 90px of header (-110px)
        assertEquals(-110f, HeaderScrollGeometry.nextTranslationY(-200f, -90, 210, headerH), 0.01f)
        // Snap target: >45% visible snaps open (0f); <45% snaps closed (-headerH)
        assertEquals(0f, HeaderScrollGeometry.snapTarget(-80f, headerH, 500)!!, 0.01f)
        assertEquals(-headerH, HeaderScrollGeometry.snapTarget(-130f, headerH, 500)!!, 0.01f)
        // Backdrop alpha is 0 at top and 1 once scrolled
        assertEquals(0f, HeaderScrollGeometry.backdropAlpha(0, 54f), 0.001f)
        assertEquals(1f, HeaderScrollGeometry.backdropAlpha(100, 54f), 0.001f)
        // Status bar scrim fades in as header tucks away
        assertEquals(0f, HeaderScrollGeometry.statusBarScrimAlpha(0f, headerH), 0.001f)
        assertEquals(1f, HeaderScrollGeometry.statusBarScrimAlpha(-headerH, headerH), 0.001f)
    }

    @Test
    fun continueWatchingCardDefaultsToOffInSettings() {
        assertEquals(0, PlayerOption.CONTINUE_CARD.defaultIndex)
        assertEquals("关闭", PlayerOption.CONTINUE_CARD.values[PlayerOption.CONTINUE_CARD.defaultIndex])
        assertEquals("开启", PlayerOption.CONTINUE_CARD.values[1])
    }

    @Test
    fun introOutroPolicySkipsLongVideosAndProtectsShortClips() {
        assertEquals(90_000L, IntroOutroPolicy.introTargetMs(0L, 25 * 60_000L, 90))
        assertNull(IntroOutroPolicy.introTargetMs(40_000L, 25 * 60_000L, 90))
        assertNull(IntroOutroPolicy.introTargetMs(0L, 60_000L, 90))
        assertNull(IntroOutroPolicy.introTargetMs(0L, 25 * 60_000L, 0))

        assertFalse(IntroOutroPolicy.shouldTriggerOutroSkip(23 * 60_000L, 25 * 60_000L, 60))
        assertTrue(IntroOutroPolicy.shouldTriggerOutroSkip(24 * 60_000L, 25 * 60_000L, 60))
        assertFalse(IntroOutroPolicy.shouldTriggerOutroSkip(55_000L, 60_000L, 30))
    }

    @Test
    fun storyboardTimestampsDistributeEvenlyInsideDuration() {
        val stamps = StoryboardSheet.storyboardTimestamps(130_000L, 12)
        assertEquals(12, stamps.size)
        assertEquals(10_000L, stamps.first())
        assertEquals(120_000L, stamps.last())
        assertTrue(stamps.zipWithNext().all { (a, b) -> b > a })
        assertTrue(StoryboardSheet.storyboardTimestamps(0L, 12).isEmpty())
    }
}
