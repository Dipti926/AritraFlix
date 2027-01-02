package com.aritraflix.app

import com.aritraflix.app.engine.torrent.TrackerLatency
import com.aritraflix.app.engine.torrent.TrackerListManager
import com.aritraflix.app.engine.torrent.TrackerProber
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import kotlin.concurrent.thread

class TrackerProberTest {

    private fun fakeTracker(delayMs: Long, reply: (ByteArray) -> ByteArray): DatagramSocket {
        val socket = DatagramSocket(0, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            runCatching {
                val packet = DatagramPacket(ByteArray(64), 64)
                socket.receive(packet)
                Thread.sleep(delayMs)
                val answer = reply(packet.data)
                socket.send(DatagramPacket(answer, answer.size, packet.socketAddress))
            }
        }
        return socket
    }

    private fun connectReply(request: ByteArray): ByteArray =
        ByteBuffer.allocate(16).putInt(0).putInt(ByteBuffer.wrap(request).getInt(12)).putLong(42L).array()

    private fun url(socket: DatagramSocket) = "udp://127.0.0.1:${socket.localPort}/announce"

    @Test
    fun `only trackers that answer the protocol are reported`() = runBlocking {
        val fast = fakeTracker(0L, ::connectReply)
        val slow = fakeTracker(300L, ::connectReply)
        val garbage = fakeTracker(0L) { "not a tracker!!!".toByteArray() }
        val silent = DatagramSocket(0, InetAddress.getByName("127.0.0.1"))
        try {
            val result = TrackerProber(timeoutMs = 1_200L)
                .probe(listOf(url(slow), url(silent), url(garbage), url(fast)))
            assertEquals(listOf(url(fast), url(slow)), result.sortedBy { it.rttMs }.map { it.url })
            assertTrue(result.maxOf { it.rttMs } >= 300L)
        } finally {
            listOf(fast, slow, garbage, silent).forEach { it.close() }
        }
    }

    @Test
    fun `fastest trackers win and aliases of one server are merged`() {
        val ranked = TrackerListManager.pickFastest(
            listOf(
                TrackerLatency("udp://slow.example:1/announce", "9.9.9.9:1", 400),
                TrackerLatency("udp://1.1.1.1:80/announce", "1.1.1.1:80", 31),
                TrackerLatency("udp://one.example:80/announce", "1.1.1.1:80", 30),
                TrackerLatency("https://web.example:443/announce", "2.2.2.2:443", 5),
                TrackerLatency("udp://mid.example:1/announce", "8.8.8.8:1", 90)
            )
        )
        assertEquals(
            listOf(
                "udp://one.example:80/announce",
                "udp://mid.example:1/announce",
                "udp://slow.example:1/announce",
                "https://web.example:443/announce"
            ),
            ranked
        )
    }

    @Test
    fun `a network that drops UDP keeps the previous list`() {
        val onlyHttp = (1..10).map { TrackerLatency("https://t$it.example/announce", "1.1.1.$it:443", 10) }
        assertTrue(TrackerListManager.pickFastest(onlyHttp).isEmpty())
    }

    @Test
    fun `the ranked list is capped`() {
        val many = (1..60).map { TrackerLatency("udp://t$it.example:80/announce", "1.1.1.$it:80", it.toLong()) }
        assertEquals(TrackerListManager.MAX_RANKED_TRACKERS, TrackerListManager.pickFastest(many).size)
    }
}
