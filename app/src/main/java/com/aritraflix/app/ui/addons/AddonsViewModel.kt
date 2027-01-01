package com.aritraflix.app.ui.addons

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aritraflix.app.data.remote.CloudstreamJsonParser
import com.aritraflix.app.data.remote.GithubSourceUrls
import com.aritraflix.app.data.repository.CloudstreamRepository
import com.aritraflix.app.domain.model.AddonConfig
import com.aritraflix.app.domain.model.CloudstreamRepoConfig
import com.aritraflix.app.domain.repository.AddonRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject

data class AddonsUiState(
    val inputUrl: String = "",
    val isInstalling: Boolean = false,
    val statusMessage: String? = null,
    val isError: Boolean = false,
    val expandedRepoUrls: Set<String> = emptySet(),
    val expandedPluginIds: Set<String> = emptySet(),
    val busyPluginIds: Set<String> = emptySet(),
    val refreshingRepoUrls: Set<String> = emptySet(),
    val repoSearchQueries: Map<String, String> = emptyMap(),
    val pluginErrors: Map<String, String> = emptyMap()
)

@HiltViewModel
class AddonsViewModel @Inject constructor(
    private val addonRepository: AddonRepository,
    private val cloudstreamRepository: CloudstreamRepository,
    private val okHttpClient: OkHttpClient
) : ViewModel() {

    val addons: StateFlow<List<AddonConfig>> = addonRepository.observeAddons()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val cloudstreamRepos: StateFlow<List<CloudstreamRepoConfig>> = cloudstreamRepository.observeRepos()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _uiState = MutableStateFlow(AddonsUiState())
    val uiState: StateFlow<AddonsUiState> = _uiState.asStateFlow()

    fun onInputChanged(url: String) {
        _uiState.value = _uiState.value.copy(inputUrl = url, statusMessage = null, isError = false)
    }

    /**
     * Universal single-fetch installer accepting:
     * - Stremio / Nuvio HTTP add-on manifests (`manifest.json`, `stremio://`, or base URL)
     * - Cloudstream3 repositories (`cloudstreamrepo://`, `repo.json`), `plugins.json`, or direct `.cs3` URLs
     * - GitHub `/blob/` links (auto-converted to `raw.githubusercontent.com`)
     * - Multi-add-on JSON bundles (`{"addons": [...]}`)
     */
    fun addSource() {
        val rawInput = _uiState.value.inputUrl.trim()
        if (rawInput.isBlank()) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isInstalling = true, statusMessage = null, isError = false)

            val typed = CloudstreamJsonParser.normalizeInputUrl(rawInput)
            // A GitHub repository page stands for the manifest inside it.
            val github = GithubSourceUrls.candidates(typed)
            val normalized = if (github.isEmpty()) {
                typed
            } else {
                withContext(Dispatchers.IO) { github.firstOrNull { fetchText(it) != null } } ?: github.first()
            }
            if (rawInput.startsWith("cloudstreamrepo://", true) ||
                CloudstreamJsonParser.isDirectCs3Url(normalized)
            ) {
                installCloudstreamRepo(normalized, prefetchedBody = null)
                return@launch
            }

            if (rawInput.startsWith("stremio://", true) ||
                normalized.substringBefore('?').endsWith("manifest.json", true)
            ) {
                installStremioAddon(normalized)
                return@launch
            }

            // Single-fetch peek to avoid redundant radio wakeups / double downloads
            val fetchedBody = withContext(Dispatchers.IO) {
                if (!normalized.startsWith("https://", true) && !normalized.startsWith("http://", true)) {
                    return@withContext null
                }
                fetchText(normalized)
            }

            if (fetchedBody != null) {
                when {
                    CloudstreamJsonParser.looksLikeRepoManifest(fetchedBody) ||
                        CloudstreamJsonParser.looksLikePluginList(fetchedBody) -> {
                        installCloudstreamRepo(normalized, prefetchedBody = fetchedBody)
                        return@launch
                    }
                    CloudstreamJsonParser.looksLikeStremioManifest(fetchedBody) -> {
                        installStremioAddon(normalized)
                        return@launch
                    }
                    else -> {
                        val bundleUrls = CloudstreamJsonParser.extractAddonBundleUrls(fetchedBody, baseUrl = normalized)
                        if (bundleUrls.isNotEmpty()) {
                            installAddonBundle(bundleUrls)
                            return@launch
                        }
                    }
                }
            }

            // Fallback: try as Stremio/Nuvio base URL (appends /manifest.json)
            installStremioAddon(normalized)
        }
    }

    private fun fetchText(url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "AritraFlix-AddonClient/1.0")
            .build()
        okHttpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) null else res.body?.string()
        }
    }.getOrNull()

    private suspend fun installCloudstreamRepo(url: String, prefetchedBody: String?) {
        cloudstreamRepository.addOrRefreshRepo(url, prefetchedBody = prefetchedBody)
            .onSuccess { repo ->
                addonRepository.invalidateStreamCache()
                val expanded = _uiState.value.expandedRepoUrls + repo.repoUrl
                val expandedPlugins = _uiState.value.expandedPluginIds +
                    repo.plugins.filter { it.providers.size > 1 }.map { it.pluginId }
                _uiState.value = _uiState.value.copy(
                    inputUrl = "",
                    isInstalling = false,
                    isError = false,
                    expandedRepoUrls = expanded,
                    expandedPluginIds = expandedPlugins,
                    statusMessage = "Added repository \"${repo.name}\" (${repo.plugins.size} plugin${if (repo.plugins.size == 1) "" else "s"}, ${repo.enabledProvidersCount} active provider${if (repo.enabledProvidersCount == 1) "" else "s"})."
                )
            }
            .onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isInstalling = false,
                    isError = true,
                    statusMessage = err.message ?: "Failed to add Cloudstream repository."
                )
            }
    }

    private suspend fun installStremioAddon(url: String) {
        addonRepository.addAddon(url)
            .onSuccess { added ->
                _uiState.value = _uiState.value.copy(
                    inputUrl = "",
                    isInstalling = false,
                    isError = false,
                    statusMessage = "Installed ${added.manifest.name} (${added.manifest.version})"
                )
            }
            .onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isInstalling = false,
                    isError = true,
                    statusMessage = err.message ?: "Failed to install add-on manifest or repository."
                )
            }
    }

    private suspend fun installAddonBundle(urls: List<String>) {
        val results = withContext(Dispatchers.IO) {
            coroutineScope {
                urls.take(25).map { u ->
                    async { addonRepository.addAddon(u) }
                }.awaitAll()
            }
        }
        val installed = results.count { it.isSuccess }
        if (installed > 0) {
            _uiState.value = _uiState.value.copy(
                inputUrl = "",
                isInstalling = false,
                isError = false,
                statusMessage = "Installed $installed/${urls.take(25).size} add-ons from repository bundle."
            )
        } else {
            _uiState.value = _uiState.value.copy(
                isInstalling = false,
                isError = true,
                statusMessage = "Could not install any add-ons from the provided bundle."
            )
        }
    }

    // --- Stremio / Nuvio add-on actions ---
    fun toggleEnabled(url: String, enabled: Boolean) {
        viewModelScope.launch { addonRepository.setAddonEnabled(url, enabled) }
    }

    fun moveUp(url: String) {
        viewModelScope.launch { addonRepository.moveAddon(url, -1) }
    }

    fun moveDown(url: String) {
        viewModelScope.launch { addonRepository.moveAddon(url, +1) }
    }

    fun remove(url: String) {
        viewModelScope.launch { addonRepository.removeAddon(url) }
    }

    // --- Cloudstream repo / plugin / provider actions ---
    fun toggleRepoExpanded(repoUrl: String) {
        val cur = _uiState.value.expandedRepoUrls
        _uiState.value = _uiState.value.copy(
            expandedRepoUrls = if (repoUrl in cur) cur - repoUrl else cur + repoUrl
        )
    }

    fun togglePluginExpanded(pluginId: String) {
        val cur = _uiState.value.expandedPluginIds
        _uiState.value = _uiState.value.copy(
            expandedPluginIds = if (pluginId in cur) cur - pluginId else cur + pluginId
        )
    }

    fun onRepoSearchChanged(repoUrl: String, query: String) {
        val updated = _uiState.value.repoSearchQueries.toMutableMap().apply {
            if (query.isEmpty()) remove(repoUrl) else put(repoUrl, query)
        }
        _uiState.value = _uiState.value.copy(repoSearchQueries = updated)
    }

    fun toggleRepoEnabled(repoUrl: String, enabled: Boolean) {
        viewModelScope.launch {
            cloudstreamRepository.setRepoEnabled(repoUrl, enabled)
            addonRepository.invalidateStreamCache()
        }
    }

    fun refreshRepo(repoUrl: String) {
        if (repoUrl in _uiState.value.refreshingRepoUrls) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                refreshingRepoUrls = _uiState.value.refreshingRepoUrls + repoUrl,
                statusMessage = null,
                isError = false
            )
            cloudstreamRepository.addOrRefreshRepo(repoUrl)
                .onSuccess { repo ->
                    addonRepository.invalidateStreamCache()
                    _uiState.value = _uiState.value.copy(
                        refreshingRepoUrls = _uiState.value.refreshingRepoUrls - repoUrl,
                        statusMessage = "Refreshed \"${repo.name}\" (${repo.plugins.size} plugins).",
                        isError = false
                    )
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        refreshingRepoUrls = _uiState.value.refreshingRepoUrls - repoUrl,
                        statusMessage = err.message ?: "Failed to refresh repository.",
                        isError = true
                    )
                }
        }
    }

    fun removeRepo(repoUrl: String) {
        viewModelScope.launch {
            cloudstreamRepository.removeRepo(repoUrl)
            addonRepository.invalidateStreamCache()
            val prefix = "$repoUrl::"
            _uiState.value = _uiState.value.copy(
                expandedRepoUrls = _uiState.value.expandedRepoUrls - repoUrl,
                expandedPluginIds = _uiState.value.expandedPluginIds.filterNot { it.startsWith(prefix) }.toSet(),
                pluginErrors = _uiState.value.pluginErrors.filterKeys { !it.startsWith(prefix) },
                statusMessage = "Removed repository and deleted cached plugins.",
                isError = false
            )
        }
    }

    fun togglePluginEnabled(pluginId: String, enabled: Boolean) {
        if (pluginId in _uiState.value.busyPluginIds) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                busyPluginIds = _uiState.value.busyPluginIds + pluginId,
                pluginErrors = _uiState.value.pluginErrors - pluginId,
                statusMessage = null,
                isError = false
            )
            cloudstreamRepository.setPluginEnabled(pluginId, enabled)
                .onSuccess { updated ->
                    addonRepository.invalidateStreamCache()
                    val expandedPlugins = if (enabled && updated.providers.size > 1) {
                        _uiState.value.expandedPluginIds + pluginId
                    } else {
                        _uiState.value.expandedPluginIds
                    }
                    _uiState.value = _uiState.value.copy(
                        busyPluginIds = _uiState.value.busyPluginIds - pluginId,
                        expandedPluginIds = expandedPlugins,
                        pluginErrors = _uiState.value.pluginErrors - pluginId,
                        statusMessage = if (enabled) {
                            val count = updated.providers.size.coerceAtLeast(1)
                            "Enabled ${updated.name} ($count provider${if (count == 1) "" else "s"} ready)."
                        } else {
                            "Disabled ${updated.name}."
                        },
                        isError = false
                    )
                }
                .onFailure { err ->
                    val message = err.message ?: "Could not load Cloudstream plugin."
                    _uiState.value = _uiState.value.copy(
                        busyPluginIds = _uiState.value.busyPluginIds - pluginId,
                        pluginErrors = _uiState.value.pluginErrors + (pluginId to message),
                        statusMessage = message,
                        isError = true
                    )
                }
        }
    }

    fun toggleProviderEnabled(pluginId: String, providerClassName: String, enabled: Boolean) {
        viewModelScope.launch {
            cloudstreamRepository.setProviderEnabled(pluginId, providerClassName, enabled)
            addonRepository.invalidateStreamCache()
        }
    }

    fun setAllProvidersInPlugin(pluginId: String, enabled: Boolean) {
        viewModelScope.launch {
            cloudstreamRepository.setAllProvidersEnabledInPlugin(pluginId, enabled)
            addonRepository.invalidateStreamCache()
        }
    }

    fun setAllPluginsInRepo(repoUrl: String, enabled: Boolean) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                refreshingRepoUrls = _uiState.value.refreshingRepoUrls + repoUrl
            )
            cloudstreamRepository.setAllPluginsEnabledInRepo(repoUrl, enabled)
            addonRepository.invalidateStreamCache()
            _uiState.value = _uiState.value.copy(
                refreshingRepoUrls = _uiState.value.refreshingRepoUrls - repoUrl,
                statusMessage = if (enabled) "Enabled repository plugins (up to 25 installed at once)." else "Disabled all plugins in repository.",
                isError = false
            )
        }
    }
}
