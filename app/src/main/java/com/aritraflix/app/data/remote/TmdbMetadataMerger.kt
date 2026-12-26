package com.aritraflix.app.data.remote

import com.aritraflix.app.core.Constants
import com.aritraflix.app.domain.model.CastMember
import com.aritraflix.app.domain.model.MediaDetails
import com.aritraflix.app.domain.model.Season

/**
 * Pure, unit-testable merger combining optional TMDB enrichment with base add-on metadata.
 * Falls back cleanly to add-on values whenever TMDB is disabled or fields are blank.
 */
object TmdbMetadataMerger {
    fun merge(
        base: MediaDetails,
        tmdb: TmdbDetailsResponse?,
        tmdbSeasons: Map<Int, TmdbSeasonResponse> = emptyMap()
    ): MediaDetails {
        if (tmdb == null) return base

        val englishLogo = tmdb.images?.logos
            ?.firstOrNull { it.iso6391 == "en" }
            ?: tmdb.images?.logos?.firstOrNull()
        val logoUrl = englishLogo?.filePath?.let { Constants.TMDB_IMAGE_BASE_W500 + it } ?: base.logoUrl
        val backdropUrl = tmdb.backdropPath?.let { Constants.TMDB_IMAGE_BASE_ORIGINAL + it } ?: base.backdropUrl
        val posterUrl = tmdb.posterPath?.let { Constants.TMDB_IMAGE_BASE_W500 + it } ?: base.posterUrl
        val overview = tmdb.overview?.takeIf { it.isNotBlank() } ?: base.description
        val rating = tmdb.voteAverage?.takeIf { it > 0.0 } ?: base.rating
        val runtime = tmdb.runtime?.takeIf { it > 0 }
            ?: tmdb.episodeRunTime.firstOrNull { it > 0 }
            ?: base.runtimeMinutes

        val cast = tmdb.credits?.cast
            ?.take(12)
            ?.map { c ->
                CastMember(
                    name = c.name,
                    role = c.character,
                    profileUrl = c.profilePath?.let { Constants.TMDB_IMAGE_BASE_W500 + it }
                )
            }
            ?.takeIf { it.isNotEmpty() }
            ?: base.cast

        val directors = tmdb.credits?.crew
            ?.filter { it.job.equals("Director", true) }
            ?.map { it.name }
            ?.takeIf { it.isNotEmpty() }
            ?: base.director

        val mergedSeasons: List<Season> = base.seasons.map { season ->
            val tmdbSeason = tmdbSeasons[season.seasonNumber] ?: return@map season
            val byEpNum = tmdbSeason.episodes.associateBy { it.episodeNumber }
            season.copy(
                episodes = season.episodes.map { ep ->
                    val dto = byEpNum[ep.episodeNumber] ?: return@map ep
                    ep.copy(
                        title = dto.name?.takeIf { it.isNotBlank() } ?: ep.title,
                        overview = dto.overview?.takeIf { it.isNotBlank() } ?: ep.overview,
                        thumbnailUrl = dto.stillPath?.let { Constants.TMDB_IMAGE_BASE_W500 + it } ?: ep.thumbnailUrl,
                        released = dto.airDate?.takeIf { it.isNotBlank() } ?: ep.released
                    )
                }
            )
        }

        return base.copy(
            title = base.title.ifBlank { tmdb.title ?: tmdb.name ?: base.title },
            description = overview,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            logoUrl = logoUrl,
            rating = rating,
            runtimeMinutes = runtime,
            cast = cast,
            director = directors,
            seasons = mergedSeasons,
            tmdbId = tmdb.id,
            isTmdbEnriched = true
        )
    }
}
