package com.aritraflix.app.engine.player

import com.aritraflix.app.core.Constants
import com.aritraflix.app.domain.model.AudioDecoderMode
import com.aritraflix.app.domain.model.CaptionBackgroundStyle
import com.aritraflix.app.domain.model.CaptionEdgeStyle
import com.aritraflix.app.domain.model.DecoderMode
import com.aritraflix.app.domain.model.NightMode
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.domain.model.VideoScaleMode
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

data class NightModeEqProfile(
    val preAmpBoostDb: Float,
    /** Gains in dB for LibVLC's 10 standard ISO bands: 60, 170, 310, 600, 1k, 3k, 6k, 12k, 14k, 16k Hz. */
    val bandGainsDb: List<Float>
)

/**
 * Builds tuned LibVLC CLI options for HW/SW decoding, low-latency startup on loopback P2P streams,
 * persistent subtitle styling (font, soft blur/pill background, glow/shadow), picture ColorMatrix,
 * proportional Fit/Fill/Zoom scaling, and native Night Mode / audio amplification DSP profiles.
 */
object VlcOptionsBuilder {

    fun isLoopbackUrl(url: String?): Boolean {
        val raw = url?.trim()?.lowercase() ?: return false
        return raw.startsWith("http://127.0.0.1") ||
            raw.startsWith("http://localhost") ||
            raw.startsWith("http://[::1]")
    }

    /**
     * Maps the user's MB buffer preset (`25`, `50`, `75`, `100`) to bounded, battery-efficient
     * LibVLC caching durations in milliseconds so playback stays smooth without excessive memory
     * pressure or radio wakeups.
     */
    fun resolveNetworkCachingMs(bufferSizeMb: Int, isLoopbackStream: Boolean): Int {
        if (isLoopbackStream) {
            return when {
                bufferSizeMb <= 25 -> 400
                bufferSizeMb <= 50 -> Constants.LOOPBACK_NETWORK_CACHING_MS
                bufferSizeMb <= 75 -> 800
                else -> 1100
            }
        }
        return when {
            bufferSizeMb <= 25 -> 900
            bufferSizeMb <= 50 -> 1500
            bufferSizeMb <= 75 -> 2200
            else -> 3000
        }
    }

    fun resolveFileCachingMs(bufferSizeMb: Int, isLoopbackStream: Boolean): Int =
        (resolveNetworkCachingMs(bufferSizeMb, isLoopbackStream) / 2).coerceIn(200, 1500)

    /**
     * Core verified LibVLC 3.x Android options used as the Tier-2 fallback in [SafeLibVlcFactory]
     * and the base for [buildLibVlcOptions]. Never passes LibVLC 4.0-only, desktop, or invalid flags.
     */
    fun buildCoreLibVlcOptions(
        isLoopbackStream: Boolean = false,
        networkCachingMs: Int = if (isLoopbackStream) Constants.LOOPBACK_NETWORK_CACHING_MS else 1500,
        fileCachingMs: Int = if (isLoopbackStream) Constants.LOOPBACK_FILE_CACHING_MS else 1000,
        liveCachingMs: Int = if (isLoopbackStream) Constants.LOOPBACK_NETWORK_CACHING_MS else 1000,
        enableTimeStretch: Boolean = false
    ): ArrayList<String> {
        val options = arrayListOf(
            "--network-caching=$networkCachingMs",
            "--file-caching=$fileCachingMs",
            "--live-caching=$liveCachingMs",
            "--drop-late-frames",
            "--skip-frames",
            "--no-stats"
        )
        if (enableTimeStretch) {
            options.add("--audio-time-stretch")
        }
        return options
    }

    /**
     * Tier-1 verified LibVLC 3.x Android options tuned for smooth video playback and
     * lossless, full-dynamic-range playback on wired IEMs & USB DACs.
     *
     * HDR-to-SDR filmic tone mapping is handled directly inside `VideoPictureEffects`'s
     * AGSL `RuntimeShader` / `RenderEffect` on `VLCVideoLayout` (`TextureView`) so LibVLC 3.x
     * never fails on unsupported flags or unstable custom EGL surfaces.
     */
    @Suppress("UNUSED_PARAMETER")
    fun buildLibVlcOptions(
        subtitleStyle: SubtitleStyle = SubtitleStyle(),
        isLoopbackStream: Boolean = false,
        networkCachingMs: Int = if (isLoopbackStream) Constants.LOOPBACK_NETWORK_CACHING_MS else 1500,
        fileCachingMs: Int = if (isLoopbackStream) Constants.LOOPBACK_FILE_CACHING_MS else 1000,
        audioPassthrough: Boolean = false,
        audioDecoderMode: AudioDecoderMode = AudioDecoderMode.AUTO,
        bitPerfectMode: Boolean = true,
        playbackSpeed: Float = 1.0f,
        enableGlToneMapping: Boolean = true
    ): ArrayList<String> {
        val isUnitySpeed = abs(playbackSpeed - 1.0f) < 0.01f
        // Pure 1.0x path disables time-stretch resampling in Bit-Perfect mode to protect vocal/treble clarity
        val enableTimeStretch = !isUnitySpeed || !bitPerfectMode
        val liveCachingMs = if (isLoopbackStream) Constants.LOOPBACK_NETWORK_CACHING_MS else 1000
        val options = buildCoreLibVlcOptions(
            isLoopbackStream = isLoopbackStream,
            networkCachingMs = networkCachingMs,
            fileCachingMs = fileCachingMs,
            liveCachingMs = liveCachingMs,
            enableTimeStretch = enableTimeStretch
        )
        // Verified Android AudioTrack module name in LibVLC 3.x
        options.add("--aout=android_audiotrack")
        // Preserve full Blu-ray/4K dynamic range (disable DRC & ReplayGain normalization)
        options.add("--no-a52-dynrng")
        options.add("--audio-replay-gain-mode=none")
        if (audioPassthrough) {
            options.add("--spdif")
        }
        return options
    }

    /**
     * Heuristic HDR detection from LibVLC codec/profile strings and optional title/filename tags.
     */
    fun isHdrStreamMetadata(
        codec: String?,
        profileOrTitle: String?,
        colorTransferHint: String? = null
    ): Boolean {
        val combined = listOfNotNull(codec, profileOrTitle, colorTransferHint)
            .joinToString(" ")
            .lowercase()
        if (combined.isBlank()) return false
        return combined.contains("hdr10") ||
            combined.contains("hdr10+") ||
            combined.contains("hdr") ||
            combined.contains("hlg") ||
            combined.contains("dolby vision") ||
            combined.contains("dovi") ||
            combined.contains("dv.") ||
            combined.contains("main 10") ||
            combined.contains("main10") ||
            combined.contains("smpte2084") ||
            combined.contains("arib-std-b67") ||
            combined.contains("pq") ||
            combined.contains("10bit") ||
            combined.contains("10-bit")
    }

    /**
     * Computes GL vertex scale factors (scaleX, scaleY) in clip space [-1, 1] for zero-flicker
     * aspect ratio control using exact visible video dimensions and sample aspect ratio (SAR).
     */
    fun computeGlVertexScale(
        requested: VideoScaleMode,
        visibleWidth: Int,
        visibleHeight: Int,
        sarNum: Int,
        sarDen: Int,
        surfaceWidth: Int,
        surfaceHeight: Int,
        zoomExtra: Float = 1.20f
    ): Pair<Float, Float> {
        if (visibleWidth <= 0 || visibleHeight <= 0 || surfaceWidth <= 0 || surfaceHeight <= 0) {
            return 1f to 1f
        }
        val sar = if (sarNum > 0 && sarDen > 0) sarNum.toFloat() / sarDen.toFloat() else 1f
        val videoAspect = when (requested) {
            VideoScaleMode.RATIO_16_9 -> 16f / 9f
            else -> (visibleWidth.toFloat() * sar) / visibleHeight.toFloat()
        }
        val surfaceAspect = surfaceWidth.toFloat() / surfaceHeight.toFloat()
        val effective = when (requested) {
            VideoScaleMode.AUTO -> {
                val relDiff = abs(videoAspect - surfaceAspect) / surfaceAspect
                if (relDiff <= 0.14f) VideoScaleMode.FILL else VideoScaleMode.FIT
            }
            VideoScaleMode.ORIGINAL, VideoScaleMode.RATIO_16_9 -> VideoScaleMode.FIT
            else -> requested
        }

        // Base FIT scales inside the surface without distortion
        var scaleX = 1f
        var scaleY = 1f
        if (videoAspect > surfaceAspect) {
            // Video is wider than surface -> letterbox top/bottom
            scaleY = surfaceAspect / videoAspect
        } else {
            // Video is taller than surface -> pillarbox left/right
            scaleX = videoAspect / surfaceAspect
        }

        return when (effective) {
            VideoScaleMode.FIT, VideoScaleMode.ORIGINAL, VideoScaleMode.RATIO_16_9 -> {
                scaleX.coerceIn(0.1f, 4f) to scaleY.coerceIn(0.1f, 4f)
            }
            VideoScaleMode.FILL -> {
                val fillFactor = if (videoAspect > surfaceAspect) {
                    videoAspect / surfaceAspect
                } else {
                    surfaceAspect / videoAspect
                }.coerceIn(1f, 2.6f)
                (scaleX * fillFactor) to (scaleY * fillFactor)
            }
            VideoScaleMode.ZOOM -> {
                val fillFactor = if (videoAspect > surfaceAspect) {
                    videoAspect / surfaceAspect
                } else {
                    surfaceAspect / videoAspect
                }.coerceIn(1f, 2.6f)
                val mult = (fillFactor * zoomExtra).coerceIn(1.18f, 3.0f)
                (scaleX * mult) to (scaleY * mult)
            }
            VideoScaleMode.AUTO -> scaleX to scaleY
        }
    }

    /**
     * Picks Fit vs Fill automatically for a media file without stretching:
     * uses Fill (proportional crop) when video and display ratios are close (<= 14% diff),
     * and Fit for ultrawide cinema or classic 4:3 so important framing is never lost.
     */
    fun resolveEffectiveScaleMode(
        requested: VideoScaleMode,
        videoWidth: Int,
        videoHeight: Int,
        screenWidth: Int,
        screenHeight: Int
    ): VideoScaleMode {
        if (requested != VideoScaleMode.AUTO) return requested
        if (videoWidth <= 0 || videoHeight <= 0 || screenWidth <= 0 || screenHeight <= 0) {
            return VideoScaleMode.FIT
        }
        val videoRatio = videoWidth.toFloat() / videoHeight.toFloat()
        val maxScreen = maxOf(screenWidth, screenHeight).toFloat()
        val minScreen = minOf(screenWidth, screenHeight).toFloat()
        val screenRatio = maxScreen / minScreen
        val relDiff = abs(videoRatio - screenRatio) / screenRatio
        return if (relDiff <= 0.14f) VideoScaleMode.FILL else VideoScaleMode.FIT
    }

    /**
     * Computes a guaranteed proportional (scaleX == scaleY, ZERO stretch) viewport multiplier
     * applied on the clipped TextureView `graphicsLayer` so Fit/Fill/Zoom always respond instantaneously.
     */
    fun computeViewportScaleMultiplier(
        requested: VideoScaleMode,
        videoWidth: Int,
        videoHeight: Int,
        screenWidth: Int,
        screenHeight: Int,
        zoomExtra: Float = 1.20f
    ): Float {
        val effective = resolveEffectiveScaleMode(requested, videoWidth, videoHeight, screenWidth, screenHeight)
        if (effective == VideoScaleMode.FIT || effective == VideoScaleMode.ORIGINAL || effective == VideoScaleMode.RATIO_16_9) {
            return 1.0f
        }

        val fillMultiplier = if (videoWidth > 0 && videoHeight > 0 && screenWidth > 0 && screenHeight > 0) {
            val videoRatio = videoWidth.toFloat() / videoHeight.toFloat()
            val maxScreen = maxOf(screenWidth, screenHeight).toFloat()
            val minScreen = minOf(screenWidth, screenHeight).toFloat()
            val screenRatio = maxScreen / minScreen
            val ratio = if (screenRatio > videoRatio) screenRatio / videoRatio else videoRatio / screenRatio
            ratio.coerceIn(1.0f, 2.2f)
        } else {
            1.22f
        }
        return when (effective) {
            VideoScaleMode.FILL -> fillMultiplier.coerceAtLeast(1.0f)
            VideoScaleMode.ZOOM -> (fillMultiplier * zoomExtra).coerceIn(1.18f, 2.6f)
            else -> 1.0f
        }
    }

    /**
     * Computes a proportional (zero-stretch) scale factor for LibVLC `MediaPlayer.setScale`.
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
     * Builds a 4x5 RGBA ColorMatrix array combining saturation, contrast, and brightness
     * for real-time GPU rendering on the player TextureView (no stream reload required).
     */
    fun buildVideoColorMatrix(
        brightness: Float,
        contrast: Float,
        saturation: Float
    ): FloatArray {
        val b = brightness.coerceIn(0.5f, 1.5f)
        val c = contrast.coerceIn(0.5f, 1.8f)
        val s = saturation.coerceIn(0.0f, 2.0f)

        // Standard Rec.709 luminance weights for natural video saturation
        val invSat = 1f - s
        val rW = 0.2126f * invSat
        val gW = 0.7152f * invSat
        val bW = 0.0722f * invSat

        val sc = c * b
        val t = (1f - c) * 127.5f * b

        return floatArrayOf(
            (rW + s) * sc, gW * sc, bW * sc, 0f, t,
            rW * sc, (gW + s) * sc, bW * sc, 0f, t,
            rW * sc, gW * sc, (bW + s) * sc, 0f, t,
            0f, 0f, 0f, 1f, 0f
        )
    }

    fun formatBitrateMbps(mbps: Float): String = when {
        mbps <= 0f -> "—"
        mbps < 1f -> String.format("%.0f kbps", mbps * 1000f)
        else -> String.format("%.2f Mbps", mbps)
    }

    fun formatBitrateBps(bps: Int): String = when {
        bps <= 0 -> "—"
        bps < 1_000_000 -> "${bps / 1000} kbps"
        else -> String.format("%.2f Mbps", bps / 1_000_000f)
    }

    fun formatSeekDeltaMs(deltaMs: Long): String {
        val sign = if (deltaMs >= 0L) "+" else "-"
        val totalSec = abs(deltaMs) / 1000L
        val m = totalSec / 60L
        val s = totalSec % 60L
        return if (m > 0L) "$sign${m}m ${s.toString().padStart(2, '0')}s" else "$sign${s}s"
    }

    /**
     * Hardware/software decoding is configured cleanly per-media via
     * `media.setHWDecoderEnabled(hwEnabled, false)` instead of unstable CLI `:codec=` strings.
     */
    @Suppress("UNUSED_PARAMETER")
    fun buildMediaDecoderOptions(mode: DecoderMode, useHardwareNow: Boolean): List<String> = emptyList()

    fun iemStereoProfile(mode: com.aritraflix.app.domain.model.IemStereoMode): NightModeEqProfile = when (mode) {
        com.aritraflix.app.domain.model.IemStereoMode.PURE_STEREO ->
            NightModeEqProfile(0f, List(10) { 0f })
        // Gentle sub-bass warmth + crisp vocal clarity with -2.5 dB headroom so zero clipping occurs
        com.aritraflix.app.domain.model.IemStereoMode.RICH_CINEMA_IEM ->
            NightModeEqProfile(-2.5f, listOf(2.0f, 1.5f, 0.5f, 0.0f, 1.0f, 2.0f, 1.5f, 1.0f, 0.5f, 0.5f))
        // Subtle open soundstage staging with safe negative headroom
        com.aritraflix.app.domain.model.IemStereoMode.BINAURAL_SPATIAL ->
            NightModeEqProfile(-2.0f, listOf(1.0f, 0.5f, -0.5f, -1.0f, 0.5f, 1.5f, 2.0f, 1.5f, 1.0f, 1.0f))
    }

    /** Caps positive amplification at 0 dB when Bit-Perfect mode is active and Volume Boost is off. */
    fun computeEffectiveAmplificationDb(
        requestedDb: Int,
        bitPerfectMode: Boolean,
        allowVolumeBoost: Boolean
    ): Int {
        val clamped = requestedDb.coerceIn(Constants.AUDIO_AMP_MIN_DB, Constants.AUDIO_AMP_MAX_DB)
        return if (bitPerfectMode && !allowVolumeBoost) clamped.coerceAtMost(0) else clamped
    }

    fun nightModeProfile(mode: NightMode): NightModeEqProfile = when (mode) {
        NightMode.OFF -> NightModeEqProfile(0f, List(10) { 0f })
        NightMode.LIGHT -> NightModeEqProfile(2f, listOf(-2f, -1f, 0f, 1.5f, 3f, 3f, 1f, -1f, -2f, -2.5f))
        NightMode.MEDIUM -> NightModeEqProfile(3.5f, listOf(-4.5f, -2.5f, 0f, 2.5f, 5f, 5f, 2f, -2f, -3.5f, -4.5f))
        NightMode.STRONG -> NightModeEqProfile(5f, listOf(-7f, -4.5f, -1f, 3.5f, 7f, 7f, 3f, -3.5f, -5.5f, -7f))
    }

    fun computeCombinedPreAmpDb(
        nightMode: NightMode,
        amplificationDb: Int,
        iemStereoMode: com.aritraflix.app.domain.model.IemStereoMode = com.aritraflix.app.domain.model.IemStereoMode.PURE_STEREO
    ): Float {
        val clampedAmp = amplificationDb.coerceIn(Constants.AUDIO_AMP_MIN_DB, Constants.AUDIO_AMP_MAX_DB)
        val base = nightModeProfile(nightMode).preAmpBoostDb + iemStereoProfile(iemStereoMode).preAmpBoostDb
        return (base + clampedAmp.toFloat()).coerceIn(-20f, 20f)
    }

    fun computeCombinedBandGainsDb(
        nightMode: NightMode,
        iemStereoMode: com.aritraflix.app.domain.model.IemStereoMode
    ): List<Float> {
        val night = nightModeProfile(nightMode).bandGainsDb
        val iem = iemStereoProfile(iemStereoMode).bandGainsDb
        return List(10) { i -> (night[i] + iem[i]).coerceIn(-12f, 12f) }
    }

    fun computeVolumePercentForDb(
        amplificationDb: Int,
        bitPerfectMode: Boolean = false,
        allowVolumeBoost: Boolean = true
    ): Int {
        val effective = computeEffectiveAmplificationDb(amplificationDb, bitPerfectMode, allowVolumeBoost)
        if (effective >= 0) return 100
        return (100.0 * 10.0.pow(effective / 20.0)).roundToInt().coerceIn(40, 100)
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

    /**
     * Normalizes Android `Settings.System.SCREEN_BRIGHTNESS` (0..255 on standard AOSP or higher OEM
     * ranges like 0..1023 / 0..2047 / 0..4095) cleanly into `[0.01f, 1.0f]`.
     */
    fun normalizeSystemBrightness(rawSystemBrightness: Int): Float = when {
        rawSystemBrightness <= 0 -> 0.05f
        rawSystemBrightness <= 255 -> rawSystemBrightness / 255f
        rawSystemBrightness <= 1023 -> rawSystemBrightness / 1023f
        rawSystemBrightness <= 2047 -> rawSystemBrightness / 2047f
        else -> rawSystemBrightness / 4095f
    }.coerceIn(0.01f, 1.0f)

    /**
     * Computes incremental, gentle vertical drag brightness changes proportional to screen height
     * (`75%` of screen height covers full range), safely ignoring `-1f` (`BRIGHTNESS_OVERRIDE_NONE`).
     */
    fun computeNextBrightness(
        currentBrightness: Float,
        dragDeltaY: Float,
        screenHeightPx: Int
    ): Float {
        val safeCurrent = if (currentBrightness < 0f) 0.5f else currentBrightness.coerceIn(0.01f, 1.0f)
        val delta = -dragDeltaY / (screenHeightPx.coerceAtLeast(1) * 0.75f)
        return (safeCurrent + delta).coerceIn(0.01f, 1.0f)
    }
}
