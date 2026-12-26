package com.aritraflix.app.data.repository

import com.aritraflix.app.core.Constants
import com.aritraflix.app.data.local.SecureCredentialStore
import com.aritraflix.app.data.remote.SimklApi
import com.aritraflix.app.data.remote.TraktApi
import com.aritraflix.app.data.remote.TraktDeviceCodeRequest
import com.aritraflix.app.data.remote.TraktTokenPollRequest
import com.aritraflix.app.domain.model.DeviceAuthSession
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.TrackingAccountStatus
import com.aritraflix.app.domain.model.TrackingProvider
import com.aritraflix.app.domain.repository.TrackingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TrackingRepositoryImpl @Inject constructor(
    private val traktApi: TraktApi,
    private val simklApi: SimklApi,
    private val credentials: SecureCredentialStore
) : TrackingRepository {

    override fun observeAccountStatuses(): Flow<List<TrackingAccountStatus>> =
        credentials.authChangeTick.map {
            listOf(
                TrackingAccountStatus(
                    provider = TrackingProvider.TRAKT,
                    isConnected = !credentials.traktAccessToken.isNullOrBlank(),
                    username = credentials.traktUsername
                ),
                TrackingAccountStatus(
                    provider = TrackingProvider.SIMKL,
                    isConnected = !credentials.simklAccessToken.isNullOrBlank(),
                    username = credentials.simklUsername
                )
            )
        }

    override suspend fun startDeviceAuth(provider: TrackingProvider): Result<DeviceAuthSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (provider) {
                    TrackingProvider.TRAKT -> {
                        val cid = credentials.traktClientId
                        require(cid.isNotBlank()) { "Enter your Trakt Client ID in Settings first." }
                        val res = traktApi.requestDeviceCode(
                            clientId = cid,
                            body = TraktDeviceCodeRequest(clientId = cid)
                        )
                        DeviceAuthSession(
                            provider = TrackingProvider.TRAKT,
                            userCode = res.userCode,
                            verificationUrl = res.verificationUrl,
                            deviceCode = res.deviceCode,
                            intervalSeconds = res.interval.coerceAtLeast(5),
                            expiresInSeconds = res.expiresIn
                        )
                    }
                    TrackingProvider.SIMKL -> {
                        val cid = credentials.simklClientId
                        require(cid.isNotBlank()) { "Enter your Simkl Client ID in Settings first." }
                        val res = simklApi.requestPin(clientId = cid)
                        val userCode = res.userCode?.takeIf { it.isNotBlank() }
                            ?: error("Simkl did not return a user code.")
                        DeviceAuthSession(
                            provider = TrackingProvider.SIMKL,
                            userCode = userCode,
                            verificationUrl = res.verificationUrl?.takeIf { it.isNotBlank() } ?: "https://simkl.com/pin",
                            deviceCode = res.deviceCode ?: userCode,
                            intervalSeconds = res.interval.coerceAtLeast(5),
                            expiresInSeconds = res.expiresIn
                        )
                    }
                }
            }
        }

    override suspend fun pollDeviceToken(session: DeviceAuthSession): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (session.provider) {
                    TrackingProvider.TRAKT -> {
                        val cid = credentials.traktClientId
                        val secret = credentials.traktClientSecret
                        require(cid.isNotBlank() && secret.isNotBlank()) {
                            "Trakt Client ID & Secret are required to finish login."
                        }
                        val res = traktApi.pollToken(
                            clientId = cid,
                            body = TraktTokenPollRequest(
                                code = session.deviceCode,
                                clientId = cid,
                                clientSecret = secret
                            )
                        )
                        if (res.isSuccessful) {
                            val token = res.body() ?: return@runCatching false
                            credentials.traktAccessToken = token.accessToken
                            credentials.traktRefreshToken = token.refreshToken
                            val settings = runCatching {
                                traktApi.getUserSettings(
                                    clientId = cid,
                                    auth = "Bearer ${token.accessToken}"
                                )
                            }.getOrNull()
                            credentials.traktUsername = settings?.body()?.user?.username ?: "Trakt User"
                            true
                        } else if (res.code() == 400) {
                            false // authorization_pending
                        } else {
                            error("Trakt auth error HTTP ${res.code()}")
                        }
                    }
                    TrackingProvider.SIMKL -> {
                        val cid = credentials.simklClientId
                        val res = simklApi.pollPin(userCode = session.userCode, clientId = cid)
                        val body = res.body()
                        if (res.isSuccessful && !body?.accessToken.isNullOrBlank()) {
                            val token = body!!.accessToken!!
                            credentials.simklAccessToken = token
                            val settings = runCatching {
                                simklApi.getUserSettings(
                                    clientId = cid,
                                    auth = "Bearer $token"
                                )
                            }.getOrNull()
                            credentials.simklUsername = settings?.body()?.user?.name ?: "Simkl User"
                            true
                        } else {
                            false
                        }
                    }
                }
            }
        }

    override suspend fun disconnect(provider: TrackingProvider) {
        when (provider) {
            TrackingProvider.TRAKT -> credentials.clearTrakt()
            TrackingProvider.SIMKL -> credentials.clearSimkl()
        }
    }

    override suspend fun scrobble(
        action: String,
        mediaType: MediaType,
        title: String,
        year: Int?,
        imdbId: String?,
        tmdbId: Int?,
        season: Int?,
        episode: Int?,
        progressPercent: Double
    ) = withContext(Dispatchers.IO) {
        val clamped = progressPercent.coerceIn(0.0, 100.0)
        val payload = buildScrobblePayload(mediaType, title, year, imdbId, tmdbId, season, episode, clamped)

        val traktToken = credentials.traktAccessToken
        val traktCid = credentials.traktClientId
        if (!traktToken.isNullOrBlank() && traktCid.isNotBlank()) {
            val auth = "Bearer $traktToken"
            runCatching {
                when (action) {
                    "start" -> traktApi.scrobbleStart(clientId = traktCid, auth = auth, body = payload)
                    "pause" -> traktApi.scrobblePause(clientId = traktCid, auth = auth, body = payload)
                    else -> {
                        traktApi.scrobbleStop(clientId = traktCid, auth = auth, body = payload)
                        if (clamped >= Constants.WATCHED_THRESHOLD_PERCENT) {
                            traktApi.addToHistory(
                                clientId = traktCid,
                                auth = auth,
                                body = buildHistoryPayload(mediaType, title, year, imdbId, tmdbId, season, episode)
                            )
                        }
                    }
                }
            }
        }

        val simklToken = credentials.simklAccessToken
        val simklCid = credentials.simklClientId
        if (!simklToken.isNullOrBlank() && simklCid.isNotBlank()) {
            val auth = "Bearer $simklToken"
            runCatching {
                when (action) {
                    "start" -> simklApi.scrobbleStart(clientId = simklCid, auth = auth, body = payload)
                    "pause" -> simklApi.scrobblePause(clientId = simklCid, auth = auth, body = payload)
                    else -> {
                        simklApi.scrobbleStop(clientId = simklCid, auth = auth, body = payload)
                        if (clamped >= Constants.WATCHED_THRESHOLD_PERCENT) {
                            simklApi.addToHistory(
                                clientId = simklCid,
                                auth = auth,
                                body = buildHistoryPayload(mediaType, title, year, imdbId, tmdbId, season, episode)
                            )
                        }
                    }
                }
            }
        }
        Unit
    }

    override suspend fun setWatched(
        mediaType: MediaType,
        title: String,
        year: Int?,
        imdbId: String?,
        tmdbId: Int?,
        season: Int?,
        episode: Int?,
        watched: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildHistoryPayload(mediaType, title, year, imdbId, tmdbId, season, episode)
            val traktToken = credentials.traktAccessToken
            val traktCid = credentials.traktClientId
            if (!traktToken.isNullOrBlank() && traktCid.isNotBlank()) {
                val auth = "Bearer $traktToken"
                if (watched) traktApi.addToHistory(clientId = traktCid, auth = auth, body = payload)
                else traktApi.removeFromHistory(clientId = traktCid, auth = auth, body = payload)
            }
            val simklToken = credentials.simklAccessToken
            val simklCid = credentials.simklClientId
            if (!simklToken.isNullOrBlank() && simklCid.isNotBlank()) {
                val auth = "Bearer $simklToken"
                if (watched) simklApi.addToHistory(clientId = simklCid, auth = auth, body = payload)
                else simklApi.removeFromHistory(clientId = simklCid, auth = auth, body = payload)
            }
            Unit
        }
    }

    private fun buildScrobblePayload(
        mediaType: MediaType,
        title: String,
        year: Int?,
        imdbId: String?,
        tmdbId: Int?,
        season: Int?,
        episode: Int?,
        progress: Double
    ): JsonObject = buildJsonObject {
        if (mediaType == MediaType.SERIES && season != null && episode != null) {
            putJsonObject("show") {
                put("title", title)
                year?.let { put("year", it) }
                putJsonObject("ids") {
                    imdbId?.takeIf { it.isNotBlank() }?.let { put("imdb", it) }
                    tmdbId?.let { put("tmdb", it) }
                }
            }
            putJsonObject("episode") {
                put("season", season)
                put("number", episode)
            }
        } else {
            putJsonObject("movie") {
                put("title", title)
                year?.let { put("year", it) }
                putJsonObject("ids") {
                    imdbId?.takeIf { it.isNotBlank() }?.let { put("imdb", it) }
                    tmdbId?.let { put("tmdb", it) }
                }
            }
        }
        put("progress", progress)
    }

    private fun buildHistoryPayload(
        mediaType: MediaType,
        title: String,
        year: Int?,
        imdbId: String?,
        tmdbId: Int?,
        season: Int?,
        episode: Int?
    ): JsonObject = buildJsonObject {
        if (mediaType == MediaType.SERIES) {
            put("shows", buildJsonArray {
                add(buildJsonObject {
                    put("title", title)
                    year?.let { put("year", it) }
                    putJsonObject("ids") {
                        imdbId?.takeIf { it.isNotBlank() }?.let { put("imdb", it) }
                        tmdbId?.let { put("tmdb", it) }
                    }
                    if (season != null && episode != null) {
                        put("seasons", buildJsonArray {
                            add(buildJsonObject {
                                put("number", season)
                                put("episodes", buildJsonArray {
                                    add(buildJsonObject { put("number", episode) })
                                })
                            })
                        })
                    }
                })
            })
        } else {
            put("movies", buildJsonArray {
                add(buildJsonObject {
                    put("title", title)
                    year?.let { put("year", it) }
                    putJsonObject("ids") {
                        imdbId?.takeIf { it.isNotBlank() }?.let { put("imdb", it) }
                        tmdbId?.let { put("tmdb", it) }
                    }
                })
            })
        }
    }
}
