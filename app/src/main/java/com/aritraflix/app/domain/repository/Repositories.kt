package com.aritraflix.app.domain.repository

import com.aritraflix.app.domain.model.AddonConfig
import com.aritraflix.app.domain.model.CatalogItem
import com.aritraflix.app.domain.model.CatalogRow
import com.aritraflix.app.domain.model.DeviceAuthSession
import com.aritraflix.app.domain.model.MediaDetails
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.StreamSearchProgress
import com.aritraflix.app.domain.model.StreamSource
import com.aritraflix.app.domain.model.SubtitleTrack
import com.aritraflix.app.domain.model.TrackingAccountStatus
import com.aritraflix.app.domain.model.TrackingProvider
import com.aritraflix.app.domain.model.WatchProgress
import com.aritraflix.app.domain.model.WatchedStatus
import kotlinx.coroutines.flow.Flow

interface AddonRepository {
    fun observeAddons(): Flow<List<AddonConfig>>
    suspend fun ensureDefaultAddonSeeded()
    suspend fun addAddon(manifestUrl: String): Result<AddonConfig>
    suspend fun removeAddon(manifestUrl: String)
    suspend fun setAddonEnabled(manifestUrl: String, enabled: Boolean)
    suspend fun moveAddon(manifestUrl: String, direction: Int)
    suspend fun getCachedHomeCatalogRows(): List<CatalogRow>
    fun observeHomeCatalogRowsProgressive(): Flow<List<CatalogRow>>
    suspend fun fetchHomeCatalogRows(): List<CatalogRow>
    suspend fun searchCatalogs(query: String): List<CatalogItem>
    fun observeSearchProgressive(query: String): Flow<List<CatalogItem>>
    suspend fun fetchMeta(
        type: MediaType,
        id: String,
        preferredAddonUrl: String? = null,
        forceRefresh: Boolean = false
    ): MediaDetails?
    fun clearMetadataAndSearchCaches()
    fun getCachedStreams(type: MediaType, id: String): List<StreamSource>?
    fun invalidateStreamCache() {}
    fun observeStreamsProgressive(
        type: MediaType,
        id: String,
        forceRefresh: Boolean = false,
        mediaHint: com.aritraflix.app.domain.model.StreamMediaHint? = null
    ): Flow<StreamSearchProgress>
    suspend fun fetchStreams(type: MediaType, id: String): List<StreamSource>
    suspend fun fetchSubtitles(type: MediaType, id: String): List<SubtitleTrack>
}

interface WatchHistoryRepository {
    fun observeProgress(mediaId: String, episodeId: String? = null): Flow<WatchProgress?>
    fun observeAllProgress(): Flow<List<WatchProgress>>
    suspend fun saveProgress(progress: WatchProgress)
    suspend fun updatePosterUrl(mediaId: String, posterUrl: String)
    suspend fun getProgress(mediaId: String, episodeId: String? = null): WatchProgress?
    fun observeWatchedStatus(mediaId: String, episodeId: String? = null): Flow<Boolean>
    suspend fun setWatchedStatus(status: WatchedStatus)
}

interface TrackingRepository {
    fun observeAccountStatuses(): Flow<List<TrackingAccountStatus>>
    suspend fun startDeviceAuth(provider: TrackingProvider): Result<DeviceAuthSession>
    suspend fun pollDeviceToken(session: DeviceAuthSession): Result<Boolean>
    suspend fun syncAccount(provider: TrackingProvider): Result<Unit>
    suspend fun fetchPlaybackProgress(source: com.aritraflix.app.domain.model.WatchProgressSource): List<WatchProgress>
    suspend fun disconnect(provider: TrackingProvider)
    suspend fun scrobble(
        action: String,
        mediaType: MediaType,
        title: String,
        year: Int?,
        imdbId: String?,
        tmdbId: Int?,
        season: Int?,
        episode: Int?,
        progressPercent: Double
    )
    suspend fun setWatched(
        mediaType: MediaType,
        title: String,
        year: Int?,
        imdbId: String?,
        tmdbId: Int?,
        season: Int?,
        episode: Int?,
        watched: Boolean
    ): Result<Unit>

    suspend fun createRemoteTraktList(name: String, description: String): Long?
    suspend fun pushItemToRemoteLists(
        item: com.aritraflix.app.domain.model.PlaylistItem,
        traktListId: Long?,
        isDefaultWatchlist: Boolean,
        remove: Boolean = false
    )
    suspend fun fetchRemoteLibraryPlaylists(): List<com.aritraflix.app.domain.model.Playlist>
}

interface LibraryRepository {
    fun observePlaylists(): Flow<List<com.aritraflix.app.domain.model.Playlist>>
    fun observePlaylistIdsForMedia(mediaId: String): Flow<Set<String>>
    fun observeWatchStats(): Flow<List<com.aritraflix.app.domain.model.WatchStatsRecord>>
    fun observeAllWatchedStatuses(): Flow<List<WatchedStatus>>
    suspend fun ensureDefaultWatchlistSeeded()
    suspend fun createPlaylist(name: String, description: String = ""): Result<com.aritraflix.app.domain.model.Playlist>
    suspend fun deletePlaylist(playlistId: String)
    suspend fun addItemToPlaylist(playlistId: String, item: com.aritraflix.app.domain.model.PlaylistItem)
    suspend fun removeItemFromPlaylist(playlistId: String, mediaId: String)
    suspend fun updatePosterUrl(mediaId: String, posterUrl: String)
    suspend fun recordPlaybackDelta(
        mediaId: String,
        episodeId: String?,
        mediaType: MediaType,
        title: String,
        posterUrl: String?,
        genres: List<String>,
        qualityLabel: String,
        deltaMs: Long,
        durationMs: Long,
        isCompleted: Boolean
    )
    suspend fun syncWithConnectedProfiles(): Result<String>
}
