package com.gaorfan.gplayerpromax

import android.graphics.Color

/**
 * V7.1 Flagship AI Real-Time Subtitle Styling, 8 Modern Streaming/Cinema Presets,
 * Language, and Engine Configuration Model.
 *
 * Crafted after Apple TV+, Netflix 4K HDR, Infuse Pro, IMAX Laser, Criterion Collection,
 * Disney+, and modern 4K streaming players — zero dated TV-caption aesthetics.
 */
internal object AiSubtitleConfig {

    // Source speech language options (SenseVoice & Whisper natively support auto + zh/en/ja)
    const val SRC_AUTO = "auto"
    const val SRC_ZH = "zh"
    const val SRC_EN = "en"
    const val SRC_JA = "ja"

    // Target translation language options
    const val TGT_NONE = "none"
    const val TGT_ZH = "zh"
    const val TGT_EN = "en"
    const val TGT_JA = "ja"

    // Bilingual display modes
    const val DISPLAY_BILINGUAL_TRANS_TOP = 0 // 译文在上 · 原文在下
    const val DISPLAY_BILINGUAL_ORIG_TOP = 1  // 原文在上 · 译文在下
    const val DISPLAY_TRANSLATION_ONLY = 2    // 仅显示译文
    const val DISPLAY_ORIGINAL_ONLY = 3       // 仅显示原文

    // Dual-engine routing modes (Scheme C)
    const val ENGINE_HYBRID_AUTO = 0   // 智能混合（优先电脑 AI / 电脑抽音频 + 手机离线）
    const val ENGINE_DEVICE_ONLY = 1   // 仅手机纯离线（SenseVoice + OPUS-MT）
    const val ENGINE_PC_PREFERRED = 2  // 优先电脑服务器算力

    // Outline / optical halo modes (all rendered via anti-aliased multi-pass vector halo, zero jagged shadowLayer!)
    const val OUTLINE_STRONG = 0 // 精致圆角描边 + 柔光外晕
    const val OUTLINE_SHADOW = 1 // 电影级柔羽化光学暗晕（默认推荐，零锯齿）
    const val OUTLINE_NONE = 2   // 纯净无描边

    enum class StylePreset(
        val id: Int,
        val title: String,
        val shortTitle: String,
        val subtitle: String,
        val primaryColor: Int,
        val secondaryColor: Int,
        val bgColorRgb: Int,
        val bgOpacityPct: Int,
        val borderColor: Int,
        val outlineMode: Int,
        val fontSizeSp: Int,
        val cornerRadiusDp: Float = 15f,
        val useSerifFont: Boolean = false,
        val showLangTags: Boolean = false,
        val liquidGlassSheen: Boolean = false
    ) {
        APPLE_TV_GLASS(
            id = 0,
            title = "Apple TV+ 液态玻璃",
            shortTitle = "Apple 玻璃",
            subtitle = "烟熏通透磨砂胶囊 + 0.6dp 微光折边（推荐）",
            primaryColor = 0xFFF9FBFF.toInt(),
            secondaryColor = 0xFFC8D4E6.toInt(),
            bgColorRgb = 0x0B0F1A,
            bgOpacityPct = 62,
            borderColor = 0x3AFFFFFF,
            outlineMode = OUTLINE_SHADOW,
            fontSizeSp = 18,
            cornerRadiusDp = 16f,
            liquidGlassSheen = true
        ),
        NETFLIX_4K(
            id = 1,
            title = "Netflix 4K 影院原版",
            shortTitle = "Netflix 4K",
            subtitle = "无底框纯享 4K 画面 · 柔滑光学暗晕零锯齿",
            primaryColor = 0xFFFFFFFF.toInt(),
            secondaryColor = 0xFFE2E8F2.toInt(),
            bgColorRgb = 0x000000,
            bgOpacityPct = 0,
            borderColor = 0x00000000,
            outlineMode = OUTLINE_SHADOW,
            fontSizeSp = 19,
            cornerRadiusDp = 12f
        ),
        INFUSE_PRO(
            id = 2,
            title = "Infuse 极简光学浮雕",
            shortTitle = "Infuse 浮雕",
            subtitle = "超轻暗纱晕染 + 象牙白精雕细轮廓 · 发烧友挚爱",
            primaryColor = 0xFFFAF9F5.toInt(),
            secondaryColor = 0xFFB8CCE0.toInt(),
            bgColorRgb = 0x090C12,
            bgOpacityPct = 28,
            borderColor = 0x00000000,
            outlineMode = OUTLINE_STRONG,
            fontSizeSp = 19,
            cornerRadiusDp = 14f
        ),
        IMAX_LASER_GOLD(
            id = 3,
            title = "IMAX 激光香槟金",
            shortTitle = "IMAX 香槟",
            subtitle = "低饱和高级香槟淡金 + 微光烟熏纱底 · 胶片级质感",
            primaryColor = 0xFFF1DFB4.toInt(),
            secondaryColor = 0xFFDCE3EE.toInt(),
            bgColorRgb = 0x0A0C12,
            bgOpacityPct = 34,
            borderColor = 0x2AE8C87A,
            outlineMode = OUTLINE_SHADOW,
            fontSizeSp = 19,
            cornerRadiusDp = 14f,
            liquidGlassSheen = true
        ),
        CRITERION_ART(
            id = 4,
            title = "Criterion 艺术院线",
            shortTitle = "艺术院线",
            subtitle = "电影蓝光级暖乳白衬线体 + 柔光胶片暗影",
            primaryColor = 0xFFF4EFE2.toInt(),
            secondaryColor = 0xFFD0C7B5.toInt(),
            bgColorRgb = 0x000000,
            bgOpacityPct = 0,
            borderColor = 0x00000000,
            outlineMode = OUTLINE_SHADOW,
            fontSizeSp = 19,
            cornerRadiusDp = 10f,
            useSerifFont = true
        ),
        DISNEY_BILINGUAL(
            id = 5,
            title = "Disney+ 双语精译卡片",
            shortTitle = "双语精译",
            subtitle = "带「译 / 原」微徽章 + 午夜玻璃卡 · 追剧外语精学",
            primaryColor = 0xFFFFFFFF.toInt(),
            secondaryColor = 0xFF9CD5FF.toInt(),
            bgColorRgb = 0x0E1525,
            bgOpacityPct = 76,
            borderColor = 0x3DFFFFFF,
            outlineMode = OUTLINE_SHADOW,
            fontSizeSp = 17,
            cornerRadiusDp = 16f,
            showLangTags = true,
            liquidGlassSheen = true
        ),
        STREAMING_4K_BAR(
            id = 6,
            title = "4K 流媒体柔黑带",
            shortTitle = "流媒体黑带",
            subtitle = "无硬框微圆角极简柔黑条 · 强光与动漫画面清晰无干扰",
            primaryColor = 0xFFFFFFFF.toInt(),
            secondaryColor = 0xFFD0D9E8.toInt(),
            bgColorRgb = 0x080A0F,
            bgOpacityPct = 54,
            borderColor = 0x00000000,
            outlineMode = OUTLINE_NONE,
            fontSizeSp = 18,
            cornerRadiusDp = 9f
        ),
        PEARL_FROST_CINEMA(
            id = 7,
            title = "极昼雾白（暗场大片）",
            shortTitle = "极昼雾白",
            subtitle = "冷雾半透珍珠玻璃 + 深炭墨字色 · 暗黑科幻电影绝配",
            primaryColor = 0xFF111520.toInt(),
            secondaryColor = 0xFF4B5568.toInt(),
            bgColorRgb = 0xECF0F7,
            bgOpacityPct = 78,
            borderColor = 0x99FFFFFF.toInt(),
            outlineMode = OUTLINE_NONE,
            fontSizeSp = 18,
            cornerRadiusDp = 16f,
            liquidGlassSheen = true
        );

        companion object {
            fun fromId(id: Int): StylePreset = entries.firstOrNull { it.id == id } ?: APPLE_TV_GLASS
        }
    }

    data class TextColorOption(val id: Int, val label: String, val color: Int)

    val textColorPalette = listOf(
        TextColorOption(0, "跟随预设", 0),
        TextColorOption(1, "纯白影院", 0xFFFFFFFF.toInt()),
        TextColorOption(2, "香槟淡金", 0xFFF1DFB4.toInt()),
        TextColorOption(3, "暖乳象牙", 0xFFF4EFE2.toInt()),
        TextColorOption(4, "极光冰蓝", 0xFF9CD5FF.toInt()),
        TextColorOption(5, "暮霞柔粉", 0xFFFFC2D6.toInt())
    )

    data class ResolvedStyle(
        val preset: StylePreset,
        val primaryColor: Int,
        val secondaryColor: Int,
        val bgColorWithAlpha: Int,
        val borderColor: Int,
        val outlineMode: Int,
        val fontSizeSp: Int,
        val bottomOffsetPct: Int,
        val bilingualMode: Int,
        val cornerRadiusDp: Float,
        val useSerifFont: Boolean,
        val showLangTags: Boolean,
        val liquidGlassSheen: Boolean
    )

    fun resolveStyle(settings: AppSettings): ResolvedStyle {
        val preset = StylePreset.fromId(settings.aiSubtitlePreset)
        val colorOpt = textColorPalette.firstOrNull { it.id == settings.aiSubtitleTextColor }
        val primary = if (colorOpt != null && colorOpt.color != 0) colorOpt.color else preset.primaryColor
        val bgPct = settings.aiSubtitleBgOpacity.takeIf { it in 0..100 } ?: preset.bgOpacityPct
        val alpha = ((bgPct / 100f) * 255f).toInt().coerceIn(0, 255)
        val bgArgb = (alpha shl 24) or (preset.bgColorRgb and 0x00FFFFFF)
        val border = if (bgPct <= 4) Color.TRANSPARENT else preset.borderColor
        val fontSp = settings.aiSubtitleFontSizeSp.takeIf { it in 13..28 } ?: preset.fontSizeSp
        val outline = settings.aiSubtitleOutlineMode.takeIf { it in 0..2 } ?: preset.outlineMode
        return ResolvedStyle(
            preset = preset,
            primaryColor = primary,
            secondaryColor = preset.secondaryColor,
            bgColorWithAlpha = bgArgb,
            borderColor = border,
            outlineMode = outline,
            fontSizeSp = fontSp,
            bottomOffsetPct = settings.aiSubtitleBottomOffsetPct.coerceIn(3, 30),
            bilingualMode = settings.aiSubtitleDisplayMode.coerceIn(0, 3),
            cornerRadiusDp = preset.cornerRadiusDp,
            useSerifFont = preset.useSerifFont,
            showLangTags = preset.showLangTags,
            liquidGlassSheen = preset.liquidGlassSheen && bgPct >= 25
        )
    }

    fun sourceLangLabel(code: String): String = when (code) {
        SRC_ZH -> "中文"
        SRC_EN -> "英语"
        SRC_JA -> "日语"
        else -> "自动识别"
    }

    fun detectedLangShortName(code: String): String = when (OfflineNmtTranslator.normalizeLangCode(code)) {
        "zh" -> "中文"
        "en" -> "英语"
        "ja" -> "日语"
        "ko" -> "韩语"
        else -> code.uppercase().ifBlank { "未知" }
    }

    fun targetLangLabel(code: String): String = when (code) {
        TGT_ZH -> "简体中文"
        TGT_EN -> "English"
        TGT_JA -> "日本語"
        else -> "不翻译"
    }

    fun displayModeLabel(mode: Int): String = when (mode) {
        DISPLAY_BILINGUAL_TRANS_TOP -> "双语（译文在上）"
        DISPLAY_BILINGUAL_ORIG_TOP -> "双语（原文在上）"
        DISPLAY_TRANSLATION_ONLY -> "仅显示译文"
        DISPLAY_ORIGINAL_ONLY -> "仅显示原文"
        else -> "双语（译文在上）"
    }

    fun engineModeLabel(mode: Int): String = when (mode) {
        ENGINE_DEVICE_ONLY -> "手机纯离线"
        ENGINE_PC_PREFERRED -> "优先电脑 AI"
        else -> "智能混合"
    }
}

internal data class AiSubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val originalText: String,
    val translatedText: String = "",
    val detectedLang: String = "",
    val targetLang: String = ""
)
