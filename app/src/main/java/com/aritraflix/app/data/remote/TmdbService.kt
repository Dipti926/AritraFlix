package com.aritraflix.app.data.remote

import com.aritraflix.app.core.FormatUtils
import com.aritraflix.app.core.PosterUrlResolver
import com.aritraflix.app.data.local.PreferencesStore
import com.aritraflix.app.data.local.SecureCredentialStore
import com.aritraflix.app.domain.model.CatalogItem
import com.aritraflix.app.domain.model.MediaType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Concurrency-bounded TMDB client supporting both v3 API keys and v4 Bearer tokens seamlessly.
 * Exposes [tmdbConfigVersion] so Home, Search, Library, and Details automatically enrich
 * metadata and posters without requiring an app restart once a valid key is saved/verified.
 */
@Singleton
class TmdbService @Inject constructor(
    private val tmdbApi: TmdbApi,
    private val credentials: SecureCredentialStore,
    private val preferencesStore: PreferencesStore
) {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val semaphore = Semaphore(permits = 4)
    private val posterCache = ConcurrentHashMap<String, Pair<String?, String?>>()

    val tmdbConfigVersion: StateFlow<Long> = preferencesStore.tmdbConfigVersionFlow
        .stateIn(serviceScope, SharingStarted.Eagerly, 0L)

    fun clearPosterCache() {
        posterCache.clear()
    }

    suspend fun isEnrichmentActive(): Boolean {
        val settings = preferencesStore.settingsFlow.first()
        val rawKey = credentials.tmdbApiKey
        val keyType = TmdbAuthHelper.detectKeyType(rawKey)
        if (!settings.tmdbEnrichmentEnabled || keyType == TmdbKeyType.NONE) return false
        return !(settings.lastTmdbCheckAt > 0L && !settings.tmdbKeyVerified)
    }

    suspend fun verifyCredential(rawCredential: String): TmdbVerificationResult =
        withContext(Dispatchers.IO) {
            val normalized = TmdbAuthHelper.normalizeCredential(rawCredential)
            val keyType = TmdbAuthHelper.detectKeyType(normalized)
            if (keyType == TmdbKeyType.NONE) {
                return@withContext TmdbVerificationResult.Invalid(
                    "Enter a TMDB API key (v3) or Read Access Token (v4)."
                )
            }
            try {
                val res = tmdbApi.getConfiguration(
                    apiKey = TmdbAuthHelper.queryApiKey(normalized),
                    authHeader = TmdbAuthHelper.bearerHeader(normalized)
                )
                val bodyText = if (res.isSuccessful) {
                    runCatching { res.body()?.string() }.getOrNull()
                } else {
                    runCatching { res.errorBody()?.string() }.getOrNull()
                }
                TmdbAuthHelper.classifyVerificationResponse(
                    httpCode = res.code(),
                    responseBody = bodyText,
                    keyType = keyType
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: IOException) {
                TmdbVerificationResult.NetworkError()
            } catch (_: Throwable) {
                TmdbVerificationResult.NetworkError()
            }
        }

    suspend fun fetchFullDetails(
        type: MediaType,
        id: String,
        imdbId: String? = null,
        tmdbId: Int? = null
    ): TmdbDetailsResponse? = withContext(Dispatchers.IO) {
        if (!isEnrichmentActive()) return@withContext null
        val key = credentials.tmdbApiKey
        val apiKey = TmdbAuthHelper.queryApiKey(key)
        val authHeader = TmdbAuthHelper.bearerHeader(key)
        if (apiKey == null && authHeader == null) return@withContext null

        semaphore.withPermit {
            runCatching {
                val resolvedTmdbId = tmdbId
                    ?: PosterUrlResolver.extractTmdbId(id)
                    ?: (PosterUrlResolver.extractImdbId(imdbId) ?: PosterUrlResolver.extractImdbId(id))?.let { cleanImdb ->
                        val found = tmdbApi.findByExternalId(
                            externalId = cleanImdb,
                            apiKey = apiKey,
                            authHeader = authHeader
                        )
                        if (type == MediaType.SERIES) found.tvResults.firstOrNull()?.id
                        else found.movieResults.firstOrNull()?.id
                    }
                    ?: return@runCatching null

                val mediaTypePath = if (type == MediaType.SERIES) "tv" else "movie"
                tmdbApi.getDetails(
                    mediaType = mediaTypePath,
                    tmdbId = resolvedTmdbId,
                    apiKey = apiKey,
                    authHeader = authHeader
                )
            }.getOrNull()
        }
    }

    suspend fun fetchSeason(tmdbId: Int, seasonNumber: Int): TmdbSeasonResponse? =
        withContext(Dispatchers.IO) {
            if (!isEnrichmentActive()) return@withContext null
            val key = credentials.tmdbApiKey
            val apiKey = TmdbAuthHelper.queryApiKey(key)
            val authHeader = TmdbAuthHelper.bearerHeader(key)
            if (apiKey == null && authHeader == null) return@withContext null

            semaphore.withPermit {
                runCatching {
                    tmdbApi.getSeason(
                        tmdbId = tmdbId,
                        seasonNumber = seasonNumber,
                        apiKey = apiKey,
                        authHeader = authHeader
                    )
                }.getOrNull()
            }
        }

    suspend fun searchMulti(query: String): List<CatalogItem> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2 || !isEnrichmentActive()) return@withContext emptyList()
        val key = credentials.tmdbApiKey
        val apiKey = TmdbAuthHelper.queryApiKey(key)
        val authHeader = TmdbAuthHelper.bearerHeader(key)
        if (apiKey == null && authHeader == null) return@withContext emptyList()

        semaphore.withPermit {
            runCatching {
                tmdbApi.searchMulti(
                    query = clean,
                    apiKey = apiKey,
                    authHeader = authHeader
                ).results.mapNotNull { dto ->
                    val type = when {
                        dto.mediaType.equals("movie", ignoreCase = true) -> MediaType.MOVIE
                        dto.mediaType.equals("tv", ignoreCase = true) -> MediaType.SERIES
                        else -> return@mapNotNull null
                    }
                    val title = (dto.title ?: dto.name)?.trim().orEmpty()
                    if (title.isBlank()) return@mapNotNull null
                    CatalogItem(
                        id = "tmdb:${dto.id}",
                        type = type,
                        title = title,
                        posterUrl = PosterUrlResolver.normalizeUrl(dto.posterPath),
                        backdropUrl = PosterUrlResolver.normalizeBackdropUrl(dto.backdropPath),
                        description = dto.overview?.trim().orEmpty(),
                        year = FormatUtils.parseYear(dto.releaseDate ?: dto.firstAirDate),
                        rating = dto.voteAverage?.takeIf { it > 0.0 }
                    )
                }
            }.getOrDefault(emptyList())
        }
    }

    suspend fun resolvePosterAndBackdrop(
        mediaId: String,
        mediaType: MediaType,
        tmdbId: Int? = null
    ): Pair<String?, String?> = withContext(Dispatchers.IO) {
        val cacheKey = "${mediaType.apiValue}:$mediaId"
        posterCache[cacheKey]?.let { return@withContext it }
        if (!isEnrichmentActive()) return@withContext (null to null)

        val key = credentials.tmdbApiKey
        val apiKey = TmdbAuthHelper.queryApiKey(key)
        val authHeader = TmdbAuthHelper.bearerHeader(key)
        if (apiKey == null && authHeader == null) return@withContext (null to null)

        val resolved = semaphore.withPermit {
            runCatching {
                val explicitTmdb = tmdbId ?: PosterUrlResolver.extractTmdbId(mediaId)
                if (explicitTmdb != null) {
                    val path = if (mediaType == MediaType.SERIES) "tv" else "movie"
                    val dto = tmdbApi.getDetails(
                        mediaType = path,
                        tmdbId = explicitTmdb,
                        apiKey = apiKey,
                        authHeader = authHeader,
                        appendToResponse = "images"
                    )
                    PosterUrlResolver.normalizeUrl(dto.posterPath) to
                        PosterUrlResolver.normalizeBackdropUrl(dto.backdropPath)
                } else {
                    val imdb = PosterUrlResolver.extractImdbId(mediaId) ?: return@runCatching (null to null)
                    val found = tmdbApi.findByExternalId(
                        externalId = imdb,
                        apiKey = apiKey,
                        authHeader = authHeader
                    )
                    val match = if (mediaType == MediaType.SERIES) {
                        found.tvResults.firstOrNull() ?: found.movieResults.firstOrNull()
                    } else {
                        found.movieResults.firstOrNull() ?: found.tvResults.firstOrNull()
                    }
                    PosterUrlResolver.normalizeUrl(match?.posterPath) to
                        PosterUrlResolver.normalizeBackdropUrl(match?.backdropPath)
                }
            }.getOrDefault(null to null)
        }
        if (resolved.first != null || resolved.second != null) {
            posterCache[cacheKey] = resolved
        }
        resolved
    }
}
