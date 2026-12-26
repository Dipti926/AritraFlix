package com.aritraflix.app

import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.WatchProgress
import com.aritraflix.app.domain.model.WatchStatsRecord
import com.aritraflix.app.domain.model.WatchedStatus
import com.aritraflix.app.domain.usecase.LibraryStatsCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryStatsCalculatorTest {

    @Test
    fun `normalizes resolution and tag strings into quality buckets`() {
        assertEquals("4K", LibraryStatsCalculator.normalizeQuality("2160p", emptyList()))
        assertEquals("4K", LibraryStatsCalculator.normalizeQuality("Auto", listOf("4K", "HDR")))
        assertEquals("1080p", LibraryStatsCalculator.normalizeQuality("1080p", listOf("HEVC")))
        assertEquals("720p", LibraryStatsCalculator.normalizeQuality("720p", emptyList()))
        assertEquals("480p", LibraryStatsCalculator.normalizeQuality("SD", emptyList()))
        assertEquals("Other", LibraryStatsCalculator.normalizeQuality("Unknown", emptyList()))
    }

    @Test
    fun `formats watch hours cleanly`() {
        assertEquals("0m", LibraryStatsCalculator.formatWatchHours(0L))
        assertEquals("45m", LibraryStatsCalculator.formatWatchHours(45L * 60_000L))
        assertEquals("2h", LibraryStatsCalculator.formatWatchHours(120L * 60_000L))
        assertEquals("3h 15m", LibraryStatsCalculator.formatWatchHours(195L * 60_000L))
    }

    @Test
    fun `computes watch hours, distinct genre ranks, quality preference, and finished counts`() {
        val records = listOf(
            WatchStatsRecord(
                mediaId = "m1",
                mediaType = MediaType.MOVIE,
                title = "Movie One",
                genres = listOf("Sci-Fi", "Action"),
                qualityLabel = "4K",
                watchedMs = 2L * 3_600_000L,
                durationMs = 2L * 3_600_000L,
                isCompleted = true
            ),
            WatchStatsRecord(
                mediaId = "m2",
                mediaType = MediaType.MOVIE,
                title = "Movie Two",
                genres = listOf("Sci-Fi", "Drama"),
                qualityLabel = "4K",
                watchedMs = 90L * 60_000L,
                durationMs = 100L * 60_000L,
                isCompleted = true
            ),
            // Two episodes of the same series should count Sci-Fi ONCE for genre, but both for quality sessions
            WatchStatsRecord(
                mediaId = "s1",
                episodeId = "s1:1:1",
                mediaType = MediaType.SERIES,
                title = "Show One",
                genres = listOf("Sci-Fi", "Thriller"),
                qualityLabel = "1080p",
                watchedMs = 45L * 60_000L,
                durationMs = 50L * 60_000L,
                isCompleted = true
            ),
            WatchStatsRecord(
                mediaId = "s1",
                episodeId = "s1:1:2",
                mediaType = MediaType.SERIES,
                title = "Show One",
                genres = listOf("Sci-Fi", "Thriller"),
                qualityLabel = "4K",
                watchedMs = 30L * 60_000L,
                durationMs = 50L * 60_000L,
                isCompleted = false
            )
        )
        val progress = listOf(
            // Legacy progress without stats record counts toward watch hours & currently watching
            WatchProgress(
                mediaId = "m3",
                mediaType = MediaType.MOVIE,
                title = "Legacy In Progress",
                positionMs = 30L * 60_000L,
                durationMs = 120L * 60_000L
            )
        )
        val watched = listOf(
            WatchedStatus(mediaId = "m4", mediaType = MediaType.MOVIE, isWatched = true)
        )

        val stats = LibraryStatsCalculator.compute(records, progress, watched)
        // 2h + 1.5h + 0.75h + 0.5h + 0.5h legacy = 5.25h = 315 min
        assertEquals(315L * 60_000L, stats.totalWatchTimeMs)
        assertEquals(3, stats.moviesFinished) // m1, m2, m4
        assertEquals(1, stats.seriesFinished) // s1
        assertEquals(4, stats.totalTitlesFinished)
        assertEquals(1, stats.inProgressCount) // m3
        assertEquals("4K", stats.topQuality)
        assertEquals("Sci-Fi", stats.favoriteGenres.first().genre)
        assertEquals(3, stats.favoriteGenres.first().count) // m1, m2, s1 (distinct titles!)
        assertTrue(stats.qualityBreakdown.any { it.quality == "4K" && it.count == 3 })
        assertTrue(stats.qualityBreakdown.any { it.quality == "1080p" && it.count == 1 })
    }
}
