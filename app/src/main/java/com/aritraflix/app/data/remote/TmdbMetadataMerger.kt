package com.aritraflix.app.data.remote

import com.aritraflix.app.core.Constants
import com.aritraflix.app.core.FormatUtils
import com.aritraflix.app.core.PosterUrlResolver
import com.aritraflix.app.domain.model.CastMember
import com.aritraflix.app.domain.model.CatalogItem
import com.aritraflix.app.domain.model.MediaDetails
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.Season
import com.aritraflix.app.domain.model.TrailerItem

/**
 * Pure, unit-testable merger combining optional TMDB enrichment with base add-on/Cinemeta metadata.
 * Falls back cleanly to add-on values whenever TMDB is disabled or fields are blank.
 */
object TmdbMetadataMerger {
    private val preferredCertificationCountries = listOf("US", "IN", "GB")
    private val preferredProviderCountries = listOf("IN", "US", "GB")
    private val preferredMovieReleaseTypes = setOf(3, 2, 4, 5)
    private val ignoredCertifications = setOf("movie", "series", "n/a", "nr", "unknown")

    fun merge(
        base: MediaDetails,
        tmdb: TmdbDetailsResponse?,
        tmdbSeasons: Map<Int, TmdbSeasonResponse> = emptyMap()
    ): MediaDetails {
        if (tmdb == null) return base

        val englishLogo = tmdb.images?.logos
            ?.firstOrNull { it.iso6391 == "en" }
            ?: tmdb.images?.logos?.firstOrNull()
        val logoUrl = PosterUrlResolver.normalizeUrl(englishLogo?.filePath)
            ?: PosterUrlResolver.normalizeUrl(base.logoUrl)
        val backdropUrl = PosterUrlResolver.normalizeUrl(
            tmdb.backdropPath,
            relativeBase = Constants.TMDB_IMAGE_BASE_ORIGINAL
        ) ?: PosterUrlResolver.normalizeBackdropUrl(base.backdropUrl)
        val posterUrl = PosterUrlResolver.normalizeUrl(tmdb.posterPath)
            ?: PosterUrlResolver.normalizeUrl(base.posterUrl)
        val overview = tmdb.overview?.takeIf { it.isNotBlank() } ?: base.description
        val rating = tmdb.voteAverage?.takeIf { it > 0.0 } ?: base.rating
        val runtime = tmdb.runtime?.takeIf { it > 0 }
            ?: tmdb.episodeRunTime.firstOrNull { it > 0 }
            ?: base.runtimeMinutes
        val year = base.year ?: FormatUtils.parseYear(tmdb.releaseDate ?: tmdb.firstAirDate)

        val cast = tmdb.credits?.cast
            ?.take(16)
            ?.map { c ->
                CastMember(
                    name = c.name,
                    role = c.character,
                    profileUrl = PosterUrlResolver.normalizeUrl(c.profilePath)
                )
            }
            ?.takeIf { it.isNotEmpty() }
            ?: base.cast

        val directorCrew = tmdb.credits?.crew
            ?.filter { it.job.equals("Director", ignoreCase = true) }
            ?.map { it.name.trim() }
            ?.filter { it.isNotBlank() }
            ?.distinct()
            .orEmpty()
        val directors = when {
            directorCrew.isNotEmpty() -> directorCrew
            base.type == MediaType.SERIES -> {
                tmdb.createdBy
                    .map { it.name.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .ifEmpty { base.director }
            }
            else -> base.director
        }

        val genres = tmdb.genres
            .map { it.name.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .takeIf { it.isNotEmpty() }
            ?: base.genres

        val contentRating = extractCertification(tmdb, base.type)
            ?: sanitizeCertification(base.contentRating)

        val studios = tmdb.productionCompanies
            .map { it.name.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(4)
            .ifEmpty { base.studios }

        val streamingProviders = extractStreamingProviders(tmdb)
            .ifEmpty { base.streamingProviders }

        val trailers = mapTrailers(tmdb.videos).ifEmpty { base.trailers }

        val similarRaw = tmdb.recommendations?.results.orEmpty()
            .ifEmpty { tmdb.similar?.results.orEmpty() }
        val similarItems = similarRaw
            .take(14)
            .mapNotNull { dto ->
                val title = (dto.title ?: dto.name)?.trim().orEmpty()
                if (title.isBlank()) return@mapNotNull null
                CatalogItem(
                    id = "tmdb:${dto.id}",
                    type = base.type,
                    title = title,
                    posterUrl = PosterUrlResolver.normalizeUrl(dto.posterPath),
                    backdropUrl = PosterUrlResolver.normalizeBackdropUrl(dto.backdropPath),
                    year = FormatUtils.parseYear(dto.releaseDate ?: dto.firstAirDate),
                    rating = dto.voteAverage?.takeIf { it > 0.0 }
                )
            }
            .ifEmpty { base.similarItems }

        val imdbId = base.imdbId?.takeIf { it.startsWith("tt", ignoreCase = true) }
            ?: tmdb.externalIds?.imdbId?.takeIf { it.startsWith("tt", ignoreCase = true) }

        val mergedSeasons: List<Season> = base.seasons.map { season ->
            val tmdbSeason = tmdbSeasons[season.seasonNumber] ?: return@map season
            val byEpNum = tmdbSeason.episodes.associateBy { it.episodeNumber }
            season.copy(
                episodes = season.episodes.map { ep ->
                    val dto = byEpNum[ep.episodeNumber] ?: return@map ep
                    ep.copy(
                        title = dto.name?.takeIf { it.isNotBlank() } ?: ep.title,
                        overview = dto.overview?.takeIf { it.isNotBlank() } ?: ep.overview,
                        thumbnailUrl = PosterUrlResolver.normalizeUrl(dto.stillPath) ?: ep.thumbnailUrl,
                        released = dto.airDate?.takeIf { it.isNotBlank() } ?: ep.released
                    )
                }
            )
        }

        val sourceLabel = base.sourceProvider.ifBlank { "Nuvio Catalog" }.let { current ->
            if (current.contains("TMDB", ignoreCase = true)) current else "$current · TMDB"
        }

        return base.copy(
            title = base.title.ifBlank { tmdb.title ?: tmdb.name ?: base.title },
            description = overview,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            logoUrl = logoUrl,
            year = year,
            rating = rating,
            runtimeMinutes = runtime,
            genres = genres,
            cast = cast,
            director = directors,
            seasons = mergedSeasons,
            imdbId = imdbId,
            tmdbId = tmdb.id,
            isTmdbEnriched = true,
            contentRating = contentRating,
            studios = studios,
            streamingProviders = streamingProviders,
            trailers = trailers,
            similarItems = similarItems,
            sourceProvider = sourceLabel
        )
    }

    fun mergeAddonFallback(primary: MediaDetails?, fallback: MediaDetails?): MediaDetails? {
        if (primary == null) return fallback
        if (fallback == null) return primary
        return primary.copy(
            title = primary.title.ifBlank { fallback.title },
            description = primary.description.ifBlank { fallback.description },
            posterUrl = PosterUrlResolver.normalizeUrl(primary.posterUrl)
                ?: PosterUrlResolver.normalizeUrl(fallback.posterUrl),
            backdropUrl = PosterUrlResolver.normalizeBackdropUrl(primary.backdropUrl)
                ?: PosterUrlResolver.normalizeBackdropUrl(fallback.backdropUrl),
            logoUrl = PosterUrlResolver.normalizeUrl(primary.logoUrl)
                ?: PosterUrlResolver.normalizeUrl(fallback.logoUrl),
            year = primary.year ?: fallback.year,
            runtimeMinutes = primary.runtimeMinutes?.takeIf { it > 0 } ?: fallback.runtimeMinutes,
            rating = primary.rating?.takeIf { it > 0.0 } ?: fallback.rating,
            genres = primary.genres.ifEmpty { fallback.genres },
            cast = primary.cast.ifEmpty { fallback.cast },
            director = primary.director.ifEmpty { fallback.director },
            seasons = primary.seasons.ifEmpty { fallback.seasons },
            imdbId = primary.imdbId?.takeIf { it.isNotBlank() } ?: fallback.imdbId,
            tmdbId = primary.tmdbId ?: fallback.tmdbId,
            contentRating = sanitizeCertification(primary.contentRating)
                ?: sanitizeCertification(fallback.contentRating),
            studios = primary.studios.ifEmpty { fallback.studios },
            streamingProviders = primary.streamingProviders.ifEmpty { fallback.streamingProviders },
            trailers = primary.trailers.ifEmpty { fallback.trailers },
            similarItems = primary.similarItems.ifEmpty { fallback.similarItems },
            sourceProvider = primary.sourceProvider.ifBlank { fallback.sourceProvider }
        )
    }

    fun extractCertification(tmdb: TmdbDetailsResponse, mediaType: MediaType): String? {
        return if (mediaType == MediaType.SERIES) {
            val entries = tmdb.contentRatings?.results.orEmpty()
            for (country in preferredCertificationCountries) {
                val match = entries.firstOrNull {
                    it.countryCode.equals(country, ignoreCase = true) &&
                        sanitizeCertification(it.rating) != null
                }
                if (match != null) return sanitizeCertification(match.rating)
            }
            entries.firstNotNullOfOrNull { sanitizeCertification(it.rating) }
        } else {
            val countries = tmdb.releaseDates?.results.orEmpty()
            for (country in preferredCertificationCountries) {
                val entry = countries.firstOrNull { it.countryCode.equals(country, ignoreCase = true) }
                    ?: continue
                val cert = pickMovieReleaseCertification(entry.releaseDates)
                if (cert != null) return cert
            }
            countries.firstNotNullOfOrNull { pickMovieReleaseCertification(it.releaseDates) }
        }
    }

    private fun pickMovieReleaseCertification(entries: List<TmdbReleaseDateEntry>): String? {
        val preferred = entries.firstOrNull {
            it.type in preferredMovieReleaseTypes && sanitizeCertification(it.certification) != null
        }
        return sanitizeCertification(preferred?.certification)
            ?: entries.firstNotNullOfOrNull { sanitizeCertification(it.certification) }
    }

    private fun sanitizeCertification(raw: String?): String? {
        val clean = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return if (clean.lowercase() in ignoredCertifications) null else clean
    }

    private fun extractStreamingProviders(tmdb: TmdbDetailsResponse): List<String> {
        val byCountry = tmdb.watchProviders?.results ?: return emptyList()
        if (byCountry.isEmpty()) return emptyList()
        val selected = preferredProviderCountries.firstNotNullOfOrNull { code ->
            byCountry[code] ?: byCountry.entries.firstOrNull { it.key.equals(code, ignoreCase = true) }?.value
        } ?: byCountry.values.firstOrNull() ?: return emptyList()

        val list = selected.flatrate.ifEmpty { selected.rent }.ifEmpty { selected.buy }
        return list.map { it.providerName.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(6)
    }

    fun mapTrailers(videos: TmdbVideosResponse?): List<TrailerItem> =
        videos?.results.orEmpty()
            .filter { it.site.equals("YouTube", ignoreCase = true) && it.key.isNotBlank() }
            .sortedByDescending {
                (if (it.type.equals("Trailer", ignoreCase = true)) 2 else 0) +
                    (if (it.official) 1 else 0)
            }
            .take(8)
            .map {
                TrailerItem(
                    id = it.id.ifBlank { it.key },
                    title = it.name.ifBlank { "Trailer" },
                    youtubeKey = it.key,
                    thumbnailUrl = "https://img.youtube.com/vi/${it.key}/hqdefault.jpg"
                )
            }
}
