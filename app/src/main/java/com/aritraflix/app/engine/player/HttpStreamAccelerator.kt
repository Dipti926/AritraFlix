package com.aritraflix.app.engine.player

import android.util.Log
import com.aritraflix.app.engine.net.SmartDns
import com.aritraflix.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.abs
import kotlin.math.min

private const val TAG = "HttpStreamAccelerator"

/**
 * Local loopback (`127.0.0.1:<ephemeralPort>`) multi-connection HTTP range proxy.
 *
 * Hosters such as FSLv2, HubCloud and PixelDrain often throttle each TCP connection. This proxy
 * downloads `512 KB` chunks over several connections into a sliding RAM window and serves them to
 * `libmpv` as one ordinary seekable HTTP stream. Bytes are forwarded as they arrive, so the chunk
 * size never delays startup or seeks.
 *
 * Anything that is not a plain, large, range-capable file is bypassed, and a hoster that stops
 * cooperating mid-stream triggers `onFallback` so the caller can play the original URL directly.
 */
class HttpStreamAccelerator internal constructor(
    private val client: OkHttpClient,
    private val config: Config
) {
    constructor() : this(sharedClient, Config())

    internal data class Config(
        val chunkSize: Int = CHUNK_SIZE_BYTES,
        val aheadBytes: Long = AHEAD_WINDOW_BYTES,
        val behindBytes: Long = BEHIND_WINDOW_BYTES,
        val minStreamBytes: Long = MIN_ACCELERATE_BYTES,
        val retryBaseMs: Long = 500L
    )

    private var generation = 0L
    private var session: Session? = null

    /** Live connection limit of the running session (drops `4 → 2 → 1` on `429`/`503`), or 0. */
    internal val activeWorkerLimit: Int
        @Synchronized get() = session?.currentWorkerLimit() ?: 0

    /**
     * Blocking probe (call off the main thread). Returns the local proxy URL, or `null` when [url]
     * must be played directly. [onFallback] fires at most once, from a worker thread, if the hoster
     * later refuses ranged/parallel requests.
     */
    fun probeAndStart(
        url: String,
        headers: Map<String, String>,
        connections: Int = DEFAULT_WORKERS,
        onFallback: () -> Unit = {}
    ): String? {
        val myGeneration = synchronized(this) { generation }
        if (shouldBypass(url)) return null
        val target = probe(client, url, headers) ?: return null
        if (target.length <= config.minStreamBytes) return null

        val created = try {
            Session(client, config, url, headers, target, connections.coerceIn(1, MAX_WORKERS), onFallback)
        } catch (e: IOException) {
            Log.w(TAG, "Could not open loopback server; playing directly: ${e.message}")
            return null
        }
        synchronized(this) {
            // stop() ran while we were probing: this stream is no longer wanted.
            if (generation != myGeneration) {
                created.close()
                return null
            }
            session?.close()
            session = created
        }
        created.start()
        Log.i(TAG, "Accelerating ${target.length / (1024 * 1024)} MB stream over $connections connections")
        return created.localUrl
    }

    /** Closes the server, cancels all downloads, frees the buffer and voids any probe in flight. */
    @Synchronized
    fun stop() {
        generation += 1
        session?.close()
        session = null
    }

    internal class Target(
        val url: String,
        val headers: Map<String, String>,
        val length: Long,
        val contentType: String
    )

    /** A chunk created by a seek starts at [from], the exact requested byte, not at its boundary. */
    private class Chunk(val index: Long, size: Int, val from: Int) {
        val data = ByteArray(size)

        // All fields below are guarded by Session.lock. Bytes in from..<filled never change again.
        var filled = from
        var loading = false
        var cancelled = false
        var call: Call? = null
        var claimedAt = 0L
        var limitAtClaim = 0
        var targetAtClaim: Target? = null
        val done get() = filled == data.size
    }

    private class Slice(val data: ByteArray, val offset: Int, val length: Int)

    private sealed interface Outcome {
        data object Finished : Outcome
        data object Failed : Outcome
        data object LinkRejected : Outcome
        data object RangesRejected : Outcome
        class Throttled(val retryAfterMs: Long?) : Outcome
    }

    private class Session(
        private val client: OkHttpClient,
        private val config: Config,
        private val originalUrl: String,
        private val originalHeaders: Map<String, String>,
        initialTarget: Target,
        connections: Int,
        private val onFallback: () -> Unit
    ) {
        private val length = initialTarget.length
        private val contentType = initialTarget.contentType
        private val server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val path = LOCAL_PATH_PREFIX + UUID.randomUUID().toString().replace("-", "") +
            "/" + safeFileName(initialTarget.url)
        val localUrl = "http://127.0.0.1:${server.localPort}$path"

        private val aheadChunks = config.aheadBytes / config.chunkSize
        private val maxChunks = (aheadChunks + 1 + config.behindBytes / config.chunkSize).toInt()
        private val lastIndex = (length - 1) / config.chunkSize
        private val workerCount = connections

        private val lock = ReentrantLock()
        private val changed = lock.newCondition()
        private val chunks = HashMap<Long, Chunk>()
        private var target = initialTarget
        private var workerLimit = connections
        private var activeWorkers = 0
        private var readPos = 0L
        private var readerId = 0
        private var readerSocket: Socket? = null
        private var retryAt = 0L
        private var failures = 0
        private var lastFailureAt = 0L
        private var refreshing = false
        private var lastRefreshAt: Long? = null
        private var failed = false
        private var closed = false

        fun currentWorkerLimit(): Int = lock.withLock { workerLimit }

        fun start() {
            scope.launch { acceptLoop() }
            repeat(workerCount) { scope.launch { workerLoop() } }
        }

        fun close() {
            lock.withLock {
                if (closed) return
                closed = true
                chunks.values.forEach { it.call?.cancel() }
                chunks.clear()
                runCatching { readerSocket?.close() }
                readerSocket = null
                changed.signalAll()
            }
            runCatching { server.close() }
            scope.cancel()
        }

        // ---- Local server -------------------------------------------------------------------

        private fun acceptLoop() {
            while (true) {
                val socket = try {
                    server.accept()
                } catch (_: IOException) {
                    return
                }
                scope.launch {
                    try {
                        socket.use { serve(it) }
                    } catch (_: IOException) {
                        // The player closed or replaced this connection (normal on every seek).
                    }
                }
            }
        }

        private fun serve(socket: Socket) {
            socket.soTimeout = 15_000
            socket.tcpNoDelay = true
            val input = BufferedInputStream(socket.getInputStream())
            val request = readLine(input)?.split(' ') ?: return
            var range: String? = null
            while (true) {
                val line = readLine(input) ?: return
                if (line.isEmpty()) break
                if (line.startsWith("Range:", ignoreCase = true)) range = line.substringAfter(':').trim()
            }
            val output = socket.getOutputStream()
            fun respond(status: String, vararg headers: String) {
                val head = (listOf("HTTP/1.1 $status") + headers + "Connection: close")
                    .joinToString("\r\n", postfix = "\r\n\r\n")
                output.write(head.toByteArray(Charsets.ISO_8859_1))
                output.flush()
            }

            val method = request[0]
            if (request.size < 2 || request[1] != path) return respond("404 Not Found", "Content-Length: 0")
            if (method != "GET" && method != "HEAD") return respond("405 Method Not Allowed", "Content-Length: 0")
            val parsed = parseByteRange(range, length)
            if (parsed == null && range != null) {
                return respond("416 Range Not Satisfiable", "Content-Range: bytes */$length", "Content-Length: 0")
            }
            val (first, last) = parsed ?: (0L to length - 1)

            val id = if (method == "GET") becomeActiveReader(socket, first) ?: return else -1
            respond(
                if (parsed != null) "206 Partial Content" else "200 OK",
                *listOfNotNull(
                    if (parsed != null) "Content-Range: bytes $first-$last/$length" else null,
                    "Accept-Ranges: bytes",
                    "Content-Type: $contentType",
                    "Content-Length: ${last - first + 1}"
                ).toTypedArray()
            )
            if (method == "HEAD") return

            var pos = first
            while (pos <= last) {
                val slice = awaitSlice(id, pos) ?: return
                val count = min(slice.length.toLong(), last - pos + 1).toInt()
                output.write(slice.data, slice.offset, count)
                pos += count
            }
            output.flush()
        }

        /** The newest connection owns the window: FFmpeg opens a new one for every seek. */
        private fun becomeActiveReader(socket: Socket, pos: Long): Int? = lock.withLock {
            if (closed) return null
            runCatching { readerSocket?.close() }
            readerSocket = socket
            readerId += 1
            moveReader(pos)
            prioritize(pos)
            changed.signalAll()
            readerId
        }

        private fun awaitSlice(id: Int, pos: Long): Slice? = lock.withLock {
            while (!closed && id == readerId) {
                moveReader(pos)
                val offset = (pos % config.chunkSize).toInt()
                val chunk = chunks[pos / config.chunkSize]
                if (chunk != null && offset >= chunk.from && offset < chunk.filled) {
                    return Slice(chunk.data, offset, min(chunk.filled - offset, IO_BLOCK_BYTES))
                }
                changed.await()
            }
            null
        }

        /** Moves the window and cancels downloads that fell out of it. */
        private fun moveReader(pos: Long) {
            val oldHead = readPos / config.chunkSize
            val head = pos / config.chunkSize
            readPos = pos
            if (head == oldHead) return
            val end = windowEnd(head)
            chunks.values.forEach { if (it.loading && (it.index < head || it.index > end)) cancelLoad(it) }
            changed.signalAll()
        }

        /** Seek: makes sure [pos] itself is what a connection downloads next. */
        private fun prioritize(pos: Long) {
            val head = pos / config.chunkSize
            val offset = (pos % config.chunkSize).toInt()
            var chunk = chunks[head]
            // Loading a long stretch just to reach the seek target would only delay it.
            if (chunk != null && (offset < chunk.from || offset - chunk.filled > MAX_SEEK_GAP_BYTES)) {
                discard(chunk)
                chunk = null
            }
            if (chunk == null || (!chunk.done && !chunk.loading)) {
                val busy = chunks.values.filter { it.loading && !it.cancelled }
                if (busy.size >= workerLimit) busy.maxByOrNull { it.index }?.let(::cancelLoad)
            }
        }

        private fun discard(chunk: Chunk) {
            if (chunk.loading) cancelLoad(chunk)
            chunks.remove(chunk.index)
        }

        private fun cancelLoad(chunk: Chunk) {
            chunk.cancelled = true
            chunk.call?.cancel()
        }

        private fun windowEnd(head: Long) = min(head + aheadChunks, lastIndex)

        // ---- Download workers ---------------------------------------------------------------

        private fun workerLoop() {
            while (true) {
                val chunk = claimChunk() ?: return
                val outcome = try {
                    download(chunk)
                } catch (_: IOException) {
                    Outcome.Failed
                } catch (_: IllegalArgumentException) {
                    Outcome.RangesRejected
                }
                finish(chunk, outcome)
            }
        }

        private fun claimChunk(): Chunk? = lock.withLock {
            while (!closed && !failed) {
                val now = System.nanoTime()
                val waitNanos = if (retryAt == 0L) 0L else retryAt - now
                if (waitNanos > 0) {
                    changed.awaitNanos(waitNanos)
                    continue
                }
                val chunk = if (activeWorkers < workerLimit) nextWantedChunk() else null
                if (chunk != null) {
                    chunk.loading = true
                    chunk.cancelled = false
                    chunk.claimedAt = now
                    chunk.limitAtClaim = workerLimit
                    chunk.targetAtClaim = target
                    activeWorkers += 1
                    return chunk
                }
                // Timed so a failed allocation is retried even if nothing else signals.
                changed.await(1, TimeUnit.SECONDS)
            }
            null
        }

        /** Lowest missing chunk from the read position onward; partial chunks resume. */
        private fun nextWantedChunk(): Chunk? {
            val head = readPos / config.chunkSize
            val end = windowEnd(head)
            for (index in head..end) {
                val neededFrom = if (index == head) (readPos % config.chunkSize).toInt() else 0
                val existing = chunks[index]
                if (existing != null) {
                    if (existing.from <= neededFrom) {
                        if (existing.loading || existing.done) continue
                        return existing
                    }
                    discard(existing) // An earlier seek skipped the start of this chunk.
                }
                if (!makeRoom(head, end)) return null
                val size = min(config.chunkSize.toLong(), length - index * config.chunkSize).toInt()
                return try {
                    Chunk(index, size, neededFrom).also { chunks[index] = it }
                } catch (_: OutOfMemoryError) {
                    chunks.values.removeAll { !it.loading && it.index != head }
                    null
                }
            }
            return null
        }

        /** Evicts the chunks farthest from the read position; nearby rewind data stays. */
        private fun makeRoom(head: Long, end: Long): Boolean {
            while (chunks.size >= maxChunks) {
                val victim = chunks.values
                    .filter { !it.loading && (it.index < head || it.index > end) }
                    .maxByOrNull { abs(it.index - head) } ?: return false
                chunks.remove(victim.index)
            }
            return true
        }

        private fun download(chunk: Chunk): Outcome {
            val source = checkNotNull(chunk.targetAtClaim)
            val from = lock.withLock { chunk.filled }
            val start = chunk.index * config.chunkSize + from
            val end = chunk.index * config.chunkSize + chunk.data.size - 1
            val call = client.newCall(rangeRequest(source.url, source.headers, start, end))
            lock.withLock {
                if (closed || chunk.cancelled) return Outcome.Finished
                chunk.call = call
            }
            call.execute().use { response ->
                val rejection = when (response.code) {
                    206 -> {
                        val valid = contentRangeStart(response.header("Content-Range")) == start &&
                            parseTotalFromContentRange(response.header("Content-Range")) == length
                        if (valid) null else Outcome.RangesRejected
                    }
                    429, 503 -> Outcome.Throttled(
                        response.header("Retry-After")?.trim()?.toLongOrNull()?.coerceIn(0L, 10L)?.times(1_000L)
                    )
                    401, 403, 404, 410 -> Outcome.LinkRejected
                    in 200..299 -> Outcome.RangesRejected
                    else -> Outcome.Failed
                }
                if (rejection != null) {
                    // Never drain a body we do not want: a 200 here could be the entire movie.
                    call.cancel()
                    return rejection
                }
                val body = response.body?.byteStream() ?: return Outcome.Failed
                var filled = from
                while (filled < chunk.data.size) {
                    val n = body.read(chunk.data, filled, min(IO_BLOCK_BYTES, chunk.data.size - filled))
                    if (n < 0) return Outcome.Failed
                    filled += n
                    lock.withLock {
                        if (closed || chunk.cancelled) return Outcome.Finished
                        chunk.filled = filled
                        failures = 0
                        changed.signalAll()
                    }
                }
            }
            return Outcome.Finished
        }

        private fun finish(chunk: Chunk, outcome: Outcome) {
            var refresh = false
            var giveUp: String? = null
            lock.withLock {
                val wasCancelled = chunk.cancelled
                chunk.loading = false
                chunk.cancelled = false
                chunk.call = null
                activeWorkers -= 1
                if (!closed && !failed && !wasCancelled) {
                    when (outcome) {
                        Outcome.Finished -> Unit
                        Outcome.Failed -> if (!recordFailure(chunk, null)) giveUp = "repeated network errors"
                        is Outcome.Throttled -> {
                            if (workerLimit > 1) {
                                // Parallel 429s of one burst count once: only the level they ran at is lowered.
                                if (chunk.limitAtClaim == workerLimit) {
                                    workerLimit = nextWorkerLimit(workerLimit)
                                    Log.i(TAG, "Hoster is rate limiting; using $workerLimit connection(s)")
                                }
                                delayRetries(outcome.retryAfterMs ?: config.retryBaseMs)
                            } else if (!recordFailure(chunk, outcome.retryAfterMs)) {
                                giveUp = "persistent rate limiting"
                            }
                        }
                        Outcome.LinkRejected -> if (chunk.targetAtClaim === target && !refreshing) {
                            val last = lastRefreshAt
                            val now = System.nanoTime()
                            if (last != null && now - last < LINK_REFRESH_INTERVAL_NANOS) {
                                giveUp = "hoster refuses parallel requests"
                            } else {
                                lastRefreshAt = now
                                refreshing = true
                                refresh = true
                                delayRetries(PROBE_TIMEOUT_MS)
                            }
                        }
                        Outcome.RangesRejected -> giveUp = "hoster stopped honoring ranges"
                    }
                }
                changed.signalAll()
            }
            if (refresh && !refreshLink()) giveUp = "stream link expired"
            giveUp?.let(::fallBack)
        }

        /** Returns false once the hoster has failed too often. Concurrent failures count once. */
        private fun recordFailure(chunk: Chunk, retryAfterMs: Long?): Boolean {
            if (lastFailureAt == 0L || chunk.claimedAt - lastFailureAt > 0) {
                failures += 1
                lastFailureAt = System.nanoTime()
                delayRetries(retryAfterMs ?: min(config.retryBaseMs shl (failures - 1), MAX_RETRY_DELAY_MS))
            }
            return failures < MAX_FAILURES
        }

        private fun delayRetries(ms: Long) {
            retryAt = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(ms)
        }

        /** Signed CDN links expire mid-movie: resolve the add-on URL again. */
        private fun refreshLink(): Boolean {
            val fresh = probe(client, originalUrl, originalHeaders)?.takeIf { it.length == length }
            lock.withLock {
                refreshing = false
                retryAt = 0L
                if (fresh != null) target = fresh
                changed.signalAll()
            }
            return fresh != null
        }

        private fun fallBack(reason: String) {
            lock.withLock {
                if (closed || failed) return
                failed = true
                chunks.values.forEach { it.call?.cancel() }
                chunks.clear()
                changed.signalAll()
            }
            Log.w(TAG, "Falling back to direct playback: $reason")
            // The reader is left waiting (not disconnected) until the caller has switched URLs.
            onFallback()
        }
    }

    companion object {
        const val CHUNK_SIZE_BYTES = 512 * 1024
        const val AHEAD_WINDOW_BYTES = 40L * 1024L * 1024L
        const val BEHIND_WINDOW_BYTES = 8L * 1024L * 1024L
        const val MIN_ACCELERATE_BYTES = 10L * 1024L * 1024L
        const val DEFAULT_WORKERS = 4
        const val MAX_WORKERS = 4
        val WORKER_OPTIONS = listOf(2, 3, 4)

        private const val LOCAL_PATH_PREFIX = "/aflx-accel/"
        private const val IO_BLOCK_BYTES = 64 * 1024
        private const val MAX_SEEK_GAP_BYTES = 128 * 1024
        private const val MAX_FAILURES = 6
        private const val MAX_RETRY_DELAY_MS = 5_000L
        private const val PROBE_TIMEOUT_MS = 8_000L
        private val LINK_REFRESH_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(60)
        private val skippedHeaders = setOf("range", "host", "connection", "accept-encoding", "content-length")

        private val sharedClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .dns(SmartDns.shared)
                // HTTP/2 would multiplex every worker onto ONE TCP connection, which is exactly the
                // connection the hoster throttles. HTTP/1.1 keep-alive gives each worker its own.
                .protocols(listOf(Protocol.HTTP_1_1))
                .connectionPool(ConnectionPool(MAX_WORKERS, 30, TimeUnit.SECONDS))
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
        }

        fun isAcceleratorUrl(url: String?): Boolean =
            url != null && url.startsWith("http://127.0.0.1:") && url.contains(LOCAL_PATH_PREFIX)

        fun shouldBypass(url: String?): Boolean {
            if (url.isNullOrBlank()) return true
            val lower = url.trim().lowercase()
            if (!lower.startsWith("http://") && !lower.startsWith("https://")) return true
            if (MpvOptionsBuilder.isLoopbackUrl(lower)) return true
            val pathPart = lower.substringBefore('?').substringBefore('#')
            return pathPart.endsWith(".m3u8") || pathPart.endsWith(".mpd")
        }

        fun isManifestContentType(contentType: String?): Boolean {
            val type = contentType?.lowercase() ?: return false
            return type.contains("mpegurl") || type.contains("dash+xml")
        }

        fun nextWorkerLimit(current: Int): Int = if (current > 2) 2 else 1

        /** Returns the range-capable target behind [url], or null when it must be played directly. */
        internal fun probe(client: OkHttpClient, url: String, headers: Map<String, String>): Target? = try {
            val call = client.newBuilder()
                .callTimeout(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .build()
                .newCall(rangeRequest(url, headers, 0, 0))
            call.execute().use { response ->
                val length = parseTotalFromContentRange(response.header("Content-Range"))
                val type = response.header("Content-Type")
                if (response.code == 206 && length != null && !isManifestContentType(type)) {
                    Target(
                        url = response.request.url.toString(),
                        headers = headersForResolvedHost(headers, response),
                        length = length,
                        contentType = type?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
                    )
                } else {
                    call.cancel()
                    null
                }
            }
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

        /** Like OkHttp on redirects: never hand the add-on's Authorization to another host. */
        private fun headersForResolvedHost(headers: Map<String, String>, response: Response): Map<String, String> {
            var first = response
            while (true) first = first.priorResponse ?: break
            val from = first.request.url
            val to = response.request.url
            val sameHost = from.scheme == to.scheme && from.host == to.host && from.port == to.port
            return if (sameHost) headers else headers.filterKeys { !it.equals("Authorization", ignoreCase = true) }
        }

        private fun rangeRequest(url: String, headers: Map<String, String>, start: Long, end: Long): Request {
            val builder = Request.Builder().url(url)
                .header("User-Agent", "AritraFlix/${BuildConfig.VERSION_NAME}")
            headers.forEach { (name, value) ->
                when (name.trim().lowercase()) {
                    in skippedHeaders -> Unit
                    "referrer" -> builder.header("Referer", value.trim())
                    else -> builder.header(name.trim(), value.trim())
                }
            }
            return builder
                .header("Range", "bytes=$start-$end")
                .header("Connection", "keep-alive")
                .build()
        }

        /** Keeps the remote file name visible so HDR/format hints derived from the URL still work. */
        private fun safeFileName(url: String): String =
            url.substringBefore('?').substringBefore('#').substringAfterLast('/')
                .map { if (it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in "._-") it else '.' }
                .joinToString("")
                .takeLast(100)
                .ifBlank { "stream" }

        private fun readLine(input: InputStream): String? {
            val line = StringBuilder()
            while (true) {
                val b = input.read()
                if (b < 0) return null
                if (b == '\n'.code) return line.toString()
                if (line.length >= 16_384) throw IOException("Header line too long")
                if (b != '\r'.code) line.append(b.toChar())
            }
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

        private fun contentRangeStart(contentRange: String?): Long? =
            contentRange?.trim()?.removePrefix("bytes")?.trim()?.substringBefore('-')?.trim()?.toLongOrNull()
    }
}
