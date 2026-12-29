package com.aritraflix.app.engine.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.aritraflix.app.core.Constants
import com.aritraflix.app.core.FormatUtils
import com.aritraflix.app.domain.model.AudioDecoderMode
import com.aritraflix.app.domain.model.DecoderMode
import com.aritraflix.app.domain.model.NightMode
import com.aritraflix.app.domain.model.PlaybackLanguageOptions
import com.aritraflix.app.domain.model.PlaybackMediaInfo
import com.aritraflix.app.domain.model.PlaybackRequest
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.domain.model.SubtitleTrack
import com.aritraflix.app.domain.model.TorrentStats
import com.aritraflix.app.domain.model.VideoScaleMode
import android.view.Surface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.interfaces.IVLCVout
import org.videolan.libvlc.util.VLCVideoLayout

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
 * Lifecycle-safe, crash-resilient wrapper around [LibVLC], [MediaPlayer], and either
 * an OpenGL ES 3.0 [Surface] (`SurfaceTexture`) or fallback [VLCVideoLayout].
 */
class VlcPlayerController(
    private val context: Context,
    private var subtitleStyle: SubtitleStyle,
    initialNightMode: NightMode = NightMode.OFF,
    initialAmplificationDb: Int = 0,
    initialVideoScaleMode: VideoScaleMode = VideoScaleMode.AUTO,
    private val videoBufferSizeMb: Int = 50,
    private val audioPassthrough: Boolean = false,
    private val audioDecoderMode: AudioDecoderMode = AudioDecoderMode.AUTO,
    private val preferredAudioLanguage: String = "auto",
    private val preferredSubtitleLanguage: String = "en",
    initialIemStereoMode: com.aritraflix.app.domain.model.IemStereoMode = com.aritraflix.app.domain.model.IemStereoMode.PURE_STEREO,
    initialBitPerfectMode: Boolean = true,
    initialAllowVolumeBoost: Boolean = false
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var libVlc: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null
    private var attachedLayout: VLCVideoLayout? = null
    private var layoutChangeListener: android.view.View.OnLayoutChangeListener? = null
    private var attachedSurface: Surface? = null
    private var attachedSurfaceWidth: Int = 0
    private var attachedSurfaceHeight: Int = 0
    private var isLoopbackInstance: Boolean = false
    private var mediaTitleHint: String? = null
    private var onVideoLayoutCallback: ((visibleW: Int, visibleH: Int, sarNum: Int, sarDen: Int, fps: Float) -> Unit)? = null

    private val videoLayoutListener = IVLCVout.OnNewVideoLayoutListener { _, width, height, visibleWidth, visibleHeight, sarNum, sarDen ->
        val vw = if (visibleWidth > 0) visibleWidth else width
        val vh = if (visibleHeight > 0) visibleHeight else height
        val sNum = if (sarNum > 0) sarNum else 1
        val sDen = if (sarDen > 0) sarDen else 1
        mainHandler.post {
            val vt = runCatching { mediaPlayer?.currentVideoTrack }.getOrNull()
            val fps = if (vt != null && vt.frameRateNum > 0 && vt.frameRateDen > 0) {
                vt.frameRateNum.toFloat() / vt.frameRateDen.toFloat()
            } else {
                _state.value.videoFps
            }
            val isHdr = VlcOptionsBuilder.isHdrStreamMetadata(
                codec = vt?.codec,
                profileOrTitle = listOfNotNull(vt?.description, mediaTitleHint).joinToString(" "),
                colorTransferHint = vt?.profile?.toString()
            )
            _state.value = _state.value.copy(
                videoWidth = if (width > 0) width else _state.value.videoWidth,
                videoHeight = if (height > 0) height else _state.value.videoHeight,
                visibleWidth = if (vw > 0) vw else _state.value.visibleWidth,
                visibleHeight = if (vh > 0) vh else _state.value.visibleHeight,
                sarNum = sNum,
                sarDen = sDen,
                videoFps = fps,
                isHdrContent = isHdr || _state.value.isHdrContent
            )
            onVideoLayoutCallback?.invoke(vw, vh, sNum, sDen, fps)
        }
    }

    private var currentUrl: String? = null
    private var currentHeaders: Map<String, String> = emptyMap()
    private var lastExternalSubtitles: List<SubtitleTrack> = emptyList()
    private var currentDecoderMode: DecoderMode = DecoderMode.AUTO
    private var pendingSeekMs: Long = 0L
    private var lastKnownPositionMs: Long = 0L
    private var pendingSeekAttempts: Int = 0
    private var shouldPauseAfterReload: Boolean = false
    private var selectedAudioTrackId: Int? = null
    private var selectedAudioTrackName: String? = null
    private var selectedSubtitleTrackId: Int? = null
    private var selectedSubtitleTrackName: String? = null
    private var pendingRestoreAudio: Boolean = false
    private var pendingRestoreSubtitle: Boolean = false
    private var appliedInitialAudioPref: Boolean = false
    private var appliedInitialSubtitlePref: Boolean = false
    private val addedExternalSubtitleUris = LinkedHashSet<String>()
    private var hasAttemptedAutoSwFallback: Boolean = false
    private var usingHardwareNow: Boolean = true

    private var audioDelayMs: Long = 0L
    private var audioAmplificationDb: Int = initialAmplificationDb.coerceIn(Constants.AUDIO_AMP_MIN_DB, Constants.AUDIO_AMP_MAX_DB)
    private var nightMode: NightMode = initialNightMode
    private var videoScaleMode: VideoScaleMode = initialVideoScaleMode
    private var iemStereoMode: com.aritraflix.app.domain.model.IemStereoMode = initialIemStereoMode
    private var bitPerfectMode: Boolean = initialBitPerfectMode
    private var allowVolumeBoost: Boolean = initialAllowVolumeBoost
    private var activePassthroughEffective: Boolean = audioPassthrough
    private var playbackSpeed: Float = 1.0f

    @Volatile
    private var isReleased: Boolean = false

    @Volatile
    private var composeOverlayActive: Boolean = false

    @Volatile
    private var controlsVisibleHint: Boolean = true

    @Volatile
    private var lastPositionEmitElapsedMs: Long = 0L

    private val _state = MutableStateFlow(
        PlayerRuntimeState(
            subtitleDelayMs = subtitleStyle.delayMs,
            audioAmplificationDb = audioAmplificationDb,
            nightMode = nightMode,
            videoScaleMode = videoScaleMode
        )
    )
    val state: StateFlow<PlayerRuntimeState> = _state.asStateFlow()

    fun attachAndPrepare(
        layout: VLCVideoLayout,
        url: String,
        headers: Map<String, String>,
        decoderMode: DecoderMode,
        startPositionMs: Long,
        externalSubtitles: List<SubtitleTrack>,
        initialAudioTrackId: Int? = null,
        initialAudioTrackName: String? = null,
        initialSubtitleTrackId: Int? = null,
        initialSubtitleTrackName: String? = null,
        initialAudioDelayMs: Long = 0L
    ) {
        if (url.isBlank()) {
            _state.value = _state.value.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = "Invalid playback URL."
            )
            return
        }
        isReleased = false
        attachedSurface = null
        attachedLayout = layout
        currentUrl = url
        currentHeaders = headers
        lastExternalSubtitles = externalSubtitles
        currentDecoderMode = decoderMode
        pendingSeekMs = startPositionMs.coerceAtLeast(0L)
        lastKnownPositionMs = pendingSeekMs
        pendingSeekAttempts = if (pendingSeekMs > 1_000L) 8 else 0
        shouldPauseAfterReload = false
        selectedAudioTrackId = initialAudioTrackId
        selectedAudioTrackName = initialAudioTrackName
        selectedSubtitleTrackId = initialSubtitleTrackId
        selectedSubtitleTrackName = initialSubtitleTrackName
        pendingRestoreAudio = initialAudioTrackId != null || !initialAudioTrackName.isNullOrBlank()
        pendingRestoreSubtitle = initialSubtitleTrackId != null || !initialSubtitleTrackName.isNullOrBlank()
        appliedInitialAudioPref = pendingRestoreAudio
        appliedInitialSubtitlePref = pendingRestoreSubtitle
        audioDelayMs = initialAudioDelayMs.coerceIn(Constants.AUDIO_DELAY_MIN_MS, Constants.AUDIO_DELAY_MAX_MS)
        addedExternalSubtitleUris.clear()
        hasAttemptedAutoSwFallback = false
        usingHardwareNow = decoderMode != DecoderMode.SOFTWARE

        val wantsLoopback = VlcOptionsBuilder.isLoopbackUrl(url)
        try {
            if (libVlc != null && isLoopbackInstance != wantsLoopback) {
                releaseInternal(markReleased = false)
                attachedLayout = layout
            }
            initPlayerIfNeeded(wantsLoopback)
            attachViewsSafely(layout)
            loadMedia(url, headers, decoderMode, usingHardwareNow, pendingSeekMs, externalSubtitles)
        } catch (t: Throwable) {
            _state.value = _state.value.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = "Failed to initialize LibVLC player: ${t.message ?: "unexpected error"}"
            )
        }
    }

    private fun attachViewsSafely(layout: VLCVideoLayout) {
        val mp = mediaPlayer ?: return
        val textureOk = runCatching {
            mp.attachViews(layout, null, true, true)
            true
        }.getOrDefault(false)
        if (!textureOk) {
            // Fall back to SurfaceView attachment if TextureView/EGL fails on this device
            runCatching { mp.attachViews(layout, null, true, false) }
        }
        if (layout.width > 0 && layout.height > 0) {
            runCatching { mp.vlcVout.setWindowSize(layout.width, layout.height) }
        }
        layoutChangeListener?.let { old -> runCatching { layout.removeOnLayoutChangeListener(old) } }
        val listener = android.view.View.OnLayoutChangeListener { _, l, t, r, b, oldL, oldT, oldR, oldB ->
            val w = r - l
            val h = b - t
            val oldW = oldR - oldL
            val oldH = oldB - oldT
            if (w > 0 && h > 0 && (w != oldW || h != oldH) && !isReleased) {
                runCatching { mediaPlayer?.vlcVout?.setWindowSize(w, h) }
            }
        }
        layout.addOnLayoutChangeListener(listener)
        layoutChangeListener = listener
    }

    fun setOnVideoLayoutCallback(
        callback: ((visibleW: Int, visibleH: Int, sarNum: Int, sarDen: Int, fps: Float) -> Unit)?
    ) {
        onVideoLayoutCallback = callback
    }

    fun setMediaTitleHint(titleHint: String?) {
        mediaTitleHint = titleHint
        if (!titleHint.isNullOrBlank() && VlcOptionsBuilder.isHdrStreamMetadata(null, titleHint, null)) {
            _state.value = _state.value.copy(isHdrContent = true)
        }
    }

    /**
     * Attaches LibVLC directly to an OpenGL ES 3.0 `Surface` (`SurfaceTexture`) so real-time
     * GLSL fragment shaders, HDR tone-mapping, and vertex-shader aspect scaling run cleanly
     * without affecting Compose subtitle overlays layered above the GL view.
     */
    fun attachAndPrepareWithSurface(
        surface: Surface,
        width: Int,
        height: Int,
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
        if (url.isBlank()) {
            _state.value = _state.value.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = "Invalid playback URL."
            )
            return
        }
        if (attachedSurface === surface && currentUrl == url && mediaPlayer != null && !isReleased) {
            updateSurfaceSize(width, height)
            return
        }
        isReleased = false
        attachedLayout = null
        attachedSurface = surface
        attachedSurfaceWidth = width.coerceAtLeast(1)
        attachedSurfaceHeight = height.coerceAtLeast(1)
        mediaTitleHint = titleHint
        currentUrl = url
        currentHeaders = headers
        lastExternalSubtitles = externalSubtitles
        currentDecoderMode = decoderMode
        pendingSeekMs = startPositionMs.coerceAtLeast(0L)
        lastKnownPositionMs = pendingSeekMs
        pendingSeekAttempts = if (pendingSeekMs > 1_000L) 8 else 0
        shouldPauseAfterReload = false
        selectedAudioTrackId = initialAudioTrackId
        selectedAudioTrackName = initialAudioTrackName
        selectedSubtitleTrackId = initialSubtitleTrackId
        selectedSubtitleTrackName = initialSubtitleTrackName
        pendingRestoreAudio = initialAudioTrackId != null || !initialAudioTrackName.isNullOrBlank()
        pendingRestoreSubtitle = initialSubtitleTrackId != null || !initialSubtitleTrackName.isNullOrBlank()
        appliedInitialAudioPref = pendingRestoreAudio
        appliedInitialSubtitlePref = pendingRestoreSubtitle
        audioDelayMs = initialAudioDelayMs.coerceIn(Constants.AUDIO_DELAY_MIN_MS, Constants.AUDIO_DELAY_MAX_MS)
        addedExternalSubtitleUris.clear()
        hasAttemptedAutoSwFallback = false
        usingHardwareNow = decoderMode != DecoderMode.SOFTWARE

        val hdrFromHint = VlcOptionsBuilder.isHdrStreamMetadata(null, listOfNotNull(titleHint, url).joinToString(" "), null)
        if (hdrFromHint) {
            _state.value = _state.value.copy(isHdrContent = true)
        }

        val wantsLoopback = VlcOptionsBuilder.isLoopbackUrl(url)
        try {
            if (libVlc != null && isLoopbackInstance != wantsLoopback) {
                releaseInternal(markReleased = false)
                attachedSurface = surface
                attachedSurfaceWidth = width.coerceAtLeast(1)
                attachedSurfaceHeight = height.coerceAtLeast(1)
            }
            initPlayerIfNeeded(wantsLoopback)
            bindVoutToSurface(surface, attachedSurfaceWidth, attachedSurfaceHeight)
            loadMedia(url, headers, decoderMode, usingHardwareNow, pendingSeekMs, externalSubtitles)
        } catch (t: Throwable) {
            _state.value = _state.value.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = "Failed to initialize LibVLC GL player: ${t.message ?: "unexpected error"}"
            )
        }
    }

    private fun bindVoutToSurface(surface: Surface, width: Int, height: Int) {
        if (!surface.isValid) return
        val vout = mediaPlayer?.vlcVout ?: return
        runCatching {
            if (vout.areViewsAttached()) vout.detachViews()
            vout.setVideoSurface(surface, null)
            vout.setWindowSize(width.coerceAtLeast(1), height.coerceAtLeast(1))
            vout.attachViews(videoLayoutListener)
        }
    }

    fun updateSurfaceSize(width: Int, height: Int) {
        if (isReleased) return
        attachedSurfaceWidth = width.coerceAtLeast(1)
        attachedSurfaceHeight = height.coerceAtLeast(1)
        val vout = mediaPlayer?.vlcVout ?: return
        if (attachedSurface != null) {
            runCatching {
                vout.setWindowSize(attachedSurfaceWidth, attachedSurfaceHeight)
            }
        }
    }

    fun detachSurface() {
        attachedSurface = null
        runCatching {
            val vout = mediaPlayer?.vlcVout
            if (vout != null && vout.areViewsAttached()) {
                vout.detachViews()
            }
        }
    }

    private fun captureResumePositionMs(): Long {
        val mpTime = runCatching { mediaPlayer?.time ?: -1L }.getOrDefault(-1L)
        return when {
            mpTime > 1_000L -> mpTime
            lastKnownPositionMs > 1_000L -> lastKnownPositionMs
            pendingSeekMs > 1_000L -> pendingSeekMs
            mpTime > 0L -> mpTime
            else -> lastKnownPositionMs.coerceAtLeast(0L)
        }
    }

    private fun captureActiveTracksAndPauseState(): Pair<Long, Boolean> {
        val mp = mediaPlayer
        val resumeAt = captureResumePositionMs()
        val wasPlaying = if (mp != null) {
            runCatching { mp.isPlaying }.getOrDefault(_state.value.isPlaying)
        } else {
            _state.value.isPlaying
        }
        // Snapshot the currently active audio/subtitle tracks even if the user didn't manually click them yet
        if (mp != null) {
            runCatching {
                val curAudio = mp.audioTrack
                if (selectedAudioTrackId == null && curAudio >= 0) {
                    selectedAudioTrackId = curAudio
                    selectedAudioTrackName = mp.audioTracks?.firstOrNull { it.id == curAudio }?.name
                }
                val curSub = mp.spuTrack
                if (selectedSubtitleTrackId == null && curSub >= -1 && _state.value.subtitleTracks.isNotEmpty()) {
                    selectedSubtitleTrackId = curSub
                    selectedSubtitleTrackName = mp.spuTracks?.firstOrNull { it.id == curSub }?.name
                }
            }
        }
        pendingRestoreAudio = selectedAudioTrackId != null
        pendingRestoreSubtitle = selectedSubtitleTrackId != null
        shouldPauseAfterReload = !wasPlaying && resumeAt > 0L
        pendingSeekAttempts = if (resumeAt > 1_000L) 10 else 0
        lastKnownPositionMs = resumeAt
        return resumeAt to wasPlaying
    }

    fun updateSubtitleStyle(newStyle: SubtitleStyle, reloadStream: Boolean = false) {
        if (isReleased) return
        val needsRecreate =
            newStyle.fontSizeSp != subtitleStyle.fontSizeSp ||
                newStyle.fontColorHex != subtitleStyle.fontColorHex ||
                newStyle.fontFamily != subtitleStyle.fontFamily ||
                newStyle.isBold != subtitleStyle.isBold ||
                newStyle.verticalOffsetPx != subtitleStyle.verticalOffsetPx ||
                newStyle.outlineThickness != subtitleStyle.outlineThickness
        val prevDelay = subtitleStyle.delayMs
        subtitleStyle = newStyle

        if (newStyle.delayMs != prevDelay) {
            runCatching { mediaPlayer?.setSpuDelay(newStyle.delayMs * 1000L) }
            _state.value = _state.value.copy(subtitleDelayMs = newStyle.delayMs)
        }

        if (needsRecreate && reloadStream && currentUrl != null) {
            val (resumeAt, _) = captureActiveTracksAndPauseState()
            val layout = attachedLayout
            val surface = attachedSurface
            val surfW = attachedSurfaceWidth
            val surfH = attachedSurfaceHeight
            val savedUrl = currentUrl ?: return
            val savedHeaders = currentHeaders
            val savedSubs = lastExternalSubtitles
            val savedMode = currentDecoderMode
            val savedHw = usingHardwareNow

            releaseInternal(markReleased = false)
            attachedLayout = layout
            attachedSurface = surface
            attachedSurfaceWidth = surfW
            attachedSurfaceHeight = surfH
            try {
                initPlayerIfNeeded(VlcOptionsBuilder.isLoopbackUrl(savedUrl))
                if (surface != null && surface.isValid) {
                    bindVoutToSurface(surface, surfW.coerceAtLeast(1), surfH.coerceAtLeast(1))
                } else {
                    layout?.let { attachViewsSafely(it) }
                }
                loadMedia(savedUrl, savedHeaders, savedMode, savedHw, resumeAt, savedSubs)
            } catch (t: Throwable) {
                _state.value = _state.value.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "Could not apply subtitle style: ${t.message ?: "error"}"
                )
            }
        }
    }

    fun switchDecoderMode(mode: DecoderMode) {
        if (isReleased) return
        if (currentDecoderMode == mode && currentUrl != null && _state.value.errorMessage == null) return
        val (resumeAt, _) = captureActiveTracksAndPauseState()
        currentDecoderMode = mode
        hasAttemptedAutoSwFallback = false
        usingHardwareNow = mode != DecoderMode.SOFTWARE
        val url = currentUrl ?: return
        loadMedia(url, currentHeaders, mode, usingHardwareNow, resumeAt, lastExternalSubtitles)
    }

    private fun tryApplyPendingSeek(activeMp: MediaPlayer, currentTimeHintMs: Long = -1L) {
        val target = pendingSeekMs
        if (target <= 1_000L) {
            if (shouldPauseAfterReload) {
                shouldPauseAfterReload = false
                runCatching { if (activeMp.isPlaying) activeMp.pause() }
            }
            return
        }
        val current = if (currentTimeHintMs >= 0L) currentTimeHintMs else runCatching { activeMp.time }.getOrDefault(-1L)
        if (current >= 0L && kotlin.math.abs(current - target) <= 8_000L) {
            // Seek landed cleanly
            pendingSeekMs = 0L
            pendingSeekAttempts = 0
            lastKnownPositionMs = current
            if (shouldPauseAfterReload) {
                shouldPauseAfterReload = false
                runCatching { if (activeMp.isPlaying) activeMp.pause() }
            }
            return
        }
        if (pendingSeekAttempts > 0 && runCatching { activeMp.isSeekable }.getOrDefault(false)) {
            pendingSeekAttempts -= 1
            runCatching {
                activeMp.time = target
                _state.value = _state.value.copy(positionMs = target)
            }
            mainHandler.postDelayed({
                if (!isReleased) {
                    mediaPlayer?.let { tryApplyPendingSeek(it) }
                }
            }, 350L)
        } else if (pendingSeekAttempts <= 0) {
            pendingSeekMs = 0L
            if (shouldPauseAfterReload) {
                shouldPauseAfterReload = false
                runCatching { if (activeMp.isPlaying) activeMp.pause() }
            }
        }
    }

    private fun restorePreferredTracksLocked(mp: MediaPlayer) {
        if (pendingRestoreAudio) {
            val wantedId = selectedAudioTrackId
            val wantedName = selectedAudioTrackName
            val tracks = runCatching { mp.audioTracks }.getOrNull()
            if (!tracks.isNullOrEmpty() && (wantedId != null || !wantedName.isNullOrBlank())) {
                val match = (wantedId?.let { id -> tracks.firstOrNull { it.id == id } })
                    ?: wantedName?.let { name -> tracks.firstOrNull { it.name == name } }
                    ?: wantedName?.let { name -> tracks.firstOrNull { it.id >= 0 && it.name.contains(name, ignoreCase = true) } }
                if (match != null) {
                    if (runCatching { mp.audioTrack }.getOrNull() != match.id) {
                        runCatching { mp.setAudioTrack(match.id) }
                    }
                    selectedAudioTrackId = match.id
                    selectedAudioTrackName = match.name
                    pendingRestoreAudio = false
                }
            }
        } else if (!appliedInitialAudioPref && preferredAudioLanguage != "auto") {
            val tracks = runCatching { mp.audioTracks }.getOrNull()
            if (!tracks.isNullOrEmpty()) {
                val match = tracks.firstOrNull {
                    it.id >= 0 && PlaybackLanguageOptions.matchesLanguage(it.name, preferredAudioLanguage)
                }
                if (match != null) {
                    if (runCatching { mp.audioTrack }.getOrNull() != match.id) {
                        runCatching { mp.setAudioTrack(match.id) }
                    }
                    selectedAudioTrackId = match.id
                    selectedAudioTrackName = match.name
                    appliedInitialAudioPref = true
                }
            }
        }
        if (composeOverlayActive) {
            if (runCatching { mp.spuTrack }.getOrNull() != -1) {
                runCatching { mp.setSpuTrack(-1) }
            }
            pendingRestoreSubtitle = false
            appliedInitialSubtitlePref = true
        } else if (pendingRestoreSubtitle) {
            val wantedId = selectedSubtitleTrackId
            val wantedName = selectedSubtitleTrackName
            if (wantedId == -1) {
                runCatching { mp.setSpuTrack(-1) }
                pendingRestoreSubtitle = false
            } else if (wantedId != null || !wantedName.isNullOrBlank()) {
                val tracks = runCatching { mp.spuTracks }.getOrNull()
                if (!tracks.isNullOrEmpty()) {
                    val match = (wantedId?.let { id -> tracks.firstOrNull { it.id == id } })
                        ?: wantedName?.let { name -> tracks.firstOrNull { it.name == name } }
                        ?: wantedName?.let { name -> tracks.firstOrNull { it.id >= 0 && it.name.contains(name, ignoreCase = true) } }
                    if (match != null) {
                        if (runCatching { mp.spuTrack }.getOrNull() != match.id) {
                            runCatching { mp.setSpuTrack(match.id) }
                        }
                        selectedSubtitleTrackId = match.id
                        selectedSubtitleTrackName = match.name
                        pendingRestoreSubtitle = false
                    }
                }
            }
        } else if (!appliedInitialSubtitlePref && preferredSubtitleLanguage != "auto") {
            if (preferredSubtitleLanguage == "off") {
                runCatching { mp.setSpuTrack(-1) }
                selectedSubtitleTrackId = -1
                appliedInitialSubtitlePref = true
            } else {
                val tracks = runCatching { mp.spuTracks }.getOrNull()
                if (!tracks.isNullOrEmpty()) {
                    val match = tracks.firstOrNull {
                        it.id >= 0 && PlaybackLanguageOptions.matchesLanguage(it.name, preferredSubtitleLanguage)
                    }
                    if (match != null) {
                        if (runCatching { mp.spuTrack }.getOrNull() != match.id) {
                            runCatching { mp.setSpuTrack(match.id) }
                        }
                        selectedSubtitleTrackId = match.id
                        selectedSubtitleTrackName = match.name
                        appliedInitialSubtitlePref = true
                    }
                }
            }
        }
    }

    private fun initPlayerIfNeeded(loopback: Boolean) {
        if (mediaPlayer != null && libVlc != null) return
        isLoopbackInstance = loopback
        val netCacheMs = VlcOptionsBuilder.resolveNetworkCachingMs(videoBufferSizeMb, loopback)
        val fileCacheMs = VlcOptionsBuilder.resolveFileCachingMs(videoBufferSizeMb, loopback)
        val liveCacheMs = if (loopback) Constants.LOOPBACK_NETWORK_CACHING_MS else 1000
        val coreOptions = VlcOptionsBuilder.buildCoreLibVlcOptions(
            isLoopbackStream = loopback,
            networkCachingMs = netCacheMs,
            fileCachingMs = fileCacheMs,
            liveCachingMs = liveCacheMs,
            enableTimeStretch = kotlin.math.abs(playbackSpeed - 1.0f) >= 0.01f || !bitPerfectMode
        )
        val primaryOptions = VlcOptionsBuilder.buildLibVlcOptions(
            subtitleStyle = subtitleStyle,
            isLoopbackStream = loopback,
            networkCachingMs = netCacheMs,
            fileCachingMs = fileCacheMs,
            audioPassthrough = activePassthroughEffective,
            audioDecoderMode = audioDecoderMode,
            bitPerfectMode = bitPerfectMode,
            playbackSpeed = playbackSpeed
        )
        val vlc = SafeLibVlcFactory.create(
            context = context.applicationContext,
            primaryOptions = primaryOptions,
            coreOptions = coreOptions
        ).libVlc
        val mp = MediaPlayer(vlc)
        mp.setEventListener { event ->
            if (isReleased) return@setEventListener
            when (event.type) {
                MediaPlayer.Event.Opening -> {
                    _state.value = _state.value.copy(isBuffering = true, errorMessage = null, hasEnded = false)
                }
                MediaPlayer.Event.Buffering -> {
                    val pct = event.buffering
                    _state.value = _state.value.copy(
                        isBuffering = pct < 100f,
                        bufferingPercent = pct
                    )
                }
                MediaPlayer.Event.SeekableChanged -> {
                    if (event.seekable && pendingSeekMs > 1_000L) {
                        mainHandler.post {
                            if (!isReleased) mediaPlayer?.let { tryApplyPendingSeek(it) }
                        }
                    }
                }
                MediaPlayer.Event.Playing -> {
                    mainHandler.post {
                        if (isReleased) return@post
                        val activeMp = mediaPlayer ?: return@post
                        runCatching {
                            activeMp.setSpuDelay(subtitleStyle.delayMs * 1000L)
                            activeMp.setAudioDelay(audioDelayMs * 1000L)
                        }
                        if (addedExternalSubtitleUris.isNotEmpty()) {
                            addedExternalSubtitleUris.toList().forEachIndexed { idx, uri ->
                                val isLast = idx == addedExternalSubtitleUris.size - 1
                                runCatching {
                                    activeMp.addSlave(
                                        IMedia.Slave.Type.Subtitle,
                                        Uri.parse(uri),
                                        isLast && !composeOverlayActive && selectedSubtitleTrackId != -1
                                    )
                                }
                            }
                        }
                        tryApplyPendingSeek(activeMp)
                        applyAudioProcessingLocked(activeMp)
                        updateVideoMetadataLocked(activeMp)
                        refreshTracks()
                        // Schedule a secondary track restore pass for MKV/HTTP streams that emit audio tracks shortly after Playing
                        mainHandler.postDelayed({
                            if (!isReleased) {
                                mediaPlayer?.let {
                                    restorePreferredTracksLocked(it)
                                    refreshTracks()
                                }
                            }
                        }, 450L)
                        _state.value = _state.value.copy(
                            isPlaying = !shouldPauseAfterReload,
                            isBuffering = false,
                            activeDecoderIsHardware = usingHardwareNow,
                            errorMessage = null
                        )
                    }
                }
                MediaPlayer.Event.Paused -> {
                    val cur = runCatching { mp.time }.getOrDefault(-1L)
                    if (cur > 0L && pendingSeekMs <= 1_000L) {
                        lastKnownPositionMs = cur
                    }
                    _state.value = _state.value.copy(isPlaying = false)
                }
                MediaPlayer.Event.TimeChanged -> {
                    val timeMs = event.timeChanged.coerceAtLeast(0L)
                    val len = runCatching { mp.length }.getOrDefault(0L)
                    val resolvedLen = len.coerceAtLeast(_state.value.durationMs)
                    if (pendingSeekMs > 1_000L) {
                        mainHandler.post {
                            if (!isReleased) mediaPlayer?.let { tryApplyPendingSeek(it, timeMs) }
                        }
                    } else if (timeMs > 0L) {
                        lastKnownPositionMs = timeMs
                    }
                    val nowElapsed = android.os.SystemClock.elapsedRealtime()
                    val minIntervalMs = if (controlsVisibleHint || composeOverlayActive) 250L else 500L
                    if (nowElapsed - lastPositionEmitElapsedMs >= minIntervalMs ||
                        resolvedLen != _state.value.durationMs ||
                        pendingSeekMs > 1_000L
                    ) {
                        lastPositionEmitElapsedMs = nowElapsed
                        _state.value = _state.value.copy(
                            positionMs = if (pendingSeekMs > 1_000L) pendingSeekMs else timeMs,
                            durationMs = resolvedLen
                        )
                    }
                }
                MediaPlayer.Event.LengthChanged -> {
                    _state.value = _state.value.copy(durationMs = event.lengthChanged.coerceAtLeast(0L))
                }
                MediaPlayer.Event.Vout,
                MediaPlayer.Event.ESAdded,
                MediaPlayer.Event.ESDeleted,
                MediaPlayer.Event.ESSelected -> {
                    mainHandler.post {
                        if (!isReleased) {
                            mediaPlayer?.let {
                                restorePreferredTracksLocked(it)
                                updateVideoMetadataLocked(it)
                            }
                            refreshTracks()
                        }
                    }
                }
                MediaPlayer.Event.EndReached -> {
                    _state.value = _state.value.copy(isPlaying = false, isBuffering = false, hasEnded = true)
                }
                MediaPlayer.Event.EncounteredError -> {
                    mainHandler.post {
                        if (isReleased) return@post
                        val url = currentUrl
                        if (currentDecoderMode == DecoderMode.AUTO && usingHardwareNow && !hasAttemptedAutoSwFallback && url != null) {
                            hasAttemptedAutoSwFallback = true
                            usingHardwareNow = false
                            val (resumeAt, _) = captureActiveTracksAndPauseState()
                            _state.value = _state.value.copy(
                                isBuffering = true,
                                activeDecoderIsHardware = false,
                                fellBackToSoftware = true,
                                errorMessage = null
                            )
                            loadMedia(url, currentHeaders, DecoderMode.AUTO, false, resumeAt, lastExternalSubtitles)
                        } else {
                            _state.value = _state.value.copy(
                                isPlaying = false,
                                isBuffering = false,
                                errorMessage = "LibVLC could not decode this stream. Try switching to Software decoding."
                            )
                        }
                    }
                }
            }
        }
        libVlc = vlc
        mediaPlayer = mp
    }

    private fun loadMedia(
        url: String,
        headers: Map<String, String>,
        decoderMode: DecoderMode,
        useHw: Boolean,
        startPositionMs: Long,
        externalSubtitles: List<SubtitleTrack>
    ) {
        if (isReleased) return
        val vlc = libVlc ?: return
        val mp = mediaPlayer ?: return
        pendingSeekMs = startPositionMs.coerceAtLeast(0L)

        try {
            val uri = Uri.parse(url)
            val media = Media(vlc, uri)

            val hwEnabled = decoderMode == DecoderMode.HARDWARE || (decoderMode == DecoderMode.AUTO && useHw)
            media.setHWDecoderEnabled(hwEnabled, false)

            if (VlcOptionsBuilder.isLoopbackUrl(url)) {
                media.addOption(":network-caching=${Constants.LOOPBACK_NETWORK_CACHING_MS}")
                media.addOption(":file-caching=${Constants.LOOPBACK_FILE_CACHING_MS}")
            }

            headers.forEach { (k, v) ->
                when {
                    k.equals("user-agent", true) -> media.addOption(":http-user-agent=$v")
                    k.equals("referer", true) -> media.addOption(":http-referrer=$v")
                }
            }

            mp.media = media
            media.release()
            applyAudioProcessingLocked(mp)
            _state.value = _state.value.copy(
                isBuffering = true,
                activeDecoderIsHardware = useHw,
                errorMessage = null,
                hasEnded = false
            )
            mp.play()
        } catch (t: Throwable) {
            if (decoderMode == DecoderMode.AUTO && useHw && !hasAttemptedAutoSwFallback) {
                hasAttemptedAutoSwFallback = true
                usingHardwareNow = false
                _state.value = _state.value.copy(fellBackToSoftware = true, activeDecoderIsHardware = false)
                loadMedia(url, headers, DecoderMode.AUTO, false, startPositionMs, externalSubtitles)
            } else {
                _state.value = _state.value.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "Playback failed: ${t.message ?: "unsupported stream format"}"
                )
            }
        }
    }

    fun addExternalSubtitle(uriString: String, selectNow: Boolean = true) {
        if (isReleased) return
        val mp = mediaPlayer ?: return
        if (mp.isReleased) return
        addedExternalSubtitleUris.add(uriString)
        runCatching {
            mp.addSlave(IMedia.Slave.Type.Subtitle, Uri.parse(uriString), selectNow)
        }
        mainHandler.postDelayed({
            if (!isReleased) {
                refreshTracks()
                if (selectNow) {
                    val curSub = runCatching { mediaPlayer?.spuTrack }.getOrNull()
                    if (curSub != null && curSub >= 0) {
                        selectedSubtitleTrackId = curSub
                        selectedSubtitleTrackName = _state.value.subtitleTracks.firstOrNull { it.id == curSub }?.name
                    }
                }
            }
        }, 350L)
    }

    fun setComposeOverlayActive(active: Boolean) {
        composeOverlayActive = active
        if (!active || isReleased) return
        pendingRestoreSubtitle = false
        appliedInitialSubtitlePref = true
        selectedSubtitleTrackId = -1
        selectedSubtitleTrackName = null
        val mp = mediaPlayer?.takeIf { !it.isReleased } ?: return
        runCatching {
            if (mp.spuTrack != -1) {
                mp.setSpuTrack(-1)
            }
        }
        refreshTracks()
    }

    fun setControlsVisible(visible: Boolean) {
        controlsVisibleHint = visible
    }

    fun selectAudioTrack(id: Int) {
        if (isReleased) return
        val mp = mediaPlayer ?: return
        if (mp.isReleased) return
        val available = runCatching { mp.audioTracks?.toList().orEmpty() }.getOrDefault(emptyList())
        if (id != -1 && available.isNotEmpty() && available.none { it.id == id }) return
        selectedAudioTrackId = id
        selectedAudioTrackName = available.firstOrNull { it.id == id }?.name
            ?: _state.value.audioTracks.firstOrNull { it.id == id }?.name
        pendingRestoreAudio = false
        runCatching { mp.setAudioTrack(id) }
        refreshTracks()
    }

    fun selectSubtitleTrack(id: Int) {
        if (isReleased) return
        val mp = mediaPlayer ?: return
        if (mp.isReleased) return
        val available = runCatching { mp.spuTracks?.toList().orEmpty() }.getOrDefault(emptyList())
        if (id != -1 && available.isNotEmpty() && available.none { it.id == id }) return
        selectedSubtitleTrackId = id
        selectedSubtitleTrackName = available.firstOrNull { it.id == id }?.name
            ?: _state.value.subtitleTracks.firstOrNull { it.id == id }?.name
        pendingRestoreSubtitle = false
        runCatching { mp.setSpuTrack(id) }
        refreshTracks()
    }

    fun setSubtitleDelayMs(delayMs: Long) {
        if (isReleased) return
        val clamped = delayMs.coerceIn(Constants.AUDIO_DELAY_MIN_MS, Constants.AUDIO_DELAY_MAX_MS)
        subtitleStyle = subtitleStyle.copy(delayMs = clamped)
        runCatching { mediaPlayer?.setSpuDelay(clamped * 1000L) }
        _state.value = _state.value.copy(subtitleDelayMs = clamped)
    }

    fun setAudioDelayMs(delayMs: Long) {
        if (isReleased) return
        val clamped = delayMs.coerceIn(Constants.AUDIO_DELAY_MIN_MS, Constants.AUDIO_DELAY_MAX_MS)
        audioDelayMs = clamped
        runCatching { mediaPlayer?.setAudioDelay(clamped * 1000L) }
        _state.value = _state.value.copy(audioDelayMs = clamped)
    }

    fun setAudioAmplificationDb(db: Int) {
        if (isReleased) return
        val clamped = db.coerceIn(Constants.AUDIO_AMP_MIN_DB, Constants.AUDIO_AMP_MAX_DB)
        audioAmplificationDb = clamped
        mediaPlayer?.let { applyAudioProcessingLocked(it) }
        _state.value = _state.value.copy(audioAmplificationDb = clamped)
    }

    fun setNightMode(mode: NightMode) {
        if (isReleased) return
        nightMode = mode
        mediaPlayer?.let { applyAudioProcessingLocked(it) }
        _state.value = _state.value.copy(nightMode = mode)
    }

    fun setIemStereoMode(mode: com.aritraflix.app.domain.model.IemStereoMode) {
        if (isReleased) return
        iemStereoMode = mode
        mediaPlayer?.let { applyAudioProcessingLocked(it) }
    }

    fun setBitPerfectMode(enabled: Boolean) {
        if (isReleased) return
        bitPerfectMode = enabled
        mediaPlayer?.let { applyAudioProcessingLocked(it) }
    }

    fun setAllowVolumeBoost(allowed: Boolean) {
        if (isReleased) return
        allowVolumeBoost = allowed
        mediaPlayer?.let { applyAudioProcessingLocked(it) }
    }

    fun setPassthroughEffective(effective: Boolean) {
        if (isReleased || activePassthroughEffective == effective) return
        activePassthroughEffective = effective
        val url = currentUrl ?: return
        val layout = attachedLayout
        val surface = attachedSurface
        val surfW = attachedSurfaceWidth
        val surfH = attachedSurfaceHeight
        if (layout == null && (surface == null || !surface.isValid)) return
        val (resumeAt, _) = captureActiveTracksAndPauseState()
        val savedHeaders = currentHeaders
        val savedSubs = lastExternalSubtitles
        val savedMode = currentDecoderMode
        val savedHw = usingHardwareNow
        releaseInternal(markReleased = false)
        attachedLayout = layout
        attachedSurface = surface
        attachedSurfaceWidth = surfW
        attachedSurfaceHeight = surfH
        runCatching {
            initPlayerIfNeeded(VlcOptionsBuilder.isLoopbackUrl(url))
            if (surface != null && surface.isValid) {
                bindVoutToSurface(surface, surfW.coerceAtLeast(1), surfH.coerceAtLeast(1))
            } else if (layout != null) {
                attachViewsSafely(layout)
            }
            loadMedia(url, savedHeaders, savedMode, savedHw, resumeAt, savedSubs)
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        if (isReleased) return
        val clamped = speed.coerceIn(0.5f, 2.5f)
        playbackSpeed = clamped
        runCatching { mediaPlayer?.rate = clamped }
    }

    fun setVideoScaleMode(mode: VideoScaleMode) {
        if (isReleased) return
        videoScaleMode = mode
        mediaPlayer?.let { updateVideoMetadataLocked(it) }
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

    private fun updateVideoMetadataLocked(mp: MediaPlayer) {
        runCatching {
            val dm = context.resources.displayMetrics
            val screenW = attachedSurfaceWidth.takeIf { it > 0 }
                ?: attachedLayout?.width?.takeIf { it > 0 } ?: dm.widthPixels
            val screenH = attachedSurfaceHeight.takeIf { it > 0 }
                ?: attachedLayout?.height?.takeIf { it > 0 } ?: dm.heightPixels
            val vt = runCatching { mp.currentVideoTrack }.getOrNull()
            val vw = vt?.width ?: _state.value.videoWidth
            val vh = vt?.height ?: _state.value.videoHeight
            val sarNum = vt?.sarNum?.takeIf { it > 0 } ?: _state.value.sarNum
            val sarDen = vt?.sarDen?.takeIf { it > 0 } ?: _state.value.sarDen
            val fps = if (vt != null && vt.frameRateNum > 0 && vt.frameRateDen > 0) {
                vt.frameRateNum.toFloat() / vt.frameRateDen.toFloat()
            } else {
                _state.value.videoFps
            }
            val isHdr = VlcOptionsBuilder.isHdrStreamMetadata(
                codec = vt?.codec,
                profileOrTitle = listOfNotNull(vt?.description, mediaTitleHint, currentUrl).joinToString(" "),
                colorTransferHint = vt?.profile?.toString()
            )

            // Keep LibVLC on clean native BEST_FIT with no aspect override so visual scaling
            // is handled deterministically and proportionally on the GL vertex shader or TextureView.
            mp.aspectRatio = null
            mp.scale = 0f
            mp.videoScale = MediaPlayer.ScaleType.SURFACE_BEST_FIT
            if (attachedSurface != null) {
                runCatching { mp.vlcVout.setWindowSize(screenW.coerceAtLeast(1), screenH.coerceAtLeast(1)) }
                onVideoLayoutCallback?.invoke(vw, vh, sarNum, sarDen, fps)
            } else {
                mp.updateVideoSurfaces()
                attachedLayout?.requestLayout()
            }

            val effective = VlcOptionsBuilder.resolveEffectiveScaleMode(
                requested = videoScaleMode,
                videoWidth = vw,
                videoHeight = vh,
                screenWidth = screenW,
                screenHeight = screenH
            )
            _state.value = _state.value.copy(
                videoScaleMode = videoScaleMode,
                effectiveScaleMode = effective,
                videoWidth = vw,
                videoHeight = vh,
                visibleWidth = if (_state.value.visibleWidth > 0) _state.value.visibleWidth else vw,
                visibleHeight = if (_state.value.visibleHeight > 0) _state.value.visibleHeight else vh,
                sarNum = sarNum,
                sarDen = sarDen,
                videoFps = fps,
                isHdrContent = isHdr || _state.value.isHdrContent
            )
        }
    }

    /**
     * Reads live codec, resolution, FPS, bitrate, channel, sample-rate, and stream size stats
     * from LibVLC's active [IMedia] tracks and [IMedia.Stats].
     */
    fun readMediaInfo(request: PlaybackRequest, torrentStats: TorrentStats): PlaybackMediaInfo {
        val mp = mediaPlayer
        var videoTrack: IMedia.VideoTrack? = null
        var audioTrack: IMedia.AudioTrack? = null
        var inputBitrateMbps = 0f
        var lostFrames = 0

        if (mp != null && !isReleased) {
            runCatching {
                videoTrack = mp.currentVideoTrack
                val media = mp.media
                if (media != null) {
                    val count = media.trackCount
                    for (i in 0 until count) {
                        val t = media.getTrack(i) ?: continue
                        if (t is IMedia.VideoTrack && videoTrack == null) videoTrack = t
                        if (t is IMedia.AudioTrack && audioTrack == null) audioTrack = t
                    }
                    val stats = media.stats
                    if (stats != null) {
                        // LibVLC inputBitrate is in MB/s or Mb/s; convert cleanly to Mbps (bytes/s * 8 -> wait: LibVLC reports Mbytes/s)
                        inputBitrateMbps = stats.inputBitrate * 8f
                        lostFrames = stats.lostPictures
                    }
                    media.release()
                }
            }
        }

        val vt = videoTrack
        val at = audioTrack
        val resLabel = if (vt != null && vt.width > 0 && vt.height > 0) {
            "${vt.width} × ${vt.height}"
        } else request.stream.resolution
        val fpsLabel = if (vt != null && vt.frameRateNum > 0 && vt.frameRateDen > 0) {
            String.format("%.2f fps", vt.frameRateNum.toFloat() / vt.frameRateDen.toFloat())
        } else "—"
        val sizeLabel = when {
            torrentStats.totalBytes > 0L -> FormatUtils.formatBytes(torrentStats.totalBytes)
            request.stream.sizeLabel.isNotBlank() -> request.stream.sizeLabel
            request.stream.sizeBytes > 0L -> FormatUtils.formatBytes(request.stream.sizeBytes)
            else -> "—"
        }
        val channelsLabel = when (at?.channels) {
            1 -> "Mono (1.0)"
            2 -> "Stereo (2.0)"
            6 -> "5.1 Surround"
            8 -> "7.1 Surround"
            null, 0 -> "—"
            else -> "${at.channels} ch"
        }
        val sampleRateLabel = if (at != null && at.rate > 0) {
            String.format("%.1f kHz", at.rate / 1000f)
        } else "—"

        return PlaybackMediaInfo(
            title = request.title,
            sourceName = request.stream.sourceAddonName,
            containerOrFileName = torrentStats.fileName.ifBlank { request.stream.title },
            resolutionLabel = resLabel,
            fpsLabel = fpsLabel,
            videoCodec = vt?.codec?.uppercase()?.ifBlank { vt.originalCodec?.uppercase() } ?: "—",
            videoBitrateLabel = VlcOptionsBuilder.formatBitrateBps(vt?.bitrate ?: 0),
            audioCodec = at?.codec?.uppercase()?.ifBlank { at.originalCodec?.uppercase() } ?: "—",
            audioChannelsLabel = channelsLabel,
            audioSampleRateLabel = sampleRateLabel,
            audioBitrateLabel = VlcOptionsBuilder.formatBitrateBps(at?.bitrate ?: 0),
            inputBitrateLabel = VlcOptionsBuilder.formatBitrateMbps(inputBitrateMbps),
            streamSizeLabel = sizeLabel,
            decoderLabel = buildString {
                append(if (_state.value.activeDecoderIsHardware) "Hardware (MediaCodec)" else "Software (FFmpeg)")
                if (_state.value.fellBackToSoftware) append(" [auto fallback]")
            },
            lostFrames = lostFrames,
            isP2p = request.stream.isP2p,
            seeds = torrentStats.seeds,
            peers = torrentStats.peers,
            downloadSpeedLabel = if (request.stream.isP2p) FormatUtils.formatSpeed(torrentStats.downloadSpeedBps) else "Direct HTTPS"
        )
    }

    private fun applyAudioProcessingLocked(mp: MediaPlayer) {
        runCatching {
            // Never alter volume or apply EQ when sending raw IEC61937 bitstream over HDMI
            if (activePassthroughEffective) {
                mp.volume = 100
                mp.setEqualizer(null)
                return@runCatching
            }

            val effAmpDb = VlcOptionsBuilder.computeEffectiveAmplificationDb(
                requestedDb = audioAmplificationDb,
                bitPerfectMode = bitPerfectMode,
                allowVolumeBoost = allowVolumeBoost
            )
            val volPct = VlcOptionsBuilder.computeVolumePercentForDb(
                amplificationDb = effAmpDb,
                bitPerfectMode = bitPerfectMode,
                allowVolumeBoost = allowVolumeBoost
            )
            mp.volume = volPct

            val pureBypass = nightMode == NightMode.OFF &&
                iemStereoMode == com.aritraflix.app.domain.model.IemStereoMode.PURE_STEREO &&
                effAmpDb <= 0

            if (pureBypass) {
                mp.setEqualizer(null)
            } else {
                val eq = MediaPlayer.Equalizer.create()
                eq.preAmp = VlcOptionsBuilder.computeCombinedPreAmpDb(
                    nightMode = nightMode,
                    amplificationDb = effAmpDb,
                    iemStereoMode = iemStereoMode
                )
                val bandGains = VlcOptionsBuilder.computeCombinedBandGainsDb(nightMode, iemStereoMode)
                val bandCount = MediaPlayer.Equalizer.getBandCount()
                for (i in 0 until minOf(bandCount, bandGains.size)) {
                    eq.setAmp(i, bandGains[i])
                }
                mp.setEqualizer(eq)
            }
        }
    }

    fun togglePlayPause() {
        if (isReleased) return
        val mp = mediaPlayer ?: return
        shouldPauseAfterReload = false
        runCatching {
            if (mp.isPlaying) mp.pause() else mp.play()
        }
    }

    fun pause() {
        if (isReleased) return
        shouldPauseAfterReload = false
        runCatching { mediaPlayer?.pause() }
    }

    fun play() {
        if (isReleased) return
        shouldPauseAfterReload = false
        runCatching { mediaPlayer?.play() }
    }

    fun seekTo(positionMs: Long) {
        if (isReleased) return
        val mp = mediaPlayer ?: return
        runCatching {
            val dur = mp.length
            val clamped = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
            pendingSeekMs = 0L
            pendingSeekAttempts = 0
            lastKnownPositionMs = clamped
            mp.time = clamped
            _state.value = _state.value.copy(positionMs = clamped)
        }
    }

    fun seekRelative(deltaMs: Long) {
        if (isReleased) return
        val cur = runCatching { mediaPlayer?.time }.getOrNull() ?: _state.value.positionMs
        seekTo(cur + deltaMs)
    }

    fun refreshTracks() {
        if (isReleased) return
        val mp = mediaPlayer ?: return
        runCatching {
            val currentAudio = mp.audioTrack
            val audioList = mp.audioTracks?.map { t ->
                TrackOption(id = t.id, name = t.name ?: "Audio ${t.id}", isSelected = t.id == currentAudio)
            }.orEmpty()
            val currentSub = mp.spuTrack
            val subList = mp.spuTracks?.map { t ->
                TrackOption(id = t.id, name = t.name ?: "Subtitle ${t.id}", isSelected = t.id == currentSub)
            }.orEmpty()
            _state.value = _state.value.copy(audioTracks = audioList, subtitleTracks = subList)
        }
    }

    fun release() {
        releaseInternal(markReleased = true)
    }

    private fun releaseInternal(markReleased: Boolean) {
        if (markReleased) {
            isReleased = true
            composeOverlayActive = false
        }
        mainHandler.removeCallbacksAndMessages(null)
        layoutChangeListener?.let { listener ->
            runCatching { attachedLayout?.removeOnLayoutChangeListener(listener) }
        }
        layoutChangeListener = null
        val mp = mediaPlayer
        val vlc = libVlc
        mediaPlayer = null
        libVlc = null
        if (mp != null) {
            runCatching { mp.setEventListener(null) }
            runCatching { mp.stop() }
            runCatching { mp.detachViews() }
            runCatching { mp.release() }
        }
        if (vlc != null) {
            runCatching { vlc.release() }
        }
    }
}
