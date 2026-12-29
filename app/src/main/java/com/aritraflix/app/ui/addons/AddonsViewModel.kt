package com.aritraflix.app.ui.addons

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aritraflix.app.data.remote.CloudstreamJsonParser
import com.aritraflix.app.data.repository.CloudstreamRepository
import com.aritraflix.app.domain.model.AddonConfig
import com.aritraflix.app.domain.model.CloudstreamRepoConfig
import com.aritraflix.app.domain.repository.AddonRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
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
    val repoSearchQueries: Map<String, String> = emptyMap()
)

@HiltViewModel
class AddonsViewModel @Inject constructor(
    private val addonRepository: AddonRepository,
    private val cloudstreamRepository: CloudstreamRepository,
    private val netMirrorPreferences: com.aritraflix.app.data.repository.NetMirrorPreferences,
    private val okHttpClient: OkHttpClient
) : ViewModel() {

    val addons: StateFlow<List<AddonConfig>> = addonRepository.observeAddons()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val cloudstreamRepos: StateFlow<List<CloudstreamRepoConfig>> = cloudstreamRepository.observeRepos()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val netMirrorSettings: StateFlow<com.aritraflix.app.data.repository.NetMirrorSettings> =
        netMirrorPreferences.state

    private val _uiState = MutableStateFlow(AddonsUiState())
    val uiState: StateFlow<AddonsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch { addonRepository.ensureDefaultAddonSeeded() }
    }

    fun toggleNetMirrorMaster(enabled: Boolean) {
        netMirrorPreferences.setMasterEnabled(enabled)
        addonRepository.invalidateStreamCache()
    }

    fun toggleNetMirrorProvider(provider: com.aritraflix.app.engine.netmirror.NetMirrorProviderType, enabled: Boolean) {
        netMirrorPreferences.setProviderEnabled(provider, enabled)
        addonRepository.invalidateStreamCache()
    }

    fun setAllNetMirrorProviders(enabled: Boolean) {
        netMirrorPreferences.setAllProvidersEnabled(enabled)
        addonRepository.invalidateStreamCache()
    }

    fun onInputChanged(url: String) {
        _uiState.value = _uiState.value.copy(inputUrl = url, statusMessage = null, isError = false)
    }

    fun addSource() {
        val url = _uiState.value.inputUrl.trim()
        if (url.isBlank()) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isInstalling = true, statusMessage = null, isError = false)

            // Auto-detect Cloudstream repo / plugins.json / .cs3 vs Stremio/Nuvio manifest.json
            val isCs3 = detectCloudstreamUrl(url)
            if (isCs3) {
                cloudstreamRepository.addOrRefreshRepo(url)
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
                            statusMessage = "Added Cloudstream repo \"${repo.name}\" (${repo.plugins.size} plugin${if (repo.plugins.size == 1) "" else "s"}, ${repo.enabledProvidersCount} active provider${if (repo.enabledProvidersCount == 1) "" else "s"})."
                        )
                    }
                    .onFailure { err ->
                        _uiState.value = _uiState.value.copy(
                            isInstalling = false,
                            isError = true,
                            statusMessage = err.message ?: "Failed to add Cloudstream repository."
                        )
                    }
            } else {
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
                            statusMessage = err.message ?: "Failed to install add-on manifest."
                        )
                    }
            }
        }
    }

    private suspend fun detectCloudstreamUrl(rawUrl: String): Boolean = withContext(Dispatchers.IO) {
        val clean = rawUrl.trim().substringBefore('#')
        if (CloudstreamJsonParser.isDirectCs3Url(clean)) return@withContext true
        if (clean.startsWith("stremio://", true)) return@withContext false
        if (clean.substringBefore('?').endsWith("manifest.json", true)) return@withContext false
        if (!clean.startsWith("https://", true) && !clean.startsWith("http://", true)) return@withContext false

        // Peek JSON payload to distinguish Cloudstream repo / plugins.json from Stremio manifest.json
        val raw = runCatching {
            val req = Request.Builder()
                .url(clean)
                .header("User-Agent", "AritraFlix-CloudstreamHost/1.0")
                .build()
            okHttpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@runCatching null
                res.body?.string()
            }
        }.getOrNull() ?: return@withContext false

        CloudstreamJsonParser.looksLikeRepoManifest(raw) || CloudstreamJsonParser.looksLikePluginList(raw)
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
            _uiState.value = _uiState.value.copy(
                expandedRepoUrls = _uiState.value.expandedRepoUrls - repoUrl,
                statusMessage = "Removed Cloudstream repository.",
                isError = false
            )
        }
    }

    fun togglePluginEnabled(pluginId: String, enabled: Boolean) {
        if (pluginId in _uiState.value.busyPluginIds) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                busyPluginIds = _uiState.value.busyPluginIds + pluginId,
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
                    _uiState.value = _uiState.value.copy(
                        busyPluginIds = _uiState.value.busyPluginIds - pluginId,
                        statusMessage = err.message ?: "Could not load Cloudstream plugin.",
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
