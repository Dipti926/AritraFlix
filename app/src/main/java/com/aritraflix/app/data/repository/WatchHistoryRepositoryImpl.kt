package com.aritraflix.app.data.repository

import com.aritraflix.app.data.local.WatchProgressDao
import com.aritraflix.app.data.local.WatchProgressEntity
import com.aritraflix.app.data.local.WatchedStatusDao
import com.aritraflix.app.data.local.WatchedStatusEntity
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.WatchProgress
import com.aritraflix.app.domain.model.WatchedStatus
import com.aritraflix.app.domain.repository.WatchHistoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WatchHistoryRepositoryImpl @Inject constructor(
    private val progressDao: WatchProgressDao,
    private val watchedDao: WatchedStatusDao
) : WatchHistoryRepository {

    override fun observeProgress(mediaId: String, episodeId: String?): Flow<WatchProgress?> =
        progressDao.observeOne(mediaId, episodeId.orEmpty()).map { it?.toDomain() }

    override fun observeAllProgress(): Flow<List<WatchProgress>> =
        progressDao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun saveProgress(progress: WatchProgress) {
        val episodeKey = progress.episodeId.orEmpty()
        val existing = progressDao.getOne(progress.mediaId, episodeKey)
        val mergedPoster = com.aritraflix.app.core.PosterUrlResolver.normalizeUrl(progress.posterUrl)
            ?: com.aritraflix.app.core.PosterUrlResolver.normalizeUrl(existing?.posterUrl)
            ?: com.aritraflix.app.core.PosterUrlResolver.metahubPosterUrl(progress.mediaId)

        val (resolvedPos, resolvedDur) = if (
            existing != null &&
            existing.durationMs > 100_000L &&
            progress.durationMs in 1L..100_000L
        ) {
            val fraction = (progress.positionMs.toFloat() / progress.durationMs.toFloat()).coerceIn(0f, 1f)
            (fraction * existing.durationMs).toLong() to existing.durationMs
        } else {
            progress.positionMs to progress.durationMs
        }

        progressDao.upsert(
            WatchProgressEntity(
                mediaId = progress.mediaId,
                episodeKey = episodeKey,
                episodeId = progress.episodeId,
                mediaType = progress.mediaType.apiValue,
                title = progress.title.ifBlank { existing?.title.orEmpty() },
                posterUrl = mergedPoster,
                positionMs = resolvedPos,
                durationMs = resolvedDur,
                updatedAtMs = progress.updatedAtMs
            )
        )
    }

    override suspend fun updatePosterUrl(mediaId: String, posterUrl: String) {
        val normalized = com.aritraflix.app.core.PosterUrlResolver.normalizeUrl(posterUrl) ?: return
        progressDao.updatePosterForMedia(mediaId, normalized)
    }

    override suspend fun getProgress(mediaId: String, episodeId: String?): WatchProgress? =
        progressDao.getOne(mediaId, episodeId.orEmpty())?.toDomain()

    override fun observeWatchedStatus(mediaId: String, episodeId: String?): Flow<Boolean> =
        watchedDao.observeIsWatched(mediaId, episodeId.orEmpty()).map { it == true }

    override suspend fun setWatchedStatus(status: WatchedStatus) {
        watchedDao.upsert(
            WatchedStatusEntity(
                mediaId = status.mediaId,
                episodeKey = status.episodeId.orEmpty(),
                episodeId = status.episodeId,
                mediaType = status.mediaType.apiValue,
                isWatched = status.isWatched,
                updatedAtMs = status.updatedAtMs
            )
        )
    }

    private fun WatchProgressEntity.toDomain() = WatchProgress(
        mediaId = mediaId,
        episodeId = episodeId,
        mediaType = MediaType.fromApi(mediaType),
        title = title,
        posterUrl = posterUrl,
        positionMs = positionMs,
        durationMs = durationMs,
        updatedAtMs = updatedAtMs
    )
}
