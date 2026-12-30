package com.aritraflix.app.engine.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import android.view.SurfaceHolder
import android.view.WindowManager
import com.aritraflix.app.BuildConfig
import com.aritraflix.app.core.Constants
import com.aritraflix.app.core.FormatUtils
import com.aritraflix.app.domain.model.AudioDecoderMode
import com.aritraflix.app.domain.model.DecoderMode
import com.aritraflix.app.domain.model.HdrHandlingMode
import com.aritraflix.app.domain.model.IemStereoMode
import com.aritraflix.app.domain.model.NightMode
import com.aritraflix.app.domain.model.PlaybackLanguageOptions
import com.aritraflix.app.domain.model.PlaybackMediaInfo
import com.aritraflix.app.domain.model.PlaybackRequest
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.domain.model.SubtitleTrack
import com.aritraflix.app.domain.model.TorrentStats
import com.aritraflix.app.domain.model.VideoPictureConfig
import com.aritraflix.app.domain.model.VideoPicturePreset
import com.aritraflix.app.domain.model.VideoScaleMode
import dev.jdtech.mpv.MPVLib
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.roundToInt

private const val TAG = "MpvPlayerController"

data class TrackOption(
    val id: Int,
    val name: String,
    val isSelected: Boolean
)

data class PlayerRuntimeState(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = true,
    val bufferingPercent: Float = 0f,
    val positionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val activeDecoderIsHardware: Boolean = true,
    val activeVideoOutput: String = "gpu",
    val fellBackToSoftware: Boolean = false,
    val errorMessage: String? = null,
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val audioDelayMs: Long = 0L,
    val subtitleDelayMs: Long = 0L,
    val audioAmplificationDb: Int = 0,
    val nightMode: NightMode = NightMode.OFF,
    val videoScaleMode: VideoScaleMode = VideoScaleMode.AUTO,
    val effectiveScaleMode: VideoScaleMode = VideoScaleMode.FIT,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val visibleWidth: Int = 0,
    val visibleHeight: Int = 0,
    val sarNum: Int = 1,
    val sarDen: Int = 1,
    val videoFps: Float = 0f,
    val isHdrContent: Boolean = false,
    val hasEnded: Boolean = false
)

/**
 * Lifecycle-safe, ANR-resistant `libmpv` (`mpv 0.40.0` + `vo=gpu`) controller.
 *
 * - Runs all post-init `MPVLib` calls sequentially on [MpvCallQueue] so stalled decoders or
 *   network drops never freeze the UI thread.
 * - Uses native `vo=gpu` (live-switchable to `gpu-next`) + `audiotrack,opensles` on a `SurfaceView`
 *   for smooth playback, HDR tone-mapping, native `//!HOOK MAIN` GLSL shaders (never distorting
 *   subtitles), and `Surface.setFrameRate` matching.
 * - Lazily attaches Android hardware DSP (`Equalizer` and `LoudnessEnhancer`) to mpv's
 *   `audiotrack-session-id` only when Night Mode, IEM voicing, or positive boost are enabled.
 */
class MpvPlayerController(
    private val context: Context,
    private var subtitleStyle: SubtitleStyle,
    initialNightMode: NightMode = NightMode.OFF,
    initialAmplificationDb: Int = 0,
    initialVideoScaleMode: VideoScaleMode = VideoScaleMode.AUTO,
    initialHdrMode: HdrHandlingMode = HdrHandlingMode.AUTO,
    private var displaySupportsHdr: Boolean = false,
    private val videoBufferSizeMb: Int = 50,
    private val audioPassthrough: Boolean = false,
    private val audioDecoderMode: AudioDecoderMode = AudioDecoderMode.AUTO,
    private val preferredAudioLanguage: String = "auto",
    private val preferredSubtitleLanguage: String = "en",
    initialIemStereoMode: IemStereoMode = IemStereoMode.PURE_STEREO,
    initialBitPerfectMode: Boolean = true,
    initialAllowVolumeBoost: Boolean = false,
    initialExperimentalGpuNext: Boolean = false
) : MPVLib.EventObserver, MPVLib.LogObserver, AudioManager.OnAudioFocusChangeListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val callQueue = MpvCallQueue("aritraflix-mpv")
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @Volatile
    private var mpvReady = false

    @Volatile
    private var isReleased = false

    @Volatile
    private var isSurfaceAttachedOnMpvThread = false

    @Volatile
    private var hasValidSurface = false

    @Volatile
    private var hasPendingMediaLoad = false

    @Volatile
    private var activeVideoOutput = if (initialExperimentalGpuNext) "gpu-next" else "gpu"

    private var voDisabledForDetach = false

    @Volatile
    private var userPaused = false

    @Volatile
    private var controlsVisibleHint = true

    @Volatile
    private var composeOverlayActive = false

    @Volatile
    private var lastPositionEmitElapsedMs = 0L

    @Volatile
    private var lastCacheEmitElapsedMs = 0L

    @Volatile
    private var lastCacheTimeSec = -1L

    @Volatile
    private var lastBufferingPct = -1L

    @Volatile
    private var lastAppliedDumbMode: String? = null

    private var currentSurface: Surface? = null
    private var surfaceWidth = 1
    private var surfaceHeight = 1
    private var lastAppliedFps = 0f

    private var audioSessionId: Int = AudioManager.ERROR
    private var audioFocusRequest: AudioFocusRequest? = null
    private var equalizer: Equalizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var wasPlayingBeforeFocusLoss = false

    private var currentUrl: String? = null
    private var currentHeaders: Map<String, String> = emptyMap()
    private var currentDecoderMode: DecoderMode = DecoderMode.AUTO
    private var usingHardwareNow = true
    private var hasAttemptedAutoSwFallback = false
    private var activeHwdecMode = "mediacodec,mediacodec-copy"
    private var watchdogGeneration = 0
    private var watchdogLastPosMs = -1L
    private var watchdogRunnable: Runnable? = null
    private var sawFileLoaded = false
    private var sawEofReached = false
    private var mediaTitleHint: String? = null

    private var pendingStartPositionMs = 0L
    @Volatile
    private var lastKnownPositionMs = 0L
    private var selectedAudioTrackId: Int? = null
    private var selectedAudioTrackName: String? = null
    private var selectedSubtitleTrackId: Int? = null
    private var selectedSubtitleTrackName: String? = null
    private var pendingRestoreAudio = false
    private var pendingRestoreSubtitle = false
    private var appliedInitialAudioPref = false
    private var appliedInitialSubtitlePref = false

    private var audioDelayMs = 0L
    private var audioAmplificationDb = initialAmplificationDb.coerceIn(Constants.AUDIO_AMP_MIN_DB, Constants.AUDIO_AMP_MAX_DB)
    private var nightMode = initialNightMode
    private var iemStereoMode = initialIemStereoMode
    private var bitPerfectMode = initialBitPerfectMode
    private var allowVolumeBoost = initialAllowVolumeBoost
    // Strictly empty audio-spdif until AudiophileAudioEngine confirms safe HDMI/AVR output (no IEM/USB/BT).
    private var effectivePassthrough = false
    private var lastAppliedPassthrough = false
    private var lastAppliedMpvVolume = 100
    private var videoScaleMode = initialVideoScaleMode
    private var hdrHandlingMode = initialHdrMode
    private var pictureConfig = VideoPictureConfig()
    private var bypassOriginal = false
    private var lastShaderCacheKey = ""
    private var lastShaderFilePath: String? = null

    private var lastVideoSnapshot = VideoTrackSnapshot()
    private var lastPrimaries: String? = null
    private var lastGamma: String? = null
    @Volatile
    private var lastSigPeak: Double? = null

    private val _state = MutableStateFlow(
        PlayerRuntimeState(
            subtitleDelayMs = subtitleStyle.delayMs,
            audioAmplificationDb = audioAmplificationDb,
            nightMode = nightMode,
            videoScaleMode = videoScaleMode,
            activeVideoOutput = activeVideoOutput
        )
    )
    val state: StateFlow<PlayerRuntimeState> = _state.asStateFlow()

    val surfaceCallback: SurfaceHolder.Callback = object : SurfaceHolder.Callback {
        override fun surfaceCreated(holder: SurfaceHolder) {
            if (isReleased) return
            currentSurface = holder.surface
            hasValidSurface = true
            val rect = holder.surfaceFrame
            if (rect != null && rect.width() > 0 && rect.height() > 0) {
                surfaceWidth = rect.width()
                surfaceHeight = rect.height()
            }
            ensureMpvInitialized()
            val initialW = surfaceWidth
            val initialH = surfaceHeight
            val vo = activeVideoOutput
            val willLoadNow = hasPendingMediaLoad && currentUrl != null
            val refreshPausedFrame = sawFileLoaded && userPaused && voDisabledForDetach
            val refreshPosSec = lastKnownPositionMs / 1000.0
            callQueue.post("attachSurface") {
                withMpv {
                    if (isSurfaceAttachedOnMpvThread) {
                        runCatching { MPVLib.detachSurface() }
                        isSurfaceAttachedOnMpvThread = false
                    }
                    if (holder.surface.isValid) {
                        MPVLib.attachSurface(holder.surface)
                        isSurfaceAttachedOnMpvThread = true
                        if (initialW > 1 && initialH > 1) {
                            MPVLib.setPropertyString("android-surface-size", "${initialW}x$initialH")
                        }
                        MPVLib.setPropertyString("force-window", "yes")
                        MPVLib.setPropertyString("vo", vo)
                        MPVLib.setPropertyString("vid", "auto")
                        voDisabledForDetach = false
                        if (refreshPausedFrame) {
                            MPVLib.command(arrayOf("seek", String.format(java.util.Locale.US, "%.3f", refreshPosSec), "absolute+keyframes"))
                        }
                    }
                }
            }
            if (willLoadNow) {
                hasPendingMediaLoad = false
                loadCurrentMedia(startPosMs = pendingStartPositionMs, useHw = usingHardwareNow)
            } else {
                val fps = _state.value.videoFps
                if (fps > 1f) applySurfaceFrameRate(fps)
                applyScaleModeNow()
            }
        }

        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            if (isReleased) return
            currentSurface = holder.surface
            surfaceWidth = width.coerceAtLeast(1)
            surfaceHeight = height.coerceAtLeast(1)
            callQueue.post("surfaceSize") {
                withMpv {
                    MPVLib.setPropertyString("android-surface-size", "${surfaceWidth}x$surfaceHeight")
                }
            }
            applyScaleModeNow()
            val fps = _state.value.videoFps
            if (fps > 1f) applySurfaceFrameRate(fps)
        }

        override fun surfaceDestroyed(holder: SurfaceHolder) {
            hasValidSurface = false
            currentSurface = null
            lastAppliedFps = 0f
            callQueue.post("detachSurface") {
                withMpv {
                    MPVLib.setPropertyString("vo", "null")
                    voDisabledForDetach = true
                    MPVLib.setPropertyString("force-window", "no")
                    if (isSurfaceAttachedOnMpvThread) {
                        MPVLib.detachSurface()
                        isSurfaceAttachedOnMpvThread = false
                    }
                }
            }
            if (!isReleased) {
                callQueue.runBounded(MpvCallQueue.SURFACE_DETACH_TIMEOUT_MS) {}
            }
        }
    }

    private inline fun withMpv(block: () -> Unit) {
        if (!isReleased && mpvReady && activeMpvOwner === this) block()
    }

    private inline fun <T> readMpv(block: () -> T?): T? =
        if (!isReleased && mpvReady && activeMpvOwner === this) block() else null

    private fun ensureMpvInitialized(): Boolean {
        if (isReleased) return false
        if (mpvReady && activeMpvOwner === this) return true
        return synchronized(mpvLifecycleLock) {
            if (isReleased) return@synchronized false
            if (mpvReady && activeMpvOwner === this) return@synchronized true
            if (mpvInitializedGlobally) {
                runCatching { MPVLib.destroy() }
                mpvInitializedGlobally = false
                activeMpvOwner = null
            }
            val configDir = File(context.filesDir, "mpv").apply { mkdirs() }
            val cacheDir = File(context.cacheDir, "mpv").apply { mkdirs() }
            File(cacheDir, "shaders").mkdirs()
            File(cacheDir, "subs").mkdirs()
            writeFontsConf(configDir, File(context.cacheDir, "fontconfig").apply { mkdirs() })
            ensureSubfontFallback(configDir)

            try {
                MPVLib.create(context.applicationContext)
            } catch (t: Throwable) {
                postError("Failed to load libmpv: ${t.message ?: "unexpected error"}")
                return@synchronized false
            }

            try {
                MPVLib.setOptionString("config", "yes")
                MPVLib.setOptionString("config-dir", configDir.path)
                MPVLib.setOptionString("gpu-shader-cache-dir", cacheDir.path)
                MPVLib.setOptionString("icc-cache-dir", cacheDir.path)

                val initialOpts = MpvOptionsBuilder.buildInitialOptions(
                    subtitleStyle = subtitleStyle,
                    isLoopbackStream = MpvOptionsBuilder.isLoopbackUrl(currentUrl),
                    bufferSizeMb = videoBufferSizeMb,
                    decoderMode = currentDecoderMode,
                    audioPassthrough = effectivePassthrough,
                    audioDecoderMode = audioDecoderMode,
                    preferredAudioLanguage = preferredAudioLanguage,
                    preferredSubtitleLanguage = preferredSubtitleLanguage,
                    hdrMode = hdrHandlingMode,
                    displaySupportsHdr = displaySupportsHdr,
                    bitPerfectMode = bitPerfectMode,
                    experimentalGpuNext = (activeVideoOutput == "gpu-next"),
                    manufacturer = Build.MANUFACTURER.orEmpty(),
                    model = Build.MODEL.orEmpty(),
                    displayRefreshRate = readDisplayRefreshRate()
                )
                initialOpts.forEach { (k, v) -> MPVLib.setOptionString(k, v) }

                MPVLib.init()
                MPVLib.addObserver(this)
                MPVLib.addLogObserver(this)

                // Observe reactive properties needed for UI, tracks, HDR detection, and smoothness.
                val observed = arrayOf(
                    "track-list" to MPVLib.MPV_FORMAT_STRING,
                    "pause" to MPVLib.MPV_FORMAT_FLAG,
                    "paused-for-cache" to MPVLib.MPV_FORMAT_FLAG,
                    "cache-buffering-state" to MPVLib.MPV_FORMAT_INT64,
                    "eof-reached" to MPVLib.MPV_FORMAT_FLAG,
                    "time-pos" to MPVLib.MPV_FORMAT_DOUBLE,
                    "duration" to MPVLib.MPV_FORMAT_DOUBLE,
                    "demuxer-cache-time" to MPVLib.MPV_FORMAT_INT64,
                    "video-params/w" to MPVLib.MPV_FORMAT_INT64,
                    "video-params/h" to MPVLib.MPV_FORMAT_INT64,
                    "video-params/primaries" to MPVLib.MPV_FORMAT_STRING,
                    "video-params/gamma" to MPVLib.MPV_FORMAT_STRING,
                    "video-params/sig-peak" to MPVLib.MPV_FORMAT_DOUBLE,
                    "container-fps" to MPVLib.MPV_FORMAT_DOUBLE,
                    "hwdec-current" to MPVLib.MPV_FORMAT_STRING
                )
                observed.forEach { (name, fmt) -> MPVLib.observeProperty(name, fmt) }

                audioSessionId = runCatching { audioManager.generateAudioSessionId() }
                    .getOrDefault(AudioManager.ERROR)
                if (audioSessionId != AudioManager.ERROR) {
                    MPVLib.setPropertyInt("audiotrack-session-id", audioSessionId)
                }

                requestAudioFocus()
                activeMpvOwner = this
                mpvInitializedGlobally = true
                mpvReady = true
                true
            } catch (t: Throwable) {
                Log.e(TAG, "libmpv init failed", t)
                runCatching { MPVLib.removeLogObserver(this) }
                runCatching { MPVLib.removeObserver(this) }
                runCatching { MPVLib.destroy() }
                mpvInitializedGlobally = false
                activeMpvOwner = null
                mpvReady = false
                postError("Failed to configure libmpv: ${t.message ?: "unexpected error"}")
                false
            }
        }
    }

    private fun readDisplayRefreshRate(): Float {
        return runCatching {
            val rate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.display?.mode?.refreshRate
            } else {
                @Suppress("DEPRECATION")
                (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay?.refreshRate
            }
            if (rate != null && rate.isFinite() && rate in 20f..240f) rate else 60f
        }.getOrDefault(60f)
    }

    private fun ensureSubfontFallback(configDir: File) {
        val target = File(configDir, "subfont.ttf")
        if (target.exists() && target.length() > 0L) return
        val candidates = listOf(
            File("/system/fonts/Roboto-Regular.ttf"),
            File("/system/fonts/NotoSans-Regular.ttf"),
            File("/system/fonts/DroidSans.ttf")
        )
        val source = candidates.firstOrNull { it.exists() && it.canRead() } ?: return
        runCatching {
            source.inputStream().use { input ->
                FileOutputStream(target).use { output -> input.copyTo(output) }
            }
        }
    }

    private fun writeFontsConf(configDir: File, fontCacheDir: File) {
        val configFile = File(configDir, "fonts.conf")
        if (configFile.exists()) return
        val xml = """
            <fontconfig>
                <dir>/system/fonts/</dir>
                <dir>/product/fonts/</dir>
                <cachedir>${fontCacheDir.path}</cachedir>
                <alias>
                    <family>serif</family>
                    <prefer><family>Noto Serif</family></prefer>
                </alias>
                <alias>
                    <family>sans-serif</family>
                    <prefer>
                        <family>Roboto</family>
                        <family>Noto Sans</family>
                    </prefer>
                </alias>
                <alias>
                    <family>monospace</family>
                    <prefer><family>Droid Sans Mono</family></prefer>
                </alias>
            </fontconfig>
        """.trimIndent()
        runCatching { configFile.writeText(xml) }
    }

    private fun releaseEqualizer() {
        runCatching { equalizer?.release() }
        equalizer = null
    }

    private fun releaseLoudnessEnhancer() {
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
    }

    private fun releaseAudioEffects() {
        releaseEqualizer()
        releaseLoudnessEnhancer()
    }

    private fun requestAudioFocus() {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
            .build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attrs)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener(this)
            .build()
        audioFocusRequest = req
        runCatching { audioManager.requestAudioFocus(req) }
    }

    private fun abandonAudioFocus() {
        audioFocusRequest?.let { req ->
            runCatching { audioManager.abandonAudioFocusRequest(req) }
        }
        audioFocusRequest = null
    }

    override fun onAudioFocusChange(focusChange: Int) {
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                wasPlayingBeforeFocusLoss = _state.value.isPlaying
                pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                callQueue.post("duckVolume") {
                    if (!isReleased && mpvReady && activeMpvOwner === this) MPVLib.command(arrayOf("multiply", "volume", "0.45"))
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                applyAudioProcessingNow()
                if (wasPlayingBeforeFocusLoss) {
                    wasPlayingBeforeFocusLoss = false
                    play()
                }
            }
        }
    }

    fun prepareMedia(
        url: String,
        headers: Map<String, String>,
        decoderMode: DecoderMode,
        startPositionMs: Long,
        @Suppress("UNUSED_PARAMETER") externalSubtitles: List<SubtitleTrack>,
        initialAudioTrackId: Int? = null,
        initialAudioTrackName: String? = null,
        initialSubtitleTrackId: Int? = null,
        initialSubtitleTrackName: String? = null,
        initialAudioDelayMs: Long = 0L,
        titleHint: String? = null
    ) {
        if (isReleased) return
        if (url.isBlank()) {
            postError("Invalid playback URL.")
            return
        }
        currentUrl = url
        currentHeaders = headers
        currentDecoderMode = decoderMode
        usingHardwareNow = decoderMode != DecoderMode.SOFTWARE
        hasAttemptedAutoSwFallback = false
        sawFileLoaded = false
        sawEofReached = false
        userPaused = false
        hasPendingMediaLoad = false
        mediaTitleHint = titleHint

        pendingStartPositionMs = startPositionMs.coerceAtLeast(0L)
        lastKnownPositionMs = pendingStartPositionMs
        selectedAudioTrackId = initialAudioTrackId
        selectedAudioTrackName = initialAudioTrackName
        selectedSubtitleTrackId = initialSubtitleTrackId
        selectedSubtitleTrackName = initialSubtitleTrackName
        pendingRestoreAudio = initialAudioTrackId != null || !initialAudioTrackName.isNullOrBlank()
        pendingRestoreSubtitle = initialSubtitleTrackId != null || !initialSubtitleTrackName.isNullOrBlank()
        appliedInitialAudioPref = pendingRestoreAudio
        appliedInitialSubtitlePref = pendingRestoreSubtitle
        audioDelayMs = initialAudioDelayMs.coerceIn(Constants.AUDIO_DELAY_MIN_MS, Constants.AUDIO_DELAY_MAX_MS)

        lastPrimaries = null
        lastGamma = null
        lastSigPeak = null
        val hdrFromHint = MpvOptionsBuilder.isHdrStreamMetadata(
            codec = null,
            profileOrTitle = listOfNotNull(titleHint, url).joinToString(" "),
            colorTransferHint = null
        )

        _state.value = _state.value.copy(
            isBuffering = true,
            errorMessage = null,
            hasEnded = false,
            positionMs = pendingStartPositionMs,
            bufferedPositionMs = 0L,
            audioDelayMs = audioDelayMs,
            isHdrContent = hdrFromHint,
            activeDecoderIsHardware = usingHardwareNow,
            fellBackToSoftware = false
        )

        if (!ensureMpvInitialized()) return
        if (hasValidSurface) {
            loadCurrentMedia(startPosMs = pendingStartPositionMs, useHw = usingHardwareNow)
        } else {
            hasPendingMediaLoad = true
        }
    }

    private fun loadCurrentMedia(startPosMs: Long, useHw: Boolean) {
        val url = currentUrl ?: return
        sawFileLoaded = false
        sawEofReached = false
        val isLoopback = MpvOptionsBuilder.isLoopbackUrl(url)
        val (maxMb, backMb) = MpvOptionsBuilder.resolveCacheSizeMb(videoBufferSizeMb, isLoopback)
        val hwdec = when {
            !useHw -> "no"
            activeVideoOutput == "mediacodec_embed" -> "mediacodec,mediacodec-copy"
            else -> MpvOptionsBuilder.resolveHwdec(currentDecoderMode, Build.MANUFACTURER.orEmpty(), Build.MODEL.orEmpty())
        }
        activeHwdecMode = hwdec
        stopStallWatchdog()
        val (ua, ref, extraHeaders) = MpvOptionsBuilder.formatHttpHeaderFields(currentHeaders)

        callQueue.post("loadMedia") {
            if (isReleased || !mpvReady || activeMpvOwner !== this) return@post
            MPVLib.setPropertyString("demuxer-max-bytes", "${maxMb}MiB")
            MPVLib.setPropertyString("demuxer-max-back-bytes", "${backMb}MiB")
            MPVLib.setPropertyString("hwdec", hwdec)
            MPVLib.setPropertyString("vid", "auto")
            MPVLib.setPropertyString("user-agent", ua ?: "AritraFlix/${BuildConfig.VERSION_NAME}")
            MPVLib.setPropertyString("referrer", ref.orEmpty())
            MPVLib.setPropertyString("http-header-fields", extraHeaders.orEmpty())

            if (startPosMs > 1_000L) {
                MPVLib.setPropertyString("start", String.format(java.util.Locale.US, "%.3f", startPosMs / 1000.0))
            } else {
                MPVLib.setPropertyString("start", "none")
            }

            if (audioDelayMs != 0L) {
                MPVLib.setPropertyDouble("audio-delay", audioDelayMs / 1000.0)
            }
            MPVLib.setPropertyDouble("sub-delay", subtitleStyle.delayMs / 1000.0)
            MPVLib.setPropertyBoolean("sub-visibility", !composeOverlayActive)

            val hdrOpts = MpvOptionsBuilder.resolveHdrOptions(hdrHandlingMode, displaySupportsHdr)
            hdrOpts.forEach { (k, v) -> MPVLib.setPropertyString(k, v) }

            val subProps = MpvOptionsBuilder.resolveSubtitleStyleProperties(subtitleStyle)
            subProps.forEach { (k, v) -> MPVLib.setPropertyString(k, v) }

            val (b, c, s) = MpvOptionsBuilder.mapPictureSlidersToMpv(
                pictureConfig.brightness,
                pictureConfig.contrast,
                pictureConfig.saturation
            )
            MPVLib.setPropertyInt("brightness", if (bypassOriginal) 0 else b)
            MPVLib.setPropertyInt("contrast", if (bypassOriginal) 0 else c)
            MPVLib.setPropertyInt("saturation", if (bypassOriginal) 0 else s)

            if (pictureConfig.preset == VideoPicturePreset.OFF || bypassOriginal) {
                MPVLib.setPropertyString("glsl-shaders", "")
            }

            MPVLib.command(arrayOf("loadfile", url, "replace"))
            MPVLib.setPropertyBoolean("pause", false)
        }
        applyGpuDumbModeNow()
        applyShaderNow(force = true)
        applyAudioProcessingNow()
        applyScaleModeNow()
    }

    private fun applyGpuDumbModeNow() {
        val next = MpvOptionsBuilder.resolveGpuDumbMode(
            videoOutput = activeVideoOutput,
            effectActive = !bypassOriginal && pictureConfig.preset != VideoPicturePreset.OFF,
            isHdrContent = _state.value.isHdrContent,
            pictureIsNeutral = bypassOriginal || pictureConfig.isNeutral
        )
        if (next == lastAppliedDumbMode) return
        lastAppliedDumbMode = next
        callQueue.post("gpuDumbMode") {
            if (!isReleased && mpvReady && activeMpvOwner === this) {
                runCatching { MPVLib.setPropertyString("gpu-dumb-mode", next) }
            }
        }
    }

    fun setPictureConfig(config: VideoPictureConfig, bypassOriginal: Boolean = false) {
        if (isReleased) return
        val clamped = config.clamped()
        val prevBypass = this.bypassOriginal
        val prevConfig = this.pictureConfig
        this.pictureConfig = clamped
        this.bypassOriginal = bypassOriginal

        applyGpuDumbModeNow()

        val (b, c, s) = MpvOptionsBuilder.mapPictureSlidersToMpv(
            clamped.brightness,
            clamped.contrast,
            clamped.saturation
        )
        callQueue.post("pictureSliders") {
            if (isReleased || !mpvReady || activeMpvOwner !== this) return@post
            MPVLib.setPropertyInt("brightness", if (bypassOriginal) 0 else b)
            MPVLib.setPropertyInt("contrast", if (bypassOriginal) 0 else c)
            MPVLib.setPropertyInt("saturation", if (bypassOriginal) 0 else s)
        }

        val shaderKeyChanged = prevBypass != bypassOriginal ||
            prevConfig.preset != clamped.preset ||
            abs(prevConfig.intensity - clamped.intensity) > 0.005f ||
            prevConfig.customEffectId != clamped.customEffectId ||
            prevConfig.customShaderBody != clamped.customShaderBody
        if (shaderKeyChanged) {
            applyShaderNow(force = false)
        }
    }

    private fun applyShaderNow(force: Boolean) {
        val effectivePreset = if (bypassOriginal) VideoPicturePreset.OFF else pictureConfig.preset
        val isHdr = _state.value.isHdrContent
        val key = if (effectivePreset == VideoPicturePreset.OFF) {
            "OFF"
        } else {
            "${effectivePreset.name}:${pictureConfig.intensity.times(1000).roundToInt()}:$isHdr:${pictureConfig.customEffectId.orEmpty()}:${pictureConfig.customShaderBody.orEmpty().hashCode()}"
        }
        if (!force && key == lastShaderCacheKey) return
        lastShaderCacheKey = key

        val shaderText = MpvShaderGenerator.buildMpvHookShader(
            preset = effectivePreset,
            intensity = pictureConfig.intensity,
            isHdr = isHdr,
            customBody = pictureConfig.customShaderBody
        )
        if (shaderText == null) {
            val hadShader = lastShaderFilePath != null
            lastShaderFilePath = null
            if (hadShader) {
                callQueue.post("clearShaders") {
                    if (!isReleased && mpvReady && activeMpvOwner === this) MPVLib.setPropertyString("glsl-shaders", "")
                }
            }
            return
        }

        callQueue.post("applyShader") {
            if (isReleased || !mpvReady || activeMpvOwner !== this) return@post
            runCatching {
                val dir = File(context.cacheDir, "mpv/shaders").apply { mkdirs() }
                val file = File(dir, "active_effect_${key.hashCode().toUInt()}.glsl")
                if (!file.exists()) {
                    dir.listFiles()?.forEach { old -> if (old.name != file.name) old.delete() }
                    file.writeText(shaderText)
                }
                lastShaderFilePath = file.absolutePath
                MPVLib.setPropertyString("glsl-shaders", file.absolutePath)
            }.onFailure {
                Log.w(TAG, "Failed to apply mpv hook shader: ${it.message}")
                MPVLib.setPropertyString("glsl-shaders", "")
            }
        }
    }

    fun setHdrHandlingMode(mode: HdrHandlingMode, displaySupportsHdr: Boolean) {
        if (isReleased) return
        this.hdrHandlingMode = mode
        this.displaySupportsHdr = displaySupportsHdr
        val opts = MpvOptionsBuilder.resolveHdrOptions(mode, displaySupportsHdr)
        callQueue.post("hdrOptions") {
            if (isReleased || !mpvReady || activeMpvOwner !== this) return@post
            opts.forEach { (k, v) -> MPVLib.setPropertyString(k, v) }
        }
    }

    fun updateSubtitleStyle(newStyle: SubtitleStyle) {
        if (isReleased) return
        val prevDelay = subtitleStyle.delayMs
        subtitleStyle = newStyle
        val props = MpvOptionsBuilder.resolveSubtitleStyleProperties(newStyle)
        callQueue.post("subStyle") {
            if (isReleased || !mpvReady || activeMpvOwner !== this) return@post
            props.forEach { (k, v) -> MPVLib.setPropertyString(k, v) }
            if (newStyle.delayMs != prevDelay) {
                MPVLib.setPropertyDouble("sub-delay", newStyle.delayMs / 1000.0)
            }
        }
        if (newStyle.delayMs != prevDelay) {
            _state.value = _state.value.copy(subtitleDelayMs = newStyle.delayMs)
        }
    }

    fun setComposeOverlayActive(active: Boolean) {
        composeOverlayActive = active
        if (isReleased) return
        callQueue.post("subVisibility") {
            if (!isReleased && mpvReady && activeMpvOwner === this) MPVLib.setPropertyBoolean("sub-visibility", !active)
        }
    }

    fun setControlsVisible(visible: Boolean) {
        controlsVisibleHint = visible
    }

    fun addExternalSubtitle(uriString: String, selectNow: Boolean = true) {
        if (isReleased || uriString.isBlank()) return
        callQueue.post("subAdd") {
            if (isReleased || !mpvReady || activeMpvOwner !== this) return@post
            val resolved = resolveSubtitlePathForMpv(uriString) ?: return@post
            val mode = if (selectNow) "select" else "auto"
            MPVLib.command(arrayOf("sub-add", resolved, mode))
            if (selectNow) {
                MPVLib.setPropertyBoolean("sub-visibility", !composeOverlayActive)
            }
        }
    }

    private fun resolveSubtitlePathForMpv(rawUri: String): String? {
        if (rawUri.startsWith("http://", true) || rawUri.startsWith("https://", true) || rawUri.startsWith("/")) {
            return rawUri
        }
        if (rawUri.startsWith("file://", true)) {
            return Uri.parse(rawUri).path ?: rawUri
        }
        if (rawUri.startsWith("content://", true)) {
            return runCatching {
                val uri = Uri.parse(rawUri)
                val outFile = File(File(context.cacheDir, "mpv/subs").apply { mkdirs() }, "sub_${rawUri.hashCode().toUInt()}.srt")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output -> input.copyTo(output) }
                } ?: return null
                outFile.absolutePath
            }.getOrNull()
        }
        return rawUri
    }

    fun switchDecoderMode(mode: DecoderMode) {
        if (isReleased) return
        currentDecoderMode = mode
        usingHardwareNow = mode != DecoderMode.SOFTWARE
        hasAttemptedAutoSwFallback = false
        val hwdec = MpvOptionsBuilder.resolveHwdec(mode, Build.MANUFACTURER.orEmpty(), Build.MODEL.orEmpty())
        activeHwdecMode = hwdec
        callQueue.post("hwdec") {
            if (!isReleased && mpvReady && activeMpvOwner === this) MPVLib.setPropertyString("hwdec", hwdec)
        }
        _state.value = _state.value.copy(
            activeDecoderIsHardware = usingHardwareNow,
            fellBackToSoftware = false,
            errorMessage = null
        )
    }

    fun switchVideoOutput(vo: String) {
        if (isReleased) return
        val normalized = when (vo) {
            "gpu-next" -> "gpu-next"
            "mediacodec_embed" -> "mediacodec_embed"
            else -> "gpu"
        }
        if (normalized == activeVideoOutput && !voDisabledForDetach) return
        activeVideoOutput = normalized
        if (normalized == "mediacodec_embed" && activeHwdecMode == "no") {
            activeHwdecMode = "mediacodec,mediacodec-copy"
            usingHardwareNow = true
        }
        callQueue.post("switchVo") {
            withMpv {
                if (normalized == "mediacodec_embed") {
                    MPVLib.setPropertyString("hwdec", "mediacodec,mediacodec-copy")
                }
                MPVLib.setPropertyString("vo", normalized)
                voDisabledForDetach = false
            }
        }
        applyGpuDumbModeNow()
        _state.value = _state.value.copy(activeVideoOutput = normalized, errorMessage = null)
    }

    fun selectAudioTrack(id: Int) {
        if (isReleased) return
        selectedAudioTrackId = id
        selectedAudioTrackName = _state.value.audioTracks.firstOrNull { it.id == id }?.name
        pendingRestoreAudio = false
        appliedInitialAudioPref = true
        callQueue.post("selectAid") {
            if (!isReleased && mpvReady && activeMpvOwner === this) MPVLib.setPropertyString("aid", if (id >= 0) id.toString() else "no")
        }
    }

    fun selectSubtitleTrack(id: Int) {
        if (isReleased) return
        selectedSubtitleTrackId = id
        selectedSubtitleTrackName = _state.value.subtitleTracks.firstOrNull { it.id == id }?.name
        pendingRestoreSubtitle = false
        appliedInitialSubtitlePref = true
        callQueue.post("selectSid") {
            if (isReleased || !mpvReady || activeMpvOwner !== this) return@post
            MPVLib.setPropertyString("sid", if (id >= 0) id.toString() else "no")
            if (id >= 0) {
                MPVLib.setPropertyBoolean("sub-visibility", !composeOverlayActive)
            }
        }
    }

    fun setSubtitleDelayMs(delayMs: Long) {
        if (isReleased) return
        val clamped = delayMs.coerceIn(Constants.AUDIO_DELAY_MIN_MS, Constants.AUDIO_DELAY_MAX_MS)
        subtitleStyle = subtitleStyle.copy(delayMs = clamped)
        callQueue.post("subDelay") {
            if (!isReleased && mpvReady && activeMpvOwner === this) MPVLib.setPropertyDouble("sub-delay", clamped / 1000.0)
        }
        _state.value = _state.value.copy(subtitleDelayMs = clamped)
    }

    fun setAudioDelayMs(delayMs: Long) {
        if (isReleased) return
        val clamped = delayMs.coerceIn(Constants.AUDIO_DELAY_MIN_MS, Constants.AUDIO_DELAY_MAX_MS)
        audioDelayMs = clamped
        callQueue.post("audioDelay") {
            if (!isReleased && mpvReady && activeMpvOwner === this) MPVLib.setPropertyDouble("audio-delay", clamped / 1000.0)
        }
        _state.value = _state.value.copy(audioDelayMs = clamped)
    }

    fun setAudioAmplificationDb(db: Int) {
        if (isReleased) return
        audioAmplificationDb = db.coerceIn(Constants.AUDIO_AMP_MIN_DB, Constants.AUDIO_AMP_MAX_DB)
        applyAudioProcessingNow()
        _state.value = _state.value.copy(audioAmplificationDb = audioAmplificationDb)
    }

    fun setNightMode(mode: NightMode) {
        if (isReleased) return
        nightMode = mode
        applyAudioProcessingNow()
        _state.value = _state.value.copy(nightMode = mode)
    }

    fun setBitPerfectMode(enabled: Boolean) {
        if (isReleased) return
        bitPerfectMode = enabled
        callQueue.post("pitchCorrection") {
            if (!isReleased && mpvReady && activeMpvOwner === this) MPVLib.setPropertyString("audio-pitch-correction", if (enabled) "no" else "yes")
        }
        applyAudioProcessingNow()
    }

    fun setIemStereoMode(mode: IemStereoMode) {
        if (isReleased) return
        iemStereoMode = mode
        applyAudioProcessingNow()
    }

    fun setAllowVolumeBoost(enabled: Boolean) {
        if (isReleased) return
        allowVolumeBoost = enabled
        applyAudioProcessingNow()
    }

    fun setPassthroughEffective(enabled: Boolean) {
        if (isReleased) return
        effectivePassthrough = enabled
        if (enabled == lastAppliedPassthrough) return
        lastAppliedPassthrough = enabled
        callQueue.post("audioSpdif") {
            if (!isReleased && mpvReady && activeMpvOwner === this) MPVLib.setPropertyString(
                "audio-spdif",
                if (enabled) "ac3,eac3,dts,dts-hd,truehd" else ""
            )
        }
    }

    private fun applyAudioProcessingNow() {
        val mode = nightMode
        val iemMode = iemStereoMode
        val effectiveAmpDb = MpvOptionsBuilder.computeEffectiveAmplificationDb(
            requestedDb = audioAmplificationDb,
            bitPerfectMode = bitPerfectMode,
            allowVolumeBoost = allowVolumeBoost
        )
        val combinedBands = MpvOptionsBuilder.computeCombinedBandGainsDb(mode, iemMode)
        val needsEq = mode != NightMode.OFF || iemMode != IemStereoMode.PURE_STEREO

        // 1. Lazily attach hardware DSP Equalizer only when Night Mode or IEM stereo voicing is active
        if (!needsEq) {
            releaseEqualizer()
        } else if (audioSessionId != AudioManager.ERROR) {
            val eq = equalizer ?: runCatching { Equalizer(0, audioSessionId) }
                .onFailure { Log.w(TAG, "Equalizer init skipped: ${it.message}") }
                .getOrNull()
                ?.also { equalizer = it }
            if (eq != null) {
                runCatching {
                    val range = eq.bandLevelRange
                    val minMb = range[0].toInt()
                    val maxMb = range[1].toInt()
                    val bandCount = eq.numberOfBands.toInt()
                    val isoFreqs = intArrayOf(60, 170, 310, 600, 1000, 3000, 6000, 12000, 14000, 16000)
                    for (band in 0 until bandCount) {
                        val centerHz = eq.getCenterFreq(band.toShort()) / 1000
                        var bestIdx = 0
                        var bestDiff = Int.MAX_VALUE
                        for (i in isoFreqs.indices) {
                            val diff = abs(isoFreqs[i] - centerHz)
                            if (diff < bestDiff) {
                                bestDiff = diff
                                bestIdx = i
                            }
                        }
                        val gainMb = (combinedBands[bestIdx] * 100f).roundToInt().coerceIn(minMb, maxMb)
                        eq.setBandLevel(band.toShort(), gainMb.toShort())
                    }
                    eq.enabled = true
                }.onFailure {
                    Log.w(TAG, "Equalizer update skipped: ${it.message}")
                }
            }
        }

        // 2. Lazily attach LoudnessEnhancer only for positive boost (capped at 0 dB in Bit-Perfect mode)
        var enhancerApplied = false
        if (effectiveAmpDb <= 0) {
            releaseLoudnessEnhancer()
        } else if (audioSessionId != AudioManager.ERROR) {
            val enhancer = loudnessEnhancer ?: runCatching { LoudnessEnhancer(audioSessionId) }
                .onFailure { Log.w(TAG, "LoudnessEnhancer init skipped: ${it.message}") }
                .getOrNull()
                ?.also { loudnessEnhancer = it }
            if (enhancer != null) {
                runCatching {
                    enhancer.setTargetGain(effectiveAmpDb * 100)
                    enhancer.enabled = true
                    enhancerApplied = true
                }.onFailure {
                    Log.w(TAG, "LoudnessEnhancer update skipped: ${it.message}")
                }
            }
        }

        val mpvVolume = when {
            effectiveAmpDb < 0 -> MpvOptionsBuilder.computeVolumePercentForDb(effectiveAmpDb, bitPerfectMode, allowVolumeBoost)
            effectiveAmpDb > 0 && !enhancerApplied -> MpvOptionsBuilder.computeMpvVolumeForAmpDb(effectiveAmpDb, bitPerfectMode, allowVolumeBoost)
            else -> 100
        }
        if (mpvVolume != lastAppliedMpvVolume) {
            lastAppliedMpvVolume = mpvVolume
            callQueue.post("setVolume") {
                if (!isReleased && mpvReady && activeMpvOwner === this) MPVLib.setPropertyInt("volume", mpvVolume)
            }
        }
    }

    fun setVideoScaleMode(mode: VideoScaleMode) {
        if (isReleased) return
        videoScaleMode = mode
        applyScaleModeNow()
    }

    fun cycleVideoScaleMode(): VideoScaleMode {
        val next = when (videoScaleMode) {
            VideoScaleMode.AUTO -> VideoScaleMode.FIT
            VideoScaleMode.FIT -> VideoScaleMode.FILL
            VideoScaleMode.FILL -> VideoScaleMode.ZOOM
            VideoScaleMode.ZOOM -> VideoScaleMode.RATIO_16_9
            VideoScaleMode.RATIO_16_9 -> VideoScaleMode.ORIGINAL
            VideoScaleMode.ORIGINAL -> VideoScaleMode.AUTO
        }
        setVideoScaleMode(next)
        return next
    }

    private fun applyScaleModeNow() {
        val dm = context.resources.displayMetrics
        val sw = surfaceWidth.takeIf { it > 1 } ?: dm.widthPixels
        val sh = surfaceHeight.takeIf { it > 1 } ?: dm.heightPixels
        val vw = _state.value.videoWidth
        val vh = _state.value.videoHeight
        val (effective, props) = MpvOptionsBuilder.resolveScaleProperties(
            requested = videoScaleMode,
            videoWidth = vw,
            videoHeight = vh,
            surfaceWidth = sw,
            surfaceHeight = sh
        )
        callQueue.post("scaleProps") {
            if (isReleased || !mpvReady || activeMpvOwner !== this) return@post
            props.forEach { (k, v) -> MPVLib.setPropertyString(k, v) }
        }
        _state.value = _state.value.copy(
            videoScaleMode = videoScaleMode,
            effectiveScaleMode = effective
        )
    }

    private fun applySurfaceFrameRate(fps: Float) {
        val surface = currentSurface ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && surface.isValid) {
            runCatching {
                surface.setFrameRate(
                    fps,
                    Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS
                    } else {
                        Surface.CHANGE_FRAME_RATE_ALWAYS
                    }
                )
                lastAppliedFps = fps
            }.onFailure {
                Log.w(TAG, "setFrameRate($fps) skipped: ${it.message}")
            }
        }
    }

    fun togglePlayPause() {
        if (isReleased) return
        if (_state.value.isPlaying) pause() else play()
    }

    fun pause() {
        if (isReleased) return
        userPaused = true
        stopStallWatchdog()
        callQueue.post("pause") {
            if (!isReleased && mpvReady && activeMpvOwner === this) MPVLib.setPropertyBoolean("pause", true)
        }
        _state.value = _state.value.copy(isPlaying = false)
    }

    fun play() {
        if (isReleased) return
        userPaused = false
        callQueue.post("play") {
            if (!isReleased && mpvReady && activeMpvOwner === this) MPVLib.setPropertyBoolean("pause", false)
        }
        _state.value = _state.value.copy(isPlaying = true, hasEnded = false)
        if (sawFileLoaded) {
            scheduleStallWatchdog()
        }
    }

    fun seekTo(positionMs: Long) {
        if (isReleased) return
        val duration = _state.value.durationMs
        val clamped = if (duration > 0L) positionMs.coerceIn(0L, duration) else positionMs.coerceAtLeast(0L)
        lastKnownPositionMs = clamped
        callQueue.post("seek") {
            if (!isReleased && mpvReady && activeMpvOwner === this) MPVLib.command(arrayOf("seek", String.format(java.util.Locale.US, "%.3f", clamped / 1000.0), "absolute"))
        }
        _state.value = _state.value.copy(positionMs = clamped)
    }

    fun seekRelative(deltaMs: Long) {
        if (isReleased) return
        seekTo(lastKnownPositionMs + deltaMs)
    }

    fun readMediaInfo(request: PlaybackRequest, torrentStats: TorrentStats): PlaybackMediaInfo {
        val videoBitrateBps = callQueue.read("video-bitrate", 250L) { readMpv { MPVLib.getPropertyDouble("video-bitrate")?.toInt() } } ?: 0
        val audioBitrateBps = callQueue.read("audio-bitrate", 250L) { readMpv { MPVLib.getPropertyDouble("audio-bitrate")?.toInt() } } ?: 0
        val droppedFrames = callQueue.read("frame-drop-count", 250L) { readMpv { MPVLib.getPropertyInt("frame-drop-count") } } ?: 0
        val inputBitrateBps = (videoBitrateBps + audioBitrateBps).coerceAtLeast(0)
        val snap = lastVideoSnapshot
        val width = _state.value.videoWidth.takeIf { it > 0 } ?: snap.width
        val height = _state.value.videoHeight.takeIf { it > 0 } ?: snap.height
        val fps = _state.value.videoFps.takeIf { it > 0f } ?: snap.fps
        val sizeStr = if (request.stream.sizeBytes > 0L) FormatUtils.formatBytes(request.stream.sizeBytes) else "—"
        val decLabel = buildString {
            append(if (_state.value.activeDecoderIsHardware) "Hardware (MediaCodec)" else "Software (FFmpeg/mpv)")
            if (_state.value.fellBackToSoftware) append(" · auto-fallback")
            append(" · $activeVideoOutput")
        }
        return PlaybackMediaInfo(
            title = request.title,
            sourceName = request.stream.sourceAddonName,
            containerOrFileName = request.stream.title,
            resolutionLabel = if (width > 0 && height > 0) "${width}x$height" else request.stream.resolution,
            fpsLabel = if (fps > 0f) String.format(java.util.Locale.US, "%.3f fps", fps) else "—",
            videoCodec = snap.codec,
            videoBitrateLabel = MpvOptionsBuilder.formatBitrateBps(videoBitrateBps),
            audioCodec = snap.audioCodec,
            audioChannelsLabel = if (snap.audioChannels > 0) "${snap.audioChannels} ch" else "—",
            audioSampleRateLabel = if (snap.audioSampleRate > 0) "${snap.audioSampleRate} Hz" else "—",
            audioBitrateLabel = MpvOptionsBuilder.formatBitrateBps(audioBitrateBps),
            inputBitrateLabel = MpvOptionsBuilder.formatBitrateMbps(inputBitrateBps / 1_000_000f),
            streamSizeLabel = sizeStr,
            decoderLabel = decLabel,
            lostFrames = droppedFrames,
            isP2p = request.stream.isP2p,
            seeds = torrentStats.seeds,
            peers = torrentStats.peers,
            downloadSpeedLabel = if (torrentStats.isActive) FormatUtils.formatSpeed(torrentStats.downloadSpeedBps) else "—"
        )
    }

    // ---- MPVLib.EventObserver ----

    override fun logMessage(prefix: String, level: Int, text: String) {
        if (level > MPVLib.MPV_LOG_LEVEL_WARN || level <= MPVLib.MPV_LOG_LEVEL_NONE) return
        val msg = text.trim()
        if (msg.isEmpty()) return
        when {
            level <= MPVLib.MPV_LOG_LEVEL_ERROR && level > MPVLib.MPV_LOG_LEVEL_NONE -> {
                Log.e("AritraMpv", "[$prefix] $msg")
                val lowerPrefix = prefix.lowercase()
                val lowerMsg = msg.lowercase()
                val isShaderError = (lowerPrefix.contains("vo") || lowerPrefix.contains("glsl") ||
                    lowerPrefix.contains("shader") || lowerPrefix.contains("libplacebo")) &&
                    (lowerMsg.contains("shader") || lowerMsg.contains("glsl") ||
                        lowerMsg.contains("hook") || lowerMsg.contains("compile"))
                if (isShaderError && !isReleased && mpvReady) {
                    mainHandler.post {
                        if (lastShaderFilePath != null && !isReleased && mpvReady && activeMpvOwner === this) {
                            Log.w(TAG, "Shader error detected; reverting glsl-shaders to keep video visible.")
                            lastShaderFilePath = null
                            lastShaderCacheKey = "OFF"
                            callQueue.post("revertShader") {
                                if (!isReleased && mpvReady && activeMpvOwner === this) {
                                    runCatching { MPVLib.command(arrayOf("change-list", "glsl-shaders", "clr", "")) }
                                    runCatching { MPVLib.setPropertyString("glsl-shaders", "") }
                                }
                            }
                        }
                    }
                }
            }
            level == MPVLib.MPV_LOG_LEVEL_WARN ->
                Log.w("AritraMpv", "[$prefix] $msg")
        }
    }

    override fun eventProperty(property: String) {}

    override fun event(eventId: Int) {
        mainHandler.post {
            if (isReleased || activeMpvOwner !== this) return@post
            when (eventId) {
                MPVLib.MPV_EVENT_START_FILE -> {
                    sawFileLoaded = false
                    sawEofReached = false
                    stopStallWatchdog()
                }
                MPVLib.MPV_EVENT_FILE_LOADED -> {
                    sawFileLoaded = true
                    _state.value = _state.value.copy(isBuffering = false, errorMessage = null)
                    callQueue.post("resetStart") {
                        withMpv {
                            MPVLib.setPropertyString("start", "none")
                            if (!userPaused) {
                                MPVLib.setPropertyBoolean("pause", false)
                            }
                        }
                    }
                    applyScaleModeNow()
                    if (!userPaused) {
                        scheduleStallWatchdog()
                    }
                }
                MPVLib.MPV_EVENT_END_FILE -> {
                    stopStallWatchdog()
                    val durationMs = _state.value.durationMs
                    val nearEnd = durationMs > 0L && lastKnownPositionMs >= durationMs - 2_500L
                    if (sawEofReached || nearEnd) {
                        _state.value = _state.value.copy(isPlaying = false, isBuffering = false, hasEnded = true)
                    } else if (!sawFileLoaded && currentDecoderMode == DecoderMode.AUTO && usingHardwareNow && !hasAttemptedAutoSwFallback) {
                        hasAttemptedAutoSwFallback = true
                        usingHardwareNow = false
                        _state.value = _state.value.copy(
                            activeDecoderIsHardware = false,
                            fellBackToSoftware = true,
                            isBuffering = true,
                            errorMessage = null
                        )
                        loadCurrentMedia(startPosMs = lastKnownPositionMs, useHw = false)
                    } else if (!sawFileLoaded) {
                        _state.value = _state.value.copy(
                            isPlaying = false,
                            isBuffering = false,
                            errorMessage = "Playback failed. Try switching decoder mode or another stream."
                        )
                    }
                }
                MPVLib.MPV_EVENT_VIDEO_RECONFIG -> applyScaleModeNow()
                MPVLib.MPV_EVENT_PLAYBACK_RESTART -> {
                    _state.value = _state.value.copy(isBuffering = false)
                    if (!userPaused) {
                        callQueue.post("ensurePlaying") {
                            withMpv { MPVLib.setPropertyBoolean("pause", false) }
                        }
                        if (sawFileLoaded) {
                            scheduleStallWatchdog()
                        }
                    }
                }
                else -> Unit
            }
        }
    }

    override fun eventProperty(property: String, value: Boolean) {
        mainHandler.post {
            if (isReleased || activeMpvOwner !== this) return@post
            when (property) {
                "pause" -> {
                    _state.value = _state.value.copy(isPlaying = !value)
                    if (value) stopStallWatchdog()
                }
                "paused-for-cache" -> {
                    _state.value = _state.value.copy(isBuffering = value)
                    if (value) {
                        stopStallWatchdog()
                    } else if (sawFileLoaded && !userPaused) {
                        scheduleStallWatchdog()
                    }
                }
                "eof-reached" -> if (value) {
                    sawEofReached = true
                    stopStallWatchdog()
                    _state.value = _state.value.copy(isPlaying = false, hasEnded = true)
                }
            }
        }
    }

    override fun eventProperty(property: String, value: Long) {
        if (isReleased || activeMpvOwner !== this) return
        when (property) {
            "cache-buffering-state" -> {
                val pct = value.coerceIn(0L, 100L)
                if (!controlsVisibleHint && !_state.value.isBuffering) return
                val now = SystemClock.elapsedRealtime()
                if (abs(pct - lastBufferingPct) < 2L && now - lastCacheEmitElapsedMs < 1_000L) return
                lastBufferingPct = pct
                lastCacheEmitElapsedMs = now
                mainHandler.post {
                    if (!isReleased && activeMpvOwner === this) {
                        _state.value = _state.value.copy(bufferingPercent = pct.toFloat())
                    }
                }
            }
            "demuxer-cache-time" -> {
                val sec = value.coerceAtLeast(0L)
                if (!controlsVisibleHint) return
                val now = SystemClock.elapsedRealtime()
                if (abs(sec - lastCacheTimeSec) < 2L && now - lastCacheEmitElapsedMs < 1_000L) return
                lastCacheTimeSec = sec
                lastCacheEmitElapsedMs = now
                mainHandler.post {
                    if (!isReleased && activeMpvOwner === this) {
                        _state.value = _state.value.copy(bufferedPositionMs = sec * 1000L)
                    }
                }
            }
            "video-params/w" -> mainHandler.post {
                if (isReleased || activeMpvOwner !== this) return@post
                val w = value.toInt()
                if (w > 0 && w != _state.value.videoWidth) {
                    _state.value = _state.value.copy(videoWidth = w, visibleWidth = w)
                    applyScaleModeNow()
                }
            }
            "video-params/h" -> mainHandler.post {
                if (isReleased || activeMpvOwner !== this) return@post
                val h = value.toInt()
                if (h > 0 && h != _state.value.videoHeight) {
                    _state.value = _state.value.copy(videoHeight = h, visibleHeight = h)
                    applyScaleModeNow()
                }
            }
        }
    }

    override fun eventProperty(property: String, value: Double) {
        if (isReleased || activeMpvOwner !== this) return
        if (property == "time-pos") {
            val posMs = (value * 1000.0).toLong().coerceAtLeast(0L)
            lastKnownPositionMs = posMs
            val now = SystemClock.elapsedRealtime()
            val minInterval = when {
                controlsVisibleHint -> 250L
                composeOverlayActive -> 300L
                else -> 1_000L
            }
            if (now - lastPositionEmitElapsedMs < minInterval) return
            lastPositionEmitElapsedMs = now
            mainHandler.post {
                if (!isReleased && activeMpvOwner === this) {
                    _state.value = _state.value.copy(positionMs = posMs)
                }
            }
            return
        }
        if (property == "video-params/sig-peak") {
            val prevPeak = lastSigPeak
            if (prevPeak != null && abs(value - prevPeak) < 0.1) return
            mainHandler.post {
                if (!isReleased && activeMpvOwner === this) {
                    lastSigPeak = value
                    updateHdrFromVideoParams()
                }
            }
            return
        }
        mainHandler.post {
            if (isReleased || activeMpvOwner !== this) return@post
            when (property) {
                "duration" -> {
                    val durMs = (value * 1000.0).toLong().coerceAtLeast(0L)
                    if (durMs > 0L && durMs != _state.value.durationMs) {
                        _state.value = _state.value.copy(durationMs = durMs)
                    }
                }
                "container-fps" -> {
                    val fps = value.toFloat()
                    if (fps > 1f && abs(fps - _state.value.videoFps) > 0.05f) {
                        _state.value = _state.value.copy(videoFps = fps)
                        if (abs(fps - lastAppliedFps) > 0.05f) applySurfaceFrameRate(fps)
                    }
                }
            }
        }
    }

    override fun eventProperty(property: String, value: String) {
        mainHandler.post {
            if (isReleased || activeMpvOwner !== this) return@post
            when (property) {
                "track-list" -> handleTrackListUpdate(value)
                "video-params/primaries" -> {
                    lastPrimaries = value
                    updateHdrFromVideoParams()
                }
                "video-params/gamma" -> {
                    lastGamma = value
                    updateHdrFromVideoParams()
                }
                "hwdec-current" -> {
                    val isHw = value.isNotBlank() && value != "no"
                    _state.value = _state.value.copy(activeDecoderIsHardware = isHw)
                }
            }
        }
    }

    private fun updateHdrFromVideoParams() {
        val detected = MpvOptionsBuilder.isHdrMpvTransfer(lastPrimaries, lastGamma, lastSigPeak) ||
            MpvOptionsBuilder.isHdrStreamMetadata(lastVideoSnapshot.codec, mediaTitleHint, lastGamma)
        if (detected != _state.value.isHdrContent) {
            _state.value = _state.value.copy(isHdrContent = detected)
            applyGpuDumbModeNow()
            if (pictureConfig.preset != VideoPicturePreset.OFF && !bypassOriginal) {
                applyShaderNow(force = false)
            }
        }
    }

    private fun handleTrackListUpdate(jsonText: String) {
        val (audioTracks, subTracks, snapshot) = MpvOptionsBuilder.parseTrackListJson(jsonText)
        lastVideoSnapshot = snapshot
        _state.value = _state.value.copy(
            audioTracks = audioTracks,
            subtitleTracks = subTracks,
            videoWidth = if (snapshot.width > 0) snapshot.width else _state.value.videoWidth,
            videoHeight = if (snapshot.height > 0) snapshot.height else _state.value.videoHeight,
            videoFps = if (snapshot.fps > 1f) snapshot.fps else _state.value.videoFps
        )
        if (snapshot.fps > 1f && abs(snapshot.fps - lastAppliedFps) > 0.05f) {
            applySurfaceFrameRate(snapshot.fps)
        }

        if (pendingRestoreAudio && audioTracks.isNotEmpty()) {
            val match = audioTracks.firstOrNull { selectedAudioTrackId != null && it.id == selectedAudioTrackId }
                ?: audioTracks.firstOrNull { !selectedAudioTrackName.isNullOrBlank() && it.name.equals(selectedAudioTrackName, true) }
            if (match != null) {
                pendingRestoreAudio = false
                if (!match.isSelected) selectAudioTrack(match.id)
            }
        } else if (!appliedInitialAudioPref && audioTracks.size > 1 && preferredAudioLanguage != "auto") {
            appliedInitialAudioPref = true
            val match = audioTracks.firstOrNull { PlaybackLanguageOptions.matchesLanguage(it.name, preferredAudioLanguage) }
            if (match != null && !match.isSelected) selectAudioTrack(match.id)
        }

        if (pendingRestoreSubtitle && subTracks.isNotEmpty()) {
            val match = subTracks.firstOrNull { selectedSubtitleTrackId != null && it.id == selectedSubtitleTrackId }
                ?: subTracks.firstOrNull { !selectedSubtitleTrackName.isNullOrBlank() && it.name.equals(selectedSubtitleTrackName, true) }
            if (match != null) {
                pendingRestoreSubtitle = false
                if (!match.isSelected) selectSubtitleTrack(match.id)
            }
        } else if (!appliedInitialSubtitlePref && subTracks.isNotEmpty()) {
            appliedInitialSubtitlePref = true
            when (preferredSubtitleLanguage) {
                "off" -> selectSubtitleTrack(-1)
                "auto" -> Unit
                else -> {
                    val match = subTracks.firstOrNull { it.id >= 0 && PlaybackLanguageOptions.matchesLanguage(it.name, preferredSubtitleLanguage) }
                    if (match != null && !match.isSelected) selectSubtitleTrack(match.id)
                }
            }
        }
    }

    private fun stopStallWatchdog() {
        watchdogGeneration += 1
        watchdogRunnable?.let { mainHandler.removeCallbacks(it) }
        watchdogRunnable = null
    }

    private fun scheduleStallWatchdog() {
        if (isReleased || !mpvReady || !sawFileLoaded || userPaused) return
        if (!_state.value.activeDecoderIsHardware && activeHwdecMode == "no") return
        stopStallWatchdog()
        val myGen = watchdogGeneration
        val startPosMs = lastKnownPositionMs
        watchdogLastPosMs = startPosMs
        val runnable = Runnable {
            if (myGen != watchdogGeneration || isReleased || !mpvReady || activeMpvOwner !== this) return@Runnable
            if (!sawFileLoaded || userPaused || _state.value.isBuffering || _state.value.durationMs <= 0L) return@Runnable
            val currentPosMs = lastKnownPositionMs
            if (abs(currentPosMs - startPosMs) >= 100L) {
                watchdogLastPosMs = currentPosMs
                return@Runnable
            }
            if (!_state.value.activeDecoderIsHardware && activeHwdecMode == "no") return@Runnable

            when {
                activeVideoOutput == "mediacodec_embed" || activeHwdecMode.contains("mediacodec,") -> {
                    Log.w(TAG, "Watchdog: time-pos stalled at ${currentPosMs}ms on vo=$activeVideoOutput hwdec=$activeHwdecMode; stepping down to vo=gpu + mediacodec-copy")
                    activeHwdecMode = "mediacodec-copy"
                    activeVideoOutput = "gpu"
                    usingHardwareNow = true
                    callQueue.post("watchdogCopyFallback") {
                        if (!isReleased && mpvReady && activeMpvOwner === this) {
                            runCatching { MPVLib.setPropertyString("hwdec", "mediacodec-copy") }
                            runCatching { MPVLib.setPropertyString("vo", "gpu") }
                            runCatching { MPVLib.setPropertyBoolean("pause", false) }
                        }
                    }
                    applyGpuDumbModeNow()
                    _state.value = _state.value.copy(activeVideoOutput = "gpu", activeDecoderIsHardware = true)
                    scheduleStallWatchdog()
                }
                activeHwdecMode != "no" -> {
                    Log.w(TAG, "Watchdog: time-pos stalled at ${currentPosMs}ms on $activeHwdecMode; falling back to software (hwdec=no)")
                    activeHwdecMode = "no"
                    activeVideoOutput = "gpu"
                    usingHardwareNow = false
                    hasAttemptedAutoSwFallback = true
                    callQueue.post("watchdogSwFallback") {
                        if (!isReleased && mpvReady && activeMpvOwner === this) {
                            runCatching { MPVLib.setPropertyString("hwdec", "no") }
                            runCatching { MPVLib.setPropertyString("vo", "gpu") }
                            runCatching { MPVLib.setPropertyBoolean("pause", false) }
                        }
                    }
                    applyGpuDumbModeNow()
                    _state.value = _state.value.copy(
                        activeVideoOutput = "gpu",
                        activeDecoderIsHardware = false,
                        fellBackToSoftware = true
                    )
                }
            }
        }
        watchdogRunnable = runnable
        mainHandler.postDelayed(runnable, STALL_WATCHDOG_TIMEOUT_MS)
    }

    private fun postError(message: String) {
        mainHandler.post {
            _state.value = _state.value.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = message
            )
        }
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        stopStallWatchdog()
        val wasReady = mpvReady
        mpvReady = false
        mainHandler.removeCallbacksAndMessages(null)
        abandonAudioFocus()
        releaseAudioEffects()
        currentSurface = null
        hasValidSurface = false
        hasPendingMediaLoad = false
        runCatching { MPVLib.removeLogObserver(this) }
        runCatching { MPVLib.removeObserver(this) }
        callQueue.close {
            synchronized(mpvLifecycleLock) {
                if (wasReady && activeMpvOwner === this && mpvInitializedGlobally) {
                    if (isSurfaceAttachedOnMpvThread) {
                        runCatching { MPVLib.detachSurface() }
                        isSurfaceAttachedOnMpvThread = false
                    }
                    runCatching { MPVLib.destroy() }
                    mpvInitializedGlobally = false
                    activeMpvOwner = null
                }
            }
        }
    }

    companion object {
        private const val STALL_WATCHDOG_TIMEOUT_MS = 2_500L
        private val mpvLifecycleLock = Any()

        @Volatile
        private var activeMpvOwner: MpvPlayerController? = null

        @Volatile
        private var mpvInitializedGlobally = false
    }
}
