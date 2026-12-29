# AritraFlix - Progress Log

**Latest Release:** `v1.7.5` (`versionCode = 30`)

## Done
- LibVLC playback with hardware/software decoding, smooth brightness gesture + exit restore, and real-time Netflix-style subtitle customization
- Nuvio/Stremio add-ons, Trakt/Simkl foreground-only 15-min sync, Google Drive cloud sync, and P2P torrent streaming (Nuvio Engine v0.1.9)
- Material 3 Expressive Home & Details redesign with haptic feedback & GPU-friendly soft ambient color glow (`v1.6.4`)
- TMDB API key (v3/v4) `Test Connection` verification & app-wide reactive poster/metadata enrichment, `PosterUrlResolver`, instant `flatMapLatest` search ranking, and complete Movie/Series Details metadata (`v1.6.5`)
- Unified 7-theme Appearance Engine (`AppThemeMode` in Settings → Appearance & Theme) and global WCAG dark-on-dark contrast fix across `Select Stream`, dialogs, bottom sheets, Search, and Add-ons (`v1.6.6`)
- Reboot-safe persistent picture settings (`SharedPreferences` mirror + `DataStore` flush), battery-friendly Morphe `v2.9.0-dev.6` display presets (linear `ColorMatrix` + cached single-pass AGSL shaders), and sleek right-side **Audio & Display** player tune menu (`v1.6.7`)
- Cloudstream3 repo/plugin manager, R8 shrinking under 50MB, zero built-in add-ons, and `MainAPIKt`/`NiceHttp` compatibility host (`v1.7.0`–`v1.7.4`)
- Fixed `No field Companion of type Lkotlin/Result$Companion;` when enabling `phisher98` Cloudstream `.cs3` plugins in R8 release builds, kept all referenced Kotlin/Coroutines/Serialization/OkHttp runtime APIs, added `StreamTape`, `Vtbe`, `WebViewResolver`, `SeasonData`, `EpisodeResponse` shims, and `CloudstreamProguardRulesTest` (`v1.7.5`)

## Open / Next
- Device QA pass on `v1.7.5` enabling/disabling `phisher98` Cloudstream providers (`BanglaPlex`, `Bollyflix`, `Cinefreak`, `Zinkmovies`, etc.)
- (Optional) Re-introduce animated crimson ribbon "A" splash logo & 2s intro sound if desired (previously reverted)
- Future housekeeping: bump GitHub Actions Node 20 actions (`checkout`, `setup-java`) to latest versions
