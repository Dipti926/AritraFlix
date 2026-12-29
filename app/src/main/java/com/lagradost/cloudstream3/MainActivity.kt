package com.lagradost.cloudstream3

import com.lagradost.cloudstream3.utils.Event

/** Minimal Cloudstream3 MainActivity event host shim. */
class MainActivity {
    companion object {
        val afterPluginsLoadedEvent = Event<Boolean>()
        val bookmarksUpdatedEvent = Event<Boolean>()
        val reloadLibraryEvent = Event<Boolean>()
    }
}
