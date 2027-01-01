package com.aritraflix.app

import com.aritraflix.app.engine.player.HttpStreamAccelerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
