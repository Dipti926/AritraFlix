package com.aritraflix.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aritraflix.app.data.local.PlaybackResumeStore
import com.aritraflix.app.data.local.PreferencesStore
import com.aritraflix.app.domain.model.CatalogItem
import com.aritraflix.app.domain.model.CatalogRow
import com.aritraflix.app.domain.model.PlaybackRequest
import com.aritraflix.app.domain.model.PlaybackResumeState
import com.aritraflix.app.domain.model.WatchProgress
import com.aritraflix.app.domain.model.WatchProgressSource
import com.aritraflix.app.domain.repository.AddonRepository
import com.aritraflix.app.domain.repository.TrackingRepository
import com.aritraflix.app.domain.repository.WatchHistoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@androidx.compose.runtime.Immutable
data class HomeUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val rows: List<CatalogRow> = emptyList(),
    val heroItem: CatalogItem? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val addonRepository: AddonRepository,
    private val trackingRepository: TrackingRepository,
    preferencesStore: PreferencesStore,
    private val credentials: com.aritraflix.app.data.local.SecureCredentialStore,
    watchHistoryRepository: WatchHistoryRepository,
    private val resumeStore: PlaybackResumeStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    val profileSummary: StateFlow<Triple<String, String, String?>> =
        combine(preferencesStore.profileFlow, credentials.authChangeTick) { profile, _ ->
            Triple(profile.first, profile.second, credentials.googlePhotoUrl)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Triple("Guest", "preset:1", null))

    val resumeStates: StateFlow<Map<String, PlaybackResumeState>> =
        resumeStore.observeAll()
            .flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun buildDirectResumeRequest(progress: WatchProgress): PlaybackRequest? {
        val saved = resumeStates.value[PlaybackResumeStore.keyFor(progress.mediaId, progress.episodeId)]
            ?: return null
        val stream = saved.stream ?: return null
        return PlaybackRequest(
            mediaId = progress.mediaId,
            mediaType = progress.mediaType,
            title = progress.title.ifBlank { saved.title },
            subtitle = saved.subtitle,
            episodeId = progress.episodeId ?: saved.episodeId,
            seasonNumber = saved.seasonNumber,
            episodeNumber = saved.episodeNumber,
            imdbId = saved.imdbId,
            tmdbId = saved.tmdbId,
            posterUrl = progress.posterUrl ?: saved.posterUrl,
            stream = stream,
            externalSubtitles = saved.externalSubtitles,
            startPositionMs = progress.positionMs,
            genres = saved.genres
        )
    }

    private val _remoteProgress = MutableStateFlow<List<WatchProgress>>(emptyList())

    val continueWatching: StateFlow<List<WatchProgress>> =
        combine(
            watchHistoryRepository.observeAllProgress(),
            _remoteProgress,
            preferencesStore.settingsFlow
        ) { local, remote, settings ->
            when (settings.watchProgressSource) {
                WatchProgressSource.NUVIO_SYNC -> local
                WatchProgressSource.TRAKT, WatchProgressSource.SIMKL -> {
                    val merged = LinkedHashMap<String, WatchProgress>()
                    remote.forEach { merged["${it.mediaId}:${it.episodeId.orEmpty()}"] = it }
                    local.forEach { localItem ->
                        val k = "${localItem.mediaId}:${localItem.episodeId.orEmpty()}"
                        val existing = merged[k]
                        merged[k] = if (existing != null && existing.posterUrl.isNullOrBlank()) {
                            existing.copy(posterUrl = localItem.posterUrl, durationMs = localItem.durationMs.takeIf { it > 0L } ?: existing.durationMs)
                        } else localItem
                    }
                    merged.values.toList()
                }
            }
        }
            .flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        loadCachedThenRefresh()
        viewModelScope.launch(Dispatchers.IO) {
            preferencesStore.settingsFlow.collect { s ->
                if (s.watchProgressSource != WatchProgressSource.NUVIO_SYNC) {
                    val pulled = runCatching { trackingRepository.fetchPlaybackProgress(s.watchProgressSource) }
                        .getOrDefault(emptyList())
                    _remoteProgress.value = pulled
                } else {
                    _remoteProgress.value = emptyList()
                }
            }
        }
    }

    private fun loadCachedThenRefresh() {
        viewModelScope.launch(Dispatchers.IO) {
            val cached = runCatching { addonRepository.getCachedHomeCatalogRows() }.getOrDefault(emptyList())
            if (cached.isNotEmpty()) {
                _uiState.value = HomeUiState(
                    isLoading = false,
                    isRefreshing = true,
                    rows = cached,
                    heroItem = pickHero(cached)
                )
            }
            fetchFreshRows(keepExistingOnFailure = cached.isNotEmpty())
        }
    }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            fetchFreshRows(keepExistingOnFailure = _uiState.value.rows.isNotEmpty())
        }
    }

    private suspend fun fetchFreshRows(keepExistingOnFailure: Boolean) {
        _uiState.value = _uiState.value.copy(
            isLoading = _uiState.value.rows.isEmpty(),
            isRefreshing = true,
            errorMessage = null
        )
        var receivedAny = false
        runCatching {
            addonRepository.observeHomeCatalogRowsProgressive().collect { rows ->
                if (rows.isNotEmpty()) {
                    receivedAny = true
                    _uiState.value = HomeUiState(
                        isLoading = false,
                        isRefreshing = true,
                        rows = rows,
                        heroItem = pickHero(rows),
                        errorMessage = null
                    )
                }
            }
        }.onSuccess {
            if (!receivedAny && !keepExistingOnFailure && _uiState.value.rows.isEmpty()) {
                _uiState.value = HomeUiState(
                    isLoading = false,
                    isRefreshing = false,
                    errorMessage = "No catalog rows loaded yet. Check your Add-ons or connection."
                )
            } else {
                _uiState.value = _uiState.value.copy(isLoading = false, isRefreshing = false)
            }
        }.onFailure { err ->
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                isRefreshing = false,
                errorMessage = if (keepExistingOnFailure || receivedAny) null else (err.message ?: "Failed to load home catalogs.")
            )
        }
    }

    private fun pickHero(rows: List<CatalogRow>): CatalogItem? =
        rows.asSequence()
            .flatMap { it.items.asSequence() }
            .firstOrNull { !it.backdropUrl.isNullOrBlank() }
            ?: rows.firstOrNull()?.items?.firstOrNull()
}
