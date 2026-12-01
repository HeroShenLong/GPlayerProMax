package com.gaorfan.gplayerpromax

import android.content.Context
import android.content.SharedPreferences

class AppSettings(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("gplayer_settings", Context.MODE_PRIVATE)

    internal fun option(option: PlayerOption): Int =
        prefs.getInt(option.key, option.defaultIndex).coerceIn(option.values.indices)

    internal fun setOption(option: PlayerOption, index: Int) {
        prefs.edit().putInt(option.key, index.coerceIn(option.values.indices)).apply()
    }

    private fun pcNameLineKey(entry: BrowserEntry): String {
        val address = PcMediaServerClient.serverBaseUrlFor(entry.uri.toString())
        val computer = pairedComputer?.takeIf { it.url == address }?.id ?: address.orEmpty()
        return "pc_name_lines/$computer/${entry.remotePath.ifBlank { entry.uri.toString() }}"
    }

    internal fun pcNameLinesOverride(entry: BrowserEntry): Int? =
        prefs.getInt(pcNameLineKey(entry), 0).takeIf { it in 1..3 }

    internal fun setPcNameLinesOverride(entry: BrowserEntry, lines: Int?) {
        val key = pcNameLineKey(entry)
        val edit = prefs.edit()
        if (lines != null) edit.putInt(key, lines.coerceIn(1..3)) else edit.remove(key)
        edit.apply()
    }

    var viewMode: Int
        get() = prefs.getInt(KEY_VIEW_MODE, VIEW_GRID_3)
        set(value) = prefs.edit().putInt(KEY_VIEW_MODE, value).apply()

    var playbackMode: Int
        get() = prefs.getInt(KEY_PLAYBACK_MODE, PLAY_NEXT)
        set(value) = prefs.edit().putInt(KEY_PLAYBACK_MODE, value).apply()

    var decoderMode: Int
        get() = prefs.getInt(KEY_DECODER_MODE, DECODER_HARDWARE)
            .coerceIn(DECODER_HARDWARE, DECODER_SOFTWARE)
        set(value) = prefs.edit()
            .putInt(KEY_DECODER_MODE, value.coerceIn(DECODER_HARDWARE, DECODER_SOFTWARE))
            .apply()

    var longPressSpeed: Float
        get() = prefs.getFloat(KEY_LONG_PRESS_SPEED, 2.0f).coerceIn(1.0f, 5.0f)
        set(value) = prefs.edit().putFloat(KEY_LONG_PRESS_SPEED, value.coerceIn(1.0f, 5.0f)).apply()

    var skipSeconds: Int
        get() = prefs.getInt(KEY_SKIP_SECONDS, 10)
        set(value) = prefs.edit().putInt(KEY_SKIP_SECONDS, value).apply()

    var swipeSeekMode: Int
        get() = prefs.getInt(KEY_SWIPE_SEEK_MODE, SWIPE_SEEK_MEDIUM)
            .coerceIn(SWIPE_SEEK_FAST, SWIPE_SEEK_CUSTOM)
        set(value) = prefs.edit()
            .putInt(KEY_SWIPE_SEEK_MODE, value.coerceIn(SWIPE_SEEK_FAST, SWIPE_SEEK_CUSTOM))
            .apply()

    var swipeSeekPercent: Int
        get() = prefs.getInt(KEY_SWIPE_SEEK_PERCENT, 300).coerceIn(5, 300)
        set(value) = prefs.edit().putInt(KEY_SWIPE_SEEK_PERCENT, value.coerceIn(5, 300)).apply()

    /** Automatically chooses the seek sensitivity from the current video's duration. */
    var smartSeekEnabled: Boolean
        get() = prefs.getBoolean(KEY_SMART_SEEK_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_SMART_SEEK_ENABLED, value).apply()

    var defaultResizeMode: Int
        get() = prefs.getInt(KEY_DEFAULT_RESIZE_MODE, 1)
        set(value) = prefs.edit().putInt(KEY_DEFAULT_RESIZE_MODE, value).apply()

    var autoHideMillis: Long
        get() = prefs.getLong(KEY_AUTO_HIDE_MILLIS, 2200L).coerceIn(0L, 15_000L)
        set(value) = prefs.edit().putLong(KEY_AUTO_HIDE_MILLIS, value.coerceIn(0L, 15_000L)).apply()

    var rememberProgress: Boolean
        get() = prefs.getBoolean(KEY_REMEMBER_PROGRESS, true)
        set(value) = prefs.edit().putBoolean(KEY_REMEMBER_PROGRESS, value).apply()

    var keepScreenOn: Boolean
        get() = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true)
        set(value) = prefs.edit().putBoolean(KEY_KEEP_SCREEN_ON, value).apply()

    var autoPlayOnOpen: Boolean
        get() = prefs.getBoolean(KEY_AUTO_PLAY_ON_OPEN, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_PLAY_ON_OPEN, value).apply()

    var pauseOnBackground: Boolean
        get() = prefs.getBoolean(KEY_PAUSE_ON_BACKGROUND, true)
        set(value) = prefs.edit().putBoolean(KEY_PAUSE_ON_BACKGROUND, value).apply()

    var showFileInfo: Boolean
        get() = prefs.getBoolean(KEY_SHOW_FILE_INFO, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_FILE_INFO, value).apply()

    var startupPage: Int
        get() = prefs.getInt(KEY_STARTUP_PAGE, if (prefs.getBoolean(KEY_START_IN_ALBUM_PAGE, true)) 0 else 1)
            .coerceIn(0, 3)
        set(value) = prefs.edit().putInt(KEY_STARTUP_PAGE, value.coerceIn(0, 3)).apply()

    var gridThumbRatio: Int
        get() = prefs.getInt(KEY_GRID_THUMB_RATIO, GRID_RATIO_16_9)
        set(value) = prefs.edit().putInt(KEY_GRID_THUMB_RATIO, value).apply()

    var gridShowName: Boolean
        get() = prefs.getBoolean(KEY_GRID_SHOW_NAME, true)
        set(value) = prefs.edit().putBoolean(KEY_GRID_SHOW_NAME, value).apply()

    var showVideoNameOverlay: Boolean
        get() = prefs.getBoolean(KEY_SHOW_VIDEO_NAME_OVERLAY, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_VIDEO_NAME_OVERLAY, value).apply()

    var playerControlStyle: Int
        get() = prefs.getInt(KEY_PLAYER_CONTROL_STYLE, CONTROL_CINEMA)
        set(value) = prefs.edit().putInt(KEY_PLAYER_CONTROL_STYLE, value).apply()

    var seekPreviewMode: Int
        get() = prefs.getInt(KEY_SEEK_PREVIEW_MODE, PREVIEW_SMOOTH)
        set(value) = prefs.edit().putInt(KEY_SEEK_PREVIEW_MODE, value).apply()

    var seekPreviewEnabled: Boolean
        get() = prefs.getBoolean(KEY_SEEK_PREVIEW_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_SEEK_PREVIEW_ENABLED, value).apply()

    var albumSortMode: Int
        get() = prefs.getInt(KEY_ALBUM_SORT_MODE, ALBUM_SORT_MANUAL)
        set(value) = prefs.edit().putInt(KEY_ALBUM_SORT_MODE, value).apply()

    var albumManualOrder: String
        get() = prefs.getString(KEY_ALBUM_MANUAL_ORDER, "") ?: ""
        set(value) = prefs.edit().putString(KEY_ALBUM_MANUAL_ORDER, value).apply()

    var uiAnimationEnabled: Boolean
        get() = prefs.getBoolean(KEY_UI_ANIMATION_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_UI_ANIMATION_ENABLED, value).apply()

    var playerSafeMarginDp: Int
        get() = prefs.getInt(KEY_PLAYER_SAFE_MARGIN_DP, 32).coerceIn(18, 52)
        set(value) = prefs.edit().putInt(KEY_PLAYER_SAFE_MARGIN_DP, value.coerceIn(18, 52)).apply()

    var doubleTapSeekSeconds: Int
        get() = prefs.getInt(KEY_DOUBLE_TAP_SEEK_SECONDS, 10).coerceIn(1, 120)
        set(value) = prefs.edit().putInt(KEY_DOUBLE_TAP_SEEK_SECONDS, value.coerceIn(1, 120)).apply()

    var themeMode: Int
        get() = prefs.getInt(KEY_THEME_MODE_V5, AppThemeHelper.THEME_DARK).coerceIn(0, 2)
        set(value) = prefs.edit().putInt(KEY_THEME_MODE_V5, value.coerceIn(0, 2)).apply()

    var audioBoostPercent: Int
        get() = prefs.getInt(KEY_AUDIO_BOOST_V5, 100).coerceIn(100, 200)
        set(value) = prefs.edit().putInt(KEY_AUDIO_BOOST_V5, value.coerceIn(100, 200)).apply()

    var audioEqPreset: Int
        get() = prefs.getInt(KEY_AUDIO_EQ_PRESET_V5, 0).coerceIn(0, 4)
        set(value) = prefs.edit().putInt(KEY_AUDIO_EQ_PRESET_V5, value.coerceIn(0, 4)).apply()

    var introSkipSeconds: Int
        get() = prefs.getInt(KEY_INTRO_SKIP_SEC_V6, 0).coerceIn(0, 300)
        set(value) = prefs.edit().putInt(KEY_INTRO_SKIP_SEC_V6, value.coerceIn(0, 300)).apply()

    var outroSkipSeconds: Int
        get() = prefs.getInt(KEY_OUTRO_SKIP_SEC_V6, 0).coerceIn(0, 300)
        set(value) = prefs.edit().putInt(KEY_OUTRO_SKIP_SEC_V6, value.coerceIn(0, 300)).apply()

    fun hiddenAlbumSet(): MutableSet<String> =
        prefs.getStringSet(KEY_HIDDEN_ALBUMS_V6, emptySet())?.toMutableSet() ?: mutableSetOf()

    fun isAlbumHidden(bucketId: String): Boolean = hiddenAlbumSet().contains(bucketId)

    fun hideAlbum(bucketId: String) {
        if (bucketId.isBlank()) return
        val set = hiddenAlbumSet()
        set.add(bucketId)
        prefs.edit().putStringSet(KEY_HIDDEN_ALBUMS_V6, set).apply()
    }

    fun unhideAlbum(bucketId: String) {
        val set = hiddenAlbumSet()
        set.remove(bucketId)
        prefs.edit().putStringSet(KEY_HIDDEN_ALBUMS_V6, set).apply()
    }

    fun clearHiddenAlbums() {
        prefs.edit().putStringSet(KEY_HIDDEN_ALBUMS_V6, emptySet()).apply()
    }

    var doubleTapSeekEnabled: Boolean
        get() = prefs.getBoolean(KEY_DOUBLE_TAP_SEEK_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_DOUBLE_TAP_SEEK_ENABLED, value).apply()

    var playerOrientationMode: Int
        get() = prefs.getInt(KEY_PLAYER_ORIENTATION_MODE, ORIENTATION_AUTO)
        set(value) = prefs.edit().putInt(KEY_PLAYER_ORIENTATION_MODE, value).apply()

    var seekPreviewDisappearMode: Int
        get() = prefs.getInt(KEY_SEEK_PREVIEW_DISAPPEAR_MODE, PREVIEW_HIDE_INSTANT)
        set(value) = prefs.edit().putInt(KEY_SEEK_PREVIEW_DISAPPEAR_MODE, value).apply()

    var playerHintEnabled: Boolean
        get() = prefs.getBoolean(KEY_PLAYER_HINT_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_PLAYER_HINT_ENABLED, value).apply()

    var appSafeMarginDp: Int
        get() = prefs.getInt(KEY_APP_SAFE_MARGIN_DP, 18)
        set(value) = prefs.edit().putInt(KEY_APP_SAFE_MARGIN_DP, value).apply()

    var videoSortMode: Int
        get() = prefs.getInt(KEY_VIDEO_SORT_MODE, VIDEO_SORT_LATEST)
            .coerceIn(VIDEO_SORT_LATEST, VIDEO_SORT_TYPE_DESC)
        set(value) = prefs.edit().putInt(KEY_VIDEO_SORT_MODE, value).apply()

    // V7.0 AI Real-Time Subtitle Preferences (Route 1 + Scheme C + 6 Cinema Presets)
    var aiSubtitleEnabled: Boolean
        get() = prefs.getBoolean(KEY_AI_SUB_ENABLED_V7, false)
        set(value) = prefs.edit().putBoolean(KEY_AI_SUB_ENABLED_V7, value).apply()

    var aiSubtitleSourceLang: String
        get() = prefs.getString(KEY_AI_SUB_SRC_LANG_V7, AiSubtitleConfig.SRC_AUTO) ?: AiSubtitleConfig.SRC_AUTO
        set(value) = prefs.edit().putString(KEY_AI_SUB_SRC_LANG_V7, value).apply()

    var aiSubtitleTargetLang: String
        get() = prefs.getString(KEY_AI_SUB_TGT_LANG_V7, AiSubtitleConfig.TGT_ZH) ?: AiSubtitleConfig.TGT_ZH
        set(value) = prefs.edit().putString(KEY_AI_SUB_TGT_LANG_V7, value).apply()

    var aiSubtitleDisplayMode: Int
        get() = prefs.getInt(KEY_AI_SUB_DISPLAY_MODE_V7, AiSubtitleConfig.DISPLAY_BILINGUAL_TRANS_TOP).coerceIn(0, 3)
        set(value) = prefs.edit().putInt(KEY_AI_SUB_DISPLAY_MODE_V7, value.coerceIn(0, 3)).apply()

    var aiSubtitleEngineMode: Int
        get() = prefs.getInt(KEY_AI_SUB_ENGINE_MODE_V7, AiSubtitleConfig.ENGINE_HYBRID_AUTO).coerceIn(0, 2)
        set(value) = prefs.edit().putInt(KEY_AI_SUB_ENGINE_MODE_V7, value.coerceIn(0, 2)).apply()

    var aiSubtitlePreset: Int
        get() = prefs.getInt(KEY_AI_SUB_PRESET_V7, AiSubtitleConfig.StylePreset.APPLE_TV_GLASS.id).coerceIn(0, 7)
        set(value) = prefs.edit().putInt(KEY_AI_SUB_PRESET_V7, value.coerceIn(0, 7)).apply()

    /** -1 means follow active preset default. */
    var aiSubtitleFontSizeSp: Int
        get() = prefs.getInt(KEY_AI_SUB_FONT_SIZE_V7, -1)
        set(value) = prefs.edit().putInt(KEY_AI_SUB_FONT_SIZE_V7, value).apply()

    var aiSubtitleBottomOffsetPct: Int
        get() = prefs.getInt(KEY_AI_SUB_BOTTOM_PCT_V7, 9).coerceIn(3, 30)
        set(value) = prefs.edit().putInt(KEY_AI_SUB_BOTTOM_PCT_V7, value.coerceIn(3, 30)).apply()

    /** -1 means follow active preset default. */
    var aiSubtitleBgOpacity: Int
        get() = prefs.getInt(KEY_AI_SUB_BG_OPACITY_V7, -1)
        set(value) = prefs.edit().putInt(KEY_AI_SUB_BG_OPACITY_V7, value).apply()

    /** -1 means follow active preset default. */
    var aiSubtitleOutlineMode: Int
        get() = prefs.getInt(KEY_AI_SUB_OUTLINE_V7, -1)
        set(value) = prefs.edit().putInt(KEY_AI_SUB_OUTLINE_V7, value).apply()

    var aiSubtitleTextColor: Int
        get() = prefs.getInt(KEY_AI_SUB_TEXT_COLOR_V7, 0).coerceIn(0, 5)
        set(value) = prefs.edit().putInt(KEY_AI_SUB_TEXT_COLOR_V7, value.coerceIn(0, 5)).apply()

    internal fun applyAiSubtitlePreset(preset: AiSubtitleConfig.StylePreset) {
        prefs.edit()
            .putInt(KEY_AI_SUB_PRESET_V7, preset.id)
            .putInt(KEY_AI_SUB_FONT_SIZE_V7, -1)
            .putInt(KEY_AI_SUB_BG_OPACITY_V7, -1)
            .putInt(KEY_AI_SUB_OUTLINE_V7, -1)
            .putInt(KEY_AI_SUB_TEXT_COLOR_V7, 0)
            .apply()
    }

    var searchBarEnabled: Boolean
        get() = prefs.getBoolean(KEY_SEARCH_BAR_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_SEARCH_BAR_ENABLED, value).apply()

    var landscapeDensityMode: Int
        get() = prefs.getInt(KEY_LANDSCAPE_DENSITY_MODE, LANDSCAPE_DENSITY_MORE)
        set(value) = prefs.edit().putInt(KEY_LANDSCAPE_DENSITY_MODE, value).apply()

    var folderBrowseMode: Int
        get() = prefs.getInt(KEY_FOLDER_BROWSE_MODE, FOLDER_MODE_EXPLORER)
        set(value) = prefs.edit().putInt(KEY_FOLDER_BROWSE_MODE, value).apply()

    var localFolderUri: String
        get() = prefs.getString(KEY_LOCAL_FOLDER_URI, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LOCAL_FOLDER_URI, value).apply()

    var networkServerUrl: String
        get() = prefs.getString(KEY_NETWORK_SERVER_URL, null)
            ?.let { normalizeNetworkUrl(it) }
            ?: networkServerUrls.firstOrNull().orEmpty()
        set(value) {
            normalizeNetworkUrl(value)?.let { normalized ->
                val merged = listOf(normalized) + readNetworkServerUrls().filterNot { it == normalized }
                prefs.edit()
                    .putString(KEY_NETWORK_SERVER_URL, normalized)
                    .putString(KEY_NETWORK_SERVER_URLS, merged.joinToString("\n"))
                    .apply()
            }
        }

    /**
     * Computer service addresses in priority order. The first address is tried first and
     * the last address that succeeds is promoted to the front for the next request.
     */
    var networkServerUrls: List<String>
        get() = pairedComputer?.let { listOf(it.url) } ?: manualNetworkServerUrls
        set(value) = saveNetworkServerUrls(value)

    val manualNetworkServerUrls: List<String>
        get() = readNetworkServerUrls()

    internal var pairedComputer: PcConnection?
        get() {
            val fields = prefs.getString(KEY_PAIRED_PC, null)?.split('\n', limit = 3) ?: return null
            return if (fields.size == 3) PcConnection(fields[0], fields[1], fields[2]) else null
        }
        set(value) {
            prefs.edit().putString(KEY_PAIRED_PC, value?.let {
                "${it.id}\n${it.name.replace('\n', ' ')}\n${it.url}"
            }).apply()
        }

    var networkAutoConnect: Boolean
        get() = prefs.getBoolean(KEY_PC_AUTO_CONNECT, true)
        set(value) = prefs.edit().putBoolean(KEY_PC_AUTO_CONNECT, value).apply()

    fun saveNetworkServerUrls(values: List<String>) {
        val normalized = values
            .mapNotNull { normalizeNetworkUrl(it) }
            .distinct()
        prefs.edit()
            .putString(KEY_NETWORK_SERVER_URLS, normalized.joinToString("\n"))
            .putString(KEY_NETWORK_SERVER_URL, normalized.firstOrNull())
            .apply()
    }

    fun markNetworkServerUrlSuccess(value: String) {
        if (pairedComputer != null) return
        val normalized = normalizeNetworkUrl(value) ?: return
        val reordered = listOf(normalized) + readNetworkServerUrls().filterNot { it == normalized }
        prefs.edit()
            .putString(KEY_NETWORK_SERVER_URLS, reordered.joinToString("\n"))
            .putString(KEY_NETWORK_SERVER_URL, normalized)
            .apply()
    }

    private fun readNetworkServerUrls(): List<String> {
        val stored = prefs.getString(KEY_NETWORK_SERVER_URLS, null)
        val rawValues = if (stored != null) {
            stored.split('\n')
        } else {
            listOf(prefs.getString(KEY_NETWORK_SERVER_URL, "").orEmpty())
        }
        return rawValues.mapNotNull { normalizeNetworkUrl(it) }.distinct()
    }

    private fun normalizeNetworkUrl(value: String): String? {
        val trimmed = value.trim()
        if (trimmed.isBlank()) return null
        return runCatching { PcMediaServerClient.normalizeServerUrl(trimmed) }.getOrNull()
    }

    var networkThumbCacheLimitGb: Int
        get() = prefs.getInt(KEY_NETWORK_THUMB_CACHE_LIMIT_GB, 5).coerceIn(1, 30)
        set(value) = prefs.edit().putInt(KEY_NETWORK_THUMB_CACHE_LIMIT_GB, value.coerceIn(1, 30)).apply()

    var networkAutoRefresh: Boolean
        get() = prefs.getBoolean(KEY_NETWORK_AUTO_REFRESH, true)
        set(value) = prefs.edit().putBoolean(KEY_NETWORK_AUTO_REFRESH, value).apply()

    var networkRetryCount: Int
        get() = prefs.getInt(KEY_NETWORK_RETRY_COUNT, 2).coerceIn(0, 3)
        set(value) = prefs.edit().putInt(KEY_NETWORK_RETRY_COUNT, value.coerceIn(0, 3)).apply()

    var randomPlayLimit: Int
        get() = prefs.getInt(KEY_RANDOM_PLAY_LIMIT, RANDOM_LIMIT_ALL)
        set(value) = prefs.edit().putInt(KEY_RANDOM_PLAY_LIMIT, value).apply()

    var randomBiasMode: Int
        get() = prefs.getInt(KEY_RANDOM_BIAS_MODE, RANDOM_BIAS_UNIFORM)
        set(value) = prefs.edit().putInt(KEY_RANDOM_BIAS_MODE, value).apply()

    var randomHistoryEnabled: Boolean
        get() = prefs.getBoolean(KEY_RANDOM_HISTORY_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_RANDOM_HISTORY_ENABLED, value).apply()

    /** Prevents repeats inside the current playlist until the eligible cycle is complete. */
    var randomNoRepeatEnabled: Boolean
        get() = prefs.getBoolean(KEY_RANDOM_NO_REPEAT_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_RANDOM_NO_REPEAT_ENABLED, value).apply()

    var doubleTapSeekZone: Int
        get() = prefs.getInt(KEY_DOUBLE_TAP_SEEK_ZONE, DOUBLE_TAP_ZONE_EDGE_20)
        set(value) = prefs.edit().putInt(KEY_DOUBLE_TAP_SEEK_ZONE, value).apply()

    fun randomHistorySet(): MutableSet<String> {
        return prefs.getStringSet(KEY_RANDOM_HISTORY_SET, emptySet())?.toMutableSet() ?: mutableSetOf()
    }

    fun isInRandomHistory(uri: String): Boolean = randomHistorySet().contains(uri)

    fun addRandomHistory(uri: String) {
        if (uri.isBlank()) return
        val set = randomHistorySet()
        set.add(uri)
        prefs.edit().putStringSet(KEY_RANDOM_HISTORY_SET, set).apply()
    }

    fun removeRandomHistory(uri: String) {
        val set = randomHistorySet()
        set.remove(uri)
        prefs.edit().putStringSet(KEY_RANDOM_HISTORY_SET, set).apply()
    }

    fun clearRandomHistory() {
        prefs.edit().putStringSet(KEY_RANDOM_HISTORY_SET, emptySet()).apply()
    }

    fun randomHistoryCount(): Int = randomHistorySet().size

    fun favoriteSet(): MutableSet<String> {
        return prefs.getStringSet(KEY_FAVORITE_SET, emptySet())?.toMutableSet() ?: mutableSetOf()
    }

    fun isFavorite(uri: String): Boolean = favoriteSet().contains(uri)

    fun addFavorite(uri: String) {
        if (uri.isBlank()) return
        val set = favoriteSet()
        set.add(uri)
        prefs.edit().putStringSet(KEY_FAVORITE_SET, set).apply()
    }

    fun removeFavorite(uri: String) {
        val set = favoriteSet()
        set.remove(uri)
        prefs.edit().putStringSet(KEY_FAVORITE_SET, set).apply()
    }

    fun clearFavorites() {
        prefs.edit().putStringSet(KEY_FAVORITE_SET, emptySet()).apply()
    }

    fun favoriteCount(): Int = favoriteSet().size

    companion object {
        const val VIEW_LIST = 0
        const val VIEW_GRID_2 = 2
        const val VIEW_GRID_3 = 3
        const val VIEW_GRID_4 = 4

        const val PLAY_STOP = 0
        const val PLAY_NEXT = 1
        const val PLAY_RANDOM = 2
        const val PLAY_LOOP_ONE = 3

        const val DECODER_HARDWARE = 0
        const val DECODER_SOFTWARE = 1

        const val SWIPE_SEEK_FAST = 0
        const val SWIPE_SEEK_MEDIUM = 1
        const val SWIPE_SEEK_SLOW = 2
        const val SWIPE_SEEK_CUSTOM = 3

        const val DEFAULT_NETWORK_SERVER_URL = "http://192.168.31.20:8787/"

        const val GRID_RATIO_16_9 = 0
        const val GRID_RATIO_1_1 = 1
        const val GRID_RATIO_FILL = 2

        const val CONTROL_MINIMAL = 0
        const val CONTROL_COMPACT = 1
        const val CONTROL_CLASSIC = 2
        const val CONTROL_CINEMA = 3

        const val PREVIEW_PERFORMANCE = 0
        const val PREVIEW_BALANCED = 1
        const val PREVIEW_SMOOTH = 2
        const val PREVIEW_INSTANT = 3

        const val ALBUM_SORT_MANUAL = 0
        const val ALBUM_SORT_LATEST = 1
        const val ALBUM_SORT_NAME = 2
        const val ALBUM_SORT_COUNT = 3
        const val ALBUM_SORT_OLDEST = 4
        const val ALBUM_SORT_NAME_DESC = 5
        const val ALBUM_SORT_COUNT_ASC = 6
        const val ALBUM_SORT_SIZE = 7
        const val ALBUM_SORT_SIZE_ASC = 8

        const val VIDEO_SORT_LATEST = 0
        const val VIDEO_SORT_NAME = 1
        const val VIDEO_SORT_DURATION = 2
        const val VIDEO_SORT_SIZE = 3
        const val VIDEO_SORT_OLDEST = 4
        const val VIDEO_SORT_SIZE_ASC = 5
        const val VIDEO_SORT_DURATION_ASC = 6
        const val VIDEO_SORT_PATH = 7
        const val VIDEO_SORT_TYPE = 8
        const val VIDEO_SORT_NAME_DESC = 9
        const val VIDEO_SORT_GROUP_RANDOM = 10
        const val VIDEO_SORT_PATH_DESC = 11
        const val VIDEO_SORT_TYPE_DESC = 12

        const val ORIENTATION_AUTO = 0
        const val ORIENTATION_LANDSCAPE = 1
        const val ORIENTATION_PORTRAIT = 2

        const val PREVIEW_HIDE_INSTANT = 0
        const val PREVIEW_HIDE_FAST = 1

        const val DOUBLE_TAP_ZONE_EDGE_15 = 0
        const val DOUBLE_TAP_ZONE_EDGE_20 = 1
        const val DOUBLE_TAP_ZONE_EDGE_25 = 2
        const val DOUBLE_TAP_ZONE_THIRDS = 3

        const val LANDSCAPE_DENSITY_STANDARD = 0
        const val LANDSCAPE_DENSITY_MORE = 1
        const val LANDSCAPE_DENSITY_MAX = 2

        const val FOLDER_MODE_EXPLORER = 0
        const val FOLDER_MODE_FLATTEN = 1

        const val RANDOM_LIMIT_ALL = 0
        const val RANDOM_LIMIT_500 = 500
        const val RANDOM_LIMIT_1000 = 1000
        const val RANDOM_LIMIT_1500 = 1500
        const val RANDOM_LIMIT_2000 = 2000
        const val RANDOM_LIMIT_3000 = 3000

        const val RANDOM_BIAS_UNIFORM = 0
        const val RANDOM_BIAS_FRONT = 1
        const val RANDOM_BIAS_BACK = 2

        private const val KEY_VIEW_MODE = "view_mode"
        private const val KEY_PLAYBACK_MODE = "playback_mode"
        private const val KEY_DECODER_MODE = "decoder_mode"
        private const val KEY_LONG_PRESS_SPEED = "long_press_speed"
        private const val KEY_SKIP_SECONDS = "skip_seconds"
        private const val KEY_SWIPE_SEEK_MODE = "swipe_seek_mode"
        private const val KEY_SWIPE_SEEK_PERCENT = "swipe_seek_percent"
        private const val KEY_SMART_SEEK_ENABLED = "smart_seek_enabled"
        private const val KEY_DEFAULT_RESIZE_MODE = "default_resize_mode"
        private const val KEY_AUTO_HIDE_MILLIS = "auto_hide_millis"
        private const val KEY_REMEMBER_PROGRESS = "remember_progress"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        private const val KEY_AUTO_PLAY_ON_OPEN = "auto_play_on_open"
        private const val KEY_PAUSE_ON_BACKGROUND = "pause_on_background"
        private const val KEY_SHOW_FILE_INFO = "show_file_info"
        private const val KEY_START_IN_ALBUM_PAGE = "start_in_album_page"
        private const val KEY_STARTUP_PAGE = "startup_page"
        private const val KEY_GRID_THUMB_RATIO = "grid_thumb_ratio"
        private const val KEY_GRID_SHOW_NAME = "grid_show_name"
        private const val KEY_SHOW_VIDEO_NAME_OVERLAY = "show_video_name_overlay"
        // Start upgrades in Cinema; the legacy layouts remain selectable.
        private const val KEY_PLAYER_CONTROL_STYLE = "player_control_style_v308"
        private const val KEY_SEEK_PREVIEW_MODE = "seek_preview_mode"
        private const val KEY_SEEK_PREVIEW_ENABLED = "seek_preview_enabled"
        private const val KEY_ALBUM_SORT_MODE = "album_sort_mode"
        private const val KEY_ALBUM_MANUAL_ORDER = "album_manual_order"
        private const val KEY_UI_ANIMATION_ENABLED = "ui_animation_enabled"
        private const val KEY_PLAYER_SAFE_MARGIN_DP = "player_safe_margin_dp"
        private const val KEY_DOUBLE_TAP_SEEK_SECONDS = "double_tap_seek_seconds"
        private const val KEY_DOUBLE_TAP_SEEK_ENABLED = "double_tap_seek_enabled"
        private const val KEY_PLAYER_ORIENTATION_MODE = "player_orientation_mode"
        private const val KEY_SEEK_PREVIEW_DISAPPEAR_MODE = "seek_preview_disappear_mode"
        private const val KEY_PLAYER_HINT_ENABLED = "player_hint_enabled"
        private const val KEY_APP_SAFE_MARGIN_DP = "app_safe_margin_dp"
        private const val KEY_VIDEO_SORT_MODE = "video_sort_mode"
        private const val KEY_SEARCH_BAR_ENABLED = "search_bar_enabled"
        private const val KEY_LANDSCAPE_DENSITY_MODE = "landscape_density_mode"
        private const val KEY_FOLDER_BROWSE_MODE = "folder_browse_mode"
        private const val KEY_LOCAL_FOLDER_URI = "local_folder_uri"
        private const val KEY_NETWORK_SERVER_URL = "network_server_url"
        private const val KEY_NETWORK_SERVER_URLS = "network_server_urls"
        private const val KEY_PAIRED_PC = "paired_pc"
        private const val KEY_PC_AUTO_CONNECT = "pc_auto_connect"
        private const val KEY_NETWORK_THUMB_CACHE_LIMIT_GB = "network_thumb_cache_limit_gb"
        private const val KEY_NETWORK_AUTO_REFRESH = "network_auto_refresh"
        private const val KEY_NETWORK_RETRY_COUNT = "network_retry_count"
        private const val KEY_RANDOM_PLAY_LIMIT = "random_play_limit"
        private const val KEY_RANDOM_BIAS_MODE = "random_bias_mode"
        private const val KEY_RANDOM_HISTORY_ENABLED = "random_history_enabled"
        private const val KEY_RANDOM_HISTORY_SET = "random_history_set"
        private const val KEY_RANDOM_NO_REPEAT_ENABLED = "random_no_repeat_enabled"
        private const val KEY_DOUBLE_TAP_SEEK_ZONE = "double_tap_seek_zone"
        private const val KEY_FAVORITE_SET = "favorite_set"
        private const val KEY_THEME_MODE_V5 = "theme_mode_v5"
        private const val KEY_AUDIO_BOOST_V5 = "audio_boost_v5"
        private const val KEY_AUDIO_EQ_PRESET_V5 = "audio_eq_preset_v5"
        private const val KEY_INTRO_SKIP_SEC_V6 = "intro_skip_sec_v6"
        private const val KEY_OUTRO_SKIP_SEC_V6 = "outro_skip_sec_v6"
        private const val KEY_HIDDEN_ALBUMS_V6 = "hidden_albums_v6"
        private const val KEY_AI_SUB_ENABLED_V7 = "ai_sub_enabled_v7"
        private const val KEY_AI_SUB_SRC_LANG_V7 = "ai_sub_src_lang_v7"
        private const val KEY_AI_SUB_TGT_LANG_V7 = "ai_sub_tgt_lang_v7"
        private const val KEY_AI_SUB_DISPLAY_MODE_V7 = "ai_sub_display_mode_v7"
        private const val KEY_AI_SUB_ENGINE_MODE_V7 = "ai_sub_engine_mode_v7"
        private const val KEY_AI_SUB_PRESET_V7 = "ai_sub_preset_v7"
        private const val KEY_AI_SUB_FONT_SIZE_V7 = "ai_sub_font_size_v7"
        private const val KEY_AI_SUB_BOTTOM_PCT_V7 = "ai_sub_bottom_pct_v7"
        private const val KEY_AI_SUB_BG_OPACITY_V7 = "ai_sub_bg_opacity_v7"
        private const val KEY_AI_SUB_OUTLINE_V7 = "ai_sub_outline_v7"
        private const val KEY_AI_SUB_TEXT_COLOR_V7 = "ai_sub_text_color_v7"
    }
}
