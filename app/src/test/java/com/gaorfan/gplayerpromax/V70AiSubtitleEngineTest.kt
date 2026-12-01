package com.gaorfan.gplayerpromax

import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V70AiSubtitleEngineTest {

    @Test
    fun srtFormattingSupportsAllFourBilingualDisplayModesAndTimestamps() {
        assertEquals("00:00:00,000", AiSubtitleCache.formatSrtTime(0L))
        assertEquals("01:02:03,456", AiSubtitleCache.formatSrtTime(3_723_456L))

        val cues = listOf(
            AiSubtitleCue(1200L, 4800L, "今夜の月がとても綺麗ですね。", "今晚的月色真美啊。", "ja", "zh"),
            AiSubtitleCue(5200L, 8400L, "Let's go watch a movie.", "我们一起去看电影吧。", "en", "zh")
        )

        val transTop = AiSubtitleCache.toSrt(cues, AiSubtitleConfig.DISPLAY_BILINGUAL_TRANS_TOP)
        assertTrue(transTop.contains("00:00:01,200 --> 00:00:04,800"))
        assertTrue(transTop.contains("今晚的月色真美啊。\r\n今夜の月がとても綺麗ですね。"))

        val origTop = AiSubtitleCache.toSrt(cues, AiSubtitleConfig.DISPLAY_BILINGUAL_ORIG_TOP)
        assertTrue(origTop.contains("今夜の月がとても綺麗ですね。\r\n今晚的月色真美啊。"))

        val transOnly = AiSubtitleCache.toSrt(cues, AiSubtitleConfig.DISPLAY_TRANSLATION_ONLY)
        assertTrue(transOnly.contains("今晚的月色真美啊。"))
        assertFalse(transOnly.contains("今夜の月がとても綺麗ですね。"))

        val origOnly = AiSubtitleCache.toSrt(cues, AiSubtitleConfig.DISPLAY_ORIGINAL_ONLY)
        assertTrue(origOnly.contains("Let's go watch a movie."))
        assertFalse(origOnly.contains("我们一起去看电影吧。"))
    }

    @Test
    fun subtitleCachePersistsLoadsDeletesAndClearsCleanly() {
        val ctx = RuntimeEnvironment.getApplication()
        val cache = AiSubtitleCache(ctx)
        cache.clearAll()

        val keyA = cache.cacheKey("pc:movies/test.mkv", "auto", "zh")
        val keyB = cache.cacheKey("pc:movies/test.mkv", "auto", "ja")
        assertNotEquals(keyA, keyB)

        val cues = listOf(
            AiSubtitleCue(500L, 3100L, "Hello world", "你好世界", "en", "zh"),
            AiSubtitleCue(4000L, 7500L, "How are you?", "你好吗？", "en", "zh")
        )
        cache.save(keyA, cues)
        val loaded = cache.load(keyA)
        assertEquals(2, loaded.size)
        assertEquals("你好世界", loaded[0].translatedText)
        assertEquals("Hello world", loaded[0].originalText)

        assertTrue(cache.delete(keyA))
        assertTrue(cache.load(keyA).isEmpty())
    }

    @Test
    fun eightModernCinemaPresetsAndCustomOverridesResolvePredictably() {
        val ctx = RuntimeEnvironment.getApplication()
        val settings = AppSettings(ctx)

        assertEquals(8, AiSubtitleConfig.StylePreset.entries.size)
        for (preset in AiSubtitleConfig.StylePreset.entries) {
            settings.applyAiSubtitlePreset(preset)
            val style = AiSubtitleConfig.resolveStyle(settings)
            assertEquals(preset, style.preset)
            assertEquals(preset.fontSizeSp, style.fontSizeSp)
            assertEquals(preset.primaryColor, style.primaryColor)
            assertEquals(preset.outlineMode, style.outlineMode)
            assertEquals(preset.useSerifFont, style.useSerifFont)
        }

        // Apply custom overrides on top of Netflix 4K preset
        settings.applyAiSubtitlePreset(AiSubtitleConfig.StylePreset.NETFLIX_4K)
        settings.aiSubtitleFontSizeSp = 24
        settings.aiSubtitleBgOpacity = 52
        settings.aiSubtitleTextColor = 2 // 香槟淡金
        settings.aiSubtitleBottomOffsetPct = 15
        val custom = AiSubtitleConfig.resolveStyle(settings)
        assertEquals(24, custom.fontSizeSp)
        assertEquals(15, custom.bottomOffsetPct)
        assertEquals(0xFFF1DFB4.toInt(), custom.primaryColor)
        assertTrue("52% opacity should yield ~132 alpha", Color.alpha(custom.bgColorWithAlpha) in 128..138)

        // Switching preset resets custom overrides cleanly
        settings.applyAiSubtitlePreset(AiSubtitleConfig.StylePreset.PEARL_FROST_CINEMA)
        val reset = AiSubtitleConfig.resolveStyle(settings)
        assertEquals(AiSubtitleConfig.StylePreset.PEARL_FROST_CINEMA.fontSizeSp, reset.fontSizeSp)
        assertEquals(AiSubtitleConfig.StylePreset.PEARL_FROST_CINEMA.primaryColor, reset.primaryColor)

        // Verify detected language short names and quick correction sheet
        assertEquals("日语", AiSubtitleConfig.detectedLangShortName("ja"))
        assertEquals("中文", AiSubtitleConfig.detectedLangShortName("zh-CN"))
        assertEquals("英语", AiSubtitleConfig.detectedLangShortName("en"))
        val quickPage = AiSubtitleUiBuilder.buildQuickLanguageCorrectionPage(settings, "zh") {}
        assertEquals(4, quickPage.groups.first().rows.size)
    }

    @Test
    fun pcm16LeConversionAndResamplerPreserveSignalBounds() {
        val bb = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        bb.putShort(0)
        bb.putShort(16384)
        bb.putShort(-16384)
        bb.putShort(32767)
        val floats = LocalAudioWindowExtractor.pcm16LeBytesToFloats(bb.array())
        assertEquals(4, floats.size)
        assertEquals(0f, floats[0], 0.001f)
        assertEquals(0.5f, floats[1], 0.001f)
        assertEquals(-0.5f, floats[2], 0.001f)
        assertTrue(floats[3] in 0.99f..1.0f)

        // 48kHz -> 16kHz downsampling (3:1 exact length ratio)
        val src48k = FloatArray(4800) { i -> kotlin.math.sin(i * 0.05).toFloat() }
        val dst16k = LocalAudioWindowExtractor.resampleLinear(src48k, 48_000, 16_000)
        assertEquals(1600, dst16k.size)
        assertTrue(dst16k.all { it in -1.01f..1.01f })
    }

    @Test
    fun senseVoiceTagParserAndTokenizerDetokenizerCleanMultilingualText() {
        val jaClean = OnDeviceAsrEngine.cleanSenseVoiceText(
            "<|ja|><|NEUTRAL|><|Speech|><|woitn|>今夜の月がとても綺麗ですね。"
        )
        assertEquals("今夜の月がとても綺麗ですね。", jaClean)
        assertEquals("ja", OnDeviceAsrEngine.parseSenseVoiceLang("<|ja|>", jaClean))

        val zhClean = OnDeviceAsrEngine.cleanSenseVoiceText(
            "<|zh|><|HAPPY|><|Speech|>欢迎使用极光影院播放器！"
        )
        assertEquals("欢迎使用极光影院播放器！", zhClean)
        assertEquals("zh", OnDeviceAsrEngine.parseSenseVoiceLang("<|zh|>", zhClean))
        assertEquals("zh", OnDeviceAsrEngine.parseSenseVoiceLang("", zhClean))

        assertEquals("你好，你今天好吗？", SentencePieceUnigramTokenizer.cleanDecoded("▁你▁好,▁你▁今▁天▁好▁吗?", "zh"))
        assertEquals("The weather is great today.", SentencePieceUnigramTokenizer.cleanDecoded("▁the ▁weather ▁is ▁great ▁today .", "en"))
    }

    @Test
    fun traditionalChineseAlwaysConvertsToCrispSimplifiedChinese() {
        val tsvCandidates = listOf(
            java.io.File("src/main/assets/ai_models/zh_t2s.tsv"),
            java.io.File("app/src/main/assets/ai_models/zh_t2s.tsv")
        )
        val tsv = tsvCandidates.first { it.isFile }
        ZhSimplifiedConverter.loadFromFile(tsv)

        val trad = "這是一個測試，我們喜歡觀看電影與動漫，謝謝大家對軟件的支持！怎麼樣？這個時間點還沒開關機。"
        val simp = ZhSimplifiedConverter.toSimplified(trad)
        assertTrue("Expected simplified '这是一个测试', got: $simp", simp.contains("这是一个测试"))
        assertTrue("Expected simplified '电影与动漫', got: $simp", simp.contains("电影与动漫"))
        assertTrue("Expected simplified '谢谢大家', got: $simp", simp.contains("谢谢大家"))
        assertTrue("Expected simplified '怎么样', got: $simp", simp.contains("怎么样"))
        assertFalse("Must not retain Traditional '這'", simp.contains('這'))
        assertFalse("Must not retain Traditional '們'", simp.contains('們'))
        assertFalse("Must not retain Traditional '電影'", simp.contains("電影"))
    }

    @Test
    fun cinemaSubtitleFormatterCleansPunctuationAndBalancesLongLines() {
        // Strips ugly trailing periods/commas while keeping expressive ? and !
        assertEquals(
            "今晚的月色真是太美了 我们一起去看海吧",
            CinemaSubtitleFormatter.cleanLine("今晚的月色真是太美了，我们一起去看海吧。", isChinese = true)
        )
        assertEquals(
            "你准备好出发了吗？",
            CinemaSubtitleFormatter.cleanLine("你准备好出发了吗？", isChinese = true)
        )
        assertEquals(
            "太帅了！",
            CinemaSubtitleFormatter.cleanLine("太帅了！", isChinese = true)
        )

        // Long portrait Chinese line wraps symmetrically without orphan 1-char widow
        val wrapped = CinemaSubtitleFormatter.formatForDisplay(
            raw = "当你在小米手机上观看电脑里的高清4K视频时，画面非常流畅。",
            isChinese = true,
            isLandscape = false
        )
        val rows = wrapped.split('\n')
        assertEquals("Long line should split symmetrically into 2 rows: $wrapped", 2, rows.size)
        assertTrue("Row 1 should have balanced length: ${rows[0]}", rows[0].length >= 8)
        assertTrue("Row 2 must not be an orphan widow: ${rows[1]}", rows[1].length >= 6)
    }
}
