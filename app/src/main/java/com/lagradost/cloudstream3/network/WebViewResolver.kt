package com.lagradost.cloudstream3.network

import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response

/** Lightweight pass-through shim matching Cloudstream3's `WebViewResolver` API signature. */
class WebViewResolver @JvmOverloads constructor(
    val interceptUrl: Regex = Regex(""),
    val additionalUrls: List<Regex> = emptyList(),
    val userAgent: String? = null,
    val useOkhttp: Boolean = true,
    val script: String? = null,
    val scriptCallback: ((String) -> Unit)? = null,
    val timeout: Long = 60_000L
) : Interceptor {
    companion object {
        var webViewUserAgent: String? = null
    }

    override fun intercept(chain: Interceptor.Chain): Response = chain.proceed(chain.request())

    suspend fun resolveUsingWebView(
        url: String,
        method: String = "GET",
        headers: Map<String, String> = emptyMap(),
        referer: String? = null,
        requestCallBack: (Request) -> Boolean = { false }
    ): Pair<Request?, List<Request>> = null to emptyList()

    suspend fun resolveUsingWebView(
        url: String,
        method: String,
        referer: String?,
        requestCallBack: (Request) -> Boolean = { false }
    ): Pair<Request?, List<Request>> = null to emptyList()
}
