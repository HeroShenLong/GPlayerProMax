package com.gaorfan.gplayerpromax

import android.Manifest
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.DocumentsContract
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.HapticFeedbackConstants
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.graphics.drawable.ColorDrawable
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.graphics.Insets
import androidx.media3.common.util.UnstableApi
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.abs

@UnstableApi
class MainActivity : ComponentActivity() {

    private lateinit var videoAdapter: VideoAdapter
    private lateinit var albumAdapter: AlbumAdapter
    private lateinit var browserAdapter: BrowserEntryAdapter
    private lateinit var mainRoot: View
    private lateinit var homeTopChrome: View
    private lateinit var statusBarScrim: View
    private lateinit var bottomDockScrim: View
    private lateinit var homeHeaderRow: View
    private lateinit var brandIcon: View
    private lateinit var appTitleText: TextView
    private lateinit var historyButton: View
    private lateinit var themeToggleButton: View
    private lateinit var libraryMenuButton: View
    private lateinit var bottomNavigation: NativeGlassNavigation
    private lateinit var headerScrollController: HomeHeaderScrollController
    private var liveFrostedHeader: LiveFrostedHeaderDrawable? = null
    private var lastBottomNavPad = 0
    private lateinit var scanNotice: TextView
    private lateinit var sectionHeaderRow: View
    private lateinit var searchCapsuleRow: View
    private lateinit var searchBox: EditText
    private lateinit var searchClearButton: View
    private lateinit var sectionCountText: TextView
    private lateinit var viewModeToggleButton: android.widget.ImageButton
    private lateinit var multiSelectBar: View
    private lateinit var multiSelectCount: TextView
    private lateinit var statusText: TextView
    private lateinit var sectionTitleText: TextView
    private lateinit var sortHintText: TextView
    private lateinit var recycler: RecyclerView
    private lateinit var videoListArea: FrameLayout
    private lateinit var libraryMotion: LibraryNavigationMotion
    private lateinit var playbackJournal: PlaybackJournal
    private lateinit var continueWatchingCard: View
    private var continueEntry: JournalEntry? = null
    private lateinit var fastScroller: FastScrollerView
    private lateinit var settingsPanel: View
    private lateinit var settingsUi: SettingsScreen
    private val settingActions = mutableMapOf<Int, TextView>()
    private lateinit var settings: AppSettings

    private lateinit var albumButton: TextView
    private lateinit var allVideosButton: TextView
    private lateinit var favoritesButton: TextView
    private lateinit var folderButton: TextView
    private lateinit var networkButton: TextView
    private lateinit var settingsButton: TextView

    private lateinit var viewModeButton: TextView
    private lateinit var playbackModeButton: TextView
    private lateinit var longPressSpeedButton: TextView
    private lateinit var resizeModeButton: TextView
    private lateinit var swipeSeekModeButton: TextView
    private lateinit var swipeSeekPercentButton: TextView
    private lateinit var smartSeekButton: TextView
    private lateinit var autoHideButton: TextView
    private lateinit var rememberButton: TextView
    private lateinit var keepScreenButton: TextView
    private lateinit var decoderModeButton: TextView
    private lateinit var autoPlayButton: TextView
    private lateinit var showFileInfoButton: TextView
    private lateinit var networkAutoRefreshButton: TextView
    private lateinit var networkRetryButton: TextView
    private lateinit var pauseBackgroundButton: TextView
    private lateinit var titleOverlayButton: TextView
    private lateinit var startPageButton: TextView
    private lateinit var gridRatioButton: TextView
    private lateinit var gridNameButton: TextView
    private lateinit var controlStyleButton: TextView
    private lateinit var seekPreviewModeButton: TextView
    private lateinit var seekPreviewEnabledButton: TextView
    private lateinit var albumSortButton: TextView
    private lateinit var uiAnimationButton: TextView
    private lateinit var safeMarginButton: TextView
    private lateinit var doubleTapSeekButton: TextView
    private lateinit var doubleTapSeekEnabledButton: TextView
    private lateinit var doubleTapSeekZoneButton: TextView
    private lateinit var randomHistoryOpenButton: TextView
    private lateinit var randomLimitButton: TextView
    private lateinit var randomBiasButton: TextView
    private lateinit var randomHistoryEnabledButton: TextView
    private lateinit var randomHistoryClearButton: TextView
    private lateinit var randomNoRepeatButton: TextView
    private lateinit var orientationButton: TextView
    private lateinit var previewHideButton: TextView
    private lateinit var playerHintButton: TextView
    private lateinit var homeSafeMarginButton: TextView
    private lateinit var videoSortButton: TextView
    private lateinit var searchBarButton: TextView
    private lateinit var landscapeDensityButton: TextView
    private lateinit var folderModeButton: TextView
    private lateinit var networkUrlButton: TextView
    private lateinit var favoritesOpenButton: TextView
    private lateinit var favoritesExportButton: TextView
    private lateinit var favoritesClearButton: TextView

    private val scanExecutor = Executors.newSingleThreadExecutor()
    private val folderExecutor = Executors.newSingleThreadExecutor()
    private var localFolderRequest: Future<*>? = null
    private var localFolderGeneration = 0
    private val uiHandler = Handler(Looper.getMainLooper())
    private var allVideos: List<VideoItem> = emptyList()
    private var albums: List<VideoAlbum> = emptyList()
    private var baseVideos: List<VideoItem> = emptyList()
    private var currentVideos: List<VideoItem> = emptyList()
    private var currentAlbum: VideoAlbum? = null
    private var currentPage: Page = Page.ALBUMS
    private var selectionMode: Boolean = false
    private val selectedVideoUris = mutableSetOf<String>()
    private var currentTitle: String = "相册文件夹"
    private var currentHint: String = ""
    private var baseBrowserEntries: List<BrowserEntry> = emptyList()
    private var currentBrowserEntries: List<BrowserEntry> = emptyList()
    private var localRootTreeUri: Uri? = null
    private var localCurrentFolderUri: Uri? = null
    private var localCurrentTitle: String = "本地文件夹"
    private val localBackStack = mutableListOf<BrowserState>()
    private var networkCurrentUrl: String = ""
    private var networkCurrentTitle: String = "电脑视频"
    private var networkBrowseEntries: List<BrowserEntry> = emptyList()
    private var networkSearchActive: Boolean = false
    private var networkSearchGeneration: Int = 0
    private var networkFolderRequestGeneration: Int = 0
    private var pendingNetworkSearch: Runnable? = null
    private val networkBackStack = mutableListOf<BrowserState>()
    private var titleBeforeSettings: String = ""
    private var hintBeforeSettings: String = ""
    private var listPositionBeforeSettings: Int = RecyclerView.NO_POSITION
    private var listOffsetBeforeSettings: Int = 0
    private var albumScrollPositionBeforeOpen: Int = RecyclerView.NO_POSITION
    private var albumScrollOffsetBeforeOpen: Int = 0
    private var shouldRestoreAlbumScroll: Boolean = false
    private lateinit var albumTouchHelper: ItemTouchHelper
    private var suppressSearchCallback = false
    private var searchReturnState: SearchReturnState? = null
    private var homeInsets = Insets.NONE
    private var homeImeVisible = false
    private var scanGeneration = 0
    private var showAlbumsAfterPermission = true
    private var preservePageAfterPermission = false
    private var thumbnailUsageText = "读取中…"
    private var firstResume = true

    private data class BrowserState(
        val uriOrUrl: String,
        val title: String,
        val scrollPosition: Int = RecyclerView.NO_POSITION,
        val scrollOffset: Int = 0
    )

    private data class NetworkFetch<T>(
        val serverUrl: String,
        val value: T,
        val computer: PcConnection? = null
    )

    private class ComputerSelectionRequired(val computers: List<PcConnection>) : IOException()

    private data class SearchReturnState(
        val page: Page,
        val query: String,
        val scrollPosition: Int,
        val scrollOffset: Int
    )

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        val override = AppThemeHelper.overrideConfigurationFor(newBase, AppSettings(newBase).themeMode)
        if (override != null) applyOverrideConfiguration(override)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureMainWindowBars()
        DisplayOptimizer.applyFlagshipDisplayProfile(this)
        settings = AppSettings(this)
        playbackJournal = PlaybackJournal(this)
        setContentView(R.layout.activity_main)

        mainRoot = findViewById(R.id.mainRoot)
        homeTopChrome = findViewById(R.id.homeTopChrome)
        statusBarScrim = findViewById(R.id.statusBarScrim)
        bottomDockScrim = findViewById(R.id.bottomDockScrim)
        homeHeaderRow = findViewById(R.id.homeHeaderRow)
        brandIcon = findViewById(R.id.brandIcon)
        appTitleText = findViewById(R.id.appTitleText)
        historyButton = findViewById(R.id.historyButton)
        themeToggleButton = findViewById(R.id.themeToggleButton)
        libraryMenuButton = findViewById(R.id.libraryMenuButton)
        bottomNavigation = findViewById(R.id.nativeBottomNavigation)
        scanNotice = findViewById(R.id.nativeScanNotice)
        sectionHeaderRow = findViewById(R.id.sectionHeaderRow)
        searchCapsuleRow = findViewById(R.id.searchCapsuleRow)
        searchBox = findViewById(R.id.searchBox)
        searchClearButton = findViewById(R.id.searchClearButton)
        sectionCountText = findViewById(R.id.sectionCountText)
        viewModeToggleButton = findViewById(R.id.viewModeToggleButton)
        multiSelectBar = findViewById(R.id.multiSelectBar)
        multiSelectCount = findViewById(R.id.multiSelectCount)
        statusText = findViewById(R.id.statusText)
        sectionTitleText = findViewById(R.id.sectionTitleText)
        sortHintText = findViewById(R.id.sortHintText)
        recycler = findViewById(R.id.videoRecycler)
        (recycler.itemAnimator as? androidx.recyclerview.widget.SimpleItemAnimator)?.supportsChangeAnimations = false
        recycler.setItemViewCacheSize(16)
        videoListArea = findViewById(R.id.videoListArea)
        val frostedHeader = LiveFrostedHeaderDrawable(this, homeTopChrome, videoListArea).apply { alpha = 0 }
        liveFrostedHeader = frostedHeader
        homeTopChrome.background = frostedHeader
        frostedHeader.attach(recycler)
        bottomNavigation.linkBackdrop(videoListArea, recycler)
        libraryMotion = LibraryNavigationMotion(videoListArea, recycler)
        headerScrollController = HomeHeaderScrollController(
            homeTopChrome, frostedHeader, statusBarScrim, recycler
        ) { visibleHeaderBottom ->
            if (::fastScroller.isInitialized) {
                val topInset = maxOf(homeInsets.top + dp(10), visibleHeaderBottom + dp(4))
                fastScroller.setVerticalInsets(topPx = topInset, bottomPx = lastBottomNavPad)
            }
        }
        headerScrollController.attach()
        homeTopChrome.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top != oldBottom - oldTop) {
                syncRecyclerPadding()
            }
        }
        continueWatchingCard = findViewById(R.id.continueWatchingCard)
        continueWatchingCard.setOnClickListener { view ->
            vibrateClick(view)
            continueEntry?.let { openJournalEntry(it, restart = false) }
        }
        continueWatchingCard.setOnLongClickListener {
            continueEntry?.let(::showJournalEntryActions)
            true
        }
        settingsPanel = findViewById(R.id.settingsPanel)
        ViewCompat.setOnApplyWindowInsetsListener(mainRoot) { _, windowInsets ->
            val safe = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val keyboard = windowInsets.getInsets(WindowInsetsCompat.Type.ime())
            val updated = Insets.of(safe.left, safe.top, safe.right, maxOf(safe.bottom, keyboard.bottom))
            val hasKeyboard = windowInsets.isVisible(WindowInsetsCompat.Type.ime())
            if (homeInsets != updated || homeImeVisible != hasKeyboard) {
                homeInsets = updated
                homeImeVisible = hasKeyboard
                applyHomeResponsiveLayout()
            }
            windowInsets
        }
        setupFastScroller()

        videoAdapter = VideoAdapter(
            context = this,
            onClick = { item, position ->
                if (selectionMode) toggleVideoSelection(item) else openPlayer(item, position)
            },
            onLongClick = { item, position -> showVideoActionPanel(item, position) },
            isSelected = { item -> selectedVideoUris.contains(item.uri.toString()) }
        )
        browserAdapter = BrowserEntryAdapter(
            context = this,
            onClick = { entry, position, cardView -> handleBrowserEntryClick(entry, position, cardView) },
            showFileInfo = { settings.showFileInfo },
            findFolderCover = { folder -> findFirstLocalVideoThumbnailUri(folder) },
            onPcVideoOptions = ::showPcVideoCardOptions
        )
        albumAdapter = AlbumAdapter(
            context = this,
            onClick = { album, cardView -> openAlbum(album, cardView) }
        )

        sortHintText.setOnClickListener {
            vibrateClick(it)
            if (currentPage == Page.RANDOM_EXCLUDED) {
                val count = settings.randomHistoryCount()
                if (count == 0) return@setOnClickListener
                GlassBottomSheet.showConfirm(
                    this,
                    title = "清空随机排除库？",
                    message = "这 ${count} 个视频会重新参与随机播放。",
                    confirmLabel = "清空",
                    danger = true
                ) {
                    settings.clearRandomHistory()
                    selectedVideoUris.clear()
                    selectionMode = false
                    updateMultiSelectBar()
                    showRandomExclusions()
                    updateSettingsTexts()
                }
                return@setOnClickListener
            }
            if (currentPage == Page.ALBUMS) albumSortButton.performClick()
            else videoSortButton.performClick()
        }

        bindButtons()
        bindSettingsRows()
        bindSettingsScreen()
        setupSearchBox()
        reloadContinueCard()
        updateSettingsTexts()
        applyHomeResponsiveLayout()
        ViewCompat.requestApplyInsets(mainRoot)
        registerBackGestureCallback()

        when {
            settings.startupPage == 2 -> openNetworkLibraryHome()
            !hasVideoPermission() -> showWelcomeNoPermission()
            settings.startupPage == 3 -> scanVideos(showAlbumsAfterScan = true, afterScan = ::showFavorites)
            else -> scanVideos(showAlbumsAfterScan = settings.startupPage == 0)
        }
    }

    private fun configureMainWindowBars() {
        val dark = AppThemeHelper.isNightActive(this)
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.TRANSPARENT
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        @Suppress("DEPRECATION")
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

    private fun setupFastScroller() {
        fastScroller = FastScrollerView(this, recycler)
        fastScroller.setMode(visible = false, draggable = false)
        val lp = FrameLayout.LayoutParams(dp(72), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.RIGHT)
        videoListArea.addView(fastScroller, lp)
    }

    private fun setFastScrollerVisible(visible: Boolean) {
        if (::fastScroller.isInitialized) {
            val mode = settings.option(PlayerOption.FAST_SCROLL)
            val show = visible && mode != 2 && recycler.visibility == View.VISIBLE &&
                settingsPanel.visibility != View.VISIBLE
            fastScroller.setMode(visible = show, draggable = mode == 0)
        }
    }

    private fun bindButtons() {
        albumButton = findViewById(R.id.albumButton)
        allVideosButton = findViewById(R.id.allVideosButton)
        favoritesButton = findViewById(R.id.favoritesButton)
        folderButton = findViewById(R.id.folderButton)
        networkButton = findViewById(R.id.networkButton)
        settingsButton = findViewById(R.id.settingsButton)

        albumButton.setOnClickListener {
            val dir = tabTransitionDirection(Page.ALBUMS)
            vibrateClick(it)
            clearSearchIfNeeded()
            headerScrollController.resetExpanded(animate = false)
            if (allVideos.isEmpty()) {
                if (hasVideoPermission()) scanVideos(showAlbumsAfterScan = true) else requestVideoPermission()
            } else if (currentPage != Page.ALBUMS) {
                libraryMotion.switchTab(dir, settings.uiAnimationEnabled) { showAlbums() }
            }
        }

        allVideosButton.setOnClickListener {
            val dir = tabTransitionDirection(Page.ALL_VIDEOS)
            vibrateClick(it)
            clearSearchIfNeeded()
            headerScrollController.resetExpanded(animate = false)
            if (allVideos.isEmpty()) {
                if (hasVideoPermission()) scanVideos(showAlbumsAfterScan = false)
                else requestVideoPermission(showAlbumsAfterScan = false)
            } else if (currentPage != Page.ALL_VIDEOS) {
                libraryMotion.switchTab(dir, settings.uiAnimationEnabled) {
                    showVideos(allVideos, "全部视频", videoSortHint(), Page.ALL_VIDEOS)
                }
            }
        }

        favoritesButton.setOnClickListener {
            val dir = tabTransitionDirection(Page.FAVORITES)
            vibrateClick(it)
            clearSearchIfNeeded()
            headerScrollController.resetExpanded(animate = false)
            if (currentPage != Page.FAVORITES) {
                libraryMotion.switchTab(dir, settings.uiAnimationEnabled) { showFavorites() }
            }
        }

        folderButton.setOnClickListener {
            val dir = tabTransitionDirection(Page.LOCAL_FOLDER)
            vibrateClick(it)
            clearSearchIfNeeded()
            headerScrollController.resetExpanded(animate = false)
            if (currentPage != Page.LOCAL_FOLDER) {
                libraryMotion.switchTab(dir, settings.uiAnimationEnabled) { openLocalFolderEntry() }
            } else {
                openLocalFolderEntry()
            }
        }
        folderButton.setOnLongClickListener {
            vibrateClick(it)
            clearSearchIfNeeded()
            pickLocalFolder()
            true
        }

        networkButton.setOnClickListener {
            val dir = tabTransitionDirection(Page.NETWORK)
            vibrateClick(it)
            clearSearchIfNeeded()
            headerScrollController.resetExpanded(animate = false)
            if (currentPage != Page.NETWORK) {
                libraryMotion.switchTab(dir, settings.uiAnimationEnabled) { openNetworkLibraryHome() }
            } else {
                openNetworkLibraryHome()
            }
        }
        networkButton.setOnLongClickListener {
            vibrateClick(it)
            showNetworkAddressDialog()
            true
        }

        historyButton.setOnClickListener {
            vibrateClick(it)
            showPlaybackHistory()
        }

        themeToggleButton.setOnClickListener {
            vibrateClick(it)
            showThemePickerSheet()
        }

        libraryMenuButton.setOnClickListener {
            vibrateClick(it)
            showLibraryMenu()
        }

        settingsButton.setOnClickListener {
            vibrateClick(it)
            if (::settingsPanel.isInitialized && settingsPanel.visibility == View.VISIBLE) {
                exitSettings()
            } else {
                showSettings()
            }
        }

        searchClearButton.setOnClickListener {
            vibrateClick(it)
            searchBox.setText("")
            searchBox.clearFocus()
        }

        viewModeToggleButton.setOnClickListener {
            vibrateClick(it)
            cycleQuickViewMode()
        }

        findViewById<View>(R.id.multiSelectAllBtn).setOnClickListener {
            vibrateClick(it)
            selectedVideoUris.clear()
            selectedVideoUris.addAll(currentVideos.map { v -> v.uri.toString() })
            selectionMode = selectedVideoUris.isNotEmpty()
            updateMultiSelectBar()
            videoAdapter.notifyDataSetChanged()
        }
        findViewById<View>(R.id.multiSelectFavBtn).setOnClickListener {
            vibrateClick(it)
            val targets = selectedVideos()
            targets.forEach { v -> settings.addFavorite(v.uri.toString()) }
            Toast.makeText(this, "已收藏 ${targets.size} 个视频", Toast.LENGTH_SHORT).show()
            exitSelectionMode()
            refreshCurrentPage()
            updateSettingsTexts()
        }
        findViewById<View>(R.id.multiSelectShareBtn).setOnClickListener {
            vibrateClick(it)
            val targets = selectedVideos()
            exitSelectionMode()
            shareVideos(targets)
        }
        findViewById<View>(R.id.multiSelectDeleteBtn).setOnClickListener {
            vibrateClick(it)
            val targets = selectedVideos()
            exitSelectionMode()
            requestDeleteVideos(targets)
        }
        findViewById<View>(R.id.multiSelectCloseBtn).setOnClickListener {
            vibrateClick(it)
            exitSelectionMode()
        }

        listOf(
            historyButton, themeToggleButton, libraryMenuButton, settingsButton,
            viewModeToggleButton, continueWatchingCard, sortHintText
        ).forEach { SpringMotion.attachSpringPress(it, 0.93f) }

        findViewById<View>(R.id.backToAlbumsButton).setOnClickListener {
            vibrateClick(it)
            handleBackNavigation()
        }

        setupAlbumDrag()
        setSelectedTab(Page.ALBUMS)
    }

    private fun showLibraryMenu() {
        GlassBottomSheet.showBentoMenu(this, buildLibraryMenuSpec())
    }

    internal fun buildLibraryMenuSpec(): GlassBottomSheet.BentoMenuSpec {
        val hiddenCount = settings.hiddenAlbumSet().size
        val excludedCount = settings.randomHistoryCount()
        val themeLabel = when (settings.themeMode) {
            AppThemeHelper.THEME_LIGHT -> "暖白玻璃"
            AppThemeHelper.THEME_SYSTEM -> "跟随系统"
            else -> "影院暗黑"
        }
        val quickTiles = listOf(
            GlassBottomSheet.QuickTile(
                iconRes = R.drawable.ic_v6_stats,
                label = "片库统计",
                tintColor = GlassBottomSheet.TINT_AMBER
            ) { showLibraryStatsDashboard() },
            GlassBottomSheet.QuickTile(
                iconRes = R.drawable.ic_v6_vault,
                label = "隐私相册",
                tintColor = GlassBottomSheet.TINT_VIOLET,
                accent = hiddenCount > 0
            ) { showHiddenAlbumsManager() },
            GlassBottomSheet.QuickTile(
                iconRes = R.drawable.ic_v5_history,
                label = "播放记录",
                tintColor = GlassBottomSheet.TINT_INDIGO
            ) { showPlaybackHistory() },
            GlassBottomSheet.QuickTile(
                iconRes = R.drawable.ic_native_refresh,
                label = "重新扫描",
                tintColor = GlassBottomSheet.TINT_EMERALD
            ) {
                if (hasVideoPermission()) scanVideos(showAlbumsAfterScan = false, preservePage = true)
                else requestVideoPermission(preservePage = true)
            }
        )

        val contextRows = buildList {
            if (currentPage == Page.NETWORK) {
                add(GlassBottomSheet.MenuRow(
                    title = "重新连接电脑",
                    subtitle = "刷新局域网共享目录",
                    iconRes = R.drawable.ic_native_computer,
                    tintColor = GlassBottomSheet.TINT_CYAN
                ) { openNetworkLibraryHome() })
                add(GlassBottomSheet.MenuRow(
                    title = "电脑连接设置",
                    subtitle = "自动发现与备用服务器地址",
                    iconRes = R.drawable.ic_native_settings,
                    tintColor = GlassBottomSheet.TINT_INDIGO
                ) { showNetworkAddressDialog() })
            } else if (currentPage == Page.LOCAL_FOLDER) {
                add(GlassBottomSheet.MenuRow(
                    title = "更换本机文件夹",
                    subtitle = "重新授权并切换浏览目录",
                    iconRes = R.drawable.ic_native_folder,
                    tintColor = GlassBottomSheet.TINT_CORAL
                ) { pickLocalFolder() })
            } else if (currentPage == Page.ALBUM_VIDEOS && currentAlbum != null) {
                val activeAlbum = currentAlbum!!
                add(GlassBottomSheet.MenuRow(
                    title = "隐藏当前相册",
                    subtitle = "从主片库隐藏「${activeAlbum.name}」，不删原文件",
                    iconRes = R.drawable.ic_v6_vault,
                    tintColor = GlassBottomSheet.TINT_VIOLET
                ) {
                    settings.hideAlbum(activeAlbum.bucketId)
                    Toast.makeText(this@MainActivity, "已隐藏相册「${activeAlbum.name}」", Toast.LENGTH_SHORT).show()
                    handleBackNavigation()
                })
            }
        }

        val toolRows = listOf(
            GlassBottomSheet.MenuRow(
                title = "从文件打开视频",
                subtitle = "直接选取手机任意目录下的单个视频播放",
                iconRes = R.drawable.ic_native_videos,
                tintColor = GlassBottomSheet.TINT_CORAL
            ) { pickSingleVideo() },
            GlassBottomSheet.MenuRow(
                title = "随机排除库",
                subtitle = "管理不参与随机播放的视频名单",
                iconRes = R.drawable.ic_native_more_limit,
                tintColor = GlassBottomSheet.TINT_ROSE,
                trailingValue = if (excludedCount > 0) "${excludedCount} 项" else "空"
            ) {
                clearSearchIfNeeded()
                showRandomExclusions()
            },
            GlassBottomSheet.MenuRow(
                title = "界面外观主题",
                subtitle = "切换暗黑曜石、暖白玻璃或跟随系统",
                iconRes = R.drawable.ic_v5_theme,
                tintColor = GlassBottomSheet.TINT_AMBER,
                trailingValue = themeLabel
            ) { showThemePickerSheet() }
        )

        val sections = buildList {
            if (contextRows.isNotEmpty()) add(GlassBottomSheet.MenuSection("当前页面", contextRows))
            add(GlassBottomSheet.MenuSection("片库工具", toolRows))
        }

        return GlassBottomSheet.BentoMenuSpec(
            title = "片库操作",
            subtitle = "${allVideos.size} 个视频 · ${albums.size} 个相册" + if (hiddenCount > 0) " · 已隐藏 $hiddenCount 个" else "",
            quickTiles = quickTiles,
            sections = sections
        )
    }

    private fun setupAlbumDrag() {
        albumTouchHelper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT,
            0
        ) {
            override fun isLongPressDragEnabled(): Boolean {
                return currentPage == Page.ALBUMS && recycler.adapter == albumAdapter
            }

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                if (currentPage != Page.ALBUMS || recycler.adapter != albumAdapter) return false
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false
                albumAdapter.moveItem(from, to)
                albums = albumAdapter.currentItems()
                saveAlbumManualOrder()
                statusText.text = "已保存相册手动排序。"
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit
        })
        albumTouchHelper.attachToRecyclerView(recycler)
    }

    private fun bindSettingsRows() {
        viewModeButton = settingAction(R.id.viewModeButton)
        playbackModeButton = settingAction(R.id.playbackModeButton)
        longPressSpeedButton = settingAction(R.id.longPressSpeedButton)
        resizeModeButton = settingAction(R.id.resizeModeButton)
        swipeSeekModeButton = settingAction(R.id.swipeSeekModeButton)
        swipeSeekPercentButton = settingAction(R.id.swipeSeekPercentButton)
        smartSeekButton = settingAction(R.id.smartSeekButton)
        autoHideButton = settingAction(R.id.autoHideButton)
        rememberButton = settingAction(R.id.rememberButton)
        keepScreenButton = settingAction(R.id.keepScreenButton)
        decoderModeButton = settingAction(R.id.decoderModeButton)
        autoPlayButton = settingAction(R.id.autoPlayButton)
        showFileInfoButton = settingAction(R.id.showFileInfoButton)
        networkAutoRefreshButton = settingAction(R.id.networkAutoRefreshButton)
        networkRetryButton = settingAction(R.id.networkRetryButton)
        pauseBackgroundButton = settingAction(R.id.pauseBackgroundButton)
        titleOverlayButton = settingAction(R.id.titleOverlayButton)
        startPageButton = settingAction(R.id.startPageButton)
        gridRatioButton = settingAction(R.id.gridRatioButton)
        gridNameButton = settingAction(R.id.gridNameButton)
        controlStyleButton = settingAction(R.id.controlStyleButton)
        seekPreviewModeButton = settingAction(R.id.seekPreviewModeButton)
        seekPreviewEnabledButton = settingAction(R.id.seekPreviewEnabledButton)
        albumSortButton = settingAction(R.id.albumSortButton)
        uiAnimationButton = settingAction(R.id.uiAnimationButton)
        safeMarginButton = settingAction(R.id.safeMarginButton)
        doubleTapSeekButton = settingAction(R.id.doubleTapSeekButton)
        doubleTapSeekEnabledButton = settingAction(R.id.doubleTapSeekEnabledButton)
        doubleTapSeekZoneButton = settingAction(R.id.doubleTapSeekZoneButton)
        randomHistoryOpenButton = settingAction(R.id.randomHistoryOpenButton)
        randomLimitButton = settingAction(R.id.randomLimitButton)
        randomBiasButton = settingAction(R.id.randomBiasButton)
        randomHistoryEnabledButton = settingAction(R.id.randomHistoryEnabledButton)
        randomHistoryClearButton = settingAction(R.id.randomHistoryClearButton)
        randomNoRepeatButton = settingAction(R.id.randomNoRepeatButton)
        orientationButton = settingAction(R.id.orientationButton)
        previewHideButton = settingAction(R.id.previewHideButton)
        playerHintButton = settingAction(R.id.playerHintButton)
        homeSafeMarginButton = settingAction(R.id.homeSafeMarginButton)
        videoSortButton = settingAction(R.id.videoSortButton)
        searchBarButton = settingAction(R.id.searchBarButton)
        landscapeDensityButton = settingAction(R.id.landscapeDensityButton)
        folderModeButton = settingAction(R.id.folderModeButton)
        networkUrlButton = settingAction(R.id.networkUrlButton)
        favoritesOpenButton = settingAction(R.id.favoritesOpenButton)
        favoritesExportButton = settingAction(R.id.favoritesExportButton)
        favoritesClearButton = settingAction(R.id.favoritesClearButton)

        viewModeButton.setOnClickListener {
            vibrateClick(it)
            val values = intArrayOf(
                AppSettings.VIEW_LIST,
                AppSettings.VIEW_GRID_2,
                AppSettings.VIEW_GRID_3,
                AppSettings.VIEW_GRID_4
            )
            showSettingOptions(
                "视频列表显示",
                "选择相册和视频页的默认排列方式",
                listOf(
                    SettingOption("列表", "单列显示，文件名和信息最完整"),
                    SettingOption("2 列宫格", "缩略图更大，适合竖屏浏览"),
                    SettingOption("3 列宫格", "信息量与缩略图大小均衡"),
                    SettingOption("4 列宫格", "同屏显示更多视频")
                ),
                values.indexOf(settings.viewMode).coerceAtLeast(0)
            ) { index ->
                settings.viewMode = values[index]
                refreshCurrentPage()
            }
        }

        playbackModeButton.setOnClickListener {
            vibrateClick(it)
            val values = intArrayOf(
                AppSettings.PLAY_STOP,
                AppSettings.PLAY_NEXT,
                AppSettings.PLAY_RANDOM,
                AppSettings.PLAY_LOOP_ONE
            )
            showSettingOptions(
                "播放完成后",
                "视频播放到结尾时执行的动作",
                listOf(
                    SettingOption("播完停止", "停在当前视频结尾"),
                    SettingOption("自动下一个", "按当前列表顺序继续播放"),
                    SettingOption("随机播放", "从当前播放范围随机选择"),
                    SettingOption("单个循环", "反复播放当前视频")
                ),
                values.indexOf(settings.playbackMode).coerceAtLeast(0)
            ) { index ->
                settings.playbackMode = values[index]
            }
        }

        decoderModeButton.setOnClickListener {
            vibrateClick(it)
            val values = intArrayOf(AppSettings.DECODER_HARDWARE, AppSettings.DECODER_SOFTWARE)
            showSettingOptions(
                "默认视频解码",
                "播放页仍可针对单个视频临时切换",
                listOf(
                    SettingOption("硬件解码", "更省电、更流畅，优先使用手机芯片"),
                    SettingOption("软件解码", "兼容更多异常编码，但耗电和发热更高")
                ),
                values.indexOf(settings.decoderMode).coerceAtLeast(0)
            ) { index ->
                settings.decoderMode = values[index]
            }
        }

        longPressSpeedButton.setOnClickListener {
            vibrateClick(it)
            val values = floatArrayOf(1.25f, 1.5f, 2.0f, 2.5f, 3.0f, 4.0f, 5.0f)
            val selected = values.indices.minByOrNull { index ->
                kotlin.math.abs(values[index] - settings.longPressSpeed)
            } ?: 2
            showSettingOptions(
                "长按临时倍速",
                "按住画面时临时加速，松手恢复原速度",
                values.map { value ->
                    SettingOption("${value}x", if (value <= 2f) "适合正常浏览" else "适合快速扫看")
                },
                selected
            ) { index ->
                settings.longPressSpeed = values[index]
            }
        }

        resizeModeButton.setOnClickListener {
            vibrateClick(it)
            showSettingOptions(
                "默认画面比例",
                "决定视频在屏幕中的缩放方式",
                listOf(
                    SettingOption("完整适应", "完整显示画面，可能保留黑边"),
                    SettingOption("填满屏幕", "保持比例放大，边缘可能被裁切"),
                    SettingOption("拉伸铺满", "铺满整个屏幕，画面可能变形")
                ),
                settings.defaultResizeMode.coerceIn(0, 2)
            ) { index ->
                settings.defaultResizeMode = index
            }
        }

        swipeSeekModeButton.setOnClickListener {
            vibrateClick(it)
            val values = intArrayOf(
                AppSettings.SWIPE_SEEK_FAST,
                AppSettings.SWIPE_SEEK_MEDIUM,
                AppSettings.SWIPE_SEEK_SLOW,
                AppSettings.SWIPE_SEEK_CUSTOM
            )
            showSettingOptions(
                "横向拖动速度",
                "从屏幕左端拖到右端时跨越的视频比例",
                listOf(
                    SettingOption("快 · 50%", "整屏横向滑动约跨越视频一半"),
                    SettingOption("中 · 25%", "适合多数长短视频"),
                    SettingOption("慢 · 10%", "适合短视频精细定位"),
                    SettingOption("灵活", "使用下方自定义比例，支持 5%-300%")
                ),
                values.indexOf(settings.swipeSeekMode).coerceAtLeast(0)
            ) { index ->
                settings.swipeSeekMode = values[index]
                settings.smartSeekEnabled = false
                updateSettingsTexts()
            }
        }

        swipeSeekPercentButton.setOnClickListener {
            vibrateClick(it)
            GlassBottomSheet.showInput(
                this,
                title = "灵活拖动比例",
                message = "从屏幕左端拖到右端时，移动视频总时长的百分比（5-300）。例如 300% 表示滑动三分之一屏幕即可跨越约一整段视频。",
                initialValue = settings.swipeSeekPercent.toString(),
                hint = "5-300",
                confirmLabel = "保存",
                inputType = InputType.TYPE_CLASS_NUMBER
            ) { text ->
                val value = text.trim().toIntOrNull()
                if (value != null && value in 5..300) {
                    settings.swipeSeekPercent = value
                    settings.swipeSeekMode = AppSettings.SWIPE_SEEK_CUSTOM
                } else {
                    Toast.makeText(this, "请输入 5 到 300 之间的数字", Toast.LENGTH_SHORT).show()
                }
                updateSettingsTexts()
            }
        }

        smartSeekButton.setOnClickListener {
            vibrateClick(it)
            settings.smartSeekEnabled = !settings.smartSeekEnabled
            updateSettingsTexts()
            statusText.text = if (settings.smartSeekEnabled) {
                "智能拖动已开启：会按视频时长自动选择灵敏度。"
            } else {
                "智能拖动已关闭：使用手动拖动档位。"
            }
        }

        autoHideButton.setOnClickListener {
            vibrateClick(it)
            val values = longArrayOf(0L, 1500L, 2200L, 3500L, 5000L, 8000L)
            showSettingOptions(
                "控制栏隐藏时间",
                "播放时多久后自动收起完整控制页",
                listOf(
                    SettingOption("不自动隐藏", "控制页保持显示，直到再次点按屏幕"),
                    SettingOption("1.5 秒", "最快收起，尽量减少遮挡"),
                    SettingOption("2.2 秒", "推荐的默认速度"),
                    SettingOption("3.5 秒", "有更多时间操作按钮"),
                    SettingOption("5 秒", "适合操作较慢时使用"),
                    SettingOption("8 秒", "长时间保留控制页")
                ),
                values.indexOf(settings.autoHideMillis).coerceAtLeast(0)
            ) { index ->
                settings.autoHideMillis = values[index]
            }
        }

        rememberButton.setOnClickListener { vibrateClick(it); settings.rememberProgress = !settings.rememberProgress; updateSettingsTexts() }
        keepScreenButton.setOnClickListener { vibrateClick(it); settings.keepScreenOn = !settings.keepScreenOn; updateSettingsTexts() }
        autoPlayButton.setOnClickListener { vibrateClick(it); settings.autoPlayOnOpen = !settings.autoPlayOnOpen; updateSettingsTexts() }
        showFileInfoButton.setOnClickListener {
            vibrateClick(it)
            settings.showFileInfo = !settings.showFileInfo
            updateSettingsTexts()
            refreshCurrentPage()
        }
        networkAutoRefreshButton.setOnClickListener { vibrateClick(it); settings.networkAutoRefresh = !settings.networkAutoRefresh; updateSettingsTexts() }
        networkRetryButton.setOnClickListener {
            vibrateClick(it)
            val values = intArrayOf(0, 1, 2, 3)
            showSettingOptions(
                "电脑视频连接重试",
                "Wi-Fi 短暂抖动时自动重新请求",
                listOf(
                    SettingOption("不重试", "连接失败时立即提示"),
                    SettingOption("重试 1 次", "等待时间较短"),
                    SettingOption("重试 2 次", "推荐，兼顾速度与稳定"),
                    SettingOption("重试 3 次", "弱网络下更稳，但等待更久")
                ),
                values.indexOf(settings.networkRetryCount).coerceAtLeast(0)
            ) { index ->
                settings.networkRetryCount = values[index]
            }
        }
        pauseBackgroundButton.setOnClickListener { vibrateClick(it); settings.pauseOnBackground = !settings.pauseOnBackground; updateSettingsTexts() }
        titleOverlayButton.setOnClickListener { vibrateClick(it); settings.showVideoNameOverlay = !settings.showVideoNameOverlay; updateSettingsTexts() }
        startPageButton.setOnClickListener {
            vibrateClick(it)
            showSettingOptions(
                "启动默认页面",
                "每次打开播放器时首先看到的页面",
                listOf(
                    SettingOption("相册文件夹", "按文件夹分类浏览，推荐"),
                    SettingOption("全部视频", "直接显示手机中的全部视频"),
                    SettingOption("电脑视频", "打开后连接局域网电脑"),
                    SettingOption("收藏", "读取本机视频后显示收藏")
                ),
                settings.startupPage
            ) { index ->
                settings.startupPage = index
            }
        }

        gridRatioButton.setOnClickListener {
            vibrateClick(it)
            val values = intArrayOf(
                AppSettings.GRID_RATIO_16_9,
                AppSettings.GRID_RATIO_1_1,
                AppSettings.GRID_RATIO_FILL
            )
            showSettingOptions(
                "宫格缩略图比例",
                "选择视频卡片的封面比例",
                listOf(
                    SettingOption("16:9 横图", "最接近视频原始比例，推荐"),
                    SettingOption("1:1 方形", "相册感更强，同屏信息更规整"),
                    SettingOption("填充大图", "放大并裁切，突出画面内容")
                ),
                values.indexOf(settings.gridThumbRatio).coerceAtLeast(0)
            ) { index ->
                settings.gridThumbRatio = values[index]
                refreshCurrentPage()
            }
        }

        gridNameButton.setOnClickListener {
            vibrateClick(it)
            settings.gridShowName = !settings.gridShowName
            updateSettingsTexts()
            refreshCurrentPage()
        }

        controlStyleButton.setOnClickListener {
            vibrateClick(it)
            val values = intArrayOf(
                AppSettings.CONTROL_CINEMA,
                AppSettings.CONTROL_MINIMAL,
                AppSettings.CONTROL_COMPACT,
                AppSettings.CONTROL_CLASSIC
            )
            showSettingOptions(
                "播放控制条样式",
                "控制完整度越高，占用的画面空间越多",
                listOf(
                    SettingOption("轻量影院", "简洁标题、细进度线，解码等工具收进更多菜单"),
                    SettingOption("极简", "只保留最常用的播放控制"),
                    SettingOption("紧凑", "功能与遮挡之间的平衡"),
                    SettingOption("经典", "直接显示更多控制按钮")
                ),
                values.indexOf(settings.playerControlStyle).coerceAtLeast(0)
            ) { index ->
                settings.playerControlStyle = values[index]
            }
        }

        seekPreviewModeButton.setOnClickListener {
            vibrateClick(it)
            val values = intArrayOf(
                AppSettings.PREVIEW_PERFORMANCE,
                AppSettings.PREVIEW_BALANCED,
                AppSettings.PREVIEW_SMOOTH,
                AppSettings.PREVIEW_INSTANT
            )
            showSettingOptions(
                "进度缩略图刷新",
                "刷新越快，拖动越跟手，也会占用更多性能",
                listOf(
                    SettingOption("省电", "低频刷新，适合性能较弱的手机"),
                    SettingOption("均衡", "兼顾清晰度与耗电"),
                    SettingOption("流畅", "更频繁地更新预览画面"),
                    SettingOption("跟手", "尽量实时更新，性能开销最高")
                ),
                values.indexOf(settings.seekPreviewMode).coerceAtLeast(0)
            ) { index ->
                settings.seekPreviewMode = values[index]
            }
        }

        seekPreviewEnabledButton.setOnClickListener { vibrateClick(it); settings.seekPreviewEnabled = !settings.seekPreviewEnabled; updateSettingsTexts() }

        albumSortButton.setOnClickListener {
            vibrateClick(it)
            showAlbumSortSheet()
        }

        uiAnimationButton.setOnClickListener { vibrateClick(it); settings.uiAnimationEnabled = !settings.uiAnimationEnabled; updateSettingsTexts() }

        safeMarginButton.setOnClickListener {
            vibrateClick(it)
            val values = intArrayOf(18, 24, 32, 42, 52)
            showSettingOptions(
                "播放页安全边距",
                "让按钮避开圆角、曲面边缘和打孔区域",
                listOf(
                    SettingOption("紧凑 · 18dp", "最大化可用画面空间"),
                    SettingOption("标准 · 24dp", "适合普通直屏"),
                    SettingOption("舒适 · 32dp", "默认推荐"),
                    SettingOption("大圆角 · 42dp", "适合圆角较大的屏幕"),
                    SettingOption("最大 · 52dp", "按钮离屏幕边缘最远")
                ),
                values.indexOf(settings.playerSafeMarginDp).let { if (it >= 0) it else 2 }
            ) { index ->
                settings.playerSafeMarginDp = values[index]
            }
        }

        doubleTapSeekButton.setOnClickListener {
            vibrateClick(it)
            val values = intArrayOf(5, 10, 15, 30, 60)
            showSettingOptions(
                "双击快进快退",
                "双击左右区域时一次跳转的时间",
                values.map { seconds ->
                    SettingOption("${seconds} 秒", if (seconds <= 15) "适合精确浏览" else "适合长视频快速跳转")
                },
                values.indexOf(settings.doubleTapSeekSeconds).let { if (it >= 0) it else 1 }
            ) { index ->
                settings.doubleTapSeekSeconds = values[index]
            }
        }

        doubleTapSeekEnabledButton.setOnClickListener {
            vibrateClick(it)
            settings.doubleTapSeekEnabled = !settings.doubleTapSeekEnabled
            updateSettingsTexts()
        }

        doubleTapSeekZoneButton.setOnClickListener {
            vibrateClick(it)
            val values = intArrayOf(
                AppSettings.DOUBLE_TAP_ZONE_EDGE_15,
                AppSettings.DOUBLE_TAP_ZONE_EDGE_20,
                AppSettings.DOUBLE_TAP_ZONE_EDGE_25,
                AppSettings.DOUBLE_TAP_ZONE_THIRDS
            )
            showSettingOptions(
                "双击快进触发区域",
                "中间区域始终用于播放或暂停",
                listOf(
                    SettingOption("左右边缘 15%", "误触最少，触发区较窄"),
                    SettingOption("左右边缘 20%", "默认推荐"),
                    SettingOption("左右边缘 25%", "更容易触发快进快退"),
                    SettingOption("左右各三分之一", "触发区最大")
                ),
                values.indexOf(settings.doubleTapSeekZone).let { if (it >= 0) it else 1 }
            ) { index ->
                settings.doubleTapSeekZone = values[index]
            }
        }

        randomHistoryOpenButton.setOnClickListener {
            vibrateClick(it)
            exitSettings()
            showRandomExclusions()
        }

        randomLimitButton.setOnClickListener {
            vibrateClick(it)
            val values = intArrayOf(
                AppSettings.RANDOM_LIMIT_ALL,
                AppSettings.RANDOM_LIMIT_500,
                AppSettings.RANDOM_LIMIT_1000,
                AppSettings.RANDOM_LIMIT_1500,
                AppSettings.RANDOM_LIMIT_2000,
                AppSettings.RANDOM_LIMIT_3000
            )
            showSettingOptions(
                "随机播放范围",
                "只从当前列表前 N 个视频中随机",
                listOf(
                    SettingOption("全部视频", "不限制随机范围"),
                    SettingOption("前 500 个", "适合大型视频库"),
                    SettingOption("前 1000 个", "扩大随机范围"),
                    SettingOption("前 1500 个", "适合超大相册"),
                    SettingOption("前 2000 个", "覆盖更多视频"),
                    SettingOption("前 3000 个", "接近完整视频库")
                ),
                values.indexOf(settings.randomPlayLimit).coerceAtLeast(0)
            ) { index ->
                settings.randomPlayLimit = values[index]
                statusText.text = "随机播放范围已更新。"
            }
        }

        randomBiasButton.setOnClickListener {
            vibrateClick(it)
            val values = intArrayOf(
                AppSettings.RANDOM_BIAS_UNIFORM,
                AppSettings.RANDOM_BIAS_FRONT,
                AppSettings.RANDOM_BIAS_BACK
            )
            showSettingOptions(
                "随机播放倾向",
                "调整列表不同位置的视频被选中的概率",
                listOf(
                    SettingOption("均匀随机", "每个视频机会相同，推荐"),
                    SettingOption("前段更高", "列表靠前的视频更容易出现"),
                    SettingOption("后段更高", "列表靠后的视频更容易出现")
                ),
                values.indexOf(settings.randomBiasMode).coerceAtLeast(0)
            ) { index ->
                settings.randomBiasMode = values[index]
                statusText.text = "随机播放倾向已更新。"
            }
        }

        randomHistoryEnabledButton.setOnClickListener {
            vibrateClick(it)
            settings.randomHistoryEnabled = !settings.randomHistoryEnabled
            updateSettingsTexts()
        }

        randomNoRepeatButton.setOnClickListener {
            vibrateClick(it)
            settings.randomNoRepeatEnabled = !settings.randomNoRepeatEnabled
            updateSettingsTexts()
            statusText.text = if (settings.randomNoRepeatEnabled) {
                "文件夹随机不重复已开启：退出播放后会清除本轮记忆。"
            } else {
                "文件夹随机不重复已关闭。"
            }
        }

        randomHistoryClearButton.setOnClickListener {
            vibrateClick(it)
            val count = settings.randomHistoryCount()
            if (count == 0) {
                Toast.makeText(this, "随机排除库已经是空的", Toast.LENGTH_SHORT).show()
            } else {
                GlassBottomSheet.showConfirm(
                    this,
                    title = "清空随机排除库？",
                    message = "将清除 ${count} 个记录，原视频不会被删除。",
                    confirmLabel = "清空",
                    danger = true
                ) {
                    settings.clearRandomHistory()
                    updateSettingsTexts()
                }
            }
        }

        orientationButton.setOnClickListener {
            vibrateClick(it)
            val values = intArrayOf(
                AppSettings.ORIENTATION_AUTO,
                AppSettings.ORIENTATION_LANDSCAPE,
                AppSettings.ORIENTATION_PORTRAIT
            )
            showSettingOptions(
                "播放方向",
                "打开视频时使用的默认屏幕方向",
                listOf(
                    SettingOption("自动", "跟随手机方向传感器"),
                    SettingOption("锁定横屏", "始终以横屏打开视频"),
                    SettingOption("锁定竖屏", "始终以竖屏打开视频")
                ),
                values.indexOf(settings.playerOrientationMode).coerceAtLeast(0)
            ) { index ->
                settings.playerOrientationMode = values[index]
            }
        }

        previewHideButton.setOnClickListener {
            vibrateClick(it)
            val values = intArrayOf(AppSettings.PREVIEW_HIDE_INSTANT, AppSettings.PREVIEW_HIDE_FAST)
            showSettingOptions(
                "缩略图松手消失",
                "完成横向拖动后预览框的收起方式",
                listOf(
                    SettingOption("立即消失", "松手后马上隐藏，画面最干净"),
                    SettingOption("快速淡出", "保留短暂视觉确认")
                ),
                values.indexOf(settings.seekPreviewDisappearMode).coerceAtLeast(0)
            ) { index ->
                settings.seekPreviewDisappearMode = values[index]
            }
        }

        playerHintButton.setOnClickListener { vibrateClick(it); settings.playerHintEnabled = !settings.playerHintEnabled; updateSettingsTexts() }

        homeSafeMarginButton.setOnClickListener {
            vibrateClick(it)
            val values = intArrayOf(14, 18, 24, 30)
            showSettingOptions(
                "首页安全边距",
                "调整首页顶部与底部的安全距离",
                listOf(
                    SettingOption("标准 · 14dp", "内容更靠近屏幕边缘"),
                    SettingOption("舒适 · 18dp", "默认推荐"),
                    SettingOption("大圆角 · 24dp", "适合圆角屏与曲面屏"),
                    SettingOption("最大 · 30dp", "留出更多触控安全空间")
                ),
                values.indexOf(settings.appSafeMarginDp).let { if (it >= 0) it else 1 }
            ) { index ->
                settings.appSafeMarginDp = values[index]
                applyHomeResponsiveLayout()
            }
        }

        videoSortButton.setOnClickListener {
            vibrateClick(it)
            showVideoSortSheet()
        }

        searchBarButton.setOnClickListener {
            vibrateClick(it)
            settings.searchBarEnabled = !settings.searchBarEnabled
            updateSettingsTexts()
            updateSearchVisibility()
            applyHomeResponsiveLayout()
            if (!settings.searchBarEnabled) clearSearchIfNeeded()
        }

        landscapeDensityButton.setOnClickListener {
            vibrateClick(it)
            val values = intArrayOf(
                AppSettings.LANDSCAPE_DENSITY_STANDARD,
                AppSettings.LANDSCAPE_DENSITY_MORE,
                AppSettings.LANDSCAPE_DENSITY_MAX
            )
            showSettingOptions(
                "横屏显示密度",
                "只影响主页和文件夹的横屏布局",
                listOf(
                    SettingOption("标准", "缩略图较大，更易查看"),
                    SettingOption("更多", "同屏显示更多内容，推荐"),
                    SettingOption("最多", "最高信息密度")
                ),
                values.indexOf(settings.landscapeDensityMode).coerceAtLeast(0)
            ) { index ->
                settings.landscapeDensityMode = values[index]
                refreshCurrentPage()
            }
        }

        folderModeButton.setOnClickListener {
            vibrateClick(it)
            val values = intArrayOf(AppSettings.FOLDER_MODE_EXPLORER, AppSettings.FOLDER_MODE_FLATTEN)
            showSettingOptions(
                "文件夹显示方式",
                "决定本地文件夹中的子目录如何展示",
                listOf(
                    SettingOption("资源管理器", "逐级进入主文件夹与副文件夹"),
                    SettingOption("全部展开", "合并显示所有子文件夹中的视频")
                ),
                values.indexOf(settings.folderBrowseMode).coerceAtLeast(0)
            ) { index ->
                settings.folderBrowseMode = values[index]
                if (settingsPanel.visibility != View.VISIBLE) refreshCurrentPage()
            }
        }

        networkUrlButton.setOnClickListener {
            vibrateClick(it)
            showNetworkAddressDialog()
        }

        favoritesOpenButton.setOnClickListener {
            vibrateClick(it)
            exitSettings()
            showFavorites()
        }

        favoritesExportButton.setOnClickListener {
            vibrateClick(it)
            exportFavorites()
        }

        favoritesClearButton.setOnClickListener {
            vibrateClick(it)
            val count = settings.favoriteCount()
            if (count == 0) {
                Toast.makeText(this, "收藏列表已经是空的", Toast.LENGTH_SHORT).show()
            } else {
                GlassBottomSheet.showConfirm(
                    this,
                    title = "清空收藏列表？",
                    message = "将移除 ${count} 个收藏记录，原视频不会被删除。",
                    confirmLabel = "清空",
                    danger = true
                ) {
                    settings.clearFavorites()
                    updateSettingsTexts()
                }
            }
        }

    }

    private fun settingAction(id: Int): TextView = settingActions.getOrPut(id) { TextView(this) }

    private fun bindSettingsScreen() {
        val (sections, quickItems) = buildSettingsCatalog(
            existing = { id, label, description, keywords, toggle, destructive ->
                val button = settingActions.getValue(id)
                val checked = if (toggle) {
                    { button.text.toString() in setOf("开启", "显示", "显示名称") }
                } else null
                SettingItem(label, description, keywords, { button.text.toString() }, checked, destructive) {
                    button.performClick()
                }
            },
            option = ::choiceSetting,
            journalItems = listOf(
                choiceSetting(PlayerOption.WATCH_HISTORY),
                choiceSetting(PlayerOption.CONTINUE_CARD),
                SettingItem("查看播放记录", "查看本机与电脑视频的观看位置。", "历史 最近 续看") { showPlaybackHistory() },
                SettingItem("清空播放记录", "不影响视频、收藏、书签和普通续播设置。", "历史 隐私", destructive = true) {
                    confirmClearHistory()
                }
            ),
            storageItems = listOf(
                SettingItem("电脑缩略图占用", "统计已保存在手机上的封面。", "空间 大小 用量", value = { thumbnailUsageText }) {
                    runThumbnailMaintenance { browserAdapter.thumbnailUsage() }
                },
                SettingItem("缩略图缓存上限", "超过上限时清理较旧的封面。", "容量 磁盘", value = {
                    "${settings.networkThumbCacheLimitGb} GB"
                }) { showThumbnailCacheLimit() },
                SettingItem("清理电脑缩略图缓存", "下次浏览会重新加载封面。", "释放空间 删除", destructive = true) {
                    confirmClearThumbnailCache()
                },
                SettingItem("清理 AI 字幕缓存", "清除已识别缓存的本地与电脑视频字幕记录。", "AI 字幕 缓存 清理", destructive = true) {
                    val count = AiSubtitleCache(applicationContext).clearAll()
                    Toast.makeText(this, if (count > 0) "已清理 $count 份 AI 字幕缓存" else "当前暂无 AI 字幕缓存", Toast.LENGTH_SHORT).show()
                }
            ),
            appearanceItems = listOf(
                SettingItem(
                    title = "界面主题风格",
                    description = "切换深邃影院暗黑、暖白液态玻璃或跟随系统。",
                    keywords = "暗黑 深色 夜间 白色 主题 外观",
                    value = { AppThemeHelper.themeLabel(settings.themeMode) }
                ) { showThemePickerSheet() }
            ),
            aiSubtitleItems = listOf(
                SettingItem(
                    title = "打开视频默认开启 AI 实时字幕",
                    description = "支持本地与电脑视频，内置中 / 英 / 日离线语音识别与翻译。",
                    keywords = "AI 字幕 实时 翻译 双语 日语 英语 中文 离线",
                    value = { if (settings.aiSubtitleEnabled) "开启" else "关闭" },
                    checked = { settings.aiSubtitleEnabled }
                ) {
                    settings.aiSubtitleEnabled = !settings.aiSubtitleEnabled
                    settingsUi.updateValues()
                },
                SettingItem(
                    title = "AI 实时字幕与三语设置",
                    description = "配置原声语言、目标翻译语言、双语排版与混合算力模式。",
                    keywords = "AI 字幕 翻译 语言 日语 英语 中文 方案C 电脑",
                    value = { AiSubtitleUiBuilder.compactSummaryBadge(settings, true) }
                ) { showSettingsAiSubtitleSheet(openStyleDirectly = false) },
                SettingItem(
                    title = "AI 字幕样式预设与自由定制",
                    description = "实时预览 6 款精选影院预设，自由微调字号、位置、描边与配色。",
                    keywords = "AI 字幕 样式 预设 字体 颜色 透明 液态玻璃 Netflix IMAX",
                    value = { AiSubtitleConfig.StylePreset.fromId(settings.aiSubtitlePreset).title }
                ) { showSettingsAiSubtitleSheet(openStyleDirectly = true) }
            )
        )
        settingsUi = SettingsScreen(this, settingsPanel, sections, quickItems, ::exitSettings)
    }

    private fun showSettingsAiSubtitleSheet(openStyleDirectly: Boolean) {
        lateinit var sheet: PlaybackToolSheet
        sheet = PlaybackToolSheet(this) {
            settingsUi.updateValues()
        }
        val callbacks = AiSubtitleUiBuilder.Callbacks(
            onToggleEnabled = {
                settings.aiSubtitleEnabled = !settings.aiSubtitleEnabled
                settingsUi.updateValues()
            },
            onConfigMutated = { settingsUi.updateValues() },
            onStyleMutated = { settingsUi.updateValues() },
            openPage = { page -> sheet.open(page) },
            replacePage = { page -> sheet.replaceCurrent(page) },
            statusProvider = {
                if (settings.aiSubtitleEnabled) "默认开启 · ${AiSubtitleConfig.engineModeLabel(settings.aiSubtitleEngineMode)}"
                else "默认关闭（可在播放页随时一键开启）"
            }
        )
        val page = if (openStyleDirectly) {
            AiSubtitleUiBuilder.buildStyleCustomizerPage(settings, callbacks)
        } else {
            AiSubtitleUiBuilder.buildControlCenterPage(settings, { settings.aiSubtitleEnabled }, callbacks)
        }
        sheet.open(page)
    }

    private fun choiceSetting(option: PlayerOption): SettingItem {
        val toggle = option in setOf(
            PlayerOption.HOLD_SPEED, PlayerOption.VERTICAL_BRIGHTNESS, PlayerOption.VERTICAL_VOLUME,
            PlayerOption.WATCH_HISTORY, PlayerOption.CONTINUE_CARD,
            PlayerOption.AMBIENT_GLOW, PlayerOption.AUTO_PIP, PlayerOption.SWIPE_DISMISS_PLAYER
        )
        val extraKeywords = if (option == PlayerOption.CONTINUE_CARD) {
            "继续观看 未播放完 未看完 续播 首页 卡片 "
        } else ""
        return SettingItem(
            option.label, option.description, keywords = extraKeywords + option.values.joinToString(" "),
            value = { option.values[settings.option(option)] },
            checked = if (toggle) { { settings.option(option) == 1 } } else null
        ) {
            if (toggle) {
                settings.setOption(option, 1 - settings.option(option))
                if (option == PlayerOption.WATCH_HISTORY || option == PlayerOption.CONTINUE_CARD) {
                    reloadContinueCard()
                    applyHomeResponsiveLayout()
                }
            } else {
                GlassBottomSheet.showChoices(
                    this,
                    title = option.label,
                    subtitle = option.description,
                    options = option.values.map { GlassBottomSheet.Option(it) },
                    selectedIndex = settings.option(option)
                ) { which ->
                    settings.setOption(option, which)
                    settingsUi.updateValues()
                    if (option == PlayerOption.HOME_EDGE) applyHomeResponsiveLayout()
                }
            }
        }
    }

    private fun showThumbnailCacheLimit() {
        val current = settings.networkThumbCacheLimitGb
        val limits = (listOf(1, 2, 5, 10, 20, 30) + current).distinct().sorted()
        GlassBottomSheet.showChoices(
            this,
            title = "缩略图缓存上限",
            subtitle = "超出容量后自动按时间清理较旧的电脑视频封面",
            options = limits.map { GlassBottomSheet.Option("$it GB") },
            selectedIndex = limits.indexOf(current)
        ) { index ->
            settings.networkThumbCacheLimitGb = limits[index]
            settingsUi.updateValues()
            runThumbnailMaintenance { browserAdapter.trimThumbnailCache() }
        }
    }

    private fun confirmClearThumbnailCache() {
        GlassBottomSheet.showConfirm(
            this,
            title = "清理电脑缩略图缓存？",
            message = "将清理手机里保存的电脑视频封面。下次浏览时会重新加载。",
            confirmLabel = "清理",
            danger = true
        ) {
            runThumbnailMaintenance(notify = true) { browserAdapter.clearThumbnailCache() }
        }
    }

    private fun runThumbnailMaintenance(notify: Boolean = false, operation: () -> PcThumbnailStorage.Usage) {
        thumbnailUsageText = "读取中…"
        settingsUi.updateValues()
        folderExecutor.execute {
            val result = runCatching(operation)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                thumbnailUsageText = result.getOrNull()?.let {
                    if (it.files == 0) "0 B" else "${TimeFormat.formatSize(it.bytes)} · ${it.files} 张"
                } ?: "读取失败"
                settingsUi.updateValues()
                if (notify && settingsPanel.visibility == View.VISIBLE) {
                    val message = if (result.getOrNull()?.files == 0) "缩略图缓存已清理" else "部分缓存未能清理"
                    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun setupSearchBox() {
        searchBox.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchClearButton.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
                if (!suppressSearchCallback) {
                    libraryMotion.cancel()
                    if (currentPage == Page.LOCAL_FOLDER || currentPage == Page.NETWORK) {
                        if (currentPage == Page.NETWORK) {
                            scheduleNetworkSearch()
                        } else {
                            applyBrowserSearchFilter(scrollToTop = true)
                        }
                    } else {
                        refreshCurrentPage()
                    }
                }
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        searchBox.setOnEditorActionListener { _, action, _ ->
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                return@setOnEditorActionListener false
            }
            WindowCompat.getInsetsController(window, searchBox).hide(WindowInsetsCompat.Type.ime())
            searchBox.clearFocus()
            true
        }
        updateSearchVisibility()
        applyHomeResponsiveLayout()
    }

    private fun updateSearchVisibility() {
        val showSearch = settings.searchBarEnabled && settingsPanel.visibility != View.VISIBLE
        searchCapsuleRow.visibility = if (showSearch) View.VISIBLE else View.GONE
        searchBox.visibility = if (showSearch) View.VISIBLE else View.GONE
        searchClearButton.visibility = if (showSearch && searchBox.text?.isNotEmpty() == true) View.VISIBLE else View.GONE
        searchBox.hint = if (currentPage == Page.NETWORK) "搜索电脑上的视频" else "搜索视频 / 相册 / 文件夹"
    }

    private fun isHomeLandscape(): Boolean {
        // 不再用 displayMetrics.widthPixels > heightPixels。
        // 小米部分机型在启动扫描/从播放器横竖屏返回时，displayMetrics 会短暂返回不稳定值，
        // 导致竖屏被误判成横屏，从而半秒后套用横屏紧凑布局。
        return resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    }

    private fun setMarginTop(view: View, dpValue: Int) {
        val lp = view.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        lp.topMargin = dp(dpValue)
        view.layoutParams = lp
    }

    private fun setViewSize(view: View, widthDp: Int, heightDp: Int) {
        val lp = view.layoutParams
        lp.width = dp(widthDp)
        lp.height = dp(heightDp)
        view.layoutParams = lp
    }

    private fun applyHomeResponsiveLayout() {
        if (!::homeHeaderRow.isInitialized) return
        val landscape = isHomeLandscape()
        val inSettings = settingsPanel.visibility == View.VISIBLE
        val extra = (settings.appSafeMarginDp - 14).coerceIn(0, 14)

        // True Edge-to-Edge Poster Wall tailored for Xiaomi 17 Pro Max 1.18mm narrow bezels:
        // Header keeps crisp 12dp optical breathing room while the media grid spans edge-to-edge!
        val chromeSide = dp(if (landscape) 14 else 12)
        val gridEdgeDp = when (settings.option(PlayerOption.HOME_EDGE)) {
            0 -> 2   // 极窄贴边（默认：紧贴超窄边）
            1 -> 6   // 微留白
            else -> 12 // 标准
        }
        val gridSide = dp(if (landscape) maxOf(gridEdgeDp, 8) else gridEdgeDp)

        val topInsetPad = homeInsets.top + dp(if (landscape) 4 else 5 + extra)
        homeTopChrome.setPadding(
            homeInsets.left + chromeSide,
            topInsetPad,
            homeInsets.right + chromeSide,
            dp(6)
        )
        videoListArea.setPadding(
            homeInsets.left + gridSide,
            0,
            homeInsets.right + gridSide,
            0
        )
        settingsPanel.setPadding(
            homeInsets.left,
            homeInsets.top + dp(4),
            homeInsets.right,
            homeInsets.bottom
        )
        statusBarScrim.layoutParams = statusBarScrim.layoutParams.apply {
            height = (homeInsets.top + dp(12)).coerceAtLeast(dp(14))
        }

        val brandSize = if (landscape) 28 else 34
        val navigation = findViewById<LinearLayout>(R.id.libraryNavigation)
        homeTopChrome.visibility = if (inSettings) View.GONE else View.VISIBLE
        statusBarScrim.visibility = if (inSettings) View.GONE else View.VISIBLE
        navigation.visibility = if (inSettings) View.GONE else View.VISIBLE
        homeHeaderRow.visibility = if (inSettings) View.GONE else View.VISIBLE
        sectionHeaderRow.visibility = if (inSettings) View.GONE else View.VISIBLE
        libraryMenuButton.visibility = if (inSettings) View.GONE else View.VISIBLE

        val configuration = resources.configuration
        appTitleText.text = when {
            inSettings -> "设置"
            configuration.screenWidthDp <= 360 ||
                (configuration.fontScale >= 1.25f && configuration.screenWidthDp < 440) -> "GPlayer"
            else -> getString(R.string.app_name)
        }
        setViewSize(brandIcon, brandSize, brandSize)
        appTitleText.textSize = if (landscape) 15.5f else 17f
        sectionTitleText.textSize = if (landscape) 20f else if (configuration.screenWidthDp < 360) 21f else 23f
        searchBox.minHeight = dp(40)
        setMarginTop(navigation, if (landscape) 4 else 8)
        setMarginTop(statusText, if (landscape) 4 else 6)
        setMarginTop(sectionHeaderRow, if (landscape) 4 else 8)
        updateContinueCardVisibility()

        val showBar = !inSettings && !homeImeVisible
        bottomNavigation.visibility = if (showBar) View.VISIBLE else View.GONE
        bottomDockScrim.visibility = if (showBar) View.VISIBLE else View.GONE
        val navHeight = if (landscape) dp(54) else dp(58)
        val navSide = if (configuration.screenWidthDp < 370) dp(12) else dp(16)
        val navBottom = if (landscape) dp(8) else dp(14)
        bottomDockScrim.layoutParams = bottomDockScrim.layoutParams.apply {
            height = homeInsets.bottom + navHeight + navBottom + dp(20)
        }
        val available = mainRoot.width.takeIf { it > 0 } ?: dp(configuration.screenWidthDp)
        val dock = nativeNavigationBounds(
            containerWidth = available,
            leftInset = homeInsets.left,
            rightInset = homeInsets.right,
            sideMargin = navSide,
            maxWidth = resources.getDimensionPixelSize(R.dimen.native_nav_max_width)
        )
        val navParams = bottomNavigation.layoutParams as FrameLayout.LayoutParams
        navParams.bottomMargin = homeInsets.bottom + navBottom
        navParams.height = navHeight
        navParams.width = dock.width
        navParams.gravity = Gravity.BOTTOM or Gravity.LEFT
        navParams.leftMargin = dock.left
        navParams.rightMargin = 0
        bottomNavigation.layoutParams = navParams

        lastBottomNavPad = homeInsets.bottom + if (showBar) navHeight + navBottom + dp(14) else dp(12)
        if (::fastScroller.isInitialized) {
            val headerBottom = if (homeTopChrome.visibility == View.VISIBLE) {
                (homeTopChrome.height + homeTopChrome.translationY).toInt().coerceAtLeast(0)
            } else 0
            fastScroller.setVerticalInsets(
                topPx = maxOf(homeInsets.top + dp(10), headerBottom + dp(4)),
                bottomPx = lastBottomNavPad
            )
        }
        if (::headerScrollController.isInitialized) {
            headerScrollController.setEnabled(!inSettings)
        }
        syncRecyclerPadding()
        sortHintText.maxWidth = dp(if (configuration.screenWidthDp < 360) 96 else 124)
        updateSectionActions()
    }

    private fun syncRecyclerPadding() {
        if (!::recycler.isInitialized || !::homeTopChrome.isInitialized) return
        val headerHeight = if (homeTopChrome.visibility == View.VISIBLE) {
            homeTopChrome.height.takeIf { it > 0 } ?: run {
                val widthMeasure = View.MeasureSpec.makeMeasureSpec(
                    mainRoot.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels,
                    View.MeasureSpec.EXACTLY
                )
                homeTopChrome.measure(widthMeasure, View.MeasureSpec.UNSPECIFIED)
                homeTopChrome.measuredHeight
            }
        } else 0
        val desiredTop = if (headerHeight > 0) headerHeight + dp(2) else 0
        val desiredBottom = lastBottomNavPad.coerceAtLeast(dp(12))
        if (recycler.paddingTop != desiredTop || recycler.paddingBottom != desiredBottom) {
            val wasAtTop = recycler.computeVerticalScrollOffset() <= dp(4)
            recycler.setPadding(0, desiredTop, 0, desiredBottom)
            if (wasAtTop && (recycler.adapter?.itemCount ?: 0) > 0) {
                recycler.scrollToPosition(0)
            }
        }
        if (::headerScrollController.isInitialized) {
            headerScrollController.syncForScrollOffset()
        }
    }

    private fun stabilizePortraitHomeLayout() {
        if (!isHomeLandscape()) {
            mainRoot.post {
                if (!isHomeLandscape()) {
                    applyHomeResponsiveLayout()
                    mainRoot.post {
                        if (!isHomeLandscape()) {
                            applyHomeResponsiveLayout()
                        }
                    }
                }
            }
        }
    }

    private fun updateSectionActions() {
        val back = findViewById<View>(R.id.backToAlbumsButton)
        val nested = currentPage == Page.ALBUM_VIDEOS ||
            (currentPage == Page.NETWORK && networkBackStack.isNotEmpty()) ||
            (currentPage == Page.LOCAL_FOLDER && localBackStack.isNotEmpty())
        back.visibility = if (nested) View.VISIBLE else View.GONE
        sortHintText.visibility = if (currentPage == Page.SCAN || currentPage == Page.PICK) View.GONE else View.VISIBLE
    }
    private fun registerBackGestureCallback() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!handleBackNavigation()) finish()
            }
        })
    }


    private fun showWelcomeNoPermission() {
        recycler.visibility = View.VISIBLE
        settingsPanel.visibility = View.GONE
        sectionTitleText.text = "欢迎使用"
        sortHintText.text = "相册排序"
        statusText.text = "点「相册」或「视频」授权读取本机视频。也可以从右上角更多菜单选择单个视频。"
        currentVideos = emptyList()
        statusText.visibility = View.VISIBLE
        recycler.adapter = videoAdapter
        recycler.layoutManager = LinearLayoutManager(this)
        videoAdapter.submitList(emptyList())
        setFastScrollerVisible(false)
        updateSearchVisibility()
        applyHomeResponsiveLayout()
    }

    private fun hasVideoPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED ||
                (Build.VERSION.SDK_INT >= 34 &&
                    ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) ==
                    PackageManager.PERMISSION_GRANTED)
        } else {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requestVideoPermission(showAlbumsAfterScan: Boolean = true, preservePage: Boolean = false) {
        showAlbumsAfterPermission = showAlbumsAfterScan
        preservePageAfterPermission = preservePage
        if (Build.VERSION.SDK_INT >= 34) {
            requestPermissions(
                arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED),
                REQUEST_VIDEO_PERMISSION
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(Manifest.permission.READ_MEDIA_VIDEO), REQUEST_VIDEO_PERMISSION)
        } else {
            requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), REQUEST_VIDEO_PERMISSION)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_VIDEO_PERMISSION) {
            if (hasVideoPermission()) {
                scanVideos(showAlbumsAfterScan = showAlbumsAfterPermission, preservePage = preservePageAfterPermission)
            } else {
                statusText.text = "未获得视频权限。你仍然可以点击“选择单个视频”播放文件。"
                statusText.visibility = View.VISIBLE
                Toast.makeText(this, "没有权限时无法扫描相册/文件夹视频", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun scanVideos(showAlbumsAfterScan: Boolean, afterScan: (() -> Unit)? = null, preservePage: Boolean = false) {
        val origin = currentPage
        val generation = ++scanGeneration
        if (preservePage) {
            scanNotice.text = "正在扫描本机视频…"
            scanNotice.visibility = View.VISIBLE
        } else {
            scanNotice.visibility = View.GONE
            sectionTitleText.text = "正在扫描"
            sortHintText.text = "读取手机相册/文件夹"
            statusText.text = "正在扫描本机视频……"
            statusText.visibility = View.VISIBLE
            settingsPanel.visibility = View.GONE
            recycler.visibility = View.VISIBLE
            updateSearchVisibility()
            applyHomeResponsiveLayout()
        }

        scanExecutor.execute {
            val result = runCatching { VideoScanner.scan(this) }
            val videos = result.getOrDefault(emptyList())
            val albumList = VideoScanner.buildAlbums(videos)
            runOnUiThread {
                if (isDestroyed || generation != scanGeneration) return@runOnUiThread
                if (preservePage) {
                    if (result.isSuccess) {
                        allVideos = videos
                        albums = applyAlbumOrder(albumList)
                        if (settingsPanel.visibility != View.VISIBLE) refreshAfterLocalRescan()
                    }
                    scanNotice.text = if (result.isSuccess) "扫描完成 · ${videos.size} 个本机视频" else "本机扫描失败，保留原片库"
                    scanNotice.postDelayed({
                        if (generation == scanGeneration) scanNotice.visibility = View.GONE
                    }, 2600L)
                    return@runOnUiThread
                }
                allVideos = videos
                albums = applyAlbumOrder(albumList)
                if (currentPage != origin || settingsPanel.visibility == View.VISIBLE) return@runOnUiThread
                if (afterScan != null) afterScan()
                else if (showAlbumsAfterScan) showAlbums()
                else showVideos(allVideos, "全部视频", videoSortHint(), Page.ALL_VIDEOS)
            }
        }
    }

    private fun refreshAfterLocalRescan() {
        val (position, offset) = currentBrowserScrollState()
        when (currentPage) {
            Page.ALBUMS -> showAlbums()
            Page.ALL_VIDEOS -> showVideos(allVideos, "全部视频", videoSortHint(), Page.ALL_VIDEOS)
            Page.ALBUM_VIDEOS -> {
                val id = currentAlbum?.bucketId ?: return
                val updated = allVideos.filter { it.bucketId == id }
                showVideos(updated, currentTitle, "${updated.size} 个视频 · ${TimeFormat.formatSize(updated.sumOf { it.sizeBytes })}", Page.ALBUM_VIDEOS)
            }
            Page.FAVORITES -> showFavorites()
            Page.RANDOM_EXCLUDED -> showRandomExclusions()
            else -> return
        }
        restoreBrowserScroll(position, offset)
    }

    private fun landscapeAlbumSpan(): Int {
        return when (settings.landscapeDensityMode) {
            AppSettings.LANDSCAPE_DENSITY_STANDARD -> 3
            AppSettings.LANDSCAPE_DENSITY_MAX -> 5
            else -> 4
        }
    }

    private fun landscapeVideoSpan(mode: Int): Int {
        val base = when (mode) {
            AppSettings.VIEW_GRID_2 -> 4
            AppSettings.VIEW_GRID_4 -> 6
            else -> 5
        }
        return when (settings.landscapeDensityMode) {
            AppSettings.LANDSCAPE_DENSITY_STANDARD -> (base - 1).coerceAtLeast(3)
            AppSettings.LANDSCAPE_DENSITY_MAX -> base + 1
            else -> base
        }
    }

    private fun openLocalFolderEntry() {
        val saved = settings.localFolderUri
        if (saved.isBlank()) {
            pickLocalFolder()
            return
        }
        try {
            val treeUri = Uri.parse(saved)
            localRootTreeUri = treeUri
            localBackStack.clear()
            val rootDoc = DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
            showLocalFolder(rootDoc, "本地文件夹", push = false)
            Toast.makeText(this, "已进入选择的手机文件夹。", Toast.LENGTH_SHORT).show()
        } catch (e: Throwable) {
            Toast.makeText(this, "文件夹授权失效，请重新选择。", Toast.LENGTH_SHORT).show()
            pickLocalFolder()
        }
    }

    private fun pickLocalFolder() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
            putExtra("android.provider.extra.SHOW_ADVANCED", true)
            putExtra("android.content.extra.SHOW_ADVANCED", true)
        }
        try {
            startActivityForResult(intent, REQUEST_PICK_FOLDER)
        } catch (e: Throwable) {
            Toast.makeText(this, "无法打开系统文件夹选择器：${e.message ?: "请检查系统文件管理器"}", Toast.LENGTH_LONG).show()
        }
    }

    private fun currentBrowserScrollState(): Pair<Int, Int> {
        val lm = recycler.layoutManager as? LinearLayoutManager ?: return RecyclerView.NO_POSITION to 0
        val pos = lm.findFirstVisibleItemPosition()
        if (pos == RecyclerView.NO_POSITION) return RecyclerView.NO_POSITION to 0
        val view = lm.findViewByPosition(pos)
        return pos to ((view?.top ?: recycler.paddingTop) - recycler.paddingTop)
    }

    private fun restoreBrowserScroll(position: Int, offset: Int) {
        if (position == RecyclerView.NO_POSITION) return
        recycler.post {
            val lm = recycler.layoutManager as? LinearLayoutManager ?: return@post
            lm.scrollToPositionWithOffset(position, offset)
        }
    }

    private fun browserSpanCount(): Int {
        if (currentPage == Page.NETWORK) {
            val configuration = resources.configuration
            val useLargerCards = configuration.screenWidthDp < 320 ||
                (configuration.fontScale >= 1.3f && configuration.screenWidthDp < 480)
            val root = !networkSearchActive && networkCurrentUrl == NETWORK_ROOT_MARKER
            if (root) return 2
            val columns = settings.option(PlayerOption.PC_COLUMNS)
            if (columns > 0) return columns + 1
            return if (useLargerCards) 2 else 3
        }
        if (isHomeLandscape()) {
            return when (settings.viewMode) {
                AppSettings.VIEW_LIST -> 1
                AppSettings.VIEW_GRID_2 -> landscapeVideoSpan(AppSettings.VIEW_GRID_2)
                AppSettings.VIEW_GRID_4 -> 4
                else -> landscapeVideoSpan(AppSettings.VIEW_GRID_3)
            }
        }
        return when (settings.viewMode) {
            AppSettings.VIEW_LIST -> 1
            AppSettings.VIEW_GRID_2 -> 2
            AppSettings.VIEW_GRID_4 -> 4
            else -> 3
        }
    }

    private fun showLocalFolder(
        folderUri: Uri,
        title: String,
        push: Boolean,
        scrollToRestore: BrowserState? = null
    ) {
        val treeUri = localRootTreeUri ?: return
        if (push) {
            localCurrentFolderUri?.let { current ->
                val (pos, offset) = currentBrowserScrollState()
                localBackStack.add(BrowserState(current.toString(), localCurrentTitle, pos, offset))
            }
        }
        val sameFolder = currentPage == Page.LOCAL_FOLDER && localCurrentFolderUri == folderUri
        localCurrentFolderUri = folderUri
        localCurrentTitle = title
        currentAlbum = null
        setSelectedTab(Page.LOCAL_FOLDER)

        if (!sameFolder || settingsPanel.visibility == View.VISIBLE) {
            showBrowserEntries(emptyList(), title, browserSortHint(), Page.LOCAL_FOLDER)
        }
        statusText.text = "正在读取文件夹…"
        statusText.visibility = View.VISIBLE
        val flatten = settings.folderBrowseMode == AppSettings.FOLDER_MODE_FLATTEN
        val generation = ++localFolderGeneration
        localFolderRequest?.cancel(true)
        localFolderRequest = folderExecutor.submit {
            val result = runCatching {
                if (flatten) {
                    val videos = mutableListOf<BrowserEntry>()
                    collectLocalVideosRecursive(treeUri, folderUri, videos, 0)
                    videos
                } else {
                    queryLocalFolderEntries(treeUri, folderUri)
                }
            }
            runOnUiThread {
                if (isDestroyed || generation != localFolderGeneration || currentPage != Page.LOCAL_FOLDER ||
                    settingsPanel.visibility == View.VISIBLE
                ) return@runOnUiThread
                result.onSuccess {
                    showBrowserEntries(sortBrowserEntries(it), title, browserSortHint(), Page.LOCAL_FOLDER)
                    scrollToRestore?.let { state -> restoreBrowserScroll(state.scrollPosition, state.scrollOffset) }
                }.onFailure {
                    showBrowserEntries(emptyList(), title, browserSortHint(), Page.LOCAL_FOLDER)
                    statusText.text = "无法读取文件夹。可以从更多菜单重新选择文件夹。"
                    statusText.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun queryLocalFolderEntries(treeUri: Uri, folderUri: Uri): List<BrowserEntry> {
        val result = mutableListOf<BrowserEntry>()
        val parentId = DocumentsContract.getDocumentId(folderUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modifiedCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

            while (!Thread.currentThread().isInterrupted && cursor.moveToNext()) {
                val docId = cursor.getString(idCol)
                val name = cursor.getString(nameCol) ?: "未命名"
                val mime = cursor.getString(mimeCol) ?: ""
                val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                val modified = if (modifiedCol >= 0 && !cursor.isNull(modifiedCol)) cursor.getLong(modifiedCol) / 1000L else 0L
                val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                val isFolder = mime == DocumentsContract.Document.MIME_TYPE_DIR
                if (isFolder || isVideoFile(name, mime)) {
                    result.add(
                        BrowserEntry(
                            uri = childUri,
                            name = name,
                            isFolder = isFolder,
                            source = BrowserEntry.SOURCE_LOCAL,
                            sizeBytes = size,
                            dateModifiedSeconds = modified,
                            thumbnailUri = if (isFolder) null else childUri
                        )
                    )
                }
            }
        } ?: throw IOException("无法列出文件夹")
        return result
    }

    private fun findFirstLocalVideoThumbnailUri(folderUri: Uri): Uri? {
        val authority = folderUri.authority ?: return null
        val treeUri = DocumentsContract.buildTreeDocumentUri(authority, DocumentsContract.getTreeDocumentId(folderUri))
        return findFirstLocalVideoThumbnailUri(treeUri, folderUri, 0)
    }

    private fun findFirstLocalVideoThumbnailUri(treeUri: Uri, folderUri: Uri, depth: Int): Uri? {
        if (depth > 3) return null
        val parentId = runCatching { DocumentsContract.getDocumentId(folderUri) }.getOrNull() ?: return null
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        val folders = mutableListOf<Uri>()
        return try {
            contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val modifiedCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                val rows = mutableListOf<Triple<Uri, Pair<String, String>, Long>>()
                while (cursor.moveToNext()) {
                    val docId = cursor.getString(idCol)
                    val name = cursor.getString(nameCol) ?: ""
                    val mime = cursor.getString(mimeCol) ?: ""
                    val modified = if (modifiedCol >= 0 && !cursor.isNull(modifiedCol)) cursor.getLong(modifiedCol) else 0L
                    val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    rows.add(Triple(childUri, name to mime, modified))
                }

                rows.sortedByDescending { it.third }.forEach { row ->
                    val childUri = row.first
                    val name = row.second.first
                    val mime = row.second.second
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        folders.add(childUri)
                    } else if (isVideoFile(name, mime)) {
                        return@use childUri
                    }
                }
                null
            } ?: null
        } catch (_: Throwable) {
            null
        } ?: folders.asSequence().mapNotNull { findFirstLocalVideoThumbnailUri(treeUri, it, depth + 1) }.firstOrNull()
    }

    private fun sortBrowserEntries(source: List<BrowserEntry>): List<BrowserEntry> {
        val folders = source.filter { it.isFolder }
        val videos = source.filter { !it.isFolder }
        if (settings.videoSortMode == AppSettings.VIDEO_SORT_GROUP_RANDOM) {
            val sortedFolders = folders.sortedWith { first, second ->
                val byName = VideoOrdering.compareNaturally(first.name, second.name)
                if (byName != 0) byName else VideoOrdering.compareNaturally(first.uri.toString(), second.uri.toString())
            }
            val shuffledVideos = VideoOrdering.groupedRandom(
                items = videos,
                listScope = browserShuffleScope(source),
                name = { it.name },
                identity = { it.remotePath.ifBlank { it.uri.toString() } },
                parentScope = { entry ->
                    if (entry.source == BrowserEntry.SOURCE_NETWORK && entry.remotePath.isNotBlank()) {
                        entry.remotePath.replace('\\', '/').substringBeforeLast('/', "")
                    } else {
                        localCurrentFolderUri?.toString().orEmpty()
                    }
                }
            )
            return sortedFolders + shuffledVideos
        }

        fun sortEntries(entries: List<BrowserEntry>): List<BrowserEntry> {
            return when (settings.videoSortMode) {
                AppSettings.VIDEO_SORT_NAME -> entries.sortedWith { first, second ->
                    val byName = VideoOrdering.compareNaturally(first.name, second.name)
                    if (byName != 0) byName else VideoOrdering.compareNaturally(first.displayPath, second.displayPath)
                }
                AppSettings.VIDEO_SORT_NAME_DESC -> entries.sortedWith { first, second ->
                    val byName = VideoOrdering.compareNaturally(second.name, first.name)
                    if (byName != 0) byName else VideoOrdering.compareNaturally(first.displayPath, second.displayPath)
                }
                AppSettings.VIDEO_SORT_DURATION -> entries.sortedWith { first, second ->
                    VideoOrdering.compareNaturally(first.name, second.name)
                }
                AppSettings.VIDEO_SORT_DURATION_ASC -> entries.sortedWith { first, second ->
                    VideoOrdering.compareNaturally(second.name, first.name)
                }
                AppSettings.VIDEO_SORT_SIZE -> entries.sortedWith(
                    compareByDescending<BrowserEntry> { it.sizeBytes }.thenBy { it.name.lowercase() }
                )
                AppSettings.VIDEO_SORT_SIZE_ASC -> entries.sortedWith(
                    compareBy<BrowserEntry> { it.sizeBytes }.thenBy { it.name.lowercase() }
                )
                AppSettings.VIDEO_SORT_OLDEST -> entries.sortedWith(
                    compareBy<BrowserEntry> { it.dateModifiedSeconds }.thenBy { it.name.lowercase() }
                )
                AppSettings.VIDEO_SORT_PATH -> entries.sortedWith { first, second ->
                    val byPath = VideoOrdering.compareNaturally(first.displayPath, second.displayPath)
                    if (byPath != 0) byPath else VideoOrdering.compareNaturally(first.name, second.name)
                }
                AppSettings.VIDEO_SORT_PATH_DESC -> entries.sortedWith { first, second ->
                    val byPath = VideoOrdering.compareNaturally(second.displayPath, first.displayPath)
                    if (byPath != 0) byPath else VideoOrdering.compareNaturally(second.name, first.name)
                }
                AppSettings.VIDEO_SORT_TYPE -> entries.sortedWith(
                    compareBy<BrowserEntry> { fileExtension(it.name) }.thenBy { it.name.lowercase() }
                )
                AppSettings.VIDEO_SORT_TYPE_DESC -> entries.sortedWith(
                    compareByDescending<BrowserEntry> { fileExtension(it.name) }.thenByDescending { it.name.lowercase() }
                )
                else -> entries.sortedWith(
                    compareByDescending<BrowserEntry> { it.dateModifiedSeconds }.thenBy { it.name.lowercase() }
                )
            }
        }
        // Keep the explorer structure intact: folders first, then playable files.
        return sortEntries(folders) + sortEntries(videos)
    }

    private fun browserShuffleScope(source: List<BrowserEntry>): String {
        val fileIds = source.asSequence()
            .filterNot { it.isFolder }
            .map { if (it.source == BrowserEntry.SOURCE_NETWORK) it.remotePath.ifBlank { it.uri.toString() } else it.uri.toString() }
            .sorted()
            .joinToString("\u001f")
        val signature = fileIds.hashCode()
        return if (source.firstOrNull()?.source == BrowserEntry.SOURCE_LOCAL) {
            "local:${localCurrentFolderUri?.toString().orEmpty()}:$signature"
        } else {
            "network:${networkCurrentTitle}:$signature"
        }
    }

    private fun browserSortHint(): String = "文件夹 / 视频 · ${SortPolicy.videoLongHint(settings.videoSortMode)}"

    private fun fileExtension(name: String): String {
        val dot = name.lastIndexOf('.')
        return if (dot >= 0 && dot < name.lastIndex) name.substring(dot + 1).lowercase() else ""
    }

    private fun collectLocalVideosRecursive(treeUri: Uri, folderUri: Uri, out: MutableList<BrowserEntry>, depth: Int) {
        if (depth > 12) return
        for (entry in queryLocalFolderEntries(treeUri, folderUri)) {
            if (out.size >= 20_000 || Thread.currentThread().isInterrupted) return
            if (entry.isFolder) {
                try {
                    collectLocalVideosRecursive(treeUri, entry.uri, out, depth + 1)
                } catch (_: SecurityException) {
                    // A child document can have different access from the selected folder.
                } catch (_: IOException) {
                    // Keep results from readable folders.
                }
            } else {
                out.add(entry)
            }
        }
    }

    private fun openNetworkLibraryHome(scrollToRestore: BrowserState? = null) {
        cancelNetworkSearch()
        // A local-library query must not silently filter the PC roots. The PC search is
        // explicit and will be scheduled again when the user types in this page.
        if (::searchBox.isInitialized && searchBox.text?.isNotEmpty() == true) {
            suppressSearchCallback = true
            searchBox.setText("")
            suppressSearchCallback = false
        }
        val requestGeneration = ++networkFolderRequestGeneration
        updateSettingsTexts()
        networkBackStack.clear()
        networkCurrentUrl = NETWORK_ROOT_MARKER
        networkCurrentTitle = "电脑视频"
        networkBrowseEntries = emptyList()
        currentAlbum = null
        setSelectedTab(Page.NETWORK)
        settingsPanel.visibility = View.GONE
        updateMultiSelectBar()
        recycler.visibility = View.VISIBLE
        updateSearchVisibility()
        applyHomeResponsiveLayout()
        sectionTitleText.text = networkCurrentTitle
        sortHintText.text = "GPlayer 电脑端服务"
        showBrowserEntries(emptyList(), networkCurrentTitle, "GPlayer 电脑端服务", Page.NETWORK)
        statusText.visibility = View.VISIBLE
        statusText.text = if (settings.networkAutoConnect) {
            "正在查找同一局域网里的电脑…"
        } else {
            "正在连接电脑视频服务…"
        }
        setFastScrollerVisible(false)

        scanExecutor.execute {
            val result = runCatching { fetchNetworkRoots() }
            runOnUiThread {
                if (isDestroyed || requestGeneration != networkFolderRequestGeneration ||
                    currentPage != Page.NETWORK || settingsPanel.visibility == View.VISIBLE
                ) return@runOnUiThread
                result.onSuccess { response ->
                    rememberNetworkConnection(response)
                    updateSettingsTexts()
                    val entries = sortBrowserEntries(response.value.mapNotNull { it.toBrowserEntry() })
                    if (networkSearchActive) {
                        networkBrowseEntries = entries
                        scheduleNetworkSearch()
                        return@runOnUiThread
                    }
                    showBrowserEntries(entries, networkCurrentTitle, "GPlayer 电脑端服务", Page.NETWORK)
                    scrollToRestore?.let { restoreBrowserScroll(it.scrollPosition, it.scrollOffset) }
                    statusText.visibility = View.VISIBLE
                    statusText.text = if (entries.isEmpty()) {
                        "电脑端没有返回可用目录。请确认 GPlayer 电脑视频服务正在运行。"
                    } else {
                        "已连接 ${response.computer?.name ?: displayNetworkServer(response.serverUrl)}"
                    }
                }.onFailure { error ->
                    showBrowserEntries(emptyList(), networkCurrentTitle, "GPlayer 电脑端服务", Page.NETWORK)
                    statusText.visibility = View.VISIBLE
                    if (error is ComputerSelectionRequired) {
                        statusText.text = "发现多台电脑，请选择一台。"
                        GlassBottomSheet.showChoices(
                            this,
                            title = "选择要连接的电脑",
                            subtitle = "自动发现同一局域网中正在运行的 GPlayer 服务",
                            options = error.computers.map {
                                GlassBottomSheet.Option(it.name, displayNetworkServer(it.url))
                            }
                        ) { index ->
                            settings.pairedComputer = error.computers[index]
                            openNetworkLibraryHome()
                        }
                    } else {
                        statusText.text = error.message ?: "连接电脑视频服务失败"
                    }
                }
            }
        }
    }

    private fun showNetworkAddressDialog() {
        GlassBottomSheet.showInput(
            this,
            title = "电脑视频连接",
            message = "自动发现会记住你选择的电脑。也可以在下方每行填写一个地址，使用手动连接。",
            initialValue = settings.manualNetworkServerUrls.joinToString("\n"),
            hint = "每行一个地址，例如\nhttp://192.168.31.20:8787/",
            confirmLabel = "手动连接",
            multiline = true,
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_VARIATION_URI or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE,
            neutralAction = "重新找电脑" to {
                settings.pairedComputer = null
                settings.networkAutoConnect = true
                openNetworkLibraryHome()
            }
        ) { raw ->
            val addresses = raw
                .split(Regex("[\\r\\n,;]+"))
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .map { PcMediaServerClient.normalizeServerUrl(it) }
                .distinct()
            if (addresses.isEmpty()) {
                Toast.makeText(this, "地址不能为空", Toast.LENGTH_SHORT).show()
            } else {
                settings.saveNetworkServerUrls(addresses)
                settings.pairedComputer = null
                settings.networkAutoConnect = false
                updateSettingsTexts()
                openNetworkLibraryHome()
            }
        }
    }

    private fun showNetworkFolder(
        url: String,
        title: String,
        push: Boolean,
        canonicalPath: String? = null,
        scrollToRestore: BrowserState? = null
    ) {
        cancelNetworkSearch()
        val requestedUrl = url.trim()
        if (requestedUrl.isBlank()) {
            openNetworkLibraryHome()
            return
        }
        if (push && networkCurrentUrl.isNotBlank()) {
            val (position, offset) = currentBrowserScrollState()
            networkBackStack.add(BrowserState(networkCurrentUrl, networkCurrentTitle, position, offset))
        }
        val requestGeneration = ++networkFolderRequestGeneration
        val sameFolder = currentPage == Page.NETWORK && networkCurrentUrl == requestedUrl
        networkCurrentUrl = requestedUrl
        networkCurrentTitle = title
        currentAlbum = null
        setSelectedTab(Page.NETWORK)
        settingsPanel.visibility = View.GONE
        updateMultiSelectBar()
        recycler.visibility = View.VISIBLE
        if (!sameFolder) showBrowserEntries(emptyList(), title, "GPlayer 电脑端服务", Page.NETWORK)
        updateSearchVisibility()
        applyHomeResponsiveLayout()
        sectionTitleText.text = title
        sortHintText.text = "GPlayer 电脑端服务"
        statusText.visibility = View.VISIBLE
        statusText.text = "正在读取电脑端目录..."
        setFastScrollerVisible(false)

        scanExecutor.execute {
            // Capture the URL. Using the mutable current URL from this worker allowed a
            // fast second tap/refresh to make a response render into the wrong folder.
            val result = runCatching { fetchNetworkEntries(requestedUrl, canonicalPath) }
            runOnUiThread {
                if (isDestroyed || requestGeneration != networkFolderRequestGeneration ||
                    currentPage != Page.NETWORK || settingsPanel.visibility == View.VISIBLE
                ) return@runOnUiThread
                result.onSuccess { response ->
                    networkCurrentUrl = PcMediaServerClient.rebaseUrl(requestedUrl, response.serverUrl)
                    rememberNetworkConnection(response)
                    updateSettingsTexts()
                    showBrowserEntries(
                        sortBrowserEntries(response.value),
                        title,
                        "GPlayer 电脑端服务",
                        Page.NETWORK
                    )
                    scrollToRestore?.let { restoreBrowserScroll(it.scrollPosition, it.scrollOffset) }
                    statusText.visibility = View.VISIBLE
                    statusText.text = if (response.value.isEmpty()) {
                        "当前目录没有视频或子文件夹。请检查电脑端目录内容。"
                    } else {
                        "已连接 · ${response.computer?.name ?: displayNetworkServer(response.serverUrl)}"
                    }
                }.onFailure { error ->
                    showBrowserEntries(emptyList(), title, "GPlayer 电脑端服务", Page.NETWORK)
                    statusText.text = "读取电脑端目录失败：${error.message ?: "网络错误"}"
                    statusText.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun scheduleNetworkSearch() {
        pendingNetworkSearch?.let { uiHandler.removeCallbacks(it) }
        pendingNetworkSearch = null
        val query = searchQuery()
        val generation = ++networkSearchGeneration
        if (query.isBlank()) {
            networkSearchActive = false
            showBrowserEntries(
                networkBrowseEntries,
                networkCurrentTitle,
                "GPlayer 电脑端服务",
                Page.NETWORK
            )
            statusText.visibility = View.VISIBLE
            statusText.text = if (networkBrowseEntries.isEmpty()) {
                "电脑端目录为空，请先刷新电脑视频。"
            } else {
                "电脑端目录。"
            }
            return
        }

        networkSearchActive = true
        statusText.visibility = View.VISIBLE
        statusText.text = "正在电脑端搜索“$query”…"
        val request = Runnable {
            pendingNetworkSearch = null
            if (generation != networkSearchGeneration || currentPage != Page.NETWORK) return@Runnable
            scanExecutor.execute {
                val result = runCatching { fetchNetworkSearch(query) }
                runOnUiThread {
                    if (isDestroyed || generation != networkSearchGeneration || currentPage != Page.NETWORK ||
                        searchQuery() != query || settingsPanel.visibility == View.VISIBLE
                    ) return@runOnUiThread
                    result.onSuccess { response ->
                        rememberNetworkConnection(response)
                        updateSettingsTexts()
                        val entries = sortBrowserEntries(response.value)
                        networkSearchActive = true
                        showBrowserEntries(entries, "电脑搜索", "GPlayer 电脑端服务", Page.NETWORK)
                        statusText.visibility = View.VISIBLE
                        statusText.text = if (entries.isEmpty()) {
                            "电脑端没有找到名称包含“$query”的视频。"
                        } else {
                            "电脑端搜索到 ${entries.size} 个视频。点击即可播放。"
                        }
                    }.onFailure { error ->
                        showBrowserEntries(emptyList(), "电脑搜索", "GPlayer 电脑端服务", Page.NETWORK)
                        statusText.visibility = View.VISIBLE
                        statusText.text = "电脑端搜索失败：${error.message ?: "网络错误"}"
                    }
                }
            }
        }
        pendingNetworkSearch = request
        uiHandler.postDelayed(request, 280L)
    }

    private fun cancelNetworkSearch() {
        pendingNetworkSearch?.let { uiHandler.removeCallbacks(it) }
        pendingNetworkSearch = null
        networkSearchGeneration++
        networkSearchActive = false
    }

    private fun fetchNetworkEntries(listUrl: String, canonicalPath: String? = null): NetworkFetch<List<BrowserEntry>> {
        // Always rebuild nested requests from the decoded canonical path for each candidate
        // address. Reusing a Uri that came from JSON can otherwise double-encode a Chinese
        // folder name or leave a stale host after Wi-Fi changes.
        val path = canonicalPath?.trim()?.takeIf { it.isNotBlank() }
            ?: PcMediaServerClient.pathFromListUrl(listUrl)
        return fetchWithNetworkFallback { serverUrl ->
            val requestUrl = path?.let { PcMediaServerClient.listUrlFor(serverUrl, it) }
                ?: PcMediaServerClient.rebaseUrl(listUrl, serverUrl)
            PcMediaServerClient(serverUrl)
                .fetchEntries(requestUrl)
                .mapNotNull { it.toBrowserEntry() }
        }
    }

    private fun fetchNetworkSearch(query: String): NetworkFetch<List<BrowserEntry>> {
        return fetchWithNetworkFallback { serverUrl ->
            PcMediaServerClient(serverUrl)
                .searchEntries(query)
                .mapNotNull { it.toBrowserEntry() }
        }
    }

    private fun fetchNetworkRoots(): NetworkFetch<List<PcMediaServerClient.RemoteEntry>> {
        return fetchWithNetworkFallback(allowSelection = true) { serverUrl ->
            PcMediaServerClient(serverUrl).fetchRoots()
        }
    }

    private fun rememberNetworkConnection(response: NetworkFetch<*>) {
        if (response.computer != null) settings.pairedComputer = response.computer
        else settings.markNetworkServerUrlSuccess(response.serverUrl)
    }

    private fun <T> fetchWithNetworkFallback(
        allowSelection: Boolean = false,
        request: (String) -> T
    ): NetworkFetch<T> {
        val paired = settings.pairedComputer
        val manualAddresses = settings.manualNetworkServerUrls
        if (settings.networkAutoConnect && (paired != null || allowSelection)) {
            var lastConnectionError: IOException? = null
            // When the cached address works this avoids sending any broadcast.
            if (paired != null) {
                try {
                    val computer = PcMediaServerClient(paired.url).identifyComputer(paired.id)
                    return NetworkFetch(computer.url, request(computer.url), computer)
                } catch (error: IOException) {
                    lastConnectionError = error
                }
            }
            val computers = runCatching { PcLanDiscovery.find(this) }.getOrDefault(emptyList())
                .filter { paired == null || it.id == paired.id }
                .mapNotNull { reply ->
                    runCatching { PcMediaServerClient(reply.url).identifyComputer(reply.id) }.getOrNull()
                }
                .sortedBy { manualAddresses.indexOf(it.url).takeIf { index -> index >= 0 } ?: Int.MAX_VALUE }
            val unique = computers.distinctBy { it.id }
            val preferred = unique.firstOrNull { it.url in manualAddresses }
            if (preferred == null && unique.size > 1 && allowSelection) {
                throw ComputerSelectionRequired(unique.sortedBy { it.name })
            }
            for (computer in computers.filter { preferred == null || it.id == preferred.id }) {
                try {
                    return NetworkFetch(computer.url, request(computer.url), computer)
                } catch (error: IOException) {
                    if (paired == null) throw error
                    lastConnectionError = error
                }
            }
            if (paired != null) {
                // A saved manual address can still work on Wi-Fi that blocks broadcasts.
                for (address in manualAddresses.filterNot { it == paired.url }) {
                    val computer = runCatching {
                        PcMediaServerClient(address).identifyComputer(paired.id)
                    }.getOrNull() ?: continue
                    return NetworkFetch(computer.url, request(computer.url), computer)
                }
                throw IOException("无法访问「${paired.name}」。请确认电脑服务已启动且手机在同一 Wi‑Fi。长按「电脑视频」可重新找电脑。", lastConnectionError)
            }
        }
        if (manualAddresses.isEmpty()) {
            throw IOException("同一局域网里未找到 GPlayer 电脑。请启动新版电脑端服务。长按「电脑视频」可使用手动地址。")
        }
        var lastError: Exception? = null
        for (attempt in 0..settings.networkRetryCount) {
            for (serverUrl in manualAddresses) {
                try {
                    return NetworkFetch(serverUrl, request(serverUrl))
                } catch (error: Exception) {
                    lastError = error
                }
            }
            if (attempt < settings.networkRetryCount) {
                try {
                    Thread.sleep(280L)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
            }
        }
        throw IOException("电脑视频连接失败。请确认电脑服务正在运行，或长按「电脑视频」重新查找。", lastError)
    }

    private fun displayNetworkServer(serverUrl: String): String {
        return serverUrl.removePrefix("http://")
            .removePrefix("https://")
            .removeSuffix("/")
    }

    private fun PcMediaServerClient.RemoteEntry.toBrowserEntry(): BrowserEntry? {
        val targetUrl = if (isFolder) listUrl else mediaUrl
        if (targetUrl.isBlank()) return null
        val thumbnail = thumbnailUrl.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching {
                Uri.parse(raw).buildUpon()
                    .apply {
                        // Folder thumbnails used to have an address-only cache key and could
                        // remain black after the PC regenerated them. Include the canonical
                        // path and metadata for every entry so stale images are invalidated.
                        appendQueryParameter(
                            "v",
                            "${if (isFolder) "folder" else "video"}-${path.hashCode()}-$sizeBytes-$dateModifiedSeconds"
                        )
                    }
                    .build()
            }.getOrNull()
        }
        return BrowserEntry(
            uri = Uri.parse(targetUrl),
            name = name,
            isFolder = isFolder,
            source = BrowserEntry.SOURCE_NETWORK,
            sizeBytes = sizeBytes,
            dateModifiedSeconds = dateModifiedSeconds,
            displayPath = location,
            thumbnailUri = thumbnail,
            remotePath = path
        )
    }

    private fun showBrowserEntries(entries: List<BrowserEntry>, title: String, hint: String, page: Page) {
        val preserveScroll = currentPage == page && currentTitle == title && recycler.adapter === browserAdapter
        val previousScroll = if (preserveScroll) currentBrowserScrollState() else RecyclerView.NO_POSITION to 0
        if (page == Page.NETWORK && !networkSearchActive) {
            networkBrowseEntries = entries
        }
        baseBrowserEntries = entries
        currentPage = page
        currentTitle = title
        currentHint = hint
        // Set the destination page before filtering. This matters when a folder is opened
        // from another page while the search field still contains a local-library query.
        val displayEntries = filterBrowserEntries(entries)
        currentBrowserEntries = displayEntries
        currentVideos = displayEntries.filter { !it.isFolder }.map { it.toVideoItem(title) }
        baseVideos = currentVideos

        settingsPanel.visibility = View.GONE
        updateMultiSelectBar()
        recycler.visibility = View.VISIBLE
        updateSearchVisibility()
        applyHomeResponsiveLayout()
        sectionTitleText.text = title
        updateSectionCount(displayEntries.size)
        sortHintText.text = "排序 · ${videoSortLabel()}"
        statusText.visibility = View.GONE
        val browserSpan = browserSpanCount()
        val currentLm = recycler.layoutManager
        if (browserSpan <= 1) {
            if (currentLm == null || currentLm is GridLayoutManager) {
                recycler.layoutManager = LinearLayoutManager(this)
            }
        } else if (currentLm !is GridLayoutManager || currentLm.spanCount != browserSpan) {
            recycler.layoutManager = GridLayoutManager(this, browserSpan)
        }
        if (recycler.adapter !== browserAdapter) {
            recycler.adapter = browserAdapter
        }
        browserAdapter.submitList(displayEntries)
        if (displayEntries.isEmpty() && page == Page.LOCAL_FOLDER) {
            statusText.text = if (searchQuery().isBlank()) "当前文件夹没有视频或子文件夹。" else "没有匹配的文件夹或视频。"
            statusText.visibility = View.VISIBLE
        }
        if (preserveScroll && previousScroll.first != RecyclerView.NO_POSITION) {
            restoreBrowserScroll(previousScroll.first, previousScroll.second)
        } else {
            recycler.post {
                recycler.stopScroll()
                recycler.scrollToPosition(0)
            }
        }
        setFastScrollerVisible(true)
        stabilizePortraitHomeLayout()
    }

    private fun applyBrowserSearchFilter(scrollToTop: Boolean) {
        if (recycler.adapter !== browserAdapter) return
        if (currentPage == Page.NETWORK) {
            cancelNetworkSearch()
            networkSearchActive = false
            showBrowserEntries(
                networkBrowseEntries,
                networkCurrentTitle,
                "GPlayer 电脑端服务",
                Page.NETWORK
            )
            if (scrollToTop) recycler.post { recycler.scrollToPosition(0) }
            return
        }
        val displayEntries = filterBrowserEntries(baseBrowserEntries)
        currentBrowserEntries = displayEntries
        currentVideos = displayEntries.filter { !it.isFolder }.map { it.toVideoItem(currentTitle) }
        baseVideos = currentVideos
        browserAdapter.submitList(displayEntries)
        statusText.text = "没有匹配的文件夹或视频。"
        statusText.visibility = if (displayEntries.isEmpty()) View.VISIBLE else View.GONE
        if (scrollToTop) recycler.post { recycler.scrollToPosition(0) }
    }

    private fun filterBrowserEntries(source: List<BrowserEntry>): List<BrowserEntry> {
        val query = searchQuery()
        // The computer page has its own recursive server-side search. A query left over
        // from the local library must never hide a normal PC folder after entering it.
        if (query.isEmpty() || currentPage == Page.NETWORK) return source
        return source.filter {
            it.name.contains(query, ignoreCase = true) ||
                it.displayPath.contains(query, ignoreCase = true)
        }
    }

    private fun handleBrowserEntryClick(entry: BrowserEntry, position: Int, sourceCard: View? = null) {
        if (entry.isFolder) {
            headerScrollController.resetExpanded(animate = true)
            if (entry.source == BrowserEntry.SOURCE_LOCAL) {
                libraryMotion.enterFolderDepth(
                    forward = true,
                    enabled = settings.uiAnimationEnabled,
                    sourceCard = sourceCard
                ) {
                    showLocalFolder(entry.uri, entry.name, push = true)
                }
            } else {
                val serverUrl = PcMediaServerClient.serverBaseUrlFor(entry.uri.toString())
                    ?: settings.networkServerUrls.firstOrNull()
                    ?: AppSettings.DEFAULT_NETWORK_SERVER_URL
                val folderUrl = if (entry.remotePath.isNotBlank()) {
                    PcMediaServerClient.listUrlFor(serverUrl, entry.remotePath)
                } else {
                    entry.uri.toString()
                }
                libraryMotion.enterFolderDepth(
                    forward = true,
                    enabled = settings.uiAnimationEnabled,
                    sourceCard = sourceCard
                ) {
                    showNetworkFolder(
                        folderUrl,
                        entry.name,
                        push = true,
                        canonicalPath = entry.remotePath.takeIf { it.isNotBlank() }
                    )
                }
            }
        } else {
            val videos = currentBrowserEntries.filter { !it.isFolder }.map { it.toVideoItem(currentTitle) }
            val index = videos.indexOfFirst { it.uri == entry.uri }.takeIf { it >= 0 } ?: 0
            currentVideos = videos
            val item = videos.getOrNull(index) ?: entry.toVideoItem(currentTitle)
            openPlayer(item, index)
        }
    }

    private fun showPcVideoCardOptions(entry: BrowserEntry) {
        val selectedLines = settings.pcNameLinesOverride(entry) ?: 0
        val uriStr = entry.uri.toString()
        val isFav = settings.isFavorite(uriStr)
        val badges = buildList {
            add("电脑共享")
            if (entry.sizeBytes > 0L) add(TimeFormat.formatSize(entry.sizeBytes))
            if (entry.dateModifiedSeconds > 0L) add(TimeFormat.formatDate(entry.dateModifiedSeconds))
            if (isFav) add("已收藏")
        }
        val cachedBmp = browserAdapter.peekCachedThumbnail(entry)
        val quickTiles = listOf(
            GlassBottomSheet.QuickTile(
                iconRes = R.drawable.ic_play_small,
                label = "立即播放",
                tintColor = GlassBottomSheet.TINT_AMBER,
                accent = true
            ) {
                val videos = currentBrowserEntries.filter { !it.isFolder }.map { it.toVideoItem(currentTitle) }
                val index = videos.indexOfFirst { it.uri == entry.uri }.takeIf { it >= 0 } ?: 0
                currentVideos = videos
                openPlayer(videos.getOrNull(index) ?: entry.toVideoItem(currentTitle), index)
            },
            GlassBottomSheet.QuickTile(
                iconRes = if (isFav) R.drawable.ic_favorite_filled else R.drawable.ic_favorite_outline,
                label = if (isFav) "已收藏" else "加入收藏",
                tintColor = GlassBottomSheet.TINT_ROSE,
                accent = isFav
            ) {
                if (isFav) settings.removeFavorite(uriStr) else settings.addFavorite(uriStr)
                Toast.makeText(this, if (isFav) "已取消收藏" else "已加入收藏", Toast.LENGTH_SHORT).show()
            },
            GlassBottomSheet.QuickTile(
                iconRes = R.drawable.ic_native_share,
                label = "复制文件名",
                tintColor = GlassBottomSheet.TINT_CYAN
            ) {
                val clipboard = getSystemService(android.content.ClipboardManager::class.java)
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("视频文件名", entry.name))
                if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, "文件名已复制", Toast.LENGTH_SHORT).show()
            }
        )
        val linePills = listOf("跟随全局", "1 行", "2 行", "3 行").mapIndexed { idx, label ->
            GlassBottomSheet.InlinePill(
                label = label,
                selected = selectedLines == idx
            ) {
                settings.setPcNameLinesOverride(entry, idx.takeIf { it > 0 })
                browserAdapter.refreshCard(entry)
            }
        }
        GlassBottomSheet.showBentoMenu(
            this,
            GlassBottomSheet.BentoMenuSpec(
                mediaHeader = GlassBottomSheet.MediaHeader(
                    coverBitmap = cachedBmp,
                    title = entry.name,
                    badges = badges,
                    subtitle = entry.displayPath.ifBlank { entry.remotePath }
                ),
                quickTiles = quickTiles,
                inlinePillsLabel = "卡片标题显示行数",
                inlinePills = linePills
            )
        )
    }

    private fun BrowserEntry.toVideoItem(bucket: String): VideoItem {
        return VideoItem(
            id = abs(uri.toString().hashCode()).toLong(),
            uri = uri,
            name = name,
            durationMs = 0L,
            sizeBytes = sizeBytes,
            dateModifiedSeconds = dateModifiedSeconds,
            bucketId = bucket,
            bucketName = bucket,
            relativePath = displayPath.ifBlank { bucket }
        )
    }

    private fun isVideoFile(name: String, mime: String): Boolean {
        if (mime.startsWith("video/", ignoreCase = true)) return true
        val lower = name.lowercase()
        return listOf(
            ".mp4", ".mkv", ".mov", ".avi", ".webm", ".m4v", ".ts", ".m2ts", ".mts",
            ".flv", ".wmv", ".asf", ".rm", ".rmvb", ".vob", ".mpg", ".mpeg", ".mpe",
            ".ogv", ".mxf", ".divx", ".3gp", ".3g2", ".hevc", ".264", ".265"
        ).any { lower.endsWith(it) }
    }

    private fun showAlbums() {
        currentAlbum = null
        baseVideos = emptyList()
        currentVideos = emptyList()
        currentPage = Page.ALBUMS
        currentTitle = "相册文件夹"
        currentHint = albumSortHint()
        setSelectedTab(Page.ALBUMS)
        settingsPanel.visibility = View.GONE
        updateMultiSelectBar()
        recycler.visibility = View.VISIBLE
        updateSearchVisibility()
        applyHomeResponsiveLayout()
        sectionTitleText.text = currentTitle
        sortHintText.text = "排序 · ${albumSortLabel()}"

        val displayAlbums = filterAlbums(albums)
        updateSectionCount(displayAlbums.size)
        statusText.text = if (searchQuery().isBlank()) "暂无相册。可从更多菜单重新扫描视频。"
            else "没有匹配的相册。"

        val targetSpan = if (isHomeLandscape()) landscapeAlbumSpan() else 2
        val currentGrid = recycler.layoutManager as? GridLayoutManager
        if (currentGrid == null || currentGrid.spanCount != targetSpan) {
            recycler.layoutManager = GridLayoutManager(this, targetSpan)
        }
        if (recycler.adapter !== albumAdapter) {
            recycler.adapter = albumAdapter
        }
        albumAdapter.submitList(displayAlbums)
        setFastScrollerVisible(true)
        statusText.visibility = if (displayAlbums.isEmpty()) View.VISIBLE else View.GONE
        stabilizePortraitHomeLayout()
        restoreAlbumScrollIfNeeded()
        recycler.post {
            if (::headerScrollController.isInitialized) headerScrollController.syncForScrollOffset()
            bottomNavigation.refreshBackdrop()
            liveFrostedHeader?.markDirty()
        }
    }

    private fun rememberAlbumScrollPosition() {
        val lm = recycler.layoutManager as? GridLayoutManager ?: return
        val first = lm.findFirstVisibleItemPosition()
        if (first == RecyclerView.NO_POSITION) return
        val view = lm.findViewByPosition(first)
        albumScrollPositionBeforeOpen = first
        albumScrollOffsetBeforeOpen = view?.top?.minus(recycler.paddingTop) ?: 0
        shouldRestoreAlbumScroll = true
    }

    private fun restoreAlbumScrollIfNeeded() {
        if (!shouldRestoreAlbumScroll || albumScrollPositionBeforeOpen == RecyclerView.NO_POSITION) return
        shouldRestoreAlbumScroll = false
        val lm = recycler.layoutManager as? GridLayoutManager ?: return
        if (albumAdapter.itemCount > 0) lm.scrollToPositionWithOffset(
            albumScrollPositionBeforeOpen.coerceAtMost(albumAdapter.itemCount - 1), albumScrollOffsetBeforeOpen)
    }

    private fun openAlbum(album: VideoAlbum, sourceCard: View? = null) {
        if (currentPage == Page.ALBUMS) rememberAlbumScrollPosition()
        val activeQuery = searchQuery()
        searchReturnState = if (activeQuery.isNotEmpty()) {
            val (position, offset) = currentBrowserScrollState()
            SearchReturnState(currentPage, activeQuery, position, offset)
        } else {
            null
        }
        currentAlbum = album
        val videos = allVideos.filter { it.bucketId == album.bucketId }
        clearSearchIfNeeded()
        headerScrollController.resetExpanded(animate = true)
        libraryMotion.expandFromCard(sourceCard = sourceCard, enabled = settings.uiAnimationEnabled) {
            showVideos(videos, album.name, "${videos.size} 个视频 · ${TimeFormat.formatSize(videos.sumOf { it.sizeBytes })}", Page.ALBUM_VIDEOS)
            animateSectionHeaderSwap()
        }
    }

    private fun showVideos(videos: List<VideoItem>, title: String, hint: String, page: Page = Page.ALBUM_VIDEOS) {
        baseVideos = sortVideos(videos)
        currentPage = page
        currentTitle = title
        currentHint = hint
        if (page == Page.ALBUM_VIDEOS) {
            setSelectedTab(Page.ALBUMS)
        } else if (page == Page.ALL_VIDEOS) {
            currentAlbum = null
            setSelectedTab(Page.ALL_VIDEOS)
        } else if (page == Page.FAVORITES) {
            currentAlbum = null
            setSelectedTab(Page.FAVORITES)
        } else if (page == Page.RANDOM_EXCLUDED) {
            currentAlbum = null
            setSelectedTab(Page.RANDOM_EXCLUDED)
        }
        settingsPanel.visibility = View.GONE
        updateMultiSelectBar()
        recycler.visibility = View.VISIBLE
        updateSearchVisibility()
        applyHomeResponsiveLayout()
        sectionTitleText.text = title
        sortHintText.text = "排序 · ${videoSortLabel()}"

        val display = filterVideos(baseVideos)
        currentVideos = display
        updateSectionCount(display.size)
        statusText.text = if (searchQuery().isBlank()) "暂无视频。" else "没有匹配的视频。"
        statusText.visibility = if (display.isEmpty()) View.VISIBLE else View.GONE
        val landscape = isHomeLandscape()
        val effectiveViewMode = if (landscape && settings.viewMode == AppSettings.VIEW_LIST) {
            AppSettings.VIEW_GRID_3
        } else {
            settings.viewMode
        }
        videoAdapter.viewMode = effectiveViewMode
        val desiredSpan = when {
            landscape && effectiveViewMode == AppSettings.VIEW_GRID_2 -> landscapeVideoSpan(effectiveViewMode)
            landscape && effectiveViewMode == AppSettings.VIEW_GRID_4 -> landscapeVideoSpan(effectiveViewMode)
            landscape && effectiveViewMode == AppSettings.VIEW_GRID_3 -> landscapeVideoSpan(effectiveViewMode)
            effectiveViewMode == AppSettings.VIEW_LIST -> 1
            effectiveViewMode == AppSettings.VIEW_GRID_2 -> 2
            effectiveViewMode == AppSettings.VIEW_GRID_4 -> 4
            else -> 3
        }
        val currentLm = recycler.layoutManager
        if (desiredSpan == 1) {
            if (currentLm == null || currentLm is GridLayoutManager) {
                recycler.layoutManager = LinearLayoutManager(this)
            }
        } else if (currentLm !is GridLayoutManager || currentLm.spanCount != desiredSpan) {
            recycler.layoutManager = GridLayoutManager(this, desiredSpan)
        }
        if (recycler.adapter !== videoAdapter) {
            recycler.adapter = videoAdapter
        }
        videoAdapter.submitList(display)
        setFastScrollerVisible(true)
    }

    private fun rememberListScrollPosition() {
        val lm = recycler.layoutManager as? LinearLayoutManager ?: return
        val pos = lm.findFirstVisibleItemPosition()
        if (pos == RecyclerView.NO_POSITION) return
        val view = lm.findViewByPosition(pos)
        listPositionBeforeSettings = pos
        listOffsetBeforeSettings = (view?.top ?: recycler.paddingTop) - recycler.paddingTop
    }

    private fun restoreListScrollPosition() {
        val pos = listPositionBeforeSettings
        if (pos == RecyclerView.NO_POSITION) return
        recycler.post {
            val lm = recycler.layoutManager as? LinearLayoutManager ?: return@post
            lm.scrollToPositionWithOffset(pos, listOffsetBeforeSettings)
        }
    }

    private fun showSettings() {
        libraryMotion.cancel()
        rememberListScrollPosition()
        titleBeforeSettings = sectionTitleText.text.toString()
        hintBeforeSettings = sortHintText.text.toString()
        setFastScrollerVisible(false)
        settingsPanel.animate().cancel()
        settingsPanel.visibility = View.VISIBLE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && settingsPanel.isHardwareAccelerated) {
            settingsPanel.setBackgroundResource(R.drawable.bg_settings_glass_backdrop)
            LiquidGlass.setBackdropBlur(findViewById(R.id.videoListArea), enabled = true, radiusDp = 32f)
        } else {
            settingsPanel.setBackgroundResource(R.drawable.bg_native_atmosphere)
        }
        updateMultiSelectBar()
        scanNotice.visibility = View.GONE
        settingsUi.open()
        setSelectedTab(Page.SETTINGS)
        applyHomeResponsiveLayout()
        animateSettingsIn()
        statusText.visibility = View.GONE
        updateSettingsTexts()
        runThumbnailMaintenance { browserAdapter.thumbnailUsage() }
    }

    private fun exitSettings() {
        settingsUi.hideKeyboard()
        val finishExit = {
            settingsPanel.visibility = View.GONE
            LiquidGlass.setBackdropBlur(findViewById(R.id.videoListArea), enabled = false)
            settingsPanel.alpha = 1f
            settingsPanel.translationY = 0f
            settingsPanel.scaleX = 1f
            settingsPanel.scaleY = 1f
            updateMultiSelectBar()
            recycler.visibility = View.VISIBLE
            setSelectedTab(currentPage)
            applyHomeResponsiveLayout()
            updateSearchVisibility()

            if (currentPage == Page.FAVORITES) showFavorites()
            else if (currentPage == Page.RANDOM_EXCLUDED) showRandomExclusions()
            else if (currentPage == Page.LOCAL_FOLDER) {
                localCurrentFolderUri?.let { showLocalFolder(it, localCurrentTitle, push = false) } ?: showAlbums()
            } else if (currentPage == Page.NETWORK) {
                if (networkSearchActive) {
                    scheduleNetworkSearch()
                } else if (networkCurrentUrl.isBlank() || networkCurrentUrl == NETWORK_ROOT_MARKER) {
                    openNetworkLibraryHome()
                } else {
                    showNetworkFolder(networkCurrentUrl, networkCurrentTitle, push = false)
                }
            } else if (baseVideos.isNotEmpty()) {
                showVideos(
                    baseVideos,
                    titleBeforeSettings.ifBlank { currentTitle },
                    hintBeforeSettings.ifBlank { currentHint },
                    if (currentAlbum == null) Page.ALL_VIDEOS else Page.ALBUM_VIDEOS
                )
            } else {
                showAlbums()
            }
            restoreListScrollPosition()
        }
        if (settings.uiAnimationEnabled && settingsPanel.visibility == View.VISIBLE) {
            settingsPanel.animate().cancel()
            settingsPanel.animate()
                .alpha(0f)
                .translationY(dp(20).toFloat())
                .setDuration(170L)
                .setInterpolator(SpringMotion.FLUID_IN)
                .withEndAction { finishExit() }
                .start()
        } else {
            finishExit()
        }
    }

    private fun refreshCurrentPage() {
        if (!::recycler.isInitialized) return
        if (::settingsPanel.isInitialized && settingsPanel.visibility == View.VISIBLE) return
        when (currentPage) {
            Page.ALBUMS -> if (allVideos.isNotEmpty()) showAlbums()
            Page.ALL_VIDEOS -> showVideos(allVideos, "全部视频", videoSortHint(), Page.ALL_VIDEOS)
            Page.FAVORITES -> showFavorites()
            Page.RANDOM_EXCLUDED -> showRandomExclusions()
            Page.LOCAL_FOLDER -> localCurrentFolderUri?.let { showLocalFolder(it, localCurrentTitle, push = false) }
            Page.NETWORK -> if (networkSearchActive && searchQuery().isNotBlank()) {
                scheduleNetworkSearch()
            } else if (networkCurrentUrl.isBlank() || networkCurrentUrl == NETWORK_ROOT_MARKER) {
                openNetworkLibraryHome()
            } else {
                showNetworkFolder(networkCurrentUrl, networkCurrentTitle, push = false)
            }
            Page.ALBUM_VIDEOS -> showVideos(baseVideos, currentTitle, currentHint, Page.ALBUM_VIDEOS)
            else -> Unit
        }
    }

    private fun updateSettingsTexts() {
        viewModeButton.text = when (settings.viewMode) {
            AppSettings.VIEW_LIST -> "列表"
            AppSettings.VIEW_GRID_2 -> "2列宫格"
            AppSettings.VIEW_GRID_4 -> "4列宫格"
            else -> "3列宫格"
        }
        playbackModeButton.text = when (settings.playbackMode) {
            AppSettings.PLAY_STOP -> "播完停止"
            AppSettings.PLAY_RANDOM -> "随机播放"
            AppSettings.PLAY_LOOP_ONE -> "单个循环"
            else -> "自动下一个"
        }
        longPressSpeedButton.text = "${settings.longPressSpeed}x"
        resizeModeButton.text = when (settings.defaultResizeMode) { 1 -> "填满屏幕"; 2 -> "拉伸铺满"; else -> "完整适应" }
        swipeSeekModeButton.text = if (settings.smartSeekEnabled) {
            "智能"
        } else {
            when (settings.swipeSeekMode) {
                AppSettings.SWIPE_SEEK_FAST -> "快 50%"
                AppSettings.SWIPE_SEEK_SLOW -> "慢 10%"
                AppSettings.SWIPE_SEEK_CUSTOM -> "灵活"
                else -> "中 25%"
            }
        }
        swipeSeekPercentButton.text = "${settings.swipeSeekPercent}%"
        smartSeekButton.text = if (settings.smartSeekEnabled) "开启" else "关闭"
        autoHideButton.text = if (settings.autoHideMillis <= 0L) "不隐藏" else "${settings.autoHideMillis / 1000.0}秒"
        rememberButton.text = if (settings.rememberProgress) "开启" else "关闭"
        keepScreenButton.text = if (settings.keepScreenOn) "开启" else "关闭"
        decoderModeButton.text = if (settings.decoderMode == AppSettings.DECODER_SOFTWARE) "软解" else "硬解"
        autoPlayButton.text = if (settings.autoPlayOnOpen) "开启" else "关闭"
        showFileInfoButton.text = if (settings.showFileInfo) "显示" else "隐藏"
        networkAutoRefreshButton.text = if (settings.networkAutoRefresh) "开启" else "关闭"
        networkRetryButton.text = "${settings.networkRetryCount}次"
        pauseBackgroundButton.text = if (settings.pauseOnBackground) "开启" else "关闭"
        titleOverlayButton.text = if (settings.showVideoNameOverlay) "显示" else "隐藏"
        startPageButton.text = listOf("相册文件夹", "全部视频", "电脑视频", "收藏")[settings.startupPage]
        gridRatioButton.text = when (settings.gridThumbRatio) { AppSettings.GRID_RATIO_1_1 -> "1:1方形"; AppSettings.GRID_RATIO_FILL -> "填充大图"; else -> "16:9横图" }
        gridNameButton.text = if (settings.gridShowName) "显示名称" else "只显示缩略图"
        controlStyleButton.text = when (settings.playerControlStyle) {
            AppSettings.CONTROL_CINEMA -> "轻量影院"
            AppSettings.CONTROL_MINIMAL -> "极简"
            AppSettings.CONTROL_CLASSIC -> "经典"
            else -> "紧凑"
        }
        seekPreviewModeButton.text = when (settings.seekPreviewMode) { AppSettings.PREVIEW_PERFORMANCE -> "省电"; AppSettings.PREVIEW_BALANCED -> "均衡"; AppSettings.PREVIEW_SMOOTH -> "流畅"; else -> "跟手" }
        seekPreviewEnabledButton.text = if (settings.seekPreviewEnabled) "开启" else "关闭"
        albumSortButton.text = albumSortLabel()
        uiAnimationButton.text = if (settings.uiAnimationEnabled) "开启" else "关闭"
        safeMarginButton.text = when (settings.playerSafeMarginDp) {
            18 -> "紧凑"
            24 -> "标准"
            32 -> "舒适"
            42 -> "大圆角"
            else -> "最大"
        }
        doubleTapSeekButton.text = "${settings.doubleTapSeekSeconds}秒"
        doubleTapSeekEnabledButton.text = if (settings.doubleTapSeekEnabled) "开启" else "关闭"
        doubleTapSeekZoneButton.text = when (settings.doubleTapSeekZone) {
            AppSettings.DOUBLE_TAP_ZONE_EDGE_15 -> "边缘15%"
            AppSettings.DOUBLE_TAP_ZONE_EDGE_25 -> "边缘25%"
            AppSettings.DOUBLE_TAP_ZONE_THIRDS -> "左右三分"
            else -> "边缘20%"
        }
        randomHistoryOpenButton.text = "${randomExcludedVideos().size}个"
        randomLimitButton.text = when (settings.randomPlayLimit) {
            AppSettings.RANDOM_LIMIT_500 -> "前500"
            AppSettings.RANDOM_LIMIT_1000 -> "前1000"
            AppSettings.RANDOM_LIMIT_1500 -> "前1500"
            AppSettings.RANDOM_LIMIT_2000 -> "前2000"
            AppSettings.RANDOM_LIMIT_3000 -> "前3000"
            else -> "全部"
        }
        randomBiasButton.text = when (settings.randomBiasMode) {
            AppSettings.RANDOM_BIAS_FRONT -> "前段更高"
            AppSettings.RANDOM_BIAS_BACK -> "后段更高"
            else -> "均匀"
        }
        randomHistoryEnabledButton.text = if (settings.randomHistoryEnabled) "开启" else "关闭"
        randomHistoryClearButton.text = "清空${settings.randomHistoryCount()}个"
        randomNoRepeatButton.text = if (settings.randomNoRepeatEnabled) "开启" else "关闭"
        orientationButton.text = when (settings.playerOrientationMode) {
            AppSettings.ORIENTATION_LANDSCAPE -> "横屏"
            AppSettings.ORIENTATION_PORTRAIT -> "竖屏"
            else -> "自动"
        }
        previewHideButton.text = when (settings.seekPreviewDisappearMode) {
            AppSettings.PREVIEW_HIDE_FAST -> "快速淡出"
            else -> "立即消失"
        }
        playerHintButton.text = if (settings.playerHintEnabled) "开启" else "关闭"
        homeSafeMarginButton.text = when (settings.appSafeMarginDp) { 14 -> "标准"; 18 -> "舒适"; 24 -> "大圆角"; else -> "最大" }
        videoSortButton.text = videoSortLabel()
        searchBarButton.text = if (settings.searchBarEnabled) "开启" else "关闭"
        landscapeDensityButton.text = when (settings.landscapeDensityMode) {
            AppSettings.LANDSCAPE_DENSITY_STANDARD -> "标准"
            AppSettings.LANDSCAPE_DENSITY_MAX -> "最多"
            else -> "更多"
        }
        folderModeButton.text = if (settings.folderBrowseMode == AppSettings.FOLDER_MODE_FLATTEN) "全部展开" else "资源管理器"
        networkUrlButton.text = if (settings.networkAutoConnect) "自动发现" else "手动连接"
        favoritesOpenButton.text = "${favoriteVideos().size}个"
        favoritesExportButton.text = "导出"
        favoritesClearButton.text = "${settings.favoriteCount()}个"
        if (::viewModeToggleButton.isInitialized) {
            viewModeToggleButton.setImageResource(
                if (settings.viewMode == AppSettings.VIEW_LIST) R.drawable.ic_v6_list else R.drawable.ic_v5_grid
            )
            viewModeToggleButton.contentDescription = "切换排列方式，当前${viewModeButton.text}"
        }
        if (::settingsUi.isInitialized) settingsUi.updateValues()
    }


    private fun pickSingleVideo() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "video/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, REQUEST_PICK_VIDEO)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_DELETE_VIDEO) {
            if (resultCode == RESULT_OK) {
                Toast.makeText(this, "删除完成，正在刷新视频库。", Toast.LENGTH_SHORT).show()
                if (hasVideoPermission()) scanVideos(showAlbumsAfterScan = currentPage == Page.ALBUMS)
            }
            return
        }
        if (requestCode == REQUEST_PICK_FOLDER && resultCode == RESULT_OK) {
            val treeUri: Uri = data?.data ?: return
            try {
                when {
                    (data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0 &&
                        (data.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION) != 0 -> {
                        contentResolver.takePersistableUriPermission(
                            treeUri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        )
                    }
                    (data.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION) != 0 -> {
                        contentResolver.takePersistableUriPermission(
                            treeUri,
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        )
                    }
                    else -> {
                        contentResolver.takePersistableUriPermission(
                            treeUri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                }
            } catch (_: Throwable) {
                try { contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Throwable) {}
            }
            settings.localFolderUri = treeUri.toString()
            localRootTreeUri = treeUri
            localBackStack.clear()
            val rootDoc = DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
            showLocalFolder(rootDoc, "本地文件夹", push = false)
            return
        }
        if (requestCode == REQUEST_PICK_VIDEO && resultCode == RESULT_OK) {
            val uri: Uri = data?.data ?: return
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Throwable) {}
            val item = VideoItem(-1L, uri, "外部选择的视频", 0L, 0L, 0L, "picked", "外部选择", "外部选择")
            currentVideos = listOf(item)
            openPlayer(item, 0)
        }
    }

    private fun favoriteVideos(): List<VideoItem> {
        val favoriteUris = settings.favoriteSet()
        return allVideos.filter { favoriteUris.contains(it.uri.toString()) }
    }

    private fun showFavorites() {
        currentAlbum = null
        val favs = favoriteVideos()
        showVideos(
            favs,
            "收藏视频",
            "${favs.size} 个收藏 · 虚拟小相册，不复制原文件",
            Page.FAVORITES
        )
        statusText.text = if (favs.isEmpty()) {
            "暂无收藏视频。播放时点右侧爱心，或在视频列表长按也可管理随机排除库。"
        } else {
            "这是收藏虚拟相册，只记录原视频位置，不会复制文件。"
        }
        updateSettingsTexts()
    }

    private fun exportFavorites() {
        val favs = favoriteVideos()
        if (favs.isEmpty()) {
            Toast.makeText(this, "收藏列表为空，暂无可导出内容。", Toast.LENGTH_SHORT).show()
            return
        }

        val text = buildString {
            appendLine("GPlayer Pro Max 收藏视频清单")
            appendLine("共 ${favs.size} 个视频")
            appendLine()
            favs.forEachIndexed { index, item ->
                appendLine("${index + 1}. ${item.name}")
                appendLine("   相册：${item.bucketName}")
                appendLine("   时长：${TimeFormat.formatDuration(item.durationMs)}")
                appendLine("   URI：${item.uri}")
                appendLine()
            }
        }

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "GPlayer Pro Max 收藏视频清单")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(sendIntent, "导出收藏清单"))
    }

    private fun randomExcludedVideos(): List<VideoItem> {
        val excludedUris = settings.randomHistorySet()
        return allVideos.filter { excludedUris.contains(it.uri.toString()) }
    }

    private fun showRandomExclusions() {
        currentAlbum = null
        val excluded = randomExcludedVideos()
        showVideos(
            excluded,
            "随机排除库",
            "一键清空排除库",
            Page.RANDOM_EXCLUDED
        )
        sortHintText.text = "清空全部"
        statusText.text = if (excluded.isEmpty()) {
            "随机排除库为空。随机播放结束后会自动记录，也可以在视频列表长按加入。"
        } else {
            "这里的视频不会被随机播放选中。长按某个视频可把它移出排除库。"
        }
        updateSettingsTexts()
    }

    private data class SettingOption(
        val title: String,
        val subtitle: String
    )

    private fun showSettingOptions(
        title: String,
        subtitle: String,
        options: List<SettingOption>,
        selectedIndex: Int,
        onSelected: (Int) -> Unit
    ) {
        GlassBottomSheet.showChoices(
            this,
            title = title,
            subtitle = subtitle,
            options = options.map { GlassBottomSheet.Option(it.title, it.subtitle) },
            selectedIndex = selectedIndex
        ) { index ->
            onSelected(index)
            updateSettingsTexts()
        }
    }

    private fun showVideoActionPanel(item: VideoItem, position: Int) {
        if (selectionMode) {
            selectedVideoUris.add(item.uri.toString())
            updateMultiSelectBar()
            videoAdapter.notifyDataSetChanged()
        }
        GlassBottomSheet.showBentoMenu(this, buildVideoActionSpec(item, position))
        itemViewFeedback()
    }

    internal fun buildVideoActionSpec(item: VideoItem, position: Int): GlassBottomSheet.BentoMenuSpec {
        val uri = item.uri.toString()
        val isFav = settings.isFavorite(uri)
        val isExcluded = settings.isInRandomHistory(uri)
        val multiActive = selectionMode && selectedVideoUris.isNotEmpty()
        val targetItems = if (multiActive) selectedVideos().ifEmpty { listOf(item) } else listOf(item)
        val quality = MediaInfoInspector.qualityBadge(item.width, item.height).orEmpty()

        val badges = buildList {
            if (quality.isNotBlank()) add(quality)
            if (item.durationMs > 0L) add(TimeFormat.formatDuration(item.durationMs))
            if (item.sizeBytes > 0L) add(TimeFormat.formatSize(item.sizeBytes))
            if (isFav) add("已收藏")
            if (multiActive) add("已选 ${selectedVideoUris.size} 项")
        }

        val quickTiles = listOf(
            GlassBottomSheet.QuickTile(
                iconRes = R.drawable.ic_play_small,
                label = "播放",
                tintColor = GlassBottomSheet.TINT_AMBER,
                accent = true
            ) { openPlayer(item, position) },
            GlassBottomSheet.QuickTile(
                iconRes = if (isFav) R.drawable.ic_favorite_filled else R.drawable.ic_favorite_outline,
                label = if (isFav) "已收藏" else "收藏",
                tintColor = GlassBottomSheet.TINT_ROSE,
                accent = isFav
            ) {
                if (isFav) settings.removeFavorite(uri) else settings.addFavorite(uri)
                statusText.text = if (isFav) "已取消收藏：${item.name}" else "已加入收藏：${item.name}"
                refreshCurrentPage()
            },
            GlassBottomSheet.QuickTile(
                iconRes = if (multiActive) R.drawable.ic_native_close else R.drawable.ic_native_check,
                label = if (multiActive) "退出多选" else "多选",
                tintColor = GlassBottomSheet.TINT_INDIGO,
                accent = multiActive
            ) {
                if (multiActive) {
                    exitSelectionMode()
                } else {
                    selectionMode = true
                    selectedVideoUris.clear()
                    selectedVideoUris.add(uri)
                    updateMultiSelectBar()
                    statusText.text = "多选模式：已选择 1 个视频，点击其他视频可继续勾选。"
                    videoAdapter.notifyDataSetChanged()
                }
            },
            GlassBottomSheet.QuickTile(
                iconRes = R.drawable.ic_native_share,
                label = if (multiActive && targetItems.size > 1) "分享 ${targetItems.size}" else "分享",
                tintColor = GlassBottomSheet.TINT_CYAN
            ) { shareVideos(targetItems) }
        )

        val orderPills = listOf(
            GlassBottomSheet.InlinePill("移到最前", R.drawable.ic_native_up) {
                moveVideoInCurrentList(item, 0, "已把视频移到最前：${item.name}")
            },
            GlassBottomSheet.InlinePill("上移一位", R.drawable.ic_native_up) {
                moveVideoByOffset(item, -1)
            },
            GlassBottomSheet.InlinePill("下移一位", R.drawable.ic_native_down) {
                moveVideoByOffset(item, 1)
            }
        )

        val manageRows = buildList {
            add(GlassBottomSheet.MenuRow(
                title = if (isExcluded) "移出随机排除库" else "加入随机排除库",
                subtitle = "控制随机播放是否跳过此视频",
                iconRes = R.drawable.ic_native_more_limit,
                tintColor = GlassBottomSheet.TINT_SLATE,
                trailingValue = if (isExcluded) "已排除" else "参与随机"
            ) {
                if (isExcluded) settings.removeRandomHistory(uri) else settings.addRandomHistory(uri)
                statusText.text = if (isExcluded) "已移出随机排除库：${item.name}" else "已加入随机排除库：${item.name}"
                refreshCurrentPage()
            })
            if (currentVideos.isNotEmpty()) {
                add(GlassBottomSheet.MenuRow(
                    title = "全选当前列表",
                    subtitle = "进入多选并勾选此页全部视频",
                    iconRes = R.drawable.ic_native_check,
                    tintColor = GlassBottomSheet.TINT_EMERALD,
                    trailingValue = "${currentVideos.size} 个"
                ) {
                    selectionMode = true
                    selectedVideoUris.clear()
                    selectedVideoUris.addAll(currentVideos.map { it.uri.toString() })
                    updateMultiSelectBar()
                    statusText.text = "已全选当前列表：${selectedVideoUris.size} 个视频。"
                    videoAdapter.notifyDataSetChanged()
                })
            }
            if (multiActive && targetItems.size > 1) {
                add(GlassBottomSheet.MenuRow(
                    title = "批量加入收藏",
                    subtitle = "将已选中的 ${targetItems.size} 个视频加入收藏夹",
                    iconRes = R.drawable.ic_native_favorite,
                    tintColor = GlassBottomSheet.TINT_ROSE,
                    trailingValue = "${targetItems.size} 项"
                ) {
                    targetItems.forEach { settings.addFavorite(it.uri.toString()) }
                    statusText.text = "已收藏已选视频：${targetItems.size} 个。"
                    updateSettingsTexts()
                })
                add(GlassBottomSheet.MenuRow(
                    title = "批量加入排除库",
                    subtitle = "已选中的 ${targetItems.size} 个视频不参与随机",
                    iconRes = R.drawable.ic_native_more_limit,
                    tintColor = GlassBottomSheet.TINT_SLATE,
                    trailingValue = "${targetItems.size} 项"
                ) {
                    targetItems.forEach { settings.addRandomHistory(it.uri.toString()) }
                    statusText.text = "已加入随机排除库：${targetItems.size} 个。"
                    updateSettingsTexts()
                })
            }
        }

        val deleteTitle = if (multiActive && targetItems.size > 1) "删除已选 ${targetItems.size} 个原视频" else "删除原视频"
        val dangerRow = GlassBottomSheet.MenuRow(
            title = deleteTitle,
            subtitle = "从手机媒体库中移除原文件，删除前会二次确认",
            iconRes = R.drawable.ic_native_delete,
            danger = true
        ) { requestDeleteVideos(targetItems) }

        return GlassBottomSheet.BentoMenuSpec(
            mediaHeader = GlassBottomSheet.MediaHeader(
                coverItem = item,
                title = item.name,
                badges = badges,
                subtitle = item.bucketName.ifBlank { item.relativePath }
            ),
            quickTiles = quickTiles,
            inlinePillsLabel = "列表顺序调整",
            inlinePills = orderPills,
            sections = listOf(GlassBottomSheet.MenuSection("更多管理", manageRows)),
            dangerAction = dangerRow
        )
    }

    private fun moveVideoByOffset(item: VideoItem, offset: Int) {
        val currentIndex = currentVideos.indexOfFirst { it.uri == item.uri }
        if (currentIndex < 0) return
        val targetIndex = (currentIndex + offset).coerceIn(0, currentVideos.lastIndex)
        moveVideoInCurrentList(item, targetIndex, if (offset < 0) "视频已上移：${item.name}" else "视频已下移：${item.name}")
    }

    private fun moveVideoInCurrentList(item: VideoItem, targetIndex: Int, message: String) {
        val mutable = currentVideos.toMutableList()
        val realIndex = mutable.indexOfFirst { it.uri == item.uri }
        if (realIndex < 0) return
        val moved = mutable.removeAt(realIndex)
        mutable.add(targetIndex.coerceIn(0, mutable.size), moved)
        currentVideos = mutable
        baseVideos = mutable
        videoAdapter.submitList(mutable)
        statusText.text = message
    }

    private fun selectedVideos(): List<VideoItem> {
        return allVideos.filter { selectedVideoUris.contains(it.uri.toString()) }
    }

    private fun toggleVideoSelection(item: VideoItem) {
        val uri = item.uri.toString()
        if (selectedVideoUris.contains(uri)) selectedVideoUris.remove(uri) else selectedVideoUris.add(uri)
        selectionMode = selectedVideoUris.isNotEmpty()
        updateMultiSelectBar()
        statusText.text = if (selectionMode) "多选模式：已选择 ${selectedVideoUris.size} 个视频。" else "已退出多选模式。"
        videoAdapter.notifyDataSetChanged()
    }

    private fun exitSelectionMode() {
        selectionMode = false
        selectedVideoUris.clear()
        updateMultiSelectBar()
        statusText.text = "已退出多选模式。"
        videoAdapter.notifyDataSetChanged()
    }

    private fun shareVideos(items: List<VideoItem>) {
        if (items.isEmpty()) {
            Toast.makeText(this, "没有可分享的视频。", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = if (items.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = "video/*"
                putExtra(Intent.EXTRA_STREAM, items.first().uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "video/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(items.map { it.uri }))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        startActivity(Intent.createChooser(intent, "发送视频到"))
    }

    private fun requestDeleteVideos(items: List<VideoItem>) {
        if (items.isEmpty()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val pending = MediaStore.createDeleteRequest(contentResolver, items.map { it.uri })
                startIntentSenderForResult(pending.intentSender, REQUEST_DELETE_VIDEO, null, 0, 0, 0)
            } else {
                items.forEach { contentResolver.delete(it.uri, null, null) }
                afterLocalDelete(items)
            }
        } catch (e: Throwable) {
            Toast.makeText(this, "删除请求失败：${e.message ?: "无权限"}", Toast.LENGTH_LONG).show()
        }
    }

    private fun afterLocalDelete(items: List<VideoItem>) {
        val uriSet = items.map { it.uri.toString() }.toSet()
        uriSet.forEach {
            settings.removeFavorite(it)
            settings.removeRandomHistory(it)
            selectedVideoUris.remove(it)
        }
        allVideos = allVideos.filterNot { uriSet.contains(it.uri.toString()) }
        albums = applyAlbumOrder(VideoScanner.buildAlbums(allVideos))
        selectionMode = selectedVideoUris.isNotEmpty()
        refreshCurrentPage()
        updateSettingsTexts()
    }

    private fun toggleRandomExcludeFromList(item: VideoItem) {
        val uri = item.uri.toString()
        if (settings.isInRandomHistory(uri)) {
            settings.removeRandomHistory(uri)
            statusText.text = "已从随机排除库移除：${item.name}"
        } else {
            settings.addRandomHistory(uri)
            statusText.text = "已加入随机排除库：${item.name}"
        }
        updateSettingsTexts()
        itemViewFeedback()
        if (currentPage == Page.RANDOM_EXCLUDED) {
            showRandomExclusions()
        }
    }

    private fun itemViewFeedback() {
        try {
            recycler.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        } catch (_: Throwable) {
        }
    }

    private fun openPlayer(item: VideoItem, position: Int) {
        val playlist = if (currentVideos.isEmpty()) listOf(item) else currentVideos
        val safePosition = playlist.indexOfFirst { it.uri == item.uri }.takeIf { it >= 0 } ?: position.coerceIn(0, playlist.lastIndex)
        launchPlaylist(playlist.map { it.uri.toString() to it.name }, safePosition,
            currentAlbum?.name ?: sectionTitleText.text.toString())
    }

    private fun launchPlaylist(playlist: List<Pair<String, String>>, position: Int, title: String, startPosition: Long? = null) {
        val selected = playlist.getOrNull(position) ?: return
        val uris = playlist.map { it.first }
        val names = playlist.map { it.second }
        PlayerQueueStore.setQueue(uris, names, title)
        val intent = Intent(this, PlayerActivity::class.java).apply {
            putExtra(PlayerActivity.EXTRA_VIDEO_URI, selected.first)
            putExtra(PlayerActivity.EXTRA_VIDEO_TITLE, selected.second)
            // Keep the explicit queue for normal-size lists so a stale process-global queue
            // cannot be reused. Very large folders stay in PlayerQueueStore to avoid the
            // Android Binder transaction limit when a computer directory has thousands of files.
            if (playlist.size <= 256) {
                putStringArrayListExtra(
                    PlayerActivity.EXTRA_PLAYLIST_URIS,
                    ArrayList(uris)
                )
                putStringArrayListExtra(
                    PlayerActivity.EXTRA_PLAYLIST_TITLES,
                    ArrayList(names)
                )
            }
            putExtra(PlayerActivity.EXTRA_PLAYLIST_INDEX, position)
            putExtra(PlayerActivity.EXTRA_ALBUM_TITLE, title)
            startPosition?.let { putExtra(PlayerActivity.EXTRA_START_POSITION_MS, it) }
        }
        startActivity(intent)
        if (settings.uiAnimationEnabled) {
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.anim_player_enter, R.anim.anim_library_hold)
        }
    }

    private fun reloadContinueCard() {
        if (!::continueWatchingCard.isInitialized) return
        continueEntry = playbackJournal.entries().firstOrNull {
            it.progress.resumable && it.media.uriFor(settings.pairedComputer) != null
        }
        continueEntry?.let { entry ->
            continueWatchingCard.findViewById<TextView>(R.id.continueWatchingTitle).text = entry.title
            val remainingMs = (entry.progress.durationMs - entry.progress.positionMs).coerceAtLeast(0L)
            val sourceTag = if (entry.media.isComputer) "电脑视频" else "本机视频"
            continueWatchingCard.findViewById<TextView>(R.id.continueWatchingDetail).text =
                "继续观看 · $sourceTag · 还剩 ${TimeFormat.formatDuration(remainingMs)}"
            val percent = (entry.progress.positionMs.toDouble() / entry.progress.durationMs * 1000).toInt().coerceIn(0, 1000)
            continueWatchingCard.findViewById<ProgressBar>(R.id.continueWatchingProgress).progress = percent
            continueWatchingCard.findViewById<ImageView>(R.id.continueWatchingThumb)?.let { thumb ->
                val resolvedUri = entry.media.uriFor(settings.pairedComputer) ?: entry.media.uri
                LocalCoverCache.bindUri(this, thumb, resolvedUri)
            }
        }
        updateContinueCardVisibility()
    }

    private fun updateContinueCardVisibility() {
        if (!::continueWatchingCard.isInitialized) return
        val visible = currentPage == Page.ALBUMS && settingsPanel.visibility != View.VISIBLE &&
            searchQuery().isBlank() && !homeImeVisible && continueEntry != null &&
            settings.option(PlayerOption.WATCH_HISTORY) == 1 && settings.option(PlayerOption.CONTINUE_CARD) == 1
        continueWatchingCard.visibility = if (visible) View.VISIBLE else View.GONE
    }

    private fun journalStatus(entry: JournalEntry): String {
        val source = if (entry.media.isComputer) "电脑视频" else "本机视频"
        return if (entry.progress.finished) "$source · 已看完"
        else "$source · ${TimeFormat.formatDuration(entry.progress.positionMs)} / ${TimeFormat.formatDuration(entry.progress.durationMs)}"
    }

    private fun showPlaybackHistory(unfinishedOnly: Boolean = false) {
        GlassBottomSheet.showBentoMenu(this, buildPlaybackHistorySpec(unfinishedOnly))
    }

    internal fun buildPlaybackHistorySpec(unfinishedOnly: Boolean = false): GlassBottomSheet.BentoMenuSpec {
        val records = playbackJournal.entries()
        if (records.isEmpty()) {
            return GlassBottomSheet.BentoMenuSpec(
                title = "播放记录",
                subtitle = "按最近观看顺序自动记录",
                emptyMessage = "暂无播放记录。观看过的本机与电脑视频都会出现在这里。"
            )
        }
        val unfinishedCount = records.count { it.progress.resumable }
        val filtered = records.filter { !unfinishedOnly || it.progress.resumable }.take(40)
        val rows = filtered.map { entry ->
            val fraction = if (entry.progress.durationMs > 0L) {
                (entry.progress.positionMs.toFloat() / entry.progress.durationMs.toFloat()).coerceIn(0f, 1f)
            } else null
            val badge = when {
                entry.progress.finished -> "已看完"
                fraction != null -> "${(fraction * 100f).toInt().coerceIn(1, 99)}%"
                else -> ""
            }
            GlassBottomSheet.MenuRow(
                title = entry.title,
                subtitle = journalStatus(entry),
                iconRes = if (entry.media.isComputer) R.drawable.ic_native_computer else R.drawable.ic_native_videos,
                tintColor = if (entry.media.isComputer) GlassBottomSheet.TINT_CYAN else GlassBottomSheet.TINT_AMBER,
                trailingValue = badge,
                progressFraction = if (entry.progress.finished) 1f else fraction
            ) { showJournalEntryActions(entry) }
        }
        return GlassBottomSheet.BentoMenuSpec(
            title = "播放记录",
            subtitle = "按最近观看排列 · 共 ${records.size} 条",
            segments = GlassBottomSheet.SegmentTabs(
                labels = listOf("全部记录 (${records.size})", "仅未看完 ($unfinishedCount)"),
                selectedIndex = if (unfinishedOnly) 1 else 0
            ) { idx -> showPlaybackHistory(unfinishedOnly = idx == 1) },
            sections = if (rows.isNotEmpty()) listOf(GlassBottomSheet.MenuSection("最近观看", rows)) else emptyList(),
            dangerAction = GlassBottomSheet.MenuRow(
                title = "清空播放记录",
                subtitle = "仅清除这台手机上的观看历史，不删视频",
                iconRes = R.drawable.ic_native_delete,
                danger = true
            ) { confirmClearHistory() },
            emptyMessage = if (unfinishedOnly) "太棒了，当前没有未看完的视频。" else ""
        )
    }

    private fun showJournalEntryActions(entry: JournalEntry) {
        val quickTiles = buildList {
            if (entry.progress.resumable) {
                add(GlassBottomSheet.QuickTile(
                    iconRes = R.drawable.ic_play_small,
                    label = "继续观看",
                    tintColor = GlassBottomSheet.TINT_AMBER,
                    accent = true
                ) { openJournalEntry(entry, restart = false) })
            }
            add(GlassBottomSheet.QuickTile(
                iconRes = R.drawable.ic_native_refresh,
                label = "从头播放",
                tintColor = GlassBottomSheet.TINT_INDIGO,
                accent = !entry.progress.resumable
            ) { openJournalEntry(entry, restart = true) })
        }
        GlassBottomSheet.showBentoMenu(
            this,
            GlassBottomSheet.BentoMenuSpec(
                title = entry.title,
                subtitle = buildString {
                    if (entry.collection.isNotBlank()) append("${entry.collection} · ")
                    append(journalStatus(entry))
                },
                quickTiles = quickTiles,
                dangerAction = GlassBottomSheet.MenuRow(
                    title = "移除这条记录",
                    subtitle = "仅从观看历史中移除，不会删除原视频",
                    iconRes = R.drawable.ic_native_delete,
                    danger = true
                ) {
                    playbackJournal.remove(entry.media.key)
                    reloadContinueCard()
                    showPlaybackHistory()
                }
            )
        )
    }

    private fun openJournalEntry(entry: JournalEntry, restart: Boolean) {
        val uri = entry.media.uriFor(settings.pairedComputer)
        if (uri == null) {
            Toast.makeText(this, "这条记录来自另一台电脑。请先连接原来的电脑。", Toast.LENGTH_LONG).show()
            return
        }
        val start = entry.progress.positionMs.takeIf { !restart && entry.progress.resumable } ?: 0L
        val source = if (entry.media.isComputer) emptyList() else allVideos.firstOrNull { it.uri.toString() == uri }?.let { video ->
            sortVideos(allVideos.filter { it.bucketId == video.bucketId }).map { it.uri.toString() to it.name }
        }.orEmpty()
        val index = source.indexOfFirst { it.first == uri }
        if (index >= 0) launchPlaylist(source, index, entry.collection.ifBlank { "播放记录" }, start)
        else launchPlaylist(listOf(uri to entry.title), 0, entry.collection.ifBlank { "播放记录" }, start)
    }

    private fun confirmClearHistory() {
        GlassBottomSheet.showConfirm(
            this,
            title = "清空播放记录？",
            message = "视频、收藏、书签和续播偏好都会保留，仅清除本机上的观看历史。",
            confirmLabel = "确认清空",
            danger = true
        ) {
            playbackJournal.clearHistory()
            reloadContinueCard()
            Toast.makeText(this, "播放记录已清空", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showVideoSortSheet() {
        GlassBottomSheet.showBentoMenu(this, buildVideoSortSpec())
    }

    internal fun buildVideoSortSpec(): GlassBottomSheet.BentoMenuSpec {
        val state = SortPolicy.parseVideoSort(settings.videoSortMode)
        val fieldIcons = mapOf(
            SortPolicy.VideoField.TIME to (R.drawable.ic_v5_history to GlassBottomSheet.TINT_AMBER),
            SortPolicy.VideoField.NAME to (R.drawable.ic_v6_list to GlassBottomSheet.TINT_INDIGO),
            SortPolicy.VideoField.DURATION to (R.drawable.ic_settings_playback to GlassBottomSheet.TINT_CYAN),
            SortPolicy.VideoField.SIZE to (R.drawable.ic_settings_storage to GlassBottomSheet.TINT_EMERALD),
            SortPolicy.VideoField.PATH to (R.drawable.ic_native_folder to GlassBottomSheet.TINT_CORAL),
            SortPolicy.VideoField.TYPE to (R.drawable.ic_native_videos to GlassBottomSheet.TINT_VIOLET),
            SortPolicy.VideoField.GROUP_RANDOM to (R.drawable.ic_settings_collection to GlassBottomSheet.TINT_ROSE)
        )
        val segments = if (state.field.reversible) {
            GlassBottomSheet.SegmentTabs(
                labels = listOf("降序 ↓ · 最新 / Z→A", "升序 ↑ · 最早 / A→Z"),
                selectedIndex = if (state.descending) 0 else 1
            ) { idx ->
                val wantDesc = idx == 0
                settings.videoSortMode = SortPolicy.toVideoSortMode(state.field, wantDesc)
                updateSettingsTexts()
                refreshCurrentPage()
                showVideoSortSheet()
            }
        } else null

        val primaryFields = listOf(
            SortPolicy.VideoField.TIME,
            SortPolicy.VideoField.NAME,
            SortPolicy.VideoField.DURATION,
            SortPolicy.VideoField.SIZE
        )
        val extraFields = listOf(
            SortPolicy.VideoField.PATH,
            SortPolicy.VideoField.TYPE,
            SortPolicy.VideoField.GROUP_RANDOM
        )
        fun buildRow(field: SortPolicy.VideoField): GlassBottomSheet.MenuRow {
            val selected = state.field == field
            val descForDisplay = if (selected) state.descending else SortPolicy.defaultDescending(field)
            val (iconRes, tint) = fieldIcons[field] ?: (R.drawable.ic_v6_list to GlassBottomSheet.TINT_AMBER)
            val badge = SortPolicy.videoDirectionBadge(field, descForDisplay)
            return GlassBottomSheet.MenuRow(
                title = field.title,
                subtitle = if (selected && field.reversible) "再次点击可一键上下颠倒顺序" else field.subtitle,
                iconRes = iconRes,
                tintColor = tint,
                trailingValue = badge,
                selected = selected
            ) {
                val nextMode = if (selected && field.reversible) {
                    SortPolicy.toVideoSortMode(field, !state.descending)
                } else {
                    SortPolicy.toVideoSortMode(field, SortPolicy.defaultDescending(field))
                }
                settings.videoSortMode = nextMode
                updateSettingsTexts()
                refreshCurrentPage()
            }
        }
        return GlassBottomSheet.BentoMenuSpec(
            title = "视频排序方式",
            subtitle = "当前：${SortPolicy.videoLongHint(settings.videoSortMode)} · 支持一键正序/倒序切换",
            segments = segments,
            sections = listOf(
                GlassBottomSheet.MenuSection("常用维度（点已选项可一键颠倒）", primaryFields.map(::buildRow)),
                GlassBottomSheet.MenuSection("更多方式", extraFields.map(::buildRow))
            )
        )
    }

    private fun showAlbumSortSheet() {
        GlassBottomSheet.showBentoMenu(this, buildAlbumSortSpec())
    }

    internal fun buildAlbumSortSpec(): GlassBottomSheet.BentoMenuSpec {
        val state = SortPolicy.parseAlbumSort(settings.albumSortMode)
        val fieldIcons = mapOf(
            SortPolicy.AlbumField.MANUAL to (R.drawable.ic_native_albums to GlassBottomSheet.TINT_AMBER),
            SortPolicy.AlbumField.TIME to (R.drawable.ic_v5_history to GlassBottomSheet.TINT_INDIGO),
            SortPolicy.AlbumField.NAME to (R.drawable.ic_v6_list to GlassBottomSheet.TINT_CYAN),
            SortPolicy.AlbumField.COUNT to (R.drawable.ic_native_videos to GlassBottomSheet.TINT_CORAL),
            SortPolicy.AlbumField.SIZE to (R.drawable.ic_settings_storage to GlassBottomSheet.TINT_EMERALD)
        )
        val segments = if (state.field.reversible) {
            GlassBottomSheet.SegmentTabs(
                labels = listOf("降序 ↓ · 最多 / Z→A", "升序 ↑ · 最少 / A→Z"),
                selectedIndex = if (state.descending) 0 else 1
            ) { idx ->
                val wantDesc = idx == 0
                settings.albumSortMode = SortPolicy.toAlbumSortMode(state.field, wantDesc)
                albums = applyAlbumOrder(VideoScanner.buildAlbums(allVideos))
                updateSettingsTexts()
                if (currentPage == Page.ALBUMS && settingsPanel.visibility != View.VISIBLE) showAlbums()
                showAlbumSortSheet()
            }
        } else null

        val rows = SortPolicy.AlbumField.entries.map { field ->
            val selected = state.field == field
            val descForDisplay = if (selected) state.descending else SortPolicy.defaultDescending(field)
            val (iconRes, tint) = fieldIcons[field] ?: (R.drawable.ic_native_albums to GlassBottomSheet.TINT_AMBER)
            GlassBottomSheet.MenuRow(
                title = field.title,
                subtitle = if (selected && field.reversible) "再次点击可一键上下颠倒顺序" else field.subtitle,
                iconRes = iconRes,
                tintColor = tint,
                trailingValue = SortPolicy.albumDirectionBadge(field, descForDisplay),
                selected = selected
            ) {
                val nextMode = if (selected && field.reversible) {
                    SortPolicy.toAlbumSortMode(field, !state.descending)
                } else {
                    SortPolicy.toAlbumSortMode(field, SortPolicy.defaultDescending(field))
                }
                settings.albumSortMode = nextMode
                albums = applyAlbumOrder(VideoScanner.buildAlbums(allVideos))
                updateSettingsTexts()
                if (currentPage == Page.ALBUMS && settingsPanel.visibility != View.VISIBLE) showAlbums()
            }
        }
        return GlassBottomSheet.BentoMenuSpec(
            title = "相册文件夹排序",
            subtitle = "当前：${SortPolicy.albumShortLabel(settings.albumSortMode)} · 所有自动排序均支持正序/倒序",
            segments = segments,
            sections = listOf(GlassBottomSheet.MenuSection("相册排列维度", rows))
        )
    }

    private fun applyAlbumOrder(source: List<VideoAlbum>): List<VideoAlbum> {
        return when (settings.albumSortMode) {
            AppSettings.ALBUM_SORT_LATEST -> source.sortedByDescending { it.latestModifiedSeconds }
            AppSettings.ALBUM_SORT_OLDEST -> source.sortedBy { it.latestModifiedSeconds }
            AppSettings.ALBUM_SORT_NAME -> source.sortedWith { a, b -> VideoOrdering.compareNaturally(a.name, b.name) }
            AppSettings.ALBUM_SORT_NAME_DESC -> source.sortedWith { a, b -> VideoOrdering.compareNaturally(b.name, a.name) }
            AppSettings.ALBUM_SORT_COUNT -> source.sortedWith(compareByDescending<VideoAlbum> { it.count }.thenByDescending { it.latestModifiedSeconds })
            AppSettings.ALBUM_SORT_COUNT_ASC -> source.sortedWith(compareBy<VideoAlbum> { it.count }.thenBy { it.latestModifiedSeconds })
            AppSettings.ALBUM_SORT_SIZE -> source.sortedWith(compareByDescending<VideoAlbum> { it.totalSizeBytes }.thenByDescending { it.count })
            AppSettings.ALBUM_SORT_SIZE_ASC -> source.sortedWith(compareBy<VideoAlbum> { it.totalSizeBytes }.thenBy { it.count })
            else -> {
                val order = settings.albumManualOrder.split("|").filter { it.isNotBlank() }
                if (order.isEmpty()) source.sortedByDescending { it.latestModifiedSeconds }
                else {
                    val index = order.withIndex().associate { it.value to it.index }
                    source.sortedWith(compareBy<VideoAlbum> { index[it.bucketId] ?: Int.MAX_VALUE }.thenByDescending { it.latestModifiedSeconds })
                }
            }
        }
    }

    private fun saveAlbumManualOrder() {
        settings.albumManualOrder = albums.joinToString("|") { it.bucketId }
    }

    private fun sortVideos(source: List<VideoItem>): List<VideoItem> {
        return when (settings.videoSortMode) {
            AppSettings.VIDEO_SORT_NAME -> source.sortedWith { first, second ->
                val byName = VideoOrdering.compareNaturally(first.name, second.name)
                if (byName != 0) byName else VideoOrdering.compareNaturally(first.relativePath, second.relativePath)
            }
            AppSettings.VIDEO_SORT_NAME_DESC -> source.sortedWith { first, second ->
                val byName = VideoOrdering.compareNaturally(second.name, first.name)
                if (byName != 0) byName else VideoOrdering.compareNaturally(first.relativePath, second.relativePath)
            }
            AppSettings.VIDEO_SORT_GROUP_RANDOM -> VideoOrdering.groupedRandom(
                items = source,
                listScope = "videos:${source.map { it.uri.toString() }.sorted().joinToString("\u001f").hashCode()}",
                name = { it.name },
                identity = { "${it.uri}:${it.id}" },
                parentScope = { "${it.bucketId}/${it.relativePath}" }
            )
            AppSettings.VIDEO_SORT_DURATION -> source.sortedWith(
                compareByDescending<VideoItem> { it.durationMs }.thenBy { it.name.lowercase() }
            )
            AppSettings.VIDEO_SORT_DURATION_ASC -> source.sortedWith(
                compareBy<VideoItem> { it.durationMs }.thenBy { it.name.lowercase() }
            )
            AppSettings.VIDEO_SORT_SIZE -> source.sortedWith(
                compareByDescending<VideoItem> { it.sizeBytes }.thenBy { it.name.lowercase() }
            )
            AppSettings.VIDEO_SORT_SIZE_ASC -> source.sortedWith(
                compareBy<VideoItem> { it.sizeBytes }.thenBy { it.name.lowercase() }
            )
            AppSettings.VIDEO_SORT_OLDEST -> source.sortedWith(
                compareBy<VideoItem> { it.dateModifiedSeconds }.thenBy { it.name.lowercase() }
            )
            AppSettings.VIDEO_SORT_PATH -> source.sortedWith { first, second ->
                val byPath = VideoOrdering.compareNaturally(first.relativePath, second.relativePath)
                if (byPath != 0) byPath else VideoOrdering.compareNaturally(first.name, second.name)
            }
            AppSettings.VIDEO_SORT_PATH_DESC -> source.sortedWith { first, second ->
                val byPath = VideoOrdering.compareNaturally(second.relativePath, first.relativePath)
                if (byPath != 0) byPath else VideoOrdering.compareNaturally(second.name, first.name)
            }
            AppSettings.VIDEO_SORT_TYPE -> source.sortedWith(
                compareBy<VideoItem> { fileExtension(it.name) }.thenBy { it.name.lowercase() }
            )
            AppSettings.VIDEO_SORT_TYPE_DESC -> source.sortedWith(
                compareByDescending<VideoItem> { fileExtension(it.name) }.thenByDescending { it.name.lowercase() }
            )
            else -> source.sortedWith(
                compareByDescending<VideoItem> { it.dateModifiedSeconds }.thenBy { it.name.lowercase() }
            )
        }
    }

    private fun filterAlbums(source: List<VideoAlbum>): List<VideoAlbum> {
        val hidden = settings.hiddenAlbumSet()
        val visible = if (hidden.isEmpty()) source else source.filterNot { it.bucketId in hidden }
        val q = searchQuery()
        if (q.isEmpty()) return visible
        return visible.filter { it.name.contains(q, ignoreCase = true) }
    }

    private fun filterVideos(source: List<VideoItem>): List<VideoItem> {
        val q = searchQuery()
        if (q.isEmpty()) return source
        return source.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.bucketName.contains(q, ignoreCase = true) ||
                it.relativePath.contains(q, ignoreCase = true)
        }
    }

    private fun searchQuery(): String = if (::searchBox.isInitialized) searchBox.text?.toString()?.trim().orEmpty() else ""

    private fun clearSearchIfNeeded() {
        if (::searchBox.isInitialized && searchBox.text?.isNotEmpty() == true) {
            suppressSearchCallback = true
            searchBox.setText("")
            suppressSearchCallback = false
        }
    }

    private fun clearActiveSearchWithoutLeavingPage(): Boolean {
        if (searchQuery().isEmpty()) return false
        clearSearchIfNeeded()
        searchBox.clearFocus()
        if (currentPage == Page.LOCAL_FOLDER || currentPage == Page.NETWORK) {
            applyBrowserSearchFilter(scrollToTop = true)
        } else {
            refreshCurrentPage()
        }
        return true
    }

    private fun restoreSearchReturnState(): Boolean {
        val state = searchReturnState ?: return false
        searchReturnState = null
        suppressSearchCallback = true
        searchBox.setText(state.query)
        suppressSearchCallback = false
        when (state.page) {
            Page.ALBUMS -> showAlbums()
            Page.ALL_VIDEOS -> showVideos(allVideos, "全部视频", videoSortHint(), Page.ALL_VIDEOS)
            Page.FAVORITES -> showFavorites()
            Page.RANDOM_EXCLUDED -> showRandomExclusions()
            else -> showAlbums()
        }
        val count = recycler.adapter?.itemCount ?: 0
        if (state.scrollPosition >= 0 && count > 0) {
            (recycler.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(
                state.scrollPosition.coerceAtMost(count - 1), state.scrollOffset)
        }
        return true
    }

    private fun albumSortHint(): String = "${albums.size} 个分类 · ${SortPolicy.albumShortLabel(settings.albumSortMode)}"

    private fun albumSortLabel(): String = SortPolicy.albumShortLabel(settings.albumSortMode)

    private fun videoSortHint(): String = SortPolicy.videoLongHint(settings.videoSortMode)

    private fun videoSortLabel(): String = SortPolicy.videoShortLabel(settings.videoSortMode)

    private fun setSelectedTab(page: Page) {
        fun setButton(button: TextView, selected: Boolean) {
            button.isSelected = selected
        }
        if (!::albumButton.isInitialized) return
        setButton(albumButton, page == Page.ALBUMS || page == Page.ALBUM_VIDEOS)
        setButton(allVideosButton, page == Page.ALL_VIDEOS)
        setButton(favoritesButton, page == Page.FAVORITES)
        setButton(folderButton, page == Page.LOCAL_FOLDER)
        setButton(networkButton, page == Page.NETWORK)
        val selected = when (page) {
            Page.ALBUMS, Page.ALBUM_VIDEOS -> R.id.albumButton
            Page.ALL_VIDEOS -> R.id.allVideosButton
            Page.LOCAL_FOLDER -> R.id.folderButton
            Page.NETWORK -> R.id.networkButton
            Page.FAVORITES -> R.id.favoritesButton
            else -> View.NO_ID
        }
        bottomNavigation.setActiveTab(selected, settings.uiAnimationEnabled)
    }

    private fun animateSettingsIn() {
        if (!settings.uiAnimationEnabled) return
        settingsPanel.animate().cancel()
        settingsPanel.alpha = 0f
        settingsPanel.scaleX = 1f
        settingsPanel.scaleY = 1f
        settingsPanel.translationY = dp(24).toFloat()
        settingsPanel.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(230L)
            .setInterpolator(SpringMotion.FLUID_OUT)
            .start()
    }

    override fun onResume() {
        super.onResume()
        if (firstResume) {
            firstResume = false
            return
        }
        if (!::settings.isInitialized || !::recycler.isInitialized) return
        reloadContinueCard()
        if (recycler.adapter === videoAdapter && videoAdapter.itemCount > 0) {
            videoAdapter.notifyItemRangeChanged(0, videoAdapter.itemCount)
        } else if (recycler.adapter === browserAdapter && browserAdapter.itemCount > 0) {
            browserAdapter.notifyItemRangeChanged(0, browserAdapter.itemCount)
        }
        if (settings.networkAutoRefresh && currentPage == Page.NETWORK && settingsPanel.visibility != View.VISIBLE) {
            refreshCurrentPage()
        }
    }

    override fun onDestroy() {
        liveFrostedHeader?.detach()
        liveFrostedHeader = null
        if (::libraryMotion.isInitialized) libraryMotion.cancel()
        if (::headerScrollController.isInitialized) headerScrollController.detach()
        pendingNetworkSearch?.let { uiHandler.removeCallbacks(it) }
        uiHandler.removeCallbacksAndMessages(null)
        scanExecutor.shutdownNow()
        localFolderRequest?.cancel(true)
        folderExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun vibrateClick(view: View) {
        try { view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) } catch (_: Throwable) {}
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun handleBackNavigation(): Boolean {
        if (selectionMode) {
            exitSelectionMode()
            return true
        }
        if (::settingsPanel.isInitialized && settingsPanel.visibility == View.VISIBLE) {
            if (!settingsUi.goBack()) exitSettings()
            return true
        }
        if (clearActiveSearchWithoutLeavingPage()) return true
        if (currentPage == Page.LOCAL_FOLDER) {
            if (localBackStack.isNotEmpty()) {
                val previous = localBackStack.removeAt(localBackStack.lastIndex)
                headerScrollController.resetExpanded(animate = true)
                libraryMotion.enterFolderDepth(forward = false, enabled = settings.uiAnimationEnabled) {
                    showLocalFolder(Uri.parse(previous.uriOrUrl), previous.title, push = false, scrollToRestore = previous)
                    animateSectionHeaderSwap()
                }
            } else {
                clearSearchIfNeeded()
                headerScrollController.resetExpanded(animate = false)
                libraryMotion.switchTab(-1, settings.uiAnimationEnabled) { showAlbums() }
            }
            return true
        }
        if (currentPage == Page.NETWORK) {
            if (networkBackStack.isNotEmpty()) {
                val previous = networkBackStack.removeAt(networkBackStack.lastIndex)
                headerScrollController.resetExpanded(animate = true)
                libraryMotion.enterFolderDepth(forward = false, enabled = settings.uiAnimationEnabled) {
                    if (previous.uriOrUrl == NETWORK_ROOT_MARKER) {
                        openNetworkLibraryHome(previous)
                    } else {
                        showNetworkFolder(previous.uriOrUrl, previous.title, push = false, scrollToRestore = previous)
                    }
                    animateSectionHeaderSwap()
                }
            } else {
                clearSearchIfNeeded()
                headerScrollController.resetExpanded(animate = false)
                libraryMotion.switchTab(-1, settings.uiAnimationEnabled) { showAlbums() }
            }
            return true
        }
        if (currentPage == Page.ALBUM_VIDEOS || currentAlbum != null) {
            val returningBucketId = currentAlbum?.bucketId
            headerScrollController.resetExpanded(animate = true)
            libraryMotion.collapseToCard(
                enabled = settings.uiAnimationEnabled,
                findTargetCard = { returningBucketId?.let(::findCardByTag) }
            ) {
                if (!restoreSearchReturnState()) {
                    clearSearchIfNeeded()
                    showAlbums()
                }
                animateSectionHeaderSwap()
            }
            return true
        }
        return false
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        libraryMotion.cancel()
        applyHomeResponsiveLayout()
        refreshCurrentPage()
    }

    private fun showThemePickerSheet() {
        GlassBottomSheet.showChoices(
            this,
            title = "界面主题风格",
            subtitle = "选择片库的氛围视觉风格（播放页始终为纯净影院黑）",
            options = listOf(
                GlassBottomSheet.Option("影院暗黑（默认）", "深邃曜石黑玻璃与熔金光晕，OLED 极致护眼"),
                GlassBottomSheet.Option("暖白玻璃", "柔和暖白画布与清透磨砂质感，明亮通透"),
                GlassBottomSheet.Option("跟随系统", "自动随手机系统的浅色 / 深色模式切换")
            ),
            selectedIndex = settings.themeMode
        ) { index ->
            if (settings.themeMode != index) {
                settings.themeMode = index
                recreate()
            }
        }
    }

    private fun cycleQuickViewMode() {
        val next = when (settings.viewMode) {
            AppSettings.VIEW_LIST -> AppSettings.VIEW_GRID_2
            AppSettings.VIEW_GRID_2 -> AppSettings.VIEW_GRID_3
            AppSettings.VIEW_GRID_3 -> AppSettings.VIEW_GRID_4
            else -> AppSettings.VIEW_LIST
        }
        settings.viewMode = next
        updateSettingsTexts()
        libraryMotion.morphLayout(settings.uiAnimationEnabled) {
            refreshCurrentPage()
        }
        Toast.makeText(this, "视图：${viewModeButton.text}", Toast.LENGTH_SHORT).show()
    }

    private fun updateSectionCount(count: Int) {
        if (!::sectionCountText.isInitialized) return
        if (count > 0) {
            sectionCountText.text = "$count"
            sectionCountText.visibility = View.VISIBLE
        } else {
            sectionCountText.visibility = View.GONE
        }
    }

    private fun animateSectionHeaderSwap() {
        if (!settings.uiAnimationEnabled) return
        sectionTitleText.animate().cancel()
        sectionTitleText.alpha = 0.25f
        sectionTitleText.translationY = dp(8).toFloat()
        sectionTitleText.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(240L)
            .setInterpolator(SpringMotion.FLUID_OUT)
            .start()
        val back = findViewById<View>(R.id.backToAlbumsButton)
        if (back.visibility == View.VISIBLE) {
            back.animate().cancel()
            back.scaleX = 0.78f
            back.scaleY = 0.78f
            back.alpha = 0f
            back.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(260L)
                .setInterpolator(SpringMotion.SPRING_SNAPPY)
                .start()
        }
    }

    private fun tabTransitionDirection(target: Page): Int {
        fun rank(p: Page) = when (p) {
            Page.ALBUMS, Page.ALBUM_VIDEOS -> 0
            Page.ALL_VIDEOS -> 1
            Page.LOCAL_FOLDER -> 2
            Page.NETWORK -> 3
            Page.FAVORITES -> 4
            else -> 0
        }
        return if (rank(target) >= rank(currentPage)) 1 else -1
    }

    private fun findCardByTag(tagValue: String): View? {
        for (i in 0 until recycler.childCount) {
            val child = recycler.getChildAt(i)
            if (child != null && child.tag == tagValue) return child
        }
        return null
    }

    private fun showLibraryStatsDashboard() {
        GlassBottomSheet.showBentoMenu(this, buildLibraryStatsSpec())
    }

    internal fun buildLibraryStatsSpec(): GlassBottomSheet.BentoMenuSpec {
        val totalVideos = allVideos.size
        val totalBytes = allVideos.sumOf { it.sizeBytes }
        val totalMs = allVideos.sumOf { it.durationMs }
        val uhdCount = allVideos.count { MediaInfoInspector.isUltraHd(MediaInfoInspector.qualityBadge(it.width, it.height)) }
        val fhdCount = allVideos.count { MediaInfoInspector.qualityBadge(it.width, it.height) == "1080P" }
        val topAlbums = albums.sortedByDescending { it.totalSizeBytes }.take(5)
        val maxBytes = topAlbums.maxOfOrNull { it.totalSizeBytes }?.coerceAtLeast(1L) ?: 1L

        val stats = listOf(
            GlassBottomSheet.StatTile(
                label = "本机视频总量",
                value = "$totalVideos",
                detail = "共 ${albums.size} 个相册",
                iconRes = R.drawable.ic_native_videos,
                tintColor = GlassBottomSheet.TINT_AMBER
            ),
            GlassBottomSheet.StatTile(
                label = "可观看总时长",
                value = TimeFormat.formatDuration(totalMs),
                detail = "媒体库总片长",
                iconRes = R.drawable.ic_v5_history,
                tintColor = GlassBottomSheet.TINT_INDIGO
            ),
            GlassBottomSheet.StatTile(
                label = "存储空间占用",
                value = TimeFormat.formatSize(totalBytes),
                detail = "实时统计本机容量",
                iconRes = R.drawable.ic_settings_storage,
                tintColor = GlassBottomSheet.TINT_EMERALD
            ),
            GlassBottomSheet.StatTile(
                label = "超清 4K / 2K",
                value = "$uhdCount",
                detail = "1080P 全高清 · $fhdCount 个",
                iconRes = R.drawable.ic_v6_stats,
                tintColor = GlassBottomSheet.TINT_CORAL
            )
        )

        val albumRows = topAlbums.mapIndexed { idx, album ->
            GlassBottomSheet.MenuRow(
                title = "${idx + 1}. ${album.name}",
                subtitle = "${album.count} 个视频",
                iconRes = R.drawable.ic_native_albums,
                tintColor = when (idx) {
                    0 -> GlassBottomSheet.TINT_AMBER
                    1 -> GlassBottomSheet.TINT_CORAL
                    2 -> GlassBottomSheet.TINT_INDIGO
                    else -> GlassBottomSheet.TINT_SLATE
                },
                trailingValue = TimeFormat.formatSize(album.totalSizeBytes),
                progressFraction = (album.totalSizeBytes.toFloat() / maxBytes.toFloat()).coerceIn(0.05f, 1f)
            ) { openAlbum(album, null) }
        }

        return GlassBottomSheet.BentoMenuSpec(
            title = "片库全景统计",
            subtitle = "实时分析本机媒体库容量与画质分布",
            stats = stats,
            sections = if (albumRows.isNotEmpty()) {
                listOf(GlassBottomSheet.MenuSection("存储占用排行 · Top ${albumRows.size}", albumRows))
            } else emptyList(),
            emptyMessage = if (totalVideos == 0) "尚未扫描到本机视频，请先授权并扫描片库。" else ""
        )
    }

    private fun showHiddenAlbumsManager() {
        val hiddenIds = settings.hiddenAlbumSet()
        val hiddenAlbums = albums.filter { it.bucketId in hiddenIds }
        val visibleAlbums = albums.filterNot { it.bucketId in hiddenIds }

        val quickTiles = buildList {
            if (visibleAlbums.isNotEmpty()) {
                add(GlassBottomSheet.QuickTile(
                    iconRes = R.drawable.ic_v6_vault,
                    label = "隐藏相册",
                    tintColor = GlassBottomSheet.TINT_VIOLET,
                    accent = true
                ) {
                    GlassBottomSheet.showChoices(
                        this@MainActivity,
                        title = "隐藏哪个相册？",
                        subtitle = "隐藏后不会在主片库显示，不删原文件，随时可恢复",
                        options = visibleAlbums.map { GlassBottomSheet.Option(it.name, "${it.count} 个视频") }
                    ) { idx ->
                        val chosen = visibleAlbums[idx]
                        settings.hideAlbum(chosen.bucketId)
                        Toast.makeText(this@MainActivity, "已隐藏相册「${chosen.name}」", Toast.LENGTH_SHORT).show()
                        refreshCurrentPage()
                    }
                })
            }
            if (hiddenAlbums.isNotEmpty()) {
                add(GlassBottomSheet.QuickTile(
                    iconRes = R.drawable.ic_native_albums,
                    label = "临时浏览",
                    tintColor = GlassBottomSheet.TINT_CYAN
                ) {
                    GlassBottomSheet.showChoices(
                        this@MainActivity,
                        title = "临时进入隐藏相册",
                        subtitle = "观看结束后依然保持隐私隐藏状态",
                        options = hiddenAlbums.map { GlassBottomSheet.Option(it.name, "${it.count} 个视频") }
                    ) { idx -> openAlbum(hiddenAlbums[idx], null) }
                })
            }
        }

        val hiddenRows = hiddenAlbums.map { album ->
            GlassBottomSheet.MenuRow(
                title = album.name,
                subtitle = "点击立即恢复显示到主片库",
                iconRes = R.drawable.ic_v6_vault,
                tintColor = GlassBottomSheet.TINT_VIOLET,
                trailingValue = "${album.count} 个"
            ) {
                settings.unhideAlbum(album.bucketId)
                Toast.makeText(this@MainActivity, "已恢复相册「${album.name}」", Toast.LENGTH_SHORT).show()
                refreshCurrentPage()
            }
        }

        val dangerRow = if (hiddenAlbums.isNotEmpty()) {
            GlassBottomSheet.MenuRow(
                title = "全部取消隐藏",
                subtitle = "一次性恢复全部 ${hiddenAlbums.size} 个相册到主片库",
                iconRes = R.drawable.ic_native_refresh,
                danger = true
            ) {
                GlassBottomSheet.showConfirm(
                    this,
                    title = "恢复全部隐藏相册？",
                    message = "这会把 ${hiddenAlbums.size} 个已隐藏相册重新显示在主片库中。",
                    confirmLabel = "全部恢复",
                    danger = true
                ) {
                    settings.clearHiddenAlbums()
                    refreshCurrentPage()
                }
            }
        } else null

        GlassBottomSheet.showBentoMenu(
            this,
            GlassBottomSheet.BentoMenuSpec(
                title = "隐私隐藏相册",
                subtitle = if (hiddenAlbums.isEmpty()) "将私密相册从主片库隐藏，原文件保持安全不动" else "当前已隐藏 ${hiddenAlbums.size} 个相册",
                quickTiles = quickTiles,
                sections = if (hiddenRows.isNotEmpty()) {
                    listOf(GlassBottomSheet.MenuSection("已隐藏相册（点按恢复）", hiddenRows))
                } else emptyList(),
                dangerAction = dangerRow,
                emptyMessage = if (hiddenAlbums.isEmpty() && visibleAlbums.isEmpty()) "当前片库暂无相册。" else ""
            )
        )
    }

    /** Package-internal helper used by Robolectric visual UI audit tests. */
    internal fun bindLibraryForUiAudit(mockVideos: List<VideoItem>, showAlbumsPage: Boolean = true) {
        allVideos = mockVideos
        albums = applyAlbumOrder(VideoScanner.buildAlbums(mockVideos))
        if (showAlbumsPage) showAlbums()
        else showVideos(mockVideos, "全部视频", videoSortHint(), Page.ALL_VIDEOS)
        syncRecyclerPadding()
    }

    internal fun openFirstAlbumForUiAudit() {
        val firstAlbum = albums.firstOrNull() ?: return
        openAlbum(firstAlbum, recycler.getChildAt(0))
    }

    internal fun openSettingsForUiAudit() {
        showSettings()
    }

    internal fun openSettingsSectionForUiAudit(sectionIndex: Int) {
        showSettings()
        settingsUi.openSectionForAudit(sectionIndex)
    }

    internal fun reloadContinueForUiAudit() {
        reloadContinueCard()
        applyHomeResponsiveLayout()
    }

    private fun updateMultiSelectBar() {
        if (!::multiSelectBar.isInitialized) return
        val show = selectionMode && selectedVideoUris.isNotEmpty() && settingsPanel.visibility != View.VISIBLE
        multiSelectCount.text = "已选 ${selectedVideoUris.size}"
        if (show) {
            if (multiSelectBar.visibility != View.VISIBLE) {
                SpringMotion.animateShow(multiSelectBar, fromTranslationYDp = 24f, durationMs = 240L)
            }
        } else {
            if (multiSelectBar.visibility == View.VISIBLE) {
                SpringMotion.animateHide(multiSelectBar, toTranslationYDp = 24f, durationMs = 170L)
            }
        }
    }

    enum class Page { ALBUMS, ALL_VIDEOS, FAVORITES, RANDOM_EXCLUDED, LOCAL_FOLDER, NETWORK, ALBUM_VIDEOS, SETTINGS, SCAN, PICK }

    companion object {
        private const val REQUEST_VIDEO_PERMISSION = 1001
        private const val REQUEST_PICK_VIDEO = 1002
        private const val REQUEST_DELETE_VIDEO = 1003
        private const val REQUEST_PICK_FOLDER = 1004
        private const val NETWORK_ROOT_MARKER = "gplayer://pc-root"
    }
}
