package com.aritraflix.app.domain.model

import kotlinx.serialization.Serializable

/** Optional title context passed during stream discovery so Cloudstream providers can search accurately. */
data class StreamMediaHint(
    val title: String,
    val year: Int? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val imdbId: String? = null
)

@Serializable
data class CloudstreamProviderConfig(
    val className: String,
    val name: String,
    val lang: String = "en",
    val supportedTypes: List<String> = emptyList(),
    val isEnabled: Boolean = true
)

data class CloudstreamPluginConfig(
    val pluginId: String,
    val repoUrl: String,
    val internalName: String,
    val name: String,
    val description: String = "",
    val pluginUrl: String,
    val iconUrl: String? = null,
    val authors: List<String> = emptyList(),
    val tvTypes: List<String> = emptyList(),
    val language: String = "",
    val version: Int = 1,
    val status: Int = 1,
    val fileSize: Long = 0L,
    val fileHash: String = "",
    val isInstalled: Boolean = false,
    val isEnabled: Boolean = false,
    val localPath: String? = null,
    val providers: List<CloudstreamProviderConfig> = emptyList()
) {
    val enabledProviderCount: Int
        get() = if (providers.isEmpty()) (if (isEnabled) 1 else 0) else providers.count { it.isEnabled }
}

data class CloudstreamRepoConfig(
    val repoUrl: String,
    val name: String,
    val description: String = "",
    val iconUrl: String? = null,
    val pluginLists: List<String> = emptyList(),
    val isEnabled: Boolean = true,
    val sortOrder: Int = 0,
    val plugins: List<CloudstreamPluginConfig> = emptyList()
) {
    val enabledPluginsCount: Int get() = plugins.count { it.isEnabled }
    val totalProvidersCount: Int get() = plugins.sumOf { p -> if (p.providers.isNotEmpty()) p.providers.size else 1 }
    val enabledProvidersCount: Int get() = plugins.filter { it.isEnabled }.sumOf { it.enabledProviderCount }
}
