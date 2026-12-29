@file:JvmName("ExtractorApiKt")
package com.lagradost.cloudstream3.utils

import android.content.Context
import android.content.SharedPreferences
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.nicehttp.JacksonDefaultParser
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

enum class ExtractorLinkType {
    VIDEO,
    M3U8,
    DASH,
    TORRENT,
    MAGNET
}

val INFER_TYPE: ExtractorLinkType = ExtractorLinkType.VIDEO

enum class Qualities(val value: Int) {
    Unknown(400),
    P144(144),
    P240(240),
    P360(360),
    P480(480),
    P720(720),
    P1080(1080),
    P1440(1440),
    P2160(2160)
}

fun getQualityFromName(qualityName: String?): Int {
    val q = qualityName?.trim()?.lowercase(Locale.ROOT).orEmpty()
    return when {
        q.isEmpty() -> Qualities.Unknown.value
        q.contains("2160") || q.contains("4k") || q.contains("uhd") -> Qualities.P2160.value
        q.contains("1440") || q.contains("2k") -> Qualities.P1440.value
        q.contains("1080") || q.contains("fhd") -> Qualities.P1080.value
        q.contains("720") || q.contains("hd") -> Qualities.P720.value
        q.contains("480") || q.contains("sd") -> Qualities.P480.value
        q.contains("360") -> Qualities.P360.value
        q.contains("240") -> Qualities.P240.value
        q.contains("144") -> Qualities.P144.value
        else -> q.filter { it.isDigit() }.toIntOrNull()?.takeIf { it in 144..4320 } ?: Qualities.Unknown.value
    }
}

open class ExtractorLink(
    open val source: String,
    open val name: String,
    open val url: String,
    open var referer: String,
    open var quality: Int,
    open var headers: Map<String, String> = emptyMap(),
    open var extractorData: String? = null,
    open var type: ExtractorLinkType = ExtractorLinkType.VIDEO,
    open var audioTracks: List<Any> = emptyList()
) {
    constructor(
        source: String,
        name: String,
        url: String,
        referer: String = "",
        quality: Int = Qualities.Unknown.value,
        type: ExtractorLinkType = ExtractorLinkType.VIDEO,
        headers: Map<String, String> = emptyMap(),
        extractorData: String? = null
    ) : this(
        source = source,
        name = name,
        url = url,
        referer = referer,
        quality = quality,
        headers = headers,
        extractorData = extractorData,
        type = type,
        audioTracks = emptyList()
    )

    val isM3u8: Boolean get() = type == ExtractorLinkType.M3U8
    val isDash: Boolean get() = type == ExtractorLinkType.DASH
}

open class DrmExtractorLink(
    source: String,
    name: String,
    url: String,
    referer: String = "",
    quality: Int = Qualities.Unknown.value,
    headers: Map<String, String> = emptyMap(),
    extractorData: String? = null,
    type: ExtractorLinkType = ExtractorLinkType.DASH,
    open var kid: String? = null,
    open var key: String? = null,
    open var uuid: UUID = UUID(0L, 0L),
    open var kty: String? = "oct",
    open var keyRequestParameters: HashMap<String, String> = hashMapOf(),
    open var licenseUrl: String? = null,
    audioTracks: List<Any> = emptyList()
) : ExtractorLink(
    source = source,
    name = name,
    url = url,
    referer = referer,
    quality = quality,
    headers = headers,
    extractorData = extractorData,
    type = type,
    audioTracks = audioTracks
)

data class ExtractorLinkPlayList(val items: List<Any> = emptyList())

suspend fun newExtractorLink(
    source: String,
    name: String,
    url: String,
    type: ExtractorLinkType = ExtractorLinkType.VIDEO,
    initializer: suspend ExtractorLink.() -> Unit = {}
): ExtractorLink = ExtractorLink(
    source = source,
    name = name,
    url = url,
    referer = "",
    quality = Qualities.Unknown.value,
    type = type
).apply { initializer() }

suspend fun newDrmExtractorLink(
    source: String,
    name: String,
    url: String,
    type: ExtractorLinkType = ExtractorLinkType.DASH,
    uuid: UUID = UUID(0L, 0L),
    initializer: suspend DrmExtractorLink.() -> Unit = {}
): DrmExtractorLink = DrmExtractorLink(
    source = source,
    name = name,
    url = url,
    type = type,
    uuid = uuid
).apply { initializer() }

object AppUtils {
    @JvmStatic
    fun toJson(obj: Any): String = JacksonDefaultParser.writeValueAsString(obj)

    inline fun <reified T : Any> parseJson(text: String): T =
        JacksonDefaultParser.parse(text, T::class)

    inline fun <reified T : Any> tryParseJson(text: String?): T? =
        if (text.isNullOrBlank()) null else JacksonDefaultParser.parseSafe(text, T::class)
}

open class ExtractorApi {
    open val name: String = "Extractor"
    open val mainUrl: String = ""
    open val requiresReferer: Boolean = false

    open suspend fun getUrl(url: String, referer: String? = null): List<ExtractorLink>? = null

    open suspend fun getUrl(
        url: String,
        referer: String? = null,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        getUrl(url, referer)?.forEach(callback)
    }
}

fun ExtractorApi.fixUrl(url: String): String {
    if (url.startsWith("http://", true) || url.startsWith("https://", true)) return url
    if (url.startsWith("//")) return "https:$url"
    val base = mainUrl.trimEnd('/')
    return if (url.startsWith('/')) "$base$url" else "$base/$url"
}

fun httpsify(url: String): String {
    val clean = url.trim()
    return when {
        clean.isEmpty() -> clean
        clean.startsWith("//") -> "https:$clean"
        clean.startsWith("https://", true) -> clean
        clean.startsWith("http://", true) -> "https://" + clean.substring(7)
        else -> "https://$clean"
    }
}

object ExtractorRegistry {
    private val extractors = CopyOnWriteArrayList<ExtractorApi>()

    fun register(api: ExtractorApi) {
        if (extractors.none { it.javaClass.name == api.javaClass.name && it.mainUrl == api.mainUrl }) {
            extractors.add(api)
        }
    }

    fun all(): List<ExtractorApi> = extractors.toList()
}

suspend fun loadExtractor(
    url: String,
    subtitleCallback: (SubtitleFile) -> Unit,
    callback: (ExtractorLink) -> Unit
): Boolean = loadExtractor(url, null, subtitleCallback, callback)

suspend fun loadExtractor(
    url: String,
    referer: String? = null,
    subtitleCallback: (SubtitleFile) -> Unit,
    callback: (ExtractorLink) -> Unit
): Boolean {
    val cleanUrl = url.trim()
    if (cleanUrl.isBlank()) return false
    val lower = cleanUrl.lowercase(Locale.ROOT)
    val matched = ExtractorRegistry.all().firstOrNull { ext ->
        val host = ext.mainUrl.trim().removePrefix("https://").removePrefix("http://").substringBefore('/').lowercase(Locale.ROOT)
        host.isNotBlank() && lower.contains(host)
    } ?: return false

    return runCatching {
        var found = false
        matched.getUrl(
            url = cleanUrl,
            referer = referer,
            subtitleCallback = subtitleCallback,
            callback = { link ->
                found = true
                callback(link)
            }
        )
        found
    }.getOrDefault(false)
}

private val PACKED_JS_BLOCK_REGEX = Regex(
    """eval\(function\(p,a,c,k,e,[dr]\).*?split\('\|'\).*?\)\)""",
    setOf(RegexOption.DOT_MATCHES_ALL)
)

fun getPacked(string: String): String? = PACKED_JS_BLOCK_REGEX.find(string)?.value

fun getAndUnpack(string: String): String {
    val packed = getPacked(string) ?: string
    return JsUnpacker(packed).unpack() ?: string
}

class M3u8Helper {
    companion object {
        suspend fun generateM3u8(
            source: String,
            streamUrl: String,
            referer: String,
            quality: Int? = null,
            headers: Map<String, String> = emptyMap(),
            name: String = source
        ): List<ExtractorLink> {
            val clean = streamUrl.trim()
            if (clean.isBlank()) return emptyList()
            val mergedHeaders = LinkedHashMap<String, String>()
            if (referer.isNotBlank()) mergedHeaders["Referer"] = referer
            mergedHeaders.putAll(headers)
            return listOf(
                ExtractorLink(
                    source = source,
                    name = name.ifBlank { source },
                    url = clean,
                    referer = referer,
                    quality = quality ?: Qualities.Unknown.value,
                    type = ExtractorLinkType.M3U8,
                    headers = mergedHeaders
                )
            )
        }
    }
}

/** Pure Kotlin unpacker for Dean Edwards `eval(function(p,a,c,k,e,d)...)` packed JS strings. */
class JsUnpacker(private val packedJS: String?) {
    private val packedRegex = Regex(
        """\}\s*\(\s*'((?:\\'|[^'])*)'\s*,\s*(\d+)\s*,\s*(\d+)\s*,\s*'([^']*)'\.split\('\|'\)""",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )
    private val wordRegex = Regex("""\b\w+\b""")

    fun detect(): Boolean = !packedJS.isNullOrBlank() && packedRegex.containsMatchIn(packedJS)

    fun unpack(): String? {
        val raw = packedJS ?: return null
        val match = packedRegex.find(raw) ?: return null
        return runCatching {
            var payload = match.groupValues[1].replace("\\'", "'").replace("\\\\", "\\")
            val radix = match.groupValues[2].toInt().coerceIn(2, 62)
            val count = match.groupValues[3].toInt()
            val symtab = match.groupValues[4].split('|')
            if (symtab.size < count) return null
            payload = wordRegex.replace(payload) { m ->
                val token = m.value
                val idx = unbase(token, radix)
                if (idx != null && idx in symtab.indices && symtab[idx].isNotEmpty()) symtab[idx] else token
            }
            payload
        }.getOrNull()
    }

    private fun unbase(token: String, radix: Int): Int? {
        val alphabet = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"
        var value = 0
        for (ch in token) {
            val digit = alphabet.indexOf(ch)
            if (digit < 0 || digit >= radix) return null
            value = value * radix + digit
        }
        return value
    }
}

object DataStore {
    private val memory = ConcurrentHashMap<String, Any>()

    fun getSharedPrefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences("cloudstream_plugin_prefs", Context.MODE_PRIVATE)

    fun getDefaultSharedPrefs(context: Context): SharedPreferences = getSharedPrefs(context)

    fun getFolderName(folder: String, path: String): String = "$folder/$path"

    @Suppress("UNCHECKED_CAST")
    @JvmStatic
    fun <T> getKey(path: String): T? = memory[path] as? T

    @Suppress("UNCHECKED_CAST")
    @JvmStatic
    fun <T> getKey(folder: String, path: String): T? = memory["$folder/$path"] as? T

    @JvmStatic
    fun <T> setKey(path: String, value: T) {
        if (value == null) memory.remove(path) else memory[path] = value
    }

    @JvmStatic
    fun <T> setKey(folder: String, path: String, value: T) {
        setKey("$folder/$path", value)
    }

    @JvmStatic
    fun removeKey(path: String) {
        memory.remove(path)
    }
}
