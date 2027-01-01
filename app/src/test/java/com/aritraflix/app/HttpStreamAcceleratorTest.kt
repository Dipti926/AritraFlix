package com.aritraflix.app

import com.aritraflix.app.engine.player.HttpStreamAccelerator
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.min
import kotlin.random.Random

class HttpStreamAcceleratorTest {

    @Test
    fun shouldBypassSkipsManifestsAndLoopbackUrls() {
        assertTrue(HttpStreamAccelerator.shouldBypass(null))
        assertTrue(HttpStreamAccelerator.shouldBypass(""))
        assertTrue(HttpStreamAccelerator.shouldBypass("http://127.0.0.1:8080/video.mkv"))
        assertTrue(HttpStreamAccelerator.shouldBypass("http://localhost:9000/stream.mp4"))
        assertTrue(HttpStreamAccelerator.shouldBypass("https://cdn.example.com/live/master.m3u8?token=abc"))
        assertTrue(HttpStreamAccelerator.shouldBypass("https://cdn.example.com/dash/manifest.mpd"))
        assertTrue(HttpStreamAccelerator.shouldBypass("magnet:?xt=urn:btih:1234"))

        assertFalse(HttpStreamAccelerator.shouldBypass("https://cdn.example.com/movies/episode.mkv?sig=1"))
        assertFalse(HttpStreamAccelerator.shouldBypass("http://hoster.example.org/file.mp4"))
    }

    @Test
    fun parseByteRangeHandlesStandardOpenAndSuffixRanges() {
        val total = 10_000L
        assertEquals(0L to 1023L, HttpStreamAccelerator.parseByteRange("bytes=0-1023", total))
        assertEquals(500L to 9999L, HttpStreamAccelerator.parseByteRange("bytes=500-", total))
        assertEquals(9500L to 9999L, HttpStreamAccelerator.parseByteRange("bytes=-500", total))
        assertEquals(0L to 9999L, HttpStreamAccelerator.parseByteRange("bytes=0-999999", total))
        assertNull(HttpStreamAccelerator.parseByteRange("bytes=10000-", total))
        assertNull(HttpStreamAccelerator.parseByteRange("bytes=500-100", total))
        assertNull(HttpStreamAccelerator.parseByteRange(null, total))
    }

    @Test
    fun parseTotalFromContentRangeExtractsTotalSize() {
        assertEquals(123_456_789L, HttpStreamAccelerator.parseTotalFromContentRange("bytes 0-0/123456789"))
        assertNull(HttpStreamAccelerator.parseTotalFromContentRange("bytes 0-0/*"))
        assertNull(HttpStreamAccelerator.parseTotalFromContentRange(null))
    }

    @Test
    fun workerLimitStepsDownFourTwoOne() {
        assertEquals(2, HttpStreamAccelerator.nextWorkerLimit(4))
        assertEquals(2, HttpStreamAccelerator.nextWorkerLimit(3))
        assertEquals(1, HttpStreamAccelerator.nextWorkerLimit(2))
        assertEquals(1, HttpStreamAccelerator.nextWorkerLimit(1))
    }

    // ---- End-to-end against a fake hoster ---------------------------------------------------

    private val movie = ByteArray(3_000_017).also { Random(7).nextBytes(it) }
    private val hoster = MockWebServer()
    private val accelerator = HttpStreamAccelerator(
        OkHttpClient.Builder()
            .protocols(listOf(Protocol.HTTP_1_1))
            // Loopback names are bypassed by design, so give the fake servers public-looking ones.
            .dns(object : Dns {
                override fun lookup(hostname: String) = listOf(InetAddress.getByName("127.0.0.1"))
            })
            .build(),
        HttpStreamAccelerator.Config(
            chunkSize = 64 * 1024,
            aheadBytes = 512 * 1024,
            behindBytes = 128 * 1024,
            minStreamBytes = 1_000_000,
            retryBaseMs = 10
        )
    )

    @After
    fun tearDown() {
        accelerator.stop()
        runCatching { hoster.shutdown() }
    }

    private fun serveWith(handler: (RecordedRequest) -> MockResponse): String {
        hoster.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = handler(request)
        }
        return "http://hoster.test:${hoster.port}/Movie.2160p.HDR10.mkv"
    }

    private fun rangeResponse(request: RecordedRequest): MockResponse {
        val (start, end) = HttpStreamAccelerator.parseByteRange(request.getHeader("Range"), movie.size.toLong())!!
        return MockResponse().setResponseCode(206)
            .setHeader("Content-Range", "bytes $start-$end/${movie.size}")
            .setHeader("Content-Type", "video/x-matroska")
            .setBody(Buffer().write(movie, start.toInt(), (end - start + 1).toInt()))
    }

    private fun isProbe(request: RecordedRequest) = request.getHeader("Range") == "bytes=0-0"

    private fun open(url: String, range: String? = null) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 5_000
        readTimeout = 10_000
        if (range != null) setRequestProperty("Range", range)
    }

    private fun read(url: String, range: String? = null): ByteArray = open(url, range).inputStream.use { it.readBytes() }

    @Test
    fun servesIdenticalBytesUsingParallelConnections() {
        val running = AtomicInteger()
        val peak = AtomicInteger()
        val url = serveWith { request ->
            peak.accumulateAndGet(running.incrementAndGet(), ::maxOf)
            Thread.sleep(15)
            running.decrementAndGet()
            rangeResponse(request)
        }
        val local = accelerator.probeAndStart(url, emptyMap())!!
        assertTrue(HttpStreamAccelerator.isAcceleratorUrl(local))
        assertTrue("file name keeps HDR hints", local.endsWith("/Movie.2160p.HDR10.mkv"))
        assertArrayEquals(movie, read(local))
        assertEquals(4, peak.get())
    }

    @Test
    fun seeksReturnExactRanges() {
        val local = accelerator.probeAndStart(serveWith(::rangeResponse), emptyMap())!!
        // Abandon a read from the start, as a player does when it jumps to the MKV index and back.
        open(local, "bytes=0-").inputStream.let { it.read(ByteArray(10)); it.close() }
        assertArrayEquals(movie.copyOfRange(movie.size - 500, movie.size), read(local, "bytes=-500"))
        assertArrayEquals(movie.copyOfRange(1_500_000, movie.size), read(local, "bytes=1500000-"))
        assertArrayEquals(movie.copyOfRange(70_000, 200_001), read(local, "bytes=70000-200000"))

        val partial = open(local, "bytes=100-199")
        assertEquals(206, partial.responseCode)
        assertEquals("bytes 100-199/${movie.size}", partial.getHeaderField("Content-Range"))
        assertEquals(416, open(local, "bytes=${movie.size}-").responseCode)
        assertEquals(404, open(local.substringBefore("/aflx") + "/other").responseCode)
    }

    @Test
    fun seeksDownloadFromTheExactRequestedByte() {
        val starts = ConcurrentLinkedQueue<Long>()
        val url = serveWith {
            starts += it.getHeader("Range")!!.removePrefix("bytes=").substringBefore('-').toLong()
            rangeResponse(it)
        }
        val local = accelerator.probeAndStart(url, emptyMap())!!
        open(local, "bytes=2000000-").inputStream.use { assertEquals(movie[2_000_000], it.read().toByte()) }
        assertTrue(2_000_000L in starts)
    }

    @Test
    fun randomAbandonedSeeksNeverCorruptData() {
        val local = accelerator.probeAndStart(serveWith(::rangeResponse), emptyMap())!!
        val random = Random(42)
        repeat(150) {
            val start = if (it % 3 == 0) random.nextInt(movie.size - 1) else random.nextInt(400_000)
            val count = min(random.nextInt(1, 200_000), movie.size - start)
            val bytes = ByteArray(count)
            // The open-ended request is dropped after `count` bytes, like a player seeking again.
            open(local, "bytes=$start-").inputStream.use { input -> DataInputStream(input).readFully(bytes) }
            assertArrayEquals(movie.copyOfRange(start, start + count), bytes)
        }
    }

    @Test
    fun startsServingBeforeTheChunkIsComplete() {
        val url = serveWith { request ->
            if (isProbe(request)) rangeResponse(request)
            else rangeResponse(request).throttleBody(4_096, 250, TimeUnit.MILLISECONDS) // ~4 s per chunk
        }
        val local = accelerator.probeAndStart(url, emptyMap())!!
        val started = System.nanoTime()
        open(local, "bytes=0-").inputStream.use { assertEquals(movie[0], it.read().toByte()) }
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started) < 2_000)
    }

    @Test
    fun bypassesServersThatCannotBeAccelerated() {
        fun probeWith(response: MockResponse) = accelerator.probeAndStart(serveWith { response.clone() }, emptyMap())
        assertNull(probeWith(MockResponse().setBody("no ranges here")))
        assertNull(probeWith(MockResponse().setResponseCode(403)))
        assertNull(probeWith(MockResponse().setResponseCode(429)))
        val partial = MockResponse().setResponseCode(206).setBody("x")
        assertNull("unknown length", probeWith(partial.clone().setHeader("Content-Range", "bytes 0-0/*")))
        assertNull("too small", probeWith(partial.clone().setHeader("Content-Range", "bytes 0-0/999999")))
        assertNull(
            "manifest behind a plain URL",
            probeWith(
                partial.clone().setHeader("Content-Range", "bytes 0-0/50000000")
                    .setHeader("Content-Type", "application/vnd.apple.mpegurl")
            )
        )
    }

    @Test
    fun rateLimitingReducesConnectionsWithoutLosingData() {
        val running = AtomicInteger()
        val url = serveWith { request ->
            val parallel = running.incrementAndGet()
            try {
                Thread.sleep(5)
                if (parallel > 1) MockResponse().setResponseCode(429) else rangeResponse(request)
            } finally {
                running.decrementAndGet()
            }
        }
        val local = accelerator.probeAndStart(url, emptyMap())!!
        assertArrayEquals(movie, read(local))
        assertEquals(1, accelerator.activeWorkerLimit)
    }

    @Test
    fun resumesAfterDroppedConnections() {
        val requests = AtomicInteger()
        val url = serveWith { request ->
            val response = rangeResponse(request)
            if (!isProbe(request) && requests.incrementAndGet() % 5 == 0) {
                response.setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
            } else {
                response
            }
        }
        assertArrayEquals(movie, read(accelerator.probeAndStart(url, emptyMap())!!))
    }

    @Test
    fun fallsBackWhenHosterRejectsParallelRequests() {
        for (code in listOf(200, 403, 429)) {
            val fellBack = CountDownLatch(1)
            val url = serveWith { if (isProbe(it)) rangeResponse(it) else MockResponse().setResponseCode(code) }
            assertNotNull(accelerator.probeAndStart(url, emptyMap(), onFallback = fellBack::countDown))
            assertTrue("fallback on HTTP $code", fellBack.await(10, TimeUnit.SECONDS))
            accelerator.stop()
        }
    }

    @Test
    fun forwardsHeadersButKeepsAuthorizationOffOtherHosts() {
        val seen = ConcurrentLinkedQueue<RecordedRequest>()
        val cdnUrl = serveWith { seen += it; rangeResponse(it) }
        MockWebServer().use { addon ->
            addon.enqueue(MockResponse().setResponseCode(302).setHeader("Location", cdnUrl))
            val headers = mapOf(
                "User-Agent" to "Addon/1", "Referer" to "https://hub.example/", "Cookie" to "a=b",
                "Authorization" to "Bearer secret", "Range" to "bytes=5-"
            )
            val local = accelerator.probeAndStart("http://addon.test:${addon.port}/go", headers)!!
            assertArrayEquals(movie, read(local))
            assertEquals(1, addon.requestCount)
        }
        seen.forEach {
            assertEquals("Addon/1", it.getHeader("User-Agent"))
            assertEquals("https://hub.example/", it.getHeader("Referer"))
            assertEquals("a=b", it.getHeader("Cookie"))
            assertNull(it.getHeader("Authorization"))
        }
    }

    @Test
    fun stopClosesTheLocalServer() {
        val local = accelerator.probeAndStart(serveWith(::rangeResponse), emptyMap())!!
        accelerator.stop()
        assertThrows(IOException::class.java) { read(local) }
    }
}
