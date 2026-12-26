package com.aritraflix.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        AddonEntity::class,
        WatchProgressEntity::class,
        WatchedStatusEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AritraFlixDatabase : RoomDatabase() {
    abstract fun addonDao(): AddonDao
    abstract fun watchProgressDao(): WatchProgressDao
    abstract fun watchedStatusDao(): WatchedStatusDao
}
