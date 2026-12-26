package com.aritraflix.app.data.local

import android.content.Context
import com.aritraflix.app.domain.model.CatalogRow
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lightweight on-disk snapshot of the last loaded Nuvio / add-on Home catalog rows.
 * Loaded strictly on [Dispatchers.IO] so repeat launches render real posters instantaneously
 * while fresh data refreshes silently in the background.
 */
@Singleton
class HomeCatalogCache @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json
) {
    private val cacheFile: File by lazy {
        File(context.filesDir, "home_catalog_cache.json")
    }

    suspend fun load(): List<CatalogRow> = withContext(Dispatchers.IO) {
        runCatching {
            if (!cacheFile.exists() || cacheFile.length() == 0L) return@withContext emptyList()
            json.decodeFromString<List<CatalogRow>>(cacheFile.readText())
        }.getOrDefault(emptyList())
    }

    suspend fun save(rows: List<CatalogRow>) = withContext(Dispatchers.IO) {
        if (rows.isEmpty()) return@withContext
        runCatching {
            val tmp = File(cacheFile.parentFile, "${cacheFile.name}.tmp")
            val trimmed = rows.take(12).map { row ->
                row.copy(items = row.items.take(24))
            }
            tmp.writeText(json.encodeToString(trimmed))
            tmp.renameTo(cacheFile)
        }
    }
}
