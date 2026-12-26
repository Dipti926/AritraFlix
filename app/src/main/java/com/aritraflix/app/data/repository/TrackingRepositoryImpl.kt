package com.aritraflix.app.data.repository

import com.aritraflix.app.BuildConfig
import com.aritraflix.app.data.local.PreferencesStore
import com.aritraflix.app.data.local.SecureCredentialStore
import com.aritraflix.app.data.remote.PollDecision
import com.aritraflix.app.data.remote.SimklApi
import com.aritraflix.app.data.remote.TrackingErrorParser
import com.aritraflix.app.data.remote.TraktApi
import com.aritraflix.app.data.remote.TraktDeviceCodeRequest
import com.aritraflix.app.data.remote.TraktTokenPollRequest
import com.aritraflix.app.domain.model.DeviceAuthSession
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.TrackingAccountStatus
import com.aritraflix.app.domain.model.TrackingProvider
import com.aritraflix.app.domain.repository.TrackingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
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
    private val credentials: SecureCredentialStore,
    private val preferencesStore: PreferencesStore
) : TrackingRepository {

    private val simklAppName: String get() = BuildConfig.SIMKL_APP_NAME.ifBlank { "aritraflix" }
    private val simklAppVersion: String get() = BuildConfig.VERSION_NAME

    override fun observeAccountStatuses(): Flow<List<TrackingAccountStatus>> =
        credentials.authChangeTick.map {
            listOf(
                TrackingAccountStatus(
                    provider = TrackingProvider.TRAKT,
                    isConnected = !credentials.traktAccessToken.isNullOrBlank(),
                    username = credentials.traktUsername,
                    lastSyncedAtMs = credentials.traktLastSyncedAtMs
                ),
                TrackingAccountStatus(
                    provider = TrackingProvider.SIMKL,
                    isConnected = !credentials.simklAccessToken.isNullOrBlank(),
                    username = credentials.simklUsername,
                    lastSyncedAtMs = credentials.simklLastSyncedAtMs
                )
            )
        }

    override suspend fun startDeviceAuth(provider: TrackingProvider): Result<DeviceAuthSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (provider) {
                    TrackingProvider.TRAKT -> {
                        val cid = credentials.traktClientId.trim()
                        require(cid.isNotBlank()) {
                            "Enter your Trakt Client ID first (create a free app at trakt.tv/oauth/applications)."
                        }
                        val response = traktApi.requestDeviceCode(
                            clientId = cid,
                            body = TraktDeviceCodeRequest(clientId = cid)
                        )
                        if (!response.isSuccessful) {
                            val errBody = runCatching { response.errorBody()?.string() }.getOrNull()
                            error(TrackingErrorParser.parseTraktStartError(response.code(), errBody))
                        }
                        val res = response.body() ?: error("Trakt returned an empty response.")
                        DeviceAuthSession(
                            provider = TrackingProvider.TRAKT,
                            userCode = res.userCode,
                            verificationUrl = res.verificationUrl.ifBlank { "https://trakt.tv/activate" },
                            deviceCode = res.deviceCode,
                            intervalSeconds = res.interval.coerceAtLeast(5),
                            expiresInSeconds = res.expiresIn.coerceAtLeast(60)
                        )
                    }
                    TrackingProvider.SIMKL -> {
                        val cid = credentials.simklClientId.trim()
                        require(cid.isNotBlank()) {
                            "Enter your Simkl Client ID first (create a free app at simkl.com/settings/developer)."
                        }
                        val response = simklApi.requestPin(
                            clientId = cid,
                            appName = simklAppName,
                            appVersion = simklAppVersion
                        )
                        if (!response.isSuccessful) {
                            val errBody = runCatching { response.errorBody()?.string() }.getOrNull()
                            error(TrackingErrorParser.parseSimklStartError(response.code(), errBody))
                        }
                        val res = response.body() ?: error("Simkl returned an empty response.")
                        val userCode = res.userCode?.takeIf { it.isNotBlank() }
                            ?: error("Simkl did not return a PIN code. Check your Client ID.")
                        DeviceAuthSession(
                            provider = TrackingProvider.SIMKL,
                            userCode = userCode,
                            verificationUrl = res.verificationUrl?.takeIf { it.isNotBlank() } ?: "https://simkl.com/pin",
                            deviceCode = res.deviceCode ?: userCode,
                            intervalSeconds = res.interval.coerceAtLeast(5),
                            expiresInSeconds = res.expiresIn.coerceAtLeast(60)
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
                        val cid = credentials.traktClientId.trim()
                        val secret = credentials.traktClientSecret.trim()
                        require(cid.isNotBlank() && secret.isNotBlank()) {
                            "Trakt Client ID & Client Secret are required to finish login."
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
                            credentials.traktLastSyncedAtMs = System.currentTimeMillis()
                            true
                        } else {
                            val errBody = runCatching { res.errorBody()?.string() }.getOrNull()
                            when (val decision = TrackingErrorParser.parseTraktPollStatus(res.code(), errBody)) {
                                PollDecision.Pending -> false
                                PollDecision.SlowDown -> {
                                    delay(5_000L)
                                    false
                                }
                                is PollDecision.Error -> error(decision.message)
                            }
                        }
                    }
                    TrackingProvider.SIMKL -> {
                        val cid = credentials.simklClientId.trim()
                        val res = simklApi.pollPin(
                            userCode = session.userCode,
                            clientId = cid,
                            appName = simklAppName,
                            appVersion = simklAppVersion
                        )
                        val body = res.body()
                        if (res.isSuccessful && !body?.accessToken.isNullOrBlank()) {
                            val token = body!!.accessToken!!
                            credentials.simklAccessToken = token
                            val settings = runCatching {
                                simklApi.getUserSettings(
                                    clientId = cid,
                                    auth = "Bearer $token",
                                    appName = simklAppName,
                                    appVersion = simklAppVersion
                                )
                            }.getOrNull()
                            credentials.simklUsername = settings?.body()?.user?.name ?: "Simkl User"
                            credentials.simklLastSyncedAtMs = System.currentTimeMillis()
                            true
                        } else {
                            val errBody = if (!res.isSuccessful) runCatching { res.errorBody()?.string() }.getOrNull() else null
                            when (
                                val decision = TrackingErrorParser.parseSimklPollStatus(
                                    httpCode = res.code(),
                                    resultField = body?.result,
                                    messageField = body?.message,
                                    errorBody = errBody
                                )
                            ) {
                                PollDecision.Pending -> false
                                PollDecision.SlowDown -> {
                                    delay(5_000L)
                                    false
                                }
                                is PollDecision.Error -> error(decision.message)
                            }
                        }
                    }
                }
            }
        }

    override suspend fun syncAccount(provider: TrackingProvider): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (provider) {
                    TrackingProvider.TRAKT -> {
                        val cid = credentials.traktClientId.trim()
                        val token = credentials.traktAccessToken
                            ?: error("Connect Trakt first.")
                        require(cid.isNotBlank()) { "Trakt Client ID is missing." }
                        val res = traktApi.getUserSettings(clientId = cid, auth = "Bearer $token")
                        if (!res.isSuccessful) {
                            val errBody = runCatching { res.errorBody()?.string() }.getOrNull()
                            error(TrackingErrorParser.parseSyncError("Trakt", res.code(), errBody))
                        }
                        res.body()?.user?.username?.takeIf { it.isNotBlank() }?.let {
                            credentials.traktUsername = it
                        }
                        credentials.traktLastSyncedAtMs = System.currentTimeMillis()
                    }
                    TrackingProvider.SIMKL -> {
                        val cid = credentials.simklClientId.trim()
                        val token = credentials.simklAccessToken
                            ?: error("Connect Simkl first.")
                        require(cid.isNotBlank()) { "Simkl Client ID is missing." }
                        val res = simklApi.getUserSettings(
                            clientId = cid,
                            auth = "Bearer $token",
                            appName = simklAppName,
                            appVersion = simklAppVersion
                        )
                        if (!res.isSuccessful) {
                            val errBody = runCatching { res.errorBody()?.string() }.getOrNull()
                            error(TrackingErrorParser.parseSyncError("Simkl", res.code(), errBody))
                        }
                        res.body()?.user?.name?.takeIf { it.isNotBlank() }?.let {
                            credentials.simklUsername = it
                        }
                        credentials.simklLastSyncedAtMs = System.currentTimeMillis()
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
        val threshold = preferencesStore.settingsFlow.first().watchedThresholdPercent.toDouble()
        val payload = buildScrobblePayload(mediaType, title, year, imdbId, tmdbId, season, episode, clamped)

        val traktToken = credentials.traktAccessToken
        val traktCid = credentials.traktClientId.trim()
        if (!traktToken.isNullOrBlank() && traktCid.isNotBlank()) {
            val auth = "Bearer $traktToken"
            runCatching {
                when (action) {
                    "start" -> traktApi.scrobbleStart(clientId = traktCid, auth = auth, body = payload)
                    "pause" -> traktApi.scrobblePause(clientId = traktCid, auth = auth, body = payload)
                    else -> {
                        traktApi.scrobbleStop(clientId = traktCid, auth = auth, body = payload)
                        if (clamped >= threshold) {
                            traktApi.addToHistory(
                                clientId = traktCid,
                                auth = auth,
                                body = buildHistoryPayload(mediaType, title, year, imdbId, tmdbId, season, episode)
                            )
                        }
                    }
                }
                credentials.traktLastSyncedAtMs = System.currentTimeMillis()
            }
        }

        val simklToken = credentials.simklAccessToken
        val simklCid = credentials.simklClientId.trim()
        if (!simklToken.isNullOrBlank() && simklCid.isNotBlank()) {
            val auth = "Bearer $simklToken"
            runCatching {
                when (action) {
                    "start" -> simklApi.scrobbleStart(
                        clientId = simklCid,
                        auth = auth,
                        appName = simklAppName,
                        appVersion = simklAppVersion,
                        body = payload
                    )
                    "pause" -> simklApi.scrobblePause(
                        clientId = simklCid,
                        auth = auth,
                        appName = simklAppName,
                        appVersion = simklAppVersion,
                        body = payload
                    )
                    else -> {
                        simklApi.scrobbleStop(
                            clientId = simklCid,
                            auth = auth,
                            appName = simklAppName,
                            appVersion = simklAppVersion,
                            body = payload
                        )
                        if (clamped >= threshold) {
                            simklApi.addToHistory(
                                clientId = simklCid,
                                auth = auth,
                                appName = simklAppName,
                                appVersion = simklAppVersion,
                                body = buildHistoryPayload(mediaType, title, year, imdbId, tmdbId, season, episode)
                            )
                        }
                    }
                }
                credentials.simklLastSyncedAtMs = System.currentTimeMillis()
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
            val traktCid = credentials.traktClientId.trim()
            if (!traktToken.isNullOrBlank() && traktCid.isNotBlank()) {
                val auth = "Bearer $traktToken"
                val res = if (watched) traktApi.addToHistory(clientId = traktCid, auth = auth, body = payload)
                else traktApi.removeFromHistory(clientId = traktCid, auth = auth, body = payload)
                if (!res.isSuccessful) {
                    val errBody = runCatching { res.errorBody()?.string() }.getOrNull()
                    error(TrackingErrorParser.parseSyncError("Trakt", res.code(), errBody))
                }
                credentials.traktLastSyncedAtMs = System.currentTimeMillis()
            }
            val simklToken = credentials.simklAccessToken
            val simklCid = credentials.simklClientId.trim()
            if (!simklToken.isNullOrBlank() && simklCid.isNotBlank()) {
                val auth = "Bearer $simklToken"
                val res = if (watched) simklApi.addToHistory(
                    clientId = simklCid,
                    auth = auth,
                    appName = simklAppName,
                    appVersion = simklAppVersion,
                    body = payload
                ) else simklApi.removeFromHistory(
                    clientId = simklCid,
                    auth = auth,
                    appName = simklAppName,
                    appVersion = simklAppVersion,
                    body = payload
                )
                if (!res.isSuccessful) {
                    val errBody = runCatching { res.errorBody()?.string() }.getOrNull()
                    error(TrackingErrorParser.parseSyncError("Simkl", res.code(), errBody))
                }
                credentials.simklLastSyncedAtMs = System.currentTimeMillis()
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
