@file:JvmName("MainAPIKt")
package com.lagradost.cloudstream3

import android.app.Activity
import android.content.Context
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.json.JsonMapper
import com.fasterxml.jackson.module.kotlin.KotlinModule
import com.lagradost.cloudstream3.syncproviders.SyncIdName
import com.lagradost.cloudstream3.utils.AppUtils
import com.lagradost.cloudstream3.utils.AtomicList
import com.lagradost.cloudstream3.utils.AtomicMutableList
import com.lagradost.cloudstream3.utils.DataStore
import com.lagradost.cloudstream3.utils.ExtractorLink
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import java.util.Date
import java.util.Locale

enum class TvType {
    Movie,
    AnimeMovie,
    TvSeries,
    Cartoon,
    Anime,
    OVA,
    Torrent,
    Documentary,
    AsianDrama,
    Live,
    NSFW,
    Others,
    Music,
    AudioBook,
    CustomMedia,
    Audio,
    Podcast
}

enum class ProviderType {
    DirectProvider,
    MetaProvider,
    CustomProvider
}

enum class VPNStatus {
    None,
    MightBeNeeded,
    Torrent
}

enum class SimklSyncServices(val originalName: String) {
    Simkl("simkl"),
    Imdb("imdb"),
    Tmdb("tmdb"),
    AniList("anilist"),
    Mal("mal")
}

enum class DubStatus(val id: Int) {
    None(-1),
    Subbed(0),
    Dubbed(1),
    Raw(2)
}

enum class ActorRole {
    Main,
    Supporting,
    Background
}

data class Actor @JvmOverloads constructor(
    val name: String,
    val image: String? = null
)

data class ActorData @JvmOverloads constructor(
    val actor: Actor,
    val role: ActorRole? = null,
    val roleString: String? = null,
    val voiceActor: Actor? = null
)

data class TrailerData @JvmOverloads constructor(
    val mirros: String,
    val referer: String? = null,
    val raw: Boolean = false
)

data class NextAiring @JvmOverloads constructor(
    val episode: Int,
    val unixTime: Long,
    val season: Int? = null
)

data class Score(val value: Double) {
    fun toInt(max: Int): Int = ((value / 10.0) * max).toInt()

    companion object {
        @JvmStatic
        fun from10(raw: String?): Score? {
            val v = raw?.trim()?.toDoubleOrNull() ?: return null
            return Score(v.coerceIn(0.0, 10.0))
        }

        @JvmStatic
        fun from10(raw: Double?): Score? = raw?.let { Score(it.coerceIn(0.0, 10.0)) }

        @JvmStatic
        fun from10(raw: Float?): Score? = raw?.let { Score(it.toDouble().coerceIn(0.0, 10.0)) }

        @JvmStatic
        fun from10(raw: Number?): Score? = raw?.toDouble()?.let { Score(it.coerceIn(0.0, 10.0)) }

        @JvmStatic
        fun from100(raw: String?): Score? = raw?.trim()?.toDoubleOrNull()?.let { Score((it / 10.0).coerceIn(0.0, 10.0)) }

        @JvmStatic
        fun from100(raw: Int?): Score? = raw?.let { Score((it / 10.0).coerceIn(0.0, 10.0)) }

        @JvmStatic
        fun from100(raw: Number?): Score? = raw?.toDouble()?.let { Score((it / 10.0).coerceIn(0.0, 10.0)) }
    }
}

enum class SearchQuality(val quality: Int) {
    Cam(0),
    CamRip(1),
    HdCam(2),
    Telesync(3),
    WorkPrint(4),
    Telecine(5),
    HQ(6),
    HD(7),
    HDR(8),
    BlueRay(9),
    DVD(10),
    SD(11),
    FourK(12),
    UHD(13),
    WebRip(14)
}

data class SettingsJson @JvmOverloads constructor(
    var enableAdult: Boolean = false
)

class ErrorLoadingException(message: String? = null) : Exception(message)

object CommonActivity {
    @JvmStatic
    fun getActivity(): Activity? = null

    fun showToast(message: String?, duration: Int? = null) {}

    fun showToast(activity: Activity?, message: String?, duration: Int? = null) {}
}

object APIHolder {
    val allProviders: AtomicMutableList<MainAPI> = AtomicMutableList()
    val apis: AtomicList<MainAPI> get() = allProviders
    val unixTime: Long get() = System.currentTimeMillis() / 1000L
    val unixTimeMS: Long get() = System.currentTimeMillis()

    fun String.capitalize(): String =
        replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }

    fun addPluginMapping(api: MainAPI) {
        allProviders.withLock {
            if (allProviders.none { it === api }) allProviders.add(api)
        }
    }

    fun removePluginMapping(api: MainAPI) {
        allProviders.withLock {
            allProviders.remove(api)
        }
    }

    fun getApiFromNameNull(apiName: String?): MainAPI? =
        if (apiName == null) null else allProviders.withLock {
            allProviders.firstOrNull { it.name.equals(apiName, ignoreCase = true) }
        }

    fun getApiFromUrlNull(url: String?): MainAPI? =
        if (url.isNullOrBlank()) null else allProviders.withLock {
            allProviders.firstOrNull { it.mainUrl.isNotBlank() && url.startsWith(it.mainUrl, ignoreCase = true) }
        }

    suspend fun getCaptchaToken(url: String, key: String, referer: String? = null): String? = null
}

interface SearchResponse {
    var name: String
    var url: String
    var apiName: String
    var type: TvType?
    var posterUrl: String?
    var id: Int?
    var quality: SearchQuality?
    var posterHeaders: Map<String, String>?
    var score: Score?
}

data class SearchResponseList @JvmOverloads constructor(
    val items: List<SearchResponse>,
    val hasNext: Boolean = false
)

data class MovieSearchResponse @JvmOverloads constructor(
    override var name: String,
    override var url: String,
    override var apiName: String,
    override var type: TvType? = TvType.Movie,
    override var posterUrl: String? = null,
    var year: Int? = null,
    override var id: Int? = null,
    override var quality: SearchQuality? = null,
    override var posterHeaders: Map<String, String>? = null,
    override var score: Score? = null
) : SearchResponse

data class TvSeriesSearchResponse @JvmOverloads constructor(
    override var name: String,
    override var url: String,
    override var apiName: String,
    override var type: TvType? = TvType.TvSeries,
    override var posterUrl: String? = null,
    var year: Int? = null,
    var episodes: Int? = null,
    override var id: Int? = null,
    override var quality: SearchQuality? = null,
    override var posterHeaders: Map<String, String>? = null,
    override var score: Score? = null
) : SearchResponse

data class AnimeSearchResponse @JvmOverloads constructor(
    override var name: String,
    override var url: String,
    override var apiName: String,
    override var type: TvType? = TvType.Anime,
    override var posterUrl: String? = null,
    var year: Int? = null,
    var dubStatus: Set<DubStatus>? = null,
    var otherName: String? = null,
    var episodes: Map<DubStatus, Int> = emptyMap(),
    override var id: Int? = null,
    override var quality: SearchQuality? = null,
    override var posterHeaders: Map<String, String>? = null,
    override var score: Score? = null
) : SearchResponse

data class LiveSearchResponse @JvmOverloads constructor(
    override var name: String,
    override var url: String,
    override var apiName: String,
    override var type: TvType? = TvType.Live,
    override var posterUrl: String? = null,
    override var id: Int? = null,
    override var quality: SearchQuality? = null,
    override var posterHeaders: Map<String, String>? = null,
    var lang: String? = null,
    override var score: Score? = null
) : SearchResponse

data class Episode @JvmOverloads constructor(
    var data: String,
    var name: String? = null,
    var season: Int? = null,
    var episode: Int? = null,
    var posterUrl: String? = null,
    var score: Score? = null,
    var description: String? = null,
    var date: Long? = null,
    var runTime: Int? = null
) {
    var rating: Int?
        set(value) {
            this.score = Score.from100(value)
        }
        get() = score?.toInt(100)
}

enum class ShowStatus {
    Completed,
    Ongoing
}

data class SeasonData @JvmOverloads constructor(
    val season: Int,
    val name: String? = null,
    val displaySeason: Int? = null
)

interface EpisodeResponse {
    var showStatus: ShowStatus?
    var nextAiring: NextAiring?
    var seasonNames: List<SeasonData>?

    fun getLatestEpisodes(): Map<DubStatus, Int?> = emptyMap()

    fun getTotalEpisodeIndex(episode: Int, season: Int): Int = episode
}

class CloudStreamApp {
    companion object {
        @Volatile
        var context: Context? = null

        @JvmStatic
        fun <T> getKey(path: String): T? = DataStore.getKey(path)

        @JvmStatic
        fun <T> getKey(folder: String, path: String): T? = DataStore.getKey("$folder/$path")

        @JvmStatic
        fun <T> getKey(path: String, defVal: T): T = DataStore.getKey(path) ?: defVal

        @JvmStatic
        fun <T> setKey(path: String, value: T) {
            DataStore.setKey(path, value)
        }

        @JvmStatic
        fun <T> setKey(folder: String, path: String, value: T) {
            DataStore.setKey("$folder/$path", value)
        }

        @JvmStatic
        fun removeKey(path: String) {
            DataStore.removeKey(path)
        }
    }
}

interface LoadResponse {
    var name: String
    var url: String
    var apiName: String
    var type: TvType
    var posterUrl: String?
    var year: Int?
    var plot: String?
    var score: Score?
    var tags: List<String>?
    var duration: Int?
    var trailers: MutableList<TrailerData>
    var recommendations: List<SearchResponse>?
    var actors: List<ActorData>?
    var comingSoon: Boolean
    var syncData: MutableMap<String, String>
    var posterHeaders: Map<String, String>?
    var backgroundPosterUrl: String?
    var contentRating: String?
    var logoUrl: String?
    var uniqueUrl: String

    companion object {
        var malIdPrefix: String = "mal"
        var kitsuIdPrefix: String = "kitsu"
        var aniListIdPrefix: String = "anilist"
        var simklIdPrefix: String = "simkl"
        var isTrailersEnabled: Boolean = true

        fun readIdFromString(idString: String?): Map<SimklSyncServices, String> {
            if (idString.isNullOrBlank()) return emptyMap()
            val raw = AppUtils.tryParseJson<Map<String, Any?>>(idString) ?: return emptyMap()
            val result = LinkedHashMap<SimklSyncServices, String>()
            raw.forEach { (k, v) ->
                val service = SimklSyncServices.entries.firstOrNull {
                    it.name.equals(k, ignoreCase = true) || it.originalName.equals(k, ignoreCase = true)
                }
                val value = v?.toString()?.takeIf { it.isNotBlank() }
                if (service != null && value != null) {
                    result[service] = value
                }
            }
            return result
        }

        fun addIdToString(idString: String?, database: SimklSyncServices, id: String?): String? {
            if (id == null) return idString
            return runCatching { AppUtils.toJson(readIdFromString(idString) + (database to id)) }.getOrDefault(idString)
        }

        private fun LoadResponse.putSimklId(database: SimklSyncServices, id: String?) {
            if (id.isNullOrBlank()) return
            addIdToString(this.syncData[simklIdPrefix], database, id)?.let {
                this.syncData[simklIdPrefix] = it
            }
        }

        fun LoadResponse.addImdbId(id: String?) {
            putSimklId(SimklSyncServices.Imdb, id)
        }

        fun LoadResponse.addImdbUrl(url: String?) {
            addImdbId(imdbUrlToIdNullable(url))
        }

        fun LoadResponse.addTMDbId(id: String?) {
            putSimklId(SimklSyncServices.Tmdb, id)
        }

        fun LoadResponse.addTmdbId(id: Int?) {
            addTMDbId(id?.toString())
        }

        fun LoadResponse.addMalId(id: Int?) {
            if (id == null) return
            this.syncData[malIdPrefix] = id.toString()
            putSimklId(SimklSyncServices.Mal, id.toString())
        }

        fun LoadResponse.addAniListId(id: Int?) {
            if (id == null) return
            this.syncData[aniListIdPrefix] = id.toString()
            putSimklId(SimklSyncServices.AniList, id.toString())
        }

        fun LoadResponse.addSimklId(id: Int?) {
            if (id == null) return
            putSimklId(SimklSyncServices.Simkl, id.toString())
        }

        fun LoadResponse.addKitsuId(id: Int?) {
            if (id == null) return
            this.syncData[kitsuIdPrefix] = id.toString()
        }

        fun LoadResponse.addKitsuId(id: String?) {
            if (id.isNullOrBlank()) return
            this.syncData[kitsuIdPrefix] = id
        }

        fun LoadResponse.getMalId(): String? = this.syncData[malIdPrefix]

        fun LoadResponse.getKitsuId(): String? = this.syncData[kitsuIdPrefix]

        fun LoadResponse.getAniListId(): String? = this.syncData[aniListIdPrefix]

        fun LoadResponse.getImdbId(): String? =
            runCatching { readIdFromString(this.syncData[simklIdPrefix])[SimklSyncServices.Imdb] }.getOrNull()

        fun LoadResponse.getTMDbId(): String? =
            runCatching { readIdFromString(this.syncData[simklIdPrefix])[SimklSyncServices.Tmdb] }.getOrNull()

        @JvmName("addActorNames")
        fun LoadResponse.addActors(actors: List<String>?) {
            this.actors = actors?.map { ActorData(Actor(it)) }
        }

        @JvmName("addActors")
        fun LoadResponse.addActors(actors: List<Pair<Actor, String?>>?) {
            this.actors = actors?.map { (actor, role) -> ActorData(actor, roleString = role) }
        }

        @JvmName("addActorsOnly")
        fun LoadResponse.addActors(actors: List<Actor>?) {
            this.actors = actors?.map { actor -> ActorData(actor) }
        }

        @JvmName("addActorsRole")
        fun LoadResponse.addActors(actors: List<Pair<Actor, ActorRole?>>?) {
            this.actors = actors?.map { (actor, role) -> ActorData(actor, role = role) }
        }

        suspend fun LoadResponse.addTrailer(
            trailerUrl: String?,
            referer: String? = null,
            addRaw: Boolean = false
        ) {
            if (!isTrailersEnabled || trailerUrl.isNullOrBlank()) return
            this.trailers.add(TrailerData(trailerUrl, referer, addRaw))
        }

        suspend fun LoadResponse.addTrailer(
            trailerUrls: List<String>?,
            referer: String? = null,
            addRaw: Boolean = false
        ) {
            trailerUrls?.forEach { addTrailer(it, referer, addRaw) }
        }

        fun LoadResponse.addScore(raw: String?) {
            this.score = Score.from10(raw)
        }

        fun LoadResponse.addScore(raw: String?, max: Int) {
            val v = raw?.trim()?.toDoubleOrNull() ?: return
            if (max > 0) this.score = Score(((v / max) * 10.0).coerceIn(0.0, 10.0))
        }

        fun LoadResponse.addDuration(input: String?) {
            val mins = getDurationFromString(input)
            if (mins != null && mins > 0) this.duration = mins
        }
    }
}

open class MovieLoadResponse @JvmOverloads constructor(
    override var name: String,
    override var url: String,
    override var apiName: String,
    override var type: TvType,
    var dataUrl: String,
    override var posterUrl: String? = null,
    override var year: Int? = null,
    override var plot: String? = null,
    override var score: Score? = null,
    override var tags: List<String>? = null,
    override var duration: Int? = null,
    override var recommendations: List<SearchResponse>? = null,
    override var actors: List<ActorData>? = null,
    override var posterHeaders: Map<String, String>? = null,
    override var backgroundPosterUrl: String? = null,
    override var contentRating: String? = null,
    override var logoUrl: String? = null,
    override var comingSoon: Boolean = false,
    override var syncData: MutableMap<String, String> = mutableMapOf(),
    override var trailers: MutableList<TrailerData> = mutableListOf(),
    override var uniqueUrl: String = url
) : LoadResponse

open class TvSeriesLoadResponse @JvmOverloads constructor(
    override var name: String,
    override var url: String,
    override var apiName: String,
    override var type: TvType,
    var episodes: List<Episode>,
    override var posterUrl: String? = null,
    override var year: Int? = null,
    override var plot: String? = null,
    override var score: Score? = null,
    override var tags: List<String>? = null,
    override var duration: Int? = null,
    override var recommendations: List<SearchResponse>? = null,
    override var actors: List<ActorData>? = null,
    override var posterHeaders: Map<String, String>? = null,
    override var backgroundPosterUrl: String? = null,
    override var showStatus: ShowStatus? = null,
    override var contentRating: String? = null,
    override var logoUrl: String? = null,
    override var comingSoon: Boolean = false,
    override var syncData: MutableMap<String, String> = mutableMapOf(),
    override var trailers: MutableList<TrailerData> = mutableListOf(),
    override var uniqueUrl: String = url,
    override var nextAiring: NextAiring? = null,
    override var seasonNames: List<SeasonData>? = null
) : LoadResponse, EpisodeResponse

open class AnimeLoadResponse @JvmOverloads constructor(
    var engName: String? = null,
    var japName: String? = null,
    override var name: String,
    override var url: String,
    override var apiName: String,
    override var type: TvType,
    override var posterUrl: String? = null,
    override var year: Int? = null,
    var episodes: MutableMap<DubStatus, List<Episode>> = LinkedHashMap(),
    override var showStatus: ShowStatus? = null,
    override var plot: String? = null,
    override var tags: List<String>? = null,
    override var score: Score? = null,
    override var duration: Int? = null,
    override var recommendations: List<SearchResponse>? = null,
    override var actors: List<ActorData>? = null,
    override var posterHeaders: Map<String, String>? = null,
    override var backgroundPosterUrl: String? = null,
    override var contentRating: String? = null,
    override var logoUrl: String? = null,
    override var comingSoon: Boolean = false,
    override var syncData: MutableMap<String, String> = mutableMapOf(),
    override var trailers: MutableList<TrailerData> = mutableListOf(),
    override var uniqueUrl: String = url,
    override var nextAiring: NextAiring? = null,
    override var seasonNames: List<SeasonData>? = null,
    var synonyms: List<String>? = null
) : LoadResponse, EpisodeResponse

open class LiveStreamLoadResponse @JvmOverloads constructor(
    override var name: String,
    override var url: String,
    override var apiName: String,
    var dataUrl: String,
    override var posterUrl: String? = null,
    override var year: Int? = null,
    override var plot: String? = null,
    override var type: TvType = TvType.Live,
    override var score: Score? = null,
    override var tags: List<String>? = null,
    override var duration: Int? = null,
    override var trailers: MutableList<TrailerData> = mutableListOf(),
    override var recommendations: List<SearchResponse>? = null,
    override var actors: List<ActorData>? = null,
    override var comingSoon: Boolean = false,
    override var syncData: MutableMap<String, String> = mutableMapOf(),
    override var posterHeaders: Map<String, String>? = null,
    override var backgroundPosterUrl: String? = null,
    override var logoUrl: String? = null,
    override var contentRating: String? = null,
    override var uniqueUrl: String = url
) : LoadResponse

data class HomePageList @JvmOverloads constructor(
    val name: String,
    val list: List<SearchResponse>,
    val isHorizontalImages: Boolean = false
)

data class HomePageResponse @JvmOverloads constructor(
    val items: List<HomePageList>,
    val hasNext: Boolean = false
)

data class MainPageData @JvmOverloads constructor(
    val name: String,
    val data: String,
    val horizontalImages: Boolean = false
)

data class MainPageRequest @JvmOverloads constructor(
    val name: String,
    val data: String,
    val horizontalImages: Boolean = false
)

data class SubtitleFile @JvmOverloads constructor(
    val lang: String,
    val url: String,
    var headers: Map<String, String>? = null
)

abstract class MainAPI {
    open var name: String = "NONE"
    open var mainUrl: String = "NONE"
    open var lang: String = "en"
    open var hasMainPage: Boolean = false
    open var hasQuickSearch: Boolean = false
    open var hasDownloadSupport: Boolean = true
    open var hasChromecastSupport: Boolean = true
    open var supportedTypes: Set<TvType> = setOf(TvType.Movie, TvType.TvSeries)
    open var instantLinkLoading: Boolean = false
    open var sequentialMainPage: Boolean = false
    open var sequentialMainPageDelay: Long = 0L
    open var sequentialMainPageScrollDelay: Long = 0L
    open val mainPage: List<MainPageData> = emptyList()
    open val providerType: ProviderType = ProviderType.DirectProvider
    open val vpnStatus: VPNStatus = VPNStatus.None
    open val supportedSyncNames: Set<SyncIdName> = emptySet()
    open val usesWebView: Boolean = false
    var sourcePlugin: String? = null
    var canBeOverridden: Boolean = true
    var storedCredentials: String? = null
    open val loadLinksTimeoutMs: Long? = null
    open val loadTimeoutMs: Long? = null
    open val searchTimeoutMs: Long? = null
    open val quickSearchTimeoutMs: Long? = null
    open val getMainPageTimeoutMs: Long? = null

    open suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse? = null

    open suspend fun search(query: String, page: Int): SearchResponseList? =
        search(query)?.let { newSearchResponseList(it, false) }

    open suspend fun search(query: String): List<SearchResponse>? = null

    open suspend fun quickSearch(query: String): List<SearchResponse>? = search(query)

    open suspend fun load(url: String): LoadResponse? = null

    open suspend fun extractorVerifierJob(extractorData: String?) {}

    open suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean = false

    open fun getVideoInterceptor(extractorLink: ExtractorLink): Interceptor? = null

    open suspend fun getLoadUrl(name: SyncIdName, id: String): String? = null

    companion object {
        var settingsForProvider: SettingsJson = SettingsJson()
    }
}

// --- Shared JSON/Jackson singletons matching Cloudstream3 MainAPIKt ---

val json: Json by lazy {
    Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }
}

val mapper: JsonMapper by lazy {
    JsonMapper.builder()
        .addModule(KotlinModule.Builder().build())
        .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
        .build()
}

// --- Binary-compatible top-level helpers matching Cloudstream3 MainAPIKt ---

fun mainPageOf(vararg items: Pair<String, String>): List<MainPageData> =
    items.map { MainPageData(name = it.second, data = it.first) }

fun MainAPI.fixUrl(url: String): String {
    if (url.startsWith("http://", true) || url.startsWith("https://", true)) return url
    if (url.startsWith("//")) return "https:$url"
    val base = mainUrl.trimEnd('/')
    return if (url.startsWith('/')) "$base$url" else "$base/$url"
}

fun MainAPI.fixUrlNull(url: String?): String? {
    val clean = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return fixUrl(clean)
}

fun base64DecodeArray(string: String): ByteArray = runCatching {
    val clean = string.trim().replace('-', '+').replace('_', '/')
    val padded = when (clean.length % 4) {
        2 -> "$clean=="
        3 -> "$clean="
        else -> clean
    }
    java.util.Base64.getMimeDecoder().decode(padded)
}.getOrDefault(ByteArray(0))

fun base64Decode(string: String): String = String(base64DecodeArray(string), Charsets.UTF_8)

fun base64Encode(array: ByteArray): String = runCatching {
    java.util.Base64.getEncoder().encodeToString(array)
}.getOrDefault("")

fun fixTitle(str: String): String {
    return str.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
        .joinToString(" ") { word ->
            word.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }
        }
}

fun getDurationFromString(input: String?): Int? {
    if (input.isNullOrBlank()) return null
    val lower = input.lowercase(Locale.ROOT)
    val hourMatch = Regex("""(\d+)\s*h""").find(lower)?.groupValues?.get(1)?.toIntOrNull()
    val minMatch = Regex("""(\d+)\s*m""").find(lower)?.groupValues?.get(1)?.toIntOrNull()
    if (hourMatch != null || minMatch != null) {
        return (hourMatch ?: 0) * 60 + (minMatch ?: 0)
    }
    return lower.filter { it.isDigit() }.toIntOrNull()
}

fun imdbUrlToIdNullable(url: String?): String? =
    url?.let { Regex("""tt\d+""").find(it)?.value }

fun getQualityFromString(string: String?): SearchQuality? {
    val q = string?.trim()?.uppercase(Locale.ROOT)?.replace(" ", "").orEmpty()
    if (q.isEmpty()) return null
    return when {
        q.contains("4K") || q.contains("2160") -> SearchQuality.FourK
        q.contains("UHD") -> SearchQuality.UHD
        q.contains("BLURAY") || q.contains("BDRIP") || q.contains("BRRIP") -> SearchQuality.BlueRay
        q.contains("HDR") -> SearchQuality.HDR
        q.contains("WEBRIP") || q.contains("WEBDL") -> SearchQuality.WebRip
        q.contains("HDCAM") -> SearchQuality.HdCam
        q.contains("CAMRIP") -> SearchQuality.CamRip
        q.contains("CAM") -> SearchQuality.Cam
        q.contains("TELESYNC") || q.contains("HDTS") || q.contains("TS") -> SearchQuality.Telesync
        q.contains("TELECINE") || q.contains("HDTC") -> SearchQuality.Telecine
        q.contains("HQ") -> SearchQuality.HQ
        q.contains("HD") || q.contains("1080") || q.contains("720") -> SearchQuality.HD
        q.contains("DVD") -> SearchQuality.DVD
        q.contains("SD") || q.contains("480") -> SearchQuality.SD
        else -> null
    }
}

fun SearchResponse.addQuality(quality: String?) {
    this.quality = getQualityFromString(quality)
}

fun Episode.addDate(date: String?, format: String = "yyyy-MM-dd") {
    if (date.isNullOrBlank()) return
    this.date = runCatching {
        java.text.SimpleDateFormat(format, Locale.US).parse(date.trim())?.time
    }.getOrNull()
}

fun Episode.addDate(date: Date?) {
    if (date != null) this.date = date.time
}

@JvmName("addSeasonNamesString")
fun EpisodeResponse.addSeasonNames(names: List<String>) {
    this.seasonNames = if (names.isEmpty()) null else names.mapIndexed { index, s ->
        SeasonData(season = index + 1, name = s)
    }
}

@JvmName("addSeasonNamesSeasonData")
fun EpisodeResponse.addSeasonNames(names: List<SeasonData>) {
    this.seasonNames = names.ifEmpty { null }
}

fun AnimeLoadResponse.addEpisodes(status: DubStatus, episodes: List<Episode>) {
    this.episodes[status] = episodes
}

fun AnimeSearchResponse.addDubStatus(
    dubExist: Boolean,
    subExist: Boolean,
    dubEpisodes: Int? = null,
    subEpisodes: Int? = null
) {
    val statuses = (dubStatus ?: emptySet()).toMutableSet()
    val eps = episodes.toMutableMap()
    if (dubExist) {
        statuses.add(DubStatus.Dubbed)
        if (dubEpisodes != null) eps[DubStatus.Dubbed] = dubEpisodes
    }
    if (subExist) {
        statuses.add(DubStatus.Subbed)
        if (subEpisodes != null) eps[DubStatus.Subbed] = subEpisodes
    }
    this.dubStatus = statuses
    this.episodes = eps
}

fun AnimeSearchResponse.addDubStatus(isDub: Boolean, episodes: Int? = null) {
    addDubStatus(
        dubExist = isDub,
        subExist = !isDub,
        dubEpisodes = if (isDub) episodes else null,
        subEpisodes = if (!isDub) episodes else null
    )
}

fun AnimeSearchResponse.addDubStatus(status: DubStatus, episodes: Int? = null) {
    this.dubStatus = (dubStatus ?: emptySet()) + status
    if (episodes != null) {
        this.episodes = this.episodes + (status to episodes)
    }
}

fun AnimeSearchResponse.addSub(episodes: Int?) {
    addDubStatus(DubStatus.Subbed, episodes)
}

fun AnimeSearchResponse.addDub(episodes: Int?) {
    addDubStatus(DubStatus.Dubbed, episodes)
}

suspend fun newSubtitleFile(
    lang: String,
    url: String,
    initializer: suspend SubtitleFile.() -> Unit = {}
): SubtitleFile = SubtitleFile(lang = lang, url = url).apply { initializer() }

fun MainAPI.newAnimeSearchResponse(
    name: String,
    url: String,
    type: TvType = TvType.Anime,
    fix: Boolean = true,
    initializer: AnimeSearchResponse.() -> Unit = {}
): AnimeSearchResponse = AnimeSearchResponse(
    name = name,
    url = if (fix) fixUrl(url) else url,
    apiName = this.name,
    type = type
).apply(initializer)

fun MainAPI.newMovieSearchResponse(
    name: String,
    url: String,
    type: TvType = TvType.Movie,
    fix: Boolean = true,
    initializer: MovieSearchResponse.() -> Unit = {}
): MovieSearchResponse = MovieSearchResponse(
    name = name,
    url = if (fix) fixUrl(url) else url,
    apiName = this.name,
    type = type
).apply(initializer)

fun MainAPI.newTvSeriesSearchResponse(
    name: String,
    url: String,
    type: TvType = TvType.TvSeries,
    fix: Boolean = true,
    initializer: TvSeriesSearchResponse.() -> Unit = {}
): TvSeriesSearchResponse = TvSeriesSearchResponse(
    name = name,
    url = if (fix) fixUrl(url) else url,
    apiName = this.name,
    type = type
).apply(initializer)

fun MainAPI.newLiveSearchResponse(
    name: String,
    url: String,
    type: TvType = TvType.Live,
    fix: Boolean = true,
    initializer: LiveSearchResponse.() -> Unit = {}
): LiveSearchResponse = LiveSearchResponse(
    name = name,
    url = if (fix) fixUrl(url) else url,
    apiName = this.name,
    type = type
).apply(initializer)

fun MainAPI.newEpisode(
    data: Any,
    initializer: Episode.() -> Unit = {}
): Episode = Episode(data = data.toString()).apply(initializer)

fun newHomePageResponse(
    list: List<HomePageList>,
    hasNext: Boolean? = null
): HomePageResponse = HomePageResponse(items = list, hasNext = hasNext ?: false)

fun newHomePageResponse(
    list: HomePageList,
    hasNext: Boolean? = null
): HomePageResponse = HomePageResponse(items = listOf(list), hasNext = hasNext ?: false)

fun newHomePageResponse(
    name: String,
    list: List<SearchResponse>,
    hasNext: Boolean? = null
): HomePageResponse = HomePageResponse(items = listOf(HomePageList(name, list)), hasNext = hasNext ?: false)

fun newHomePageResponse(
    request: MainPageRequest,
    list: List<SearchResponse>,
    hasNext: Boolean? = null
): HomePageResponse = HomePageResponse(
    items = listOf(HomePageList(request.name, list, request.horizontalImages)),
    hasNext = hasNext ?: false
)

fun newSearchResponseList(
    list: List<SearchResponse>,
    hasNext: Boolean? = null
): SearchResponseList = SearchResponseList(items = list, hasNext = hasNext ?: false)

fun List<SearchResponse>.toNewSearchResponseList(
    hasNext: Boolean? = null
): SearchResponseList = SearchResponseList(items = this, hasNext = hasNext ?: false)

suspend fun MainAPI.newMovieLoadResponse(
    name: String,
    url: String,
    type: TvType,
    dataUrl: String,
    initializer: suspend MovieLoadResponse.() -> Unit = {}
): MovieLoadResponse = MovieLoadResponse(
    name = name,
    url = if (url.startsWith("http", true)) url else fixUrl(url),
    apiName = this.name,
    type = type,
    dataUrl = dataUrl
).apply { initializer() }

suspend fun <T> MainAPI.newMovieLoadResponse(
    name: String,
    url: String,
    type: TvType,
    data: T,
    initializer: suspend MovieLoadResponse.() -> Unit = {}
): MovieLoadResponse = MovieLoadResponse(
    name = name,
    url = if (url.startsWith("http", true)) url else fixUrl(url),
    apiName = this.name,
    type = type,
    dataUrl = if (data is String) data else runCatching { AppUtils.toJson(data as Any) }.getOrDefault(data.toString())
).apply { initializer() }

suspend fun MainAPI.newTvSeriesLoadResponse(
    name: String,
    url: String,
    type: TvType,
    episodes: List<Episode>,
    initializer: suspend TvSeriesLoadResponse.() -> Unit = {}
): TvSeriesLoadResponse = TvSeriesLoadResponse(
    name = name,
    url = if (url.startsWith("http", true)) url else fixUrl(url),
    apiName = this.name,
    type = type,
    episodes = episodes
).apply { initializer() }

suspend fun MainAPI.newAnimeLoadResponse(
    name: String,
    url: String,
    type: TvType,
    comingSoonIfNone: Boolean = true,
    initializer: suspend AnimeLoadResponse.() -> Unit = {}
): AnimeLoadResponse = AnimeLoadResponse(
    name = name,
    url = if (url.startsWith("http", true)) url else fixUrl(url),
    apiName = this.name,
    type = type
).apply { initializer() }

suspend fun MainAPI.newLiveStreamLoadResponse(
    name: String,
    url: String,
    dataUrl: String,
    initializer: suspend LiveStreamLoadResponse.() -> Unit = {}
): LiveStreamLoadResponse = LiveStreamLoadResponse(
    name = name,
    url = if (url.startsWith("http", true)) url else fixUrl(url),
    apiName = this.name,
    dataUrl = dataUrl
).apply { initializer() }
