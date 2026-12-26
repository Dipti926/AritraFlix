package com.aritraflix.app.engine.player

import com.aritraflix.app.core.Constants
import com.aritraflix.app.domain.model.DecoderMode
import com.aritraflix.app.domain.model.SubtitleStyle
import kotlin.math.roundToInt

/**
 * Builds tuned LibVLC CLI options for HW/SW decoding, caching stability on loopback P2P streams,
 * and persistent subtitle styling.
 */
object VlcOptionsBuilder {
    fun buildLibVlcOptions(
        subtitleStyle: SubtitleStyle,
        networkCachingMs: Int = Constants.DEFAULT_NETWORK_CACHING_MS,
        fileCachingMs: Int = Constants.DEFAULT_FILE_CACHING_MS
    ): ArrayList<String> {
        val colorInt = parseHexColorRgb(subtitleStyle.fontColorHex)
        val bgOpacity = if (subtitleStyle.showBackgroundBox) {
            (subtitleStyle.backgroundOpacity.coerceIn(0f, 1f) * 255f).roundToInt()
        } else {
            0
        }
        val relFontSize = when {
            subtitleStyle.fontSizeSp <= 14 -> 22
            subtitleStyle.fontSizeSp <= 18 -> 18
            subtitleStyle.fontSizeSp <= 22 -> 16
            subtitleStyle.fontSizeSp <= 26 -> 14
            else -> 12
        }
        val shadowOpacity = if (subtitleStyle.shadowEnabled) 180 else 0

        return arrayListOf(
            "--no-drop-late-frames",
            "--no-skip-frames",
            "--clock-jitter=0",
            "--clock-synchro=0",
            "--avcodec-fast",
            "--network-caching=$networkCachingMs",
            "--file-caching=$fileCachingMs",
            "--live-caching=$networkCachingMs",
            "--sout-mux-caching=1500",
            "--aout=audiotrack,opensles",
            "--freetype-rel-fontsize=$relFontSize",
            "--freetype-color=$colorInt",
            "--freetype-background-opacity=$bgOpacity",
            "--freetype-background-color=0",
            "--freetype-outline-thickness=${subtitleStyle.outlineThickness.coerceIn(0, 6)}",
            "--freetype-shadow-opacity=$shadowOpacity",
            "--sub-margin=${subtitleStyle.verticalOffsetPx.coerceIn(0, 260)}",
            "--vout=android-display"
        )
    }

    fun buildMediaDecoderOptions(mode: DecoderMode, useHardwareNow: Boolean): List<String> = when (mode) {
        DecoderMode.HARDWARE -> listOf(":hw-dec=1", ":mediacodec-dr", ":mediacodec-all")
        DecoderMode.SOFTWARE -> listOf(":no-hw-dec", ":codec=all")
        DecoderMode.AUTO -> if (useHardwareNow) {
            listOf(":hw-dec=1", ":mediacodec-dr")
        } else {
            listOf(":no-hw-dec", ":codec=all")
        }
    }

    fun parseHexColorRgb(hex: String): Int {
        val clean = hex.trim().removePrefix("#")
        return clean.toIntOrNull(16)?.and(0xFFFFFF) ?: 0xFFFFFF
    }
}
