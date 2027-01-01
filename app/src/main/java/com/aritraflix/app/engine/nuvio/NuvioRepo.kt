package com.aritraflix.app.engine.nuvio

import com.aritraflix.app.domain.model.AddonManifest
import com.aritraflix.app.domain.model.NuvioScraper
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.net.URI

/** Nuvio plugin repositories (`manifest.json` with a `scrapers` list) and their results. */
object NuvioRepo {
    private val json = Json { ignoreUnknownKeys = true }

    /** Returns null when [rawManifest] is not a Nuvio plugin repository. */
    fun parseManifest(rawManifest: String, manifestUrl: String): AddonManifest? {
        val root = runCatching { json.parseToJsonElement(rawManifest) as? JsonObject }.getOrNull() ?: return null
        val list = root["scrapers"] as? JsonArray ?: return null
        val scrapers = list.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val id = obj.text("id") ?: return@mapNotNull null
            val file = obj.text("filename") ?: return@mapNotNull null
            val url = runCatching { URI(manifestUrl).resolve(file.replace(" ", "%20")).toString() }.getOrNull()
            if (url == null || !url.startsWith("https://", true)) return@mapNotNull null
            if ((obj["enabled"] as? JsonPrimitive)?.booleanOrNull == false) return@mapNotNull null
            NuvioScraper(
                id = id,
                name = obj.text("name") ?: id,
                scriptUrl = url,
                types = (obj["supportedTypes"] as? JsonArray).orEmpty()
                    .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.lowercase() }
            )
        }
        require(scrapers.isNotEmpty()) { "This Nuvio repository has no enabled providers." }
        val name = root.text("name") ?: "Nuvio plugins"
        return AddonManifest(
            id = "nuvio:$manifestUrl",
            name = name,
            version = root.text("version") ?: "1.0.0",
            description = "Nuvio plugins · ${scrapers.size} providers: ${scrapers.joinToString { it.name }}",
            resources = listOf("stream"),
            types = listOf("movie", "series"),
            scrapers = scrapers
        )
    }

    /** Rewrites provider results into a Stremio `streams` response, which the app already parses. */
    fun toStremioStreams(results: JsonArray, providerName: String): String {
        val streams = results.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val url = obj.text("url")
            val infoHash = obj.text("infoHash")
            if (url == null && infoHash == null) return@mapNotNull null
            val quality = obj.text("quality").orEmpty()
            val details = listOfNotNull(obj.text("title"), obj.text("size"), obj.text("language"))
                .joinToString("\n")
            buildJsonObject {
                put("name", listOf(obj.text("name") ?: providerName, quality).filter { it.isNotBlank() }.joinToString(" "))
                put("title", details)
                url?.let { put("url", it) }
                infoHash?.let { put("infoHash", it) }
                obj["fileIdx"]?.let { put("fileIdx", it) }
                (obj["subtitles"] as? JsonArray)?.let { put("subtitles", it) }
                (obj["headers"] as? JsonObject)?.let { headers ->
                    val clean = JsonObject(headers.filterValues { it is JsonPrimitive })
                    put("behaviorHints", buildJsonObject {
                        put("proxyHeaders", buildJsonObject { put("request", clean) })
                    })
                }
            }
        }
        return buildJsonObject { put("streams", JsonArray(streams)) }.toString()
    }

    private fun JsonObject.text(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotBlank() && it != "null" }
}
