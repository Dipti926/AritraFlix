package com.aritraflix.app.engine.nuvio

import android.content.Context
import com.aritraflix.app.data.remote.AddonJsonParser
import com.aritraflix.app.data.remote.TmdbService
import com.aritraflix.app.domain.model.AddonManifest
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.NuvioScraper
import com.aritraflix.app.domain.model.StreamSource
import com.whl.quickjs.android.QuickJSLoader
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/** Downloads, caches and runs the providers of installed Nuvio plugin repositories. */
@Singleton
class NuvioPluginHost @Inject constructor(
    @ApplicationContext private val context: Context,
    private val client: OkHttpClient,
    private val tmdbService: TmdbService
) {
    private val runtime by lazy {
        QuickJSLoader.init()
        NuvioScraperRuntime(client, asset("nuvio/bootstrap.js"), asset("nuvio/libs.js"))
    }

    /** Each running provider holds its own JS heap. */
    private val slots = Semaphore(MAX_PARALLEL_PROVIDERS)

    /** Fetches every provider script so a broken repository fails at install time. */
    suspend fun install(manifest: AddonManifest) = coroutineScope {
        val loaded = manifest.scrapers.map { scraper ->
            async(Dispatchers.IO) { runCatching { script(scraper, refresh = true) }.isSuccess }
        }.awaitAll()
        require(loaded.any { it }) { "Could not download any provider from this Nuvio repository." }
    }

    suspend fun fetchStreams(
        manifest: AddonManifest,
        type: MediaType,
        id: String
    ): List<StreamSource> = coroutineScope {
        val parts = id.split(':')
        val isTmdb = parts.first().equals("tmdb", true)
        val mediaId = if (isTmdb) parts.getOrNull(1).orEmpty() else parts.first()
        val numbers = parts.drop(if (isTmdb) 2 else 1)
        val tmdbId = (if (isTmdb) mediaId else resolveTmdbId(type, mediaId))
            ?: throw IOException("No TMDB id for this title")

        val isSeries = type == MediaType.SERIES
        val wanted = if (isSeries) setOf("tv", "series") else setOf("movie")
        val results = manifest.scrapers
            .filter { scraper -> scraper.types.isEmpty() || scraper.types.any { it in wanted } }
            .map { scraper ->
                async(Dispatchers.IO) {
                    slots.withPermit {
                        runCatching {
                            val code = script(scraper)
                            val raw = runtime.run(
                                providerJs = code,
                                tmdbId = tmdbId,
                                mediaType = if (isSeries) "tv" else "movie",
                                season = if (isSeries) numbers.getOrNull(0)?.toIntOrNull() else null,
                                episode = if (isSeries) numbers.getOrNull(1)?.toIntOrNull() else null,
                                isCancelled = { !isActive }
                            )
                            val label = "${manifest.name} · ${scraper.name}"
                            AddonJsonParser.parseStreams(NuvioRepo.toStremioStreams(raw, scraper.name), label)
                        }
                    }
                }
            }.awaitAll()

        results.forEach { result -> (result.exceptionOrNull() as? CancellationException)?.let { throw it } }
        val streams = results.flatMap { it.getOrDefault(emptyList()) }
        if (streams.isEmpty() && results.isNotEmpty() && results.all { it.isFailure }) {
            throw IOException(results.first().exceptionOrNull()?.message ?: "Every provider failed")
        }
        streams
    }

    private suspend fun resolveTmdbId(type: MediaType, mediaId: String): String? {
        if (!mediaId.startsWith("tt")) return mediaId.toIntOrNull()?.toString()
        runCatching { tmdbService.fetchFullDetails(type, mediaId, imdbId = mediaId)?.id }
            .getOrNull()?.let { return it.toString() }
        // Without a TMDB key, Stremio's public metadata add-on maps IMDb ids to TMDB ids.
        return withContext(Dispatchers.IO) {
            runCatching {
                val raw = download("https://v3-cinemeta.strem.io/meta/${type.apiValue}/$mediaId.json")
                val meta = (Json.parseToJsonElement(raw) as JsonObject)["meta"] as JsonObject
                (meta["moviedb_id"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()?.toString()
            }.getOrNull()
        }
    }

    /** Providers change often: refresh daily, but keep working from the cached copy when offline. */
    private fun script(scraper: NuvioScraper, refresh: Boolean = false): String {
        val directory = File(context.filesDir, "nuvio").apply { mkdirs() }
        val name = MessageDigest.getInstance("SHA-256").digest(scraper.scriptUrl.toByteArray())
            .joinToString("") { "%02x".format(it) }
        val file = File(directory, "$name.js")
        val fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < SCRIPT_TTL_MS
        if (fresh && !refresh) return file.readText()
        return try {
            download(scraper.scriptUrl).also { file.writeText(it) }
        } catch (e: IOException) {
            if (file.exists()) file.readText() else throw e
        }
    }

    private fun download(url: String): String =
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for $url")
            response.body?.string().orEmpty()
        }

    private fun asset(path: String): String = context.assets.open(path).bufferedReader().use { it.readText() }

    private companion object {
        const val MAX_PARALLEL_PROVIDERS = 4
        const val SCRIPT_TTL_MS = 24 * 60 * 60_000L
    }
}
