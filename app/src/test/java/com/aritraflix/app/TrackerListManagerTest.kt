package com.aritraflix.app

import com.aritraflix.app.domain.model.StreamKind
import com.aritraflix.app.domain.model.StreamSource
import com.aritraflix.app.engine.torrent.TorrentEngine
import com.aritraflix.app.engine.torrent.TrackerListManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

class TrackerListManagerTest {

    @Test
    fun `parseTrackerList ignores comments blanks duplicates and unsupported schemes`() {
        val raw = """
            # comment line
            udp://tracker.opentrackr.org:1337/announce

            UDP://tracker.opentrackr.org:1337/announce
            ftp://unsupported.example/announce
            https://tracker.aburaya.live:443/announce
            http://104.21.1.1:6969/announce
            wss://tracker.openwebtorrent.com
        """.trimIndent()

        val parsed = TrackerListManager.parseTrackerList(raw)
        assertEquals(
            listOf(
                "udp://tracker.opentrackr.org:1337/announce",
                "https://tracker.aburaya.live:443/announce",
                "http://104.21.1.1:6969/announce",
                "wss://tracker.openwebtorrent.com"
            ),
            parsed
        )
    }

    @Test
    fun `interleaveAndDeduplicate mixes domain and IP trackers then fallbacks`() {
        val domains = listOf(
            "udp://d1.example:1337/announce",
            "udp://d2.example:1337/announce"
        )
        val ips = listOf(
            "udp://1.1.1.1:1337/announce",
            "udp://d1.example:1337/announce", // duplicate
            "udp://2.2.2.2:1337/announce"
        )
        val fallbacks = listOf(
            "udp://2.2.2.2:1337/announce", // duplicate
            "udp://fallback.example:6969/announce"
        )

        val merged = TrackerListManager.interleaveAndDeduplicate(ips, domains, fallbacks)
        assertEquals(
            listOf(
                "udp://d1.example:1337/announce",
                "udp://1.1.1.1:1337/announce",
                "udp://d2.example:1337/announce",
                "udp://2.2.2.2:1337/announce",
                "udp://fallback.example:6969/announce"
            ),
            merged
        )
    }

    @Test
    fun `extractMagnetTrackers decodes existing tr parameters`() {
        val magnet = "magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567" +
            "&tr=udp%3A%2F%2Fexisting.one%3A1337%2Fannounce" +
            "&tr=http%3A%2F%2F192.0.2.1%3A80%2Fannounce"
        assertEquals(
            listOf(
                "udp://existing.one:1337/announce",
                "http://192.0.2.1:80/announce"
            ),
            TorrentEngine.extractMagnetTrackers(magnet)
        )
    }

    @Test
    fun `buildMagnetUri merges extra trackers deduplicates and stays under 15000 byte cap`() {
        val hugeList = (1..500).map { idx ->
            "udp://tracker-number-$idx.long-public-domain-example.org:6969/announce"
        }
        val source = StreamSource(
            id = "m1",
            kind = StreamKind.MAGNET,
            sourceAddonName = "Addon",
            title = "Big Tracker Test",
            magnetUri = "magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567" +
                "&tr=udp%3A%2F%2Fexisting.tracker.test%3A6969%2Fannounce",
            trackers = listOf("udp://existing.tracker.test:6969/announce", "udp://addon.tracker.test:1337/announce")
        )

        val magnet = TorrentEngine.buildMagnetUri(source, extraTrackers = hugeList)!!
        val utf8Bytes = magnet.toByteArray(StandardCharsets.UTF_8).size
        assertTrue("Expected magnet <= 15000 bytes but was $utf8Bytes", utf8Bytes <= 15_000)

        val trValues = Regex("""[?&]tr=([^&]+)""")
            .findAll(magnet)
            .map { URLDecoder.decode(it.groupValues[1], StandardCharsets.UTF_8.name()).lowercase() }
            .toList()
        assertEquals(trValues.size, trValues.toSet().size)
        assertTrue(trValues.contains("udp://addon.tracker.test:1337/announce"))
        assertTrue(trValues.contains("udp://existing.tracker.test:6969/announce"))
        assertTrue(trValues.contains("udp://tracker-number-1.long-public-domain-example.org:6969/announce"))
    }
}
