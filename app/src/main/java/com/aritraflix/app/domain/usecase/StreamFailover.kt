package com.aritraflix.app.domain.usecase

import com.aritraflix.app.core.FormatUtils
import com.aritraflix.app.domain.model.StreamSource
import java.net.URI

/**
 * Picks the stream to try when the selected one does not start. The kind never changes: a direct
 * HTTP(S) pick only moves to other direct links, a P2P pick only to other torrents.
 */
object StreamFailover {
    const val MAX_ATTEMPTS = 8

    /** Identifies the same source across separate add-on searches, whose ids can differ. */
    fun key(stream: StreamSource): String =
        if (stream.isP2p) "${stream.infoHash?.lowercase() ?: stream.magnetUri}:${stream.fileIdx}"
        else stream.url?.trim().orEmpty()

    fun next(failed: StreamSource, candidates: List<StreamSource>, tried: Set<String>): StreamSource? {
        val excluded = tried + key(failed)
        return ordered(failed, candidates).firstOrNull { key(it) !in excluded }
    }

    private fun ordered(failed: StreamSource, candidates: List<StreamSource>): List<StreamSource> {
        val sameKind = candidates.filter { it.isP2p == failed.isP2p && StreamRanker.isPlayable(it) }
        val wanted = FormatUtils.resolutionScore(failed.resolution)
        if (failed.isP2p) {
            // Next best: same resolution first, then the most seeded.
            return sameKind.sortedWith(
                compareByDescending<StreamSource> { FormatUtils.resolutionScore(it.resolution) == wanted }
                    .thenByDescending { it.seeders }
                    .thenByDescending { FormatUtils.resolutionScore(it.resolution) }
            )
        }
        // Next server: continue down the list from the failed one, preferring another host at the
        // same resolution (a host that just failed is likely to fail again).
        val list = StreamRanker.sortForManualPicker(sameKind)
        val at = list.indexOfFirst { key(it) == key(failed) }
        val rotated = list.drop(at + 1) + list.take(at + 1)
        val failedHost = host(failed)
        return rotated.sortedWith(
            compareBy<StreamSource> { host(it) == failedHost }
                .thenByDescending { FormatUtils.resolutionScore(it.resolution) == wanted }
        )
    }

    private fun host(stream: StreamSource): String? =
        runCatching { URI(stream.url?.trim().orEmpty()).host?.lowercase() }.getOrNull()

    /**
     * How long a stream may take to show moving video. [progressing] (data is clearly arriving)
     * earns a slow but working source more time.
     */
    fun startTimeoutMs(isP2p: Boolean, progressing: Boolean): Long = when {
        isP2p -> if (progressing) 75_000L else 30_000L
        else -> if (progressing) 22_000L else 12_000L
    }
}
