package com.lagradost.cloudstream3.plugins

import android.content.Context
import com.lagradost.cloudstream3.MainAPI

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class CloudstreamPlugin

/**
 * Base class implemented by all Cloudstream3 `.cs3` plugins.
 * Captures every [MainAPI] registered during [load] so AritraFlix can expose
 * per-provider enable/disable toggles and query enabled providers during stream search.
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

    fun registerExtractorAPI(element: Any) {
        // Extractor APIs are optional; direct links from providers work immediately.
    }
}
