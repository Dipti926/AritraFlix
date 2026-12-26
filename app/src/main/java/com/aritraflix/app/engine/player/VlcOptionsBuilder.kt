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
            "--clock-jitter=0",
            "--avcodec-fast",
            "--network-caching=$networkCachingMs",
            "--file-caching=$fileCachingMs",
            "--live-caching=$networkCachingMs",
            "--aout=audiotrack,opensles",
            "--freetype-rel-fontsize=$relFontSize",
            "--freetype-color=$colorInt",
            "--freetype-background-opacity=$bgOpacity",
            "--freetype-background-color=0",
            "--freetype-outline-thickness=${subtitleStyle.outlineThickness.coerceIn(0, 6)}",
            "--freetype-shadow-opacity=$shadowOpacity",
            "--sub-margin=${subtitleStyle.verticalOffsetPx.coerceIn(0, 260)}"
        )
    }

    /**
     * Hardware vs Software decoding is primarily controlled via `media.setHWDecoderEnabled(hw, !hw)`.
     * Only include valid LibVLC 3.x media-level options here (avoid invalid `:hw-dec=1` / `:mediacodec-all`).
     */
    fun buildMediaDecoderOptions(mode: DecoderMode, useHardwareNow: Boolean): List<String> = when (mode) {
        DecoderMode.HARDWARE -> listOf(":codec=mediacodec_ndk,mediacodec_jni,all", ":mediacodec-dr")
        DecoderMode.SOFTWARE -> listOf(":codec=avcodec,all", ":no-mediacodec-dr")
        DecoderMode.AUTO -> if (useHardwareNow) {
            listOf(":codec=mediacodec_ndk,mediacodec_jni,all", ":mediacodec-dr")
        } else {
            listOf(":codec=avcodec,all", ":no-mediacodec-dr")
        }
    }

    fun parseHexColorRgb(hex: String): Int {
        val clean = hex.trim().removePrefix("#")
        return clean.toIntOrNull(16)?.and(0xFFFFFF) ?: 0xFFFFFF
    }
}
