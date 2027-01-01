package com.aritraflix.app.engine.player

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.EOFException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min

private const val TAG = "HttpStreamAccelerator"

/**
 * Lightweight local loopback (`127.0.0.1:<ephemeralPort>`) multi-connection HTTP range proxy.
 *
 * Speeds up single-connection-throttled HTTP/HTTPS hosters (HDHub4u, FSLv2, HubCloud, PixelDrain)
 * by pre-fetching `2 MB` chunks across up to 4 parallel OkHttp connections into a sliding RAM ring
 * buffer (`40 MB` ahead, `8 MB` behind) while serving `libmpv` locally with `206 Partial Content`.
 *
 * Automatically bypasses `.m3u8`, `.mpd`, local `127.0.0.1` URLs, non-range servers, or `403`/`429`
 * responses so HLS/DASH and torrent streams are never affected.
 */
class HttpStreamAccelerator {

    private var serverSocket: ServerSocket? = null
    private var scope: CoroutineScope? = null
    private var acceptJob: Job? = null
    private var prefetchJob: Job? = null

    @Volatile
    private var activeTargetUrl: String? = null
    @Volatile
    private var activeHeaders: Map<String, String> = emptyMap()
    @Volatile
    private var totalLength: Long = -1L
    @Volatile
    private var contentType: String = "video/mp4"

    private val currentReadOffset = AtomicLong(0L)
    private val maxWorkers = AtomicInteger(DEFAULT_WORKERS)
    private val chunkCache = ConcurrentHashMap<Long, ByteArray>()
    private val inFlightChunks = ConcurrentHashMap<Long, Job>()
    private val cacheMutex = Mutex()

    /**
     * Probes [url] with `Range: bytes=0-0`. If the server supports byte ranges and `Content-Length > 10 MB`,
     * starts the local loopback proxy and returns `http://127.0.0.1:<port>/stream`.
     * Otherwise returns `null` so the caller hands [url] directly to `libmpv`.
     */
    suspend fun probeAndStart(
        url: String,
        headers: Map<String, String>
    ): String? {
        stop()
        if (shouldBypass(url)) return null

        val probe = probeRemote(url, headers) ?: return null
        if (!probe.supportsRanges || probe.contentLength <= MIN_ACCELERATE_BYTES) {
            return null
        }

        return try {
            val srv = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
            serverSocket = srv
            activeTargetUrl = probe.resolvedUrl
            activeHeaders = headers
            totalLength = probe.contentLength
            contentType = probe.contentType
            currentReadOffset.set(0L)
            maxWorkers.set(DEFAULT_WORKERS)

            val newScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            scope = newScope
            acceptJob = newScope.launch { acceptLoop(srv) }
            prefetchJob = newScope.launch { prefetchLoop() }

            val localUrl = "http://127.0.0.1:${srv.localPort}/stream"
            Log.i(TAG, "Started accelerator at $localUrl for ${probe.contentLength / (1024 * 1024)} MB stream")
            localUrl
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to start HttpStreamAccelerator; bypassing: ${t.message}")
            stop()
            null
        }
    }

    fun stop() {
        runCatching { acceptJob?.cancel() }
        runCatching { prefetchJob?.cancel() }
        acceptJob = null
        prefetchJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { scope?.cancel() }
        scope = null
        inFlightChunks.values.forEach { runCatching { it.cancel() } }
        inFlightChunks.clear()
        chunkCache.clear()
        activeTargetUrl = null
        activeHeaders = emptyMap()
        totalLength = -1L
    }

    private suspend fun acceptLoop(srv: ServerSocket) {
        while (!srv.isClosed) {
            val client = try {
                srv.accept()
            } catch (_: Throwable) {
                break
            }
            scope?.launch {
                handleClient(client)
            }
        }
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { sock ->
            runCatching {
                sock.soTimeout = 15_000
                val input = BufferedInputStream(sock.getInputStream())
                val output = BufferedOutputStream(sock.getOutputStream())

                val reqLine = readAsciiLine(input) ?: return
                val parts = reqLine.split(' ')
                if (parts.size < 2) return
                val method = parts[0].uppercase()

                var rangeHeader: String? = null
                while (true) {
                    val line = readAsciiLine(input) ?: break
                    if (line.isEmpty()) break
                    if (line.startsWith("Range:", ignoreCase = true)) {
                        rangeHeader = line.substringAfter(':').trim()
                    }
                }

                val len = totalLength
                if (len <= 0L) return

                val parsedRange = parseByteRange(rangeHeader, len)
                val start = parsedRange?.first ?: 0L
                val end = parsedRange?.second ?: (len - 1L)
                val contentLen = (end - start + 1L).coerceAtLeast(0L)

                val headerText = buildString {
                    if (parsedRange != null) {
                        append("HTTP/1.1 206 Partial Content\r\n")
                        append("Content-Range: bytes $start-$end/$len\r\n")
                    } else {
                        append("HTTP/1.1 200 OK\r\n")
                    }
                    append("Accept-Ranges: bytes\r\n")
                    append("Content-Type: $contentType\r\n")
                    append("Content-Length: $contentLen\r\n")
                    append("Connection: close\r\n\r\n")
                }
                output.write(headerText.toByteArray(Charsets.US_ASCII))
                output.flush()

                if (method == "HEAD") return

                var pos = start
                while (pos <= end && scope != null) {
                    currentReadOffset.set(pos)
                    val chunkIdx = pos / CHUNK_SIZE_BYTES
                    val chunkData = getOrFetchChunk(chunkIdx) ?: break
                    val offsetInChunk = (pos % CHUNK_SIZE_BYTES).toInt()
                    val available = chunkData.size - offsetInChunk
                    if (available <= 0) break
                    val toWrite = min(available.toLong(), end - pos + 1L).toInt()
                    output.write(chunkData, offsetInChunk, toWrite)
                    pos += toWrite
                }
                output.flush()
            }
        }
    }

    private suspend fun prefetchLoop() {
        while (scope != null) {
            val len = totalLength
            if (len <= 0L) {
                delay(100L)
                continue
            }
            val readPos = currentReadOffset.get()
            val minKeepChunk = ((readPos - BEHIND_WINDOW_BYTES).coerceAtLeast(0L)) / CHUNK_SIZE_BYTES
            val maxAheadChunk = ((readPos + AHEAD_WINDOW_BYTES).coerceAtMost(len - 1L)) / CHUNK_SIZE_BYTES
            val startChunk = readPos / CHUNK_SIZE_BYTES

            // Evict stale chunks outside sliding window
            val keys = chunkCache.keys.toList()
            for (k in keys) {
                if (k < minKeepChunk || k > maxAheadChunk + 4) {
                    chunkCache.remove(k)
                }
            }
            // Cancel out-of-window in-flight jobs on seek
            inFlightChunks.entries.toList().forEach { (idx, job) ->
                if (idx < minKeepChunk || idx > maxAheadChunk + 2) {
                    job.cancel()
                    inFlightChunks.remove(idx)
                }
            }

            val workers = maxWorkers.get().coerceIn(1, DEFAULT_WORKERS)
            var activeCount = inFlightChunks.count { it.value.isActive }
            var idx = startChunk
            while (idx <= maxAheadChunk && activeCount < workers) {
                if (!chunkCache.containsKey(idx) && !inFlightChunks.containsKey(idx)) {
                    val targetIdx = idx
                    val job = scope?.launch {
                        fetchChunk(targetIdx)
                    }
                    if (job != null) {
                        inFlightChunks[targetIdx] = job
                        activeCount += 1
                    }
                }
                idx += 1
            }
            delay(80L)
        }
    }

    private suspend fun getOrFetchChunk(chunkIdx: Long): ByteArray? {
        chunkCache[chunkIdx]?.let { return it }
        inFlightChunks[chunkIdx]?.join()
        chunkCache[chunkIdx]?.let { return it }
        return fetchChunk(chunkIdx)
    }

    private suspend fun fetchChunk(chunkIdx: Long): ByteArray? {
        chunkCache[chunkIdx]?.let { return it }
        val url = activeTargetUrl ?: return null
        val len = totalLength
        if (len <= 0L) return null
        val start = chunkIdx * CHUNK_SIZE_BYTES
        if (start >= len) return null
        val end = min(start + CHUNK_SIZE_BYTES - 1L, len - 1L)

        val reqBuilder = Request.Builder()
            .url(url)
            .header("Range", "bytes=$start-$end")
            .header("Connection", "keep-alive")
        activeHeaders.forEach { (k, v) ->
            if (!k.equals("Range", ignoreCase = true) && !k.equals("Host", ignoreCase = true)) {
                reqBuilder.header(k, v)
            }
        }

        return try {
            sharedClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 429 || resp.code == 503) {
                    val cur = maxWorkers.get()
                    if (cur > 1) maxWorkers.compareAndSet(cur, if (cur >= 4) 2 else 1)
                    return null
                }
                if (!resp.isSuccessful && resp.code != 206) return null
                val bytes = resp.body?.bytes() ?: return null
                cacheMutex.withLock {
                    chunkCache[chunkIdx] = bytes
                }
                bytes
            }
        } catch (_: Throwable) {
            null
        } finally {
            inFlightChunks.remove(chunkIdx)
        }
    }

    private fun probeRemote(url: String, headers: Map<String, String>): ProbeResult? {
        val reqBuilder = Request.Builder()
            .url(url)
            .header("Range", "bytes=0-0")
            .header("Connection", "keep-alive")
        headers.forEach { (k, v) ->
            if (!k.equals("Range", ignoreCase = true) && !k.equals("Host", ignoreCase = true)) {
                reqBuilder.header(k, v)
            }
        }
        return runCatching {
            sharedClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 403 || resp.code == 429) return@use null
                val resolved = resp.request.url.toString()
                val ct = resp.header("Content-Type")?.takeIf { it.isNotBlank() } ?: "video/mp4"
                val is206 = resp.code == 206
                val acceptRanges = resp.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
                val contentRangeLen = parseTotalFromContentRange(resp.header("Content-Range"))
                val contentLen = contentRangeLen ?: resp.header("Content-Length")?.toLongOrNull() ?: -1L
                ProbeResult(
                    resolvedUrl = resolved,
                    supportsRanges = is206 || acceptRanges,
                    contentLength = contentLen,
                    contentType = ct
                )
            }
        }.getOrNull()
    }

    private fun readAsciiLine(input: BufferedInputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = try {
                input.read()
            } catch (_: EOFException) {
                return null
            }
            if (b == -1) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
        }
        return sb.toString()
    }

    private data class ProbeResult(
        val resolvedUrl: String,
        val supportsRanges: Boolean,
        val contentLength: Long,
        val contentType: String
    )

    companion object {
        const val CHUNK_SIZE_BYTES = 2L * 1024L * 1024L // 2 MB
        const val AHEAD_WINDOW_BYTES = 40L * 1024L * 1024L // 40 MB ahead
        const val BEHIND_WINDOW_BYTES = 8L * 1024L * 1024L // 8 MB behind
        const val MIN_ACCELERATE_BYTES = 10L * 1024L * 1024L // > 10 MB
        const val DEFAULT_WORKERS = 4

        private val sharedClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectionPool(ConnectionPool(8, 3, TimeUnit.MINUTES))
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
        }

        fun shouldBypass(url: String?): Boolean {
            if (url.isNullOrBlank()) return true
            val lower = url.trim().lowercase()
            if (!lower.startsWith("http://") && !lower.startsWith("https://")) return true
            if (MpvOptionsBuilder.isLoopbackUrl(lower)) return true
            val pathPart = lower.substringBefore('?').substringBefore('#')
            return pathPart.endsWith(".m3u8") || pathPart.endsWith(".mpd")
        }

        fun parseByteRange(rangeHeader: String?, totalLength: Long): Pair<Long, Long>? {
            if (rangeHeader.isNullOrBlank() || totalLength <= 0L) return null
            val raw = rangeHeader.trim()
            if (!raw.startsWith("bytes=", ignoreCase = true)) return null
            val spec = raw.substring(6).substringBefore(',').trim()
            val dash = spec.indexOf('-')
            if (dash < 0) return null
            val startStr = spec.substring(0, dash).trim()
            val endStr = spec.substring(dash + 1).trim()
            return if (startStr.isEmpty()) {
                val suffix = endStr.toLongOrNull()?.coerceAtLeast(1L) ?: return null
                val start = (totalLength - suffix).coerceAtLeast(0L)
                start to (totalLength - 1L)
            } else {
                val start = startStr.toLongOrNull()?.coerceAtLeast(0L) ?: return null
                if (start >= totalLength) return null
                val end = endStr.toLongOrNull()?.coerceAtMost(totalLength - 1L) ?: (totalLength - 1L)
                if (end < start) return null
                start to end
            }
        }

        fun parseTotalFromContentRange(contentRange: String?): Long? {
            if (contentRange.isNullOrBlank()) return null
            val slash = contentRange.lastIndexOf('/')
            if (slash < 0) return null
            return contentRange.substring(slash + 1).trim().toLongOrNull()?.takeIf { it > 0L }
        }
    }
}
