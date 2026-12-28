package com.aritraflix.app.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

@Serializable
data class TmdbFindResponse(
    @SerialName("movie_results") val movieResults: List<TmdbFindItem> = emptyList(),
    @SerialName("tv_results") val tvResults: List<TmdbFindItem> = emptyList()
)

@Serializable
data class TmdbFindItem(
    val id: Int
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
    val images: TmdbImages? = null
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

interface TmdbApi {
    @GET("find/{externalId}")
    suspend fun findByExternalId(
        @Path("externalId") externalId: String,
        @Query("api_key") apiKey: String,
        @Query("external_source") externalSource: String = "imdb_id"
    ): TmdbFindResponse

    @GET("{mediaType}/{tmdbId}")
    suspend fun getDetails(
        @Path("mediaType") mediaType: String,
        @Path("tmdbId") tmdbId: Int,
        @Query("api_key") apiKey: String,
        @Query("append_to_response") appendToResponse: String = "credits,images",
        @Query("include_image_language") includeImageLanguage: String = "en,null"
    ): TmdbDetailsResponse

    @GET("tv/{tmdbId}/season/{seasonNumber}")
    suspend fun getSeason(
        @Path("tmdbId") tmdbId: Int,
        @Path("seasonNumber") seasonNumber: Int,
        @Query("api_key") apiKey: String
    ): TmdbSeasonResponse

    @GET("{mediaType}/{tmdbId}/videos")
    suspend fun getVideos(
        @Path("mediaType") mediaType: String,
        @Path("tmdbId") tmdbId: Int,
        @Query("api_key") apiKey: String
    ): TmdbVideosResponse

    @GET("{mediaType}/{tmdbId}/recommendations")
    suspend fun getRecommendations(
        @Path("mediaType") mediaType: String,
        @Path("tmdbId") tmdbId: Int,
        @Query("api_key") apiKey: String
    ): TmdbMediaListResponse

    @GET("{mediaType}/{tmdbId}/similar")
    suspend fun getSimilar(
        @Path("mediaType") mediaType: String,
        @Path("tmdbId") tmdbId: Int,
        @Query("api_key") apiKey: String
    ): TmdbMediaListResponse
}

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
