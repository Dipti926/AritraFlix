package com.aritraflix.app.data.repository

import android.content.Intent
import android.os.Build
import com.aritraflix.app.core.Constants
import com.aritraflix.app.data.local.AddonDao
import com.aritraflix.app.data.local.AddonEntity
import com.aritraflix.app.data.local.PlaylistDao
import com.aritraflix.app.data.local.PlaylistEntity
import com.aritraflix.app.data.local.PlaylistItemEntity
import com.aritraflix.app.data.local.PreferencesStore
import com.aritraflix.app.data.local.SecureCredentialStore
import com.aritraflix.app.data.local.WatchProgressDao
import com.aritraflix.app.data.local.WatchProgressEntity
import com.aritraflix.app.data.local.WatchStatsDao
import com.aritraflix.app.data.local.WatchStatsRecordEntity
import com.aritraflix.app.data.local.WatchedStatusDao
import com.aritraflix.app.data.local.WatchedStatusEntity
import com.aritraflix.app.data.remote.DriveTokenResult
import com.aritraflix.app.data.remote.GoogleAuthManager
import com.aritraflix.app.domain.usecase.CloudAddonPayload
import com.aritraflix.app.domain.usecase.CloudPlaylistItemPayload
import com.aritraflix.app.domain.usecase.CloudPlaylistPayload
import com.aritraflix.app.domain.usecase.CloudProfilePayload
import com.aritraflix.app.domain.usecase.CloudSyncBundle
import com.aritraflix.app.domain.usecase.CloudSyncMerger
import com.aritraflix.app.domain.usecase.CloudWatchProgressPayload
import com.aritraflix.app.domain.usecase.CloudWatchStatsPayload
import com.aritraflix.app.domain.usecase.CloudWatchedStatusPayload
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton

sealed class CloudSyncResult {
    data class Success(val summary: String) : CloudSyncResult()
    data class ConsentRequired(val intent: Intent) : CloudSyncResult()
    data class Failure(val message: String) : CloudSyncResult()
}

private class DriveUnauthorizedException : Exception("Google Drive token expired or revoked.")

/**
 * Syncs add-ons/plugins, playlists/watchlists, watch history, watch stats, and profile metadata
 * privately inside the signed-in user's Google Drive AppData folder (zero external backend needed).
 */
@Singleton
class CloudSyncRepository @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val googleAuthManager: GoogleAuthManager,
    private val credentials: SecureCredentialStore,
    private val preferencesStore: PreferencesStore,
    private val addonDao: AddonDao,
    private val playlistDao: PlaylistDao,
    private val watchProgressDao: WatchProgressDao,
    private val watchedStatusDao: WatchedStatusDao,
    private val watchStatsDao: WatchStatsDao
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun syncNow(): CloudSyncResult = withContext(Dispatchers.IO) {
        syncNowWithRetry(allowTokenRefresh = true)
    }

    private suspend fun syncNowWithRetry(allowTokenRefresh: Boolean): CloudSyncResult {
        val token = when (val tokenResult = googleAuthManager.getDriveAccessToken()) {
            is DriveTokenResult.Success -> tokenResult.accessToken
            is DriveTokenResult.ConsentRequired -> return CloudSyncResult.ConsentRequired(tokenResult.intent)
            is DriveTokenResult.Error -> return CloudSyncResult.Failure(
                "Could not authorize Google Drive AppData sync: ${tokenResult.message}"
            )
        }

        return try {
            // 1. Snapshot local state
            val localBundle = buildLocalBundle()

            // 2. Locate and download existing remote bundle from private appDataFolder
            val remoteFileId = findSyncFileId(token)
            val remoteBundle = remoteFileId?.let { downloadSyncBundle(token, it) }

            // 3. Conflict-free two-way merge
            val merged = CloudSyncMerger.merge(
                local = localBundle,
                remote = remoteBundle,
                syncAddons = credentials.cloudSyncAddons,
                syncPlaylists = credentials.cloudSyncPlaylists,
                syncHistory = credentials.cloudSyncHistory
            )

            // 4. Persist merged state back to local Room & DataStore
            applyMergedBundle(merged)

            // 5. Upload merged snapshot to Google Drive appDataFolder
            val payloadJson = json.encodeToString(merged)
            uploadSyncBundle(token, remoteFileId, payloadJson)

            credentials.googleLastCloudSyncMs = System.currentTimeMillis()
            CloudSyncResult.Success(
                buildString {
                    append("Cloud sync complete · ")
                    append("${merged.addons.size} add-ons, ")
                    append("${merged.playlists.size} playlists")
                }
            )
        } catch (e: DriveUnauthorizedException) {
            if (allowTokenRefresh) {
                googleAuthManager.clearDriveToken(token)
                syncNowWithRetry(allowTokenRefresh = false)
            } else {
                CloudSyncResult.Failure("Google Drive session expired. Please tap Sync Now or sign in again.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            CloudSyncResult.Failure(t.message ?: "Cloud sync failed.")
        }
    }

    private suspend fun buildLocalBundle(): CloudSyncBundle {
        val (profileName, avatarId, profileUpdatedAt) = preferencesStore.profileFlow.first()
        val addons = addonDao.getAll().map {
            CloudAddonPayload(
                manifestUrl = it.manifestUrl,
                manifestJson = it.manifestJson,
                isEnabled = it.isEnabled,
                sortOrder = it.sortOrder,
                isDefault = it.isDefault,
                updatedAtMs = it.updatedAtMs
            )
        }
        val itemsByList = playlistDao.getAllItems().groupBy { it.playlistId }
        val playlists = playlistDao.getPlaylists().map { pl ->
            CloudPlaylistPayload(
                id = pl.id,
                name = pl.name,
                description = pl.description,
                traktListId = pl.traktListId,
                isDefault = pl.isDefault,
                createdAtMs = pl.createdAtMs,
                updatedAtMs = pl.updatedAtMs,
                items = itemsByList[pl.id].orEmpty().map { item ->
                    CloudPlaylistItemPayload(
                        playlistId = item.playlistId,
                        mediaId = item.mediaId,
                        mediaType = item.mediaType,
                        title = item.title,
                        posterUrl = item.posterUrl,
                        backdropUrl = item.backdropUrl,
                        year = item.year,
                        rating = item.rating,
                        genresCsv = item.genresCsv,
                        imdbId = item.imdbId,
                        tmdbId = item.tmdbId,
                        addedAtMs = item.addedAtMs
                    )
                }
            )
        }
        val progress = watchProgressDao.getAll().map {
            CloudWatchProgressPayload(
                mediaId = it.mediaId,
                episodeKey = it.episodeKey,
                episodeId = it.episodeId,
                mediaType = it.mediaType,
                title = it.title,
                posterUrl = it.posterUrl,
                positionMs = it.positionMs,
                durationMs = it.durationMs,
                updatedAtMs = it.updatedAtMs
            )
        }
        val watched = watchedStatusDao.getAll().map {
            CloudWatchedStatusPayload(
                mediaId = it.mediaId,
                episodeKey = it.episodeKey,
                episodeId = it.episodeId,
                mediaType = it.mediaType,
                isWatched = it.isWatched,
                updatedAtMs = it.updatedAtMs
            )
        }
        val stats = watchStatsDao.getAll().map {
            CloudWatchStatsPayload(
                mediaId = it.mediaId,
                episodeKey = it.episodeKey,
                episodeId = it.episodeId,
                mediaType = it.mediaType,
                title = it.title,
                posterUrl = it.posterUrl,
                genresCsv = it.genresCsv,
                qualityLabel = it.qualityLabel,
                watchedMs = it.watchedMs,
                durationMs = it.durationMs,
                isCompleted = it.isCompleted,
                updatedAtMs = it.updatedAtMs
            )
        }

        val appSettings = preferencesStore.settingsFlow.first()
        val settingsUpdatedAt = preferencesStore.settingsUpdatedAtFlow.first()

        return CloudSyncBundle(
            schemaVersion = 1,
            updatedAtMs = System.currentTimeMillis(),
            deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            profile = CloudProfilePayload(
                displayName = profileName,
                avatarId = avatarId,
                updatedAtMs = profileUpdatedAt
            ),
            addons = addons,
            playlists = playlists,
            watchProgress = progress,
            watchedStatuses = watched,
            watchStats = stats,
            appSettings = com.aritraflix.app.domain.usecase.CloudAppSettingsPayload(
                subtitleStyle = appSettings.subtitleStyle,
                preferredAudioLanguage = appSettings.preferredAudioLanguage,
                preferredSubtitleLanguage = appSettings.preferredSubtitleLanguage,
                defaultStreamQuality = appSettings.defaultStreamQuality,
                videoBufferSizeMb = appSettings.videoBufferSizeMb,
                seekIntervalSeconds = appSettings.seekIntervalSeconds,
                autoPlayNextEpisode = appSettings.autoPlayNextEpisode,
                countdownDurationSeconds = appSettings.countdownDurationSeconds,
                autoSkipIntro = appSettings.autoSkipIntro,
                skipIntroDurationSeconds = appSettings.skipIntroDurationSeconds,
                skipOutroDurationSeconds = appSettings.skipOutroDurationSeconds,
                externalSubtitlesEnabled = appSettings.externalSubtitlesEnabled,
                nightModeName = appSettings.nightMode.name,
                videoScaleModeName = appSettings.videoScaleMode.name,
                appThemeModeName = appSettings.appThemeMode.name,
                videoPicturePresetName = appSettings.videoPicturePreset.name,
                videoBrightness = appSettings.videoBrightness,
                videoContrast = appSettings.videoContrast,
                videoSaturation = appSettings.videoSaturation,
                updatedAtMs = settingsUpdatedAt
            )
        )
    }

    private suspend fun applyMergedBundle(bundle: CloudSyncBundle) {
        // Profile (only overwrite avatar if it's not a local-only custom gallery file)
        val (localName, localAvatar, localUpdatedAt) = preferencesStore.profileFlow.first()
        val keepLocalCustom = localAvatar.startsWith("custom:") && !bundle.profile.avatarId.startsWith("preset:")
        if (bundle.profile.updatedAtMs >= localUpdatedAt ||
            (localName.equals("Guest", true) && !bundle.profile.displayName.equals("Guest", true))
        ) {
            val targetAvatar = if (keepLocalCustom) localAvatar else bundle.profile.avatarId
            preferencesStore.setProfile(
                displayName = bundle.profile.displayName,
                avatarId = targetAvatar,
                updatedAtMs = bundle.profile.updatedAtMs.coerceAtLeast(System.currentTimeMillis())
            )
        }

        // App settings (subtitle style, language preferences, playback automation)
        val remoteSettings = bundle.appSettings
        val localSettingsUpdatedAt = preferencesStore.settingsUpdatedAtFlow.first()
        if (remoteSettings != null && remoteSettings.updatedAtMs > localSettingsUpdatedAt) {
            preferencesStore.applyCloudAppSettings(remoteSettings)
        }

        if (credentials.cloudSyncAddons) {
            addonDao.upsertAll(
                bundle.addons.map {
                    AddonEntity(
                        manifestUrl = it.manifestUrl,
                        manifestJson = it.manifestJson,
                        isEnabled = it.isEnabled,
                        sortOrder = it.sortOrder,
                        isDefault = it.isDefault,
                        updatedAtMs = it.updatedAtMs
                    )
                }
            )
        }

        if (credentials.cloudSyncPlaylists) {
            for (pl in bundle.playlists) {
                playlistDao.upsertPlaylist(
                    PlaylistEntity(
                        id = pl.id,
                        name = pl.name,
                        description = pl.description,
                        traktListId = pl.traktListId,
                        isDefault = pl.isDefault,
                        createdAtMs = pl.createdAtMs,
                        updatedAtMs = pl.updatedAtMs
                    )
                )
                for (item in pl.items) {
                    playlistDao.upsertItem(
                        PlaylistItemEntity(
                            playlistId = pl.id,
                            mediaId = item.mediaId,
                            mediaType = item.mediaType,
                            title = item.title,
                            posterUrl = item.posterUrl,
                            backdropUrl = item.backdropUrl,
                            year = item.year,
                            rating = item.rating,
                            genresCsv = item.genresCsv,
                            imdbId = item.imdbId,
                            tmdbId = item.tmdbId,
                            addedAtMs = item.addedAtMs
                        )
                    )
                }
            }
        }

        if (credentials.cloudSyncHistory) {
            bundle.watchProgress.forEach {
                watchProgressDao.upsert(
                    WatchProgressEntity(
                        mediaId = it.mediaId,
                        episodeKey = it.episodeKey,
                        episodeId = it.episodeId,
                        mediaType = it.mediaType,
                        title = it.title,
                        posterUrl = it.posterUrl,
                        positionMs = it.positionMs,
                        durationMs = it.durationMs,
                        updatedAtMs = it.updatedAtMs
                    )
                )
            }
            bundle.watchedStatuses.forEach {
                watchedStatusDao.upsert(
                    WatchedStatusEntity(
                        mediaId = it.mediaId,
                        episodeKey = it.episodeKey,
                        episodeId = it.episodeId,
                        mediaType = it.mediaType,
                        isWatched = it.isWatched,
                        updatedAtMs = it.updatedAtMs
                    )
                )
            }
            bundle.watchStats.forEach {
                watchStatsDao.upsert(
                    WatchStatsRecordEntity(
                        mediaId = it.mediaId,
                        episodeKey = it.episodeKey,
                        episodeId = it.episodeId,
                        mediaType = it.mediaType,
                        title = it.title,
                        posterUrl = it.posterUrl,
                        genresCsv = it.genresCsv,
                        qualityLabel = it.qualityLabel,
                        watchedMs = it.watchedMs,
                        durationMs = it.durationMs,
                        isCompleted = it.isCompleted,
                        updatedAtMs = it.updatedAtMs
                    )
                )
            }
        }
    }

    private fun findSyncFileId(token: String): String? {
        val query = URLEncoder.encode("name='${Constants.GOOGLE_CLOUD_SYNC_FILENAME}' and trashed=false", StandardCharsets.UTF_8.name())
        val url = "${Constants.GOOGLE_DRIVE_FILES_URL}?spaces=appDataFolder&q=$query&fields=files(id,name,modifiedTime)&pageSize=1"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        okHttpClient.newCall(req).execute().use { res ->
            if (res.code == 401) throw DriveUnauthorizedException()
            if (!res.isSuccessful) {
                error("Google Drive lookup failed (HTTP ${res.code}).")
            }
            val body = res.body?.string().orEmpty()
            val files = runCatching {
                json.parseToJsonElement(body).jsonObject["files"]?.jsonArray
            }.getOrNull() ?: JsonArray(emptyList())
            return files.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.content
        }
    }

    private fun downloadSyncBundle(token: String, fileId: String): CloudSyncBundle? {
        val req = Request.Builder()
            .url("${Constants.GOOGLE_DRIVE_FILES_URL}/$fileId?alt=media")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        okHttpClient.newCall(req).execute().use { res ->
            if (res.code == 401) throw DriveUnauthorizedException()
            if (!res.isSuccessful) return null
            val raw = res.body?.string().orEmpty()
            if (raw.isBlank()) return null
            return runCatching { json.decodeFromString<CloudSyncBundle>(raw) }.getOrNull()
        }
    }

    private fun uploadSyncBundle(token: String, existingFileId: String?, payloadJson: String) {
        val req = if (existingFileId != null) {
            Request.Builder()
                .url("${Constants.GOOGLE_DRIVE_UPLOAD_URL}/$existingFileId?uploadType=media")
                .header("Authorization", "Bearer $token")
                .patch(payloadJson.toRequestBody(jsonMediaType))
                .build()
        } else {
            val metadata = """{"name":"${Constants.GOOGLE_CLOUD_SYNC_FILENAME}","parents":["appDataFolder"]}"""
            val body = MultipartBody.Builder()
                .setType("multipart/related".toMediaType())
                .addPart(metadata.toRequestBody(jsonMediaType))
                .addPart(payloadJson.toRequestBody(jsonMediaType))
                .build()
            Request.Builder()
                .url("${Constants.GOOGLE_DRIVE_UPLOAD_URL}?uploadType=multipart&fields=id")
                .header("Authorization", "Bearer $token")
                .post(body)
                .build()
        }
        okHttpClient.newCall(req).execute().use { res ->
            if (res.code == 401) throw DriveUnauthorizedException()
            if (!res.isSuccessful) {
                error("Google Drive upload failed (HTTP ${res.code}).")
            }
        }
    }
}
