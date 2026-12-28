package com.aritraflix.app.ui.player

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aritraflix.app.data.local.PlaybackResumeStore
import com.aritraflix.app.data.local.PreferencesStore
import com.aritraflix.app.domain.model.AppSettings
import com.aritraflix.app.domain.model.DecoderMode
import com.aritraflix.app.domain.model.PlaybackRequest
import com.aritraflix.app.domain.model.PlaybackResumeState
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.domain.model.TorrentStats
import com.aritraflix.app.domain.model.WatchProgress
import com.aritraflix.app.domain.model.WatchedStatus
import com.aritraflix.app.domain.repository.TrackingRepository
import com.aritraflix.app.domain.repository.WatchHistoryRepository
import com.aritraflix.app.engine.player.SubtitleCue
import com.aritraflix.app.engine.player.SubtitleCueParser
import com.aritraflix.app.engine.torrent.TorrentEngine
import com.aritraflix.app.engine.torrent.TorrentEngineService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import android.net.Uri
import javax.inject.Inject
import javax.inject.Singleton

/** Passes the active [PlaybackRequest] cleanly from DetailScreen or HomeScreen ("Now Watching") to PlayerScreen. */
@Singleton
class PlaybackSessionHolder @Inject constructor() {
    private val _activeRequest = MutableStateFlow<PlaybackRequest?>(null)
    val activeRequest: StateFlow<PlaybackRequest?> = _activeRequest.asStateFlow()

    fun set(request: PlaybackRequest) {
        _activeRequest.value = request
    }

    fun clear() {
        _activeRequest.value = null
    }
}

@HiltViewModel
class PlayerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playbackSessionHolder: PlaybackSessionHolder,
    private val preferencesStore: PreferencesStore,
    private val resumeStore: PlaybackResumeStore,
    private val watchHistoryRepository: WatchHistoryRepository,
    private val trackingRepository: TrackingRepository,
    private val libraryRepository: com.aritraflix.app.domain.repository.LibraryRepository,
    private val torrentEngine: TorrentEngine,
    private val okHttpClient: OkHttpClient
) : ViewModel() {

    val activeRequest: StateFlow<PlaybackRequest?> = playbackSessionHolder.activeRequest

    val settings: StateFlow<AppSettings> = preferencesStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val torrentStats: StateFlow<TorrentStats> = torrentEngine.stats

    private val _expectedTorrentRequestId = MutableStateFlow(0L)
    val expectedTorrentRequestId: StateFlow<Long> = _expectedTorrentRequestId.asStateFlow()

    private val _resumeState = MutableStateFlow<PlaybackResumeState?>(null)
    val resumeState: StateFlow<PlaybackResumeState?> = _resumeState.asStateFlow()

    private val _overlayCues = MutableStateFlow<List<SubtitleCue>>(emptyList())
    val overlayCues: StateFlow<List<SubtitleCue>> = _overlayCues.asStateFlow()

    private val _hasLoadedResume = MutableStateFlow(false)
    val hasLoadedResume: StateFlow<Boolean> = _hasLoadedResume.asStateFlow()

    private var hasStartedScrobble = false
    private var lastSavedPosMs = 0L
    private var lastRecordedStatsPosMs = 0L

    fun loadResumeStateFor(request: PlaybackRequest) {
        _hasLoadedResume.value = false
        viewModelScope.launch(Dispatchers.IO) {
            val saved = resumeStore.get(request.mediaId, request.episodeId)
            _resumeState.value = saved
            // Immediately persist the active stream/metadata so resuming from Home always has the stream
            resumeStore.save(
                (saved ?: PlaybackResumeState(mediaId = request.mediaId, episodeId = request.episodeId)).copy(
                    mediaType = request.mediaType,
                    title = request.title,
                    subtitle = request.subtitle ?: saved?.subtitle,
                    seasonNumber = request.seasonNumber ?: saved?.seasonNumber,
                    episodeNumber = request.episodeNumber ?: saved?.episodeNumber,
                    imdbId = request.imdbId ?: saved?.imdbId,
                    tmdbId = request.tmdbId ?: saved?.tmdbId,
                    posterUrl = request.posterUrl ?: saved?.posterUrl,
                    genres = if (request.genres.isNotEmpty()) request.genres else saved?.genres.orEmpty(),
                    stream = request.stream,
                    externalSubtitles = if (request.externalSubtitles.isNotEmpty()) request.externalSubtitles else saved?.externalSubtitles.orEmpty()
                )
            )
            // If user previously picked an external/local subtitle URL, preload it for styled Compose overlay
            saved?.selectedExternalSubtitleUrl?.takeIf { it.isNotBlank() }?.let { url ->
                loadExternalSubtitleCues(url, persistUrl = false, request = request)
            }
            _hasLoadedResume.value = true
        }
    }

    fun prepareStreamIfP2p(request: PlaybackRequest) {
        if (!request.stream.isP2p) {
            _expectedTorrentRequestId.value = 0L
            return
        }
        val reqId = runCatching { torrentEngine.beginRequest() }.getOrDefault(0L)
        _expectedTorrentRequestId.value = reqId
        lastRecordedStatsPosMs = request.startPositionMs.coerceAtLeast(0L)
        viewModelScope.launch(Dispatchers.IO) {
            if (!com.aritraflix.app.domain.usecase.StreamRanker.isPlayable(request.stream)) {
                return@launch
            }
            val s = preferencesStore.settingsFlow.first()
            if (!s.p2pEnabled) {
                torrentEngine.stop(clearCache = false)
                return@launch
            }
            TorrentEngineService.start(context)
            torrentEngine.startStream(
                source = request.stream,
                prebufferPercent = s.prebufferPercent,
                cacheLimitMb = s.cacheLimitMb,
                requestId = reqId,
                torrentProfile = s.torrentProfile
            )
        }
    }

    fun onDecoderModeChanged(mode: DecoderMode) {
        viewModelScope.launch { preferencesStore.setDecoderMode(mode) }
    }

    fun onSubtitleStyleChanged(style: SubtitleStyle) {
        viewModelScope.launch {
            preferencesStore.setSubtitleStyle(style)
            val req = activeRequest.value ?: return@launch
            resumeStore.update(req.mediaId, req.episodeId) { it.copy(subtitleStyle = style) }
            _resumeState.value = _resumeState.value?.copy(subtitleStyle = style)
        }
    }

    fun onNightModeChanged(mode: com.aritraflix.app.domain.model.NightMode) {
        viewModelScope.launch {
            preferencesStore.setNightMode(mode)
            val req = activeRequest.value ?: return@launch
            resumeStore.update(req.mediaId, req.episodeId) { it.copy(nightMode = mode) }
            _resumeState.value = _resumeState.value?.copy(nightMode = mode)
        }
    }

    fun onAudioAmplificationChanged(db: Int) {
        viewModelScope.launch {
            if (settings.value.keepAudioAmplification) {
                preferencesStore.setAudioAmplificationDb(db)
            }
            val req = activeRequest.value ?: return@launch
            resumeStore.update(req.mediaId, req.episodeId) { it.copy(audioAmplificationDb = db) }
            _resumeState.value = _resumeState.value?.copy(audioAmplificationDb = db)
        }
    }

    fun onAudioTrackSelected(id: Int, name: String?) {
        val req = activeRequest.value ?: return
        viewModelScope.launch {
            resumeStore.update(req.mediaId, req.episodeId) {
                it.copy(selectedAudioTrackId = id, selectedAudioTrackName = name)
            }
            _resumeState.value = _resumeState.value?.copy(
                selectedAudioTrackId = id,
                selectedAudioTrackName = name
            )
        }
    }

    fun onSubtitleTrackSelected(id: Int, name: String?) {
        // Switching to an embedded track or Off clears the styled external cue overlay
        _overlayCues.value = emptyList()
        val req = activeRequest.value ?: return
        viewModelScope.launch {
            resumeStore.update(req.mediaId, req.episodeId) {
                it.copy(
                    selectedSubtitleTrackId = id,
                    selectedSubtitleTrackName = name,
                    selectedExternalSubtitleUrl = null
                )
            }
            _resumeState.value = _resumeState.value?.copy(
                selectedSubtitleTrackId = id,
                selectedSubtitleTrackName = name,
                selectedExternalSubtitleUrl = null
            )
        }
    }

    fun onAudioDelayChanged(delayMs: Long) {
        val req = activeRequest.value ?: return
        viewModelScope.launch {
            resumeStore.update(req.mediaId, req.episodeId) { it.copy(audioDelayMs = delayMs) }
        }
    }

    /**
     * Loads and parses an external HTTP or local content:// SRT/WebVTT subtitle for the live
     * Compose [StyledSubtitleOverlay] (Glass Pill, Dark Pill, Solid Box, animations, etc.).
     * Returns gracefully with an empty list if fetching fails so LibVLC can still handle it.
     */
    fun loadExternalSubtitleCues(
        url: String,
        persistUrl: Boolean = true,
        request: PlaybackRequest? = activeRequest.value
    ) {
        if (url.isBlank()) return
        if (persistUrl && request != null) {
            viewModelScope.launch {
                resumeStore.update(request.mediaId, request.episodeId) {
                    it.copy(
                        selectedExternalSubtitleUrl = url,
                        selectedSubtitleTrackId = null,
                        selectedSubtitleTrackName = null
                    )
                }
                _resumeState.value = _resumeState.value?.copy(
                    selectedExternalSubtitleUrl = url,
                    selectedSubtitleTrackId = null,
                    selectedSubtitleTrackName = null
                )
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            val raw = runCatching {
                when {
                    url.startsWith("http://", true) || url.startsWith("https://", true) -> {
                        okHttpClient.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                            if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
                        }
                    }
                    url.startsWith("content://", true) || url.startsWith("file://", true) -> {
                        context.contentResolver.openInputStream(Uri.parse(url))
                            ?.bufferedReader()
                            ?.use { it.readText() }
                            .orEmpty()
                    }
                    else -> ""
                }
            }.getOrDefault("")
            val parsed = withContext(Dispatchers.Default) { SubtitleCueParser.parse(raw) }
            _overlayCues.value = parsed
        }
    }

    fun onKeepAudioAmplificationChanged(keep: Boolean, currentDb: Int) {
        viewModelScope.launch {
            preferencesStore.setKeepAudioAmplification(keep)
            preferencesStore.setAudioAmplificationDb(if (keep) currentDb else 0)
        }
    }

    fun onVideoScaleModeChanged(mode: com.aritraflix.app.domain.model.VideoScaleMode) {
        viewModelScope.launch { preferencesStore.setVideoScaleMode(mode) }
    }

    fun onVideoPictureChanged(brightness: Float, contrast: Float, saturation: Float) {
        viewModelScope.launch { preferencesStore.setVideoPicture(brightness, contrast, saturation) }
    }

    fun onPlaybackProgress(request: PlaybackRequest, positionMs: Long, durationMs: Long, isPlaying: Boolean) {
        if (durationMs <= 0L) return
        if (isPlaying && !hasStartedScrobble) {
            hasStartedScrobble = true
            lastRecordedStatsPosMs = positionMs.coerceAtLeast(0L)
            scrobble(request, "start", positionMs, durationMs)
        }
        if (kotlin.math.abs(positionMs - lastSavedPosMs) >= 10_000L) {
            lastSavedPosMs = positionMs
            saveProgress(request, positionMs, durationMs)
        }
    }

    fun onPauseScrobble(request: PlaybackRequest, positionMs: Long, durationMs: Long) {
        saveProgress(request, positionMs, durationMs)
        scrobble(request, "pause", positionMs, durationMs)
    }

    fun onClosePlayer(request: PlaybackRequest?, positionMs: Long, durationMs: Long) {
        if (request != null && durationMs > 0L) {
            saveProgress(request, positionMs, durationMs)
            scrobble(request, "stop", positionMs, durationMs)
        }
        if (request?.stream?.isP2p == true) {
            val clearOnClose = settings.value.clearCacheOnClose
            TorrentEngineService.stop(context, clearCache = clearOnClose)
            torrentEngine.stopAsync(clearCache = clearOnClose)
        }
        _overlayCues.value = emptyList()
        _expectedTorrentRequestId.value = 0L
        playbackSessionHolder.clear()
    }

    private fun saveProgress(request: PlaybackRequest, positionMs: Long, durationMs: Long) {
        val deltaMs = (positionMs - lastRecordedStatsPosMs).coerceIn(0L, 60_000L)
        if (positionMs > lastRecordedStatsPosMs || positionMs + 30_000L < lastRecordedStatsPosMs) {
            lastRecordedStatsPosMs = positionMs.coerceAtLeast(0L)
        }
        val quality = com.aritraflix.app.domain.usecase.LibraryStatsCalculator.normalizeQuality(
            request.stream.resolution,
            request.stream.tags
        )
        viewModelScope.launch {
            watchHistoryRepository.saveProgress(
                WatchProgress(
                    mediaId = request.mediaId,
                    episodeId = request.episodeId,
                    mediaType = request.mediaType,
                    title = request.title,
                    posterUrl = request.posterUrl,
                    positionMs = positionMs,
                    durationMs = durationMs
                )
            )
            val pct = (positionMs.toDouble() / durationMs.toDouble()) * 100.0
            val threshold = settings.value.watchedThresholdPercent.toDouble()
            val completed = pct >= threshold
            libraryRepository.recordPlaybackDelta(
                mediaId = request.mediaId,
                episodeId = request.episodeId,
                mediaType = request.mediaType,
                title = request.title,
                posterUrl = request.posterUrl,
                genres = request.genres,
                qualityLabel = quality,
                deltaMs = deltaMs,
                durationMs = durationMs,
                isCompleted = completed
            )
            if (completed) {
                watchHistoryRepository.setWatchedStatus(
                    WatchedStatus(
                        mediaId = request.mediaId,
                        episodeId = request.episodeId,
                        mediaType = request.mediaType,
                        isWatched = true
                    )
                )
            }
        }
    }

    private fun scrobble(request: PlaybackRequest, action: String, positionMs: Long, durationMs: Long) {
        val pct = if (durationMs > 0L) (positionMs.toDouble() / durationMs.toDouble()) * 100.0 else 0.0
        viewModelScope.launch {
            trackingRepository.scrobble(
                action = action,
                mediaType = request.mediaType,
                title = request.title,
                year = null,
                imdbId = request.imdbId,
                tmdbId = request.tmdbId,
                season = request.seasonNumber,
                episode = request.episodeNumber,
                progressPercent = pct
            )
        }
    }
}
