package com.aritraflix.app.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query

@Serializable
data class TmdbFindResponse(
    @SerialName("movie_results") val movieResults: List<TmdbFindItem> = emptyList(),
    @SerialName("tv_results") val tvResults: List<TmdbFindItem> = emptyList()
)

@Serializable
data class TmdbFindItem(
    val id: Int,
    val title: String? = null,
    val name: String? = null,
    val overview: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("vote_average") val voteAverage: Double? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null
)

@Serializable
data class TmdbDetailsResponse(
    val id: Int,
    val title: String? = null,
    val name: String? = null,
    val overview: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("vote_average") val voteAverage: Double? = null,
    val runtime: Int? = null,
    @SerialName("episode_run_time") val episodeRunTime: List<Int> = emptyList(),
    val credits: TmdbCredits? = null,
    val images: TmdbImages? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    val genres: List<TmdbGenreDto> = emptyList(),
    @SerialName("created_by") val createdBy: List<TmdbCreatorDto> = emptyList(),
    @SerialName("production_companies") val productionCompanies: List<TmdbCompanyDto> = emptyList(),
    @SerialName("external_ids") val externalIds: TmdbExternalIds? = null,
    @SerialName("release_dates") val releaseDates: TmdbReleaseDatesWrapper? = null,
    @SerialName("content_ratings") val contentRatings: TmdbContentRatingsWrapper? = null,
    val videos: TmdbVideosResponse? = null,
    val recommendations: TmdbMediaListResponse? = null,
    val similar: TmdbMediaListResponse? = null,
    @SerialName("watch/providers") val watchProviders: TmdbWatchProvidersWrapper? = null
)

@Serializable
data class TmdbGenreDto(
    val id: Int = 0,
    val name: String = ""
)

@Serializable
data class TmdbCreatorDto(
    val name: String = ""
)

@Serializable
data class TmdbCompanyDto(
    val name: String = "",
    @SerialName("logo_path") val logoPath: String? = null
)

@Serializable
data class TmdbExternalIds(
    @SerialName("imdb_id") val imdbId: String? = null
)

@Serializable
data class TmdbReleaseDatesWrapper(
    val results: List<TmdbReleaseDateCountry> = emptyList()
)

@Serializable
data class TmdbReleaseDateCountry(
    @SerialName("iso_3166_1") val countryCode: String = "",
    @SerialName("release_dates") val releaseDates: List<TmdbReleaseDateEntry> = emptyList()
)

@Serializable
data class TmdbReleaseDateEntry(
    val certification: String = "",
    val type: Int = 0
)

@Serializable
data class TmdbContentRatingsWrapper(
    val results: List<TmdbContentRatingEntry> = emptyList()
)

@Serializable
data class TmdbContentRatingEntry(
    @SerialName("iso_3166_1") val countryCode: String = "",
    val rating: String = ""
)

@Serializable
data class TmdbWatchProvidersWrapper(
    val results: Map<String, TmdbWatchProviderCountry> = emptyMap()
)

@Serializable
data class TmdbWatchProviderCountry(
    val flatrate: List<TmdbWatchProviderItem> = emptyList(),
    val rent: List<TmdbWatchProviderItem> = emptyList(),
    val buy: List<TmdbWatchProviderItem> = emptyList()
)

@Serializable
data class TmdbWatchProviderItem(
    @SerialName("provider_name") val providerName: String = "",
    @SerialName("logo_path") val logoPath: String? = null
)

@Serializable
data class TmdbCredits(
    val cast: List<TmdbCast> = emptyList(),
    val crew: List<TmdbCrew> = emptyList()
)

@Serializable
data class TmdbCast(
    val name: String,
    val character: String = "",
    @SerialName("profile_path") val profilePath: String? = null
)

@Serializable
data class TmdbCrew(
    val name: String,
    val job: String = ""
)

@Serializable
data class TmdbImages(
    val logos: List<TmdbLogo> = emptyList()
)

@Serializable
data class TmdbLogo(
    @SerialName("file_path") val filePath: String,
    @SerialName("iso_639_1") val iso6391: String? = null
)

@Serializable
data class TmdbSeasonResponse(
    @SerialName("season_number") val seasonNumber: Int,
    val episodes: List<TmdbEpisodeDto> = emptyList()
)

@Serializable
data class TmdbEpisodeDto(
    @SerialName("episode_number") val episodeNumber: Int,
    val name: String? = null,
    val overview: String? = null,
    @SerialName("still_path") val stillPath: String? = null,
    @SerialName("air_date") val airDate: String? = null
)

@Serializable
data class TmdbVideosResponse(
    val results: List<TmdbVideoDto> = emptyList()
)

@Serializable
data class TmdbVideoDto(
    val id: String = "",
    val key: String = "",
    val name: String = "",
    val site: String = "",
    val type: String = "",
    val official: Boolean = false
)

@Serializable
data class TmdbMediaListResponse(
    val results: List<TmdbSimilarItemDto> = emptyList()
)

@Serializable
data class TmdbSimilarItemDto(
    val id: Int,
    val title: String? = null,
    val name: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("vote_average") val voteAverage: Double? = null
)

@Serializable
data class TmdbSearchMultiResponse(
    val results: List<TmdbSearchMultiItem> = emptyList()
)

@Serializable
data class TmdbSearchMultiItem(
    val id: Int,
    @SerialName("media_type") val mediaType: String = "",
    val title: String? = null,
    val name: String? = null,
    val overview: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("vote_average") val voteAverage: Double? = null
)

interface TmdbApi {
    @GET("configuration")
    suspend fun getConfiguration(
        @Query("api_key") apiKey: String? = null,
        @Header("Authorization") authHeader: String? = null
    ): Response<ResponseBody>

    @GET("search/multi")
    suspend fun searchMulti(
        @Query("query") query: String,
        @Query("api_key") apiKey: String? = null,
        @Header("Authorization") authHeader: String? = null,
        @Query("include_adult") includeAdult: Boolean = false,
        @Query("page") page: Int = 1
    ): TmdbSearchMultiResponse

    @GET("find/{externalId}")
    suspend fun findByExternalId(
        @Path("externalId") externalId: String,
        @Query("api_key") apiKey: String? = null,
        @Header("Authorization") authHeader: String? = null,
        @Query("external_source") externalSource: String = "imdb_id"
    ): TmdbFindResponse

    @GET("{mediaType}/{tmdbId}")
    suspend fun getDetails(
        @Path("mediaType") mediaType: String,
        @Path("tmdbId") tmdbId: Int,
        @Query("api_key") apiKey: String? = null,
        @Header("Authorization") authHeader: String? = null,
        @Query("append_to_response")
        appendToResponse: String = FULL_APPEND_TO_RESPONSE,
        @Query("include_image_language") includeImageLanguage: String = "en,null"
    ): TmdbDetailsResponse

    @GET("tv/{tmdbId}/season/{seasonNumber}")
    suspend fun getSeason(
        @Path("tmdbId") tmdbId: Int,
        @Path("seasonNumber") seasonNumber: Int,
        @Query("api_key") apiKey: String? = null,
        @Header("Authorization") authHeader: String? = null
    ): TmdbSeasonResponse

    @GET("{mediaType}/{tmdbId}/videos")
    suspend fun getVideos(
        @Path("mediaType") mediaType: String,
        @Path("tmdbId") tmdbId: Int,
        @Query("api_key") apiKey: String? = null,
        @Header("Authorization") authHeader: String? = null
    ): TmdbVideosResponse

    @GET("{mediaType}/{tmdbId}/recommendations")
    suspend fun getRecommendations(
        @Path("mediaType") mediaType: String,
        @Path("tmdbId") tmdbId: Int,
        @Query("api_key") apiKey: String? = null,
        @Header("Authorization") authHeader: String? = null
    ): TmdbMediaListResponse

    @GET("{mediaType}/{tmdbId}/similar")
    suspend fun getSimilar(
        @Path("mediaType") mediaType: String,
        @Path("tmdbId") tmdbId: Int,
        @Query("api_key") apiKey: String? = null,
        @Header("Authorization") authHeader: String? = null
    ): TmdbMediaListResponse

    companion object {
        const val FULL_APPEND_TO_RESPONSE =
            "credits,release_dates,content_ratings,videos,recommendations,similar,images,watch/providers,external_ids"
    }
}
