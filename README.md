# AritraFlix

A minimal, native Android movie and TV streaming client built from the ground up with **Kotlin**, **Jetpack Compose**, **LibVLC**, and **`libtorrent4j`**—featuring a clean Netflix-inspired dark UI (`#141414` background, `#E50914` accent) and full support for the **Stremio / Nuvio Add-on HTTP protocol**.

> **Disclaimer:** AritraFlix is a generic media player and add-on protocol client. It does **not** bundle, host, or hardcode any copyrighted media streams or torrent indexes. Users are responsible for the add-ons they install and for complying with applicable laws in their jurisdiction.

---

## Key Features

- **Material 3 Expressive Dark UI**
  - Deep obsidian `#09090B` theme, bold typography, rounded cards/sheets, pill buttons, and a floating translucent pill bottom nav bar
  - Full-bleed hero billboard banner (`Play`, `More Info`) and horizontally scrolling big rounded poster carousels (`152.dp`, title + year)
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
  - **Audio Boost & Night Mode Overlay:** Audio Delay (`±0.100s` + Reset), Amplification (`-6..+12 dB` + `Keep for next videos`), and Night Mode (`Off / Light / Medium / Strong`) using LibVLC's native 10-band Equalizer
  - **Decoding Toggle:** `Auto` (Hardware → Software fallback), `Hardware` (`MediaCodec`), and `Software` (`:codec=all` / `:no-hw-dec`)
  - **Subtitles:** Embedded tracks (`SRT`, `ASS/SSA`, `PGS`, `VobSub`), external add-on subtitles, and local `.srt`/`.vtt` files
  - Persistent subtitle customization: font size, color, background box/opacity, vertical offset, outline thickness, drop shadow, and delay (`+/- ms`)
  - Low-latency loopback P2P caching (`650ms` network / `350ms` file) for instant start-to-play and smooth buffering
- **Stutter-Free P2P Streaming (`Nuvio Engine v0.1.9`)**
  - Dedicated `TorrentEngineService` foreground service for reliable Android 14/15 streaming
  - Powered by **`NuvioMedia/nuvio-engine` `v0.1.9`** (`libnuvio_engine.so`) — C++20 libtorrent core with POSIX disk I/O (no Android 15 `mmap` abort), zero `libdatachannel`/`RTC worker` Scudo crashes, zero `libc++_shared.so` conflict, and 16KB (`0x4000`) `arm64-v8a` alignment
  - Built-in playback-aware piece scheduling, block-start, connect boost, Memory/Disk caching, and embedded loopback HTTP `Range` streaming
  - **P2P Streaming Settings:** toggle on/off, hide stats, `Soft`/`Balanced`/`Fast` profile, `Memory`/`2 GB`/`5 GB`/`10 GB` cache size, and cache clearing
  - **Auto (Best Seed)** vs **Manual** stream selection toggle in both Settings and Detail screens
- **Tracking & Optional TMDB Enrichment**
  - **Trakt** & **Simkl** styled cards with OAuth2 device-code/PIN login, `Sync now` refresh, clear HTTP error diagnostics, automatic scrobbling, and configurable watched threshold (`50%–95%`, default `80%`)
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
├── engine/      # LibVLC controller/options + Nuvio Engine wrapper & foreground service
└── ui/          # Compose Material 3 dark theme, navigation, and screens
```

**Tech Stack:** Kotlin 2.0 · Jetpack Compose · Material 3 · Hilt · Coroutines/Flow · Retrofit/OkHttp · `kotlinx.serialization` · Room · DataStore · `EncryptedSharedPreferences` · Coil · LibVLC `3.7.8` · **Nuvio Engine `v0.1.9`** (`libnuvio_engine.so`)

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
- Most modern Android 14/15 devices: `AritraFlix-v1.1.0-arm64-v8a.apk`
- Older 32-bit ARM devices: `AritraFlix-v1.1.0-armeabi-v7a.apk`

All official releases are signed with the same persistent release certificate so future versions install cleanly as in-place upgrades.

---

## Credits & Open-Source Libraries

AritraFlix is built on top of remarkable open-source projects (see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)):
- **[VideoLAN / LibVLC](https://www.videolan.org/vlc/libvlc.html)** — Cross-platform multimedia engine powering HW/SW decoding and subtitles (`LGPL-2.1-or-later`)
- **[NuvioMedia / nuvio-engine](https://github.com/NuvioMedia/nuvio-engine)** (`v0.1.9`) & **[libtorrent](https://www.libtorrent.org/)** — Native C++20 torrent streaming engine with POSIX disk I/O and built-in loopback HTTP Range server (`GPL-3.0-or-later`)
- **[Jetpack Compose](https://developer.android.com/compose)**, **[Hilt](https://dagger.dev/hilt/)**, **[Room](https://developer.android.com/training/data-storage/room)**, & **[DataStore](https://developer.android.com/topic/libraries/architecture/datastore)** — Android architecture & UI stack
- **[Retrofit](https://square.github.io/retrofit/)**, **[OkHttp](https://square.github.io/okhttp/)**, & **[Coil](https://coil-kt.github.io/coil/)** — Networking and image loading
- **[Stremio Add-on SDK](https://github.com/Stremio/stremio-addon-sdk)** & **[Nuvio Catalog](https://catalog.nuvio.tv/)** — Open add-on HTTP protocol and default home catalog standard
- **[Trakt](https://trakt.tv/)**, **[Simkl](https://simkl.com/)**, & **[TMDB](https://www.themoviedb.org/)** — Optional tracking and metadata APIs *(This product uses the TMDB API but is not endorsed or certified by TMDB.)*

---

## License

Released under the [MIT License](LICENSE).
