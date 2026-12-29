# AritraFlix - Progress Log

**Latest Release:** `v1.8.1` (`versionCode = 33`)

## Done
- LibVLC playback with hardware/software decoding, smooth brightness gesture + exit restore, and real-time Netflix-style subtitle customization
- Nuvio/Stremio add-ons, Trakt/Simkl foreground-only 15-min sync, Google Drive cloud sync, and P2P torrent streaming (Nuvio Engine v0.1.9)
- Material 3 Expressive Home & Details redesign with haptic feedback & GPU-friendly soft ambient color glow (`v1.6.4`)
- TMDB API key (v3/v4) `Test Connection` verification & app-wide reactive poster/metadata enrichment, `PosterUrlResolver`, instant `flatMapLatest` search ranking, and complete Movie/Series Details metadata (`v1.6.5`)
- Unified 7-theme Appearance Engine (`AppThemeMode` in Settings → Appearance & Theme) and global WCAG dark-on-dark contrast fix across `Select Stream`, dialogs, bottom sheets, Search, and Add-ons (`v1.6.6`)
- Reboot-safe persistent picture settings (`SharedPreferences` mirror + `DataStore` flush), battery-friendly Morphe `v2.9.0-dev.6` display presets (linear `ColorMatrix` + cached single-pass AGSL shaders), and sleek right-side **Audio & Display** player tune menu (`v1.6.7`)
- Cloudstream3 repo/plugin manager, R8 shrinking under 50MB, zero built-in add-ons, and `MainAPIKt`/`NiceHttp` compatibility host (`v1.7.0`–`v1.7.5`)
- Full 104-plugin audited Cloudstream3 `.cs3` runtime upgrade: AGP ASM bytecode bridge for `BuildersKt.runBlockingK`/`runBlockingK$default`, `Job.cancel$default`, and `SendChannel.close$default`; typed `Plugin.registerExtractorAPI(ExtractorApi)`; upstream-aligned `MainAPIKt`/`LoadResponse`/`Episode`/`SearchResponse`/`NiceHttp`/`ExtractorApiKt`/`Coroutines`/`AtomicList`; 23 extractor shims + `AesHelper` + `TmdbProvider`/`TraktProvider` + sync/subtitle shims; `gson:2.11.0`, `io.ktor.http`, and `com.fleeksoft.ksoup` shims; comprehensive R8 keep rules (`v1.7.6`)
- GPU-accelerated OpenGL ES 3.0 Video Effect Shader Engine (`AritraVideoGlRenderer` + `VideoEffectShaderCompiler`), 20 built-in presets with HDR oversaturation guard, ACES filmic tone-mapping, `Surface.setFrameRate` matching, in-player frosted `VideoEffectSheet` with Hold-to-Compare-Original & intensity slider, HDR Handling Mode, Remember Last Effect, and Custom GLSL Shader Editor with AI Prompt copy + syntax validation (`v1.8.0`)
- Fixed `can't create LibVLC instance` crash by stripping unsupported/LibVLC-4.0 flags (`--gl-tone-mapping=hable`, `--aout=audiotrack`, `--avcodec-hw=any`, `--clock-jitter=0`, `--avcodec-fast`, `--freetype-*`, `:codec=`), introducing 3-tier `SafeLibVlcFactory` fallback, guarding `Surface.isValid` & EGL ES 3.0 failure fallback to `VLCVideoLayout`/`SurfaceView`, and adding the **Bit-Perfect / Audiophile IEM Audio & HDMI Passthrough Pipeline** (`AudiophileAudioEngine`, Android 14+ USB-DAC `MIXER_BEHAVIOR_BIT_PERFECT`, DRC disabled, pure `1.0x` path, `Headphone / IEM Stereo Mode`, safe `100%` cap, and auto-protecting wired IEMs from HDMI passthrough bursts) (`v1.8.1`)

## Open / Next
- Physical device QA pass on `v1.8.1`: verify HW/SW video start with zero `can't create LibVLC instance` errors, live GLES Video Effect switching (`Cinema HDR Punch`, `Enhance (high)`, `Vivid colors`, `More contrast`), and USB-C DAC / wired IEM Bit-Perfect audio output + HDMI passthrough safety override
- Device QA pass on `v1.8.0` testing rapid GLSL effect switching, HDR10 filmic tone-mapping, Hold-to-Compare-Original, and subtitle isolation
- Device QA pass on `v1.7.6` enabling/disabling `phisher98` Cloudstream providers (`VegaMovies`, `AllMovieLandProvider`, `BanglaPlex`, `Bollyflix`, `Cinefreak`, `Zinkmovies`, etc.)
- Future housekeeping: bump GitHub Actions Node 20 actions (`checkout`, `setup-java`) to latest versions
