package com.aritraflix.app.data.repository

import com.aritraflix.app.data.local.PlaylistDao
import com.aritraflix.app.data.local.PlaylistEntity
import com.aritraflix.app.data.local.PlaylistItemEntity
import com.aritraflix.app.data.local.WatchStatsDao
import com.aritraflix.app.data.local.WatchStatsRecordEntity
import com.aritraflix.app.data.local.WatchedStatusDao
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.Playlist
import com.aritraflix.app.domain.model.PlaylistItem
import com.aritraflix.app.domain.model.WatchStatsRecord
import com.aritraflix.app.domain.model.WatchedStatus
import com.aritraflix.app.domain.repository.LibraryRepository
import com.aritraflix.app.domain.repository.TrackingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryRepositoryImpl @Inject constructor(
    private val playlistDao: PlaylistDao,
    private val watchStatsDao: WatchStatsDao,
    private val watchedStatusDao: WatchedStatusDao,
    private val trackingRepository: TrackingRepository
) : LibraryRepository {

    override fun observePlaylists(): Flow<List<Playlist>> =
        combine(
            playlistDao.observePlaylists(),
            playlistDao.observeAllItems()
        ) { playlists, allItems ->
            val itemsByList = allItems.groupBy { it.playlistId }
            playlists.map { entity ->
                Playlist(
                    id = entity.id,
                    name = entity.name,
                    description = entity.description,
                    traktListId = entity.traktListId,
                    isDefault = entity.isDefault,
                    items = itemsByList[entity.id].orEmpty().map { it.toDomain() },
                    updatedAtMs = entity.updatedAtMs
                )
            }
        }

    override fun observePlaylistIdsForMedia(mediaId: String): Flow<Set<String>> =
        playlistDao.observePlaylistIdsForMedia(mediaId).map { it.toSet() }

    override fun observeWatchStats(): Flow<List<WatchStatsRecord>> =
        watchStatsDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeAllWatchedStatuses(): Flow<List<WatchedStatus>> =
        watchedStatusDao.observeAll().map { list ->
            list.map {
                WatchedStatus(
                    mediaId = it.mediaId,
                    episodeId = it.episodeId,
                    mediaType = MediaType.fromApi(it.mediaType),
                    isWatched = it.isWatched,
                    updatedAtMs = it.updatedAtMs
                )
            }
        }

    override suspend fun ensureDefaultWatchlistSeeded() = withContext(Dispatchers.IO) {
        if (playlistDao.getPlaylist(DEFAULT_WATCHLIST_ID) == null) {
            playlistDao.upsertPlaylist(
                PlaylistEntity(
                    id = DEFAULT_WATCHLIST_ID,
                    name = "Watchlist",
                    description = "Saved titles synced with Trakt, Simkl & Nuvio Library",
                    isDefault = true
                )
            )
        }
    }

    override suspend fun createPlaylist(name: String, description: String): Result<Playlist> =
        withContext(Dispatchers.IO) {
            runCatching {
                val trimmed = name.trim()
                require(trimmed.isNotBlank()) { "Playlist name cannot be empty." }
                val existing = playlistDao.getPlaylistByName(trimmed)
                if (existing != null) {
                    error("A playlist named \"$trimmed\" already exists.")
                }
                val traktId = runCatching {
                    trackingRepository.createRemoteTraktList(trimmed, description.trim())
                }.getOrNull()
                val entity = PlaylistEntity(
                    id = UUID.randomUUID().toString(),
                    name = trimmed,
                    description = description.trim(),
                    traktListId = traktId,
                    isDefault = false,
                    createdAtMs = System.currentTimeMillis(),
                    updatedAtMs = System.currentTimeMillis()
                )
                playlistDao.upsertPlaylist(entity)
                Playlist(
                    id = entity.id,
                    name = entity.name,
                    description = entity.description,
                    traktListId = entity.traktListId,
                    isDefault = entity.isDefault,
                    items = emptyList(),
                    updatedAtMs = entity.updatedAtMs
                )
            }
        }

    override suspend fun deletePlaylist(playlistId: String) = withContext(Dispatchers.IO) {
        val existing = playlistDao.getPlaylist(playlistId) ?: return@withContext
        if (existing.isDefault) return@withContext
        playlistDao.deleteAllItemsInPlaylist(playlistId)
        playlistDao.deletePlaylist(playlistId)
    }

    override suspend fun addItemToPlaylist(playlistId: String, item: PlaylistItem): Unit =
        withContext(Dispatchers.IO) {
            ensureDefaultWatchlistSeeded()
            val playlist = playlistDao.getPlaylist(playlistId) ?: return@withContext
            val now = System.currentTimeMillis()
            playlistDao.upsertItem(
                PlaylistItemEntity(
                    playlistId = playlistId,
                    mediaId = item.mediaId,
                    mediaType = item.mediaType.apiValue,
                    title = item.title,
                    posterUrl = item.posterUrl,
                    backdropUrl = item.backdropUrl,
                    year = item.year,
                    rating = item.rating,
                    genresCsv = item.genres.joinToString(","),
                    imdbId = item.imdbId,
                    tmdbId = item.tmdbId,
                    addedAtMs = now
                )
            )
            playlistDao.upsertPlaylist(playlist.copy(updatedAtMs = now))

            // Ensure Trakt list exists if connected
            var traktListId = playlist.traktListId
            if (!playlist.isDefault && traktListId == null) {
                traktListId = runCatching {
                    trackingRepository.createRemoteTraktList(playlist.name, playlist.description)
                }.getOrNull()
                if (traktListId != null) {
                    playlistDao.upsertPlaylist(playlist.copy(traktListId = traktListId, updatedAtMs = now))
                }
            }
            runCatching {
                trackingRepository.pushItemToRemoteLists(
                    item = item,
                    traktListId = traktListId,
                    isDefaultWatchlist = playlist.isDefault,
                    remove = false
                )
            }
            Unit
        }

    override suspend fun removeItemFromPlaylist(playlistId: String, mediaId: String): Unit =
        withContext(Dispatchers.IO) {
            val playlist = playlistDao.getPlaylist(playlistId) ?: return@withContext
            val existingItem = playlistDao.getItemsForPlaylist(playlistId)
                .firstOrNull { it.mediaId == mediaId }
            playlistDao.deleteItem(playlistId, mediaId)
            playlistDao.upsertPlaylist(playlist.copy(updatedAtMs = System.currentTimeMillis()))

            if (existingItem != null) {
                runCatching {
                    trackingRepository.pushItemToRemoteLists(
                        item = existingItem.toDomain(),
                        traktListId = playlist.traktListId,
                        isDefaultWatchlist = playlist.isDefault,
                        remove = true
                    )
                }
            }
            Unit
        }

    override suspend fun updatePosterUrl(mediaId: String, posterUrl: String) = withContext(Dispatchers.IO) {
        val normalized = com.aritraflix.app.core.PosterUrlResolver.normalizeUrl(posterUrl) ?: return@withContext
        watchStatsDao.updatePosterForMedia(mediaId, normalized)
        playlistDao.updatePosterForMedia(mediaId, normalized)
    }

    override suspend fun recordPlaybackDelta(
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
    ) = withContext(Dispatchers.IO) {
        val epKey = episodeId.orEmpty()
        val prev = watchStatsDao.getOne(mediaId, epKey)
        val safeDelta = deltaMs.coerceIn(0L, 10 * 60_000L) // Guard against giant seek jumps
        val mergedGenres = (prev?.genresCsv?.split(',')?.filter { it.isNotBlank() }.orEmpty() + genres)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(",")
        val resolvedQuality = qualityLabel.ifBlank { prev?.qualityLabel ?: "Other" }
        val resolvedPoster = com.aritraflix.app.core.PosterUrlResolver.normalizeUrl(posterUrl)
            ?: com.aritraflix.app.core.PosterUrlResolver.normalizeUrl(prev?.posterUrl)
            ?: com.aritraflix.app.core.PosterUrlResolver.metahubPosterUrl(mediaId)

        watchStatsDao.upsert(
            WatchStatsRecordEntity(
                mediaId = mediaId,
                episodeKey = epKey,
                episodeId = episodeId,
                mediaType = mediaType.apiValue,
                title = title.ifBlank { prev?.title.orEmpty() },
                posterUrl = resolvedPoster,
                genresCsv = mergedGenres,
                qualityLabel = resolvedQuality,
                watchedMs = (prev?.watchedMs ?: 0L) + safeDelta,
                durationMs = maxOf(durationMs, prev?.durationMs ?: 0L),
                isCompleted = (prev?.isCompleted == true) || isCompleted,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    override suspend fun syncWithConnectedProfiles(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            ensureDefaultWatchlistSeeded()
            val accounts = trackingRepository.observeAccountStatuses().first()
            val connectedProviders = accounts.filter { it.isConnected }.map { it.provider.displayName }

            if (connectedProviders.isEmpty()) {
                return@runCatching "Nuvio Library saved locally. Connect Trakt or Simkl in Settings to cloud-sync."
            }

            // 1. Push any local playlists/items to Trakt & Simkl
            val localPlaylists = playlistDao.getPlaylists()
            for (playlist in localPlaylists) {
                var traktId = playlist.traktListId
                if (!playlist.isDefault && traktId == null) {
                    traktId = runCatching {
                        trackingRepository.createRemoteTraktList(playlist.name, playlist.description)
                    }.getOrNull()
                    if (traktId != null) {
                        playlistDao.upsertPlaylist(playlist.copy(traktListId = traktId))
                    }
                }
                val items = playlistDao.getItemsForPlaylist(playlist.id)
                for (item in items) {
                    runCatching {
                        trackingRepository.pushItemToRemoteLists(
                            item = item.toDomain(),
                            traktListId = traktId,
                            isDefaultWatchlist = playlist.isDefault,
                            remove = false
                        )
                    }
                }
            }

            // 2. Pull remote Trakt & Simkl lists and merge into local Nuvio Library
            val remotePlaylists = trackingRepository.fetchRemoteLibraryPlaylists()
            var mergedItemsCount = 0
            for (remote in remotePlaylists) {
                val targetLocal = when {
                    remote.isDefault -> playlistDao.getPlaylist(DEFAULT_WATCHLIST_ID)
                    remote.traktListId != null -> playlistDao.getPlaylistByTraktId(remote.traktListId)
                        ?: playlistDao.getPlaylistByName(remote.name)
                    else -> playlistDao.getPlaylistByName(remote.name)
                }
                val targetId = if (targetLocal != null) {
                    if (remote.traktListId != null && targetLocal.traktListId == null) {
                        playlistDao.upsertPlaylist(targetLocal.copy(traktListId = remote.traktListId, updatedAtMs = System.currentTimeMillis()))
                    }
                    targetLocal.id
                } else {
                    val createdId = remote.id
                    playlistDao.upsertPlaylist(
                        PlaylistEntity(
                            id = createdId,
                            name = remote.name,
                            description = remote.description,
                            traktListId = remote.traktListId,
                            isDefault = remote.isDefault,
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                    createdId
                }

                val existingIds = playlistDao.getItemsForPlaylist(targetId).map { it.mediaId }.toSet()
                for (item in remote.items) {
                    if (item.mediaId !in existingIds) {
                        playlistDao.upsertItem(
                            PlaylistItemEntity(
                                playlistId = targetId,
                                mediaId = item.mediaId,
                                mediaType = item.mediaType.apiValue,
                                title = item.title,
                                posterUrl = item.posterUrl,
                                backdropUrl = item.backdropUrl,
                                year = item.year,
                                rating = item.rating,
                                genresCsv = item.genres.joinToString(","),
                                imdbId = item.imdbId,
                                tmdbId = item.tmdbId,
                                addedAtMs = item.addedAtMs
                            )
                        )
                        mergedItemsCount++
                    }
                }
            }

            "Synced with ${connectedProviders.joinToString(" & ")} + Nuvio Library ($mergedItemsCount new items)"
        }
    }

    private fun PlaylistItemEntity.toDomain() = PlaylistItem(
        playlistId = playlistId,
        mediaId = mediaId,
        mediaType = MediaType.fromApi(mediaType),
        title = title,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        year = year,
        rating = rating,
        genres = genresCsv.split(',').map { it.trim() }.filter { it.isNotBlank() },
        imdbId = imdbId,
        tmdbId = tmdbId,
        addedAtMs = addedAtMs
    )

    private fun WatchStatsRecordEntity.toDomain() = WatchStatsRecord(
        mediaId = mediaId,
        episodeId = episodeId,
        mediaType = MediaType.fromApi(mediaType),
        title = title,
        posterUrl = posterUrl,
        genres = genresCsv.split(',').map { it.trim() }.filter { it.isNotBlank() },
        qualityLabel = qualityLabel,
        watchedMs = watchedMs,
        durationMs = durationMs,
        isCompleted = isCompleted,
        updatedAtMs = updatedAtMs
    )

    companion object {
        const val DEFAULT_WATCHLIST_ID = "watchlist-default"
    }
}
