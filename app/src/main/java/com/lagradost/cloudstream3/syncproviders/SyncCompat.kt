package com.lagradost.cloudstream3.syncproviders

import com.lagradost.cloudstream3.subtitles.AbstractSubtitleEntities
import com.lagradost.cloudstream3.subtitles.SubtitleResource
import com.lagradost.cloudstream3.syncproviders.providers.AniListApi

enum class SyncIdName {
    Trakt,
    ImDB,
    Simkl,
    MyAnimeList,
    Anilist,
    LocalList,
    Kitsu
}

data class AuthData @JvmOverloads constructor(
    val user: AuthUser? = null,
    val token: String? = null
)

data class AuthUser @JvmOverloads constructor(
    val id: Int = 0,
    val name: String = "",
    val profilePicture: String? = null
)

abstract class SyncAPI {
    open val name: String = ""
    open val idPrefix: String = ""

    data class LibraryMetadata @JvmOverloads constructor(
        val allLibraryLists: List<LibraryList> = emptyList(),
        val supportedListStatuses: Set<String> = emptySet()
    )

    data class LibraryList @JvmOverloads constructor(
        val name: String = "",
        val items: List<Any> = emptyList()
    )
}

class SyncRepo(val api: SyncAPI? = null)

abstract class SubtitleAPI {
    open val name: String = ""
    open val idPrefix: String = ""

    open suspend fun search(
        auth: AuthData?,
        query: AbstractSubtitleEntities.SubtitleSearch
    ): List<AbstractSubtitleEntities.SubtitleEntity>? = null

    open suspend fun getResources(
        resource: SubtitleResource,
        auth: AuthData?,
        subtitle: AbstractSubtitleEntities.SubtitleEntity
    ) {}
}

class SubtitleRepo(val api: SubtitleAPI? = null)

open class AccountManager {
    companion object {
        val aniListApi: AniListApi = AniListApi()
        val subtitleProviders: Array<SubtitleRepo> = emptyArray()
    }
}
