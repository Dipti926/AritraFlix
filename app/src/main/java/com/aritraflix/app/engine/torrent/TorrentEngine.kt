package com.aritraflix.app.engine.torrent

import android.content.Context
import com.aritraflix.app.core.Constants
import com.aritraflix.app.core.FormatUtils
import com.aritraflix.app.domain.model.StreamSource
import com.aritraflix.app.domain.model.TorrentStats
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.libtorrent4j.AlertListener
import org.libtorrent4j.Priority
import org.libtorrent4j.SessionHandle
import org.libtorrent4j.SessionManager
import org.libtorrent4j.SessionParams
import org.libtorrent4j.SettingsPack
import org.libtorrent4j.TorrentFlags
import org.libtorrent4j.TorrentHandle
import org.libtorrent4j.TorrentInfo
import org.libtorrent4j.alerts.AddTorrentAlert
import org.libtorrent4j.alerts.Alert
import org.libtorrent4j.alerts.AlertType
import org.libtorrent4j.alerts.MetadataReceivedAlert
import org.libtorrent4j.swig.settings_pack
import java.io.File
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Crash-safe `libtorrent4j` P2P streaming engine paired with [TorrentProxyServer].
 *
 * Key properties (incorporating LibreTorrent best practices):
 * - All session init, proxy socket binding, disk I/O, and cache cleanup run strictly on [Dispatchers.IO].
 * - Strict infoHash/magnet validation prevents native `libtorrent4j` crashes on malformed entries.
 * - Prioritizes the first 5% + last 5% (container headers, moov atoms, MKV cues) plus a dynamic
 *   sequential sliding window anchored at the active playback/seek byte offset.
 * - Resets stale piece deadlines when seeking so the new playback head downloads immediately.
 */
@Singleton
class TorrentEngine @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val videoExtensions = setOf("mkv", "mp4", "m4v", "avi", "mov", "webm", "ts", "m2ts", "wmv")
    private val btihRegex = Regex("""btih:([a-fA-F0-9]{40}|[a-zA-Z2-7]{32})""", RegexOption.IGNORE_CASE)

    private val _stats = MutableStateFlow(TorrentStats())
    val stats: StateFlow<TorrentStats> = _stats.asStateFlow()

    val cacheDir: File by lazy {
        File(context.cacheDir, "aritraflix_torrents").apply { runCatching { mkdirs() } }
    }

    private var sessionManager: SessionManager? = null
    private var proxyServer: TorrentProxyServer? = null
    private var monitorJob: Job? = null

    @Volatile
    private var activeHandle: TorrentHandle? = null

    @Volatile
    private var activeTorrentInfo: TorrentInfo? = null

    @Volatile
    private var activeFileIndex: Int = -1

    @Volatile
    private var activeFile: File? = null

    @Volatile
    private var activeFileLength: Long = 0L

    @Volatile
    private var activeFileOffsetInTorrent: Long = 0L

    @Volatile
    private var activeStreamToken: String = "stream"

    @Volatile
    private var sessionGeneration: Long = 0L

    @Volatile
    private var currentHeadPiece: Int = 0

    @Volatile
    private var lastAppliedHeadPiece: Int = -1

    private val alertListener = object : AlertListener {
        override fun types(): IntArray = intArrayOf(
            AlertType.METADATA_RECEIVED.swig(),
            AlertType.ADD_TORRENT.swig(),
            AlertType.TORRENT_ERROR.swig()
        )

        override fun alert(alert: Alert<*>) {
            runCatching {
                when (alert) {
                    is MetadataReceivedAlert -> {
                        val h = alert.handle()
                        if (h != null && h.isValid) onMetadataAvailable(h)
                    }
                    is AddTorrentAlert -> {
                        val h = alert.handle()
                        if (h != null && h.isValid && h.torrentFile() != null) {
                            onMetadataAvailable(h)
                        }
                    }
                    else -> {}
                }
            }
        }
    }

    fun beginRequest(): Long {
        val nextGen = synchronized(lock) {
            stopInternal(clearCurrentFiles = false)
            sessionGeneration += 1L
            sessionGeneration
        }
        _stats.value = TorrentStats(
            requestId = nextGen,
            isActive = true,
            isReady = false,
            statusText = "Starting P2P engine…"
        )
        return nextGen
    }

    fun stopAsync(clearCache: Boolean = false) {
        scope.launch {
            runCatching { stop(clearCache) }
        }
    }

    suspend fun startStream(
        source: StreamSource,
        prebufferPercent: Float,
        cacheLimitMb: Int,
        requestId: Long? = null
    ) = withContext(Dispatchers.IO) {
        val magnet = buildMagnetUri(source) ?: run {
            _stats.value = TorrentStats(
                requestId = requestId ?: sessionGeneration,
                isActive = false,
                errorMessage = "Invalid stream: missing valid infoHash or magnet URI."
            )
            return@withContext
        }

        val myGen: Long
        val sm: SessionManager
        try {
            myGen = synchronized(lock) {
                stopInternal(clearCurrentFiles = false)
                sessionGeneration = if (requestId != null && requestId > sessionGeneration) requestId else sessionGeneration + 1L
                activeStreamToken = "stream_${sessionGeneration}"
                currentHeadPiece = 0
                lastAppliedHeadPiece = -1
                val parsedFileIdx = source.fileIdx ?: -1
                if (parsedFileIdx >= 0) {
                    activeFileIndex = parsedFileIdx
                }
                sessionGeneration
            }

            _stats.value = TorrentStats(
                requestId = myGen,
                isActive = true,
                isReady = false,
                statusText = "Connecting to trackers & peers…"
            )

            runCatching { cacheDir.mkdirs() }
            runCatching { evictCacheIfNeeded(cacheLimitMb) }

            sm = ensureSessionStarted() ?: run {
                _stats.value = TorrentStats(
                    requestId = myGen,
                    isActive = false,
                    errorMessage = "Failed to initialize P2P native engine."
                )
                return@withContext
            }
            ensureProxyStarted()
            sm.download(magnet, cacheDir, TorrentFlags.SEQUENTIAL_DOWNLOAD)
        } catch (t: Throwable) {
            _stats.value = TorrentStats(
                requestId = requestId ?: sessionGeneration,
                isActive = false,
                errorMessage = "Could not start P2P stream: ${t.message ?: "unexpected error"}"
            )
            return@withContext
        }

        monitorJob = scope.launch {
            val startTime = System.currentTimeMillis()
            val deadline = startTime + METADATA_TIMEOUT_MS
            var readySignaled = false

            while (isActive && sessionGeneration == myGen) {
                try {
                    val handle = activeHandle
                    val ti = activeTorrentInfo
                    val file = activeFile
                    val fileLen = activeFileLength

                    if (handle == null || !handle.isValid || ti == null || file == null || fileLen <= 0L) {
                        val elapsedSec = ((System.currentTimeMillis() - startTime) / 1000L).coerceAtLeast(0L)
                        if (System.currentTimeMillis() > deadline) {
                            _stats.value = _stats.value.copy(
                                isActive = false,
                                errorMessage = "Timed out fetching torrent metadata (no responsive peers)."
                            )
                            return@launch
                        }
                        _stats.value = _stats.value.copy(
                            statusText = "Fetching torrent metadata… (${elapsedSec}s)"
                        )
                        delay(400L)
                        continue
                    }

                    val st = handle.status()
                    val dlSpeed = st.downloadRate().toLong().coerceAtLeast(0L)
                    val ulSpeed = st.uploadRate().toLong().coerceAtLeast(0L)
                    val seeds = max(st.numSeeds(), st.listSeeds()).coerceAtLeast(0)
                    val peers = max(st.numPeers(), st.listPeers()).coerceAtLeast(0)

                    val headReadyBytes = measureContiguousReadyBytes(handle, ti, fileLen, currentHeadPiece)
                    val targetPrebufferBytes = computePrebufferTargetBytes(fileLen, prebufferPercent)
                    val bufferPct = ((headReadyBytes.toFloat() / targetPrebufferBytes.toFloat().coerceAtLeast(1f)) * 100f)
                        .coerceIn(0f, 100f)
                    val totalPct = (st.progress() * 100f).coerceIn(0f, 100f)

                    val fileReady = file.exists() && headReadyBytes >= targetPrebufferBytes
                    val streamUrl = if (readySignaled || fileReady) {
                        readySignaled = true
                        proxyServer?.getStreamUrl()
                    } else null

                    if (currentHeadPiece != lastAppliedHeadPiece) {
                        applySequentialPriorityWindow(handle, ti, currentHeadPiece)
                    }

                    _stats.value = TorrentStats(
                        requestId = myGen,
                        isActive = true,
                        isReady = readySignaled,
                        statusText = when {
                            readySignaled -> "Streaming ($seeds seeds · $peers peers)"
                            bufferPct > 0f -> "Buffering ${bufferPct.toInt()}% ($seeds seeds)"
                            else -> "Connecting to peers… ($peers peers / $seeds seeds)"
                        },
                        fileName = file.name,
                        totalBytes = fileLen,
                        downloadedBytes = st.totalDone().coerceAtLeast(0L),
                        downloadSpeedBps = dlSpeed,
                        uploadSpeedBps = ulSpeed,
                        progressPercent = totalPct,
                        bufferPercent = bufferPct,
                        seeds = seeds,
                        peers = peers,
                        streamUrl = streamUrl
                    )
                } catch (_: Throwable) {
                    // Transient native status hiccup while handle is changing — keep polling safely
                }
                delay(450L)
            }
        }
    }

    fun stop(clearCache: Boolean = false) {
        synchronized(lock) {
            stopInternal(clearCurrentFiles = clearCache)
            if (clearCache) {
                clearCache()
            }
            _stats.value = TorrentStats(isActive = false)
        }
    }

    fun clearCache() {
        runCatching {
            cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        }
    }

    fun getCacheSizeBytes(): Long = runCatching { computeDirSize(cacheDir) }.getOrDefault(0L)

    fun evictCacheIfNeeded(limitMb: Int) {
        val limitBytes = limitMb.coerceAtLeast(256).toLong() * 1024L * 1024L
        if (computeDirSize(cacheDir) <= limitBytes) return
        val children = cacheDir.listFiles()
            ?.filter { it.absolutePath != activeFile?.absolutePath }
            ?.sortedBy { it.lastModified() }
            ?: return
        for (entry in children) {
            if (computeDirSize(cacheDir) <= (limitBytes * 0.75).toLong()) break
            runCatching { entry.deleteRecursively() }
        }
    }

    private fun stopInternal(clearCurrentFiles: Boolean) {
        sessionGeneration += 1L
        monitorJob?.cancel()
        monitorJob = null

        val h = activeHandle
        activeHandle = null
        activeTorrentInfo = null
        activeFile = null
        activeFileLength = 0L
        activeFileOffsetInTorrent = 0L
        activeFileIndex = -1

        if (h != null && runCatching { h.isValid }.getOrDefault(false)) {
            runCatching {
                if (clearCurrentFiles) {
                    sessionManager?.remove(h, SessionHandle.DELETE_FILES)
                } else {
                    sessionManager?.remove(h)
                }
            }
        }
    }

    private fun ensureSessionStarted(): SessionManager? {
        synchronized(lock) {
            sessionManager?.let { return it }
        }
        return runCatching {
            val pack = SettingsPack().apply {
                setString(settings_pack.string_types.dht_bootstrap_nodes.swigValue(), Constants.DEFAULT_DHT_ROUTERS.joinToString(","))
                setBoolean(settings_pack.bool_types.enable_dht.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_lsd.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_upnp.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_natpmp.swigValue(), true)
                setBoolean(settings_pack.bool_types.announce_to_all_trackers.swigValue(), true)
                setBoolean(settings_pack.bool_types.announce_to_all_tiers.swigValue(), true)
                setBoolean(settings_pack.bool_types.allow_multiple_connections_per_ip.swigValue(), true)
                setBoolean(settings_pack.bool_types.strict_end_game_mode.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_outgoing_tcp.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_outgoing_utp.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_incoming_tcp.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_incoming_utp.swigValue(), true)
                setBoolean(settings_pack.bool_types.validate_https_trackers.swigValue(), false)
                setInteger(settings_pack.int_types.connections_limit.swigValue(), 280)
                setInteger(settings_pack.int_types.connection_speed.swigValue(), 50)
                setInteger(settings_pack.int_types.peer_connect_timeout.swigValue(), 4)
                setInteger(settings_pack.int_types.min_reconnect_time.swigValue(), 2)
                setInteger(settings_pack.int_types.request_timeout.swigValue(), 6)
                setInteger(settings_pack.int_types.max_out_request_queue.swigValue(), 2000)
                setInteger(settings_pack.int_types.aio_threads.swigValue(), 6)
            }
            val sm = SessionManager()
            sm.addListener(alertListener)
            sm.start(SessionParams(pack))
            synchronized(lock) {
                sessionManager = sm
            }
            sm
        }.getOrNull()
    }

    private fun ensureProxyStarted() {
        if (proxyServer == null) {
            proxyServer = TorrentProxyServer(
                fileProvider = { activeFile },
                fileSizeProvider = { activeFileLength },
                isRangeReady = { start, len -> isByteRangeReady(start, len) },
                onSeekOrRead = { offset -> shiftPriorityWindowForOffset(offset) },
                isActiveSession = { runCatching { activeHandle?.isValid == true }.getOrDefault(false) }
            ).also { it.start(5000, false) }
        }
        proxyServer?.setStreamPathToken(activeStreamToken)
    }

    private fun onMetadataAvailable(handle: TorrentHandle) {
        synchronized(lock) {
            if (!runCatching { handle.isValid }.getOrDefault(false)) return
            val ti = runCatching { handle.torrentFile() }.getOrNull() ?: return
            val files = ti.files()
            if (files.numFiles() <= 0) return

            val chosenIdx = if (activeFileIndex in 0 until files.numFiles()) {
                activeFileIndex
            } else {
                pickBestVideoFileIndex(ti)
            }
            if (chosenIdx !in 0 until files.numFiles()) return

            val targetFile = File(cacheDir, files.filePath(chosenIdx))
            val ext = targetFile.extension.lowercase(Locale.ROOT).takeIf { it.isNotBlank() } ?: "bin"
            activeStreamToken = "stream_${sessionGeneration}.$ext"
            proxyServer?.setStreamPathToken(activeStreamToken)

            activeHandle = handle
            activeTorrentInfo = ti
            activeFileIndex = chosenIdx
            activeFileLength = files.fileSize(chosenIdx).coerceAtLeast(0L)
            activeFileOffsetInTorrent = files.fileOffset(chosenIdx).coerceAtLeast(0L)
            activeFile = targetFile

            val priorities = Array(files.numFiles()) { idx ->
                if (idx == chosenIdx) Priority.DEFAULT else Priority.IGNORE
            }
            runCatching { handle.prioritizeFiles(priorities) }

            val firstPiece = pieceIndexForByteOffset(ti, 0L)
            currentHeadPiece = firstPiece
            runCatching { applySequentialPriorityWindow(handle, ti, firstPiece) }
            runCatching { handle.forceReannounce() }
            runCatching { handle.resume() }
        }
    }

    private fun pickBestVideoFileIndex(ti: TorrentInfo): Int {
        val files = ti.files()
        var bestVideoIdx = -1
        var bestVideoSize = -1L
        var largestIdx = 0
        var largestSize = -1L
        for (i in 0 until files.numFiles()) {
            val size = files.fileSize(i)
            val path = files.filePath(i)
            val ext = path.substringAfterLast('.', "").lowercase(Locale.ROOT)
            if (size > largestSize) {
                largestSize = size
                largestIdx = i
            }
            if (ext in videoExtensions && size > bestVideoSize) {
                bestVideoSize = size
                bestVideoIdx = i
            }
        }
        return if (bestVideoIdx >= 0) bestVideoIdx else largestIdx
    }

    private fun shiftPriorityWindowForOffset(byteOffset: Long) {
        val handle = activeHandle ?: return
        val ti = activeTorrentInfo ?: return
        if (!runCatching { handle.isValid }.getOrDefault(false)) return
        val targetPiece = pieceIndexForByteOffset(ti, byteOffset)
        if (targetPiece != currentHeadPiece) {
            currentHeadPiece = targetPiece
            runCatching { applySequentialPriorityWindow(handle, ti, targetPiece) }
        }
    }

    private fun applySequentialPriorityWindow(handle: TorrentHandle, ti: TorrentInfo, headPiece: Int) {
        val numPieces = ti.numPieces()
        if (numPieces <= 0) return

        val firstFilePiece = pieceIndexForByteOffset(ti, 0L)
        val lastFilePiece = pieceIndexForByteOffset(ti, (activeFileLength - 1L).coerceAtLeast(0L))
        val totalFilePieces = (lastFilePiece - firstFilePiece + 1).coerceAtLeast(1)
        val edgeCount = max(2, ceil(totalFilePieces * 0.05).toInt()).coerceAtMost(32)

        val priorities = Array(numPieces) { Priority.IGNORE }

        for (p in firstFilePiece..lastFilePiece) {
            priorities[p] = Priority.LOW
        }

        val headEdgeEnd = min(lastFilePiece, firstFilePiece + edgeCount - 1)
        for (p in firstFilePiece..headEdgeEnd) {
            priorities[p] = if (p < firstFilePiece + 4) Priority.TOP_PRIORITY else Priority.SIX
        }

        val tailEdgeStart = max(firstFilePiece, lastFilePiece - edgeCount + 1)
        for (p in tailEdgeStart..lastFilePiece) {
            priorities[p] = Priority.SIX
        }

        // Clear stale deadlines from previous seek window so new head gets immediate priority
        if (lastAppliedHeadPiece in firstFilePiece..lastFilePiece && lastAppliedHeadPiece != headPiece) {
            val prevEnd = min(lastFilePiece, lastAppliedHeadPiece + 6)
            for (p in lastAppliedHeadPiece..prevEnd) {
                runCatching { handle.resetPieceDeadline(p) }
            }
        }

        val clampedHead = headPiece.coerceIn(firstFilePiece, lastFilePiece)
        val windowEnd = min(lastFilePiece, clampedHead + SEQUENTIAL_WINDOW_PIECES)
        for (p in clampedHead..windowEnd) {
            val offset = p - clampedHead
            priorities[p] = when {
                offset < 4 -> Priority.TOP_PRIORITY
                offset < 12 -> Priority.SIX
                else -> Priority.FIVE
            }
            if (offset < 6 && !handle.havePiece(p)) {
                runCatching { handle.setPieceDeadline(p, 800 + offset * 400) }
            }
        }

        handle.prioritizePieces(priorities)
        lastAppliedHeadPiece = clampedHead
    }

    private fun isByteRangeReady(startByte: Long, length: Long): Boolean {
        val handle = activeHandle ?: return false
        val ti = activeTorrentInfo ?: return false
        if (!runCatching { handle.isValid }.getOrDefault(false) || length <= 0L) return false
        val firstPiece = pieceIndexForByteOffset(ti, startByte)
        val endByte = min((activeFileLength - 1L).coerceAtLeast(0L), startByte + length - 1L)
        val lastPiece = pieceIndexForByteOffset(ti, endByte)
        for (p in firstPiece..lastPiece) {
            if (!handle.havePiece(p)) return false
        }
        return true
    }

    private fun measureContiguousReadyBytes(handle: TorrentHandle, ti: TorrentInfo, fileLen: Long, headPiece: Int): Long {
        val pieceLen = ti.pieceLength().toLong().coerceAtLeast(1L)
        val firstFilePiece = pieceIndexForByteOffset(ti, 0L)
        val lastFilePiece = pieceIndexForByteOffset(ti, (fileLen - 1L).coerceAtLeast(0L))
        val startPiece = headPiece.coerceIn(firstFilePiece, lastFilePiece)
        var bytes = 0L
        for (p in startPiece..lastFilePiece) {
            if (!handle.havePiece(p)) break
            bytes += pieceLen
        }
        return min(bytes, fileLen)
    }

    private fun computePrebufferTargetBytes(fileLen: Long, prebufferPercent: Float): Long {
        val pctBytes = (fileLen * (prebufferPercent.coerceIn(0.5f, 15f) / 100.0)).toLong()
        val floorBytes = min(fileLen, 1536L * 1024L) // 1.5 MB floor for rapid start
        val capBytes = min(fileLen, 12L * 1024L * 1024L) // 12 MB cap so large 4K files start quickly
        return pctBytes.coerceIn(floorBytes, capBytes)
    }

    private fun pieceIndexForByteOffset(ti: TorrentInfo, fileRelativeByte: Long): Int {
        val pieceLen = ti.pieceLength().toLong().coerceAtLeast(1L)
        val absoluteByte = (activeFileOffsetInTorrent + fileRelativeByte).coerceAtLeast(0L)
        val maxPiece = (ti.numPieces() - 1).coerceAtLeast(0)
        return (absoluteByte / pieceLen).toInt().coerceIn(0, maxPiece)
    }

    private fun buildMagnetUri(source: StreamSource): String? {
        val baseMagnet = when {
            !source.magnetUri.isNullOrBlank() && source.magnetUri.startsWith("magnet:", ignoreCase = true) -> {
                val btih = btihRegex.find(source.magnetUri)?.groupValues?.getOrNull(1)
                if (!FormatUtils.isValidInfoHash(btih)) return null
                source.magnetUri
            }
            !source.infoHash.isNullOrBlank() -> {
                val hash = source.infoHash.trim().lowercase(Locale.ROOT)
                if (!FormatUtils.isValidInfoHash(hash)) return null
                val dn = URLEncoder.encode(source.title.ifBlank { "AritraFlix" }, StandardCharsets.UTF_8.name())
                "magnet:?xt=urn:btih:$hash&dn=$dn"
            }
            else -> return null
        }
        val mergedTrackers = (source.trackers + Constants.DEFAULT_TRACKERS)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        val missingTrackers = mergedTrackers.filter { tracker ->
            val encoded = URLEncoder.encode(tracker, StandardCharsets.UTF_8.name())
            !baseMagnet.contains(tracker, ignoreCase = true) && !baseMagnet.contains(encoded, ignoreCase = true)
        }
        if (missingTrackers.isEmpty()) return baseMagnet
        val trackerParams = missingTrackers.joinToString("") { tracker ->
            "&tr=${URLEncoder.encode(tracker, StandardCharsets.UTF_8.name())}"
        }
        return "$baseMagnet$trackerParams"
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
        private const val SEQUENTIAL_WINDOW_PIECES = 24
        private const val METADATA_TIMEOUT_MS = 35_000L
    }
}
