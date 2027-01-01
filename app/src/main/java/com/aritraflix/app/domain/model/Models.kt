package com.aritraflix.app.domain.model

import kotlinx.serialization.Serializable

enum class MediaType(val apiValue: String, val displayLabel: String) {
    MOVIE("movie", "Movie"),
    SERIES("series", "Series");

    companion object {
        fun fromApi(raw: String): MediaType =
            if (raw.equals("series", true) || raw.equals("tv", true) || raw.equals("show", true)) SERIES else MOVIE
    }
}

enum class DecoderMode(val label: String, val description: String) {
    AUTO("HW (Zero-Copy / Cool)", "Recommended default — lowest battery & heat via direct MediaCodec surface (auto-falls back on stall)."),
    HARDWARE("HW (Copy / Compatible)", "Uses mediacodec-copy if zero-copy stalls or flickers on your device driver (uses more battery)."),
    SOFTWARE("SW (Software)", "Maximum compatibility for Hi10p and exotic streams (capped to 4 CPU threads).")
}

enum class StreamSelectionMode(val label: String, val description: String) {
    AUTO_BEST_SEED("Auto (Best Seed)", "Automatically picks the healthiest high-seed stream and plays immediately."),
    MANUAL("Manual", "Shows the stream picker sheet with resolution, tags, size, and seed count.")
}

enum class SubtitleFont(val label: String, val mpvFont: String) {
    DEFAULT("Default", "sans-serif"),
    SANS("Sans", "Roboto"),
    SERIF("Serif", "serif"),
    MONO("Mono", "monospace")
}

@Serializable
enum class CaptionEdgeStyle(val label: String, val shortLabel: String) {
    NONE("None", "None"),
    DROP_SHADOW("Soft Shadow", "Shadow"),
    CRISP_OUTLINE("Crisp Outline", "Outline"),
    SOFT_GLOW("Soft Glow", "Glow")
}

@Serializable
enum class CaptionBackgroundStyle(val label: String, val shortLabel: String) {
    NONE("Transparent", "None"),
    SOFT_PILL("Dark Pill", "Pill"),
    GLASS_PILL("Glass Pill", "Glass"),
    SOLID_BOX("Solid Box", "Box")
}

@Serializable
enum class CaptionAnimationStyle(val label: String, val shortLabel: String) {
    NONE("Off", "Off"),
    FADE("Soft Fade", "Fade"),
    SLIDE_UP("Slide Up", "Slide Up"),
    SCALE_POP("Soft Pop", "Pop"),
    OPTICAL_FOCUS("Cinema Focus", "Focus")
}

@Serializable
enum class CaptionVerticalPosition(val label: String) {
    BOTTOM("Bottom"),
    LOWER_THIRD("Lower"),
    TOP("Top")
}

@Serializable
enum class CaptionHorizontalAlign(val label: String) {
    START("Left"),
    CENTER("Center"),
    END("Right")
}

enum class SubtitlePreset(
    val label: String,
    val fontSizeSp: Int,
    val fontColorHex: String,
    val fontFamily: SubtitleFont,
    val isBold: Boolean,
    val edgeStyle: CaptionEdgeStyle,
    val backgroundStyle: CaptionBackgroundStyle,
    val backgroundOpacityPercent: Int,
    val animationStyle: CaptionAnimationStyle,
    val outlineThickness: Int
) {
    CINEMA(
        label = "Cinema",
        fontSizeSp = 18,
        fontColorHex = "#FFFFFF",
        fontFamily = SubtitleFont.SANS,
        isBold = true,
        edgeStyle = CaptionEdgeStyle.DROP_SHADOW,
        backgroundStyle = CaptionBackgroundStyle.NONE,
        backgroundOpacityPercent = 60,
        animationStyle = CaptionAnimationStyle.FADE,
        outlineThickness = 2
    ),
    NETFLIX(
        label = "Netflix",
        fontSizeSp = 20,
        fontColorHex = "#FFD54F",
        fontFamily = SubtitleFont.DEFAULT,
        isBold = true,
        edgeStyle = CaptionEdgeStyle.CRISP_OUTLINE,
        backgroundStyle = CaptionBackgroundStyle.NONE,
        backgroundOpacityPercent = 60,
        animationStyle = CaptionAnimationStyle.FADE,
        outlineThickness = 3
    ),
    APPLE_GLASS(
        label = "Glass",
        fontSizeSp = 18,
        fontColorHex = "#FFFFFF",
        fontFamily = SubtitleFont.SANS,
        isBold = false,
        edgeStyle = CaptionEdgeStyle.DROP_SHADOW,
        backgroundStyle = CaptionBackgroundStyle.GLASS_PILL,
        backgroundOpacityPercent = 58,
        animationStyle = CaptionAnimationStyle.SLIDE_UP,
        outlineThickness = 1
    ),
    ANIME_CRISP(
        label = "Anime",
        fontSizeSp = 20,
        fontColorHex = "#FFFFFF",
        fontFamily = SubtitleFont.SANS,
        isBold = true,
        edgeStyle = CaptionEdgeStyle.CRISP_OUTLINE,
        backgroundStyle = CaptionBackgroundStyle.NONE,
        backgroundOpacityPercent = 60,
        animationStyle = CaptionAnimationStyle.FADE,
        outlineThickness = 3
    ),
    HIGH_CONTRAST(
        label = "Contrast",
        fontSizeSp = 22,
        fontColorHex = "#FFD54F",
        fontFamily = SubtitleFont.SANS,
        isBold = true,
        edgeStyle = CaptionEdgeStyle.CRISP_OUTLINE,
        backgroundStyle = CaptionBackgroundStyle.SOLID_BOX,
        backgroundOpacityPercent = 88,
        animationStyle = CaptionAnimationStyle.NONE,
        outlineThickness = 3
    );

    fun applyPreservingPlacement(current: SubtitleStyle): SubtitleStyle = current.copy(
        fontSizeSp = fontSizeSp,
        fontColorHex = fontColorHex,
        fontFamily = fontFamily,
        isBold = isBold,
        edgeStyle = edgeStyle,
        backgroundStyle = backgroundStyle,
        backgroundOpacityPercent = backgroundOpacityPercent,
        animationStyle = animationStyle,
        outlineThickness = outlineThickness,
        showBackground = backgroundStyle != CaptionBackgroundStyle.NONE,
        backgroundAlpha = (backgroundOpacityPercent / 100f).coerceIn(0f, 0.85f),
        backgroundBlurDp = if (backgroundStyle == CaptionBackgroundStyle.GLASS_PILL) 12f else 0f,
        showBackgroundBorder = backgroundStyle == CaptionBackgroundStyle.GLASS_PILL
    )

    companion object {
        fun matching(style: SubtitleStyle): SubtitlePreset? = entries.firstOrNull {
            it.fontSizeSp == style.fontSizeSp &&
                it.fontColorHex.equals(style.fontColorHex, ignoreCase = true) &&
                it.fontFamily == style.fontFamily &&
                it.isBold == style.isBold &&
                it.edgeStyle == style.edgeStyle &&
                it.backgroundStyle == style.backgroundStyle &&
                (it.backgroundStyle == CaptionBackgroundStyle.NONE ||
                    it.backgroundOpacityPercent == style.backgroundOpacityPercent) &&
                it.animationStyle == style.animationStyle
        }
    }
}

@androidx.compose.runtime.Immutable
@Serializable
data class SubtitleStyle(
    val fontSizeSp: Int = 20,
    val fontColorHex: String = "#FFFFFF",
    val fontFamily: SubtitleFont = SubtitleFont.DEFAULT,
    val isBold: Boolean = false,
    val verticalOffsetPx: Int = 48,
    val horizontalOffsetDp: Int = 0,
    val outlineThickness: Int = 2,
    val delayMs: Long = 0L,
    val edgeStyle: CaptionEdgeStyle = CaptionEdgeStyle.CRISP_OUTLINE,
    val backgroundStyle: CaptionBackgroundStyle = CaptionBackgroundStyle.NONE,
    val backgroundOpacityPercent: Int = 0,
    val animationStyle: CaptionAnimationStyle = CaptionAnimationStyle.NONE,
    val verticalPosition: CaptionVerticalPosition = CaptionVerticalPosition.BOTTOM,
    val horizontalAlign: CaptionHorizontalAlign = CaptionHorizontalAlign.CENTER,
    val showBackgroundBorder: Boolean = false,
    val showBackground: Boolean = false,
    val backgroundBlurDp: Float = 0f,
    val backgroundAlpha: Float = 0.45f
) {
    val presetSummary: String
        get() = "${fontFamily.label} · ${fontSizeSp}sp · V${verticalOffsetPx} · H${horizontalOffsetDp}"

    val verticalOffsetDp: Int
        get() = verticalOffsetPx

    val fontColorArgb: Long
        get() {
            val clean = fontColorHex.trim().removePrefix("#")
            val parsed = clean.toLongOrNull(16) ?: return 0xFFFFFFFFL
            return when (clean.length) {
                6 -> 0xFF000000L or (parsed and 0xFFFFFFL)
                8 -> parsed and 0xFFFFFFFFL
                else -> 0xFFFFFFFFL
            }
        }
}

enum class AudioDecoderMode(val label: String, val shortLabel: String) {
    AUTO("Auto", "Auto"),
    SYSTEM("System", "System"),
    FFMPEG("FFmpeg (SW)", "FFmpeg")
}

data class PlaybackMediaInfo(
    val title: String = "",
    val sourceName: String = "",
    val containerOrFileName: String = "",
    val resolutionLabel: String = "—",
    val fpsLabel: String = "—",
    val videoCodec: String = "—",
    val videoBitrateLabel: String = "—",
    val audioCodec: String = "—",
    val audioChannelsLabel: String = "—",
    val audioSampleRateLabel: String = "—",
    val audioBitrateLabel: String = "—",
    val inputBitrateLabel: String = "—",
    val streamSizeLabel: String = "—",
    val decoderLabel: String = "—",
    val lostFrames: Int = 0,
    val isP2p: Boolean = false,
    val seeds: Int = 0,
    val peers: Int = 0,
    val downloadSpeedLabel: String = "—"
)

enum class TorrentProfile(val label: String, val description: String) {
    SOFT("Soft", "Lower memory & connections for older devices."),
    BALANCED("Balanced", "Recommended mix of speed and stability."),
    FAST("Fast", "Aggressive peer discovery and faster startup.")
}

enum class NightMode(val label: String) {
    OFF("Off"),
    LIGHT("Light"),
    MEDIUM("Medium"),
    STRONG("Strong")
}

enum class VideoScaleMode(val label: String, val description: String) {
    AUTO("Auto", "Smartly opens in Fit or Fill based on the video ratio without stretching."),
    FIT("Fit", "Shows the entire frame without cropping or stretching."),
    FILL("Fill", "Fills the screen proportionally without stretching."),
    ZOOM("Zoom", "Slightly zooms in proportionally to remove thin black bars."),
    RATIO_16_9("16:9", "Displays the video inside a 16:9 viewport without distortion."),
    ORIGINAL("Original", "Displays the video at its original aspect ratio.")
}

@Serializable
enum class HdrHandlingMode(val label: String, val description: String) {
    AUTO("Auto", "Native HDR when supported, filmic tone-mapping on SDR or shader effects."),
    FILMIC_TONE_MAP("Filmic Tone-Map (OLED Punch)", "Applies ACES filmic tone-mapping with deep OLED blacks."),
    NATIVE_HDR_PASSTHROUGH("Native HDR Passthrough", "Requests HDR window color mode and bypasses shader tone-mapping.")
}

enum class WatchProgressSource(val label: String, val description: String) {
    NUVIO_SYNC("Nuvio Sync", "Resume with progress stored locally & synced across sessions."),
    TRAKT("Trakt", "Resume with playback progress from Trakt."),
    SIMKL("Simkl", "Resume with playback progress from Simkl.")
}

@Serializable
enum class AppThemeMode(
    val displayName: String,
    val shortDescription: String,
    val previewBgHex: Long,
    val previewCardHex: Long,
    val previewAccentHex: Long,
    val previewBorderHex: Long
) {
    NETFLIX_CLASSIC(
        displayName = "Netflix Classic (1:1)",
        shortDescription = "True #000000 canvas, #E50914 red accents & sharp 4dp cinema layout",
        previewBgHex = 0xFF000000L,
        previewCardHex = 0xFF141414L,
        previewAccentHex = 0xFFE50914L,
        previewBorderHex = 0x26FFFFFFL
    ),
    MATERIAL_EXPRESSIVE(
        displayName = "Material 3 Expressive",
        shortDescription = "Bold crimson accents, organic pills & deep cinematic dark",
        previewBgHex = 0xFF0C0C0FL,
        previewCardHex = 0xFF16161FL,
        previewAccentHex = 0xFFE50914L,
        previewBorderHex = 0x1FFFFFFFL
    ),
    DYNAMIC_SCREEN(
        displayName = "Dynamic (Screen)",
        shortDescription = "Adapts smoothly to the active poster & backdrop colors",
        previewBgHex = 0xFF0B0E17L,
        previewCardHex = 0xFF151C2EL,
        previewAccentHex = 0xFF4C8DFFL,
        previewBorderHex = 0x266EA8FFL
    ),
    DYNAMIC_WALLPAPER(
        displayName = "Wallpaper (Material You)",
        shortDescription = "Matches your Android wallpaper dynamic dark palette",
        previewBgHex = 0xFF0E0D12L,
        previewCardHex = 0xFF1B1826L,
        previewAccentHex = 0xFFB892FFL,
        previewBorderHex = 0x26CFB8FFL
    ),
    IOS_GLASS(
        displayName = "iOS Glass",
        shortDescription = "Translucent liquid glass panels with crisp hairline borders",
        previewBgHex = 0xFF07090FL,
        previewCardHex = 0x66161C28L,
        previewAccentHex = 0xFFFF375FL,
        previewBorderHex = 0x38FFFFFFL
    ),
    FROSTED_GLASS(
        displayName = "Frosted Glass",
        shortDescription = "Deeper frosted translucent surfaces with soft background blur",
        previewBgHex = 0xFF090C12L,
        previewCardHex = 0x941B2230L,
        previewAccentHex = 0xFFE5394AL,
        previewBorderHex = 0x29FFFFFFL
    ),
    SOFT_BLUR(
        displayName = "Soft Blur",
        shortDescription = "Diffused ambient glows & gentle dark surfaces for night viewing",
        previewBgHex = 0xFF0A0B10L,
        previewCardHex = 0xDB151722L,
        previewAccentHex = 0xFFF05A6AL,
        previewBorderHex = 0x18FFFFFFL
    ),
    AMOLED_BLACK(
        displayName = "Pitch Black AMOLED",
        shortDescription = "True #000000 OLED black with crisp minimal borders",
        previewBgHex = 0xFF000000L,
        previewCardHex = 0xFF08080BL,
        previewAccentHex = 0xFFE50914L,
        previewBorderHex = 0x24FFFFFFL
    )
}

enum class VideoEffectCategory(val title: String) {
    PICTURE("Picture Enhancement"),
    ACCESSIBILITY("Accessibility & Utility"),
    CREATIVE("Creative / Fun"),
    CUSTOM("Custom Effects")
}

@androidx.compose.runtime.Immutable
@Serializable
data class CustomVideoEffect(
    val id: String,
    val name: String,
    val glslBody: String,
    val usesTime: Boolean = false
)

@Serializable
enum class VideoPicturePreset(
    val label: String,
    val description: String,
    val category: VideoEffectCategory = VideoEffectCategory.PICTURE,
    val isAccessibility: Boolean = false,
    val usesTime: Boolean = false
) {
    OFF("None", "Original untouched picture", VideoEffectCategory.PICTURE),
    CINEMA_HDR_PUNCH("Cinema HDR Punch", "Filmic OLED black toe, gentle roll-off & micro-CAS", VideoEffectCategory.PICTURE),
    ENHANCE_LOW("Enhance (low)", "Light CAS sharpening, smart vibrance & contrast", VideoEffectCategory.PICTURE),
    ENHANCE_MEDIUM("Enhance (medium)", "Balanced CAS clarity, richer color & contrast", VideoEffectCategory.PICTURE),
    ENHANCE_HIGH("Enhance (high)", "Strong CAS sharpening, vivid pop & filmic contrast", VideoEffectCategory.PICTURE),
    VIVID_COLORS("Vivid colors", "Skin-tone-safe vibrance & deep-black lift", VideoEffectCategory.PICTURE),
    MORE_CONTRAST("More contrast", "Smooth S-curve for deep OLED blacks & highlights", VideoEffectCategory.PICTURE),
    SHARPEN("Sharpen", "Pure 5-tap CAS detail sharpening", VideoEffectCategory.PICTURE),
    BRIGHTEN_DARK_SCENES("Brighten dark scenes", "Shadow-selective gamma lift for dim scenes", VideoEffectCategory.PICTURE),
    WARM_COLORS("Warm colors", "Eye-comfort night filter reducing harsh blue light", VideoEffectCategory.PICTURE),
    BLACK_AND_WHITE("Black and white", "High-contrast cinematic BT.709 monochrome", VideoEffectCategory.ACCESSIBILITY, isAccessibility = true),
    HORIZONTAL_MIRROR("Horizontal mirror", "Flips video horizontally (subtitles stay normal)", VideoEffectCategory.ACCESSIBILITY, isAccessibility = true),
    COLOR_BLIND_DEUTERANOPIA("Deuteranopia", "Red-green assist (green cone)", VideoEffectCategory.ACCESSIBILITY, isAccessibility = true),
    COLOR_BLIND_PROTANOPIA("Protanopia", "Red-green assist (red cone)", VideoEffectCategory.ACCESSIBILITY, isAccessibility = true),
    COLOR_BLIND_TRITANOPIA("Tritanopia", "Blue-yellow assist (blue cone)", VideoEffectCategory.ACCESSIBILITY, isAccessibility = true),
    OLD_FILM("Old film", "Warm sepia tone, subtle flicker, grain & vignette", VideoEffectCategory.CREATIVE, usesTime = true),
    VHS_TAPE("VHS tape", "Subtle chroma bleed, tracking noise & analog feel", VideoEffectCategory.CREATIVE, usesTime = true),
    CRT_TV("CRT TV", "Classic scanlines, soft phosphor glow & corner vignette", VideoEffectCategory.CREATIVE, usesTime = false),
    NIGHT_VISION("Night vision", "Phosphor green intensification with subtle grain", VideoEffectCategory.CREATIVE, usesTime = true),
    THERMAL_CAMERA("Thermal camera", "False-color heat map from BT.709 luminance", VideoEffectCategory.CREATIVE, usesTime = false),
    CUSTOM("Custom Shader", "User-defined GLSL effect", VideoEffectCategory.CUSTOM, usesTime = false)
}

@Serializable
enum class IemStereoMode(
    val label: String,
    val shortLabel: String,
    val description: String
) {
    PURE_STEREO(
        label = "Pure Stereo (Bit-Perfect)",
        shortLabel = "Pure Stereo",
        description = "Clean uncolored downmix preserving full dynamic range and center dialogue balance."
    ),
    RICH_CINEMA_IEM(
        label = "Rich Cinema IEM",
        shortLabel = "Cinema IEM",
        description = "Subtle sub-bass warmth and crisp vocal clarity with headroom to prevent clipping."
    ),
    BINAURAL_SPATIAL(
        label = "Binaural / Headphone Spatial",
        shortLabel = "Spatial",
        description = "Enables Android Spatializer when supported or gentle stereo staging for movies."
    )
}

enum class AudioOutputRoute(
    val badgeLabel: String,
    val isHeadphonesOrIem: Boolean
) {
    USB_DAC_BIT_PERFECT("Bit-Perfect USB Active", true),
    USB_DAC_PCM("Hi-Res PCM Direct", true),
    WIRED_IEM_PCM("Hi-Res PCM", true),
    BLUETOOTH_PCM("Bluetooth Stereo", true),
    HDMI_PASSTHROUGH("HDMI Passthrough", false),
    SPEAKER_PCM("Device Speakers", false)
}

@androidx.compose.runtime.Immutable
@Serializable
data class VideoPictureConfig(
    val preset: VideoPicturePreset = VideoPicturePreset.OFF,
    val brightness: Float = 1.0f,
    val contrast: Float = 1.0f,
    val saturation: Float = 1.0f,
    val intensity: Float = 1.0f,
    val customEffectId: String? = null,
    val customShaderBody: String? = null,
    val customEffectUsesTime: Boolean = false
) {
    val isNeutralSliders: Boolean
        get() = kotlin.math.abs(brightness - 1f) < 0.005f &&
            kotlin.math.abs(contrast - 1f) < 0.005f &&
            kotlin.math.abs(saturation - 1f) < 0.005f

    val isNeutral: Boolean
        get() = (preset == VideoPicturePreset.OFF || (preset == VideoPicturePreset.CUSTOM && customShaderBody.isNullOrBlank())) &&
            isNeutralSliders

    val activeUsesTime: Boolean
        get() = if (preset == VideoPicturePreset.CUSTOM) customEffectUsesTime else preset.usesTime

    fun clamped(): VideoPictureConfig = copy(
        brightness = brightness.coerceIn(0.5f, 1.5f),
        contrast = contrast.coerceIn(0.5f, 1.8f),
        saturation = saturation.coerceIn(0.0f, 2.0f),
        intensity = intensity.coerceIn(0.0f, 1.0f)
    )
}

data class AppSettings(
    val appThemeMode: AppThemeMode = AppThemeMode.NETFLIX_CLASSIC,
    val decoderMode: DecoderMode = DecoderMode.AUTO,
    val streamSelectionMode: StreamSelectionMode = StreamSelectionMode.MANUAL,
    val subtitleStyle: SubtitleStyle = SubtitleStyle(),
    val p2pEnabled: Boolean = true,
    val hideTorrentStats: Boolean = false,
    val torrentProfile: TorrentProfile = TorrentProfile.FAST,
    val prebufferPercent: Float = 1.5f,
    val cacheLimitMb: Int = 2048,
    val clearCacheOnClose: Boolean = false,
    val tmdbEnrichmentEnabled: Boolean = false,
    val tmdbKeyVerified: Boolean = false,
    val lastTmdbCheckAt: Long = 0L,
    val tmdbConfigVersion: Long = 0L,
    val nightMode: NightMode = NightMode.OFF,
    val audioAmplificationDb: Int = 0,
    val keepAudioAmplification: Boolean = true,
    val watchedThresholdPercent: Int = 80,
    val watchProgressSource: WatchProgressSource = WatchProgressSource.NUVIO_SYNC,
    val videoScaleMode: VideoScaleMode = VideoScaleMode.AUTO,
    val videoPicturePreset: VideoPicturePreset = VideoPicturePreset.OFF,
    val videoBrightness: Float = 1.0f,
    val videoContrast: Float = 1.0f,
    val videoSaturation: Float = 1.0f,
    val videoEffectIntensity: Float = 1.0f,
    val customEffectId: String? = null,
    val hdrHandlingMode: HdrHandlingMode = HdrHandlingMode.AUTO,
    val rememberLastVideoEffect: Boolean = true,
    val experimentalGpuNextEnabled: Boolean = false,
    val httpAcceleratorEnabled: Boolean = true,
    val httpAcceleratorConnections: Int = 4,
    val customVideoEffects: List<CustomVideoEffect> = emptyList(),
    // Euthopiar-inspired Playback & Subtitle Studio preferences (battery-safe defaults)
    val defaultStreamQuality: String = "Auto",
    val videoBufferSizeMb: Int = 50,
    val smartStreamFailover: Boolean = true,
    val audioPassthrough: Boolean = false,
    val bitPerfectUsbEnabled: Boolean = true,
    val iemStereoMode: IemStereoMode = IemStereoMode.PURE_STEREO,
    val allowVolumeBoost: Boolean = false,
    val audioDecoderMode: AudioDecoderMode = AudioDecoderMode.AUTO,
    val preferredAudioLanguage: String = "auto",
    val preferredSubtitleLanguage: String = "en",
    val seekIntervalSeconds: Int = 10,
    val autoPlayNextEpisode: Boolean = true,
    val countdownDurationSeconds: Int = 10,
    val autoSkipIntro: Boolean = false,
    val skipIntroDurationSeconds: Int = 85,
    val skipOutroDurationSeconds: Int = 90,
    val externalSubtitlesEnabled: Boolean = true
)

@Serializable
data class AddonCatalogDef(
    val type: String,
    val id: String,
    val name: String,
    val extraSupported: List<String> = emptyList(),
    val supportsSearch: Boolean = false
)

/** One JavaScript provider of a Nuvio plugin repository. */
@Serializable
data class NuvioScraper(
    val id: String,
    val name: String,
    val scriptUrl: String,
    val types: List<String> = emptyList()
)

@Serializable
data class AddonManifest(
    val id: String,
    val name: String,
    val version: String = "1.0.0",
    val description: String = "",
    val logoUrl: String? = null,
    val resources: List<String> = emptyList(),
    val types: List<String> = emptyList(),
    val catalogs: List<AddonCatalogDef> = emptyList(),
    val idPrefixes: List<String> = emptyList(),
    val scrapers: List<NuvioScraper> = emptyList()
) {
    val supportsCatalog: Boolean get() = resources.isEmpty() || resources.any { it.equals("catalog", true) }
    val supportsMeta: Boolean get() = resources.any { it.equals("meta", true) }
    val supportsStream: Boolean get() = resources.any { it.equals("stream", true) }
    val supportsSubtitles: Boolean get() = resources.any { it.equals("subtitles", true) }
}

data class AddonConfig(
    val manifestUrl: String,
    val manifest: AddonManifest,
    val isEnabled: Boolean = true,
    val sortOrder: Int = 0,
    val isDefault: Boolean = false
) {
    val baseUrl: String get() = manifestUrl.substringBefore('?').removeSuffix("/manifest.json").removeSuffix("manifest.json").trimEnd('/')
}

@Serializable
data class CatalogItem(
    val id: String,
    val type: MediaType,
    val title: String,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val logoUrl: String? = null,
    val description: String = "",
    val year: Int? = null,
    val rating: Double? = null,
    val genres: List<String> = emptyList(),
    val addonUrl: String = ""
)

@Serializable
data class CatalogRow(
    val id: String,
    val title: String,
    val addonName: String,
    val addonManifestUrl: String,
    val mediaType: MediaType,
    val catalogId: String,
    val items: List<CatalogItem>
)

@Serializable
data class CastMember(
    val name: String,
    val role: String = "",
    val profileUrl: String? = null
)

@Serializable
data class Episode(
    val id: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val title: String,
    val overview: String = "",
    val thumbnailUrl: String? = null,
    val released: String? = null
) {
    val codeLabel: String get() = "S${seasonNumber.toString().padStart(2, '0')}E${episodeNumber.toString().padStart(2, '0')}"
}

@Serializable
data class Season(
    val seasonNumber: Int,
    val episodes: List<Episode>
)

@Serializable
data class MediaDetails(
    val id: String,
    val type: MediaType,
    val title: String,
    val description: String = "",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val logoUrl: String? = null,
    val year: Int? = null,
    val runtimeMinutes: Int? = null,
    val rating: Double? = null,
    val genres: List<String> = emptyList(),
    val cast: List<CastMember> = emptyList(),
    val director: List<String> = emptyList(),
    val seasons: List<Season> = emptyList(),
    val imdbId: String? = null,
    val tmdbId: Int? = null,
    val isTmdbEnriched: Boolean = false,
    val contentRating: String? = null,
    val studios: List<String> = emptyList(),
    val streamingProviders: List<String> = emptyList(),
    val trailers: List<TrailerItem> = emptyList(),
    val similarItems: List<CatalogItem> = emptyList(),
    val sourceProvider: String = "Nuvio Catalog"
)

@Serializable
data class TrailerItem(
    val id: String,
    val title: String,
    val youtubeKey: String,
    val thumbnailUrl: String
)

@Serializable
data class SubtitleTrack(
    val id: String,
    val url: String,
    val language: String,
    val label: String,
    val sourceName: String = ""
)

@Serializable
enum class StreamKind {
    HTTP,
    TORRENT_INFOHASH,
    MAGNET
}

@Serializable
data class StreamSource(
    val id: String,
    val kind: StreamKind,
    val sourceAddonName: String,
    val title: String,
    val description: String = "",
    val url: String? = null,
    val infoHash: String? = null,
    val fileIdx: Int? = null,
    val magnetUri: String? = null,
    val trackers: List<String> = emptyList(),
    val requestHeaders: Map<String, String> = emptyMap(),
    val embeddedSubtitles: List<SubtitleTrack> = emptyList(),
    val resolution: String = "Auto",
    val tags: List<String> = emptyList(),
    val sizeBytes: Long = 0L,
    val sizeLabel: String = "",
    val seeders: Int = 0
) {
    val isP2p: Boolean get() = kind == StreamKind.TORRENT_INFOHASH || kind == StreamKind.MAGNET
}

@Serializable
data class PlaybackResumeState(
    val mediaId: String,
    val episodeId: String? = null,
    val mediaType: MediaType = MediaType.MOVIE,
    val title: String = "",
    val subtitle: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val imdbId: String? = null,
    val tmdbId: Int? = null,
    val posterUrl: String? = null,
    val genres: List<String> = emptyList(),
    val stream: StreamSource? = null,
    val externalSubtitles: List<SubtitleTrack> = emptyList(),
    val selectedAudioTrackId: Int? = null,
    val selectedAudioTrackName: String? = null,
    val selectedSubtitleTrackId: Int? = null,
    val selectedSubtitleTrackName: String? = null,
    val selectedExternalSubtitleUrl: String? = null,
    val subtitleStyle: SubtitleStyle? = null,
    val nightMode: NightMode? = null,
    val audioAmplificationDb: Int? = null,
    val audioDelayMs: Long = 0L,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class WatchProgress(
    val mediaId: String,
    val episodeId: String? = null,
    val mediaType: MediaType = MediaType.MOVIE,
    val title: String,
    val posterUrl: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

data class WatchedStatus(
    val mediaId: String,
    val episodeId: String? = null,
    val mediaType: MediaType = MediaType.MOVIE,
    val isWatched: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class DeviceAuthSession(
    val provider: TrackingProvider,
    val userCode: String,
    val verificationUrl: String,
    val deviceCode: String,
    val intervalSeconds: Int,
    val expiresInSeconds: Int
)

enum class TrackingProvider(val displayName: String) {
    TRAKT("Trakt"),
    SIMKL("Simkl")
}

data class TrackingAccountStatus(
    val provider: TrackingProvider,
    val isConnected: Boolean,
    val username: String? = null,
    val lastSyncedAtMs: Long? = null
)

data class TorrentStats(
    val requestId: Long = 0L,
    val isActive: Boolean = false,
    val isReady: Boolean = false,
    val statusText: String = "",
    val fileName: String = "",
    val totalBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val downloadSpeedBps: Long = 0L,
    val uploadSpeedBps: Long = 0L,
    val progressPercent: Float = 0f,
    val bufferPercent: Float = 0f,
    val seeds: Int = 0,
    val peers: Int = 0,
    val streamUrl: String? = null,
    val errorMessage: String? = null
)

data class AddonStreamStatus(
    val addonName: String,
    val isLoading: Boolean,
    val streamCount: Int = 0,
    val errorMessage: String? = null
)

data class StreamSearchProgress(
    val streams: List<StreamSource> = emptyList(),
    val statuses: List<AddonStreamStatus> = emptyList(),
    val isAnyLoading: Boolean = false
)

data class PlaybackRequest(
    val mediaId: String,
    val mediaType: MediaType,
    val title: String,
    val subtitle: String? = null,
    val episodeId: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val imdbId: String? = null,
    val tmdbId: Int? = null,
    val posterUrl: String? = null,
    val stream: StreamSource,
    val externalSubtitles: List<SubtitleTrack> = emptyList(),
    val startPositionMs: Long = 0L,
    val genres: List<String> = emptyList(),
    /** The other streams found for this title, tried in turn when [stream] does not start. */
    val alternatives: List<StreamSource> = emptyList()
)

data class PlaylistItem(
    val playlistId: String,
    val mediaId: String,
    val mediaType: MediaType,
    val title: String,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val year: Int? = null,
    val rating: Double? = null,
    val genres: List<String> = emptyList(),
    val imdbId: String? = null,
    val tmdbId: Int? = null,
    val addedAtMs: Long = System.currentTimeMillis()
)

data class Playlist(
    val id: String,
    val name: String,
    val description: String = "",
    val traktListId: Long? = null,
    val isDefault: Boolean = false,
    val items: List<PlaylistItem> = emptyList(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class WatchStatsRecord(
    val mediaId: String,
    val episodeId: String? = null,
    val mediaType: MediaType,
    val title: String,
    val posterUrl: String? = null,
    val genres: List<String> = emptyList(),
    val qualityLabel: String = "Auto",
    val watchedMs: Long = 0L,
    val durationMs: Long = 0L,
    val isCompleted: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class GenreStat(
    val genre: String,
    val count: Int,
    val shareFraction: Float
)

data class QualityStat(
    val quality: String,
    val count: Int,
    val shareFraction: Float
)

data class LibraryStats(
    val totalWatchTimeMs: Long = 0L,
    val totalTitlesFinished: Int = 0,
    val moviesFinished: Int = 0,
    val seriesFinished: Int = 0,
    val inProgressCount: Int = 0,
    val topQuality: String = "—",
    val favoriteGenres: List<GenreStat> = emptyList(),
    val qualityBreakdown: List<QualityStat> = emptyList()
)

enum class LibraryFilter(val label: String) {
    ALL("All"),
    PLAYLISTS("Playlists"),
    WATCHING("Watching"),
    COMPLETED("Completed"),
    MOVIES("Movies"),
    SERIES("Series")
}
