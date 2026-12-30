package com.aritraflix.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aritraflix.app.core.PosterUrlResolver
import com.aritraflix.app.data.local.PlaybackResumeStore
import com.aritraflix.app.data.local.PreferencesStore
import com.aritraflix.app.data.remote.TmdbService
import com.aritraflix.app.domain.model.CatalogItem
import com.aritraflix.app.domain.model.CatalogRow
import com.aritraflix.app.domain.model.PlaybackRequest
import com.aritraflix.app.domain.model.PlaybackResumeState
import com.aritraflix.app.domain.model.WatchProgress
import com.aritraflix.app.domain.model.WatchProgressSource
import com.aritraflix.app.domain.repository.AddonRepository
import com.aritraflix.app.domain.repository.LibraryRepository
import com.aritraflix.app.domain.repository.TrackingRepository
import com.aritraflix.app.domain.repository.WatchHistoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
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
    private val watchHistoryRepository: WatchHistoryRepository,
    private val libraryRepository: LibraryRepository,
    preferencesStore: PreferencesStore,
    private val credentials: com.aritraflix.app.data.local.SecureCredentialStore,
    private val resumeStore: PlaybackResumeStore,
    private val tmdbService: TmdbService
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

    private val attemptedPosterKeys = ConcurrentHashMap.newKeySet<String>()
    private val attemptedHeroKeys = ConcurrentHashMap.newKeySet<String>()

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
            posterUrl = PosterUrlResolver.resolve(
                rawUrl = progress.posterUrl ?: saved.posterUrl,
                imdbId = saved.imdbId,
                mediaId = progress.mediaId
            ),
            stream = stream,
            externalSubtitles = saved.externalSubtitles,
            startPositionMs = progress.positionMs,
            genres = saved.genres
        )
    }

    private val _remoteProgress = MutableStateFlow<List<WatchProgress>>(emptyList())
    private val _hiddenContinueKeys = MutableStateFlow<Set<String>>(emptySet())

    val watchlistIds: StateFlow<Set<String>> = libraryRepository.observePlaylists()
        .combine(MutableStateFlow(Unit)) { playlists, _ ->
            val defaultList = playlists.firstOrNull { it.isDefault } ?: playlists.firstOrNull()
            defaultList?.items?.map { it.mediaId }?.toSet().orEmpty()
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun toggleMyList(item: CatalogItem) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                libraryRepository.ensureDefaultWatchlistSeeded()
                val playlists = kotlinx.coroutines.withTimeoutOrNull(1_500L) {
                    libraryRepository.observePlaylists().first { it.isNotEmpty() }
                }.orEmpty()
                val target = playlists.firstOrNull { it.isDefault } ?: playlists.firstOrNull() ?: return@runCatching
                val alreadyIn = target.items.any { it.mediaId == item.id }
                if (alreadyIn) {
                    libraryRepository.removeItemFromPlaylist(target.id, item.id)
                } else {
                    libraryRepository.addItemToPlaylist(
                        target.id,
                        com.aritraflix.app.domain.model.PlaylistItem(
                            playlistId = target.id,
                            mediaId = item.id,
                            mediaType = item.type,
                            title = item.title,
                            posterUrl = item.posterUrl,
                            backdropUrl = item.backdropUrl,
                            year = item.year,
                            rating = item.rating,
                            genres = item.genres,
                            imdbId = item.id.takeIf { it.startsWith("tt", ignoreCase = true) }
                        )
                    )
                }
            }
        }
    }

    fun dismissContinueWatching(entry: WatchProgress) {
        val key = "${entry.mediaId}:${entry.episodeId.orEmpty()}"
        _hiddenContinueKeys.value = _hiddenContinueKeys.value + key
    }

    val continueWatching: StateFlow<List<WatchProgress>> =
        combine(
            watchHistoryRepository.observeAllProgress(),
            _remoteProgress,
            preferencesStore.settingsFlow,
            _hiddenContinueKeys
        ) { local, remote, settings, hidden ->
            val combined = when (settings.watchProgressSource) {
                WatchProgressSource.NUVIO_SYNC -> local
                WatchProgressSource.TRAKT, WatchProgressSource.SIMKL -> {
                    val merged = LinkedHashMap<String, WatchProgress>()
                    remote.forEach { merged["${it.mediaId}:${it.episodeId.orEmpty()}"] = it }
                    local.forEach { localItem ->
                        val k = "${localItem.mediaId}:${localItem.episodeId.orEmpty()}"
                        val existing = merged[k]
                        merged[k] = if (existing != null) {
                            val bestPoster = PosterUrlResolver.normalizeUrl(existing.posterUrl)
                                ?: PosterUrlResolver.normalizeUrl(localItem.posterUrl)
                                ?: PosterUrlResolver.metahubPosterUrl(existing.mediaId)
                            existing.copy(
                                posterUrl = bestPoster,
                                durationMs = localItem.durationMs.takeIf { it > 100_000L } ?: existing.durationMs
                            )
                        } else localItem
                    }
                    merged.values.toList()
                }
            }
            combined.filterNot { "${it.mediaId}:${it.episodeId.orEmpty()}" in hidden }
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
        viewModelScope.launch(Dispatchers.IO) {
            combine(continueWatching, tmdbService.tmdbConfigVersion) { items, version ->
                items to version
            }.collect { (items, version) ->
                enrichMissingPosters(items, version)
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            tmdbService.tmdbConfigVersion.drop(1).collect { version ->
                attemptedPosterKeys.clear()
                attemptedHeroKeys.clear()
                _uiState.value.heroItem?.let { enrichHeroIfNeeded(it, version) }
                enrichMissingPosters(continueWatching.value, version)
            }
        }
    }

    private fun enrichMissingPosters(items: List<WatchProgress>, tmdbVersion: Long) {
        if (items.isEmpty()) return
        val catalogLookup = _uiState.value.rows
            .asSequence()
            .flatMap { it.items.asSequence() }
            .associateBy { it.id }

        items.take(20).forEach { entry ->
            val currentNormalized = PosterUrlResolver.normalizeUrl(entry.posterUrl)
            val attemptKey = "${entry.mediaId}:$tmdbVersion"
            if (currentNormalized != null && !currentNormalized.contains("metahub.space")) return@forEach
            if (!attemptedPosterKeys.add(attemptKey)) return@forEach

            viewModelScope.launch(Dispatchers.IO) {
                val fromCatalog = catalogLookup[entry.mediaId]?.posterUrl
                    ?: catalogLookup[entry.mediaId]?.backdropUrl
                val resolvedFromTmdb = if (fromCatalog.isNullOrBlank()) {
                    val savedState = resumeStates.value[PlaybackResumeStore.keyFor(entry.mediaId, entry.episodeId)]
                    tmdbService.resolvePosterAndBackdrop(
                        mediaId = entry.mediaId,
                        mediaType = entry.mediaType,
                        tmdbId = savedState?.tmdbId
                    ).first
                } else null

                val best = PosterUrlResolver.normalizeUrl(fromCatalog)
                    ?: PosterUrlResolver.normalizeUrl(resolvedFromTmdb)
                    ?: if (currentNormalized == null) PosterUrlResolver.metahubPosterUrl(entry.mediaId) else null

                if (!best.isNullOrBlank() && best != entry.posterUrl) {
                    runCatching { watchHistoryRepository.updatePosterUrl(entry.mediaId, best) }
                    runCatching { libraryRepository.updatePosterUrl(entry.mediaId, best) }
                    runCatching {
                        resumeStore.update(entry.mediaId, entry.episodeId) { cur ->
                            cur.copy(posterUrl = best)
                        }
                    }
                }
            }
        }
    }

    private fun enrichHeroIfNeeded(hero: CatalogItem, tmdbVersion: Long) {
        val key = "${hero.id}:$tmdbVersion"
        if (!attemptedHeroKeys.add(key)) return
        viewModelScope.launch(Dispatchers.IO) {
            if (!tmdbService.isEnrichmentActive()) return@launch
            val details = runCatching {
                addonRepository.fetchMeta(
                    type = hero.type,
                    id = hero.id,
                    preferredAddonUrl = hero.addonUrl.ifBlank { null }
                )
            }.getOrNull() ?: return@launch
            val currentHero = _uiState.value.heroItem ?: return@launch
            if (currentHero.id == hero.id) {
                _uiState.value = _uiState.value.copy(
                    heroItem = currentHero.copy(
                        backdropUrl = details.backdropUrl ?: currentHero.backdropUrl,
                        posterUrl = details.posterUrl ?: currentHero.posterUrl,
                        logoUrl = details.logoUrl ?: currentHero.logoUrl,
                        description = details.description.ifBlank { currentHero.description },
                        rating = details.rating ?: currentHero.rating,
                        year = details.year ?: currentHero.year,
                        genres = details.genres.ifEmpty { currentHero.genres }
                    )
                )
            }
        }
    }

    private fun loadCachedThenRefresh() {
        viewModelScope.launch(Dispatchers.IO) {
            val cached = runCatching { addonRepository.getCachedHomeCatalogRows() }.getOrDefault(emptyList())
            if (cached.isNotEmpty()) {
                val hero = pickHero(cached)
                _uiState.value = HomeUiState(
                    isLoading = false,
                    isRefreshing = true,
                    rows = cached,
                    heroItem = hero
                )
                hero?.let { enrichHeroIfNeeded(it, tmdbService.tmdbConfigVersion.value) }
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
                    val hero = pickHero(rows)
                    _uiState.value = HomeUiState(
                        isLoading = false,
                        isRefreshing = true,
                        rows = rows,
                        heroItem = hero,
                        errorMessage = null
                    )
                    hero?.let { enrichHeroIfNeeded(it, tmdbService.tmdbConfigVersion.value) }
                }
            }
        }.onSuccess {
            if (!receivedAny && !keepExistingOnFailure && _uiState.value.rows.isEmpty()) {
                _uiState.value = HomeUiState(
                    isLoading = false,
                    isRefreshing = false,
                    errorMessage = "No catalogs yet. Open Add-ons to paste your own repository, add-on, or .cs3 URL."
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
