package com.aritraflix.app

import com.aritraflix.app.domain.usecase.CloudAddonPayload
import com.aritraflix.app.domain.usecase.CloudPlaylistItemPayload
import com.aritraflix.app.domain.usecase.CloudPlaylistPayload
import com.aritraflix.app.domain.usecase.CloudProfilePayload
import com.aritraflix.app.domain.usecase.CloudSyncBundle
import com.aritraflix.app.domain.usecase.CloudSyncMerger
import com.aritraflix.app.domain.usecase.CloudWatchProgressPayload
import com.aritraflix.app.domain.usecase.CloudWatchStatsPayload
import com.aritraflix.app.domain.usecase.CloudWatchedStatusPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudSyncMergerTest {

    @Test
    fun `null remote returns local bundle with updated timestamp`() {
        val local = CloudSyncBundle(
            deviceName = "iQOO 13",
            profile = CloudProfilePayload(displayName = "Aritra", avatarId = "preset:3", updatedAtMs = 100L)
        )
        val merged = CloudSyncMerger.merge(local = local, remote = null, nowMs = 999L)
        assertEquals("Aritra", merged.profile.displayName)
        assertEquals(999L, merged.updatedAtMs)
        assertEquals("iQOO 13", merged.deviceName)
    }

    @Test
    fun `profile merge replaces Guest with remote name and otherwise picks newest`() {
        val localGuest = CloudSyncBundle(
            profile = CloudProfilePayload(displayName = "Guest", avatarId = "preset:1", updatedAtMs = 500L)
        )
        val remoteNamed = CloudSyncBundle(
            profile = CloudProfilePayload(displayName = "Aritra", avatarId = "preset:5", updatedAtMs = 200L)
        )
        assertEquals(
            "Aritra",
            CloudSyncMerger.merge(localGuest, remoteNamed, nowMs = 1000L).profile.displayName
        )

        val localNewer = CloudSyncBundle(
            profile = CloudProfilePayload(displayName = "Aritra Local", avatarId = "preset:2", updatedAtMs = 800L)
        )
        val remoteOlder = CloudSyncBundle(
            profile = CloudProfilePayload(displayName = "Aritra Old", avatarId = "preset:6", updatedAtMs = 400L)
        )
        val resultLocalWins = CloudSyncMerger.merge(localNewer, remoteOlder, nowMs = 1000L)
        assertEquals("Aritra Local", resultLocalWins.profile.displayName)
        assertEquals("preset:2", resultLocalWins.profile.avatarId)

        val remoteNewer = remoteOlder.copy(
            profile = CloudProfilePayload(displayName = "Aritra New", avatarId = "preset:7", updatedAtMs = 900L)
        )
        val resultRemoteWins = CloudSyncMerger.merge(localNewer, remoteNewer, nowMs = 1000L)
        assertEquals("Aritra New", resultRemoteWins.profile.displayName)
        assertEquals("preset:7", resultRemoteWins.profile.avatarId)
    }

    @Test
    fun `addons union merge keeps unique entries and uses newer enablement and sort order`() {
        val local = CloudSyncBundle(
            addons = listOf(
                CloudAddonPayload(
                    manifestUrl = "https://catalog.nuvio.tv/manifest.json",
                    manifestJson = "{\"id\":\"nuvio\"}",
                    isEnabled = true,
                    sortOrder = 0,
                    isDefault = true,
                    updatedAtMs = 100L
                ),
                CloudAddonPayload(
                    manifestUrl = "https://local-only.example/manifest.json",
                    manifestJson = "{\"id\":\"local\"}",
                    isEnabled = true,
                    sortOrder = 2,
                    updatedAtMs = 100L
                )
            )
        )
        val remote = CloudSyncBundle(
            addons = listOf(
                CloudAddonPayload(
                    manifestUrl = "https://catalog.nuvio.tv/manifest.json",
                    manifestJson = "{\"id\":\"nuvio-v2\"}",
                    isEnabled = false,
                    sortOrder = 1,
                    isDefault = true,
                    updatedAtMs = 300L
                ),
                CloudAddonPayload(
                    manifestUrl = "https://remote-only.example/manifest.json",
                    manifestJson = "{\"id\":\"remote\"}",
                    isEnabled = true,
                    sortOrder = 0,
                    updatedAtMs = 250L
                )
            )
        )

        val merged = CloudSyncMerger.merge(local, remote, nowMs = 1000L)
        assertEquals(3, merged.addons.size)
        val nuvio = merged.addons.first { it.manifestUrl == "https://catalog.nuvio.tv/manifest.json" }
        assertFalse(nuvio.isEnabled)
        assertEquals(1, nuvio.sortOrder)
        assertEquals("{\"id\":\"nuvio-v2\"}", nuvio.manifestJson)
        assertEquals(
            "https://remote-only.example/manifest.json",
            merged.addons.first().manifestUrl
        )
        assertTrue(merged.addons.any { it.manifestUrl == "https://local-only.example/manifest.json" })
    }

    @Test
    fun `playlists merge default watchlist and case-insensitive custom lists with newest items`() {
        val local = CloudSyncBundle(
            playlists = listOf(
                CloudPlaylistPayload(
                    id = "wl-local",
                    name = "Watchlist",
                    isDefault = true,
                    updatedAtMs = 100L,
                    items = listOf(
                        CloudPlaylistItemPayload(
                            playlistId = "wl-local",
                            mediaId = "tt1",
                            mediaType = "movie",
                            title = "Title 1",
                            addedAtMs = 50L
                        )
                    )
                ),
                CloudPlaylistPayload(
                    id = "p-local",
                    name = "Sci-Fi Gems",
                    description = "",
                    updatedAtMs = 150L,
                    items = listOf(
                        CloudPlaylistItemPayload(
                            playlistId = "p-local",
                            mediaId = "tt2",
                            mediaType = "movie",
                            title = "Old Title 2",
                            addedAtMs = 100L
                        )
                    )
                )
            )
        )
        val remote = CloudSyncBundle(
            playlists = listOf(
                CloudPlaylistPayload(
                    id = "wl-remote",
                    name = "Saved Watchlist",
                    isDefault = true,
                    updatedAtMs = 200L,
                    items = listOf(
                        CloudPlaylistItemPayload(
                            playlistId = "wl-remote",
                            mediaId = "tt3",
                            mediaType = "series",
                            title = "Show 3",
                            addedAtMs = 200L
                        )
                    )
                ),
                CloudPlaylistPayload(
                    id = "p-remote",
                    name = "  sci-fi gems  ",
                    description = "Best cosmic movies",
                    traktListId = 42L,
                    updatedAtMs = 250L,
                    items = listOf(
                        CloudPlaylistItemPayload(
                            playlistId = "p-remote",
                            mediaId = "tt2",
                            mediaType = "movie",
                            title = "Updated Title 2",
                            addedAtMs = 240L
                        ),
                        CloudPlaylistItemPayload(
                            playlistId = "p-remote",
                            mediaId = "tt4",
                            mediaType = "movie",
                            title = "Movie 4",
                            addedAtMs = 230L
                        )
                    )
                ),
                CloudPlaylistPayload(
                    id = "p-only-remote",
                    name = "Weekend Binge",
                    updatedAtMs = 220L,
                    items = emptyList()
                )
            )
        )

        val merged = CloudSyncMerger.merge(local, remote, nowMs = 1000L)
        assertEquals(3, merged.playlists.size)

        val watchlist = merged.playlists.first()
        assertTrue(watchlist.isDefault)
        assertEquals(2, watchlist.items.size)
        assertTrue(watchlist.items.all { it.playlistId == "wl-local" })
        assertEquals("tt3", watchlist.items.first().mediaId)

        val sciFi = merged.playlists.first { it.name == "Sci-Fi Gems" }
        assertEquals("Best cosmic movies", sciFi.description)
        assertEquals(42L, sciFi.traktListId)
        assertEquals(2, sciFi.items.size)
        assertTrue(sciFi.items.all { it.playlistId == "p-local" })
        assertEquals("Updated Title 2", sciFi.items.first { it.mediaId == "tt2" }.title)
    }

    @Test
    fun `history merge picks newest progress and watched and aggregates watch stats`() {
        val local = CloudSyncBundle(
            watchProgress = listOf(
                CloudWatchProgressPayload(
                    mediaId = "tt10",
                    episodeKey = "",
                    mediaType = "movie",
                    title = "Interstellar",
                    positionMs = 1000L,
                    durationMs = 10000L,
                    updatedAtMs = 100L
                )
            ),
            watchedStatuses = listOf(
                CloudWatchedStatusPayload(
                    mediaId = "tt11",
                    episodeKey = "",
                    mediaType = "movie",
                    isWatched = false,
                    updatedAtMs = 100L
                )
            ),
            watchStats = listOf(
                CloudWatchStatsPayload(
                    mediaId = "tt10",
                    episodeKey = "",
                    mediaType = "movie",
                    title = "Interstellar",
                    genresCsv = "Sci-Fi, Drama",
                    qualityLabel = "Other",
                    watchedMs = 3000L,
                    durationMs = 10000L,
                    isCompleted = false,
                    updatedAtMs = 100L
                )
            )
        )
        val remote = CloudSyncBundle(
            watchProgress = listOf(
                CloudWatchProgressPayload(
                    mediaId = "tt10",
                    episodeKey = "",
                    mediaType = "movie",
                    title = "Interstellar",
                    positionMs = 5000L,
                    durationMs = 10000L,
                    updatedAtMs = 500L
                )
            ),
            watchedStatuses = listOf(
                CloudWatchedStatusPayload(
                    mediaId = "tt11",
                    episodeKey = "",
                    mediaType = "movie",
                    isWatched = true,
                    updatedAtMs = 300L
                )
            ),
            watchStats = listOf(
                CloudWatchStatsPayload(
                    mediaId = "tt10",
                    episodeKey = "",
                    mediaType = "movie",
                    title = "Interstellar",
                    genresCsv = "Drama, Adventure",
                    qualityLabel = "4K",
                    watchedMs = 9000L,
                    durationMs = 10000L,
                    isCompleted = true,
                    updatedAtMs = 450L
                )
            )
        )

        val merged = CloudSyncMerger.merge(local, remote, nowMs = 1000L)
        assertEquals(5000L, merged.watchProgress.single().positionMs)
        assertTrue(merged.watchedStatuses.single().isWatched)

        val stat = merged.watchStats.single()
        assertEquals(9000L, stat.watchedMs)
        assertTrue(stat.isCompleted)
        assertEquals("4K", stat.qualityLabel)
        assertEquals("Sci-Fi,Drama,Adventure", stat.genresCsv)
    }

    @Test
    fun `selective sync toggles keep local categories untouched when disabled`() {
        val local = CloudSyncBundle(
            addons = listOf(
                CloudAddonPayload("https://local.example/manifest.json", "{}", updatedAtMs = 10L)
            ),
            playlists = listOf(
                CloudPlaylistPayload("p1", "Local List", updatedAtMs = 10L)
            ),
            watchProgress = listOf(
                CloudWatchProgressPayload("m1", "", null, "movie", "Local Movie", null, 100L, 1000L, 10L)
            )
        )
        val remote = CloudSyncBundle(
            addons = listOf(
                CloudAddonPayload("https://remote.example/manifest.json", "{}", updatedAtMs = 500L)
            ),
            playlists = listOf(
                CloudPlaylistPayload("p2", "Remote List", updatedAtMs = 500L)
            ),
            watchProgress = listOf(
                CloudWatchProgressPayload("m2", "", null, "movie", "Remote Movie", null, 500L, 1000L, 500L)
            ),
            watchedStatuses = listOf(
                CloudWatchedStatusPayload("m2", "", null, "movie", true, 500L)
            ),
            watchStats = listOf(
                CloudWatchStatsPayload("m2", "", null, "movie", "Remote Movie", null, "Action", "1080p", 500L, 1000L, true, 500L)
            )
        )

        val merged = CloudSyncMerger.merge(
            local = local,
            remote = remote,
            syncAddons = false,
            syncPlaylists = false,
            syncHistory = false,
            nowMs = 1000L
        )
        assertEquals(listOf("https://local.example/manifest.json"), merged.addons.map { it.manifestUrl })
        assertEquals(listOf("Local List"), merged.playlists.map { it.name })
        assertEquals(listOf("m1"), merged.watchProgress.map { it.mediaId })
        assertTrue(merged.watchedStatuses.isEmpty())
        assertTrue(merged.watchStats.isEmpty())
    }

    @Test
    fun `appSettings merge picks newer updatedAtMs cleanly`() {
        val older = com.aritraflix.app.domain.usecase.CloudAppSettingsPayload(
            preferredAudioLanguage = "en",
            seekIntervalSeconds = 10,
            updatedAtMs = 100L
        )
        val newer = com.aritraflix.app.domain.usecase.CloudAppSettingsPayload(
            preferredAudioLanguage = "hi",
            seekIntervalSeconds = 15,
            subtitleStyle = com.aritraflix.app.domain.model.SubtitleStyle(
                showBackground = true,
                backgroundBlurDp = 14f,
                backgroundAlpha = 0.55f
            ),
            updatedAtMs = 250L
        )

        val remoteWins = CloudSyncMerger.merge(
            local = CloudSyncBundle(appSettings = older),
            remote = CloudSyncBundle(appSettings = newer),
            nowMs = 500L
        )
        assertEquals("hi", remoteWins.appSettings?.preferredAudioLanguage)
        assertEquals(15, remoteWins.appSettings?.seekIntervalSeconds)
        assertTrue(remoteWins.appSettings?.subtitleStyle?.showBackground == true)

        val localWins = CloudSyncMerger.merge(
            local = CloudSyncBundle(appSettings = newer),
            remote = CloudSyncBundle(appSettings = older),
            nowMs = 500L
        )
        assertEquals("hi", localWins.appSettings?.preferredAudioLanguage)
        assertEquals(15, localWins.appSettings?.seekIntervalSeconds)
    }
}
