package com.aritraflix.app.engine.torrent

import android.content.Context
import com.aritraflix.app.core.Constants
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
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
    /** Trackers that answered the last on-device speed test, and the fastest answer. */
    val responsiveCount: Int = 0,
    val fastestMs: Long = 0L,
    val lastUpdatedAtMs: Long = 0L,
    val isRefreshing: Boolean = false,
    val lastError: String? = null
)

/**
 * Daily-updated public BitTorrent tracker manager backed by `ngosang/trackerslist` and newTrackon.
 *
 * Fetches the domain list (`trackers_best.txt`), the IP-based list (`trackers_best_ip.txt`, which
 * bypasses ISP DNS blocks) and newTrackon's currently-stable list, persists them locally, and
 * refreshes at most once every 24 hours in the foreground (zero background alarms/battery drain).
 *
 * The merged list is then speed-tested from this device by [TrackerProber]. Torrents are announced
 * only to the fastest trackers that really answer, which finds peers sooner and avoids waking the
 * radio for dead ones.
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
    private val probeMutex = Mutex()
    private val prober = TrackerProber()

    @Volatile
    private var cachedDomainTrackers: List<String> = loadSavedList(KEY_DOMAIN_TRACKERS)

    @Volatile
    private var cachedIpTrackers: List<String> = loadSavedList(KEY_IP_TRACKERS)

    @Volatile
    private var lastUpdatedAtMs: Long = prefs.getLong(KEY_LAST_UPDATED_MS, 0L)

    /** Fastest first; empty until a speed test has succeeded. */
    @Volatile
    private var rankedTrackers: List<String> = loadSavedList(KEY_RANKED_TRACKERS)

    @Volatile
    private var lastProbedAtMs: Long = prefs.getLong(KEY_LAST_PROBED_MS, 0L)

    @Volatile
    private var fastestMs: Long = prefs.getLong(KEY_FASTEST_MS, 0L)

    private val _status = MutableStateFlow(buildStatus(isRefreshing = false, error = null))
    val status: StateFlow<TrackerListStatus> = _status.asStateFlow()

    /**
     * The trackers to announce to: the fastest ones from the last speed test, or the whole merged
     * list when nothing has been measured yet (first launch, or a network that drops UDP).
     */
    fun getActiveTrackers(): List<String> = rankedTrackers.ifEmpty { getCandidateTrackers() }

    /**
     * Every known tracker, interleaving IP-based trackers (bypass DNS blocks) with domain trackers
     * and always including the bundled fallback array.
     */
    private fun getCandidateTrackers(): List<String> =
        interleaveAndDeduplicate(
            ipTrackers = cachedIpTrackers,
            domainTrackers = cachedDomainTrackers,
            fallbackTrackers = Constants.DEFAULT_TRACKERS
        )

    /** Refreshes the lists when older than 24 hours and the speed test when older than 6 hours. */
    suspend fun refreshIfStale(nowMs: Long = System.currentTimeMillis()) {
        val hasCached = cachedDomainTrackers.isNotEmpty() || cachedIpTrackers.isNotEmpty()
        if (!hasCached || nowMs - lastUpdatedAtMs >= REFRESH_INTERVAL_MS) downloadLists()
        if (nowMs - lastProbedAtMs >= PROBE_INTERVAL_MS) rankBySpeed()
    }

    /** Manually downloads the tracker lists and speed-tests them immediately. */
    suspend fun refreshNow(): Result<TrackerListStatus> {
        val result = downloadLists()
        // Even with the download blocked, re-ranking the cached list is worthwhile.
        rankBySpeed()
        return result.map { _status.value }
    }

    private suspend fun rankBySpeed() = probeMutex.withLock {
        val measured = runCatching { prober.probe(getCandidateTrackers()) }
            .onFailure { if (it is CancellationException) throw it }
            .getOrDefault(emptyList())
        val ranked = pickFastest(measured)
        // Offline, or a network that drops UDP: keep what worked before and try again next time.
        if (ranked.isEmpty()) return@withLock
        rankedTrackers = ranked
        fastestMs = measured.minOf { it.rttMs }
        lastProbedAtMs = System.currentTimeMillis()
        prefs.edit()
            .putString(KEY_RANKED_TRACKERS, ranked.joinToString("\n"))
            .putLong(KEY_FASTEST_MS, fastestMs)
            .putLong(KEY_LAST_PROBED_MS, lastProbedAtMs)
            .apply()
        _status.value = buildStatus(isRefreshing = false, error = _status.value.lastError)
    }

    private suspend fun downloadLists(): Result<TrackerListStatus> = withContext(Dispatchers.IO) {
        refreshMutex.withLock {
            _status.value = buildStatus(isRefreshing = true, error = null)
            try {
                val best = fetchFirstAvailable(DOMAIN_LIST_URLS)?.let(::parseTrackerList).orEmpty()
                val stable = fetchFirstAvailable(listOf(STABLE_LIST_URL))?.let(::parseTrackerList).orEmpty()
                val domains = (best + stable).distinctBy { it.lowercase() }.take(MAX_DOMAIN_CANDIDATES)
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
            } catch (ce: CancellationException) {
                _status.value = buildStatus(isRefreshing = false, error = null)
                throw ce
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
            responsiveCount = rankedTrackers.size,
            fastestMs = fastestMs,
            lastUpdatedAtMs = lastUpdatedAtMs,
            isRefreshing = isRefreshing,
            lastError = error
        )

    companion object {
        private const val PREFS_NAME = "aritraflix_tracker_cache"
        private const val KEY_DOMAIN_TRACKERS = "domain_trackers"
        private const val KEY_IP_TRACKERS = "ip_trackers"
        private const val KEY_LAST_UPDATED_MS = "last_updated_ms"
        private const val KEY_RANKED_TRACKERS = "ranked_trackers"
        private const val KEY_LAST_PROBED_MS = "last_probed_ms"
        private const val KEY_FASTEST_MS = "fastest_ms"
        const val REFRESH_INTERVAL_MS = 24L * 60L * 60L * 1000L
        const val PROBE_INTERVAL_MS = 6L * 60L * 60L * 1000L

        /** Enough to cover the public swarm; more only adds announce traffic. */
        const val MAX_RANKED_TRACKERS = 20
        private const val MIN_UDP_ANSWERS = 3
        /** Kept for networks that later drop UDP. */
        private const val MAX_HTTP_TRACKERS = 4
        private const val MAX_DOMAIN_CANDIDATES = 60

        /** Trackers with at least 95% uptime, as monitored by newTrackon. */
        const val STABLE_LIST_URL = "https://newtrackon.com/api/stable"

        val DOMAIN_LIST_URLS = listOf(
            "https://raw.githubusercontent.com/ngosang/trackerslist/master/trackers_best.txt",
            "https://cdn.jsdelivr.net/gh/ngosang/trackerslist@master/trackers_best.txt"
        )

        val IP_LIST_URLS = listOf(
            "https://raw.githubusercontent.com/ngosang/trackerslist/master/trackers_best_ip.txt",
            "https://cdn.jsdelivr.net/gh/ngosang/trackerslist@master/trackers_best_ip.txt"
        )

        /**
         * Orders measured trackers fastest first, drops aliases of the same server (a domain and its
         * IP entry) and caps the list. UDP trackers come first: they proved they speak the protocol,
         * an HTTP one only accepted a connection. Returns nothing when too few UDP trackers answered
         * to trust the measurement.
         */
        fun pickFastest(measured: List<TrackerLatency>): List<String> {
            val (udp, http) = measured.sortedBy { it.rttMs }
                .distinctBy { it.url.substringBefore("://").lowercase() + it.endpoint }
                .partition { it.url.startsWith("udp://", ignoreCase = true) }
            if (udp.size < MIN_UDP_ANSWERS) return emptyList()
            val backups = http.take(MAX_HTTP_TRACKERS)
            return (udp.take(MAX_RANKED_TRACKERS - backups.size) + backups).map { it.url }
        }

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
