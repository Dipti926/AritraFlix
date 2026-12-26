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

    /** Tracking & Metadata API base URLs */
    const val TRAKT_BASE_URL = "https://api.trakt.tv/"
    const val TRAKT_API_VERSION = "2"
    const val SIMKL_BASE_URL = "https://api.simkl.com/"
    const val TMDB_BASE_URL = "https://api.themoviedb.org/3/"
    const val TMDB_IMAGE_BASE_W500 = "https://image.tmdb.org/t/p/w500"
    const val TMDB_IMAGE_BASE_ORIGINAL = "https://image.tmdb.org/t/p/original"

    /** Scrobble watched threshold (80%) */
    const val WATCHED_THRESHOLD_PERCENT = 80.0

    /** P2P Torrent engine defaults */
    const val TORRENT_NOTIFICATION_CHANNEL_ID = "aritraflix_p2p_channel"
    const val TORRENT_NOTIFICATION_ID = 4102
    const val DEFAULT_PREBUFFER_PERCENT = 3.0f
    const val DEFAULT_CACHE_LIMIT_MB = 2048
    const val DEFAULT_NETWORK_CACHING_MS = 1800
    const val DEFAULT_FILE_CACHING_MS = 1000

    /** Standard public BitTorrent DHT bootstrap nodes & tracker list fallback for peer discovery. */
    val DEFAULT_DHT_ROUTERS = listOf(
        "router.bittorrent.com:6881",
        "router.utorrent.com:6881",
        "dht.transmissionbt.com:6881",
        "dht.libtorrent.org:25401"
    )
}
