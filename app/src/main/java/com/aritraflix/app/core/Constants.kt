package com.aritraflix.app.core

/**
 * Central application constants.
 *
 * Swap [DEFAULT_HOME_CATALOG_URL] if you want a different default Stremio/Nuvio catalog add-on.
 * No copyrighted stream links or torrent indexers are bundled in this app.
 */
object Constants {
    /** Pre-configured default active home catalog source on first launch. */
    const val DEFAULT_HOME_CATALOG_ID = "nuvio-catalog-default"
    const val DEFAULT_HOME_CATALOG_URL = "https://catalog.nuvio.tv/manifest.json"
    const val DEFAULT_HOME_CATALOG_NAME = "Nuvio Catalog"
    const val PUBLIC_OPENSUBTITLES_V3_BASE_URL = "https://opensubtitles-v3.strem.io"
    const val PUBLIC_CINEMETA_BASE_URL = "https://v3-cinemeta.strem.io"

    /** Tracking & Metadata API base URLs */
    const val TRAKT_BASE_URL = "https://api.trakt.tv/"
    const val TRAKT_AUTH_BASE_URL = "https://auth.trakt.tv/"
    const val TRAKT_API_VERSION = "2"
    const val SIMKL_BASE_URL = "https://api.simkl.com/"
    const val SIMKL_OAUTH2_SCOPE = "media:read media:write"
    const val GOOGLE_DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    const val GOOGLE_DRIVE_FILES_URL = "https://www.googleapis.com/drive/v3/files"
    const val GOOGLE_DRIVE_UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
    const val GOOGLE_CLOUD_SYNC_FILENAME = "aritraflix_cloud_sync_v1.json"
    const val APP_CERT_SHA1 = "6E:02:C8:B0:88:0B:26:FE:ED:F1:76:09:3F:BE:C9:06:1B:B0:30:A6"
    const val TMDB_BASE_URL = "https://api.themoviedb.org/3/"
    const val TMDB_IMAGE_BASE_W500 = "https://image.tmdb.org/t/p/w500"
    const val TMDB_IMAGE_BASE_W780 = "https://image.tmdb.org/t/p/w780"
    const val TMDB_IMAGE_BASE_ORIGINAL = "https://image.tmdb.org/t/p/original"
    const val METAHUB_POSTER_BASE = "https://images.metahub.space/poster/medium"

    /** Scrobble watched threshold defaults */
    const val WATCHED_THRESHOLD_PERCENT = 80.0
    const val WATCHED_THRESHOLD_MIN = 50
    const val WATCHED_THRESHOLD_MAX = 95

    /** Audio boost & delay limits */
    const val AUDIO_AMP_MIN_DB = -6
    const val AUDIO_AMP_MAX_DB = 12
    const val AUDIO_DELAY_STEP_MS = 100L
    const val AUDIO_DELAY_MIN_MS = -5000L
    const val AUDIO_DELAY_MAX_MS = 5000L

    /** Player UI timings */
    const val PLAYER_CONTROLS_AUTOHIDE_MS = 3_000L

    /** P2P Torrent engine defaults */
    const val TORRENT_NOTIFICATION_CHANNEL_ID = "aritraflix_p2p_channel"
    const val TORRENT_NOTIFICATION_ID = 4102
    const val DEFAULT_PREBUFFER_PERCENT = 1.5f
    const val DEFAULT_CACHE_LIMIT_MB = 2048
    /** Comfortable buffer for remote HTTPS streams. */
    const val DEFAULT_NETWORK_CACHING_MS = 1200
    const val DEFAULT_FILE_CACHING_MS = 600
    /** Ultra-low-latency buffer for local 127.0.0.1 P2P proxy streams for fastest start-to-play. */
    const val LOOPBACK_NETWORK_CACHING_MS = 500
    const val LOOPBACK_FILE_CACHING_MS = 250

    /** Standard public BitTorrent DHT bootstrap nodes for peer discovery. */
    val DEFAULT_DHT_ROUTERS = listOf(
        "router.bittorrent.com:6881",
        "router.utorrent.com:6881",
        "dht.transmissionbt.com:6881",
        "dht.libtorrent.org:25401"
    )

    /** Fast public BitTorrent trackers appended to magnets/infoHashes so peer discovery does not stall on cold DHT. */
    val DEFAULT_TRACKERS = listOf(
        "udp://tracker.opentrackr.org:1337/announce",
        "udp://open.demonii.com:1337/announce",
        "udp://open.stealth.si:80/announce",
        "udp://tracker.torrent.eu.org:451/announce",
        "udp://exodus.desync.com:6969/announce",
        "udp://explodie.org:6969/announce",
        "udp://tracker.tiny-vps.com:6969/announce",
        "udp://tracker.dler.org:6969/announce",
        "udp://zer0day.ch:1337/announce",
        "udp://tracker.qu.ax:6969/announce",
        "http://tracker.renfei.net:8080/announce"
    )
}
