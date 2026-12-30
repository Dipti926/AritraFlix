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
import dev.jdtech.mpv.MPVLib.MpvEvent
import dev.jdtech.mpv.MPVLib.MpvFormat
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
    val durationMs: Long = 0L,
    val activeDecoderIsHardware: Boolean = true,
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
 * Lifecycle-safe, ANR-resistant `libmpv` (`mpv 0.41.0` + `libplacebo` `gpu-next`) controller.
 *
 * - Runs all post-init `MPVLib` calls sequentially on [MpvCallQueue] so stalled decoders or
 *   network drops never freeze the UI thread.
 * - Uses native `vo=gpu-next` (`libplacebo`) on a `SurfaceView` for zero-copy HDR tone-mapping,
 *   native `//!HOOK MAIN` GLSL shaders (never distorting subtitles), instant subtitle styling,
 *   and `Surface.setFrameRate` matching.
 * - Applies Night Mode EQ and dialogue amplification via Android hardware DSP (`Equalizer` and
 *   `LoudnessEnhancer`) bound to mpv's `audioSessionId`, with mpv `volume` (`0..200`) fallback.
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
    initialAllowVolumeBoost: Boolean = false
) : MPVLib.EventObserver, AudioManager.OnAudioFocusChangeListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val callQueue = MpvCallQueue("aritraflix-mpv")
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @Volatile
    private var mpvLib: MPVLib? = null

    @Volatile
    private var isReleased = false

    @Volatile
    private var isSurfaceAttachedOnMpvThread = false

    @Volatile
    private var controlsVisibleHint = true

    @Volatile
    private var composeOverlayActive = false

    @Volatile
    private var lastPositionEmitElapsedMs = 0L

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
    private var currentExternalSubtitles: List<SubtitleTrack> = emptyList()
    private var currentDecoderMode: DecoderMode = DecoderMode.AUTO
    private var usingHardwareNow = true
    private var hasAttemptedAutoSwFallback = false
    private var sawFileLoaded = false
    private var sawEofReached = false
    private var mediaTitleHint: String? = null

    private var pendingStartPositionMs = 0L
    private var lastKnownPositionMs = 0L
    private var pendingExternalSubtitlesToAdd: List<SubtitleTrack> = emptyList()
    private val addedExternalSubtitleKeys = LinkedHashSet<String>()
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
    private var effectivePassthrough = audioPassthrough
    private var videoScaleMode = initialVideoScaleMode
    private var hdrHandlingMode = initialHdrMode
    private var pictureConfig = VideoPictureConfig()
    private var bypassOriginal = false
    private var lastShaderCacheKey = ""
    private var lastShaderFilePath: String? = null

    private var lastVideoSnapshot = VideoTrackSnapshot()
    private var lastPrimaries: String? = null
    private var lastGamma: String? = null
    private var lastSigPeak: Double? = null

    private val _state = MutableStateFlow(
        PlayerRuntimeState(
            subtitleDelayMs = subtitleStyle.delayMs,
            audioAmplificationDb = audioAmplificationDb,
            nightMode = nightMode,
            videoScaleMode = videoScaleMode
        )
    )
    val state: StateFlow<PlayerRuntimeState> = _state.asStateFlow()

    val surfaceCallback: SurfaceHolder.Callback = object : SurfaceHolder.Callback {
        override fun surfaceCreated(holder: SurfaceHolder) {
            if (isReleased) return
            currentSurface = holder.surface
            ensureMpvInitialized()
            callQueue.post("attachSurface") {
                val mpv = mpvLib ?: return@post
                if (isSurfaceAttachedOnMpvThread) {
                    runCatching { mpv.detachSurface() }
                    isSurfaceAttachedOnMpvThread = false
                }
                if (holder.surface.isValid) {
                    mpv.attachSurface(holder.surface)
                    isSurfaceAttachedOnMpvThread = true
                    mpv.setOptionString("force-window", "yes")
                    mpv.setOptionString("vo", "gpu-next")
                }
            }
            val fps = _state.value.videoFps
            if (fps > 1f) applySurfaceFrameRate(fps)
            applyScaleModeNow()
        }

        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            if (isReleased) return
            currentSurface = holder.surface
            surfaceWidth = width.coerceAtLeast(1)
            surfaceHeight = height.coerceAtLeast(1)
            callQueue.post("surfaceSize") {
                mpvLib?.setPropertyString("android-surface-size", "${surfaceWidth}x$surfaceHeight")
            }
            applyScaleModeNow()
            val fps = _state.value.videoFps
            if (fps > 1f) applySurfaceFrameRate(fps)
        }

        override fun surfaceDestroyed(holder: SurfaceHolder) {
            currentSurface = null
            lastAppliedFps = 0f
            callQueue.post("detachSurface") {
                val mpv = mpvLib ?: return@post
                mpv.setOptionString("vo", "null")
                mpv.setOptionString("force-window", "no")
                if (isSurfaceAttachedOnMpvThread) {
                    mpv.detachSurface()
                    isSurfaceAttachedOnMpvThread = false
                }
            }
            if (!isReleased) {
                callQueue.runBounded(MpvCallQueue.SURFACE_DETACH_TIMEOUT_MS) {}
            }
        }
    }

    private fun ensureMpvInitialized(): Boolean {
        if (isReleased) return false
        if (mpvLib != null) return true
        return synchronized(this) {
            if (mpvLib != null) return@synchronized true
            val configDir = File(context.filesDir, "mpv").apply { mkdirs() }
            val cacheDir = File(context.cacheDir, "mpv").apply { mkdirs() }
            File(cacheDir, "shaders").mkdirs()
            File(cacheDir, "subs").mkdirs()
            writeFontsConf(configDir, File(context.cacheDir, "fontconfig").apply { mkdirs() })

            val instance = try {
                MPVLib.create(context) ?: run {
                    postError("Failed to initialize libmpv engine.")
                    return@synchronized false
                }
            } catch (t: Throwable) {
                postError("Failed to load libmpv: ${t.message ?: "unexpected error"}")
                return@synchronized false
            }

            try {
                instance.setOptionString("config", "yes")
                instance.setOptionString("config-dir", configDir.path)
                instance.setOptionString("gpu-shader-cache-dir", cacheDir.path)
                instance.setOptionString("icc-cache-dir", cacheDir.path)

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
                    manufacturer = Build.MANUFACTURER.orEmpty(),
                    model = Build.MODEL.orEmpty()
                )
                initialOpts.forEach { (k, v) -> instance.setOptionString(k, v) }

                instance.init()
                instance.addObserver(this)

                // Observe reactive properties needed for UI, tracks, HDR detection, and smoothness.
                val observed = arrayOf(
                    "track-list" to MpvFormat.MPV_FORMAT_STRING,
                    "pause" to MpvFormat.MPV_FORMAT_FLAG,
                    "paused-for-cache" to MpvFormat.MPV_FORMAT_FLAG,
                    "cache-buffering-state" to MpvFormat.MPV_FORMAT_INT64,
                    "eof-reached" to MpvFormat.MPV_FORMAT_FLAG,
                    "time-pos" to MpvFormat.MPV_FORMAT_DOUBLE,
                    "duration" to MpvFormat.MPV_FORMAT_DOUBLE,
                    "demuxer-cache-time" to MpvFormat.MPV_FORMAT_DOUBLE,
                    "video-params/w" to MpvFormat.MPV_FORMAT_INT64,
                    "video-params/h" to MpvFormat.MPV_FORMAT_INT64,
                    "video-params/primaries" to MpvFormat.MPV_FORMAT_STRING,
                    "video-params/gamma" to MpvFormat.MPV_FORMAT_STRING,
                    "video-params/sig-peak" to MpvFormat.MPV_FORMAT_DOUBLE,
                    "container-fps" to MpvFormat.MPV_FORMAT_DOUBLE,
                    "hwdec-current" to MpvFormat.MPV_FORMAT_STRING
                )
                observed.forEach { (name, fmt) -> instance.observeProperty(name, fmt) }

                audioSessionId = runCatching { audioManager.generateAudioSessionId() }
                    .getOrDefault(AudioManager.ERROR)
                if (audioSessionId != AudioManager.ERROR) {
                    instance.setPropertyInt("audiotrack-session-id", audioSessionId)
                    instance.setPropertyInt("aaudio-session-id", audioSessionId)
                    initAudioEffects(audioSessionId)
                }

                requestAudioFocus()
                mpvLib = instance
                true
            } catch (t: Throwable) {
                Log.e(TAG, "libmpv init failed", t)
                runCatching { instance.removeObserver(this) }
                runCatching { instance.destroy() }
                postError("Failed to configure libmpv: ${t.message ?: "unexpected error"}")
                false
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

    private fun initAudioEffects(sessionId: Int) {
        releaseAudioEffects()
        runCatching {
            equalizer = Equalizer(0, sessionId).apply { enabled = false }
        }.onFailure {
            Log.w(TAG, "Equalizer init skipped: ${it.message}")
        }
        runCatching {
            loudnessEnhancer = LoudnessEnhancer(sessionId).apply { enabled = false }
        }.onFailure {
            Log.w(TAG, "LoudnessEnhancer init skipped: ${it.message}")
        }
    }

    private fun releaseAudioEffects() {
        runCatching { equalizer?.release() }
        equalizer = null
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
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
                    mpvLib?.command(arrayOf("multiply", "volume", "0.45"))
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
        externalSubtitles: List<SubtitleTrack>,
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
        currentExternalSubtitles = externalSubtitles
        pendingExternalSubtitlesToAdd = externalSubtitles
        addedExternalSubtitleKeys.clear()
        currentDecoderMode = decoderMode
        usingHardwareNow = decoderMode != DecoderMode.SOFTWARE
        hasAttemptedAutoSwFallback = false
        sawFileLoaded = false
        sawEofReached = false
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
            audioDelayMs = audioDelayMs,
            isHdrContent = hdrFromHint,
            activeDecoderIsHardware = usingHardwareNow,
            fellBackToSoftware = false
        )

        if (!ensureMpvInitialized()) return
        loadCurrentMedia(startPosMs = pendingStartPositionMs, useHw = usingHardwareNow)
    }

    private fun loadCurrentMedia(startPosMs: Long, useHw: Boolean) {
        val url = currentUrl ?: return
        sawFileLoaded = false
        sawEofReached = false
        val isLoopback = MpvOptionsBuilder.isLoopbackUrl(url)
        val (maxMb, backMb) = MpvOptionsBuilder.resolveCacheSizeMb(videoBufferSizeMb, isLoopback)
        val hwdec = if (useHw) {
            MpvOptionsBuilder.resolveHwdec(currentDecoderMode, Build.MANUFACTURER.orEmpty(), Build.MODEL.orEmpty())
        } else {
            "no"
        }
        val (ua, ref, extraHeaders) = MpvOptionsBuilder.formatHttpHeaderFields(currentHeaders)

        callQueue.post("loadMedia") {
            val mpv = mpvLib ?: return@post
            mpv.setPropertyString("demuxer-max-bytes", "${maxMb}MiB")
            mpv.setPropertyString("demuxer-max-back-bytes", "${backMb}MiB")
            mpv.setPropertyString("hwdec", hwdec)
            mpv.setPropertyString("user-agent", ua ?: "AritraFlix/${BuildConfig.VERSION_NAME}")
            mpv.setPropertyString("referrer", ref.orEmpty())
            mpv.setPropertyString("http-header-fields", extraHeaders.orEmpty())

            if (startPosMs > 1_000L) {
                mpv.setPropertyString("start", String.format(java.util.Locale.US, "%.3f", startPosMs / 1000.0))
            } else {
                mpv.setPropertyString("start", "none")
            }

            if (audioDelayMs != 0L) {
                mpv.setPropertyDouble("audio-delay", audioDelayMs / 1000.0)
            }
            mpv.setPropertyDouble("sub-delay", subtitleStyle.delayMs / 1000.0)
            mpv.setPropertyBoolean("sub-visibility", !composeOverlayActive)

            val hdrOpts = MpvOptionsBuilder.resolveHdrOptions(hdrHandlingMode, displaySupportsHdr)
            hdrOpts.forEach { (k, v) -> mpv.setPropertyString(k, v) }

            val subProps = MpvOptionsBuilder.resolveSubtitleStyleProperties(subtitleStyle)
            subProps.forEach { (k, v) -> mpv.setPropertyString(k, v) }

            val (b, c, s) = MpvOptionsBuilder.mapPictureSlidersToMpv(
                pictureConfig.brightness,
                pictureConfig.contrast,
                pictureConfig.saturation
            )
            mpv.setPropertyInt("brightness", if (bypassOriginal) 0 else b)
            mpv.setPropertyInt("contrast", if (bypassOriginal) 0 else c)
            mpv.setPropertyInt("saturation", if (bypassOriginal) 0 else s)

            mpv.command(arrayOf("loadfile", url, "replace"))
            mpv.setPropertyBoolean("pause", false)
        }
        applyShaderNow(force = true)
        applyAudioProcessingNow()
        applyScaleModeNow()
    }

    fun setPictureConfig(config: VideoPictureConfig, bypassOriginal: Boolean = false) {
        if (isReleased) return
        val clamped = config.clamped()
        val prevBypass = this.bypassOriginal
        val prevConfig = this.pictureConfig
        this.pictureConfig = clamped
        this.bypassOriginal = bypassOriginal

        val (b, c, s) = MpvOptionsBuilder.mapPictureSlidersToMpv(
            clamped.brightness,
            clamped.contrast,
            clamped.saturation
        )
        callQueue.post("pictureSliders") {
            val mpv = mpvLib ?: return@post
            mpv.setPropertyInt("brightness", if (bypassOriginal) 0 else b)
            mpv.setPropertyInt("contrast", if (bypassOriginal) 0 else c)
            mpv.setPropertyInt("saturation", if (bypassOriginal) 0 else s)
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
            lastShaderFilePath = null
            callQueue.post("clearShaders") {
                mpvLib?.setPropertyString("glsl-shaders", "")
            }
            return
        }

        callQueue.post("applyShader") {
            val mpv = mpvLib ?: return@post
            runCatching {
                val dir = File(context.cacheDir, "mpv/shaders").apply { mkdirs() }
                val file = File(dir, "active_effect_${key.hashCode().toUInt()}.glsl")
                if (!file.exists()) {
                    dir.listFiles()?.forEach { old -> if (old.name != file.name) old.delete() }
                    file.writeText(shaderText)
                }
                lastShaderFilePath = file.absolutePath
                mpv.setPropertyString("glsl-shaders", file.absolutePath)
            }.onFailure {
                Log.w(TAG, "Failed to apply mpv hook shader: ${it.message}")
                mpv.setPropertyString("glsl-shaders", "")
            }
        }
    }

    fun setHdrHandlingMode(mode: HdrHandlingMode, displaySupportsHdr: Boolean) {
        if (isReleased) return
        this.hdrHandlingMode = mode
        this.displaySupportsHdr = displaySupportsHdr
        val opts = MpvOptionsBuilder.resolveHdrOptions(mode, displaySupportsHdr)
        callQueue.post("hdrOptions") {
            val mpv = mpvLib ?: return@post
            opts.forEach { (k, v) -> mpv.setPropertyString(k, v) }
        }
    }

    fun updateSubtitleStyle(newStyle: SubtitleStyle) {
        if (isReleased) return
        val prevDelay = subtitleStyle.delayMs
        subtitleStyle = newStyle
        val props = MpvOptionsBuilder.resolveSubtitleStyleProperties(newStyle)
        callQueue.post("subStyle") {
            val mpv = mpvLib ?: return@post
            props.forEach { (k, v) -> mpv.setPropertyString(k, v) }
            if (newStyle.delayMs != prevDelay) {
                mpv.setPropertyDouble("sub-delay", newStyle.delayMs / 1000.0)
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
            mpvLib?.setPropertyBoolean("sub-visibility", !active)
        }
    }

    fun setControlsVisible(visible: Boolean) {
        controlsVisibleHint = visible
    }

    fun addExternalSubtitle(uriString: String, selectNow: Boolean = true) {
        if (isReleased || uriString.isBlank()) return
        callQueue.post("subAdd") {
            val mpv = mpvLib ?: return@post
            val resolved = resolveSubtitlePathForMpv(uriString) ?: return@post
            val mode = if (selectNow) "select" else "auto"
            mpv.command(arrayOf("sub-add", resolved, mode))
            if (selectNow) {
                mpv.setPropertyBoolean("sub-visibility", !composeOverlayActive)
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
        callQueue.post("hwdec") {
            mpvLib?.setPropertyString("hwdec", hwdec)
        }
        _state.value = _state.value.copy(
            activeDecoderIsHardware = usingHardwareNow,
            fellBackToSoftware = false,
            errorMessage = null
        )
    }

    fun selectAudioTrack(id: Int) {
        if (isReleased) return
        selectedAudioTrackId = id
        selectedAudioTrackName = _state.value.audioTracks.firstOrNull { it.id == id }?.name
        pendingRestoreAudio = false
        appliedInitialAudioPref = true
        callQueue.post("selectAid") {
            mpvLib?.setPropertyString("aid", if (id >= 0) id.toString() else "no")
        }
    }

    fun selectSubtitleTrack(id: Int) {
        if (isReleased) return
        selectedSubtitleTrackId = id
        selectedSubtitleTrackName = _state.value.subtitleTracks.firstOrNull { it.id == id }?.name
        pendingRestoreSubtitle = false
        appliedInitialSubtitlePref = true
        callQueue.post("selectSid") {
            val mpv = mpvLib ?: return@post
            mpv.setPropertyString("sid", if (id >= 0) id.toString() else "no")
            if (id >= 0) {
                mpv.setPropertyBoolean("sub-visibility", !composeOverlayActive)
            }
        }
    }

    fun setSubtitleDelayMs(delayMs: Long) {
        if (isReleased) return
        val clamped = delayMs.coerceIn(Constants.AUDIO_DELAY_MIN_MS, Constants.AUDIO_DELAY_MAX_MS)
        subtitleStyle = subtitleStyle.copy(delayMs = clamped)
        callQueue.post("subDelay") {
            mpvLib?.setPropertyDouble("sub-delay", clamped / 1000.0)
        }
        _state.value = _state.value.copy(subtitleDelayMs = clamped)
    }

    fun setAudioDelayMs(delayMs: Long) {
        if (isReleased) return
        val clamped = delayMs.coerceIn(Constants.AUDIO_DELAY_MIN_MS, Constants.AUDIO_DELAY_MAX_MS)
        audioDelayMs = clamped
        callQueue.post("audioDelay") {
            mpvLib?.setPropertyDouble("audio-delay", clamped / 1000.0)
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
            mpvLib?.setPropertyString("audio-pitch-correction", if (enabled) "no" else "yes")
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
        callQueue.post("audioSpdif") {
            mpvLib?.setPropertyString(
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

        // 1. Hardware DSP Equalizer for Night Mode + IEM stereo voicing
        val eq = equalizer
        if (eq != null) {
            runCatching {
                val range = eq.bandLevelRange
                val minMb = range[0].toInt()
                val maxMb = range[1].toInt()
                val bandCount = eq.numberOfBands.toInt()
                val isoFreqs = intArrayOf(60, 170, 310, 600, 1000, 3000, 6000, 12000, 14000, 16000)
                if (mode == NightMode.OFF && iemMode == IemStereoMode.PURE_STEREO) {
                    eq.enabled = false
                } else {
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
                }
            }.onFailure {
                Log.w(TAG, "Equalizer update skipped: ${it.message}")
            }
        }

        // 2. LoudnessEnhancer for positive boost (capped safely at 0 dB in Bit-Perfect mode), fallback to mpv volume
        var enhancerApplied = false
        val enhancer = loudnessEnhancer
        if (enhancer != null) {
            runCatching {
                if (effectiveAmpDb > 0) {
                    enhancer.setTargetGain(effectiveAmpDb * 100)
                    enhancer.enabled = true
                    enhancerApplied = true
                } else {
                    enhancer.setTargetGain(0)
                    enhancer.enabled = false
                }
            }
        }

        val mpvVolume = when {
            effectiveAmpDb < 0 -> MpvOptionsBuilder.computeVolumePercentForDb(effectiveAmpDb, bitPerfectMode, allowVolumeBoost)
            effectiveAmpDb > 0 && !enhancerApplied -> MpvOptionsBuilder.computeMpvVolumeForAmpDb(effectiveAmpDb, bitPerfectMode, allowVolumeBoost)
            else -> 100
        }
        callQueue.post("setVolume") {
            mpvLib?.setPropertyInt("volume", mpvVolume)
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
            val mpv = mpvLib ?: return@post
            props.forEach { (k, v) -> mpv.setPropertyString(k, v) }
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
        callQueue.post("pause") {
            mpvLib?.setPropertyBoolean("pause", true)
        }
        _state.value = _state.value.copy(isPlaying = false)
    }

    fun play() {
        if (isReleased) return
        callQueue.post("play") {
            mpvLib?.setPropertyBoolean("pause", false)
        }
        _state.value = _state.value.copy(isPlaying = true, hasEnded = false)
    }

    fun seekTo(positionMs: Long) {
        if (isReleased) return
        val duration = _state.value.durationMs
        val clamped = if (duration > 0L) positionMs.coerceIn(0L, duration) else positionMs.coerceAtLeast(0L)
        lastKnownPositionMs = clamped
        callQueue.post("seek") {
            mpvLib?.command(arrayOf("seek", String.format(java.util.Locale.US, "%.3f", clamped / 1000.0), "absolute"))
        }
        _state.value = _state.value.copy(positionMs = clamped)
    }

    fun seekRelative(deltaMs: Long) {
        if (isReleased) return
        seekTo(lastKnownPositionMs + deltaMs)
    }

    fun readMediaInfo(request: PlaybackRequest, torrentStats: TorrentStats): PlaybackMediaInfo {
        val videoBitrateBps = callQueue.read("video-bitrate", 250L) { mpvLib?.getPropertyDouble("video-bitrate")?.toInt() } ?: 0
        val audioBitrateBps = callQueue.read("audio-bitrate", 250L) { mpvLib?.getPropertyDouble("audio-bitrate")?.toInt() } ?: 0
        val droppedFrames = callQueue.read("frame-drop-count", 250L) { mpvLib?.getPropertyInt("frame-drop-count") } ?: 0
        val inputBitrateBps = (videoBitrateBps + audioBitrateBps).coerceAtLeast(0)
        val snap = lastVideoSnapshot
        val width = _state.value.videoWidth.takeIf { it > 0 } ?: snap.width
        val height = _state.value.videoHeight.takeIf { it > 0 } ?: snap.height
        val fps = _state.value.videoFps.takeIf { it > 0f } ?: snap.fps
        val sizeStr = if (request.stream.sizeBytes > 0L) FormatUtils.formatBytes(request.stream.sizeBytes) else "—"
        val decLabel = buildString {
            append(if (_state.value.activeDecoderIsHardware) "Hardware (MediaCodec)" else "Software (FFmpeg/mpv)")
            if (_state.value.fellBackToSoftware) append(" · auto-fallback")
            append(" · gpu-next")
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

    override fun eventProperty(property: String) {}

    override fun event(eventId: Int) {
        mainHandler.post {
            if (isReleased) return@post
            when (eventId) {
                MpvEvent.MPV_EVENT_START_FILE -> {
                    sawFileLoaded = false
                    sawEofReached = false
                }
                MpvEvent.MPV_EVENT_FILE_LOADED -> {
                    sawFileLoaded = true
                    _state.value = _state.value.copy(isBuffering = false, errorMessage = null)
                    val pendingSubs = pendingExternalSubtitlesToAdd
                    pendingExternalSubtitlesToAdd = emptyList()
                    pendingSubs.forEach { sub ->
                        if (addedExternalSubtitleKeys.add(sub.url)) {
                            addExternalSubtitle(sub.url, selectNow = false)
                        }
                    }
                    applyScaleModeNow()
                }
                MpvEvent.MPV_EVENT_END_FILE -> {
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
                MpvEvent.MPV_EVENT_VIDEO_RECONFIG -> applyScaleModeNow()
                MpvEvent.MPV_EVENT_PLAYBACK_RESTART -> {
                    _state.value = _state.value.copy(isBuffering = false)
                }
                else -> Unit
            }
        }
    }

    override fun eventProperty(property: String, value: Boolean) {
        mainHandler.post {
            if (isReleased) return@post
            when (property) {
                "pause" -> _state.value = _state.value.copy(isPlaying = !value)
                "paused-for-cache" -> _state.value = _state.value.copy(isBuffering = value)
                "eof-reached" -> if (value) {
                    sawEofReached = true
                    _state.value = _state.value.copy(isPlaying = false, hasEnded = true)
                }
            }
        }
    }

    override fun eventProperty(property: String, value: Long) {
        mainHandler.post {
            if (isReleased) return@post
            when (property) {
                "cache-buffering-state" -> _state.value = _state.value.copy(bufferingPercent = value.toFloat().coerceIn(0f, 100f))
                "video-params/w" -> {
                    val w = value.toInt()
                    if (w > 0 && w != _state.value.videoWidth) {
                        _state.value = _state.value.copy(videoWidth = w, visibleWidth = w)
                        applyScaleModeNow()
                    }
                }
                "video-params/h" -> {
                    val h = value.toInt()
                    if (h > 0 && h != _state.value.videoHeight) {
                        _state.value = _state.value.copy(videoHeight = h, visibleHeight = h)
                        applyScaleModeNow()
                    }
                }
            }
        }
    }

    override fun eventProperty(property: String, value: Double) {
        mainHandler.post {
            if (isReleased) return@post
            when (property) {
                "time-pos" -> {
                    val posMs = (value * 1000.0).toLong().coerceAtLeast(0L)
                    lastKnownPositionMs = posMs
                    val now = SystemClock.elapsedRealtime()
                    val minInterval = if (controlsVisibleHint) 250L else 500L
                    if (now - lastPositionEmitElapsedMs >= minInterval) {
                        lastPositionEmitElapsedMs = now
                        _state.value = _state.value.copy(positionMs = posMs)
                    }
                }
                "duration" -> {
                    val durMs = (value * 1000.0).toLong().coerceAtLeast(0L)
                    if (durMs > 0L && durMs != _state.value.durationMs) {
                        _state.value = _state.value.copy(durationMs = durMs)
                    }
                }
                "video-params/sig-peak" -> {
                    lastSigPeak = value
                    updateHdrFromVideoParams()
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
            if (isReleased) return@post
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
        mainHandler.removeCallbacksAndMessages(null)
        abandonAudioFocus()
        releaseAudioEffects()
        currentSurface = null
        val instance = mpvLib
        mpvLib = null
        if (instance != null) {
            runCatching { instance.removeObserver(this) }
            callQueue.close {
                if (isSurfaceAttachedOnMpvThread) {
                    runCatching { instance.detachSurface() }
                    isSurfaceAttachedOnMpvThread = false
                }
                runCatching { instance.destroy() }
            }
        } else {
            callQueue.close {}
        }
    }
}
