package com.aritraflix.app.domain.usecase

import com.aritraflix.app.domain.model.GenreStat
import com.aritraflix.app.domain.model.LibraryStats
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.QualityStat
import com.aritraflix.app.domain.model.WatchProgress
import com.aritraflix.app.domain.model.WatchStatsRecord
import com.aritraflix.app.domain.model.WatchedStatus
import kotlin.math.roundToInt

/**
 * Pure Kotlin calculator deriving watch hours, favorite genres, most-watched resolution/quality,
 * and finished movie/series counts from local watch stats, progress, and watched markers.
 */
object LibraryStatsCalculator {

    private val qualityOrder = listOf("4K", "1080p", "720p", "480p", "Other")

    fun normalizeQuality(resolution: String?, tags: List<String> = emptyList()): String {
        val haystack = buildString {
            append(resolution.orEmpty())
            if (tags.isNotEmpty()) {
                append(' ')
                append(tags.joinToString(" "))
            }
        }.lowercase()

        return when {
            "2160" in haystack || "4k" in haystack || "uhd" in haystack -> "4K"
            "1080" in haystack || "fhd" in haystack || "fullhd" in haystack -> "1080p"
            "720" in haystack || Regex("""\bhd\b""").containsMatchIn(haystack) -> "720p"
            "480" in haystack || "576" in haystack || "360" in haystack || Regex("""\bsd\b""").containsMatchIn(haystack) -> "480p"
            else -> "Other"
        }
    }

    fun formatWatchHours(totalMs: Long): String {
        if (totalMs <= 0L) return "0m"
        val totalMinutes = (totalMs / 60_000L).toInt()
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours == 0 -> "${minutes}m"
            minutes == 0 -> "${hours}h"
            else -> "${hours}h ${minutes}m"
        }
    }

    fun compute(
        statsRecords: List<WatchStatsRecord>,
        progressList: List<WatchProgress>,
        watchedList: List<WatchedStatus>
    ): LibraryStats {
        // Total watch time: use tracked cumulative delta when available, otherwise fall back to saved positionMs
        val recordedKeys = statsRecords.map { "${it.mediaId}|${it.episodeId.orEmpty()}" }.toSet()
        val recordedMs = statsRecords.sumOf { it.watchedMs.coerceAtLeast(0L) }
        val legacyProgressMs = progressList
            .filter { "${it.mediaId}|${it.episodeId.orEmpty()}" !in recordedKeys }
            .sumOf { it.positionMs.coerceAtLeast(0L) }
        val totalWatchTimeMs = recordedMs + legacyProgressMs

        // Finished movie & series IDs (distinct titles!)
        val finishedMovies = LinkedHashSet<String>()
        val finishedSeries = LinkedHashSet<String>()

        watchedList.filter { it.isWatched }.forEach { status ->
            if (status.mediaType == MediaType.SERIES) finishedSeries.add(status.mediaId)
            else finishedMovies.add(status.mediaId)
        }
        statsRecords.filter { it.isCompleted }.forEach { rec ->
            if (rec.mediaType == MediaType.SERIES) finishedSeries.add(rec.mediaId)
            else finishedMovies.add(rec.mediaId)
        }
        progressList.filter { it.progressFraction >= 0.85f }.forEach { prog ->
            if (prog.mediaType == MediaType.SERIES) finishedSeries.add(prog.mediaId)
            else finishedMovies.add(prog.mediaId)
        }

        val allFinishedIds = finishedMovies + finishedSeries

        // Currently playing / watching (distinct media titles with progress between 1% and <85% and not finished)
        val inProgressIds = progressList
            .filter { it.positionMs > 10_000L && it.progressFraction < 0.85f && it.mediaId !in allFinishedIds }
            .map { it.mediaId }
            .toSet()

        // Favorite genres (counted once per distinct title to avoid skewing by long TV series!)
        val genreByMedia = HashMap<String, Set<String>>()
        statsRecords.forEach { rec ->
            val cleaned = rec.genres.map { it.trim() }.filter { it.isNotBlank() }.toSet()
            if (cleaned.isNotEmpty()) {
                genreByMedia[rec.mediaId] = (genreByMedia[rec.mediaId].orEmpty() + cleaned)
            }
        }
        val genreCounts = HashMap<String, Int>()
        genreByMedia.values.forEach { genres ->
            genres.forEach { g -> genreCounts[g] = (genreCounts[g] ?: 0) + 1 }
        }
        val maxGenreCount = genreCounts.values.maxOrNull()?.coerceAtLeast(1) ?: 1
        val favoriteGenres = genreCounts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(5)
            .map { (genre, count) ->
                GenreStat(
                    genre = genre,
                    count = count,
                    shareFraction = (count.toFloat() / maxGenreCount.toFloat()).coerceIn(0f, 1f)
                )
            }

        // Quality breakdown (weighted by watch sessions / records)
        val qualityCounts = HashMap<String, Int>()
        statsRecords.forEach { rec ->
            val bucket = normalizeQuality(rec.qualityLabel)
            qualityCounts[bucket] = (qualityCounts[bucket] ?: 0) + 1
        }
        val totalQualityEntries = qualityCounts.values.sum().coerceAtLeast(1)
        val qualityBreakdown = qualityCounts.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenBy { qualityOrder.indexOf(it.key).takeIf { idx -> idx >= 0 } ?: 99 }
            )
            .map { (q, count) ->
                QualityStat(
                    quality = q,
                    count = count,
                    shareFraction = ((count.toFloat() / totalQualityEntries.toFloat()) * 100f).roundToInt() / 100f
                )
            }

        val topQuality = qualityBreakdown
            .firstOrNull { it.quality != "Other" }?.quality
            ?: qualityBreakdown.firstOrNull()?.quality
            ?: "—"

        return LibraryStats(
            totalWatchTimeMs = totalWatchTimeMs,
            totalTitlesFinished = allFinishedIds.size,
            moviesFinished = finishedMovies.size,
            seriesFinished = finishedSeries.size,
            inProgressCount = inProgressIds.size,
            topQuality = topQuality,
            favoriteGenres = favoriteGenres,
            qualityBreakdown = qualityBreakdown
        )
    }
}
