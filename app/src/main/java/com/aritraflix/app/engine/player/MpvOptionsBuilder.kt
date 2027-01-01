package com.aritraflix.app.engine.player

import com.aritraflix.app.core.Constants
import com.aritraflix.app.domain.model.AudioDecoderMode
import com.aritraflix.app.domain.model.DecoderMode
import com.aritraflix.app.domain.model.HdrHandlingMode
import com.aritraflix.app.domain.model.IemStereoMode
import com.aritraflix.app.domain.model.NightMode
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.domain.model.VideoScaleMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

data class NightModeEqProfile(
    val preAmpBoostDb: Float,
    /** Gains in dB for standard 10-band ISO frequencies: 60, 170, 310, 600, 1k, 3k, 6k, 12k, 14k, 16k Hz. */
    val bandGainsDb: List<Float>
)

data class VideoTrackSnapshot(
    val width: Int = 0,
    val height: Int = 0,
    val fps: Float = 0f,
    val codec: String = "—",
    val audioCodec: String = "—",
    val audioChannels: Int = 0,
    val audioSampleRate: Int = 0
)

/**
 * Pure-Kotlin builder & helper suite for `libmpv` (`mpv 0.40.0` + `vo=gpu`).
 *
 * Covers hardware/software decoding & device workarounds (AudioTrack avoiding broken libmpv 0.5.1
 * AAudio, safe `mediacodec-copy` avoiding AImageReader deadlocks), HDR tone-mapping, native
 * subtitle styling, proportional Fit/Fill/Zoom/16:9/Original scaling, HTTP header formatting,
 * Night Mode EQ / amplification math, track-list JSON parsing, and gradual brightness gestures.
 */
object MpvOptionsBuilder {

    private val trackJson = Json { ignoreUnknownKeys = true }

    fun isLoopbackUrl(url: String?): Boolean {
        val raw = url?.trim()?.lowercase() ?: return false
        return raw.startsWith("http://127.0.0.1") ||
            raw.startsWith("http://localhost") ||
            raw.startsWith("http://[::1]")
    }

    /**
     * Maps the user's MB buffer preset (`25`, `50`, `75`, `100`) to `(demuxerMaxBytesMb, demuxerMaxBackBytesMb)`.
     * Local torrent streams stay lean; remote streams get a deep RAM cache to ride out slow hosters.
     */
    fun resolveCacheSizeMb(bufferSizeMb: Int, isLoopbackStream: Boolean): Pair<Int, Int> {
        if (isLoopbackStream) {
            return when {
                bufferSizeMb <= 25 -> 12 to 6
                bufferSizeMb <= 50 -> 16 to 8
                bufferSizeMb <= 75 -> 24 to 12
                else -> 32 to 16
            }
        }
        return when {
            bufferSizeMb <= 25 -> 64 to 16
            bufferSizeMb <= 50 -> 128 to 32
            bufferSizeMb <= 75 -> 128 to 32
            else -> 160 to 32
        }
    }

    fun sanitizeAudioOutput(raw: String?): String {
        val clean = raw?.trim()?.lowercase().orEmpty()
        return if (clean.isEmpty() || clean.contains("aaudio")) "audiotrack,opensles" else clean
    }

    fun resolveAudioOutput(
        audioDecoderMode: AudioDecoderMode,
        manufacturer: String = ""
    ): String {
        // Never use aaudio on Android libmpv (upstream ao_aaudio bug freezes video on frame 1 or after seek).
        if (manufacturer.equals("samsung", ignoreCase = true) || audioDecoderMode == AudioDecoderMode.SYSTEM) {
            return "audiotrack"
        }
        val candidate = when (audioDecoderMode) {
            AudioDecoderMode.FFMPEG, AudioDecoderMode.AUTO -> "audiotrack,opensles"
            AudioDecoderMode.SYSTEM -> "audiotrack"
        }
        return sanitizeAudioOutput(candidate)
    }

    fun resolveHwdec(
        decoderMode: DecoderMode,
        manufacturer: String = "",
        model: String = ""
    ): String {
        if (decoderMode == DecoderMode.SOFTWARE) return "no"
        // Pixel 11 Tensor G6 zero-copy MediaCodec freezes when switching subtitles.
        val isPixel11 = manufacturer.equals("Google", ignoreCase = true) &&
            model.startsWith("Pixel 11", ignoreCase = true)
        if (isPixel11) return "mediacodec-copy"
        return when (decoderMode) {
            // Battery-saving zero-copy default: avoids copying every 1080p/4K frame through CPU RAM.
            // The 2.5s stall watchdog automatically drops to mediacodec-copy -> no if a stream stalls.
            DecoderMode.AUTO -> "mediacodec,mediacodec-copy"
            // Explicit compatibility mode (mediacodec-copy) for OEM drivers where zero-copy misbehaves.
            DecoderMode.HARDWARE -> "mediacodec-copy"
            DecoderMode.SOFTWARE -> "no"
        }
    }

    fun resolveHdrOptions(
        hdrMode: HdrHandlingMode,
        @Suppress("UNUSED_PARAMETER") displaySupportsHdr: Boolean
    ): Map<String, String> = when (hdrMode) {
        HdrHandlingMode.AUTO -> linkedMapOf(
            "tone-mapping" to "bt.2446a",
            "hdr-compute-peak" to "no",
            "gamut-mapping-mode" to "perceptual"
        )
        HdrHandlingMode.FILMIC_TONE_MAP -> linkedMapOf(
            "tone-mapping" to "hable",
            "hdr-compute-peak" to "no",
            "gamut-mapping-mode" to "perceptual"
        )
        HdrHandlingMode.NATIVE_HDR_PASSTHROUGH -> linkedMapOf(
            "tone-mapping" to "clip",
            "hdr-compute-peak" to "no",
            "gamut-mapping-mode" to "clip"
        )
    }

    fun resolveSubtitleStyleProperties(style: SubtitleStyle): Map<String, String> {
        val fontSize = (style.fontSizeSp.coerceIn(12, 36) * 2.25f).roundToInt().coerceIn(28, 84)
        val normalizedColor = normalizeMpvColorHex(style.fontColorHex)
        val backColor = if (!style.showBackground) {
            "#00000000"
        } else {
            val alphaByte = (style.backgroundAlpha.coerceIn(0f, 0.85f) * 255f).roundToInt().coerceIn(0, 255)
            String.format("#%02X000000", alphaByte)
        }
        return linkedMapOf(
            "sub-font" to style.fontFamily.mpvFont,
            "sub-font-size" to fontSize.toString(),
            "sub-color" to normalizedColor,
            "sub-bold" to if (style.isBold) "yes" else "no",
            "sub-border-size" to style.outlineThickness.coerceIn(0, 4).toString(),
            "sub-border-color" to "#FF000000",
            "sub-shadow-offset" to "0",
            "sub-back-color" to backColor,
            "sub-margin-y" to style.verticalOffsetPx.coerceIn(0, 260).toString()
        )
    }

    fun normalizeMpvColorHex(hex: String): String {
        val clean = hex.trim().removePrefix("#").uppercase()
        return when {
            clean.length == 6 && clean.all { it in '0'..'9' || it in 'A'..'F' } -> "#FF$clean"
            clean.length == 8 && clean.all { it in '0'..'9' || it in 'A'..'F' } -> "#$clean"
            else -> "#FFFFFFFF"
        }
    }

    /**
     * Enables `mpv`'s ultra-light single-pass GLES renderer (`gpu-dumb-mode=yes`) whenever `vo=gpu`
     * has no active GLSL shader effect, neutral picture sliders, and SDR content — avoiding
     * expensive intermediate FBO render targets and multi-pass tone-mapping shaders.
     */
    fun resolveGpuDumbMode(
        videoOutput: String,
        effectActive: Boolean,
        isHdrContent: Boolean,
        pictureIsNeutral: Boolean
    ): String {
        if (videoOutput != "gpu") return "no"
        return if (!effectActive && !isHdrContent && pictureIsNeutral) "yes" else "no"
    }

    /**
     * Picks the lowest-power `mpv` video output automatically (matching VLC/Netflix hardware plane):
     * - Returns `"mediacodec_embed"` (zero OpenGL ES, zero GPU shading, dedicated DPU/HWC layer!)
     *   whenever hardware zero-copy is active and no FX shaders, picture sliders, embedded mpv
     *   subtitles, or ZOOM/16:9 overrides need `vo=gpu`.
     * - Falls back seamlessly to `"gpu"` (or `"gpu-next"` if opted in) whenever any feature needs
     *   OpenGL ES or if `mediacodec_embed` failed on the current stream / device (e.g., Pixel 11).
     */
    fun resolveSmartVideoOutput(
        decoderMode: DecoderMode,
        experimentalGpuNext: Boolean,
        effectActive: Boolean,
        pictureIsNeutralSliders: Boolean,
        needsEmbeddedSubtitles: Boolean,
        videoScaleMode: VideoScaleMode,
        embedFailed: Boolean,
        fellBackToSoftware: Boolean,
        manufacturer: String = "",
        model: String = ""
    ): String {
        if (experimentalGpuNext) return "gpu-next"
        val isPixel11 = manufacturer.equals("Google", ignoreCase = true) &&
            model.startsWith("Pixel 11", ignoreCase = true)
        val canUseDirectHw = decoderMode == DecoderMode.AUTO &&
            !isPixel11 &&
            !embedFailed &&
            !fellBackToSoftware &&
            !effectActive &&
            pictureIsNeutralSliders &&
            !needsEmbeddedSubtitles &&
            videoScaleMode != VideoScaleMode.ZOOM &&
            videoScaleMode != VideoScaleMode.RATIO_16_9
        return if (canUseDirectHw) "mediacodec_embed" else "gpu"
    }

    fun buildInitialOptions(
        subtitleStyle: SubtitleStyle,
        isLoopbackStream: Boolean = false,
        bufferSizeMb: Int = 50,
        decoderMode: DecoderMode = DecoderMode.AUTO,
        audioPassthrough: Boolean = false,
        audioDecoderMode: AudioDecoderMode = AudioDecoderMode.AUTO,
        preferredAudioLanguage: String = "auto",
        preferredSubtitleLanguage: String = "en",
        hdrMode: HdrHandlingMode = HdrHandlingMode.AUTO,
        displaySupportsHdr: Boolean = false,
        bitPerfectMode: Boolean = true,
        experimentalGpuNext: Boolean = false,
        videoOutputOverride: String? = null,
        gpuDumbMode: Boolean = true,
        manufacturer: String = "",
        model: String = "",
        @Suppress("UNUSED_PARAMETER") displayRefreshRate: Float = 0f
    ): Map<String, String> {
        val (maxBytesMb, maxBackBytesMb) = resolveCacheSizeMb(bufferSizeMb, isLoopbackStream)
        val vo = when (videoOutputOverride) {
            "mediacodec_embed", "gpu-next", "gpu" -> videoOutputOverride
            else -> if (experimentalGpuNext) "gpu-next" else "gpu"
        }
        val hwdec = if (vo == "mediacodec_embed") {
            "mediacodec"
        } else {
            resolveHwdec(decoderMode, manufacturer, model)
        }
        val opts = linkedMapOf(
            "scale" to "bilinear",
            "dscale" to "bilinear",
            "cscale" to "bilinear",
            "dither" to "no",
            "deband" to "no",
            "interpolation" to "no",
            "correct-downscaling" to "no",
            "linear-downscaling" to "no",
            "sigmoid-upscaling" to "no",
            "opengl-pbo" to "no",
            "gpu-shader-cache" to "yes",
            "framedrop" to "vo",
            "vo" to vo,
            "gpu-context" to "android",
            "opengl-es" to "yes",
            "gpu-dumb-mode" to if (vo == "gpu" && gpuDumbMode) "yes" else "no",
            "target-contrast" to "inf",
            "video-timing-offset" to "0.05",
            "ao" to resolveAudioOutput(audioDecoderMode, manufacturer),
            "audio-buffer" to "0.5",
            "hwdec" to hwdec,
            "hwdec-codecs" to "h264,hevc,mpeg4,mpeg2video,vp8,vp9,av1",
            "hwdec-extra-frames" to "6",
            "vd-lavc-dr" to "yes",
            "vd-lavc-fast" to "yes",
            "vd-lavc-threads" to "4",
            "ad-lavc-threads" to "2",
            "ad-lavc-downmix" to "yes",
            "msg-level" to "all=warn",
            "osd-level" to "0",
            "osc" to "no",
            "load-scripts" to "no",
            "sub-auto" to "no",
            "sub-ass-force-margins" to "no",
            "sub-ass-vsfilter-aspect-compat" to "no",
            "audio-file-auto" to "no",
            "tls-verify" to "no",
            "cache" to "yes",
            "cache-on-disk" to "no",
            "cache-secs" to "60",
            "cache-pause" to "yes",
            "cache-pause-initial" to "yes",
            "cache-pause-wait" to "4",
            "demuxer-max-bytes" to "${maxBytesMb}MiB",
            "demuxer-max-back-bytes" to "${maxBackBytesMb}MiB",
            "demuxer-readahead-secs" to "60",
            "demuxer-thread" to "yes",
            "network-timeout" to "20",
            // [..] quotes the comma; unquoted, mpv rejects the entire key/value list.
            "stream-lavf-o" to "reconnect=1,reconnect_streamed=1,reconnect_on_network_error=1,reconnect_on_http_error=[4xx,5xx],reconnect_delay_max=3,rw_timeout=15000000,multiple_requests=1",
            "hr-seek" to "default",
            "hr-seek-framedrop" to "yes",
            "initial-audio-sync" to "yes",
            "force-window" to "yes",
            "idle" to "yes",
            "video-sync" to "audio",
            "keep-open" to "no",
            "save-position-on-quit" to "no",
            "ytdl" to "no",
            "audio-set-media-role" to "yes",
            "volume-max" to "200",
            "ad-lavc-ac3drc" to "0",
            "replaygain" to "no",
            "audio-normalize-downmix" to "no",
            "audio-resample-filter-size" to "8",
            "audio-pitch-correction" to if (bitPerfectMode) "no" else "yes",
            "sub-scale-with-window" to "yes",
            "sub-use-margins" to "no",
            "sub-shadow-offset" to "0",
            "sub-back-color" to "#00000000"
        )
        // Only apply audio-spdif when caller explicitly confirmed safe HDMI/external passthrough.
        opts["audio-spdif"] = if (audioPassthrough) "ac3,eac3,dts,dts-hd,truehd" else ""
        val cleanAudio = preferredAudioLanguage.trim().lowercase()
        if (cleanAudio.isNotBlank() && cleanAudio != "auto") {
            opts["alang"] = cleanAudio
        }
        val cleanSub = preferredSubtitleLanguage.trim().lowercase()
        if (cleanSub.isNotBlank() && cleanSub != "auto" && cleanSub != "off") {
            opts["slang"] = cleanSub
        }
        opts.putAll(resolveHdrOptions(hdrMode, displaySupportsHdr))
        opts.putAll(resolveSubtitleStyleProperties(subtitleStyle))
        return opts
    }

    private val hdrWordRegex = Regex("""\b(hdr10\+|hdr10|hdr|hlg|dovi|dv|pq|smpte2084|st2084|arib-std-b67)\b""")

    /**
     * Strict HDR detection from codec/profile/title tags (ignores SDR 10-bit / x265 Main10 files
     * so we don't falsely force OLED HDR brightness boost or disable `gpu-dumb-mode`).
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
        return combined.contains("dolby vision") ||
            combined.contains("hdr10") ||
            hdrWordRegex.containsMatchIn(combined)
    }

    fun isHdrMpvTransfer(
        primaries: String?,
        gamma: String?,
        sigPeak: Double?
    ): Boolean {
        val g = gamma?.trim()?.lowercase().orEmpty()
        val p = primaries?.trim()?.lowercase().orEmpty()
        if (g == "pq" || g == "hlg" || g == "st2084" || g == "arib-std-b67") return true
        if (p.contains("2020")) return true
        if ((sigPeak ?: 0.0) > 1.2) return true
        return false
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

    fun resolveScaleProperties(
        requested: VideoScaleMode,
        videoWidth: Int,
        videoHeight: Int,
        surfaceWidth: Int,
        surfaceHeight: Int
    ): Pair<VideoScaleMode, Map<String, String>> {
        val effective = resolveEffectiveScaleMode(
            requested = requested,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            screenWidth = surfaceWidth,
            screenHeight = surfaceHeight
        )
        val props = when (effective) {
            VideoScaleMode.FIT, VideoScaleMode.ORIGINAL, VideoScaleMode.AUTO -> linkedMapOf(
                "panscan" to "0.0",
                "video-zoom" to "0.0",
                "video-aspect-override" to "-1",
                "keepaspect" to "yes"
            )
            VideoScaleMode.FILL -> linkedMapOf(
                "panscan" to "1.0",
                "video-zoom" to "0.0",
                "video-aspect-override" to "-1",
                "keepaspect" to "yes"
            )
            VideoScaleMode.ZOOM -> linkedMapOf(
                "panscan" to "1.0",
                "video-zoom" to "0.26",
                "video-aspect-override" to "-1",
                "keepaspect" to "yes"
            )
            VideoScaleMode.RATIO_16_9 -> linkedMapOf(
                "panscan" to "0.0",
                "video-zoom" to "0.0",
                "video-aspect-override" to "16:9",
                "keepaspect" to "yes"
            )
        }
        return effective to props
    }

    fun formatAspectToastLabel(requested: VideoScaleMode, effective: VideoScaleMode): String = when (requested) {
        VideoScaleMode.AUTO -> {
            val effLabel = if (effective == VideoScaleMode.FILL) "Fill Screen" else "Fit to Screen"
            "Auto ($effLabel)"
        }
        VideoScaleMode.FIT -> "Fit to Screen"
        VideoScaleMode.FILL -> "Fill Screen"
        VideoScaleMode.ZOOM -> "Zoom"
        VideoScaleMode.RATIO_16_9 -> "16:9"
        VideoScaleMode.ORIGINAL -> "Original"
    }

    /**
     * Splits HTTP headers cleanly into `(userAgent, referrer, httpHeaderFields)` while stripping
     * CR/LF characters to prevent header injection.
     */
    fun formatHttpHeaderFields(headers: Map<String, String>): Triple<String?, String?, String?> {
        var userAgent: String? = null
        var referrer: String? = null
        val extras = mutableListOf<String>()
        headers.forEach { (rawKey, rawValue) ->
            val key = rawKey.replace("\r", "").replace("\n", "").trim()
            val value = rawValue.replace("\r", "").replace("\n", "").trim()
            if (key.isEmpty() || value.isEmpty()) return@forEach
            when (key.lowercase()) {
                "user-agent" -> userAgent = value
                "referer", "referrer" -> referrer = value
                // mpv splits this list on commas unless they are escaped.
                else -> extras.add("$key: $value".replace(",", "\\,"))
            }
        }
        val fields = if (extras.isEmpty()) null else extras.joinToString(",")
        return Triple(userAgent, referrer, fields)
    }

    /**
     * Maps AritraFlix picture sliders to mpv integer properties:
     * - brightness `0.5..1.5` -> `-50..50`
     * - contrast `0.5..1.8` -> `-50..80`
     * - saturation `0.0..2.0` -> `-100..100`
     */
    fun mapPictureSlidersToMpv(
        brightness: Float,
        contrast: Float,
        saturation: Float
    ): Triple<Int, Int, Int> {
        val b = ((brightness.coerceIn(0.5f, 1.5f) - 1.0f) * 100f).roundToInt().coerceIn(-50, 50)
        val c = ((contrast.coerceIn(0.5f, 1.8f) - 1.0f) * 100f).roundToInt().coerceIn(-50, 80)
        val s = ((saturation.coerceIn(0.0f, 2.0f) - 1.0f) * 100f).roundToInt().coerceIn(-100, 100)
        return Triple(b, c, s)
    }

    fun parseTrackListJson(
        trackListJson: String
    ): Triple<List<TrackOption>, List<TrackOption>, VideoTrackSnapshot> {
        if (trackListJson.isBlank()) {
            return Triple(
                emptyList(),
                listOf(TrackOption(id = -1, name = "Disable", isSelected = true)),
                VideoTrackSnapshot()
            )
        }
        val audioTracks = mutableListOf<TrackOption>()
        val subtitleTracks = mutableListOf<TrackOption>()
        var snapshot = VideoTrackSnapshot()
        var anySubSelected = false

        runCatching {
            val array = trackJson.parseToJsonElement(trackListJson).jsonArray
            for (elem in array) {
                val obj = elem.jsonObject
                val type = obj["type"]?.jsonPrimitive?.content ?: continue
                val id = obj["id"]?.jsonPrimitive?.intOrNull ?: continue
                val selected = obj["selected"]?.jsonPrimitive?.booleanOrNull == true
                val title = obj["title"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                val lang = obj["lang"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                val codec = obj["codec"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                val isExternal = obj["external"]?.jsonPrimitive?.booleanOrNull == true
                val label = buildString {
                    if (title != null) append(title)
                    else if (lang != null) append(lang.uppercase())
                    else append(if (type == "audio") "Audio $id" else "Subtitle $id")
                    if (lang != null && title != null && !title.contains(lang, ignoreCase = true)) {
                        append(" [$lang]")
                    }
                    if (isExternal) append(" (ext)")
                    if (codec != null && type == "audio") append(" · ${codec.uppercase()}")
                }
                when (type) {
                    "audio" -> {
                        audioTracks.add(TrackOption(id = id, name = label, isSelected = selected))
                        if (selected) {
                            snapshot = snapshot.copy(
                                audioCodec = codec?.uppercase() ?: snapshot.audioCodec,
                                audioChannels = obj["demux-channel-count"]?.jsonPrimitive?.intOrNull ?: snapshot.audioChannels,
                                audioSampleRate = obj["demux-samplerate"]?.jsonPrimitive?.intOrNull ?: snapshot.audioSampleRate
                            )
                        }
                    }
                    "sub" -> {
                        if (selected) anySubSelected = true
                        subtitleTracks.add(TrackOption(id = id, name = label, isSelected = selected))
                    }
                    "video" -> {
                        if (selected) {
                            snapshot = snapshot.copy(
                                width = obj["demux-w"]?.jsonPrimitive?.intOrNull ?: snapshot.width,
                                height = obj["demux-h"]?.jsonPrimitive?.intOrNull ?: snapshot.height,
                                fps = obj["demux-fps"]?.jsonPrimitive?.doubleOrNull?.toFloat() ?: snapshot.fps,
                                codec = codec?.uppercase() ?: snapshot.codec
                            )
                        }
                    }
                }
            }
        }

        val subsWithDisable = buildList {
            add(TrackOption(id = -1, name = "Disable", isSelected = !anySubSelected))
            addAll(subtitleTracks)
        }
        return Triple(audioTracks, subsWithDisable, snapshot)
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

    fun iemStereoProfile(mode: IemStereoMode): NightModeEqProfile = when (mode) {
        IemStereoMode.PURE_STEREO ->
            NightModeEqProfile(0f, List(10) { 0f })
        // Gentle sub-bass warmth + crisp vocal clarity with -2.5 dB headroom so zero clipping occurs
        IemStereoMode.RICH_CINEMA_IEM ->
            NightModeEqProfile(-2.5f, listOf(2.0f, 1.5f, 0.5f, 0.0f, 1.0f, 2.0f, 1.5f, 1.0f, 0.5f, 0.5f))
        // Subtle open soundstage staging with safe negative headroom
        IemStereoMode.BINAURAL_SPATIAL ->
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
        iemStereoMode: IemStereoMode = IemStereoMode.PURE_STEREO
    ): Float {
        val clampedAmp = amplificationDb.coerceIn(Constants.AUDIO_AMP_MIN_DB, Constants.AUDIO_AMP_MAX_DB)
        val base = nightModeProfile(nightMode).preAmpBoostDb + iemStereoProfile(iemStereoMode).preAmpBoostDb
        return (base + clampedAmp.toFloat()).coerceIn(-20f, 20f)
    }

    fun computeCombinedBandGainsDb(
        nightMode: NightMode,
        iemStereoMode: IemStereoMode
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

    fun computeMpvVolumeForAmpDb(
        amplificationDb: Int,
        bitPerfectMode: Boolean = false,
        allowVolumeBoost: Boolean = true
    ): Int {
        val effective = computeEffectiveAmplificationDb(amplificationDb, bitPerfectMode, allowVolumeBoost)
        if (effective <= 0) return computeVolumePercentForDb(effective, bitPerfectMode, allowVolumeBoost)
        return (100.0 * 10.0.pow(effective / 20.0)).roundToInt().coerceIn(100, 200)
    }

    /**
     * Builds the real native `mpv` FFmpeg (`lavfi=[...]`) audio filter chain applied directly to
     * decoded PCM samples before output — works identically on USB-C DACs (e.g., Audiocular D07),
     * wired IEMs, Bluetooth, and speakers without relying on Android `AudioEffect` session IDs.
     *
     * Returns `""` (empty, zero-DSP pure bit-exact path) when `PURE_STEREO`, `NightMode.OFF`,
     * and `effectiveAmpDb <= 0`.
     */
    fun buildAudioFilterChain(
        nightMode: NightMode,
        iemStereoMode: IemStereoMode,
        effectiveAmpDb: Int
    ): String {
        val filters = mutableListOf<String>()

        when (iemStereoMode) {
            IemStereoMode.PURE_STEREO -> Unit
            // Audiophile IEM cinema curve: tight sub-bass punch, clean lower mids, crisp vocals & airy treble
            IemStereoMode.RICH_CINEMA_IEM -> {
                filters.add("equalizer=f=55:t=q:w=0.9:g=5.0")
                filters.add("equalizer=f=110:t=q:w=1.0:g=3.0")
                filters.add("equalizer=f=320:t=q:w=1.2:g=-1.2")
                filters.add("equalizer=f=2800:t=q:w=1.1:g=3.0")
                filters.add("equalizer=f=8500:t=q:w=1.0:g=2.5")
            }
            // Wide headphone/IEM movie staging with subtle sub-bass & vocal presence
            IemStereoMode.BINAURAL_SPATIAL -> {
                filters.add("extrastereo=m=1.45")
                filters.add("equalizer=f=65:t=q:w=0.9:g=2.5")
                filters.add("equalizer=f=3200:t=q:w=1.2:g=2.0")
            }
        }

        // Real Night Mode / Dialogue Enhancement: rumble cut + vocal band lift + smooth peak leveling
        when (nightMode) {
            NightMode.OFF -> Unit
            NightMode.LIGHT -> {
                filters.add("highpass=f=80")
                filters.add("equalizer=f=2400:t=q:w=1.0:g=4.0")
                filters.add("acompressor=threshold=-20dB:ratio=2.5:attack=15:release=180:makeup=2")
            }
            NightMode.MEDIUM -> {
                filters.add("highpass=f=100")
                filters.add("equalizer=f=2200:t=q:w=0.9:g=6.5")
                filters.add("equalizer=f=3800:t=q:w=1.2:g=3.0")
                filters.add("acompressor=threshold=-24dB:ratio=4.0:attack=10:release=160:makeup=3.5")
            }
            NightMode.STRONG -> {
                filters.add("highpass=f=120")
                filters.add("equalizer=f=1800:t=q:w=0.8:g=8.0")
                filters.add("equalizer=f=3500:t=q:w=1.1:g=4.5")
                filters.add("acompressor=threshold=-28dB:ratio=6.0:attack=8:release=140:makeup=5")
            }
        }

        // Brickwall soft limiter prevents digital clipping/crackling whenever EQ or boost > 100% is active
        if (filters.isNotEmpty() || effectiveAmpDb > 0) {
            filters.add("alimiter=limit=0.95:attack=5:release=50")
        }

        return if (filters.isEmpty()) "" else "lavfi=[${filters.joinToString(",")}]"
    }

    fun formatAudioDelaySeconds(delayMs: Long): String {
        val sec = delayMs / 1000.0
        return if (delayMs > 0L) String.format("+%.3fs", sec) else String.format("%.3fs", sec)
    }

    fun formatAmplificationDb(db: Int): String = if (db > 0) "+$db dB" else "$db dB"

    fun formatAmplificationWithPercent(db: Int, bitPerfectMode: Boolean, allowVolumeBoost: Boolean): String {
        val eff = computeEffectiveAmplificationDb(db, bitPerfectMode, allowVolumeBoost)
        val pct = computeMpvVolumeForAmpDb(eff, bitPerfectMode, allowVolumeBoost)
        return "${formatAmplificationDb(eff)} · $pct%"
    }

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
