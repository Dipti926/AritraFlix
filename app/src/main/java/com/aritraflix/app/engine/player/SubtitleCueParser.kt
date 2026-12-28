package com.aritraflix.app.engine.player

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

/**
 * Lightweight, zero-dependency SRT & WebVTT parser with O(log n) cue lookup.
 * Designed for battery-safe Compose overlay rendering of Subtitle Studio styles
 * (Glass Pill, Dark Pill, Solid Box, animations, placement) inside PlayerScreen.
 */
object SubtitleCueParser {
    private val timingLineRegex = Regex(
        """(\d{1,2}:)?(\d{2}):(\d{2})[.,](\d{3})\s*-->\s*(\d{1,2}:)?(\d{2}):(\d{2})[.,](\d{3})"""
    )
    private val htmlTagRegex = Regex("""<[^>]+>""")
    private val assTagRegex = Regex("""\{\\[^}]*\}""")

    fun parse(rawContent: String): List<SubtitleCue> {
        if (rawContent.isBlank()) return emptyList()
        val normalized = rawContent
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
        val blocks = normalized.split(Regex("""\n{2,}"""))
        val cues = ArrayList<SubtitleCue>(blocks.size)

        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) continue
            if (lines[0].startsWith("WEBVTT", ignoreCase = true) ||
                lines[0].startsWith("NOTE", ignoreCase = true) ||
                lines[0].startsWith("STYLE", ignoreCase = true)
            ) {
                continue
            }

            val timeIdx = lines.indexOfFirst { timingLineRegex.containsMatchIn(it) }
            if (timeIdx == -1 || timeIdx >= lines.lastIndex) continue
            val match = timingLineRegex.find(lines[timeIdx]) ?: continue

            val startMs = parseTimestampMs(
                match.groupValues[1],
                match.groupValues[2],
                match.groupValues[3],
                match.groupValues[4]
            )
            val endMs = parseTimestampMs(
                match.groupValues[5],
                match.groupValues[6],
                match.groupValues[7],
                match.groupValues[8]
            )
            if (endMs <= startMs) continue

            val cleanedText = lines.subList(timeIdx + 1, lines.size)
                .joinToString("\n")
                .replace(htmlTagRegex, "")
                .replace(assTagRegex, "")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .trim()

            if (cleanedText.isNotEmpty()) {
                cues.add(SubtitleCue(startMs = startMs, endMs = endMs, text = cleanedText))
            }
        }
        cues.sortBy { it.startMs }
        return cues
    }

    /** Binary-search lookup returning the active cue at [positionMs] adjusted by [delayMs], or null. */
    fun findActiveCue(cues: List<SubtitleCue>, positionMs: Long, delayMs: Long = 0L): SubtitleCue? {
        if (cues.isEmpty()) return null
        val target = positionMs - delayMs
        var low = 0
        var high = cues.lastIndex
        var candidate = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (cues[mid].startMs <= target) {
                candidate = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        if (candidate < 0) return null
        val cue = cues[candidate]
        if (target <= cue.endMs) return cue
        // Check immediate predecessor in case of overlapping cues
        if (candidate > 0 && target <= cues[candidate - 1].endMs) return cues[candidate - 1]
        return null
    }

    private fun parseTimestampMs(hoursPart: String, minPart: String, secPart: String, msPart: String): Long {
        val h = hoursPart.removeSuffix(":").toLongOrNull() ?: 0L
        val m = minPart.toLongOrNull() ?: 0L
        val s = secPart.toLongOrNull() ?: 0L
        val ms = msPart.toLongOrNull() ?: 0L
        return (h * 3_600_000L) + (m * 60_000L) + (s * 1_000L) + ms
    }
}
