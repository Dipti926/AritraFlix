package com.aritraflix.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AddonDao {
    @Query("SELECT * FROM addons ORDER BY sortOrder ASC, updatedAtMs ASC")
    fun observeAll(): Flow<List<AddonEntity>>

    @Query("SELECT * FROM addons ORDER BY sortOrder ASC, updatedAtMs ASC")
    suspend fun getAll(): List<AddonEntity>

    @Query("SELECT COUNT(*) FROM addons")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AddonEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<AddonEntity>)

    @Update
    suspend fun updateAll(entities: List<AddonEntity>)

    @Query("UPDATE addons SET isEnabled = :enabled WHERE manifestUrl = :manifestUrl")
    suspend fun setEnabled(manifestUrl: String, enabled: Boolean)

    @Query("DELETE FROM addons WHERE manifestUrl = :manifestUrl")
    suspend fun delete(manifestUrl: String)
}

@Dao
interface WatchProgressDao {
    @Query("SELECT * FROM watch_progress ORDER BY updatedAtMs DESC LIMIT 200")
    fun observeAll(): Flow<List<WatchProgressEntity>>

    @Query("SELECT * FROM watch_progress ORDER BY updatedAtMs DESC LIMIT 500")
    suspend fun getAll(): List<WatchProgressEntity>

    @Query("SELECT * FROM watch_progress WHERE mediaId = :mediaId AND episodeKey = :episodeKey LIMIT 1")
    fun observeOne(mediaId: String, episodeKey: String): Flow<WatchProgressEntity?>

    @Query("SELECT * FROM watch_progress WHERE mediaId = :mediaId AND episodeKey = :episodeKey LIMIT 1")
    suspend fun getOne(mediaId: String, episodeKey: String): WatchProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WatchProgressEntity)

    @Query("UPDATE watch_progress SET posterUrl = :posterUrl WHERE mediaId = :mediaId")
    suspend fun updatePosterForMedia(mediaId: String, posterUrl: String)
}

@Dao
interface WatchedStatusDao {
    @Query("SELECT * FROM watched_status ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<WatchedStatusEntity>>

    @Query("SELECT * FROM watched_status ORDER BY updatedAtMs DESC")
    suspend fun getAll(): List<WatchedStatusEntity>

    @Query("SELECT isWatched FROM watched_status WHERE mediaId = :mediaId AND episodeKey = :episodeKey LIMIT 1")
    fun observeIsWatched(mediaId: String, episodeKey: String): Flow<Boolean?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WatchedStatusEntity)
}

@Dao
interface WatchStatsDao {
    @Query("SELECT * FROM watch_stats ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<WatchStatsRecordEntity>>

    @Query("SELECT * FROM watch_stats ORDER BY updatedAtMs DESC")
    suspend fun getAll(): List<WatchStatsRecordEntity>

    @Query("SELECT * FROM watch_stats WHERE mediaId = :mediaId AND episodeKey = :episodeKey LIMIT 1")
    suspend fun getOne(mediaId: String, episodeKey: String): WatchStatsRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WatchStatsRecordEntity)

    @Query("UPDATE watch_stats SET posterUrl = :posterUrl WHERE mediaId = :mediaId")
    suspend fun updatePosterForMedia(mediaId: String, posterUrl: String)
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY isDefault DESC, updatedAtMs DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists ORDER BY isDefault DESC, updatedAtMs DESC")
    suspend fun getPlaylists(): List<PlaylistEntity>

    @Query("SELECT * FROM playlists WHERE id = :id LIMIT 1")
    suspend fun getPlaylist(id: String): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE traktListId = :traktListId LIMIT 1")
    suspend fun getPlaylistByTraktId(traktListId: Long): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun getPlaylistByName(name: String): PlaylistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(entity: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: String)

    @Query("SELECT * FROM playlist_items ORDER BY addedAtMs DESC")
    fun observeAllItems(): Flow<List<PlaylistItemEntity>>

    @Query("SELECT * FROM playlist_items ORDER BY addedAtMs DESC")
    suspend fun getAllItems(): List<PlaylistItemEntity>

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY addedAtMs DESC")
    suspend fun getItemsForPlaylist(playlistId: String): List<PlaylistItemEntity>

    @Query("SELECT playlistId FROM playlist_items WHERE mediaId = :mediaId")
    fun observePlaylistIdsForMedia(mediaId: String): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(item: PlaylistItemEntity)

    @Query("UPDATE playlist_items SET posterUrl = :posterUrl WHERE mediaId = :mediaId")
    suspend fun updatePosterForMedia(mediaId: String, posterUrl: String)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId AND mediaId = :mediaId")
    suspend fun deleteItem(playlistId: String, mediaId: String)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId")
    suspend fun deleteAllItemsInPlaylist(playlistId: String)
}

@Dao
interface PlaybackResumeStateDao {
    @Query("SELECT * FROM playback_resume_state WHERE mediaId = :mediaId AND episodeKey = :episodeKey LIMIT 1")
    suspend fun getOne(mediaId: String, episodeKey: String): PlaybackResumeStateEntity?

    @Query("SELECT * FROM playback_resume_state ORDER BY updatedAtMs DESC LIMIT 100")
    fun observeAll(): Flow<List<PlaybackResumeStateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PlaybackResumeStateEntity)
}

@Dao
interface CloudstreamDao {
    @Query("SELECT * FROM cloudstream_repos ORDER BY sortOrder ASC, updatedAtMs ASC")
    fun observeRepos(): Flow<List<CloudstreamRepoEntity>>

    @Query("SELECT * FROM cloudstream_repos ORDER BY sortOrder ASC, updatedAtMs ASC")
    suspend fun getRepos(): List<CloudstreamRepoEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRepo(entity: CloudstreamRepoEntity)

    @Query("UPDATE cloudstream_repos SET isEnabled = :enabled, updatedAtMs = :now WHERE repoUrl = :repoUrl")
    suspend fun setRepoEnabled(repoUrl: String, enabled: Boolean, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM cloudstream_repos WHERE repoUrl = :repoUrl")
    suspend fun deleteRepo(repoUrl: String)

    @Query("SELECT * FROM cloudstream_plugins ORDER BY name COLLATE NOCASE ASC")
    fun observeAllPlugins(): Flow<List<CloudstreamPluginEntity>>

    @Query("SELECT * FROM cloudstream_plugins WHERE repoUrl = :repoUrl ORDER BY name COLLATE NOCASE ASC")
    suspend fun getPluginsForRepo(repoUrl: String): List<CloudstreamPluginEntity>

    @Query("SELECT * FROM cloudstream_plugins WHERE pluginId = :pluginId LIMIT 1")
    suspend fun getPlugin(pluginId: String): CloudstreamPluginEntity?

    @Query("SELECT * FROM cloudstream_plugins WHERE isEnabled = 1 ORDER BY name COLLATE NOCASE ASC")
    suspend fun getEnabledPlugins(): List<CloudstreamPluginEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlugin(entity: CloudstreamPluginEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlugins(entities: List<CloudstreamPluginEntity>)

    @Query("DELETE FROM cloudstream_plugins WHERE repoUrl = :repoUrl")
    suspend fun deletePluginsForRepo(repoUrl: String)

    @Query("UPDATE cloudstream_plugins SET isEnabled = :enabled, updatedAtMs = :now WHERE repoUrl = :repoUrl")
    suspend fun setAllPluginsEnabledInRepo(repoUrl: String, enabled: Boolean, now: Long = System.currentTimeMillis())
}

