package com.aritraflix.app

import com.aritraflix.app.core.Constants
import com.aritraflix.app.core.FormatUtils
import com.aritraflix.app.domain.model.StreamKind
import com.aritraflix.app.domain.model.StreamSource
import com.aritraflix.app.engine.torrent.TorrentEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TorrentMagnetUtilsTest {

    @Test
    fun `normalizes hex and Base32 infoHashes to canonical lowercase hex`() {
        val hex = "ABCDEF0123456789ABCDEF0123456789ABCDEF01"
        assertEquals(hex.lowercase(), FormatUtils.normalizeInfoHashToHex(hex))

        // Base32 of "01234567890123456789" (20 bytes)
        val b32 = "GAYTEMZUGU3DOOBZ" + "GAYTEMZUGU3DOOBZ"
        assertEquals("3031323334353637383930313233343536373839", FormatUtils.normalizeInfoHashToHex(b32))

        assertNull(FormatUtils.normalizeInfoHashToHex("short"))
        assertNull(FormatUtils.normalizeInfoHashToHex(""))
        assertNull(FormatUtils.normalizeInfoHashToHex(null))
    }

    @Test
    fun `buildMagnetUri converts Base32 magnet and appends default trackers deduplicated`() {
        val b32 = "GAYTEMZUGU3DOOBZGAYTEMZUGU3DOOBZ"
        val source = StreamSource(
            id = "s1",
            kind = StreamKind.MAGNET,
            sourceAddonName = "Test",
            title = "Sample Movie",
            magnetUri = "magnet:?xt=urn:btih:$b32",
            trackers = listOf(Constants.DEFAULT_TRACKERS.first(), "udp://custom.tracker.test:6969/announce")
        )
        val magnet = TorrentEngine.buildMagnetUri(source)!!
        assertTrue(magnet.startsWith("magnet:?xt=urn:btih:3031323334353637383930313233343536373839"))
        assertTrue(magnet.contains("custom.tracker.test"))
        // Default tracker should appear only once even when supplied by both addon & defaults
        val encodedDefault = java.net.URLEncoder.encode(Constants.DEFAULT_TRACKERS.first(), "UTF-8")
        val occurrences = magnet.split(encodedDefault).size - 1
        assertEquals(1, occurrences)
    }

    @Test
    fun `buildMagnetUri rejects malformed streams cleanly`() {
        val bad = StreamSource(
            id = "bad",
            kind = StreamKind.TORRENT_INFOHASH,
            sourceAddonName = "Test",
            title = "Bad",
            infoHash = "not-valid"
        )
        assertNull(TorrentEngine.buildMagnetUri(bad))
    }
}
