package com.aritraflix.app

import com.aritraflix.app.data.remote.CloudstreamJsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudstreamJsonParserTest {

    private val sampleRepoJson = """
        {
          "name": "Example Repo",
          "description": "Multi-source Cloudstream repository",
          "manifestVersion": 1,
          "pluginLists": [
            "https://raw.githubusercontent.com/example/ext/builds/plugins.json"
          ]
        }
    """.trimIndent()

    private val samplePluginsJson = """
        [
          {
            "iconUrl": "https://raw.githubusercontent.com/example/ext/main/logo.png",
            "fileHash": "sha256-42595f34da064c2988205f996cc53884ffdb2669b095f42a87d75ca66044d30b",
            "apiVersion": 1,
            "repositoryUrl": "https://github.com/example/ext",
            "fileSize": 55746,
            "status": 1,
            "language": "en",
            "authors": ["AuthorA"],
            "tvTypes": ["Movie", "TvSeries"],
            "version": 47,
            "internalName": "SamplePlugin",
            "description": "Sample multi-provider plugin",
            "url": "https://raw.githubusercontent.com/example/ext/builds/SamplePlugin.cs3",
            "name": "SamplePlugin"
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
        assertTrue(CloudstreamJsonParser.looksLikeRepoManifest(sampleRepoJson))
        assertFalse(CloudstreamJsonParser.looksLikePluginList(sampleRepoJson))
        assertFalse(CloudstreamJsonParser.looksLikeRepoManifest(stremioManifestJson))

        val parsed = CloudstreamJsonParser.parseRepoManifest(sampleRepoJson)
        assertEquals("Example Repo", parsed.name)
        assertEquals(1, parsed.pluginLists.size)
        assertEquals(
            "https://raw.githubusercontent.com/example/ext/builds/plugins.json",
            parsed.pluginLists.first()
        )
    }

    @Test
    fun detectsAndParsesPluginListJsonAndRelativeUrls() {
        assertTrue(CloudstreamJsonParser.looksLikePluginList(samplePluginsJson))
        assertFalse(CloudstreamJsonParser.looksLikeRepoManifest(samplePluginsJson))

        val plugins = CloudstreamJsonParser.parsePluginList(samplePluginsJson)
        assertEquals(1, plugins.size)
        assertEquals("SamplePlugin", plugins.first().internalName)
        assertEquals(47, plugins.first().version)

        val relativeRepo = """{"name":"Rel","pluginLists":["./plugins.json"]}"""
        val parsedRel = CloudstreamJsonParser.parseRepoManifest(
            relativeRepo,
            baseUrl = "https://raw.githubusercontent.com/example/ext/main/repo.json"
        )
        assertEquals(
            "https://raw.githubusercontent.com/example/ext/main/plugins.json",
            parsedRel.pluginLists.first()
        )
    }

    @Test
    fun normalizesGithubBlobAndStremioUrls() {
        assertEquals(
            "https://raw.githubusercontent.com/owner/repo/builds/repo.json",
            CloudstreamJsonParser.normalizeInputUrl("https://github.com/owner/repo/blob/builds/repo.json")
        )
        assertEquals(
            "https://raw.githubusercontent.com/owner/repo/builds/repo.json",
            CloudstreamJsonParser.normalizeInputUrl("cloudstreamrepo://raw.githubusercontent.com/owner/repo/builds/repo.json")
        )
        assertEquals(
            "https://raw.githubusercontent.com/owner/repo/builds/repo.json",
            CloudstreamJsonParser.normalizeInputUrl("CloudstreamRepo://raw.githubusercontent.com/owner/repo/builds/repo.json")
        )
        assertEquals(
            "https://example.com/manifest.json",
            CloudstreamJsonParser.normalizeInputUrl("stremio://example.com/manifest.json#frag")
        )
        assertTrue(CloudstreamJsonParser.isDirectCs3Url("https://example.com/builds/Sample.cs3"))
        assertTrue(CloudstreamJsonParser.isDirectCs3Url("https://example.com/builds/Sample.cs3?v=47"))
        assertFalse(CloudstreamJsonParser.isDirectCs3Url("https://example.com/manifest.json"))
    }

    @Test
    fun detectsStremioManifestAndMultiAddonBundles() {
        assertTrue(CloudstreamJsonParser.looksLikeStremioManifest(stremioManifestJson))
        assertFalse(CloudstreamJsonParser.looksLikeStremioManifest(sampleRepoJson))

        val bundle = """
            {
              "addons": [
                "https://addon1.example.com/manifest.json",
                {"transportUrl": "https://addon2.example.com/manifest.json"},
                {"manifestUrl": "stremio://addon3.example.com/manifest.json"}
              ]
            }
        """.trimIndent()
        val urls = CloudstreamJsonParser.extractAddonBundleUrls(bundle)
        assertEquals(
            listOf(
                "https://addon1.example.com/manifest.json",
                "https://addon2.example.com/manifest.json",
                "https://addon3.example.com/manifest.json"
            ),
            urls
        )
    }
}
