package com.aritraflix.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AddonEntity::class,
        WatchProgressEntity::class,
        WatchedStatusEntity::class,
        WatchStatsRecordEntity::class,
        PlaylistEntity::class,
        PlaylistItemEntity::class,
        PlaybackResumeStateEntity::class,
        CloudstreamRepoEntity::class,
        CloudstreamPluginEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class AritraFlixDatabase : RoomDatabase() {
    abstract fun addonDao(): AddonDao
    abstract fun watchProgressDao(): WatchProgressDao
    abstract fun watchedStatusDao(): WatchedStatusDao
    abstract fun watchStatsDao(): WatchStatsDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun playbackResumeStateDao(): PlaybackResumeStateDao
    abstract fun cloudstreamDao(): CloudstreamDao

    companion object {
        /** Non-destructive migration preserving all existing add-ons, watch progress, and watched markers. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `watch_stats` (
                        `mediaId` TEXT NOT NULL,
                        `episodeKey` TEXT NOT NULL,
                        `episodeId` TEXT,
                        `mediaType` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `posterUrl` TEXT,
                        `genresCsv` TEXT NOT NULL,
                        `qualityLabel` TEXT NOT NULL,
                        `watchedMs` INTEGER NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`mediaId`, `episodeKey`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `playlists` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `traktListId` INTEGER,
                        `isDefault` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `playlist_items` (
                        `playlistId` TEXT NOT NULL,
                        `mediaId` TEXT NOT NULL,
                        `mediaType` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `posterUrl` TEXT,
                        `backdropUrl` TEXT,
                        `year` INTEGER,
                        `rating` REAL,
                        `genresCsv` TEXT NOT NULL,
                        `imdbId` TEXT,
                        `tmdbId` INTEGER,
                        `addedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`playlistId`, `mediaId`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `playback_resume_state` (
                        `mediaId` TEXT NOT NULL,
                        `episodeKey` TEXT NOT NULL,
                        `stateJson` TEXT NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`mediaId`, `episodeKey`)
                    )
                    """.trimIndent()
                )
            }
        }

        /** Non-destructive migration adding Cloudstream repository & plugin tables. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cloudstream_repos` (
                        `repoUrl` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `iconUrl` TEXT,
                        `pluginListsJson` TEXT NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`repoUrl`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cloudstream_plugins` (
                        `pluginId` TEXT NOT NULL,
                        `repoUrl` TEXT NOT NULL,
                        `internalName` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `pluginUrl` TEXT NOT NULL,
                        `iconUrl` TEXT,
                        `authorsCsv` TEXT NOT NULL,
                        `tvTypesCsv` TEXT NOT NULL,
                        `language` TEXT NOT NULL,
                        `version` INTEGER NOT NULL,
                        `status` INTEGER NOT NULL,
                        `fileSize` INTEGER NOT NULL,
                        `fileHash` TEXT NOT NULL,
                        `isInstalled` INTEGER NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `localPath` TEXT,
                        `providersJson` TEXT NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`pluginId`)
                    )
                    """.trimIndent()
                )
            }
        }
    }
}
