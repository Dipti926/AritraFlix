@file:JvmName("MainAPIKt")
package com.lagradost.cloudstream3

import android.app.Activity
import android.content.Context
import android.util.Base64
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.json.JsonMapper
import com.fasterxml.jackson.module.kotlin.KotlinModule
import com.lagradost.cloudstream3.utils.DataStore
import com.lagradost.cloudstream3.utils.ExtractorLink
import kotlinx.serialization.json.Json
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

data class Score(val value: Double) {
    companion object {
        @JvmStatic
        fun from10(raw: String?): Score? {
            val v = raw?.trim()?.toDoubleOrNull() ?: return null
            return Score(v.coerceIn(0.0, 10.0))
        }

        @JvmStatic
        fun from10(raw: Double?): Score? = raw?.let { Score(it.coerceIn(0.0, 10.0)) }

        @JvmStatic
        fun from10(raw: Number?): Score? = raw?.toDouble()?.let { Score(it.coerceIn(0.0, 10.0)) }

        @JvmStatic
        fun from100(raw: String?): Score? = raw?.trim()?.toDoubleOrNull()?.let { Score((it / 10.0).coerceIn(0.0, 10.0)) }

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
}

object APIHolder {
    val allProviders: MutableList<MainAPI> = ArrayList()
    val unixTime: Long get() = System.currentTimeMillis() / 1000L
    val unixTimeMS: Long get() = System.currentTimeMillis()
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

open class MovieSearchResponse @JvmOverloads constructor(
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

open class TvSeriesSearchResponse @JvmOverloads constructor(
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

open class AnimeSearchResponse @JvmOverloads constructor(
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

data class Episode @JvmOverloads constructor(
    var data: String,
    var name: String? = null,
    var season: Int? = null,
    var episode: Int? = null,
    var posterUrl: String? = null,
    var rating: Int? = null,
    var description: String? = null,
    var date: Long? = null,
    var runTime: Int? = null,
    var score: Score? = null
)

enum class ShowStatus {
    Completed,
    Ongoing
}

data class SeasonData @JvmOverloads constructor(
    val season: Int,
    val name: String? = null,
    val displaySeason: Int? = null
)

data class EpisodeResponse @JvmOverloads constructor(
    val name: String,
    val url: String,
    val season: Int? = null,
    val episode: Int? = null,
    val posterUrl: String? = null,
    val rating: Int? = null,
    val description: String? = null,
    val data: String = url
)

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
    var recommendations: List<SearchResponse>?
    var actors: List<ActorData>?
    var posterHeaders: Map<String, String>?
    var backgroundPosterUrl: String?

    companion object {
        @JvmStatic
        fun LoadResponse.addImdbId(id: String?) {}

        @JvmStatic
        fun LoadResponse.addTMDbId(id: String?) {}

        @JvmStatic
        fun LoadResponse.addTmdbId(id: Int?) {}

        @JvmStatic
        fun LoadResponse.addActors(actors: List<String>?) {
            if (actors != null) {
                this.actors = actors.map { ActorData(Actor(it)) }
            }
        }

        suspend fun LoadResponse.addTrailer(
            trailerUrl: String?,
            referer: String? = null,
            addRaw: Boolean = false
        ) {}

        suspend fun LoadResponse.addTrailer(
            trailerUrls: List<String>?,
            referer: String? = null,
            addRaw: Boolean = false
        ) {}

        @JvmStatic
        fun LoadResponse.addScore(raw: String?) {
            this.score = Score.from10(raw)
        }

        @JvmStatic
        fun LoadResponse.addDuration(input: String?) {
            val mins = input?.filter { it.isDigit() }?.toIntOrNull()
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
    var contentRating: String? = null,
    var logoUrl: String? = null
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
    var showStatus: ShowStatus? = null,
    var contentRating: String? = null,
    var logoUrl: String? = null
) : LoadResponse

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
    var showStatus: ShowStatus? = null,
    override var plot: String? = null,
    override var tags: List<String>? = null,
    override var score: Score? = null,
    override var duration: Int? = null,
    override var recommendations: List<SearchResponse>? = null,
    override var actors: List<ActorData>? = null,
    override var posterHeaders: Map<String, String>? = null,
    override var backgroundPosterUrl: String? = null,
    var contentRating: String? = null,
    var logoUrl: String? = null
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
    val headers: Map<String, String>? = null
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
    open val mainPage: List<MainPageData> = emptyList()

    open suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse? = null

    open suspend fun search(query: String): List<SearchResponse>? = null

    open suspend fun quickSearch(query: String): List<SearchResponse>? = search(query)

    open suspend fun load(url: String): LoadResponse? = null

    open suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean = false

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
    Base64.decode(string.trim(), Base64.DEFAULT)
}.getOrDefault(ByteArray(0))

fun base64Decode(string: String): String = String(base64DecodeArray(string), Charsets.UTF_8)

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

fun Episode.addDate(date: String?, format: String = "yyyy-MM-dd") {
    if (date.isNullOrBlank()) return
    this.date = runCatching {
        java.text.SimpleDateFormat(format, Locale.US).parse(date.trim())?.time
    }.getOrNull()
}

fun AnimeLoadResponse.addEpisodes(status: DubStatus, episodes: List<Episode>) {
    this.episodes[status] = episodes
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
