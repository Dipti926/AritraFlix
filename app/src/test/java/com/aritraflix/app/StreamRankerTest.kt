package com.aritraflix.app

import com.aritraflix.app.domain.model.StreamKind
import com.aritraflix.app.domain.model.StreamSource
import com.aritraflix.app.domain.usecase.StreamRanker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StreamRankerTest {

    private fun p2p(id: String, seeds: Int, res: String, tags: List<String> = emptyList(), size: Long = 1_000_000_000L) =
        StreamSource(
            id = id,
            kind = StreamKind.TORRENT_INFOHASH,
            sourceAddonName = "TestAddon",
            title = id,
            infoHash = "0123456789abcdef0123456789abcdef01234567",
            resolution = res,
            tags = tags,
            sizeBytes = size,
            seeders = seeds
        )

    private fun http(id: String, res: String) =
        StreamSource(
            id = id,
            kind = StreamKind.HTTP,
            sourceAddonName = "HttpAddon",
            title = id,
            url = "https://example.com/$id.mp4",
            resolution = res
        )

    @Test
    fun `empty list returns null and empty`() {
        assertNull(StreamRanker.pickBest(emptyList()))
        assertEquals(emptyList<StreamSource>(), StreamRanker.rankForAutoBestSeed(emptyList()))
    }

    @Test
    fun `auto best seed filters dead torrents and prioritizes highest healthy seed count`() {
        val dead4k = p2p("dead4k", seeds = 0, res = "4K")
        val low1080 = p2p("low1080", seeds = 5, res = "1080p")
        val healthy720 = p2p("healthy720", seeds = 180, res = "720p")
        val best1080 = p2p("best1080", seeds = 420, res = "1080p")
        val directHttp = http("direct", res = "1080p")

        val ranked = StreamRanker.rankForAutoBestSeed(listOf(dead4k, low1080, directHttp, healthy720, best1080))
        assertEquals(listOf("best1080", "healthy720", "low1080", "direct"), ranked.map { it.id })
        assertEquals("best1080", StreamRanker.pickBest(ranked)?.id)
    }

    @Test
    fun `auto best seed rejects invalid infoHashes and malformed URLs`() {
        val badHash = p2p("badHash", seeds = 999, res = "4K").copy(infoHash = "not-a-valid-hash")
        val badMagnet = StreamSource(
            id = "badMagnet",
            kind = StreamKind.MAGNET,
            sourceAddonName = "TestAddon",
            title = "bad",
            magnetUri = "magnet:?xt=urn:btih:short",
            seeders = 500
        )
        val badHttp = http("badHttp", res = "1080p").copy(url = "ftp://invalid.example.com/v.mp4")
        val validBase32 = StreamSource(
            id = "validBase32",
            kind = StreamKind.MAGNET,
            sourceAddonName = "TestAddon",
            title = "ok",
            magnetUri = "magnet:?xt=urn:btih:ABCDEFGHIJKLMNOPQRSTUVWXYZ234567",
            seeders = 12
        )

        val ranked = StreamRanker.rankForAutoBestSeed(listOf(badHash, badMagnet, badHttp, validBase32))
        assertEquals(listOf("validBase32"), ranked.map { it.id })
        assertEquals("validBase32", StreamRanker.pickBest(listOf(badHash, badMagnet, badHttp, validBase32))?.id)
        assertEquals(listOf("validBase32"), StreamRanker.sortForManualPicker(listOf(badHash, badMagnet, badHttp, validBase32)).map { it.id })
    }

    @Test
    fun `auto best seed returns null when only dead zero-seed torrents exist`() {
        val dead1 = p2p("dead1", seeds = 0, res = "4K")
        val dead2 = p2p("dead2", seeds = 0, res = "1080p")

        assertEquals(emptyList<StreamSource>(), StreamRanker.rankForAutoBestSeed(listOf(dead1, dead2)))
        assertNull(StreamRanker.pickBest(listOf(dead1, dead2)))
    }

    @Test
    fun `tie on seed count breaks by resolution HDR and smaller reasonable size`() {
        val plain1080 = p2p("plain1080", seeds = 100, res = "1080p", tags = listOf("H.264"), size = 5_000_000_000L)
        val dv4kHeavy = p2p("dv4kHeavy", seeds = 100, res = "4K", tags = listOf("DV", "HEVC"), size = 30_000_000_000L)
        val dv4kCompact = p2p("dv4kCompact", seeds = 100, res = "4K", tags = listOf("DV", "HEVC"), size = 12_000_000_000L)

        val ranked = StreamRanker.rankForAutoBestSeed(listOf(plain1080, dv4kHeavy, dv4kCompact))
        assertEquals(listOf("dv4kCompact", "dv4kHeavy", "plain1080"), ranked.map { it.id })
    }

    @Test
    fun `falls back to direct HTTP when only zero-seed torrents exist`() {
        val dead = p2p("dead", seeds = 0, res = "4K")
        val httpStream = http("http1080", res = "1080p")

        assertEquals("http1080", StreamRanker.pickBest(listOf(dead, httpStream))?.id)
    }
}
