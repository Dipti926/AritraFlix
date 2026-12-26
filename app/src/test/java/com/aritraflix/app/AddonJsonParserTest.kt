package com.aritraflix.app

import com.aritraflix.app.data.remote.AddonJsonParser
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.StreamKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AddonJsonParserTest {

    @Test
    fun `parses Stremio and Nuvio manifest with object and string resources`() {
        val json = """
            {
              "id": "tv.nuvio.catalog",
              "name": "Nuvio Catalog",
              "version": "1.2.0",
              "description": "Default home catalog",
              "logo": "https://catalog.nuvio.tv/logo.png",
              "resources": [
                "catalog",
                { "name": "meta", "types": ["movie", "series"], "idPrefixes": ["tt"] },
                "stream",
                "subtitles"
              ],
              "types": ["movie", "series"],
              "catalogs": [
                {
                  "type": "movie",
                  "id": "popular",
                  "name": "Popular Movies",
                  "extra": [{ "name": "search", "isRequired": false }]
                }
              ]
            }
        """.trimIndent()

        val manifest = AddonJsonParser.parseManifest(json)
        assertEquals("tv.nuvio.catalog", manifest.id)
        assertEquals("Nuvio Catalog", manifest.name)
        assertTrue(manifest.supportsCatalog)
        assertTrue(manifest.supportsMeta)
        assertTrue(manifest.supportsStream)
        assertTrue(manifest.supportsSubtitles)
        assertEquals(1, manifest.catalogs.size)
        assertTrue(manifest.catalogs.first().supportsSearch)
    }

    @Test
    fun `parses HTTP infoHash magnet streams with resolution seeds size tags and subtitles`() {
        val json = """
            {
              "streams": [
                {
                  "name": "Addon 4K",
                  "title": "Sample.Movie.2024.2160p.DV.HDR10+.HEVC.Atmos\n👤 245 💾 18.4 GB",
                  "infoHash": "ABCDEF0123456789ABCDEF0123456789ABCDEF01",
                  "fileIdx": 1,
                  "sources": ["tracker:udp://tracker.example.org:1337/announce"],
                  "subtitles": [
                    { "id": "en1", "lang": "eng", "url": "https://subs.example.com/en.srt", "label": "English" }
                  ]
                },
                {
                  "name": "Magnet Source",
                  "title": "Sample 1080p x264 👤 88 💾 2.1 GB",
                  "url": "magnet:?xt=urn:btih:1111111111222222222233333333334444444444&tr=udp%3A%2F%2Ftracker2.example.org%3A6969"
                },
                {
                  "name": "Direct HTTPS",
                  "title": "Sample 1080p WEB-DL",
                  "url": "https://cdn.example.com/video.mp4",
                  "behaviorHints": {
                    "proxyHeaders": { "request": { "Referer": "https://cdn.example.com/" } }
                  }
                }
              ]
            }
        """.trimIndent()

        val streams = AddonJsonParser.parseStreams(json, "TestProvider")
        assertEquals(3, streams.size)

        val torrent = streams[0]
        assertEquals(StreamKind.TORRENT_INFOHASH, torrent.kind)
        assertEquals("abcdef0123456789abcdef0123456789abcdef01", torrent.infoHash)
        assertEquals(1, torrent.fileIdx)
        assertEquals("4K", torrent.resolution)
        assertEquals(245, torrent.seeders)
        assertEquals("18.4 GB", torrent.sizeLabel)
        assertTrue(torrent.tags.contains("HEVC"))
        assertTrue(torrent.tags.contains("DV"))
        assertEquals(1, torrent.embeddedSubtitles.size)
        assertEquals(1, torrent.trackers.size)

        val magnet = streams[1]
        assertEquals(StreamKind.MAGNET, magnet.kind)
        assertEquals("1111111111222222222233333333334444444444", magnet.infoHash)
        assertEquals(88, magnet.seeders)
        assertEquals(listOf("udp://tracker2.example.org:6969"), magnet.trackers)

        val http = streams[2]
        assertEquals(StreamKind.HTTP, http.kind)
        assertEquals("https://cdn.example.com/", http.requestHeaders["Referer"])
    }

    @Test
    fun `parses catalog and meta JSON payloads`() {
        val metaJson = """
            {
              "meta": {
                "id": "tt1234567",
                "type": "series",
                "name": "Example Show",
                "releaseInfo": "2023-2025",
                "imdbRating": "8.4",
                "moviedb_id": 99999,
                "videos": [
                  { "id": "tt1234567:1:2", "season": 1, "episode": 2, "title": "Second" },
                  { "id": "tt1234567:1:1", "season": 1, "episode": 1, "title": "Pilot" }
                ]
              }
            }
        """.trimIndent()
        val meta = AddonJsonParser.parseMeta(metaJson)!!
        assertEquals(MediaType.SERIES, meta.type)
        assertEquals(2023, meta.year)
        assertEquals(99999, meta.tmdbId)
        assertEquals(listOf(1, 2), meta.seasons.first().episodes.map { it.episodeNumber })
    }

    @Test
    fun `parses seed counts across emoji, label, compact, comma, and JSON formats`() {
        val json = """
            {
              "streams": [
                {
                  "name": "Comma Emoji",
                  "title": "Movie 1080p 👤 1,245 💾 4.2 GB",
                  "infoHash": "0123456789abcdef0123456789abcdef01234567"
                },
                {
                  "name": "Seeders Label",
                  "title": "Movie 1080p | seeders: 142 | 3.1 GB",
                  "infoHash": "0123456789abcdef0123456789abcdef01234568"
                },
                {
                  "name": "Compact S",
                  "title": "Movie 720p [S: 89] 1.5 GB",
                  "infoHash": "0123456789abcdef0123456789abcdef01234569"
                },
                {
                  "name": "Explicit JSON Field",
                  "title": "Movie 4K HEVC",
                  "infoHash": "0123456789abcdef0123456789abcdef0123456a",
                  "fileIdx": -1,
                  "behaviorHints": { "seeders": 321 }
                },
                {
                  "name": "Invalid Hash",
                  "title": "Broken 👤 999",
                  "infoHash": "deadbeef"
                },
                {
                  "name": "Malformed Magnet",
                  "title": "Broken Magnet",
                  "url": "magnet:?dn=MissingHash"
                }
              ]
            }
        """.trimIndent()

        val streams = AddonJsonParser.parseStreams(json, "SeedProvider")
        assertEquals(4, streams.size)
        assertEquals(1245, streams[0].seeders)
        assertEquals(142, streams[1].seeders)
        assertEquals(89, streams[2].seeders)
        assertEquals(321, streams[3].seeders)
        assertEquals(null, streams[3].fileIdx)
    }

    @Test
    fun `assigns unique ids when addon returns duplicate infoHash entries`() {
        val json = """
            {
              "streams": [
                { "name": "Mirror 1", "title": "1080p 👤 50", "infoHash": "0123456789abcdef0123456789abcdef01234567" },
                { "name": "Mirror 2", "title": "1080p 👤 50", "infoHash": "0123456789abcdef0123456789abcdef01234567" }
              ]
            }
        """.trimIndent()
        val streams = AddonJsonParser.parseStreams(json, "DupProvider")
        assertEquals(2, streams.size)
        assertEquals(2, streams.map { it.id }.toSet().size)
    }
}
