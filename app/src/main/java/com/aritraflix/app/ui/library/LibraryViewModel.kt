package com.aritraflix.app.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aritraflix.app.domain.model.LibraryFilter
import com.aritraflix.app.domain.model.LibraryStats
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.Playlist
import com.aritraflix.app.domain.model.TrackingAccountStatus
import com.aritraflix.app.domain.model.WatchProgress
import com.aritraflix.app.domain.model.WatchStatsRecord
import com.aritraflix.app.domain.model.WatchedStatus
import com.aritraflix.app.domain.repository.LibraryRepository
import com.aritraflix.app.domain.repository.TrackingRepository
import com.aritraflix.app.domain.repository.WatchHistoryRepository
import com.aritraflix.app.domain.usecase.LibraryStatsCalculator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LibraryTitleEntry(
    val mediaId: String,
    val mediaType: MediaType,
    val title: String,
    val posterUrl: String?,
    val progressFraction: Float,
    val qualityLabel: String?,
    val isCompleted: Boolean,
    val updatedAtMs: Long
)

data class LibraryUiState(
    val filter: LibraryFilter = LibraryFilter.ALL,
    val playlists: List<Playlist> = emptyList(),
    val currentlyWatching: List<LibraryTitleEntry> = emptyList(),
    val completedTitles: List<LibraryTitleEntry> = emptyList(),
    val allMovies: List<LibraryTitleEntry> = emptyList(),
    val allSeries: List<LibraryTitleEntry> = emptyList(),
    val stats: LibraryStats = LibraryStats(),
    val connectedAccounts: List<TrackingAccountStatus> = emptyList(),
    val isSyncing: Boolean = false,
    val syncMessage: String? = null,
    val showCreatePlaylistDialog: Boolean = false,
    val openedPlaylistId: String? = null
)

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val watchHistoryRepository: WatchHistoryRepository,
    private val trackingRepository: TrackingRepository
) : ViewModel() {

    private val filterFlow = MutableStateFlow(LibraryFilter.ALL)
    private val isSyncingFlow = MutableStateFlow(false)
    private val syncMessageFlow = MutableStateFlow<String?>(null)
    private val showCreateDialogFlow = MutableStateFlow(false)
    private val openedPlaylistIdFlow = MutableStateFlow<String?>(null)

    private data class CoreData(
        val playlists: List<Playlist>,
        val progress: List<WatchProgress>,
        val statsRecords: List<WatchStatsRecord>,
        val watched: List<WatchedStatus>,
        val accounts: List<TrackingAccountStatus>
    )

    private val coreDataFlow = combine(
        libraryRepository.observePlaylists(),
        watchHistoryRepository.observeAllProgress(),
        libraryRepository.observeWatchStats(),
        libraryRepository.observeAllWatchedStatuses(),
        trackingRepository.observeAccountStatuses()
    ) { playlists, progress, statsRecords, watched, accounts ->
        CoreData(playlists, progress, statsRecords, watched, accounts)
    }

    private data class UiMeta(
        val filter: LibraryFilter,
        val isSyncing: Boolean,
        val syncMessage: String?,
        val showCreateDialog: Boolean,
        val openedPlaylistId: String?
    )

    private val uiMetaFlow = combine(
        filterFlow,
        isSyncingFlow,
        syncMessageFlow,
        showCreateDialogFlow,
        openedPlaylistIdFlow
    ) { filter, syncing, msg, showCreate, openedId ->
        UiMeta(filter, syncing, msg, showCreate, openedId)
    }

    val uiState: StateFlow<LibraryUiState> = combine(coreDataFlow, uiMetaFlow) { data, meta ->
        val stats = LibraryStatsCalculator.compute(
            statsRecords = data.statsRecords,
            progressList = data.progress,
            watchedList = data.watched
        )

        val qualityByMedia = data.statsRecords
            .sortedByDescending { it.updatedAtMs }
            .associateBy({ it.mediaId }, { it.qualityLabel })

        val finishedIds = buildSet {
            data.watched.filter { it.isWatched }.forEach { add(it.mediaId) }
            data.statsRecords.filter { it.isCompleted }.forEach { add(it.mediaId) }
            data.progress.filter { it.progressFraction >= 0.85f }.forEach { add(it.mediaId) }
        }

        // Deduplicate by mediaId keeping most recently updated entry
        val mergedByMedia = LinkedHashMap<String, LibraryTitleEntry>()
        data.progress.sortedByDescending { it.updatedAtMs }.forEach { prog ->
            if (prog.mediaId !in mergedByMedia) {
                mergedByMedia[prog.mediaId] = LibraryTitleEntry(
                    mediaId = prog.mediaId,
                    mediaType = prog.mediaType,
                    title = prog.title,
                    posterUrl = prog.posterUrl,
                    progressFraction = prog.progressFraction,
                    qualityLabel = qualityByMedia[prog.mediaId],
                    isCompleted = prog.mediaId in finishedIds,
                    updatedAtMs = prog.updatedAtMs
                )
            }
        }
        data.statsRecords.sortedByDescending { it.updatedAtMs }.forEach { rec ->
            if (rec.mediaId !in mergedByMedia) {
                mergedByMedia[rec.mediaId] = LibraryTitleEntry(
                    mediaId = rec.mediaId,
                    mediaType = rec.mediaType,
                    title = rec.title,
                    posterUrl = rec.posterUrl,
                    progressFraction = if (rec.isCompleted) 1f else 0f,
                    qualityLabel = rec.qualityLabel,
                    isCompleted = rec.mediaId in finishedIds,
                    updatedAtMs = rec.updatedAtMs
                )
            }
        }

        val allEntries = mergedByMedia.values.sortedByDescending { it.updatedAtMs }
        val watching = allEntries.filter { !it.isCompleted && it.progressFraction > 0.01f }
        val completed = allEntries.filter { it.isCompleted }
        val movies = allEntries.filter { it.mediaType == MediaType.MOVIE }
        val series = allEntries.filter { it.mediaType == MediaType.SERIES }

        LibraryUiState(
            filter = meta.filter,
            playlists = data.playlists,
            currentlyWatching = watching,
            completedTitles = completed,
            allMovies = movies,
            allSeries = series,
            stats = stats,
            connectedAccounts = data.accounts,
            isSyncing = meta.isSyncing,
            syncMessage = meta.syncMessage,
            showCreatePlaylistDialog = meta.showCreateDialog,
            openedPlaylistId = meta.openedPlaylistId
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    init {
        viewModelScope.launch(Dispatchers.IO) {
            libraryRepository.ensureDefaultWatchlistSeeded()
        }
    }

    fun selectFilter(filter: LibraryFilter) {
        filterFlow.value = filter
    }

    fun showCreatePlaylistDialog(show: Boolean) {
        showCreateDialogFlow.value = show
    }

    fun openPlaylist(playlistId: String?) {
        openedPlaylistIdFlow.value = playlistId
    }

    fun createPlaylist(name: String, description: String) {
        viewModelScope.launch(Dispatchers.IO) {
            libraryRepository.createPlaylist(name, description)
                .onSuccess { created ->
                    showCreateDialogFlow.value = false
                    syncMessageFlow.value = if (created.traktListId != null) {
                        "Created \"${created.name}\" & synced to Trakt"
                    } else {
                        "Created \"${created.name}\" in Nuvio Library"
                    }
                }
                .onFailure { err ->
                    syncMessageFlow.value = err.message ?: "Could not create playlist."
                }
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            if (openedPlaylistIdFlow.value == playlistId) {
                openedPlaylistIdFlow.value = null
            }
            libraryRepository.deletePlaylist(playlistId)
            syncMessageFlow.value = "Playlist deleted"
        }
    }

    fun removeItemFromPlaylist(playlistId: String, mediaId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            libraryRepository.removeItemFromPlaylist(playlistId, mediaId)
        }
    }

    fun syncNow() {
        if (isSyncingFlow.value) return
        isSyncingFlow.value = true
        syncMessageFlow.value = null
        viewModelScope.launch(Dispatchers.IO) {
            val res = libraryRepository.syncWithConnectedProfiles()
            isSyncingFlow.value = false
            syncMessageFlow.value = res.getOrElse { it.message ?: "Sync failed." }
        }
    }

    fun clearSyncMessage() {
        syncMessageFlow.value = null
    }
}
