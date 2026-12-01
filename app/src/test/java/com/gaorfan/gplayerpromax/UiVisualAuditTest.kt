package com.gaorfan.gplayerpromax

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.io.FileOutputStream
import java.time.Duration

/**
 * Real Android Skia/Canvas visual UI audit rendered at Xiaomi 17 Pro Max logical resolution
 * (400dp x 869dp @ 480dpi / xxhdpi = 1200 x 2608 px).
 *
 * Verifies programmatically AND renders real PNG screenshots for human/visual inspection:
 * 1. Zero homepage shuffle orb anywhere in MainActivity
 * 2. Continue-watching card is GONE by default, and appears cleanly when toggled ON in Settings
 * 3. Top chrome scrolls smoothly up off-screen on scroll-down, reveals with clean backdrop on scroll-up
 * 4. RecyclerView has strict clipChildren=true (zero top-item bleed / flicker)
 * 5. Album expansion mid-frame preserves aspect ratio with zero stretching
 * 6. Player Cinema mode portrait + landscape + compact Play/Pause pill HUD layout checks
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h869dp-xxhdpi")
class UiVisualAuditTest {

    private val outDir = File(System.getProperty("java.io.tmpdir"), "gplayer_ui_audit")

    @Test
    fun auditXiaomi17ProMaxHomeScrollAlbumsSettingsAndContinueToggle() {
        outDir.mkdirs()
        val mockVideos = buildRichMockLibrary()

        // Default dark theme (Obsidian Cinema)
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        activity.bindLibraryForUiAudit(mockVideos, showAlbumsPage = true)
        layoutRoot(activity, 1200, 2608)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        layoutRoot(activity, 1200, 2608)

        val root = activity.findViewById<View>(R.id.mainRoot)
        val recycler = activity.findViewById<RecyclerView>(R.id.videoRecycler)
        val headerView = activity.findViewById<View>(R.id.homeTopChrome)
        val statusBarScrim = activity.findViewById<View>(R.id.statusBarScrim)
        val continueCard = activity.findViewById<View>(R.id.continueWatchingCard)
        val bottomNav = activity.findViewById<View>(R.id.nativeBottomNavigation)

        // 1. Assert NO shuffle orb exists anywhere in the view hierarchy
        val shuffleId = activity.resources.getIdentifier("floatingShuffleOrb", "id", activity.packageName)
        if (shuffleId != 0) {
            assertNull("floatingShuffleOrb must not exist", root.findViewById<View>(shuffleId))
        }

        // 2. Assert Continue Watching card is OFF by default even if playback history exists
        val journal = PlaybackJournal(activity)
        journal.checkpoint(
            media = JournalMedia(mockVideos.first().uri.toString()),
            title = "航拍川西雪山 4K HDR 完整版",
            collection = "旅行风光",
            progress = journalProgress(142_000L, 420_000L, false)!!
        )
        activity.reloadContinueForUiAudit()
        layoutRoot(activity, 1200, 2608)
        assertEquals("Continue watching card must be GONE by default", View.GONE, continueCard.visibility)

        // 3. Assert strict clipping on RecyclerView & natural compact header height (NOT full-screen!)
        assertTrue("RecyclerView must clipChildren=true", recycler.clipChildren)
        assertTrue("Header height must be compact (< 700px), got ${headerView.height}", headerView.height in 250..700)
        assertTrue("RecyclerView paddingTop must match header height", recycler.paddingTop >= headerView.height)
        assertTrue("RecyclerView must actually lay out visible album cards", recycler.childCount >= 4)
        assertEquals("Header starts at translationY=0", 0f, headerView.translationY, 1f)
        assertEquals("Backdrop alpha starts at 0", 0, headerView.background?.alpha ?: 0)
        // Assert symmetrically centered bottom navigation dock on 1200px screen
        val dockCenter = bottomNav.left + bottomNav.width / 2
        assertTrue("Bottom dock must be horizontally centered", kotlin.math.abs(dockCenter - 600) <= 6)

        // Capture Screenshot 1: Dark Home Albums (top)
        saveViewPng(root, "01_home_albums_dark_top.png")

        // 4. Simulate smooth scroll down 700px -> header MUST glide off-screen cleanly!
        recycler.scrollBy(0, 700)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        layoutRoot(activity, 1200, 2608)
        assertTrue(
            "Top chrome must collapse up off-screen when scrolling down (got translationY=${headerView.translationY}, h=${headerView.height})",
            headerView.translationY <= -headerView.height + 2f
        )
        assertTrue("Status bar scrim should become visible when header is tucked", statusBarScrim.alpha > 0.85f)
        saveViewPng(root, "02_home_albums_dark_scrolled.png")

        // 5. Simulate scroll UP 280px mid-list -> header glides back with opaque-tinted backdrop!
        recycler.scrollBy(0, -280)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        layoutRoot(activity, 1200, 2608)
        assertTrue("Header should glide back toward 0 on upward scroll", headerView.translationY > -headerView.height * 0.5f)
        assertTrue("Scrolled header backdrop should be opaque to prevent text clash", (headerView.background?.alpha ?: 0) >= 230)
        saveViewPng(root, "03_home_albums_dark_scroll_up.png")

        // Scroll back to top cleanly before testing album open
        recycler.scrollToPosition(0)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        layoutRoot(activity, 1200, 2608)

        // 6. Open first album -> 3-column video wall (verify long title + count "15" NEVER wraps!)
        activity.openFirstAlbumForUiAudit()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        layoutRoot(activity, 1200, 2608)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.backToAlbumsButton).visibility)
        val countTv = activity.findViewById<TextView>(R.id.sectionCountText)
        assertEquals("15", countTv.text.toString())
        assertEquals("Count badge must stay strictly single-line", 1, countTv.lineCount)
        saveViewPng(root, "04_album_videos_3col_dark.png")

        // 7. Open Settings -> verify screen layout & open 本机视频库 section to verify Continue switch is OFF
        activity.openSettingsForUiAudit()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        layoutRoot(activity, 1200, 2608)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.settingsPanel).visibility)
        saveViewPng(root, "05_settings_dark.png")

        // Tap "本机视频库" row in settings and scroll to bottom ("首页" group) to capture Continue switch
        val settingsContent = activity.findViewById<android.view.ViewGroup>(R.id.settingsContent)
        findViewWithText(settingsContent, "本机视频库")?.performClick()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        layoutRoot(activity, 1200, 2608)
        val settingsScroll = activity.findViewById<android.widget.ScrollView>(R.id.settingsScroll)
        settingsScroll.scrollTo(0, 1200)
        layoutRoot(activity, 1200, 2608)
        saveViewPng(root, "11_settings_home_continue_off.png")
        activity.onBackPressedDispatcher.onBackPressed() // back from 本机视频库 to settings root
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        // 8. Enable CONTINUE_CARD in Settings -> verify continue card appears cleanly on Albums page
        val settings = AppSettings(activity)
        settings.setOption(PlayerOption.CONTINUE_CARD, 1)
        activity.onBackPressedDispatcher.onBackPressed() // exit settings
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        activity.onBackPressedDispatcher.onBackPressed() // back from album to albums
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        activity.reloadContinueForUiAudit()
        layoutRoot(activity, 1200, 2608)
        assertEquals("Continue card must appear once user enables it in Settings", View.VISIBLE, continueCard.visibility)
        saveViewPng(root, "06_home_continue_enabled_dark.png")
    }

    @Test
    fun auditLightThemeAndPlayerCinemaPortraitAndLandscape() {
        outDir.mkdirs()
        val ctx = RuntimeEnvironment.getApplication()
        AppSettings(ctx).themeMode = AppThemeHelper.THEME_LIGHT
        AppSettings(ctx).setOption(PlayerOption.CONTINUE_CARD, 0)
        val mockVideos = buildRichMockLibrary()

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        activity.bindLibraryForUiAudit(mockVideos, showAlbumsPage = true)
        layoutRoot(activity, 1200, 2608)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        layoutRoot(activity, 1200, 2608)
        saveViewPng(activity.findViewById(R.id.mainRoot), "07_home_albums_light_top.png")

        // Render Player Cinema layout directly at Xiaomi 17 Pro Max Portrait (1200x2608)
        val cinemaPortrait = inflateCinemaPreview(activity, 1200, 2608, playingBurst = false)
        saveViewPng(cinemaPortrait, "08_player_cinema_portrait_paused_hud.png")

        // Render Player Cinema layout at Xiaomi 17 Pro Max Landscape (2608x1200)
        val cinemaLandscape = inflateCinemaPreview(activity, 2608, 1200, playingBurst = true)
        saveViewPng(cinemaLandscape, "09_player_cinema_landscape_playing_hud.png")

        // Render mid-animation frame (p = 0.35) of aspect-safe container expand morph
        val morphHost = FrameLayout(activity).apply { setBackgroundColor(Color.parseColor("#090B10")) }
        val coverBmp = makePosterBitmap(480, 320, 0xFF1D4E89.toInt(), 0xFFF3B954.toInt(), "川西雪山")
        val overlay = LibraryNavigationMotion.AspectSafeMorphOverlayView(activity, coverBmp, 3f)
        morphHost.addView(overlay, FrameLayout.LayoutParams(1200, 2608))
        val origin = RectF(14f, 520f, 594f, 940f)
        val full = RectF(0f, 0f, 1200f, 2608f)
        val mid = ContainerMorphGeometry.lerpRect(origin, full, 0.35f)
        overlay.updateFrame(mid, radius = 32f, contentAlpha = 0.92f, rimAlpha = 0.68f, sheenProgress = 0.42f)
        measureAndLayout(morphHost, 1200, 2608)
        saveViewPng(morphHost, "10_morph_mid_expand_aspect_safe.png")

        // Also capture Light-Theme redesigned Settings home to verify Warm Light contrast
        activity.openSettingsForUiAudit()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        layoutRoot(activity, 1200, 2608)
        saveViewPng(activity.findViewById(R.id.mainRoot), "14_v62_settings_home_light.png")
    }

    @Test
    fun auditV62AllSecondaryMenusAndSubpages() {
        outDir.mkdirs()
        val ctx = RuntimeEnvironment.getApplication()
        AppSettings(ctx).themeMode = AppThemeHelper.THEME_DARK
        val mockVideos = buildRichMockLibrary()

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        activity.bindLibraryForUiAudit(mockVideos, showAlbumsPage = true)

        // Seed 4 playback journal records for History Bento sheet
        val journal = PlaybackJournal(activity)
        mockVideos.take(4).forEachIndexed { i, v ->
            val finished = i == 3
            val pos = if (finished) v.durationMs else (v.durationMs * (0.25f + i * 0.22f)).toLong()
            journal.checkpoint(
                media = JournalMedia(v.uri.toString()),
                title = v.name,
                collection = v.bucketName,
                progress = journalProgress(pos, v.durationMs, finished)!!
            )
        }
        AppSettings(activity).addFavorite(mockVideos.first().uri.toString())

        // 1. Settings Home (Dark) + Settings Subpage ("本机视频库", index 3)
        activity.openSettingsForUiAudit()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        layoutRoot(activity, 1200, 2608)
        saveViewPng(activity.findViewById(R.id.mainRoot), "12_v62_settings_home_dark.png")

        activity.openSettingsSectionForUiAudit(3)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        layoutRoot(activity, 1200, 2608)
        saveViewPng(activity.findViewById(R.id.mainRoot), "13_v62_settings_library_dark.png")

        // 2. Video Long-Press Bento Menu (Real spec from MainActivity while inside an album)
        activity.openFirstAlbumForUiAudit()
        val videoSpec = activity.buildVideoActionSpec(mockVideos.first(), 0)
        assertNotNull("Video long-press spec must include MediaHeader", videoSpec.mediaHeader)
        assertEquals("Video long-press must have 4 quick tiles", 4, videoSpec.quickTiles.size)
        assertEquals("Video long-press must have 3 inline order pills", 3, videoSpec.inlinePills.size)
        assertNotNull("Video long-press must isolate danger delete action", videoSpec.dangerAction)
        val videoSheetHost = wrapSheetPreview(
            activity,
            GlassBottomSheet.buildPreviewBentoSheetView(activity, videoSpec),
            1200, 2608
        )
        saveViewPng(videoSheetHost, "15_v62_video_longpress_bento.png")

        // 3. Library More Bento Menu
        val libraryMenuHost = wrapSheetPreview(
            activity,
            GlassBottomSheet.buildPreviewBentoSheetView(activity, activity.buildLibraryMenuSpec()),
            1200, 2608
        )
        saveViewPng(libraryMenuHost, "16_v62_library_more_bento.png")

        // 4. Library Panoramic Stats Dashboard (2x2 KPI + Top 5 storage bars)
        val statsSpec = activity.buildLibraryStatsSpec()
        assertEquals("Stats dashboard must render 4 KPI stat tiles", 4, statsSpec.stats.size)
        val statsHost = wrapSheetPreview(
            activity,
            GlassBottomSheet.buildPreviewBentoSheetView(activity, statsSpec),
            1200, 2608
        )
        saveViewPng(statsHost, "17_v62_library_stats_bento.png")

        // 5. Playback History Bento Sheet (Segmented tabs + progress bars + danger card)
        val historySpec = activity.buildPlaybackHistorySpec(unfinishedOnly = false)
        assertNotNull("History sheet must include segmented filter tabs", historySpec.segments)
        val historyHost = wrapSheetPreview(
            activity,
            GlassBottomSheet.buildPreviewBentoSheetView(activity, historySpec),
            1200, 2608
        )
        saveViewPng(historyHost, "18_v62_playback_history_bento.png")

        // 6. Unified Choices Sheet (Theme picker)
        val choicesView = GlassBottomSheet.buildPreviewChoicesSheetView(
            activity,
            title = "界面主题风格",
            subtitle = "选择片库的氛围视觉风格（播放页始终为纯净影院黑）",
            options = listOf(
                GlassBottomSheet.Option("影院暗黑（默认）", "深邃曜石黑玻璃与熔金光晕，OLED 极致护眼"),
                GlassBottomSheet.Option("暖白玻璃", "柔和暖白画布与清透磨砂质感，明亮通透"),
                GlassBottomSheet.Option("跟随系统", "自动随手机系统的浅色 / 深色模式切换")
            ),
            selectedIndex = 0
        )
        saveViewPng(wrapSheetPreview(activity, choicesView, 1200, 2608), "19_v62_choices_sheet_bento.png")

        // 7. Player Control Center Bento Sheet (Portrait 1200x2608 + Landscape 2608x1200)
        val controlCenterPage = buildRealisticPlayerControlCenterPage()
        val toolSheetPortrait = PlaybackToolSheet(activity) {}
        val ccPortrait = toolSheetPortrait.buildPreviewView(controlCenterPage)
        saveViewPng(wrapPlayerSheetPreview(activity, ccPortrait, 1200, 2608, 1140), "20_v62_player_control_center_portrait.png")

        val ccLandscape = PlaybackToolSheet(activity) {}.buildPreviewView(controlCenterPage)
        saveViewPng(wrapPlayerSheetPreview(activity, ccLandscape, 2608, 1200, 1520), "21_v62_player_control_center_landscape.png")

        // 8. Player Media Info Telemetry Subpage (non-interactive key-value pills)
        val mediaInfoPage = PlaybackToolPage(
            title = "媒体详情与解码信息",
            subtitle = "川西雪山延时摄影 4K 60fps HDR.mp4",
            groups = listOf(
                PlaybackToolGroup("视频规格", listOf(
                    PlaybackToolRow("分辨率与画质", "3840 × 2160 · 4K UHD", interactive = false),
                    PlaybackToolRow("视频编码", "HEVC (H.265) 10-bit", interactive = false),
                    PlaybackToolRow("帧率与码率", "60.0 fps · 42.8 Mbps", interactive = false),
                    PlaybackToolRow("解码引擎", "Media3 硬件加速", interactive = false)
                )),
                PlaybackToolGroup("音频与文件", listOf(
                    PlaybackToolRow("音频规格", "AAC · 2ch · 48kHz", interactive = false),
                    PlaybackToolRow("文件大小", "1.42 GB", interactive = false)
                ))
            )
        )
        val mediaInfoView = PlaybackToolSheet(activity) {}.buildPreviewView(mediaInfoPage)
        saveViewPng(wrapPlayerSheetPreview(activity, mediaInfoView, 1200, 2608, 1140), "22_v62_player_mediainfo_subpage.png")

        // Verify virtualized large queue (>14 items) in PlaybackToolSheet lays out and scrolls to selected row
        val largeQueueRows = (1..36).map { idx ->
            PlaybackToolRow("$idx  剧集_$idx.mp4", selected = idx == 24) {}
        }
        val largeQueueView = PlaybackToolSheet(activity) {}.buildPreviewView(
            PlaybackToolPage("大型播放队列", groups = listOf(PlaybackToolGroup("", largeQueueRows)), scrollToSelected = true)
        )
        measureAndLayout(largeQueueView, 1140, 1400)
        val queueRecycler = largeQueueView.findViewById<PlaybackToolList>(R.id.playbackToolList)
        assertTrue("Large queue must use virtualized rows (>14 adapter items)", (queueRecycler.adapter?.itemCount ?: 0) >= 36)

        // 9. Storyboard 12-Frame Scene Wall with realistic frame thumbnails
        val storyThumbs = (0 until 12).map { idx ->
            val palettes = listOf(
                0xFF1A4B7C.toInt() to 0xFFE5A443.toInt(),
                0xFF3E1F47.toInt() to 0xFFD96B43.toInt(),
                0xFF134E4A.toInt() to 0xFF5EEAD4.toInt(),
                0xFF1E3A8A.toInt() to 0xFF93C5FD.toInt()
            )
            val pair = palettes[idx % palettes.size]
            makePosterBitmap(320, 180, pair.first, pair.second, "Scene ${idx + 1}")
        }
        val storySheet = StoryboardSheet(
            activity = activity,
            durationMs = 892_000L,
            currentPositionMs = 245_000L,
            frameLoader = { null },
            onJumpTo = {},
            onDismissed = {}
        )
        val storyHost = wrapSheetPreview(
            activity,
            storySheet.buildPreviewView(storyThumbs),
            1200, 2608
        )
        saveViewPng(storyHost, "23_v62_storyboard_wall.png")

        // 10. Floating Side Playlist Drawer (Landscape 2608x1200)
        val drawerHost = FrameLayout(activity).apply {
            setBackgroundColor(Color.parseColor("#0B1220"))
        }
        measureAndLayout(drawerHost, 2608, 1200)
        val drawer = PlaylistSideDrawer(activity, drawerHost, {}, {})
        val epTitles = (1..12).map { idx ->
            "第 ${idx.toString().padStart(2, '0')} 集 · 川西秘境航拍纪实 4K HDR.mp4"
        }
        drawer.openImmediateForAudit("旅行风光 · 4K HDR", epTitles, activeIndex = 2)
        measureAndLayout(drawerHost, 2608, 1200)
        saveViewPng(drawerHost, "24_v62_playlist_side_drawer.png")

        // 11. V6.3 Bidirectional Video Sort Bento Sheet & Album Sort Bento Sheet
        AppSettings(activity).videoSortMode = AppSettings.VIDEO_SORT_NAME
        val videoSortSpec = activity.buildVideoSortSpec()
        assertNotNull("Reversible video sort must expose Asc/Desc segmented tabs", videoSortSpec.segments)
        saveViewPng(
            wrapSheetPreview(activity, GlassBottomSheet.buildPreviewBentoSheetView(activity, videoSortSpec), 1200, 2608),
            "25_v63_video_sort_bento.png"
        )

        AppSettings(activity).albumSortMode = AppSettings.ALBUM_SORT_SIZE
        val albumSortSpec = activity.buildAlbumSortSpec()
        assertNotNull("Reversible album sort must expose Asc/Desc segmented tabs", albumSortSpec.segments)
        saveViewPng(
            wrapSheetPreview(activity, GlassBottomSheet.buildPreviewBentoSheetView(activity, albumSortSpec), 1200, 2608),
            "26_v63_album_sort_bento.png"
        )
    }

    @Test
    fun captureV70AiSubtitleUiSurfaces() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).create().start().resume()
        val activity = controller.get()
        val settings = AppSettings(activity)
        val density = activity.resources.displayMetrics.density

        val sampleJaZh = AiSubtitleCue(
            startMs = 0L,
            endMs = 4000L,
            originalText = "今夜の月がとても綺麗ですね、一緒に海を見に行きましょう。",
            translatedText = "今晚的月色真是太美了，我们一起去看海吧。",
            detectedLang = "ja",
            targetLang = "zh"
        )
        val sampleEnZh = AiSubtitleCue(
            startMs = 0L,
            endMs = 4000L,
            originalText = "The stars look brighter from the top of this mountain.",
            translatedText = "从这座山顶望去，星空显得格外璀璨。",
            detectedLang = "en",
            targetLang = "zh"
        )

        // 27. Landscape Cinema + Apple TV+ Liquid Glass + Live Detected-Language Quick-Correction Pill
        settings.applyAiSubtitlePreset(AiSubtitleConfig.StylePreset.APPLE_TV_GLASS)
        settings.aiSubtitleDisplayMode = AiSubtitleConfig.DISPLAY_BILINGUAL_TRANS_TOP
        val cinemaGlass = inflateCinemaAiSubtitlePreview(
            activity, 2608, 1200, sampleJaZh, showHud = false,
            status = "混合离线 AI · 超前 34s",
            langPill = "识别为：中文 · 点此切日语/英语 ▾"
        )
        saveViewPng(cinemaGlass, "27_v70_cinema_ai_sub_liquid_glass.png")

        // 28. Portrait Cinema + Netflix 4K Optical Halo (Zero-box, zero jagged stroke!) + Auto-Lift
        settings.applyAiSubtitlePreset(AiSubtitleConfig.StylePreset.NETFLIX_4K)
        settings.aiSubtitleDisplayMode = AiSubtitleConfig.DISPLAY_BILINGUAL_TRANS_TOP
        val cinemaNetflix = inflateCinemaAiSubtitlePreview(
            activity, 1200, 2608, sampleEnZh, showHud = true,
            status = null,
            langPill = "识别为：英语 → 简中 · 纠偏 ▾"
        )
        saveViewPng(cinemaNetflix, "28_v70_cinema_ai_sub_netflix_stroke.png")

        // 29. Landscape Cinema + Criterion Editorial Serif + Compact Fixed-Size 2.5x Hold Speed Pill
        settings.applyAiSubtitlePreset(AiSubtitleConfig.StylePreset.CRITERION_ART)
        val cinemaCriterion = inflateCinemaAiSubtitlePreview(
            activity, 2608, 1200, sampleJaZh, showHud = false, status = null, langPill = null
        ).also { v ->
            v.findViewById<PlayerGestureOverlay>(R.id.playerGestureOverlay).setHoldSpeed(true, "2.5× 倍速")
        }
        saveViewPng(cinemaCriterion, "29_v70_cinema_ai_sub_bilingual_studio.png")

        // 30. Landscape Cinema + Disney+ Bilingual Studio Card (with refined 译/原 micro-badges)
        settings.applyAiSubtitlePreset(AiSubtitleConfig.StylePreset.DISNEY_BILINGUAL)
        val cinemaDisney = inflateCinemaAiSubtitlePreview(
            activity, 2608, 1200, sampleEnZh, showHud = false, status = null, langPill = null
        )
        saveViewPng(cinemaDisney, "30_v70_cinema_ai_sub_pearl_frost.png")

        // 31. 1-Tap Quick Language Correction Sheet (opened when tapping detected-language pill)
        settings.aiSubtitleEnabled = true
        settings.applyAiSubtitlePreset(AiSubtitleConfig.StylePreset.APPLE_TV_GLASS)
        settings.aiSubtitleSourceLang = AiSubtitleConfig.SRC_AUTO
        settings.aiSubtitleTargetLang = AiSubtitleConfig.TGT_ZH
        val sheet = PlaybackToolSheet(activity) {}
        val dummyCallbacks = AiSubtitleUiBuilder.Callbacks(
            onToggleEnabled = {},
            onConfigMutated = {},
            onStyleMutated = {},
            onExportSrt = {},
            onRetranscribe = {},
            openPage = {},
            replacePage = {},
            statusProvider = { "电脑常驻 Whisper AI · 已超前 36s" }
        )
        val quickLangPage = AiSubtitleUiBuilder.buildQuickLanguageCorrectionPage(settings, "zh") {}
        val quickLangView = sheet.buildPreviewView(quickLangPage)
        saveViewPng(
            wrapPlayerSheetPreview(activity, quickLangView, 1200, 2608, (380 * density).toInt()),
            "31_v70_ai_subtitle_control_sheet.png"
        )

        // 32. 8-Preset Modern Cinema Style Customizer Sheet (4x2 Presets + Live Preview + Font Strip)
        settings.applyAiSubtitlePreset(AiSubtitleConfig.StylePreset.IMAX_LASER_GOLD)
        val stylePage = AiSubtitleUiBuilder.buildStyleCustomizerPage(settings, dummyCallbacks)
        val styleView = sheet.buildPreviewView(stylePage)
        saveViewPng(
            wrapPlayerSheetPreview(activity, styleView, 1200, 2608, (380 * density).toInt()),
            "32_v70_ai_subtitle_style_sheet.png"
        )
    }

    private fun inflateCinemaAiSubtitlePreview(
        activity: MainActivity,
        widthPx: Int,
        heightPx: Int,
        cue: AiSubtitleCue,
        showHud: Boolean,
        status: String?,
        langPill: String?
    ): View {
        val view = LayoutInflater.from(activity).inflate(R.layout.activity_player_cinema, null)
        view.background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF1F3858.toInt(), 0xFF132238.toInt(), 0xFF2B2038.toInt())
        )
        val vis = if (showHud) View.VISIBLE else View.GONE
        view.findViewById<View>(R.id.cinemaTopScrim).visibility = vis
        view.findViewById<View>(R.id.cinemaBottomScrim).visibility = vis
        view.findViewById<View>(R.id.topControls).visibility = vis
        view.findViewById<View>(R.id.topRightActions).visibility = vis
        view.findViewById<View>(R.id.lockButton).visibility = vis
        view.findViewById<View>(R.id.bottomControls).visibility = vis
        view.findViewById<TextView>(R.id.videoTitleText).text = "东京深夜食堂 · 第 04 集 4K HDR.mkv"
        view.findViewById<TextView>(R.id.cinemaMetaText).text = "4K · HEVC · AI 双语字幕 · 电脑直连"
        view.findViewById<TextView>(R.id.currentTimeText).text = "12:48"
        view.findViewById<TextView>(R.id.durationText).text = "46:15"
        val scrubber = view.findViewById<CinemaScrubberView>(R.id.cinemaScrubber)
        scrubber.progress = 280
        scrubber.bufferedProgress = 640

        val overlay = view.findViewById<AiSubtitleOverlayView>(R.id.aiSubtitleOverlay)
        overlay.applyStyle(AiSubtitleConfig.resolveStyle(AppSettings(activity)))
        overlay.setStatusBadge(status)
        overlay.setDetectedLanguagePill(langPill, emphasized = langPill?.contains("切日语") == true)
        overlay.setCue(cue)

        measureAndLayout(view, widthPx, heightPx)
        if (showHud) {
            val deckH = view.findViewById<View>(R.id.bottomControls).height
            val density = activity.resources.displayMetrics.density
            overlay.setControlsLiftPx(deckH + (12 * density).toInt(), animate = false)
            measureAndLayout(view, widthPx, heightPx)
        }
        return view
    }

    private fun wrapSheetPreview(activity: MainActivity, sheetView: View, wPx: Int, hPx: Int): View {
        val density = activity.resources.displayMetrics.density
        val marginPx = (10 * density).toInt()
        val host = FrameLayout(activity).apply {
            setBackgroundColor(Color.parseColor("#0A0D14"))
        }
        val sheetW = minOf(wPx - marginPx * 2, (600 * density).toInt())
        val lp = FrameLayout.LayoutParams(sheetW, FrameLayout.LayoutParams.WRAP_CONTENT, android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = marginPx
        }
        host.addView(sheetView, lp)
        measureAndLayout(host, wPx, hPx)
        return host
    }

    private fun wrapPlayerSheetPreview(activity: MainActivity, sheetView: View, wPx: Int, hPx: Int, sheetWPx: Int): View {
        val density = activity.resources.displayMetrics.density
        val host = FrameLayout(activity).apply {
            setBackgroundColor(Color.parseColor("#0D1524"))
        }
        val lp = FrameLayout.LayoutParams(sheetWPx, FrameLayout.LayoutParams.WRAP_CONTENT, android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = (10 * density).toInt()
        }
        host.addView(sheetView, lp)
        measureAndLayout(host, wPx, hPx)
        return host
    }

    private fun buildRealisticPlayerControlCenterPage(): PlaybackToolPage {
        val quickTiles = listOf(
            PlaybackQuickTile("场景墙", R.drawable.ic_v6_storyboard, GlassBottomSheet.TINT_AMBER) {},
            PlaybackQuickTile("选集", R.drawable.ic_v6_queue_drawer, GlassBottomSheet.TINT_INDIGO) {},
            PlaybackQuickTile("画中画", R.drawable.ic_v5_pip, GlassBottomSheet.TINT_CYAN) {},
            PlaybackQuickTile("高清截帧", R.drawable.ic_v5_screenshot, GlassBottomSheet.TINT_EMERALD) {},
            PlaybackQuickTile("镜像", R.drawable.ic_v5_mirror, GlassBottomSheet.TINT_VIOLET, active = false) {},
            PlaybackQuickTile("流光", R.drawable.ic_v5_ambient, GlassBottomSheet.TINT_AMBER, active = true) {},
            PlaybackQuickTile("听视频", R.drawable.ic_v5_background_audio, GlassBottomSheet.TINT_ROSE, active = false) {},
            PlaybackQuickTile("切横屏", R.drawable.ic_native_computer, GlassBottomSheet.TINT_CORAL) {}
        )
        val speedChips = listOf("0.75×", "1.0×", "1.25×", "1.5×", "2.0×", "更多").map { lbl ->
            PlaybackSpeedChip(lbl, selected = lbl == "1.25×", opensSubpage = lbl == "更多") {}
        }
        val groups = listOf(
            PlaybackToolGroup("视听增强", listOf(
                PlaybackToolRow("音轨与字幕", "切换音轨或导入外挂字幕", R.drawable.ic_v5_subtitle, tintColor = GlassBottomSheet.TINT_INDIGO, opensPage = true) {},
                PlaybackToolRow("音效与音量放大", icon = R.drawable.ic_v5_equalizer, tintColor = GlassBottomSheet.TINT_ROSE, badge = "影院环绕 · 125%", opensPage = true) {},
                PlaybackToolRow("GPU 影院画质滤镜", icon = R.drawable.ic_v5_filter, tintColor = GlassBottomSheet.TINT_VIOLET, badge = "原画直出", opensPage = true) {},
                PlaybackToolRow("智能跳过片头片尾", icon = R.drawable.ic_v6_skip_intro, tintColor = GlassBottomSheet.TINT_EMERALD, badge = "片头 90s", opensPage = true) {}
            )),
            PlaybackToolGroup("播放与定位", listOf(
                PlaybackToolRow("画面比例", icon = R.drawable.ic_settings_display, tintColor = GlassBottomSheet.TINT_CYAN, badge = "适应屏幕", opensPage = true) {},
                PlaybackToolRow("解码方式", icon = R.drawable.ic_native_settings, tintColor = GlassBottomSheet.TINT_AMBER, badge = "硬件优先", opensPage = true) {},
                PlaybackToolRow("播放顺序", icon = R.drawable.ic_settings_collection, tintColor = GlassBottomSheet.TINT_CORAL, badge = "顺序播放", opensPage = true) {},
                PlaybackToolRow("片段书签", icon = R.drawable.ic_native_bookmark, tintColor = GlassBottomSheet.TINT_AMBER, badge = "2 个", opensPage = true) {}
            )),
            PlaybackToolGroup("信息与管理", listOf(
                PlaybackToolRow("媒体详情", "4K · HEVC · 60fps · 1.42 GB", R.drawable.ic_v5_info, tintColor = GlassBottomSheet.TINT_SLATE, opensPage = true) {}
            ))
        )
        return PlaybackToolPage(
            title = "播放控制中心",
            subtitle = "川西雪山延时摄影 4K 60fps HDR.mp4",
            quickTiles = quickTiles,
            speedChips = speedChips,
            groups = groups
        )
    }

    private fun inflateCinemaPreview(
        activity: MainActivity,
        widthPx: Int,
        heightPx: Int,
        playingBurst: Boolean
    ): View {
        val view = LayoutInflater.from(activity).inflate(R.layout.activity_player_cinema, null)
        // Put a simulated dark-blue cinematic frame behind controls
        view.setBackgroundColor(Color.parseColor("#0D1524"))
        view.findViewById<View>(R.id.cinemaTopScrim).visibility = View.VISIBLE
        view.findViewById<View>(R.id.cinemaBottomScrim).visibility = View.VISIBLE
        view.findViewById<View>(R.id.topControls).visibility = View.VISIBLE
        view.findViewById<View>(R.id.topRightActions).visibility = View.VISIBLE
        view.findViewById<View>(R.id.lockButton).visibility = View.VISIBLE
        view.findViewById<View>(R.id.bottomControls).visibility = View.VISIBLE
        view.findViewById<TextView>(R.id.videoTitleText).text = "川西雪山延时摄影 4K 60fps HDR.mp4"
        view.findViewById<TextView>(R.id.cinemaMetaText).text = "4K · HEVC · 60fps · 1/12 · 硬解"
        view.findViewById<TextView>(R.id.currentTimeText).text = "02:18"
        view.findViewById<TextView>(R.id.durationText).text = "14:52"
        val scrubber = view.findViewById<CinemaScrubberView>(R.id.cinemaScrubber)
        scrubber.progress = 340
        scrubber.bufferedProgress = 680
        scrubber.setBookmarks(listOf(95_000L, 420_000L), 892_000L)
        val hud = view.findViewById<PlayerGestureOverlay>(R.id.playerGestureOverlay)
        hud.showPlayPauseBurst(nowPlaying = playingBurst)
        ShadowSystemClock.advanceBy(Duration.ofMillis(220))
        measureAndLayout(view, widthPx, heightPx)
        // Verify time readout is NOT squished and has full width
        val currentTime = view.findViewById<TextView>(R.id.currentTimeText)
        assertNotNull(currentTime)
        assertTrue("currentTimeText must be cleanly laid out", currentTime.width > 40)
        return view
    }

    private fun buildRichMockLibrary(): List<VideoItem> {
        val albumSpecs = listOf(
            Triple("album_travel", "旅行风光 · 4K HDR", 0xFF1A4B7C.toInt() to 0xFFE5A443.toInt()),
            Triple("album_cinema", "典藏电影库", 0xFF3E1F47.toInt() to 0xFFD96B43.toInt()),
            Triple("album_vlog", "小米 17 Pro Max 实拍", 0xFF134E4A.toInt() to 0xFF5EEAD4.toInt()),
            Triple("album_anime", "动画番剧收藏", 0xFF1E3A8A.toInt() to 0xFF93C5FD.toInt()),
            Triple("album_concert", "现场演唱会 60fps", 0xFF581C87.toInt() to 0xFFF472B6.toInt()),
            Triple("album_sports", "运动延时记录", 0xFF7C2D12.toInt() to 0xFFFBBF24.toInt()),
            Triple("album_family", "家庭生活影像", 0xFF14532D.toInt() to 0xFF86EFAC.toInt()),
            Triple("album_tech", "数码测评素材", 0xFF1E293B.toInt() to 0xFF38BDF8.toInt()),
            Triple("album_food", "深夜美食探店", 0xFF7F1D1D.toInt() to 0xFFFCA5A5.toInt()),
            Triple("album_aerial", "无人机航拍原片", 0xFF0C4A6E.toInt() to 0xFF7DD3FC.toInt()),
            Triple("album_doc", "自然纪录片", 0xFF365314.toInt() to 0xFFBEF264.toInt()),
            Triple("album_edit", "剪辑成品导出", 0xFF312E81.toInt() to 0xFFC4B5FD.toInt())
        )
        val videos = mutableListOf<VideoItem>()
        var nextId = 100L
        albumSpecs.forEachIndexed { aIdx, (bucketId, albumName, palette) ->
            val count = if (aIdx == 0) 15 else 6
            for (i in 0 until count) {
                val id = nextId++
                val is4k = i % 2 == 0
                val item = VideoItem(
                    id = id,
                    uri = Uri.parse("content://media/external/video/media/$id"),
                    name = "${albumName.substringBefore(' ')}_第${i + 1}段_${if (is4k) "4K" else "1080P"}.mp4",
                    durationMs = (95_000L + i * 47_000L + aIdx * 18_000L),
                    sizeBytes = (180_000_000L + i * 65_000_000L),
                    dateModifiedSeconds = 1_760_000_000L - aIdx * 86_400L - i * 3600L,
                    bucketId = bucketId,
                    bucketName = albumName,
                    relativePath = "Movies/$albumName/",
                    width = if (is4k) 3840 else 1920,
                    height = if (is4k) 2160 else 1080
                )
                val bmp = makePosterBitmap(480, 320, palette.first, palette.second, "${albumName.take(4)} #${i + 1}")
                LocalCoverCache.putCachedBitmap(LocalCoverCache.keyFor(item), bmp)
                videos += item
            }
        }
        return videos
    }

    private fun makePosterBitmap(w: Int, h: Int, c1: Int, c2: Int, tag: String): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), c1, c2, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null
        // Subtle geometric accent circle to simulate real photo detail & verify aspect ratio
        paint.color = 0x38FFFFFF
        canvas.drawCircle(w * 0.72f, h * 0.36f, h * 0.28f, paint)
        paint.color = 0xCCFFFFFF.toInt()
        paint.textSize = 28f
        canvas.drawText(tag, 24f, h * 0.55f, paint)
        return bmp
    }

    private fun findViewWithText(parent: android.view.ViewGroup, target: String): View? {
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            if (child is TextView && child.text?.toString() == target) {
                return (child.parent as? View)?.let { p -> if (p.isClickable) p else (p.parent as? View) ?: child } ?: child
            }
            if (child is android.view.ViewGroup) {
                findViewWithText(child, target)?.let { return it }
            }
        }
        return null
    }

    private fun layoutRoot(activity: MainActivity, w: Int, h: Int) {
        val root = activity.findViewById<View>(R.id.mainRoot)
        measureAndLayout(root, w, h)
    }

    private fun measureAndLayout(view: View, w: Int, h: Int) {
        val wSpec = View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY)
        val hSpec = View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        view.measure(wSpec, hSpec)
        view.layout(0, 0, w, h)
    }

    private fun saveViewPng(view: View, filename: String) {
        outDir.mkdirs()
        val bmp = Bitmap.createBitmap(view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        view.draw(canvas)
        // Downscale 50% (600x1304) so PNGs stay crisp & lightweight for rapid multimodal visual audit
        val scaled = Bitmap.createScaledBitmap(bmp, (bmp.width / 2).coerceAtLeast(1), (bmp.height / 2).coerceAtLeast(1), true)
        FileOutputStream(File(outDir, filename)).use { out ->
            scaled.compress(Bitmap.CompressFormat.PNG, 92, out)
        }
        bmp.recycle()
        scaled.recycle()
    }
}
