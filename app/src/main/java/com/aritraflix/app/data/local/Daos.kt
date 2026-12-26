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
    @Query("SELECT * FROM watch_progress ORDER BY updatedAtMs DESC LIMIT 30")
    fun observeAll(): Flow<List<WatchProgressEntity>>

    @Query("SELECT * FROM watch_progress WHERE mediaId = :mediaId AND episodeKey = :episodeKey LIMIT 1")
    fun observeOne(mediaId: String, episodeKey: String): Flow<WatchProgressEntity?>

    @Query("SELECT * FROM watch_progress WHERE mediaId = :mediaId AND episodeKey = :episodeKey LIMIT 1")
    suspend fun getOne(mediaId: String, episodeKey: String): WatchProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WatchProgressEntity)
}

@Dao
interface WatchedStatusDao {
    @Query("SELECT isWatched FROM watched_status WHERE mediaId = :mediaId AND episodeKey = :episodeKey LIMIT 1")
    fun observeIsWatched(mediaId: String, episodeKey: String): Flow<Boolean?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WatchedStatusEntity)
}
