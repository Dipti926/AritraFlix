package com.aritraflix.app.engine.torrent

import fi.iki.elonen.NanoHTTPD
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.util.Locale
import kotlin.math.min

/**
 * Resilient embedded loopback HTTP server (`127.0.0.1`) serving sequential pieces from the active
 * torrent file with full HTTP `Range` support (`200`, `206`, `416`, `HEAD`).
 *
 * Wraps every request and read in strict error handling so buffering/seek failures return clean
 * HTTP errors instead of crashing the app.
 */
class TorrentProxyServer(
    private val fileProvider: () -> File?,
    private val fileSizeProvider: () -> Long,
    private val isRangeReady: (startByte: Long, length: Long) -> Boolean,
    private val onSeekOrRead: (byteOffset: Long) -> Unit,
    private val isActiveSession: () -> Boolean
) : NanoHTTPD("127.0.0.1", 0) {

    @Volatile
    private var activeToken: String = "stream"

    fun setStreamPathToken(token: String) {
        activeToken = token.ifBlank { "stream" }
    }

    fun getStreamUrl(): String = "http://127.0.0.1:$listeningPort/$activeToken"

    override fun serve(session: IHTTPSession): Response {
        return try {
            handleServe(session)
        } catch (t: Throwable) {
            newFixedLengthResponse(
                Response.Status.INTERNAL_ERROR,
                MIME_PLAINTEXT,
                "Proxy error: ${t.message ?: "unexpected failure"}"
            )
        }
    }

    private fun handleServe(session: IHTTPSession): Response {
        if (session.method != Method.GET && session.method != Method.HEAD) {
            return newFixedLengthResponse(Response.Status.METHOD_NOT_ALLOWED, MIME_PLAINTEXT, "Method Not Allowed")
        }

        if (!isActiveSession()) {
            return newFixedLengthResponse(Response.Status.SERVICE_UNAVAILABLE, MIME_PLAINTEXT, "No active torrent session")
        }

        val file = fileProvider()
        val totalLength = fileSizeProvider().takeIf { it > 0L } ?: runCatching { file?.length() ?: 0L }.getOrDefault(0L)
        if (file == null || totalLength <= 0L) {
            return newFixedLengthResponse(Response.Status.SERVICE_UNAVAILABLE, MIME_PLAINTEXT, "Torrent file not ready")
        }

        val mimeType = guessMimeType(file.name)
        val rangeHeader = session.headers["range"] ?: session.headers["Range"]

        var start = 0L
        var end = totalLength - 1L
        var isPartial = false

        if (!rangeHeader.isNullOrBlank() && rangeHeader.startsWith("bytes=", ignoreCase = true)) {
            val rangeSpec = rangeHeader.substring(6).substringBefore(',').trim()
            val parts = rangeSpec.split('-', limit = 2)
            val parsedStart = parts.getOrNull(0)?.trim()?.takeIf { it.isNotEmpty() }?.toLongOrNull()
            val parsedEnd = parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }?.toLongOrNull()

            when {
                parsedStart != null && parsedEnd != null -> {
                    start = parsedStart
                    end = min(parsedEnd, totalLength - 1L)
                }
                parsedStart != null -> {
                    start = parsedStart
                    end = totalLength - 1L
                }
                parsedEnd != null -> {
                    start = (totalLength - parsedEnd).coerceAtLeast(0L)
                    end = totalLength - 1L
                }
                else -> return rangeNotSatisfiable(totalLength)
            }

            if (start < 0L || start >= totalLength || end < start) {
                return rangeNotSatisfiable(totalLength)
            }
            isPartial = true
        }

        val contentLength = (end - start) + 1L
        runCatching { onSeekOrRead(start) }

        val response = if (session.method == Method.HEAD) {
            val status = if (isPartial) Response.Status.PARTIAL_CONTENT else Response.Status.OK
            newFixedLengthResponse(status, mimeType, "")
        } else {
            val stream = TorrentRangeInputStream(
                file = file,
                startOffset = start,
                endOffsetInclusive = end,
                isRangeReady = isRangeReady,
                onAdvance = onSeekOrRead,
                isActiveSession = isActiveSession
            )
            val status = if (isPartial) Response.Status.PARTIAL_CONTENT else Response.Status.OK
            newFixedLengthResponse(status, mimeType, stream, contentLength)
        }

        response.addHeader("Accept-Ranges", "bytes")
        response.addHeader("Connection", "close")
        response.addHeader("Cache-Control", "no-store")
        response.addHeader("Content-Length", contentLength.toString())
        if (isPartial) {
            response.addHeader("Content-Range", "bytes $start-$end/$totalLength")
        }
        return response
    }

    private fun rangeNotSatisfiable(totalLength: Long): Response {
        val res = newFixedLengthResponse(
            Response.Status.RANGE_NOT_SATISFIABLE,
            MIME_PLAINTEXT,
            "Requested Range Not Satisfiable"
        )
        res.addHeader("Content-Range", "bytes */$totalLength")
        res.addHeader("Accept-Ranges", "bytes")
        return res
    }

    private fun guessMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when (ext) {
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "avi" -> "video/x-msvideo"
            "mov" -> "video/quicktime"
            "ts", "m2ts" -> "video/mp2t"
            "wmv" -> "video/x-ms-wmv"
            "flv" -> "video/x-flv"
            else -> "application/octet-stream"
        }
    }

    private class TorrentRangeInputStream(
        private val file: File,
        startOffset: Long,
        private val endOffsetInclusive: Long,
        private val isRangeReady: (Long, Long) -> Boolean,
        private val onAdvance: (Long) -> Unit,
        private val isActiveSession: () -> Boolean
    ) : InputStream() {

        private var position: Long = startOffset
        private var lastPriorityNotify: Long = startOffset
        private var raf: RandomAccessFile? = null

        override fun read(): Int {
            val single = ByteArray(1)
            val n = read(single, 0, 1)
            return if (n == 1) single[0].toInt() and 0xFF else -1
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (position > endOffsetInclusive) return -1
            if (len <= 0 || off < 0 || off + len > b.size) return 0

            val remaining = (endOffsetInclusive - position) + 1L
            val toRead = min(len.toLong(), remaining).toInt()

            if (position - lastPriorityNotify >= PRIORITY_NOTIFY_STEP_BYTES) {
                lastPriorityNotify = position
                runCatching { onAdvance(position) }
            }

            if (!awaitPieceAvailable(position, toRead.toLong())) {
                return -1
            }

            return try {
                val handle = raf ?: run {
                    if (!file.exists()) return -1
                    RandomAccessFile(file, "r").also { raf = it }
                }
                handle.seek(position)
                val readCount = handle.read(b, off, toRead)
                if (readCount > 0) position += readCount.toLong()
                readCount
            } catch (_: Throwable) {
                -1
            }
        }

        private fun awaitPieceAvailable(offset: Long, length: Long): Boolean {
            val deadline = System.currentTimeMillis() + PIECE_WAIT_TIMEOUT_MS
            while (runCatching { isActiveSession() }.getOrDefault(false)) {
                val ready = runCatching { file.exists() && isRangeReady(offset, length) }.getOrDefault(false)
                if (ready) return true
                if (System.currentTimeMillis() >= deadline) return false
                runCatching { onAdvance(offset) }
                try {
                    Thread.sleep(100L)
                } catch (_: InterruptedException) {
                    return false
                }
            }
            return false
        }

        override fun close() {
            try {
                raf?.close()
            } catch (_: IOException) {
            } finally {
                raf = null
            }
        }

        companion object {
            private const val PRIORITY_NOTIFY_STEP_BYTES = 512L * 1024L
            private const val PIECE_WAIT_TIMEOUT_MS = 45_000L
        }
    }
}
