package com.aritraflix.app.engine.nuvio

import com.whl.quickjs.wrapper.QuickJSContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.Buffer
import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

/**
 * Runs one Nuvio JavaScript provider (`getStreams(tmdbId, mediaType, season, episode)`) in a fresh
 * QuickJS context. Provider code is third-party: it only gets `fetch` (public hosts only) and the
 * bundled `cheerio` / `crypto-js`, never an Android object.
 *
 * [run] blocks and keeps every JS call on the calling thread, as QuickJS requires. Network requests
 * run in parallel on OkHttp's threads and are handed back to that thread as they finish.
 */
class NuvioScraperRuntime(
    client: OkHttpClient,
    private val bootstrapJs: String,
    private val libsJs: String,
    private val allowUrl: (HttpUrl) -> Boolean = ::isPublicUrl
) {
    private val following = client.newBuilder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        // Redirects are checked against [allowUrl] too, not just the first address.
        .addNetworkInterceptor { chain ->
            if (!allowUrl(chain.request().url)) throw IOException("Blocked address")
            chain.proceed(chain.request())
        }
        .build()
    private val manual = following.newBuilder().followRedirects(false).followSslRedirects(false).build()

    private class Done(val id: Int, val json: String)

    /** Returns the provider's stream objects. Throws when the provider fails or times out. */
    fun run(
        providerJs: String,
        tmdbId: String,
        mediaType: String,
        season: Int?,
        episode: Int?,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        isCancelled: () -> Boolean = { false }
    ): JsonArray {
        val context = QuickJSContext.create()
        val calls = HashMap<Int, Call>()
        try {
            context.setMaxStackSize(1024 * 1024)
            context.setMemoryLimit(128 * 1024 * 1024)
            context.evaluate(bootstrapJs)
            context.evaluate(libsJs)
            context.evaluate(
                "globalThis.__provider=(function(){var module={exports:{}};var exports=module.exports;\n" +
                    providerJs + "\n;return module.exports;})();"
            )
            val args = buildJsonObject {
                put("tmdbId", tmdbId)
                put("mediaType", mediaType)
                put("season", season)
                put("episode", episode)
            }.toString()
            context.evaluate("__start(${JsonPrimitive(args)});")

            val done = LinkedBlockingQueue<Done>()
            val timers = HashMap<Int, Long>()
            val deadline = System.currentTimeMillis() + timeoutMs
            var requests = 0
            while (true) {
                val queued = Json.parseToJsonElement(context.evaluate("__drain()") as String) as JsonArray
                for (element in queued) {
                    val req = element.jsonObject
                    val id = req.getValue("id").jsonPrimitive.intOrNull ?: continue
                    when (req.text("type")) {
                        "timer" -> timers[id] = System.currentTimeMillis() + (req.text("ms")?.toDoubleOrNull()?.toLong() ?: 0L)
                        "cancel" -> {
                            timers.remove(id)
                            calls.remove(id)?.cancel()
                        }
                        "fetch" -> {
                            requests += 1
                            if (requests > MAX_REQUESTS) throw IOException("Provider made too many requests")
                            start(id, req, done)?.let { calls[id] = it }
                        }
                    }
                }

                (context.evaluate("__result") as? String)?.let { return parseResult(it) }
                if (isCancelled()) throw IOException("Cancelled")
                val now = System.currentTimeMillis()
                if (now >= deadline) throw IOException("Provider timed out")

                val due = timers.entries.filter { it.value <= now }.map { it.key }
                if (due.isNotEmpty()) {
                    due.forEach {
                        timers.remove(it)
                        context.evaluate("__resolve($it,'{}');")
                    }
                    continue
                }
                if (calls.isEmpty() && timers.isEmpty() && done.isEmpty() && queued.isEmpty()) {
                    throw IOException("Provider never finished")
                }
                val wake = min(deadline, timers.values.minOrNull() ?: deadline)
                val finished = done.poll(max(1L, min(wake - now, 250L)), TimeUnit.MILLISECONDS) ?: continue
                if (calls.remove(finished.id) != null || finished.json.startsWith("{\"error\"")) {
                    context.evaluate("__resolve(${finished.id},${JsonPrimitive(finished.json)});")
                }
            }
        } finally {
            calls.values.forEach { it.cancel() }
            context.destroy()
        }
    }

    private fun parseResult(raw: String): JsonArray {
        val result = Json.parseToJsonElement(raw).jsonObject
        result.text("error")?.let { throw IOException(it) }
        return result["streams"] as? JsonArray ?: JsonArray(emptyList())
    }

    private fun start(id: Int, req: JsonObject, done: LinkedBlockingQueue<Done>): Call? {
        fun fail(message: String) {
            done.put(Done(id, buildJsonObject { put("error", message) }.toString()))
        }
        return try {
            val url = req.text("url")?.toHttpUrlOrNull()?.takeIf(allowUrl)
                ?: return null.also { fail("Blocked or invalid URL") }
            val method = req.text("method") ?: "GET"
            val builder = Request.Builder().url(url).header("User-Agent", BROWSER_USER_AGENT)
            val headers = req["headers"] as? JsonObject
            headers?.forEach { (name, value) ->
                // OkHttp only decompresses transparently when it sets Accept-Encoding itself.
                if (name.equals("Accept-Encoding", true) || name.equals("Content-Length", true)) return@forEach
                builder.header(name, value.jsonPrimitive.contentOrNull.orEmpty())
            }
            val text = (req["body"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
            val body = when {
                method == "GET" || method == "HEAD" -> null
                // Bytes, so OkHttp does not append a charset to the provider's Content-Type.
                else -> (text ?: "").toByteArray().toRequestBody(null)
            }
            builder.method(method, body)
            val chosen = if (req.text("redirect") == "manual") manual else following
            val timeout = req.text("timeoutMs")?.toDoubleOrNull()?.toLong() ?: 0L
            val call = chosen.newCall(builder.build())
            if (timeout in 1..20_000) call.timeout().timeout(timeout, TimeUnit.MILLISECONDS)
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = fail(e.message ?: "Network error")
                override fun onResponse(call: Call, response: Response) {
                    try {
                        done.put(Done(id, response.use(::encode)))
                    } catch (e: IOException) {
                        fail(e.message ?: "Network error")
                    }
                }
            })
            call
        } catch (e: IllegalArgumentException) {
            fail(e.message ?: "Invalid request")
            null
        }
    }

    private fun encode(response: Response): String {
        val buffer = Buffer()
        response.body?.source()?.let { source ->
            while (buffer.size < MAX_BODY_BYTES) {
                if (source.read(buffer, 64 * 1024L) == -1L) break
            }
        }
        val charset = response.body?.contentType()?.charset() ?: Charsets.UTF_8
        return buildJsonObject {
            put("status", response.code)
            put("statusText", response.message)
            put("url", response.request.url.toString())
            put("redirected", response.priorResponse != null)
            put(
                "headers",
                JsonObject(response.headers.names().associate { name ->
                    val separator = if (name.equals("set-cookie", true)) "\n" else ", "
                    name.lowercase() to JsonPrimitive(response.headers.values(name).joinToString(separator))
                })
            )
            put("body", buffer.readString(charset))
        }.toString()
    }

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    companion object {
        const val DEFAULT_TIMEOUT_MS = 45_000L
        private const val MAX_REQUESTS = 300
        private const val MAX_BODY_BYTES = 6L * 1024 * 1024
        const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"

        private val privateV4 = Regex("""^(127\.|10\.|0\.|192\.168\.|169\.254\.|172\.(1[6-9]|2\d|3[01])\.)""")

        /** Keeps provider scripts away from this device's local servers and the home network. */
        fun isPublicUrl(url: HttpUrl): Boolean {
            val host = url.host.lowercase()
            if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) return false
            if (host.contains(':')) return !(host == "::1" || host == "::" || host.startsWith("fe80") || host.startsWith("fc") || host.startsWith("fd"))
            return !privateV4.containsMatchIn(host)
        }
    }
}
