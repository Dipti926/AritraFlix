package com.aritraflix.app.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aritraflix.app.data.local.PreferencesStore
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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
        viewModelScope.launch(Dispatchers.IO) {
            val mode = preferencesStore.settingsFlow.first().streamSelectionMode
            _uiState.value = _uiState.value.copy(
                isLoadingStreams = true,
                activeEpisodeForStreams = episode,
                showStreamSheet = mode == StreamSelectionMode.MANUAL,
                streams = emptyList(),
                toastMessage = if (mode == StreamSelectionMode.AUTO_BEST_SEED) "Selecting best-seeded stream…" else null
            )

            val (rawStreams, subs) = coroutineScope {
                val sDeferred = async {
                    runCatching { addonRepository.fetchStreams(details.type, targetStreamId) }.getOrDefault(emptyList())
                }
                val subDeferred = async {
                    runCatching { addonRepository.fetchSubtitles(details.type, targetStreamId) }.getOrDefault(emptyList())
                }
                sDeferred.await() to subDeferred.await()
            }

            val rankedForAuto = StreamRanker.rankForAutoBestSeed(rawStreams)
            val sortedForManual = StreamRanker.sortForManualPicker(rawStreams)

            _uiState.value = _uiState.value.copy(
                isLoadingStreams = false,
                streams = sortedForManual,
                externalSubtitles = subs
            )

            if (mode == StreamSelectionMode.AUTO_BEST_SEED) {
                val best = rankedForAuto.firstOrNull()
                if (best != null) {
                    val req = buildRequest(details, episode, best, subs)
                    _uiState.value = _uiState.value.copy(toastMessage = null)
                    launch(Dispatchers.Main.immediate) { onLaunchPlayer(req) }
                } else {
                    _uiState.value = _uiState.value.copy(
                        showStreamSheet = sortedForManual.isNotEmpty(),
                        toastMessage = if (rawStreams.isEmpty()) {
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
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.value = _uiState.value.copy(showStreamSheet = false, toastMessage = null)
            val req = buildRequest(details, episode, stream, subs)
            launch(Dispatchers.Main.immediate) { onLaunchPlayer(req) }
        }
    }

    fun dismissStreamSheet() {
        _uiState.value = _uiState.value.copy(showStreamSheet = false)
    }

    fun clearToast() {
        _uiState.value = _uiState.value.copy(toastMessage = null)
    }
}
