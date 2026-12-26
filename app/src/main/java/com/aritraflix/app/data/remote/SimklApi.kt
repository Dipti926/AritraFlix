package com.aritraflix.app.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query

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
}
