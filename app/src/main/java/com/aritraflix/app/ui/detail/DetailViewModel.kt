package com.aritraflix.app.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aritraflix.app.data.local.PreferencesStore
import com.aritraflix.app.data.remote.TmdbService
import com.aritraflix.app.domain.model.AddonStreamStatus
import com.aritraflix.app.domain.model.AppSettings
import com.aritraflix.app.domain.model.CatalogItem
import com.aritraflix.app.domain.model.Episode
import com.aritraflix.app.domain.model.MediaDetails
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.PlaybackRequest
import com.aritraflix.app.domain.model.StreamSelectionMode
import com.aritraflix.app.domain.model.StreamSource
import com.aritraflix.app.domain.model.SubtitleTrack
import com.aritraflix.app.domain.model.TrailerItem
import com.aritraflix.app.domain.model.WatchProgress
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
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Passes the clicked [CatalogItem] so DetailScreen renders immediately in 0ms while full meta loads in the background. */
@Singleton
class DetailPreviewHolder @Inject constructor() {
    @Volatile
    private var lastItem: CatalogItem? = null

    fun set(item: CatalogItem) {
        lastItem = item
    }

    fun consumeIfMatches(type: MediaType, id: String): CatalogItem? =
        lastItem?.takeIf { it.type == type && it.id == id }
}

data class DetailUiState(
    val isLoading: Boolean = true,
    val isRefreshingMeta: Boolean = false,
    val details: MediaDetails? = null,
    val selectedSeason: Int = 1,
    val isWatched: Boolean = false,
    val watchProgress: WatchProgress? = null,
    val trailers: List<TrailerItem> = emptyList(),
    val similarItems: List<CatalogItem> = emptyList(),
    val sourceProviderName: String = "Nuvio Catalog",
    val playlists: List<com.aritraflix.app.domain.model.Playlist> = emptyList(),
    val mediaPlaylistIds: Set<String> = emptySet(),
    val showPlaylistSheet: Boolean = false,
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
    private val libraryRepository: com.aritraflix.app.domain.repository.LibraryRepository,
    private val preferencesStore: PreferencesStore,
    private val detailPreviewHolder: DetailPreviewHolder,
    private val tmdbService: TmdbService,
    private val torrentEngine: com.aritraflix.app.engine.torrent.TorrentEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(DetailUiState())
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    val settings: StateFlow<AppSettings> = preferencesStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private var loadedKey: String? = null
    private var loadedType: MediaType? = null
    private var loadedId: String? = null
    private var loadedAddonUrl: String? = null
    private var metaJob: Job? = null
    private var observerJob: Job? = null
    private var streamSearchJob: Job? = null
    private var subtitleSearchJob: Job? = null
    private var prewarmJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            tmdbService.tmdbConfigVersion.drop(1).collect {
                val t = loadedType
                val id = loadedId
                if (t != null && id != null) {
                    refreshMetaOnly(t, id, loadedAddonUrl, forceRefresh = true)
                }
            }
        }
    }

    fun preparePreview(item: CatalogItem) {
        detailPreviewHolder.set(item)
    }

    fun load(type: MediaType, id: String, preferredAddonUrl: String?) {
        val key = "${type.apiValue}:$id"
        if (loadedKey == key && _uiState.value.details != null) return
        loadedKey = key
        loadedType = type
        loadedId = id
        loadedAddonUrl = preferredAddonUrl

        observerJob?.cancel()
        metaJob?.cancel()

        // 1. Seed instantaneously from the clicked CatalogItem (0ms render — no blank spinner!)
        val preview = detailPreviewHolder.consumeIfMatches(type, id)
        if (preview != null) {
            _uiState.value = DetailUiState(
                isLoading = false,
                isRefreshingMeta = true,
                details = MediaDetails(
                    id = preview.id,
                    type = preview.type,
                    title = preview.title,
                    description = preview.description,
                    posterUrl = preview.posterUrl,
                    backdropUrl = preview.backdropUrl,
                    logoUrl = preview.logoUrl,
                    year = preview.year,
                    rating = preview.rating,
                    genres = preview.genres,
                    imdbId = preview.id.takeIf { it.startsWith("tt", ignoreCase = true) }
                )
            )
        } else {
            _uiState.value = DetailUiState(isLoading = true)
        }

        // 2. Start speculative movie stream discovery IMMEDIATELY in parallel with meta fetch when IMDb ID is known
        if (type == MediaType.MOVIE && id.startsWith("tt", ignoreCase = true)) {
            val prewarmHint = preview?.let {
                com.aritraflix.app.domain.model.StreamMediaHint(
                    title = it.title,
                    year = it.year,
                    imdbId = it.id.takeIf { idStr -> idStr.startsWith("tt", ignoreCase = true) }
                )
            }
            prewarmJob?.cancel()
            prewarmJob = viewModelScope.launch(Dispatchers.IO) {
                runCatching {
                    addonRepository.observeStreamsProgressive(type, id, mediaHint = prewarmHint).collect { }
                }
            }
        }

        observerJob = viewModelScope.launch(Dispatchers.IO) {
            libraryRepository.ensureDefaultWatchlistSeeded()
            launch {
                watchHistoryRepository.observeWatchedStatus(id, null).collect { watched ->
                    _uiState.value = _uiState.value.copy(isWatched = watched)
                }
            }
            launch {
                watchHistoryRepository.observeProgress(id, null).collect { prog ->
                    _uiState.value = _uiState.value.copy(watchProgress = prog)
                }
            }
            launch {
                libraryRepository.observePlaylists().collect { lists ->
                    _uiState.value = _uiState.value.copy(playlists = lists)
                }
            }
            launch {
                libraryRepository.observePlaylistIdsForMedia(id).collect { ids ->
                    _uiState.value = _uiState.value.copy(mediaPlaylistIds = ids)
                }
            }
        }

        refreshMetaOnly(type, id, preferredAddonUrl, forceRefresh = false, hadPreview = preview != null)
    }

    private fun refreshMetaOnly(
        type: MediaType,
        id: String,
        preferredAddonUrl: String?,
        forceRefresh: Boolean,
        hadPreview: Boolean = _uiState.value.details != null
    ) {
        metaJob?.cancel()
        metaJob = viewModelScope.launch(Dispatchers.IO) {
            _uiState.value = _uiState.value.copy(isRefreshingMeta = true)
            val details = runCatching {
                addonRepository.fetchMeta(
                    type = type,
                    id = id,
                    preferredAddonUrl = preferredAddonUrl,
                    forceRefresh = forceRefresh
                )
            }.getOrNull()

            if (details == null) {
                if (!hadPreview && _uiState.value.details == null) {
                    _uiState.value = DetailUiState(
                        isLoading = false,
                        errorMessage = "Could not load details from active add-ons."
                    )
                } else {
                    _uiState.value = _uiState.value.copy(isRefreshingMeta = false)
                }
                return@launch
            }

            // Use enriched TMDB recommendations/similar when present, else match cached Home catalog genres
            val resolvedSimilar = if (details.similarItems.isNotEmpty()) {
                details.similarItems
            } else {
                val cachedRows = runCatching { addonRepository.getCachedHomeCatalogRows() }.getOrDefault(emptyList())
                val myGenres = details.genres.map { it.lowercase() }.toSet()
                cachedRows.asSequence()
                    .flatMap { it.items.asSequence() }
                    .filter { it.id != details.id && it.type == details.type }
                    .distinctBy { it.id }
                    .sortedByDescending { item ->
                        item.genres.count { it.lowercase() in myGenres }
                    }
                    .take(12)
                    .toList()
            }

            _uiState.value = _uiState.value.copy(
                isLoading = false,
                isRefreshingMeta = false,
                details = details,
                selectedSeason = _uiState.value.selectedSeason.takeIf { sel ->
                    details.seasons.any { it.seasonNumber == sel }
                } ?: details.seasons.firstOrNull()?.seasonNumber ?: 1,
                trailers = details.trailers,
                similarItems = resolvedSimilar,
                sourceProviderName = details.sourceProvider.ifBlank { "Nuvio Catalog" }
            )

            // If we opened a tmdb: movie and just discovered its IMDb ID, prewarm streams silently
            if (type == MediaType.MOVIE && !id.startsWith("tt", ignoreCase = true)) {
                val discoveredImdb = details.imdbId?.takeIf { it.startsWith("tt", ignoreCase = true) }
                if (discoveredImdb != null) {
                    val discoveredHint = com.aritraflix.app.domain.model.StreamMediaHint(
                        title = details.title,
                        year = details.year,
                        imdbId = discoveredImdb
                    )
                    prewarmJob?.cancel()
                    prewarmJob = viewModelScope.launch(Dispatchers.IO) {
                        runCatching {
                            addonRepository.observeStreamsProgressive(
                                type = type,
                                id = discoveredImdb,
                                mediaHint = discoveredHint
                            ).collect { }
                        }
                    }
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

    private fun resolveStreamLookupId(details: MediaDetails, episode: Episode?): String {
        if (episode != null) {
            val baseImdb = details.imdbId?.takeIf { it.startsWith("tt", ignoreCase = true) }
            if (episode.id.startsWith("tt", ignoreCase = true)) return episode.id
            if (baseImdb != null) return "$baseImdb:${episode.seasonNumber}:${episode.episodeNumber}"
            return episode.id
        }
        return details.imdbId?.takeIf { it.startsWith("tt", ignoreCase = true) } ?: details.id
    }

    fun requestPlay(
        episode: Episode?,
        onLaunchPlayer: (PlaybackRequest) -> Unit,
        forceManual: Boolean = false
    ) {
        val details = _uiState.value.details ?: return
        val targetStreamId = resolveStreamLookupId(details, episode)

        streamSearchJob?.cancel()
        subtitleSearchJob?.cancel()
        prewarmJob?.cancel()

        // Fetch external subtitles independently so they NEVER block stream listing or playback start
        subtitleSearchJob = viewModelScope.launch(Dispatchers.IO) {
            val s = preferencesStore.settingsFlow.first()
            if (!s.externalSubtitlesEnabled) return@launch
            val subs = runCatching {
                addonRepository.fetchSubtitles(details.type, targetStreamId)
            }.getOrDefault(emptyList())
            if (subs.isNotEmpty()) {
                _uiState.value = _uiState.value.copy(externalSubtitles = subs)
            }
        }

        streamSearchJob = viewModelScope.launch(Dispatchers.IO) {
            val currentSettings = preferencesStore.settingsFlow.first()
            val mode = if (forceManual) StreamSelectionMode.MANUAL else currentSettings.streamSelectionMode
            val allowP2p = currentSettings.p2pEnabled
            val preferredQuality = currentSettings.defaultStreamQuality
            val cached = addonRepository.getCachedStreams(details.type, targetStreamId)
            val cachedManual = cached?.let { StreamRanker.sortForManualPicker(it, allowP2p) }.orEmpty()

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
                val bestCached = StreamRanker.pickBest(cached, preferredQuality, allowP2p)
                if (bestCached != null) {
                    val req = buildRequest(details, episode, bestCached, _uiState.value.externalSubtitles)
                    _uiState.value = _uiState.value.copy(isLoadingStreams = false, toastMessage = null)
                    launch(Dispatchers.Main.immediate) { onLaunchPlayer(req) }
                    return@launch
                }
            }

            var latestRaw: List<StreamSource> = cached.orEmpty()
            var launchedAuto = false
            var engineWarmed = false
            fun warmEngineFor(streams: List<StreamSource>) {
                if (engineWarmed || !allowP2p || streams.none { it.isP2p }) return
                engineWarmed = true
                torrentEngine.warmUp(currentSettings.torrentProfile, currentSettings.cacheLimitMb)
            }
            warmEngineFor(latestRaw)

            val mediaHint = com.aritraflix.app.domain.model.StreamMediaHint(
                title = details.title,
                year = details.year,
                seasonNumber = episode?.seasonNumber,
                episodeNumber = episode?.episodeNumber,
                imdbId = details.imdbId
            )

            runCatching {
                addonRepository.observeStreamsProgressive(
                    type = details.type,
                    id = targetStreamId,
                    mediaHint = mediaHint
                ).collect { progress ->
                    latestRaw = progress.streams
                    warmEngineFor(latestRaw)
                    val sortedManual = StreamRanker.sortForManualPicker(progress.streams, allowP2p)

                    _uiState.value = _uiState.value.copy(
                        isLoadingStreams = progress.isAnyLoading,
                        streams = sortedManual,
                        addonStreamStatuses = progress.statuses
                    )

                    if (mode == StreamSelectionMode.AUTO_BEST_SEED && !launchedAuto && !progress.isAnyLoading) {
                        val best = StreamRanker.pickBest(latestRaw, preferredQuality, allowP2p)
                        if (best != null) {
                            launchedAuto = true
                            val req = buildRequest(details, episode, best, _uiState.value.externalSubtitles)
                            _uiState.value = _uiState.value.copy(toastMessage = null)
                            launch(Dispatchers.Main.immediate) { onLaunchPlayer(req) }
                        }
                    }
                }
            }

            val finalManual = StreamRanker.sortForManualPicker(latestRaw, allowP2p)
            _uiState.value = _uiState.value.copy(
                isLoadingStreams = false,
                streams = finalManual
            )

            if (mode == StreamSelectionMode.AUTO_BEST_SEED && !launchedAuto) {
                val best = StreamRanker.pickBest(latestRaw, preferredQuality, allowP2p)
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
            startPositionMs = saved?.positionMs ?: 0L,
            genres = details.genres,
            alternatives = _uiState.value.streams
        )
    }

    fun openPlaylistSheet() {
        _uiState.value = _uiState.value.copy(showPlaylistSheet = true)
    }

    fun dismissPlaylistSheet() {
        _uiState.value = _uiState.value.copy(showPlaylistSheet = false)
    }

    fun toggleInPlaylist(playlistId: String) {
        val details = _uiState.value.details ?: return
        val inList = playlistId in _uiState.value.mediaPlaylistIds
        viewModelScope.launch(Dispatchers.IO) {
            if (inList) {
                libraryRepository.removeItemFromPlaylist(playlistId, details.id)
                _uiState.value = _uiState.value.copy(toastMessage = "Removed from playlist")
            } else {
                libraryRepository.addItemToPlaylist(
                    playlistId,
                    com.aritraflix.app.domain.model.PlaylistItem(
                        playlistId = playlistId,
                        mediaId = details.id,
                        mediaType = details.type,
                        title = details.title,
                        posterUrl = details.posterUrl,
                        backdropUrl = details.backdropUrl,
                        year = details.year,
                        rating = details.rating,
                        genres = details.genres,
                        imdbId = details.imdbId,
                        tmdbId = details.tmdbId
                    )
                )
                _uiState.value = _uiState.value.copy(toastMessage = "Saved to playlist & synced")
            }
        }
    }

    fun createPlaylistAndAdd(name: String) {
        val details = _uiState.value.details ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val res = libraryRepository.createPlaylist(name)
            res.onSuccess { created ->
                libraryRepository.addItemToPlaylist(
                    created.id,
                    com.aritraflix.app.domain.model.PlaylistItem(
                        playlistId = created.id,
                        mediaId = details.id,
                        mediaType = details.type,
                        title = details.title,
                        posterUrl = details.posterUrl,
                        backdropUrl = details.backdropUrl,
                        year = details.year,
                        rating = details.rating,
                        genres = details.genres,
                        imdbId = details.imdbId,
                        tmdbId = details.tmdbId
                    )
                )
                _uiState.value = _uiState.value.copy(toastMessage = "Added to \"${created.name}\"")
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(toastMessage = err.message ?: "Could not create playlist")
            }
        }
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
        metaJob?.cancel()
        observerJob?.cancel()
        streamSearchJob?.cancel()
        subtitleSearchJob?.cancel()
        prewarmJob?.cancel()
        super.onCleared()
    }
}
