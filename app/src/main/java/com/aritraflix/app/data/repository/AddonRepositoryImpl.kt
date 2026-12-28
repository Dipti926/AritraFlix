package com.aritraflix.app.data.repository

import com.aritraflix.app.core.Constants
import com.aritraflix.app.core.FormatUtils
import com.aritraflix.app.data.local.AddonDao
import com.aritraflix.app.data.local.AddonEntity
import com.aritraflix.app.data.local.HomeCatalogCache
import com.aritraflix.app.data.local.PreferencesStore
import com.aritraflix.app.data.local.SecureCredentialStore
import com.aritraflix.app.data.remote.AddonApi
import com.aritraflix.app.data.remote.AddonJsonParser
import com.aritraflix.app.data.remote.TmdbApi
import com.aritraflix.app.data.remote.TmdbMetadataMerger
import com.aritraflix.app.domain.model.AddonConfig
import com.aritraflix.app.domain.model.AddonManifest
import com.aritraflix.app.domain.model.AddonStreamStatus
import com.aritraflix.app.domain.model.CatalogItem
import com.aritraflix.app.domain.model.CatalogRow
import com.aritraflix.app.domain.model.MediaDetails
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.StreamSearchProgress
import com.aritraflix.app.domain.model.StreamSource
import com.aritraflix.app.domain.model.SubtitleTrack
import com.aritraflix.app.domain.repository.AddonRepository
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

private data class CachedStreamEntry(
    val streams: List<StreamSource>,
    val statuses: List<AddonStreamStatus>,
    val timestampMs: Long
)

@Singleton
class AddonRepositoryImpl @Inject constructor(
    private val addonDaoLazy: Lazy<AddonDao>,
    private val addonApiLazy: Lazy<AddonApi>,
    private val tmdbApiLazy: Lazy<TmdbApi>,
    private val homeCatalogCache: HomeCatalogCache,
    private val preferencesStore: PreferencesStore,
    private val secureCredentialStore: SecureCredentialStore,
    private val json: Json
) : AddonRepository {

    private val addonDao: AddonDao get() = addonDaoLazy.get()
    private val addonApi: AddonApi get() = addonApiLazy.get()
    private val tmdbApi: TmdbApi get() = tmdbApiLazy.get()

    private val streamCache = ConcurrentHashMap<String, CachedStreamEntry>()

    override fun observeAddons(): Flow<List<AddonConfig>> =
        addonDao.observeAll().map { entities -> entities.mapNotNull { it.toDomainOrNull() } }

    override suspend fun getCachedHomeCatalogRows(): List<CatalogRow> =
        homeCatalogCache.load()

    override fun observeHomeCatalogRowsProgressive(): Flow<List<CatalogRow>> = channelFlow {
        ensureDefaultAddonSeeded()
        val enabled = addonDao.getAll()
            .filter { it.isEnabled }
            .mapNotNull { it.toDomainOrNull() }
            .filter { it.manifest.supportsCatalog }

        val hydrated = enabled.map { config ->
            if (config.isDefault && config.manifest.catalogs.isEmpty()) {
                val fresh = runCatching { fetchManifestFromNetwork(config.manifestUrl) }.getOrNull()
                if (fresh != null) {
                    addonDao.upsert(
                        AddonEntity(
                            manifestUrl = config.manifestUrl,
                            manifestJson = json.encodeToString(fresh),
                            isEnabled = config.isEnabled,
                            sortOrder = config.sortOrder,
                            isDefault = config.isDefault
                        )
                    )
                    config.copy(manifest = fresh)
                } else config
            } else config
        }

        val orderedTargets = hydrated.flatMap { addon ->
            addon.manifest.catalogs.take(10).mapIndexed { catIdx, cat ->
                Triple(addon, cat, catIdx)
            }
        }
        if (orderedTargets.isEmpty()) {
            send(emptyList())
            return@channelFlow
        }

        val mutex = Mutex()
        val rowsByIndex = LinkedHashMap<Int, CatalogRow>()
        val emitOrdered: suspend () -> Unit = {
            val snapshot = mutex.withLock {
                rowsByIndex.entries.sortedBy { it.key }.map { it.value }
            }
            if (snapshot.isNotEmpty()) {
                send(snapshot)
            }
        }

        coroutineScope {
            orderedTargets.forEachIndexed { globalIdx, (addon, cat, _) ->
                launch {
                    val url = "${addon.baseUrl}/catalog/${encodeSeg(cat.type)}/${encodeSeg(cat.id)}.json"
                    val raw = runCatching { getText(url) }.getOrNull().orEmpty()
                    if (raw.isBlank()) return@launch
                    val items = AddonJsonParser.parseCatalog(raw, addon.manifestUrl)
                    if (items.isEmpty()) return@launch
                    val row = CatalogRow(
                        id = "${addon.manifest.id}:${cat.type}:${cat.id}:$globalIdx",
                        title = if (cat.name.isNotBlank()) cat.name else "${addon.manifest.name} · ${cat.type}",
                        addonName = addon.manifest.name,
                        addonManifestUrl = addon.manifestUrl,
                        mediaType = MediaType.fromApi(cat.type),
                        catalogId = cat.id,
                        items = items
                    )
                    mutex.withLock { rowsByIndex[globalIdx] = row }
                    emitOrdered()
                }
            }
        }

        val finalRows = mutex.withLock {
            rowsByIndex.entries.sortedBy { it.key }.map { it.value }
        }
        if (finalRows.isNotEmpty()) {
            homeCatalogCache.save(finalRows)
        } else {
            send(emptyList())
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun ensureDefaultAddonSeeded() = withContext(Dispatchers.IO) {
        if (addonDao.count() > 0) return@withContext
        val defaultUrl = Constants.DEFAULT_HOME_CATALOG_URL
        val fetched = runCatching { fetchManifestFromNetwork(defaultUrl) }.getOrNull()
        val manifest = fetched ?: AddonManifest(
            id = Constants.DEFAULT_HOME_CATALOG_ID,
            name = Constants.DEFAULT_HOME_CATALOG_NAME,
            version = "1.0.0",
            description = "Default Nuvio home catalog add-on.",
            resources = listOf("catalog", "meta"),
            types = listOf("movie", "series")
        )
        addonDao.upsert(
            AddonEntity(
                manifestUrl = defaultUrl,
                manifestJson = json.encodeToString(manifest),
                isEnabled = true,
                sortOrder = 0,
                isDefault = true
            )
        )
    }

    override suspend fun addAddon(manifestUrl: String): Result<AddonConfig> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = FormatUtils.normalizeManifestUrl(manifestUrl)
            require(normalized.startsWith("https://", true) || normalized.startsWith("http://127.0.0.1")) {
                "Only HTTPS add-on manifest URLs are supported."
            }
            val manifest = fetchManifestFromNetwork(normalized)
            val existing = addonDao.getAll()
            val nextOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
            val entity = AddonEntity(
                manifestUrl = normalized,
                manifestJson = json.encodeToString(manifest),
                isEnabled = true,
                sortOrder = nextOrder,
                isDefault = false
            )
            addonDao.upsert(entity)
            streamCache.clear()
            AddonConfig(
                manifestUrl = normalized,
                manifest = manifest,
                isEnabled = true,
                sortOrder = nextOrder,
                isDefault = false
            )
        }
    }

    override suspend fun removeAddon(manifestUrl: String) = withContext(Dispatchers.IO) {
        addonDao.delete(manifestUrl)
        streamCache.clear()
    }

    override suspend fun setAddonEnabled(manifestUrl: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        addonDao.setEnabled(manifestUrl, enabled)
        streamCache.clear()
    }

    override suspend fun moveAddon(manifestUrl: String, direction: Int) = withContext(Dispatchers.IO) {
        val list = addonDao.getAll().toMutableList()
        val idx = list.indexOfFirst { it.manifestUrl == manifestUrl }
        if (idx < 0) return@withContext
        val target = (idx + direction).coerceIn(0, list.lastIndex)
        if (target == idx) return@withContext
        val moved = list.removeAt(idx)
        list.add(target, moved)
        val reindexed = list.mapIndexed { order, entity -> entity.copy(sortOrder = order) }
        addonDao.updateAll(reindexed)
    }

    override suspend fun fetchHomeCatalogRows(): List<CatalogRow> = withContext(Dispatchers.IO) {
        var latest = emptyList<CatalogRow>()
        observeHomeCatalogRowsProgressive().collect { latest = it }
        latest
    }

    private val searchCache = ConcurrentHashMap<String, Pair<List<CatalogItem>, Long>>()

    override suspend fun searchCatalogs(query: String): List<CatalogItem> = withContext(Dispatchers.IO) {
        var latest = emptyList<CatalogItem>()
        observeSearchProgressive(query).collect { latest = it }
        latest
    }

    override fun observeSearchProgressive(query: String): Flow<List<CatalogItem>> = channelFlow {
        val clean = query.trim()
        if (clean.length < 2) {
            send(emptyList())
            return@channelFlow
        }
        val cacheKey = clean.lowercase()
        val cachedQuery = searchCache[cacheKey]
        if (cachedQuery != null && System.currentTimeMillis() - cachedQuery.second <= SEARCH_CACHE_TTL_MS) {
            send(cachedQuery.first)
            return@channelFlow
        }

        val mutex = Mutex()
        val seenKeys = LinkedHashSet<String>()
        val merged = ArrayList<CatalogItem>()

        // 1. Instant local match from cached home catalog rows (< 5ms)
        val localMatches = runCatching {
            homeCatalogCache.load()
                .asSequence()
                .flatMap { it.items.asSequence() }
                .filter { it.title.contains(clean, ignoreCase = true) }
                .distinctBy { "${it.type.apiValue}:${it.id}" }
                .take(40)
                .toList()
        }.getOrDefault(emptyList())

        if (localMatches.isNotEmpty()) {
            mutex.withLock {
                localMatches.forEach { item ->
                    val k = "${item.type.apiValue}:${item.id}"
                    if (seenKeys.add(k)) merged.add(item)
                }
            }
            send(localMatches)
        }

        // 2. Parallel progressive fetch across every enabled searchable add-on
        val encoded = URLEncoder.encode(clean, StandardCharsets.UTF_8.name()).replace("+", "%20")
        val enabled = addonDao.getAll()
            .filter { it.isEnabled }
            .mapNotNull { it.toDomainOrNull() }
            .filter { it.manifest.supportsCatalog }

        coroutineScope {
            enabled.forEach { addon ->
                val searchable = addon.manifest.catalogs.filter { it.supportsSearch }
                val targets = searchable.ifEmpty { addon.manifest.catalogs.take(2) }
                targets.forEach { cat ->
                    launch {
                        val url = "${addon.baseUrl}/catalog/${encodeSeg(cat.type)}/${encodeSeg(cat.id)}/search=$encoded.json"
                        val raw = runCatching { getText(url) }.getOrNull().orEmpty()
                        if (raw.isBlank()) return@launch
                        val items = AddonJsonParser.parseCatalog(raw, addon.manifestUrl)
                        if (items.isEmpty()) return@launch
                        val snapshot = mutex.withLock {
                            var added = false
                            items.forEach { item ->
                                val k = "${item.type.apiValue}:${item.id}"
                                if (seenKeys.add(k)) {
                                    merged.add(item)
                                    added = true
                                }
                            }
                            if (added) merged.toList() else null
                        }
                        if (snapshot != null) {
                            send(snapshot)
                        }
                    }
                }
            }
        }

        val finalResults = mutex.withLock { merged.toList() }
        if (finalResults.isNotEmpty()) {
            searchCache[cacheKey] = finalResults to System.currentTimeMillis()
        } else if (localMatches.isEmpty()) {
            send(emptyList())
        }
    }.flowOn(Dispatchers.IO)

    private val metaCache = ConcurrentHashMap<String, Pair<MediaDetails, Long>>()

    override suspend fun fetchMeta(
        type: MediaType,
        id: String,
        preferredAddonUrl: String?
    ): MediaDetails? = withContext(Dispatchers.IO) {
        val cacheKey = "${type.apiValue}:$id"
        val cached = metaCache[cacheKey]
        if (cached != null && System.currentTimeMillis() - cached.second <= META_CACHE_TTL_MS) {
            return@withContext cached.first
        }

        val enabled = addonDao.getAll()
            .filter { it.isEnabled }
            .mapNotNull { it.toDomainOrNull() }
            .filter { it.manifest.supportsMeta }

        val ordered = if (!preferredAddonUrl.isNullOrBlank()) {
            enabled.sortedByDescending { it.manifestUrl == preferredAddonUrl }
        } else enabled

        // Query preferred addon first, and race fallbacks in parallel so slow addons never stall Detail
        val preferred = ordered.firstOrNull { !preferredAddonUrl.isNullOrBlank() && it.manifestUrl == preferredAddonUrl }
        var baseDetails: MediaDetails? = if (preferred != null) {
            val url = "${preferred.baseUrl}/meta/${type.apiValue}/${encodeSeg(id)}.json"
            val raw = runCatching { getText(url) }.getOrNull().orEmpty()
            if (raw.isNotBlank()) AddonJsonParser.parseMeta(raw) else null
        } else null

        if (baseDetails == null) {
            val remaining = if (preferred != null) ordered.drop(1) else ordered
            baseDetails = coroutineScope {
                remaining.map { addon ->
                    async {
                        val url = "${addon.baseUrl}/meta/${type.apiValue}/${encodeSeg(id)}.json"
                        val raw = runCatching { getText(url) }.getOrNull().orEmpty()
                        if (raw.isNotBlank()) AddonJsonParser.parseMeta(raw) else null
                    }
                }.awaitAll().firstOrNull { it != null }
            }
        }

        val details = baseDetails ?: return@withContext null
        val enriched = enrichWithTmdbIfEnabled(details)
        metaCache[cacheKey] = enriched to System.currentTimeMillis()
        enriched
    }

    override fun getCachedStreams(type: MediaType, id: String): List<StreamSource>? {
        val key = "${type.apiValue}:$id"
        val entry = streamCache[key] ?: return null
        return if (System.currentTimeMillis() - entry.timestampMs <= STREAM_CACHE_TTL_MS) {
            entry.streams
        } else {
            streamCache.remove(key)
            null
        }
    }

    override fun observeStreamsProgressive(
        type: MediaType,
        id: String,
        forceRefresh: Boolean
    ): Flow<StreamSearchProgress> = channelFlow {
        val key = "${type.apiValue}:$id"
        if (!forceRefresh) {
            val cached = streamCache[key]
            if (cached != null && System.currentTimeMillis() - cached.timestampMs <= STREAM_CACHE_TTL_MS) {
                send(StreamSearchProgress(streams = cached.streams, statuses = cached.statuses, isAnyLoading = false))
                return@channelFlow
            }
        }

        val enabled = addonDao.getAll()
            .filter { it.isEnabled }
            .mapNotNull { it.toDomainOrNull() }
            .filter { it.manifest.supportsStream }

        if (enabled.isEmpty()) {
            send(StreamSearchProgress(isAnyLoading = false))
            return@channelFlow
        }

        val mutex = Mutex()
        val streamsByAddon = LinkedHashMap<Int, List<StreamSource>>()
        val statusByAddon = ArrayList<AddonStreamStatus>(enabled.map {
            AddonStreamStatus(addonName = it.manifest.name, isLoading = true)
        })

        send(StreamSearchProgress(streams = emptyList(), statuses = statusByAddon.toList(), isAnyLoading = true))

        coroutineScope {
            enabled.forEachIndexed { idx, addon ->
                launch {
                    val url = "${addon.baseUrl}/stream/${type.apiValue}/${encodeSeg(id)}.json"
                    val result = runCatching {
                        val raw = getText(url)
                        if (raw.isBlank()) emptyList() else AddonJsonParser.parseStreams(raw, addon.manifest.name)
                    }
                    val parsed = result.getOrDefault(emptyList())
                    val err = result.exceptionOrNull()?.message

                    val snapshot = mutex.withLock {
                        streamsByAddon[idx] = parsed
                        statusByAddon[idx] = AddonStreamStatus(
                            addonName = addon.manifest.name,
                            isLoading = false,
                            streamCount = parsed.size,
                            errorMessage = err
                        )
                        val merged = streamsByAddon.entries.sortedBy { it.key }.flatMap { it.value }
                        val statusesCopy = statusByAddon.toList()
                        StreamSearchProgress(
                            streams = merged,
                            statuses = statusesCopy,
                            isAnyLoading = statusesCopy.any { it.isLoading }
                        )
                    }
                    send(snapshot)
                }
            }
        }

        val finalEntry = mutex.withLock {
            CachedStreamEntry(
                streams = streamsByAddon.entries.sortedBy { it.key }.flatMap { it.value },
                statuses = statusByAddon.toList(),
                timestampMs = System.currentTimeMillis()
            )
        }
        if (finalEntry.streams.isNotEmpty()) {
            streamCache[key] = finalEntry
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun fetchStreams(type: MediaType, id: String): List<StreamSource> = withContext(Dispatchers.IO) {
        var latest = emptyList<StreamSource>()
        observeStreamsProgressive(type, id, forceRefresh = false).collect { latest = it.streams }
        latest
    }

    override suspend fun fetchSubtitles(type: MediaType, id: String): List<SubtitleTrack> = withContext(Dispatchers.IO) {
        val enabled = addonDao.getAll()
            .filter { it.isEnabled }
            .mapNotNull { it.toDomainOrNull() }
            .filter { it.manifest.supportsSubtitles }

        val fromAddons = coroutineScope {
            enabled.map { addon ->
                async {
                    val url = "${addon.baseUrl}/subtitles/${type.apiValue}/${encodeSeg(id)}.json"
                    val raw = runCatching { getText(url) }.getOrNull().orEmpty()
                    if (raw.isBlank()) emptyList() else AddonJsonParser.parseSubtitles(raw, addon.manifest.name)
                }
            }.awaitAll().flatten()
        }

        val hasOpenSubtitlesAddon = enabled.any { it.manifestUrl.contains("opensubtitles", ignoreCase = true) }
        val fallbackOpenSubs = if (fromAddons.isEmpty() && !hasOpenSubtitlesAddon && id.startsWith("tt", ignoreCase = true)) {
            val url = "${Constants.PUBLIC_OPENSUBTITLES_V3_BASE_URL}/subtitles/${type.apiValue}/${encodeSeg(id)}.json"
            val raw = runCatching { getText(url) }.getOrNull().orEmpty()
            if (raw.isBlank()) emptyList() else AddonJsonParser.parseSubtitles(raw, "OpenSubtitles")
        } else {
            emptyList()
        }

        (fromAddons + fallbackOpenSubs).distinctBy { it.url }
    }

    private suspend fun enrichWithTmdbIfEnabled(base: MediaDetails): MediaDetails {
        val settings = preferencesStore.settingsFlow.first()
        val apiKey = secureCredentialStore.tmdbApiKey
        if (!settings.tmdbEnrichmentEnabled || apiKey.isBlank()) return base

        return runCatching {
            val tmdbId = base.tmdbId ?: base.imdbId?.let { imdb ->
                val find = tmdbApi.findByExternalId(imdb, apiKey)
                if (base.type == MediaType.SERIES) find.tvResults.firstOrNull()?.id
                else find.movieResults.firstOrNull()?.id
            } ?: return@runCatching base

            val mediaTypePath = if (base.type == MediaType.SERIES) "tv" else "movie"
            val detailsDto = tmdbApi.getDetails(mediaTypePath, tmdbId, apiKey)
            val seasonsMap = if (base.type == MediaType.SERIES && base.seasons.isNotEmpty()) {
                coroutineScope {
                    base.seasons.take(5).map { season ->
                        async {
                            val s = runCatching {
                                tmdbApi.getSeason(tmdbId, season.seasonNumber, apiKey)
                            }.getOrNull()
                            if (s != null) season.seasonNumber to s else null
                        }
                    }.awaitAll().filterNotNull().toMap()
                }
            } else emptyMap()

            TmdbMetadataMerger.merge(base, detailsDto, seasonsMap)
        }.getOrDefault(base)
    }

    private suspend fun fetchManifestFromNetwork(manifestUrl: String): AddonManifest {
        val raw = getText(manifestUrl)
        return AddonJsonParser.parseManifest(raw)
    }

    private suspend fun getText(url: String): String {
        val res = addonApi.getRawJson(url)
        if (!res.isSuccessful) {
            throw IllegalStateException("HTTP ${res.code()} for $url")
        }
        return res.body()?.string().orEmpty()
    }

    private fun encodeSeg(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

    private fun AddonEntity.toDomainOrNull(): AddonConfig? {
        val manifest = runCatching { json.decodeFromString<AddonManifest>(manifestJson) }.getOrNull()
            ?: return null
        return AddonConfig(
            manifestUrl = manifestUrl,
            manifest = manifest,
            isEnabled = isEnabled,
            sortOrder = sortOrder,
            isDefault = isDefault
        )
    }

    companion object {
        private const val STREAM_CACHE_TTL_MS = 5 * 60_000L
        private const val SEARCH_CACHE_TTL_MS = 2 * 60_000L
        private const val META_CACHE_TTL_MS = 10 * 60_000L
    }
}
