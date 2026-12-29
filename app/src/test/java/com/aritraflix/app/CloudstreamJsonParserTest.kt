package com.aritraflix.app

import com.aritraflix.app.data.remote.CloudstreamJsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudstreamJsonParserTest {

    private val netMirrorRepoJson = """
        {
          "name": "NetMirror",
          "description": "Netflix, PrimeVideo, Disney+ Hotstar Contents",
          "manifestVersion": 1,
          "pluginLists": [
            "https://raw.githubusercontent.com/Sushan64/NetMirror-Extension/builds/plugins.json"
          ]
        }
    """.trimIndent()

    private val netMirrorPluginsJson = """
        [
          {
            "iconUrl": "https://raw.githubusercontent.com/Sushan64/NetMirror-Extension/refs/heads/master/Netmirror/logo.jpeg",
            "fileHash": "sha256-42595f34da064c2988205f996cc53884ffdb2669b095f42a87d75ca66044d30b",
            "apiVersion": 1,
            "repositoryUrl": "https://github.com/Sushan64/NetMirror-Extension",
            "fileSize": 55746,
            "status": 1,
            "language": "hi",
            "authors": ["Sushan64"],
            "tvTypes": ["Movie", "TvSeries"],
            "version": 47,
            "internalName": "Netmirror",
            "description": "Netflix, PrimeVideo, Disney+ Hotstar Contents in Multiple Languages",
            "url": "https://raw.githubusercontent.com/Sushan64/NetMirror-Extension/builds/Netmirror.cs3",
            "name": "Netmirror"
          }
        ]
    """.trimIndent()

    private val stremioManifestJson = """
        {
          "id": "community.nuvio.catalog",
          "name": "Nuvio Catalog",
          "version": "1.0.0",
          "resources": ["catalog", "meta"],
          "types": ["movie", "series"]
        }
    """.trimIndent()

    @Test
    fun detectsAndParsesCloudstreamRepoManifest() {
        assertTrue(CloudstreamJsonParser.looksLikeRepoManifest(netMirrorRepoJson))
        assertFalse(CloudstreamJsonParser.looksLikePluginList(netMirrorRepoJson))
        assertFalse(CloudstreamJsonParser.looksLikeRepoManifest(stremioManifestJson))

        val parsed = CloudstreamJsonParser.parseRepoManifest(netMirrorRepoJson)
        assertEquals("NetMirror", parsed.name)
        assertEquals("Netflix, PrimeVideo, Disney+ Hotstar Contents", parsed.description)
        assertEquals(1, parsed.pluginLists.size)
        assertEquals(
            "https://raw.githubusercontent.com/Sushan64/NetMirror-Extension/builds/plugins.json",
            parsed.pluginLists.first()
        )
    }

    @Test
    fun detectsAndParsesPluginListJson() {
        assertTrue(CloudstreamJsonParser.looksLikePluginList(netMirrorPluginsJson))
        assertFalse(CloudstreamJsonParser.looksLikeRepoManifest(netMirrorPluginsJson))

        val plugins = CloudstreamJsonParser.parsePluginList(netMirrorPluginsJson)
        assertEquals(1, plugins.size)
        val p = plugins.first()
        assertEquals("Netmirror", p.internalName)
        assertEquals("Netmirror", p.name)
        assertEquals(47, p.version)
        assertEquals("hi", p.language)
        assertEquals(listOf("Sushan64"), p.authors)
        assertEquals(listOf("Movie", "TvSeries"), p.tvTypes)
        assertTrue(p.url.endsWith("Netmirror.cs3"))
        assertTrue(p.fileHash.startsWith("sha256-"))
    }

    @Test
    fun detectsDirectCs3Url() {
        assertTrue(CloudstreamJsonParser.isDirectCs3Url("https://example.com/builds/Netmirror.cs3"))
        assertTrue(CloudstreamJsonParser.isDirectCs3Url("https://example.com/builds/Netmirror.cs3?v=47"))
        assertFalse(CloudstreamJsonParser.isDirectCs3Url("https://catalog.nuvio.tv/manifest.json"))
    }
}
