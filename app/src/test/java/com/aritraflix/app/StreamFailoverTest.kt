package com.aritraflix.app

import com.aritraflix.app.domain.model.StreamKind
import com.aritraflix.app.domain.model.StreamSource
import com.aritraflix.app.domain.usecase.StreamFailover
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StreamFailoverTest {

    private fun http(id: String, host: String, resolution: String = "1080p") = StreamSource(
        id = id, kind = StreamKind.HTTP, sourceAddonName = "A", title = id,
        url = "https://$host/$id.mkv", resolution = resolution
    )

    private fun torrent(id: String, seeders: Int) = StreamSource(
        id = id, kind = StreamKind.TORRENT_INFOHASH, sourceAddonName = "A", title = id,
        infoHash = id.repeat(40), seeders = seeders, resolution = "1080p"
    )

    @Test
    fun httpOnlyMovesToOtherHttpStreamsPreferringAnotherHost() {
        val first = http("1", "a.example")
        val sameHost = http("2", "a.example")
        val other = http("3", "b.example")
        val all = listOf(first, torrent("c", 500), sameHost, other)
        assertEquals(other, StreamFailover.next(first, all, emptySet()))
        assertEquals(sameHost, StreamFailover.next(other, all, setOf(StreamFailover.key(first))))
        assertNull(StreamFailover.next(first, all, setOf(other, sameHost).map(StreamFailover::key).toSet()))
    }

    @Test
    fun p2pOnlyMovesToNextBestTorrent() {
        val best = torrent("a", 90)
        val second = torrent("b", 50)
        val third = torrent("c", 10)
        val all = listOf(third, http("1", "a.example"), best, second)
        assertEquals(second, StreamFailover.next(best, all, emptySet()))
        assertEquals(third, StreamFailover.next(second, all, setOf(StreamFailover.key(best))))
        assertNull(StreamFailover.next(third, all, setOf(best, second).map(StreamFailover::key).toSet()))
    }
}
