package com.aritraflix.app.data.local

import com.aritraflix.app.domain.model.PlaybackResumeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists a complete per-title / per-episode playback snapshot (stream source, external subtitles,
 * selected audio track, selected subtitle track/URL, subtitle style, night mode, and dialogue
 * amplification) in Room so resuming from Home ("Now Watching") or Detail restores every selection
 * seamlessly without forcing the user to re-pick anything.
 */
@Singleton
class PlaybackResumeStore @Inject constructor(
    private val dao: PlaybackResumeStateDao,
    private val json: Json
) {
    fun observeAll(): Flow<Map<String, PlaybackResumeState>> =
        dao.observeAll().map { entities ->
            buildMap {
                entities.forEach { entity ->
                    runCatching { json.decodeFromString<PlaybackResumeState>(entity.stateJson) }
                        .getOrNull()
                        ?.let { put(keyFor(entity.mediaId, entity.episodeKey), it) }
                }
            }
        }

    suspend fun get(mediaId: String, episodeId: String?): PlaybackResumeState? =
        withContext(Dispatchers.IO) {
            val entity = dao.getOne(mediaId, episodeId.orEmpty()) ?: return@withContext null
            runCatching { json.decodeFromString<PlaybackResumeState>(entity.stateJson) }.getOrNull()
        }

    suspend fun save(state: PlaybackResumeState) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val stamped = state.copy(updatedAtMs = now)
        runCatching {
            dao.upsert(
                PlaybackResumeStateEntity(
                    mediaId = stamped.mediaId,
                    episodeKey = stamped.episodeId.orEmpty(),
                    stateJson = json.encodeToString(stamped),
                    updatedAtMs = now
                )
            )
        }
    }

    suspend fun update(
        mediaId: String,
        episodeId: String?,
        transform: (PlaybackResumeState) -> PlaybackResumeState
    ) = withContext(Dispatchers.IO) {
        val current = get(mediaId, episodeId) ?: PlaybackResumeState(mediaId = mediaId, episodeId = episodeId)
        save(transform(current))
    }

    companion object {
        fun keyFor(mediaId: String, episodeId: String?): String =
            "$mediaId:${episodeId.orEmpty()}"
    }
}
