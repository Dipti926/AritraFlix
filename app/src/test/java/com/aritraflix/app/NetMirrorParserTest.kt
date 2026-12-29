package com.aritraflix.app

import com.aritraflix.app.engine.netmirror.NetMirrorParser
import com.aritraflix.app.engine.netmirror.NetMirrorSearchItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetMirrorParserTest {

    @Test
    fun decodesDiscoveryBaseUrlFromCheckNewTv() {
        val raw = """{"token_hash":"aHR0cHM6Ly90di5pbWdjZG4ua2lt","doms":"false","var":"1.0"}"""
        assertEquals("https://tv.imgcdn.kim", NetMirrorParser.decodeDiscoveryBaseUrl(raw))
    }

    @Test
    fun parsesSearchResultsAndMatchesBestTitle() {
        val raw = """
            {
              "ott": "nf",
              "searchResult": [
                {"id": "81398721", "t": "Stranger Things: Tales From '85"},
                {"id": "80057281", "t": "Stranger Things"}
              ]
            }
        """.trimIndent()
        val items = NetMirrorParser.parseSearchResults(raw)
        assertEquals(2, items.size)
        val best = NetMirrorParser.pickBestSearchMatch(items, "Stranger Things")
        assertNotNull(best)
        assertEquals("80057281", best?.id)
    }

    @Test
    fun parsesSeriesPostAndSeasonEpisodes() {
        val postRaw = """
            {
              "status": "ok",
              "main_id": "80057281",
              "title": "Stranger Things",
              "year": "2016",
              "type": "t",
              "season": [
                {"s": "Season 1 (8 EP)", "id": "80077209", "selected": false},
                {"s": "Season 5 (8 EP)", "id": "81297917", "selected": true}
              ],
              "episodes": [
                {"id": "81599029", "t": "Chapter One: The Crawl", "ep": "1", "info": ["E1", "S5", "71m"]}
              ]
            }
        """.trimIndent()
        val post = NetMirrorParser.parsePostResponse(postRaw)
        assertNotNull(post)
        assertEquals("80057281", post?.mainId)
        assertEquals(2016, post?.year)
        assertEquals(2, post?.seasons?.size)
        assertEquals(1, post?.seasons?.first()?.seasonNumber)
        assertEquals("80077209", post?.seasons?.first()?.id)
        assertEquals(5, post?.episodes?.first()?.seasonNumber)
        assertEquals(1, post?.episodes?.first()?.episodeNumber)

        val epsRaw = """
            {
              "ott": "nf",
              "episodes": [
                {"id": "80077368", "t": "Chapter One: The Vanishing of Will Byers", "ep": "1", "info": ["E1", "S1", "49m"]}
              ],
              "nextPageShow": 0
            }
        """.trimIndent()
        val (eps, hasNext) = NetMirrorParser.parseEpisodesResponse(epsRaw)
        assertEquals(1, eps.size)
        assertEquals("80077368", eps.first().id)
        assertFalse(hasNext)
    }

    @Test
    fun parsesPlayerResponseAndMasterHlsSummary() {
        val playerRaw = """
            {
              "status": "otp",
              "video_link": "https://tv.imgcdn.kim/newtv/hls/nf/70131314.m3u8",
              "referer": "https://net90.cc",
              "title": "Inception",
              "ep_title": "MOVIE"
            }
        """.trimIndent()
        val stream = NetMirrorParser.parsePlayerResponse(playerRaw)
        assertNotNull(stream)
        assertEquals("https://tv.imgcdn.kim/newtv/hls/nf/70131314.m3u8", stream?.videoLink)
        assertEquals("https://net90.cc", stream?.referer)

        val m3u8 = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID="subs",NAME="English",LANGUAGE="en",URI="https://subscdn.top/subs/70131314/en.m3u8"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aac",LANGUAGE="eng",NAME="1. English",DEFAULT=YES,URI="a0.m3u8"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aac",LANGUAGE="hin",NAME="2. Hindi",DEFAULT=NO,URI="a1.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=1000000,RESOLUTION=1920x1080
            1080p.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=600000,RESOLUTION=1280x720
            720p.m3u8
        """.trimIndent()
        val summary = NetMirrorParser.parseMasterPlaylistSummary(m3u8)
        assertEquals("1080p", summary.maxResolution)
        assertEquals(listOf("English", "Hindi"), summary.audioLanguages)
        assertTrue(summary.hasSubtitles)
    }

    @Test
    fun filtersDisneyRelevantTitles() {
        assertTrue(NetMirrorParser.isDisneyRelevantTitle("Avengers: Endgame"))
        assertTrue(NetMirrorParser.isDisneyRelevantTitle("Star Wars: Andor"))
        assertFalse(NetMirrorParser.isDisneyRelevantTitle("Oppenheimer"))
        assertEquals(
            "1260013556",
            NetMirrorParser.pickBestSearchMatch(
                listOf(
                    NetMirrorSearchItem("1271685555", "Avengers Endgame: Encore"),
                    NetMirrorSearchItem("1260013556", "Avengers: Endgame")
                ),
                "Avengers: Endgame"
            )?.id
        )
    }
}
