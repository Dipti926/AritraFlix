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
import com.lagradost.cloudstream3.CloudStreamApp
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.MovieSearchResponse
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.TvSeriesLoadResponse
import com.lagradost.cloudstream3.TvSeriesSearchResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.plugins.BasePlugin
import com.lagradost.cloudstream3.plugins.Plugin
import com.lagradost.nicehttp.Requests
import dalvik.system.DexClassLoader
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.lang.reflect.InvocationTargetException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class LoadedCs3Plugin(
    val pluginId: String,
    val localFile: File,
    val version: Int,
    val pluginInstance: Plugin?,
    val apis: List<MainAPI>
)

/**
 * Downloads, verifies, DEX-loads (Android 14+ W^X read-only safe), and executes Cloudstream3 `.cs3`
 * plugins using AritraFlix's lightweight `com.lagradost.*` compatibility host.
 */
@Singleton
class CloudstreamPluginHost @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient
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
        com.lagradost.cloudstream3.app.baseClient = okHttpClient
        CloudStreamApp.context = context.applicationContext
    }

    /** Downloads a `.cs3` archive, validates ZIP/DEX integrity, marks read-only (API 34+), and loads providers. */
    suspend fun installAndDiscover(plugin: CloudstreamPluginConfig): Result<Pair<File, List<CloudstreamProviderConfig>>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeKey = sanitizeFileName(plugin.pluginId)
                val targetFile = File(pluginsDir, "${safeKey}_v${plugin.version}.cs3")

                // Remove stale versions for this plugin
                pluginsDir.listFiles()?.forEach { f ->
                    if (f.name.startsWith("${safeKey}_v") && f.name != targetFile.name) {
                        runCatching { f.setWritable(true); f.delete() }
                    }
                }

                if (!targetFile.exists() || targetFile.length() == 0L) {
                    val tmpFile = File(pluginsDir, "${safeKey}_v${plugin.version}.tmp")
                    try {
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
                        // Inspect ZIP + classes.dex + manifest.json BEFORE promoting to read-only storage
                        Cs3ArchiveInspector.inspect(tmpFile)
                        if (targetFile.exists()) {
                            runCatching { targetFile.setWritable(true); targetFile.delete() }
                        }
                        if (!tmpFile.renameTo(targetFile)) {
                            tmpFile.copyTo(targetFile, overwrite = true)
                            tmpFile.delete()
                        }
                    } catch (e: InvalidCs3ArchiveException) {
                        deleteQuietly(tmpFile)
                        deleteQuietly(targetFile)
                        throw e
                    } catch (t: Throwable) {
                        deleteQuietly(tmpFile)
                        throw t
                    }
                }

                // Android 14+ (API 34+) strictly requires dynamically loaded DEX files to be read-only
                targetFile.setReadOnly()

                loadedCache.remove(plugin.pluginId)
                val loaded = try {
                    loadPluginInternal(plugin.pluginId, targetFile, plugin.version)
                } catch (e: InvalidCs3ArchiveException) {
                    deleteQuietly(targetFile)
                    throw e
                }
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
        val removed = loadedCache.remove(pluginId)
        runCatching { removed?.pluginInstance?.beforeUnload() }
        val safeKey = sanitizeFileName(pluginId)
        pluginsDir.listFiles()?.forEach { f ->
            if (f.name.startsWith("${safeKey}_v")) {
                deleteQuietly(f)
            }
        }
        localPath?.let { p -> deleteQuietly(File(p)) }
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

            val searchResults = runCatching { api.search(cleanQuery) }.getOrNull().orEmpty().ifEmpty {
                runCatching { api.search(cleanQuery, 1)?.items }.getOrNull().orEmpty()
            }
            if (searchResults.isEmpty()) return@withTimeoutOrNull emptyList()

            val matched = pickBestSearchMatch(searchResults, type, hint) ?: return@withTimeoutOrNull emptyList()
            val loadResponse = runCatching { api.load(matched.url) }.getOrNull() ?: return@withTimeoutOrNull emptyList()

            val targetData: String? = when (loadResponse) {
                is MovieLoadResponse -> loadResponse.dataUrl
                is com.lagradost.cloudstream3.LiveStreamLoadResponse -> loadResponse.dataUrl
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
                is com.lagradost.cloudstream3.AnimeLoadResponse -> {
                    val eps = loadResponse.episodes[com.lagradost.cloudstream3.DubStatus.Subbed]
                        ?: loadResponse.episodes.values.flatten()
                    val e = hint.episodeNumber
                    val byEp = if (e != null) eps.firstOrNull { it.episode == e } else null
                    (byEp ?: eps.firstOrNull())?.data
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

            // Always inspect ZIP & manifest.json before creating DexClassLoader (never guess class names)
            val archiveInfo = Cs3ArchiveInspector.inspect(file)
            val candidates = archiveInfo.candidateClasses
            if (candidates.isEmpty()) {
                throw InvalidCs3ArchiveException("Invalid plugin archive: no loadable plugin or provider class found.")
            }

            // Enforce Android 14+ W^X read-only requirement before passing file to DexClassLoader
            file.setReadOnly()
            optimizedDir.mkdirs()

            val dexLoader = try {
                DexClassLoader(
                    file.absolutePath,
                    optimizedDir.absolutePath,
                    null,
                    context.classLoader
                )
            } catch (e: SecurityException) {
                throw IllegalStateException("Android blocked loading plugin (read-only check failed): ${e.message}", e)
            } catch (t: Throwable) {
                throw InvalidCs3ArchiveException("Invalid plugin archive: ${t.message ?: "DEX load failed"}", t)
            }

            var lastError: Throwable? = null
            for (className in candidates) {
                val result = runCatching {
                    tryInstantiateCandidate(pluginId, file, version, dexLoader, className)
                }
                val loaded = result.getOrNull()
                if (loaded != null) {
                    loadedCache[pluginId] = loaded
                    return@withLock loaded
                }
                result.exceptionOrNull()?.let { lastError = it }
            }

            throw lastError ?: IllegalStateException(
                "Incompatible plugin: could not load ${candidates.first()}."
            )
        }

    private fun tryInstantiateCandidate(
        pluginId: String,
        file: File,
        version: Int,
        dexLoader: DexClassLoader,
        className: String
    ): LoadedCs3Plugin? {
        return try {
            val clazz = dexLoader.loadClass(className)
            val ctor = clazz.getDeclaredConstructor()
            ctor.isAccessible = true
            val instance = ctor.newInstance()
            when (instance) {
                is BasePlugin -> {
                    val loadError = runCatching { instance.load() }.exceptionOrNull()
                    if (instance.registeredApis.isEmpty() && loadError != null) {
                        // Retry legacy load(context) signature if present
                        runCatching { instance.load(context.applicationContext) }
                    }
                    if (instance.registeredApis.isEmpty() && loadError != null) {
                        throw loadError
                    }
                    LoadedCs3Plugin(
                        pluginId = pluginId,
                        localFile = file,
                        version = version,
                        pluginInstance = instance,
                        apis = instance.registeredApis.toList()
                    )
                }
                is Plugin -> {
                    val loadError = runCatching { instance.load(context.applicationContext) }.exceptionOrNull()
                    if (instance.registeredApis.isEmpty() && loadError != null) {
                        throw loadError
                    }
                    LoadedCs3Plugin(
                        pluginId = pluginId,
                        localFile = file,
                        version = version,
                        pluginInstance = instance,
                        apis = instance.registeredApis.toList()
                    )
                }
                is MainAPI -> LoadedCs3Plugin(
                    pluginId = pluginId,
                    localFile = file,
                    version = version,
                    pluginInstance = null,
                    apis = listOf(instance)
                )
                else -> null
            }
        } catch (e: ClassNotFoundException) {
            throw IllegalStateException("Plugin class not found: $className", e)
        } catch (e: NoClassDefFoundError) {
            throw IllegalStateException("Incompatible plugin dependency: ${e.message ?: className}", e)
        } catch (e: SecurityException) {
            throw IllegalStateException("Security restriction loading $className: ${e.message}", e)
        } catch (e: NoSuchMethodException) {
            throw IllegalStateException("Plugin missing default constructor: $className", e)
        } catch (e: InvocationTargetException) {
            val cause = e.cause ?: e
            throw IllegalStateException("Plugin failed to initialize: ${cause.message ?: cause.javaClass.simpleName}", cause)
        } catch (t: Throwable) {
            throw IllegalStateException("Incompatible plugin ($className): ${t.message ?: t.javaClass.simpleName}", t)
        }
    }

    private fun deleteQuietly(file: File) {
        runCatching {
            if (file.exists()) {
                file.setWritable(true)
                file.delete()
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
