package com.aritraflix.app

import com.aritraflix.app.core.Constants
import com.aritraflix.app.core.FormatUtils
import com.aritraflix.app.core.PosterUrlResolver
import com.aritraflix.app.data.remote.AddonJsonParser
import com.aritraflix.app.data.remote.TmdbAuthHelper
import com.aritraflix.app.data.remote.TmdbKeyType
import com.aritraflix.app.data.remote.TmdbVerificationResult
import com.aritraflix.app.domain.model.CatalogItem
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.usecase.CloudSyncBundle
import com.aritraflix.app.domain.usecase.CloudSyncMerger
import com.aritraflix.app.domain.usecase.CloudWatchProgressPayload
import com.aritraflix.app.domain.usecase.SearchRelevanceRanker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TmdbPosterAndSearchTest {

    @Test
    fun `TmdbAuthHelper detects v3 key vs v4 bearer token and classifies HTTP responses`() {
        val v3 = "  a1b2c3d4e5f60718293a4b5c6d7e8f90  "
        assertEquals(TmdbKeyType.V3_API_KEY, TmdbAuthHelper.detectKeyType(v3))
        assertEquals("a1b2c3d4e5f60718293a4b5c6d7e8f90", TmdbAuthHelper.queryApiKey(v3))
        assertNull(TmdbAuthHelper.bearerHeader(v3))

        val v4 = "  Bearer eyJhbGciOiJIUzI1NiJ9.eyJhdWQiOiIxMjM0NSJ9.signatureHere  "
        assertEquals(TmdbKeyType.V4_BEARER_TOKEN, TmdbAuthHelper.detectKeyType(v4))
        assertNull(TmdbAuthHelper.queryApiKey(v4))
        assertEquals(
            "Bearer eyJhbGciOiJIUzI1NiJ9.eyJhdWQiOiIxMjM0NSJ9.signatureHere",
            TmdbAuthHelper.bearerHeader(v4)
        )

        assertEquals(TmdbKeyType.NONE, TmdbAuthHelper.detectKeyType("   "))

        assertTrue(TmdbAuthHelper.classifyVerificationResponse(200, """{"images":{}}""", TmdbKeyType.V3_API_KEY) is TmdbVerificationResult.Valid)
        assertTrue(TmdbAuthHelper.classifyVerificationResponse(200, """{"success":false}""", TmdbKeyType.V3_API_KEY) is TmdbVerificationResult.Invalid)
        assertTrue(TmdbAuthHelper.classifyVerificationResponse(401, """{"status_code":7}""", TmdbKeyType.V4_BEARER_TOKEN) is TmdbVerificationResult.Invalid)
        assertTrue(TmdbAuthHelper.classifyVerificationResponse(503, null, TmdbKeyType.V3_API_KEY) is TmdbVerificationResult.NetworkError)
    }

    @Test
    fun `PosterUrlResolver normalizes relative protocol-relative and http URLs and builds fallback chain`() {
        assertEquals("${Constants.TMDB_IMAGE_BASE_W500}/abc.jpg", PosterUrlResolver.normalizeUrl("/abc.jpg"))
        assertEquals("https://cdn.example/p.jpg", PosterUrlResolver.normalizeUrl("//cdn.example/p.jpg"))
        assertEquals("https://img.example/p.jpg", PosterUrlResolver.normalizeUrl("http://img.example/p.jpg"))
        assertEquals("http://127.0.0.1:8080/poster.jpg", PosterUrlResolver.normalizeUrl("http://127.0.0.1:8080/poster.jpg"))
        assertNull(PosterUrlResolver.normalizeUrl("N/A"))
        assertNull(PosterUrlResolver.normalizeUrl("   "))

        assertEquals("tt0133093", PosterUrlResolver.extractImdbId("tt0133093:1:2"))
        assertEquals(603, PosterUrlResolver.extractTmdbId("tmdb:603"))
        assertEquals(1396, PosterUrlResolver.extractTmdbId("tmdb:1396:1:1"))
        assertEquals("${Constants.METAHUB_POSTER_BASE}/tt0133093/img", PosterUrlResolver.metahubPosterUrl("tt0133093:1:2"))

        val chain = PosterUrlResolver.resolveCandidates(
            rawUrl = "http://primary.example/poster.jpg",
            tmdbPosterPath = "/tmdb.jpg",
            backdropUrl = "/bg.jpg",
            mediaId = "tt0133093"
        )
        assertEquals(
            listOf(
                "https://primary.example/poster.jpg",
                "${Constants.TMDB_IMAGE_BASE_W500}/tmdb.jpg",
                "${Constants.TMDB_IMAGE_BASE_W780}/bg.jpg",
                "${Constants.METAHUB_POSTER_BASE}/tt0133093/img"
            ),
            chain
        )
    }

    @Test
    fun `SearchRelevanceRanker ranks exact above prefix above substring filters unrelated and deduplicates`() {
        val items = listOf(
            CatalogItem(id = "tt9999999", type = MediaType.MOVIE, title = "Unrelated Trending Hit", rating = 9.2),
            CatalogItem(id = "tt0234215", type = MediaType.MOVIE, title = "The Matrix Reloaded", year = 2003, rating = 7.2),
            CatalogItem(id = "tt0100001", type = MediaType.MOVIE, title = "Matrix Origins", year = 2020, rating = 6.5),
            CatalogItem(id = "tmdb:603", type = MediaType.MOVIE, title = "Matrix", year = 1999, posterUrl = "https://img/matrix.jpg", rating = 8.7),
            CatalogItem(id = "tt0133093", type = MediaType.MOVIE, title = "Matrix", year = 1999, posterUrl = null, rating = 8.7),
            CatalogItem(id = "tt0200000", type = MediaType.MOVIE, title = "Beyond the Matrix", year = 2010, rating = 6.0)
        )

        val ranked = SearchRelevanceRanker.rankAndDeduplicate("matrix", items)
        assertEquals(4, ranked.size)
        // Exact match merged: kept IMDb ID for stream lookup + TMDB poster URL
        assertEquals("tt0133093", ranked[0].id)
        assertEquals("https://img/matrix.jpg", ranked[0].posterUrl)
        // Prefix match beats word-boundary prefix / substring matches
        assertEquals("Matrix Origins", ranked[1].title)
        assertTrue(ranked.none { it.title == "Unrelated Trending Hit" })
    }

    @Test
    fun `FormatUtils formats and parses runtimes cleanly`() {
        assertEquals("1h 56m", FormatUtils.formatRuntimeMinutes(116))
        assertEquals("2h", FormatUtils.formatRuntimeMinutes(120))
        assertEquals("45m", FormatUtils.formatRuntimeMinutes(45))
        assertNull(FormatUtils.formatRuntimeMinutes(0))
        assertNull(FormatUtils.formatRuntimeMinutes(null))

        assertEquals(116, FormatUtils.parseRuntimeMinutes("1h 56m"))
        assertEquals(120, FormatUtils.parseRuntimeMinutes("2h"))
        assertEquals(136, FormatUtils.parseRuntimeMinutes("136 min"))
        assertEquals(42, FormatUtils.parseRuntimeMinutes("42"))
        assertNull(FormatUtils.parseRuntimeMinutes("N/A"))
    }

    @Test
    fun `CloudSyncMerger never overwrites valid local posterUrl with null or blank remote`() {
        val local = CloudSyncBundle(
            watchProgress = listOf(
                CloudWatchProgressPayload(
                    mediaId = "tt1",
                    episodeKey = "",
                    mediaType = "movie",
                    title = "Sample",
                    posterUrl = "https://img/local.jpg",
                    positionMs = 1000L,
                    durationMs = 5000L,
                    updatedAtMs = 100L
                )
            )
        )
        val remote = CloudSyncBundle(
            watchProgress = listOf(
                CloudWatchProgressPayload(
                    mediaId = "tt1",
                    episodeKey = "",
                    mediaType = "movie",
                    title = "Sample",
                    posterUrl = null,
                    positionMs = 3000L,
                    durationMs = 5000L,
                    updatedAtMs = 500L
                )
            )
        )
        val merged = CloudSyncMerger.merge(local, remote, nowMs = 999L)
        val item = merged.watchProgress.single()
        assertEquals(3000L, item.positionMs)
        assertEquals("https://img/local.jpg", item.posterUrl)
    }

    @Test
    fun `AddonJsonParser parseMeta extracts links directors runtime certification trailers and normalizes urls`() {
        val json = """
            {
              "meta": {
                "id": "tt0816692",
                "type": "movie",
                "name": "Interstellar",
                "runtime": "2h 49m",
                "certification": "PG-13",
                "poster": "http://img.example/interstellar.jpg",
                "background": "//cdn.example/bg.jpg",
                "links": [
                  { "name": "Christopher Nolan", "category": "Directors" }
                ],
                "trailers": [
                  { "source": "zSWdZVtXT7E", "type": "Trailer" }
                ]
              }
            }
        """.trimIndent()
        val meta = AddonJsonParser.parseMeta(json, "Cinemeta")!!
        assertEquals(169, meta.runtimeMinutes)
        assertEquals("PG-13", meta.contentRating)
        assertEquals(listOf("Christopher Nolan"), meta.director)
        assertEquals("https://img.example/interstellar.jpg", meta.posterUrl)
        assertEquals("https://cdn.example/bg.jpg", meta.backdropUrl)
        assertEquals("zSWdZVtXT7E", meta.trailers.single().youtubeKey)
        assertEquals("Cinemeta", meta.sourceProvider)
    }
}
