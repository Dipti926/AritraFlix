package com.aritraflix.app.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Url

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
    @SerialName("client_secret") val clientSecret: String? = null
)

@Serializable
data class TraktRefreshTokenRequest(
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("client_id") val clientId: String,
    @SerialName("client_secret") val clientSecret: String? = null,
    @SerialName("redirect_uri") val redirectUri: String = "urn:ietf:wg:oauth:2.0:oob",
    @SerialName("grant_type") val grantType: String = "refresh_token"
)

@Serializable
data class TraktTokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("expires_in") val expiresIn: Long = 604_800L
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
    @POST
    suspend fun requestDeviceCode(
        @Url url: String,
        @Header("trakt-api-version") version: String = "2",
        @Header("trakt-api-key") clientId: String,
        @Body body: TraktDeviceCodeRequest
    ): Response<TraktDeviceCodeResponse>

    @POST
    suspend fun pollToken(
        @Url url: String,
        @Header("trakt-api-version") version: String = "2",
        @Header("trakt-api-key") clientId: String,
        @Body body: TraktTokenPollRequest
    ): Response<TraktTokenResponse>

    @POST
    suspend fun refreshToken(
        @Url url: String,
        @Header("trakt-api-version") version: String = "2",
        @Header("trakt-api-key") clientId: String,
        @Body body: TraktRefreshTokenRequest
    ): Response<TraktTokenResponse>

    @GET("users/settings")
    suspend fun getUserSettings(
        @Header("trakt-api-version") version: String = "2",
        @Header("trakt-api-key") clientId: String,
        @Header("Authorization") auth: String
    ): Response<TraktUserSettings>

    @GET("sync/playback")
    suspend fun getPlaybackProgress(
        @Header("trakt-api-version") version: String = "2",
        @Header("trakt-api-key") clientId: String,
        @Header("Authorization") auth: String
    ): Response<JsonArray>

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

    @GET("users/me/lists")
    suspend fun getUserLists(
        @Header("trakt-api-version") version: String = "2",
        @Header("trakt-api-key") clientId: String,
        @Header("Authorization") auth: String
    ): Response<JsonArray>

    @POST("users/me/lists")
    suspend fun createUserList(
        @Header("trakt-api-version") version: String = "2",
        @Header("trakt-api-key") clientId: String,
        @Header("Authorization") auth: String,
        @Body body: JsonObject
    ): Response<JsonObject>

    @GET("users/me/lists/{id}/items")
    suspend fun getUserListItems(
        @retrofit2.http.Path("id") listId: Long,
        @Header("trakt-api-version") version: String = "2",
        @Header("trakt-api-key") clientId: String,
        @Header("Authorization") auth: String
    ): Response<JsonArray>

    @POST("users/me/lists/{id}/items")
    suspend fun addItemsToList(
        @retrofit2.http.Path("id") listId: Long,
        @Header("trakt-api-version") version: String = "2",
        @Header("trakt-api-key") clientId: String,
        @Header("Authorization") auth: String,
        @Body body: JsonObject
    ): Response<Unit>

    @POST("users/me/lists/{id}/items/remove")
    suspend fun removeItemsFromList(
        @retrofit2.http.Path("id") listId: Long,
        @Header("trakt-api-version") version: String = "2",
        @Header("trakt-api-key") clientId: String,
        @Header("Authorization") auth: String,
        @Body body: JsonObject
    ): Response<Unit>

    @GET("sync/watchlist")
    suspend fun getWatchlist(
        @Header("trakt-api-version") version: String = "2",
        @Header("trakt-api-key") clientId: String,
        @Header("Authorization") auth: String
    ): Response<JsonArray>

    @POST("sync/watchlist")
    suspend fun addToWatchlist(
        @Header("trakt-api-version") version: String = "2",
        @Header("trakt-api-key") clientId: String,
        @Header("Authorization") auth: String,
        @Body body: JsonObject
    ): Response<Unit>

    @POST("sync/watchlist/remove")
    suspend fun removeFromWatchlist(
        @Header("trakt-api-version") version: String = "2",
        @Header("trakt-api-key") clientId: String,
        @Header("Authorization") auth: String,
        @Body body: JsonObject
    ): Response<Unit>
}
