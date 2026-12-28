package com.aritraflix.app.data.local

import android.content.Context
import com.aritraflix.app.domain.model.MediaDetails
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class CachedMediaDetailsEntry(
    val details: MediaDetails,
    val cachedAtMs: Long,
    val tmdbConfigVersion: Long = 0L
)

/**
 * Lightweight persistent cache for enriched [MediaDetails] objects so revisiting a title
 * renders Director, Runtime, Content Rating, Cast, Trailers, and Similar titles instantaneously
 * with zero Room schema migration overhead.
 */
@Singleton
class MediaDetailsCache @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json
) {
    private val cacheFile: File by lazy {
        File(context.filesDir, "media_details_cache.json")
    }
    private val memory = ConcurrentHashMap<String, CachedMediaDetailsEntry>()
    private val ioMutex = Mutex()
    @Volatile
    private var loadedFromDisk = false

    private suspend fun ensureLoaded() {
        if (loadedFromDisk) return
        ioMutex.withLock {
            if (loadedFromDisk) return
            runCatching {
                if (cacheFile.exists() && cacheFile.length() > 0L) {
                    val decoded = json.decodeFromString<Map<String, CachedMediaDetailsEntry>>(cacheFile.readText())
                    val now = System.currentTimeMillis()
                    decoded.forEach { (k, v) ->
                        if (now - v.cachedAtMs <= CACHE_TTL_MS) {
                            memory[k] = v
                        }
                    }
                }
            }
            loadedFromDisk = true
        }
    }

    suspend fun get(
        key: String,
        currentTmdbVersion: Long,
        requireTmdbIfActive: Boolean
    ): MediaDetails? = withContext(Dispatchers.IO) {
        ensureLoaded()
        val entry = memory[key] ?: return@withContext null
        val ageMs = System.currentTimeMillis() - entry.cachedAtMs
        if (ageMs > CACHE_TTL_MS) {
            memory.remove(key)
            return@withContext null
        }
        if (requireTmdbIfActive && !entry.details.isTmdbEnriched && entry.tmdbConfigVersion != currentTmdbVersion) {
            return@withContext null
        }
        entry.details
    }

    suspend fun put(
        key: String,
        details: MediaDetails,
        tmdbVersion: Long
    ) = withContext(Dispatchers.IO) {
        ensureLoaded()
        memory[key] = CachedMediaDetailsEntry(
            details = details,
            cachedAtMs = System.currentTimeMillis(),
            tmdbConfigVersion = tmdbVersion
        )
        persistTrimmed()
    }

    suspend fun invalidateNonTmdbEnriched() = withContext(Dispatchers.IO) {
        ensureLoaded()
        val removed = memory.entries.removeIf { !it.value.details.isTmdbEnriched }
        if (removed) {
            persistTrimmed()
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            memory.clear()
            loadedFromDisk = true
            runCatching { if (cacheFile.exists()) cacheFile.delete() }
        }
    }

    private suspend fun persistTrimmed() {
        ioMutex.withLock {
            runCatching {
                if (memory.size > MAX_ENTRIES) {
                    val keepKeys = memory.entries
                        .sortedByDescending { it.value.cachedAtMs }
                        .take(MAX_ENTRIES)
                        .map { it.key }
                        .toSet()
                    memory.keys.retainAll(keepKeys)
                }
                val tmp = File(cacheFile.parentFile, "${cacheFile.name}.tmp")
                tmp.writeText(json.encodeToString(memory.toMap()))
                tmp.renameTo(cacheFile)
            }
        }
    }

    companion object {
        private const val CACHE_TTL_MS = 24 * 60 * 60_000L
        private const val MAX_ENTRIES = 60
    }
}
