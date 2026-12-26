# Changelog

All notable changes to **AritraFlix** are documented in this file.

## [v1.0.0] - 2026-12-26

Complete ground-up rebuild following Clean Architecture + MVVM with a strict, minimal feature set.

### Added
- **Netflix-Style Dark UI (`Material 3`)**
  - `#141414` dark background with `#E50914` accent and smooth focus/scale transitions
  - Full-bleed hero billboard banner with metadata tags, synopsis, `Play`, and `More Info` buttons
  - Horizontal poster carousels grouped by catalog rows, plus Room-backed Continue Watching progress
  - Detail screen with backdrop header, synopsis, cast/crew, year/runtime/rating, Trakt/Simkl watched status toggle, season/episode picker, Auto/Manual toggle, and Stream Selection bottom sheet
  - Minimal 4-tab navigation: `Home`, `Search`, `Add-ons`, and `Settings`
- **Stremio & Nuvio Add-on Protocol**
  - Full support for `manifest.json`, `/catalog`, `/meta`, `/stream` (HTTP, `infoHash`, `magnet:`), and `/subtitles`
  - Pre-configured **Nuvio Catalog** default active home source (`Constants.DEFAULT_HOME_CATALOG_URL`)
  - Add, remove, enable/disable, and reorder any Stremio or Nuvio HTTPS add-on
- **Exclusive LibVLC `3.7.6` Media Engine** *(No ExoPlayer / Media3)*
  - Lifecycle-safe Compose `AndroidView` with `VLCVideoLayout`, immersive landscape fullscreen, brightness/volume vertical gestures, and double-tap `±10s` seek
  - Decoding mode toggle: `Auto` (Hardware → Software fallback), `Hardware` (`MediaCodec`), and `Software` (`:codec=all` / `:no-hw-dec`)
  - Embedded subtitles (`SRT`, `ASS/SSA`, `PGS`, `VobSub`), external add-on subtitles, and local `.srt`/`.vtt` file picker
  - Persistent subtitle customization overlay (font size, color, background box/opacity, vertical offset, outline, shadow, delay `+/- ms`)
  - Tuned caching (`--network-caching`, `--file-caching`, `--clock-jitter=0`) for smooth local P2P playback
- **Stutter-Free P2P Engine (`libtorrent4j` + NanoHTTPD)**
  - Dedicated `TorrentEngineService` foreground service (`dataSync`)
  - Sequential piece prioritization for playback head + first 5% and last 5% of file
  - Embedded `127.0.0.1` NanoHTTPD proxy with full HTTP `Range` support (`200`, `206`, `416`, `HEAD`)
  - Dynamic sliding priority window on play/seek, configurable pre-buffer threshold, DHT/tracker tuning, and cache eviction
  - **Auto (Best Seed)** ranking and **Manual** stream picker sheet
- **Tracking & Optional TMDB Enrichment**
  - Trakt OAuth2 device-code login, scrobbling (`start`/`pause`/`stop` + watched at 80%), and watched status sync
  - Simkl OAuth2 device PIN login, scrobbling, and watched status sync
  - Optional TMDB enrichment toggle with API key stored in `EncryptedSharedPreferences`
- **Build & Signing**
  - Hilt DI, Room database, DataStore preferences, Retrofit/OkHttp networking
  - Persistent release signing configuration (v2/v3 signatures) for seamless in-place upgrades
  - ABI splits for `arm64-v8a` and `armeabi-v7a` targeting Android 14/15 (`minSdk = 34`, `targetSdk = 35`)
  - Unit tests covering `StreamRanker`, `AddonJsonParser`, and `TmdbMetadataMerger`
