package com.aritraflix.app

import com.aritraflix.app.core.Constants
import com.aritraflix.app.data.remote.TmdbCast
import com.aritraflix.app.data.remote.TmdbCompanyDto
import com.aritraflix.app.data.remote.TmdbContentRatingEntry
import com.aritraflix.app.data.remote.TmdbContentRatingsWrapper
import com.aritraflix.app.data.remote.TmdbCreatorDto
import com.aritraflix.app.data.remote.TmdbCredits
import com.aritraflix.app.data.remote.TmdbCrew
import com.aritraflix.app.data.remote.TmdbDetailsResponse
import com.aritraflix.app.data.remote.TmdbEpisodeDto
import com.aritraflix.app.data.remote.TmdbExternalIds
import com.aritraflix.app.data.remote.TmdbGenreDto
import com.aritraflix.app.data.remote.TmdbImages
import com.aritraflix.app.data.remote.TmdbLogo
import com.aritraflix.app.data.remote.TmdbMediaListResponse
import com.aritraflix.app.data.remote.TmdbMetadataMerger
import com.aritraflix.app.data.remote.TmdbReleaseDateCountry
import com.aritraflix.app.data.remote.TmdbReleaseDateEntry
import com.aritraflix.app.data.remote.TmdbReleaseDatesWrapper
import com.aritraflix.app.data.remote.TmdbSeasonResponse
import com.aritraflix.app.data.remote.TmdbSimilarItemDto
import com.aritraflix.app.data.remote.TmdbVideoDto
import com.aritraflix.app.data.remote.TmdbVideosResponse
import com.aritraflix.app.data.remote.TmdbWatchProviderCountry
import com.aritraflix.app.data.remote.TmdbWatchProviderItem
import com.aritraflix.app.data.remote.TmdbWatchProvidersWrapper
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

    @Test
    fun `extracts movie certification preferring US then IN then first non-empty`() {
        val movieBase = MediaDetails(id = "tmdb:42", type = MediaType.MOVIE, title = "Sample Film")
        val withUsAndIn = TmdbDetailsResponse(
            id = 42,
            runtime = 116,
            releaseDate = "2025-05-12",
            genres = listOf(TmdbGenreDto(1, "Sci-Fi"), TmdbGenreDto(2, "Thriller")),
            productionCompanies = listOf(TmdbCompanyDto("A24"), TmdbCompanyDto("Neon")),
            externalIds = TmdbExternalIds(imdbId = "tt9998887"),
            releaseDates = TmdbReleaseDatesWrapper(
                results = listOf(
                    TmdbReleaseDateCountry("IN", listOf(TmdbReleaseDateEntry("UA", 3))),
                    TmdbReleaseDateCountry("US", listOf(TmdbReleaseDateEntry("", 1), TmdbReleaseDateEntry("PG-13", 3)))
                )
            ),
            watchProviders = TmdbWatchProvidersWrapper(
                results = mapOf(
                    "US" to TmdbWatchProviderCountry(flatrate = listOf(TmdbWatchProviderItem("Max"))),
                    "IN" to TmdbWatchProviderCountry(flatrate = listOf(TmdbWatchProviderItem("JioCinema")))
                )
            ),
            videos = TmdbVideosResponse(
                results = listOf(
                    TmdbVideoDto("v1", "teaserKey", "Teaser", "YouTube", "Teaser", official = false),
                    TmdbVideoDto("v2", "trailerKey", "Official Trailer", "YouTube", "Trailer", official = true),
                    TmdbVideoDto("v3", "vimeoKey", "Vimeo Clip", "Vimeo", "Trailer", official = true)
                )
            ),
            recommendations = TmdbMediaListResponse(
                results = listOf(
                    TmdbSimilarItemDto(id = 101, title = "Similar Film", posterPath = "/sim.jpg", releaseDate = "2024-01-01", voteAverage = 7.4)
                )
            )
        )
        val merged = TmdbMetadataMerger.merge(movieBase, withUsAndIn)
        assertEquals("PG-13", merged.contentRating)
        assertEquals(2025, merged.year)
        assertEquals(116, merged.runtimeMinutes)
        assertEquals(listOf("Sci-Fi", "Thriller"), merged.genres)
        assertEquals(listOf("A24", "Neon"), merged.studios)
        assertEquals(listOf("JioCinema"), merged.streamingProviders)
        assertEquals("tt9998887", merged.imdbId)
        assertEquals(listOf("trailerKey", "teaserKey"), merged.trailers.map { it.youtubeKey })
        assertEquals("tmdb:101", merged.similarItems.single().id)
        assertEquals("${Constants.TMDB_IMAGE_BASE_W500}/sim.jpg", merged.similarItems.single().posterUrl)
        assertTrue(merged.sourceProvider.contains("TMDB"))

        val inFallback = withUsAndIn.copy(
            releaseDates = TmdbReleaseDatesWrapper(
                results = listOf(
                    TmdbReleaseDateCountry("GB", listOf(TmdbReleaseDateEntry("15", 3))),
                    TmdbReleaseDateCountry("IN", listOf(TmdbReleaseDateEntry("U/A", 3)))
                )
            )
        )
        assertEquals("U/A", TmdbMetadataMerger.extractCertification(inFallback, MediaType.MOVIE))
    }

    @Test
    fun `extracts series content rating and created_by creators fallback`() {
        val tmdb = TmdbDetailsResponse(
            id = 888,
            createdBy = listOf(TmdbCreatorDto("Vince Gilligan")),
            contentRatings = TmdbContentRatingsWrapper(
                results = listOf(
                    TmdbContentRatingEntry("DE", "16"),
                    TmdbContentRatingEntry("US", "TV-MA")
                )
            )
        )
        val merged = TmdbMetadataMerger.merge(baseAddonDetails, tmdb)
        assertEquals("TV-MA", merged.contentRating)
        assertEquals(listOf("Vince Gilligan"), merged.director)
    }

    @Test
    fun `mergeAddonFallback fills missing fields without overwriting primary values`() {
        val primary = MediaDetails(
            id = "tt1",
            type = MediaType.MOVIE,
            title = "Primary Title",
            description = "Keep me",
            year = 2024,
            contentRating = "Movie" // generic label should be replaced by real fallback certification
        )
        val fallback = MediaDetails(
            id = "tt1",
            type = MediaType.MOVIE,
            title = "Fallback Title",
            description = "Ignore me",
            posterUrl = "/fallback.jpg",
            runtimeMinutes = 128,
            director = listOf("Denis Villeneuve"),
            contentRating = "PG-13",
            sourceProvider = "Cinemeta"
        )
        val merged = TmdbMetadataMerger.mergeAddonFallback(primary, fallback)!!
        assertEquals("Primary Title", merged.title)
        assertEquals("Keep me", merged.description)
        assertEquals("${Constants.TMDB_IMAGE_BASE_W500}/fallback.jpg", merged.posterUrl)
        assertEquals(128, merged.runtimeMinutes)
        assertEquals(listOf("Denis Villeneuve"), merged.director)
        assertEquals("PG-13", merged.contentRating)
    }
}
