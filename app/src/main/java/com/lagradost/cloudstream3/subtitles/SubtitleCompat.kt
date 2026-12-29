package com.lagradost.cloudstream3.subtitles

object AbstractSubtitleEntities {
    data class SubtitleSearch @JvmOverloads constructor(
        val query: String = "",
        val imdbId: Long? = null,
        val tmdbId: Long? = null,
        val epNumber: Int? = null,
        val seasonNumber: Int? = null,
        val lang: String? = null,
        val year: Int? = null
    )

    data class SubtitleEntity @JvmOverloads constructor(
        val idPrefix: String = "",
        val name: String = "",
        val lang: String = "",
        val data: String = "",
        val headers: Map<String, String> = emptyMap(),
        val isHearingImpaired: Boolean = false
    )
}

open class SubtitleResource {
    data class SingleSubtitleResource @JvmOverloads constructor(
        val url: String = "",
        val name: String = "",
        val lang: String = "",
        val headers: Map<String, String> = emptyMap()
    ) : SubtitleResource()
}
