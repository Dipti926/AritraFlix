package com.aritraflix.app.data.repository

import com.aritraflix.app.data.local.CloudstreamDao
import com.aritraflix.app.data.local.CloudstreamPluginEntity
import com.aritraflix.app.data.local.CloudstreamRepoEntity
import com.aritraflix.app.data.remote.CloudstreamJsonParser
import com.aritraflix.app.data.remote.ParsedCloudstreamPlugin
import com.aritraflix.app.domain.model.CloudstreamPluginConfig
import com.aritraflix.app.domain.model.CloudstreamProviderConfig
import com.aritraflix.app.domain.model.CloudstreamRepoConfig
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.StreamMediaHint
import com.aritraflix.app.domain.model.StreamSource
import com.aritraflix.app.engine.cloudstream.CloudstreamPluginHost
import com.lagradost.cloudstream3.MainAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

data class ActiveCloudstreamProvider(
    val pluginId: String,
    val pluginName: String,
    val providerName: String,
    val api: MainAPI
)

/**
 * Manages Cloudstream3 repositories, `.cs3` plugin installs/updates, and granular per-plugin &
 * per-provider enable/disable toggles persisted in Room.
 */
@Singleton
class CloudstreamRepository @Inject constructor(
    private val dao: CloudstreamDao,
    private val okHttpClient: OkHttpClient,
    private val pluginHost: CloudstreamPluginHost,
    private val json: Json
) {
    fun observeRepos(): Flow<List<CloudstreamRepoConfig>> = combine(
        dao.observeRepos(),
        dao.observeAllPlugins()
    ) { repos, plugins ->
        val byRepo = plugins.groupBy { it.repoUrl }
        repos.map { repo ->
            val pluginModels = byRepo[repo.repoUrl].orEmpty().map { it.toDomain() }
            CloudstreamRepoConfig(
                repoUrl = repo.repoUrl,
                name = repo.name,
                description = repo.description,
                iconUrl = repo.iconUrl,
                pluginLists = decodeStringList(repo.pluginListsJson),
                isEnabled = repo.isEnabled,
                sortOrder = repo.sortOrder,
                plugins = pluginModels
            )
        }
    }

    /**
     * Installs or refreshes a Cloudstream repository manifest URL (`repo.json`, `Netflix.json`),
     * a direct `plugins.json` list URL, or a direct `.cs3` plugin URL.
     * Passing [prefetchedBody] avoids a redundant network round-trip (faster & more battery friendly).
     */
    suspend fun addOrRefreshRepo(
        rawUrl: String,
        prefetchedBody: String? = null
    ): Result<CloudstreamRepoConfig> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = CloudstreamJsonParser.normalizeInputUrl(rawUrl)
            require(cleanUrl.startsWith("https://", true) || cleanUrl.startsWith("http://", true)) {
                "Only HTTP/HTTPS Cloudstream repository URLs are supported."
            }

            if (CloudstreamJsonParser.isDirectCs3Url(cleanUrl)) {
                val baseName = cleanUrl.substringAfterLast('/').substringBefore('?').removeSuffix(".cs3")
                    .ifBlank { "Cloudstream Plugin" }
                val single = ParsedCloudstreamPlugin(
                    internalName = baseName,
                    name = baseName,
                    description = "Direct Cloudstream plugin",
                    url = cleanUrl,
                    iconUrl = null,
                    authors = emptyList(),
                    tvTypes = listOf("Movie", "TvSeries"),
                    language = "en",
                    version = 1,
                    status = 1,
                    fileSize = 0L,
                    fileHash = ""
                )
                return@runCatching persistRepoAndPlugins(
                    repoUrl = cleanUrl,
                    name = baseName,
                    description = "Single .cs3 plugin",
                    iconUrl = null,
                    pluginLists = emptyList(),
                    parsedPlugins = listOf(single),
                    autoEnableIfSmall = true
                )
            }

            val body = prefetchedBody ?: fetchText(cleanUrl)
            val fallbackName = cleanUrl.substringAfterLast('/').substringBefore('.').ifBlank { "Cloudstream Repo" }

            when {
                CloudstreamJsonParser.looksLikeRepoManifest(body) -> {
                    val repoMeta = CloudstreamJsonParser.parseRepoManifest(body, fallbackName, baseUrl = cleanUrl)
                    val fetchedLists = coroutineScope {
                        repoMeta.pluginLists.map { listUrl ->
                            async {
                                runCatching { fetchText(listUrl) }
                                    .getOrNull()
                                    ?.let { CloudstreamJsonParser.parsePluginList(it, baseUrl = listUrl) }
                                    .orEmpty()
                            }
                        }.awaitAll().flatten()
                    }
                    val combined = (repoMeta.inlinePlugins + fetchedLists).distinctBy { it.internalName }
                    if (combined.isEmpty()) {
                        error("Repository '${repoMeta.name}' loaded, but contained no valid .cs3 plugins.")
                    }
                    persistRepoAndPlugins(
                        repoUrl = cleanUrl,
                        name = repoMeta.name,
                        description = repoMeta.description,
                        iconUrl = repoMeta.iconUrl,
                        pluginLists = repoMeta.pluginLists,
                        parsedPlugins = combined,
                        autoEnableIfSmall = combined.size <= 3
                    )
                }
                CloudstreamJsonParser.looksLikePluginList(body) -> {
                    val parsed = CloudstreamJsonParser.parsePluginList(body, baseUrl = cleanUrl)
                    if (parsed.isEmpty()) error("No valid .cs3 plugins found in plugin list.")
                    persistRepoAndPlugins(
                        repoUrl = cleanUrl,
                        name = fallbackName,
                        description = "Cloudstream plugin list",
                        iconUrl = null,
                        pluginLists = listOf(cleanUrl),
                        parsedPlugins = parsed,
                        autoEnableIfSmall = parsed.size <= 3
                    )
                }
                else -> error("URL does not look like a Cloudstream repository manifest or plugins.json list.")
            }
        }
    }

    suspend fun setRepoEnabled(repoUrl: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        dao.setRepoEnabled(repoUrl, enabled)
    }

    suspend fun removeRepo(repoUrl: String) = withContext(Dispatchers.IO) {
        dao.getPluginsForRepo(repoUrl).forEach { plugin ->
            pluginHost.unloadPlugin(plugin.pluginId, plugin.localPath)
        }
        dao.deletePluginsForRepo(repoUrl)
        dao.deleteRepo(repoUrl)
    }

    /**
     * Toggles a specific plugin inside a repository. When enabled for the first time,
     * automatically downloads the `.cs3` archive, verifies integrity, and discovers every
     * embedded `MainAPI` provider so the user can toggle individual providers immediately!
     */
    suspend fun setPluginEnabled(pluginId: String, enabled: Boolean): Result<CloudstreamPluginConfig> =
        withContext(Dispatchers.IO) {
            runCatching {
                val entity = dao.getPlugin(pluginId) ?: error("Plugin not found.")
                val current = entity.toDomain()
                if (!enabled) {
                    val updated = entity.copy(isEnabled = false, updatedAtMs = System.currentTimeMillis())
                    dao.upsertPlugin(updated)
                    return@runCatching updated.toDomain()
                }

                // Download & discover providers if not yet installed or no provider metadata cached
                if (!current.isInstalled || current.localPath.isNullOrBlank() || current.providers.isEmpty()) {
                    val (file, providers) = pluginHost.installAndDiscover(current).getOrThrow()
                    val updated = entity.copy(
                        isInstalled = true,
                        isEnabled = true,
                        localPath = file.absolutePath,
                        providersJson = json.encodeToString(providers),
                        updatedAtMs = System.currentTimeMillis()
                    )
                    dao.upsertPlugin(updated)
                    updated.toDomain()
                } else {
                    val updated = entity.copy(isEnabled = true, updatedAtMs = System.currentTimeMillis())
                    dao.upsertPlugin(updated)
                    updated.toDomain()
                }
            }
        }

    /** Individually toggles a single `MainAPI` provider inside a multi-provider plugin. */
    suspend fun setProviderEnabled(pluginId: String, providerClassName: String, enabled: Boolean) =
        withContext(Dispatchers.IO) {
            val entity = dao.getPlugin(pluginId) ?: return@withContext
            val providers = decodeProviders(entity.providersJson)
            val updatedList = providers.map { p ->
                if (p.className == providerClassName) p.copy(isEnabled = enabled) else p
            }
            val anyProviderEnabled = updatedList.any { it.isEnabled }
            dao.upsertPlugin(
                entity.copy(
                    providersJson = json.encodeToString(updatedList),
                    isEnabled = if (enabled) true else (entity.isEnabled && anyProviderEnabled),
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        }

    suspend fun setAllProvidersEnabledInPlugin(pluginId: String, enabled: Boolean) =
        withContext(Dispatchers.IO) {
            val entity = dao.getPlugin(pluginId) ?: return@withContext
            val providers = decodeProviders(entity.providersJson).map { it.copy(isEnabled = enabled) }
            dao.upsertPlugin(
                entity.copy(
                    providersJson = json.encodeToString(providers),
                    isEnabled = enabled,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        }

    suspend fun setAllPluginsEnabledInRepo(repoUrl: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        if (!enabled) {
            dao.setAllPluginsEnabledInRepo(repoUrl, false)
            return@withContext
        }
        val plugins = dao.getPluginsForRepo(repoUrl)
        // Enable already-installed plugins immediately; download un-installed ones only in reasonable batches
        val targets = plugins.take(25)
        targets.forEach { entity ->
            runCatching { setPluginEnabled(entity.pluginId, true) }
        }
    }

    /** Returns every currently enabled `MainAPI` provider from enabled repos and enabled plugins. */
    suspend fun getActiveProviders(): List<ActiveCloudstreamProvider> = withContext(Dispatchers.IO) {
        val enabledRepoUrls = dao.getRepos().filter { it.isEnabled }.map { it.repoUrl }.toSet()
        if (enabledRepoUrls.isEmpty()) return@withContext emptyList()

        val enabledPlugins = dao.getEnabledPlugins()
            .filter { it.repoUrl in enabledRepoUrls }
            .map { it.toDomain() }

        val active = ArrayList<ActiveCloudstreamProvider>()
        for (plugin in enabledPlugins) {
            val apis = pluginHost.getLoadedApis(plugin).getOrNull().orEmpty()
            if (apis.isEmpty()) continue

            // Persist discovered providers lazily if missing
            if (plugin.providers.isEmpty()) {
                val discovered = apis.map { api ->
                    CloudstreamProviderConfig(
                        className = api.javaClass.name,
                        name = api.name.ifBlank { api.javaClass.simpleName },
                        lang = api.lang.ifBlank { plugin.language.ifBlank { "en" } },
                        supportedTypes = api.supportedTypes.map { it.name },
                        isEnabled = true
                    )
                }
                dao.getPlugin(plugin.pluginId)?.let { entity ->
                    dao.upsertPlugin(entity.copy(providersJson = json.encodeToString(discovered)))
                }
            }

            val toggleMap = plugin.providers.associate { it.className to it.isEnabled }
            apis.forEach { api ->
                val isProviderEnabled = toggleMap[api.javaClass.name] ?: true
                if (isProviderEnabled) {
                    active.add(
                        ActiveCloudstreamProvider(
                            pluginId = plugin.pluginId,
                            pluginName = plugin.name,
                            providerName = api.name.ifBlank { plugin.name },
                            api = api
                        )
                    )
                }
            }
        }
        active
    }

    suspend fun fetchStreamsFromProvider(
        provider: ActiveCloudstreamProvider,
        type: MediaType,
        hint: StreamMediaHint
    ): List<StreamSource> = pluginHost.fetchStreamsFromProvider(provider.api, type, hint)

    private suspend fun persistRepoAndPlugins(
        repoUrl: String,
        name: String,
        description: String,
        iconUrl: String?,
        pluginLists: List<String>,
        parsedPlugins: List<ParsedCloudstreamPlugin>,
        autoEnableIfSmall: Boolean
    ): CloudstreamRepoConfig {
        val existingRepos = dao.getRepos()
        val existingRepo = existingRepos.firstOrNull { it.repoUrl == repoUrl }
        val sortOrder = existingRepo?.sortOrder ?: ((existingRepos.maxOfOrNull { it.sortOrder } ?: -1) + 1)

        val repoEntity = CloudstreamRepoEntity(
            repoUrl = repoUrl,
            name = name,
            description = description,
            iconUrl = iconUrl,
            pluginListsJson = json.encodeToString(pluginLists),
            isEnabled = existingRepo?.isEnabled ?: true,
            sortOrder = sortOrder,
            updatedAtMs = System.currentTimeMillis()
        )
        dao.upsertRepo(repoEntity)

        val existingPluginsById = dao.getPluginsForRepo(repoUrl).associateBy { it.pluginId }
        val newEntities = parsedPlugins.map { p ->
            val pluginId = "$repoUrl::${p.internalName}"
            val prev = existingPluginsById[pluginId]
            val versionChanged = prev != null && prev.version != p.version
            CloudstreamPluginEntity(
                pluginId = pluginId,
                repoUrl = repoUrl,
                internalName = p.internalName,
                name = p.name,
                description = p.description,
                pluginUrl = p.url,
                iconUrl = p.iconUrl,
                authorsCsv = p.authors.joinToString(", "),
                tvTypesCsv = p.tvTypes.joinToString(", "),
                language = p.language,
                version = p.version,
                status = p.status,
                fileSize = p.fileSize,
                fileHash = p.fileHash,
                isInstalled = if (versionChanged) false else (prev?.isInstalled ?: false),
                isEnabled = prev?.isEnabled ?: false,
                localPath = if (versionChanged) null else prev?.localPath,
                providersJson = prev?.providersJson ?: "[]",
                updatedAtMs = System.currentTimeMillis()
            )
        }
        dao.upsertPlugins(newEntities)

        // For small repos (1-3 plugins), auto-install & discover their providers right away
        // so the user immediately sees individual provider toggles!
        val finalEntities = if (autoEnableIfSmall && existingRepo == null) {
            newEntities.map { entity ->
                val result = runCatching { pluginHost.installAndDiscover(entity.toDomain()).getOrThrow() }.getOrNull()
                if (result != null) {
                    val (file, providers) = result
                    val updated = entity.copy(
                        isInstalled = true,
                        isEnabled = true,
                        localPath = file.absolutePath,
                        providersJson = json.encodeToString(providers),
                        updatedAtMs = System.currentTimeMillis()
                    )
                    dao.upsertPlugin(updated)
                    updated
                } else entity
            }
        } else {
            newEntities
        }

        return CloudstreamRepoConfig(
            repoUrl = repoEntity.repoUrl,
            name = repoEntity.name,
            description = repoEntity.description,
            iconUrl = repoEntity.iconUrl,
            pluginLists = pluginLists,
            isEnabled = repoEntity.isEnabled,
            sortOrder = repoEntity.sortOrder,
            plugins = finalEntities.map { it.toDomain() }
        )
    }

    private fun fetchText(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "AritraFlix-CloudstreamHost/1.0")
            .build()
        okHttpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("HTTP ${res.code} fetching $url")
            return res.body?.string().orEmpty()
        }
    }

    private fun CloudstreamPluginEntity.toDomain(): CloudstreamPluginConfig = CloudstreamPluginConfig(
        pluginId = pluginId,
        repoUrl = repoUrl,
        internalName = internalName,
        name = name,
        description = description,
        pluginUrl = pluginUrl,
        iconUrl = iconUrl,
        authors = authorsCsv.split(',').map { it.trim() }.filter { it.isNotBlank() },
        tvTypes = tvTypesCsv.split(',').map { it.trim() }.filter { it.isNotBlank() },
        language = language,
        version = version,
        status = status,
        fileSize = fileSize,
        fileHash = fileHash,
        isInstalled = isInstalled,
        isEnabled = isEnabled,
        localPath = localPath,
        providers = decodeProviders(providersJson)
    )

    private fun decodeProviders(raw: String): List<CloudstreamProviderConfig> =
        runCatching { json.decodeFromString<List<CloudstreamProviderConfig>>(raw) }.getOrDefault(emptyList())

    private fun decodeStringList(raw: String): List<String> =
        runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
}
