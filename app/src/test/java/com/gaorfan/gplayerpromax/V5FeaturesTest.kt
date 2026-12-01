package com.gaorfan.gplayerpromax

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V5FeaturesTest {

    @Test
    fun scrubberGeometryClampsFractionAndComputesVerticalPrecisionTiers() {
        assertEquals(0f, ScrubberGeometry.fractionForX(-10f, 20f, 220f), 0.0001f)
        assertEquals(0.5f, ScrubberGeometry.fractionForX(120f, 20f, 220f), 0.0001f)
        assertEquals(1f, ScrubberGeometry.fractionForX(999f, 20f, 220f), 0.0001f)
        assertEquals(500, ScrubberGeometry.progressForFraction(0.5f, 1000))

        val normal = ScrubberGeometry.precisionMultiplierForVerticalOffset(20f, 2f)
        assertEquals(1.0f, normal.first, 0.0001f)
        assertEquals("", normal.second)

        val medium = ScrubberGeometry.precisionMultiplierForVerticalOffset(140f, 2f)
        assertEquals(0.35f, medium.first, 0.0001f)
        assertTrue(medium.second.contains("0.35"))

        val ultra = ScrubberGeometry.precisionMultiplierForVerticalOffset(-260f, 2f)
        assertEquals(0.12f, ultra.first, 0.0001f)
        assertTrue(ultra.second.contains("0.12"))
    }

    @Test
    fun audioFxBoostMapsPercentToMillibelsSafely() {
        assertEquals(0, AudioFxController.boostPercentToGainMillibels(80))
        assertEquals(0, AudioFxController.boostPercentToGainMillibels(100))
        assertEquals(900, AudioFxController.boostPercentToGainMillibels(150))
        assertEquals(1800, AudioFxController.boostPercentToGainMillibels(200))
        assertEquals(1800, AudioFxController.boostPercentToGainMillibels(260))
        assertEquals(AudioFxController.Preset.CINEMA, AudioFxController.Preset.fromId(1))
        assertEquals(AudioFxController.Preset.FLAT, AudioFxController.Preset.fromId(99))
    }

    @Test
    fun mediaInfoInspectorFormatsBadgesCodecsAndBitrate() {
        assertEquals("4K", MediaInfoInspector.qualityBadge(3840, 2160))
        assertEquals("4K", MediaInfoInspector.qualityBadge(2160, 3840))
        assertEquals("2K", MediaInfoInspector.qualityBadge(2560, 1440))
        assertEquals("1080P", MediaInfoInspector.qualityBadge(1920, 1080))
        assertEquals("720P", MediaInfoInspector.qualityBadge(1280, 720))
        assertNull(MediaInfoInspector.qualityBadge(640, 480))
        assertTrue(MediaInfoInspector.isUltraHd("4K"))
        assertFalse(MediaInfoInspector.isUltraHd("1080P"))

        assertEquals("HEVC (H.265)", MediaInfoInspector.friendlyCodec("video/hevc"))
        assertEquals("AVC (H.264)", MediaInfoInspector.friendlyCodec("video/avc"))
        assertEquals("AV1", MediaInfoInspector.friendlyCodec("video/av01"))
        assertEquals("AAC", MediaInfoInspector.friendlyCodec("audio/mp4a-latm"))
        assertEquals("12.5 Mbps", MediaInfoInspector.formatBitrate(12_500_000))
        assertEquals("320 Kbps", MediaInfoInspector.formatBitrate(320_000))
        assertEquals("60 fps", MediaInfoInspector.formatFps(60f))
        assertEquals("23.9 fps", MediaInfoInspector.formatFps(23.976f))
    }

    @Test
    fun dampedSpringInterpolatorRespectsBoundariesAndOvershootsSubtly() {
        val spring = SpringMotion.DampedSpringInterpolator(dampingRatio = 0.74f, omega = 13.5f)
        assertEquals(0f, spring.getInterpolation(0f), 0.0001f)
        assertEquals(1f, spring.getInterpolation(1f), 0.0001f)
        val peak = (1..99).maxOf { spring.getInterpolation(it / 100f) }
        assertTrue("Expected subtle spring overshoot > 1.0, got $peak", peak > 1.005f && peak < 1.12f)
    }

    @Test
    fun themeLabelsMatchAllThreeModes() {
        assertEquals("影院暗黑", AppThemeHelper.themeLabel(AppThemeHelper.THEME_DARK))
        assertEquals("暖白玻璃", AppThemeHelper.themeLabel(AppThemeHelper.THEME_LIGHT))
        assertEquals("跟随系统", AppThemeHelper.themeLabel(AppThemeHelper.THEME_SYSTEM))
    }
}
