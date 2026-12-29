@file:JvmName("MainAPIKt")
package com.lagradost.cloudstream3

import com.lagradost.cloudstream3.utils.ExtractorLink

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
    var dubStatus: Set<String>? = null,
    var otherName: String? = null,
    var episodes: Map<String, Int> = emptyMap(),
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

class CloudStreamApp {
    companion object {
        @Volatile
        @JvmField
        var context: android.content.Context? = null

        @JvmStatic
        fun <T> getKey(path: String): T? = com.lagradost.cloudstream3.utils.DataStore.getKey(path)

        @JvmStatic
        fun <T> getKey(folder: String, path: String): T? =
            com.lagradost.cloudstream3.utils.DataStore.getKey("$folder/$path")

        @JvmStatic
        fun <T> getKey(path: String, defVal: T): T =
            com.lagradost.cloudstream3.utils.DataStore.getKey(path) ?: defVal

        @JvmStatic
        fun <T> setKey(path: String, value: T) {
            com.lagradost.cloudstream3.utils.DataStore.setKey(path, value)
        }

        @JvmStatic
        fun <T> setKey(folder: String, path: String, value: T) {
            com.lagradost.cloudstream3.utils.DataStore.setKey("$folder/$path", value)
        }

        @JvmStatic
        fun removeKey(path: String) {
            com.lagradost.cloudstream3.utils.DataStore.removeKey(path)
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
        fun LoadResponse.addTmdbId(id: Int?) {}

        @JvmStatic
        fun LoadResponse.addActors(actors: List<String>?) {
            if (actors != null) {
                this.actors = actors.map { ActorData(Actor(it)) }
            }
        }

        @JvmStatic
        fun LoadResponse.addTrailer(trailerUrl: String?) {}

        @JvmStatic
        fun LoadResponse.addTrailer(trailerUrls: List<String>?) {}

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
    override var backgroundPosterUrl: String? = null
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
    override var backgroundPosterUrl: String? = null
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
}

// Binary-compatible top-level factory functions matching Cloudstream3 MainAPIKt
fun MainAPI.newAnimeSearchResponse(
    name: String,
    url: String,
    type: TvType = TvType.Anime,
    fix: Boolean = true,
    initializer: AnimeSearchResponse.() -> Unit = {}
): AnimeSearchResponse = AnimeSearchResponse(
    name = name,
    url = url,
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
    url = url,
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
    url = url,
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

suspend fun MainAPI.newMovieLoadResponse(
    name: String,
    url: String,
    type: TvType,
    dataUrl: String,
    initializer: suspend MovieLoadResponse.() -> Unit = {}
): MovieLoadResponse = MovieLoadResponse(
    name = name,
    url = url,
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
    url = url,
    apiName = this.name,
    type = type,
    episodes = episodes
).apply { initializer() }
