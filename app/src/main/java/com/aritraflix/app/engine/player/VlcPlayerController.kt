package com.aritraflix.app.engine.player

import android.content.Context
import android.net.Uri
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
 * Lifecycle-safe wrapper around [LibVLC], [MediaPlayer], and [VLCVideoLayout].
 * Supports HW/SW decoding toggles, automatic HW -> SW fallback in AUTO mode,
 * embedded tracks (SRT, ASS/SSA, PGS, VobSub), external add-on subtitles, and delay (+/- ms).
 */
class VlcPlayerController(
    private val context: Context,
    private var subtitleStyle: SubtitleStyle
) {
    private var libVlc: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null
    private var attachedLayout: VLCVideoLayout? = null

    private var currentUrl: String? = null
    private var currentHeaders: Map<String, String> = emptyMap()
    private var currentDecoderMode: DecoderMode = DecoderMode.AUTO
    private var pendingSeekMs: Long = 0L
    private var hasAttemptedAutoSwFallback: Boolean = false
    private var usingHardwareNow: Boolean = true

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
        attachedLayout = layout
        currentUrl = url
        currentHeaders = headers
        currentDecoderMode = decoderMode
        pendingSeekMs = startPositionMs
        hasAttemptedAutoSwFallback = false
        usingHardwareNow = decoderMode != DecoderMode.SOFTWARE

        initPlayerIfNeeded()
        mediaPlayer?.attachViews(layout, null, true, false)
        loadMedia(url, headers, decoderMode, usingHardwareNow, startPositionMs, externalSubtitles)
    }

    fun updateSubtitleStyle(newStyle: SubtitleStyle, reloadStream: Boolean = true) {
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
            mediaPlayer?.setSpuDelay(newStyle.delayMs * 1000L)
        }

        if (needsRecreate && reloadStream && currentUrl != null) {
            val resumeAt = mediaPlayer?.time ?: pendingSeekMs
            val layout = attachedLayout
            release()
            attachedLayout = layout
            initPlayerIfNeeded()
            layout?.let { mediaPlayer?.attachViews(it, null, true, false) }
            loadMedia(
                url = currentUrl!!,
                headers = currentHeaders,
                decoderMode = currentDecoderMode,
                useHw = usingHardwareNow,
                startPositionMs = resumeAt,
                externalSubtitles = emptyList()
            )
        }
    }

    fun switchDecoderMode(mode: DecoderMode) {
        if (currentDecoderMode == mode && currentUrl != null) return
        val resumeAt = mediaPlayer?.time ?: pendingSeekMs
        currentDecoderMode = mode
        hasAttemptedAutoSwFallback = false
        usingHardwareNow = mode != DecoderMode.SOFTWARE
        val url = currentUrl ?: return
        loadMedia(url, currentHeaders, mode, usingHardwareNow, resumeAt, emptyList())
    }

    private fun initPlayerIfNeeded() {
        if (mediaPlayer != null && libVlc != null) return
        val options = VlcOptionsBuilder.buildLibVlcOptions(subtitleStyle)
        val vlc = LibVLC(context.applicationContext, options)
        val mp = MediaPlayer(vlc)
        mp.setEventListener { event ->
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
                    if (pendingSeekMs > 2_000L && mp.isSeekable) {
                        mp.time = pendingSeekMs
                        pendingSeekMs = 0L
                    }
                    mp.setSpuDelay(subtitleStyle.delayMs * 1000L)
                    refreshTracks()
                    _state.value = _state.value.copy(
                        isPlaying = true,
                        isBuffering = false,
                        activeDecoderIsHardware = usingHardwareNow,
                        errorMessage = null
                    )
                }
                MediaPlayer.Event.Paused -> {
                    _state.value = _state.value.copy(isPlaying = false)
                }
                MediaPlayer.Event.TimeChanged -> {
                    _state.value = _state.value.copy(
                        positionMs = event.timeChanged.coerceAtLeast(0L),
                        durationMs = mp.length.coerceAtLeast(_state.value.durationMs)
                    )
                }
                MediaPlayer.Event.LengthChanged -> {
                    _state.value = _state.value.copy(durationMs = event.lengthChanged.coerceAtLeast(0L))
                }
                MediaPlayer.Event.ESAdded,
                MediaPlayer.Event.ESDeleted,
                MediaPlayer.Event.ESSelected -> refreshTracks()
                MediaPlayer.Event.EndReached -> {
                    _state.value = _state.value.copy(isPlaying = false, isBuffering = false, hasEnded = true)
                }
                MediaPlayer.Event.EncounteredError -> {
                    if (currentDecoderMode == DecoderMode.AUTO && usingHardwareNow && !hasAttemptedAutoSwFallback && currentUrl != null) {
                        hasAttemptedAutoSwFallback = true
                        usingHardwareNow = false
                        val resumeAt = mp.time.coerceAtLeast(pendingSeekMs)
                        _state.value = _state.value.copy(
                            isBuffering = true,
                            activeDecoderIsHardware = false,
                            fellBackToSoftware = true,
                            errorMessage = null
                        )
                        loadMedia(currentUrl!!, currentHeaders, DecoderMode.AUTO, false, resumeAt, emptyList())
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
        val vlc = libVlc ?: return
        val mp = mediaPlayer ?: return
        pendingSeekMs = startPositionMs

        val uri = Uri.parse(url)
        val media = Media(vlc, uri)

        val hwModeEnabled = decoderMode == DecoderMode.HARDWARE || (decoderMode == DecoderMode.AUTO && useHw)
        media.setHWDecoderEnabled(hwModeEnabled, false)
        VlcOptionsBuilder.buildMediaDecoderOptions(decoderMode, useHw).forEach { media.addOption(it) }

        headers.forEach { (k, v) ->
            when {
                k.equals("user-agent", true) -> media.addOption(":http-user-agent=$v")
                k.equals("referer", true) -> media.addOption(":http-referrer=$v")
            }
        }

        externalSubtitles.firstOrNull()?.let { firstSub ->
            media.addSlave(IMedia.Slave(IMedia.Slave.Type.Subtitle, 4, firstSub.url))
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
    }

    fun addExternalSubtitle(uriString: String, selectNow: Boolean = true) {
        val mp = mediaPlayer ?: return
        runCatching {
            mp.addSlave(IMedia.Slave.Type.Subtitle, Uri.parse(uriString), selectNow)
        }
        refreshTracks()
    }

    fun selectAudioTrack(id: Int) {
        mediaPlayer?.setAudioTrack(id)
        refreshTracks()
    }

    fun selectSubtitleTrack(id: Int) {
        mediaPlayer?.setSpuTrack(id)
        refreshTracks()
    }

    fun setSubtitleDelayMs(delayMs: Long) {
        subtitleStyle = subtitleStyle.copy(delayMs = delayMs)
        mediaPlayer?.setSpuDelay(delayMs * 1000L)
    }

    fun togglePlayPause() {
        val mp = mediaPlayer ?: return
        if (mp.isPlaying) mp.pause() else mp.play()
    }

    fun pause() {
        mediaPlayer?.pause()
    }

    fun play() {
        mediaPlayer?.play()
    }

    fun seekTo(positionMs: Long) {
        val mp = mediaPlayer ?: return
        val clamped = positionMs.coerceIn(0L, mp.length.coerceAtLeast(positionMs))
        mp.time = clamped
        _state.value = _state.value.copy(positionMs = clamped)
    }

    fun seekRelative(deltaMs: Long) {
        val cur = mediaPlayer?.time ?: _state.value.positionMs
        seekTo(cur + deltaMs)
    }

    fun refreshTracks() {
        val mp = mediaPlayer ?: return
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

    fun release() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.detachViews()
            mediaPlayer?.release()
        }
        runCatching {
            libVlc?.release()
        }
        mediaPlayer = null
        libVlc = null
    }
}
