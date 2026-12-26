package com.aritraflix.app.data.remote

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Url

/**
 * Dynamic Retrofit interface for the Stremio / Nuvio HTTP Add-on protocol.
 * Endpoints: `manifest.json`, `/catalog/{type}/{id}.json`, `/meta/{type}/{id}.json`,
 * `/stream/{type}/{id}.json`, `/subtitles/{type}/{id}.json`.
 */
interface AddonApi {
    @GET
    suspend fun getRawJson(@Url url: String): Response<ResponseBody>
}
