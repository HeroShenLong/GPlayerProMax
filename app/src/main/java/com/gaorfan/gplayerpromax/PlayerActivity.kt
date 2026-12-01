package com.gaorfan.gplayerpromax

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.util.LruCache
import android.util.Rational
import android.util.TypedValue
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media as VlcMedia
import org.videolan.libvlc.MediaPlayer as VlcMediaPlayer
import org.videolan.libvlc.interfaces.IMedia as VlcIMedia
import org.videolan.libvlc.util.VLCVideoLayout
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sqrt
import kotlin.math.max
import kotlin.math.min
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.Locale
import java.net.HttpURLConnection
import java.net.URL

@UnstableApi
class PlayerActivity : ComponentActivity() {

    private var playerInsets = Insets.NONE
    private lateinit var playerRoot: View
    private lateinit var playerView: PlayerView
    private lateinit var videoTouchSurface: View
    private lateinit var vlcVideoLayout: VLCVideoLayout
    private lateinit var playPauseButton: ImageButton
    private lateinit var currentTimeText: TextView
    private var durationText: TextView? = null
    private var seekBar: SeekBar? = null
    private var cinemaScrubber: CinemaScrubberView? = null
    private lateinit var miniSeekBar: ProgressBar
    private var playOrderButton: TextView? = null
    private lateinit var speedButton: TextView
    private var resizeButton: TextView? = null
    private lateinit var gestureHintText: TextView
    private lateinit var videoTitleText: TextView
    private var cinemaMetaText: TextView? = null
    private var albumTitleText: TextView? = null
    private lateinit var topControls: View
    private var topRightActions: View? = null
    private lateinit var bottomControls: View
    private lateinit var controlRow: View
    private var randomHistoryButton: TextView? = null
    private lateinit var favoriteButton: View
    private lateinit var lockButton: ImageButton
    private var pipButton: View? = null
    private var screenshotButton: View? = null
    private lateinit var playerToolsButton: View
    private var playerOrientationToggleButton: TextView? = null
    private var decoderModeButton: TextView? = null
    private var seekModeButton: TextView? = null
    private var cinemaTopScrim: View? = null
    private var cinemaBottomScrim: View? = null
    private var cinemaPrevButton: View? = null
    private var cinemaNextButton: View? = null
    private var cinemaStoryboardButton: View? = null
    private var cinemaQueueDrawerButton: View? = null
    private var cinemaTrackButton: View? = null
    private var cinemaFrameStepRow: View? = null
    private var frameStepBackButton: View? = null
    private var frameStepForwardButton: View? = null
    private var ambientGlowView: AmbientGlowView? = null
    private var cinemaColorFilterOverlay: View? = null
    private var aiSubtitleOverlay: AiSubtitleOverlayView? = null
    private var aiSubtitleController: AiSubtitleController? = null
    private var lastDetectedAiLang: String = ""
    private var langPillEmphasizeUntilMs: Long = 0L
    private var aiLangAnnouncedForCurrentVideo: Boolean = false
    private var playerGestureOverlay: PlayerGestureOverlay? = null
    private var bufferingOverlay: View? = null
    private var bufferingLabel: TextView? = null
    private var seekPreviewPrecision: TextView? = null
    private lateinit var seekPreviewPanel: View
    private lateinit var transformResetButton: TextView
    private lateinit var seekPreviewImage: ImageView
    private lateinit var seekPreviewTime: TextView
    private var playbackToolSheet: PlaybackToolSheet? = null
    private var storyboardSheet: StoryboardSheet? = null
    private var playlistSideDrawer: PlaylistSideDrawer? = null

    // V5.0 / V6.0 Pro subsystems
    private val audioFxController = AudioFxController()
    private var mediaSession: MediaSession? = null
    private var externalSubtitleUri: Uri? = null
    private var externalSubtitleName: String = ""
    private var videoMirrored = false
    private var backgroundAudioMode = false
    private var inPipMode = false
    private var introSkippedForCurrent = false
    private var outroSkipTriggeredForCurrent = false
    private var activeVideoWidth = 0
    private var activeVideoHeight = 0
    private var activeVideoFps = 0f
    private var activeVideoFormat: Format? = null
    private var activeAudioFormat: Format? = null
    private var doubleTapAccumSeconds = 0
    private var doubleTapLastRight: Boolean? = null
    private var doubleTapResetDeadlineMs = 0L
    private var swipePrecisionLabel = ""
    private var lastSwipeX = 0f
    private var swipeAccumDeltaMs = 0.0

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_PIP_CONTROL) return
            when (intent.getIntExtra(EXTRA_PIP_ACTION, -1)) {
                PIP_ACTION_TOGGLE -> {
                    togglePlayPause()
                    updatePipParams()
                }
                PIP_ACTION_PREV -> if (playlistIndex > 0) playAt(playlistIndex - 1)
                PIP_ACTION_NEXT -> if (playlistIndex < playlistUris.lastIndex) playAt(playlistIndex + 1)
            }
        }
    }

    private var player: ExoPlayer? = null
    private var libVlc: LibVLC? = null
    private var vlcPlayer: VlcMediaPlayer? = null
    private var usingVlcFallback = false
    private var vlcShouldPlay = true
    private var pendingVlcSeekMs = 0L
    private var activePlayerUri: Uri? = null
    /** Absolute position represented by the current server-side transcode stream. */
    private var activeTranscodeOffsetMs = 0L
    private var knownRemoteDurationMs = 0L
    private var remoteDurationRequestToken = 0
    private val remoteDurationCache = mutableMapOf<String, Long>()
    private val attemptedTranscodeUris = mutableSetOf<String>()
    private val attemptedAudioCompatUris = mutableSetOf<String>()
    private val attemptedTranscodeStartupRecoveryUris = mutableSetOf<String>()
    private val attemptedVlcUris = mutableSetOf<String>()
    private var currentVideoHasNoAudioTrack = false
    private var noAudioHintShownForCurrent = false
    private val attemptedVlcSoftwareUris = mutableSetOf<String>()
    private val attemptedNetworkUris = mutableSetOf<String>()
    private var playbackMemory: PlaybackMemory? = null
    private lateinit var playbackJournal: PlaybackJournal
    private var activeJournalMedia: JournalMedia? = null
    private var journalFinished = false
    private var nextJournalCheckpoint = 0L
    private var requestedStartPositionMs: Long? = null
    private lateinit var audioManager: AudioManager
    private var settings: AppSettings? = null
    private var cinemaControls = false
    private var cinemaPreviewHeight = 0

    private val mainHandler = Handler(Looper.getMainLooper())
    private var isDraggingSeekBar = false
    private var controlsVisible = true
    private var currentUri: Uri? = null

    private val speedSteps = playbackSpeeds
    private var speedIndex = 2
    private var normalSpeedBeforeHold = 1.0f
    private var longPressActive = false
    private var suppressNextTapAfterLongPress = false
    private var longPressRunnable: Runnable? = null
    private val segmentRepeat = SegmentRepeat()
    private var sleepDeadlineMs = 0L
    private val sleepTimer = Runnable { applySleepTimerIfDue() }
    private var lastTapUptime = 0L
    private var lastTapX = 0f
    private var lastTapY = 0f
    private var suppressNextSingleTap = false
    private var playbackEndHandled = false

    private val resizeModes = intArrayOf(
        AspectRatioFrameLayout.RESIZE_MODE_FIT,
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
        AspectRatioFrameLayout.RESIZE_MODE_FILL,
        AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH,
        AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT
    )
    private val resizeLabels = arrayOf("适应", "填满", "拉伸", "宽屏", "竖屏")
    private var resizeIndex = 1

    private val ambientGlowRunnable = object : Runnable {
        override fun run() {
            sampleAmbientGlowFrame()
            mainHandler.postDelayed(this, 360L)
        }
    }

    private lateinit var gestureDetector: GestureDetector
    private var gestureMode = GestureMode.NONE
    private var downX = 0f
    private var downY = 0f
    private var startPositionMs = 0L
    private var previewSeekMs = 0L
    private var startBrightness = 0.5f
    private var startVolume = 0
    private var maxVolume = 1
    private var previewExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val seekPreviewEngine: SeekPreviewEngine by lazy { SeekPreviewEngine(applicationContext) }
    private var seekPreviewHasRenderedBitmap = false
    private var cinemaRotationAnimator: CinemaRotationAnimator? = null

    private var playlistUris: List<Uri> = emptyList()
    private var playlistTitles: List<String> = emptyList()
    private var playlistIndex: Int = 0
    private var albumTitle: String = "播放列表"
    private val randomCycleTracker = RandomCycleTracker()

    private var transformGestureActive = false
    private var suppressSingleTouchAfterTransform = false
    private var transformLastDistance = 1f
    private var transformLastAngle = 0f
    private var transformLastFocusX = 0f
    private var transformLastFocusY = 0f
    private var videoScale = 1f
    private var videoRotation = 0f
    private var videoTranslationX = 0f
    private var videoTranslationY = 0f
    private var interactionLocked = false
    private var suppressControlsUntilMs: Long = 0L
    private var suppressAutoControlsDuringSeek = false
    private var resumePlaybackAfterBackground = false
    private var playerViewNeedsReattach = false

    /**
     * Media3 remains the fast path for ordinary MP4/H.264 files. Older containers and files
     * whose names advertise a high-risk codec go directly through LibVLC's FFmpeg pipeline,
     * avoiding the common "audio only/black video/mosaic" result from a broken MediaCodec.
     */
    private val compatibilityVlcExtensions = setOf(
        ".avi", ".wmv", ".asf", ".rm", ".rmvb", ".flv", ".vob",
        ".mpg", ".mpeg", ".mpe", ".ts", ".m2ts", ".mts", ".mxf",
        ".ogv", ".divx", ".3gp", ".3g2", ".mkv", ".mov", ".m4v", ".webm",
        ".hevc", ".264", ".265"
    )

    private val softwareDecodeMarkers = setOf(
        "hevc", "h265", "x265", "10bit", "10-bit", "hi10p", "vc-1", "vc1",
        "mpeg-2", "mpeg2", "divx", "wmv", "rmvb"
    )

    private val progressRunnable = object : Runnable {
        override fun run() {
            updateProgress()
            applySleepTimerIfDue()
            val now = SystemClock.elapsedRealtime()
            if (now >= nextJournalCheckpoint && playbackIsPlaying() && !isDraggingSeekBar && gestureMode != GestureMode.SEEK) {
                checkpointJournal()
            }
            if (segmentRepeat.endMs != null && playbackIsPlaying() && !isDraggingSeekBar &&
                gestureMode != GestureMode.SEEK
            ) {
                segmentRepeat.nextSeek(playbackPositionMs(), SystemClock.elapsedRealtime())?.let(::playbackSeekTo)
            }
            if (!outroSkipTriggeredForCurrent && playbackIsPlaying() && !isDraggingSeekBar &&
                gestureMode != GestureMode.SEEK && segmentRepeat.endMs == null &&
                (cfg().playbackMode == AppSettings.PLAY_NEXT || cfg().playbackMode == AppSettings.PLAY_RANDOM) &&
                playlistUris.size > 1
            ) {
                val outroSec = cfg().outroSkipSeconds
                if (IntroOutroPolicy.shouldTriggerOutroSkip(playbackPositionMs(), playbackDurationMs(), outroSec)) {
                    outroSkipTriggeredForCurrent = true
                    showGestureHint("已智能跳过片尾 · 下一集")
                    handlePlaybackEnded()
                }
            }
            val aiActive = aiSubtitleController?.isEnabled() == true
            mainHandler.postDelayed(this, if (segmentRepeat.endMs != null || aiActive) 150L else 500L)
        }
    }

    private val hideControlsRunnable = Runnable {
        if (playbackToolSheet?.isShowing != true && playbackIsPlaying()) hideControls()
    }

    private val hideHintRunnable = Runnable {
        gestureHintText.visibility = View.GONE
    }

    private val hidePreviewRunnable = Runnable {
        seekPreviewPanel.visibility = View.GONE
    }

    private val hideMiniSeekBarRunnable = Runnable {
        miniSeekBar.visibility = View.GONE
        if (cinemaControls) updateTransformResetButton()
    }

    private val hideAiLangPillRunnable = Runnable {
        langPillEmphasizeUntilMs = 0L
        refreshAiDetectedLanguagePill()
    }

    private val resumeVlcAfterSeekRunnable = Runnable {
        val candidate = vlcPlayer ?: return@Runnable
        if (usingVlcFallback && vlcShouldPlay) {
            runCatching { candidate.play() }
        }
    }

    private var exoRenderedFirstFrame = false
    private var remoteExoLastPositionMs = -1L
    private var remoteExoStallCount = 0
    private var vlcWatchdogStartPositionMs = 0L

    /**
     * A network decoder can report READY/PLAYING while its clock has stopped advancing.
     * That state does not always emit ExoPlayer's error callback, so keep a small watchdog
     * for direct remote playback and fall back to the PC's FFmpeg stream when necessary.
     */
    private val remotePlaybackStallRunnable = object : Runnable {
        override fun run() {
            val exoPlayer = player
            val sourceUri = currentUri
            val activeUri = activePlayerUri
            if (exoPlayer == null || player !== exoPlayer || usingVlcFallback ||
                sourceUri == null || activeUri == null || !isRemoteMediaUri(activeUri) ||
                !exoPlayer.playWhenReady || exoPlayer.playbackState == Player.STATE_ENDED
            ) return

            val position = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (remoteExoLastPositionMs >= 0L && position <= remoteExoLastPositionMs + 250L) {
                remoteExoStallCount++
            } else {
                remoteExoStallCount = 0
            }
            remoteExoLastPositionMs = position

            if (remoteExoStallCount >= 2) {
                val transcodeUri = transcodeUriFor(sourceUri, position)
                if (transcodeUri != null && attemptedTranscodeUris.add(sourceUri.toString())) {
                    showGestureHint("电脑视频卡顿，正在切换电脑兼容转码")
                    retryExoWithUri(transcodeUri, 0L, shouldPlay = true)
                    return
                }
                remoteExoStallCount = 0
            }
            mainHandler.postDelayed(this, 3500L)
        }
    }

    /**
     * LibVLC can also remain alive without producing a frame for a remote legacy/HEVC file.
     * Give it a bounded startup window, then use the same server-side transcode path instead
     * of leaving the user on a frozen screen indefinitely.
     */
    private val vlcPlaybackWatchdogRunnable = Runnable {
        val candidate = vlcPlayer ?: return@Runnable
        val sourceUri = currentUri ?: return@Runnable
        val activeUri = activePlayerUri ?: return@Runnable
        if (!usingVlcFallback || !vlcShouldPlay || !isRemoteMediaUri(activeUri)) return@Runnable

        val position = runCatching { candidate.time }.getOrDefault(0L).coerceAtLeast(0L)
        if (position <= vlcWatchdogStartPositionMs + 1000L) {
            attemptTranscodeAfterVlcFailure(candidate)
        }
    }

    private val exoVideoWatchdogRunnable = Runnable {
        val exoPlayer = player ?: return@Runnable
        val sourceUri = currentUri ?: return@Runnable
        if (usingVlcFallback || exoRenderedFirstFrame || player !== exoPlayer) return@Runnable
        if (!exoPlayer.playWhenReady && !exoPlayer.isPlaying) return@Runnable

        val sourceKey = sourceUri.toString()
        val resumePosition = exoAbsolutePositionMs(exoPlayer)
        val shouldPlay = exoPlayer.playWhenReady || exoPlayer.isPlaying

        if (isTranscodedMediaUri(activePlayerUri)) {
            // If FFmpeg did not produce a frame, give the same source one clean restart. A
            // second startup failure must advance the playlist instead of falling back to the
            // original HEVC URL and appearing to replay the current item forever.
            if (attemptedTranscodeStartupRecoveryUris.add(sourceKey)) {
                val restartUri = transcodeUriFor(sourceUri, resumePosition)
                if (restartUri != null) {
                    showGestureHint("电脑转码未出画面，正在重试一次")
                    retryExoWithUri(restartUri, 0L, shouldPlay)
                    return@Runnable
                }
            }
            if (attemptNetworkAddressFallback(exoPlayer)) return@Runnable
            showGestureHint("电脑转码未出画面，正在播放下一个")
            handlePlaybackEnded()
            return@Runnable
        }

        // For computer videos, FFmpeg on the PC has access to a much wider set of codecs and
        // containers than the phone's MediaCodec/LibVLC build. Prefer it before trying another
        // phone decoder when the remote stream has not produced a frame.
        val transcodeUri = transcodeUriFor(sourceUri, resumePosition)
        if (isRemoteMediaUri(sourceUri) && transcodeUri != null && attemptedTranscodeUris.add(sourceKey)) {
            showGestureHint("视频画面未输出，正在切换电脑兼容转码")
            retryExoWithUri(transcodeUri, 0L, shouldPlay)
            return@Runnable
        }

        if (!attemptedVlcUris.add(sourceKey)) return@Runnable
        showGestureHint("视频画面未输出，正在切换兼容软解")
        // A ready player with no rendered frame is usually a broken hardware video decoder.
        // Go straight to software VLC here instead of repeating the same hardware path.
        attemptedVlcSoftwareUris.add(sourceKey)
        startVlcFallback(sourceUri, resumePosition, shouldPlay, forceSoftware = true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        settings = AppSettings(this)
        cinemaControls = cfg().playerControlStyle == AppSettings.CONTROL_CINEMA
        applyOrientationMode()
        playbackMemory = PlaybackMemory(this)
        playbackJournal = PlaybackJournal(this)
        requestedStartPositionMs = intent.getLongExtra(EXTRA_START_POSITION_MS, -1L).takeIf { it >= 0L }
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        maxVolume = max(1, audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
        registerBackGestureCallback()

        try {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            DisplayOptimizer.applyFlagshipDisplayProfile(this)
            LiquidGlass.enableSeamlessRotation(this)
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            setContentView(if (cinemaControls) R.layout.activity_player_cinema else R.layout.activity_player)

            bindViews()
            setupMediaSession()
            registerPipReceiver()
            setupControls()
            setupGestures()
            loadIntentPlaylist()
            setupPlayer()
            applySubtitleAppearance()
            applyCinemaColorFilter()
            applyAmbientGlowState()
            hideSystemUi()
        } catch (t: Throwable) {
            Toast.makeText(this, "播放器初始化失败：${t.message ?: "未知错误"}", Toast.LENGTH_LONG).show()
            safeReleasePlayer()
            finish()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedStartPositionMs = intent.getLongExtra(EXTRA_START_POSITION_MS, -1L).takeIf { it >= 0L }
        loadIntentPlaylist()
        if (playlistUris.isNotEmpty()) {
            playAt(playlistIndex, showResumeHint = true)
        }
    }

    private fun cfg(): AppSettings = settings ?: AppSettings(this).also { settings = it }

    private fun applyOrientationMode() {
        requestedOrientation = when (cfg().playerOrientationMode) {
            AppSettings.ORIENTATION_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            AppSettings.ORIENTATION_PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        }
    }

    private fun registerBackGestureCallback() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (playlistSideDrawer?.isOpen == true) {
                    playlistSideDrawer?.close()
                    return
                }
                clearRandomCycleMemory()
                finishWithCinemaTransition()
            }
        })
    }

    private fun finishWithCinemaTransition() {
        finish()
        if (cfg().uiAnimationEnabled) {
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.anim_library_resume, R.anim.anim_player_exit)
        }
    }

    private fun applySafeMargins() {
        if (cinemaControls) {
            applyCinemaSafeMargins()
            return
        }
        val configuration = resources.configuration
        val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val width = configuration.screenWidthDp
        val configured = cfg().playerSafeMarginDp.coerceIn(18, 52)
        val side = minOf(configured, ((width - 288) / 2).coerceAtLeast(6))
        val left = playerInsets.left + dp(side)
        val right = playerInsets.right + dp(side)
        val edge = if (landscape) (configured * 0.55f).toInt().coerceIn(14, 26) else 12
        val top = playerInsets.top + dp(if (landscape) edge else (configured + 14).coerceAtLeast(50))
        val bottom = playerInsets.bottom + dp(if (landscape) edge else side)
        playerOrientationToggleButton?.text = if (landscape) "竖屏" else "横屏"

        setOverlayMargins(topControls, start = left, top = top)
        val titleSpace = width - ((left + right) / resources.displayMetrics.density).toInt() - 188
        videoTitleText.maxWidth = dp(titleSpace.coerceIn(24, if (landscape) 270 else 210))
        albumTitleText?.maxWidth = videoTitleText.maxWidth
        decoderModeButton?.let { setOverlayMargins(it, end = right, top = top) }
        seekModeButton?.let { setOverlayMargins(it, end = right, top = top + dp(40)) }
        setOverlayMargins(playerToolsButton, end = right + dp(78), top = top + dp(40))
        setOverlayMargins(bottomControls, start = left, end = right, bottom = bottom)
        setOverlayMargins(lockButton, start = left + if (landscape) dp(12) else 0)
        setOverlayMargins(favoriteButton, end = right)
        setOverlayMargins(gestureHintText, top = playerInsets.top + dp(84))
        updateResetButtonPosition()

        // Keep the old single row. Only squeeze its chips on widths where they would clip.
        val rowWidth = width - ((left + right) / resources.displayMetrics.density).toInt() - 24
        val tight = rowWidth < 380
        val clockWidth = if (tight && cfg().playerControlStyle == AppSettings.CONTROL_CLASSIC) 42 else 48
        for (clock in listOfNotNull(currentTimeText, durationText)) {
            clock.layoutParams = clock.layoutParams.apply { this.width = dp(clockWidth) }
            val maxTextSize = (11 * configuration.fontScale).toInt().coerceIn(11, 16)
            clock.setAutoSizeTextTypeUniformWithConfiguration(7, maxTextSize, 1, android.util.TypedValue.COMPLEX_UNIT_DIP)
        }
        val timeGap = if (tight) 4 else 0
        durationText?.let { clock ->
            clock.layoutParams = (clock.layoutParams as LinearLayout.LayoutParams).apply {
                marginStart = dp(timeGap)
                marginEnd = dp(timeGap)
            }
        }
        val chips = listOfNotNull(playOrderButton, speedButton, resizeButton, playerOrientationToggleButton)
            .filter { it.visibility == View.VISIBLE }
        val reserved = 34 + 10 + (clockWidth + timeGap) * 2 +
            (chips.size - 1).coerceAtLeast(0) * (if (tight) 4 else 8)
        val chipWidth = ((rowWidth - reserved) / chips.size.coerceAtLeast(1)).coerceIn(28, 54)
        for (chip in chips) {
            chip.layoutParams = (chip.layoutParams as LinearLayout.LayoutParams).apply {
                this.width = dp(chipWidth)
                marginEnd = if (chip != chips.last()) dp(if (tight) 4 else 8) else 0
                marginStart = 0
            }
        }
        val previewWidth = minOf(244, (width - 32).coerceAtLeast(128))
        seekPreviewPanel.layoutParams = seekPreviewPanel.layoutParams.apply { this.width = dp(previewWidth) }
    }

    private fun applyCinemaSafeMargins() {
        val configuration = resources.configuration
        val density = resources.displayMetrics.density
        // The measured root includes the cutout area in edge-to-edge mode. Use
        // configuration dimensions only before the root has been laid out.
        val rootWidth = playerRoot.width.takeIf { it > 0 } ?: dp(configuration.screenWidthDp)
        val rootHeight = playerRoot.height.takeIf { it > 0 } ?: dp(configuration.screenHeightDp)
        val geometry = cinemaOverlayGeometry(
            configuredMargin = cfg().playerSafeMarginDp,
            safeWidth = ((rootWidth - playerInsets.left - playerInsets.right) / density).toInt(),
            fullWidth = (rootWidth / density).toInt(),
            fullHeight = (rootHeight / density).toInt()
        )
        val startInset = if (playerRoot.layoutDirection == View.LAYOUT_DIRECTION_RTL) playerInsets.right else playerInsets.left
        val endInset = if (playerRoot.layoutDirection == View.LAYOUT_DIRECTION_RTL) playerInsets.left else playerInsets.right
        val start = startInset + dp(geometry.side)
        val end = endInset + dp(geometry.side)
        val top = playerInsets.top + dp(geometry.top)
        val bottom = playerInsets.bottom + dp(geometry.bottom)
        val topRightClusterWidth = if (topRightActions != null) dp(184) else dp(96)
        setOverlayMargins(topControls, start = start, end = end + topRightClusterWidth, top = top)
        topRightActions?.let { setOverlayMargins(it, end = end + dp(46), top = top) }
            ?: setOverlayMargins(favoriteButton, end = end + dp(48), top = top)
        setOverlayMargins(lockButton, end = end, top = top)
        setOverlayMargins(bottomControls, start = start, end = end, bottom = bottom)
        setOverlayMargins(gestureHintText, top = top + dp(58))
        cinemaTopScrim?.let { it.layoutParams = it.layoutParams.apply { height = top + dp(86) } }
        cinemaBottomScrim?.let { it.layoutParams = it.layoutParams.apply { height = bottom + dp(146) } }
        cinemaPreviewHeight = geometry.previewHeight
        seekPreviewPanel.layoutParams = seekPreviewPanel.layoutParams.apply {
            width = dp(geometry.previewWidth)
            if (cfg().seekPreviewEnabled) height = dp(cinemaPreviewHeight)
        }
        updateResetButtonPosition()
    }

    private fun setOverlayMargins(
        view: View,
        start: Int? = null,
        end: Int? = null,
        top: Int? = null,
        bottom: Int? = null
    ) {
        val params = view.layoutParams as FrameLayout.LayoutParams
        if (start != null) params.marginStart = start
        if (end != null) params.marginEnd = end
        if (top != null) params.topMargin = top
        if (bottom != null) params.bottomMargin = bottom
        view.layoutParams = params
    }

    private fun updateResetButtonPosition() {
        val bottom = (bottomControls.layoutParams as FrameLayout.LayoutParams).bottomMargin
        val controlsHeight = if (controlsVisible) bottomControls.height else 0
        val params = transformResetButton.layoutParams as FrameLayout.LayoutParams
        val margin = bottom + controlsHeight + dp(8)
        if (params.bottomMargin != margin) {
            params.bottomMargin = margin
            transformResetButton.layoutParams = params
        }
    }

    private fun bindViews() {
        playerRoot = findViewById(R.id.playerRoot)
        cinemaRotationAnimator = CinemaRotationAnimator(playerRoot).also { anim ->
            anim.captureCurrentState(
                resources.configuration.orientation,
                resources.displayMetrics.widthPixels,
                resources.displayMetrics.heightPixels
            )
        }
        playerView = findViewById(R.id.playerView)
        videoTouchSurface = findViewById(R.id.videoTouchSurface)
        vlcVideoLayout = findViewById(R.id.vlcVideoLayout)
        playPauseButton = findViewById(R.id.playPauseButton)
        currentTimeText = findViewById(R.id.currentTimeText)
        durationText = findViewById(R.id.durationText)
        seekBar = findViewById(R.id.seekBar)
        cinemaScrubber = findViewById(R.id.cinemaScrubber)
        miniSeekBar = findViewById(R.id.miniSeekBar)
        playOrderButton = findViewById(R.id.playOrderButton)
        speedButton = findViewById(R.id.speedButton)
        resizeButton = findViewById(R.id.resizeButton)
        gestureHintText = findViewById(R.id.gestureHintText)
        videoTitleText = findViewById(R.id.videoTitleText)
        cinemaMetaText = findViewById(R.id.cinemaMetaText)
        albumTitleText = findViewById(R.id.albumTitleText)
        topControls = findViewById(R.id.topControls)
        topRightActions = findViewById(R.id.topRightActions)
        bottomControls = findViewById(R.id.bottomControls)
        controlRow = findViewById(R.id.controlRow)
        randomHistoryButton = findViewById(R.id.randomHistoryButton)
        favoriteButton = findViewById(R.id.favoriteButton)
        lockButton = findViewById(R.id.lockButton)
        pipButton = findViewById(R.id.pipButton)
        screenshotButton = findViewById(R.id.screenshotButton)
        playerOrientationToggleButton = findViewById(R.id.playerOrientationToggleButton)
        decoderModeButton = findViewById(R.id.decoderModeButton)
        seekModeButton = findViewById(R.id.seekModeButton)
        playerToolsButton = findViewById(R.id.playerToolsButton)
        cinemaTopScrim = findViewById(R.id.cinemaTopScrim)
        cinemaBottomScrim = findViewById(R.id.cinemaBottomScrim)
        cinemaPrevButton = findViewById(R.id.cinemaPrevButton)
        cinemaNextButton = findViewById(R.id.cinemaNextButton)
        cinemaStoryboardButton = findViewById(R.id.cinemaStoryboardButton)
        cinemaQueueDrawerButton = findViewById(R.id.cinemaQueueDrawerButton)
        cinemaTrackButton = findViewById(R.id.cinemaTrackButton)
        cinemaFrameStepRow = findViewById(R.id.cinemaFrameStepRow)
        frameStepBackButton = findViewById(R.id.frameStepBackButton)
        frameStepForwardButton = findViewById(R.id.frameStepForwardButton)
        ambientGlowView = findViewById(R.id.ambientGlowView)
        cinemaColorFilterOverlay = findViewById(R.id.cinemaColorFilterOverlay)
        aiSubtitleOverlay = findViewById(R.id.aiSubtitleOverlay)
        aiSubtitleOverlay?.applyStyle(AiSubtitleConfig.resolveStyle(cfg()))
        aiSubtitleOverlay?.setOnLanguagePillClickListener { showQuickAiLanguageCorrectionSheet() }
        aiSubtitleController = AiSubtitleController(
            context = applicationContext,
            onStatusChanged = { msg ->
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        aiSubtitleOverlay?.setStatusBadge(msg)
                    }
                }
            },
            onCuesUpdated = {
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        renderCurrentAiSubtitle()
                    }
                }
            },
            onDetectedLanguageChanged = { detectedLang, sourceSetting ->
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        onAiLanguageDetected(detectedLang, sourceSetting)
                    }
                }
            }
        ).also { ctrl ->
            if (cfg().aiSubtitleEnabled) ctrl.setEnabled(true)
        }
        playerGestureOverlay = findViewById(R.id.playerGestureOverlay)
        bufferingOverlay = findViewById(R.id.bufferingOverlay)
        bufferingLabel = findViewById(R.id.bufferingLabel)
        seekPreviewPrecision = findViewById(R.id.seekPreviewPrecision)
        seekPreviewPanel = findViewById(R.id.seekPreviewPanel)
        transformResetButton = findViewById(R.id.transformResetButton)
        seekPreviewImage = findViewById(R.id.seekPreviewImage)
        seekPreviewTime = findViewById(R.id.seekPreviewTime)
        ViewCompat.setOnApplyWindowInsetsListener(playerRoot) { _, windowInsets ->
            val safe = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            if (playerInsets != safe) {
                playerInsets = safe
                applySafeMargins()
            }
            windowInsets
        }
        bottomControls.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            updateResetButtonPosition()
            updateAiSubtitleLift(animate = false)
        }
        if (cinemaControls) playerRoot.addOnLayoutChangeListener { _, l, t, r, b, oldL, oldT, oldR, oldB ->
            if (r - l != oldR - oldL || b - t != oldB - oldT) applyCinemaSafeMargins()
        }

        playerView.keepScreenOn = cfg().keepScreenOn
        playerRoot.keepScreenOn = cfg().keepScreenOn

        resizeIndex = cfg().defaultResizeMode.coerceIn(0, resizeModes.lastIndex)
        playerView.resizeMode = resizeModes[resizeIndex]
        resizeButton?.text = resizeLabels[resizeIndex]
        speedIndex = cfg().option(PlayerOption.DEFAULT_SPEED)
        speedButton.text = "${speedSteps[speedIndex]}x"
        updatePlayOrderButton()
        updateDecoderModeButton()
        updateSeekModeButton()
        if (cinemaControls) {
            videoTitleText.visibility = if (cfg().showVideoNameOverlay) View.VISIBLE else View.GONE
            showControls(autoHide = false)
        } else {
            topControls.visibility = if (cfg().showVideoNameOverlay) View.VISIBLE else View.GONE
            applyLegacyControlStyle()
        }
        applySafeMargins()
        ViewCompat.requestApplyInsets(playerRoot)
    }

    private fun applyLegacyControlStyle() {
        val style = cfg().playerControlStyle
        val minimal = style == AppSettings.CONTROL_MINIMAL
        val classic = style == AppSettings.CONTROL_CLASSIC
        val background = if (minimal) android.R.color.transparent else R.drawable.bg_player_control_capsule
        bottomControls.setBackgroundResource(background)
        bottomControls.layoutParams = bottomControls.layoutParams.apply {
            height = dp(when {
                minimal -> 24
                classic -> 88
                else -> 64
            })
        }
        val horizontal = dp(if (minimal) 4 else 12)
        bottomControls.setPadding(horizontal, dp(if (minimal) 0 else if (classic) 9 else 4),
            horizontal, dp(if (minimal) 0 else if (classic) 12 else 4))
        controlRow.layoutParams = controlRow.layoutParams.apply { height = dp(if (classic) 38 else 34) }
        controlRow.visibility = if (minimal) View.GONE else View.VISIBLE
        speedButton.visibility = if (classic) View.VISIBLE else View.GONE
        resizeButton?.visibility = if (classic) View.VISIBLE else View.GONE
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun loadIntentPlaylist() {
        val actionViewUri = if (intent.action == Intent.ACTION_VIEW) intent.data else null
        if (actionViewUri != null) {
            val resolvedTitle = resolveDisplayName(actionViewUri)
            playlistUris = listOf(actionViewUri)
            playlistTitles = listOf(resolvedTitle)
            playlistIndex = 0
            albumTitle = "外部打开"
            return
        }

        val singleUri = intent.getStringExtra(EXTRA_VIDEO_URI)
        val singleTitle = intent.getStringExtra(EXTRA_VIDEO_TITLE) ?: "正在播放"

        val intentUris = intent.getStringArrayListExtra(EXTRA_PLAYLIST_URIS).orEmpty()
        val intentTitles = intent.getStringArrayListExtra(EXTRA_PLAYLIST_TITLES).orEmpty()
        val storedUris = PlayerQueueStore.uriStrings
        val storedTitles = PlayerQueueStore.titles

        playlistUris = if (intentUris.isNotEmpty()) {
            intentUris.mapNotNull {
                try { Uri.parse(it) } catch (_: Throwable) { null }
            }
        } else if (storedUris.isNotEmpty()) {
            storedUris.mapNotNull {
                try { Uri.parse(it) } catch (_: Throwable) { null }
            }
        } else {
            listOfNotNull(singleUri?.let { Uri.parse(it) })
        }

        playlistTitles = if (intentTitles.size == playlistUris.size) {
            intentTitles
        } else if (storedTitles.size == playlistUris.size) {
            storedTitles
        } else {
            playlistUris.mapIndexed { index, _ -> if (index == 0) singleTitle else "视频 ${index + 1}" }
        }

        playlistIndex = intent.getIntExtra(EXTRA_PLAYLIST_INDEX, 0).coerceIn(0, max(0, playlistUris.lastIndex))
        albumTitle = PlayerQueueStore.albumTitle.ifBlank {
            intent.getStringExtra(EXTRA_ALBUM_TITLE) ?: "播放列表"
        }

        if (playlistUris.isEmpty()) {
            Toast.makeText(this, "没有可播放的视频", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun setupPlayer() {
        if (playlistUris.isEmpty()) return
        val firstUri = playlistUris.getOrNull(playlistIndex)
        if (firstUri == null || !shouldPreferCompatibilityVlc(firstUri)) createPlayer()
        playAt(playlistIndex, showResumeHint = true)
        mainHandler.post(progressRunnable)
    }

    private fun createPlayer(): ExoPlayer {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(2500, 60000, 1000, 1800)
            .build()

        val renderersFactory = DefaultRenderersFactory(this)
            .setMediaCodecSelector(VideoDecoderSelector(cfg().decoderMode))
            .setEnableDecoderFallback(true)
        val audioAttributes = androidx.media3.common.AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        val exoPlayer = ExoPlayer.Builder(this)
            .setRenderersFactory(renderersFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .build()
        exoPlayer.volume = 1.0f
        exoPlayer.addAnalyticsListener(object : androidx.media3.exoplayer.analytics.AnalyticsListener {
            override fun onAudioCodecError(
                eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                audioCodecError: Exception
            ) {
                if (player === exoPlayer) mainHandler.post { attemptAudioCompatRecovery(exoPlayer) }
            }

            override fun onAudioSinkError(
                eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                audioSinkError: Exception
            ) {
                if (player === exoPlayer) mainHandler.post { attemptAudioCompatRecovery(exoPlayer) }
            }
        })

        player = exoPlayer
        exoRenderedFirstFrame = false
        mainHandler.removeCallbacks(exoVideoWatchdogRunnable)
        mainHandler.removeCallbacks(remotePlaybackStallRunnable)
        remoteExoLastPositionMs = -1L
        remoteExoStallCount = 0
        playerView.player = exoPlayer
        playerView.visibility = View.VISIBLE
        vlcVideoLayout.visibility = View.GONE

        exoPlayer.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (player !== exoPlayer) return
                mainHandler.removeCallbacks(exoVideoWatchdogRunnable)
                if (attemptNetworkAddressFallback(exoPlayer)) return
                if (isTranscodedMediaUri(activePlayerUri)) {
                    // A fragmented FFmpeg pipe is intentionally non-range-seekable. If it
                    // closes after playback has started, do not fall back to the original
                    // HEVC/WMV URL and replay the same file. Treat it as an end/error of the
                    // current item so NEXT and RANDOM can advance normally.
                    if (exoPlayer.playWhenReady || exoPlayer.isPlaying) {
                        showGestureHint("电脑兼容流已结束，正在播放下一个")
                        handlePlaybackEnded()
                    } else {
                        Toast.makeText(
                            this@PlayerActivity,
                            "电脑端转码流无法打开这个文件",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    return
                }
                if (attemptPlaybackFallback(exoPlayer)) return
                Toast.makeText(this@PlayerActivity, "播放失败：${error.errorCodeName}", Toast.LENGTH_LONG).show()
                handlePlaybackEnded()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                updateProgress()
                updatePlayPauseIcon()
                updateBufferingHud(
                    visible = playbackState == Player.STATE_BUFFERING,
                    message = if (isTranscodedMediaUri(activePlayerUri)) "电脑转码流缓冲中…" else "正在缓冲…"
                )
                if (playbackState == Player.STATE_READY) {
                    markNetworkServerSuccess(activePlayerUri)
                    syncActiveFormats(exoPlayer)
                    applyIntroSkipIfEligible()
                    updateCinemaMetaLine()
                    syncScrubberMarkers()
                    updatePipParams()
                    scheduleHideControls()
                    if (exoPlayer.playWhenReady) scheduleExoVideoWatchdog(exoPlayer)
                }
                if (playbackState == Player.STATE_ENDED) handlePlaybackEnded()
            }

            override fun onRenderedFirstFrame() {
                exoRenderedFirstFrame = true
                updateBufferingHud(false)
                syncActiveFormats(exoPlayer)
                updateCinemaMetaLine()
                mainHandler.removeCallbacks(exoVideoWatchdogRunnable)
                scheduleRemotePlaybackStallWatchdog(exoPlayer)
                // Quietly pre-warm 24-frame instant scrubbing filmstrip once first video frame is on screen
                val activeUri = currentUri
                val dur = playbackDurationMs()
                if (activeUri != null && dur > 6_000L && cfg().seekPreviewEnabled) {
                    val isRemote = isRemoteMediaUri(activeUri)
                    seekPreviewEngine.warmFilmstrip(
                        uri = activeUri,
                        durationMs = dur,
                        isRemote = isRemote,
                        remoteLoader = if (isRemote) { u, ms ->
                            remotePreviewUriFor(u, ms)?.let(::loadRemotePreview)
                        } else null
                    )
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    activeVideoWidth = videoSize.width
                    activeVideoHeight = videoSize.height
                    updateCinemaMetaLine()
                    updatePipParams()
                }
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                audioFxController.bindSession(audioSessionId, cfg().audioBoostPercent, cfg().audioEqPreset)
            }

            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                syncActiveFormats(exoPlayer)
                inspectAndHealAudioTracks(exoPlayer, tracks)
                updateCinemaMetaLine()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                updatePlayPauseIcon()
                updateMediaSessionState()
                updatePipParams()
                updateFrameStepVisibility()
                if (isPlaying) {
                    updateBufferingHud(false)
                    suppressAutoControlsDuringSeek = false
                    scheduleExoVideoWatchdog(exoPlayer)
                    scheduleRemotePlaybackStallWatchdog(exoPlayer)
                    scheduleHideControls()
                } else if (!suppressAutoControlsDuringSeek) {
                    if (exoPlayer.playWhenReady && exoPlayer.playbackState != Player.STATE_ENDED) {
                        // Buffering while the user still intends to play must remain watched.
                        scheduleExoVideoWatchdog(exoPlayer)
                        scheduleRemotePlaybackStallWatchdog(exoPlayer)
                    } else {
                        mainHandler.removeCallbacks(exoVideoWatchdogRunnable)
                        mainHandler.removeCallbacks(remotePlaybackStallRunnable)
                    }
                    if (!inPipMode) showControls(autoHide = false)
                }
            }
        })

        return exoPlayer
    }

    private fun scheduleExoVideoWatchdog(exoPlayer: ExoPlayer) {
        if (exoRenderedFirstFrame || player !== exoPlayer || usingVlcFallback) return
        mainHandler.removeCallbacks(exoVideoWatchdogRunnable)
        val delayMs = if (isTranscodedMediaUri(activePlayerUri)) 12000L else 4500L
        mainHandler.postDelayed(exoVideoWatchdogRunnable, delayMs)
    }

    private fun scheduleRemotePlaybackStallWatchdog(exoPlayer: ExoPlayer) {
        val activeUri = activePlayerUri
        if (player !== exoPlayer || usingVlcFallback || activeUri == null ||
            !isRemoteMediaUri(activeUri) || !exoPlayer.playWhenReady ||
            exoPlayer.playbackState == Player.STATE_ENDED
        ) return
        remoteExoLastPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        remoteExoStallCount = 0
        mainHandler.removeCallbacks(remotePlaybackStallRunnable)
        mainHandler.postDelayed(remotePlaybackStallRunnable, 3500L)
    }

    private fun attemptPlaybackFallback(exoPlayer: ExoPlayer): Boolean {
        val sourceUri = currentUri ?: return false
        val sourceKey = sourceUri.toString()
        val resumePosition = exoAbsolutePositionMs(exoPlayer)
        val shouldPlay = exoPlayer.playWhenReady || exoPlayer.isPlaying

        // A PC-hosted file should be decoded by the PC when the direct stream fails. This is
        // particularly important for HEVC, WMV, VC-1 and unusual AVI/MKV audio/video tracks.
        val transcodeUri = transcodeUriFor(sourceUri, resumePosition)
        if (isRemoteMediaUri(sourceUri) && transcodeUri != null && attemptedTranscodeUris.add(sourceKey)) {
            showGestureHint("原格式不兼容，正在请求电脑兼容转码")
            retryExoWithUri(transcodeUri, 0L, shouldPlay)
            return true
        }

        if (attemptedVlcUris.add(sourceKey)) {
            showGestureHint("正在切换手机兼容解码")
            startVlcFallback(sourceUri, resumePosition, shouldPlay)
            return true
        }

        if (transcodeUri != null && attemptedTranscodeUris.add(sourceKey)) {
            showGestureHint("原格式不兼容，正在尝试电脑兼容转码")
            retryExoWithUri(transcodeUri, 0L, shouldPlay)
            return true
        }

        return false
    }

    private fun attemptNetworkAddressFallback(exoPlayer: ExoPlayer): Boolean {
        val sourceUri = currentUri ?: return false
        if (!isRemoteMediaUri(sourceUri)) return false
        val activeUri = exoPlayer.currentMediaItem?.localConfiguration?.uri
            ?: activePlayerUri
            ?: sourceUri
        val activeIsTranscoded = isTranscodedMediaUri(activeUri)
        if (!activeIsTranscoded && !isRemoteMediaUri(activeUri)) return false
        val activeDirectUri = if (activeIsTranscoded) directMediaUriFor(activeUri) else activeUri
        val nextDirectUri = nextNetworkUri(sourceUri, activeDirectUri) ?: return false
        val resumePosition = exoAbsolutePositionMs(exoPlayer)
        val nextUri = if (activeIsTranscoded) {
            transcodeUriFor(nextDirectUri, resumePosition) ?: nextDirectUri
        } else {
            nextDirectUri
        }
        val shouldPlay = exoPlayer.playWhenReady || exoPlayer.isPlaying
        showGestureHint("电脑连接失败，正在切换备用地址")
        retryExoWithUri(nextUri, if (activeIsTranscoded) 0L else resumePosition, shouldPlay)
        return true
    }

    private fun transcodeUriFor(uri: Uri, startMs: Long = 0L): Uri? {
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") return null
        val path = uri.path ?: return null
        if (!path.endsWith("/media")) return null
        val mediaPath = path.removeSuffix("/media") + "/media-transcoded"
        val builder = uri.buildUpon().path(mediaPath)
        if (startMs > 0L) builder.appendQueryParameter("startMs", startMs.toString())
        return builder.build()
    }

    private fun audioCompatUriFor(uri: Uri, startMs: Long = 0L): Uri? {
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") return null
        val path = uri.path ?: return null
        if (!path.endsWith("/media")) return null
        val mediaPath = path.removeSuffix("/media") + "/media-audio-compat"
        val builder = uri.buildUpon().path(mediaPath)
        if (startMs > 0L) builder.appendQueryParameter("startMs", startMs.toString())
        return builder.build()
    }

    private fun isAudioCompatMediaUri(uri: Uri?): Boolean {
        if (uri == null) return false
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        return (scheme == "http" || scheme == "https") && uri.path?.endsWith("/media-audio-compat") == true
    }

    private fun inspectAndHealAudioTracks(exoPlayer: ExoPlayer, tracks: androidx.media3.common.Tracks) {
        if (player !== exoPlayer || usingVlcFallback || tracks.groups.isEmpty()) return
        val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        val videoGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
        if (audioGroups.isEmpty()) {
            if (videoGroups.isNotEmpty()) {
                currentVideoHasNoAudioTrack = true
                if (!noAudioHintShownForCurrent) {
                    noAudioHintShownForCurrent = true
                    showGestureHint("当前视频文件本身不含音轨")
                }
            }
            return
        }
        currentVideoHasNoAudioTrack = false
        val anySelected = audioGroups.any { it.isSelected }
        val firstSupportedGroup = audioGroups.firstOrNull { g ->
            (0 until g.length).any { g.isTrackSupported(it) }
        }
        if (anySelected) {
            if (exoPlayer.volume < 0.05f) exoPlayer.volume = 1.0f
            return
        }
        if (firstSupportedGroup != null) {
            val trackIdx = (0 until firstSupportedGroup.length).firstOrNull { firstSupportedGroup.isTrackSupported(it) } ?: 0
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                .setOverrideForType(TrackSelectionOverride(firstSupportedGroup.mediaTrackGroup, trackIdx))
                .build()
            exoPlayer.volume = 1.0f
            return
        }
        // Video has audio track(s), but none is supported by Android MediaCodec -> auto-recover!
        attemptAudioCompatRecovery(exoPlayer)
    }

    private fun attemptAudioCompatRecovery(exoPlayer: ExoPlayer) {
        val sourceUri = currentUri ?: return
        val sourceKey = sourceUri.toString()
        if (usingVlcFallback || player !== exoPlayer) return
        val resumePos = exoAbsolutePositionMs(exoPlayer)
        val shouldPlay = exoPlayer.playWhenReady || exoPlayer.isPlaying
        if (isRemoteMediaUri(sourceUri) && !isAudioCompatMediaUri(activePlayerUri)) {
            val compatUri = audioCompatUriFor(sourceUri, resumePos)
            if (compatUri != null && attemptedAudioCompatUris.add(sourceKey)) {
                showGestureHint("音轨编码不兼容，已自动切换 4K 原画兼容音轨")
                retryExoWithUri(compatUri, 0L, shouldPlay)
                return
            }
        }
        if (attemptedVlcUris.add(sourceKey)) {
            showGestureHint("音轨不兼容，正在切换 FFmpeg 兼容解码")
            startVlcFallback(sourceUri, resumePos, shouldPlay)
        }
    }

    private fun transcodeStartMs(uri: Uri?): Long {
        if (!isTranscodedMediaUri(uri)) return 0L
        return uri?.getQueryParameter("startMs")?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    }

    private fun mediaInfoUriFor(uri: Uri): Uri? {
        if (!isRemoteMediaUri(uri)) return null
        val path = uri.path ?: return null
        return uri.buildUpon()
            .path(path.removeSuffix("/media") + "/api/media-info")
            .build()
    }

    /**
     * A fragmented pipe cannot expose the original container's duration reliably. Ask the PC
     * server once and cache the answer by the original media URL so both the seek bar and the
     * swipe-preview gesture use the real, absolute timeline.
     */
    private fun loadRemoteDuration(uri: Uri) {
        if (!isRemoteMediaUri(uri)) return
        val key = uri.toString()
        val cached = remoteDurationCache[key]
        if (cached != null && cached > 0L) {
            knownRemoteDurationMs = cached
            updateProgress()
            return
        }
        val infoUri = mediaInfoUriFor(uri) ?: return
        val requestToken = ++remoteDurationRequestToken
        val candidates = PcMediaServerClient.candidateUrls(
            infoUri.toString(),
            cfg().networkServerUrls
        )
        previewExecutor.execute {
            var durationMs = 0L
            for (candidateUrl in candidates) {
                val connection = runCatching {
                    (URL(candidateUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 1800
                        readTimeout = 8000
                        requestMethod = "GET"
                        setRequestProperty("Accept", "application/json")
                        setRequestProperty("User-Agent", "GPlayerProMax/3.0.1 Android")
                    }
                }.getOrNull() ?: continue
                try {
                    if (connection.responseCode !in 200..299) continue
                    val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    durationMs = JSONObject(body).optLong("durationMs", 0L).coerceAtLeast(0L)
                    if (durationMs > 0L) break
                } catch (_: Throwable) {
                    // The next configured PC address may be the active Wi-Fi interface.
                } finally {
                    connection.disconnect()
                }
            }
            if (durationMs <= 0L) return@execute
            mainHandler.post {
                if (requestToken != remoteDurationRequestToken || currentUri?.toString() != key) return@post
                remoteDurationCache[key] = durationMs
                knownRemoteDurationMs = durationMs
                updateProgress()
            }
        }
    }

    private fun mediaNameFor(uri: Uri): String {
        val remotePath = runCatching { uri.getQueryParameter("path") }.getOrNull()
        val visibleTitle = if (::videoTitleText.isInitialized && currentUri?.toString() == uri.toString()) {
            videoTitleText.text?.toString().orEmpty()
        } else {
            ""
        }
        return listOf(remotePath, uri.lastPathSegment, visibleTitle, uri.toString())
            .filterNot { it.isNullOrBlank() }
            .joinToString(" ")
            .lowercase(Locale.ROOT)
    }

    private fun shouldPreferCompatibilityVlc(uri: Uri): Boolean {
        val name = mediaNameFor(uri)
        return compatibilityVlcExtensions.any { name.endsWith(it) } ||
            softwareDecodeMarkers.any { name.contains(it) }
    }

    private fun shouldPreferRemoteTranscode(uri: Uri): Boolean {
        return isRemoteMediaUri(uri) && shouldPreferCompatibilityVlc(uri)
    }

    private fun shouldForceSoftwareVlc(uri: Uri): Boolean {
        val name = mediaNameFor(uri)
        val legacyContainer = setOf(
            ".avi", ".wmv", ".asf", ".rm", ".rmvb", ".flv", ".vob",
            ".mpg", ".mpeg", ".mpe", ".ts", ".m2ts", ".mts", ".mxf",
            ".ogv", ".divx", ".3gp", ".3g2", ".m4v", ".webm", ".hevc", ".264", ".265"
        )
        return legacyContainer.any { name.endsWith(it) } || softwareDecodeMarkers.any { name.contains(it) }
    }

    private fun retryExoWithUri(uri: Uri, resumePosition: Long, shouldPlay: Boolean) {
        val exoPlayer = player ?: createPlayer()
        usingVlcFallback = false
        activePlayerUri = uri
        activeTranscodeOffsetMs = transcodeStartMs(uri)
        exoRenderedFirstFrame = false
        remoteExoLastPositionMs = -1L
        remoteExoStallCount = 0
        mainHandler.removeCallbacks(exoVideoWatchdogRunnable)
        mainHandler.removeCallbacks(remotePlaybackStallRunnable)
        playerView.visibility = View.VISIBLE
        vlcVideoLayout.visibility = View.GONE
        exoPlayer.setMediaItem(MediaItem.fromUri(uri))
        exoPlayer.setPlaybackSpeed(effectivePlaybackSpeed())
        exoPlayer.prepare()
        // /media-transcoded is a fresh, time-offset stream. Calling ExoPlayer.seekTo() on
        // that stream would seek inside the new stream again and is the reason H.265 users
        // previously could not drag back to the requested position.
        if (!isTranscodedMediaUri(uri) && resumePosition > 0L) exoPlayer.seekTo(resumePosition)
        exoPlayer.playWhenReady = shouldPlay
    }

    private fun startVlcFallback(
        uri: Uri,
        resumePosition: Long,
        shouldPlay: Boolean,
        forceSoftware: Boolean = false
    ) {
        try {
            releaseExoPlayer()
            playerView.visibility = View.GONE
            vlcVideoLayout.visibility = View.VISIBLE

            val lib = libVlc ?: LibVLC(
                this,
                arrayListOf("--no-drop-late-frames", "--no-skip-frames", "--aout=android_audiotrack")
            ).also { libVlc = it }
            val candidate = VlcMediaPlayer(lib)
            candidate.volume = 100
            vlcPlayer = candidate
            usingVlcFallback = true
            vlcShouldPlay = shouldPlay
            pendingVlcSeekMs = resumePosition.coerceAtLeast(0L)
            vlcWatchdogStartPositionMs = pendingVlcSeekMs
            activePlayerUri = uri
            activeTranscodeOffsetMs = 0L
            mainHandler.removeCallbacks(vlcPlaybackWatchdogRunnable)

            candidate.attachViews(vlcVideoLayout, null, false, false)
            playerViewNeedsReattach = false
            candidate.setEventListener { event ->
                val update = {
                    if (vlcPlayer === candidate) handleVlcEvent(candidate, event)
                }
                if (Looper.myLooper() == Looper.getMainLooper()) update()
                else runOnUiThread { update() }
            }

            val media = VlcMedia(lib, uri)
            val softwareDecode = forceSoftware ||
                cfg().decoderMode == AppSettings.DECODER_SOFTWARE ||
                shouldForceSoftwareVlc(uri)
            val hardwareDecode = !softwareDecode && cfg().decoderMode == AppSettings.DECODER_HARDWARE
            media.setHWDecoderEnabled(hardwareDecode, hardwareDecode)
            if (softwareDecode) {
                // Some phones expose a hardware decoder that initializes successfully but
                // renders old AVI/WMV or HEVC profiles as black/mosaic. Force FFmpeg in that case.
                media.addOption(":avcodec-hw=none")
            }
            if (shouldPreferCompatibilityVlc(uri)) {
                // Use FFmpeg's demuxer for legacy containers and disable fast seeking so the
                // first frame after a drag is decoded from a valid keyframe more reliably.
                media.addOption(":demux=avformat")
                media.addOption(":input-fast-seek=false")
                media.addOption(":file-caching=750")
            }
            if (isRemoteMediaUri(uri)) {
                // A little more network cache prevents the audio decoder from starving while
                // the HTTP stream is being repositioned.
                media.addOption(":network-caching=1800")
                media.addOption(":http-reconnect=true")
                media.addOption(":http-continuous=true")
            }
            candidate.media = media
            media.release()
            candidate.play()
            if (isRemoteMediaUri(uri) && shouldPlay) {
                mainHandler.postDelayed(vlcPlaybackWatchdogRunnable, 8000L)
            }
            updatePlayPauseIcon()
            showControls(autoHide = shouldPlay)
        } catch (error: Throwable) {
            releaseVlcPlayer()
            Toast.makeText(
                this,
                "手机兼容解码初始化失败：${error.message ?: "未知错误"}",
                Toast.LENGTH_LONG
            ).show()
            handlePlaybackEnded()
        }
    }

    private fun handleVlcEvent(source: VlcMediaPlayer, event: VlcMediaPlayer.Event) {
        if (vlcPlayer !== source) return
        when (event.type) {
            VlcMediaPlayer.Event.Buffering -> {
                val pct = event.buffering
                updateBufferingHud(pct < 99f, if (pct > 0f) "正在缓冲 ${pct.toInt()}%" else "正在缓冲…")
            }
            VlcMediaPlayer.Event.Playing -> {
                updateBufferingHud(false)
                markNetworkServerSuccess(activePlayerUri)
                runCatching { if (source.volume < 95) source.volume = 100 }
                val speed = effectivePlaybackSpeed()
                if (abs(source.rate - speed) > 0.01f) source.setRate(speed)
                if (pendingVlcSeekMs > 0L) {
                    source.setTime(pendingVlcSeekMs)
                    pendingVlcSeekMs = 0L
                }
                if (!vlcShouldPlay) source.pause()
                applyIntroSkipIfEligible()
                updateProgress()
                updatePlayPauseIcon()
                updateCinemaMetaLine()
                syncScrubberMarkers()
                updateMediaSessionState()
                updatePipParams()
                if (vlcShouldPlay) scheduleHideControls()
            }
            VlcMediaPlayer.Event.Paused,
            VlcMediaPlayer.Event.Stopped -> {
                updateBufferingHud(false)
                updateProgress()
                updatePlayPauseIcon()
                updateMediaSessionState()
                updatePipParams()
                updateFrameStepVisibility()
                if (!suppressAutoControlsDuringSeek && !inPipMode) showControls(autoHide = false)
            }
            VlcMediaPlayer.Event.TimeChanged,
            VlcMediaPlayer.Event.LengthChanged -> updateProgress()
            VlcMediaPlayer.Event.EndReached -> handlePlaybackEnded()
            VlcMediaPlayer.Event.EncounteredError -> {
                if (attemptNetworkAddressFallbackFromVlc(source)) return
                if (attemptSoftwareVlcAfterFailure(source)) return
                if (attemptTranscodeAfterVlcFailure(source)) return
                releaseVlcPlayer()
                Toast.makeText(
                    this,
                    "手机兼容解码仍无法打开这个文件，可能是文件损坏或受保护格式",
                    Toast.LENGTH_LONG
                ).show()
                handlePlaybackEnded()
            }
        }
    }

    private fun attemptNetworkAddressFallbackFromVlc(source: VlcMediaPlayer): Boolean {
        val sourceUri = currentUri ?: return false
        if (!isRemoteMediaUri(sourceUri)) return false
        val activeUri = activePlayerUri ?: sourceUri
        if (!isRemoteMediaUri(activeUri)) return false
        val nextUri = nextNetworkUri(sourceUri, activeUri) ?: return false
        val resumePosition = runCatching { source.time }.getOrDefault(0L).coerceAtLeast(0L)
        val shouldPlay = runCatching { source.isPlaying }.getOrDefault(false) || vlcShouldPlay
        releaseVlcPlayer()
        showGestureHint("电脑连接失败，正在切换备用地址")
        startVlcFallback(nextUri, resumePosition, shouldPlay)
        return true
    }

    private fun attemptSoftwareVlcAfterFailure(source: VlcMediaPlayer): Boolean {
        val uri = currentUri ?: return false
        if (cfg().decoderMode != AppSettings.DECODER_HARDWARE) return false
        if (shouldForceSoftwareVlc(uri)) return false

        val key = uri.toString()
        if (!attemptedVlcSoftwareUris.add(key)) return false

        val resumePosition = runCatching { source.time }.getOrDefault(0L).coerceAtLeast(0L)
        val shouldPlay = runCatching { source.isPlaying }.getOrDefault(false) || vlcShouldPlay
        releaseVlcPlayer()
        showGestureHint("硬解异常，正在切换兼容软解")
        startVlcFallback(uri, resumePosition, shouldPlay, forceSoftware = true)
        return true
    }

    private fun attemptTranscodeAfterVlcFailure(source: VlcMediaPlayer): Boolean {
        val originalUri = currentUri ?: return false
        val resumePosition = runCatching { source.time }.getOrDefault(0L).coerceAtLeast(0L)
        val transcodeUri = transcodeUriFor(originalUri, resumePosition) ?: return false
        val sourceKey = originalUri.toString()
        if (!attemptedTranscodeUris.add(sourceKey)) return false

        val shouldPlay = runCatching { source.isPlaying }.getOrDefault(false) || vlcShouldPlay
        releaseVlcPlayer()
        showGestureHint("正在请求电脑兼容转码")
        retryExoWithUri(transcodeUri, 0L, shouldPlay)
        return true
    }

    private fun updateDecoderModeButton() {
        val button = decoderModeButton ?: return
        val mode = cfg().decoderMode
        button.text = if (mode == AppSettings.DECODER_SOFTWARE) "软解" else "硬解"
        button.contentDescription = "选择视频解码方式，当前${decoderModeLabel(mode)}"
    }

    private fun swipeSeekModeLabel(mode: Int = cfg().swipeSeekMode): String {
        if (cfg().smartSeekEnabled) return "智能（按视频时长）"
        return when (mode) {
            AppSettings.SWIPE_SEEK_FAST -> "快 50%"
            AppSettings.SWIPE_SEEK_SLOW -> "慢 10%"
            AppSettings.SWIPE_SEEK_CUSTOM -> "灵活 ${cfg().swipeSeekPercent}%"
            else -> "中 25%"
        }
    }

    private fun updateSeekModeButton() {
        val button = seekModeButton ?: return
        val shortLabel = if (cfg().smartSeekEnabled) {
            "智能"
        } else {
            when (cfg().swipeSeekMode) {
                AppSettings.SWIPE_SEEK_FAST -> "快"
                AppSettings.SWIPE_SEEK_SLOW -> "慢"
                AppSettings.SWIPE_SEEK_CUSTOM -> "灵"
                else -> "中"
            }
        }
        button.text = "拖动·$shortLabel"
        button.contentDescription = "选择横向拖动速度，当前${swipeSeekModeLabel()}"
    }

    private fun smartSeekRatio(durationMs: Long): Double {
        return SmartSeekPolicy.ratio(durationMs, cfg().swipeSeekPercent)
    }

    private fun smartSeekTierLabel(durationMs: Long): String {
        return SmartSeekPolicy.label(durationMs, cfg().swipeSeekPercent)
    }

    private fun effectiveSwipeSeekRatio(durationMs: Long): Double {
        if (cfg().smartSeekEnabled && durationMs > 0L) return smartSeekRatio(durationMs)
        return when (cfg().swipeSeekMode) {
            AppSettings.SWIPE_SEEK_FAST -> 0.50
            AppSettings.SWIPE_SEEK_SLOW -> 0.10
            AppSettings.SWIPE_SEEK_CUSTOM -> cfg().swipeSeekPercent / 100.0
            else -> 0.25
        }.coerceIn(0.05, 3.0)
    }

    private fun showSwipeSeekPercentDialog() {
        openPlaybackTool(PlaybackToolPage(
            title = "灵活拖动比例",
            subtitle = "拖过整个屏幕时，前进或后退视频总时长的百分比。",
            form = PlaybackToolForm(InputType.TYPE_CLASS_NUMBER, "5–300%", cfg().swipeSeekPercent.toString(), "保存") { text ->
                val value = text.toIntOrNull()
                if (value == null || value !in 5..300) "请输入 5 到 300 之间的数字"
                else {
                    cfg().swipeSeekPercent = value
                    cfg().swipeSeekMode = AppSettings.SWIPE_SEEK_CUSTOM
                    updateSeekModeButton()
                    showGestureHint("已保存灵活拖动比例：${value}%")
                    null
                }
            }
        ))
    }

    private fun showSwipeSeekModeDialog() {
        val values = intArrayOf(
            AppSettings.SWIPE_SEEK_FAST,
            AppSettings.SWIPE_SEEK_MEDIUM,
            AppSettings.SWIPE_SEEK_SLOW,
            AppSettings.SWIPE_SEEK_CUSTOM
        )
        val labels = arrayOf(
            "快 · 50%（长视频快速定位）",
            "中 · 25%（推荐）",
            "慢 · 10%（精细定位）",
            "灵活 · ${cfg().swipeSeekPercent}%（使用自定义比例）"
        )
        val smart = cfg().smartSeekEnabled
        val rows = labels.mapIndexed { which, label ->
            PlaybackToolRow(label, selected = !smart && cfg().swipeSeekMode == values[which]) {
                cfg().swipeSeekMode = values[which]
                cfg().smartSeekEnabled = false
                updateSeekModeButton()
                showGestureHint("横向拖动：${swipeSeekModeLabel()}")
            }
        }
        openPlaybackTool(PlaybackToolPage(
            title = "拖动灵敏度",
            subtitle = if (smart) "智能拖动已开启。选择手动档位会关闭它。" else "选择横滑一屏对应的视频时长。",
            groups = listOf(
                PlaybackToolGroup("手动档位", rows),
                PlaybackToolGroup("", listOf(PlaybackToolRow("调整灵活比例", "${cfg().swipeSeekPercent}%",
                    opensPage = true, action = ::showSwipeSeekPercentDialog)))
            )
        ))
    }

    private fun decoderModeLabel(mode: Int): String {
        return if (mode == AppSettings.DECODER_SOFTWARE) "软解码" else "硬解码"
    }

    private fun showDecoderModeDialog() {
        showPlaybackChoices("解码方式", listOf("硬解码（优先）", "软解码（优先）"), cfg().decoderMode, select = ::switchDecoderMode)
    }

    private fun switchDecoderMode(mode: Int) {
        val newMode = mode.coerceIn(AppSettings.DECODER_HARDWARE, AppSettings.DECODER_SOFTWARE)
        if (newMode == cfg().decoderMode) return

        val resumePosition = playbackPositionMs()
        val shouldPlay = playbackIsPlaying() || player?.playWhenReady == true
        val playbackSpeed = if (usingVlcFallback) {
            vlcPlayer?.rate ?: 1.0f
        } else {
            player?.playbackParameters?.speed ?: 1.0f
        }

        saveCurrentPosition()
        cfg().decoderMode = newMode
        updateDecoderModeButton()
        safeReleasePlayer()

        currentUri?.let { uri ->
            activePlayerUri = uri
            activeTranscodeOffsetMs = 0L
            val transcodeUri = if (shouldPreferRemoteTranscode(uri)) transcodeUriFor(uri) else null
            if (transcodeUri != null) {
                attemptedTranscodeUris.add(uri.toString())
                retryExoWithUri(transcodeUriFor(uri, resumePosition) ?: transcodeUri, 0L, shouldPlay)
                player?.setPlaybackSpeed(playbackSpeed)
                return@let
            }
            if (shouldPreferCompatibilityVlc(uri)) {
                startVlcFallback(uri, resumePosition, shouldPlay)
                vlcPlayer?.setRate(playbackSpeed)
                return@let
            }
            val newPlayer = player ?: createPlayer()
            newPlayer.setMediaItem(MediaItem.fromUri(uri))
            newPlayer.prepare()
            if (resumePosition > 0L) newPlayer.seekTo(resumePosition)
            newPlayer.setPlaybackSpeed(playbackSpeed)
            newPlayer.playWhenReady = shouldPlay
        }

        showGestureHint("已切换到${decoderModeLabel(newMode)}")
        showControls(autoHide = shouldPlay)
    }

    private fun playAt(index: Int, showResumeHint: Boolean = false) {
        playbackEndHandled = false
        attemptedNetworkUris.clear()
        val safeIndex = index.coerceIn(0, playlistUris.lastIndex)
        saveCurrentPosition()
        playlistIndex = safeIndex
        val uri = playlistUris[safeIndex]
        val title = playlistTitles.getOrNull(safeIndex) ?: "正在播放"
        val explicitStart = requestedStartPositionMs
        requestedStartPositionMs = null
        val savedPosition = playbackStartPosition(explicitStart, cfg().rememberProgress) { playbackMemory?.get(uri) ?: 0L }
        longPressRunnable?.let(mainHandler::removeCallbacks)
        longPressActive = false
        if (currentUri?.toString() != uri.toString()) {
            segmentRepeat.clear()
            externalSubtitleUri = null
            externalSubtitleName = ""
            videoMirrored = false
            introSkippedForCurrent = false
            outroSkipTriggeredForCurrent = false
            activeVideoWidth = 0
            activeVideoHeight = 0
            activeVideoFps = 0f
            activeVideoFormat = null
            activeAudioFormat = null
            if (cfg().option(PlayerOption.CARRY_SPEED) == 1) speedIndex = cfg().option(PlayerOption.DEFAULT_SPEED)
            speedButton.text = "${speedSteps[speedIndex]}x"
            attemptedTranscodeUris.remove(uri.toString())
            attemptedAudioCompatUris.remove(uri.toString())
            attemptedTranscodeStartupRecoveryUris.remove(uri.toString())
            currentVideoHasNoAudioTrack = false
            noAudioHintShownForCurrent = false
            attemptedVlcUris.remove(uri.toString())
            attemptedVlcSoftwareUris.remove(uri.toString())
            seekPreviewEngine.resetForMedia(uri)
            seekPreviewHasRenderedBitmap = false
            seekPreviewImage.setImageResource(R.drawable.ic_video_placeholder)
            resetVideoTransform()
        }
        if (usingVlcFallback) releaseVlcPlayer()
        if (player == null && !shouldPreferCompatibilityVlc(uri) && !shouldPreferRemoteTranscode(uri)) createPlayer()
        attemptedTranscodeUris.remove(uri.toString())
        attemptedTranscodeStartupRecoveryUris.remove(uri.toString())
        attemptedVlcUris.remove(uri.toString())
        attemptedVlcSoftwareUris.remove(uri.toString())
        currentUri = uri
        activeJournalMedia = JournalMedia.from(uri, cfg())
        journalFinished = false
        nextJournalCheckpoint = SystemClock.elapsedRealtime() + 10_000L
        activePlayerUri = uri
        activeTranscodeOffsetMs = 0L
        knownRemoteDurationMs = remoteDurationCache[uri.toString()] ?: 0L
        loadRemoteDuration(uri)
        aiSubtitleOverlay?.setCue(null)
        aiSubtitleOverlay?.setDetectedLanguagePill(null)
        lastDetectedAiLang = ""
        langPillEmphasizeUntilMs = 0L
        aiLangAnnouncedForCurrentVideo = false
        aiSubtitleController?.attachMedia(
            uri = uri,
            mediaIdentity = buildAiSubtitleMediaIdentity(uri, title),
            durationMs = knownRemoteDurationMs,
            isRemote = isRemoteMediaUri(uri)
        )
        if (cfg().playbackMode == AppSettings.PLAY_RANDOM && cfg().randomNoRepeatEnabled) {
            randomCycleTracker.begin(randomCycleScopeKey())
            randomCycleTracker.markPlayed(uri.toString())
        }

        videoTitleText.text = title
        albumTitleText?.text = "${albumTitle} · ${safeIndex + 1}/${playlistUris.size}"
        cinemaPrevButton?.let {
            it.isEnabled = safeIndex > 0
            it.alpha = if (it.isEnabled) 1f else 0.34f
        }
        cinemaNextButton?.let {
            it.isEnabled = safeIndex < playlistUris.lastIndex
            it.alpha = if (it.isEnabled) 1f else 0.34f
        }
        updateCinemaMetaLine()
        syncScrubberMarkers()
        updateRandomHistoryButton()
        updateFavoriteButton()

        val preferCompatibilityVlc = shouldPreferCompatibilityVlc(uri)
        val preferRemoteTranscode = shouldPreferRemoteTranscode(uri)
        if (preferRemoteTranscode) {
            if (savedPosition > 0L && showResumeHint) {
                showGestureHint("继续播放 ${TimeFormat.formatDuration(savedPosition)}")
            }
            val transcodeUri = transcodeUriFor(uri, savedPosition)
            if (transcodeUri != null) {
                attemptedTranscodeUris.add(uri.toString())
                showGestureHint("电脑端兼容格式：正在准备转码")
                retryExoWithUri(transcodeUri, 0L, cfg().autoPlayOnOpen)
                showControls(autoHide = cfg().autoPlayOnOpen)
                return
            }
        }
        if (preferCompatibilityVlc) {
            if (savedPosition > 0L && showResumeHint) {
                showGestureHint("继续播放 ${TimeFormat.formatDuration(savedPosition)}")
            }
            if (shouldForceSoftwareVlc(uri)) showGestureHint("兼容格式：使用 FFmpeg 软解")
            startVlcFallback(uri, savedPosition, cfg().autoPlayOnOpen)
            showControls(autoHide = cfg().autoPlayOnOpen)
            return
        }

        (player ?: createPlayer()).apply {
            setMediaItem(MediaItem.fromUri(uri))
            setPlaybackSpeed(effectivePlaybackSpeed())
            prepare()
            if (savedPosition > 0L) {
                seekTo(savedPosition)
                if (showResumeHint) showGestureHint("继续播放 ${TimeFormat.formatDuration(savedPosition)}")
            }
            playWhenReady = cfg().autoPlayOnOpen
        }
        showControls(autoHide = cfg().autoPlayOnOpen)
    }

    private fun isRemoteMediaUri(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        return (scheme == "http" || scheme == "https") && uri.path?.endsWith("/media") == true
    }

    private fun isTranscodedMediaUri(uri: Uri?): Boolean {
        if (uri == null) return false
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        val p = uri.path ?: return false
        return (scheme == "http" || scheme == "https") &&
            (p.endsWith("/media-transcoded") || p.endsWith("/media-audio-compat"))
    }

    private fun directMediaUriFor(uri: Uri): Uri {
        if (!isTranscodedMediaUri(uri)) return uri
        val path = uri.path ?: return uri
        val remotePath = uri.getQueryParameter("path")
        val basePath = when {
            path.endsWith("/media-transcoded") -> path.removeSuffix("/media-transcoded")
            path.endsWith("/media-audio-compat") -> path.removeSuffix("/media-audio-compat")
            else -> path
        }
        val builder = uri.buildUpon()
            .clearQuery()
            .path("$basePath/media")
        if (!remotePath.isNullOrBlank()) builder.appendQueryParameter("path", remotePath)
        return builder.build()
    }

    private fun isRemoteHttpUri(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        return scheme == "http" || scheme == "https"
    }

    private fun networkUriCandidates(uri: Uri): List<Uri> {
        if (!isRemoteHttpUri(uri)) return listOf(uri)
        return PcMediaServerClient.candidateUrls(
            uri.toString(),
            cfg().networkServerUrls
        ).mapNotNull { runCatching { Uri.parse(it) }.getOrNull() }.distinct()
    }

    private fun nextNetworkUri(sourceUri: Uri, activeUri: Uri): Uri? {
        if (!isRemoteMediaUri(sourceUri)) return null
        val activeKey = activeUri.toString()
        attemptedNetworkUris.add(activeKey)
        return networkUriCandidates(sourceUri).firstOrNull { candidate ->
            attemptedNetworkUris.add(candidate.toString())
        }
    }

    private fun markNetworkServerSuccess(uri: Uri?) {
        if (uri == null || !isRemoteHttpUri(uri)) return
        PcMediaServerClient.serverBaseUrlFor(uri.toString())?.let {
            cfg().markNetworkServerUrlSuccess(it)
        }
    }

    private fun updateRandomHistoryButton() {
        val button = randomHistoryButton ?: return
        val uri = currentUri?.toString()
        val excluded = uri != null && cfg().isInRandomHistory(uri)
        button.text = if (excluded) "已排除" else "排除"
        button.alpha = if (excluded) 1.0f else 0.78f
    }

    private fun toggleCurrentVideoRandomHistory() {
        val uri = currentUri?.toString() ?: return
        if (cfg().isInRandomHistory(uri)) {
            cfg().removeRandomHistory(uri)
            showGestureHint("已移出随机排除库")
        } else {
            cfg().addRandomHistory(uri)
            showGestureHint("已加入随机排除库")
        }
        updateRandomHistoryButton()
    }

    private fun updateFavoriteButton() {
        val uri = currentUri?.toString()
        val favorite = uri != null && cfg().isFavorite(uri)
        val color = if (favorite) 0xFFFF5DA8.toInt() else 0xFFFFFFFF.toInt()
        when (val button = favoriteButton) {
            is ImageButton -> {
                button.setImageResource(if (favorite) R.drawable.ic_favorite_filled else R.drawable.ic_favorite_outline)
                button.imageTintList = android.content.res.ColorStateList.valueOf(color)
            }
            is TextView -> {
                button.text = if (favorite) "♥" else "♡"
                button.setTextColor(color)
            }
        }
        favoriteButton.contentDescription = if (favorite) "取消收藏" else "加入收藏"
        favoriteButton.alpha = if (favorite) 1.0f else 0.92f
    }

    private fun toggleCurrentFavorite() {
        val uri = currentUri?.toString() ?: return
        if (cfg().isFavorite(uri)) {
            cfg().removeFavorite(uri)
            showGestureHint("已取消收藏")
        } else {
            cfg().addFavorite(uri)
            showGestureHint("已收藏")
        }
        updateFavoriteButton()
        try {
            favoriteButton.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
        } catch (_: Throwable) {
            favoriteButton.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
        }
        favoriteButton.animate()
            .scaleX(1.28f)
            .scaleY(1.28f)
            .setDuration(90L)
            .withEndAction {
                favoriteButton.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(130L)
                    .start()
            }
            .start()
    }

    private fun handlePlaybackEnded() {
        applySleepTimerIfDue()
        if (playbackEndHandled) return
        val segmentEnd = segmentRepeat.endMs
        val segmentStart = segmentRepeat.startMs
        if (segmentStart != null && segmentEnd != null && hasPlayback() &&
            playbackPositionMs() >= segmentEnd - 500L
        ) {
            segmentRepeat.nextSeek(segmentEnd, SystemClock.elapsedRealtime())?.let {
                playbackSeekTo(it)
                playbackPlay()
                return
            }
        }
        playbackEndHandled = true
        journalFinished = true
        checkpointJournal()
        when (cfg().playbackMode) {
            AppSettings.PLAY_LOOP_ONE -> {
                playbackEndHandled = false
                journalFinished = false
                playbackSeekTo(0L)
                playbackPlay()
            }
            AppSettings.PLAY_NEXT -> {
                if (playlistIndex < playlistUris.lastIndex) {
                    playAt(playlistIndex + 1)
                    showGestureHint("自动播放下一个")
                } else {
                    showControls(autoHide = false)
                    showGestureHint("已经是最后一个视频")
                }
            }
            AppSettings.PLAY_STOP -> {
                clearRandomCycleMemory()
                showControls(autoHide = false)
                showGestureHint("播放已停止，随机播放记忆已清除")
            }
            AppSettings.PLAY_RANDOM -> {
                val current = currentUri?.toString()
                // The new folder-scoped cycle is intentionally in-memory. Only the legacy
                // persistent exclusion mode writes automatic history to preferences.
                if (cfg().randomHistoryEnabled && !cfg().randomNoRepeatEnabled && current != null) {
                    cfg().addRandomHistory(current)
                    updateRandomHistoryButton()
                }

                if (playlistUris.size <= 1) {
                    playbackEndHandled = false
                    playbackSeekTo(0L)
                    playbackPlay()
                } else {
                    val limit = cfg().randomPlayLimit
                    val maxIndexExclusive = if (limit <= 0) playlistUris.size else min(limit, playlistUris.size)
                    val excludedUris = if (cfg().randomHistoryEnabled) cfg().randomHistorySet() else emptySet()
                    val candidates = if (cfg().randomNoRepeatEnabled) {
                        randomCycleTracker.begin(randomCycleScopeKey())
                        randomCycleTracker.nextCandidates(
                            allUris = playlistUris.map(Uri::toString),
                            currentUri = current,
                            excludedUris = excludedUris,
                            maxCount = maxIndexExclusive
                        )
                    } else {
                        playlistUris.indices.filter { index ->
                            index < maxIndexExclusive &&
                                index != playlistIndex &&
                                playlistUris[index].toString() !in excludedUris
                        }
                    }

                    if (candidates.isEmpty()) {
                        showControls(autoHide = false)
                        showGestureHint("随机范围内没有可播放视频")
                    } else {
                        val next = pickRandomCandidate(candidates)
                        playAt(next)
                        showGestureHint("随机播放")
                    }
                }
            }
            else -> showControls(autoHide = false)
        }
    }

    private fun randomCycleScopeKey(): String {
        return playlistUris.joinToString(separator = "\u001F") { it.toString() }
    }

    private fun clearRandomCycleMemory() {
        randomCycleTracker.clear()
    }

    private fun toggleInteractionLock() {
        interactionLocked = !interactionLocked
        lockButton.setImageResource(if (interactionLocked) R.drawable.ic_lock_closed else R.drawable.ic_lock_open)
        if (cinemaControls) lockButton.setBackgroundResource(
            if (interactionLocked) R.drawable.bg_player_favorite_button_ripple else R.drawable.bg_cinema_action
        )
        lockButton.contentDescription = if (interactionLocked) "解除手势锁定" else "锁定播放手势"
        lockButton.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
        if (interactionLocked) {
            hideControls()
            showGestureHint("已锁定")
        } else {
            showControls(autoHide = true)
            showGestureHint("已解锁")
        }
    }

    private fun togglePlayerOrientation() {
        val dm = resources.displayMetrics
        val isLandscapeNow = dm.widthPixels > dm.heightPixels
        val goingLandscape = !isLandscapeNow
        cfg().playerOrientationMode = if (isLandscapeNow) {
            AppSettings.ORIENTATION_PORTRAIT
        } else {
            AppSettings.ORIENTATION_LANDSCAPE
        }
        (playerOrientationToggleButton ?: playerToolsButton).performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
        val stageView: View = if (usingVlcFallback) vlcVideoLayout else playerView
        val huds = listOf<View?>(topControls, topRightActions, bottomControls, lockButton)
        val commit = {
            applyOrientationMode()
            applySafeMargins()
            showGestureHint(if (isLandscapeNow) "已切至竖屏" else "已切至横屏影院")
        }
        val anim = cinemaRotationAnimator
        if (anim != null && cfg().uiAnimationEnabled) {
            anim.beginToggleTransition(
                goingLandscape = goingLandscape,
                stageView = stageView,
                hudViews = huds,
                enabled = true,
                onCommitOrientation = commit
            )
        } else {
            commit()
        }
    }

    private fun pickRandomCandidate(candidates: List<Int>): Int {
        if (candidates.size <= 1) return candidates.first()
        return when (cfg().randomBiasMode) {
            AppSettings.RANDOM_BIAS_FRONT -> weightedPick(candidates, front = true)
            AppSettings.RANDOM_BIAS_BACK -> weightedPick(candidates, front = false)
            else -> candidates.random()
        }
    }

    private fun weightedPick(candidates: List<Int>, front: Boolean): Int {
        val maxIndex = (playlistUris.size - 1).coerceAtLeast(1)
        val weights = candidates.map { index ->
            val normalized = index.toFloat() / maxIndex.toFloat()
            val weight = if (front) 1.0f - normalized else normalized
            (0.20f + weight * 1.80f).coerceAtLeast(0.05f)
        }
        val total = weights.sum()
        var target = Random.nextFloat() * total
        candidates.forEachIndexed { i, index ->
            target -= weights[i]
            if (target <= 0f) return index
        }
        return candidates.last()
    }

    private fun playOrderLabel(): String {
        return when (cfg().playbackMode) {
            AppSettings.PLAY_RANDOM -> "随机"
            AppSettings.PLAY_LOOP_ONE -> "单循"
            AppSettings.PLAY_STOP -> "停止"
            else -> "顺序"
        }
    }

    private fun updatePlayOrderButton() {
        playOrderButton?.text = playOrderLabel()
    }

    private fun setPlayOrder(mode: Int) {
        if (mode == cfg().playbackMode) return
        cfg().playbackMode = mode
        if (mode != AppSettings.PLAY_RANDOM || !cfg().randomNoRepeatEnabled) {
            clearRandomCycleMemory()
        } else {
            randomCycleTracker.begin(randomCycleScopeKey())
            randomCycleTracker.markPlayed(currentUri?.toString())
        }
        updatePlayOrderButton()
        showGestureHint("播放顺序：${playOrderLabel()}")
        showControls(autoHide = true)
    }

    private fun applyResizeMode(index: Int) {
        resizeIndex = index
        playerView.resizeMode = resizeModes[index]
        resizeButton?.text = resizeLabels[index]
        cfg().defaultResizeMode = index
        cinemaRotationAnimator?.pulseResize(if (usingVlcFallback) vlcVideoLayout else playerView, cfg().uiAnimationEnabled)
        showGestureHint("画面：${resizeLabels[index]}")
        showControls(autoHide = true)
    }

    private fun setupControls() {
        findViewById<View>(R.id.backButton).setOnClickListener {
            clearRandomCycleMemory()
            finishWithCinemaTransition()
        }

        randomHistoryButton?.setOnClickListener {
            toggleCurrentVideoRandomHistory()
            showControls(autoHide = true)
        }

        favoriteButton.setOnClickListener {
            toggleCurrentFavorite()
            showControls(autoHide = true)
        }

        lockButton.setOnClickListener {
            toggleInteractionLock()
        }

        playerOrientationToggleButton?.setOnClickListener {
            togglePlayerOrientation()
            showControls(autoHide = true)
        }
        findViewById<View?>(R.id.cinemaRotateButton)?.let { rotateBtn ->
            SpringMotion.attachSpringPress(rotateBtn, 0.90f)
            rotateBtn.setOnClickListener {
                togglePlayerOrientation()
                showControls(autoHide = true)
            }
        }

        decoderModeButton?.setOnClickListener {
            showDecoderModeDialog()
        }

        seekModeButton?.setOnClickListener {
            showSwipeSeekModeDialog()
        }
        seekModeButton?.setOnLongClickListener {
            showSwipeSeekPercentDialog()
            true
        }
        playerToolsButton.setOnClickListener { showPlaybackTools() }
        currentTimeText.setOnClickListener { showTimeJump() }
        cinemaPrevButton?.setOnClickListener {
            if (playlistIndex > 0) playAt(playlistIndex - 1)
        }
        cinemaNextButton?.setOnClickListener {
            if (playlistIndex < playlistUris.lastIndex) playAt(playlistIndex + 1)
        }
        pipButton?.setOnClickListener { enterPictureInPictureCinema() }
        screenshotButton?.setOnClickListener { captureVideoScreenshot() }
        cinemaStoryboardButton?.setOnClickListener { openStoryboardWall() }
        cinemaQueueDrawerButton?.setOnClickListener { openPlaylistSideDrawer() }
        cinemaTrackButton?.setOnClickListener { showTracksAndSubtitlesSheet() }
        frameStepBackButton?.setOnClickListener { stepFrame(forward = false) }
        frameStepForwardButton?.setOnClickListener { stepFrame(forward = true) }

        listOfNotNull(
            playPauseButton, cinemaPrevButton, cinemaNextButton,
            pipButton, screenshotButton, favoriteButton, lockButton,
            cinemaStoryboardButton, cinemaQueueDrawerButton,
            cinemaTrackButton, speedButton, resizeButton, playerToolsButton,
            frameStepBackButton, frameStepForwardButton, transformResetButton
        ).forEach { SpringMotion.attachSpringPress(it, 0.91f) }

        transformResetButton.setOnClickListener {
            resetVideoTransform()
            showGestureHint("已恢复初始画面")
        }

        playPauseButton.setOnClickListener {
            togglePlayPause()
            showControls(autoHide = true)
        }

        playOrderButton?.setOnClickListener {
            val nextMode = when (cfg().playbackMode) {
                AppSettings.PLAY_NEXT -> AppSettings.PLAY_RANDOM
                AppSettings.PLAY_RANDOM -> AppSettings.PLAY_LOOP_ONE
                AppSettings.PLAY_LOOP_ONE -> AppSettings.PLAY_STOP
                else -> AppSettings.PLAY_NEXT
            }
            setPlayOrder(nextMode)
        }

        speedButton.setOnClickListener {
            speedIndex = (speedIndex + 1) % speedSteps.size
            val speed = speedSteps[speedIndex]
            normalSpeedBeforeHold = speed
            playbackSetSpeed(speed)
            speedButton.text = "${speed}x"
            showGestureHint("倍速 ${speed}x")
            showControls(autoHide = true)
        }
        speedButton.setOnLongClickListener {
            showPlaybackSpeeds()
            true
        }

        resizeButton?.setOnClickListener {
            applyResizeMode((resizeIndex + 1) % resizeModes.size)
        }

        cinemaScrubber?.listener = object : CinemaScrubberView.Listener {
            override fun onScrubStart(progress: Int) {
                isDraggingSeekBar = true
                startPositionMs = playbackPositionMs()
                showControls(autoHide = false)
            }

            override fun onScrubMove(progress: Int, precisionLabel: String) {
                val duration = playbackDurationMs()
                if (duration > 0L) {
                    val target = duration * progress / 1000L
                    showTimeReadout(target, duration)
                    showSeekPreview(target, deltaMs = target - startPositionMs, precisionLabel = precisionLabel)
                }
            }

            override fun onScrubEnd(progress: Int) {
                val duration = playbackDurationMs()
                if (duration > 0L) {
                    val target = duration * progress / 1000L
                    playbackSeekTo(target)
                }
                isDraggingSeekBar = false
                hideSeekPreviewAfterDrag()
                showControls(autoHide = true)
            }
        }

        seekBar?.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    val duration = playbackDurationMs()
                    if (duration > 0L) {
                        val target = duration * progress / 1000L
                        showTimeReadout(target, duration)
                        showSeekPreview(target, deltaMs = target - startPositionMs)
                    }
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                isDraggingSeekBar = true
                startPositionMs = playbackPositionMs()
                showControls(autoHide = false)
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val duration = playbackDurationMs()
                if (duration > 0L && seekBar != null) {
                    val target = duration * seekBar.progress / 1000L
                    playbackSeekTo(target)
                }
                isDraggingSeekBar = false
                hideSeekPreviewAfterDrag()
                showControls(autoHide = true)
            }
        })
    }

    private fun showPlaybackTools() {
        openPlaybackTool(buildPlaybackToolsPage())
    }

    internal fun buildPlaybackToolsPageForAudit(): PlaybackToolPage = buildPlaybackToolsPage()

    private fun buildPlaybackToolsPage(): PlaybackToolPage {
        val remaining = (sleepDeadlineMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        val sleep = if (remaining > 0L) "剩余 ${TimeFormat.formatDuration(remaining)}" else "未开启"
        val excluded = currentUri?.toString()?.let(cfg()::isInRandomHistory) == true
        val orientation = if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) "切竖屏" else "切横屏"
        val audioFxSummary = buildString {
            append(AudioFxController.Preset.fromId(cfg().audioEqPreset).label)
            if (cfg().audioBoostPercent > 100) append(" · ${cfg().audioBoostPercent}%")
        }
        val filterLabel = PlayerOption.COLOR_FILTER.values[cfg().option(PlayerOption.COLOR_FILTER)]
        val ambientOn = cfg().option(PlayerOption.AMBIENT_GLOW) == 1
        val introSkipText = buildString {
            val i = cfg().introSkipSeconds
            val o = cfg().outroSkipSeconds
            if (i == 0 && o == 0) append("未开启")
            else {
                if (i > 0) append("片头 ${i}s")
                if (i > 0 && o > 0) append(" · ")
                if (o > 0) append("片尾 ${o}s")
            }
        }
        val aiSubOn = aiSubtitleController?.isEnabled() == true
        val aiSubSummary = AiSubtitleUiBuilder.compactSummaryBadge(cfg(), aiSubOn)
        val quickTiles = listOf(
            PlaybackQuickTile("AI 字幕", R.drawable.ic_v7_ai_subtitle, GlassBottomSheet.TINT_AMBER, active = aiSubOn, keepOpen = true, action = ::showAiSubtitleSheet),
            PlaybackQuickTile("场景墙", R.drawable.ic_v6_storyboard, GlassBottomSheet.TINT_AMBER, action = ::openStoryboardWall),
            PlaybackQuickTile("选集", R.drawable.ic_v6_queue_drawer, GlassBottomSheet.TINT_INDIGO, action = ::openPlaylistSideDrawer),
            PlaybackQuickTile("画中画", R.drawable.ic_v5_pip, GlassBottomSheet.TINT_CYAN, action = ::enterPictureInPictureCinema),
            PlaybackQuickTile("高清截帧", R.drawable.ic_v5_screenshot, GlassBottomSheet.TINT_EMERALD, action = ::captureVideoScreenshot),
            PlaybackQuickTile("流光", R.drawable.ic_v5_ambient, GlassBottomSheet.TINT_AMBER, active = ambientOn, action = ::toggleAmbientGlow),
            PlaybackQuickTile("听视频", R.drawable.ic_v5_background_audio, GlassBottomSheet.TINT_ROSE, active = backgroundAudioMode, action = ::toggleBackgroundAudioMode),
            PlaybackQuickTile(orientation, R.drawable.ic_native_computer, GlassBottomSheet.TINT_CORAL, action = ::togglePlayerOrientation)
        )
        val curSpeed = effectivePlaybackSpeed()
        val quickSpeedValues = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val isCustomSpeed = quickSpeedValues.none { kotlin.math.abs(curSpeed - it) < 0.01f }
        val speedChips = quickSpeedValues.map { spd ->
            PlaybackSpeedChip(
                label = "${spd}×",
                selected = kotlin.math.abs(curSpeed - spd) < 0.01f
            ) {
                val idx = speedSteps.indexOfFirst { kotlin.math.abs(it - spd) < 0.01f }
                if (idx >= 0) speedIndex = idx
                normalSpeedBeforeHold = spd
                playbackSetSpeed(spd)
                speedButton.text = "${spd}x"
                showGestureHint("倍速 ${spd}×")
            }
        } + PlaybackSpeedChip(
            label = if (isCustomSpeed) "${curSpeed}×" else "更多",
            selected = isCustomSpeed,
            opensSubpage = true
        ) {
            showPlaybackSpeeds()
        }

        val groups = listOf(
            PlaybackToolGroup("视听增强", listOf(
                PlaybackToolRow(
                    title = "AI 实时字幕与三语翻译",
                    detail = "中 / 英 / 日离线语音识别 · 6 款影院样式与自由排版",
                    icon = R.drawable.ic_v7_ai_subtitle,
                    tintColor = GlassBottomSheet.TINT_AMBER,
                    badge = aiSubSummary,
                    opensPage = true,
                    action = ::showAiSubtitleSheet
                ),
                PlaybackToolRow(
                    title = "音轨与外挂字幕",
                    detail = if (externalSubtitleName.isNotBlank()) "外挂：$externalSubtitleName" else "切换音轨或导入外挂字幕",
                    icon = R.drawable.ic_v5_subtitle,
                    tintColor = GlassBottomSheet.TINT_INDIGO,
                    opensPage = true,
                    action = ::showTracksAndSubtitlesSheet
                ),
                PlaybackToolRow(
                    title = "音效与音量放大",
                    icon = R.drawable.ic_v5_equalizer,
                    tintColor = GlassBottomSheet.TINT_ROSE,
                    badge = audioFxSummary,
                    opensPage = true,
                    action = ::showAudioFxSheet
                ),
                PlaybackToolRow(
                    title = "GPU 影院画质滤镜",
                    icon = R.drawable.ic_v5_filter,
                    tintColor = GlassBottomSheet.TINT_VIOLET,
                    badge = filterLabel,
                    opensPage = true,
                    action = ::showCinemaFilterDialog
                ),
                PlaybackToolRow(
                    title = "画面水平镜像翻转",
                    icon = R.drawable.ic_v5_mirror,
                    tintColor = GlassBottomSheet.TINT_VIOLET,
                    badge = if (videoMirrored) "已开启" else "未开启",
                    action = ::toggleVideoMirror
                ),
                PlaybackToolRow(
                    title = "智能跳过片头片尾",
                    icon = R.drawable.ic_v6_skip_intro,
                    tintColor = GlassBottomSheet.TINT_EMERALD,
                    badge = introSkipText,
                    opensPage = true,
                    action = ::showIntroOutroSkipSheet
                )
            )),
            PlaybackToolGroup("播放与定位", listOf(
                PlaybackToolRow(
                    title = "画面比例",
                    icon = R.drawable.ic_settings_display,
                    tintColor = GlassBottomSheet.TINT_CYAN,
                    badge = resizeLabels[resizeIndex],
                    opensPage = true,
                    action = ::showResizeModeDialog
                ),
                PlaybackToolRow(
                    title = "解码方式",
                    icon = R.drawable.ic_native_settings,
                    tintColor = GlassBottomSheet.TINT_AMBER,
                    badge = decoderModeLabel(cfg().decoderMode),
                    opensPage = true,
                    action = ::showDecoderModeDialog
                ),
                PlaybackToolRow(
                    title = "播放顺序",
                    icon = R.drawable.ic_settings_collection,
                    tintColor = GlassBottomSheet.TINT_CORAL,
                    badge = playOrderLabel(),
                    opensPage = true,
                    action = ::showPlayOrderDialog
                ),
                PlaybackToolRow(
                    title = "A–B 片段循环",
                    icon = R.drawable.ic_native_refresh,
                    tintColor = GlassBottomSheet.TINT_INDIGO,
                    badge = if (segmentRepeat.endMs != null) "循环中" else "",
                    opensPage = true,
                    action = ::showSegmentRepeat
                ),
                PlaybackToolRow(
                    title = "片段书签",
                    icon = R.drawable.ic_native_bookmark,
                    tintColor = GlassBottomSheet.TINT_AMBER,
                    badge = activeJournalMedia?.let { "${playbackJournal.bookmarks(it).size} 个" }.orEmpty(),
                    opensPage = true,
                    action = ::showPlaybackBookmarks
                ),
                PlaybackToolRow(
                    title = "跳转到时间",
                    icon = R.drawable.ic_v5_history,
                    tintColor = GlassBottomSheet.TINT_EMERALD,
                    opensPage = true,
                    action = ::showTimeJump
                ),
                PlaybackToolRow(
                    title = "定时暂停",
                    icon = R.drawable.ic_v5_history,
                    tintColor = GlassBottomSheet.TINT_SLATE,
                    badge = sleep,
                    opensPage = true,
                    action = ::showSleepTimer
                ),
                PlaybackToolRow(
                    title = "拖动灵敏度",
                    icon = R.drawable.ic_settings_gesture,
                    tintColor = GlassBottomSheet.TINT_CYAN,
                    badge = swipeSeekModeLabel(),
                    opensPage = true,
                    action = ::showSwipeSeekModeDialog
                )
            )),
            PlaybackToolGroup("信息与管理", listOf(
                PlaybackToolRow(
                    title = "媒体详情",
                    detail = mediaQuickSummary(),
                    icon = R.drawable.ic_v5_info,
                    tintColor = GlassBottomSheet.TINT_SLATE,
                    opensPage = true,
                    action = ::showMediaInfoInspector
                ),
                PlaybackToolRow(
                    title = if (excluded) "移出随机排除库" else "加入随机排除库",
                    icon = R.drawable.ic_native_more_limit,
                    tintColor = GlassBottomSheet.TINT_ROSE,
                    action = ::toggleCurrentVideoRandomHistory
                )
            ))
        )
        return PlaybackToolPage(
            title = "播放控制中心",
            subtitle = videoTitleText.text?.toString().orEmpty(),
            quickTiles = quickTiles,
            speedChips = speedChips,
            groups = groups
        )
    }

    private fun openPlaybackTool(page: PlaybackToolPage) {
        mainHandler.removeCallbacks(hideControlsRunnable)
        val sheet = playbackToolSheet ?: PlaybackToolSheet(this) {
            hideSystemUi()
            scheduleHideControls()
        }.also { playbackToolSheet = it }
        sheet.open(page)
    }

    private fun showPlaybackChoices(
        title: String, labels: List<String>, selected: Int = -1,
        scrollToSelected: Boolean = false, select: (Int) -> Unit
    ) {
        val rows = labels.mapIndexed { index, name -> PlaybackToolRow(name, selected = index == selected) { select(index) } }
        openPlaybackTool(PlaybackToolPage(title, groups = listOf(PlaybackToolGroup("", rows)), scrollToSelected = scrollToSelected))
    }

    private fun showPlayOrderDialog() {
        val modes = intArrayOf(AppSettings.PLAY_NEXT, AppSettings.PLAY_RANDOM, AppSettings.PLAY_LOOP_ONE, AppSettings.PLAY_STOP)
        showPlaybackChoices("播放顺序", listOf("顺序播放", "随机播放", "单个循环", "播完停止"), modes.indexOf(cfg().playbackMode)) {
            setPlayOrder(modes[it])
        }
    }

    private fun showResizeModeDialog() {
        showPlaybackChoices("画面比例", resizeLabels.toList(), resizeIndex, select = ::applyResizeMode)
    }

    private fun showPlaybackBookmarks() {
        val media = activeJournalMedia ?: return
        val times = playbackJournal.bookmarks(media).sorted()
        val rows = buildList {
            add(PlaybackToolRow("标记当前位置", TimeFormat.formatDuration(playbackPositionMs()),
                R.drawable.ic_native_bookmark) {
                if (activeJournalMedia?.key != media.key || !canSeekForTools()) {
                    Toast.makeText(this@PlayerActivity, "播放就绪后才能添加书签", Toast.LENGTH_SHORT).show()
                } else {
                    val at = playbackPositionMs().coerceIn(0L, (playbackDurationMs() - 1L).coerceAtLeast(0L))
                    val added = playbackJournal.addBookmark(media, at)
                    syncScrubberMarkers()
                    showGestureHint(if (added) "已添加书签 · ${TimeFormat.formatDuration(at)}" else "当前位置已有书签")
                }
            })
            if (times.isNotEmpty()) {
                add(PlaybackToolRow("管理书签", "删除单个标记", R.drawable.ic_native_settings, opensPage = true) {
                    showPlaybackChoices("删除片段书签", times.map { TimeFormat.formatDuration(it) }) { index ->
                        playbackJournal.removeBookmark(media, times[index])
                        syncScrubberMarkers()
                        showGestureHint("已移除书签")
                    }
                })
            }
        }
        openPlaybackTool(PlaybackToolPage("片段书签", subtitle = if (times.isEmpty()) "给想再看的一幕留个标记。" else "",
            groups = listOf(PlaybackToolGroup("", rows), PlaybackToolGroup("跳到标记", times.map { at ->
                PlaybackToolRow(TimeFormat.formatDuration(at)) {
                    if (activeJournalMedia?.key == media.key && canSeekForTools() && at < playbackDurationMs()) playbackSeekTo(at)
                    else Toast.makeText(this, "当前无法跳到该书签", Toast.LENGTH_SHORT).show()
                }
            }))))
    }

    private fun showPlaybackQueue() {
        if (playlistUris.isEmpty()) return
        val titles = playlistUris.indices.map { index ->
            "${index + 1}  ${playlistTitles.getOrNull(index) ?: "视频"}"
        }
        showPlaybackChoices(albumTitle.ifBlank { "播放队列" }, titles, playlistIndex, scrollToSelected = true) { index ->
            if (index != playlistIndex) playAt(index)
        }
    }

    private fun canSeekForTools(): Boolean = playbackDurationMs() > 0L && when {
        usingVlcFallback -> vlcPlayer?.isSeekable == true
        isTranscodedMediaUri(activePlayerUri) -> player != null
        else -> player?.isCurrentMediaItemSeekable == true
    }

    private fun showTimeJump() {
        if (!canSeekForTools()) {
            Toast.makeText(this, "视频就绪并且支持定位时才能跳转。", Toast.LENGTH_SHORT).show()
            return
        }
        openPlaybackTool(PlaybackToolPage(
            title = "跳转到时间",
            subtitle = "支持秒数、分:秒或时:分:秒。",
            form = PlaybackToolForm(InputType.TYPE_CLASS_TEXT, "例如 90、1:30 或 01:02:03",
                TimeFormat.formatDuration(playbackPositionMs()), "跳转") { text ->
                val target = parsePlaybackTime(text)
                when {
                    !canSeekForTools() -> "当前视频暂不能定位，请稍后再试"
                    target == null || target >= playbackDurationMs() -> "请输入有效时间，且小于视频时长"
                    else -> {
                        playbackSeekTo(target)
                        null
                    }
                }
            }
        ))
    }

    private fun showSegmentRepeat() {
        val start = segmentRepeat.startMs?.let(TimeFormat::formatDuration) ?: "未设定"
        val end = segmentRepeat.endMs?.let(TimeFormat::formatDuration) ?: "未设定"
        showPlaybackChoices("A–B 片段循环", listOf("将当前位置标为 A · $start", "将当前位置标为 B · $end", "关闭片段循环")) { which ->
            if (which == 2) {
                segmentRepeat.clear()
                syncScrubberMarkers()
                showGestureHint("已关闭 A–B 片段循环")
                return@showPlaybackChoices
            }
            if (!canSeekForTools()) {
                Toast.makeText(this, "当前视频暂不支持片段定位。", Toast.LENGTH_SHORT).show()
                return@showPlaybackChoices
            }
            val position = playbackPositionMs()
            if (which == 0) {
                segmentRepeat.startAt(position)
                syncScrubberMarkers()
                showGestureHint("已设置 A · ${TimeFormat.formatDuration(position)}")
            } else if (segmentRepeat.endAt(position)) {
                syncScrubberMarkers()
                showGestureHint("A–B 循环已开启")
            } else {
                Toast.makeText(this, "请先设 A，再向后至少 1 秒设置 B。", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showSleepTimer() {
        val minutes = intArrayOf(0, 15, 30, 45, 60, 90)
        val remainingMin = if (sleepDeadlineMs > 0L) {
            ((sleepDeadlineMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L) / 60_000L + 1L)
        } else 0L
        val rows = minutes.mapIndexed { idx, min ->
            PlaybackToolRow(
                title = if (min == 0) "关闭定时" else "${min} 分钟后暂停",
                selected = idx == 0 && sleepDeadlineMs == 0L
            ) {
                mainHandler.removeCallbacks(sleepTimer)
                val delay = min * 60_000L
                sleepDeadlineMs = if (delay > 0L) SystemClock.elapsedRealtime() + delay else 0L
                if (delay > 0L) mainHandler.postDelayed(sleepTimer, delay)
                showGestureHint(if (delay > 0L) "将在 ${min} 分钟后暂停" else "已取消定时")
            }
        }
        openPlaybackTool(
            PlaybackToolPage(
                title = "定时暂停",
                subtitle = if (remainingMin > 0L) "当前已设定 · 约剩余 ${remainingMin} 分钟" else "倒计时结束后自动暂停并保护电量",
                groups = listOf(PlaybackToolGroup("定时选项", rows))
            )
        )
    }

    private fun applySleepTimerIfDue() {
        if (sleepDeadlineMs == 0L || SystemClock.elapsedRealtime() < sleepDeadlineMs) return
        sleepDeadlineMs = 0L
        resumePlaybackAfterBackground = false
        mainHandler.removeCallbacks(sleepTimer)
        playbackEndHandled = true
        playbackPause()
        showControls(autoHide = false)
        showGestureHint("定时结束 · 已暂停")
    }

    private fun effectivePlaybackSpeed(): Float =
        if (longPressActive) cfg().longPressSpeed else speedSteps[speedIndex]

    private fun showPlaybackSpeeds() {
        showPlaybackChoices("播放倍速", speedSteps.map { "${it}×" }, speedIndex) { index ->
            speedIndex = index
            val speed = speedSteps[index]
            normalSpeedBeforeHold = speed
            playbackSetSpeed(speed)
            speedButton.text = "${speed}x"
        }
    }

    private fun setupGestures() {
        gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                if (suppressNextTapAfterLongPress) {
                    suppressNextTapAfterLongPress = false
                    return true
                }
                if (suppressNextSingleTap) {
                    suppressNextSingleTap = false
                    return true
                }
                if (interactionLocked) {
                    lockButton.visibility = View.VISIBLE
                    return true
                }
                if (controlsVisible) hideControls() else showControls(autoHide = true)
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                // The touch listener below performs the action immediately on the second
                // ACTION_UP. Keeping this callback side-effect free avoids a race where the
                // platform detector fires in addition to our player gesture handler.
                return true
            }
        })

        videoTouchSurface.setOnTouchListener { view, event ->
            if (interactionLocked) {
                if (event.actionMasked == MotionEvent.ACTION_UP) lockButton.visibility = View.VISIBLE
                return@setOnTouchListener true
            }

            // 双指手势结束后，剩余的那根手指必须一直被消费到抬起，
            // 否则它会突然变成单指快进、亮度或音量手势。
            if (suppressSingleTouchAfterTransform && event.pointerCount < 2) {
                if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                    suppressSingleTouchAfterTransform = false
                }
                return@setOnTouchListener true
            }

            if (event.pointerCount >= 2 || transformGestureActive) {
                if (longPressActive) {
                    playbackSetSpeed(normalSpeedBeforeHold)
                    longPressActive = false
                    showGestureHint("恢复 ${normalSpeedBeforeHold}x")
                }
                handleTransformGesture(event)
                longPressRunnable?.let { mainHandler.removeCallbacks(it) }
                true
            } else {
                val manualDoubleTap = detectManualDoubleTap(event)
                if (!manualDoubleTap) gestureDetector.onTouchEvent(event)
                handlePlayerTouch(view, event)
                handleLongPressSpeed(event)
                true
            }
        }
    }

    private fun detectManualDoubleTap(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_UP ||
            gestureMode != GestureMode.NONE ||
            longPressActive ||
            transformGestureActive
        ) return false

        val now = SystemClock.uptimeMillis()
        val tapDistance = dp(72).toFloat()
        val dx = event.x - lastTapX
        val dy = event.y - lastTapY
        val isDoubleTap = lastTapUptime > 0L &&
            now - lastTapUptime <= 360L &&
            sqrt(dx * dx + dy * dy) <= tapDistance

        if (isDoubleTap) {
            lastTapUptime = 0L
            suppressNextSingleTap = true
            mainHandler.postDelayed({ suppressNextSingleTap = false }, 520L)
            handleDoubleTapAction(event)
            return true
        }

        lastTapUptime = now
        lastTapX = event.x
        lastTapY = event.y
        return false
    }

    private fun handleDoubleTapAction(event: MotionEvent) {
        if (interactionLocked) return
        suppressControlsUntilMs = SystemClock.elapsedRealtime() + 650L
        if (!hasPlayback()) return

        if (!cfg().doubleTapSeekEnabled) {
            togglePlayPause()
            playerGestureOverlay?.showPlayPauseBurst(playbackIsPlaying())
            hideControls()
            return
        }

        val duration = playbackDurationMs().takeIf { it > 0L } ?: 0L
        val stepSeconds = cfg().doubleTapSeekSeconds
        val delta = stepSeconds * 1000L
        val edgeRatio = when (cfg().doubleTapSeekZone) {
            AppSettings.DOUBLE_TAP_ZONE_EDGE_15 -> 0.15f
            AppSettings.DOUBLE_TAP_ZONE_EDGE_25 -> 0.25f
            AppSettings.DOUBLE_TAP_ZONE_THIRDS -> 0.33f
            else -> 0.20f
        }
        val leftEdge = playerView.width * edgeRatio
        val rightEdge = playerView.width * (1f - edgeRatio)
        val now = SystemClock.uptimeMillis()

        if (event.x < leftEdge && duration > 0L) {
            val target = (playbackPositionMs() - delta).coerceAtLeast(0L)
            playbackSeekTo(target)
            doubleTapAccumSeconds = if (doubleTapLastRight == false && now <= doubleTapResetDeadlineMs) {
                doubleTapAccumSeconds + stepSeconds
            } else {
                stepSeconds
            }
            doubleTapLastRight = false
            doubleTapResetDeadlineMs = now + 780L
            runCatching { videoTouchSurface.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
            playerGestureOverlay?.showDoubleTapSeek(isRight = false, totalSeconds = doubleTapAccumSeconds, touchX = event.x, touchY = event.y)
        } else if (event.x > rightEdge && duration > 0L) {
            val target = (playbackPositionMs() + delta).coerceAtMost(duration)
            playbackSeekTo(target)
            doubleTapAccumSeconds = if (doubleTapLastRight == true && now <= doubleTapResetDeadlineMs) {
                doubleTapAccumSeconds + stepSeconds
            } else {
                stepSeconds
            }
            doubleTapLastRight = true
            doubleTapResetDeadlineMs = now + 780L
            runCatching { videoTouchSurface.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
            playerGestureOverlay?.showDoubleTapSeek(isRight = true, totalSeconds = doubleTapAccumSeconds, touchX = event.x, touchY = event.y)
        } else {
            doubleTapAccumSeconds = 0
            doubleTapLastRight = null
            togglePlayPause()
            playerGestureOverlay?.showPlayPauseBurst(playbackIsPlaying())
            hideControls()
        }
    }

    private fun handleTransformGesture(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_DOWN -> {
                if (event.pointerCount >= 2) {
                    beginTransformGesture(event)
                }
            }

            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount >= 2) {
                    if (!transformGestureActive) beginTransformGesture(event)
                    updateTransformGesture(event)
                }
            }

            MotionEvent.ACTION_POINTER_UP -> finishTransformGesture(waitForRemainingFinger = true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> finishTransformGesture(waitForRemainingFinger = false)
        }
    }

    private fun beginTransformGesture(event: MotionEvent) {
        transformGestureActive = true
        suppressSingleTouchAfterTransform = false
        gestureMode = GestureMode.NONE
        transformLastDistance = pointerDistance(event).coerceAtLeast(1f)
        transformLastAngle = pointerAngle(event)
        val focus = pointerFocus(event)
        transformLastFocusX = focus.first
        transformLastFocusY = focus.second

        longPressRunnable?.let { mainHandler.removeCallbacks(it) }
        if (longPressActive) {
            playbackSetSpeed(normalSpeedBeforeHold)
            longPressActive = false
        }
        seekPreviewEngine.endScrub()
        hideSeekPreviewAfterDrag()
        miniSeekBar.visibility = View.GONE
        hideControls()
        suppressControlsUntilMs = SystemClock.elapsedRealtime() + 700L
        applyVideoTransform()
    }

    private fun updateTransformGesture(event: MotionEvent) {
        val distance = pointerDistance(event).coerceAtLeast(1f)
        val angle = pointerAngle(event)
        val focus = pointerFocus(event)

        val oldScale = videoScale.coerceAtLeast(0.01f)
        val rawScaleStep = (distance / transformLastDistance).coerceIn(0.75f, 1.33f)
        val newScale = (oldScale * rawScaleStep).coerceIn(0.50f, 6.0f)
        val appliedScaleStep = newScale / oldScale

        var rotationStep = normalizeAngle(angle - transformLastAngle).coerceIn(-15f, 15f)
        if (abs(rotationStep) < 0.35f) rotationStep = 0f
        val radians = Math.toRadians(rotationStep.toDouble())
        val cosValue = cos(radians).toFloat()
        val sinValue = sin(radians).toFloat()

        // 以双指中心为锚点进行增量缩放、旋转和平移；锚点移动就是平移，
        // 因而缩放与旋转可以同时进行，不再突然锁死或飞走。
        val centerX = videoTouchSurface.width / 2f
        val centerY = videoTouchSurface.height / 2f
        val anchorX = transformLastFocusX - centerX - videoTranslationX
        val anchorY = transformLastFocusY - centerY - videoTranslationY
        val transformedX = (anchorX * cosValue - anchorY * sinValue) * appliedScaleStep
        val transformedY = (anchorX * sinValue + anchorY * cosValue) * appliedScaleStep

        videoScale = newScale
        videoRotation = normalizeAngle(videoRotation + rotationStep)
        val constrained = constrainVideoTranslation(
            focus.first - centerX - transformedX,
            focus.second - centerY - transformedY
        )
        videoTranslationX = constrained.first
        videoTranslationY = constrained.second
        applyVideoTransform()

        transformLastDistance = distance
        transformLastAngle = angle
        transformLastFocusX = focus.first
        transformLastFocusY = focus.second

        updateTransformResetButton()
        gestureHintText.text = "缩放 ${String.format("%.2f", videoScale)}x · 旋转 ${videoRotation.toInt()}°"
        gestureHintText.visibility = View.VISIBLE
        mainHandler.removeCallbacks(hideHintRunnable)
        mainHandler.postDelayed(hideHintRunnable, 650L)
    }

    private fun finishTransformGesture(waitForRemainingFinger: Boolean) {
        if (!transformGestureActive) return
        transformGestureActive = false
        suppressSingleTouchAfterTransform = waitForRemainingFinger

        if (videoScale in 0.96f..1.04f) videoScale = 1f
        val nearestRightAngle = (videoRotation / 90f).roundToInt() * 90f
        if (abs(normalizeAngle(videoRotation - nearestRightAngle)) <= 3.5f) {
            videoRotation = normalizeAngle(nearestRightAngle)
        }
        val constrained = constrainVideoTranslation(videoTranslationX, videoTranslationY)
        videoTranslationX = constrained.first
        videoTranslationY = constrained.second
        applyVideoTransform()
        updateTransformResetButton()
        suppressControlsUntilMs = SystemClock.elapsedRealtime() + 500L
        mainHandler.removeCallbacks(hideHintRunnable)
        mainHandler.postDelayed(hideHintRunnable, 500L)
    }

    private fun constrainVideoTranslation(x: Float, y: Float): Pair<Float, Float> {
        val viewportWidth = videoTouchSurface.width.toFloat().coerceAtLeast(1f)
        val viewportHeight = videoTouchSurface.height.toFloat().coerceAtLeast(1f)
        val radians = Math.toRadians(videoRotation.toDouble())
        val cosValue = abs(cos(radians)).toFloat()
        val sinValue = abs(sin(radians)).toFloat()
        val scaledWidth = viewportWidth * videoScale
        val scaledHeight = viewportHeight * videoScale
        val rotatedWidth = scaledWidth * cosValue + scaledHeight * sinValue
        val rotatedHeight = scaledWidth * sinValue + scaledHeight * cosValue
        val maxX = max(0f, (rotatedWidth - viewportWidth) / 2f)
        val maxY = max(0f, (rotatedHeight - viewportHeight) / 2f)
        return x.coerceIn(-maxX, maxX) to y.coerceIn(-maxY, maxY)
    }

    private fun applyVideoTransform() {
        val mirrorSign = if (videoMirrored) -1f else 1f
        val targets = listOf<View>(playerView, vlcVideoLayout)
        targets.forEach { target ->
            target.animate().cancel()
            target.pivotX = target.width / 2f
            target.pivotY = target.height / 2f
            target.scaleX = videoScale * mirrorSign
            target.scaleY = videoScale
            target.rotation = videoRotation
            target.translationX = videoTranslationX
            target.translationY = videoTranslationY
        }
    }

    private fun normalizeAngle(value: Float): Float {
        var result = value
        while (result > 180f) result -= 360f
        while (result < -180f) result += 360f
        return result
    }

    private fun pointerDistance(event: MotionEvent): Float {
        if (event.pointerCount < 2) return 1f
        val dx = event.getX(0) - event.getX(1)
        val dy = event.getY(0) - event.getY(1)
        return sqrt(dx * dx + dy * dy)
    }

    private fun pointerAngle(event: MotionEvent): Float {
        if (event.pointerCount < 2) return 0f
        val dx = event.getX(1) - event.getX(0)
        val dy = event.getY(1) - event.getY(0)
        return (atan2(dy, dx) * 180f / PI.toFloat())
    }

    private fun pointerFocus(event: MotionEvent): Pair<Float, Float> {
        if (event.pointerCount < 2) return event.x to event.y
        return ((event.getX(0) + event.getX(1)) / 2f) to ((event.getY(0) + event.getY(1)) / 2f)
    }

    private fun resetVideoTransform() {
        videoScale = 1f
        videoRotation = 0f
        videoTranslationX = 0f
        videoTranslationY = 0f
        val mirrorSign = if (videoMirrored) -1f else 1f
        listOf<View>(playerView, vlcVideoLayout).forEach { target ->
            target.animate()
                .scaleX(mirrorSign)
                .scaleY(1f)
                .rotation(0f)
                .translationX(0f)
                .translationY(0f)
                .setDuration(220L)
                .setInterpolator(SpringMotion.SPRING_SNAPPY)
                .start()
        }
        updateTransformResetButton()
    }

    private fun updateTransformResetButton() {
        val changed = videoScale < 0.98f ||
            videoScale > 1.02f ||
            abs(videoRotation) > 1f ||
            abs(videoTranslationX) > 4f ||
            abs(videoTranslationY) > 4f
        transformResetButton.visibility = if (changed) View.VISIBLE else View.GONE
    }

    private fun handleLongPressSpeed(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                longPressActive = false
                suppressNextTapAfterLongPress = false
                longPressRunnable?.let { mainHandler.removeCallbacks(it) }
                if (cfg().option(PlayerOption.HOLD_SPEED) == 0) return
                longPressRunnable = Runnable {
                    if (gestureMode == GestureMode.NONE && playbackIsPlaying()) {
                        normalSpeedBeforeHold = speedSteps.getOrNull(speedIndex) ?: 1.0f
                        longPressActive = true
                        suppressNextTapAfterLongPress = true
                        playbackSetSpeed(cfg().longPressSpeed)
                        runCatching { videoTouchSurface.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
                        playerGestureOverlay?.setHoldSpeed(true, "${cfg().longPressSpeed}× 倍速")
                    }
                }
                mainHandler.postDelayed(longPressRunnable!!, 420L)
            }
            MotionEvent.ACTION_MOVE -> {
                if (gestureMode != GestureMode.NONE) {
                    longPressRunnable?.let { mainHandler.removeCallbacks(it) }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                longPressRunnable?.let { mainHandler.removeCallbacks(it) }
                if (longPressActive) {
                    playbackSetSpeed(normalSpeedBeforeHold)
                    longPressActive = false
                    playerGestureOverlay?.setHoldSpeed(false)
                    showGestureHint("恢复 ${normalSpeedBeforeHold}x")
                }
            }
        }
    }

    private fun handlePlayerTouch(view: View, event: MotionEvent) {
        // 长按加速期间，当前手指只负责维持倍速；吸收移动事件，避免误触发亮度、音量或快进。
        if (longPressActive) {
            if (event.actionMasked == MotionEvent.ACTION_MOVE) {
                return
            }
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                gestureMode = GestureMode.NONE
                return
            }
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                lastSwipeX = event.x
                swipeAccumDeltaMs = 0.0
                swipePrecisionLabel = ""
                startPositionMs = playbackPositionMs()
                previewSeekMs = startPositionMs
                startVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                val brightness = window.attributes.screenBrightness
                startBrightness = if (brightness >= 0f) brightness else 0.55f
                gestureMode = GestureMode.NONE
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - downX
                val dy = event.y - downY
                if (gestureMode == GestureMode.NONE && (abs(dx) > 40f || abs(dy) > 40f)) {
                    val inCenterBand = downX in (view.width * 0.34f)..(view.width * 0.66f)
                    gestureMode = if (abs(dx) > abs(dy)) {
                        GestureMode.SEEK
                    } else if (dy > 40f && inCenterBand && cfg().option(PlayerOption.SWIPE_DISMISS_PLAYER) == 1 && !transformGestureActive && videoScale <= 1.05f) {
                        hideControls()
                        GestureMode.DISMISS
                    } else if (downX < view.width / 2f) {
                        GestureMode.BRIGHTNESS
                    } else {
                        GestureMode.VOLUME
                    }
                    if (gestureMode == GestureMode.SEEK) {
                        lastSwipeX = event.x
                        swipeAccumDeltaMs = 0.0
                        swipePrecisionLabel = ""
                        suppressAutoControlsDuringSeek = true
                        hideControls()
                        if (cinemaControls) {
                            mainHandler.removeCallbacks(hideHintRunnable)
                            gestureHintText.visibility = View.GONE
                            transformResetButton.visibility = View.GONE
                        }
                        showSeekPreview(startPositionMs, deltaMs = 0L)
                        showMiniSeekProgress(startPositionMs)
                        val duration = playbackDurationMs()
                        if (!cinemaControls && cfg().smartSeekEnabled && duration > 0L) {
                            showGestureHint("智能拖动：${smartSeekTierLabel(duration)}")
                        }
                    }
                }

                when (gestureMode) {
                    GestureMode.SEEK -> handleSeekGesture(event.x, dy, view.width)
                    GestureMode.BRIGHTNESS -> if (cfg().option(PlayerOption.VERTICAL_BRIGHTNESS) == 1) {
                        handleBrightnessGesture(dy, view.height)
                    }
                    GestureMode.VOLUME -> if (cfg().option(PlayerOption.VERTICAL_VOLUME) == 1) {
                        handleVolumeGesture(dy, view.height)
                    }
                    GestureMode.DISMISS -> handleSwipeDismissMove(dy)
                    GestureMode.NONE -> Unit
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (gestureMode == GestureMode.SEEK) {
                    suppressControlsUntilMs = SystemClock.elapsedRealtime() + 1100L
                    playbackSeekTo(previewSeekMs)
                    hideSeekPreviewAfterDrag()
                    scheduleHideMiniSeekBar()
                } else if (gestureMode == GestureMode.DISMISS) {
                    handleSwipeDismissEnd(event.y - downY)
                }
                gestureMode = GestureMode.NONE
            }
        }
    }

    private fun handleSeekGesture(currentX: Float, dyFromDown: Float, width: Int) {
        val duration = playbackDurationMs()
        if (duration <= 0L || width <= 0) return
        val fullSwipeRatio = effectiveSwipeSeekRatio(duration)
        val fullSwipeSpanMs = (duration * fullSwipeRatio).coerceAtLeast(1.0)
        val (precisionMult, precisionLabel) = ScrubberGeometry.precisionMultiplierForVerticalOffset(
            dyFromDown, resources.displayMetrics.density
        )
        if (precisionLabel != swipePrecisionLabel) {
            swipePrecisionLabel = precisionLabel
            runCatching { videoTouchSurface.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
        }
        val stepDx = currentX - lastSwipeX
        lastSwipeX = currentX
        swipeAccumDeltaMs += (stepDx / width.toDouble()) * fullSwipeSpanMs * precisionMult
        previewSeekMs = (startPositionMs + swipeAccumDeltaMs.toLong()).coerceIn(0L, duration)
        showSeekPreview(previewSeekMs, deltaMs = previewSeekMs - startPositionMs, precisionLabel = precisionLabel)
        showMiniSeekProgress(previewSeekMs)
    }

    private fun showMiniSeekProgress(targetMs: Long) {
        val duration = playbackDurationMs()
        if (duration <= 0L) return
        miniSeekBar.progress = ((targetMs.coerceIn(0L, duration) * 1000L) / duration)
            .toInt()
            .coerceIn(0, 1000)
        miniSeekBar.visibility = View.VISIBLE
        mainHandler.removeCallbacks(hideMiniSeekBarRunnable)
    }

    private fun scheduleHideMiniSeekBar() {
        mainHandler.removeCallbacks(hideMiniSeekBarRunnable)
        mainHandler.postDelayed(hideMiniSeekBarRunnable, 1000L)
    }

    private fun showSeekPreview(targetMs: Long, deltaMs: Long = 0L, precisionLabel: String = "") {
        val formattedTime = TimeFormat.formatDuration(targetMs)
        val deltaText = if (abs(deltaMs) >= 1000L) {
            val sign = if (deltaMs >= 0L) "+" else "-"
            "  ($sign${TimeFormat.formatDuration(abs(deltaMs))})"
        } else ""
        seekPreviewTime.text = formattedTime + deltaText
        seekPreviewPrecision?.let { badge ->
            if (precisionLabel.isNotBlank()) {
                badge.text = precisionLabel
                badge.visibility = View.VISIBLE
            } else {
                badge.visibility = View.GONE
            }
        }
        seekPreviewPanel.animate().cancel()
        seekPreviewPanel.alpha = 1f

        if (!cfg().seekPreviewEnabled) {
            seekPreviewPanel.layoutParams = seekPreviewPanel.layoutParams.apply { height = ViewGroup.LayoutParams.WRAP_CONTENT }
            seekPreviewPanel.visibility = View.VISIBLE
            seekPreviewImage.visibility = View.GONE
            mainHandler.removeCallbacks(hidePreviewRunnable)
            return
        }

        val uri = currentUri
        val uriKey = uri?.toString().orEmpty()
        val wasHidden = seekPreviewPanel.visibility != View.VISIBLE
        val previewHeight = if (cinemaControls && cinemaPreviewHeight > 0) cinemaPreviewHeight
        else minOf(164, (resources.configuration.screenHeightDp * 0.45f).toInt().coerceAtLeast(100))
        if (seekPreviewPanel.layoutParams.height != dp(previewHeight)) {
            seekPreviewPanel.layoutParams = seekPreviewPanel.layoutParams.apply { height = dp(previewHeight) }
        }
        // Instant 0ms lookup: exact bucket OR closest pre-warmed filmstrip frame -> NEVER flashes black/blank!
        val instantFrame = if (uriKey.isNotEmpty()) seekPreviewEngine.findNearestFrame(uriKey, targetMs) else null
        if (instantFrame != null) {
            seekPreviewImage.setImageBitmap(instantFrame)
            seekPreviewHasRenderedBitmap = true
        } else if (wasHidden && !seekPreviewHasRenderedBitmap) {
            seekPreviewImage.setImageResource(R.drawable.ic_video_placeholder)
        }
        seekPreviewImage.visibility = View.VISIBLE
        seekPreviewPanel.visibility = View.VISIBLE
        if (wasHidden && cfg().uiAnimationEnabled) {
            seekPreviewPanel.scaleX = 0.92f
            seekPreviewPanel.scaleY = 0.92f
            seekPreviewPanel.alpha = 0f
            seekPreviewPanel.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(140L)
                .setInterpolator(SpringMotion.SPRING_SNAPPY)
                .start()
        }
        mainHandler.removeCallbacks(hidePreviewRunnable)

        if (uri != null) {
            val isRemote = isRemoteMediaUri(uri)
            seekPreviewEngine.requestScrubFrame(
                uri = uri,
                targetMs = targetMs,
                durationMs = playbackDurationMs(),
                mode = cfg().seekPreviewMode,
                remoteLoader = if (isRemote) { u, ms ->
                    remotePreviewUriFor(u, ms)?.let(::loadRemotePreview)
                } else null
            ) { frameUriKey, bitmap ->
                runOnUiThread {
                    if (currentUri?.toString() == frameUriKey && seekPreviewPanel.visibility == View.VISIBLE) {
                        seekPreviewImage.setImageBitmap(bitmap)
                        seekPreviewHasRenderedBitmap = true
                    }
                }
            }
        }
    }

    private fun hideSeekPreviewAfterDrag() {
        seekPreviewEngine.endScrub()
        mainHandler.removeCallbacks(hidePreviewRunnable)
        if (cfg().seekPreviewDisappearMode == AppSettings.PREVIEW_HIDE_FAST) {
            seekPreviewPanel.animate()
                .alpha(0f)
                .scaleX(0.95f)
                .scaleY(0.95f)
                .setDuration(120L)
                .withEndAction {
                    seekPreviewPanel.visibility = View.GONE
                    seekPreviewPanel.alpha = 1f
                    seekPreviewPanel.scaleX = 1f
                    seekPreviewPanel.scaleY = 1f
                }
                .start()
        } else {
            seekPreviewPanel.animate().cancel()
            seekPreviewPanel.alpha = 1f
            seekPreviewPanel.scaleX = 1f
            seekPreviewPanel.scaleY = 1f
            seekPreviewPanel.visibility = View.GONE
        }
    }

    private fun remotePreviewUriFor(uri: Uri, targetMs: Long): Uri? {
        if (!isRemoteMediaUri(uri)) return null
        val path = uri.getQueryParameter("path")?.takeIf { it.isNotBlank() } ?: return null
        val endpoint = (uri.path ?: return null).removeSuffix("/media") + "/thumb-at"
        return uri.buildUpon()
            .path(endpoint)
            .clearQuery()
            .appendQueryParameter("path", path)
            .appendQueryParameter("timeMs", targetMs.coerceAtLeast(0L).toString())
            .build()
    }

    private fun loadRemotePreview(uri: Uri): Bitmap? {
        for (candidate in networkUriCandidates(uri)) {
            val connection = try {
                (URL(candidate.toString()).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 2000
                    readTimeout = 6000
                    requestMethod = "GET"
                    instanceFollowRedirects = true
                    useCaches = false
                    setRequestProperty("Accept", "image/jpeg")
                    setRequestProperty("User-Agent", "GPlayerProMax/6.3 Android")
                }
            } catch (_: Throwable) {
                continue
            }
            try {
                if (connection.responseCode !in 200..299) continue
                val bitmap = connection.inputStream.use { BitmapFactory.decodeStream(it) }
                if (bitmap != null) {
                    markNetworkServerSuccess(candidate)
                    return bitmap
                }
            } catch (_: Throwable) {
                // Try the next configured Wi-Fi address.
            } finally {
                connection.disconnect()
            }
        }
        return null
    }

    private fun handleBrightnessGesture(dy: Float, height: Int) {
        if (height <= 0) return
        val change = -dy / height.toFloat()
        val value = (startBrightness + change).coerceIn(0.02f, 1.0f)
        val lp = window.attributes
        lp.screenBrightness = value
        window.attributes = lp
        playerGestureOverlay?.showBrightnessHud(value)
    }

    private fun handleVolumeGesture(dy: Float, height: Int) {
        if (height <= 0) return
        val change = (-dy / height.toFloat() * maxVolume).toInt()
        val value = (startVolume + change).coerceIn(0, maxVolume)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0)
        val fraction = value.toFloat() / maxVolume.toFloat()
        val boost = cfg().audioBoostPercent
        val effectiveFraction = if (boost > 100 && value == maxVolume) boost / 100f else fraction
        playerGestureOverlay?.showVolumeHud(effectiveFraction, if (value == maxVolume) boost else null)
    }

    private fun hasPlayback(): Boolean = if (usingVlcFallback) {
        vlcPlayer != null
    } else {
        player != null
    }

    private fun playbackIsPlaying(): Boolean = if (usingVlcFallback) {
        vlcPlayer?.isPlaying == true
    } else {
        player?.isPlaying == true
    }

    private fun exoAbsolutePositionMs(exoPlayer: ExoPlayer): Long {
        val localPosition = exoPlayer.currentPosition.coerceAtLeast(0L)
        return if (isTranscodedMediaUri(activePlayerUri)) {
            (localPosition + activeTranscodeOffsetMs).coerceAtLeast(0L)
        } else {
            localPosition
        }
    }

    private fun playbackPositionMs(): Long = if (usingVlcFallback) {
        vlcPlayer?.time?.coerceAtLeast(0L) ?: 0L
    } else {
        player?.let { exoAbsolutePositionMs(it) } ?: 0L
    }

    private fun playbackDurationMs(): Long = if (usingVlcFallback) {
        maxOf(vlcPlayer?.length?.coerceAtLeast(0L) ?: 0L, knownRemoteDurationMs)
    } else {
        val exoDuration = player?.duration?.takeIf { it > 0L } ?: 0L
        val offsetDuration = if (isTranscodedMediaUri(activePlayerUri) && exoDuration > 0L) {
            (exoDuration + activeTranscodeOffsetMs).coerceAtLeast(0L)
        } else {
            exoDuration
        }
        maxOf(offsetDuration, knownRemoteDurationMs)
    }

    private fun playbackSeekTo(positionMs: Long) {
        val duration = playbackDurationMs()
        val target = positionMs.coerceAtLeast(0L).let { value ->
            if (duration > 0L) value.coerceAtMost(duration) else value
        }
        if (duration <= 0L || target < duration - 500L) {
            playbackEndHandled = false
            journalFinished = false
        }
        if (usingVlcFallback) {
            val candidate = vlcPlayer ?: return
            val shouldResume = vlcShouldPlay || candidate.isPlaying
            vlcShouldPlay = shouldResume
            mainHandler.removeCallbacks(resumeVlcAfterSeekRunnable)
            runCatching { candidate.setTime(target) }
            if (shouldResume) {
                // VLC briefly flushes the audio decoder after an HTTP seek. Re-assert the
                // play intent after the new timestamp is accepted, without toggling pause.
                mainHandler.postDelayed(resumeVlcAfterSeekRunnable, 140L)
            }
        } else if (isTranscodedMediaUri(activePlayerUri)) {
            seekRemoteTranscodedTo(target, duration)
        } else {
            player?.seekTo(target)
        }
        aiSubtitleController?.updatePlaybackPosition(target)
        renderCurrentAiSubtitle(target)
    }

    private fun seekRemoteTranscodedTo(targetMs: Long, durationMs: Long) {
        val sourceUri = currentUri ?: return
        val exoPlayer = player ?: return
        val safeTarget = if (durationMs > 1000L && targetMs >= durationMs) {
            durationMs - 1000L
        } else {
            targetMs
        }.coerceAtLeast(0L)
        val transcodeUri = if (isAudioCompatMediaUri(activePlayerUri)) {
            audioCompatUriFor(sourceUri, safeTarget)
        } else {
            transcodeUriFor(sourceUri, safeTarget)
        } ?: return
        val shouldResume = exoPlayer.playWhenReady || exoPlayer.isPlaying
        val speed = exoPlayer.playbackParameters.speed
        playbackEndHandled = false
        showGestureHint("正在定位到 ${TimeFormat.formatDuration(safeTarget)}")
        retryExoWithUri(transcodeUri, 0L, shouldResume)
        player?.setPlaybackSpeed(speed)
    }

    private fun playbackPlay() {
        if (playbackDurationMs() <= 0L || playbackPositionMs() < playbackDurationMs() - 500L) {
            playbackEndHandled = false
        }
        if (usingVlcFallback) {
            vlcShouldPlay = true
            mainHandler.removeCallbacks(resumeVlcAfterSeekRunnable)
            vlcPlayer?.play()
        } else {
            player?.play()
        }
    }

    private fun playbackPause() {
        if (usingVlcFallback) {
            vlcShouldPlay = false
            mainHandler.removeCallbacks(resumeVlcAfterSeekRunnable)
            vlcPlayer?.pause()
        } else {
            player?.pause()
        }
    }

    private fun playbackSetSpeed(speed: Float) {
        if (usingVlcFallback) vlcPlayer?.setRate(speed) else player?.setPlaybackSpeed(speed)
    }

    private fun togglePlayPause() {
        if (!hasPlayback()) return
        if (playbackIsPlaying()) playbackPause() else playbackPlay()
        updatePlayPauseIcon()
    }

    private fun updatePlayPauseIcon() {
        val playing = playbackIsPlaying()
        playPauseButton.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
        playPauseButton.contentDescription = if (playing) "暂停" else "播放"
    }

    private fun updateProgress() {
        if (!hasPlayback()) return
        val duration = playbackDurationMs()
        val position = playbackPositionMs()
        if (!isDraggingSeekBar) {
            val progressVal = if (duration > 0L) ((position * 1000L) / duration).toInt().coerceIn(0, 1000) else 0
            seekBar?.isEnabled = duration > 0L
            seekBar?.progress = progressVal
            cinemaScrubber?.let { scrubber ->
                scrubber.isEnabled = duration > 0L
                scrubber.progress = progressVal
                val bufferedMs = if (!usingVlcFallback) {
                    val buf = player?.bufferedPosition?.coerceAtLeast(0L) ?: 0L
                    if (isTranscodedMediaUri(activePlayerUri)) buf + activeTranscodeOffsetMs else buf
                } else 0L
                scrubber.bufferedProgress = if (duration > 0L) ((bufferedMs * 1000L) / duration).toInt().coerceIn(0, 1000) else 0
            }
            showTimeReadout(position, duration)
        }
        if (duration > 0L) {
            aiSubtitleController?.updateDuration(duration)
        }
        aiSubtitleController?.updatePlaybackPosition(position)
        renderCurrentAiSubtitle(position)
    }

    private fun showTimeReadout(position: Long, duration: Long) {
        val elapsed = TimeFormat.formatDuration(position)
        val total = if (duration > 0L) TimeFormat.formatDuration(duration) else "--:--"
        if (durationText != null) {
            if (!android.text.TextUtils.equals(currentTimeText.text, elapsed)) {
                currentTimeText.text = elapsed
            }
            if (!android.text.TextUtils.equals(durationText?.text, total)) {
                durationText?.text = total
            }
            return
        }
        val label = "$elapsed / $total"
        if (android.text.TextUtils.equals(currentTimeText.text, label)) return
        currentTimeText.text = SpannableString(label).apply {
            setSpan(ForegroundColorSpan(0xFFD0DAE5.toInt()), elapsed.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun showControls(autoHide: Boolean) {
        if (inPipMode || gestureMode == GestureMode.SEEK || SystemClock.elapsedRealtime() < suppressControlsUntilMs) {
            return
        }
        if (interactionLocked) {
            hideControls()
            return
        }
        controlsVisible = true
        val animate = cfg().uiAnimationEnabled
        fun reveal(view: View?, fromYDp: Float = 0f) {
            if (view == null) return
            if (animate) SpringMotion.animateShow(view, fromTranslationYDp = fromYDp, durationMs = 210L)
            else {
                view.animate().cancel()
                view.alpha = 1f
                view.translationY = 0f
                view.visibility = View.VISIBLE
            }
        }
        if (cinemaControls || cfg().showVideoNameOverlay) reveal(topControls, -10f)
        else topControls.visibility = View.GONE
        reveal(cinemaTopScrim, 0f)
        reveal(cinemaBottomScrim, 0f)
        reveal(bottomControls, 14f)
        topRightActions?.let { reveal(it, -10f) } ?: reveal(favoriteButton, 0f)
        reveal(lockButton, if (cinemaControls) -10f else 0f)
        reveal(decoderModeButton, 0f)
        reveal(seekModeButton, 0f)
        reveal(playerToolsButton, 0f)
        updateCinemaMetaLine()
        updateFrameStepVisibility()
        updateResetButtonPosition()
        updateAiSubtitleLift(animate = animate)
        hideSystemUi()
        if (autoHide) scheduleHideControls() else mainHandler.removeCallbacks(hideControlsRunnable)
    }

    private fun hideControls() {
        controlsVisible = false
        val animate = cfg().uiAnimationEnabled && !inPipMode
        fun conceal(view: View?, toYDp: Float = 0f) {
            if (view == null) return
            if (animate) SpringMotion.animateHide(view, toTranslationYDp = toYDp, durationMs = 165L)
            else {
                view.animate().cancel()
                view.visibility = View.GONE
            }
        }
        conceal(topControls, -10f)
        conceal(cinemaTopScrim, 0f)
        conceal(cinemaBottomScrim, 0f)
        conceal(bottomControls, 14f)
        topRightActions?.let { conceal(it, -10f) } ?: conceal(favoriteButton, 0f)
        conceal(decoderModeButton, 0f)
        conceal(seekModeButton, 0f)
        conceal(playerToolsButton, 0f)
        if (interactionLocked && !inPipMode) {
            lockButton.visibility = View.VISIBLE
            lockButton.alpha = 1f
            lockButton.translationY = 0f
        } else {
            conceal(lockButton, if (cinemaControls) -10f else 0f)
        }
        updateResetButtonPosition()
        updateAiSubtitleLift(animate = animate)
        hideSystemUi()
    }

    private fun scheduleHideControls() {
        mainHandler.removeCallbacks(hideControlsRunnable)
        if (playbackToolSheet?.isShowing == true) return
        val delay = cfg().autoHideMillis
        if (delay > 0L) {
            mainHandler.postDelayed(hideControlsRunnable, delay)
        }
    }

    private fun showGestureHint(text: String) {
        if (cinemaControls && (gestureMode == GestureMode.SEEK || miniSeekBar.visibility == View.VISIBLE)) return
        gestureHintText.text = text
        gestureHintText.visibility = View.VISIBLE
        mainHandler.removeCallbacks(hideHintRunnable)
        mainHandler.postDelayed(hideHintRunnable, 850L)
        if (controlsVisible) scheduleHideControls()
    }

    private fun showPersistentGestureHint(text: String) {
        gestureHintText.text = text
        gestureHintText.visibility = View.VISIBLE
        mainHandler.removeCallbacks(hideHintRunnable)
    }

    private fun hideSystemUi() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.insetsController?.hide(
                    android.view.WindowInsets.Type.statusBars() or android.view.WindowInsets.Type.navigationBars()
                )
            } else {
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility =
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                        View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            }
        } catch (_: Throwable) {
            // Do not let immersive mode failures crash playback.
        }
    }

    private fun releaseExoPlayer() {
        val currentPlayer = player
        player = null
        exoRenderedFirstFrame = false
        mainHandler.removeCallbacks(exoVideoWatchdogRunnable)
        mainHandler.removeCallbacks(remotePlaybackStallRunnable)
        remoteExoLastPositionMs = -1L
        remoteExoStallCount = 0
        try {
            if (::playerView.isInitialized) playerView.player = null
        } catch (_: Throwable) {
        }
        try {
            currentPlayer?.release()
        } catch (_: Throwable) {
        }
    }

    private fun releaseVlcPlayer() {
        val currentPlayer = vlcPlayer
        vlcPlayer = null
        usingVlcFallback = false
        pendingVlcSeekMs = 0L
        vlcWatchdogStartPositionMs = 0L
        mainHandler.removeCallbacks(vlcPlaybackWatchdogRunnable)
        try {
            currentPlayer?.detachViews()
        } catch (_: Throwable) {
        }
        try {
            currentPlayer?.stop()
        } catch (_: Throwable) {
        }
        try {
            currentPlayer?.release()
        } catch (_: Throwable) {
        }
        try {
            libVlc?.release()
        } catch (_: Throwable) {
        }
        libVlc = null
        if (::vlcVideoLayout.isInitialized) vlcVideoLayout.visibility = View.GONE
    }

    private fun safeReleasePlayer() {
        releaseExoPlayer()
        releaseVlcPlayer()
    }

    private fun saveCurrentPosition() {
        try {
            checkpointJournal()
            if (!cfg().rememberProgress) return
            val uri = currentUri ?: return
            if (!hasPlayback()) return
            playbackMemory?.save(uri, playbackPositionMs(), playbackDurationMs())
        } catch (_: Throwable) {
            // Saving progress must never crash the player lifecycle.
        }
    }

    private fun checkpointJournal() {
        nextJournalCheckpoint = SystemClock.elapsedRealtime() + 10_000L
        val media = activeJournalMedia ?: return
        if (!::playbackJournal.isInitialized || cfg().option(PlayerOption.WATCH_HISTORY) != 1 || !hasPlayback()) return
        val state = journalProgress(playbackPositionMs(), playbackDurationMs(), journalFinished) ?: return
        val title = playlistTitles.getOrNull(playlistIndex) ?: "视频"
        runCatching { playbackJournal.checkpoint(media, title, albumTitle, state) }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!inPipMode && !backgroundAudioMode && cfg().option(PlayerOption.AUTO_PIP) == 1 && playbackIsPlaying()) {
            enterPictureInPictureCinema(silent = true)
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPipMode = isInPictureInPictureMode
        if (isInPictureInPictureMode) {
            playbackToolSheet?.dismiss()
            hideControls()
            playerGestureOverlay?.clearAll()
            bufferingOverlay?.visibility = View.GONE
            gestureHintText.visibility = View.GONE
            seekPreviewPanel.visibility = View.GONE
            miniSeekBar.visibility = View.GONE
            transformResetButton.visibility = View.GONE
        } else {
            applySafeMargins()
            showControls(autoHide = playbackIsPlaying())
        }
    }

    override fun onPause() {
        super.onPause()
        if (isInPictureInPictureMode) {
            saveCurrentPosition()
            return
        }
        resumePlaybackAfterBackground = hasPlayback() && (
            playbackIsPlaying() ||
                player?.playWhenReady == true ||
                (usingVlcFallback && vlcShouldPlay)
            )
        if (usingVlcFallback || player != null) playerViewNeedsReattach = true
        saveCurrentPosition()
        if (cfg().pauseOnBackground && !backgroundAudioMode) playbackPause()
    }

    override fun onStop() {
        super.onStop()
        saveCurrentPosition()
        if (backgroundAudioMode) return
        if (usingVlcFallback && vlcPlayer != null) {
            playerViewNeedsReattach = true
            runCatching { vlcPlayer?.detachViews() }
        } else if (!usingVlcFallback && player != null) {
            // Rebinding PlayerView after a stopped activity recreates a lost Surface/TextureView
            // on devices that otherwise return to a black frame while audio keeps playing.
            playerViewNeedsReattach = true
            runCatching { playerView.player = null }
        }
    }

    override fun onResume() {
        super.onResume()
        inPipMode = isInPictureInPictureMode
        applySleepTimerIfDue()
        if (!::playerView.isInitialized) return

        if (usingVlcFallback && playerViewNeedsReattach) {
            val candidate = vlcPlayer
            if (candidate != null) {
                val position = runCatching { candidate.time }.getOrDefault(0L).coerceAtLeast(0L)
                pendingVlcSeekMs = position
                runCatching { candidate.attachViews(vlcVideoLayout, null, false, false) }
                if (resumePlaybackAfterBackground) {
                    vlcShouldPlay = true
                    runCatching { candidate.play() }
                    if (isRemoteMediaUri(activePlayerUri ?: currentUri ?: Uri.EMPTY)) {
                        mainHandler.removeCallbacks(vlcPlaybackWatchdogRunnable)
                        mainHandler.postDelayed(vlcPlaybackWatchdogRunnable, 8000L)
                    }
                } else {
                    vlcShouldPlay = false
                    runCatching { candidate.setTime(position) }
                    runCatching { candidate.pause() }
                }
                playerViewNeedsReattach = false
            }
        } else if (!usingVlcFallback) {
            val exo = player
            if (exo != null) {
                if (playerViewNeedsReattach) {
                    runCatching {
                        playerView.player = null
                        playerView.player = exo
                    }
                }
                if (resumePlaybackAfterBackground) {
                    exo.playWhenReady = true
                    if (isTranscodedMediaUri(activePlayerUri)) {
                        mainHandler.removeCallbacks(exoVideoWatchdogRunnable)
                        mainHandler.postDelayed(exoVideoWatchdogRunnable, 12000L)
                    } else {
                        scheduleExoVideoWatchdog(exo)
                    }
                }
                playerViewNeedsReattach = false
            }
        }
        resumePlaybackAfterBackground = false
        updatePlayPauseIcon()
        updateProgress()
        updatePipParams()
        if (!inPipMode) hideSystemUi()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipReceiver) }
        runCatching {
            mediaSession?.isActive = false
            mediaSession?.release()
        }
        mediaSession = null
        audioFxController.release()
        storyboardSheet?.dismiss()
        playbackToolSheet?.shutdown()
        cinemaRotationAnimator?.cancel()
        clearRandomCycleMemory()
        saveCurrentPosition()
        mainHandler.removeCallbacks(resumeVlcAfterSeekRunnable)
        mainHandler.removeCallbacks(ambientGlowRunnable)
        mainHandler.removeCallbacksAndMessages(null)
        safeReleasePlayer()
        aiSubtitleController?.shutdown()
        seekPreviewEngine.shutdown()
        try {
            previewExecutor.shutdownNow()
        } catch (_: Throwable) {
        }
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applySafeMargins()
        playbackToolSheet?.resize()
        val stageView: View = if (usingVlcFallback) vlcVideoLayout else playerView
        cinemaRotationAnimator?.onOrientationChanged(
            newOrientation = newConfig.orientation,
            stageView = stageView,
            topHud = topControls,
            topRightHud = topRightActions,
            bottomHud = bottomControls,
            lockHud = lockButton,
            enabled = cfg().uiAnimationEnabled
        )
    }

    // =========================================================================
    // V5.0 Flagship Pro Subsystems: PiP, MediaSession, Tracks/Subtitles,
    // Audio FX, Screenshot, Frame-Step, Mirror, Ambient Glow, Media Inspector
    // =========================================================================

    private fun resolveDisplayName(uri: Uri): String {
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val name = c.getString(0)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "外部视频"
    }

    private fun registerPipReceiver() {
        val filter = IntentFilter(ACTION_PIP_CONTROL)
        ContextCompat.registerReceiver(this, pipReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_PICK_SUBTITLE && resultCode == RESULT_OK) {
            data?.data?.let(::attachExternalSubtitle)
        }
    }

    private fun setupMediaSession() {
        runCatching {
            mediaSession = MediaSession(this, "GPlayerProMaxV5").apply {
                setCallback(object : MediaSession.Callback() {
                    override fun onPlay() {
                        playbackPlay()
                        updatePlayPauseIcon()
                    }
                    override fun onPause() {
                        playbackPause()
                        updatePlayPauseIcon()
                    }
                    override fun onSkipToNext() {
                        if (playlistIndex < playlistUris.lastIndex) playAt(playlistIndex + 1)
                    }
                    override fun onSkipToPrevious() {
                        if (playlistIndex > 0) playAt(playlistIndex - 1)
                    }
                })
                isActive = true
            }
        }
    }

    private fun updateMediaSessionState() {
        val session = mediaSession ?: return
        val state = if (playbackIsPlaying()) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
        val actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or
            PlaybackState.ACTION_SKIP_TO_PREVIOUS
        runCatching {
            session.setPlaybackState(
                PlaybackState.Builder()
                    .setActions(actions)
                    .setState(state, playbackPositionMs(), effectivePlaybackSpeed())
                    .build()
            )
        }
    }

    private fun buildPipParams(): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder()
        val w = activeVideoWidth.takeIf { it > 0 } ?: 16
        val h = activeVideoHeight.takeIf { it > 0 } ?: 9
        val ratio = (w.toFloat() / h.toFloat()).coerceIn(0.45f, 2.35f)
        builder.setAspectRatio(Rational((ratio * 100).roundToInt(), 100))

        val actions = mutableListOf<RemoteAction>()
        if (playlistIndex > 0) {
            actions += createPipAction(PIP_ACTION_PREV, R.drawable.ic_v5_prev, "上一个", 101)
        }
        val playing = playbackIsPlaying()
        actions += createPipAction(
            PIP_ACTION_TOGGLE,
            if (playing) R.drawable.ic_pause else R.drawable.ic_play,
            if (playing) "暂停" else "播放",
            102
        )
        if (playlistIndex < playlistUris.lastIndex) {
            actions += createPipAction(PIP_ACTION_NEXT, R.drawable.ic_cinema_next, "下一个", 103)
        }
        builder.setActions(actions)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(
                cfg().option(PlayerOption.AUTO_PIP) == 1 && playing && !backgroundAudioMode
            )
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    private fun createPipAction(actionCode: Int, iconRes: Int, title: String, requestCode: Int): RemoteAction {
        val intent = Intent(ACTION_PIP_CONTROL).setPackage(packageName).putExtra(EXTRA_PIP_ACTION, actionCode)
        val pending = PendingIntent.getBroadcast(
            this, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return RemoteAction(Icon.createWithResource(this, iconRes), title, title, pending)
    }

    private fun updatePipParams() {
        if (isFinishing || isDestroyed) return
        runCatching { setPictureInPictureParams(buildPipParams()) }
    }

    private fun enterPictureInPictureCinema(silent: Boolean = false) {
        if (isFinishing || isDestroyed) return
        val ok = runCatching { enterPictureInPictureMode(buildPipParams()) }.getOrDefault(false)
        if (!ok && !silent) {
            Toast.makeText(this, "当前系统或场景不支持画中画模式", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateBufferingHud(visible: Boolean, message: String = "正在缓冲…") {
        val hud = bufferingOverlay ?: return
        if (inPipMode) {
            hud.visibility = View.GONE
            return
        }
        bufferingLabel?.text = message
        if (visible) {
            if (hud.visibility != View.VISIBLE) SpringMotion.animateShow(hud, 0f, 160L)
        } else {
            if (hud.visibility == View.VISIBLE) SpringMotion.animateHide(hud, 0f, 140L)
        }
    }

    private fun updateFrameStepVisibility() {
        val row = cinemaFrameStepRow ?: return
        val show = cinemaControls && controlsVisible && !inPipMode && hasPlayback() && !playbackIsPlaying()
        if (show) {
            if (row.visibility != View.VISIBLE) SpringMotion.animateShow(row, 8f, 180L)
        } else {
            if (row.visibility == View.VISIBLE) SpringMotion.animateHide(row, 8f, 130L)
        }
    }

    private fun stepFrame(forward: Boolean) {
        if (!canSeekForTools()) {
            showGestureHint("当前视频暂不支持逐帧定位")
            return
        }
        if (playbackIsPlaying()) playbackPause()
        val stepMs = if (activeVideoFps > 1f) (1000f / activeVideoFps).roundToInt().toLong().coerceIn(16L, 67L) else 33L
        val duration = playbackDurationMs()
        val target = (playbackPositionMs() + if (forward) stepMs else -stepMs).coerceIn(0L, duration)
        playbackSeekTo(target)
        runCatching { videoTouchSurface.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
        showGestureHint(if (forward) "+1 帧 · ${TimeFormat.formatDuration(target)}" else "-1 帧 · ${TimeFormat.formatDuration(target)}")
    }

    private fun syncActiveFormats(exoPlayer: ExoPlayer) {
        activeVideoFormat = exoPlayer.videoFormat
        activeAudioFormat = exoPlayer.audioFormat
        val vf = activeVideoFormat
        if (vf != null) {
            if (vf.width > 0) activeVideoWidth = vf.width
            if (vf.height > 0) activeVideoHeight = vf.height
            if (vf.frameRate > 0f) activeVideoFps = vf.frameRate
        }
    }

    private fun activeEngineLabel(): String = when {
        usingVlcFallback -> "LibVLC FFmpeg"
        isTranscodedMediaUri(activePlayerUri) -> "PC 实时转码"
        cfg().decoderMode == AppSettings.DECODER_SOFTWARE -> "Media3 软解"
        else -> "Media3 硬解"
    }

    private fun mediaQuickSummary(): String {
        val parts = mutableListOf<String>()
        MediaInfoInspector.qualityBadge(activeVideoWidth, activeVideoHeight)?.let { parts += it }
        parts += activeEngineLabel()
        return parts.joinToString(" · ")
    }

    private fun updateCinemaMetaLine() {
        val metaView = cinemaMetaText ?: return
        val parts = mutableListOf<String>()
        MediaInfoInspector.qualityBadge(activeVideoWidth, activeVideoHeight)?.let { parts += it }
        val fps = MediaInfoInspector.formatFps(activeVideoFps)
        if (fps.isNotBlank()) parts += fps
        parts += activeEngineLabel()
        if (cfg().audioBoostPercent > 100) parts += "音量 ${cfg().audioBoostPercent}%"
        if (videoMirrored) parts += "镜像"
        if (backgroundAudioMode) parts += "后台播放"
        parts += SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        metaView.text = parts.joinToString(" · ")
    }

    private fun syncScrubberMarkers() {
        val scrubber = cinemaScrubber ?: return
        val duration = playbackDurationMs()
        val media = activeJournalMedia
        val marks = if (media != null && ::playbackJournal.isInitialized) playbackJournal.bookmarks(media) else emptyList()
        scrubber.setBookmarks(marks, duration)
        scrubber.setSegmentRepeat(segmentRepeat.startMs, segmentRepeat.endMs, duration)
    }

    private fun captureVideoScreenshot() {
        val tex = playerView.videoSurfaceView as? TextureView
        val directBitmap = if (!usingVlcFallback && tex != null && tex.isAvailable) {
            runCatching { tex.bitmap }.getOrNull()
        } else null

        if (directBitmap != null) {
            saveCapturedBitmap(directBitmap)
            return
        }
        val uri = currentUri ?: return
        val posMs = playbackPositionMs()
        showGestureHint("正在提取高清视频帧…")
        previewExecutor.execute {
            val frame = runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    if (isRemoteHttpUri(uri)) retriever.setDataSource(uri.toString(), mapOf("User-Agent" to "GPlayerProMax/5.0 Android"))
                    else retriever.setDataSource(this, uri)
                    retriever.getFrameAtTime(posMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                } finally {
                    runCatching { retriever.release() }
                }
            }.getOrNull()
            runOnUiThread {
                if (frame != null) saveCapturedBitmap(frame)
                else Toast.makeText(this, "当前解码画面暂无法截帧", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun saveCapturedBitmap(bitmap: Bitmap) {
        val previewThumb = runCatching {
            val scale = minOf(1f, 320f / maxOf(bitmap.width, bitmap.height).coerceAtLeast(1))
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).roundToInt().coerceAtLeast(1),
                (bitmap.height * scale).roundToInt().coerceAtLeast(1),
                true
            )
        }.getOrNull()

        previewExecutor.execute {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val filename = "GPlayer_$stamp.png"
            val saved = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/GPlayerProMax")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val dest = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
                    contentResolver.openOutputStream(dest)?.use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    contentResolver.update(dest, values, null, null)
                    true
                } else {
                    @Suppress("DEPRECATION")
                    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "GPlayerProMax")
                    dir.mkdirs()
                    FileOutputStream(File(dir, filename)).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    true
                }
            }.getOrDefault(false)
            if (bitmap !== previewThumb) bitmap.recycle()
            runOnUiThread {
                if (saved) {
                    runCatching { videoTouchSurface.performHapticFeedback(HapticFeedbackConstants.CONFIRM) }
                    if (previewThumb != null) playerGestureOverlay?.showScreenshotPreview(previewThumb)
                    else showGestureHint("高清截帧已保存至相册")
                } else {
                    Toast.makeText(this, "保存截图失败，请检查存储权限", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun toggleVideoMirror() {
        videoMirrored = !videoMirrored
        applyVideoTransform()
        updateCinemaMetaLine()
        showGestureHint(if (videoMirrored) "已开启画面水平镜像" else "已恢复正常方向")
    }

    private fun toggleBackgroundAudioMode() {
        backgroundAudioMode = !backgroundAudioMode
        updateCinemaMetaLine()
        updatePipParams()
        showGestureHint(if (backgroundAudioMode) "已开启后台听视频（熄屏或切后台继续播）" else "已关闭后台听视频")
    }

    private fun toggleAmbientGlow() {
        val next = if (cfg().option(PlayerOption.AMBIENT_GLOW) == 1) 0 else 1
        cfg().setOption(PlayerOption.AMBIENT_GLOW, next)
        applyAmbientGlowState()
        showGestureHint(if (next == 1) "已开启影院流光溢彩背景" else "已关闭流光溢彩背景")
    }

    private fun applyAmbientGlowState() {
        val enabled = cfg().option(PlayerOption.AMBIENT_GLOW) == 1
        ambientGlowView?.setGlowEnabled(enabled)
        mainHandler.removeCallbacks(ambientGlowRunnable)
        if (enabled) mainHandler.postDelayed(ambientGlowRunnable, 400L)
    }

    private fun sampleAmbientGlowFrame() {
        if (inPipMode || usingVlcFallback || !playbackIsPlaying()) return
        if (cfg().option(PlayerOption.AMBIENT_GLOW) != 1) return
        val glow = ambientGlowView ?: return
        val tex = playerView.videoSurfaceView as? TextureView ?: return
        if (!tex.isAvailable) return
        runCatching {
            val sample = tex.getBitmap(24, 14) ?: return
            glow.updateFromSample(sample)
            sample.recycle()
        }
    }

    private fun showCinemaFilterDialog() {
        val labels = PlayerOption.COLOR_FILTER.values
        val selected = cfg().option(PlayerOption.COLOR_FILTER)
        showPlaybackChoices("影院护眼滤镜", labels, selected) { index ->
            cfg().setOption(PlayerOption.COLOR_FILTER, index)
            applyCinemaColorFilter()
            showGestureHint("滤镜：${labels[index]}")
        }
    }

    private fun applyCinemaColorFilter() {
        val index = cfg().option(PlayerOption.COLOR_FILTER)
        VideoColorMatrix.applyToView(playerView, index)
        val overlay = cinemaColorFilterOverlay ?: return
        if (usingVlcFallback) {
            when (index) {
                2 -> { overlay.setBackgroundColor(Color.argb(46, 255, 178, 86)); overlay.visibility = View.VISIBLE }
                4 -> { overlay.setBackgroundColor(Color.argb(36, 198, 148, 82)); overlay.visibility = View.VISIBLE }
                else -> overlay.visibility = View.GONE
            }
        } else {
            overlay.visibility = View.GONE
        }
    }

    private fun showAudioFxSheet() {
        val boostOptions = listOf(100, 125, 150, 175, 200)
        val currentBoost = cfg().audioBoostPercent
        val currentPreset = AudioFxController.Preset.fromId(cfg().audioEqPreset)
        val boostRows = boostOptions.map { pct ->
            PlaybackToolRow(
                title = if (pct == 100) "100% · 原始音量" else "$pct% · 硬件音量增强",
                detail = if (pct >= 175) "适合声音极小的视频，注意保护听力" else "",
                selected = currentBoost == pct
            ) {
                cfg().audioBoostPercent = pct
                audioFxController.applyBoost(pct)
                updateCinemaMetaLine()
                showGestureHint("音量增强：$pct%")
            }
        }
        val eqRows = AudioFxController.Preset.entries.map { preset ->
            PlaybackToolRow(
                title = preset.label,
                detail = preset.subtitle,
                selected = currentPreset == preset
            ) {
                cfg().audioEqPreset = preset.id
                audioFxController.applyPreset(preset)
                showGestureHint("音效预设：${preset.label}")
            }
        }
        openPlaybackTool(
            PlaybackToolPage(
                title = "音效与音量放大",
                subtitle = if (usingVlcFallback) "当前为 LibVLC 引擎，硬件均衡器主要对 Media3 生效。" else "实时作用于当前视频音轨。",
                groups = listOf(
                    PlaybackToolGroup("音量增强（最高 200%）", boostRows),
                    PlaybackToolGroup("影院均衡器预设", eqRows)
                )
            )
        )
    }

    private fun showTracksAndSubtitlesSheet() {
        val audioRows = mutableListOf<PlaybackToolRow>()
        val subRows = mutableListOf<PlaybackToolRow>()

        if (usingVlcFallback) {
            val vlc = vlcPlayer
            val vlcAudios = runCatching { vlc?.audioTracks }.getOrNull().orEmpty()
            val curAudio = runCatching { vlc?.audioTrack }.getOrDefault(-1)
            vlcAudios.forEach { track ->
                if (track.id >= 0) {
                    audioRows += PlaybackToolRow(
                        title = track.name.ifBlank { "音轨 ${track.id}" },
                        selected = track.id == curAudio
                    ) {
                        runCatching { vlc?.setAudioTrack(track.id) }
                        showGestureHint("已切换音轨：${track.name}")
                    }
                }
            }
            val vlcSubs = runCatching { vlc?.spuTracks }.getOrNull().orEmpty()
            val curSub = runCatching { vlc?.spuTrack }.getOrDefault(-1)
            subRows += PlaybackToolRow("关闭字幕", selected = curSub == -1) {
                runCatching { vlc?.setSpuTrack(-1) }
                showGestureHint("已关闭字幕")
            }
            vlcSubs.forEach { track ->
                if (track.id >= 0) {
                    subRows += PlaybackToolRow(
                        title = track.name.ifBlank { "字幕 ${track.id}" },
                        selected = track.id == curSub
                    ) {
                        runCatching { vlc?.setSpuTrack(track.id) }
                        showGestureHint("已切换字幕：${track.name}")
                    }
                }
            }
        } else {
            val exo = player
            val groups = exo?.currentTracks?.groups.orEmpty()
            var audioIdx = 0
            var subIdx = 0
            var anySubSelected = false
            groups.forEach { group ->
                if (group.type == C.TRACK_TYPE_AUDIO) {
                    for (i in 0 until group.length) {
                        audioIdx++
                        val fmt = group.getTrackFormat(i)
                        val selected = group.isTrackSelected(i)
                        val title = listOfNotNull(
                            fmt.label?.takeIf(String::isNotBlank),
                            fmt.language?.takeIf { it.isNotBlank() && it != "und" }?.uppercase(Locale.ROOT),
                            "音轨 $audioIdx"
                        ).first()
                        val detail = listOfNotNull(
                            MediaInfoInspector.friendlyCodec(fmt.sampleMimeType),
                            fmt.channelCount.takeIf { it > 0 }?.let { "${it}ch" },
                            fmt.sampleRate.takeIf { it > 0 }?.let { "${it / 1000}kHz" }
                        ).joinToString(" · ")
                        audioRows += PlaybackToolRow(title, detail, selected = selected) {
                            exo?.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                                .build()
                            showGestureHint("已切换音轨：$title")
                        }
                    }
                } else if (group.type == C.TRACK_TYPE_TEXT) {
                    for (i in 0 until group.length) {
                        subIdx++
                        val fmt = group.getTrackFormat(i)
                        val selected = group.isTrackSelected(i)
                        if (selected) anySubSelected = true
                        val title = listOfNotNull(
                            fmt.label?.takeIf(String::isNotBlank),
                            fmt.language?.takeIf { it.isNotBlank() && it != "und" }?.uppercase(Locale.ROOT),
                            "字幕 $subIdx"
                        ).first()
                        subRows += PlaybackToolRow(title, MediaInfoInspector.friendlyCodec(fmt.sampleMimeType), selected = selected) {
                            exo?.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                                .build()
                            showGestureHint("已切换字幕：$title")
                        }
                    }
                }
            }
            subRows.add(0, PlaybackToolRow("关闭字幕", selected = !anySubSelected) {
                exo?.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build()
                showGestureHint("已关闭字幕")
            })
        }

        if (audioRows.isEmpty()) {
            audioRows += PlaybackToolRow(
                if (currentVideoHasNoAudioTrack) "无音轨（源文件未录制声音）" else "默认音轨",
                if (currentVideoHasNoAudioTrack) "此视频文件本身不包含音频流" else "当前视频仅包含单音轨",
                selected = true
            ) {}
        }
        val remoteSrc = currentUri
        if (remoteSrc != null && isRemoteMediaUri(remoteSrc) && !currentVideoHasNoAudioTrack) {
            val inAudioCompat = isAudioCompatMediaUri(activePlayerUri)
            audioRows += PlaybackToolRow(
                title = if (inAudioCompat) "切回原文件直传音轨" else "4K 原画兼容音轨修复",
                detail = if (inAudioCompat) "当前正保留原画并由电脑重编码标准 AAC 立体声" else "遇到无声/杂音时开启：保留 4K 原画，仅重编码兼容音轨",
                icon = R.drawable.ic_v5_equalizer,
                tintColor = GlassBottomSheet.TINT_EMERALD,
                badge = if (inAudioCompat) "已开启" else "",
                selected = inAudioCompat
            ) {
                val pos = playbackPositionMs()
                val playing = playbackIsPlaying()
                if (inAudioCompat) {
                    retryExoWithUri(remoteSrc, pos, playing)
                    showGestureHint("已切回电脑原文件直传")
                } else {
                    val compat = audioCompatUriFor(remoteSrc, pos)
                    if (compat != null) {
                        retryExoWithUri(compat, 0L, playing)
                        showGestureHint("已切换 4K 原画兼容音轨流")
                    }
                }
            }
        }

        val subToolRows = listOf(
            PlaybackToolRow(
                title = "导入外挂字幕 (.srt / .ass / .vtt)",
                detail = if (externalSubtitleName.isNotBlank()) "当前已挂载：$externalSubtitleName" else "从手机文件选择字幕文件",
                icon = R.drawable.ic_v5_subtitle
            ) {
                runCatching {
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    @Suppress("DEPRECATION")
                    startActivityForResult(intent, REQUEST_PICK_SUBTITLE)
                }.onFailure {
                    Toast.makeText(this, "无法打开文件选择器", Toast.LENGTH_SHORT).show()
                }
            },
            PlaybackToolRow(
                title = "字幕字号",
                detail = PlayerOption.SUBTITLE_SIZE.values[cfg().option(PlayerOption.SUBTITLE_SIZE)],
                opensPage = true
            ) {
                showPlaybackChoices("字幕字号", PlayerOption.SUBTITLE_SIZE.values, cfg().option(PlayerOption.SUBTITLE_SIZE)) { idx ->
                    cfg().setOption(PlayerOption.SUBTITLE_SIZE, idx)
                    applySubtitleAppearance()
                    showGestureHint("字幕字号：${PlayerOption.SUBTITLE_SIZE.values[idx]}")
                }
            },
            PlaybackToolRow(
                title = "字幕视觉样式",
                detail = PlayerOption.SUBTITLE_STYLE.values[cfg().option(PlayerOption.SUBTITLE_STYLE)],
                opensPage = true
            ) {
                showPlaybackChoices("字幕样式", PlayerOption.SUBTITLE_STYLE.values, cfg().option(PlayerOption.SUBTITLE_STYLE)) { idx ->
                    cfg().setOption(PlayerOption.SUBTITLE_STYLE, idx)
                    applySubtitleAppearance()
                    showGestureHint("字幕样式：${PlayerOption.SUBTITLE_STYLE.values[idx]}")
                }
            }
        )

        val aiSubRows = listOf(
            PlaybackToolRow(
                title = "AI 实时双语字幕（中 / 英 / 日）",
                detail = "100% 离线语音识别 + 实时翻译 · 6 款精选样式",
                icon = R.drawable.ic_v7_ai_subtitle,
                tintColor = GlassBottomSheet.TINT_AMBER,
                badge = AiSubtitleUiBuilder.compactSummaryBadge(cfg(), aiSubtitleController?.isEnabled() == true),
                opensPage = true,
                action = ::showAiSubtitleSheet
            ),
            PlaybackToolRow(
                title = "AI 字幕样式预设与自定义",
                detail = "实时预览 6 款样式，自由调节字号、透明度与配色",
                icon = R.drawable.ic_v5_filter,
                tintColor = GlassBottomSheet.TINT_VIOLET,
                badge = AiSubtitleConfig.StylePreset.fromId(cfg().aiSubtitlePreset).title,
                opensPage = true,
                action = ::showAiSubtitleStyleSheet
            )
        )

        openPlaybackTool(
            PlaybackToolPage(
                title = "音轨与字幕",
                groups = listOf(
                    PlaybackToolGroup("AI 实时字幕", aiSubRows),
                    PlaybackToolGroup("音轨选择", audioRows),
                    PlaybackToolGroup("字幕轨道", subRows),
                    PlaybackToolGroup("外挂与样式", subToolRows)
                )
            )
        )
    }

    private fun attachExternalSubtitle(subUri: Uri) {
        val name = resolveDisplayName(subUri)
        externalSubtitleUri = subUri
        externalSubtitleName = name
        if (usingVlcFallback) {
            val ok = runCatching {
                vlcPlayer?.addSlave(VlcIMedia.Slave.Type.Subtitle, subUri, true) == true
            }.getOrDefault(false)
            showGestureHint(if (ok) "已挂载字幕：$name" else "字幕加载失败")
            return
        }
        val exo = player ?: return
        val mediaUri = activePlayerUri ?: currentUri ?: return
        val lower = name.lowercase(Locale.ROOT)
        val mime = when {
            lower.endsWith(".ass") || lower.endsWith(".ssa") -> MimeTypes.TEXT_SSA
            lower.endsWith(".vtt") -> MimeTypes.TEXT_VTT
            else -> MimeTypes.APPLICATION_SUBRIP
        }
        val pos = exo.currentPosition.coerceAtLeast(0L)
        val shouldPlay = exo.playWhenReady || exo.isPlaying
        val subConfig = MediaItem.SubtitleConfiguration.Builder(subUri)
            .setMimeType(mime)
            .setLabel(name)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
        val item = MediaItem.Builder()
            .setUri(mediaUri)
            .setSubtitleConfigurations(listOf(subConfig))
            .build()
        exo.setMediaItem(item)
        exo.prepare()
        if (!isTranscodedMediaUri(mediaUri) && pos > 0L) exo.seekTo(pos)
        exo.playWhenReady = shouldPlay
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .build()
        applySubtitleAppearance()
        showGestureHint("已挂载外挂字幕：$name")
    }

    private fun applySubtitleAppearance() {
        val subView = playerView.subtitleView ?: return
        val spSize = when (cfg().option(PlayerOption.SUBTITLE_SIZE)) {
            0 -> 15f
            2 -> 22f
            3 -> 26f
            else -> 18.5f
        }
        subView.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, spSize)
        val style = when (cfg().option(PlayerOption.SUBTITLE_STYLE)) {
            1 -> CaptionStyleCompat(
                Color.WHITE,
                0xA60E1118.toInt(),
                Color.TRANSPARENT,
                CaptionStyleCompat.EDGE_TYPE_NONE,
                Color.TRANSPARENT,
                android.graphics.Typeface.DEFAULT
            )
            2 -> CaptionStyleCompat(
                0xFFF6CE7E.toInt(),
                Color.TRANSPARENT,
                Color.TRANSPARENT,
                CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                0xDD000000.toInt(),
                android.graphics.Typeface.DEFAULT_BOLD
            )
            else -> CaptionStyleCompat(
                Color.WHITE,
                Color.TRANSPARENT,
                Color.TRANSPARENT,
                CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                0xE0000000.toInt(),
                android.graphics.Typeface.DEFAULT_BOLD
            )
        }
        subView.setStyle(style)
    }

    private fun showMediaInfoInspector() {
        val vf = activeVideoFormat
        val af = activeAudioFormat
        val resText = if (activeVideoWidth > 0 && activeVideoHeight > 0) {
            val badge = MediaInfoInspector.qualityBadge(activeVideoWidth, activeVideoHeight)?.let { " ($it)" }.orEmpty()
            "${activeVideoWidth} × ${activeVideoHeight}$badge"
        } else "识别中 / 未知"
        val fpsText = MediaInfoInspector.formatFps(activeVideoFps).ifBlank { "未知" }
        val videoCodec = MediaInfoInspector.friendlyCodec(vf?.sampleMimeType)
        val videoBitrate = MediaInfoInspector.formatBitrate(vf?.bitrate ?: -1)
        val audioCodec = MediaInfoInspector.friendlyCodec(af?.sampleMimeType)
        val audioChannels = af?.channelCount?.takeIf { it > 0 }?.let { "${it} 声道" } ?: "未知"
        val audioRate = af?.sampleRate?.takeIf { it > 0 }?.let { "${it} Hz" } ?: ""

        val rows = listOf(
            PlaybackToolRow("视频分辨率", resText, interactive = false),
            PlaybackToolRow("帧率与码率", "$fpsText · $videoBitrate", interactive = false),
            PlaybackToolRow("视频编码", videoCodec, interactive = false),
            PlaybackToolRow("音频参数", listOf(audioCodec, audioChannels, audioRate).filter(String::isNotBlank).joinToString(" · "), interactive = false),
            PlaybackToolRow("当前解码引擎", activeEngineLabel(), interactive = false),
            PlaybackToolRow("播放时长与速度", "${TimeFormat.formatDuration(playbackDurationMs())} · ${effectivePlaybackSpeed()}×", interactive = false),
            PlaybackToolRow("媒体来源", currentUri?.toString().orEmpty().take(120), interactive = false)
        )
        openPlaybackTool(
            PlaybackToolPage(
                title = "媒体技术参数",
                subtitle = videoTitleText.text?.toString().orEmpty(),
                groups = listOf(PlaybackToolGroup("实时轨道参数", rows))
            )
        )
    }

    private fun handleSwipeDismissMove(dy: Float) {
        val drag = dy.coerceAtLeast(0f)
        val height = playerRoot.height.toFloat().coerceAtLeast(1f)
        val progress = (drag / (height * 0.45f)).coerceIn(0f, 1f)
        val scale = 1f - 0.24f * progress
        playerRoot.pivotX = playerRoot.width / 2f
        playerRoot.pivotY = playerRoot.height / 2f
        playerRoot.scaleX = scale
        playerRoot.scaleY = scale
        playerRoot.translationY = drag * 0.72f
        playerRoot.alpha = (1f - 0.35f * progress).coerceIn(0.6f, 1f)
    }

    private fun handleSwipeDismissEnd(dy: Float) {
        if (dy > dp(110)) {
            runCatching { videoTouchSurface.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
            playerRoot.animate()
                .scaleX(0.76f)
                .scaleY(0.76f)
                .translationY(playerRoot.height * 0.35f)
                .alpha(0f)
                .setDuration(175L)
                .setInterpolator(SpringMotion.FLUID_IN)
                .withEndAction {
                    clearRandomCycleMemory()
                    finish()
                    @Suppress("DEPRECATION")
                    overridePendingTransition(R.anim.anim_library_resume, 0)
                }
                .start()
        } else {
            playerRoot.animate()
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .alpha(1f)
                .setDuration(260L)
                .setInterpolator(SpringMotion.SPRING_SNAPPY)
                .start()
        }
    }

    private fun openStoryboardWall() {
        val uri = currentUri ?: return
        val duration = playbackDurationMs()
        if (duration <= 0L || !canSeekForTools()) {
            Toast.makeText(this, "视频就绪且支持定位后才能生成场景缩略图墙", Toast.LENGTH_SHORT).show()
            return
        }
        mainHandler.removeCallbacks(hideControlsRunnable)
        storyboardSheet?.dismiss()
        storyboardSheet = StoryboardSheet(
            activity = this,
            durationMs = duration,
            currentPositionMs = playbackPositionMs(),
            frameLoader = { timeMs ->
                val uriKey = uri.toString()
                val tolerance = (duration / 20L).coerceAtLeast(3_000L)
                seekPreviewEngine.findNearestFrame(uriKey, timeMs, maxDistanceMs = tolerance)?.let { return@StoryboardSheet it }
                val remoteUri = remotePreviewUriFor(uri, timeMs)
                if (remoteUri != null) {
                    loadRemotePreview(remoteUri)
                } else {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(this, uri)
                        val primary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                            retriever.getScaledFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 384, 216)
                        } else {
                            retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        }
                        if (primary != null && !FrameQualityInspector.isMostlyBlack(primary)) {
                            primary
                        } else {
                            val nudgeMs = if (timeMs + 2000L < duration) timeMs + 1500L else (timeMs - 1500L).coerceAtLeast(0L)
                            val backup = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                                retriever.getScaledFrameAtTime(nudgeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 384, 216)
                            } else {
                                retriever.getFrameAtTime(nudgeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            }
                            backup ?: primary
                        }
                    } catch (_: Throwable) {
                        null
                    } finally {
                        runCatching { retriever.release() }
                    }
                }
            },
            onJumpTo = { targetMs ->
                playbackSeekTo(targetMs)
                showGestureHint("跳转到 ${TimeFormat.formatDuration(targetMs)}")
            },
            onDismissed = {
                hideSystemUi()
                scheduleHideControls()
            }
        ).also { it.show() }
    }

    private fun openPlaylistSideDrawer() {
        if (playlistUris.isEmpty()) return
        mainHandler.removeCallbacks(hideControlsRunnable)
        val drawer = playlistSideDrawer ?: PlaylistSideDrawer(
            context = this,
            host = playerRoot as FrameLayout,
            onSelectIndex = { idx ->
                if (idx != playlistIndex) playAt(idx)
            },
            onVisibilityChanged = { open ->
                if (open) hideControls()
                else {
                    hideSystemUi()
                    scheduleHideControls()
                }
            }
        ).also { playlistSideDrawer = it }
        drawer.open(albumTitle, playlistTitles, playlistIndex)
    }

    private fun applyIntroSkipIfEligible() {
        if (introSkippedForCurrent) return
        val target = IntroOutroPolicy.introTargetMs(
            savedPositionMs = playbackPositionMs(),
            durationMs = playbackDurationMs(),
            introSkipSeconds = cfg().introSkipSeconds
        ) ?: return
        introSkippedForCurrent = true
        playbackSeekTo(target)
        showGestureHint("已智能跳过片头 ${TimeFormat.formatDuration(target)}")
    }

    private fun showIntroOutroSkipSheet() {
        val introValues = listOf(0, 30, 60, 90, 120, 150)
        val outroValues = listOf(0, 30, 60, 90, 120)
        val curIntro = cfg().introSkipSeconds
        val curOutro = cfg().outroSkipSeconds
        val introRows = introValues.map { sec ->
            PlaybackToolRow(
                title = if (sec == 0) "不跳过片头" else "跳过前 $sec 秒（${TimeFormat.formatDuration(sec * 1000L)}）",
                selected = curIntro == sec
            ) {
                cfg().introSkipSeconds = sec
                showGestureHint(if (sec == 0) "已关闭跳过片头" else "已设跳过片头 ${sec}s")
            }
        }
        val outroRows = outroValues.map { sec ->
            PlaybackToolRow(
                title = if (sec == 0) "不跳过片尾" else "提前 $sec 秒切换下一集",
                selected = curOutro == sec
            ) {
                cfg().outroSkipSeconds = sec
                showGestureHint(if (sec == 0) "已关闭跳过片尾" else "已设跳过片尾 ${sec}s")
            }
        }
        openPlaybackTool(
            PlaybackToolPage(
                title = "智能跳过片头 / 片尾",
                subtitle = "短视频会自动豁免，避免误跳过正片。",
                groups = listOf(
                    PlaybackToolGroup("跳过片头", introRows),
                    PlaybackToolGroup("跳过片尾", outroRows)
                )
            )
        )
    }

    // =========================================================================
    // V7.0 AI Real-Time Bilingual Subtitles (Route 1 + Scheme C Dual-Engine)
    // =========================================================================

    private fun aiSubtitleUiCallbacks(): AiSubtitleUiBuilder.Callbacks =
        AiSubtitleUiBuilder.Callbacks(
            onToggleEnabled = {
                val next = !(aiSubtitleController?.isEnabled() == true)
                cfg().aiSubtitleEnabled = next
                aiSubtitleController?.setEnabled(next)
                if (!next) {
                    aiSubtitleOverlay?.clearAll()
                    showGestureHint("已关闭 AI 实时字幕")
                } else {
                    aiSubtitleOverlay?.applyStyle(AiSubtitleConfig.resolveStyle(cfg()))
                    aiSubtitleController?.updatePlaybackPosition(playbackPositionMs())
                    showGestureHint("已开启 AI 实时字幕（超前缓冲中）")
                }
            },
            onConfigMutated = { needsRecompute ->
                aiSubtitleOverlay?.applyStyle(AiSubtitleConfig.resolveStyle(cfg()))
                if (needsRecompute) {
                    aiSubtitleController?.onConfigChanged()
                    if (aiSubtitleController?.isEnabled() == true) {
                        showGestureHint("已切换字幕语言 · 重新超前缓冲")
                    }
                } else {
                    aiSubtitleController?.onConfigChanged()
                }
            },
            onStyleMutated = {
                aiSubtitleOverlay?.applyStyle(AiSubtitleConfig.resolveStyle(cfg()))
                updateAiSubtitleLift(animate = false)
            },
            onExportSrt = ::exportAiSubtitlesToSrt,
            onRetranscribe = {
                if (aiSubtitleController?.isEnabled() != true) {
                    cfg().aiSubtitleEnabled = true
                    aiSubtitleController?.setEnabled(true)
                }
                aiSubtitleController?.clearCurrentVideoCacheAndRestart()
                showGestureHint("已清空本片字幕缓存 · 重新识别中")
            },
            openPage = ::openPlaybackTool,
            replacePage = { page -> playbackToolSheet?.replaceCurrent(page) },
            statusProvider = { aiSubtitleController?.activeStatusSummary() ?: "未开启" }
        )

    private fun showAiSubtitleSheet() {
        openPlaybackTool(
            AiSubtitleUiBuilder.buildControlCenterPage(
                settings = cfg(),
                isEnabled = { aiSubtitleController?.isEnabled() == true },
                callbacks = aiSubtitleUiCallbacks()
            )
        )
    }

    private fun showAiSubtitleStyleSheet() {
        openPlaybackTool(
            AiSubtitleUiBuilder.buildStyleCustomizerPage(
                settings = cfg(),
                callbacks = aiSubtitleUiCallbacks()
            )
        )
    }

    private fun onAiLanguageDetected(detectedLang: String, sourceSetting: String) {
        val norm = OfflineNmtTranslator.normalizeLangCode(detectedLang)
        if (norm.isBlank()) return
        val changed = lastDetectedAiLang != norm
        lastDetectedAiLang = norm
        if (!aiLangAnnouncedForCurrentVideo || changed) {
            aiLangAnnouncedForCurrentVideo = true
            // Show detected-language pill ONCE for 2.8 seconds, then auto-hide cleanly!
            langPillEmphasizeUntilMs = SystemClock.elapsedRealtime() + 2_800L
            mainHandler.removeCallbacks(hideAiLangPillRunnable)
            mainHandler.postDelayed(hideAiLangPillRunnable, 2_850L)
            refreshAiDetectedLanguagePill()
        }
    }

    private fun refreshAiDetectedLanguagePill() {
        val overlay = aiSubtitleOverlay ?: return
        val ctrl = aiSubtitleController
        if (ctrl == null || !ctrl.isEnabled()) {
            overlay.setDetectedLanguagePill(null)
            return
        }
        val detected = lastDetectedAiLang.ifBlank { ctrl.lastDetectedLanguage() }
        val src = cfg().aiSubtitleSourceLang
        val tgt = cfg().aiSubtitleTargetLang
        if (detected.isBlank() && src == AiSubtitleConfig.SRC_AUTO) {
            overlay.setDetectedLanguagePill(null)
            return
        }
        val now = SystemClock.elapsedRealtime()
        val withinBriefBanner = now < langPillEmphasizeUntilMs
        // Show ONLY for the 2.8s first-detection window OR while user explicitly has HUD controls open!
        val shouldShow = withinBriefBanner || controlsVisible
        if (!shouldShow) {
            overlay.setDetectedLanguagePill(null)
            return
        }
        val detectedName = AiSubtitleConfig.detectedLangShortName(detected.ifBlank { src })
        val tgtShort = when (tgt) {
            AiSubtitleConfig.TGT_ZH -> "简中"
            AiSubtitleConfig.TGT_EN -> "EN"
            AiSubtitleConfig.TGT_JA -> "日语"
            else -> "原声"
        }
        val pillText = if (src == AiSubtitleConfig.SRC_AUTO) {
            if (detected == "zh" && tgt == AiSubtitleConfig.TGT_ZH) "识别为：中文 · 点此切日语/英语 ▾"
            else "识别为：$detectedName → $tgtShort · 纠偏 ▾"
        } else {
            "锁定原声：${AiSubtitleConfig.sourceLangLabel(src)} → $tgtShort ▾"
        }
        overlay.setDetectedLanguagePill(pillText, emphasized = withinBriefBanner)
    }

    private fun showQuickAiLanguageCorrectionSheet() {
        val detected = lastDetectedAiLang.ifBlank { aiSubtitleController?.lastDetectedLanguage().orEmpty() }
        openPlaybackTool(
            AiSubtitleUiBuilder.buildQuickLanguageCorrectionPage(
                settings = cfg(),
                detectedLang = detected
            ) { newSrcLang ->
                cfg().aiSubtitleSourceLang = newSrcLang
                lastDetectedAiLang = if (newSrcLang == AiSubtitleConfig.SRC_AUTO) "" else newSrcLang
                langPillEmphasizeUntilMs = SystemClock.elapsedRealtime() + 2_500L
                mainHandler.removeCallbacks(hideAiLangPillRunnable)
                mainHandler.postDelayed(hideAiLangPillRunnable, 2_550L)
                aiSubtitleController?.clearCurrentVideoCacheAndRestart()
                aiSubtitleController?.onConfigChanged()
                refreshAiDetectedLanguagePill()
                val label = AiSubtitleConfig.sourceLangLabel(newSrcLang)
                showGestureHint(
                    if (newSrcLang == AiSubtitleConfig.SRC_AUTO) "已恢复自动语种识别 · 重新缓冲中"
                    else "已锁定【$label】原声 · 正在按$label 重新识别翻译"
                )
            }
        )
    }

    private fun exportAiSubtitlesToSrt() {
        val cues = aiSubtitleController?.snapshotAllCues().orEmpty()
        if (cues.isEmpty()) {
            showGestureHint("当前暂无可导出的 AI 字幕，请先播放片刻")
            return
        }
        val title = videoTitleText.text?.toString().orEmpty().ifBlank { "GPlayer_Video" }
        val mode = cfg().aiSubtitleDisplayMode
        previewExecutor.execute {
            val savedPath = AiSubtitleCache.exportSrtToDownloads(applicationContext, title, cues, mode)
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    showGestureHint(
                        if (savedPath != null) "已导出 ${cues.size} 条字幕至 $savedPath"
                        else "导出 SRT 失败，请检查存储权限"
                    )
                }
            }
        }
    }

    private fun renderCurrentAiSubtitle(positionMs: Long = playbackPositionMs()) {
        val overlay = aiSubtitleOverlay ?: return
        val ctrl = aiSubtitleController ?: return
        if (!ctrl.isEnabled()) {
            overlay.setCue(null)
            return
        }
        overlay.setCue(ctrl.activeCueAt(positionMs))
    }

    private fun updateAiSubtitleLift(animate: Boolean) {
        val overlay = aiSubtitleOverlay ?: return
        val liftPx = if (controlsVisible && bottomControls.visibility == View.VISIBLE) {
            val deckHeight = bottomControls.height.takeIf { it > 0 } ?: dp(if (cinemaControls) 112 else 76)
            (deckHeight + playerInsets.bottom + dp(8)).coerceAtLeast(dp(72))
        } else {
            playerInsets.bottom
        }
        overlay.setControlsLiftPx(liftPx, animate = animate)
        refreshAiDetectedLanguagePill()
    }

    private fun buildAiSubtitleMediaIdentity(uri: Uri, title: String): String {
        val raw = uri.toString()
        val remotePath = uri.getQueryParameter("path")
        if (!remotePath.isNullOrBlank()) return "pc:$remotePath"
        return "local:$raw|$title"
    }

    internal fun buildAiSubtitleControlPageForAudit(): PlaybackToolPage =
        AiSubtitleUiBuilder.buildControlCenterPage(
            settings = cfg(),
            isEnabled = { cfg().aiSubtitleEnabled },
            callbacks = aiSubtitleUiCallbacks()
        )

    internal fun buildAiSubtitleStylePageForAudit(): PlaybackToolPage =
        AiSubtitleUiBuilder.buildStyleCustomizerPage(
            settings = cfg(),
            callbacks = aiSubtitleUiCallbacks()
        )

    internal fun showSampleAiSubtitleForAudit(cue: AiSubtitleCue, status: String? = null) {
        aiSubtitleOverlay?.applyStyle(AiSubtitleConfig.resolveStyle(cfg()))
        aiSubtitleOverlay?.setStatusBadge(status)
        aiSubtitleOverlay?.setCue(cue)
        updateAiSubtitleLift(animate = false)
    }

    enum class GestureMode { NONE, SEEK, BRIGHTNESS, VOLUME, DISMISS }

    companion object {
        const val EXTRA_VIDEO_URI = "extra_video_uri"
        const val EXTRA_VIDEO_TITLE = "extra_video_title"
        const val EXTRA_PLAYLIST_URIS = "extra_playlist_uris"
        const val EXTRA_PLAYLIST_TITLES = "extra_playlist_titles"
        const val EXTRA_PLAYLIST_INDEX = "extra_playlist_index"
        const val EXTRA_ALBUM_TITLE = "extra_album_title"
        const val EXTRA_START_POSITION_MS = "extra_start_position_ms"
        private const val ACTION_PIP_CONTROL = "com.gaorfan.gplayerpromax.PIP_CONTROL"
        private const val EXTRA_PIP_ACTION = "pip_action"
        private const val PIP_ACTION_TOGGLE = 1
        private const val PIP_ACTION_PREV = 2
        private const val PIP_ACTION_NEXT = 3
        private const val REQUEST_PICK_SUBTITLE = 2005
    }
}
