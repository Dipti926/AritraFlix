package com.aritraflix.app.data.repository

import com.aritraflix.app.core.Constants
import com.aritraflix.app.core.FormatUtils
import com.aritraflix.app.core.PosterUrlResolver
import com.aritraflix.app.data.local.AddonDao
import com.aritraflix.app.data.local.AddonEntity
import com.aritraflix.app.data.local.HomeCatalogCache
import com.aritraflix.app.data.local.MediaDetailsCache
import com.aritraflix.app.data.local.PlaylistDao
import com.aritraflix.app.data.local.WatchProgressDao
import com.aritraflix.app.data.remote.AddonApi
import com.aritraflix.app.data.remote.AddonJsonParser
import com.aritraflix.app.data.remote.TmdbMetadataMerger
import com.aritraflix.app.data.remote.TmdbService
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
import com.aritraflix.app.domain.usecase.SearchRelevanceRanker
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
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

private data class CachedMetaEntry(
    val details: MediaDetails,
    val timestampMs: Long,
    val tmdbVersion: Long
)

@Singleton
class AddonRepositoryImpl @Inject constructor(
    private val addonDaoLazy: Lazy<AddonDao>,
    private val addonApiLazy: Lazy<AddonApi>,
    private val tmdbService: TmdbService,
    private val homeCatalogCache: HomeCatalogCache,
    private val mediaDetailsCache: MediaDetailsCache,
    private val watchProgressDaoLazy: Lazy<WatchProgressDao>,
    private val playlistDaoLazy: Lazy<PlaylistDao>,
    private val cloudstreamRepositoryLazy: Lazy<CloudstreamRepository>,
    private val netMirrorClientLazy: Lazy<com.aritraflix.app.engine.netmirror.NetMirrorClient>,
    private val netMirrorPreferencesLazy: Lazy<NetMirrorPreferences>,
    private val json: Json
) : AddonRepository {

    private val addonDao: AddonDao get() = addonDaoLazy.get()
    private val addonApi: AddonApi get() = addonApiLazy.get()
    private val watchProgressDao: WatchProgressDao get() = watchProgressDaoLazy.get()
    private val playlistDao: PlaylistDao get() = playlistDaoLazy.get()
    private val cloudstreamRepository: CloudstreamRepository get() = cloudstreamRepositoryLazy.get()
    private val netMirrorClient: com.aritraflix.app.engine.netmirror.NetMirrorClient get() = netMirrorClientLazy.get()
    private val netMirrorPreferences: NetMirrorPreferences get() = netMirrorPreferencesLazy.get()

    private val streamCache = ConcurrentHashMap<String, CachedStreamEntry>()
    private val searchCache = ConcurrentHashMap<String, Pair<List<CatalogItem>, Long>>()
    private val metaCache = ConcurrentHashMap<String, CachedMetaEntry>()

    @Volatile
    private var lastSeenTmdbVersion: Long = 0L

    override fun clearMetadataAndSearchCaches() {
        searchCache.clear()
        metaCache.clear()
        tmdbService.clearPosterCache()
    }

    private fun syncCachesWithTmdbVersion(currentVersion: Long) {
        if (currentVersion != lastSeenTmdbVersion) {
            lastSeenTmdbVersion = currentVersion
            searchCache.clear()
            metaCache.clear()
            tmdbService.clearPosterCache()
        }
    }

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
            searchCache.clear()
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
        searchCache.clear()
    }

    override suspend fun setAddonEnabled(manifestUrl: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        addonDao.setEnabled(manifestUrl, enabled)
        streamCache.clear()
        searchCache.clear()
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
        val tmdbVersion = tmdbService.tmdbConfigVersion.value
        syncCachesWithTmdbVersion(tmdbVersion)
        val cacheKey = "$tmdbVersion:${clean.lowercase()}"
        val cachedQuery = searchCache[cacheKey]
        if (cachedQuery != null && System.currentTimeMillis() - cachedQuery.second <= SEARCH_CACHE_TTL_MS) {
            send(cachedQuery.first)
            return@channelFlow
        }

        val mutex = Mutex()
        val rawPool = ArrayList<CatalogItem>()

        // 1. Instant local cache matches (Home catalog cache, Continue Watching, Library playlists)
        val localPool = runCatching {
            val fromHome = homeCatalogCache.load().flatMap { it.items }
            val fromProgress = watchProgressDao.getAll().map {
                CatalogItem(
                    id = it.mediaId,
                    type = MediaType.fromApi(it.mediaType),
                    title = it.title,
                    posterUrl = PosterUrlResolver.resolve(rawUrl = it.posterUrl, mediaId = it.mediaId)
                )
            }
            val fromPlaylists = playlistDao.getAllItems().map {
                CatalogItem(
                    id = it.mediaId,
                    type = MediaType.fromApi(it.mediaType),
                    title = it.title,
                    posterUrl = PosterUrlResolver.resolve(
                        rawUrl = it.posterUrl,
                        imdbId = it.imdbId,
                        backdropUrl = it.backdropUrl,
                        mediaId = it.mediaId
                    ),
                    backdropUrl = it.backdropUrl,
                    year = it.year,
                    rating = it.rating,
                    genres = it.genresCsv.split(',').map { g -> g.trim() }.filter { g -> g.isNotBlank() }
                )
            }
            fromHome + fromProgress + fromPlaylists
        }.getOrDefault(emptyList())

        val initialRanked = SearchRelevanceRanker.rankAndDeduplicate(clean, localPool)
        if (initialRanked.isNotEmpty()) {
            mutex.withLock { rawPool.addAll(initialRanked) }
            send(initialRanked)
        }

        // 2. Parallel remote search strictly against real search endpoints (never unfiltered trending!)
        val encoded = URLEncoder.encode(clean, StandardCharsets.UTF_8.name()).replace("+", "%20")
        val enabled = addonDao.getAll()
            .filter { it.isEnabled }
            .mapNotNull { it.toDomainOrNull() }
            .filter { it.manifest.supportsCatalog }

        val searchableTargets = enabled.flatMap { addon ->
            addon.manifest.catalogs
                .filter { it.supportsSearch }
                .map { cat -> addon to cat }
        }
        val tmdbActive = tmdbService.isEnrichmentActive()
        val hasAnyCinemetaTarget = searchableTargets.any { (addon, _) ->
            addon.baseUrl.contains("cinemeta", ignoreCase = true)
        }

        val emitRankedBatch: suspend (List<CatalogItem>) -> Unit = { incoming ->
            if (incoming.isNotEmpty()) {
                val ranked = mutex.withLock {
                    rawPool.addAll(incoming)
                    SearchRelevanceRanker.rankAndDeduplicate(clean, rawPool)
                }
                send(ranked)
            }
        }

        coroutineScope {
            searchableTargets.forEach { (addon, cat) ->
                launch {
                    val url = "${addon.baseUrl}/catalog/${encodeSeg(cat.type)}/${encodeSeg(cat.id)}/search=$encoded.json"
                    val raw = runCatching { getText(url) }.getOrNull().orEmpty()
                    if (raw.isBlank()) return@launch
                    val items = AddonJsonParser.parseCatalog(raw, addon.manifestUrl)
                    emitRankedBatch(items)
                }
            }

            if (tmdbActive) {
                launch {
                    val tmdbResults = tmdbService.searchMulti(clean)
                    emitRankedBatch(tmdbResults)
                }
            }

            // Always include Cinemeta search when no enabled addon exposes a searchable catalog (e.g. default Nuvio)
            if (searchableTargets.isEmpty() || !hasAnyCinemetaTarget) {
                listOf("movie", "series").forEach { mediaType ->
                    launch {
                        val url = "${Constants.PUBLIC_CINEMETA_BASE_URL}/catalog/$mediaType/top/search=$encoded.json"
                        val raw = runCatching { getText(url) }.getOrNull().orEmpty()
                        if (raw.isBlank()) return@launch
                        val items = AddonJsonParser.parseCatalog(raw, "${Constants.PUBLIC_CINEMETA_BASE_URL}/manifest.json")
                        emitRankedBatch(items)
                    }
                }
            }
        }

        val finalResults = mutex.withLock {
            SearchRelevanceRanker.rankAndDeduplicate(clean, rawPool)
        }
        if (finalResults.isNotEmpty()) {
            searchCache[cacheKey] = finalResults to System.currentTimeMillis()
            send(finalResults)
        } else if (initialRanked.isEmpty()) {
            send(emptyList())
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun fetchMeta(
        type: MediaType,
        id: String,
        preferredAddonUrl: String?,
        forceRefresh: Boolean
    ): MediaDetails? = withContext(Dispatchers.IO) {
        val tmdbVersion = tmdbService.tmdbConfigVersion.value
        syncCachesWithTmdbVersion(tmdbVersion)
        val tmdbActive = tmdbService.isEnrichmentActive()
        val cacheKey = "${type.apiValue}:$id"

        if (!forceRefresh) {
            val mem = metaCache[cacheKey]
            if (
                mem != null &&
                System.currentTimeMillis() - mem.timestampMs <= META_CACHE_TTL_MS &&
                (!tmdbActive || mem.details.isTmdbEnriched || mem.tmdbVersion == tmdbVersion)
            ) {
                return@withContext mem.details
            }
            val disk = mediaDetailsCache.get(
                key = cacheKey,
                currentTmdbVersion = tmdbVersion,
                requireTmdbIfActive = tmdbActive
            )
            if (disk != null) {
                metaCache[cacheKey] = CachedMetaEntry(disk, System.currentTimeMillis(), tmdbVersion)
                return@withContext disk
            }
        }

        val enabled = addonDao.getAll()
            .filter { it.isEnabled }
            .mapNotNull { it.toDomainOrNull() }
            .filter { it.manifest.supportsMeta }

        val ordered = if (!preferredAddonUrl.isNullOrBlank()) {
            enabled.sortedByDescending { it.manifestUrl == preferredAddonUrl }
        } else enabled

        val explicitTmdbId = PosterUrlResolver.extractTmdbId(id)
        val explicitImdbId = PosterUrlResolver.extractImdbId(id)

        var baseDetails: MediaDetails?
        var tmdbDto: com.aritraflix.app.data.remote.TmdbDetailsResponse?

        if (explicitTmdbId != null && tmdbActive) {
            // Item came from TMDB search or "More like this": resolve TMDB first to discover IMDb ID
            tmdbDto = tmdbService.fetchFullDetails(type, id, imdbId = null, tmdbId = explicitTmdbId)
            val discoveredImdb = PosterUrlResolver.extractImdbId(tmdbDto?.externalIds?.imdbId)
            baseDetails = if (discoveredImdb != null) {
                val addonMeta = fetchAddonMeta(type, discoveredImdb, ordered, preferredAddonUrl)
                if (addonMeta != null && !needsCinemetaFill(addonMeta)) {
                    addonMeta
                } else {
                    val cinemeta = fetchCinemetaMeta(type, discoveredImdb)
                    TmdbMetadataMerger.mergeAddonFallback(addonMeta, cinemeta)
                }
            } else null
        } else {
            // Fetch addon metadata and full TMDB details concurrently
            coroutineScope {
                val addonDeferred = async { fetchAddonMeta(type, id, ordered, preferredAddonUrl) }
                val tmdbDeferred = async {
                    if (tmdbActive) {
                        tmdbService.fetchFullDetails(type, id, imdbId = explicitImdbId, tmdbId = null)
                    } else null
                }
                baseDetails = addonDeferred.await()
                tmdbDto = tmdbDeferred.await()
            }

            // Fill missing fields (Director, Runtime, Content Rating, Cast, Seasons) via Cinemeta fallback
            val currentBase = baseDetails
            val currentTmdb = tmdbDto
            val effectiveImdb = PosterUrlResolver.extractImdbId(currentBase?.imdbId)
                ?: explicitImdbId
                ?: PosterUrlResolver.extractImdbId(currentTmdb?.externalIds?.imdbId)
            val usedCinemetaAlready = currentBase?.sourceProvider.equals("Cinemeta", ignoreCase = true)
            if (effectiveImdb != null && !usedCinemetaAlready && (currentBase == null || needsCinemetaFill(currentBase))) {
                val cinemeta = fetchCinemetaMeta(type, effectiveImdb)
                baseDetails = TmdbMetadataMerger.mergeAddonFallback(currentBase, cinemeta)
            }
        }

        val finalTmdb = tmdbDto
        val finalBase = baseDetails
        val enriched = if (finalTmdb != null) {
            val seedBase = finalBase ?: MediaDetails(
                id = id,
                type = type,
                title = (finalTmdb.title ?: finalTmdb.name).orEmpty(),
                imdbId = PosterUrlResolver.extractImdbId(finalTmdb.externalIds?.imdbId),
                tmdbId = finalTmdb.id,
                sourceProvider = "TMDB"
            )
            val seasonsMap = if (type == MediaType.SERIES && seedBase.seasons.isNotEmpty()) {
                val targetTmdbId = finalTmdb.id
                coroutineScope {
                    seedBase.seasons.take(5).map { season ->
                        async {
                            val s = tmdbService.fetchSeason(targetTmdbId, season.seasonNumber)
                            if (s != null) season.seasonNumber to s else null
                        }
                    }.awaitAll().filterNotNull().toMap()
                }
            } else emptyMap()
            TmdbMetadataMerger.merge(seedBase, finalTmdb, seasonsMap).copy(id = id)
        } else {
            finalBase?.copy(id = id)
        } ?: return@withContext null

        metaCache[cacheKey] = CachedMetaEntry(enriched, System.currentTimeMillis(), tmdbVersion)
        mediaDetailsCache.put(cacheKey, enriched, tmdbVersion)
        enriched
    }

    private fun needsCinemetaFill(details: MediaDetails): Boolean =
        details.director.isEmpty() ||
            details.runtimeMinutes == null ||
            details.runtimeMinutes <= 0 ||
            details.description.isBlank() ||
            details.cast.isEmpty() ||
            details.contentRating.isNullOrBlank() ||
            (details.type == MediaType.SERIES && details.seasons.isEmpty())

    private suspend fun fetchAddonMeta(
        type: MediaType,
        id: String,
        ordered: List<AddonConfig>,
        preferredAddonUrl: String?
    ): MediaDetails? {
        val preferred = ordered.firstOrNull { !preferredAddonUrl.isNullOrBlank() && it.manifestUrl == preferredAddonUrl }
        var found: MediaDetails? = if (preferred != null) {
            val url = "${preferred.baseUrl}/meta/${type.apiValue}/${encodeSeg(id)}.json"
            val raw = runCatching { getText(url) }.getOrNull().orEmpty()
            if (raw.isNotBlank()) AddonJsonParser.parseMeta(raw, preferred.manifest.name) else null
        } else null

        if (found == null) {
            val remaining = if (preferred != null) ordered.drop(1) else ordered
            found = coroutineScope {
                remaining.map { addon ->
                    async {
                        val url = "${addon.baseUrl}/meta/${type.apiValue}/${encodeSeg(id)}.json"
                        val raw = runCatching { getText(url) }.getOrNull().orEmpty()
                        if (raw.isNotBlank()) AddonJsonParser.parseMeta(raw, addon.manifest.name) else null
                    }
                }.awaitAll().firstOrNull { it != null }
            }
        }
        return found
    }

    private suspend fun fetchCinemetaMeta(type: MediaType, imdbId: String): MediaDetails? {
        val url = "${Constants.PUBLIC_CINEMETA_BASE_URL}/meta/${type.apiValue}/${encodeSeg(imdbId)}.json"
        val raw = runCatching { getText(url) }.getOrNull().orEmpty()
        return if (raw.isNotBlank()) AddonJsonParser.parseMeta(raw, "Cinemeta") else null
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

    override fun invalidateStreamCache() {
        streamCache.clear()
    }

    override fun observeStreamsProgressive(
        type: MediaType,
        id: String,
        forceRefresh: Boolean,
        mediaHint: com.aritraflix.app.domain.model.StreamMediaHint?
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

        val effectiveHint = mediaHint ?: metaCache["${type.apiValue}:${id.substringBefore(':')}"]?.details?.let { m ->
            val parts = id.split(':')
            val s = if (type == MediaType.SERIES && parts.size >= 3) parts[parts.size - 2].toIntOrNull() else null
            val e = if (type == MediaType.SERIES && parts.size >= 3) parts.last().toIntOrNull() else null
            com.aritraflix.app.domain.model.StreamMediaHint(
                title = m.title,
                year = m.year,
                seasonNumber = s,
                episodeNumber = e,
                imdbId = m.imdbId
            )
        }

        val activeCs3 = if (effectiveHint != null && effectiveHint.title.isNotBlank()) {
            runCatching { cloudstreamRepository.getActiveProviders() }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val activeCs3NamesLower = activeCs3.map { it.providerName.lowercase() }.toSet()
        val activeNetMirror = if (effectiveHint != null && effectiveHint.title.isNotBlank()) {
            netMirrorPreferences.getEnabledProvidersNow().filter { nm ->
                // Avoid duplicate rows if the user also has the identical NetMirror CS3 plugin enabled
                nm.displayName.lowercase() !in activeCs3NamesLower &&
                    !(nm == com.aritraflix.app.engine.netmirror.NetMirrorProviderType.DISNEY_PLUS &&
                        "disney plus" in activeCs3NamesLower)
            }
        } else {
            emptyList()
        }

        if (enabled.isEmpty() && activeCs3.isEmpty() && activeNetMirror.isEmpty()) {
            send(StreamSearchProgress(isAnyLoading = false))
            return@channelFlow
        }

        val mutex = Mutex()
        val streamsBySource = LinkedHashMap<Int, List<StreamSource>>()
        val statusBySource = ArrayList<AddonStreamStatus>()
        enabled.forEach {
            statusBySource.add(AddonStreamStatus(addonName = it.manifest.name, isLoading = true))
        }
        activeCs3.forEach {
            statusBySource.add(AddonStreamStatus(addonName = "${it.providerName} (CS3)", isLoading = true))
        }
        activeNetMirror.forEach {
            statusBySource.add(AddonStreamStatus(addonName = "${it.displayName} (NetMirror)", isLoading = true))
        }

        send(StreamSearchProgress(streams = emptyList(), statuses = statusBySource.toList(), isAnyLoading = true))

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
                        streamsBySource[idx] = parsed
                        statusBySource[idx] = AddonStreamStatus(
                            addonName = addon.manifest.name,
                            isLoading = false,
                            streamCount = parsed.size,
                            errorMessage = err
                        )
                        val merged = streamsBySource.entries.sortedBy { it.key }.flatMap { it.value }
                        val statusesCopy = statusBySource.toList()
                        StreamSearchProgress(
                            streams = merged,
                            statuses = statusesCopy,
                            isAnyLoading = statusesCopy.any { it.isLoading }
                        )
                    }
                    send(snapshot)
                }
            }

            if (effectiveHint != null) {
                val cs3BaseIdx = enabled.size
                activeCs3.forEachIndexed { offset, provider ->
                    val idx = cs3BaseIdx + offset
                    launch {
                        val displayName = "${provider.providerName} (CS3)"
                        val result = runCatching {
                            cloudstreamRepository.fetchStreamsFromProvider(provider, type, effectiveHint)
                        }
                        val parsed = result.getOrDefault(emptyList())
                        val err = result.exceptionOrNull()?.message

                        val snapshot = mutex.withLock {
                            streamsBySource[idx] = parsed
                            statusBySource[idx] = AddonStreamStatus(
                                addonName = displayName,
                                isLoading = false,
                                streamCount = parsed.size,
                                errorMessage = err
                            )
                            val merged = streamsBySource.entries.sortedBy { it.key }.flatMap { it.value }
                            val statusesCopy = statusBySource.toList()
                            StreamSearchProgress(
                                streams = merged,
                                statuses = statusesCopy,
                                isAnyLoading = statusesCopy.any { it.isLoading }
                            )
                        }
                        send(snapshot)
                    }
                }

                val nmBaseIdx = enabled.size + activeCs3.size
                activeNetMirror.forEachIndexed { offset, provider ->
                    val idx = nmBaseIdx + offset
                    launch {
                        val displayName = "${provider.displayName} (NetMirror)"
                        val result = runCatching {
                            netMirrorClient.fetchStreams(provider, type, effectiveHint)
                        }
                        val parsed = result.getOrDefault(emptyList())
                        val err = result.exceptionOrNull()?.message

                        val snapshot = mutex.withLock {
                            streamsBySource[idx] = parsed
                            statusBySource[idx] = AddonStreamStatus(
                                addonName = displayName,
                                isLoading = false,
                                streamCount = parsed.size,
                                errorMessage = err
                            )
                            val merged = streamsBySource.entries.sortedBy { it.key }.flatMap { it.value }
                            val statusesCopy = statusBySource.toList()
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
        }

        val finalEntry = mutex.withLock {
            CachedStreamEntry(
                streams = streamsBySource.entries.sortedBy { it.key }.flatMap { it.value },
                statuses = statusBySource.toList(),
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
