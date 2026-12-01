package com.gaorfan.gplayerpromax

import android.content.Context
import android.net.Uri
import java.util.TreeMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * V7.0 Route-1 Ahead-of-Time Dual-Engine AI Real-Time Subtitle Scheduler (Scheme C).
 *
 * Architecture:
 * - Continuously schedules 20-second audio windows `[pos, pos + 36s]` ahead of playback so
 *   subtitles are ALREADY recognized & translated before the actor speaks (zero lag!).
 * - Seek Preemption: dragging or jumping to a new timestamp immediately increments [seekGen],
 *   cancels stale audio extraction, and prioritizes the new window first (~1–2s recovery).
 * - Scheme C Hybrid Routing:
 *     1. PC video + PC AI worker online -> desktop/GPU AI worker streams cues directly
 *     2. PC video + PC Java/ffmpeg server -> PC extracts 640KB 16kHz PCM slice (~80ms) ->
 *        phone runs bundled offline SenseVoice INT8 + OPUS-MT/FuguMT INT8
 *     3. Local video -> phone `MediaExtractor+MediaCodec` extracts 20s 16kHz PCM (~40ms) ->
 *        optional PC AI offload if user prefers PC, else 100% offline SenseVoice + OPUS-MT
 * - Persistent `.json/.srt` cache keyed by media fingerprint + languages so rewatching is 0ms.
 */
internal class AiSubtitleController(
    private val context: Context,
    private val onStatusChanged: (String?) -> Unit,
    private val onCuesUpdated: () -> Unit,
    private val onDetectedLanguageChanged: (detectedLang: String, sourceSetting: String) -> Unit = { _, _ -> }
) {
    companion object {
        private const val WINDOW_DEVICE_MS = 14_000L
        private const val WINDOW_PC_WHISPER_MS = 20_000L // Fast initial cue + ~30x real-time on Vulkan GPU
        private const val WINDOW_OVERLAP_MS = 1_200L
        private const val LOOKAHEAD_WINDOWS = 3 // keeps ~42s–60s buffered ahead of playback
    }

    init {
        ZhSimplifiedConverter.ensureLoaded(context.applicationContext)
    }

    private val settings = AppSettings(context.applicationContext)
    private val cache = AiSubtitleCache(context.applicationContext)
    private val asrEngine = OnDeviceAsrEngine(context.applicationContext)
    private val translator = OfflineNmtTranslator(context.applicationContext)

    private val worker = Executors.newSingleThreadExecutor { r ->
        Thread(r, "gplayer-ai-subtitle").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY - 1
        }
    }

    private val cueLock = Any()
    private val cuesByStart = TreeMap<Long, AiSubtitleCue>()
    private val processedWindows = HashSet<Int>()

    private val active = AtomicBoolean(false)
    private val loopScheduled = AtomicBoolean(false)
    private val mediaGen = AtomicLong(0L)
    private val seekGen = AtomicLong(0L)
    private val playheadMs = AtomicLong(0L)

    @Volatile private var currentUri: Uri? = null
    @Volatile private var currentIdentity: String = ""
    @Volatile private var currentDurationMs: Long = 0L
    @Volatile private var currentIsRemote: Boolean = false
    @Volatile private var currentSourceLang: String = AiSubtitleConfig.SRC_AUTO
    @Volatile private var currentTargetLang: String = AiSubtitleConfig.TGT_ZH
    @Volatile private var currentEngineMode: Int = AiSubtitleConfig.ENGINE_HYBRID_AUTO
    @Volatile private var currentCacheKey: String = ""
    @Volatile private var activeEngineBadge: String = "本机离线"
    @Volatile private var activeWindowMs: Long = WINDOW_DEVICE_MS
    @Volatile private var bufferedAheadMs: Long = 0L
    @Volatile private var lastDetectedLang: String = ""

    fun lastDetectedLanguage(): String = lastDetectedLang

    fun attachMedia(uri: Uri?, mediaIdentity: String, durationMs: Long, isRemote: Boolean) {
        val gen = mediaGen.incrementAndGet()
        seekGen.incrementAndGet()
        currentUri = uri
        currentIdentity = mediaIdentity
        currentDurationMs = durationMs.coerceAtLeast(0L)
        currentIsRemote = isRemote
        bufferedAheadMs = 0L
        lastDetectedLang = ""
        synchronized(cueLock) {
            cuesByStart.clear()
            processedWindows.clear()
        }
        if (uri != null && active.get()) {
            reloadCacheAndKick(gen)
        } else {
            onStatusChanged(null)
            onCuesUpdated()
        }
    }

    fun updateDuration(durationMs: Long) {
        if (durationMs > 0L && currentDurationMs != durationMs) {
            currentDurationMs = durationMs
            if (active.get()) scheduleLoop()
        }
    }

    fun setEnabled(enabled: Boolean) {
        val changed = active.getAndSet(enabled) != enabled
        if (!enabled) {
            seekGen.incrementAndGet()
            onStatusChanged(null)
            onCuesUpdated()
            return
        }
        syncSettings()
        if (changed || processedWindows.isEmpty()) {
            reloadCacheAndKick(mediaGen.get())
        } else {
            scheduleLoop()
        }
    }

    fun isEnabled(): Boolean = active.get()

    /** Called when user changes sourceLang, targetLang, or engineMode in Control Center. */
    fun onConfigChanged() {
        val prevSrc = currentSourceLang
        val prevTgt = currentTargetLang
        syncSettings()
        if (prevSrc != currentSourceLang || prevTgt != currentTargetLang) {
            val gen = mediaGen.incrementAndGet()
            seekGen.incrementAndGet()
            synchronized(cueLock) {
                cuesByStart.clear()
                processedWindows.clear()
            }
            if (active.get()) reloadCacheAndKick(gen)
        } else if (active.get()) {
            scheduleLoop()
        }
    }

    fun updatePlaybackPosition(positionMs: Long) {
        val safe = positionMs.coerceAtLeast(0L)
        val prev = playheadMs.getAndSet(safe)
        if (!active.get()) return
        // Detect user seek jump (> 4.5s leap) -> preempt stale window immediately!
        if (kotlin.math.abs(safe - prev) > 4_500L) {
            seekGen.incrementAndGet()
            scheduleLoop()
            return
        }
        // Check if lookahead frontier needs another window
        val winMs = activeWindowMs
        val curWindow = (safe / winMs).toInt()
        val needsMore = synchronized(cueLock) {
            (0..LOOKAHEAD_WINDOWS).any { offset ->
                val w = curWindow + offset
                val wStart = w * winMs
                val inBounds = currentDurationMs <= 0L || wStart < currentDurationMs
                inBounds && !processedWindows.contains(w)
            }
        }
        if (needsMore) scheduleLoop()
    }

    /** Fast O(log N) lookup called on UI playback tick (15–30Hz). */
    fun activeCueAt(positionMs: Long): AiSubtitleCue? {
        if (!active.get()) return null
        synchronized(cueLock) {
            if (cuesByStart.isEmpty()) return null
            val entry = cuesByStart.floorEntry(positionMs) ?: return null
            val cue = entry.value
            return if (positionMs in cue.startMs..(cue.endMs + 280L)) cue else null
        }
    }

    fun snapshotAllCues(): List<AiSubtitleCue> = synchronized(cueLock) {
        cuesByStart.values.toList()
    }

    fun activeStatusSummary(): String {
        if (!active.get()) return "未开启"
        val aheadSec = ((bufferedAheadMs - playheadMs.get()).coerceAtLeast(0L) / 1000L)
        return if (aheadSec > 0L) "$activeEngineBadge · 已超前 ${aheadSec}s" else "$activeEngineBadge · 准备中"
    }

    /** Clears persisted subtitle cache for the active video and restarts ahead-of-time recognition. */
    fun clearCurrentVideoCacheAndRestart() {
        val key = currentCacheKey
        val gen = mediaGen.incrementAndGet()
        seekGen.incrementAndGet()
        if (key.isNotBlank()) cache.delete(key)
        synchronized(cueLock) {
            cuesByStart.clear()
            processedWindows.clear()
        }
        bufferedAheadMs = 0L
        onCuesUpdated()
        if (active.get() && currentUri != null) {
            reloadCacheAndKick(gen)
        }
    }

    fun shutdown() {
        active.set(false)
        mediaGen.incrementAndGet()
        seekGen.incrementAndGet()
        runCatching {
            worker.execute {
                asrEngine.release()
                translator.closeAll()
            }
        }
        runCatching { worker.shutdown() }
    }

    private fun syncSettings() {
        currentSourceLang = settings.aiSubtitleSourceLang
        currentTargetLang = settings.aiSubtitleTargetLang
        currentEngineMode = settings.aiSubtitleEngineMode
    }

    private fun reloadCacheAndKick(gen: Long) {
        val uri = currentUri ?: return
        syncSettings()
        val key = cache.cacheKey(
            mediaIdentity = currentIdentity.ifBlank { uri.toString() },
            sourceLang = currentSourceLang,
            targetLang = currentTargetLang
        )
        currentCacheKey = key
        worker.execute {
            if (mediaGen.get() != gen || !active.get()) return@execute
            val loaded = cache.load(key)
            if (loaded.isNotEmpty()) {
                val winMs = activeWindowMs
                synchronized(cueLock) {
                    for (cue in loaded) {
                        cuesByStart[cue.startMs] = cue
                        processedWindows.add((cue.startMs / winMs).toInt())
                    }
                    bufferedAheadMs = loaded.maxOf { it.endMs }
                }
                val cachedLang = loaded.firstOrNull { it.detectedLang.isNotBlank() }?.detectedLang.orEmpty()
                if (cachedLang.isNotBlank()) {
                    lastDetectedLang = cachedLang
                    onDetectedLanguageChanged(cachedLang, currentSourceLang)
                }
                onCuesUpdated()
            }
            scheduleLoop()
        }
    }

    private fun scheduleLoop() {
        if (!active.get() || currentUri == null) return
        if (!loopScheduled.compareAndSet(false, true)) return
        worker.execute {
            try {
                runAheadOfTimeLoop()
            } finally {
                loopScheduled.set(false)
                if (active.get() && hasPendingLookaheadWindow()) {
                    scheduleLoop()
                }
            }
        }
    }

    private fun hasPendingLookaheadWindow(): Boolean {
        val pos = playheadMs.get()
        val winMs = activeWindowMs
        val curW = (pos / winMs).toInt()
        val dur = currentDurationMs
        synchronized(cueLock) {
            for (offset in 0..LOOKAHEAD_WINDOWS) {
                val w = curW + offset
                val wStart = w * winMs
                if (dur > 0L && wStart >= dur) continue
                if (!processedWindows.contains(w)) return true
            }
        }
        return false
    }

    private fun runAheadOfTimeLoop() {
        val uri = currentUri ?: return
        val gen = mediaGen.get()
        val srcLang = currentSourceLang
        val tgtLang = currentTargetLang
        val engineMode = currentEngineMode

        val serverUrls = settings.networkServerUrls
        val pcCap = if (engineMode != AiSubtitleConfig.ENGINE_DEVICE_ONLY && (currentIsRemote || serverUrls.isNotEmpty())) {
            PcAiSubtitleClient.probeCapabilities(
                buildList {
                    if (currentIsRemote) PcMediaServerClient.serverBaseUrlFor(uri.toString())?.let { add(it) }
                    addAll(serverUrls)
                }
            )
        } else null

        val desiredWinMs = if (engineMode != AiSubtitleConfig.ENGINE_DEVICE_ONLY && pcCap?.aiWorkerAvailable == true) {
            WINDOW_PC_WHISPER_MS
        } else {
            WINDOW_DEVICE_MS
        }
        if (activeWindowMs != desiredWinMs) {
            activeWindowMs = desiredWinMs
            synchronized(cueLock) {
                processedWindows.clear()
                for (cue in cuesByStart.values) {
                    processedWindows.add((cue.startMs / desiredWinMs).toInt())
                }
            }
        }

        while (active.get() && mediaGen.get() == gen) {
            val mySeek = seekGen.get()
            val pos = playheadMs.get()
            val dur = currentDurationMs
            val winMs = activeWindowMs
            val curW = (pos / winMs).toInt()

            val nextWindow = synchronized(cueLock) {
                (0..LOOKAHEAD_WINDOWS)
                    .map { curW + it }
                    .firstOrNull { w ->
                        val wStart = w * winMs
                        (dur <= 0L || wStart < dur) && !processedWindows.contains(w)
                    }
            } ?: break

            val wStartMs = nextWindow * winMs
            val wDurationMs = if (dur > 0L) {
                minOf(winMs + WINDOW_OVERLAP_MS, (dur - wStartMs).coerceAtLeast(1000L))
            } else {
                winMs + WINDOW_OVERLAP_MS
            }
            val isCancelled = { !active.get() || mediaGen.get() != gen || seekGen.get() != mySeek }

            val currentAlreadyCovered = synchronized(cueLock) { processedWindows.contains(curW) }
            if (!currentAlreadyCovered) {
                onStatusChanged("AI 字幕识别中…")
            }

            val emitCueLive: (AiSubtitleCue) -> Unit = { cue ->
                if (!isCancelled()) {
                    synchronized(cueLock) {
                        mergeCueLocked(cue)
                        bufferedAheadMs = maxOf(bufferedAheadMs, cue.endMs)
                    }
                    if (cue.detectedLang.isNotBlank() && cue.detectedLang != lastDetectedLang) {
                        lastDetectedLang = cue.detectedLang
                        onDetectedLanguageChanged(cue.detectedLang, srcLang)
                    }
                    if (!currentAlreadyCovered && cue.endMs >= playheadMs.get()) {
                        onStatusChanged(null)
                    }
                    onCuesUpdated()
                }
            }

            val producedCues = processWindow(
                uri = uri,
                startMs = wStartMs,
                durationMs = wDurationMs,
                srcLang = srcLang,
                tgtLang = tgtLang,
                engineMode = engineMode,
                pcCap = pcCap,
                serverUrls = serverUrls,
                isCancelled = isCancelled,
                onCueReady = emitCueLive
            )

            if (isCancelled()) continue

            synchronized(cueLock) {
                processedWindows.add(nextWindow)
                if (producedCues != null) {
                    for (cue in producedCues) {
                        mergeCueLocked(cue)
                    }
                }
                bufferedAheadMs = maxOf(bufferedAheadMs, wStartMs + wDurationMs)
            }
            val windowDetected = producedCues?.firstOrNull { it.detectedLang.isNotBlank() }?.detectedLang.orEmpty()
            if (windowDetected.isNotBlank() && windowDetected != lastDetectedLang) {
                lastDetectedLang = windowDetected
                onDetectedLanguageChanged(windowDetected, srcLang)
            }
            onCuesUpdated()

            // Persist incrementally so rewatching is instant
            val snapshot = snapshotAllCues()
            if (snapshot.isNotEmpty() && currentCacheKey.isNotEmpty()) {
                cache.save(currentCacheKey, snapshot)
            }

            val aheadSec = ((bufferedAheadMs - playheadMs.get()).coerceAtLeast(0L) / 1000L)
            if (aheadSec >= 12L) {
                onStatusChanged(null) // Clean HUD once comfortably buffered ahead!
            } else {
                onStatusChanged("AI 字幕已就绪 · 超前 ${aheadSec}s")
            }
        }
    }

    private fun processWindow(
        uri: Uri,
        startMs: Long,
        durationMs: Long,
        srcLang: String,
        tgtLang: String,
        engineMode: Int,
        pcCap: PcAiSubtitleClient.Capabilities?,
        serverUrls: List<String>,
        isCancelled: () -> Boolean,
        onCueReady: (AiSubtitleCue) -> Unit
    ): List<AiSubtitleCue>? {
        // Path 1: PC video + PC desktop/GPU AI worker online
        if (currentIsRemote && engineMode != AiSubtitleConfig.ENGINE_DEVICE_ONLY && pcCap?.aiWorkerAvailable == true) {
            activeEngineBadge = "电脑 GPU 引擎"
            val pcCues = PcAiSubtitleClient.fetchPcAiSubtitlesWindow(
                baseUrl = pcCap.baseUrl,
                mediaUri = uri,
                startMs = startMs,
                durationMs = durationMs,
                sourceLang = srcLang,
                targetLang = tgtLang,
                isCancelled = isCancelled
            )
            if (pcCues != null) {
                return ensureTranslated(pcCues, tgtLang, isCancelled, onCueReady)
            }
        }

        // Extract 16kHz mono PCM window:
        // - PC video -> ultra-fast PC ffmpeg `/audio-chunk` (~80ms, zero video bytes!)
        // - Local video -> phone MediaExtractor+MediaCodec (~40ms!)
        val audioWindow = if (currentIsRemote) {
            activeEngineBadge = if (pcCap?.ffmpegAvailable == true) "电脑抽音 + 手机离线 AI" else "手机离线 AI"
            PcAiSubtitleClient.fetchPcAudioWindow(uri, startMs, durationMs, serverUrls, isCancelled)
                ?: LocalAudioWindowExtractor.extractWindow(context, uri, startMs, durationMs, isCancelled)
        } else {
            LocalAudioWindowExtractor.extractWindow(context, uri, startMs, durationMs, isCancelled)
        } ?: return emptyList()

        if (isCancelled()) return null

        // Path 2: Local video automatically leverages PC Whisper GPU when online on Wi-Fi
        // (both Hybrid Auto and PC Preferred modes), falling back seamlessly to on-device SenseVoice!
        if (!currentIsRemote && engineMode != AiSubtitleConfig.ENGINE_DEVICE_ONLY && pcCap?.aiWorkerAvailable == true) {
            activeEngineBadge = "电脑 GPU 协同"
            val offloaded = PcAiSubtitleClient.offloadLocalPcmToPc(
                baseUrl = pcCap.baseUrl,
                window = audioWindow,
                sourceLang = srcLang,
                targetLang = tgtLang,
                isCancelled = isCancelled
            )
            if (offloaded != null) {
                return ensureTranslated(offloaded, tgtLang, isCancelled, onCueReady)
            }
        }

        // Path 3: 100% On-Device Offline SenseVoice INT8 + Silero VAD + OPUS-MT/FuguMT INT8
        activeEngineBadge = if (currentIsRemote) "混合离线 AI" else "手机纯离线 AI"
        if (!asrEngine.ensureInitialized(srcLang)) {
            onStatusChanged("离线语音模型初始化失败")
            return emptyList()
        }
        val segments = asrEngine.transcribeWindow(audioWindow, srcLang, isCancelled)
        if (isCancelled()) return null

        val nowPlayhead = playheadMs.get()
        val orderedSegments = segments.sortedBy { seg -> if (seg.endMs >= nowPlayhead) 0 else 1 }
        val out = ArrayList<AiSubtitleCue>(orderedSegments.size)
        for (seg in orderedSegments) {
            if (isCancelled()) break
            val origClean = if (seg.detectedLang != "ja") {
                ZhSimplifiedConverter.toSimplified(seg.text, context)
            } else seg.text
            val translated = if (tgtLang != AiSubtitleConfig.TGT_NONE) {
                val rawTr = translator.translate(origClean, seg.detectedLang, tgtLang)
                if (tgtLang == AiSubtitleConfig.TGT_ZH) ZhSimplifiedConverter.toSimplified(rawTr, context) else rawTr
            } else ""
            val cue = AiSubtitleCue(
                startMs = seg.startMs,
                endMs = seg.endMs,
                originalText = origClean,
                translatedText = translated,
                detectedLang = seg.detectedLang,
                targetLang = tgtLang
            )
            out += cue
            onCueReady(cue)
        }
        return out
    }

    private fun ensureTranslated(
        cues: List<AiSubtitleCue>,
        tgtLang: String,
        isCancelled: () -> Boolean,
        onCueReady: (AiSubtitleCue) -> Unit
    ): List<AiSubtitleCue> {
        val nowPlayhead = playheadMs.get()
        // Translate cues at/after current playhead FIRST so subtitle #1 appears immediately!
        val ordered = cues.sortedBy { cue -> if (cue.endMs >= nowPlayhead) 0 else 1 }
        val result = ArrayList<AiSubtitleCue>(ordered.size)
        for (cue in ordered) {
            if (isCancelled()) break
            val origNorm = if (OfflineNmtTranslator.normalizeLangCode(cue.detectedLang) != "ja") {
                ZhSimplifiedConverter.toSimplified(cue.originalText, context)
            } else cue.originalText
            val finalCue = if (tgtLang == AiSubtitleConfig.TGT_NONE) {
                cue.copy(originalText = origNorm)
            } else if (cue.translatedText.isNotBlank()) {
                val trNorm = if (tgtLang == AiSubtitleConfig.TGT_ZH) {
                    ZhSimplifiedConverter.toSimplified(cue.translatedText, context)
                } else cue.translatedText
                cue.copy(originalText = origNorm, translatedText = trNorm, targetLang = tgtLang)
            } else {
                val rawTr = translator.translate(origNorm, cue.detectedLang, tgtLang)
                val trNorm = if (tgtLang == AiSubtitleConfig.TGT_ZH) {
                    ZhSimplifiedConverter.toSimplified(rawTr, context)
                } else rawTr
                cue.copy(originalText = origNorm, translatedText = trNorm, targetLang = tgtLang)
            }
            result += finalCue
            onCueReady(finalCue)
        }
        return result
    }

    private fun mergeCueLocked(cue: AiSubtitleCue) {
        // Deduplicate overlap window duplicates within 600ms
        val nearFloor = cuesByStart.floorEntry(cue.startMs + 600L)
        if (nearFloor != null && kotlin.math.abs(nearFloor.key - cue.startMs) <= 600L) {
            if (nearFloor.value.originalText.length >= cue.originalText.length) return
            cuesByStart.remove(nearFloor.key)
        }
        cuesByStart[cue.startMs] = cue
    }
}
