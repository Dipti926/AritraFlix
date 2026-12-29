package com.aritraflix.app.engine.cloudstream

import android.content.Context
import com.aritraflix.app.core.FormatUtils
import com.aritraflix.app.domain.model.CloudstreamPluginConfig
import com.aritraflix.app.domain.model.CloudstreamProviderConfig
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.StreamKind
import com.aritraflix.app.domain.model.StreamMediaHint
import com.aritraflix.app.domain.model.StreamSource
import com.aritraflix.app.domain.model.SubtitleTrack
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.MovieSearchResponse
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.TvSeriesLoadResponse
import com.lagradost.cloudstream3.TvSeriesSearchResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.plugins.Plugin
import com.lagradost.nicehttp.Requests
import dalvik.system.DexClassLoader
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton

data class LoadedCs3Plugin(
    val pluginId: String,
    val localFile: File,
    val version: Int,
    val apis: List<MainAPI>
)

/**
 * Downloads, verifies, DEX-loads (Android 14+ W^X read-only safe), and executes Cloudstream3 `.cs3`
 * plugins using AritraFlix's lightweight `com.lagradost.*` compatibility host.
 */
@Singleton
class CloudstreamPluginHost @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    private val pluginsDir: File by lazy {
        File(context.filesDir, "cloudstream_plugins").apply { mkdirs() }
    }
    private val optimizedDir: File by lazy {
        File(context.codeCacheDir, "cloudstream_dex_opt").apply { mkdirs() }
    }
    private val loadedCache = ConcurrentHashMap<String, LoadedCs3Plugin>()
    private val loadMutex = Mutex()

    init {
        Requests.defaultSharedClient = okHttpClient
    }

    /** Downloads a `.cs3` archive, validates ZIP integrity, marks read-only (API 34+), and loads providers. */
    suspend fun installAndDiscover(plugin: CloudstreamPluginConfig): Result<Pair<File, List<CloudstreamProviderConfig>>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeKey = sanitizeFileName(plugin.pluginId)
                val targetFile = File(pluginsDir, "${safeKey}_v${plugin.version}.cs3")

                // Remove stale versions for this plugin
                pluginsDir.listFiles()?.forEach { f ->
                    if (f.name.startsWith("${safeKey}_v") && f.name != targetFile.name) {
                        runCatching { f.delete() }
                    }
                }

                if (!targetFile.exists() || targetFile.length() == 0L) {
                    val tmpFile = File(pluginsDir, "${safeKey}_v${plugin.version}.tmp")
                    val req = Request.Builder()
                        .url(plugin.pluginUrl)
                        .header("User-Agent", "AritraFlix-CloudstreamHost/1.0")
                        .build()
                    okHttpClient.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) {
                            error("Failed to download ${plugin.name} (HTTP ${res.code}).")
                        }
                        val bytes = res.body?.bytes() ?: error("Empty response body for ${plugin.name}.")
                        if (bytes.isEmpty()) error("Downloaded plugin ${plugin.name} is empty.")
                        verifyFileHashIfPresent(bytes, plugin.fileHash, plugin.name)
                        tmpFile.writeBytes(bytes)
                    }
                    // Validate archive contains manifest.json and classes.dex before promoting
                    validateCs3Zip(tmpFile, plugin.name)
                    if (targetFile.exists()) {
                        runCatching { targetFile.setWritable(true); targetFile.delete() }
                    }
                    if (!tmpFile.renameTo(targetFile)) {
                        tmpFile.copyTo(targetFile, overwrite = true)
                        tmpFile.delete()
                    }
                }

                // Android 14+ (API 34+) strictly requires dynamically loaded DEX files to be read-only
                targetFile.setReadOnly()

                loadedCache.remove(plugin.pluginId)
                val loaded = loadPluginInternal(plugin.pluginId, targetFile, plugin.version)
                val existingStates = plugin.providers.associate { it.className to it.isEnabled }
                val providers = loaded.apis.map { api ->
                    val cls = api.javaClass.name
                    CloudstreamProviderConfig(
                        className = cls,
                        name = api.name.ifBlank { api.javaClass.simpleName },
                        lang = api.lang.ifBlank { plugin.language.ifBlank { "en" } },
                        supportedTypes = api.supportedTypes.map { it.name },
                        isEnabled = existingStates[cls] ?: true
                    )
                }
                targetFile to providers
            }
        }

    suspend fun getLoadedApis(plugin: CloudstreamPluginConfig): Result<List<MainAPI>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cached = loadedCache[plugin.pluginId]
                if (cached != null && cached.version == plugin.version && cached.localFile.exists()) {
                    return@runCatching cached.apis
                }
                val file = plugin.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                if (file != null) {
                    file.setReadOnly()
                    loadPluginInternal(plugin.pluginId, file, plugin.version).apis
                } else {
                    installAndDiscover(plugin).getOrThrow()
                    loadedCache[plugin.pluginId]?.apis ?: emptyList()
                }
            }
        }

    fun unloadPlugin(pluginId: String, localPath: String? = null) {
        loadedCache.remove(pluginId)
        val safeKey = sanitizeFileName(pluginId)
        pluginsDir.listFiles()?.forEach { f ->
            if (f.name.startsWith("${safeKey}_v")) {
                runCatching { f.setWritable(true); f.delete() }
            }
        }
        localPath?.let { p ->
            runCatching {
                val f = File(p)
                if (f.exists()) {
                    f.setWritable(true)
                    f.delete()
                }
            }
        }
    }

    /**
     * Queries a single enabled Cloudstream [MainAPI] provider for playable streams matching [hint].
     * Isolated with a per-provider timeout so slow or broken third-party plugins never stall playback.
     */
    suspend fun fetchStreamsFromProvider(
        api: MainAPI,
        type: MediaType,
        hint: StreamMediaHint,
        timeoutMs: Long = PROVIDER_TIMEOUT_MS
    ): List<StreamSource> = withContext(Dispatchers.IO) {
        val result = withTimeoutOrNull(timeoutMs) {
            val cleanQuery = hint.title.trim()
            if (cleanQuery.isBlank()) return@withTimeoutOrNull emptyList()

            val searchResults = runCatching { api.search(cleanQuery) }.getOrNull().orEmpty()
            if (searchResults.isEmpty()) return@withTimeoutOrNull emptyList()

            val matched = pickBestSearchMatch(searchResults, type, hint) ?: return@withTimeoutOrNull emptyList()
            val loadResponse = runCatching { api.load(matched.url) }.getOrNull() ?: return@withTimeoutOrNull emptyList()

            val targetData: String? = when (loadResponse) {
                is MovieLoadResponse -> loadResponse.dataUrl
                is TvSeriesLoadResponse -> {
                    val eps = loadResponse.episodes
                    val s = hint.seasonNumber
                    val e = hint.episodeNumber
                    val exact = if (s != null && e != null) {
                        eps.firstOrNull { (it.season ?: 1) == s && it.episode == e }
                    } else null
                    val byEp = if (exact == null && e != null) {
                        eps.firstOrNull { it.episode == e }
                    } else null
                    (exact ?: byEp ?: eps.firstOrNull())?.data
                }
                else -> null
            }
            if (targetData.isNullOrBlank()) return@withTimeoutOrNull emptyList()

            val collectedLinks = ArrayList<StreamSource>()
            val collectedSubs = ArrayList<SubtitleTrack>()
            val lock = Any()

            runCatching {
                api.loadLinks(
                    data = targetData,
                    isCasting = false,
                    subtitleCallback = { sub ->
                        if (sub.url.startsWith("http", true)) {
                            synchronized(lock) {
                                collectedSubs.add(
                                    SubtitleTrack(
                                        id = "cs3-${api.name}-${sub.url.hashCode()}",
                                        url = sub.url,
                                        language = sub.lang.ifBlank { "und" },
                                        label = "${sub.lang.ifBlank { "SUB" }} (${api.name})",
                                        sourceName = api.name
                                    )
                                )
                            }
                        }
                    },
                    callback = { link ->
                        val url = link.url.trim()
                        if (url.startsWith("http", true)) {
                            val mergedHeaders = LinkedHashMap<String, String>()
                            if (link.referer.isNotBlank()) {
                                mergedHeaders["Referer"] = link.referer
                            }
                            link.headers.forEach { (k, v) ->
                                if (v.isNotBlank()) mergedHeaders[k] = v
                            }
                            val qualityLabel = when {
                                link.quality >= 2160 -> "4K"
                                link.quality >= 1440 -> "1440p"
                                link.quality >= 1080 -> "1080p"
                                link.quality >= 720 -> "720p"
                                link.quality >= 480 -> "480p"
                                link.quality >= 360 -> "360p"
                                else -> FormatUtils.parseResolution("${link.name} ${link.source}")
                            }
                            val tags = buildList {
                                if (link.isM3u8) add("HLS")
                                if (link.isDash) add("DASH")
                                addAll(FormatUtils.parseCodecTags(link.name))
                            }.distinct()
                            val source = StreamSource(
                                id = "cs3:${api.name}:${url.hashCode()}:${collectedLinks.size}",
                                kind = StreamKind.HTTP,
                                sourceAddonName = "${api.name} · CS3",
                                title = link.name.ifBlank { link.source.ifBlank { api.name } },
                                description = listOfNotNull(
                                    link.source.takeIf { it.isNotBlank() && !it.equals(api.name, true) },
                                    link.name.takeIf { it.isNotBlank() },
                                    matched.name.takeIf { it.isNotBlank() }
                                ).distinct().joinToString(" · "),
                                url = url,
                                requestHeaders = mergedHeaders,
                                resolution = qualityLabel,
                                tags = tags
                            )
                            synchronized(lock) {
                                collectedLinks.add(source)
                            }
                        }
                    }
                )
            }

            synchronized(lock) {
                if (collectedSubs.isEmpty()) {
                    collectedLinks.toList()
                } else {
                    val subsSnapshot = collectedSubs.distinctBy { it.url }
                    collectedLinks.map { it.copy(embeddedSubtitles = subsSnapshot) }
                }
            }
        }
        result.orEmpty()
    }

    private suspend fun loadPluginInternal(pluginId: String, file: File, version: Int): LoadedCs3Plugin =
        loadMutex.withLock {
            loadedCache[pluginId]?.let { existing ->
                if (existing.version == version && existing.localFile.absolutePath == file.absolutePath) {
                    return@withLock existing
                }
            }
            val manifestRaw = ZipFile(file).use { zip ->
                val entry = zip.getEntry("manifest.json")
                    ?: error("Plugin archive missing manifest.json.")
                zip.getInputStream(entry).bufferedReader().use { it.readText() }
            }
            val manifestObj = json.parseToJsonElement(manifestRaw).jsonObject
            val pluginClassName = manifestObj["pluginClassName"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: error("Plugin manifest missing 'pluginClassName'.")

            val dexLoader = DexClassLoader(
                file.absolutePath,
                optimizedDir.absolutePath,
                null,
                context.classLoader
            )
            val clazz = dexLoader.loadClass(pluginClassName)
            val instance = clazz.getDeclaredConstructor().newInstance()
            if (instance !is Plugin) {
                error("Class $pluginClassName is not a valid Cloudstream3 Plugin.")
            }
            instance.load(context.applicationContext)
            val loaded = LoadedCs3Plugin(
                pluginId = pluginId,
                localFile = file,
                version = version,
                apis = instance.registeredApis.toList()
            )
            loadedCache[pluginId] = loaded
            loaded
        }

    private fun validateCs3Zip(file: File, pluginName: String) {
        ZipFile(file).use { zip ->
            if (zip.getEntry("manifest.json") == null || zip.getEntry("classes.dex") == null) {
                error("Downloaded file for $pluginName is not a valid Cloudstream .cs3 plugin.")
            }
        }
    }

    private fun verifyFileHashIfPresent(bytes: ByteArray, expectedRaw: String, pluginName: String) {
        val clean = expectedRaw.trim()
        if (!clean.startsWith("sha256-", ignoreCase = true)) return
        val expectedHex = clean.substringAfter('-').lowercase(Locale.ROOT)
        if (expectedHex.length != 64) return
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val actualHex = digest.joinToString("") { "%02x".format(it) }
        if (actualHex != expectedHex) {
            error("Integrity check failed for $pluginName (SHA-256 mismatch).")
        }
    }

    private fun pickBestSearchMatch(
        results: List<SearchResponse>,
        type: MediaType,
        hint: StreamMediaHint
    ): SearchResponse? {
        val normTarget = normalizeTitle(hint.title)
        return results.maxByOrNull { item ->
            var score = 0
            val normItem = normalizeTitle(item.name)
            when {
                normItem == normTarget -> score += 100
                normItem.contains(normTarget) || normTarget.contains(normItem) -> score += 55
                else -> {
                    val targetWords = normTarget.split(' ').filter { it.length > 2 }.toSet()
                    val itemWords = normItem.split(' ').filter { it.length > 2 }.toSet()
                    score += targetWords.intersect(itemWords).size * 12
                }
            }
            val itemYear = when (item) {
                is MovieSearchResponse -> item.year
                is TvSeriesSearchResponse -> item.year
                else -> null
            }
            if (hint.year != null && itemYear != null) {
                if (itemYear == hint.year) score += 30
                else if (kotlin.math.abs(itemYear - hint.year) == 1) score += 10
                else score -= 15
            }
            val wantsSeries = type == MediaType.SERIES
            val isSeries = item.type == TvType.TvSeries || item.type == TvType.Anime ||
                item.type == TvType.AsianDrama || item.type == TvType.Cartoon || item is TvSeriesSearchResponse
            if (wantsSeries == isSeries) score += 20
            score
        }?.takeIf { item ->
            val normItem = normalizeTitle(item.name)
            normItem == normTarget ||
                normItem.contains(normTarget) ||
                normTarget.contains(normItem) ||
                normTarget.split(' ').filter { it.length > 2 }
                    .intersect(normItem.split(' ').filter { it.length > 2 }.toSet()).isNotEmpty()
        }
    }

    private fun normalizeTitle(raw: String): String =
        raw.lowercase(Locale.ROOT)
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun sanitizeFileName(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(12)
        val suffix = raw.substringAfterLast("::", raw)
            .replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
            .take(36)
        return "${suffix}_$digest"
    }

    companion object {
        private const val PROVIDER_TIMEOUT_MS = 14_000L
    }
}
