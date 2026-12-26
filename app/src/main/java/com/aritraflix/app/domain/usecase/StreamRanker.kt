package com.aritraflix.app.domain.usecase

import com.aritraflix.app.core.FormatUtils
import com.aritraflix.app.domain.model.StreamSource

/**
 * Ranks available streams for **Auto (Best Seed)** mode.
 *
 * Strategy:
 * 1. P2P streams with active seeds rank ahead of 0-seed torrents.
 * 2. Among healthy P2P streams (>= 10 seeds), prefer highest seed count with a healthy
 *    resolution preference (1080p/4K favored over SD when seeds are strong).
 * 3. Direct HTTP streams serve as reliable fallbacks when no seeded P2P stream exists,
 *    or can be picked directly in Manual mode.
 */
object StreamRanker {
    private const val HEALTHY_SEED_THRESHOLD = 10

    fun rankForAutoBestSeed(streams: List<StreamSource>): List<StreamSource> {
        if (streams.isEmpty()) return emptyList()
        return streams.sortedWith(
            compareByDescending<StreamSource> { stream ->
                when {
                    stream.isP2p && stream.seeders >= HEALTHY_SEED_THRESHOLD -> 3
                    stream.isP2p && stream.seeders > 0 -> 2
                    !stream.isP2p -> 1
                    else -> 0
                }
            }
                .thenByDescending { stream ->
                    if (stream.isP2p) stream.seeders else 0
                }
                .thenByDescending { stream ->
                    FormatUtils.resolutionScore(stream.resolution)
                }
                .thenByDescending { stream ->
                    hdrBonus(stream.tags)
                }
                .thenBy { stream ->
                    // Slight preference for reasonably sized streams over extreme bloat on exact ties
                    if (stream.sizeBytes > 0L) stream.sizeBytes else Long.MAX_VALUE
                }
        )
    }

    fun pickBest(streams: List<StreamSource>): StreamSource? =
        rankForAutoBestSeed(streams).firstOrNull()

    fun sortForManualPicker(streams: List<StreamSource>): List<StreamSource> =
        streams.sortedWith(
            compareByDescending<StreamSource> { FormatUtils.resolutionScore(it.resolution) }
                .thenByDescending { it.seeders }
                .thenByDescending { if (it.isP2p) 1 else 0 }
                .thenByDescending { hdrBonus(it.tags) }
        )

    private fun hdrBonus(tags: List<String>): Int {
        var score = 0
        if (tags.any { it.equals("DV", true) }) score += 2
        if (tags.any { it.equals("HDR10+", true) || it.equals("HDR", true) }) score += 1
        if (tags.any { it.equals("HEVC", true) || it.equals("AV1", true) }) score += 1
        return score
    }
}
