package com.lagradost.cloudstream3.metaproviders

import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.ProviderType

open class TmdbProvider : MainAPI() {
    open val includeAdult: Boolean = false
    open val useMetaLoadResponse: Boolean = false
    open val apiName: String = "TMDB"
    open val disableSeasonZero: Boolean = true
    override var hasMainPage: Boolean = true
    override val providerType: ProviderType = ProviderType.MetaProvider
}

open class TraktProvider : MainAPI() {
    override var name: String = "Trakt"
    override var hasMainPage: Boolean = true
    override val providerType: ProviderType = ProviderType.MetaProvider
}
