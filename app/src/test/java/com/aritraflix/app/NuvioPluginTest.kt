package com.aritraflix.app

import com.aritraflix.app.data.remote.AddonJsonParser
import com.aritraflix.app.data.remote.GithubSourceUrls
import com.aritraflix.app.engine.nuvio.NuvioRepo
import com.aritraflix.app.engine.nuvio.NuvioScraperRuntime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NuvioPluginTest {

    @Test
    fun githubRepositoryPageResolvesToRawManifests() {
        val expected = "https://raw.githubusercontent.com/owner/Hindi-Nuvio/HEAD/manifest.json"
        assertEquals(expected, GithubSourceUrls.candidates("https://github.com/owner/Hindi-Nuvio").first())
        assertEquals(listOf(expected), GithubSourceUrls.candidates("https://github.com/owner/Hindi-Nuvio/manifest.json"))
        assertEquals(
            "https://raw.githubusercontent.com/o/r/builds/manifest.json",
            GithubSourceUrls.candidates("github.com/o/r/tree/builds/").first()
        )
        assertTrue(GithubSourceUrls.candidates("https://raw.githubusercontent.com/o/r/main/repo.json").isEmpty())
        assertTrue(GithubSourceUrls.candidates("https://example.com/manifest.json").isEmpty())
    }

    @Test
    fun scraperManifestBecomesStreamAddon() {
        val manifest = NuvioRepo.parseManifest(
            """{"name":"Repo","scrapers":[
                {"id":"a","name":"A","filename":"providers/a.js","supportedTypes":["movie","tv"]},
                {"id":"b","filename":"providers/b.js","enabled":false}]}""",
            "https://raw.githubusercontent.com/o/r/HEAD/manifest.json"
        )!!
        assertTrue(manifest.supportsStream)
        assertFalse(manifest.supportsCatalog)
        assertEquals(1, manifest.scrapers.size)
        assertEquals("https://raw.githubusercontent.com/o/r/HEAD/providers/a.js", manifest.scrapers[0].scriptUrl)
        assertNull(NuvioRepo.parseManifest("""{"id":"x","name":"Stremio"}""", "https://x/manifest.json"))
    }

    @Test
    fun providerResultsKeepUrlAndHeaders() {
        val results = Json.parseToJsonElement(
            """[{"name":"P","title":"Film","url":"https://cdn/x.mkv","quality":"1080p","headers":{"Referer":"https://r/"}}]"""
        ).jsonArray
        val stream = AddonJsonParser.parseStreams(NuvioRepo.toStremioStreams(results, "P"), "Repo").single()
        assertEquals("https://cdn/x.mkv", stream.url)
        assertEquals("https://r/", stream.requestHeaders["Referer"])
    }

    @Test
    fun providersCannotReachLocalAddresses() {
        listOf("http://127.0.0.1:8090/x", "http://localhost/", "http://192.168.1.1/", "http://[::1]/").forEach {
            assertFalse(it, NuvioScraperRuntime.isPublicUrl(it.toHttpUrl()))
        }
        assertTrue(NuvioScraperRuntime.isPublicUrl("https://example.com/".toHttpUrl()))
    }
}
