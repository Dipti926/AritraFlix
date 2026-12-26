package com.aritraflix.app.engine.player

import com.aritraflix.app.core.Constants
import com.aritraflix.app.domain.model.DecoderMode
import com.aritraflix.app.domain.model.NightMode
import com.aritraflix.app.domain.model.SubtitleStyle
import kotlin.math.pow
import kotlin.math.roundToInt

data class NightModeEqProfile(
    val preAmpBoostDb: Float,
    /** Gains in dB for LibVLC's 10 standard ISO bands: 60, 170, 310, 600, 1k, 3k, 6k, 12k, 14k, 16k Hz. */
    val bandGainsDb: List<Float>
)

/**
 * Builds tuned LibVLC CLI options for HW/SW decoding, low-latency startup on loopback P2P streams,
 * persistent subtitle styling, and native Night Mode / audio amplification DSP profiles.
 */
object VlcOptionsBuilder {

    fun isLoopbackUrl(url: String?): Boolean {
        val raw = url?.trim()?.lowercase() ?: return false
        return raw.startsWith("http://127.0.0.1") ||
            raw.startsWith("http://localhost") ||
            raw.startsWith("http://[::1]")
    }

    fun buildLibVlcOptions(
        subtitleStyle: SubtitleStyle,
        isLoopbackStream: Boolean = false,
        networkCachingMs: Int = if (isLoopbackStream) Constants.LOOPBACK_NETWORK_CACHING_MS else Constants.DEFAULT_NETWORK_CACHING_MS,
        fileCachingMs: Int = if (isLoopbackStream) Constants.LOOPBACK_FILE_CACHING_MS else Constants.DEFAULT_FILE_CACHING_MS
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

        val options = arrayListOf(
            "--clock-jitter=0",
            "--avcodec-fast",
            "--no-stats",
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
        return options
    }

    /**
     * Picks Fit vs Fill automatically for a media file without stretching:
     * uses Fill (proportional crop) when video and display ratios are close (<= 14% diff),
     * and Fit for ultrawide cinema or classic 4:3 so important framing is never lost.
     */
    fun resolveEffectiveScaleMode(
        requested: com.aritraflix.app.domain.model.VideoScaleMode,
        videoWidth: Int,
        videoHeight: Int,
        screenWidth: Int,
        screenHeight: Int
    ): com.aritraflix.app.domain.model.VideoScaleMode {
        if (requested != com.aritraflix.app.domain.model.VideoScaleMode.AUTO) return requested
        if (videoWidth <= 0 || videoHeight <= 0 || screenWidth <= 0 || screenHeight <= 0) {
            return com.aritraflix.app.domain.model.VideoScaleMode.FIT
        }
        val videoRatio = videoWidth.toFloat() / videoHeight.toFloat()
        val maxScreen = maxOf(screenWidth, screenHeight).toFloat()
        val minScreen = minOf(screenWidth, screenHeight).toFloat()
        val screenRatio = maxScreen / minScreen
        val relDiff = kotlin.math.abs(videoRatio - screenRatio) / screenRatio
        return if (relDiff <= 0.14f) {
            com.aritraflix.app.domain.model.VideoScaleMode.FILL
        } else {
            com.aritraflix.app.domain.model.VideoScaleMode.FIT
        }
    }

    /**
     * Computes a proportional (zero-stretch) scale factor for LibVLC `MediaPlayer.setScale`
     * that fills the viewport and zooms slightly further (~18%) to clear thin letterboxing.
     */
    fun computeZoomScaleFactor(
        videoWidth: Int,
        videoHeight: Int,
        screenWidth: Int,
        screenHeight: Int,
        extraZoom: Float = 1.18f
    ): Float {
        if (videoWidth <= 0 || videoHeight <= 0 || screenWidth <= 0 || screenHeight <= 0) return 0f
        val maxScreen = maxOf(screenWidth, screenHeight).toFloat()
        val minScreen = minOf(screenWidth, screenHeight).toFloat()
        val scaleX = maxScreen / videoWidth.toFloat()
        val scaleY = minScreen / videoHeight.toFloat()
        return (maxOf(scaleX, scaleY) * extraZoom).coerceIn(0.25f, 8.0f)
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

    /**
     * Computes a 10-band LibVLC Equalizer profile for late-night viewing:
     * boosts dialogue frequencies (600 Hz – 3 kHz) while taming sub-bass rumble and harsh highs.
     */
    fun nightModeProfile(mode: NightMode): NightModeEqProfile = when (mode) {
        NightMode.OFF -> NightModeEqProfile(
            preAmpBoostDb = 0f,
            bandGainsDb = List(10) { 0f }
        )
        NightMode.LIGHT -> NightModeEqProfile(
            preAmpBoostDb = 2f,
            bandGainsDb = listOf(-2f, -1f, 0f, 1.5f, 3f, 3f, 1f, -1f, -2f, -2.5f)
        )
        NightMode.MEDIUM -> NightModeEqProfile(
            preAmpBoostDb = 3.5f,
            bandGainsDb = listOf(-4.5f, -2.5f, 0f, 2.5f, 5f, 5f, 2f, -2f, -3.5f, -4.5f)
        )
        NightMode.STRONG -> NightModeEqProfile(
            preAmpBoostDb = 5f,
            bandGainsDb = listOf(-7f, -4.5f, -1f, 3.5f, 7f, 7f, 3f, -3.5f, -5.5f, -7f)
        )
    }

    /**
     * Combined LibVLC equalizer preamp (in dB, clamped to -20..+20 dB) for Night Mode + Amplification.
     */
    fun computeCombinedPreAmpDb(nightMode: NightMode, amplificationDb: Int): Float {
        val clampedAmp = amplificationDb.coerceIn(Constants.AUDIO_AMP_MIN_DB, Constants.AUDIO_AMP_MAX_DB)
        val base = nightModeProfile(nightMode).preAmpBoostDb
        return (base + clampedAmp.toFloat()).coerceIn(-20f, 20f)
    }

    /**
     * Maps dB amplification into a safe LibVLC `MediaPlayer.setVolume` percentage when attenuation is requested,
     * keeping positive gain inside the Equalizer preamp for cleaner headroom across surround tracks.
     */
    fun computeVolumePercentForDb(amplificationDb: Int): Int {
        val clamped = amplificationDb.coerceIn(Constants.AUDIO_AMP_MIN_DB, Constants.AUDIO_AMP_MAX_DB)
        if (clamped >= 0) return 100
        return (100.0 * 10.0.pow(clamped / 20.0)).roundToInt().coerceIn(40, 100)
    }

    fun formatAudioDelaySeconds(delayMs: Long): String {
        val sec = delayMs / 1000.0
        return if (delayMs > 0L) String.format("+%.3fs", sec) else String.format("%.3fs", sec)
    }

    fun formatAmplificationDb(db: Int): String = if (db > 0) "+$db dB" else "$db dB"

    fun parseHexColorRgb(hex: String): Int {
        val clean = hex.trim().removePrefix("#")
        return clean.toIntOrNull(16)?.and(0xFFFFFF) ?: 0xFFFFFF
    }
}
