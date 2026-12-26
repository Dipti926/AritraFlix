package com.aritraflix.app

import com.aritraflix.app.core.Constants
import com.aritraflix.app.data.remote.TmdbCast
import com.aritraflix.app.data.remote.TmdbCredits
import com.aritraflix.app.data.remote.TmdbCrew
import com.aritraflix.app.data.remote.TmdbDetailsResponse
import com.aritraflix.app.data.remote.TmdbEpisodeDto
import com.aritraflix.app.data.remote.TmdbImages
import com.aritraflix.app.data.remote.TmdbLogo
import com.aritraflix.app.data.remote.TmdbMetadataMerger
import com.aritraflix.app.data.remote.TmdbSeasonResponse
import com.aritraflix.app.domain.model.CastMember
import com.aritraflix.app.domain.model.Episode
import com.aritraflix.app.domain.model.MediaDetails
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.Season
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TmdbMetadataMergerTest {

    private val baseAddonDetails = MediaDetails(
        id = "tt1234567",
        type = MediaType.SERIES,
        title = "Addon Title",
        description = "Addon synopsis",
        posterUrl = "https://addon.example/poster.jpg",
        backdropUrl = "https://addon.example/backdrop.jpg",
        rating = 7.2,
        runtimeMinutes = 45,
        cast = listOf(CastMember("Addon Actor")),
        seasons = listOf(
            Season(
                seasonNumber = 1,
                episodes = listOf(
                    Episode(id = "tt1234567:1:1", seasonNumber = 1, episodeNumber = 1, title = "Episode 1", overview = "Base overview")
                )
            )
        ),
        imdbId = "tt1234567"
    )

    @Test
    fun `falls back cleanly to addon metadata when TMDB response is null`() {
        val merged = TmdbMetadataMerger.merge(baseAddonDetails, null)
        assertEquals(baseAddonDetails, merged)
        assertFalse(merged.isTmdbEnriched)
    }

    @Test
    fun `merges TMDB backdrop logo cast rating and episode stills`() {
        val tmdb = TmdbDetailsResponse(
            id = 555,
            overview = "Rich TMDB synopsis",
            backdropPath = "/hd_backdrop.jpg",
            voteAverage = 8.6,
            credits = TmdbCredits(
                cast = listOf(TmdbCast("Lead Actor", "Protagonist", "/actor.jpg")),
                crew = listOf(TmdbCrew("Jane Director", "Director"))
            ),
            images = TmdbImages(
                logos = listOf(TmdbLogo("/logo_en.png", "en"))
            )
        )
        val season = TmdbSeasonResponse(
            seasonNumber = 1,
            episodes = listOf(
                TmdbEpisodeDto(episodeNumber = 1, name = "Pilot HD", overview = "Detailed overview", stillPath = "/ep1.jpg", airDate = "2024-01-01")
            )
        )

        val merged = TmdbMetadataMerger.merge(baseAddonDetails, tmdb, mapOf(1 to season))
        assertTrue(merged.isTmdbEnriched)
        assertEquals(555, merged.tmdbId)
        assertEquals("Addon Title", merged.title)
        assertEquals("Rich TMDB synopsis", merged.description)
        assertEquals("${Constants.TMDB_IMAGE_BASE_ORIGINAL}/hd_backdrop.jpg", merged.backdropUrl)
        assertEquals("${Constants.TMDB_IMAGE_BASE_W500}/logo_en.png", merged.logoUrl)
        assertEquals("https://addon.example/poster.jpg", merged.posterUrl) // falls back when TMDB poster is null
        assertEquals(8.6, merged.rating!!, 0.001)
        assertEquals("Lead Actor", merged.cast.first().name)
        assertEquals("Jane Director", merged.director.first())
        assertEquals("Pilot HD", merged.seasons.first().episodes.first().title)
        assertEquals("${Constants.TMDB_IMAGE_BASE_W500}/ep1.jpg", merged.seasons.first().episodes.first().thumbnailUrl)
    }

    @Test
    fun `preserves base fields when TMDB returns blank overview and zero rating`() {
        val sparse = TmdbDetailsResponse(id = 777, overview = "", voteAverage = 0.0)
        val merged = TmdbMetadataMerger.merge(baseAddonDetails, sparse)
        assertEquals("Addon synopsis", merged.description)
        assertEquals(7.2, merged.rating!!, 0.001)
        assertEquals("Addon Actor", merged.cast.first().name)
        assertEquals(45, merged.runtimeMinutes)
    }
}
