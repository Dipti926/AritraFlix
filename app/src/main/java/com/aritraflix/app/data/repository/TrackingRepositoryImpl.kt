package com.aritraflix.app.data.repository

import com.aritraflix.app.BuildConfig
import com.aritraflix.app.core.Constants
import com.aritraflix.app.data.local.PreferencesStore
import com.aritraflix.app.data.local.SecureCredentialStore
import com.aritraflix.app.data.remote.PollDecision
import com.aritraflix.app.data.remote.SimklApi
import com.aritraflix.app.data.remote.TrackingErrorParser
import com.aritraflix.app.data.remote.TraktApi
import com.aritraflix.app.data.remote.TraktDeviceCodeRequest
import com.aritraflix.app.data.remote.TraktRefreshTokenRequest
import com.aritraflix.app.data.remote.TraktTokenPollRequest
import com.aritraflix.app.domain.model.DeviceAuthSession
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.TrackingAccountStatus
import com.aritraflix.app.domain.model.TrackingProvider
import com.aritraflix.app.domain.model.WatchProgress
import com.aritraflix.app.domain.model.WatchProgressSource
import com.aritraflix.app.domain.repository.TrackingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.util.concurrent.ConcurrentHashMap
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
    private val refreshMutex = Mutex()

    /** Tracks whether an active Simkl device session was started via AUTH V2 (true) or legacy V1 PIN (false). */
    private val simklSessionIsV2 = ConcurrentHashMap<String, Boolean>()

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
                            "Paste your Trakt Client ID below (free at trakt.tv/oauth/applications — Client Secret is optional for new apps)."
                        }
                        val response = traktApi.requestDeviceCode(
                            url = "${Constants.TRAKT_AUTH_BASE_URL}oauth/device/code",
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
                            verificationUrl = res.verificationUrl.ifBlank { "https://auth.trakt.tv/activate" },
                            deviceCode = res.deviceCode,
                            intervalSeconds = res.interval.coerceAtLeast(5),
                            expiresInSeconds = res.expiresIn.coerceAtLeast(60)
                        )
                    }
                    TrackingProvider.SIMKL -> {
                        val cid = credentials.simklClientId.trim()
                        require(cid.isNotBlank()) {
                            "Paste your Simkl Client ID below (free at simkl.com/settings/developer — choose 'TV, devices & command line')."
                        }
                        // 1. Try Simkl AUTH V2 (OAuth 2.0 Device Flow) first — required for all newly created Simkl apps
                        val v2Response = simklApi.requestOAuth2DeviceCode(
                            clientId = cid,
                            scope = Constants.SIMKL_OAUTH2_SCOPE,
                            appName = simklAppName,
                            appVersion = simklAppVersion
                        )
                        if (v2Response.isSuccessful) {
                            val res = v2Response.body() ?: error("Simkl returned an empty OAuth2 response.")
                            simklSessionIsV2[res.deviceCode] = true
                            val verifyUrl = res.verificationUriComplete
                                ?: res.verificationUri
                                ?: res.verificationUrl
                                ?: "https://simkl.com/pin"
                            DeviceAuthSession(
                                provider = TrackingProvider.SIMKL,
                                userCode = res.userCode,
                                verificationUrl = verifyUrl,
                                deviceCode = res.deviceCode,
                                intervalSeconds = res.interval.coerceAtLeast(5),
                                expiresInSeconds = res.expiresIn.coerceAtLeast(60)
                            )
                        } else {
                            val v2Err = runCatching { v2Response.errorBody()?.string() }.getOrNull()
                            // 2. Automatically fall back to legacy V1 PIN flow if user entered a V1 Client ID
                            if (TrackingErrorParser.isSimklV1OnlyClientError(v2Response.code(), v2Err)) {
                                val v1Response = simklApi.requestPin(
                                    clientId = cid,
                                    appName = simklAppName,
                                    appVersion = simklAppVersion
                                )
                                if (!v1Response.isSuccessful) {
                                    val v1Err = runCatching { v1Response.errorBody()?.string() }.getOrNull()
                                    error(TrackingErrorParser.parseSimklStartError(v1Response.code(), v1Err))
                                }
                                val res = v1Response.body() ?: error("Simkl returned an empty PIN response.")
                                val userCode = res.userCode?.takeIf { it.isNotBlank() }
                                    ?: error("Simkl did not return a PIN code. Check your Client ID.")
                                val devCode = res.deviceCode ?: userCode
                                simklSessionIsV2[devCode] = false
                                DeviceAuthSession(
                                    provider = TrackingProvider.SIMKL,
                                    userCode = userCode,
                                    verificationUrl = res.verificationUrl?.takeIf { it.isNotBlank() } ?: "https://simkl.com/pin",
                                    deviceCode = devCode,
                                    intervalSeconds = res.interval.coerceAtLeast(5),
                                    expiresInSeconds = res.expiresIn.coerceAtLeast(60)
                                )
                            } else {
                                error(TrackingErrorParser.parseSimklStartError(v2Response.code(), v2Err))
                            }
                        }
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
                        val secret = credentials.traktClientSecret.trim().ifBlank { null }
                        require(cid.isNotBlank()) { "Trakt Client ID is required." }
                        val res = traktApi.pollToken(
                            url = "${Constants.TRAKT_AUTH_BASE_URL}oauth/device/token",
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
                            credentials.traktTokenExpiresAtMs = System.currentTimeMillis() + token.expiresIn * 1000L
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
                        val isV2 = simklSessionIsV2[session.deviceCode] ?: true
                        if (isV2) {
                            val res = simklApi.pollOAuth2DeviceToken(
                                clientId = cid,
                                deviceCode = session.deviceCode,
                                appName = simklAppName,
                                appVersion = simklAppVersion
                            )
                            if (res.isSuccessful) {
                                val token = res.body() ?: return@runCatching false
                                credentials.simklAuthIsV2 = true
                                credentials.simklAccessToken = token.accessToken
                                credentials.simklRefreshToken = token.refreshToken
                                credentials.simklTokenExpiresAtMs = System.currentTimeMillis() + token.expiresIn * 1000L
                                val settings = runCatching {
                                    simklApi.getUserSettings(
                                        clientId = cid,
                                        auth = "Bearer ${token.accessToken}",
                                        appName = simklAppName,
                                        appVersion = simklAppVersion
                                    )
                                }.getOrNull()
                                credentials.simklUsername = settings?.body()?.user?.name ?: "Simkl User"
                                credentials.simklLastSyncedAtMs = System.currentTimeMillis()
                                simklSessionIsV2.remove(session.deviceCode)
                                true
                            } else {
                                val errBody = runCatching { res.errorBody()?.string() }.getOrNull()
                                when (val decision = TrackingErrorParser.parseSimklOAuth2PollStatus(res.code(), errBody)) {
                                    PollDecision.Pending -> false
                                    PollDecision.SlowDown -> {
                                        delay(5_000L)
                                        false
                                    }
                                    is PollDecision.Error -> {
                                        simklSessionIsV2.remove(session.deviceCode)
                                        error(decision.message)
                                    }
                                }
                            }
                        } else {
                            val res = simklApi.pollPin(
                                userCode = session.userCode,
                                clientId = cid,
                                appName = simklAppName,
                                appVersion = simklAppVersion
                            )
                            val body = res.body()
                            if (res.isSuccessful && !body?.accessToken.isNullOrBlank()) {
                                val token = body!!.accessToken!!
                                credentials.simklAuthIsV2 = false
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
                                simklSessionIsV2.remove(session.deviceCode)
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
                                    is PollDecision.Error -> {
                                        simklSessionIsV2.remove(session.deviceCode)
                                        error(decision.message)
                                    }
                                }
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
                        val token = ensureValidTraktToken() ?: error("Connect Trakt first.")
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
                        val token = ensureValidSimklToken() ?: error("Connect Simkl first.")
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

    override suspend fun fetchPlaybackProgress(source: WatchProgressSource): List<WatchProgress> =
        withContext(Dispatchers.IO) {
            when (source) {
                WatchProgressSource.NUVIO_SYNC -> emptyList()
                WatchProgressSource.TRAKT -> {
                    val cid = credentials.traktClientId.trim()
                    val token = ensureValidTraktToken() ?: return@withContext emptyList()
                    if (cid.isBlank()) return@withContext emptyList()
                    val res = runCatching {
                        traktApi.getPlaybackProgress(clientId = cid, auth = "Bearer $token")
                    }.getOrNull()
                    if (res?.isSuccessful == true) {
                        parsePlaybackArray(res.body())
                    } else emptyList()
                }
                WatchProgressSource.SIMKL -> {
                    val cid = credentials.simklClientId.trim()
                    val token = ensureValidSimklToken() ?: return@withContext emptyList()
                    if (cid.isBlank()) return@withContext emptyList()
                    val res = runCatching {
                        simklApi.getPlaybackProgress(
                            clientId = cid,
                            auth = "Bearer $token",
                            appName = simklAppName,
                            appVersion = simklAppVersion
                        )
                    }.getOrNull()
                    if (res?.isSuccessful == true) {
                        parsePlaybackArray(res.body())
                    } else emptyList()
                }
            }
        }

    private fun parsePlaybackArray(array: JsonArray?): List<WatchProgress> {
        if (array == null) return emptyList()
        return array.mapNotNull { el ->
            runCatching {
                val obj = el.jsonObject
                val progressPct = obj["progress"]?.jsonPrimitive?.doubleOrNull ?: return@runCatching null
                val typeStr = obj["type"]?.jsonPrimitive?.content.orEmpty()
                if (typeStr.equals("episode", true)) {
                    val show = obj["show"]?.jsonObject ?: return@runCatching null
                    val ids = show["ids"]?.jsonObject
                    val imdb = ids?.get("imdb")?.jsonPrimitive?.content
                    val tmdb = ids?.get("tmdb")?.jsonPrimitive?.intOrNull
                    val mediaId = imdb?.takeIf { it.isNotBlank() } ?: tmdb?.let { "tmdb:$it" } ?: return@runCatching null
                    val ep = obj["episode"]?.jsonObject
                    val seasonNum = ep?.get("season")?.jsonPrimitive?.intOrNull
                    val epNum = ep?.get("number")?.jsonPrimitive?.intOrNull
                    val epId = if (seasonNum != null && epNum != null) "$mediaId:$seasonNum:$epNum" else null
                    val title = show["title"]?.jsonPrimitive?.content.orEmpty()
                    if (title.isBlank()) return@runCatching null
                    WatchProgress(
                        mediaId = mediaId,
                        episodeId = epId,
                        mediaType = MediaType.SERIES,
                        title = title,
                        posterUrl = com.aritraflix.app.core.PosterUrlResolver.metahubPosterUrl(imdb),
                        positionMs = (progressPct * 1000.0).toLong(),
                        durationMs = 100_000L
                    )
                } else {
                    val movie = obj["movie"]?.jsonObject ?: return@runCatching null
                    val ids = movie["ids"]?.jsonObject
                    val imdb = ids?.get("imdb")?.jsonPrimitive?.content
                    val tmdb = ids?.get("tmdb")?.jsonPrimitive?.intOrNull
                    val mediaId = imdb?.takeIf { it.isNotBlank() } ?: tmdb?.let { "tmdb:$it" } ?: return@runCatching null
                    val title = movie["title"]?.jsonPrimitive?.content.orEmpty()
                    if (title.isBlank()) return@runCatching null
                    WatchProgress(
                        mediaId = mediaId,
                        episodeId = null,
                        mediaType = MediaType.MOVIE,
                        title = title,
                        posterUrl = com.aritraflix.app.core.PosterUrlResolver.metahubPosterUrl(imdb),
                        positionMs = (progressPct * 1000.0).toLong(),
                        durationMs = 100_000L
                    )
                }
            }.getOrNull()
        }
    }

    private suspend fun ensureValidTraktToken(): String? = refreshMutex.withLock {
        val current = credentials.traktAccessToken ?: return@withLock null
        val refresh = credentials.traktRefreshToken
        val exp = credentials.traktTokenExpiresAtMs
        if (refresh != null && exp > 0L && System.currentTimeMillis() >= exp - 300_000L) {
            val cid = credentials.traktClientId.trim()
            val secret = credentials.traktClientSecret.trim().ifBlank { null }
            val res = runCatching {
                traktApi.refreshToken(
                    url = "${Constants.TRAKT_AUTH_BASE_URL}oauth/token",
                    clientId = cid,
                    body = TraktRefreshTokenRequest(
                        refreshToken = refresh,
                        clientId = cid,
                        clientSecret = secret
                    )
                )
            }.getOrNull()
            if (res?.isSuccessful == true && res.body() != null) {
                val body = res.body()!!
                credentials.traktAccessToken = body.accessToken
                body.refreshToken?.let { credentials.traktRefreshToken = it }
                credentials.traktTokenExpiresAtMs = System.currentTimeMillis() + body.expiresIn * 1000L
                return@withLock body.accessToken
            }
        }
        current
    }

    private suspend fun ensureValidSimklToken(): String? = refreshMutex.withLock {
        val current = credentials.simklAccessToken ?: return@withLock null
        if (!credentials.simklAuthIsV2) return@withLock current
        val refresh = credentials.simklRefreshToken ?: return@withLock current
        val exp = credentials.simklTokenExpiresAtMs
        if (exp > 0L && System.currentTimeMillis() >= exp - 300_000L) {
            val cid = credentials.simklClientId.trim()
            val res = runCatching {
                simklApi.refreshOAuth2Token(
                    clientId = cid,
                    refreshToken = refresh,
                    appName = simklAppName,
                    appVersion = simklAppVersion
                )
            }.getOrNull()
            if (res?.isSuccessful == true && res.body() != null) {
                val body = res.body()!!
                credentials.simklAccessToken = body.accessToken
                body.refreshToken?.let { credentials.simklRefreshToken = it }
                credentials.simklTokenExpiresAtMs = System.currentTimeMillis() + body.expiresIn * 1000L
                return@withLock body.accessToken
            }
        }
        current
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

        val traktToken = ensureValidTraktToken()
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

        val simklToken = ensureValidSimklToken()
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
            val traktToken = ensureValidTraktToken()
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
            val simklToken = ensureValidSimklToken()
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

    override suspend fun createRemoteTraktList(name: String, description: String): Long? = withContext(Dispatchers.IO) {
        val traktToken = ensureValidTraktToken() ?: return@withContext null
        val traktCid = credentials.traktClientId.trim().ifBlank { return@withContext null }
        runCatching {
            val body = buildJsonObject {
                put("name", name)
                put("description", description)
                put("privacy", "private")
                put("display_numbers", false)
            }
            val res = traktApi.createUserList(
                clientId = traktCid,
                auth = "Bearer $traktToken",
                body = body
            )
            if (res.isSuccessful) {
                res.body()?.get("ids")?.jsonObject?.get("trakt")?.jsonPrimitive?.content?.toLongOrNull()
            } else null
        }.getOrNull()
    }

    override suspend fun pushItemToRemoteLists(
        item: com.aritraflix.app.domain.model.PlaylistItem,
        traktListId: Long?,
        isDefaultWatchlist: Boolean,
        remove: Boolean
    ) = withContext(Dispatchers.IO) {
        val payload = buildHistoryPayload(
            mediaType = item.mediaType,
            title = item.title,
            year = item.year,
            imdbId = item.imdbId,
            tmdbId = item.tmdbId,
            season = null,
            episode = null
        )

        // 1. Sync to Trakt custom list or default Watchlist
        val traktToken = ensureValidTraktToken()
        val traktCid = credentials.traktClientId.trim()
        if (!traktToken.isNullOrBlank() && traktCid.isNotBlank()) {
            val auth = "Bearer $traktToken"
            runCatching {
                when {
                    isDefaultWatchlist && remove -> traktApi.removeFromWatchlist(clientId = traktCid, auth = auth, body = payload)
                    isDefaultWatchlist -> traktApi.addToWatchlist(clientId = traktCid, auth = auth, body = payload)
                    traktListId != null && remove -> traktApi.removeItemsFromList(listId = traktListId, clientId = traktCid, auth = auth, body = payload)
                    traktListId != null -> traktApi.addItemsToList(listId = traktListId, clientId = traktCid, auth = auth, body = payload)
                }
                credentials.traktLastSyncedAtMs = System.currentTimeMillis()
            }
        }

        // 2. Sync additions to Simkl Watchlist (plantowatch) — Simkl groups lists by watch status
        if (!remove) {
            val simklToken = ensureValidSimklToken()
            val simklCid = credentials.simklClientId.trim()
            if (!simklToken.isNullOrBlank() && simklCid.isNotBlank()) {
                val simklPayload = buildJsonObject {
                    val key = if (item.mediaType == MediaType.SERIES) "shows" else "movies"
                    put(key, buildJsonArray {
                        add(buildJsonObject {
                            put("to", "plantowatch")
                            put("title", item.title)
                            item.year?.let { put("year", it) }
                            putJsonObject("ids") {
                                item.imdbId?.takeIf { it.isNotBlank() }?.let { put("imdb", it) }
                                item.tmdbId?.let { put("tmdb", it) }
                            }
                        })
                    })
                }
                runCatching {
                    simklApi.addToList(
                        clientId = simklCid,
                        auth = "Bearer $simklToken",
                        appName = simklAppName,
                        appVersion = simklAppVersion,
                        body = simklPayload
                    )
                    credentials.simklLastSyncedAtMs = System.currentTimeMillis()
                }
            }
        }
    }

    override suspend fun fetchRemoteLibraryPlaylists(): List<com.aritraflix.app.domain.model.Playlist> =
        withContext(Dispatchers.IO) {
            val result = mutableListOf<com.aritraflix.app.domain.model.Playlist>()

            // 1. Trakt Watchlist + Custom Lists
            val traktToken = ensureValidTraktToken()
            val traktCid = credentials.traktClientId.trim()
            if (!traktToken.isNullOrBlank() && traktCid.isNotBlank()) {
                val auth = "Bearer $traktToken"
                runCatching {
                    val wlRes = traktApi.getWatchlist(clientId = traktCid, auth = auth)
                    if (wlRes.isSuccessful) {
                        val items = parseTraktListItems(wlRes.body(), "watchlist-default")
                        if (items.isNotEmpty()) {
                            result.add(
                                com.aritraflix.app.domain.model.Playlist(
                                    id = "watchlist-default",
                                    name = "Watchlist",
                                    description = "Synced with Trakt & Simkl",
                                    isDefault = true,
                                    items = items
                                )
                            )
                        }
                    }
                }
                runCatching {
                    val listsRes = traktApi.getUserLists(clientId = traktCid, auth = auth)
                    if (listsRes.isSuccessful) {
                        val arr = listsRes.body() ?: JsonArray(emptyList())
                        for (el in arr) {
                            val obj = runCatching { el.jsonObject }.getOrNull() ?: continue
                            val name = obj["name"]?.jsonPrimitive?.content ?: continue
                            val desc = obj["description"]?.jsonPrimitive?.content.orEmpty()
                            val traktId = obj["ids"]?.jsonObject?.get("trakt")?.jsonPrimitive?.content?.toLongOrNull() ?: continue
                            val itemsRes = runCatching {
                                traktApi.getUserListItems(listId = traktId, clientId = traktCid, auth = auth)
                            }.getOrNull()
                            val items = if (itemsRes?.isSuccessful == true) {
                                parseTraktListItems(itemsRes.body(), "trakt-$traktId")
                            } else emptyList()
                            result.add(
                                com.aritraflix.app.domain.model.Playlist(
                                    id = "trakt-$traktId",
                                    name = name,
                                    description = desc,
                                    traktListId = traktId,
                                    isDefault = false,
                                    items = items
                                )
                            )
                        }
                    }
                    credentials.traktLastSyncedAtMs = System.currentTimeMillis()
                }
            }

            // 2. Simkl Watchlist (plantowatch)
            val simklToken = ensureValidSimklToken()
            val simklCid = credentials.simklClientId.trim()
            if (!simklToken.isNullOrBlank() && simklCid.isNotBlank()) {
                runCatching {
                    val allRes = simklApi.getAllItems(
                        clientId = simklCid,
                        auth = "Bearer $simklToken",
                        appName = simklAppName,
                        appVersion = simklAppVersion
                    )
                    if (allRes.isSuccessful) {
                        val root = allRes.body() ?: return@runCatching
                        val simklItems = mutableListOf<com.aritraflix.app.domain.model.PlaylistItem>()
                        listOf("movies" to MediaType.MOVIE, "shows" to MediaType.SERIES).forEach { (key, type) ->
                            val arr = root[key] as? JsonArray ?: return@forEach
                            for (el in arr) {
                                val entry = runCatching { el.jsonObject }.getOrNull() ?: continue
                                val status = entry["status"]?.jsonPrimitive?.content.orEmpty()
                                if (status != "plantowatch" && status != "watching") continue
                                val mediaObj = (if (type == MediaType.SERIES) entry["show"] else entry["movie"])
                                    ?.let { runCatching { it.jsonObject }.getOrNull() } ?: continue
                                val title = mediaObj["title"]?.jsonPrimitive?.content ?: continue
                                val year = mediaObj["year"]?.jsonPrimitive?.intOrNull
                                val ids = mediaObj["ids"]?.jsonObject
                                val imdb = ids?.get("imdb")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                                val tmdb = ids?.get("tmdb")?.jsonPrimitive?.intOrNull
                                val poster = mediaObj["poster"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let {
                                    if (it.startsWith("http")) it else "https://simkl.in/posters/${it}_m.jpg"
                                }
                                val mediaId = imdb ?: tmdb?.let { "tmdb:$it" } ?: "simkl:$title"
                                simklItems.add(
                                    com.aritraflix.app.domain.model.PlaylistItem(
                                        playlistId = "watchlist-default",
                                        mediaId = mediaId,
                                        mediaType = type,
                                        title = title,
                                        posterUrl = poster,
                                        year = year,
                                        imdbId = imdb,
                                        tmdbId = tmdb
                                    )
                                )
                            }
                        }
                        if (simklItems.isNotEmpty()) {
                            val existingWl = result.indexOfFirst { it.id == "watchlist-default" }
                            if (existingWl >= 0) {
                                val merged = (result[existingWl].items + simklItems).distinctBy { it.mediaId }
                                result[existingWl] = result[existingWl].copy(items = merged)
                            } else {
                                result.add(
                                    com.aritraflix.app.domain.model.Playlist(
                                        id = "watchlist-default",
                                        name = "Watchlist",
                                        description = "Synced with Simkl",
                                        isDefault = true,
                                        items = simklItems
                                    )
                                )
                            }
                        }
                    }
                    credentials.simklLastSyncedAtMs = System.currentTimeMillis()
                }
            }

            result
        }

    private fun parseTraktListItems(
        arr: JsonArray?,
        playlistId: String
    ): List<com.aritraflix.app.domain.model.PlaylistItem> {
        if (arr == null) return emptyList()
        val out = mutableListOf<com.aritraflix.app.domain.model.PlaylistItem>()
        for (el in arr) {
            val obj = runCatching { el.jsonObject }.getOrNull() ?: continue
            val typeStr = obj["type"]?.jsonPrimitive?.content.orEmpty()
            val isShow = typeStr.equals("show", true) || obj.containsKey("show")
            val mediaObj = (if (isShow) obj["show"] else obj["movie"])
                ?.let { runCatching { it.jsonObject }.getOrNull() } ?: continue
            val title = mediaObj["title"]?.jsonPrimitive?.content ?: continue
            val year = mediaObj["year"]?.jsonPrimitive?.intOrNull
            val ids = mediaObj["ids"]?.jsonObject
            val imdb = ids?.get("imdb")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            val tmdb = ids?.get("tmdb")?.jsonPrimitive?.intOrNull
            val mediaId = imdb ?: tmdb?.let { "tmdb:$it" } ?: continue
            out.add(
                com.aritraflix.app.domain.model.PlaylistItem(
                    playlistId = playlistId,
                    mediaId = mediaId,
                    mediaType = if (isShow) MediaType.SERIES else MediaType.MOVIE,
                    title = title,
                    posterUrl = com.aritraflix.app.core.PosterUrlResolver.metahubPosterUrl(imdb),
                    year = year,
                    imdbId = imdb,
                    tmdbId = tmdb
                )
            )
        }
        return out
    }
}
