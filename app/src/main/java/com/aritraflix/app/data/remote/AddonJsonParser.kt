package com.aritraflix.app.data.remote

import com.aritraflix.app.core.FormatUtils
import com.aritraflix.app.domain.model.AddonCatalogDef
import com.aritraflix.app.domain.model.AddonManifest
import com.aritraflix.app.domain.model.CastMember
import com.aritraflix.app.domain.model.CatalogItem
import com.aritraflix.app.domain.model.Episode
import com.aritraflix.app.domain.model.MediaDetails
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.Season
import com.aritraflix.app.domain.model.StreamKind
import com.aritraflix.app.domain.model.StreamSource
import com.aritraflix.app.domain.model.SubtitleTrack
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * Pure, unit-testable parser for the Stremio & Nuvio Add-on HTTP protocol JSON payloads.
 */
object AddonJsonParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val infoHashRegex = Regex("""btih:([a-fA-F0-9]{40}|[a-zA-Z2-7]{32})""")

    fun parseManifest(rawJson: String): AddonManifest {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val id = root["id"]?.jsonPrimitive?.contentOrNull?.trim()
            ?: throw IllegalArgumentException("Manifest missing required 'id' field.")
        val name = root["name"]?.jsonPrimitive?.contentOrNull?.trim()?.ifBlank { id } ?: id
        val version = root["version"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "1.0.0" }
        val description = root["description"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val logoUrl = root["logo"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http", true) }

        val resources = (root["resources"] as? JsonArray).orEmpty().mapNotNull { el ->
            when (el) {
                is JsonPrimitive -> el.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                is JsonObject -> el["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                else -> null
            }
        }

        val types = (root["types"] as? JsonArray).orEmpty().mapNotNull {
            it.jsonPrimitive.contentOrNull?.trim()?.takeIf { s -> s.isNotBlank() }
        }

        val idPrefixes = (root["idPrefixes"] as? JsonArray).orEmpty().mapNotNull {
            it.jsonPrimitive.contentOrNull?.trim()?.takeIf { s -> s.isNotBlank() }
        }

        val catalogs = (root["catalogs"] as? JsonArray).orEmpty().mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val catType = obj["type"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val catId = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (catType.isBlank() || catId.isBlank()) return@mapNotNull null
            val catName = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { catId }
            val extraSupported = (obj["extraSupported"] as? JsonArray).orEmpty()
                .mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
            val extraArray = (obj["extra"] as? JsonArray).orEmpty().mapNotNull { ex ->
                (ex as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull?.trim()
            }
            val mergedExtras = (extraSupported + extraArray).distinct()
            val supportsSearch = mergedExtras.any { it.equals("search", true) }
            AddonCatalogDef(
                type = catType,
                id = catId,
                name = catName,
                extraSupported = mergedExtras,
                supportsSearch = supportsSearch
            )
        }

        return AddonManifest(
            id = id,
            name = name,
            version = version,
            description = description,
            logoUrl = logoUrl,
            resources = resources.distinct(),
            types = types.distinct(),
            catalogs = catalogs,
            idPrefixes = idPrefixes.distinct()
        )
    }

    fun parseCatalog(rawJson: String, addonManifestUrl: String): List<CatalogItem> {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyList()
        val metas = root["metas"] as? JsonArray ?: return emptyList()
        return metas.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val title = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (id.isBlank() || title.isBlank()) return@mapNotNull null
            val type = MediaType.fromApi(obj["type"]?.jsonPrimitive?.contentOrNull ?: "movie")
            val rating = obj["imdbRating"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
                ?: obj["imdbRating"]?.jsonPrimitive?.doubleOrNull
            val genres = ((obj["genres"] as? JsonArray) ?: (obj["genre"] as? JsonArray)).orEmpty()
                .mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf { g -> g.isNotBlank() } }
            val releaseInfo = obj["releaseInfo"]?.jsonPrimitive?.contentOrNull
            val year = FormatUtils.parseYear(releaseInfo) ?: obj["year"]?.jsonPrimitive?.intOrNull
            CatalogItem(
                id = id,
                type = type,
                title = title,
                posterUrl = com.aritraflix.app.core.PosterUrlResolver.normalizeUrl(
                    obj["poster"]?.jsonPrimitive?.contentOrNull
                ),
                backdropUrl = com.aritraflix.app.core.PosterUrlResolver.normalizeBackdropUrl(
                    obj["background"]?.jsonPrimitive?.contentOrNull
                ),
                logoUrl = com.aritraflix.app.core.PosterUrlResolver.normalizeUrl(
                    obj["logo"]?.jsonPrimitive?.contentOrNull
                ),
                description = obj["description"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
                year = year,
                rating = rating,
                genres = genres,
                addonUrl = addonManifestUrl
            )
        }
    }

    fun parseMeta(rawJson: String, sourceProvider: String = "Nuvio Catalog"): MediaDetails? {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return null
        val obj = root["meta"] as? JsonObject ?: return null
        val id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val title = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (id.isBlank() || title.isBlank()) return null

        val type = MediaType.fromApi(obj["type"]?.jsonPrimitive?.contentOrNull ?: "movie")
        val releaseInfo = obj["releaseInfo"]?.jsonPrimitive?.contentOrNull
        val year = FormatUtils.parseYear(releaseInfo) ?: obj["year"]?.jsonPrimitive?.intOrNull
        val runtimeStr = obj["runtime"]?.jsonPrimitive?.contentOrNull
        val runtimeMin = FormatUtils.parseRuntimeMinutes(runtimeStr)
            ?: obj["runtime"]?.jsonPrimitive?.intOrNull?.takeIf { it > 0 }
        val rating = obj["imdbRating"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
            ?: obj["imdbRating"]?.jsonPrimitive?.doubleOrNull
        val genres = ((obj["genres"] as? JsonArray) ?: (obj["genre"] as? JsonArray)).orEmpty()
            .mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf { g -> g.isNotBlank() } }
        val cast = (obj["cast"] as? JsonArray).orEmpty().mapNotNull {
            val n = it.jsonPrimitive.contentOrNull?.trim().orEmpty()
            if (n.isBlank()) null else CastMember(name = n)
        }

        val directorFromArray = (obj["director"] as? JsonArray).orEmpty()
            .mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf { d -> d.isNotBlank() } }
        val directorFromString = (obj["director"] as? JsonPrimitive)?.contentOrNull
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            .orEmpty()
        val directorFromLinks = (obj["links"] as? JsonArray).orEmpty().mapNotNull { el ->
            val linkObj = el as? JsonObject ?: return@mapNotNull null
            val cat = linkObj["category"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (cat.equals("Directors", true) || cat.equals("Director", true)) {
                linkObj["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
            } else null
        }
        val director = (directorFromArray + directorFromString + directorFromLinks).distinct()

        val ignoredRatings = setOf("n/a", "nr", "movie", "series", "unknown", "")
        val contentRating = listOf("certification", "ageRating", "rated", "contentRating")
            .firstNotNullOfOrNull { key ->
                obj[key]?.jsonPrimitive?.contentOrNull?.trim()
                    ?.takeIf { it.lowercase() !in ignoredRatings }
            }

        val studios = (obj["productionCompanies"] as? JsonArray).orEmpty().mapNotNull { el ->
            when (el) {
                is JsonPrimitive -> el.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                is JsonObject -> el["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                else -> null
            }
        }.distinct().take(4)

        val trailers = buildList {
            (obj["trailers"] as? JsonArray).orEmpty().forEachIndexed { idx, el ->
                val tObj = el as? JsonObject ?: return@forEachIndexed
                val ytKey = tObj["source"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (ytKey.isBlank()) return@forEachIndexed
                val tType = tObj["type"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "Trailer" }
                add(
                    com.aritraflix.app.domain.model.TrailerItem(
                        id = "addon-tr-$ytKey-$idx",
                        title = tType,
                        youtubeKey = ytKey,
                        thumbnailUrl = "https://img.youtube.com/vi/$ytKey/hqdefault.jpg"
                    )
                )
            }
            if (isEmpty()) {
                (obj["trailerStreams"] as? JsonArray).orEmpty().forEachIndexed { idx, el ->
                    val tObj = el as? JsonObject ?: return@forEachIndexed
                    val ytKey = tObj["ytId"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    if (ytKey.isBlank()) return@forEachIndexed
                    val tTitle = tObj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "Trailer" }
                    add(
                        com.aritraflix.app.domain.model.TrailerItem(
                            id = "addon-ts-$ytKey-$idx",
                            title = tTitle,
                            youtubeKey = ytKey,
                            thumbnailUrl = "https://img.youtube.com/vi/$ytKey/hqdefault.jpg"
                        )
                    )
                }
            }
        }.distinctBy { it.youtubeKey }

        val tmdbId = obj["moviedb_id"]?.jsonPrimitive?.intOrNull
            ?: obj["moviedb_id"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
        val imdbId = obj["imdb_id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }
            ?: id.takeIf { it.startsWith("tt") }

        val videos = (obj["videos"] as? JsonArray).orEmpty().mapNotNull { el ->
            val v = el as? JsonObject ?: return@mapNotNull null
            val seasonNum = v["season"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            if (seasonNum <= 0) return@mapNotNull null
            val epNum = v["episode"]?.jsonPrimitive?.intOrNull
                ?: v["number"]?.jsonPrimitive?.intOrNull
                ?: return@mapNotNull null
            val epId = v["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                .ifBlank { "$id:$seasonNum:$epNum" }
            val epTitle = (v["title"]?.jsonPrimitive?.contentOrNull
                ?: v["name"]?.jsonPrimitive?.contentOrNull)?.trim().orEmpty()
                .ifBlank { "Episode $epNum" }
            Episode(
                id = epId,
                seasonNumber = seasonNum,
                episodeNumber = epNum,
                title = epTitle,
                overview = v["overview"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
                thumbnailUrl = com.aritraflix.app.core.PosterUrlResolver.normalizeUrl(
                    v["thumbnail"]?.jsonPrimitive?.contentOrNull
                ),
                released = v["released"]?.jsonPrimitive?.contentOrNull?.take(10)
            )
        }

        val seasons = videos
            .groupBy { it.seasonNumber }
            .entries
            .sortedBy { it.key }
            .map { (seasonNum, eps) ->
                Season(
                    seasonNumber = seasonNum,
                    episodes = eps.sortedBy { it.episodeNumber }
                )
            }

        return MediaDetails(
            id = id,
            type = type,
            title = title,
            description = obj["description"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
            posterUrl = com.aritraflix.app.core.PosterUrlResolver.normalizeUrl(
                obj["poster"]?.jsonPrimitive?.contentOrNull
            ),
            backdropUrl = com.aritraflix.app.core.PosterUrlResolver.normalizeBackdropUrl(
                obj["background"]?.jsonPrimitive?.contentOrNull
            ),
            logoUrl = com.aritraflix.app.core.PosterUrlResolver.normalizeUrl(
                obj["logo"]?.jsonPrimitive?.contentOrNull
            ),
            year = year,
            runtimeMinutes = runtimeMin,
            rating = rating,
            genres = genres,
            cast = cast,
            director = director,
            seasons = seasons,
            imdbId = imdbId,
            tmdbId = tmdbId,
            contentRating = contentRating,
            studios = studios,
            trailers = trailers,
            sourceProvider = sourceProvider
        )
    }

    fun parseStreams(rawJson: String, addonName: String): List<StreamSource> {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyList()
        val streams = root["streams"] as? JsonArray ?: return emptyList()
        return streams.mapIndexedNotNull { idx, el ->
            val obj = el as? JsonObject ?: return@mapIndexedNotNull null
            val rawUrl = obj["url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val rawInfoHash = obj["infoHash"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase().orEmpty()
            val fileIdx = obj["fileIdx"]?.jsonPrimitive?.intOrNull
            val externalTitle = (obj["title"]?.jsonPrimitive?.contentOrNull
                ?: obj["description"]?.jsonPrimitive?.contentOrNull).orEmpty().trim()
            val streamName = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val combinedText = "$streamName\n$externalTitle"

            val behaviorHints = obj["behaviorHints"] as? JsonObject
            val headers = buildMap {
                val proxyHeaders = behaviorHints?.get("proxyHeaders") as? JsonObject
                val reqHeaders = proxyHeaders?.get("request") as? JsonObject
                reqHeaders?.forEach { (k, v) ->
                    v.jsonPrimitive.contentOrNull?.takeIf { it.isNotBlank() }?.let { put(k, it) }
                }
            }

            val sourcesList = (obj["sources"] as? JsonArray).orEmpty()
                .mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
            val trackers = sourcesList
                .filter { it.startsWith("tracker:", true) }
                .map { it.removePrefix("tracker:").removePrefix("TRACKER:") }
                .filter { it.isNotBlank() }

            val embeddedSubs = (obj["subtitles"] as? JsonArray).orEmpty().mapNotNull { sEl ->
                val sObj = sEl as? JsonObject ?: return@mapNotNull null
                val sUrl = sObj["url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (!sUrl.startsWith("http", true)) return@mapNotNull null
                val lang = sObj["lang"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "und" }
                val subId = sObj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "$addonName-$idx-$lang" }
                SubtitleTrack(
                    id = subId,
                    url = sUrl,
                    language = lang,
                    label = sObj["label"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { lang.uppercase() },
                    sourceName = addonName
                )
            }

            val hintSize = behaviorHints?.get("videoSize")?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
            val parsedSizeBytes = if (hintSize > 0L) hintSize else FormatUtils.parseFileSizeBytes(combinedText)
            val sizeLabel = FormatUtils.parseFileSizeLabel(combinedText)
                .ifBlank { if (parsedSizeBytes > 0L) FormatUtils.formatBytes(parsedSizeBytes) else "" }
            val explicitSeeders = obj["seeders"]?.jsonPrimitive?.intOrNull
                ?: obj["seeds"]?.jsonPrimitive?.intOrNull
                ?: obj["seeders"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                ?: behaviorHints?.get("seeders")?.jsonPrimitive?.intOrNull
            val seeders = (explicitSeeders ?: FormatUtils.parseSeeders(combinedText)).coerceAtLeast(0)
            val resolution = FormatUtils.parseResolution(combinedText)
            val tags = FormatUtils.parseCodecTags(combinedText)

            when {
                rawUrl.startsWith("magnet:", ignoreCase = true) -> {
                    val hash = rawInfoHash.ifBlank {
                        infoHashRegex.find(rawUrl)?.groupValues?.getOrNull(1)?.lowercase().orEmpty()
                    }
                    if (!FormatUtils.isValidInfoHash(hash)) return@mapIndexedNotNull null
                    val magnetTrackers = extractMagnetTrackers(rawUrl)
                    StreamSource(
                        id = "$addonName:magnet:$hash:${fileIdx ?: idx}",
                        kind = StreamKind.MAGNET,
                        sourceAddonName = addonName,
                        title = streamName.ifBlank { addonName },
                        description = externalTitle,
                        infoHash = hash,
                        fileIdx = fileIdx?.takeIf { it >= 0 },
                        magnetUri = rawUrl,
                        trackers = (trackers + magnetTrackers).distinct(),
                        embeddedSubtitles = embeddedSubs,
                        resolution = resolution,
                        tags = tags,
                        sizeBytes = parsedSizeBytes,
                        sizeLabel = sizeLabel,
                        seeders = seeders
                    )
                }
                rawInfoHash.isNotBlank() -> {
                    if (!FormatUtils.isValidInfoHash(rawInfoHash)) return@mapIndexedNotNull null
                    StreamSource(
                        id = "$addonName:p2p:$rawInfoHash:${fileIdx ?: -1}:$idx",
                        kind = StreamKind.TORRENT_INFOHASH,
                        sourceAddonName = addonName,
                        title = streamName.ifBlank { addonName },
                        description = externalTitle,
                        infoHash = rawInfoHash,
                        fileIdx = fileIdx?.takeIf { it >= 0 },
                        trackers = trackers,
                        embeddedSubtitles = embeddedSubs,
                        resolution = resolution,
                        tags = tags,
                        sizeBytes = parsedSizeBytes,
                        sizeLabel = sizeLabel,
                        seeders = seeders
                    )
                }
                rawUrl.startsWith("http://", ignoreCase = true) || rawUrl.startsWith("https://", ignoreCase = true) -> {
                    StreamSource(
                        id = "$addonName:http:${rawUrl.hashCode()}:$idx",
                        kind = StreamKind.HTTP,
                        sourceAddonName = addonName,
                        title = streamName.ifBlank { addonName },
                        description = externalTitle,
                        url = rawUrl,
                        requestHeaders = headers,
                        embeddedSubtitles = embeddedSubs,
                        resolution = resolution,
                        tags = tags,
                        sizeBytes = parsedSizeBytes,
                        sizeLabel = sizeLabel,
                        seeders = seeders
                    )
                }
                else -> null
            }
        }
    }

    fun parseSubtitles(rawJson: String, addonName: String): List<SubtitleTrack> {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyList()
        val subs = root["subtitles"] as? JsonArray ?: return emptyList()
        return subs.mapIndexedNotNull { idx, el ->
            val obj = el as? JsonObject ?: return@mapIndexedNotNull null
            val url = obj["url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (!url.startsWith("http", true)) return@mapIndexedNotNull null
            val lang = obj["lang"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "und" }
            val id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "$addonName-sub-$idx" }
            val label = obj["label"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                .ifBlank { "${lang.uppercase()} ($addonName)" }
            SubtitleTrack(
                id = id,
                url = url,
                language = lang,
                label = label,
                sourceName = addonName
            )
        }
    }

    private fun extractMagnetTrackers(magnetUri: String): List<String> {
        val qs = magnetUri.substringAfter('?', "")
        if (qs.isBlank()) return emptyList()
        return qs.split('&').mapNotNull { param ->
            if (param.startsWith("tr=", true)) {
                runCatching { URLDecoder.decode(param.substring(3), StandardCharsets.UTF_8.name()) }.getOrNull()
            } else null
        }.filter { it.isNotBlank() }
    }
}
