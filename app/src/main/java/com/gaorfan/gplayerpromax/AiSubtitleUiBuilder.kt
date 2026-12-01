package com.gaorfan.gplayerpromax

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * V7.0 Bento Control Center & Live-Preview Style Customizer for AI Real-Time Subtitles.
 *
 * Shared cleanly between [PlayerActivity] (in-player real-time controls) and [MainActivity]
 * (global Settings default configuration).
 */
internal object AiSubtitleUiBuilder {

    internal data class Callbacks(
        val onToggleEnabled: () -> Unit,
        val onConfigMutated: (needsRecompute: Boolean) -> Unit,
        val onStyleMutated: () -> Unit,
        val onExportSrt: (() -> Unit)? = null,
        val onRetranscribe: (() -> Unit)? = null,
        val openPage: (PlaybackToolPage) -> Unit,
        val replacePage: (PlaybackToolPage) -> Unit,
        val statusProvider: () -> String
    )

    fun compactSummaryBadge(settings: AppSettings, enabled: Boolean): String {
        if (!enabled) return "未开启"
        val src = when (settings.aiSubtitleSourceLang) {
            AiSubtitleConfig.SRC_ZH -> "中"
            AiSubtitleConfig.SRC_EN -> "英"
            AiSubtitleConfig.SRC_JA -> "日"
            else -> "自动"
        }
        val tgt = when (settings.aiSubtitleTargetLang) {
            AiSubtitleConfig.TGT_ZH -> "中"
            AiSubtitleConfig.TGT_EN -> "EN"
            AiSubtitleConfig.TGT_JA -> "日"
            else -> "原声"
        }
        val presetShort = shortPresetLabel(AiSubtitleConfig.StylePreset.fromId(settings.aiSubtitlePreset))
        return "$presetShort · $src→$tgt"
    }

    fun buildControlCenterPage(
        settings: AppSettings,
        isEnabled: () -> Boolean,
        callbacks: Callbacks
    ): PlaybackToolPage {
        val enabled = isEnabled()
        val preset = AiSubtitleConfig.StylePreset.fromId(settings.aiSubtitlePreset)
        val tiles = buildList {
            add(
                PlaybackQuickTile(
                    label = if (enabled) "AI 字幕开" else "开启字幕",
                    icon = R.drawable.ic_v7_ai_subtitle,
                    tintColor = GlassBottomSheet.TINT_AMBER,
                    active = enabled,
                    keepOpen = true
                ) {
                    callbacks.onToggleEnabled()
                    callbacks.replacePage(buildControlCenterPage(settings, isEnabled, callbacks))
                }
            )
            add(
                PlaybackQuickTile(
                    label = "样式预设",
                    icon = R.drawable.ic_v5_filter,
                    tintColor = GlassBottomSheet.TINT_VIOLET,
                    keepOpen = true
                ) {
                    callbacks.openPage(buildStyleCustomizerPage(settings, callbacks))
                }
            )
            if (callbacks.onExportSrt != null) {
                add(
                    PlaybackQuickTile(
                        label = "导出 SRT",
                        icon = R.drawable.ic_native_bookmark,
                        tintColor = GlassBottomSheet.TINT_EMERALD,
                        keepOpen = false
                    ) {
                        callbacks.onExportSrt.invoke()
                    }
                )
            }
            if (callbacks.onRetranscribe != null) {
                add(
                    PlaybackQuickTile(
                        label = "重新识别",
                        icon = R.drawable.ic_native_refresh,
                        tintColor = GlassBottomSheet.TINT_CYAN,
                        keepOpen = true
                    ) {
                        callbacks.onRetranscribe.invoke()
                        callbacks.replacePage(buildControlCenterPage(settings, isEnabled, callbacks))
                    }
                )
            }
        }

        val groups = listOf(
            PlaybackToolGroup("中 / 英 / 日离线语音识别与翻译", listOf(
                PlaybackToolRow(
                    title = "原声语音语言",
                    detail = "SenseVoice 离线多语种自动侦测",
                    icon = R.drawable.ic_v7_ai_subtitle,
                    tintColor = GlassBottomSheet.TINT_INDIGO,
                    badge = AiSubtitleConfig.sourceLangLabel(settings.aiSubtitleSourceLang),
                    opensPage = true
                ) {
                    callbacks.openPage(buildSourceLangPage(settings, isEnabled, callbacks))
                },
                PlaybackToolRow(
                    title = "目标翻译语言",
                    detail = "内置离线神经网络翻译 · 无需联网",
                    icon = R.drawable.ic_v5_subtitle,
                    tintColor = GlassBottomSheet.TINT_AMBER,
                    badge = AiSubtitleConfig.targetLangLabel(settings.aiSubtitleTargetLang),
                    opensPage = true
                ) {
                    callbacks.openPage(buildTargetLangPage(settings, isEnabled, callbacks))
                },
                PlaybackToolRow(
                    title = "双语排版方式",
                    detail = "控制译文与原文的上下堆叠或单语显示",
                    icon = R.drawable.ic_settings_display,
                    tintColor = GlassBottomSheet.TINT_CYAN,
                    badge = AiSubtitleConfig.displayModeLabel(settings.aiSubtitleDisplayMode),
                    opensPage = true
                ) {
                    callbacks.openPage(buildDisplayModePage(settings, isEnabled, callbacks))
                }
            )),
            PlaybackToolGroup("外观风格与混合算力", listOf(
                PlaybackToolRow(
                    title = "字幕样式预设与自由定制",
                    detail = "8 款主流电影与流媒体预设 · 柔光光学阴影零锯齿",
                    icon = R.drawable.ic_v5_filter,
                    tintColor = GlassBottomSheet.TINT_VIOLET,
                    badge = preset.title,
                    opensPage = true
                ) {
                    callbacks.openPage(buildStyleCustomizerPage(settings, callbacks))
                },
                PlaybackToolRow(
                    title = "推理算力引擎（方案 C）",
                    detail = "本地与电脑视频均可使用，优先低延迟超前缓冲",
                    icon = R.drawable.ic_native_computer,
                    tintColor = GlassBottomSheet.TINT_EMERALD,
                    badge = AiSubtitleConfig.engineModeLabel(settings.aiSubtitleEngineMode),
                    opensPage = true
                ) {
                    callbacks.openPage(buildEngineModePage(settings, isEnabled, callbacks))
                }
            ))
        )

        return PlaybackToolPage(
            title = "AI 实时字幕",
            subtitle = callbacks.statusProvider(),
            quickTiles = tiles,
            tileColumns = tiles.size.coerceIn(2, 4),
            groups = groups,
            customHeaderBuilder = { ctx ->
                buildLivePreviewStage(ctx, settings, "实时效果预览 · ${preset.title}")
            }
        )
    }

    fun buildStyleCustomizerPage(
        settings: AppSettings,
        callbacks: Callbacks
    ): PlaybackToolPage {
        val resolved = AiSubtitleConfig.resolveStyle(settings)
        val presetIcons = intArrayOf(
            R.drawable.ic_v5_ambient,
            R.drawable.ic_v7_ai_subtitle,
            R.drawable.ic_v5_filter,
            R.drawable.ic_v6_storyboard,
            R.drawable.ic_native_bookmark,
            R.drawable.ic_v5_subtitle,
            R.drawable.ic_settings_display,
            R.drawable.ic_v5_screenshot
        )
        val presetTints = intArrayOf(
            GlassBottomSheet.TINT_CYAN,
            GlassBottomSheet.TINT_ROSE,
            GlassBottomSheet.TINT_INDIGO,
            GlassBottomSheet.TINT_AMBER,
            GlassBottomSheet.TINT_CORAL,
            GlassBottomSheet.TINT_EMERALD,
            GlassBottomSheet.TINT_SLATE,
            GlassBottomSheet.TINT_VIOLET
        )

        val presetTiles = AiSubtitleConfig.StylePreset.entries.mapIndexed { idx, preset ->
            PlaybackQuickTile(
                label = preset.shortTitle,
                icon = presetIcons[idx % presetIcons.size],
                tintColor = presetTints[idx % presetTints.size],
                active = resolved.preset == preset,
                keepOpen = true
            ) {
                settings.applyAiSubtitlePreset(preset)
                callbacks.onStyleMutated()
                callbacks.replacePage(buildStyleCustomizerPage(settings, callbacks))
            }
        }

        val fontSizes = listOf(15, 17, 19, 21, 24, 26)
        val fontChips = fontSizes.map { sp ->
            PlaybackSpeedChip(
                label = "${sp}sp",
                selected = resolved.fontSizeSp == sp,
                keepOpen = true
            ) {
                settings.aiSubtitleFontSizeSp = sp
                callbacks.onStyleMutated()
                callbacks.replacePage(buildStyleCustomizerPage(settings, callbacks))
            }
        }

        val curOpacity = settings.aiSubtitleBgOpacity.takeIf { it in 0..100 } ?: resolved.preset.bgOpacityPct
        val curOutlineLabel = when (resolved.outlineMode) {
            AiSubtitleConfig.OUTLINE_STRONG -> "精雕圆角描边"
            AiSubtitleConfig.OUTLINE_SHADOW -> "影院柔光暗晕"
            else -> "纯净无描边"
        }
        val curColorLabel = AiSubtitleConfig.textColorPalette
            .firstOrNull { it.id == settings.aiSubtitleTextColor }?.label ?: "跟随预设"

        val groups = listOf(
            PlaybackToolGroup("格式自由微调", listOf(
                PlaybackToolRow(
                    title = "底框背景透明度",
                    detail = "0% 透明无框 · 36% 轻纱 · 74% 液态磨砂 · 90% 深邃影院",
                    icon = R.drawable.ic_settings_display,
                    tintColor = GlassBottomSheet.TINT_CYAN,
                    badge = "${curOpacity}%",
                    opensPage = true
                ) {
                    callbacks.openPage(buildOpacityPage(settings, callbacks))
                },
                PlaybackToolRow(
                    title = "字幕垂直高度位置",
                    detail = "自由调节字幕距离画面底部的安全高度",
                    icon = R.drawable.ic_v6_storyboard,
                    tintColor = GlassBottomSheet.TINT_AMBER,
                    badge = bottomOffsetLabel(resolved.bottomOffsetPct),
                    opensPage = true
                ) {
                    callbacks.openPage(buildBottomOffsetPage(settings, callbacks))
                },
                PlaybackToolRow(
                    title = "文字描边与阴影",
                    detail = "控制明暗复杂背景下的文字轮廓清晰度",
                    icon = R.drawable.ic_v5_filter,
                    tintColor = GlassBottomSheet.TINT_INDIGO,
                    badge = curOutlineLabel,
                    opensPage = true
                ) {
                    callbacks.openPage(buildOutlinePage(settings, callbacks))
                },
                PlaybackToolRow(
                    title = "主字幕字体配色",
                    detail = "可沿用预设专属色调，或自定义高亮色彩",
                    icon = R.drawable.ic_v5_ambient,
                    tintColor = GlassBottomSheet.TINT_ROSE,
                    badge = curColorLabel,
                    opensPage = true
                ) {
                    callbacks.openPage(buildTextColorPage(settings, callbacks))
                },
                PlaybackToolRow(
                    title = "双语排版方式",
                    icon = R.drawable.ic_v5_subtitle,
                    tintColor = GlassBottomSheet.TINT_EMERALD,
                    badge = AiSubtitleConfig.displayModeLabel(settings.aiSubtitleDisplayMode),
                    opensPage = true
                ) {
                    callbacks.openPage(buildDisplayModePage(settings, { true }, callbacks, returnToStyle = true))
                },
                PlaybackToolRow(
                    title = "恢复「${resolved.preset.title}」默认参数",
                    detail = "清除字号、透明度、描边与字体颜色微调",
                    icon = R.drawable.ic_native_refresh,
                    tintColor = GlassBottomSheet.TINT_SLATE,
                    keepOpen = true
                ) {
                    settings.applyAiSubtitlePreset(resolved.preset)
                    settings.aiSubtitleBottomOffsetPct = 9
                    callbacks.onStyleMutated()
                    callbacks.replacePage(buildStyleCustomizerPage(settings, callbacks))
                }
            ))
        )

        return PlaybackToolPage(
            title = "字幕样式与预设",
            subtitle = "${resolved.preset.title} · ${resolved.preset.subtitle}",
            quickTiles = presetTiles,
            tileColumns = 4,
            speedChips = fontChips,
            speedBarTitle = "字幕字号大小",
            groups = groups,
            customHeaderBuilder = { ctx ->
                buildLivePreviewStage(ctx, settings, "${resolved.preset.title} · 实时效果预览")
            }
        )
    }

    /**
     * 1-Tap Quick Language Correction Sheet opened directly from the floating detected-language
     * pill above the live subtitle so users can instantly fix Japanese/English misdetection.
     */
    fun buildQuickLanguageCorrectionPage(
        settings: AppSettings,
        detectedLang: String,
        onSelectSourceLang: (String) -> Unit
    ): PlaybackToolPage {
        val detectedName = AiSubtitleConfig.detectedLangShortName(detectedLang)
        val curSrc = settings.aiSubtitleSourceLang
        val curTgtName = AiSubtitleConfig.targetLangLabel(settings.aiSubtitleTargetLang)
        val subtitle = if (curSrc == AiSubtitleConfig.SRC_AUTO) {
            "当前自动识别为【$detectedName】→ $curTgtName；若原声识别有误，点选下方语种立即重译"
        } else {
            "当前已手动锁定【${AiSubtitleConfig.sourceLangLabel(curSrc)}】→ $curTgtName"
        }
        val rows = listOf(
            PlaybackToolRow(
                title = "锁定日语原声（日本語 → $curTgtName）",
                detail = "日剧 / 动漫 / 日语视频防误判为中文，立即按日语重译",
                icon = R.drawable.ic_v7_ai_subtitle,
                tintColor = GlassBottomSheet.TINT_AMBER,
                selected = curSrc == AiSubtitleConfig.SRC_JA
            ) { onSelectSourceLang(AiSubtitleConfig.SRC_JA) },
            PlaybackToolRow(
                title = "锁定英语原声（English → $curTgtName）",
                detail = "美剧 / 电影 / 英文解说锁定英语识别",
                icon = R.drawable.ic_v7_ai_subtitle,
                tintColor = GlassBottomSheet.TINT_CYAN,
                selected = curSrc == AiSubtitleConfig.SRC_EN
            ) { onSelectSourceLang(AiSubtitleConfig.SRC_EN) },
            PlaybackToolRow(
                title = "锁定中文原声（普通话 / 粤语）",
                detail = "国语电影 / Vlog 直接识别中文或译为英/日",
                icon = R.drawable.ic_v7_ai_subtitle,
                tintColor = GlassBottomSheet.TINT_EMERALD,
                selected = curSrc == AiSubtitleConfig.SRC_ZH
            ) { onSelectSourceLang(AiSubtitleConfig.SRC_ZH) },
            PlaybackToolRow(
                title = "恢复自动识别（中 / 英 / 日）",
                detail = "自动判断视频语音语种",
                icon = R.drawable.ic_native_refresh,
                tintColor = GlassBottomSheet.TINT_INDIGO,
                selected = curSrc == AiSubtitleConfig.SRC_AUTO
            ) { onSelectSourceLang(AiSubtitleConfig.SRC_AUTO) }
        )
        return PlaybackToolPage(
            title = "快速纠正原声语种",
            subtitle = subtitle,
            groups = listOf(PlaybackToolGroup("立即切换原声语言并重新识别", rows))
        )
    }

    private fun buildSourceLangPage(
        settings: AppSettings,
        isEnabled: () -> Boolean,
        callbacks: Callbacks
    ): PlaybackToolPage {
        val options = listOf(
            Triple(AiSubtitleConfig.SRC_AUTO, "自动识别（推荐）", "自动检测视频中的中 / 英 / 日语音并无缝切换"),
            Triple(AiSubtitleConfig.SRC_JA, "日语原声 (日本語)", "日剧、动漫、日文纪录片锁定日语识别更精准"),
            Triple(AiSubtitleConfig.SRC_EN, "英语原声 (English)", "美剧、电影、演讲、教程锁定英语识别"),
            Triple(AiSubtitleConfig.SRC_ZH, "中文原声 (普通话/粤语)", "国语电影、Vlog、播客实时生成字幕并可译为英/日")
        )
        return PlaybackToolPage(
            title = "原声语音语言",
            subtitle = "内置 SenseVoice 多语种离线引擎",
            groups = listOf(PlaybackToolGroup("", options.map { (code, title, desc) ->
                PlaybackToolRow(
                    title = title,
                    detail = desc,
                    selected = settings.aiSubtitleSourceLang == code,
                    keepOpen = true
                ) {
                    settings.aiSubtitleSourceLang = code
                    callbacks.onConfigMutated(true)
                    callbacks.replacePage(buildSourceLangPage(settings, isEnabled, callbacks))
                }
            }))
        )
    }

    private fun buildTargetLangPage(
        settings: AppSettings,
        isEnabled: () -> Boolean,
        callbacks: Callbacks
    ): PlaybackToolPage {
        val options = listOf(
            Triple(AiSubtitleConfig.TGT_ZH, "翻译为简体中文（推荐）", "英→中 / 日→中 100% 本地离线实时双语"),
            Triple(AiSubtitleConfig.TGT_EN, "翻译为 English", "中→英 / 日→英 实时双语字幕"),
            Triple(AiSubtitleConfig.TGT_JA, "翻译为日本語", "中→日 / 英→日 现代口语 FuguMT 离线翻译"),
            Triple(AiSubtitleConfig.TGT_NONE, "不翻译（仅显示原声识别）", "零翻译耗时，最快速输出原语字幕")
        )
        return PlaybackToolPage(
            title = "目标翻译语言",
            subtitle = "全 6 组中/英/日互译模型已内置在安装包内",
            groups = listOf(PlaybackToolGroup("", options.map { (code, title, desc) ->
                PlaybackToolRow(
                    title = title,
                    detail = desc,
                    selected = settings.aiSubtitleTargetLang == code,
                    keepOpen = true
                ) {
                    settings.aiSubtitleTargetLang = code
                    callbacks.onConfigMutated(true)
                    callbacks.replacePage(buildTargetLangPage(settings, isEnabled, callbacks))
                }
            }))
        )
    }

    private fun buildDisplayModePage(
        settings: AppSettings,
        isEnabled: () -> Boolean,
        callbacks: Callbacks,
        returnToStyle: Boolean = false
    ): PlaybackToolPage {
        val options = listOf(
            Triple(AiSubtitleConfig.DISPLAY_BILINGUAL_TRANS_TOP, "双语 · 译文在上（推荐）", "上方高亮显示译文，下方辅助显示原声外语"),
            Triple(AiSubtitleConfig.DISPLAY_BILINGUAL_ORIG_TOP, "双语 · 原文在上", "上方突出外语原声，下方配以译文参考"),
            Triple(AiSubtitleConfig.DISPLAY_TRANSLATION_ONLY, "仅显示译文", "极简单行沉浸观影，不占画面空间"),
            Triple(AiSubtitleConfig.DISPLAY_ORIGINAL_ONLY, "仅显示原文", "原声听写与盲听精学模式")
        )
        return PlaybackToolPage(
            title = "双语排版方式",
            groups = listOf(PlaybackToolGroup("", options.map { (mode, title, desc) ->
                PlaybackToolRow(
                    title = title,
                    detail = desc,
                    selected = settings.aiSubtitleDisplayMode == mode,
                    keepOpen = true
                ) {
                    settings.aiSubtitleDisplayMode = mode
                    callbacks.onStyleMutated()
                    callbacks.replacePage(buildDisplayModePage(settings, isEnabled, callbacks, returnToStyle))
                }
            }))
        )
    }

    private fun buildEngineModePage(
        settings: AppSettings,
        isEnabled: () -> Boolean,
        callbacks: Callbacks
    ): PlaybackToolPage {
        val options = listOf(
            Triple(AiSubtitleConfig.ENGINE_HYBRID_AUTO, "智能混合引擎（推荐）", "电脑视频自动由电脑极速抽音/加速；断网或本地视频自动用手机纯离线推理"),
            Triple(AiSubtitleConfig.ENGINE_DEVICE_ONLY, "仅手机纯离线引擎", "全程使用手机内置 SenseVoice + OPUS/FuguMT 模型，飞行模式也可使用"),
            Triple(AiSubtitleConfig.ENGINE_PC_PREFERRED, "优先电脑 AI 服务器", "连接电脑并启用 Whisper 加速脚本时，将音频优先交由电脑端处理")
        )
        return PlaybackToolPage(
            title = "推理算力引擎",
            subtitle = "方案 C · 电脑与手机双引擎自动无缝切换",
            groups = listOf(PlaybackToolGroup("", options.map { (mode, title, desc) ->
                PlaybackToolRow(
                    title = title,
                    detail = desc,
                    selected = settings.aiSubtitleEngineMode == mode,
                    keepOpen = true
                ) {
                    settings.aiSubtitleEngineMode = mode
                    callbacks.onConfigMutated(false)
                    callbacks.replacePage(buildEngineModePage(settings, isEnabled, callbacks))
                }
            }))
        )
    }

    private fun buildOpacityPage(settings: AppSettings, callbacks: Callbacks): PlaybackToolPage {
        val resolved = AiSubtitleConfig.resolveStyle(settings)
        val cur = settings.aiSubtitleBgOpacity.takeIf { it in 0..100 } ?: resolved.preset.bgOpacityPct
        val options = listOf(
            0 to "0% · 完全透明（无底框）",
            28 to "28% · 轻盈半透薄纱",
            52 to "52% · 柔暗观影底框",
            74 to "74% · 液态玻璃磨砂（推荐）",
            90 to "90% · 高遮罩深影底框"
        )
        return PlaybackToolPage(
            title = "底框背景透明度",
            customHeaderBuilder = { ctx -> buildLivePreviewStage(ctx, settings, "背景透明度 ${cur}%") },
            groups = listOf(PlaybackToolGroup("", options.map { (pct, label) ->
                PlaybackToolRow(
                    title = label,
                    selected = cur == pct,
                    keepOpen = true
                ) {
                    settings.aiSubtitleBgOpacity = pct
                    callbacks.onStyleMutated()
                    callbacks.replacePage(buildOpacityPage(settings, callbacks))
                }
            }))
        )
    }

    private fun buildBottomOffsetPage(settings: AppSettings, callbacks: Callbacks): PlaybackToolPage {
        val cur = settings.aiSubtitleBottomOffsetPct
        val options = listOf(
            5 to "贴底 5%（电影宽银幕黑边区）",
            9 to "标准 9%（推荐黄金观影视线）",
            15 to "偏高 15%（避开画面底部硬字幕）",
            22 to "高位 22%（双硬字幕防遮挡模式）"
        )
        return PlaybackToolPage(
            title = "字幕垂直高度位置",
            customHeaderBuilder = { ctx -> buildLivePreviewStage(ctx, settings, bottomOffsetLabel(cur)) },
            groups = listOf(PlaybackToolGroup("", options.map { (pct, label) ->
                PlaybackToolRow(
                    title = label,
                    selected = cur == pct,
                    keepOpen = true
                ) {
                    settings.aiSubtitleBottomOffsetPct = pct
                    callbacks.onStyleMutated()
                    callbacks.replacePage(buildBottomOffsetPage(settings, callbacks))
                }
            }))
        )
    }

    private fun buildOutlinePage(settings: AppSettings, callbacks: Callbacks): PlaybackToolPage {
        val cur = AiSubtitleConfig.resolveStyle(settings).outlineMode
        val options = listOf(
            Triple(AiSubtitleConfig.OUTLINE_SHADOW, "影院柔光光学暗晕（推荐）", "Apple TV+ / Netflix 风格柔滑羽化暗晕，与 4K 画面自然融合零锯齿"),
            Triple(AiSubtitleConfig.OUTLINE_STRONG, "精雕圆角描边 + 柔晕", "极细抗锯齿圆角轮廓配柔和外晕，明暗复杂背景依然清晰"),
            Triple(AiSubtitleConfig.OUTLINE_NONE, "纯净无描边", "搭配流媒体黑带或极昼雾白底框最通透干净")
        )
        return PlaybackToolPage(
            title = "文字描边与阴影",
            customHeaderBuilder = { ctx -> buildLivePreviewStage(ctx, settings, "文字描边预览") },
            groups = listOf(PlaybackToolGroup("", options.map { (mode, label, desc) ->
                PlaybackToolRow(
                    title = label,
                    detail = desc,
                    selected = cur == mode,
                    keepOpen = true
                ) {
                    settings.aiSubtitleOutlineMode = mode
                    callbacks.onStyleMutated()
                    callbacks.replacePage(buildOutlinePage(settings, callbacks))
                }
            }))
        )
    }

    private fun buildTextColorPage(settings: AppSettings, callbacks: Callbacks): PlaybackToolPage {
        val cur = settings.aiSubtitleTextColor
        return PlaybackToolPage(
            title = "主字幕字体配色",
            customHeaderBuilder = { ctx -> buildLivePreviewStage(ctx, settings, "主字幕配色预览") },
            groups = listOf(PlaybackToolGroup("", AiSubtitleConfig.textColorPalette.map { opt ->
                PlaybackToolRow(
                    title = opt.label,
                    selected = cur == opt.id,
                    keepOpen = true
                ) {
                    settings.aiSubtitleTextColor = opt.id
                    callbacks.onStyleMutated()
                    callbacks.replacePage(buildTextColorPage(settings, callbacks))
                }
            }))
        )
    }

    /**
     * Miniature Cinema Stage preview rendered at the top of the Bento sheet so users see
     * every preset & formatting tweak instantaneously!
     */
    internal fun buildLivePreviewStage(
        context: Context,
        settings: AppSettings,
        badgeLabel: String
    ): View {
        val d = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).roundToInt()

        val card = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF1A253A.toInt(), 0xFF0E1422.toInt(), 0xFF231C2E.toInt())
            ).apply {
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), 0x38FFFFFF)
            }
            setPadding(dp(10), dp(8), dp(10), dp(8))
            clipChildren = true
            clipToPadding = true
        }

        // Dedicated non-overlapping top header bar inside the preview card
        val tag = TextView(context).apply {
            text = badgeLabel
            textSize = 10.5f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(0xFFF5C96B.toInt())
            setPadding(dp(9), dp(3), dp(9), dp(3))
            background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(0x900A0E17.toInt())
                setStroke(dp(1), 0x3CF3B954)
            }
        }
        card.addView(tag, android.widget.LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = dp(6)
        })

        // Dedicated lower cinema frame holding the live subtitle preview (zero collision!)
        val stageFrame = FrameLayout(context).apply {
            clipChildren = true
            clipToPadding = true
        }
        val sampleCue = buildSampleCueFor(settings)
        val previewOverlay = AiSubtitleOverlayView(context).apply {
            previewCompactMode = true
            applyStyle(AiSubtitleConfig.resolveStyle(settings))
            setCue(sampleCue)
        }
        stageFrame.addView(previewOverlay, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))
        card.addView(stageFrame, android.widget.LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(96)
        ))
        return card
    }

    private fun buildSampleCueFor(settings: AppSettings): AiSubtitleCue {
        val src = settings.aiSubtitleSourceLang
        val tgt = settings.aiSubtitleTargetLang
        return when {
            tgt == AiSubtitleConfig.TGT_EN && src == AiSubtitleConfig.SRC_JA -> AiSubtitleCue(
                0, 3000, "今夜の月がとても綺麗ですね。", "The moon is truly beautiful tonight.", "ja", "en"
            )
            tgt == AiSubtitleConfig.TGT_EN -> AiSubtitleCue(
                0, 3000, "今晚的月色真美，一起去看海吧。", "The moonlight is lovely tonight, let's see the ocean.", "zh", "en"
            )
            tgt == AiSubtitleConfig.TGT_JA && src == AiSubtitleConfig.SRC_EN -> AiSubtitleCue(
                0, 3000, "The moonlight looks amazing tonight.", "今夜の月明かりは本当に素敵ですね。", "en", "ja"
            )
            tgt == AiSubtitleConfig.TGT_JA -> AiSubtitleCue(
                0, 3000, "今晚的月色真美啊。", "今夜の月がとても綺麗ですね。", "zh", "ja"
            )
            tgt == AiSubtitleConfig.TGT_NONE && src == AiSubtitleConfig.SRC_EN -> AiSubtitleCue(
                0, 3000, "The moonlight looks truly amazing tonight.", "", "en", "none"
            )
            src == AiSubtitleConfig.SRC_EN -> AiSubtitleCue(
                0, 3000, "The moonlight looks truly amazing tonight.", "今晚的月色真的太迷人了。", "en", "zh"
            )
            else -> AiSubtitleCue(
                0, 3000, "今夜の月がとても綺麗ですね。", "今晚的月色真是太美了。", "ja", "zh"
            )
        }
    }

    private fun shortPresetLabel(preset: AiSubtitleConfig.StylePreset): String = preset.shortTitle

    private fun bottomOffsetLabel(pct: Int): String = when {
        pct <= 6 -> "贴底 ${pct}%"
        pct <= 11 -> "标准 ${pct}%"
        pct <= 18 -> "偏高 ${pct}%"
        else -> "高位 ${pct}%"
    }
}
