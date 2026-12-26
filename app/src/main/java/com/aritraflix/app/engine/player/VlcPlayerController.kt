package com.aritraflix.app.engine.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.aritraflix.app.domain.model.DecoderMode
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.domain.model.SubtitleTrack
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
    val hasEnded: Boolean = false
)

/**
 * Lifecycle-safe, crash-resilient wrapper around [LibVLC], [MediaPlayer], and [VLCVideoLayout].
 *
 * Threading guarantees:
 * - Never mutates `MediaPlayer` (`stop`, `media =`, `play`, `release`) synchronously inside
 *   the native LibVLC event callback thread; dispatches fallbacks & refreshes cleanly via [mainHandler].
 * - Clears event listeners before stopping/releasing to prevent late native callbacks.
 * - Uses `media.setHWDecoderEnabled(false, true)` to force software decoding on Auto HW -> SW fallback.
 */
class VlcPlayerController(
    private val context: Context,
    private var subtitleStyle: SubtitleStyle
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var libVlc: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null
    private var attachedLayout: VLCVideoLayout? = null

    private var currentUrl: String? = null
    private var currentHeaders: Map<String, String> = emptyMap()
    private var lastExternalSubtitles: List<SubtitleTrack> = emptyList()
    private var currentDecoderMode: DecoderMode = DecoderMode.AUTO
    private var pendingSeekMs: Long = 0L
    private var hasAttemptedAutoSwFallback: Boolean = false
    private var usingHardwareNow: Boolean = true

    @Volatile
    private var isReleased: Boolean = false

    private val _state = MutableStateFlow(PlayerRuntimeState())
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

        try {
            initPlayerIfNeeded()
            runCatching {
                mediaPlayer?.attachViews(layout, null, true, false)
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
                newStyle.backgroundOpacity != subtitleStyle.backgroundOpacity ||
                newStyle.showBackgroundBox != subtitleStyle.showBackgroundBox ||
                newStyle.verticalOffsetPx != subtitleStyle.verticalOffsetPx ||
                newStyle.outlineThickness != subtitleStyle.outlineThickness ||
                newStyle.shadowEnabled != subtitleStyle.shadowEnabled
        val prevDelay = subtitleStyle.delayMs
        subtitleStyle = newStyle

        if (newStyle.delayMs != prevDelay) {
            runCatching { mediaPlayer?.setSpuDelay(newStyle.delayMs * 1000L) }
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
                initPlayerIfNeeded()
                layout?.let { runCatching { mediaPlayer?.attachViews(it, null, true, false) } }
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

    private fun initPlayerIfNeeded() {
        if (mediaPlayer != null && libVlc != null) return
        val options = VlcOptionsBuilder.buildLibVlcOptions(subtitleStyle)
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
                        }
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
                MediaPlayer.Event.ESAdded,
                MediaPlayer.Event.ESDeleted,
                MediaPlayer.Event.ESSelected -> {
                    mainHandler.post {
                        if (!isReleased) refreshTracks()
                    }
                }
                MediaPlayer.Event.EndReached -> {
                    _state.value = _state.value.copy(isPlaying = false, isBuffering = false, hasEnded = true)
                }
                MediaPlayer.Event.EncounteredError -> {
                    // CRITICAL: Never reload MediaPlayer synchronously from inside LibVLC's native event thread!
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
            // force=true ensures LibVLC strictly disables hardware decoding when falling back to SW
            media.setHWDecoderEnabled(hwEnabled, !hwEnabled)
            VlcOptionsBuilder.buildMediaDecoderOptions(decoderMode, useHw).forEach { media.addOption(it) }

            headers.forEach { (k, v) ->
                when {
                    k.equals("user-agent", true) -> media.addOption(":http-user-agent=$v")
                    k.equals("referer", true) -> media.addOption(":http-referrer=$v")
                }
            }

            externalSubtitles.firstOrNull()?.let { firstSub ->
                runCatching {
                    media.addSlave(IMedia.Slave(IMedia.Slave.Type.Subtitle, 4, firstSub.url))
                }
            }

            mp.media = media
            media.release()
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
        subtitleStyle = subtitleStyle.copy(delayMs = delayMs)
        runCatching { mediaPlayer?.setSpuDelay(delayMs * 1000L) }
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
