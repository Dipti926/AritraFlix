package com.aritraflix.app.data.remote

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

data class ParsedCloudstreamRepo(
    val name: String,
    val description: String,
    val iconUrl: String?,
    val pluginLists: List<String>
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
 * Pure, unit-testable parser for Cloudstream3 repository JSON manifests (`Netflix.json`, `repo.json`)
 * and plugin list JSON arrays (`plugins.json`).
 */
object CloudstreamJsonParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun isDirectCs3Url(url: String): Boolean =
        url.trim().substringBefore('#').substringBefore('?').endsWith(".cs3", ignoreCase = true)

    fun looksLikeRepoManifest(rawJson: String): Boolean {
        val obj = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return false
        return obj["pluginLists"] is JsonArray
    }

    fun looksLikePluginList(rawJson: String): Boolean {
        val arr = runCatching { json.parseToJsonElement(rawJson) as? JsonArray }.getOrNull() ?: return false
        if (arr.isEmpty()) return false
        val first = arr.firstOrNull() as? JsonObject ?: return false
        val url = first["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
        return url.contains(".cs3", ignoreCase = true) || first.containsKey("internalName")
    }

    fun parseRepoManifest(rawJson: String, fallbackName: String = "Cloudstream Repository"): ParsedCloudstreamRepo {
        val root = json.parseToJsonElement(rawJson) as? JsonObject
            ?: throw IllegalArgumentException("Invalid Cloudstream repository JSON.")
        val pluginLists = (root["pluginLists"] as? JsonArray).orEmpty().mapNotNull { el ->
            el.jsonPrimitive.contentOrNull?.trim()?.takeIf {
                it.startsWith("https://", true) || it.startsWith("http://", true)
            }
        }.distinct()
        if (pluginLists.isEmpty()) {
            throw IllegalArgumentException("Cloudstream repository contains no valid 'pluginLists' URLs.")
        }
        val name = root["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { fallbackName }
        val desc = root["description"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val icon = root["iconUrl"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.startsWith("http", true) }
        return ParsedCloudstreamRepo(
            name = name,
            description = desc,
            iconUrl = icon,
            pluginLists = pluginLists
        )
    }

    fun parsePluginList(rawJson: String): List<ParsedCloudstreamPlugin> {
        val arr = runCatching { json.parseToJsonElement(rawJson) as? JsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val url = obj["url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (!url.startsWith("https://", true) && !url.startsWith("http://", true)) return@mapNotNull null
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
                iconUrl = obj["iconUrl"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.startsWith("http", true) },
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
