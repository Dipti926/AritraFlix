package com.aritraflix.app.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query

@Serializable
data class SimklOAuth2DeviceResponse(
    @SerialName("device_code") val deviceCode: String,
    @SerialName("user_code") val userCode: String,
    @SerialName("verification_uri") val verificationUri: String? = null,
    @SerialName("verification_uri_complete") val verificationUriComplete: String? = null,
    @SerialName("verification_url") val verificationUrl: String? = null,
    @SerialName("expires_in") val expiresIn: Int = 900,
    val interval: Int = 5
)

@Serializable
data class SimklOAuth2TokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("expires_in") val expiresIn: Long = 604_800L,
    @SerialName("token_type") val tokenType: String? = null,
    val scope: String? = null
)

@Serializable
data class SimklPinResponse(
    val result: String? = null,
    @SerialName("device_code") val deviceCode: String? = null,
    @SerialName("user_code") val userCode: String? = null,
    @SerialName("verification_url") val verificationUrl: String? = null,
    @SerialName("expires_in") val expiresIn: Int = 900,
    val interval: Int = 5
)

@Serializable
data class SimklTokenResponse(
    val result: String? = null,
    @SerialName("access_token") val accessToken: String? = null,
    val message: String? = null
)

@Serializable
data class SimklUserSettingsResponse(
    val user: SimklUser? = null
)

@Serializable
data class SimklUser(
    val name: String? = null
)

interface SimklApi {
    // --- AUTH V2 (OAuth 2.0 Device Flow — RFC 8628, required for all new Simkl apps) ---
    @FormUrlEncoded
    @POST("oauth2/device")
    suspend fun requestOAuth2DeviceCode(
        @Field("client_id") clientId: String,
        @Field("scope") scope: String,
        @Query("app-name") appName: String,
        @Query("app-version") appVersion: String
    ): Response<SimklOAuth2DeviceResponse>

    @FormUrlEncoded
    @POST("oauth2/token")
    suspend fun pollOAuth2DeviceToken(
        @Field("grant_type") grantType: String = "urn:ietf:params:oauth:grant-type:device_code",
        @Field("client_id") clientId: String,
        @Field("device_code") deviceCode: String,
        @Query("app-name") appName: String,
        @Query("app-version") appVersion: String
    ): Response<SimklOAuth2TokenResponse>

    @FormUrlEncoded
    @POST("oauth2/token")
    suspend fun refreshOAuth2Token(
        @Field("grant_type") grantType: String = "refresh_token",
        @Field("client_id") clientId: String,
        @Field("refresh_token") refreshToken: String,
        @Query("app-name") appName: String,
        @Query("app-version") appVersion: String
    ): Response<SimklOAuth2TokenResponse>

    // --- Legacy AUTH V1 PIN Flow (automatic fallback for older V1 Client IDs) ---
    @GET("oauth/pin")
    suspend fun requestPin(
        @Query("client_id") clientId: String,
        @Query("app-name") appName: String,
        @Query("app-version") appVersion: String
    ): Response<SimklPinResponse>

    @GET("oauth/pin/{userCode}")
    suspend fun pollPin(
        @retrofit2.http.Path("userCode") userCode: String,
        @Query("client_id") clientId: String,
        @Query("app-name") appName: String,
        @Query("app-version") appVersion: String
    ): Response<SimklTokenResponse>

    @GET("users/settings")
    suspend fun getUserSettings(
        @Header("simkl-api-key") clientId: String,
        @Header("Authorization") auth: String,
        @Query("client_id") clientIdQuery: String = clientId,
        @Query("app-name") appName: String,
        @Query("app-version") appVersion: String
    ): Response<SimklUserSettingsResponse>

    @GET("sync/playback")
    suspend fun getPlaybackProgress(
        @Header("simkl-api-key") clientId: String,
        @Header("Authorization") auth: String,
        @Query("client_id") clientIdQuery: String = clientId,
        @Query("app-name") appName: String,
        @Query("app-version") appVersion: String
    ): Response<JsonArray>

    @POST("scrobble/start")
    suspend fun scrobbleStart(
        @Header("simkl-api-key") clientId: String,
        @Header("Authorization") auth: String,
        @Query("client_id") clientIdQuery: String = clientId,
        @Query("app-name") appName: String,
        @Query("app-version") appVersion: String,
        @Body body: JsonObject
    ): Response<Unit>

    @POST("scrobble/pause")
    suspend fun scrobblePause(
        @Header("simkl-api-key") clientId: String,
        @Header("Authorization") auth: String,
        @Query("client_id") clientIdQuery: String = clientId,
        @Query("app-name") appName: String,
        @Query("app-version") appVersion: String,
        @Body body: JsonObject
    ): Response<Unit>

    @POST("scrobble/stop")
    suspend fun scrobbleStop(
        @Header("simkl-api-key") clientId: String,
        @Header("Authorization") auth: String,
        @Query("client_id") clientIdQuery: String = clientId,
        @Query("app-name") appName: String,
        @Query("app-version") appVersion: String,
        @Body body: JsonObject
    ): Response<Unit>

    @POST("sync/history")
    suspend fun addToHistory(
        @Header("simkl-api-key") clientId: String,
        @Header("Authorization") auth: String,
        @Query("client_id") clientIdQuery: String = clientId,
        @Query("app-name") appName: String,
        @Query("app-version") appVersion: String,
        @Body body: JsonObject
    ): Response<Unit>

    @POST("sync/history/remove")
    suspend fun removeFromHistory(
        @Header("simkl-api-key") clientId: String,
        @Header("Authorization") auth: String,
        @Query("client_id") clientIdQuery: String = clientId,
        @Query("app-name") appName: String,
        @Query("app-version") appVersion: String,
        @Body body: JsonObject
    ): Response<Unit>

    @GET("sync/all-items")
    suspend fun getAllItems(
        @Header("simkl-api-key") clientId: String,
        @Header("Authorization") auth: String,
        @Query("client_id") clientIdQuery: String = clientId,
        @Query("app-name") appName: String,
        @Query("app-version") appVersion: String
    ): Response<JsonObject>

    @POST("sync/add-to-list")
    suspend fun addToList(
        @Header("simkl-api-key") clientId: String,
        @Header("Authorization") auth: String,
        @Query("client_id") clientIdQuery: String = clientId,
        @Query("app-name") appName: String,
        @Query("app-version") appVersion: String,
        @Body body: JsonObject
    ): Response<Unit>
}
