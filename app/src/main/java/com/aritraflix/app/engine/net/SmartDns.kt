package com.aritraflix.app.engine.net

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * System DNS first; when it refuses a name (no answer, or `0.0.0.0` / `127.0.0.1` as ISP and
 * filtering resolvers do) the name is looked up over DNS-over-HTTPS instead. IPv4 comes first,
 * so a broken IPv6 route does not cost a connection timeout.
 */
class SmartDns(
    private val system: Dns = Dns.SYSTEM,
    private val fallback: (String) -> List<InetAddress> = ::lookupOverHttps
) : Dns {
    private class Entry(val addresses: List<InetAddress>, val expiresAt: Long)

    private val cache = ConcurrentHashMap<String, Entry>()

    override fun lookup(hostname: String): List<InetAddress> {
        val now = System.currentTimeMillis()
        cache[hostname]?.takeIf { it.expiresAt > now }?.let { return it.addresses }

        val fromSystem = try {
            system.lookup(hostname)
        } catch (_: UnknownHostException) {
            emptyList()
        }
        val usable = if (isLocalName(hostname)) fromSystem else fromSystem.filterNot(::isSinkhole)
        val addresses = usable.ifEmpty { fallback(hostname).filterNot(::isSinkhole) }
        if (addresses.isEmpty()) throw UnknownHostException(hostname)

        return addresses.sortedBy { if (it is Inet4Address) 0 else 1 }
            .also { cache[hostname] = Entry(it, now + CACHE_MS) }
    }

    companion object {
        private const val CACHE_MS = 3 * 60_000L

        /** One cache for the whole app. */
        val shared: SmartDns by lazy { SmartDns() }

        private val resolvers = listOf("https://1.1.1.1/dns-query", "https://8.8.8.8/resolve")

        /** Resolvers are addressed by IP, so this works while the system DNS does not. */
        private val client by lazy {
            OkHttpClient.Builder().callTimeout(5, TimeUnit.SECONDS).build()
        }

        private fun isLocalName(host: String) = host.equals("localhost", true) || host.startsWith("127.")

        fun isSinkhole(address: InetAddress): Boolean = address.isAnyLocalAddress || address.isLoopbackAddress

        private fun lookupOverHttps(hostname: String): List<InetAddress> {
            for (resolver in resolvers) {
                // A = 1, AAAA = 28
                val found = listOf(1, 28).flatMap { query(resolver, hostname, it) }
                if (found.isNotEmpty()) return found
            }
            return emptyList()
        }

        private fun query(resolver: String, hostname: String, type: Int): List<InetAddress> = try {
            val url = resolver.toHttpUrl().newBuilder()
                .addQueryParameter("name", hostname)
                .addQueryParameter("type", type.toString())
                .build()
            val request = Request.Builder().url(url).header("Accept", "application/dns-json").build()
            client.newCall(request).execute().use { response ->
                parseAnswers(response.body?.string().orEmpty(), type)
            }
        } catch (_: IOException) {
            emptyList()
        }

        fun parseAnswers(body: String, type: Int): List<InetAddress> {
            val root = runCatching { Json.parseToJsonElement(body) as? JsonObject }.getOrNull()
            val answers = root?.get("Answer") as? JsonArray ?: return emptyList()
            return answers.mapNotNull { element ->
                val answer = element as? JsonObject ?: return@mapNotNull null
                if ((answer["type"] as? JsonPrimitive)?.intOrNull != type) return@mapNotNull null
                val data = (answer["data"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                // Only address literals: getByName would otherwise go back to the system DNS.
                if (!data.all { it.isDigit() || it == '.' } && ':' !in data) return@mapNotNull null
                runCatching { InetAddress.getByName(data) }.getOrNull()
            }
        }
    }
}
