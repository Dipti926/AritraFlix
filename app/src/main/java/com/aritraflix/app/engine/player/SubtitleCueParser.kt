package com.aritraflix.app.engine.player

import com.aritraflix.app.domain.model.PlaybackLanguageOptions
import com.aritraflix.app.domain.model.SubtitleTrack
import java.io.ByteArrayInputStream
import java.nio.charset.Charset
import java.util.zip.GZIPInputStream

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

/**
 * Lightweight, zero-dependency SRT, WebVTT, and ASS/SSA parser with O(log n) cue lookup.
 * Designed for battery-safe Compose overlay rendering of live-styled subtitles inside PlayerScreen.
 */
object SubtitleCueParser {
    private val timingLineRegex = Regex(
        """(\d{1,2}:)?(\d{1,2}):(\d{1,2})[.,](\d{1,3})\s*-->\s*(\d{1,2}:)?(\d{1,2}):(\d{1,2})[.,](\d{1,3})"""
    )
    private val assTimeRegex = Regex("""^(\d{1,2}):(\d{1,2}):(\d{1,2})[.,](\d{1,3})$""")
    private val blockSplitRegex = Regex("""\n[ \t]*\n+""")
    private val htmlTagRegex = Regex("""<[^>]+>""")
    private val assTagRegex = Regex("""\{\\[^}]*\}""")

    /**
     * Decodes raw subtitle bytes handling optional GZIP compression, UTF-8/UTF-16 BOMs,
     * and Windows-1252 fallback when UTF-8 decoding produces excessive replacement characters.
     */
    fun decodeSubtitleBytes(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val data = if (bytes.size >= 2 && bytes[0] == 0x1F.toByte() && bytes[1] == 0x8B.toByte()) {
            runCatching { GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() } }
                .getOrDefault(bytes)
        } else {
            bytes
        }
        if (data.isEmpty()) return ""
        return when {
            data.size >= 3 &&
                data[0] == 0xEF.toByte() &&
                data[1] == 0xBB.toByte() &&
                data[2] == 0xBF.toByte() -> String(data, 3, data.size - 3, Charsets.UTF_8)
            data.size >= 2 &&
                data[0] == 0xFF.toByte() &&
                data[1] == 0xFE.toByte() -> String(data, 2, data.size - 2, Charsets.UTF_16LE)
            data.size >= 2 &&
                data[0] == 0xFE.toByte() &&
                data[1] == 0xFF.toByte() -> String(data, 2, data.size - 2, Charsets.UTF_16BE)
            else -> {
                val utf8 = String(data, Charsets.UTF_8)
                if (utf8.count { it == '\uFFFD' } > 4) {
                    runCatching { String(data, Charset.forName("Windows-1252")) }.getOrDefault(utf8)
                } else {
                    utf8
                }
            }
        }
    }

    /**
     * Picks the best external subtitle track matching [preferredLanguage], preferring SRT/VTT
     * URLs over ASS when multiple tracks match. Returns null when empty or preference is "off".
     */
    fun pickBestExternalSubtitle(tracks: List<SubtitleTrack>, preferredLanguage: String): SubtitleTrack? {
        if (tracks.isEmpty()) return null
        val pref = preferredLanguage.trim().lowercase()
        if (pref == "off") return null

        val formatSorted = tracks.sortedBy { track ->
            val path = track.url.substringBefore('?').substringBefore('#').lowercase()
            when {
                path.endsWith(".srt") || path.endsWith(".vtt") -> 0
                path.endsWith(".ass") || path.endsWith(".ssa") -> 1
                else -> 2
            }
        }
        if (pref.isBlank() || pref == "auto") {
            return formatSorted.firstOrNull {
                PlaybackLanguageOptions.matchesLanguage(it.language, "en") ||
                    PlaybackLanguageOptions.matchesLanguage(it.label, "en")
            } ?: formatSorted.firstOrNull()
        }
        return formatSorted.firstOrNull {
            PlaybackLanguageOptions.matchesLanguage(it.language, pref) ||
                PlaybackLanguageOptions.matchesLanguage(it.label, pref)
        }
    }

    fun parse(rawContent: String): List<SubtitleCue> {
        if (rawContent.isBlank()) return emptyList()
        val normalized = rawContent
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
        val blocks = normalized.split(blockSplitRegex)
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

            val cleanedText = cleanCueText(lines.subList(timeIdx + 1, lines.size).joinToString("\n"))
            if (cleanedText.isNotEmpty()) {
                cues.add(SubtitleCue(startMs = startMs, endMs = endMs, text = cleanedText))
            }
        }
        if (cues.isEmpty() && normalized.contains("Dialogue:", ignoreCase = true)) {
            return parseAssDialogues(normalized)
        }
        cues.sortBy { it.startMs }
        return cues
    }

    private fun parseAssDialogues(normalized: String): List<SubtitleCue> {
        val cues = ArrayList<SubtitleCue>()
        var inEvents = false
        var sawEventsHeader = false
        var startIdx = 1
        var endIdx = 2
        var textIdx = 9
        var fieldCount = 10

        for (rawLine in normalized.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("[") && line.endsWith("]")) {
                if (line.equals("[Events]", ignoreCase = true)) {
                    inEvents = true
                    sawEventsHeader = true
                } else if (sawEventsHeader) {
                    inEvents = false
                }
                continue
            }
            if (sawEventsHeader && !inEvents) continue

            if (line.startsWith("Format:", ignoreCase = true)) {
                val cols = line.substringAfter(':').split(',').map { it.trim().lowercase() }
                val s = cols.indexOf("start")
                val e = cols.indexOf("end")
                val t = cols.indexOf("text")
                if (s >= 0 && e >= 0 && t >= 0) {
                    startIdx = s
                    endIdx = e
                    textIdx = t
                    fieldCount = cols.size
                }
                continue
            }
            if (!line.startsWith("Dialogue:", ignoreCase = true)) continue
            val payload = line.substringAfter(':').trimStart()
            val parts = payload.split(',', limit = fieldCount.coerceAtLeast(textIdx + 1))
            if (parts.size <= maxOf(startIdx, endIdx, textIdx)) continue

            val startMs = parseAssTimestampMs(parts[startIdx].trim()) ?: continue
            val endMs = parseAssTimestampMs(parts[endIdx].trim()) ?: continue
            if (endMs <= startMs) continue

            val rawText = parts[textIdx]
                .replace("\\N", "\n")
                .replace("\\n", "\n")
                .replace("\\h", " ")
            val cleaned = cleanCueText(rawText)
            if (cleaned.isNotEmpty()) {
                cues.add(SubtitleCue(startMs = startMs, endMs = endMs, text = cleaned))
            }
        }
        cues.sortBy { it.startMs }
        return cues
    }

    private fun cleanCueText(raw: String): String = raw
        .replace(htmlTagRegex, "")
        .replace(assTagRegex, "")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .trim()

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

    private fun parseAssTimestampMs(raw: String): Long? {
        val m = assTimeRegex.matchEntire(raw) ?: return null
        return parseTimestampMs(
            hoursPart = m.groupValues[1],
            minPart = m.groupValues[2],
            secPart = m.groupValues[3],
            msPart = m.groupValues[4]
        )
    }

    private fun parseTimestampMs(hoursPart: String, minPart: String, secPart: String, msPart: String): Long {
        val h = hoursPart.removeSuffix(":").toLongOrNull() ?: 0L
        val m = minPart.toLongOrNull() ?: 0L
        val s = secPart.toLongOrNull() ?: 0L
        val ms = msPart.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
        return (h * 3_600_000L) + (m * 60_000L) + (s * 1_000L) + ms
    }
}
