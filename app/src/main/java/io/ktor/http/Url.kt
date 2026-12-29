package io.ktor.http

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

data class URLProtocol(val name: String, val defaultPort: Int) {
    companion object {
        val HTTP = URLProtocol("http", 80)
        val HTTPS = URLProtocol("https", 443)
        val WS = URLProtocol("ws", 80)
        val WSS = URLProtocol("wss", 443)

        fun createOrDefault(name: String): URLProtocol = when (name.lowercase()) {
            "http" -> HTTP
            "https" -> HTTPS
            "ws" -> WS
            "wss" -> WSS
            else -> URLProtocol(name.lowercase(), -1)
        }
    }
}

interface Parameters {
    fun getAll(name: String): List<String>?
    fun isEmpty(): Boolean
    fun names(): Set<String>
    operator fun get(name: String): String? = getAll(name)?.firstOrNull()

    companion object {
        val Empty: Parameters = SimpleParameters(emptyMap())
    }
}

class SimpleParameters(private val map: Map<String, List<String>>) : Parameters {
    override fun getAll(name: String): List<String>? = map[name]
    override fun isEmpty(): Boolean = map.isEmpty()
    override fun names(): Set<String> = map.keys
}

class Url(
    val protocol: URLProtocol,
    val host: String,
    val port: Int,
    val encodedPath: String,
    val encodedQuery: String,
    val parameters: Parameters,
    private val raw: String
) {
    override fun toString(): String = raw

    companion object {
        fun parse(urlString: String): Url {
            val trimmed = urlString.trim()
            val normalized = if (trimmed.startsWith("//")) "https:$trimmed" else trimmed
            val uri = runCatching { URI(normalized) }.getOrNull()
            val scheme = uri?.scheme?.lowercase() ?: "https"
            val proto = URLProtocol.createOrDefault(scheme)
            val host = uri?.host.orEmpty()
            val port = if (uri != null && uri.port > 0) uri.port else proto.defaultPort
            val path = uri?.rawPath.orEmpty()
            val query = uri?.rawQuery.orEmpty()
            val paramsMap = LinkedHashMap<String, MutableList<String>>()
            if (query.isNotEmpty()) {
                query.split('&').forEach { pair ->
                    if (pair.isNotEmpty()) {
                        val eq = pair.indexOf('=')
                        val k = runCatching {
                            URLDecoder.decode(if (eq >= 0) pair.substring(0, eq) else pair, StandardCharsets.UTF_8.name())
                        }.getOrDefault(if (eq >= 0) pair.substring(0, eq) else pair)
                        val v = if (eq >= 0) {
                            runCatching {
                                URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8.name())
                            }.getOrDefault(pair.substring(eq + 1))
                        } else ""
                        paramsMap.getOrPut(k) { ArrayList() }.add(v)
                    }
                }
            }
            return Url(
                protocol = proto,
                host = host,
                port = port,
                encodedPath = path,
                encodedQuery = query,
                parameters = SimpleParameters(paramsMap),
                raw = trimmed
            )
        }
    }
}
