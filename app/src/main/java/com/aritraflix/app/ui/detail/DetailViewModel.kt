package com.aritraflix.app.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aritraflix.app.data.local.PreferencesStore
import com.aritraflix.app.domain.model.AddonStreamStatus
import com.aritraflix.app.domain.model.AppSettings
import com.aritraflix.app.domain.model.Episode
import com.aritraflix.app.domain.model.MediaDetails
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.PlaybackRequest
import com.aritraflix.app.domain.model.StreamSelectionMode
import com.aritraflix.app.domain.model.StreamSource
import com.aritraflix.app.domain.model.SubtitleTrack
import com.aritraflix.app.domain.model.WatchedStatus
import com.aritraflix.app.domain.repository.AddonRepository
import com.aritraflix.app.domain.repository.TrackingRepository
import com.aritraflix.app.domain.repository.WatchHistoryRepository
import com.aritraflix.app.domain.usecase.StreamRanker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DetailUiState(
    val isLoading: Boolean = true,
    val details: MediaDetails? = null,
    val selectedSeason: Int = 1,
    val isWatched: Boolean = false,
    val isLoadingStreams: Boolean = false,
    val streams: List<StreamSource> = emptyList(),
    val addonStreamStatuses: List<AddonStreamStatus> = emptyList(),
    val externalSubtitles: List<SubtitleTrack> = emptyList(),
    val activeEpisodeForStreams: Episode? = null,
    val showStreamSheet: Boolean = false,
    val errorMessage: String? = null,
    val toastMessage: String? = null
)

@HiltViewModel
class DetailViewModel @Inject constructor(
    private val addonRepository: AddonRepository,
    private val watchHistoryRepository: WatchHistoryRepository,
    private val trackingRepository: TrackingRepository,
    private val preferencesStore: PreferencesStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(DetailUiState())
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    val settings: StateFlow<AppSettings> = preferencesStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private var loadedKey: String? = null
    private var streamSearchJob: Job? = null
    private var subtitleSearchJob: Job? = null
    private var prewarmJob: Job? = null

    fun load(type: MediaType, id: String, preferredAddonUrl: String?) {
        val key = "${type.apiValue}:$id"
        if (loadedKey == key && _uiState.value.details != null) return
        loadedKey = key

        viewModelScope.launch(Dispatchers.IO) {
            _uiState.value = DetailUiState(isLoading = true)
            val details = runCatching {
                addonRepository.fetchMeta(type, id, preferredAddonUrl)
            }.getOrNull()

            if (details == null) {
                _uiState.value = DetailUiState(
                    isLoading = false,
                    errorMessage = "Could not load details from active add-ons."
                )
                return@launch
            }

            _uiState.value = DetailUiState(
                isLoading = false,
                details = details,
                selectedSeason = details.seasons.firstOrNull()?.seasonNumber ?: 1
            )

            // Speculatively pre-warm movie stream cache so tapping Play in Manual or Auto feels instantaneous
            if (details.type == MediaType.MOVIE) {
                prewarmJob?.cancel()
                prewarmJob = launch {
                    runCatching {
                        addonRepository.observeStreamsProgressive(details.type, details.id).collect { }
                    }
                }
            }

            launch {
                watchHistoryRepository.observeWatchedStatus(details.id, null).collect { watched ->
                    _uiState.value = _uiState.value.copy(isWatched = watched)
                }
            }
        }
    }

    fun selectSeason(seasonNumber: Int) {
        _uiState.value = _uiState.value.copy(selectedSeason = seasonNumber)
    }

    fun setStreamSelectionMode(mode: StreamSelectionMode) {
        viewModelScope.launch(Dispatchers.IO) { preferencesStore.setStreamSelectionMode(mode) }
    }

    fun toggleWatched() {
        val details = _uiState.value.details ?: return
        val next = !_uiState.value.isWatched
        viewModelScope.launch(Dispatchers.IO) {
            watchHistoryRepository.setWatchedStatus(
                WatchedStatus(
                    mediaId = details.id,
                    episodeId = null,
                    mediaType = details.type,
                    isWatched = next
                )
            )
            trackingRepository.setWatched(
                mediaType = details.type,
                title = details.title,
                year = details.year,
                imdbId = details.imdbId,
                tmdbId = details.tmdbId,
                season = null,
                episode = null,
                watched = next
            )
            _uiState.value = _uiState.value.copy(
                toastMessage = if (next) "Marked as watched" else "Marked as unwatched"
            )
        }
    }

    fun requestPlay(
        episode: Episode?,
        onLaunchPlayer: (PlaybackRequest) -> Unit
    ) {
        val details = _uiState.value.details ?: return
        val targetStreamId = episode?.id ?: details.id

        streamSearchJob?.cancel()
        subtitleSearchJob?.cancel()
        prewarmJob?.cancel()

        // Fetch external subtitles independently so they NEVER block stream listing or playback start
        subtitleSearchJob = viewModelScope.launch(Dispatchers.IO) {
            val subs = runCatching {
                addonRepository.fetchSubtitles(details.type, targetStreamId)
            }.getOrDefault(emptyList())
            if (subs.isNotEmpty()) {
                _uiState.value = _uiState.value.copy(externalSubtitles = subs)
            }
        }

        streamSearchJob = viewModelScope.launch(Dispatchers.IO) {
            val mode = preferencesStore.settingsFlow.first().streamSelectionMode
            val cached = addonRepository.getCachedStreams(details.type, targetStreamId)
            val cachedManual = cached?.let(StreamRanker::sortForManualPicker).orEmpty()

            _uiState.value = _uiState.value.copy(
                isLoadingStreams = cached == null,
                activeEpisodeForStreams = episode,
                showStreamSheet = mode == StreamSelectionMode.MANUAL,
                streams = cachedManual,
                addonStreamStatuses = emptyList(),
                externalSubtitles = emptyList(),
                toastMessage = if (mode == StreamSelectionMode.AUTO_BEST_SEED) "Selecting best-seeded stream…" else null
            )

            // Fast path: if Auto mode already has a warm cache, launch immediately
            if (mode == StreamSelectionMode.AUTO_BEST_SEED && !cached.isNullOrEmpty()) {
                val bestCached = StreamRanker.pickBest(cached)
                if (bestCached != null) {
                    val req = buildRequest(details, episode, bestCached, _uiState.value.externalSubtitles)
                    _uiState.value = _uiState.value.copy(isLoadingStreams = false, toastMessage = null)
                    launch(Dispatchers.Main.immediate) { onLaunchPlayer(req) }
                    return@launch
                }
            }

            var latestRaw: List<StreamSource> = cached.orEmpty()
            var launchedAuto = false

            runCatching {
                addonRepository.observeStreamsProgressive(details.type, targetStreamId).collect { progress ->
                    latestRaw = progress.streams
                    val sortedManual = StreamRanker.sortForManualPicker(progress.streams)

                    _uiState.value = _uiState.value.copy(
                        isLoadingStreams = progress.isAnyLoading,
                        streams = sortedManual,
                        addonStreamStatuses = progress.statuses
                    )

                    if (mode == StreamSelectionMode.AUTO_BEST_SEED && !launchedAuto && !progress.isAnyLoading) {
                        val best = StreamRanker.pickBest(latestRaw)
                        if (best != null) {
                            launchedAuto = true
                            val req = buildRequest(details, episode, best, _uiState.value.externalSubtitles)
                            _uiState.value = _uiState.value.copy(toastMessage = null)
                            launch(Dispatchers.Main.immediate) { onLaunchPlayer(req) }
                        }
                    }
                }
            }

            val finalManual = StreamRanker.sortForManualPicker(latestRaw)
            _uiState.value = _uiState.value.copy(
                isLoadingStreams = false,
                streams = finalManual
            )

            if (mode == StreamSelectionMode.AUTO_BEST_SEED && !launchedAuto) {
                val best = StreamRanker.pickBest(latestRaw)
                if (best != null) {
                    val req = buildRequest(details, episode, best, _uiState.value.externalSubtitles)
                    _uiState.value = _uiState.value.copy(toastMessage = null)
                    launch(Dispatchers.Main.immediate) { onLaunchPlayer(req) }
                } else {
                    _uiState.value = _uiState.value.copy(
                        showStreamSheet = finalManual.isNotEmpty(),
                        toastMessage = if (latestRaw.isEmpty()) {
                            "No streams returned by active add-ons."
                        } else {
                            "No healthy seeded streams found (0-seed torrents filtered out)."
                        }
                    )
                }
            }
        }
    }

    suspend fun buildRequest(
        details: MediaDetails,
        episode: Episode?,
        stream: StreamSource,
        externalSubs: List<SubtitleTrack>
    ): PlaybackRequest {
        val saved = runCatching { watchHistoryRepository.getProgress(details.id, episode?.id) }.getOrNull()
        val mergedSubs = (stream.embeddedSubtitles + externalSubs).distinctBy { it.url }
        return PlaybackRequest(
            mediaId = details.id,
            mediaType = details.type,
            title = details.title,
            subtitle = episode?.let { "${it.codeLabel} · ${it.title}" },
            episodeId = episode?.id,
            seasonNumber = episode?.seasonNumber,
            episodeNumber = episode?.episodeNumber,
            imdbId = details.imdbId,
            tmdbId = details.tmdbId,
            posterUrl = details.posterUrl ?: details.backdropUrl,
            stream = stream,
            externalSubtitles = mergedSubs,
            startPositionMs = saved?.positionMs ?: 0L
        )
    }

    fun selectManualStream(stream: StreamSource, onLaunchPlayer: (PlaybackRequest) -> Unit) {
        if (!StreamRanker.isPlayable(stream)) {
            _uiState.value = _uiState.value.copy(
                toastMessage = "Selected stream has an invalid link or infoHash."
            )
            return
        }
        val details = _uiState.value.details ?: return
        val episode = _uiState.value.activeEpisodeForStreams
        val subs = _uiState.value.externalSubtitles
        // Cancel remaining stream add-on fetches so they don't compete with player startup (NuvioMobile-Fast pattern)
        streamSearchJob?.cancel()
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.value = _uiState.value.copy(
                showStreamSheet = false,
                isLoadingStreams = false,
                toastMessage = null
            )
            val req = buildRequest(details, episode, stream, subs)
            launch(Dispatchers.Main.immediate) { onLaunchPlayer(req) }
        }
    }

    fun dismissStreamSheet() {
        streamSearchJob?.cancel()
        _uiState.value = _uiState.value.copy(showStreamSheet = false, isLoadingStreams = false)
    }

    fun clearToast() {
        _uiState.value = _uiState.value.copy(toastMessage = null)
    }

    override fun onCleared() {
        streamSearchJob?.cancel()
        subtitleSearchJob?.cancel()
        prewarmJob?.cancel()
        super.onCleared()
    }
}
