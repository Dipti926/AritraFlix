package com.lagradost.cloudstream3.syncproviders.providers

import com.lagradost.cloudstream3.syncproviders.SubtitleAPI

class AniListApi {
    data class Title @JvmOverloads constructor(
        val romaji: String? = null,
        val english: String? = null,
        val native: String? = null
    )

    data class MediaTitle @JvmOverloads constructor(
        val romaji: String? = null,
        val english: String? = null,
        val native: String? = null
    )

    data class CoverImage @JvmOverloads constructor(
        val extraLarge: String? = null,
        val large: String? = null,
        val medium: String? = null
    )

    data class MediaCoverImage @JvmOverloads constructor(
        val extraLarge: String? = null,
        val large: String? = null,
        val medium: String? = null
    )

    data class LikePageInfo @JvmOverloads constructor(
        val hasNextPage: Boolean? = null,
        val total: Int? = null
    )

    data class SeasonNextAiringEpisode @JvmOverloads constructor(
        val episode: Int? = null,
        val timeUntilAiring: Int? = null
    )

    data class Recommendation @JvmOverloads constructor(
        val mediaRecommendation: RecommendedMedia? = null
    )

    data class RecommendedMedia @JvmOverloads constructor(
        val id: Int? = null,
        val title: MediaTitle? = null,
        val coverImage: MediaCoverImage? = null
    )

    data class RecommendationEdge @JvmOverloads constructor(
        val node: Recommendation? = null
    )

    data class RecommendationConnection @JvmOverloads constructor(
        val edges: List<RecommendationEdge>? = null
    )
}

class Addic7ed : SubtitleAPI() {
    override val name: String = "Addic7ed"
    override val idPrefix: String = "addic7ed"
}
