package com.aritraflix.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "addons")
data class AddonEntity(
    @PrimaryKey val manifestUrl: String,
    val manifestJson: String,
    val isEnabled: Boolean = true,
    val sortOrder: Int = 0,
    val isDefault: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "watch_progress",
    primaryKeys = ["mediaId", "episodeKey"]
)
data class WatchProgressEntity(
    val mediaId: String,
    val episodeKey: String,
    val episodeId: String?,
    val mediaType: String,
    val title: String,
    val posterUrl: String?,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtMs: Long
)

@Entity(
    tableName = "watched_status",
    primaryKeys = ["mediaId", "episodeKey"]
)
data class WatchedStatusEntity(
    val mediaId: String,
    val episodeKey: String,
    val episodeId: String?,
    val mediaType: String,
    val isWatched: Boolean,
    val updatedAtMs: Long
)

@Entity(
    tableName = "watch_stats",
    primaryKeys = ["mediaId", "episodeKey"]
)
data class WatchStatsRecordEntity(
    val mediaId: String,
    val episodeKey: String,
    val episodeId: String?,
    val mediaType: String,
    val title: String,
    val posterUrl: String?,
    val genresCsv: String,
    val qualityLabel: String,
    val watchedMs: Long,
    val durationMs: Long,
    val isCompleted: Boolean,
    val updatedAtMs: Long
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String = "",
    val traktListId: Long? = null,
    val isDefault: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_items",
    primaryKeys = ["playlistId", "mediaId"]
)
data class PlaylistItemEntity(
    val playlistId: String,
    val mediaId: String,
    val mediaType: String,
    val title: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val year: Int?,
    val rating: Double?,
    val genresCsv: String,
    val imdbId: String?,
    val tmdbId: Int?,
    val addedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playback_resume_state",
    primaryKeys = ["mediaId", "episodeKey"]
)
data class PlaybackResumeStateEntity(
    val mediaId: String,
    val episodeKey: String,
    val stateJson: String,
    val updatedAtMs: Long
)

@Entity(tableName = "cloudstream_repos")
data class CloudstreamRepoEntity(
    @PrimaryKey val repoUrl: String,
    val name: String,
    val description: String = "",
    val iconUrl: String? = null,
    val pluginListsJson: String = "[]",
    val isEnabled: Boolean = true,
    val sortOrder: Int = 0,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "cloudstream_plugins")
data class CloudstreamPluginEntity(
    @PrimaryKey val pluginId: String,
    val repoUrl: String,
    val internalName: String,
    val name: String,
    val description: String = "",
    val pluginUrl: String,
    val iconUrl: String? = null,
    val authorsCsv: String = "",
    val tvTypesCsv: String = "",
    val language: String = "",
    val version: Int = 1,
    val status: Int = 1,
    val fileSize: Long = 0L,
    val fileHash: String = "",
    val isInstalled: Boolean = false,
    val isEnabled: Boolean = false,
    val localPath: String? = null,
    val providersJson: String = "[]",
    val updatedAtMs: Long = System.currentTimeMillis()
)

