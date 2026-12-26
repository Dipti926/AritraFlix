package com.aritraflix.app.domain.model

import kotlinx.serialization.Serializable

enum class MediaType(val apiValue: String, val displayLabel: String) {
    MOVIE("movie", "Movie"),
    SERIES("series", "Series");

    companion object {
        fun fromApi(raw: String): MediaType =
            if (raw.equals("series", true) || raw.equals("tv", true) || raw.equals("show", true)) SERIES else MOVIE
    }
}

enum class DecoderMode(val label: String, val description: String) {
    AUTO("Auto (HW → SW fallback)", "Prefers MediaCodec hardware decoding and switches to software if it fails."),
    HARDWARE("Hardware (MediaCodec)", "Lowest battery and CPU usage using device hardware decoders."),
    SOFTWARE("Software (FFmpeg/VLC)", "Maximum codec compatibility for HEVC 10-bit, Hi10p, and exotic audio.")
}

enum class StreamSelectionMode(val label: String, val description: String) {
    AUTO_BEST_SEED("Auto (Best Seed)", "Automatically picks the healthiest high-seed stream and plays immediately."),
    MANUAL("Manual", "Shows the stream picker sheet with resolution, tags, size, and seed count.")
}

enum class SubtitleFont(val label: String, val vlcFont: String, val isBold: Boolean = false) {
    DEFAULT("Default", "sans-serif", false),
    SANS("Sans", "Roboto", false),
    BOLD_SANS("Bold", "Roboto", true),
    SERIF("Serif", "serif", false),
    MONO("Mono", "monospace", false)
}

@Serializable
data class SubtitleStyle(
    val fontSizeSp: Int = 22,
    val fontColorHex: String = "#FFFFFF",
    val fontFamily: SubtitleFont = SubtitleFont.DEFAULT,
    val backgroundOpacity: Float = 0.45f,
    val showBackgroundBox: Boolean = false,
    val softBlurBackground: Boolean = false,
    val glowEnabled: Boolean = true,
    val verticalOffsetPx: Int = 48,
    val outlineThickness: Int = 2,
    val shadowEnabled: Boolean = true,
    val delayMs: Long = 0L
)

data class PlaybackMediaInfo(
    val title: String = "",
    val sourceName: String = "",
    val containerOrFileName: String = "",
    val resolutionLabel: String = "—",
    val fpsLabel: String = "—",
    val videoCodec: String = "—",
    val videoBitrateLabel: String = "—",
    val audioCodec: String = "—",
    val audioChannelsLabel: String = "—",
    val audioSampleRateLabel: String = "—",
    val audioBitrateLabel: String = "—",
    val inputBitrateLabel: String = "—",
    val streamSizeLabel: String = "—",
    val decoderLabel: String = "—",
    val lostFrames: Int = 0,
    val isP2p: Boolean = false,
    val seeds: Int = 0,
    val peers: Int = 0,
    val downloadSpeedLabel: String = "—"
)

enum class TorrentProfile(val label: String, val description: String) {
    SOFT("Soft", "Lower memory & connections for older devices."),
    BALANCED("Balanced", "Recommended mix of speed and stability."),
    FAST("Fast", "Aggressive peer discovery and faster startup.")
}

enum class NightMode(val label: String) {
    OFF("Off"),
    LIGHT("Light"),
    MEDIUM("Medium"),
    STRONG("Strong")
}

enum class VideoScaleMode(val label: String, val description: String) {
    AUTO("Auto", "Smartly opens in Fit or Fill based on the video ratio without stretching."),
    FIT("Fit", "Shows the entire frame without cropping or stretching."),
    FILL("Fill", "Fills the screen proportionally without stretching."),
    ZOOM("Zoom", "Slightly zooms in proportionally to remove thin black bars.")
}

enum class WatchProgressSource(val label: String, val description: String) {
    NUVIO_SYNC("Nuvio Sync", "Resume with progress stored locally & synced across sessions."),
    TRAKT("Trakt", "Resume with playback progress from Trakt."),
    SIMKL("Simkl", "Resume with playback progress from Simkl.")
}

data class AppSettings(
    val decoderMode: DecoderMode = DecoderMode.AUTO,
    val streamSelectionMode: StreamSelectionMode = StreamSelectionMode.MANUAL,
    val subtitleStyle: SubtitleStyle = SubtitleStyle(),
    val p2pEnabled: Boolean = true,
    val hideTorrentStats: Boolean = false,
    val torrentProfile: TorrentProfile = TorrentProfile.FAST,
    val prebufferPercent: Float = 1.5f,
    val cacheLimitMb: Int = 2048,
    val clearCacheOnClose: Boolean = false,
    val tmdbEnrichmentEnabled: Boolean = false,
    val nightMode: NightMode = NightMode.OFF,
    val audioAmplificationDb: Int = 0,
    val keepAudioAmplification: Boolean = true,
    val watchedThresholdPercent: Int = 80,
    val watchProgressSource: WatchProgressSource = WatchProgressSource.NUVIO_SYNC,
    val videoScaleMode: VideoScaleMode = VideoScaleMode.AUTO,
    val videoBrightness: Float = 1.0f,
    val videoContrast: Float = 1.0f,
    val videoSaturation: Float = 1.0f
)

@Serializable
data class AddonCatalogDef(
    val type: String,
    val id: String,
    val name: String,
    val extraSupported: List<String> = emptyList(),
    val supportsSearch: Boolean = false
)

@Serializable
data class AddonManifest(
    val id: String,
    val name: String,
    val version: String = "1.0.0",
    val description: String = "",
    val logoUrl: String? = null,
    val resources: List<String> = emptyList(),
    val types: List<String> = emptyList(),
    val catalogs: List<AddonCatalogDef> = emptyList(),
    val idPrefixes: List<String> = emptyList()
) {
    val supportsCatalog: Boolean get() = resources.isEmpty() || resources.any { it.equals("catalog", true) }
    val supportsMeta: Boolean get() = resources.any { it.equals("meta", true) }
    val supportsStream: Boolean get() = resources.any { it.equals("stream", true) }
    val supportsSubtitles: Boolean get() = resources.any { it.equals("subtitles", true) }
}

data class AddonConfig(
    val manifestUrl: String,
    val manifest: AddonManifest,
    val isEnabled: Boolean = true,
    val sortOrder: Int = 0,
    val isDefault: Boolean = false
) {
    val baseUrl: String get() = manifestUrl.substringBefore('?').removeSuffix("/manifest.json").removeSuffix("manifest.json").trimEnd('/')
}

@Serializable
data class CatalogItem(
    val id: String,
    val type: MediaType,
    val title: String,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val logoUrl: String? = null,
    val description: String = "",
    val year: Int? = null,
    val rating: Double? = null,
    val genres: List<String> = emptyList(),
    val addonUrl: String = ""
)

@Serializable
data class CatalogRow(
    val id: String,
    val title: String,
    val addonName: String,
    val addonManifestUrl: String,
    val mediaType: MediaType,
    val catalogId: String,
    val items: List<CatalogItem>
)

data class CastMember(
    val name: String,
    val role: String = "",
    val profileUrl: String? = null
)

data class Episode(
    val id: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val title: String,
    val overview: String = "",
    val thumbnailUrl: String? = null,
    val released: String? = null
) {
    val codeLabel: String get() = "S${seasonNumber.toString().padStart(2, '0')}E${episodeNumber.toString().padStart(2, '0')}"
}

data class Season(
    val seasonNumber: Int,
    val episodes: List<Episode>
)

data class MediaDetails(
    val id: String,
    val type: MediaType,
    val title: String,
    val description: String = "",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val logoUrl: String? = null,
    val year: Int? = null,
    val runtimeMinutes: Int? = null,
    val rating: Double? = null,
    val genres: List<String> = emptyList(),
    val cast: List<CastMember> = emptyList(),
    val director: List<String> = emptyList(),
    val seasons: List<Season> = emptyList(),
    val imdbId: String? = null,
    val tmdbId: Int? = null,
    val isTmdbEnriched: Boolean = false
)

data class SubtitleTrack(
    val id: String,
    val url: String,
    val language: String,
    val label: String,
    val sourceName: String = ""
)

enum class StreamKind {
    HTTP,
    TORRENT_INFOHASH,
    MAGNET
}

data class StreamSource(
    val id: String,
    val kind: StreamKind,
    val sourceAddonName: String,
    val title: String,
    val description: String = "",
    val url: String? = null,
    val infoHash: String? = null,
    val fileIdx: Int? = null,
    val magnetUri: String? = null,
    val trackers: List<String> = emptyList(),
    val requestHeaders: Map<String, String> = emptyMap(),
    val embeddedSubtitles: List<SubtitleTrack> = emptyList(),
    val resolution: String = "Auto",
    val tags: List<String> = emptyList(),
    val sizeBytes: Long = 0L,
    val sizeLabel: String = "",
    val seeders: Int = 0
) {
    val isP2p: Boolean get() = kind == StreamKind.TORRENT_INFOHASH || kind == StreamKind.MAGNET
}

data class WatchProgress(
    val mediaId: String,
    val episodeId: String? = null,
    val mediaType: MediaType = MediaType.MOVIE,
    val title: String,
    val posterUrl: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

data class WatchedStatus(
    val mediaId: String,
    val episodeId: String? = null,
    val mediaType: MediaType = MediaType.MOVIE,
    val isWatched: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class DeviceAuthSession(
    val provider: TrackingProvider,
    val userCode: String,
    val verificationUrl: String,
    val deviceCode: String,
    val intervalSeconds: Int,
    val expiresInSeconds: Int
)

enum class TrackingProvider(val displayName: String) {
    TRAKT("Trakt"),
    SIMKL("Simkl")
}

data class TrackingAccountStatus(
    val provider: TrackingProvider,
    val isConnected: Boolean,
    val username: String? = null,
    val lastSyncedAtMs: Long? = null
)

data class TorrentStats(
    val requestId: Long = 0L,
    val isActive: Boolean = false,
    val isReady: Boolean = false,
    val statusText: String = "",
    val fileName: String = "",
    val totalBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val downloadSpeedBps: Long = 0L,
    val uploadSpeedBps: Long = 0L,
    val progressPercent: Float = 0f,
    val bufferPercent: Float = 0f,
    val seeds: Int = 0,
    val peers: Int = 0,
    val streamUrl: String? = null,
    val errorMessage: String? = null
)

data class AddonStreamStatus(
    val addonName: String,
    val isLoading: Boolean,
    val streamCount: Int = 0,
    val errorMessage: String? = null
)

data class StreamSearchProgress(
    val streams: List<StreamSource> = emptyList(),
    val statuses: List<AddonStreamStatus> = emptyList(),
    val isAnyLoading: Boolean = false
)

data class PlaybackRequest(
    val mediaId: String,
    val mediaType: MediaType,
    val title: String,
    val subtitle: String? = null,
    val episodeId: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val imdbId: String? = null,
    val tmdbId: Int? = null,
    val posterUrl: String? = null,
    val stream: StreamSource,
    val externalSubtitles: List<SubtitleTrack> = emptyList(),
    val startPositionMs: Long = 0L
)
