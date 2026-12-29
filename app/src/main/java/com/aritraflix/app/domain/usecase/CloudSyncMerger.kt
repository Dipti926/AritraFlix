package com.aritraflix.app.domain.usecase

import kotlinx.serialization.Serializable

@Serializable
data class CloudProfilePayload(
    val displayName: String = "Guest",
    val avatarId: String = "preset:1",
    val updatedAtMs: Long = 0L
)

@Serializable
data class CloudAddonPayload(
    val manifestUrl: String,
    val manifestJson: String,
    val isEnabled: Boolean = true,
    val sortOrder: Int = 0,
    val isDefault: Boolean = false,
    val updatedAtMs: Long = 0L
)

@Serializable
data class CloudPlaylistItemPayload(
    val playlistId: String,
    val mediaId: String,
    val mediaType: String,
    val title: String,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val year: Int? = null,
    val rating: Double? = null,
    val genresCsv: String = "",
    val imdbId: String? = null,
    val tmdbId: Int? = null,
    val addedAtMs: Long = 0L
)

@Serializable
data class CloudPlaylistPayload(
    val id: String,
    val name: String,
    val description: String = "",
    val traktListId: Long? = null,
    val isDefault: Boolean = false,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val items: List<CloudPlaylistItemPayload> = emptyList()
)

@Serializable
data class CloudWatchProgressPayload(
    val mediaId: String,
    val episodeKey: String,
    val episodeId: String? = null,
    val mediaType: String,
    val title: String,
    val posterUrl: String? = null,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtMs: Long
)

@Serializable
data class CloudWatchedStatusPayload(
    val mediaId: String,
    val episodeKey: String,
    val episodeId: String? = null,
    val mediaType: String,
    val isWatched: Boolean,
    val updatedAtMs: Long
)

@Serializable
data class CloudWatchStatsPayload(
    val mediaId: String,
    val episodeKey: String,
    val episodeId: String? = null,
    val mediaType: String,
    val title: String,
    val posterUrl: String? = null,
    val genresCsv: String = "",
    val qualityLabel: String = "Other",
    val watchedMs: Long = 0L,
    val durationMs: Long = 0L,
    val isCompleted: Boolean = false,
    val updatedAtMs: Long = 0L
)

@Serializable
data class CloudAppSettingsPayload(
    val subtitleStyle: com.aritraflix.app.domain.model.SubtitleStyle = com.aritraflix.app.domain.model.SubtitleStyle(),
    val preferredAudioLanguage: String = "auto",
    val preferredSubtitleLanguage: String = "en",
    val defaultStreamQuality: String = "Auto",
    val videoBufferSizeMb: Int = 50,
    val seekIntervalSeconds: Int = 10,
    val autoPlayNextEpisode: Boolean = true,
    val countdownDurationSeconds: Int = 10,
    val autoSkipIntro: Boolean = false,
    val skipIntroDurationSeconds: Int = 85,
    val skipOutroDurationSeconds: Int = 90,
    val externalSubtitlesEnabled: Boolean = true,
    val nightModeName: String = "OFF",
    val videoScaleModeName: String = "AUTO",
    val appThemeModeName: String = "MATERIAL_EXPRESSIVE",
    val videoPicturePresetName: String = "OFF",
    val videoBrightness: Float = 1.0f,
    val videoContrast: Float = 1.0f,
    val videoSaturation: Float = 1.0f,
    val updatedAtMs: Long = 0L
)

@Serializable
data class CloudSyncBundle(
    val schemaVersion: Int = 1,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val deviceName: String = "",
    val profile: CloudProfilePayload = CloudProfilePayload(),
    val addons: List<CloudAddonPayload> = emptyList(),
    val playlists: List<CloudPlaylistPayload> = emptyList(),
    val watchProgress: List<CloudWatchProgressPayload> = emptyList(),
    val watchedStatuses: List<CloudWatchedStatusPayload> = emptyList(),
    val watchStats: List<CloudWatchStatsPayload> = emptyList(),
    val appSettings: CloudAppSettingsPayload? = null
)

/**
 * Pure Kotlin conflict-free two-way merger for AritraFlix Google Drive AppData cloud sync.
 * Ensures signing in on a second device merges add-ons, playlists, watchlists, history,
 * and app settings cleanly instead of wiping either device's data.
 */
object CloudSyncMerger {

    fun merge(
        local: CloudSyncBundle,
        remote: CloudSyncBundle?,
        syncAddons: Boolean = true,
        syncPlaylists: Boolean = true,
        syncHistory: Boolean = true,
        nowMs: Long = System.currentTimeMillis()
    ): CloudSyncBundle {
        if (remote == null) return local.copy(updatedAtMs = nowMs)

        val mergedProfile = when {
            remote.profile.updatedAtMs > local.profile.updatedAtMs && remote.profile.displayName.isNotBlank() ->
                remote.profile
            local.profile.displayName.equals("Guest", ignoreCase = true) &&
                remote.profile.displayName.isNotBlank() &&
                !remote.profile.displayName.equals("Guest", ignoreCase = true) ->
                remote.profile
            else -> local.profile
        }

        val mergedAddons = if (syncAddons) {
            mergeAddons(local.addons, remote.addons)
        } else {
            local.addons
        }

        val mergedPlaylists = if (syncPlaylists) {
            mergePlaylists(local.playlists, remote.playlists)
        } else {
            local.playlists
        }

        val mergedProgress = if (syncHistory) {
            mergeProgress(local.watchProgress, remote.watchProgress)
        } else {
            local.watchProgress
        }

        val mergedWatched = if (syncHistory) {
            mergeWatched(local.watchedStatuses, remote.watchedStatuses)
        } else {
            local.watchedStatuses
        }

        val mergedStats = if (syncHistory) {
            mergeStats(local.watchStats, remote.watchStats)
        } else {
            local.watchStats
        }

        val mergedSettings = when {
            remote.appSettings != null && remote.appSettings.updatedAtMs > (local.appSettings?.updatedAtMs ?: 0L) ->
                remote.appSettings
            else -> local.appSettings ?: remote.appSettings
        }

        return CloudSyncBundle(
            schemaVersion = 1,
            updatedAtMs = nowMs,
            deviceName = local.deviceName,
            profile = mergedProfile,
            addons = mergedAddons,
            playlists = mergedPlaylists,
            watchProgress = mergedProgress,
            watchedStatuses = mergedWatched,
            watchStats = mergedStats,
            appSettings = mergedSettings
        )
    }

    private fun mergeAddons(
        local: List<CloudAddonPayload>,
        remote: List<CloudAddonPayload>
    ): List<CloudAddonPayload> {
        val map = LinkedHashMap<String, CloudAddonPayload>()
        local.forEach { map[it.manifestUrl.trim()] = it }
        remote.forEach { r ->
            val key = r.manifestUrl.trim()
            val cur = map[key]
            if (cur == null || r.updatedAtMs > cur.updatedAtMs) {
                map[key] = r
            }
        }
        return map.values.sortedWith(compareBy<CloudAddonPayload> { it.sortOrder }.thenBy { it.manifestUrl })
    }

    private fun mergePlaylists(
        local: List<CloudPlaylistPayload>,
        remote: List<CloudPlaylistPayload>
    ): List<CloudPlaylistPayload> {
        val byKey = LinkedHashMap<String, CloudPlaylistPayload>()

        fun keyFor(pl: CloudPlaylistPayload): String = when {
            pl.isDefault -> "default:watchlist"
            else -> "name:${pl.name.trim().lowercase()}"
        }

        local.forEach { byKey[keyFor(it)] = it }
        remote.forEach { r ->
            val k = keyFor(r)
            val cur = byKey[k]
            if (cur == null) {
                byKey[k] = r
            } else {
                val targetId = cur.id
                val itemMap = LinkedHashMap<String, CloudPlaylistItemPayload>()
                cur.items.forEach { itemMap[it.mediaId] = it.copy(playlistId = targetId) }
                r.items.forEach { ri ->
                    val existingItem = itemMap[ri.mediaId]
                    if (existingItem == null || ri.addedAtMs > existingItem.addedAtMs) {
                        itemMap[ri.mediaId] = ri.copy(playlistId = targetId)
                    }
                }
                byKey[k] = cur.copy(
                    description = cur.description.ifBlank { r.description },
                    traktListId = cur.traktListId ?: r.traktListId,
                    updatedAtMs = maxOf(cur.updatedAtMs, r.updatedAtMs),
                    items = itemMap.values.sortedByDescending { it.addedAtMs }
                )
            }
        }
        return byKey.values.sortedWith(
            compareByDescending<CloudPlaylistPayload> { it.isDefault }.thenByDescending { it.updatedAtMs }
        )
    }

    private fun mergeProgress(
        local: List<CloudWatchProgressPayload>,
        remote: List<CloudWatchProgressPayload>
    ): List<CloudWatchProgressPayload> {
        val map = LinkedHashMap<String, CloudWatchProgressPayload>()
        local.forEach { map["${it.mediaId}|${it.episodeKey}"] = it }
        remote.forEach { r ->
            val key = "${r.mediaId}|${r.episodeKey}"
            val cur = map[key]
            map[key] = when {
                cur == null -> r
                r.updatedAtMs > cur.updatedAtMs -> r.copy(
                    posterUrl = r.posterUrl?.takeIf { it.isNotBlank() } ?: cur.posterUrl
                )
                cur.posterUrl.isNullOrBlank() && !r.posterUrl.isNullOrBlank() -> cur.copy(
                    posterUrl = r.posterUrl
                )
                else -> cur
            }
        }
        return map.values.sortedByDescending { it.updatedAtMs }.take(500)
    }

    private fun mergeWatched(
        local: List<CloudWatchedStatusPayload>,
        remote: List<CloudWatchedStatusPayload>
    ): List<CloudWatchedStatusPayload> {
        val map = LinkedHashMap<String, CloudWatchedStatusPayload>()
        local.forEach { map["${it.mediaId}|${it.episodeKey}"] = it }
        remote.forEach { r ->
            val key = "${r.mediaId}|${r.episodeKey}"
            val cur = map[key]
            if (cur == null || r.updatedAtMs > cur.updatedAtMs) {
                map[key] = r
            }
        }
        return map.values.sortedByDescending { it.updatedAtMs }
    }

    private fun mergeStats(
        local: List<CloudWatchStatsPayload>,
        remote: List<CloudWatchStatsPayload>
    ): List<CloudWatchStatsPayload> {
        val map = LinkedHashMap<String, CloudWatchStatsPayload>()
        local.forEach { map["${it.mediaId}|${it.episodeKey}"] = it }
        remote.forEach { r ->
            val key = "${r.mediaId}|${r.episodeKey}"
            val cur = map[key]
            if (cur == null) {
                map[key] = r
            } else {
                val mergedGenres = (cur.genresCsv.split(',') + r.genresCsv.split(','))
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(",")
                map[key] = cur.copy(
                    title = cur.title.ifBlank { r.title },
                    posterUrl = cur.posterUrl ?: r.posterUrl,
                    genresCsv = mergedGenres,
                    qualityLabel = if (cur.qualityLabel != "Other") cur.qualityLabel else r.qualityLabel,
                    watchedMs = maxOf(cur.watchedMs, r.watchedMs),
                    durationMs = maxOf(cur.durationMs, r.durationMs),
                    isCompleted = cur.isCompleted || r.isCompleted,
                    updatedAtMs = maxOf(cur.updatedAtMs, r.updatedAtMs)
                )
            }
        }
        return map.values.sortedByDescending { it.updatedAtMs }
    }
}
