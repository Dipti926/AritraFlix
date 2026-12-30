<div align="center">
  <img src="assets/readme/hero_banner.png" width="100%" alt="AritraFlix: Minimalist Android movie & series streaming powered by libmpv, Nuvio P2P, and your add-ons — showcased on iQOO 13 and Vivo X300" />
  <br />
  <br />
  <sub>An open-source, minimalist movie &amp; TV streaming client for Android 14/15 — powered exclusively by libmpv and Nuvio P2P.</sub>
  <br />
  <br />
  <p>
    <a href="https://github.com/Dipti926/AritraFlix/releases/latest">
      <img src="https://img.shields.io/github/v/release/Dipti926/AritraFlix?style=for-the-badge&label=RELEASE&color=E50914&labelColor=111114&logo=github&logoColor=white" alt="Latest Release" />
    </a>
    <a href="https://github.com/Dipti926/AritraFlix/releases">
      <img src="https://img.shields.io/github/downloads/Dipti926/AritraFlix/total?style=for-the-badge&label=DOWNLOADS&color=22C55E&labelColor=111114&logo=android&logoColor=white" alt="Total Downloads" />
    </a>
    <a href="https://github.com/Dipti926/AritraFlix/stargazers">
      <img src="https://img.shields.io/github/stars/Dipti926/AritraFlix?style=for-the-badge&label=STARS&color=F59E0B&labelColor=111114&logo=github&logoColor=white" alt="GitHub Stars" />
    </a>
    <a href="#download">
      <img src="https://img.shields.io/badge/ANDROID-14%20%7C%2015%2B-38BDF8?style=for-the-badge&labelColor=111114&logo=android&logoColor=38BDF8" alt="Android 14/15+" />
    </a>
  </p>
  <p>
    <a href="https://github.com/Dipti926/AritraFlix/releases/latest">
      <img src="https://img.shields.io/badge/Download%20APK-Latest%20Release-E50914?style=for-the-badge&labelColor=111114&logo=android&logoColor=white" alt="Download Latest APK" />
    </a>
    &nbsp;
    <a href="https://dipti926.github.io/AritraFlix/">
      <img src="https://img.shields.io/badge/Landing%20Page-Live%20Site-1F2937?style=for-the-badge&labelColor=111114&logo=googlechrome&logoColor=white" alt="Landing Page" />
    </a>
    &nbsp;
    <a href="CHANGELOG.md">
      <img src="https://img.shields.io/badge/Changelog-View%20Notes-1F2937?style=for-the-badge&labelColor=111114&logo=bookstack&logoColor=white" alt="Changelog" />
    </a>
  </p>
</div>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/readme/divider-dark.svg" />
    <img src="assets/readme/divider-light.svg" alt="" width="100%" />
  </picture>
</p>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/readme/flow-dark.svg" />
    <img src="assets/readme/flow-light.svg" alt="01 Connect Add-ons, 02 Discover & Pick, 03 Stream & Track" width="100%" />
  </picture>
</p>

### Features

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/readme/features-dark.svg" />
    <img src="assets/readme/features-light.svg" alt="AritraFlix features: libmpv Exclusively, Nuvio P2P Engine, Stremio & Nuvio Add-ons, Library & Watch Stats, Trakt & Simkl Sync, M3 Expressive Design" width="100%" />
  </picture>
</p>

<details>
<summary><strong>Full technical specs &amp; engine details</strong></summary>

- **Exclusively libmpv (`0.5.1` / `mpv 0.40.0` + `libplacebo 7.351.0`):** **Zero ExoPlayer / Media3 dependencies.** Supports Hardware (`MediaCodec`), Software (`FFmpeg/mpv`), and `Auto (HW → SW fallback)` decoding, `vo=gpu` OpenGL ES HDR &amp; tone-mapping (`bt.2446a` / `hable` / `clip`), proportional `Auto` / `Fit` / `Fill` / `Zoom` / `16:9` / `Original` scaling (zero stretch), native `//!HOOK MAIN` **Video Effect** shaders (20 built-in presets + custom GLSL hooks), real-time **Picture** sliders (**Brightness**, **Contrast**, **Saturation**), Night Mode EQ (`Off` / `Light` / `Medium` / `Strong`) + Amplification (`-6 dB` to `+12 dB`), **Audio &amp; Subtitle Sync**, live **Stream Info** dialog (resolution, FPS, codec, bitrate, channels, sample rate, dropped frames, swarm speed), and a **Netflix-style seekbar** with live floating scrub preview and remaining-time toggle.
- **Plain, Crisp Nuvio-Style Subtitles:** Zero drop-shadow ghosts and zero background box clutter — Compose Apple Glass overlay + native `libass 0.17.4` fallback for PGS/VobSub/ASS with Font (`Default`, `Sans`, `Serif`, `Mono`), **Bold** toggle, Size, Color presets, Outline (`0–4`), Vertical Offset, and live `±0.100s` Sync. Changing subtitle style inside the player updates instantaneously without reloading `libmpv` or losing your playback timestamp, paused state, or selected audio/subtitle tracks.
- **Nuvio P2P Streaming Engine (`v0.1.9`):** Native sequential torrent streaming (`arm64-v8a` & `armeabi-v7a`) behind a foreground `TorrentEngineService` with an embedded local HTTP `Range` loopback proxy, fast public tracker boost, configurable pre-buffer threshold, and **Auto (Best Seed)** ranking that filters out dead `0`-seed torrents.
- **Stremio & Nuvio Add-on Protocol:** Full HTTP support (`manifest.json`, `/catalog`, `/meta`, `/stream`, `/subtitles`). Pre-configures **Nuvio Catalog** as the default home source; add, toggle, reorder, or remove any compatible add-on manifest URL.
- **Library, Playlists & Watch Stats:** Dedicated **Library** tab with Watchlist + custom playlists, inline **Save to Playlist** picker on every title's Detail screen, categorized **Watching / Completed / Movies / Series** history, and a live **Watch Stats** dashboard tracking total watch hours, finished titles, series finished, favorite genres, and `4K`/`1080p`/`720p`/`480p` quality breakdown.
- **Tracking & Metadata Sync:**
  - **Trakt.tv:** OAuth2 device-code flow (PKCE optional secret), automatic scrobbling, watched sync, custom lists (`users/me/lists`), and Watchlist sync.
  - **Simkl:** AUTH V2 OAuth2 device flow (with legacy V1 PIN fallback), automatic scrobbling, watched sync, and `plantowatch` Watchlist sync.
  - **Nuvio Library:** Non-destructive Room v2 local persistence (`MIGRATION_1_2`).
  - **Optional TMDB Enrichment:** Toggleable API key (stored in `EncryptedSharedPreferences`) for high-resolution backdrops, logos, cast, ratings, and episode thumbnails.
- **Profile &amp; Google Cloud Sync (New in v1.3.0):** Personalize your **Profile** with a custom display name, **8 preinstalled avatars**, or any image from your **phone gallery**. Sign in with **Google** (Credential Manager + Play Services fallback inspired by Euthopiar) to privately sync your **watchlists, playlists, add-ons, plugins, watch progress, and watch stats** across devices via your own Google Drive `appDataFolder` — no third-party backend required.
- **Instant & Tactile UX:** Cached home startup, `0ms` instant Detail preview (`DetailPreviewHolder` + parallel meta/stream fetching), progressive instant search, floating glass pill navigation bar, soft ambient glow, and crisp haptic feedback.

</details>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/readme/divider-dark.svg" />
    <img src="assets/readme/divider-light.svg" alt="" width="100%" />
  </picture>
</p>

### Screenshots

<p align="center">
  <img src="assets/readme/screenshots_main.png" width="100%" alt="AritraFlix Screenshots: Home & Hero, Library & Watch Stats, Trakt & Simkl Accounts, and Playback & mpv Settings" />
</p>

<details>
<summary><strong>View full-resolution individual screenshots</strong></summary>

| Home & Hero Billboard | Library & Watch Stats | Connected Accounts | Playback & mpv |
| :---: | :---: | :---: | :---: |
| <img src="assets/readme/screenshots/home.jpg" width="210" alt="Home Screen" /> | <img src="assets/readme/screenshots/library.jpg" width="210" alt="Library & Watch Stats" /> | <img src="assets/readme/screenshots/accounts.jpg" width="210" alt="Trakt & Simkl Sync" /> | <img src="assets/readme/screenshots/playback.jpg" width="210" alt="Playback & mpv Settings" /> |

</details>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/readme/divider-dark.svg" />
    <img src="assets/readme/divider-light.svg" alt="" width="100%" />
  </picture>
</p>

### Download

1. Grab the signed **v2.0.2 Stable Release** APK matching your device from [GitHub Releases](https://github.com/Dipti926/AritraFlix/releases/latest):
   - **Most modern phones (`arm64-v8a`):** `AritraFlix-v2.0.2-arm64-v8a.apk`
   - **Older 32-bit ARM phones (`armeabi-v7a`):** `AritraFlix-v2.0.2-armeabi-v7a.apk`
   - **Verify integrity:** `SHA256SUMS.txt` is attached to every release.
2. Requires **Android 14 (API 34) or Android 15/16+**.
3. All official builds are signed with the same persistent release certificate (`SHA-256: 1ad988527beb005f3dcfe979c75fa89cf43d06d6436a94ae330e630ec648a443`) so every future update installs cleanly **over the present version** without losing your profile, add-ons, playlists, or watch history.

> [!NOTE]
> AritraFlix ships with **no bundled copyrighted media, streams, or third-party torrent indexes**. You control every external add-on manifest you choose to connect.

### Privacy

Works locally out of the box with no login required. No ads, no analytics, no telemetry.

- **Local-first storage:** Profile, avatars, add-ons, playlists, watch history, watch stats, and preferences live on your device in Room and DataStore.
- **Optional Google Cloud Sync:** Sign in with Google only if you want your watchlists, playlists, add-ons, plugins, and history synced across phones in your **private** Google Drive `appDataFolder` (zero external servers).
- **Optional tracking sync:** Connect Trakt.tv or Simkl only if you want scrobbling, watched sync, and playlist syncing. API credentials & OAuth tokens are stored securely with `EncryptedSharedPreferences`.
- **Optional TMDB key:** Enter your own TMDB API key only if you want enriched metadata; disable anytime to fall back cleanly to add-on metadata.

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/readme/divider-dark.svg" />
    <img src="assets/readme/divider-light.svg" alt="" width="100%" />
  </picture>
</p>

### FAQ

<details>
<summary><strong>Does AritraFlix use ExoPlayer or Media3?</strong></summary>
No. AritraFlix uses <strong>libmpv 0.5.1 (mpv 0.40.0) exclusively</strong> for broad codec compatibility (HEVC, AV1, Hi10p, AC3/EAC3/DTS, ASS/SRT/PGS subtitles), <code>vo=gpu</code> OpenGL ES HDR tone-mapping, native GLSL hook shaders, software fallback, and Night Mode DSP.
</details>

<details>
<summary><strong>How does installing updates over an existing version work?</strong></summary>
Every GitHub Release is automatically built by GitHub Actions and verified via <code>apksigner</code> against the same persistent signing keystore. Just download the latest matching ABI APK and tap install — Room <code>MIGRATION_1_2</code> preserves all your data.
</details>

<details>
<summary><strong>How do I add Stremio or Nuvio add-ons?</strong></summary>
Open the <strong>Add-ons</strong> tab, paste any compatible Stremio or Nuvio <code>manifest.json</code> URL, and tap Add. Toggle add-ons on/off or reorder priority anytime.
</details>

<details>
<summary><strong>How do playlists sync with Trakt, Simkl, and Nuvio Library?</strong></summary>
Custom playlists and the default <strong>Watchlist</strong> sync two-way with <strong>Trakt</strong> (<code>users/me/lists</code> &amp; <code>sync/watchlist</code>). Additions also sync to your <strong>Simkl</strong> Watchlist (<code>plantowatch</code>). All playlists &amp; watch stats persist locally in the Room v2 Nuvio Library database.
</details>

<details>
<summary><strong>Why is the banner showcased on iQOO 13 and Vivo X300?</strong></summary>
Those flagship frames highlight AritraFlix's edge-to-edge dark UI, floating glass navigation pill, and high-density Watch Stats layout on modern tall-aspect OLED Android 14/15 displays.
</details>

### Build from Source

<details>
<summary><strong>Requirements &amp; Gradle commands</strong></summary>

Requires **JDK 17**, **Gradle 8.8**, and **Android SDK 36** (`minSdk 34`, `targetSdk 35`).

```bash
git clone https://github.com/Dipti926/AritraFlix.git
cd AritraFlix

# Run JVM unit tests
./gradlew testDebugUnitTest

# Build debug APKs (arm64-v8a & armeabi-v7a)
./gradlew assembleDebug

# Build signed release APKs (configure keystore.properties or env vars)
./gradlew assembleRelease
```

</details>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/readme/divider-dark.svg" />
    <img src="assets/readme/divider-light.svg" alt="" width="100%" />
  </picture>
</p>

### Credits &amp; Acknowledgments

AritraFlix stands on the shoulders of incredible open-source projects and communities:

- **[mpv / libmpv-android](https://github.com/jarnedemeulemeester/libmpv-android)** — Exclusive cross-format media engine (`dev.jdtech.mpv:libmpv:0.5.1`, `mpv 0.40.0`, `FFmpeg 7.1.1`, `libplacebo 7.351.0`, `libass 0.17.4`) powering playback, `vo=gpu` OpenGL ES HDR, native shader hooks, HW/SW decoding, and subtitles.
- **[Nuvio Ecosystem](https://catalog.nuvio.tv/)** — Default catalog protocol and native **Nuvio Engine v0.1.9** powering fast sequential P2P streaming.
- **[Stremio Add-on SDK](https://github.com/Stremio/stremio-addon-sdk)** — Open add-on HTTP manifest, catalog, meta, stream, and subtitle protocol.
- **[Clash-Projects/aperture](https://github.com/Clash-Projects/aperture)** — Major inspiration for this repository's clean dark showcase homepage layout and adaptive visual system.
- **[Notflix](https://github.com/DaoeZ/notflix)**, **[NuvioMobile-Fast](https://github.com/9000000/NuvioMobile-Fast)**, &amp; **[Euthopiar](https://github.com/TheARCreactorGUY/Euthopiar)** — Architectural inspiration for clean subtitle handling, OAuth2 tracking ergonomics, and `0ms` instant Detail previews.
- **[Trakt.tv](https://trakt.tv/)**, **[Simkl](https://simkl.com/)**, &amp; **[TMDB](https://www.themoviedb.org/)** — Playback scrobbling, watchlist/list sync, and optional rich metadata enrichment.
- **Android &amp; Kotlin Ecosystem:** Jetpack Compose, Material 3, Dagger Hilt, Room, DataStore, Retrofit, OkHttp, Kotlinx Serialization, and Coil.
- **Showcase Device Mockups:** Styled hardware frames inspired by **iQOO 13** and **Vivo X300** flagship silhouettes featuring authentic AritraFlix device captures.

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/readme/divider-dark.svg" />
    <img src="assets/readme/divider-light.svg" alt="" width="100%" />
  </picture>
</p>

<div align="center">
  <img src="assets/readme/app_icon.svg" alt="AritraFlix" width="58" height="58" />
  <br />
  <br />
  <a href="https://github.com/Dipti926">
    <img src="https://img.shields.io/badge/GitHub-Dipti926-18181B?style=for-the-badge&logo=github&logoColor=white" alt="GitHub Profile" />
  </a>
  &nbsp;
  <a href="https://github.com/Dipti926/AritraFlix/releases/latest">
    <img src="https://img.shields.io/badge/Releases-Latest%20APK-E50914?style=for-the-badge&logo=android&logoColor=white" alt="Latest Releases" />
  </a>
  &nbsp;
  <a href="https://github.com/Dipti926/AritraFlix/issues">
    <img src="https://img.shields.io/badge/Issues-Report%20Bug-F59E0B?style=for-the-badge&logo=github&logoColor=white" alt="Report Issue" />
  </a>
  <br />
  <br />
  <sub>
    Built with care for minimalist Android streaming ·
    <a href="https://dipti926.github.io/AritraFlix/">Website</a> ·
    <a href="CHANGELOG.md">Changelog</a> ·
    <a href="https://github.com/Dipti926/AritraFlix/releases">All Releases</a>
  </sub>
  <br />
  <sub>No copyright infringement is intended. AritraFlix does not host or distribute any media content.</sub>
</div>
