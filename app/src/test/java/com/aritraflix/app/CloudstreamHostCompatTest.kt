package com.aritraflix.app

import com.fleeksoft.ksoup.Ksoup
import com.lagradost.cloudstream3.Episode
import com.lagradost.cloudstream3.LoadResponse.Companion.addActors
import com.lagradost.cloudstream3.LoadResponse.Companion.addAniListId
import com.lagradost.cloudstream3.LoadResponse.Companion.addImdbUrl
import com.lagradost.cloudstream3.LoadResponse.Companion.addMalId
import com.lagradost.cloudstream3.LoadResponse.Companion.getAniListId
import com.lagradost.cloudstream3.LoadResponse.Companion.getImdbId
import com.lagradost.cloudstream3.LoadResponse.Companion.getMalId
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.Score
import com.lagradost.cloudstream3.SearchQuality
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.addSeasonNames
import com.lagradost.cloudstream3.extractors.helper.AesHelper
import com.lagradost.cloudstream3.fixUrlNull
import com.lagradost.cloudstream3.getQualityFromString
import com.lagradost.cloudstream3.json
import com.lagradost.cloudstream3.mainPageOf
import com.lagradost.cloudstream3.mapper
import com.lagradost.cloudstream3.newMovieLoadResponse
import com.lagradost.cloudstream3.newTvSeriesLoadResponse
import com.lagradost.cloudstream3.plugins.BasePlugin
import com.lagradost.cloudstream3.runAllAsync
import com.lagradost.cloudstream3.utils.AtomicMutableList
import com.lagradost.cloudstream3.utils.Coroutines.ioWork
import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.JsUnpacker
import com.lagradost.cloudstream3.utils.M3u8Helper
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.SubtitleHelper
import com.lagradost.cloudstream3.utils.getAndUnpack
import com.lagradost.cloudstream3.utils.getQualityFromName
import com.lagradost.cloudstream3.utils.httpsify
import com.lagradost.cloudstream3.utils.loadExtractor
import io.ktor.http.Url
import io.ktor.http.decodeURLQueryComponent
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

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
        assertEquals("var x=\"ok\";", getAndUnpack(packed))
    }

    @Test
    fun pluginExtractorRegistrationAndLoadExtractorOverloadsWork() = runBlocking {
        val plugin = object : BasePlugin() {
            override fun load() {
                val extractor = object : ExtractorApi() {
                    override val name = "UnitTestHost"
                    override val mainUrl = "https://unittest-host.invalid"
                    override suspend fun getUrl(url: String, referer: String?): List<ExtractorLink> =
                        listOf(
                            ExtractorLink(
                                source = name,
                                name = "1080p",
                                url = "$url/stream.m3u8",
                                referer = referer.orEmpty(),
                                quality = 1080,
                                type = ExtractorLinkType.M3U8
                            )
                        )
                }
                registerExtractorAPI(extractor)
            }
        }
        plugin.load()

        val found3 = ArrayList<ExtractorLink>()
        assertTrue(loadExtractor("https://unittest-host.invalid/v/1", {}, { found3.add(it) }))
        assertEquals(1, found3.size)

        val found4 = ArrayList<ExtractorLink>()
        assertTrue(loadExtractor("https://unittest-host.invalid/v/2", "https://ref.invalid", {}, { found4.add(it) }))
        assertEquals("https://ref.invalid", found4[0].referer)
    }

    @Test
    fun loadResponseEpisodeSubtitleAndHelpersMatchUpstream() = runBlocking {
        val api = object : MainAPI() {
            override var name = "TestAPI"
            override var mainUrl = "https://example.test"
        }

        val movieFromString = api.newMovieLoadResponse("Title", "/m/1", TvType.Movie, "https://stream/1") {
            contentRating = "PG-13"
            logoUrl = "https://img/logo.png"
            addActors(listOf("Actor A", "Actor B"))
            addMalId(123)
            addAniListId(456)
            addImdbUrl("https://www.imdb.com/title/tt1234567/")
        }
        assertEquals("PG-13", movieFromString.contentRating)
        assertEquals("https://img/logo.png", movieFromString.logoUrl)
        assertEquals(2, movieFromString.actors?.size)
        assertEquals("123", movieFromString.getMalId())
        assertEquals("456", movieFromString.getAniListId())
        assertEquals("tt1234567", movieFromString.getImdbId())

        val movieFromObject = api.newMovieLoadResponse("Obj", "/m/2", TvType.Movie, mapOf("id" to 9))
        assertTrue(movieFromObject.dataUrl.contains("9"))

        val ep = Episode(data = "d1", name = "Ep 1", season = 1, episode = 1, score = Score.from10(8.5))
        val epCopy = ep.copy(name = "Ep 1 Fixed")
        assertEquals("Ep 1 Fixed", epCopy.name)
        assertEquals(8.5, epCopy.score?.value ?: 0.0, 0.001)

        val series = api.newTvSeriesLoadResponse("Show", "/s/1", TvType.TvSeries, listOf(epCopy))
        series.addSeasonNames(listOf("Arc One", "Arc Two"))
        assertEquals(2, series.seasonNames?.size)

        val sub = SubtitleFile("en", "https://subs/1.vtt")
        sub.headers = mapOf("Referer" to "https://example.test")
        assertEquals("https://example.test", sub.headers?.get("Referer"))

        assertEquals("https://cdn.example.com/a.mp4", httpsify("//cdn.example.com/a.mp4"))
        assertEquals("Hindi", SubtitleHelper.fromTagToEnglishLanguageName("hi"))
        assertEquals("English", SubtitleHelper.fromTagToEnglishLanguageName("eng"))
    }

    @Test
    fun coroutinesAtomicListAesKtorAndKsoupShimsWork() = runBlocking {
        val list = AtomicMutableList(mutableListOf("a"))
        list.withLock { list.add("b") }
        assertEquals(2, list.size)

        val count = AtomicInteger(0)
        runAllAsync(
            { count.incrementAndGet() },
            { count.incrementAndGet() }
        )
        assertEquals(2, count.get())

        val worked = "ok".ioWork { "$it!" }
        assertEquals("ok!", worked)

        val key = "12345678901234567890123456789012".toByteArray(Charsets.UTF_8)
        val encrypted = AesHelper.cryptoAESHandler("hello world", key, encrypt = true)
        assertNotNull(encrypted)
        assertEquals("hello world", AesHelper.cryptoAESHandler(encrypted!!, key, encrypt = false))

        val parsed = Url("https://example.com:8443/a/b?q=hello%20world")
        assertEquals("https", parsed.protocol.name)
        assertEquals("example.com", parsed.host)
        assertEquals(8443, parsed.port)
        assertEquals("hello world", parsed.parameters["q"])
        assertEquals("a%20b", "a b".encodeURLParameter())
        assertEquals("a b", "a%20b".decodeURLQueryComponent())

        val doc = Ksoup.parse("<html><head><title>Hi</title></head><body><a href='https://x'>Go</a></body></html>")
        assertEquals("Hi", doc.title())
        assertEquals("https://x", doc.select("a").attr("href"))
    }
}
