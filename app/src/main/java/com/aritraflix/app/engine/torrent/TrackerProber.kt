package com.aritraflix.app.engine.torrent

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import java.nio.ByteBuffer
import kotlin.random.Random

/** A tracker that answered from this device, and how quickly. */
data class TrackerLatency(val url: String, val endpoint: String, val rttMs: Long)

/**
 * Measures which public trackers actually answer on the current network.
 *
 * UDP trackers get a real BEP 15 `connect` request, so a reply proves the tracker itself is alive.
 * HTTP(S) trackers only get a TCP connect. No info hash is ever sent. All UDP probes share one
 * socket and the whole run is over after [timeoutMs], so it costs a few kilobytes and one brief
 * radio wake-up.
 */
class TrackerProber(private val timeoutMs: Long = 2_000L) {

    suspend fun probe(trackers: List<String>): List<TrackerLatency> = withContext(Dispatchers.IO) {
        coroutineScope {
            val udp = async { probeUdp(trackers.filter { it.startsWith("udp://", ignoreCase = true) }) }
            val tcp = trackers
                .filter { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
                .map { url -> async { probeTcp(url) } }
            udp.await() + tcp.awaitAll().filterNotNull()
        }
    }

    private suspend fun probeUdp(trackers: List<String>): List<TrackerLatency> = coroutineScope {
        if (trackers.isEmpty()) return@coroutineScope emptyList()
        val targets = trackers.map { url -> resolveAsync(this, url) }.awaitAll().filterNotNull()
        if (targets.isEmpty()) return@coroutineScope emptyList()
        runCatching { exchange(targets) }.getOrDefault(emptyList())
    }

    private fun resolveAsync(scope: CoroutineScope, url: String) = scope.async {
        withTimeoutOrNull(timeoutMs) { resolve(url)?.let { url to it } }
    }

    private suspend fun exchange(targets: List<Pair<String, InetSocketAddress>>): List<TrackerLatency> = coroutineScope {
        val results = mutableListOf<TrackerLatency>()
        DatagramSocket().use { socket ->
            val sentAt = HashMap<Int, Triple<String, InetSocketAddress, Long>>()
            for ((url, address) in targets) {
                var transaction = Random.nextInt()
                while (transaction in sentAt) transaction = Random.nextInt()
                val payload = connectRequest(transaction)
                sentAt[transaction] = Triple(url, address, System.nanoTime())
                runCatching { socket.send(DatagramPacket(payload, payload.size, address)) }
            }
            val deadline = System.nanoTime() + timeoutMs * 1_000_000L
            val buffer = ByteArray(64)
            while (sentAt.isNotEmpty()) {
                ensureActive()
                val leftMs = (deadline - System.nanoTime()) / 1_000_000L
                if (leftMs <= 0L) break
                socket.soTimeout = leftMs.toInt().coerceAtMost(250)
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                } catch (_: SocketTimeoutException) {
                    continue
                } catch (_: java.io.IOException) {
                    // An ICMP "unreachable" for one tracker must not end the run for the others.
                    continue
                }
                val transaction = parseConnectReply(packet.data, packet.length) ?: continue
                val sent = sentAt[transaction] ?: continue
                if (sent.second.address != packet.address) continue
                sentAt.remove(transaction)
                results += TrackerLatency(
                    url = sent.first,
                    endpoint = "${sent.second.address.hostAddress}:${sent.second.port}",
                    rttMs = (System.nanoTime() - sent.third) / 1_000_000L
                )
            }
        }
        results
    }

    private fun probeTcp(url: String): TrackerLatency? = runCatching {
        val address = resolve(url) ?: return null
        val start = System.nanoTime()
        Socket().use { it.connect(address, timeoutMs.toInt()) }
        TrackerLatency(
            url = url,
            endpoint = "${address.address.hostAddress}:${address.port}",
            rttMs = (System.nanoTime() - start) / 1_000_000L
        )
    }.getOrNull()

    companion object {
        private const val PROTOCOL_ID = 0x41727101980L
        private const val ACTION_CONNECT = 0

        internal fun connectRequest(transaction: Int): ByteArray =
            ByteBuffer.allocate(16).putLong(PROTOCOL_ID).putInt(ACTION_CONNECT).putInt(transaction).array()

        /** Returns the transaction id of a valid connect reply, or null. */
        internal fun parseConnectReply(data: ByteArray, length: Int): Int? {
            if (length < 16) return null
            val buf = ByteBuffer.wrap(data, 0, length)
            return if (buf.getInt() == ACTION_CONNECT) buf.getInt() else null
        }

        private fun resolve(url: String): InetSocketAddress? = runCatching {
            val uri = URI(url)
            val port = when {
                uri.port > 0 -> uri.port
                uri.scheme.equals("https", true) -> 443
                else -> 80
            }
            val ip = InetAddress.getByName(uri.host ?: return null)
            // DNS blocklists answer 0.0.0.0 or 127.0.0.1 for filtered trackers.
            if (ip.isAnyLocalAddress) null else InetSocketAddress(ip, port)
        }.getOrNull()
    }
}
