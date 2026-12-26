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
