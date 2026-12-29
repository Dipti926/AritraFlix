package com.aritraflix.app.data.remote

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.net.URI

data class ParsedCloudstreamRepo(
    val name: String,
    val description: String,
    val iconUrl: String?,
    val pluginLists: List<String>,
    val inlinePlugins: List<ParsedCloudstreamPlugin> = emptyList()
)

data class ParsedCloudstreamPlugin(
    val internalName: String,
    val name: String,
    val description: String,
    val url: String,
    val iconUrl: String?,
    val authors: List<String>,
    val tvTypes: List<String>,
    val language: String,
    val version: Int,
    val status: Int,
    val fileSize: Long,
    val fileHash: String
)

/**
 * Pure, unit-testable parser for universal add-on & repository URLs:
 * - Cloudstream3 repo manifests (`repo.json`, `Netflix.json`, etc.) & `plugins.json` arrays
 * - Inline `plugins` arrays & relative URL resolution
 * - GitHub blob URL -> raw URL conversion & `stremio://` normalization
 * - Multi-add-on Stremio/Nuvio repository bundles (`{"addons": [...]}`)
 */
object CloudstreamJsonParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val githubBlobRegex = Regex("""^https?://github\.com/([^/]+)/([^/]+)/blob/(.+)$""", RegexOption.IGNORE_CASE)

    /** Normalizes `cloudstreamrepo://`, `stremio://`, and GitHub `/blob/` links to direct raw HTTP(S) URLs. */
    fun normalizeInputUrl(rawUrl: String): String {
        var clean = rawUrl.trim().substringBefore('#')
        when {
            clean.startsWith("cloudstreamrepo://", ignoreCase = true) -> {
                clean = "https://" + clean.substring("cloudstreamrepo://".length)
            }
            clean.startsWith("stremio://", ignoreCase = true) -> {
                clean = "https://" + clean.substring("stremio://".length)
            }
        }
        val blob = githubBlobRegex.matchEntire(clean)
        if (blob != null) {
            val owner = blob.groupValues[1]
            val repo = blob.groupValues[2]
            val rest = blob.groupValues[3]
            return "https://raw.githubusercontent.com/$owner/$repo/$rest"
        }
        return clean
    }

    fun resolveRelativeUrl(candidate: String, baseUrl: String?): String? {
        val clean = normalizeInputUrl(candidate)
        if (clean.isBlank()) return null
        if (clean.startsWith("https://", true) || clean.startsWith("http://", true)) return clean
        if (baseUrl.isNullOrBlank()) return null
        return runCatching { URI(baseUrl).resolve(clean).toString() }.getOrNull()
            ?.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
    }

    fun isDirectCs3Url(url: String): Boolean =
        url.trim().substringBefore('#').substringBefore('?').endsWith(".cs3", ignoreCase = true)

    fun looksLikeRepoManifest(rawJson: String): Boolean {
        val obj = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return false
        if (obj["pluginLists"] is JsonArray) return true
        val inlinePlugins = obj["plugins"] as? JsonArray
        if (inlinePlugins != null && inlinePlugins.isNotEmpty()) {
            val first = inlinePlugins.firstOrNull() as? JsonObject
            if (first != null && (first["url"]?.jsonPrimitive?.contentOrNull?.contains(".cs3", true) == true ||
                    first.containsKey("internalName"))
            ) {
                return true
            }
        }
        return false
    }

    fun looksLikePluginList(rawJson: String): Boolean {
        val arr = runCatching { json.parseToJsonElement(rawJson) as? JsonArray }.getOrNull() ?: return false
        if (arr.isEmpty()) return false
        val first = arr.firstOrNull() as? JsonObject ?: return false
        val url = first["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
        return url.contains(".cs3", ignoreCase = true) || first.containsKey("internalName")
    }

    /** Detects a JSON bundle listing multiple Stremio/Nuvio add-on manifest URLs (e.g. `{"addons": [...]}`). */
    fun extractAddonBundleUrls(rawJson: String, baseUrl: String? = null): List<String> {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return emptyList()
        val arr: JsonArray = when (root) {
            is JsonObject -> root["addons"] as? JsonArray ?: return emptyList()
            is JsonArray -> if (looksLikePluginList(rawJson)) return emptyList() else root
            else -> return emptyList()
        }
        return arr.mapNotNull { el ->
            val raw = when (el) {
                is JsonPrimitive -> el.contentOrNull
                is JsonObject -> el["transportUrl"]?.jsonPrimitive?.contentOrNull
                    ?: el["manifestUrl"]?.jsonPrimitive?.contentOrNull
                    ?: el["url"]?.jsonPrimitive?.contentOrNull
                else -> null
            } ?: return@mapNotNull null
            resolveRelativeUrl(raw, baseUrl)?.takeIf { url ->
                !isDirectCs3Url(url) && (url.contains("manifest.json", true) || el is JsonObject && el.containsKey("transportUrl"))
            }
        }.distinct()
    }

    fun looksLikeStremioManifest(rawJson: String): Boolean {
        val obj = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return false
        val hasId = !obj["id"]?.jsonPrimitive?.contentOrNull.isNullOrBlank()
        val hasName = !obj["name"]?.jsonPrimitive?.contentOrNull.isNullOrBlank()
        val hasAddonFields = obj["resources"] is JsonArray || obj["catalogs"] is JsonArray || obj["types"] is JsonArray
        return hasId && hasName && hasAddonFields
    }

    fun parseRepoManifest(
        rawJson: String,
        fallbackName: String = "Cloudstream Repository",
        baseUrl: String? = null
    ): ParsedCloudstreamRepo {
        val root = json.parseToJsonElement(rawJson) as? JsonObject
            ?: throw IllegalArgumentException("Invalid Cloudstream repository JSON.")
        val pluginLists = (root["pluginLists"] as? JsonArray).orEmpty().mapNotNull { el ->
            el.jsonPrimitive.contentOrNull?.let { resolveRelativeUrl(it, baseUrl) }
        }.distinct()
        val inlinePlugins = (root["plugins"] as? JsonArray)?.let { arr ->
            parsePluginArray(arr, baseUrl)
        }.orEmpty()
        if (pluginLists.isEmpty() && inlinePlugins.isEmpty()) {
            throw IllegalArgumentException("Cloudstream repository contains no valid 'pluginLists' or 'plugins' entries.")
        }
        val name = root["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { fallbackName }
        val desc = root["description"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val icon = root["iconUrl"]?.jsonPrimitive?.contentOrNull?.let { resolveRelativeUrl(it, baseUrl) }
        return ParsedCloudstreamRepo(
            name = name,
            description = desc,
            iconUrl = icon,
            pluginLists = pluginLists,
            inlinePlugins = inlinePlugins
        )
    }

    fun parsePluginList(rawJson: String, baseUrl: String? = null): List<ParsedCloudstreamPlugin> {
        val arr = runCatching { json.parseToJsonElement(rawJson) as? JsonArray }.getOrNull() ?: return emptyList()
        return parsePluginArray(arr, baseUrl)
    }

    private fun parsePluginArray(arr: JsonArray, baseUrl: String?): List<ParsedCloudstreamPlugin> {
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val rawUrl = obj["url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val url = resolveRelativeUrl(rawUrl, baseUrl) ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val internalName = obj["internalName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                .ifBlank { name }
                .ifBlank { url.substringAfterLast('/').substringBefore('?').removeSuffix(".cs3") }
            if (internalName.isBlank()) return@mapNotNull null
            val displayName = name.ifBlank { internalName }
            val authors = (obj["authors"] as? JsonArray).orEmpty()
                .mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotBlank) }
            val tvTypes = (obj["tvTypes"] as? JsonArray).orEmpty()
                .mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotBlank) }
            ParsedCloudstreamPlugin(
                internalName = internalName,
                name = displayName,
                description = obj["description"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
                url = url,
                iconUrl = obj["iconUrl"]?.jsonPrimitive?.contentOrNull?.let { resolveRelativeUrl(it, baseUrl) },
                authors = authors,
                tvTypes = tvTypes,
                language = obj["language"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
                version = obj["version"]?.jsonPrimitive?.intOrNull ?: 1,
                status = obj["status"]?.jsonPrimitive?.intOrNull ?: 1,
                fileSize = obj["fileSize"]?.jsonPrimitive?.longOrNull ?: 0L,
                fileHash = obj["fileHash"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            )
        }.distinctBy { it.internalName }
    }
}
