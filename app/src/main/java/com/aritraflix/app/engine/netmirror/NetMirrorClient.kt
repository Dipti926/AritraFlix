package com.aritraflix.app.engine.netmirror

import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.StreamKind
import com.aritraflix.app.domain.model.StreamMediaHint
import com.aritraflix.app.domain.model.StreamSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

enum class NetMirrorProviderType(
    val id: String,
    val displayName: String,
    val ottCode: String,
    val description: String
) {
    NETFLIX("nf", "Netflix", "nf", "Netflix catalog movies & series via NetMirror"),
    PRIME_VIDEO("pv", "Prime Video", "pv", "Prime Video movies & series via NetMirror"),
    HOTSTAR("hs", "Hotstar", "hs", "Hotstar India movies & series via NetMirror"),
    DISNEY_PLUS("disney", "Disney+", "hs", "Disney, Marvel, MCU, Pixar & Star Wars via NetMirror")
}

data class NetMirrorSearchItem(
    val id: String,
    val title: String
)

data class NetMirrorSeasonInfo(
    val id: String,
    val label: String,
    val seasonNumber: Int?,
    val selected: Boolean
)

data class NetMirrorEpisodeInfo(
    val id: String,
    val title: String,
    val seasonNumber: Int?,
    val episodeNumber: Int?
)

data class NetMirrorPostInfo(
    val mainId: String,
    val title: String,
    val year: Int?,
    val type: String, // "m" for movie, "t" for TV series
    val seasons: List<NetMirrorSeasonInfo>,
    val episodes: List<NetMirrorEpisodeInfo>
)

data class NetMirrorStreamInfo(
    val videoLink: String,
    val referer: String,
    val title: String,
    val episodeLabel: String
)

data class HlsPlaylistSummary(
    val maxResolution: String,
    val audioLanguages: List<String>,
    val hasSubtitles: Boolean
)

/**
 * Pure JSON & HLS parsing helpers for NetMirror NewTV public API endpoints.
 * Kept pure/stateless so everything is directly unit-testable on the JVM.
 */
object NetMirrorParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val seasonNumRegex = Regex("""(?:season|s)\s*(\d+)""", RegexOption.IGNORE_CASE)
    private val epNumRegex = Regex("""(?:e|ep|episode)\s*(\d+)""", RegexOption.IGNORE_CASE)
    private val resRegex = Regex("""RESOLUTION=\d+x(\d+)""", RegexOption.IGNORE_CASE)
    private val audioNameRegex = Regex("""TYPE=AUDIO[^\n]*NAME="([^"]+)"""", RegexOption.IGNORE_CASE)
    private val audioLangRegex = Regex("""TYPE=AUDIO[^\n]*LANGUAGE="([^"]+)"""", RegexOption.IGNORE_CASE)

    private val disneyKeywords = listOf(
        "disney", "marvel", "mcu", "star wars", "pixar", "toy story",
        "avengers", "frozen", "moana", "encanto", "mandalorian", "loki", "shorts", "vault"
    )

    fun decodeDiscoveryBaseUrl(rawJson: String): String? {
        val obj = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return null
        val encoded = obj["token_hash"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (encoded.isBlank()) return null
        val decoded = runCatching {
            String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8).trim()
        }.getOrNull()?.trimEnd('/') ?: return null
        return decoded.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
    }

    fun parseSearchResults(rawJson: String): List<NetMirrorSearchItem> {
        val obj = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return emptyList()
        val arr = obj["searchResult"] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            val item = el as? JsonObject ?: return@mapNotNull null
            val id = item["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val title = item["t"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (id.isBlank() || title.isBlank()) null else NetMirrorSearchItem(id = id, title = title)
        }
    }

    fun parsePostResponse(rawJson: String): NetMirrorPostInfo? {
        val obj = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return null
        val mainId = obj["main_id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (mainId.isBlank()) return null
        val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val year = obj["year"]?.jsonPrimitive?.contentOrNull?.trim()?.take(4)?.toIntOrNull()
        val type = obj["type"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase(Locale.ROOT).orEmpty()

        val seasons = (obj["season"] as? JsonArray).orEmpty().mapNotNull { el ->
            val s = el as? JsonObject ?: return@mapNotNull null
            val id = s["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (id.isBlank()) return@mapNotNull null
            val label = s["s"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val sNum = seasonNumRegex.find(label)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val selected = s["selected"]?.jsonPrimitive?.booleanOrNull ?: false
            NetMirrorSeasonInfo(id = id, label = label, seasonNumber = sNum, selected = selected)
        }

        val episodes = parseEpisodesArray(obj["episodes"] as? JsonArray)
        return NetMirrorPostInfo(
            mainId = mainId,
            title = title,
            year = year,
            type = type,
            seasons = seasons,
            episodes = episodes
        )
    }

    fun parseEpisodesResponse(rawJson: String): Pair<List<NetMirrorEpisodeInfo>, Boolean> {
        val obj = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
            ?: return emptyList<NetMirrorEpisodeInfo>() to false
        val eps = parseEpisodesArray(obj["episodes"] as? JsonArray)
        val hasNext = (obj["nextPageShow"]?.jsonPrimitive?.intOrNull ?: 0) == 1
        return eps to hasNext
    }

    private fun parseEpisodesArray(arr: JsonArray?): List<NetMirrorEpisodeInfo> {
        if (arr == null) return emptyList()
        return arr.mapNotNull { el ->
            val ep = el as? JsonObject ?: return@mapNotNull null
            val id = ep["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (id.isBlank()) return@mapNotNull null
            val title = ep["t"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val epNumFromField = ep["ep"]?.jsonPrimitive?.contentOrNull?.trim()?.toIntOrNull()
            var seasonNum: Int? = null
            var episodeNum: Int? = epNumFromField
            val infoArr = ep["info"] as? JsonArray
            infoArr?.forEach { tokenEl ->
                val token = tokenEl.jsonPrimitive.contentOrNull?.trim().orEmpty()
                if (seasonNum == null) {
                    seasonNumRegex.find(token)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { seasonNum = it }
                }
                if (episodeNum == null) {
                    epNumRegex.find(token)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { episodeNum = it }
                }
            }
            NetMirrorEpisodeInfo(
                id = id,
                title = title,
                seasonNumber = seasonNum,
                episodeNumber = episodeNum
            )
        }
    }

    fun parsePlayerResponse(rawJson: String): NetMirrorStreamInfo? {
        val obj = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return null
        val link = obj["video_link"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (!link.startsWith("http://", true) && !link.startsWith("https://", true)) return null
        val referer = obj["referer"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val epLabel = obj["ep_title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        return NetMirrorStreamInfo(
            videoLink = link,
            referer = referer,
            title = title,
            episodeLabel = epLabel
        )
    }

    fun parseMasterPlaylistSummary(m3u8Body: String): HlsPlaylistSummary {
        var maxHeight = 0
        resRegex.findAll(m3u8Body).forEach { m ->
            val h = m.groupValues.getOrNull(1)?.toIntOrNull() ?: 0
            if (h > maxHeight) maxHeight = h
        }
        val maxRes = when {
            maxHeight >= 2160 -> "4K"
            maxHeight >= 1440 -> "1440p"
            maxHeight >= 1080 -> "1080p"
            maxHeight >= 720 -> "720p"
            maxHeight >= 480 -> "480p"
            maxHeight >= 360 -> "360p"
            else -> "Auto"
        }
        val rawNames = audioNameRegex.findAll(m3u8Body).mapNotNull { m ->
            m.groupValues.getOrNull(1)
                ?.replace(Regex("""^(?:\[\d+\]|\d+\.)\s*"""), "")
                ?.trim()
                ?.takeIf(String::isNotBlank)
        }.toList()
        val langs = if (rawNames.isNotEmpty()) {
            rawNames.distinct()
        } else {
            audioLangRegex.findAll(m3u8Body).mapNotNull { m ->
                m.groupValues.getOrNull(1)?.uppercase(Locale.ROOT)?.takeIf(String::isNotBlank)
            }.distinct().toList()
        }
        val hasSubs = m3u8Body.contains("TYPE=SUBTITLES", ignoreCase = true)
        return HlsPlaylistSummary(
            maxResolution = maxRes,
            audioLanguages = langs,
            hasSubtitles = hasSubs
        )
    }

    fun isDisneyRelevantTitle(title: String): Boolean {
        val lower = title.lowercase(Locale.ROOT)
        return disneyKeywords.any { lower.contains(it) }
    }

    fun normalizeTitle(raw: String): String =
        raw.lowercase(Locale.ROOT)
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    fun pickBestSearchMatch(results: List<NetMirrorSearchItem>, targetTitle: String): NetMirrorSearchItem? {
        val targetNorm = normalizeTitle(targetTitle)
        if (targetNorm.isBlank()) return null
        val targetWords = targetNorm.split(' ').filter { it.length > 1 }.toSet()

        return results.mapNotNull { item ->
            val itemNorm = normalizeTitle(item.title)
            val score = when {
                itemNorm == targetNorm -> 120
                itemNorm.startsWith("$targetNorm ") || itemNorm.endsWith(" $targetNorm") -> 75 - abs(itemNorm.length - targetNorm.length).coerceAtMost(35)
                itemNorm.contains(targetNorm) -> 60 - abs(itemNorm.length - targetNorm.length).coerceAtMost(30)
                else -> {
                    val itemWords = itemNorm.split(' ').filter { it.length > 1 }.toSet()
                    val overlap = targetWords.intersect(itemWords).size
                    if (overlap == 0) return@mapNotNull null
                    overlap * 18 - abs(itemWords.size - targetWords.size) * 4
                }
            }
            item to score
        }.maxByOrNull { it.second }?.takeIf { it.second >= 18 }?.first
    }
}

/**
 * Lightweight, native Kotlin NetMirror stream resolver backed by the public NewTV JSON endpoints.
 * Discovers the active API host dynamically, handles movies and multi-season TV series,
 * inspects HLS master playlists for accurate resolution & multi-audio tags, and never bypasses CAPTCHAs.
 */
@Singleton
class NetMirrorClient @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    private val apiMutex = Mutex()
    @Volatile private var cachedApiBase: String? = null
    @Volatile private var cachedApiTimestampMs: Long = 0L

    suspend fun fetchStreams(
        provider: NetMirrorProviderType,
        type: MediaType,
        hint: StreamMediaHint,
        timeoutMs: Long = PROVIDER_TIMEOUT_MS
    ): List<StreamSource> = withContext(Dispatchers.IO) {
        withTimeoutOrNull(timeoutMs) {
            val cleanTitle = hint.title.trim()
            if (cleanTitle.isBlank()) return@withTimeoutOrNull emptyList()

            val apiBase = resolveApiBaseUrl() ?: FALLBACK_API_BASE
            val encodedQuery = URLEncoder.encode(cleanTitle, StandardCharsets.UTF_8.name())
            val searchRaw = httpGet("$apiBase/newtv/search.php?s=$encodedQuery", provider.ottCode)
                ?: return@withTimeoutOrNull emptyList()
            val searchItems = NetMirrorParser.parseSearchResults(searchRaw)
            val filtered = if (provider == NetMirrorProviderType.DISNEY_PLUS) {
                searchItems.filter { NetMirrorParser.isDisneyRelevantTitle(it.title) }
                    .ifEmpty { if (NetMirrorParser.isDisneyRelevantTitle(cleanTitle)) searchItems else emptyList() }
            } else {
                searchItems
            }
            if (filtered.isEmpty()) return@withTimeoutOrNull emptyList()

            val bestMatch = NetMirrorParser.pickBestSearchMatch(filtered, cleanTitle)
                ?: return@withTimeoutOrNull emptyList()

            val postRaw = httpGet("$apiBase/newtv/post.php?id=${bestMatch.id}", provider.ottCode)
                ?: return@withTimeoutOrNull emptyList()
            val post = NetMirrorParser.parsePostResponse(postRaw) ?: return@withTimeoutOrNull emptyList()

            // Verify release year isn't wildly wrong if both sides provide it
            if (hint.year != null && post.year != null && abs(hint.year - post.year) > 2 && filtered.size > 1) {
                val yearMatch = filtered.firstOrNull {
                    it.id != bestMatch.id && NetMirrorParser.normalizeTitle(it.title) == NetMirrorParser.normalizeTitle(cleanTitle)
                }
                if (yearMatch == null) {
                    // Proceed with bestMatch only if close enough; skip obvious remake mismatch
                    if (abs(hint.year - post.year) > 5) return@withTimeoutOrNull emptyList()
                }
            }

            val playbackTargetId = if (type == MediaType.SERIES || post.type == "t") {
                resolveEpisodeId(apiBase, provider.ottCode, post, hint.seasonNumber, hint.episodeNumber)
                    ?: return@withTimeoutOrNull emptyList()
            } else {
                post.mainId
            }

            val playerRaw = httpGet("$apiBase/newtv/player.php?id=$playbackTargetId", provider.ottCode)
                ?: return@withTimeoutOrNull emptyList()
            val stream = NetMirrorParser.parsePlayerResponse(playerRaw) ?: return@withTimeoutOrNull emptyList()

            val headers = buildMap {
                put("User-Agent", NEWTV_USER_AGENT)
                if (stream.referer.isNotBlank()) {
                    put("Referer", stream.referer.trimEnd('/') + "/")
                }
            }

            val summary = runCatching {
                val m3u8 = httpGetRaw(stream.videoLink, headers)
                if (!m3u8.isNullOrBlank() && m3u8.contains("#EXTM3U", ignoreCase = true)) {
                    NetMirrorParser.parseMasterPlaylistSummary(m3u8)
                } else null
            }.getOrNull()

            val resolution = summary?.maxResolution ?: "Auto"
            val tags = buildList {
                add("HLS")
                if (summary != null && summary.audioLanguages.size > 1) add("Multi-Audio")
                if (summary?.hasSubtitles == true) add("Subs")
            }
            val descParts = buildList {
                add(post.title.ifBlank { bestMatch.title })
                if (post.year != null && type == MediaType.MOVIE) add(post.year.toString())
                if (stream.episodeLabel.isNotBlank() && !stream.episodeLabel.equals("MOVIE", true)) {
                    add(stream.episodeLabel)
                }
                if (!summary?.audioLanguages.isNullOrEmpty()) {
                    add(summary!!.audioLanguages.take(4).joinToString(", "))
                }
            }

            listOf(
                StreamSource(
                    id = "netmirror:${provider.id}:$playbackTargetId",
                    kind = StreamKind.HTTP,
                    sourceAddonName = "${provider.displayName} · NetMirror",
                    title = "${provider.displayName} ($resolution HLS)",
                    description = descParts.joinToString(" · "),
                    url = stream.videoLink,
                    requestHeaders = headers,
                    resolution = resolution,
                    tags = tags
                )
            )
        }.orEmpty()
    }

    private suspend fun resolveEpisodeId(
        apiBase: String,
        ott: String,
        post: NetMirrorPostInfo,
        targetSeason: Int?,
        targetEpisode: Int?
    ): String? {
        if (targetEpisode == null) return post.episodes.firstOrNull()?.id ?: post.mainId
        val desiredSeason = targetSeason ?: 1

        // 1. Check episodes already included in post.php
        post.episodes.firstOrNull { ep ->
            val sMatch = ep.seasonNumber == null || ep.seasonNumber == desiredSeason
            sMatch && ep.episodeNumber == targetEpisode
        }?.let { return it.id }

        // 2. Find the matching season ID and query episodes.php (with pagination safety cap)
        val seasonInfo = post.seasons.firstOrNull { it.seasonNumber == desiredSeason }
            ?: post.seasons.getOrNull((desiredSeason - 1).coerceAtLeast(0))
            ?: return post.episodes.firstOrNull { it.episodeNumber == targetEpisode }?.id

        var page = 1
        while (page <= 4) {
            val raw = httpGet("$apiBase/newtv/episodes.php?id=${seasonInfo.id}&page=$page", ott) ?: break
            val (eps, hasNext) = NetMirrorParser.parseEpisodesResponse(raw)
            eps.firstOrNull { it.episodeNumber == targetEpisode }?.let { return it.id }
            if (!hasNext || eps.isEmpty()) break
            page++
        }
        return null
    }

    private suspend fun resolveApiBaseUrl(): String? {
        val now = System.currentTimeMillis()
        val cached = cachedApiBase
        if (cached != null && now - cachedApiTimestampMs < API_BASE_TTL_MS) {
            return cached
        }
        return apiMutex.withLock {
            val current = cachedApiBase
            if (current != null && System.currentTimeMillis() - cachedApiTimestampMs < API_BASE_TTL_MS) {
                return@withLock current
            }
            for (domain in DISCOVERY_DOMAINS) {
                val raw = httpGet("$domain/checknewtv.php", ott = "nf")
                val decoded = raw?.let(NetMirrorParser::decodeDiscoveryBaseUrl)
                if (!decoded.isNullOrBlank()) {
                    cachedApiBase = decoded
                    cachedApiTimestampMs = System.currentTimeMillis()
                    return@withLock decoded
                }
            }
            cachedApiBase ?: FALLBACK_API_BASE
        }
    }

    private fun httpGet(url: String, ott: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", NEWTV_USER_AGENT)
            .header("X-Requested-With", NEWTV_X_REQUESTED_WITH)
            .header("Accept", "application/json, text/plain, */*")
            .header("Cache-Control", "no-cache, no-store, must-revalidate")
            .header("Ott", ott)
            .get()
            .build()
        return runCatching {
            okHttpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) null else res.body?.string()
            }
        }.getOrNull()
    }

    private fun httpGetRaw(url: String, headers: Map<String, String>): String? {
        val builder = Request.Builder().url(url).get()
        headers.forEach { (k, v) -> builder.header(k, v) }
        return runCatching {
            okHttpClient.newCall(builder.build()).execute().use { res ->
                if (!res.isSuccessful) null else res.body?.string()
            }
        }.getOrNull()
    }

    companion object {
        const val NEWTV_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:136.0) Gecko/20100101 Firefox/136.0 /OS.GatuNewTV v1.0"
        private const val NEWTV_X_REQUESTED_WITH = "NetmirrorNewTV v1.0"
        private const val FALLBACK_API_BASE = "https://tv.imgcdn.kim"
        private const val API_BASE_TTL_MS = 12 * 60 * 60_000L
        private const val PROVIDER_TIMEOUT_MS = 14_000L

        private val DISCOVERY_DOMAINS = listOf(
            "https://mobiledetects.com",
            "https://mobidetect.app",
            "https://mobidetect.art",
            "https://mobidetect.cc"
        )
    }
}
