package com.aritraflix.app.domain.usecase

import com.aritraflix.app.core.FormatUtils
import com.aritraflix.app.domain.model.StreamSource

/**
 * Validates and ranks streams for **Auto (Best Seed)** and **Manual** modes.
 *
 * Auto (Best Seed) rules:
 * 1. Strictly filters OUT dead torrents (`0` seeds) and entries with invalid `infoHash` / missing URLs.
 * 2. Healthy P2P streams (`seeders > 0`) are ranked strictly by **highest active seed count**
 *    descending, with resolution, HDR/codec tags, and reasonable file size used only as tie-breakers.
 * 3. Direct valid HTTP/HTTPS streams remain as fallbacks when no healthy seeded torrent is available.
 */
object StreamRanker {
    private val btihRegex = Regex("""btih:([a-fA-F0-9]{40}|[a-zA-Z2-7]{32})""", RegexOption.IGNORE_CASE)

    fun isPlayable(stream: StreamSource): Boolean {
        return if (stream.isP2p) {
            val validHash = FormatUtils.isValidInfoHash(stream.infoHash)
            val validMagnetHash = stream.magnetUri
                ?.takeIf { it.startsWith("magnet:", ignoreCase = true) }
                ?.let { btihRegex.find(it)?.groupValues?.getOrNull(1) }
                ?.let { FormatUtils.isValidInfoHash(it) }
                ?: false
            validHash || validMagnetHash
        } else {
            val u = stream.url?.trim().orEmpty()
            u.startsWith("https://", ignoreCase = true) || u.startsWith("http://", ignoreCase = true)
        }
    }

    fun rankForAutoBestSeed(
        streams: List<StreamSource>,
        preferredQuality: String = "Auto",
        allowP2p: Boolean = true
    ): List<StreamSource> {
        if (streams.isEmpty()) return emptyList()
        val targetScore = when (preferredQuality.trim().lowercase()) {
            "480p" -> FormatUtils.resolutionScore("480p")
            "720p" -> FormatUtils.resolutionScore("720p")
            "1080p" -> FormatUtils.resolutionScore("1080p")
            else -> -1
        }
        return streams
            .filter { stream ->
                isPlayable(stream) && (allowP2p || !stream.isP2p) && (!stream.isP2p || stream.seeders > 0)
            }
            .sortedWith(
                // 0. Preferred resolution match (when user selects 1080p / 720p / 480p)
                compareByDescending<StreamSource> {
                    if (targetScore > 0 && FormatUtils.resolutionScore(it.resolution) == targetScore) 1 else 0
                }
                    // 1. Healthy seeded P2P first, direct HTTP fallback second
                    .thenByDescending { if (it.isP2p && it.seeders > 0) 1 else 0 }
                    // 2. Strictly highest active seed count first
                    .thenByDescending { if (it.isP2p) it.seeders else 0 }
                    // 3. Resolution tie-breaker
                    .thenByDescending { FormatUtils.resolutionScore(it.resolution) }
                    // 4. HDR / modern codec tie-breaker
                    .thenByDescending { hdrBonus(it.tags) }
                    // 5. Compact reasonable size tie-breaker
                    .thenBy { if (it.sizeBytes > 0L) it.sizeBytes else Long.MAX_VALUE }
            )
    }

    fun pickBest(
        streams: List<StreamSource>,
        preferredQuality: String = "Auto",
        allowP2p: Boolean = true
    ): StreamSource? =
        rankForAutoBestSeed(streams, preferredQuality, allowP2p).firstOrNull()

    fun sortForManualPicker(
        streams: List<StreamSource>,
        allowP2p: Boolean = true
    ): List<StreamSource> =
        streams
            .filter { isPlayable(it) && (allowP2p || !it.isP2p) }
            .sortedWith(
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
