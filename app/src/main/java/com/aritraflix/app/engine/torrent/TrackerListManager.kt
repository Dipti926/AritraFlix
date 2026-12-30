package com.aritraflix.app.engine.torrent

import android.content.Context
import com.aritraflix.app.core.Constants
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

data class TrackerListStatus(
    val domainCount: Int = 0,
    val ipCount: Int = 0,
    val totalCount: Int = Constants.DEFAULT_TRACKERS.size,
    val lastUpdatedAtMs: Long = 0L,
    val isRefreshing: Boolean = false,
    val lastError: String? = null
)

/**
 * Daily-updated public BitTorrent tracker manager backed by `ngosang/trackerslist`.
 *
 * Fetches BOTH the domain list (`trackers_best.txt`) and the IP-based list
 * (`trackers_best_ip.txt`) to bypass ISP DNS blocks, persists them locally, and refreshes
 * at most once every 24 hours in the foreground (zero background alarms/battery drain).
 *
 * Falls back instantly to the verified bundled list in [Constants.DEFAULT_TRACKERS] on
 * first launch or when offline.
 */
@Singleton
class TrackerListManager @Inject constructor(
    @ApplicationContext context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val refreshMutex = Mutex()

    @Volatile
    private var cachedDomainTrackers: List<String> = loadSavedList(KEY_DOMAIN_TRACKERS)

    @Volatile
    private var cachedIpTrackers: List<String> = loadSavedList(KEY_IP_TRACKERS)

    @Volatile
    private var lastUpdatedAtMs: Long = prefs.getLong(KEY_LAST_UPDATED_MS, 0L)

    private val _status = MutableStateFlow(buildStatus(isRefreshing = false, error = null))
    val status: StateFlow<TrackerListStatus> = _status.asStateFlow()

    /**
     * Returns deduplicated active trackers interleaving IP-based trackers (bypass DNS blocks)
     * with domain trackers, always including the bundled fallback array so cold starts connect fast.
     */
    fun getActiveTrackers(): List<String> =
        interleaveAndDeduplicate(
            ipTrackers = cachedIpTrackers,
            domainTrackers = cachedDomainTrackers,
            fallbackTrackers = Constants.DEFAULT_TRACKERS
        )

    /** Refreshes trackers only when the cached list is missing or older than 24 hours. */
    suspend fun refreshIfStale(nowMs: Long = System.currentTimeMillis()) {
        val hasCached = cachedDomainTrackers.isNotEmpty() || cachedIpTrackers.isNotEmpty()
        if (hasCached && nowMs - lastUpdatedAtMs < REFRESH_INTERVAL_MS) return
        refreshNow()
    }

    /** Manually refreshes both domain and IP tracker lists immediately. */
    suspend fun refreshNow(): Result<TrackerListStatus> = withContext(Dispatchers.IO) {
        refreshMutex.withLock {
            _status.value = buildStatus(isRefreshing = true, error = null)
            try {
                val domains = fetchFirstAvailable(DOMAIN_LIST_URLS)?.let(::parseTrackerList).orEmpty()
                val ips = fetchFirstAvailable(IP_LIST_URLS)?.let(::parseTrackerList).orEmpty()

                if (domains.isEmpty() && ips.isEmpty()) {
                    val err = "Could not reach tracker mirrors; keeping cached/built-in trackers."
                    _status.value = buildStatus(isRefreshing = false, error = err)
                    return@withLock Result.failure(IllegalStateException(err))
                }

                if (domains.isNotEmpty()) cachedDomainTrackers = domains
                if (ips.isNotEmpty()) cachedIpTrackers = ips
                lastUpdatedAtMs = System.currentTimeMillis()

                prefs.edit()
                    .putString(KEY_DOMAIN_TRACKERS, cachedDomainTrackers.joinToString("\n"))
                    .putString(KEY_IP_TRACKERS, cachedIpTrackers.joinToString("\n"))
                    .putLong(KEY_LAST_UPDATED_MS, lastUpdatedAtMs)
                    .apply()

                val updated = buildStatus(isRefreshing = false, error = null)
                _status.value = updated
                Result.success(updated)
            } catch (t: Throwable) {
                val err = t.message?.takeIf { it.isNotBlank() } ?: "Tracker refresh failed."
                _status.value = buildStatus(isRefreshing = false, error = err)
                Result.failure(t)
            }
        }
    }

    private fun fetchFirstAvailable(urls: List<String>): String? {
        for (url in urls) {
            val body = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "AritraFlix")
                    .build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) null else resp.body?.string()
                }
            }.getOrNull()
            if (!body.isNullOrBlank()) return body
        }
        return null
    }

    private fun loadSavedList(key: String): List<String> =
        parseTrackerList(prefs.getString(key, null).orEmpty())

    private fun buildStatus(isRefreshing: Boolean, error: String?): TrackerListStatus =
        TrackerListStatus(
            domainCount = cachedDomainTrackers.size,
            ipCount = cachedIpTrackers.size,
            totalCount = getActiveTrackers().size,
            lastUpdatedAtMs = lastUpdatedAtMs,
            isRefreshing = isRefreshing,
            lastError = error
        )

    companion object {
        private const val PREFS_NAME = "aritraflix_tracker_cache"
        private const val KEY_DOMAIN_TRACKERS = "domain_trackers"
        private const val KEY_IP_TRACKERS = "ip_trackers"
        private const val KEY_LAST_UPDATED_MS = "last_updated_ms"
        const val REFRESH_INTERVAL_MS = 24L * 60L * 60L * 1000L

        val DOMAIN_LIST_URLS = listOf(
            "https://raw.githubusercontent.com/ngosang/trackerslist/master/trackers_best.txt",
            "https://cdn.jsdelivr.net/gh/ngosang/trackerslist@master/trackers_best.txt"
        )

        val IP_LIST_URLS = listOf(
            "https://raw.githubusercontent.com/ngosang/trackerslist/master/trackers_best_ip.txt",
            "https://cdn.jsdelivr.net/gh/ngosang/trackerslist@master/trackers_best_ip.txt"
        )

        private val validSchemes = listOf("udp://", "http://", "https://", "wss://")

        /** Parses newline-delimited tracker lists, ignoring blanks/comments and deduplicating. */
        fun parseTrackerList(rawText: String): List<String> {
            val seen = LinkedHashSet<String>()
            val out = mutableListOf<String>()
            rawText.lineSequence().forEach { line ->
                val clean = line.trim()
                if (clean.isEmpty() || clean.startsWith("#")) return@forEach
                val lower = clean.lowercase()
                if (validSchemes.none { lower.startsWith(it) }) return@forEach
                if (seen.add(lower)) {
                    out.add(clean)
                }
            }
            return out
        }

        /**
         * Interleaves IP-based trackers (bypass DNS blocks) and domain trackers so the first
         * batch inside any magnet URI always mixes both resilient paths.
         */
        fun interleaveAndDeduplicate(
            ipTrackers: List<String>,
            domainTrackers: List<String>,
            fallbackTrackers: List<String>
        ): List<String> {
            val seen = LinkedHashSet<String>()
            val out = mutableListOf<String>()
            fun addUnique(url: String) {
                val clean = url.trim()
                if (clean.isEmpty()) return
                val lower = clean.lowercase()
                if (validSchemes.none { lower.startsWith(it) }) return
                if (seen.add(lower)) out.add(clean)
            }

            // Always seed with top verified fallbacks first, interleaved with live IP & domain lists
            val maxLen = maxOf(ipTrackers.size, domainTrackers.size)
            for (i in 0 until maxLen) {
                if (i < domainTrackers.size) addUnique(domainTrackers[i])
                if (i < ipTrackers.size) addUnique(ipTrackers[i])
            }
            fallbackTrackers.forEach(::addUnique)
            return out
        }
    }
}
