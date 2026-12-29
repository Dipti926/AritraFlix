package com.aritraflix.app

import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SearchQuality
import com.lagradost.cloudstream3.fixUrlNull
import com.lagradost.cloudstream3.getQualityFromString
import com.lagradost.cloudstream3.json
import com.lagradost.cloudstream3.mainPageOf
import com.lagradost.cloudstream3.mapper
import com.lagradost.cloudstream3.utils.JsUnpacker
import com.lagradost.cloudstream3.utils.M3u8Helper
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.getQualityFromName
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudstreamHostCompatTest {

    @Test
    fun mainPageOfCreatesOrderedMainPageDataList() {
        val pages = mainPageOf(
            "https://example.com/movies" to "Movies",
            "/series" to "Series"
        )
        assertEquals(2, pages.size)
        assertEquals("Movies", pages[0].name)
        assertEquals("https://example.com/movies", pages[0].data)
        assertEquals("Series", pages[1].name)
        assertEquals("/series", pages[1].data)
    }

    @Test
    fun fixUrlNullAndQualityHelpersWork() {
        val api = object : MainAPI() {
            override var mainUrl = "https://example.org"
        }
        assertEquals("https://example.org/watch/1", api.fixUrlNull("/watch/1"))
        assertEquals("https://cdn.example.org/a.m3u8", api.fixUrlNull("//cdn.example.org/a.m3u8"))
        assertNull(api.fixUrlNull("   "))

        assertEquals(SearchQuality.FourK, getQualityFromString("4K UHD"))
        assertEquals(SearchQuality.BlueRay, getQualityFromString("BluRay 1080p"))
        assertEquals(Qualities.P1080.value, getQualityFromName("1080p FHD"))
        assertEquals(Qualities.P720.value, getQualityFromName("720p HD"))
    }

    @Test
    fun jsonMapperAndM3u8HelperAndJsUnpackerWork() {
        assertNotNull(json)
        assertNotNull(mapper)
        assertTrue(MainAPI.settingsForProvider.enableAdult.not())

        val links = runBlocking {
            M3u8Helper.generateM3u8(
                source = "TestSrc",
                streamUrl = "https://example.com/master.m3u8",
                referer = "https://example.com/",
                quality = 1080
            )
        }
        assertEquals(1, links.size)
        assertTrue(links[0].isM3u8)
        assertEquals(1080, links[0].quality)

        val packed = "eval(function(p,a,c,k,e,d){return p}('0 1=\"2\";',3,3,'var|x|ok'.split('|'),0,{}))"
        val unpacker = JsUnpacker(packed)
        assertTrue(unpacker.detect())
        assertEquals("var x=\"ok\";", unpacker.unpack())
    }
}
