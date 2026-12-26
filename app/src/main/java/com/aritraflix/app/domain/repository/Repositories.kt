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
    suspend fun fetchMeta(type: MediaType, id: String, preferredAddonUrl: String? = null): MediaDetails?
    fun getCachedStreams(type: MediaType, id: String): List<StreamSource>?
    fun observeStreamsProgressive(type: MediaType, id: String, forceRefresh: Boolean = false): Flow<StreamSearchProgress>
    suspend fun fetchStreams(type: MediaType, id: String): List<StreamSource>
    suspend fun fetchSubtitles(type: MediaType, id: String): List<SubtitleTrack>
}

interface WatchHistoryRepository {
    fun observeProgress(mediaId: String, episodeId: String? = null): Flow<WatchProgress?>
    fun observeAllProgress(): Flow<List<WatchProgress>>
    suspend fun saveProgress(progress: WatchProgress)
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
}
