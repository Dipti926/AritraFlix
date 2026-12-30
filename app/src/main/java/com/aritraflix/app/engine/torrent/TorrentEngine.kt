package com.aritraflix.app.engine.torrent

import android.app.ActivityManager
import android.content.Context
import com.aritraflix.app.core.Constants
import com.aritraflix.app.core.FormatUtils
import com.aritraflix.app.domain.model.StreamSource
import com.aritraflix.app.domain.model.TorrentProfile
import com.aritraflix.app.domain.model.TorrentStats
import com.nuvio.engine.NuvioEngine
import com.nuvio.engine.NuvioEngineConfig
import com.nuvio.engine.NuvioStorageMode
import com.nuvio.engine.NuvioStream
import com.nuvio.engine.NuvioStreamMode
import com.nuvio.engine.NuvioTorrentProfile
import com.nuvio.engine.NuvioUploadMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Crash-free P2P torrent streaming engine powered by **Nuvio Engine v0.1.9** (`libnuvio_engine.so`).
 *
 * Why this replaced `libtorrent4j` + `NanoHTTPD`:
 * - Built without `libdatachannel`/`libjuice` (`RTC worker` / `juice poll`), eliminating Android 15/16
 *   Scudo `SIGABRT` native crashes (`aldenml/libtorrent4j#316`).
 * - Uses POSIX disk I/O with file caching, eliminating Android 15 MediaProvider FUSE `mmap` aborts
 *   (`aldenml/libtorrent4j#317`).
 * - Links only `libc.so`, `libm.so`, `libdl.so` (zero native conflict with `libmpv.so`).
 * - Includes native playback-aware piece scheduling, block-start, connect boost, and loopback HTTP
 *   `Range` streaming built directly into C++20.
 * - `arm64-v8a` binary is 16KB (`0x4000`) ELF page-aligned.
 */
@Singleton
class TorrentEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val trackerListManager: TrackerListManager
) {
    private data class EngineConfigKey(
        val profile: TorrentProfile,
        val cacheLimitMb: Int
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val generationCounter = AtomicLong(0L)

    private val _stats = MutableStateFlow(TorrentStats())
    val stats: StateFlow<TorrentStats> = _stats.asStateFlow()

    val stateDir: File by lazy {
        File(context.noBackupFilesDir, "nuvio-engine-state").apply { runCatching { mkdirs() } }
    }

    val cacheDir: File by lazy {
        File(context.cacheDir, "nuvio-engine").apply { runCatching { mkdirs() } }
    }

    @Volatile
    private var engine: NuvioEngine? = null
    private var engineConfigKey: EngineConfigKey? = null
    private var activeStream: NuvioStream? = null
    private var activeTorrentId: String? = null
    private var activeStreamTitle: String = "P2P Stream"
    private var activeRequestId: Long = 0L
    private var statsJob: Job? = null
    private var backgroundIdleShutdownJob: Job? = null
    private val knownTorrentIds = mutableSetOf<String>()

    fun beginRequest(): Long {
        val reqId = generationCounter.incrementAndGet()
        _stats.value = TorrentStats(
            requestId = reqId,
            isActive = true,
            isReady = false,
            statusText = "Starting P2P engine…"
        )
        return reqId
    }

    fun stopAsync(clearCache: Boolean = false) {
        scope.launch {
            runCatching { stop(clearCache) }
        }
    }

    /**
     * Releases idle peer/DHT connections immediately when the app leaves the foreground.
     * If a stream is active, cancels UI stats polling immediately and shuts down the engine
     * after a 60-second background grace period so paused/forgotten streams never drain battery.
     */
    fun onAppBackgrounded() {
        statsJob?.cancel()
        statsJob = null
        backgroundIdleShutdownJob?.cancel()
        backgroundIdleShutdownJob = scope.launch {
            val hasStream = mutex.withLock { activeStream != null }
            if (!hasStream) {
                mutex.withLock {
                    if (activeStream == null) {
                        engine?.let { runCatching { it.shutdown() } }
                        engine = null
                        engineConfigKey = null
                        knownTorrentIds.clear()
                    }
                }
                return@launch
            }
            delay(BACKGROUND_IDLE_SHUTDOWN_MS)
            mutex.withLock {
                stopActiveStreamLocked(removeTorrent = false)
                engine?.let { runCatching { it.shutdown() } }
                engine = null
                engineConfigKey = null
                knownTorrentIds.clear()
                _stats.value = TorrentStats(isActive = false)
            }
            TorrentEngineService.stop(context, clearCache = false)
        }
    }

    fun onAppForegrounded() {
        backgroundIdleShutdownJob?.cancel()
        backgroundIdleShutdownJob = null
        scope.launch {
            runCatching { trackerListManager.refreshIfStale() }
            mutex.withLock {
                val e = engine
                val s = activeStream
                if (e != null && s != null && statsJob?.isActive != true) {
                    startStatsPolling(e, s, activeRequestId, activeStreamTitle)
                }
            }
        }
    }

    suspend fun startStream(
        source: StreamSource,
        prebufferPercent: Float,
        cacheLimitMb: Int,
        requestId: Long? = null,
        torrentProfile: TorrentProfile = TorrentProfile.FAST
    ) = withContext(Dispatchers.IO) {
        val myGen = requestId ?: generationCounter.incrementAndGet()
        val liveTrackers = trackerListManager.getActiveTrackers()
        val magnet = buildMagnetUri(source, extraTrackers = liveTrackers) ?: run {
            publishIfCurrent(myGen) {
                TorrentStats(
                    requestId = myGen,
                    isActive = false,
                    errorMessage = "Invalid stream: missing valid infoHash or magnet URI."
                )
            }
            return@withContext
        }
        val canonicalHex = extractCanonicalHexHash(source) ?: run {
            publishIfCurrent(myGen) {
                TorrentStats(
                    requestId = myGen,
                    isActive = false,
                    errorMessage = "Invalid stream: could not parse BitTorrent infoHash."
                )
            }
            return@withContext
        }

        try {
            mutex.withLock {
                if (generationCounter.get() != myGen) return@withContext
                stopActiveStreamLocked(removeTorrent = false)

                publishIfCurrent(myGen) {
                    TorrentStats(
                        requestId = myGen,
                        isActive = true,
                        isReady = false,
                        statusText = "Initializing P2P engine…"
                    )
                }

                val activeEngine = ensureEngineLocked(torrentProfile, cacheLimitMb)
                if (generationCounter.get() != myGen) return@withContext

                val reused = canonicalHex in knownTorrentIds
                publishIfCurrent(myGen) {
                    TorrentStats(
                        requestId = myGen,
                        isActive = true,
                        isReady = false,
                        statusText = if (reused) "Preparing stream…" else "Connecting to trackers & peers…"
                    )
                }

                var torrentId = if (reused) {
                    canonicalHex
                } else {
                    withTimeoutOrNull(METADATA_TIMEOUT_MS) {
                        activeEngine.addMagnet(magnet)
                    }?.also { knownTorrentIds.add(it) }
                        ?: throw IllegalStateException("Timed out fetching torrent metadata (no responsive peers).")
                }
                if (generationCounter.get() != myGen) return@withContext

                publishIfCurrent(myGen) {
                    TorrentStats(
                        requestId = myGen,
                        isActive = true,
                        isReady = false,
                        statusText = "Starting local stream server…"
                    )
                }

                val stream = prepareStreamWithRecovery(
                    activeEngine = activeEngine,
                    initialTorrentId = torrentId,
                    canonicalHex = canonicalHex,
                    magnet = magnet,
                    source = source,
                    wasReused = reused,
                    myGen = myGen
                )
                torrentId = stream.torrentId

                if (generationCounter.get() != myGen) {
                    withContext(NonCancellable) {
                        runCatching { activeEngine.stopStream(stream.id) }
                    }
                    return@withContext
                }

                activeStream = stream
                activeTorrentId = torrentId
                activeStreamTitle = source.title.ifBlank { "P2P Stream" }
                activeRequestId = myGen

                val agg = activeEngine.stats.value
                publishIfCurrent(myGen) {
                    TorrentStats(
                        requestId = myGen,
                        isActive = true,
                        isReady = true,
                        statusText = "Streaming (${agg.connectedSeeds} seeds · ${agg.connectedPeers} peers)",
                        fileName = activeStreamTitle,
                        totalBytes = stream.fileSize,
                        downloadSpeedBps = agg.downloadRateBytesPerSecond,
                        uploadSpeedBps = agg.uploadRateBytesPerSecond,
                        seeds = agg.connectedSeeds,
                        peers = agg.connectedPeers,
                        streamUrl = stream.url
                    )
                }

                startStatsPolling(activeEngine, stream, myGen, activeStreamTitle)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            publishIfCurrent(myGen) {
                TorrentStats(
                    requestId = myGen,
                    isActive = false,
                    errorMessage = "Could not start P2P stream: ${t.message ?: "unexpected error"}"
                )
            }
        }
    }

    private suspend fun prepareStreamWithRecovery(
        activeEngine: NuvioEngine,
        initialTorrentId: String,
        canonicalHex: String,
        magnet: String,
        source: StreamSource,
        wasReused: Boolean,
        myGen: Long
    ): NuvioStream {
        var torrentId = initialTorrentId
        var didReAdd = !wasReused
        var lastError: Throwable? = null
        val fileIdx = source.fileIdx?.takeIf { it >= 0 }
        val titleHint = source.title.takeIf { it.isNotBlank() }

        for (attempt in 0..3) {
            if (generationCounter.get() != myGen) {
                throw CancellationException("P2P request superseded")
            }
            try {
                return activeEngine.prepareStream(
                    torrentId = torrentId,
                    fileIndex = fileIdx,
                    filenameHint = titleHint,
                    minimumContiguousBytes = 0L,
                    mode = NuvioStreamMode.PLAYBACK
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                lastError = t
                val msg = t.message.orEmpty().lowercase()
                val isMetadataOrMissing = msg.contains("metadata") ||
                    msg.contains("not ready") ||
                    msg.contains("not found") ||
                    msg.contains("unknown torrent")
                if (!isMetadataOrMissing || attempt >= 3) throw t

                if (!didReAdd) {
                    didReAdd = true
                    knownTorrentIds.remove(canonicalHex)
                    publishIfCurrent(myGen) {
                        TorrentStats(
                            requestId = myGen,
                            isActive = true,
                            isReady = false,
                            statusText = "Refreshing torrent metadata…"
                        )
                    }
                    runCatching { activeEngine.removeTorrent(canonicalHex) }
                    torrentId = withTimeoutOrNull(METADATA_TIMEOUT_MS) {
                        activeEngine.addMagnet(magnet)
                    }?.also { knownTorrentIds.add(it) }
                        ?: throw IllegalStateException("Timed out fetching torrent metadata (no responsive peers).")
                } else {
                    publishIfCurrent(myGen) {
                        TorrentStats(
                            requestId = myGen,
                            isActive = true,
                            isReady = false,
                            statusText = "Waiting for torrent metadata…"
                        )
                    }
                    delay(450L * (attempt + 1))
                }
            }
        }
        throw lastError ?: IllegalStateException("torrent metadata not ready")
    }

    suspend fun stop(clearCache: Boolean = false) = withContext(NonCancellable + Dispatchers.IO) {
        backgroundIdleShutdownJob?.cancel()
        backgroundIdleShutdownJob = null
        mutex.withLock {
            generationCounter.incrementAndGet()
            stopActiveStreamLocked(removeTorrent = clearCache)
            if (clearCache) {
                clearCacheLocked()
            }
            _stats.value = TorrentStats(isActive = false)
        }
    }

    suspend fun clearCache(): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            clearCacheLocked()
        }
    }

    fun getCacheSizeBytes(): Long = runCatching {
        val activeEngine = engine
        if (activeEngine != null) {
            val reported = activeEngine.stats.value.diskCacheUsedBytes
            if (reported > 0L) return@runCatching reported
        }
        val payloadDir = File(cacheDir, "payload")
        if (payloadDir.exists()) computeDirSize(payloadDir) else computeDirSize(cacheDir)
    }.getOrDefault(0L)

    private suspend fun clearCacheLocked() {
        val activeEngine = engine
        if (activeEngine != null) {
            runCatching { activeEngine.reclaimDiskCache(0L) }
        }
        if (activeStream == null) {
            runCatching {
                File(cacheDir, "payload").listFiles()?.forEach { it.deleteRecursively() }
                cacheDir.listFiles()?.forEach { it.deleteRecursively() }
            }
            knownTorrentIds.clear()
        }
    }

    private suspend fun stopActiveStreamLocked(removeTorrent: Boolean) {
        statsJob?.cancel()
        statsJob = null
        val prevStream = activeStream
        val prevTorrent = activeTorrentId
        val activeEngine = engine
        activeStream = null
        activeTorrentId = null

        if (activeEngine != null && prevStream != null) {
            runCatching { activeEngine.stopStream(prevStream.id) }
        }
        if (removeTorrent && activeEngine != null && prevTorrent != null) {
            runCatching { activeEngine.removeTorrent(prevTorrent) }
            knownTorrentIds.remove(prevTorrent)
        }
    }

    private suspend fun ensureEngineLocked(profile: TorrentProfile, cacheLimitMb: Int): NuvioEngine {
        val desiredKey = EngineConfigKey(profile = profile, cacheLimitMb = cacheLimitMb)
        val current = engine
        if (current != null && engineConfigKey == desiredKey) {
            return current
        }
        if (current != null) {
            stopActiveStreamLocked(removeTorrent = false)
            runCatching { current.shutdown() }
            engine = null
            engineConfigKey = null
            knownTorrentIds.clear()
        }

        check(stateDir.mkdirs() || stateDir.isDirectory) { "Could not create P2P state directory." }
        check(cacheDir.mkdirs() || cacheDir.isDirectory) { "Could not create P2P cache directory." }

        val storageMode = if (cacheLimitMb <= 0) NuvioStorageMode.Memory else NuvioStorageMode.Disk
        val diskBytes = if (cacheLimitMb <= 0) 0L else cacheLimitMb.toLong().coerceAtLeast(512L) * 1024L * 1024L
        val nuvioProfile = when (profile) {
            TorrentProfile.SOFT -> NuvioTorrentProfile.Soft
            TorrentProfile.BALANCED -> NuvioTorrentProfile.Balanced
            TorrentProfile.FAST -> NuvioTorrentProfile.Fast
        }

        val (uploadMode, uploadLimitBps) = when (profile) {
            TorrentProfile.SOFT -> NuvioUploadMode.Disabled to 0L
            TorrentProfile.BALANCED -> NuvioUploadMode.Limited to 64L * 1024L
            TorrentProfile.FAST -> NuvioUploadMode.Limited to 256L * 1024L
        }

        val created = NuvioEngine.create(
            NuvioEngineConfig(
                dataDirectory = stateDir,
                cacheDirectory = cacheDir,
                diskCacheCapacityBytes = diskBytes,
                storageMode = storageMode,
                memoryStorageCapacityBytes = computeMemoryStorageBytes(),
                torrentProfile = nuvioProfile,
                uploadMode = uploadMode,
                uploadLimitBytesPerSecond = uploadLimitBps,
                streamInactivityTimeoutMilliseconds = 0
            )
        )
        engine = created
        engineConfigKey = desiredKey
        return created
    }

    private fun startStatsPolling(
        activeEngine: NuvioEngine,
        stream: NuvioStream,
        myGen: Long,
        displayTitle: String
    ) {
        statsJob?.cancel()
        statsJob = scope.launch {
            while (isActive && generationCounter.get() == myGen) {
                var isBuffered = false
                runCatching {
                    val sStats = activeEngine.currentStreamStats(stream.id)
                    val agg = activeEngine.stats.value
                    val seeds = maxOf(sStats.connectedSeeds, agg.connectedSeeds)
                    val peers = maxOf(sStats.connectedPeers, agg.connectedPeers)
                    val dlRate = if (sStats.downloadRateBytesPerSecond > 0L) {
                        sStats.downloadRateBytesPerSecond
                    } else agg.downloadRateBytesPerSecond
                    val bufferPct = (sStats.bufferProgress * 100f).coerceIn(0f, 100f)
                    val totalPct = (sStats.fileProgress * 100f).coerceIn(0f, 100f)
                    isBuffered = bufferPct >= 99.9f

                    publishIfCurrent(myGen) {
                        TorrentStats(
                            requestId = myGen,
                            isActive = true,
                            isReady = true,
                            statusText = "Streaming ($seeds seeds · $peers peers)",
                            fileName = displayTitle,
                            totalBytes = sStats.fileSize.takeIf { it > 0L } ?: stream.fileSize,
                            downloadedBytes = sStats.verifiedFileBytes.coerceAtLeast(0L),
                            downloadSpeedBps = dlRate.coerceAtLeast(0L),
                            uploadSpeedBps = agg.uploadRateBytesPerSecond.coerceAtLeast(0L),
                            progressPercent = totalPct,
                            bufferPercent = bufferPct,
                            seeds = seeds,
                            peers = peers,
                            streamUrl = stream.url
                        )
                    }
                }
                delay(if (isBuffered) STATS_POLL_ACTIVE_MS else STATS_POLL_BUFFERING_MS)
            }
        }
    }

    private inline fun publishIfCurrent(reqId: Long, producer: () -> TorrentStats) {
        if (generationCounter.get() == reqId) {
            _stats.value = producer()
        }
    }

    private fun computeMemoryStorageBytes(): Long {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo()
        val lowRam = am?.isLowRamDevice ?: false
        val totalMem = if (am != null) {
            runCatching { am.getMemoryInfo(info); info.totalMem }.getOrDefault(0L)
        } else 0L
        val minBytes = 128L * 1024L * 1024L
        val maxBytes = 512L * 1024L * 1024L
        if (lowRam || totalMem <= 0L) return minBytes
        return (totalMem / 8L).coerceIn(minBytes, maxBytes)
    }

    private fun computeDirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        var sum = 0L
        dir.walkTopDown().forEach { f ->
            if (f.isFile) sum += f.length()
        }
        return sum
    }

    companion object {
        private const val METADATA_TIMEOUT_MS = 45_000L
        private const val STATS_POLL_BUFFERING_MS = 1_000L
        private const val STATS_POLL_ACTIVE_MS = 3_000L
        private const val BACKGROUND_IDLE_SHUTDOWN_MS = 60_000L
        private const val MAX_MAGNET_BYTES = 15_000
        private val btihRegex = Regex("""btih:([a-fA-F0-9]{40}|[a-zA-Z2-7]{32})""", RegexOption.IGNORE_CASE)
        private val trParamRegex = Regex("""[?&]tr=([^&]+)""", RegexOption.IGNORE_CASE)

        fun extractCanonicalHexHash(source: StreamSource): String? {
            val fromHash = FormatUtils.normalizeInfoHashToHex(source.infoHash)
            if (fromHash != null) return fromHash
            val fromMagnet = source.magnetUri
                ?.takeIf { it.startsWith("magnet:", ignoreCase = true) }
                ?.let { btihRegex.find(it)?.groupValues?.getOrNull(1) }
                ?.let { FormatUtils.normalizeInfoHashToHex(it) }
            return fromMagnet
        }

        fun extractMagnetTrackers(magnetUri: String?): List<String> {
            if (magnetUri.isNullOrBlank()) return emptyList()
            return trParamRegex.findAll(magnetUri).mapNotNull { match ->
                runCatching {
                    java.net.URLDecoder.decode(match.groupValues[1], StandardCharsets.UTF_8.name()).trim()
                }.getOrNull()?.takeIf { it.isNotBlank() }
            }.toList()
        }

        fun buildMagnetUri(
            source: StreamSource,
            extraTrackers: List<String> = emptyList()
        ): String? {
            val hexHash = extractCanonicalHexHash(source) ?: return null
            val dn = URLEncoder.encode(source.title.ifBlank { "AritraFlix" }, StandardCharsets.UTF_8.name())
            val base = "magnet:?xt=urn:btih:$hexHash&dn=$dn"
            val seen = LinkedHashSet<String>()
            val merged = buildList {
                // Prioritize source trackers, then existing magnet &tr= entries, then live domain+IP trackers, then fallbacks.
                (source.trackers + extractMagnetTrackers(source.magnetUri) + extraTrackers + Constants.DEFAULT_TRACKERS).forEach { raw ->
                    val clean = raw.trim()
                    if (clean.isEmpty()) return@forEach
                    val lower = clean.lowercase()
                    if (seen.add(lower)) add(clean)
                }
            }
            val sb = StringBuilder(base)
            var currentBytes = base.toByteArray(StandardCharsets.UTF_8).size
            for (tracker in merged) {
                val param = "&tr=${URLEncoder.encode(tracker, StandardCharsets.UTF_8.name())}"
                val paramBytes = param.toByteArray(StandardCharsets.UTF_8).size
                if (currentBytes + paramBytes > MAX_MAGNET_BYTES) break
                sb.append(param)
                currentBytes += paramBytes
            }
            return sb.toString()
        }
    }
}
