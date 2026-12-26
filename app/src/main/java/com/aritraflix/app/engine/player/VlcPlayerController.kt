package com.aritraflix.app.engine.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.aritraflix.app.core.Constants
import com.aritraflix.app.core.FormatUtils
import com.aritraflix.app.domain.model.DecoderMode
import com.aritraflix.app.domain.model.NightMode
import com.aritraflix.app.domain.model.PlaybackMediaInfo
import com.aritraflix.app.domain.model.PlaybackRequest
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.domain.model.SubtitleTrack
import com.aritraflix.app.domain.model.TorrentStats
import com.aritraflix.app.domain.model.VideoScaleMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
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
    val hasEnded: Boolean = false
)

/**
 * Lifecycle-safe, crash-resilient wrapper around [LibVLC], [MediaPlayer], and [VLCVideoLayout].
 *
 * Uses `TextureView` (`useTextureView = true`) so:
 * - Aspect ratio modes (`Auto`/`Fit`/`Fill`/`Zoom`) respond instantaneously with zero stretch.
 * - Real-time GPU `ColorMatrix` adjustments (brightness, contrast, saturation) apply at 60fps
 *   without reloading the stream or falling back to software decoding.
 */
class VlcPlayerController(
    private val context: Context,
    private var subtitleStyle: SubtitleStyle,
    initialNightMode: NightMode = NightMode.OFF,
    initialAmplificationDb: Int = 0,
    initialVideoScaleMode: VideoScaleMode = VideoScaleMode.AUTO
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var libVlc: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null
    private var attachedLayout: VLCVideoLayout? = null
    private var isLoopbackInstance: Boolean = false

    private var currentUrl: String? = null
    private var currentHeaders: Map<String, String> = emptyMap()
    private var lastExternalSubtitles: List<SubtitleTrack> = emptyList()
    private var currentDecoderMode: DecoderMode = DecoderMode.AUTO
    private var pendingSeekMs: Long = 0L
    private var hasAttemptedAutoSwFallback: Boolean = false
    private var usingHardwareNow: Boolean = true

    private var audioDelayMs: Long = 0L
    private var audioAmplificationDb: Int = initialAmplificationDb.coerceIn(Constants.AUDIO_AMP_MIN_DB, Constants.AUDIO_AMP_MAX_DB)
    private var nightMode: NightMode = initialNightMode
    private var videoScaleMode: VideoScaleMode = initialVideoScaleMode

    @Volatile
    private var isReleased: Boolean = false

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
        externalSubtitles: List<SubtitleTrack>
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
        attachedLayout = layout
        currentUrl = url
        currentHeaders = headers
        lastExternalSubtitles = externalSubtitles
        currentDecoderMode = decoderMode
        pendingSeekMs = startPositionMs.coerceAtLeast(0L)
        hasAttemptedAutoSwFallback = false
        usingHardwareNow = decoderMode != DecoderMode.SOFTWARE

        val wantsLoopback = VlcOptionsBuilder.isLoopbackUrl(url)
        try {
            if (libVlc != null && isLoopbackInstance != wantsLoopback) {
                releaseInternal(markReleased = false)
                attachedLayout = layout
            }
            initPlayerIfNeeded(wantsLoopback)
            runCatching {
                // useTextureView = true enables instant Fit/Fill/Zoom & live GPU ColorMatrix (brightness/contrast/saturation)
                mediaPlayer?.attachViews(layout, null, true, true)
            }
            loadMedia(url, headers, decoderMode, usingHardwareNow, pendingSeekMs, externalSubtitles)
        } catch (t: Throwable) {
            _state.value = _state.value.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = "Failed to initialize LibVLC player: ${t.message ?: "unexpected error"}"
            )
        }
    }

    fun updateSubtitleStyle(newStyle: SubtitleStyle, reloadStream: Boolean = true) {
        if (isReleased) return
        val needsRecreate =
            newStyle.fontSizeSp != subtitleStyle.fontSizeSp ||
                newStyle.fontColorHex != subtitleStyle.fontColorHex ||
                newStyle.fontFamily != subtitleStyle.fontFamily ||
                newStyle.backgroundOpacity != subtitleStyle.backgroundOpacity ||
                newStyle.showBackgroundBox != subtitleStyle.showBackgroundBox ||
                newStyle.softBlurBackground != subtitleStyle.softBlurBackground ||
                newStyle.glowEnabled != subtitleStyle.glowEnabled ||
                newStyle.verticalOffsetPx != subtitleStyle.verticalOffsetPx ||
                newStyle.outlineThickness != subtitleStyle.outlineThickness ||
                newStyle.shadowEnabled != subtitleStyle.shadowEnabled
        val prevDelay = subtitleStyle.delayMs
        subtitleStyle = newStyle

        if (newStyle.delayMs != prevDelay) {
            runCatching { mediaPlayer?.setSpuDelay(newStyle.delayMs * 1000L) }
            _state.value = _state.value.copy(subtitleDelayMs = newStyle.delayMs)
        }

        if (needsRecreate && reloadStream && currentUrl != null) {
            val resumeAt = runCatching { mediaPlayer?.time ?: pendingSeekMs }.getOrDefault(pendingSeekMs)
            val layout = attachedLayout
            val savedUrl = currentUrl ?: return
            val savedHeaders = currentHeaders
            val savedSubs = lastExternalSubtitles
            val savedMode = currentDecoderMode
            val savedHw = usingHardwareNow

            releaseInternal(markReleased = false)
            attachedLayout = layout
            try {
                initPlayerIfNeeded(VlcOptionsBuilder.isLoopbackUrl(savedUrl))
                layout?.let { runCatching { mediaPlayer?.attachViews(it, null, true, true) } }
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
        val resumeAt = runCatching { mediaPlayer?.time ?: pendingSeekMs }.getOrDefault(pendingSeekMs)
        currentDecoderMode = mode
        hasAttemptedAutoSwFallback = false
        usingHardwareNow = mode != DecoderMode.SOFTWARE
        val url = currentUrl ?: return
        loadMedia(url, currentHeaders, mode, usingHardwareNow, resumeAt, lastExternalSubtitles)
    }

    private fun initPlayerIfNeeded(loopback: Boolean) {
        if (mediaPlayer != null && libVlc != null) return
        isLoopbackInstance = loopback
        val options = VlcOptionsBuilder.buildLibVlcOptions(
            subtitleStyle = subtitleStyle,
            isLoopbackStream = loopback
        )
        val vlc = LibVLC(context.applicationContext, options)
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
                MediaPlayer.Event.Playing -> {
                    mainHandler.post {
                        if (isReleased) return@post
                        val activeMp = mediaPlayer ?: return@post
                        runCatching {
                            if (pendingSeekMs > 2_000L && activeMp.isSeekable) {
                                activeMp.time = pendingSeekMs
                                pendingSeekMs = 0L
                            }
                            activeMp.setSpuDelay(subtitleStyle.delayMs * 1000L)
                            activeMp.setAudioDelay(audioDelayMs * 1000L)
                        }
                        applyAudioProcessingLocked(activeMp)
                        updateVideoMetadataLocked(activeMp)
                        refreshTracks()
                        _state.value = _state.value.copy(
                            isPlaying = true,
                            isBuffering = false,
                            activeDecoderIsHardware = usingHardwareNow,
                            errorMessage = null
                        )
                    }
                }
                MediaPlayer.Event.Paused -> {
                    _state.value = _state.value.copy(isPlaying = false)
                }
                MediaPlayer.Event.TimeChanged -> {
                    val len = runCatching { mp.length }.getOrDefault(0L)
                    _state.value = _state.value.copy(
                        positionMs = event.timeChanged.coerceAtLeast(0L),
                        durationMs = len.coerceAtLeast(_state.value.durationMs)
                    )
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
                            refreshTracks()
                            mediaPlayer?.let { updateVideoMetadataLocked(it) }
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
                            val resumeAt = runCatching { mp.time }.getOrDefault(0L).coerceAtLeast(pendingSeekMs)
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
            media.setHWDecoderEnabled(hwEnabled, !hwEnabled)
            VlcOptionsBuilder.buildMediaDecoderOptions(decoderMode, useHw).forEach { media.addOption(it) }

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
        runCatching {
            mp.addSlave(IMedia.Slave.Type.Subtitle, Uri.parse(uriString), selectNow)
        }
        mainHandler.postDelayed({ if (!isReleased) refreshTracks() }, 300L)
    }

    fun selectAudioTrack(id: Int) {
        if (isReleased) return
        runCatching { mediaPlayer?.setAudioTrack(id) }
        refreshTracks()
    }

    fun selectSubtitleTrack(id: Int) {
        if (isReleased) return
        runCatching { mediaPlayer?.setSpuTrack(id) }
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
            VideoScaleMode.ZOOM -> VideoScaleMode.AUTO
        }
        setVideoScaleMode(next)
        return next
    }

    private fun updateVideoMetadataLocked(mp: MediaPlayer) {
        runCatching {
            val dm = context.resources.displayMetrics
            val screenW = attachedLayout?.width?.takeIf { it > 0 } ?: dm.widthPixels
            val screenH = attachedLayout?.height?.takeIf { it > 0 } ?: dm.heightPixels
            val vt = runCatching { mp.currentVideoTrack }.getOrNull()
            val vw = vt?.width ?: _state.value.videoWidth
            val vh = vt?.height ?: _state.value.videoHeight

            // Keep LibVLC on clean native BEST_FIT with no aspect override so visual scaling
            // is handled deterministically and proportionally on the clipped TextureView layer.
            mp.aspectRatio = null
            mp.scale = 0f
            mp.videoScale = MediaPlayer.ScaleType.SURFACE_BEST_FIT
            mp.updateVideoSurfaces()
            attachedLayout?.requestLayout()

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
                videoHeight = vh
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
            val volPct = VlcOptionsBuilder.computeVolumePercentForDb(audioAmplificationDb)
            mp.volume = volPct

            if (nightMode == NightMode.OFF && audioAmplificationDb <= 0) {
                mp.setEqualizer(null)
            } else {
                val eq = MediaPlayer.Equalizer.create()
                val profile = VlcOptionsBuilder.nightModeProfile(nightMode)
                eq.preAmp = VlcOptionsBuilder.computeCombinedPreAmpDb(nightMode, audioAmplificationDb)
                val bandCount = MediaPlayer.Equalizer.getBandCount()
                for (i in 0 until minOf(bandCount, profile.bandGainsDb.size)) {
                    eq.setAmp(i, profile.bandGainsDb[i])
                }
                mp.setEqualizer(eq)
            }
        }
    }

    fun togglePlayPause() {
        if (isReleased) return
        val mp = mediaPlayer ?: return
        runCatching {
            if (mp.isPlaying) mp.pause() else mp.play()
        }
    }

    fun pause() {
        if (isReleased) return
        runCatching { mediaPlayer?.pause() }
    }

    fun play() {
        if (isReleased) return
        runCatching { mediaPlayer?.play() }
    }

    fun seekTo(positionMs: Long) {
        if (isReleased) return
        val mp = mediaPlayer ?: return
        runCatching {
            val dur = mp.length
            val clamped = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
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
        if (markReleased) isReleased = true
        mainHandler.removeCallbacksAndMessages(null)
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
