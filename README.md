# AritraFlix

A minimal, native Android movie and TV streaming client built from the ground up with **Kotlin**, **Jetpack Compose**, **LibVLC**, and **`libtorrent4j`**—featuring a clean Netflix-inspired dark UI (`#141414` background, `#E50914` accent) and full support for the **Stremio / Nuvio Add-on HTTP protocol**.

> **Disclaimer:** AritraFlix is a generic media player and add-on protocol client. It does **not** bundle, host, or hardcode any copyrighted media streams or torrent indexes. Users are responsible for the add-ons they install and for complying with applicable laws in their jurisdiction.

---

## Key Features

- **Netflix-Style Dark UI (`Material 3`)**
  - Full-bleed hero billboard banner with metadata tags, synopsis, **Play**, and **More Info** actions
  - Horizontally scrolling poster carousels with smooth focus/scale transitions
  - Detail screen with backdrop header, synopsis, cast/crew, year/runtime/rating, Trakt/Simkl watched toggle, episode picker, and stream selection modal
  - Minimal navigation: **Home**, **Search**, **Add-ons**, and **Settings**
- **Stremio & Nuvio Add-on Protocol**
  - Implements `manifest.json`, `/catalog/{type}/{id}.json`, `/meta/{type}/{id}.json`, `/stream/{type}/{id}.json`, and `/subtitles/{type}/{id}.json`
  - Pre-configured default active home catalog (**Nuvio Catalog**) easily swappable in `Constants.kt`
  - Add, remove, enable/disable, and reorder any Stremio or Nuvio HTTPS add-on manifest
  - Supports direct HTTP streams, torrent `infoHash` entries, `magnet:` URIs, and external subtitles
- **Exclusive LibVLC 3.7.8 Media Engine** *(Zero ExoPlayer / Media3)*
  - Lifecycle-safe Compose `AndroidView` wrapping `LibVLC`, `MediaPlayer`, and `VLCVideoLayout`
  - Immersive fullscreen landscape player with brightness/volume vertical gestures and double-tap ±10s seek
  - **Decoding Toggle:** `Auto` (Hardware → Software fallback), `Hardware` (`MediaCodec`), and `Software` (`:codec=all` / `:no-hw-dec`)
  - **Subtitles:** Embedded tracks (`SRT`, `ASS/SSA`, `PGS`, `VobSub`), external add-on subtitles, and local `.srt`/`.vtt` files
  - Persistent subtitle customization: font size, color, background box/opacity, vertical offset, outline thickness, drop shadow, and delay (`+/- ms`)
  - Tuned caching (`--network-caching`, `--file-caching`, `--clock-jitter=0`) for smooth loopback P2P playback
- **Stutter-Free P2P Streaming (`libtorrent4j` + NanoHTTPD)**
  - Dedicated `TorrentEngineService` foreground service for reliable Android 14/15 streaming
  - Sequential piece priority anchored at the playback head plus **first 5% + last 5%** of the file (headers / `moov` atom / MKV cues)
  - Embedded `127.0.0.1` **NanoHTTPD** proxy server with full HTTP `Range` support (`200`, `206`, `416`, `HEAD`)
  - Dynamic priority window shifting on play/seek, configurable pre-buffer threshold, DHT/tracker/peer tuning, and cache eviction
  - **Auto (Best Seed)** vs **Manual** stream selection toggle in both Settings and Detail screens
- **Tracking & Optional TMDB Enrichment**
  - **Trakt** OAuth2 device-code login, automatic scrobbling (start/pause/stop + watched at 80%), and watched status sync
  - **Simkl** OAuth2 device PIN login, automatic scrobbling, and watched status sync
  - Optional **TMDB** enrichment toggle (API key stored securely in `EncryptedSharedPreferences`) for HD backdrops, logos, cast portraits, ratings, and episode stills

---

## Architecture

Clean Architecture + MVVM with strict modular packages:

```text
app/src/main/java/com/aritraflix/app/
├── core/        # Constants & formatting utilities
├── di/          # Hilt dependency injection modules
├── domain/      # Models, repository interfaces, StreamRanker use case
├── data/        # Room DB, DataStore, EncryptedSharedPreferences, Retrofit APIs & repositories
├── engine/      # LibVLC controller/options + libtorrent4j engine, foreground service & NanoHTTPD proxy
└── ui/          # Compose Material 3 dark theme, navigation, and screens
```

**Tech Stack:** Kotlin 2.0 · Jetpack Compose · Material 3 · Hilt · Coroutines/Flow · Retrofit/OkHttp · `kotlinx.serialization` · Room · DataStore · `EncryptedSharedPreferences` · Coil · LibVLC `3.7.8` · `libtorrent4j` `2.1.0-39` · NanoHTTPD `2.3.1`

**Target:** Android 14 & 15 (`minSdk = 34`, `targetSdk = 35`, `compileSdk = 36`) with `arm64-v8a` and `armeabi-v7a` ABI splits.

---

## Building from Source

### Prerequisites
- JDK 17
- Android SDK 35 (Build Tools `35.0.0`)
- Gradle 8.8+

### Optional API Credentials
Copy `local.example.properties` to `local.properties` (gitignored) to embed optional defaults—or enter them securely inside **Settings** at runtime:
```properties
TRAKT_CLIENT_ID=
TRAKT_CLIENT_SECRET=
SIMKL_CLIENT_ID=
TMDB_API_KEY=
```

### Signed Release Builds
Copy `keystore.example.properties` to `keystore.properties` (gitignored) or pass `ARITRAFLIX_KEYSTORE_PATH`, `ARITRAFLIX_KEYSTORE_PASSWORD`, `ARITRAFLIX_KEY_ALIAS`, and `ARITRAFLIX_KEY_PASSWORD` as environment variables.

```bash
# Run unit tests & build debug APKs (ABI split)
gradle testDebugUnitTest assembleDebug

# Build signed release APKs (arm64-v8a & armeabi-v7a)
gradle assembleRelease
```

### Automated GitHub Releases
Every push of a version tag (`v*`, e.g., `v1.0.1`, `v1.1.0`) triggers [`.github/workflows/release.yml`](.github/workflows/release.yml), which:
1. Runs `testDebugUnitTest`
2. Signs `arm64-v8a` and `armeabi-v7a` APKs using the repository's encrypted `ARITRAFLIX_KEYSTORE_*` secrets
3. Verifies the signing certificate SHA-256 matches `1ad988527beb005f3dcfe979c75fa89cf43d06d6436a94ae330e630ec648a443` (ensuring hassle-free in-place upgrades)
4. Publishes both APKs and `SHA256SUMS.txt` directly to the GitHub Releases page

---

## Installation

Download the latest signed APK for your device architecture from the [Releases](https://github.com/Dipti926/AritraFlix/releases) page:
- Most modern Android 14/15 devices: `AritraFlix-v1.0.2-arm64-v8a.apk`
- Older 32-bit ARM devices: `AritraFlix-v1.0.2-armeabi-v7a.apk`

All official releases are signed with the same persistent release certificate so future versions install cleanly as in-place upgrades.

---

## Credits & Open-Source Libraries

AritraFlix is built on top of remarkable open-source projects:
- **[VideoLAN / LibVLC](https://www.videolan.org/vlc/libvlc.html)** — Cross-platform multimedia engine powering HW/SW decoding and subtitles
- **[libtorrent4j](https://github.com/aldenml/libtorrent4j)** & **[libtorrent](https://www.libtorrent.org/)** — BitTorrent protocol engine for sequential P2P streaming
- **[NanoHTTPD](https://github.com/NanoHttpd/nanohttpd)** — Embedded lightweight HTTP Range proxy server
- **[Jetpack Compose](https://developer.android.com/compose)**, **[Hilt](https://dagger.dev/hilt/)**, **[Room](https://developer.android.com/training/data-storage/room)**, & **[DataStore](https://developer.android.com/topic/libraries/architecture/datastore)** — Android architecture & UI stack
- **[Retrofit](https://square.github.io/retrofit/)**, **[OkHttp](https://square.github.io/okhttp/)**, & **[Coil](https://coil-kt.github.io/coil/)** — Networking and image loading
- **[Stremio Add-on SDK](https://github.com/Stremio/stremio-addon-sdk)** & **[Nuvio Catalog](https://catalog.nuvio.tv/)** — Open add-on HTTP protocol and default home catalog standard
- **[Trakt](https://trakt.tv/)**, **[Simkl](https://simkl.com/)**, & **[TMDB](https://www.themoviedb.org/)** — Optional tracking and metadata APIs *(This product uses the TMDB API but is not endorsed or certified by TMDB.)*

---

## License

Released under the [MIT License](LICENSE).
