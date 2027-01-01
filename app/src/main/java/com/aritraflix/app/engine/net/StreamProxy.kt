package com.aritraflix.app.engine.net

import okhttp3.Dns
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.util.Base64
import java.util.UUID
import kotlin.concurrent.thread

/**
 * Loopback HTTP proxy for `libmpv`. FFmpeg can only use the system DNS; through this proxy every
 * connection it makes (playlists, segments, keys, redirects) is resolved by [dns] instead. HTTPS is
 * tunnelled with `CONNECT`, so TLS still runs between the player and the server.
 */
class StreamProxy(private val dns: Dns = SmartDns.shared) {
    private val token = UUID.randomUUID().toString().replace("-", "")
    private val authorization = "Basic " + Base64.getEncoder().encodeToString("mpv:$token".toByteArray())

    private val server by lazy {
        ServerSocket(0, 64, InetAddress.getByName("127.0.0.1")).also { socket ->
            thread(isDaemon = true, name = "stream-proxy") { accept(socket) }
        }
    }

    /** Value for mpv's `http-proxy`; the password keeps other apps from using this proxy. */
    fun proxyUrl(): String = "http://mpv:$token@127.0.0.1:${server.localPort}"

    private fun accept(listener: ServerSocket) {
        while (true) {
            val client = try {
                listener.accept()
            } catch (_: IOException) {
                return
            }
            thread(isDaemon = true, name = "stream-proxy-io") {
                try {
                    client.use(::serve)
                } catch (_: IOException) {
                    // Either side hung up: normal on every seek and stream change.
                } catch (_: IllegalArgumentException) {
                }
            }
        }
    }

    private fun serve(client: Socket) {
        client.soTimeout = HEADER_TIMEOUT_MS
        val input = BufferedInputStream(client.getInputStream())
        val output = client.getOutputStream()
        val requestLine = readLine(input)?.split(' ') ?: return
        if (requestLine.size < 3) return
        val headers = mutableListOf<String>()
        while (true) {
            val line = readLine(input) ?: return
            if (line.isEmpty()) break
            headers += line
        }
        if (headers.none { it.substringBefore(':').equals("Proxy-Authorization", true) && it.substringAfter(':').trim() == authorization }) {
            // FFmpeg sends the password only after this challenge.
            return reply(output, "407 Proxy Authentication Required", "Proxy-Authenticate: Basic realm=\"stream\"\r\n")
        }

        val (method, target, version) = requestLine
        val tunnel = method.equals("CONNECT", true)
        val uri = URI(if (tunnel) "tunnel://$target" else target)
        val host = uri.host?.removeSurrounding("[", "]") ?: return reply(output, "400 Bad Request")
        val port = if (uri.port > 0) uri.port else if (tunnel) 443 else 80

        val upstream = try {
            connect(host, port)
        } catch (_: IOException) {
            return reply(output, "502 Bad Gateway")
        }
        upstream.use {
            if (tunnel) {
                output.write("HTTP/1.1 200 Connection established\r\n\r\n".toByteArray())
                output.flush()
            } else {
                // Plain HTTP: forward one request in origin form and close, so the next one is routed anew.
                val path = (uri.rawPath?.ifEmpty { "/" } ?: "/") + (uri.rawQuery?.let { q -> "?$q" } ?: "")
                val kept = headers.filterNot { h ->
                    val name = h.substringBefore(':').lowercase()
                    name.startsWith("proxy-") || name == "connection"
                }
                val head = (listOf("$method $path $version") + kept + "Connection: close")
                    .joinToString("\r\n", postfix = "\r\n\r\n")
                upstream.getOutputStream().write(head.toByteArray(Charsets.ISO_8859_1))
            }
            client.soTimeout = 0
            val uploader = thread(isDaemon = true, name = "stream-proxy-up") {
                pump(input, upstream.getOutputStream())
                runCatching { upstream.shutdownOutput() }
            }
            pump(upstream.getInputStream(), output)
            runCatching { client.close() }
            uploader.join()
        }
    }

    private fun connect(host: String, port: Int): Socket {
        var failure: IOException = IOException("No address for $host")
        for (address in dns.lookup(host).take(MAX_ADDRESSES)) {
            val socket = Socket()
            try {
                socket.connect(InetSocketAddress(address, port), CONNECT_TIMEOUT_MS)
                return socket
            } catch (e: IOException) {
                socket.close()
                failure = e
            }
        }
        throw failure
    }

    private fun pump(from: InputStream, to: OutputStream) {
        val buffer = ByteArray(64 * 1024)
        try {
            while (true) {
                val read = from.read(buffer)
                if (read < 0) break
                to.write(buffer, 0, read)
                to.flush()
            }
        } catch (_: IOException) {
        }
    }

    private fun reply(output: OutputStream, status: String, extraHeaders: String = "") {
        output.write("HTTP/1.1 $status\r\n${extraHeaders}Content-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
        output.flush()
    }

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

    companion object {
        private const val HEADER_TIMEOUT_MS = 15_000
        private const val CONNECT_TIMEOUT_MS = 6_000
        private const val MAX_ADDRESSES = 4

        val shared: StreamProxy by lazy { StreamProxy() }
    }
}
