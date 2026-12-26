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
import com.aritraflix.app.domain.model.CatalogItem
import com.aritraflix.app.domain.model.CatalogRow
import com.aritraflix.app.domain.model.MediaDetails
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.StreamSource
import com.aritraflix.app.domain.model.SubtitleTrack
import com.aritraflix.app.domain.repository.AddonRepository
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton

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

    override fun observeAddons(): Flow<List<AddonConfig>> =
        addonDao.observeAll().map { entities -> entities.mapNotNull { it.toDomainOrNull() } }

    override suspend fun getCachedHomeCatalogRows(): List<CatalogRow> =
        homeCatalogCache.load()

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
    }

    override suspend fun setAddonEnabled(manifestUrl: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        addonDao.setEnabled(manifestUrl, enabled)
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
        ensureDefaultAddonSeeded()
        val enabled = addonDao.getAll()
            .filter { it.isEnabled }
            .mapNotNull { it.toDomainOrNull() }
            .filter { it.manifest.supportsCatalog }

        // Refresh placeholder default manifest if it had no catalogs cached yet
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

        val rows = coroutineScope {
            hydrated.flatMap { addon ->
                addon.manifest.catalogs.take(10).map { cat ->
                    async {
                        val url = "${addon.baseUrl}/catalog/${encodeSeg(cat.type)}/${encodeSeg(cat.id)}.json"
                        val raw = runCatching { getText(url) }.getOrNull().orEmpty()
                        if (raw.isBlank()) return@async null
                        val items = AddonJsonParser.parseCatalog(raw, addon.manifestUrl)
                        if (items.isEmpty()) return@async null
                        CatalogRow(
                            id = "${addon.manifest.id}:${cat.type}:${cat.id}",
                            title = if (cat.name.isNotBlank()) cat.name else "${addon.manifest.name} · ${cat.type}",
                            addonName = addon.manifest.name,
                            addonManifestUrl = addon.manifestUrl,
                            mediaType = MediaType.fromApi(cat.type),
                            catalogId = cat.id,
                            items = items
                        )
                    }
                }
            }.awaitAll().filterNotNull()
        }
        if (rows.isNotEmpty()) {
            homeCatalogCache.save(rows)
        }
        rows
    }

    override suspend fun searchCatalogs(query: String): List<CatalogItem> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) return@withContext emptyList()
        val encoded = URLEncoder.encode(clean, StandardCharsets.UTF_8.name()).replace("+", "%20")
        val enabled = addonDao.getAll()
            .filter { it.isEnabled }
            .mapNotNull { it.toDomainOrNull() }
            .filter { it.manifest.supportsCatalog }

        coroutineScope {
            enabled.flatMap { addon ->
                val searchable = addon.manifest.catalogs.filter { it.supportsSearch }
                val targets = searchable.ifEmpty { addon.manifest.catalogs.take(2) }
                targets.map { cat ->
                    async {
                        val url = "${addon.baseUrl}/catalog/${encodeSeg(cat.type)}/${encodeSeg(cat.id)}/search=$encoded.json"
                        val raw = runCatching { getText(url) }.getOrNull().orEmpty()
                        if (raw.isBlank()) emptyList() else AddonJsonParser.parseCatalog(raw, addon.manifestUrl)
                    }
                }
            }.awaitAll().flatten().distinctBy { "${it.type.apiValue}:${it.id}" }
        }
    }

    override suspend fun fetchMeta(
        type: MediaType,
        id: String,
        preferredAddonUrl: String?
    ): MediaDetails? = withContext(Dispatchers.IO) {
        val enabled = addonDao.getAll()
            .filter { it.isEnabled }
            .mapNotNull { it.toDomainOrNull() }
            .filter { it.manifest.supportsMeta }

        val ordered = if (!preferredAddonUrl.isNullOrBlank()) {
            enabled.sortedByDescending { it.manifestUrl == preferredAddonUrl }
        } else enabled

        var baseDetails: MediaDetails? = null
        for (addon in ordered) {
            val url = "${addon.baseUrl}/meta/${type.apiValue}/${encodeSeg(id)}.json"
            val raw = runCatching { getText(url) }.getOrNull().orEmpty()
            val parsed = if (raw.isNotBlank()) AddonJsonParser.parseMeta(raw) else null
            if (parsed != null) {
                baseDetails = parsed
                break
            }
        }

        val details = baseDetails ?: return@withContext null
        enrichWithTmdbIfEnabled(details)
    }

    override suspend fun fetchStreams(type: MediaType, id: String): List<StreamSource> = withContext(Dispatchers.IO) {
        val enabled = addonDao.getAll()
            .filter { it.isEnabled }
            .mapNotNull { it.toDomainOrNull() }
            .filter { it.manifest.supportsStream }

        coroutineScope {
            enabled.map { addon ->
                async {
                    val url = "${addon.baseUrl}/stream/${type.apiValue}/${encodeSeg(id)}.json"
                    val raw = runCatching { getText(url) }.getOrNull().orEmpty()
                    if (raw.isBlank()) emptyList() else AddonJsonParser.parseStreams(raw, addon.manifest.name)
                }
            }.awaitAll().flatten()
        }
    }

    override suspend fun fetchSubtitles(type: MediaType, id: String): List<SubtitleTrack> = withContext(Dispatchers.IO) {
        val enabled = addonDao.getAll()
            .filter { it.isEnabled }
            .mapNotNull { it.toDomainOrNull() }
            .filter { it.manifest.supportsSubtitles }

        coroutineScope {
            enabled.map { addon ->
                async {
                    val url = "${addon.baseUrl}/subtitles/${type.apiValue}/${encodeSeg(id)}.json"
                    val raw = runCatching { getText(url) }.getOrNull().orEmpty()
                    if (raw.isBlank()) emptyList() else AddonJsonParser.parseSubtitles(raw, addon.manifest.name)
                }
            }.awaitAll().flatten().distinctBy { it.url }
        }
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
}
