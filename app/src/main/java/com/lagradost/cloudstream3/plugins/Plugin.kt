package com.lagradost.cloudstream3.plugins

import android.content.Context
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.utils.ExtractorRegistry

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class CloudstreamPlugin

/**
 * Legacy base class implemented by Cloudstream3 `.cs3` plugins.
 * Captures every [MainAPI] and [ExtractorApi] registered during [load] so AritraFlix can expose
 * per-provider enable/disable toggles and resolve extractor links during stream search.
 */
abstract class Plugin {
    val registeredApis: MutableList<MainAPI> = ArrayList()
    var openSettings: ((context: Context) -> Unit)? = null

    open fun load(context: Context) {}

    open fun beforeUnload() {}

    fun registerMainAPI(element: MainAPI) {
        if (registeredApis.none { it === element }) {
            registeredApis.add(element)
        }
    }

    fun registerExtractorAPI(element: Any?) {
        if (element is ExtractorApi) {
            ExtractorRegistry.register(element)
        }
    }
}

/**
 * Modern base class implemented by Cloudstream3 `.cs3` plugins (e.g., `phisher98` and other repos).
 * Subclasses override the zero-argument [load] method; inherits [registerMainAPI] and
 * [registerExtractorAPI] from [Plugin].
 */
abstract class BasePlugin : Plugin() {
    open fun load() {}

    override fun load(context: Context) {
        load()
    }
}
