package com.aritraflix.app.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST

@Serializable
data class TraktDeviceCodeRequest(
    @SerialName("client_id") val clientId: String
)

@Serializable
data class TraktDeviceCodeResponse(
    @SerialName("device_code") val deviceCode: String,
    @SerialName("user_code") val userCode: String,
    @SerialName("verification_url") val verificationUrl: String,
    @SerialName("expires_in") val expiresIn: Int,
    val interval: Int
)

@Serializable
data class TraktTokenPollRequest(
    val code: String,
    @SerialName("client_id") val clientId: String,
    @SerialName("client_secret") val clientSecret: String
)

@Serializable
data class TraktTokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String? = null
)

@Serializable
data class TraktUserSettings(
    val user: TraktUser? = null
)

@Serializable
data class TraktUser(
    val username: String? = null
)

interface TraktApi {
    @POST("oauth/device/code")
    suspend fun requestDeviceCode(
        @Header("trakt-api-version") version: String = "2",
        @Header("trakt-api-key") clientId: String,
        @Body body: TraktDeviceCodeRequest
    ): Response<TraktDeviceCodeResponse>

    @POST("oauth/device/token")
    suspend fun pollToken(
        @Header("trakt-api-version") version: String = "2",
        @Header("trakt-api-key") clientId: String,
        @Body body: TraktTokenPollRequest
    ): Response<TraktTokenResponse>

    @GET("users/settings")
    suspend fun getUserSettings(
        @Header("trakt-api-version") version: String = "2",
        @Header("trakt-api-key") clientId: String,
        @Header("Authorization") auth: String
    ): Response<TraktUserSettings>

    @POST("scrobble/start")
    suspend fun scrobbleStart(
        @Header("trakt-api-version") version: String = "2",
        @Header("trakt-api-key") clientId: String,
        @Header("Authorization") auth: String,
        @Body body: JsonObject
    ): Response<Unit>

    @POST("scrobble/pause")
    suspend fun scrobblePause(
        @Header("trakt-api-version") version: String = "2",
        @Header("trakt-api-key") clientId: String,
        @Header("Authorization") auth: String,
        @Body body: JsonObject
    ): Response<Unit>

    @POST("scrobble/stop")
    suspend fun scrobbleStop(
        @Header("trakt-api-version") version: String = "2",
        @Header("trakt-api-key") clientId: String,
        @Header("Authorization") auth: String,
        @Body body: JsonObject
    ): Response<Unit>

    @POST("sync/history")
    suspend fun addToHistory(
        @Header("trakt-api-version") version: String = "2",
        @Header("trakt-api-key") clientId: String,
        @Header("Authorization") auth: String,
        @Body body: JsonObject
    ): Response<Unit>

    @POST("sync/history/remove")
    suspend fun removeFromHistory(
        @Header("trakt-api-version") version: String = "2",
        @Header("trakt-api-key") clientId: String,
        @Header("Authorization") auth: String,
        @Body body: JsonObject
    ): Response<Unit>
}
