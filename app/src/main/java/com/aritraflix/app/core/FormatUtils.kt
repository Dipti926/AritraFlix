package com.aritraflix.app.core

import java.util.Locale

object FormatUtils {
    private val resolutionRegex = Regex("""\b(2160p|4k|uhd|1440p|1080p|720p|480p|360p)\b""", RegexOption.IGNORE_CASE)
    private val infoHashHexRegex = Regex("""^[a-fA-F0-9]{40}$""")
    private val infoHashBase32Regex = Regex("""^[a-zA-Z2-7]{32}$""")
    private val seedersPatterns = listOf(
        // Emoji style: 👤 142, 👥 1,245, 🌱 88, 👤142
        Regex("""(?:👤|👥|🌱|⬆|▲)\s*([\d,]+)"""),
        // Word labels: seeders: 142, seeds: 1,245, seed 42, seeder: 12
        Regex("""\bseed(?:er)?s?\s*[:=\-]?\s*([\d,]+)\b""", RegexOption.IGNORE_CASE),
        // Trailing labels: 142 seeders, 88 seeds
        Regex("""\b([\d,]+)\s*seed(?:er)?s?\b""", RegexOption.IGNORE_CASE),
        // Compact labels: S: 142, S:142, [S: 42], | S 142 |
        Regex("""(?:^|[\s\[(|•·])S\s*[:=\s]\s*([\d,]+)(?=$|[\s\])|/•·])""", RegexOption.IGNORE_CASE)
    )
    private val sizeRegex = Regex("""(\d+(?:\.\d+)?)\s*(TB|GB|MB|KB)\b""", RegexOption.IGNORE_CASE)
    private val codecRegex = Regex("""\b(x265|h\.?265|hevc|x264|h\.?264|avc|av1|vp9|xvid)\b""", RegexOption.IGNORE_CASE)
    private val hdrRegex = Regex("""\b(dolby[\s.-]?vision|dovi|dv|hdr10\+|hdr10|hdr|hlg|imax)\b""", RegexOption.IGNORE_CASE)
    private val audioRegex = Regex("""\b(atmos|truehd|dts-hd|dts|ddp[\s.]?5\.1|dd\+|eac3|ac3|flac|aac)\b""", RegexOption.IGNORE_CASE)
    private val yearRegex = Regex("""\b(19|20)\d{2}\b""")

    fun isValidInfoHash(raw: String?): Boolean {
        val clean = raw?.trim().orEmpty()
        return infoHashHexRegex.matches(clean) || infoHashBase32Regex.matches(clean)
    }

    /** Converts a valid 40-char hex or 32-char Base32 BitTorrent infoHash into canonical 40-char lowercase hex. */
    fun normalizeInfoHashToHex(raw: String?): String? {
        val clean = raw?.trim().orEmpty()
        if (infoHashHexRegex.matches(clean)) return clean.lowercase(Locale.ROOT)
        if (!infoHashBase32Regex.matches(clean)) return null
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val upper = clean.uppercase(Locale.ROOT)
        val out = ByteArray(20)
        var buffer = 0
        var bitsLeft = 0
        var outIdx = 0
        for (ch in upper) {
            val val5 = alphabet.indexOf(ch)
            if (val5 < 0) return null
            buffer = (buffer shl 5) or val5
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                if (outIdx < out.size) {
                    out[outIdx++] = ((buffer shr bitsLeft) and 0xFF).toByte()
                }
            }
        }
        if (outIdx != 20) return null
        return buildString(40) {
            for (b in out) {
                val v = b.toInt() and 0xFF
                append("0123456789abcdef"[v ushr 4])
                append("0123456789abcdef"[v and 0x0F])
            }
        }
    }

    fun parseResolution(text: String): String {
        val m = resolutionRegex.find(text)?.groupValues?.getOrNull(1)?.uppercase(Locale.ROOT) ?: return "Auto"
        return when (m) {
            "2160P", "4K", "UHD" -> "4K"
            "1440P" -> "1440p"
            "1080P" -> "1080p"
            "720P" -> "720p"
            "480P" -> "480p"
            "360P" -> "360p"
            else -> m
        }
    }

    fun resolutionScore(resolution: String): Int = when (resolution.uppercase(Locale.ROOT)) {
        "4K", "2160P", "UHD" -> 4
        "1440P" -> 3
        "1080P" -> 3
        "720P" -> 2
        "480P" -> 1
        "360P" -> 0
        else -> 1
    }

    fun parseSeeders(text: String): Int {
        for (pattern in seedersPatterns) {
            val match = pattern.find(text) ?: continue
            val value = match.groupValues.getOrNull(1)?.replace(",", "")?.toIntOrNull()
            if (value != null && value >= 0) return value
        }
        return 0
    }

    fun parseFileSizeBytes(text: String): Long {
        val m = sizeRegex.find(text) ?: return 0L
        val value = m.groupValues[1].toDoubleOrNull() ?: return 0L
        val unit = m.groupValues[2].uppercase(Locale.ROOT)
        val multiplier = when (unit) {
            "TB" -> 1024.0 * 1024.0 * 1024.0 * 1024.0
            "GB" -> 1024.0 * 1024.0 * 1024.0
            "MB" -> 1024.0 * 1024.0
            "KB" -> 1024.0
            else -> 1.0
        }
        return (value * multiplier).toLong()
    }

    fun parseFileSizeLabel(text: String): String {
        val m = sizeRegex.find(text) ?: return ""
        return "${m.groupValues[1]} ${m.groupValues[2].uppercase(Locale.ROOT)}"
    }

    fun parseCodecTags(text: String): List<String> {
        val tags = linkedSetOf<String>()
        codecRegex.findAll(text).forEach { m ->
            val raw = m.value.uppercase(Locale.ROOT).replace(".", "")
            tags.add(
                when {
                    raw == "X265" || raw == "H265" || raw == "HEVC" -> "HEVC"
                    raw == "X264" || raw == "H264" || raw == "AVC" -> "H.264"
                    else -> raw
                }
            )
        }
        hdrRegex.findAll(text).forEach { m ->
            val raw = m.value.uppercase(Locale.ROOT)
            tags.add(
                when {
                    raw.contains("DOLBY") || raw == "DOVI" || raw == "DV" -> "DV"
                    raw == "HDR10+" -> "HDR10+"
                    raw == "HDR10" || raw == "HDR" -> "HDR"
                    else -> raw
                }
            )
        }
        audioRegex.findAll(text).forEach { m ->
            val raw = m.value.uppercase(Locale.ROOT).replace(" ", "")
            tags.add(
                when {
                    raw.startsWith("DDP") || raw == "DD+" || raw == "EAC3" -> "EAC3"
                    raw == "TRUEHD" -> "TrueHD"
                    raw == "ATMOS" -> "Atmos"
                    else -> raw
                }
            )
        }
        return tags.toList()
    }

    fun parseYear(text: String?): Int? = text?.let { yearRegex.find(it)?.value?.toIntOrNull() }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
    }

    fun formatSpeed(bytesPerSecond: Long): String = "${formatBytes(bytesPerSecond)}/s"

    fun formatDurationMs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun normalizeAddonBaseUrl(manifestOrBase: String): String {
        val clean = manifestOrBase.trim().substringBefore('#').substringBefore('?')
        return clean.removeSuffix("/manifest.json").removeSuffix("manifest.json").trimEnd('/')
    }

    fun normalizeManifestUrl(input: String): String {
        var clean = input.trim()
        if (clean.startsWith("stremio://", ignoreCase = true)) {
            clean = "https://" + clean.removePrefix("stremio://").removePrefix("STREMIO://")
        }
        val base = clean.substringBefore('#')
        return if (base.substringBefore('?').endsWith("manifest.json", ignoreCase = true)) {
            base
        } else {
            "${base.trimEnd('/')}/manifest.json"
        }
    }

    private val hoursMinutesRegex = Regex("""(\d+)\s*h(?:ours?|rs?)?\s*(?:(\d+)\s*m(?:in(?:ute)?s?)?)?""", RegexOption.IGNORE_CASE)
    private val minutesRegex = Regex("""(\d+)\s*(?:m|min|mins|minute|minutes)?\b""", RegexOption.IGNORE_CASE)

    fun formatRuntimeMinutes(minutes: Int?): String? {
        if (minutes == null || minutes <= 0) return null
        return if (minutes >= 60) {
            val h = minutes / 60
            val m = minutes % 60
            if (m == 0) "${h}h" else "${h}h ${m}m"
        } else {
            "${minutes}m"
        }
    }

    fun parseRuntimeMinutes(raw: String?): Int? {
        val clean = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val hm = hoursMinutesRegex.find(clean)
        if (hm != null) {
            val hours = hm.groupValues[1].toIntOrNull() ?: 0
            val mins = hm.groupValues.getOrNull(2)?.toIntOrNull() ?: 0
            val total = hours * 60 + mins
            return total.takeIf { it > 0 }
        }
        val m = minutesRegex.find(clean)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return m?.takeIf { it > 0 }
    }
}
