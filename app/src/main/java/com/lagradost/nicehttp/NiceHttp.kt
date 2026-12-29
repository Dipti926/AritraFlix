package com.lagradost.nicehttp

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.util.concurrent.TimeUnit
import kotlin.reflect.KClass

/**
 * Binary-compatible lightweight NiceHttp shim backed by OkHttp and Jsoup so
 * Cloudstream3 `.cs3` plugins execute HTTP calls smoothly inside AritraFlix.
 */
interface ResponseParser {
    fun <T : Any> parse(text: String, kClass: KClass<T>): T
    fun <T : Any> parseSafe(text: String, kClass: KClass<T>): T?
    fun writeValueAsString(obj: Any): String = JacksonDefaultParser.writeValueAsString(obj)
}

object JacksonDefaultParser : ResponseParser {
    val mapper = jacksonObjectMapper().apply {
        configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
    }

    override fun <T : Any> parse(text: String, kClass: KClass<T>): T {
        return mapper.readValue(text, kClass.java)
    }

    override fun <T : Any> parseSafe(text: String, kClass: KClass<T>): T? {
        return runCatching { mapper.readValue(text, kClass.java) }.getOrNull()
    }

    override fun writeValueAsString(obj: Any): String = mapper.writeValueAsString(obj)
}

class NiceResponse(
    val okhttpResponse: Response,
    val text: String,
    val url: String = okhttpResponse.request.url.toString(),
    val code: Int = okhttpResponse.code,
    val headers: okhttp3.Headers = okhttpResponse.headers,
    val cookies: Map<String, String> = parseSetCookies(okhttpResponse.headers),
    val parser: ResponseParser = JacksonDefaultParser
) {
    constructor(
        okhttpResponse: Response,
        parser: ResponseParser = JacksonDefaultParser
    ) : this(
        okhttpResponse = okhttpResponse,
        text = readBodySafe(okhttpResponse),
        parser = parser
    )

    val isSuccessful: Boolean get() = okhttpResponse.isSuccessful

    val body: ResponseBody get() = okhttpResponse.body ?: text.toResponseBody(null)

    val textLarge: String get() = text

    val document: Document by lazy { Jsoup.parse(text, url) }

    inline fun <reified T : Any> parsed(): T = parser.parse(text, T::class)

    inline fun <reified T : Any> parsedSafe(): T? = parser.parseSafe(text, T::class)

    override fun toString(): String = text

    companion object {
        private fun readBodySafe(response: Response): String = try {
            response.body?.string().orEmpty()
        } catch (_: Throwable) {
            ""
        }

        private fun parseSetCookies(headers: okhttp3.Headers): Map<String, String> {
            val map = LinkedHashMap<String, String>()
            headers.values("Set-Cookie").forEach { raw ->
                val pair = raw.substringBefore(';').trim()
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    map[pair.substring(0, eq).trim()] = pair.substring(eq + 1).trim()
                }
            }
            return map
        }
    }
}

open class Requests @JvmOverloads constructor(
    open var baseClient: OkHttpClient = defaultSharedClient,
    open var defaultHeaders: Map<String, String> = emptyMap(),
    open var defaultReferer: String? = null,
    open var defaultData: Map<String, String> = emptyMap(),
    open var defaultCookies: Map<String, String> = emptyMap(),
    open var defaultCacheTime: Int = 0,
    open var defaultCacheTimeUnit: TimeUnit = TimeUnit.MINUTES,
    open var defaultTimeOut: Long = 0L,
    open var responseParser: ResponseParser? = null
) {
    suspend fun get(
        url: String,
        headers: Map<String, String> = emptyMap(),
        referer: String? = null,
        params: Map<String, String> = emptyMap(),
        cookies: Map<String, String> = emptyMap(),
        allowRedirects: Boolean = true,
        cacheTime: Int = defaultCacheTime,
        cacheUnit: TimeUnit = defaultCacheTimeUnit,
        timeout: Long = defaultTimeOut,
        interceptor: Interceptor? = null,
        verify: Boolean = true,
        responseParser: ResponseParser? = this.responseParser
    ): NiceResponse = executeRequest(
        method = "GET",
        url = url,
        headers = headers,
        referer = referer,
        params = params,
        cookies = cookies,
        data = emptyMap(),
        requestBody = null,
        allowRedirects = allowRedirects,
        timeout = timeout,
        interceptor = interceptor,
        responseParser = responseParser ?: JacksonDefaultParser
    )

    suspend fun head(
        url: String,
        headers: Map<String, String> = emptyMap(),
        referer: String? = null,
        params: Map<String, String> = emptyMap(),
        cookies: Map<String, String> = emptyMap(),
        allowRedirects: Boolean = true,
        cacheTime: Int = defaultCacheTime,
        cacheUnit: TimeUnit = defaultCacheTimeUnit,
        timeout: Long = defaultTimeOut,
        interceptor: Interceptor? = null,
        verify: Boolean = true,
        responseParser: ResponseParser? = this.responseParser
    ): NiceResponse = executeRequest(
        method = "HEAD",
        url = url,
        headers = headers,
        referer = referer,
        params = params,
        cookies = cookies,
        data = emptyMap(),
        requestBody = null,
        allowRedirects = allowRedirects,
        timeout = timeout,
        interceptor = interceptor,
        responseParser = responseParser ?: JacksonDefaultParser
    )

    suspend fun post(
        url: String,
        headers: Map<String, String> = emptyMap(),
        referer: String? = null,
        params: Map<String, String> = emptyMap(),
        cookies: Map<String, String> = emptyMap(),
        data: Map<String, String> = emptyMap(),
        files: List<Any> = emptyList(),
        json: Any? = null,
        requestBody: RequestBody? = null,
        allowRedirects: Boolean = true,
        cacheTime: Int = defaultCacheTime,
        cacheUnit: TimeUnit = defaultCacheTimeUnit,
        timeout: Long = defaultTimeOut,
        interceptor: Interceptor? = null,
        verify: Boolean = true,
        responseParser: ResponseParser? = this.responseParser
    ): NiceResponse {
        val body = requestBody ?: when {
            json != null -> {
                val payload = if (json is String) json else JacksonDefaultParser.writeValueAsString(json)
                payload.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())
            }
            else -> {
                FormBody.Builder().apply {
                    (defaultData + data).forEach { (k, v) -> add(k, v) }
                }.build()
            }
        }
        return executeRequest(
            method = "POST",
            url = url,
            headers = headers,
            referer = referer,
            params = params,
            cookies = cookies,
            data = data,
            requestBody = body,
            allowRedirects = allowRedirects,
            timeout = timeout,
            interceptor = interceptor,
            responseParser = responseParser ?: JacksonDefaultParser
        )
    }

    suspend fun put(
        url: String,
        headers: Map<String, String> = emptyMap(),
        referer: String? = null,
        params: Map<String, String> = emptyMap(),
        cookies: Map<String, String> = emptyMap(),
        data: Map<String, String> = emptyMap(),
        files: List<Any> = emptyList(),
        json: Any? = null,
        requestBody: RequestBody? = null,
        allowRedirects: Boolean = true,
        cacheTime: Int = defaultCacheTime,
        cacheUnit: TimeUnit = defaultCacheTimeUnit,
        timeout: Long = defaultTimeOut,
        interceptor: Interceptor? = null,
        verify: Boolean = true,
        responseParser: ResponseParser? = this.responseParser
    ): NiceResponse {
        val body = requestBody ?: when {
            json != null -> {
                val payload = if (json is String) json else JacksonDefaultParser.writeValueAsString(json)
                payload.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())
            }
            else -> {
                FormBody.Builder().apply {
                    (defaultData + data).forEach { (k, v) -> add(k, v) }
                }.build()
            }
        }
        return executeRequest(
            method = "PUT",
            url = url,
            headers = headers,
            referer = referer,
            params = params,
            cookies = cookies,
            data = data,
            requestBody = body,
            allowRedirects = allowRedirects,
            timeout = timeout,
            interceptor = interceptor,
            responseParser = responseParser ?: JacksonDefaultParser
        )
    }

    suspend fun delete(
        url: String,
        headers: Map<String, String> = emptyMap(),
        referer: String? = null,
        params: Map<String, String> = emptyMap(),
        cookies: Map<String, String> = emptyMap(),
        data: Map<String, String> = emptyMap(),
        files: List<Any> = emptyList(),
        json: Any? = null,
        requestBody: RequestBody? = null,
        allowRedirects: Boolean = true,
        cacheTime: Int = defaultCacheTime,
        cacheUnit: TimeUnit = defaultCacheTimeUnit,
        timeout: Long = defaultTimeOut,
        interceptor: Interceptor? = null,
        verify: Boolean = true,
        responseParser: ResponseParser? = this.responseParser
    ): NiceResponse {
        val body = requestBody ?: when {
            json != null -> {
                val payload = if (json is String) json else JacksonDefaultParser.writeValueAsString(json)
                payload.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())
            }
            data.isNotEmpty() || defaultData.isNotEmpty() -> {
                FormBody.Builder().apply {
                    (defaultData + data).forEach { (k, v) -> add(k, v) }
                }.build()
            }
            else -> null
        }
        return executeRequest(
            method = "DELETE",
            url = url,
            headers = headers,
            referer = referer,
            params = params,
            cookies = cookies,
            data = data,
            requestBody = body,
            allowRedirects = allowRedirects,
            timeout = timeout,
            interceptor = interceptor,
            responseParser = responseParser ?: JacksonDefaultParser
        )
    }

    private suspend fun executeRequest(
        method: String,
        url: String,
        headers: Map<String, String>,
        referer: String?,
        params: Map<String, String>,
        cookies: Map<String, String>,
        data: Map<String, String>,
        requestBody: RequestBody?,
        allowRedirects: Boolean,
        timeout: Long,
        interceptor: Interceptor?,
        responseParser: ResponseParser
    ): NiceResponse = withContext(Dispatchers.IO) {
        val targetUrl = if (params.isEmpty()) {
            url
        } else {
            val parsed = url.toHttpUrlOrNull()
            if (parsed != null) {
                parsed.newBuilder().apply {
                    params.forEach { (k, v) -> addQueryParameter(k, v) }
                }.build().toString()
            } else url
        }

        val reqBuilder = Request.Builder().url(targetUrl)
        val mergedHeaders = LinkedHashMap<String, String>()
        mergedHeaders.putAll(defaultHeaders)
        mergedHeaders.putAll(headers)

        val resolvedReferer = referer ?: defaultReferer
        if (!resolvedReferer.isNullOrBlank() && mergedHeaders.keys.none { it.equals("referer", true) }) {
            mergedHeaders["Referer"] = resolvedReferer
        }

        val mergedCookies = defaultCookies + cookies
        if (mergedCookies.isNotEmpty() && mergedHeaders.keys.none { it.equals("cookie", true) }) {
            mergedHeaders["Cookie"] = mergedCookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
        }

        mergedHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }
        reqBuilder.method(method, requestBody)

        val client = if (!allowRedirects || timeout > 0L || interceptor != null) {
            baseClient.newBuilder().apply {
                followRedirects(allowRedirects)
                followSslRedirects(allowRedirects)
                if (timeout > 0L) {
                    connectTimeout(timeout, TimeUnit.SECONDS)
                    readTimeout(timeout, TimeUnit.SECONDS)
                }
                if (interceptor != null) {
                    addInterceptor(interceptor)
                }
            }.build()
        } else {
            baseClient
        }

        client.newCall(reqBuilder.build()).execute().use { res ->
            val bodyText = res.body?.string().orEmpty()
            NiceResponse(
                okhttpResponse = res,
                text = bodyText,
                url = res.request.url.toString(),
                code = res.code,
                headers = res.headers,
                parser = responseParser
            )
        }
    }

    companion object {
        @Volatile
        var defaultSharedClient: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}

open class Session @JvmOverloads constructor(
    baseClient: OkHttpClient = defaultSharedClient
) : Requests(baseClient = baseClient)
