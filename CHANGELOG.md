# Changelog

All notable changes to **AritraFlix** are documented in this file.

## [v2.5.0] - 2027-01-02

### Added
- **Trackers ranked on your phone:** the app times the public trackers over your own connection (every 6 hours while P2P is on) and uses up to 20 that really answer, fastest first. Lists come from `ngosang/trackerslist` and now also newTrackon's list of stable trackers, refreshed daily. Settings shows how many are in use and the best response time.
- **New intro:** a ribbon **A** folds into place, then the camera flies through it into Home, with a short chime composed for AritraFlix. Home loads underneath meanwhile. Tap to skip. The chime is silent in silent/vibrate mode and while other audio plays, and **Settings → Startup → Intro sound** turns it off.
- **More glass:** the stream sheet and other sheets blur what is behind them where the phone supports it, and P2P loading shows the blurred poster.
- **Baseline profile**, so the first launches after an install or update already run compiled code.

### Changed
- **P2P starts sooner:** the engine warms up while you choose a stream, and replies from it are picked up within 25 ms instead of up to 150 ms.
- **Less battery use:** the P2P engine checks for events less often when idle and shuts down after 90 s without a stream, trackers are only contacted when P2P is allowed, and scrolling Home no longer rebuilds the whole screen on each frame.
- **Motion:** opening a title slides it over Home, which sinks back behind it; the bottom bar slides away with it.
- The featured card fades to black behind its title, so the title printed on the poster no longer shows through.

### Fixed
- Choosing another P2P stream while one was still fetching metadata could wait up to 45 s for the first to give up. The old request is now dropped at once.
- Series opened on **More Like This** instead of **Episodes**.
- The search box mentioned games, which the app does not have.

## [v2.4.0] - 2027-01-01

### Fixed
- **HTTPS streams not playing while P2P does:** filtering or ISP DNS (private DNS blocklists included) can answer `0.0.0.0` for stream hosts. When the system DNS refuses a name, the app now looks it up over DNS-over-HTTPS (Cloudflare, then Google), trying IPv4 first. `libmpv` reaches remote streams through a password-protected loopback proxy so playlists and segments use the same lookup; HTTPS stays encrypted end to end. The HTTP accelerator and add-on requests use it too.

### Note
- This means the app can reach hosts your DNS filter blocks, and sends those host names to Cloudflare or Google.
- It does not help with servers that reject the request themselves (for example HTTP 403) or with blocking other than DNS.
- The approach follows [Euthopiar](https://github.com/TheARCreactorGUY/Euthopiar)'s DNS fallback; the code here is independent.

## [v2.3.0] - 2027-01-01

### Added
- **Automatic next stream:** if the stream you picked errors or does not start, the player moves on by itself. An HTTPS pick only tries other HTTPS streams (another host first); a P2P pick only tries the next best P2P streams. Up to 8 attempts, with a small banner showing which one is being tried. HTTPS gets 12 s (22 s while data is arriving), P2P 30 s (75 s while downloading). Once a stream has started it is never switched automatically.
- **Frosted glass (Netflix theme):** real backdrop blur on the bottom bar, the scrolled home top bar and the Categories overlay.

### Changed
- **Faster HTTPS start:** playback begins with the first frame instead of first buffering 4 s, rebuffering resumes after 2 s, and dead links (403/404/410) fail at once instead of being retried for several seconds.
- **Motion:** springy screen transitions, bottom-bar press and selection bounce, and a zoom for the Categories overlay.

## [v2.2.0] - 2027-01-01

### Added
- **Nuvio plugin repositories:** install a repository whose `manifest.json` lists `scrapers`. Providers run in an embedded QuickJS engine with `fetch`, `cheerio` and `crypto-js`, and their results appear with the other streams. Scripts refresh daily. Provider code can only reach public addresses.
- **GitHub links:** paste a repository page (`github.com/owner/repo`) and the app finds its `manifest.json`, `repo.json` or `plugins.json`.

### Fixed
- **Stall after seeking** with the HTTP accelerator: download chunks are now `512 KB` (was `2 MB`), so all connections contribute right after a seek.

### Notes
- Nuvio providers are third-party scripts; some return nothing when their website is down or blocked on your network.
- A Nuvio repository is enabled, disabled or removed as a whole.

## [v2.1.3] - 2027-01-01

**HTTP/HTTPS anti-stutter release:** multi-connection accelerator for throttled hosters (HDHub4u, FSLv2, HubCloud, PixelDrain, etc.) plus `libmpv` buffering fixes. `v2.1.2` was tagged but never published because its build failed; this release replaces it.

### Added
- **Multi-Connection HTTP Stream Accelerator (`HttpStreamAccelerator`):**
  - Probes direct HTTP/HTTPS streams (`Range: bytes=0-0`, add-on headers, redirects resolved to the final CDN URL) and serves `libmpv` from a local `127.0.0.1` proxy fed by **4 parallel connections** (`2 MB` chunks, `40 MB` ahead / about `8 MB` behind in RAM).
  - Forwards bytes as they arrive, resumes dropped connections mid-chunk, and re-prioritizes connections on every seek.
  - Steps down `4 → 2 → 1` connections on `429`/`503`, re-resolves expired links, and returns to direct playback at the same position if the hoster refuses ranged or parallel requests.
  - Bypassed for `.m3u8`/`.mpd` (by URL or content type), local torrent URLs, files up to `10 MB`, unknown lengths, and servers without `206` range support.
  - **Settings → Player:** `Multi-Connection HTTP Accelerator` toggle (`ON` by default) and a `2` / `3` / `4` connections selector.
- **Buffering HUD:** red spinner with live `Buffering X% • Y MB/s`, also shown while a stream is being opened and during slow seeks.
- **Retry Stream** button for direct streams, and a clear message when a connection is lost mid-playback instead of a frozen frame.

### Fixed
- **`libmpv` / FFmpeg buffering:** `cache-pause-wait=4`, `demuxer-readahead-secs=60`, `demuxer-max-bytes=128MiB`, `demuxer-max-back-bytes=32MiB` (default buffer setting), `cache-on-disk=no`, `network-timeout=20`, and automatic reconnect via `stream-lavf-o`.
- Waiting for a slow hoster is no longer mistaken for a stalled decoder, which could needlessly drop playback to copy or software decoding.
- The grey buffered bar is correct as soon as the controls appear.
- Add-on header values containing commas are no longer split into separate headers.
- Video Effects at 100% strength use one less texture fetch per pixel.

## [v2.1.1] - 2027-01-01

**Hotfix:** Fixes movies/streams starting without audio until an audio track is manually selected.

### Fixed
- **Audio & Video Simultaneous Start (`MpvPlayerController`):**
  - Reset `aid` to `"auto"` alongside `vid = "auto"` in `loadCurrentMedia(...)` so stale or `"no"` audio track state never carries over between streams.
  - Added an automatic fallback in `handleTrackListUpdate(...)`: whenever `audioTracks` is non-empty and no audio track is marked selected (`audioTracks.none { it.isSelected }`), the controller automatically selects the preferred language track (or the first available audio track) so audio starts immediately with video.

## [v2.1.0] - 2026-12-30

**Complete 1:1 Netflix Mobile UI & Animation Overhaul** built natively in Kotlin and Jetpack Compose over AritraFlix's untouched `libmpv`, `v2.0.6` auto `mediacodec_embed` battery mode, Bit-Perfect IEM audio, Apple Glass subtitles, `NuvioEngine` P2P, and zero-built-in-add-ons architecture.

### Added / Changed (1:1 Netflix Design System & Motion)
- **`NetflixDesignSystem` & `AppThemeMode.NETFLIX_CLASSIC` Default (`NetflixDesignSystem.kt`, `AritraThemeEngine.kt`, `Theme.kt`, `Models.kt`, `PreferencesStore.kt`, `MainActivity.kt`):**
  - Exact pitch-black palette (`#000000` canvas, `#141414` / `#181818` / `#262626` surfaces, `#E50914` Netflix Red, solid `#FFFFFF` primary CTA with `#000000` text, `#333333` `@ 0.78f` secondary CTA, `#FFFFFF` / `#B3B3B3` / `#737373` text hierarchy).
  - Sharp geometry (`4.dp` posters & buttons, `6.dp` cards, `14.dp` Featured Billboard card, `1.dp` translucent outlined category pills) and tight display/title typography.
  - Set `NETFLIX_CLASSIC` as the default theme across first launch and `Settings → Appearance & Theme` while keeping all 7 existing themes selectable and WCAG-compliant (**8 themes total**).
- **Iconic Cold-Start Launch Reveal & Transitions (`AritraFlixNavHost.kt`, `NetflixDesignSystem.kt`):**
  - Non-blocking ~850ms pure Compose `Canvas` glowing crimson **`A`** ribbon-zoom reveal on `#000000` while catalogs load underneath.
  - Smooth vertical slide-up + fade (`260ms FastOutSlowInEasing`) for Details/Profile/Settings, crisp `180ms` crossfade between bottom tabs, `0.96f` spring poster press scale with haptic feedback, and dark shimmer skeletons (`#1A1A1A` → `#2A2A2A`).
- **Home Screen (1:1 Modern Netflix Mobile Layout, `HomeScreen.kt`, `HomeViewModel.kt`):**
  - Dynamic `Palette`-driven ambient top gradient wash animating smoothly into `#000000`.
  - Sticky translucent top bar (red **`A`** monogram + `"For You"`, Cast, Quick Search, Profile shortcut) transitioning to `#CC000000` on scroll.
  - Collapsing filter pill row (`TV Shows`, `Movies`, `Categories ▾`) reacting smoothly to scroll direction, plus full-screen dark translucent **Categories** overlay with floating white circular **`X`** close button.
  - Tall centered `3:4` **Featured Billboard Poster Card** (`14.dp` corners, `1.dp` border) with title logo, dot-separated genres, solid white **`▶ Play`**, and animated **`+ My List` / `✓ My List`** morph button.
  - **Continue Watching for You** row (`2:3` posters, centered white play ring, razor-thin `#E50914` progress bar, `#181818` bottom strip with `(i)` Info & `⋮` Quick Options menu).
  - **Top 10 Trending Today** row with oversized hollow/stroked Compose `Canvas` digits (`1`–`10`) and crisp red **`TOP 10`** corner badge, plus tight `8.dp`-spaced standard rows with optional red `"Recently Added"` tags.
- **Movie & TV Series Details Screen (`DetailScreen.kt`, `DetailViewModel.kt`):**
  - Top 16:9 media header with Cast + circular Close (`X`) and trailer play trigger.
  - Title, IMDb match score, year, `#333333` age rating box, runtime, and compact spec badges (`4K`, `HDR`, `Spatial`, `CC`).
  - Stacked full-width `4.dp` buttons: solid white **`▶ Play` / `Resume`** (with `#E50914` progress bar + remaining time) and `#262626` **`Select Stream / Sources`** (`forceManual = true` always opens the high-contrast stream picker).
  - Expandable synopsis, `Starring` / `Director` credits, flat action row (`My List`, `Watching`, `Share`, `Trailers`), and **Netflix red top-indicator tabs** (**Episodes** with Season dropdown + 16:9 rows, **More Like This** 3-column grid, **Trailers & More** with Cast & Info card).
- **Search, My AritraFlix & Bottom Navigation (`SearchScreen.kt`, `SearchViewModel.kt`, `LibraryScreen.kt`, `AritraFlixNavHost.kt`):**
  - Full-width `#262626` search bar with idle **"Recommended TV Shows & Movies"** 16:9 list (white circular Play icons) and instant `flatMapLatest` **3-column "Top Results"** grid with shimmer skeleton.
  - **My AritraFlix** hub with centered profile tile, crisp `4.dp` Sync/List controls, Watch Stats dashboard, and outlined filter pills.
  - Sleek `#121212` Netflix bottom navigation bar with hairline top divider and 5 destinations (**Home**, **Search**, **My Hub**, **Add-ons**, **Settings**).
- **Netflix-Style Video Player HUD (`PlayerScreen.kt`, `MpvPlayerController.kt`):**
  - Restyled purely above the untouched `libmpv` `SurfaceView`: centered title/episode top bar with Aspect Ratio, `Direct`/`HW`/`Copy`/`SW` badge, and Cast; **`↺ 10`** / Play-Pause / **`10 ↻`** center transport; animated rotating double-tap ripple overlays; left/right vertical translucent Brightness & Volume bars; **`Screen Locked — Tap to Unlock`** pill; and bottom utility row (**`Speed (1x)`**, **`Lock`**, **`Audio`**, **`Subtitles`** with **`Style (Glass)`** shortcut, **`Video Effect`**, **`Streams`**).

### Zero-Regression Preservation
- Keeps **100%** of `v2.0.6` smart auto `vo=mediacodec_embed` + `hwdec=mediacodec` battery optimization, `vo=gpu` fallback & watchdog recovery, `ao=audiotrack,opensles`, Bit-Perfect USB-DAC / IEM & HDMI passthrough audio, live GLSL Video Effects + sliders + Hold-to-Compare, Apple Glass Compose subtitles, `NuvioEngine` + `TrackerListManager`, zero built-in add-ons/plugins, instant Search, TMDB enrichment, and foreground-only 15-min sync completely intact.

### Tests & Docs
- Updated `ThemeEngineAndContrastTest` for all 8 themes including `NETFLIX_CLASSIC` contrast & geometry checks.
- Bumped `versionCode` to `42` (`versionName = "2.1.0"`) and updated `PROGRESS.md`, `README.md`, and `docs/index.html`.

## [v2.0.6] - 2026-12-30

**Ultra-low battery drain & cool playback release:** Switches clean playback automatically to **`vo=mediacodec_embed` + `hwdec=mediacodec`** (VLC/Netflix/YouTube-style direct hardware video plane with **zero OpenGL ES rendering, zero YUV→RGB fragment shaders, and zero CPU copy**), based directly on upstream `mpv-android` / `mpv` / `stremio-bugs` findings, while keeping every `v2.0.5` feature intact with seamless automatic switching to `vo=gpu` when needed.

### Added / Changed (Maximum Battery & Thermal Reduction)
- **Smart Auto `vo=mediacodec_embed` Direct Hardware Overlay (`MpvOptionsBuilder.resolveSmartVideoOutput`, `MpvPlayerController`):**
  - Eliminates the #1 cause of mobile GPU wakeups & heat confirmed by `mpv-android` maintainer (`mpv-android#1320`, `mpv-player/mpv` Discussion `#14199`, `stremio-bugs#2709`/`#2968`): `vo=gpu` wakes the GPU for OpenGL ES fragment shading and framebuffer swaps on every video frame (24–60×/sec), whereas `vo=mediacodec_embed` + `hwdec=mediacodec` outputs decoded frames directly to Android's dedicated DPU/HWC hardware plane just like VLC.
  - Strictly sets `hwdec=mediacodec` whenever `vo=mediacodec_embed` is active (never silently dropping to `mediacodec-copy` behind an embed surface).
  - Keeps **every feature working** by seamlessly switching to `vo=gpu` whenever:
    - A Video Effect preset is active or Brightness/Contrast/Saturation sliders are non-neutral.
    - Embedded or `mpv`-rendered external subtitles are active (Apple Glass Compose overlay subtitles stay on **`mediacodec_embed`**!).
    - `ZOOM` or `16:9` aspect override is selected.
    - `HARDWARE` (`mediacodec-copy`), `SOFTWARE`, or `Pixel 11` (Tensor G6) is in use.
    - `GPU-Next` is opted in.
  - Multi-layer automatic fallback to `vo=gpu` + `mediacodec-copy` on:
    - `vo`/`mediacodec_embed` error logs in `logMessage`.
    - `hwdec-current == "no"` after `MPV_EVENT_VIDEO_RECONFIG` (software-decoded streams).
    - `2.5s` playback stall watchdog.
- **Player UI Renderer Clarity (`PlayerScreen`):**
  - Fixed `LaunchedEffect(settings.experimentalGpuNextEnabled)` to call `controller.setExperimentalGpuNext(...)` instead of forcing `userManualVoOverride = "gpu"` on initial load, so Auto (Eco) `mediacodec_embed` activates out of the box.
  - Top bar decoder badge displays **`Direct`** when `vo=mediacodec_embed` is active.
  - Decoder dialog adds an **`Auto (Eco)`** pill alongside **`Direct HW`**, **`GPU (Cool)`**, and **`GPU-Next`**, showing the active renderer live.
- **Deeper `mpv` CPU/GPU/Audio C-State Sleep & Background Wakeup Cuts:**
  - `MpvOptionsBuilder`: `deband=no`, `interpolation=no`, `gpu-shader-cache=yes`, `video-timing-offset=0.05`, `audio-buffer=0.5`, `hwdec-extra-frames=6`, `vd-lavc-fast=yes`, `ad-lavc-downmix=yes`, `sub-ass-force-margins=no`, `sub-ass-vsfilter-aspect-compat=no`, `cache-secs=20`, `demuxer-thread=yes`.
  - `MpvPlayerController`: relaxed idle `time-pos` UI updates (controls & Compose overlay subs hidden) from `1s` → **`2s` (`0.5 Hz`)**.
  - `TorrentEngine`: relaxed stats polling from `1s`/`3s` → **`1.5s` buffering / `5s` active**.
  - `TorrentEngineService`: throttled foreground notification updates from `2s` → **`5s`**.
  - `NuvioEngine`: lowered native event poll cadence from `100ms` → **`150ms`** (7.5× fewer JNI wakeups than original `20ms`).

### Preserved
- **Zero regressions** to all `v2.0.5`-verified features: Bit-Perfect USB-DAC audio (`Audiocular D07`), `Rich Cinema IEM` EQ, `Binaural Spatial`, `Night Mode / Dialogue Enhancement`, `200%` volume boost, stronger Video Effects presets & live Brightness/Contrast/Saturation sliders, daily `ngosang/trackerslist` tracker updates, zero built-in add-ons/plugins, and signed `< 50 MB` APKs.

### Tests & Docs
- Updated `MpvAudioAndOptionsTest` with assertions for all new low-power options, strict `hwdec=mediacodec` on `mediacodec_embed`, and `smartVideoOutputPicksDirectHwOnlyWhenClean` covering all 12 routing conditions.
- Bumped `versionCode` to `41` (`versionName = "2.0.6"`) and updated `PROGRESS.md`, `README.md`, and `docs/index.html`.

## [v2.0.5] - 2026-12-30

Fixes non-working **IEM/USB-DAC audio controls, Dialogue Enhancement, and `200%` volume boost**, makes **Video Effects presets & live Color/Saturation/Contrast controls visibly effective**, and trims **even more playback battery drain & heat**.

### Fixed (Audio: USB-C DAC, IEM Bass/Clarity, Dialogue Enhancement & `200%` Boost)
- **Removed dead `audiotrack-session-id` / Android `AudioEffect` attachment (`MpvPlayerController`):**
  - `mpv 0.40.0` `ao_audiotrack` does not honor `audiotrack-session-id`, so `Equalizer` and `LoudnessEnhancer` were attached to a silent empty session (doing nothing!) and falsely locked `mpv`'s real `volume` at `100%`.
- **Real Native `mpv` FFmpeg Audio DSP (`MpvOptionsBuilder.buildAudioFilterChain`, `MpvPlayerController`):**
  - Works identically on USB-C DACs (e.g., **Audiocular D07**), wired IEMs, Bluetooth, and speakers:
    - **`Pure Stereo` + `Night Mode OFF` + no boost:** `af=""` (zero-DSP pure bit-exact PCM path).
    - **`Rich Cinema IEM`:** Tight sub-bass (`55Hz +5 dB`, `110Hz +3 dB`), clean lower mids (`320Hz -1.2 dB`), vocal clarity (`2.8kHz +3 dB`), and airy treble (`8.5kHz +2.5 dB`) with gentle `-2 dB` headroom.
    - **`Binaural Spatial`:** Wide movie soundstage (`extrastereo=m=1.45`) with subtle warmth & vocal presence.
    - **`Night Mode / Dialogue Enhancement` (`Light` / `Medium` / `Strong`):** Real high-pass rumble cut, vocal band boost (`1.8kHz–3.8kHz`), and smooth `acompressor` leveling.
    - **Soft Limiter (`alimiter=limit=0.95`):** Automatically added whenever EQ or boost `> 100%` is active so bass stays crisp and loud with zero clipping.
  - Added `af` error auto-revert inside `logMessage()` so audio never mutes if a filter ever fails.
- **Real `50% → 200%` Volume Boost & Honest USB-DAC Status (`PlayerTuneOverlay`):**
  - Unlocked direct `mpv` `volume` up to **`200%` (`+6 dB`)** with a live slider and dB + % readout (`+6 dB · 200%`).
  - Added a clear note when a USB-C DAC is attached on firmware that doesn't expose Android 14 `MIXER_BEHAVIOR_BIT_PERFECT` (confirming clean unresampled PCM path is active).

### Fixed (Video Effects & Live Color Controls)
- **Visibly True-to-Name Presets (`MpvShaderGenerator`, `MpvPlayerController`):**
  - Re-tuned `Cinema HDR Punch`, `Enhance (low/medium/high)`, `Vivid colors`, `More contrast`, `Sharpen`, `Brighten dark scenes`, `Warm colors`, and `Black and white` so every preset makes an immediate, unmistakable difference at `50%–100%` intensity (with refined HDR guard `0.78`).
  - Switched `applyShaderNow()` to canonical **`change-list glsl-shaders set / clr`** and ensured `gpu-dumb-mode=no` is enforced right before loading any hook shader.
- **Live Color, Saturation & Contrast Sliders Inside `VideoEffectSheet` (`VideoEffectSheet`, `PlayerScreen`):**
  - Added compact **Brightness**, **Contrast**, and **Saturation** sliders (with tap-to-reset % readouts) directly inside the **`FX`** sheet alongside presets and Intensity.

### Improved (Even Lower Battery Drain & Zero Warmth)
- Added `msg-level=all=warn`, `osd-level=0`, `osc=no`, `load-scripts=no`, `sub-auto=no`, `audio-file-auto=no`, `demuxer-readahead-secs=10`, `audio-normalize-downmix=no`, `audio-resample-filter-size=8` in `MpvOptionsBuilder` (kills unused Lua VM, internal OSC/OSD compositor, verbose log formatting, startup probing, and excessive radio prefetch bursts).
- Deduplicated `brightness`/`contrast`/`saturation` writes in `MpvPlayerController.setPictureConfig()`.
- **Tests & Docs:** Updated `MpvAudioAndOptionsTest`, bumped `versionCode` to `40`, `versionName` to `2.0.5`, and updated `PROGRESS.md`, `README.md`, and `docs/index.html`.

## [v2.0.4] - 2026-12-30

Battery-saving & thermal optimization release bringing **`libmpv` playback power draw and phone temperature way down** toward VLC levels with **zero regressions** to any feature.

### Fixed (High Battery Drain & Overheating)
- **Zero-Copy Hardware Decoding Restored as Default (`MpvOptionsBuilder`, `Models`, `PlaybackSettingsScreen`, `PlayerScreen`):**
  - Switched `DecoderMode.AUTO` (`HW`) from `mediacodec-copy` back to **zero-copy `mediacodec,mediacodec-copy`**, eliminating continuous per-frame 1080p/4K CPU RAM copies and GPU re-uploads that caused heavy heat and battery drain in `v2.0.3`.
  - Kept **`Copy`** (`mediacodec-copy`) selectable for compatibility and as the automatic step-down inside the 2.5s stall watchdog.
- **Dynamic Single-Pass `gpu-dumb-mode=yes` & VLC-Style `Direct HW` (`MpvOptionsBuilder`, `MpvPlayerController`, `PlayerScreen`):**
  - Automatically enables **`gpu-dumb-mode=yes`** on `vo=gpu` whenever Video Effects are `OFF`, picture sliders are neutral, and content is SDR — eliminating intermediate FBO passes and heavy shader overhead. Automatically switches to `gpu-dumb-mode=no` the instant an FX shader, slider adjustment, or confirmed HDR stream is active.
  - Added an opt-in **`Direct HW`** (`vo=mediacodec_embed`) renderer pill in the player **Decoder** dialog, bypassing OpenGL ES completely straight to the hardware display compositor like VLC (lowest wattage & heat; falls back automatically via the watchdog if a codec isn't supported).
- **Lean, Cool `mpv` Options (`MpvOptionsBuilder`):**
  - Added `vd-lavc-dr=yes`, `vd-lavc-threads=4`, `ad-lavc-threads=2`, `opengl-pbo=no`, `hr-seek=default`, `cache-pause-wait=0`, removed unnecessary `demuxer-lavf-o=fflags=+genpts`, and trimmed demuxer caches (`12/6`–`32/16 MiB` loopback, `24/12`–`64/32 MiB` remote).
  - Tightened `isHdrStreamMetadata()` so SDR 10-bit / `Main 10` x265 releases no longer falsely trigger OLED HDR brightness boost or disable `gpu-dumb-mode`.
- **Cut Main-Thread, JNI & Compose Wakeups (`MpvPlayerController`, `PlayerScreen`):**
  - Fixed a bug where passing `playerState.positionMs` as a `remember()` key recreated `derivedStateOf` and re-ran subtitle cue lookup on every tick (now uses `rememberUpdatedState`).
  - Consolidated Auto-Skip Intro into a single 1Hz (`positionSec`) progress `LaunchedEffect`.
  - Gated `cache-buffering-state` and `demuxer-cache-time` behind `controlsVisibleHint`/`isBuffering` with 1s throttling, ignored tiny `< 0.1` `sig-peak` flicker before `mainHandler.post`, relaxed `time-pos` emissions to `1s` when HUD & Compose subtitles are hidden (`300ms` overlay / `250ms` controls), and added an early return before `text.trim()` in `logMessage()`.
- **Eliminated P2P Upload Radio TX Heat & Excess Polling (`TorrentEngine`, `NuvioEngine`):**
  - Replaced `NuvioUploadMode.Unlimited` with battery-friendly caps (**`Disabled`** on Soft, **`64 KiB/s`** on Balanced default, **`256 KiB/s`** on Fast).
  - Relaxed torrent stats polling (`500ms`/`1s` → **`1s`/`3s`**) and `NuvioEngine` JNI event polling (`20ms`/50Hz → **`100ms`/10Hz** — 5× fewer wakeups).
- **Tests & Docs:** Updated `MpvAudioAndOptionsTest` and `PlaybackSettingsAndLanguageTest`, bumped `versionCode` to `39`, `versionName` to `2.0.4`, and updated `PROGRESS.md`, `PROJECT.md`, `README.md`, and `docs/index.html`.

## [v2.0.3] - 2026-12-30

Stabilizes **`libmpv` video playback** (eliminating first-frame freezes, black screens, and seek stalls with automatic watchdog recovery) and dramatically accelerates **P2P torrent swarm discovery** with daily-updated **`ngosang/trackerslist` domain + IP-based public trackers**.

### Fixed
- **mpv First-Frame Freeze, Black Screen & Stutter (`MpvOptionsBuilder`, `MpvPlayerController`, `PlayerScreen`):**
  - Switched default hardware decoding back to safe compatible mode **`hwdec=mediacodec-copy`** (`HW (Compatible / mediacodec-copy)`), with a clean 3-way decoder selector: **`HW`** (`mediacodec-copy`), **`HW+`** (`mediacodec,mediacodec-copy` zero-copy), and **`SW`** (`no`).
  - Kept **`vo=gpu`** + **`gpu-context=android`** + **`opengl-es=yes`** as the stable default renderer and moved `vo=gpu-next` to an opt-in **`Experimental GPU-Next Renderer`** toggle in **Settings → Player** (OFF by default).
  - Enforced **`ao=audiotrack,opensles`** with `sanitizeAudioOutput()` automatically stripping any saved `aaudio` preference (preventing the upstream `aaudio` frame-freeze bug).
  - Initialized **`audio-spdif`** strictly empty (`""`) until `AudiophileAudioEngine` confirms HDMI/AVR output with no wired IEM, USB DAC, or Bluetooth headphones connected, eliminating audio-clock stalls on frame 1.
  - Added seek/sync hardening options: `force-window=yes`, `keep-open=no`, `hr-seek=yes`, `hr-seek-framedrop=yes`, `demuxer-lavf-o=fflags=+genpts`, `initial-audio-sync=yes`, `cache-pause-wait=1`, `target-contrast=inf`, and removed forced `display-fps-override`.
  - Explicitly sets `pause=false` after `MPV_EVENT_FILE_LOADED` (when not user-paused) and restores `force-window=yes`, `vo`, and `vid=auto` on `surfaceCreated()` so returning from background never leaves a black screen.
  - Added a **2.5s Playback Stall Watchdog** that automatically steps down `mediacodec` → `mediacodec-copy` → `no` and refreshes `vo=gpu` if `time-pos` fails to advance while unpaused and not buffering.
- **GLSL Shader Safety (`MpvShaderGenerator`, `MpvPlayerController`):**
  - Guarded `pow()` bases in `BRIGHTEN_DARK_SCENES` and `NIGHT_VISION` (`max(..., 0.0001)`) for strict GLES 3.0 compliance and added thread-safe automatic `glsl-shaders` clearing if `mpv` logs any shader/hook compile error.

### Added / Improved
- **Auto-Updated Public BitTorrent Tracker Manager (`TrackerListManager`, `TorrentEngine`, `SettingsScreen`):**
  - Fetches both **`ngosang/trackerslist` domain (`trackers_best.txt`)** and **IP-based (`trackers_best_ip.txt`)** tracker lists (with jsDelivr mirror fallbacks) at most once every 24 hours in the foreground (zero background battery drain), persisted locally in `SharedPreferences`.
  - Interleaves domain + IP trackers (bypassing ISP DNS blocks), preserves existing magnet `&tr=` entries and add-on trackers, deduplicates everything, and bundles **17 verified fallback trackers** plus `dht.aelitis.com:6881` so cold starts connect immediately.
  - Strictly caps merged magnet URIs at **`15,000` UTF-8 bytes** to stay under **Nuvio Engine `v0.1.9`**'s `16 KiB` limit.
  - Added a **`Public trackers (ngosang/trackerslist)`** status row (live domain/IP count + last-updated time) and **`Refresh Trackers`** button in **Settings → Torrent / Cache**.
  - *Note:* AritraFlix retains **Nuvio Engine `v0.1.9`** (with C++20 playback-aware piece scheduling, warm DHT state, and HTTP `206` range streaming) instead of `libtorrent4j` to preserve Android 15/16 Scudo/FUSE stability.
- **Tests & Docs:** Updated `MpvAudioAndOptionsTest`, added `TrackerListManagerTest`, bumped `versionCode` to `38`, `versionName` to `2.0.3`, and updated `PROGRESS.md`, `PROJECT.md`, `README.md`, and `docs/index.html`.

## [v2.0.2] - 2026-12-30

Hotfix fixing **P2P `"torrent metadata not ready"` stream failures**, **black-screen video playback** introduced in `v2.0.1`, and adding live **Video Renderer (`GPU` / `GPU-Next`)** switching inside the player.

### Fixed
- **P2P `"torrent metadata not ready"` recovery (`TorrentEngine`, `PlayerScreen`):**
  - Added `prepareStreamWithRecovery()` in `TorrentEngine` so stale entries in `knownTorrentIds` are automatically removed, re-added via `addMagnet()`, and awaited for `TorrentMetadataReady`, with brief backoff retries on transient native metadata-state races.
  - Updated the player error overlay to show **`Retry Stream`** (re-initializing the P2P stream) instead of the misleading **`Try Software Decode`** button when a P2P error occurs.
- **Black-screen video regression (`MpvOptionsBuilder`, `MpvPlayerController`):**
  - Restored zero-copy-first hardware decoding (`hwdec=mediacodec,mediacodec-copy`) for `AUTO` and `HARDWARE` modes (keeping `mediacodec-copy` on Pixel 11 Tensor G6 and `no` for `SOFTWARE`), fixing black screens where `mediacodec-copy` alone failed to present frames while subtitles continued rendering.
  - Replaced `profile=fast` with explicit safe GLES flags (`scale/dscale/cscale=bilinear`, `dither=no`, `correct-downscaling=no`, `linear-downscaling=no`, `sigmoid-upscaling=no`, `framedrop=vo`) to avoid Mali / 10-bit black-screen issues.
  - Updated `surfaceCreated()` to match `mpv-android`'s `BaseMPVView` sequence (`attachSurface`, `android-surface-size`, `setOptionString("force-window", "yes")`, and re-asserting `vo` cleanly).
  - Kept `ao=audiotrack,opensles` (never broken `libmpv 0.5.1` `aaudio`), lazy DSP audio effects, and native refresh-rate pacing.
- **Live Video Renderer switch (`MpvPlayerController`, `PlayerScreen`):**
  - Added `switchVideoOutput("gpu" | "gpu-next")` and a **Video Renderer** selector (`GPU (Stable)` / `GPU-Next (HDR)`) inside the in-player **Decoder Mode** dialog so users can switch renderers live in one tap.
- **Version & Docs:** Bumped `versionCode` to `37`, `versionName` to `2.0.2`.

## [v2.0.1] - 2026-12-30

Hotfix resolving the **single-frame playback freeze and stutter** reported in `v2.0.0` by fixing `libmpv 0.5.1` audio output, video output, hardware decoding, surface lifecycle ordering, external subtitle loading, and display refresh-rate pacing.

### Fixed
- **AudioTrack default replacing buggy `libmpv 0.5.1` AAudio (`MpvOptionsBuilder`, `MpvPlayerController`, `PlaybackSettingsScreen`):**
  - Switched `ao` from `aaudio,audiotrack` to `audiotrack,opensles` (and `audiotrack` on Samsung / System decoder mode) so broken `ao_aaudio` `reset()`/`set_pause()` paths no longer freeze video synced to the audio clock on frame 0 across Android 14–16 devices.
  - Removed `aaudio-session-id` and made Android `Equalizer` / `LoudnessEnhancer` attachment lazy (instantiated only when Night Mode, IEM voicing, or positive boost are enabled) to prevent interfering with normal stereo/PCM playback.
  - Deduplicated `audio-spdif` and `volume` property updates to avoid unnecessary mpv audio reloads.
- **Stable `vo=gpu` + `hdr-compute-peak=no` (`MpvOptionsBuilder`, `MpvPlayerController`):**
  - Switched video output from `gpu-next` (`libplacebo 7.351.0` missing the GL sync object leak fix) to battle-tested `vo=gpu` with `idle=yes`, `video-sync=audio`, and `display-fps-override` matching the device's real refresh rate.
  - Removed `target-colorspace-hint` and kept `hdr-compute-peak=no` across all HDR handling modes (`bt.2446a`, `hable`, `clip`) to eliminate GLES 3.0 stalls while preserving `//!HOOK MAIN` video effects and HDR tone-mapping.
- **Safe `mediacodec-copy` hardware decoding (`MpvOptionsBuilder`):**
  - Changed `AUTO` decoder mode to `mediacodec-copy` and `HARDWARE` mode to `mediacodec-copy,mediacodec` to avoid `mpv v0.40.0` `AImageReader` (`maxImages=5`) zero-copy surface-reconfig deadlocks during Portrait → Landscape transitions.
- **Surface-ready `loadfile` ordering & blocking `sub-add` removal (`MpvPlayerController`):**
  - Deferred initial `loadfile` until `surfaceCreated()` attaches the `Surface` (`wid`) and sets `android-surface-size`, prevented redundant `vo` reinitialization on first attach, and reset `start` to `"none"` on `MPV_EVENT_FILE_LOADED`.
  - Removed the blocking `sub-add` HTTP loop on `MPV_EVENT_FILE_LOADED` (external SRT/VTT/ASS tracks already render via Compose `StyledSubtitleOverlay`).
  - Added `MPVLib.LogObserver` forwarding warnings/errors to logcat (`AritraMpv`), added `subfont.ttf` system-font fallback, ensured unpause on `MPV_EVENT_PLAYBACK_RESTART` when not user-paused, skipped redundant empty `glsl-shaders` writes, and throttled `time-pos` before posting to the main thread.
- **Removed forced 60Hz refresh-rate cap & wired seekbar buffer (`PlayerScreen`):**
  - Removed `window.attributes.preferredRefreshRate = 60f` so 120Hz/LTPO displays smoothly match cinema cadence via `Surface.setFrameRate` without 3:2 pulldown judder.
  - Observed `demuxer-cache-time` (`INT64`) and wired `bufferedPositionMs` into `NetflixSeekBar` for non-P2P streams.
- **Tests & Docs:** Updated `MpvAudioAndOptionsTest` and `PlaybackSettingsAndLanguageTest` for `vo=gpu`, `audiotrack,opensles`, `mediacodec-copy`, `display-fps-override`, and `hdr-compute-peak=no`; bumped `versionCode` to `36` and `versionName` to `2.0.1`.

## [v2.0.0] - 2026-12-30

Major playback engine upgrade: migrates **AritraFlix** from **LibVLC (`3.7.8`)** to **`libmpv` (`dev.jdtech.mpv:libmpv:0.5.1` / `mpv 0.40.0` + `libplacebo 7.351.0` + `FFmpeg 7.1.1` + `libass 0.17.4`)** with Android 15/16+ 16 KB page-size compatibility (`useLegacyPackaging = false`, pure-Java `MPVLib` wrapper for Kotlin 2.0.21 & Android SDK 36 compatibility), while preserving every non-player feature, theme, add-on runtime, `AudiophileAudioEngine` (Bit-Perfect USB-DAC / IEM / HDMI passthrough safety), and gesture UX intact.

### Changed (Breaking Engine Migration)
- **Replaced LibVLC with `libmpv` (`dev.jdtech.mpv:libmpv:0.5.1`):**
  - Removed `org.videolan.android:libvlc-all:3.7.8`, `SafeLibVlcFactory`, `VlcPlayerController`, `VlcOptionsBuilder`, `VideoPictureEffects`, `VideoEffectShaderCompiler`, obsolete `hardwareSurfaceViewMode` toggle, and all `org.videolan.libvlc.**` ProGuard rules.
  - Added `MpvCallQueue` (serialized daemon thread with bounded reads & stuck-call circuit breaker), `MpvOptionsBuilder` (pure-Kotlin option builder using `kotlinx.serialization`), `MpvShaderGenerator` (native `mpv` / `libplacebo` `//!HOOK MAIN` + `//!BIND HOOKED` shader hooks), and `MpvPlayerController` (lifecycle-safe `SurfaceHolder.Callback` with double-detach crash guard, `AudioManager` focus, `content://` subtitle copying, HW→SW auto-fallback, and `Surface.setFrameRate` matching).
  - Updated `packaging { jniLibs { useLegacyPackaging = false } }` for Android 15/16+ 16 KB page-size compatibility.
  - Added ProGuard/R8 keep rules for `dev.jdtech.mpv.**` and `is.xyz.mpv.**`.
  - Renamed `DecoderMode.SOFTWARE` label to `"Software (FFmpeg/mpv)"`, `SubtitleFont.vlcFont` to `SubtitleFont.mpvFont`, and updated Settings copy (`"mpv Decoding"`, `libmpv` AudioTrack/AAudio subtitle, and About footer).
  - Updated `README.md`, `docs/index.html`, README feature/flow SVGs, `THIRD_PARTY_NOTICES.md`, `PROJECT.md`, and `PROGRESS.md` to reflect `libmpv`.

### Added / Improved
- **`gpu-next` HDR & Tone-Mapping:** Configures `vo=gpu-next` on `SurfaceView` with `target-colorspace-hint`, `bt.2446a` / `hable` / `clip` modes, `hdr-compute-peak=yes`, and live HDR color-parameter observation (`video-params/primaries`, `gamma`, `sig-peak`).
- **Native `//!HOOK MAIN` Video Effects & Direct `FX` Pill:** All 20 built-in presets, HDR oversaturation guard, and custom `vec3 customEffect(vec2 uv)` shaders run natively inside `mpv`/`libplacebo` on `MAIN` (before subtitles), keeping Apple Glass Compose subtitles crisp and isolated alongside `v1.8.2`'s direct `FX` pill and fixed `VideoEffectSheet` nesting.
- **Bit-Perfect USB-DAC / IEM & HDMI Passthrough Safety (`AudiophileAudioEngine` → `libmpv`):** Preserves `v1.8.1`'s USB-DAC `MIXER_BEHAVIOR_BIT_PERFECT` routing, wired-IEM HDMI passthrough auto-suppression, DRC/ReplayGain disable (`ad-lavc-ac3drc=0`, `replaygain=no`), pure `1.0x` path (`audio-pitch-correction=no` in Bit-Perfect mode), `Headphone / IEM Stereo Mode` (combined Night Mode + IEM `Equalizer`), and safe `100%` cap (`LoudnessEnhancer` + mpv `volume 0..200` fallback).
- **Device Workarounds & Aspect Fidelity:** Forces `audiotrack` on Samsung devices (avoiding AAudio seek freeze) and `mediacodec-copy` on Pixel 11 devices; preserves proportional `Auto` / `Fit` / `Fill` / `Zoom` / `16:9` / `Original` scaling via `panscan` / `video-zoom` / `video-aspect-override`.
- **Unit Tests:** Replaced legacy VLC/GL tests with `MpvAudioAndOptionsTest` and `MpvShaderGeneratorTest`, and migrated `AudiophileAudioEngineTest` and `PlaybackSettingsAndLanguageTest` to `MpvOptionsBuilder`.
- **Version:** Bumped `versionCode` to `35`, `versionName` to `2.0.0`.

## [v1.8.2] - 2026-12-29

Fixes the **black screen / flashing video playback regression** (audio and subtitles playing without video picture) by removing the unstable custom `GLSurfaceView` / `SurfaceTexture` renderer and restoring LibVLC's official **`VLCVideoLayout`** pipeline, powered by zero-conflict native HWUI **AGSL `RuntimeShader` / `RenderEffect`** video effects.

### Fixed
- **Black Screen / Flashing Frames (`VlcPlayerController`, `PlayerScreen`):**
  - Deleted `AritraVideoGlRenderer.kt`, custom `GLSurfaceView` / `AritraVideoGlContainer`, manual `GL_TEXTURE_EXTERNAL_OES` / `SurfaceTexture` creation, and manual `vlcVout.setVideoSurface(...)` calls.
  - Restored LibVLC's official `VLCVideoLayout` (`MATCH_PARENT`, `#000000` background) attached via `mediaPlayer.attachViews(layout, null, true, useTextureView = true)` with clean `detachViews()` on dispose and synced `MediaPlayer.ScaleType` (`Fit`, `Fill`, `16:9`, `Original`, `Zoom`, `Auto`).
  - Kept `SafeLibVlcFactory`, verified LibVLC 3.x flags (`--network-caching=1500`, `--file-caching=1000`, `--live-caching=1000`, `--drop-late-frames`, `--skip-frames`, `--no-stats`), per-media `media.setHWDecoderEnabled(hwEnabled, false)`, `Window.colorMode = COLOR_MODE_HDR`, Apple Glass subtitles, and the entire Bit-Perfect IEM / HDMI passthrough audio pipeline intact.
- **Unreachable `VideoEffectSheet` Fix (`PlayerScreen`):**
  - Moved `VideoEffectSheet` outside `AnimatedVisibility(visible = showAudioPanel)` and added a dedicated **`FX`** pill right next to **`Picture`** in the player top bar so users can directly open Intensity (`0%–100%`), Hold-to-Compare-Original, and Creative/Accessibility presets.

### Added
- **Native HWUI AGSL `RuntimeShader` / `RenderEffect` Video Effects (`VideoPictureEffects`):**
  - Targets `VLCVideoLayout`'s child `TextureView` directly via `RenderEffect.createRuntimeShaderEffect(shader, "inputShader")` on Android 13+ (API 33+), with automatic `try/catch (Throwable)` fallback to `ColorMatrixColorFilter` (API 31–32) and `Paint` hardware layer (API 30 & below) so video never goes black on any OEM GPU driver.
  - True per-pixel shaders with `uIntensity` (`0%–100%`) and `uIsHdr` oversaturation guard for `Cinema HDR Punch` (ACES filmic curve + `0.008` OLED black toe + 5-tap CAS), `Enhance (low/medium/high)`, `Vivid colors`, `More contrast`, `Sharpen`, `Brighten dark scenes`, `Old film`, `VHS tape`, `CRT TV`, `Night vision`, and `Thermal camera`, plus smooth intensity-blended `ColorMatrix` fast paths for `Warm colors`, `Black and white`, and `Deuteranopia / Protanopia / Tritanopia`.
  - Pure `vlcVideoLayout.scaleX = -zoom` for **Horizontal mirror** (subtitles and player HUD stay normal).
  - Instant **Hold to Compare Original** bypassing `RenderEffect` and mirror transform while pressed.
- **`Hardware SurfaceView Mode (Native HDR Bypass)` Toggle (`Settings → Playback`):**
  - Opt-in toggle (OFF by default so `TextureView` + live GPU Video Effects work out of the box) that switches LibVLC to `useTextureView = false` for raw `SurfaceView` HDR10 passthrough; shows a bypass notice inside `VideoEffectSheet` when active.
- Updated `VideoPictureEffectsTest` for pure-transform `HORIZONTAL_MIRROR` and `uIntensity` blending.

### Changed
- Bumped `versionCode` to `34`, `versionName` to `1.8.2`.

## [v1.8.1] - 2026-12-29

Fixes the critical **`Failed to initialize LibVLC GL player: can't create LibVLC instance`** playback crash introduced in `v1.8.0` while keeping the entire live **GLES 3.0 Video Effect Shader Engine** intact, and adds a **Bit-Perfect / Audiophile IEM Audio & Digital Passthrough Pipeline**.

### Fixed
- **`can't create LibVLC instance` Playback Crash (`VlcOptionsBuilder`, `SafeLibVlcFactory`, `VlcPlayerController`):**
  - Stripped unsupported / LibVLC-4.0-only CLI flags rejected by LibVLC 3.x on Android (`--gl-tone-mapping=hable`, `--avcodec-hw=any`, `--aout=audiotrack` / `opensles,audiotrack`, `--clock-jitter=0`, `--avcodec-fast`, `--freetype-*`, `--sub-margin=*`, and per-media `:codec=` / `:mediacodec-dr` strings).
  - Kept HDR-to-SDR filmic tone mapping cleanly inside `VideoEffectShaderCompiler`'s GLSL ES 3.0 fragment shader (`uIsHdr` + `applyAcesToneMap`).
  - Configured hardware/software decoding cleanly per-media via `media.setHWDecoderEnabled(hwEnabled, false)`.
  - Added 3-tier `SafeLibVlcFactory.create(...)`: Tier 1 (verified 3.x + safe AudioTrack/DRC flags) → Tier 2 (`buildCoreLibVlcOptions`) → Tier 3 (bare `ArrayList<String>()`), so playback never dead-ends on an initialization error.
  - Added `surface.isValid` guard before `vlcVout.setVideoSurface`, `OnLayoutChangeListener` window-size updates, safe `TextureView` → `SurfaceView` fallback in `attachViewsSafely`, and automatic `AritraVideoGlView` (`onEglUnavailable`) → `VLCVideoLayout` fallback when an OpenGL ES 3.0 EGLConfig is unavailable on a device.

### Added
- **Bit-Perfect / Audiophile IEM Audio & Digital Passthrough Pipeline (`AudiophileAudioEngine`, `PlayerTuneOverlay`, `PlaybackSettingsScreen`):**
  - **Bit-Perfect USB-DAC Mode (Android 14+ / API 34+):** Detects attached USB audio devices (`TYPE_USB_DEVICE` / `TYPE_USB_HEADSET`) and requests `AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT` with `USAGE_MEDIA` + `CONTENT_TYPE_MOVIE` to bypass Android's system resampler/mixer, restoring defaults cleanly on disconnect or player exit.
  - **Lossless Wired IEM & Headphone Sound:** Verified `--aout=android_audiotrack` output with DRC & ReplayGain disabled (`--no-a52-dynrng`, `--audio-replay-gain-mode=none`), pure `1.0x` playback speed path omitting `--audio-time-stretch` in Bit-Perfect mode, and zero-clipping `100%` max cap (`Volume Boost (up to 200%)` OFF by default).
  - **Headphone / IEM Stereo Mode:** Choose between `Pure Stereo (Bit-Perfect)` (uncolored bypass), `Rich Cinema IEM` (native LibVLC `Equalizer` with `-2.5 dB` preamp headroom), and `Binaural / Headphone Spatial` (Android `Spatializer` when supported or gentle stereo staging with `-2.0 dB` headroom).
  - **Digital Audio Passthrough (HDMI / AVR) with Wired-IEM Safety:** Explicit toggle with helper guidance; auto-suppresses raw IEC61937 bitstream passthrough whenever wired headphones, Bluetooth, or USB DACs are connected so users never hear static bursts, and supports hot-switching in both GL and legacy player paths.
  - **Live Status Badges & Quick Controls:** Added Output Mode card (`Bit-Perfect USB Active`, `Hi-Res PCM Direct`, `Hi-Res PCM`, `HDMI Passthrough`, `Bluetooth Stereo`), safety-override banner, `Bit-Perfect ON/OFF`, and `Safe 100% Cap / Boost 200% ON` pills in the in-player Audio sheet and `Audio Output` row in `Stream Info`.
- Added `AudiophileAudioEngineTest` and updated `VlcAudioAndOptionsTest`, `PlaybackSettingsAndLanguageTest`, and `VideoEffectShaderCompilerTest` for verified LibVLC 3.x flags while preserving all 21 GL shader presets.

### Changed
- Bumped `versionCode` to `33`, `versionName` to `1.8.1`.

## [v1.8.0] - 2026-12-29

Adds a **GPU-accelerated OpenGL ES 3.0 Video Effect Shader Engine**, **Cinema-Grade HDR / ACES Filmic Tone-Mapping**, and **Frame-Rate Matching** for stutter-free playback — all running live without reloading LibVLC or distorting subtitles.

### Added
- **OpenGL ES 3.0 Video Renderer (`AritraVideoGlRenderer` / `AritraVideoGlView`):**
  - Renders LibVLC frames through `GL_TEXTURE_EXTERNAL_OES` → `SurfaceTexture` → `Surface` with lazy on-demand rendering (`RENDERMODE_WHEN_DIRTY`) driven by `setOnFrameAvailableListener` (continuous ticks only when playing an animated `uTime` effect).
  - Prefers 10-bit `RGBA1010102` EGL config on HDR-capable displays with automatic `RGBA8888` fallback.
  - Handles `Fit`, `Fill`, `Zoom`, `16:9`, `Original`, and `Auto` aspect ratios directly in the GL vertex shader using exact `visibleWidth`, `visibleHeight`, and SAR dimensions.
  - Keeps Compose Apple Glass subtitles layered cleanly above the GL surface so effects never tint, sharpen, or mirror subtitles.
- **Modular GLSL ES 3.0 Shader Engine (`VideoEffectShaderCompiler`):**
  - Exposes Morphe-compatible uniforms (`uTex`, `uResolution`, `uTexelSize`, `uTime`, `uIntensity`, `uIsHdr`) and built-in helpers (`pick`, `luma`, `centered`, `uncentered`, `rotate`, skin-tone-safe `applyVibrance`, `applyFilmicContrast`, 5-tap FidelityFX-style `applyCAS`, and linear-light `applyAcesToneMap` with `0.008` OLED toe).
  - Automatic **HDR Oversaturation Guard** attenuating saturation/vibrance & contrast gain by 40% on HDR streams.
  - 20 built-in presets grouped into **Picture Enhancement** (`None`, `Cinema HDR Punch`, `Enhance (low/medium/high)`, `Vivid colors`, `More contrast`, `Sharpen`, `Brighten dark scenes`, `Warm colors`), **Accessibility & Utility** (`Black and white`, `Horizontal mirror`, `Deuteranopia`, `Protanopia`, `Tritanopia`), and **Creative / Fun** (`Old film`, `VHS tape`, `CRT TV`, `Night vision`, `Thermal camera`).
  - Atomic hot-swap program compilation & caching on the GL thread with automatic safe fallback to `None` on compile errors.
- **In-Player "Video effect" Sheet (`VideoEffectSheet`):**
  - Sparkle/auto-fix button in the player bottom bar with active accent dot.
  - Right-side frosted Material 3 Expressive sheet (adapting to all 7 app themes) with **Hold to Preview Original** comparison button, live **Intensity (`0%–100%`)** pill slider, collapsible Creative section, custom shader list, checkmarks, and haptic feedback.
- **HDR & Custom Shader Settings (`Settings → Playback`):**
  - **HDR Handling Mode** (`Auto`, `Filmic Tone-Map (OLED Punch)`, `Native HDR Passthrough`).
  - **Remember Last Video Effect** toggle.
  - **Edit Video Effects** dialog (`CustomVideoEffectsDialog`) to add, edit, rename, and delete custom `vec3 customEffect(vec2 uv)` GLSL shaders with live syntax validation and one-tap **Copy AI Prompt Template**.

### Improved
- **Stutter-Free Playback & HDR Pipeline (`VlcOptionsBuilder`, `VlcPlayerController`):**
  - Automatic HDR stream detection (`isHdrContent`) from LibVLC video track metadata and filename hints.
  - Requests native `ActivityInfo.COLOR_MODE_HDR` window color mode on supported displays when HDR mode permits.
  - Frame-rate matching via `Surface.setFrameRate(fps, FRAME_RATE_COMPATIBILITY_FIXED_SOURCE, CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS)` on Android 11+.
  - Added `--avcodec-hw=any`, `--audio-time-stretch`, `--drop-late-frames`, `--skip-frames`, and `--gl-tone-mapping=hable` LibVLC flags.
- Added unit tests in `VideoEffectShaderCompilerTest`.

### Changed
- Bumped `versionCode` to `32`, `versionName` to `1.8.0`.

## [v1.7.6] - 2026-12-29

Replaces piecemeal Cloudstream3 `.cs3` patching with a **comprehensive JVM bytecode-verified runtime upgrade** audited directly against all **104 plugins** in `phisher98/cloudstream-extensions-phisher` (while keeping **zero built-in add-ons or plugins**).

### Fixed
- **`kotlinx.coroutines.BuildersKt.runBlockingK` / `runBlockingK$default` crash (`VegaMovies`, `Anichi`, `Bollyflix`, `BanglaPlex`, `MoviesDrive`, etc.):**
  - Added an AGP ASM bytecode transform (`CoroutinesCompatAsmFactory` in `app/build.gradle.kts`) that injects `BuildersKt.runBlockingK`, `BuildersKt.runBlockingK$default`, `Job.cancel$default`, and `SendChannel.close$default` delegating directly to the existing `kotlinx-coroutines` 1.9.0 implementations (skipped automatically if coroutines is later upgraded to 1.11+).
- **`Plugin.registerExtractorAPI(ExtractorApi)` missing typed overload (56+ plugins):** Added exact `ExtractorApi` overload alongside `Any?`, plus `PluginData`, `SitePlugin`, `PluginWrapper`, `PluginManager`, and `RepositoryManager` shims.
- **Full `MainAPIKt` / `LoadResponse` / `Episode` / `SearchResponse` / `SubtitleFile` upstream alignment:**
  - Added `ProviderType`, `VPNStatus`, `SimklSyncServices`, `TrailerData`, `NextAiring`, `LiveSearchResponse`, `LiveStreamLoadResponse`, `base64Encode`, `fixTitle`, `getDurationFromString`, `imdbUrlToIdNullable`, `addQuality`, `Episode.addDate(Date?)`, `EpisodeResponse` interface + `addSeasonNames`, `AnimeSearchResponse.addDubStatus`/`addSub`/`addDub`, `newLiveSearchResponse`, `newLiveStreamLoadResponse`, generic `newMovieLoadResponse(..., data: T)`, `newHomePageResponse(MainPageRequest, ...)`, `Score.from10(Float?)`/`from100(Int?)`, `SubtitleFile.headers` mutability, and `Episode` constructor/copy parameter order.
  - Added `LoadResponse` properties (`contentRating`, `logoUrl`, `comingSoon`, `syncData`, `trailers`, `uniqueUrl`) and companion helpers (`addImdbId`, `addImdbUrl`, `addTMDbId`, `addMalId`, `addAniListId`, `addSimklId`, `addKitsuId`, `get*Id`, `addActorNames`/`addActorsOnly`/`addActorsRole`, `addScore(raw, max)`).
  - Upgraded `APIHolder` (`AtomicMutableList`, `capitalize`, `addPluginMapping`, `removePluginMapping`, `getApiFromNameNull`, `getApiFromUrlNull`, `getCaptchaToken`), `CommonActivity.showToast`, `MainAPI` metadata/timeout properties and `search(query, page)`.
- **NiceHttp / Network / Utils / Extractors / MetaProviders / Sync / Subtitles:**
  - Added `NiceResponse(okhttpResponse, parser)`, `NiceResponse.body`/`textLarge`, `Requests.put`/`delete`, `Session`, `CloudflareKiller.getCookieHeaders`, and `WebViewResolver.Companion.getWebViewUserAgent` + `resolveUsingWebView`.
  - Added `ExtractorLink` 9-arg ctor, `DrmExtractorLink`, `ExtractorLinkPlayList`, `newDrmExtractorLink`, 3-arg `loadExtractor`, `getPacked`, `getAndUnpack`, `httpsify`, `ExtractorApi.fixUrl`, `DataStore.getDefaultSharedPrefs`/`getFolderName`, `Coroutines`, `AtomicList`/`AtomicMutableList`, `Event`, `MainActivity` event companion, `SubtitleHelper`, `StringUtils`, `UiText`, `UIHelper`, `AppContextUtils`, `DataStoreHelper`, `ParCollectionsKt.runAllAsync`/`apmap`, and `ArchComponentExtKt.safe`/`safeAsync`/`launchSafe`.
  - Added all 23 missing base extractor shims (`Voe`, `FileMoon`, `FilemoonV2`, `MixDrop`, `MixDropAg`, `Mp4Upload`, `DoodLaExtractor`, `DoodLiExtractor`, `DoodYtExtractor`, `Vidmolyme`, `Vidmolyto`, `Vidmolybiz`, `LuluStream`, `Krakenfiles`, `EmturbovidExtractor`, `OkRuHTTP`, `OkRuSSL`, `VidHidePro3`, `VidHidePro6`, `Upstream`, `StreamSB8`, `Jeniusplay`, `Streamlare`), OpenSSL/CryptoJS `AesHelper`, `TmdbProvider`, `TraktProvider`, and sync/subtitle API shims (`SyncIdName`, `AccountManager`, `AniListApi`, `SubtitleAPI`, `Addic7ed`, `AbstractSubtitleEntities`, `SubtitleResource`).
- **Missing Third-Party Dependencies/Shims:** Added `com.google.code.gson:gson:2.11.0`, zero-dependency `io.ktor.http` (`Url`, `URLProtocol`, `Parameters`, `CodecsKt`, `HttpUrlEncodedKt`), and `com.fleeksoft.ksoup` wrappers over `org.jsoup`.
- **CloudstreamPluginHost:** Added `search(query, 1)` fallback and `LiveStreamLoadResponse` handling.
- **R8/ProGuard Hardening:** Kept `com.lagradost.cloudstream3.**`, `com.lagradost.nicehttp.**`, `kotlinx.coroutines.BuildersKt*`, `kotlinx.coroutines.Job$**`, `kotlinx.coroutines.CompletableJob`, `kotlin.*` packages, `okhttp3.**`, `okio.**`, `org.jsoup.**`, `com.google.gson.**`, `io.ktor.http.**`, `com.fleeksoft.ksoup.**`, and `kotlinx.serialization.**`.

### Changed
- Bumped `versionCode` to `31`, `versionName` to `1.7.6`.
- Expanded `CloudstreamHostCompatTest` and `CloudstreamProguardRulesTest`.

## [v1.7.5] - 2026-12-29

Fixes **`No field Companion of type Lkotlin/Result$Companion;`** when enabling plugins from the **phisher98 Cloudstream repository** (`BanglaPlex`, `Bollyflix`, `Cinefreak`, `Zinkmovies`, and other `.cs3` extensions) in R8-shrunk release builds.

### Fixed
- **R8 stripping `kotlin.Result$Companion` and dynamic `.cs3` runtime APIs (`app/proguard-rules.pro`):**
  - Added `-keep class kotlin.Result$Companion { *; }` so R8 retains the `public static final Companion` field on `kotlin.Result`.
  - Audited 7 real `phisher98` `.cs3` DEX archives (`BanglaPlex`, `BapPhim`, `Bollyflix`, `Cinefreak`, `Cinemacity`, `ZDKSerials`, `Zinkmovies`) and added keep rules for all referenced `kotlin.*` (`Lazy`, `LazyKt`, `NoWhenBranchMatchedException`, `IntIterator`, `HashMap`, `CharsKt`, `Regex$Companion`, `RegexOption`, `ranges.**`, `enums.**`, `time.**`, `MathKt`, `reflect.**`, `coroutines.**`, `StringCompanionObject`, `MagicApiIntrinsics`), `kotlinx.coroutines.*` (`AwaitKt`, `CoroutineScopeKt`, `TimeoutKt`, `channels.**`, `flow.*`, `sync.**`, `GlobalScope`, `SupervisorKt`, etc.), `kotlinx.serialization.*`, and `okhttp3.*` (`CookieJar`, `MultipartBody`, `Response$Builder`, `ResponseBody$Companion`) classes/interfaces.
- **Missing Cloudstream3 host shims:** Added `StreamTape` and `Vtbe` extractor shims (`CommonExtractors.kt`), `WebViewResolver` pass-through interceptor (`network/WebViewResolver.kt`), and `SeasonData` / `EpisodeResponse` models (`CloudstreamCompat.kt`).

### Added
- `CloudstreamProguardRulesTest` unit test asserting critical dynamic `.cs3` R8 keep rules stay present.

### Changed
- Bumped `versionCode` to `30`, `versionName` to `1.7.5`.

## [v1.7.4] - 2026-12-29

Fixes **`No static method mainPageOf(...)`** and completes **36 missing Cloudstream3 host API signatures** discovered by cross-checking `AritraFlix-v1.7.3` bytecode directly against real `.cs3` plugins (`AllMovieLandProvider`, `Anichi`, `Bollyflix`, `MultiMoviesProvider`, `SuperStream`, `VegaMovies`).

### Fixed
- **Full Cloudstream3 `MainAPIKt` / `MainAPI` / `NiceHttp` / `ExtractorApiKt` Binary Compatibility:**
  - Added `MainAPIKt.mainPageOf(vararg Pair<String, String>): List<MainPageData>`, `fixUrl`, `fixUrlNull`, `base64Decode`, `base64DecodeArray`, `getJson()`, `getMapper()` (`JsonMapper`), `getQualityFromString`, `Episode.addDate`, `newSubtitleFile`, `AnimeLoadResponse.addEpisodes`, `newAnimeLoadResponse`, `newHomePageResponse` overloads, `newSearchResponseList`, and `toNewSearchResponseList`.
  - Added `MainAPI.Companion.settingsForProvider` (`SettingsJson`), `MainAPI.mainPage`, `MovieLoadResponse.contentRating`/`logoUrl`, `TvSeriesLoadResponse.contentRating`/`logoUrl`/`showStatus`, `AnimeLoadResponse`, `DubStatus`, `SearchResponseList`, `APIHolder`, `ErrorLoadingException`, `CommonActivity`, and `CloudStreamApp.getContext()` (removed `@JvmField` which suppressed the getter).
  - Added `Score.Companion.from10(Double?)`, `LoadResponse.Companion.addTMDbId(String?)`, and `suspend addTrailer(...)` overloads with exact `$default` JVM signatures.
  - Added `MainActivityKt.app` (lazy shared `Requests` wired to AritraFlix's `OkHttpClient`), `ParCollectionsKt` (`amap`, `amapIndexed`), `ArchComponentExtKt` (`logError`, `safeApiCall`), and `CloudflareKiller` pass-through interceptor.
  - Updated `NiceHttp.Requests`: added `head(...)` and added `files: List<Any>` to `post(...)` so `head$default` and `post$default` match NiceHttp bytecode signatures exactly.
  - Added `ExtractorApiKt.INFER_TYPE`, `getQualityFromName`, live `loadExtractor(...)` dispatch via `ExtractorRegistry` (wired to `Plugin.registerExtractorAPI`), `DataStore.getSharedPrefs`, `M3u8Helper.Companion.generateM3u8`, pure-Kotlin Dean Edwards `JsUnpacker`, and `VidhideExtractor` shim.
  - Added `AnimeLoadResponse` episode extraction inside `CloudstreamPluginHost.fetchStreamsFromProvider` and `kotlinx.serialization.json.Json` keep rule in `proguard-rules.pro`.

### Added
- Unit tests in `CloudstreamHostCompatTest` verifying `mainPageOf`, `fixUrlNull`, quality parsers, `json`/`mapper`, `M3u8Helper`, and `JsUnpacker`.

### Changed
- Bumped `versionCode` to `29`, `versionName` to `1.7.4`.
- Updated `README.md` and `docs/index.html` references to `v1.7.4`.

## [v1.7.3] - 2026-12-29

Removes **all built-in add-ons, default catalogs, and hardcoded fallback sources** so fresh installs start completely clean, fixes **`ClassNotFoundException`** when loading modern Cloudstream3 `.cs3` plugins (such as `com.phisher98.AllMovieLandProviderPlugin`), and fixes vertical wrapping on plugin card badges.

### Removed
- **Zero Built-In Add-ons, Catalogs, or Fallbacks:**
  - Removed default `Nuvio Catalog` seeding (`ensureDefaultAddonSeeded`, `DEFAULT_HOME_CATALOG_*`), `PUBLIC_CINEMETA_BASE_URL` search/metadata fallbacks, and `PUBLIC_OPENSUBTITLES_V3_BASE_URL` subtitle fallback from `Constants`, `AddonRepository`, `AddonRepositoryImpl`, and `AddonsViewModel`.
  - Replaced `AppModule`'s Retrofit `AddonApi` base URL placeholder with `https://localhost/`.
  - Removed the `DEFAULT` badge restriction so every user-added add-on can be deleted cleanly, clearing stale home/meta/search/stream caches.
  - Added a friendly empty-state card in **Add-ons** and updated the **Home** empty message inviting users to manually paste `https://`, `cloudstreamrepo://`, `stremio://`, `repo.json`, `plugins.json`, or `.cs3` URLs.

### Fixed
- **Cloudstream3 `.cs3` `ClassNotFoundException` (`BasePlugin` + `Cs3ArchiveInspector`):**
  - Added `com.lagradost.cloudstream3.plugins.BasePlugin` (with 0-arg `load()` bridging `Plugin`), `ShowStatus`, `CloudStreamApp`, `LoadResponse.Companion`, `ExtractorApi`, `DataStore`, and common extractor base shims (`ByseSX`, `Filesim`, `PixelDrain`, `StreamSB`, `StreamWishExtractor`, `VidHidePro`, `VidStack`, `Vidmoly`) so modern plugins (including `AllMovieLandProvider` v31) load cleanly without `ClassNotFoundException` or `NoClassDefFoundError`.
  - Added pure JVM-testable `Cs3ArchiveInspector`: validates `classes.dex` exists and has valid DEX magic bytes inside `ZipFile(pluginFile)` (deleting invalid/corrupted files and returning `"Invalid plugin archive"`), extracts the exact `pluginClassName` from `manifest.json` (never guessing or appending `Plugin`), and falls back to pure `classes.dex` header parsing only when `manifest.json` omits it.
  - Enforced Android 14+ (API 34+) W^X read-only rule (`setReadOnly()`) before `DexClassLoader`, using `context.codeCacheDir` and `context.classLoader`.
  - Wrapped class loading/instantiation in defensive `try/catch` blocks (`ClassNotFoundException`, `NoClassDefFoundError`, `SecurityException`, `NoSuchMethodException`, `InvocationTargetException`, `Throwable`) and surfaced neat per-plugin `"Load error"` badges in **Add-ons** without crashing or blocking other plugins.
  - Supported `BasePlugin` (`load()`), legacy `Plugin` (`load(context)`), and direct `MainAPI` classes; added `cloudstreamrepo://` normalization in `CloudstreamJsonParser` and `AddonsViewModel`.
  - Called `beforeUnload()` safely when removing a repository and verified cached `.cs3` / `.tmp` files and database entries are deleted cleanly.
- **Plugin Card Badge Wrap:** Added `Modifier.weight(1f, fill = false)` on plugin names and `maxLines = 1, softWrap = false` with tighter `4.dp` horizontal padding in `AddonBadgePill` so language tags (e.g., `HI`) next to version tags (e.g., `v31`) always render cleanly on one line.

### Added
- Unit tests in `Cs3ArchiveInspectorTest` (manifest extraction, DEX fallback scan, missing `classes.dex`, corrupt ZIP) and `cloudstreamrepo://` normalization test in `CloudstreamJsonParserTest`.

### Changed
- Bumped `versionCode` to `28`, `versionName` to `1.7.3`.
- Updated `README.md` and `docs/index.html` references to `v1.7.3`.

## [v1.7.2] - 2026-12-29

Removes the built-in **NetMirror** provider completely so **zero streaming providers are built into the app**, hardens the universal **Add-ons & Repository** installer for any **Nuvio, Stremio, Cloudstream, GitHub, HTTPS, or bundle add-on/plugin**, and polishes the **GPU-composited, battery-friendly animation engine** — keeping APK size well **under 50 MB** with zero broken features.

### Removed
- **Built-in NetMirror Provider Removed:** Deleted `NetMirrorClient`, `NetMirrorPreferences`, `NetMirrorParserTest`, and the built-in `NetMirror` card from **Add-ons** so AritraFlix ships with **zero built-in streaming providers**. Install any provider or repository you choose via **Add-ons**.

### Improved
- **Universal Single-Fetch Add-ons & Repository Installer (`AddonsViewModel` / `CloudstreamJsonParser`)**
  - Single-fetch auto-detection eliminates redundant double-downloads (faster installation and fewer radio wakeups).
  - Supports **Nuvio & Stremio** HTTP add-on manifests (`manifest.json`, `stremio://`, base URLs).
  - Supports **Cloudstream3** repositories (`repo.json`, `pluginLists`, inline `plugins` arrays, relative URL resolution), `plugins.json` arrays, and direct `.cs3` plugin URLs with per-plugin and per-provider `Switch` toggles.
  - Auto-converts **GitHub `/blob/` links** to `raw.githubusercontent.com` raw URLs.
  - Supports **multi-add-on repository bundles** (`{"addons": [...]}`) installing up to 25 add-ons in parallel.
  - Kept Kotlin stdlib (`SetsKt`, `CollectionsKt`, `MapsKt`, `ComparisonsKt`, `StringsKt`, etc.), `SpillingKt`, OkHttp, Jackson, and Jsoup R8 keep rules intact so Cloudstream `.cs3` plugins execute cleanly without crashing.
- **Battery-Friendly, Smooth Animation Engine**
  - Moved `HomeSkeleton` shimmer onto a GPU `graphicsLayer` alpha pass (zero per-frame recomposition).
  - Clipped frosted-glass blur under-layers inside `AritraThemeContainers` to prevent edge bleed and reduce GPU fill-rate waste.
  - Upgraded `AddonsScreen` expand/collapse transitions to crisp, non-bouncy damped springs (`Spring.DampingRatioNoBouncy`) that settle quickly with zero wasted frames.
  - Kept `PlayerScreen`'s `60Hz` playback refresh-rate drop (restoring previous refresh rate on exit), tuned Coil `ImageLoader`, and R8 shrinking.

### Changed
- Bumped `versionCode` to `27`, `versionName` to `1.7.2`.
- Updated `README.md` and `docs/index.html` references to `v1.7.2`.

## [v1.7.1] - 2026-12-29

Fixes the **`Failed resolution of: Lkotlin/collections/SetsKt;`** crash when enabling `Netmirror.cs3` (and other Cloudstream3 `.cs3` plugins) under R8, adds a **native built-in NetMirror integration** (Netflix, Prime Video, Hotstar, Disney+ with individual provider toggles & 1080p multi-audio HLS), and adds **60Hz playback refresh-rate thermal hygiene** inspired by [smartworldarafath/Netmirror](https://github.com/smartworldarafath/Netmirror).

### Fixed
- **Cloudstream `.cs3` R8 Crash (`SetsKt` & `SpillingKt`)**
  - Added targeted ProGuard `-keep` rules for Kotlin stdlib runtime classes (`CollectionsKt`, `MapsKt`, `SetsKt`, `ArraysKt`, `StringsKt`, `Regex`, `RangesKt`, `SequencesKt`, `CloseableKt`, `Pair`, `Triple`, `TuplesKt`, `ResultKt`, `Intrinsics`, `Reflection`, `Boxing`, `ContinuationImpl`, `SuspendLambda`, etc.) and `okhttp3.*` classes invoked dynamically by `.cs3` bytecode.
  - Added forward-compatibility shim `kotlin.coroutines.jvm.internal.SpillingKt` so `.cs3` plugins compiled with Kotlin 2.2+ (such as `Netmirror.cs3` v47) execute seamlessly on AritraFlix's `kotlin-stdlib:2.0.21`.

### Added
- **Built-in Native NetMirror Providers (`NetMirrorClient` / `NetMirrorPreferences`)**
  - Native, zero-DEX-overhead integration supporting **Netflix**, **Prime Video**, **Hotstar**, and **Disney+** with **individual `Switch` toggles** right inside the **Add-ons** screen (plus master toggle and Enable All / Disable All).
  - Resolves the live NewTV API host dynamically via `checknewtv.php` discovery endpoints with cached fallback.
  - Supports movies and multi-season TV series (`search.php` → `post.php` → `episodes.php` → `player.php`), inspects `#EXTM3U` master playlists to surface accurate max resolution (`1080p`/`720p`) and **Multi-Audio / Subs** tags, and avoids duplicate entries when `Netmirror.cs3` is also enabled.
  - Pure HTTP/JSON client — zero cookie scraping, zero CAPTCHA bypass.
  - Added `NetMirrorParserTest` covering discovery decoding, search matching, multi-season TV episodes, player links, Disney+ filtering, and HLS master playlist parsing.

### Improved
- **Battery & Thermal Refresh-Rate Hygiene (Player)**
  - Requests `60Hz` (`preferredRefreshRate = 60f`) while video playback is active to reduce display/GPU power draw and heat on `90Hz`/`120Hz`/`144Hz` panels, automatically restoring the previous refresh rate on exit (inspired by `smartworldarafath/Netmirror/PERFORMANCE_THERMAL_RULES.md`).

### Changed
- Bumped `versionCode` to `26`, `versionName` to `1.7.1`.
- Updated `README.md` and `docs/index.html` references to `v1.7.1`.

## [v1.7.0] - 2026-12-29

Major release adding **Cloudstream3 repository & `.cs3` plugin support** with **individual per-plugin and per-provider toggles**, **R8 code & resource shrinking** bringing signed APKs well **under 50 MB** (down from `80.8 MB`), and **GPU/battery optimizations** — preserving 100% of every feature from `v1.6.7` (all 7 Material 3 Expressive themes, Morphe display presets, LibVLC `3.7.8`, Nuvio Engine `v0.1.9`, Google Drive Cloud Sync, Trakt/Simkl, TMDB enrichment, and foreground sync).

### Added
- **Cloudstream Repositories & `.cs3` Plugin Support (Add-ons Section)**
  - Unified Add-ons input bar auto-detects **Stremio/Nuvio manifests**, **Cloudstream repository manifests** (e.g. `https://raw.githubusercontent.com/Sushan64/NetMirror-Extension/refs/heads/builds/Netflix.json`), direct `plugins.json` lists, and direct `.cs3` plugin URLs.
  - Lightweight, binary-compatible **Cloudstream3 host runtime** (`com.lagradost.cloudstream3.*`, `MainAPIKt`, `ExtractorApiKt`, `NiceHttp`, `Log`) backed by AritraFlix's shared `OkHttpClient`, Jackson Kotlin, and Jsoup.
  - Android 14+ (API 34+) W^X compliant `.cs3` downloader & `DexClassLoader` (`setReadOnly()`, ZIP structure & SHA-256 `fileHash` verification, collision-safe hashed filenames).
  - Non-destructive Room v4 migration (`MIGRATION_3_4`) adding `cloudstream_repos` and `cloudstream_plugins` tables while preserving all existing add-ons, watchlists, playlists, resume states, watch stats, and profile data.
  - **Individual Plugin & Provider Toggles:**
    - Search/filter plugins inside large repositories, plus **Enable All / Disable All** controls.
    - Multi-provider plugins (e.g. `NetMirror` registering 4 providers) expose **individual `Switch` toggles** for every provider, plus **Enable all / Disable all** quick controls.
    - Enabled Cloudstream providers run in parallel (`14s` per-provider timeout) alongside Stremio/Nuvio add-ons during title & episode stream discovery, surfacing per-provider status chips and feeding both **Manual Picker** and **Auto (Best Seed)** modes.
  - Theme-native Cloudstream cards adapting cleanly to all 7 `AppThemeMode`s.
  - Added `CloudstreamJsonParserTest` covering repo manifests, `plugins.json`, and direct `.cs3` URL detection.

### Improved
- **APK Size Reduced Under 50 MB** (was `77.0 MiB` / `80.8 MB` `arm64-v8a`, `72.6 MiB` / `76.1 MB` `armeabi-v7a`)
  - Enabled **R8 minification & code shrinking** (`isMinifyEnabled = true`) and **resource shrinking** (`isShrinkResources = true`) on release builds.
  - Trimmed unused non-English library locales via `resourceConfigurations += setOf("en")` and excluded unnecessary `META-INF` artifacts (keeping `META-INF/*.kotlin_module` for Jackson Kotlin reflection).
  - Added targeted ProGuard keep rules preserving 100% of LibVLC `3.7.8`, Nuvio Engine `v0.1.9`, Cloudstream `.cs3` host runtime, Jackson, Jsoup, OkHttp, Room, kotlinx.serialization, Google Sign-In/Drive Cloud Sync, and domain models.
- **Smooth Animations & Battery Efficiency**
  - Replaced the unconditional offscreen `RenderEffect` `.blur(24.dp)` pass behind the Trakt card in `SettingsScreen` with a lightweight gradient glow, and cleaned unused blur imports in `AritraFlixNavHost` and `SettingsScreen`.
  - Kept Morphe zero-overhead GPU preset pipeline, `ForegroundSyncManager`, and tuned Coil `ImageLoader` intact.

### Changed
- Bumped `versionCode` to `25`, `versionName` to `1.7.0`.
- Added automated APK size reporting & check in GitHub Actions release workflow.
- Updated `README.md` and `docs/index.html` references to `v1.7.0`.

## [v1.6.7] - 2026-12-29

Reboot-safe persistent picture quality settings, battery-friendly **Morphe YouTube (`v2.9.0-dev.6`)** inspired display presets inside the player, and a sleek redesigned right-side **Audio & Display** tune menu.

### Fixed
- **Picture settings resetting after app restart / phone reboot:** Eliminated the `DataStore` cold-start placeholder race in `PlayerScreen` / `PlayerViewModel` where default `1.0f` values locked in before persisted settings emitted, and added a synchronous flash-backed `SharedPreferences` mirror (`aritraflix_picture_prefs`) synced with `DataStore` and flushed on `onClosePlayer` so tuned **Preset, Brightness, Contrast, and Saturation** apply on frame 0 and survive force-closes and full device reboots until you change or reset them.
- Gated initial audio/night-mode/aspect sync behind `hasLoadedSettings` so persisted defaults are never clobbered by placeholder `AppSettings()`.

### Added
- **Morphe `v2.9.0-dev.6` Pretuned Display Presets (`VideoPicturePreset` / `VideoPictureEffects`):**
  - `Off`, `Enhance (low)`, `Enhance (medium)`, `Enhance (high)`, `Vivid colors` (adaptive vibrance lifting muted colors without clipping skin tones), `More contrast` (S-curve), `Sharpen` (4-neighbor unsharp mask), `Brighten dark scenes` (shadow-lifting gamma preserving highlights), `Warm colors` (reduced blue light), `Black & white` (Rec.709 monochrome), and collapsible **Color Blind Assist** (`Deuteranopia`, `Protanopia`, `Tritanopia` — Machado 2009 matrices).
- **Battery-Friendly GPU Pipeline (`VideoPictureRenderEffectCache`):**
  - Zero GPU overhead (`null` `RenderEffect`) when `Off` + neutral sliders.
  - Ultra-low-power fixed-function hardware `ColorMatrixColorFilter` for all linear presets (`Off` + sliders, `Warm colors`, `Black & white`, `Color Blind Assist`).
  - Single-pass fused, cached AGSL `RuntimeShader` (zero shader recompilation during slider drags, zero `uTime` animation loops, zero work when paused) for spatial/non-linear presets, with automatic `ColorMatrixColorFilter` fallback if a GPU driver rejects shader compilation.
- **Cloud Sync Support:** Added backward-compatible `videoPicturePresetName`, `videoBrightness`, `videoContrast`, and `videoSaturation` fields to `CloudAppSettingsPayload`.
- Added `VideoPictureEffectsTest` covering all 13 presets, clamping, matrix composition, shader routing, and legacy cloud JSON compatibility.

### Improved
- **Sleek Right-Side Player Tune Menu (`PlayerTuneOverlay.kt`):**
  - Replaced the bulky left-anchored panel with a floating rounded right-side glassmorphic **Audio & Display** sheet adapting to all 7 `AppThemeMode`s with WCAG-verified contrast and haptic feedback.
  - M3 Expressive segmented pill tabs (`Audio` | `Sync` | `Picture`), low-dim scrim on `Picture` tab for clear live previewing, Morphe-inspired selectable preset rows (stays open for instant auditioning), and custom slim rounded sliders with a `100%` center notch and tappable `%` pill badges to snap individual sliders back to `100%`.

### Changed
- Bumped `versionCode` to `24`, `versionName` to `1.6.7`.

## [v1.6.6] - 2026-12-28

Global dark-on-dark text contrast fix (including the **Select Stream** bottom sheet, modals, dialogs, search, and add-ons) and unified app-wide **7-Theme Appearance Engine** with live preview cards and instant restart-free switching.

### Fixed
- **Illegible dark-on-dark text bug** in the **Select Stream** bottom sheet (`StreamSelectionBottomSheet`), dialogs, bottom sheets, **Search**, and **Add-ons** screens caused by missing `contentColor` propagation across Material 3 modal windows and dynamic surfaces.
- Added global `LocalContentColor` binding at root `AritraFlixTheme` and a pure-Kotlin WCAG luminance contrast helper (`ensureReadableTextColor`, `relativeLuminance`, `contrastRatio`) so dynamic cards, chips, badges, and sheets always pick high-contrast legible text automatically (minimum 4.5:1 readability).
- Populated all Material 3 container and semantic color roles (`surfaceContainerLowest..Highest`, `secondaryContainer`, `onSecondaryContainer`, `outlineVariant`, `onError`) across `Theme.kt` and `AritraThemeEngine.kt`, and applied themed `aritraOutlinedTextFieldColors()` to inputs inside modals and dialogs.

### Added
- **Unified App-Wide Theme & Appearance Engine (`AppThemeMode`):** Persisted in `DataStore` (and synced optionally via Google Drive Cloud Sync with backward compatibility) with 7 selectable themes in **Settings → Appearance & Theme**:
  - **Material 3 Expressive** (default) — bold crimson accents, organic pills & deep cinematic dark.
  - **Dynamic (Screen)** — extracts artwork palette colors via `Palette` and smoothly animates accents, containers, and glows.
  - **Wallpaper (Material You)** — adapts to Android's wallpaper `dynamicDarkColorScheme` while keeping deep OLED-safe surfaces.
  - **iOS Glass** — translucent liquid-glass cards & sheets with crisp `1.dp` hairline borders and subtle inner top highlights.
  - **Frosted Glass** — deeper frosted translucent panels with background-only blur (Android 12+) keeping foreground text crisp.
  - **Soft Blur** — gentle diffused ambient glows and dark surfaces tuned for comfortable night viewing.
  - **Pitch Black AMOLED** — true `#000000` OLED black with minimal borders for maximum battery savings.
- **Interactive Theme Preview Cards:** Miniature live color/surface swatch previews with active checkmark, glowing accent border, and haptic confirmation tick for instant restart-free switching without interrupting playback or downloads.

### Improved
- Introduced shared `AritraScreenContainer`, `AritraSurfaceCard`, `AritraModalSheet`, and `AritraAlertDialog` wrappers applied consistently across Home, Details, Search, Library, Add-ons, Settings, Playback Settings, Profile, `SubtitlesGlassDrawer`, `FloatingPillBottomBar`, and player dialogs — with zero regressions to LibVLC playback, torrent streaming, Trakt/Simkl sync, TMDB enrichment, or search.
- Added `ThemeEngineAndContrastTest` verifying WCAG contrast ratios across all 7 theme modes and backward-compatible cloud settings JSON decoding.

### Changed
- Bumped `versionCode` to `23`, `versionName` to `1.6.6`.

## [v1.6.5] - 2026-12-28

TMDB API key/token verification with app-wide reactive metadata enrichment, resilient poster loading across Home & Library, instant accurate search with request cancellation, and complete Movie/Series Details metadata.

### Added
- **Test Connection** button and live verification status for **TMDB API Key (v3) / Bearer Token (v4)** in Settings (`SettingsScreen` / `SettingsViewModel` / `TmdbAuthHelper` / `TmdbService`), with automatic key-type detection, visibility toggle, haptic confirmation tick, persisted verification state (`DataStore`), and automatic background metadata and poster enrichment across the app once verified.

### Fixed
- **Missing/blank movie posters** in **Now Watching** (Home) and **Currently Watching** (Library) screens via `PosterUrlResolver` (normalizing relative TMDB paths, `//` URLs, and `http://` -> `https://` with Metahub fallback), singleton Coil `ImageLoader` (`25%` memory cache, `100 MB` disk cache, `15s` timeouts, `User-Agent` header), `AritraPosterImage` automatic fallback stepping, and non-destructive sync guards across Room, Trakt, Simkl, and Google Drive Cloud Sync.
- **Search lag and unrelated/stale search results** via `debounce(150ms)` + `distinctUntilChanged` + `flatMapLatest` request cancellation, proper query encoding, strict real-search-only endpoints (TMDB `/search/multi` + searchable add-ons / Cinemeta), `SearchRelevanceRanker` relevance sorting and cross-source deduplication, shimmer loading state, and instant local-cache matching.
- **Incomplete Movie Details metadata** (`Director`/`Creator`, `Runtime`, age certification `Content Rating`, genres, studios, streaming providers, cast portraits, trailers, and clickable similar movies) using full TMDB `append_to_response` + Cinemeta fallback enrichment and persistent `MediaDetailsCache`.

### Changed
- Bumped `versionCode` to `22`, `versionName` to `1.6.5`.

## [v1.6.4] - 2026-12-28

**Material 3 Expressive Home Screen Redesign** with GPU-friendly soft ambient color glows, artwork-driven dynamic theming, warm gold rating accents, and refined system-respecting haptic feedback across the UI.

### Added
- **Lightweight `AritraHaptics` Helper:** Uses Android `HapticFeedbackConstants` (`CONFIRM`, `CLOCK_TICK`, `SEGMENT_TICK`, `SEGMENT_FREQUENT_TICK`) respecting the user's system haptic settings for primary CTAs (`Play`, `Resume`), secondary actions (`More Info`, chips, avatar, cards), and bottom navigation tab switches.
- **Redesigned Expressive Hero Banner:**
  - Full-bleed dynamic backdrop/poster with multi-stop vertical gradient fade into the deep `#0C0C0F` base tinted by `Palette`.
  - GPU-friendly soft radial ambient glows (`Brush.radialGradient`, `0.16f–0.22f` alpha — zero heavy full-screen blur passes) behind the title logo, primary **`Play`** pill button, and profile avatar ring.
  - Scrollable tonal pill metadata chips (Release Year, Content Type, warm gold `★` Rating badge, and top Genres) with spring press scale.
  - Side-by-side **`Play`** (dynamic primary fill + outer glow + crisp confirm haptic) and **`More Info`** (tonal outlined pill + light tick) buttons.
- **Refined `Now Watching` Section:**
  - Large organic rounded container (`30.dp`) with subtle radial accent tint, glowing vertical primary accent bar next to the header, and **`Tap to resume`** tonal chip.
  - Continue-watching cards (`28.dp` corners, soft elevation, spring press scale) featuring animated progress bars with a gentle glowing track halo and centered play circle glow.
- **Upgraded Bottom Navigation Bar & `PosterCard`:**
  - Replaced the expensive `.blur(26.dp)` bar halo with a crisp GPU-friendly soft radial glow underneath the active selected tab indicator pill, `32.dp` organic corners, and `navSelect()` haptic ticks.
  - Upgraded `PosterCard` with `24.dp` organic corners, subtle press/focus glow, warm gold rating pill, and `lightTick()` feedback.

### Improved
- Updated `ExpressiveColorPalette` with `surfaceContainerLow` and `ratingGold` tokens, aligned default dark base to `#0C0C0F`, and marked `HomeUiState` `@Immutable` for efficient recompositions.

### Changed
- Bumped `versionCode` to `21`, `versionName` to `1.6.4`.

## [v1.6.3] - 2026-12-28

Subtitle background blur & complete removal toggle, smooth brightness gesture with automatic system brightness restore, battery drain optimizations, and foreground-only 15-minute sync for Cloud, Trakt, and Simkl.

### Added
- **Subtitle Background Pill Toggle, Blur & Opacity Sliders (In-Player UI):**
  - Added Material 3 Expressive **`Background pill / bar`** switch in the player **Subtitles → Style** tab — turning it **OFF** completely removes the dark container, border stroke, and blur for clean floating subtitle text with crisp outline/drop shadow.
  - Added **`Blur amount`** slider (`0dp`–`25dp`) applying `RenderEffect.createBlurEffect` strictly on the separate background layer behind the subtitle text on Android 12+ (API 31+) with a graceful frosted opacity gradient fallback on older APIs — foreground text stays razor sharp.
  - Added companion **`Background opacity`** slider (`0%`–`85%`) and persisted `showBackground`, `backgroundBlurDp`, and `backgroundAlpha` in `DataStore` with zero LibVLC reload.
- **Foreground-Only 15-Minute Sync (`ForegroundSyncManager`):**
  - Lifecycle-aware scheduler attached to `ProcessLifecycleOwner` syncing play progress, playlists/watchlists, and app settings with Google Drive Cloud Sync, **Trakt**, and **Simkl** every 15 minutes **strictly while the app is open in the foreground**.
  - Zero `WorkManager` periodic jobs or background wakeups; cancels immediately on `ON_STOP`, deduplicates concurrent cycles with a `Mutex`, and isolates per-service failures inside `supervisorScope`.
  - Extended `CloudSyncBundle` with optional `appSettings` merged cleanly by newest `updatedAtMs`.

### Fixed
- **Smooth Gradual Brightness Gesture:** Fixed abrupt jumps by initializing drag brightness from the actual system brightness (`Settings.System.SCREEN_BRIGHTNESS` normalized cleanly across AOSP & OEM ranges) when `window.attributes.screenBrightness` is `-1f`, applying gentle proportional sensitivity (`75%` of screen height) clamped to `[0.01f, 1.0f]`.
- **Automatic System Brightness Restore:** Always resets `window.attributes.screenBrightness` back to `BRIGHTNESS_OVERRIDE_NONE` (`-1f`) on player exit, `DisposableEffect.onDispose`, `ON_STOP`, `ON_DESTROY`, and `MainActivity.onStop()`.

### Improved
- **Battery Drain Optimizations:**
  - Tied `FLAG_KEEP_SCREEN_ON` strictly to active foreground playback (cleared on pause, `ON_STOP`, and exit).
  - Throttled LibVLC `TimeChanged` UI emissions (`250ms` with controls/overlay active, `500ms` when hidden) and gated Stream Info polling to foreground only.
  - Switched `ExpressiveDynamicTheme` to Coil's shared singleton `imageLoader` and expanded per-movie-ID in-memory `Palette` LRU cache to `64` entries.
  - Released idle P2P/DHT connections immediately on `ON_STOP`, scheduled 60s background shutdown for forgotten active P2P streams, slowed buffered stats polling to `1s`, and throttled `TorrentEngineService` notification updates to `2s`.
  - Added `derivedStateOf` optimizations for active subtitle cues and picture matrix neutrality.
- **Unit Tests:** Added `ForegroundSyncAndBrightnessTest` and `CloudSyncMergerTest` coverage for `appSettings` merge, brightness math, `SubtitleStyle` JSON backward compatibility, and `ForegroundSyncScheduler`.

### Changed
- Added `androidx.lifecycle:lifecycle-process:2.8.7`.
- Bumped `versionCode` to `20`, `versionName` to `1.6.3`.

## [v1.6.2] - 2026-12-28

Real-time subtitle style update fix ensuring every change made inside the player **Subtitles** drawer takes effect immediately on the live playing video without restarting, pausing, or reloading playback.

### Fixed
- **Fixed:** Subtitle style changes (font style, size, color, vertical offset, horizontal offset, presets, opacity, border) from the in-player `Subtitles` drawer now apply instantaneously in real time during active playback.
- **Fixed:** Unified `SubtitleStyle` `StateFlow` between the player ViewModel, drawer UI, and live Compose subtitle overlay to prevent stale/non-updating styles and avoid unnecessary LibVLC track reloads.
- **Fixed:** Auto-fetch and load online subtitles (including public OpenSubtitles v3 fallback when no subtitle add-on is configured) directly into the Compose overlay while keeping LibVLC native SPU suppressed, with generation guards and `BackHandler` drawer dismissal.

### Improved
- **Improved:** Smooth, crash-free live recomposition when adjusting subtitle appearance mid-playback (isolated video `AndroidView` surface, synchronous `StateFlow` emission with conflated DataStore/Room persistence, and distinct `Default`/`Sans`/`Serif`/`Mono` font mapping).
- **Improved:** Upgraded `SubtitleCueParser` to handle short fractional timestamps, whitespace blank separators, ASS/SSA `Dialogue:` fallback, GZIP-compressed `.srt.gz`, UTF-8/UTF-16 BOMs, and Windows-1252 fallback.
- **Improved:** Controls HUD now hides cleanly while the Subtitles drawer is open, vertical offset updates live without being clamped to `104dp`, and a brief live on-canvas preview cue renders when adjusting styles between dialogue lines.

### Changed
- Bumped `versionCode` to `19`, `versionName` to `1.6.2`.

## [v1.6.1] - 2026-12-28

Simplified subtitles back to **clean, crisp Netflix-style rendering** (zero boxes, zero pills, zero ghosted shadow clones), removed **Subtitle Studio** bloat from Settings and Player UI, added **horizontal offset**, and polished navigation speed, animations, and haptic feedback.

### Changed & Removed
- **Removed Subtitle Studio & Live Preview** from **Settings → Playback** and stripped presets/glass-border/opacity bloat from the Player **Subtitles** sheet
- **Minimal 5-Control Subtitle UI** in both **Settings → Playback → Subtitles** and the Player **Subtitles → Style** tab:
  1. **Font style** (`Default`, `Sans`, `Serif`, `Mono`)
  2. **Font size** (`12sp`–`34sp` stepper)
  3. **Font color** (6 clean swatches with spring bounce animation & haptic feedback)
  4. **Vertical offset** (`8dp`–`200dp` slider)
  5. **Horizontal offset** (`-120dp`–`+120dp` slider with tap-to-`Center` reset)
- **Kept** `Default subtitle language` and `External online subtitles` toggle cleanly in Settings
- **Kept** Material 3 Expressive dynamic theming (`ExpressiveDynamicTheme`), redesigned Media Details, Home **Now Watching**, and per-title Instant Resume completely intact
- Bumped `versionCode` to `18`, `versionName` to `1.6.1`

### Fixed
- **Killed Ghosted/Double-Shadow Subtitle Artifact:** Forced `--freetype-shadow-opacity=0`, `--freetype-shadow-distance=0`, and `--freetype-background-opacity=0` in `VlcOptionsBuilder` and switched `StyledSubtitleOverlay` to a clean centered round-join outline stroke (zero offset clone, zero box, zero border)
- Strictly decoupled subtitle style changes from native LibVLC (zero reloads, zero crashes)

### Improved
- Tightened `NavHost` enter/exit transitions (`120ms`/`90ms`) for noticeably snappier navigation
- Added crisp spring scale animations on color swatches and `HapticFeedbackType.TextHandleMove` across subtitle tabs, font selectors, steppers, and controls

## [v1.6.0] - 2026-12-28

Major **Material 3 Expressive**, **Artwork-Driven Dynamic Color**, **Media Details Redesign**, and **Crash-Free Apple Glass Subtitles** update.

### Added
- **App-Wide Material 3 Expressive & Artwork-Driven Dynamic Color (`ExpressiveDynamicTheme`)**
  - Integrated `androidx.palette:palette-ktx:1.0.0` with an in-memory LRU cache (`32` entries) extracting vibrant/dominant palettes from visible artwork on **Home** (hero banner) and **Media Details** (poster/backdrop)
  - Smoothly animates `primary`, `primaryContainer`, `surfaceContainer`, `surfaceContainerHigh`, and `background` via `animateColorAsState` while keeping deep OLED-friendly dark surfaces and falling back cleanly to AritraFlix crimson
- **Redesigned Continue Watching / Media Details Screen (`DetailScreen`)**
  - Full-bleed edge-to-edge backdrop hero fading smoothly via multi-stop vertical gradient into the dynamic OLED background with a circular translucent back button
  - Centered title logo (or expressive fallback text), `Year • Runtime • Quality` metadata row, and gold **IMDb** badge + numeric rating
  - Full-width expressive pill **`Resume` / `Play`** button tinted with the dynamic primary color, slim watched progress bar, and remaining time readout (`min left`)
  - 5-button Quick Action row: **Watching**, **Playlist**, **Download**, **Share**, and **TV**
  - Smoothly expandable **Synopsis** (`animateContentSize`, 3-line truncation with tap to expand)
  - **Trailers** section (TMDB `/videos`, 16:9 rounded thumbnails launching YouTube)
  - **Cast & Crew** circular portraits with actor & character names
  - **Information Grid** (`Director`, `Release`, `Runtime`, `Content`, gold IMDb `Rating`, rounded **Genre** pill chips, and `Source Provider` caption)
  - **More like this** section with featured banner card (`More like <Title>…`) and horizontal carousel powered by TMDB `/recommendations` & `/similar` (with automatic catalog genre fallback when no TMDB key is set)
- **Apple Glass Subtitle Pill & Right-Side Frosted Subtitles Drawer (`SubtitlesGlassDrawer`)**
  - Upgraded `StyledSubtitleOverlay` to the **Apple Glass** pill look: soft translucent dark pill (`Color.Black.copy(alpha = 0.28f)`), rounded `16.dp` corners, `1.dp` hairline border (`Color.White.copy(alpha = 0.28f)`), generous padding, zero double/ghosted shadow artifacts, and smooth `AnimatedContent` fade transitions
  - New right-side frosted glass drawer (~41% width in landscape, rounded left corners `24.dp`) with `Tracks` / `Style & Place` segmented tabs, live `"We'll always have Paris."` preview card with reset button, preset chips (`Cinema`, `Netflix`, `Apple Glass`, `Anime Crisp`), `Text size` stepper, color swatches, glass border toggle, opacity slider, and vertical `Place` slider
- **Unit Tests:** Added `ExpressiveThemeAndSubtitleStyleTest` covering dynamic palette extraction, OLED dark surfaces, and Apple Glass defaults

### Fixed
- **Crash-Free Subtitle Style Switching:** Marked `SubtitleStyle` with `@Immutable` and strictly decoupled all subtitle style changes (presets, size, color, opacity, border, position) from the native `LibVLC` / `MediaPlayer` instance — updates ONLY Compose `StateFlow` + `DataStore` with zero video reload, flicker, or force-close
- **Defensive Track Switching:** Validated track IDs against available tracks and guarded against null/released `MediaPlayer` before calling native `setAudioTrack` / `setSpuTrack`

### Changed
- Bumped `versionCode` to `17`, `versionName` to `1.6.0`

## [v1.5.0] - 2026-12-28

Major **Instant Resume & Live Subtitle Studio** release fixing per-title playback state persistence, real in-player **Glass Pill / Dark Pill / Solid Box** subtitle rendering, and the **Home "Now Watching"** section.

### Added
- **Full Per-Title / Episode Resume Snapshot (Room DB v3 + non-destructive `MIGRATION_2_3`)**
  - New `playback_resume_state` table (`PlaybackResumeStore`) saves and restores every selection per movie/episode:
    - Exact **StreamSource** (and external subtitle list) — no more re-picking streams on resume
    - Exact **audio track** (matched by ID or name, e.g. `Track 2 - [English]`)
    - Exact **subtitle track** or external/local `.srt`/`.vtt` URL
    - Exact **Subtitle Studio style** (font, size, bold, color, edge style, background style, opacity, animation, position, alignment, sync delay)
    - Exact **Night Mode**, **dialogue amplification (dB)**, and **audio sync delay**
- **Real Subtitle Studio Rendering Inside Player UI**
  - Replaced the old stripped-down in-player `SubtitleCustomizationDialog` with the full **`SubtitleStudioSheet`** (live preview stage, 1-tap presets `Cinema`, `Netflix`, `Glass`, `Anime`, `Contrast`, font/edge/background/opacity/animation/position/alignment/delay controls)
  - Added battery-safe zero-dependency `SubtitleCueParser` (SRT & WebVTT with `O(log n)` lookup) and `StyledSubtitleOverlay` rendering **Glass Pill** (translucent smoked pill with hairline rim), **Dark Pill**, **Solid Box**, shadows/glow/outline, placement, and single-shot enter animations live over the video
  - Automatically suppresses LibVLC's flat native SPU draw when Compose overlay cues are active (zero double subtitles) and updates styles instantaneously without reloading the stream
- **Demarcated "Now Watching" Section on Home**
  - Redesigned section inside an elevated dark card with crimson accent bar, **"Now Watching"** header, **"Tap to resume"** badge, percentage watched pill (e.g. `42%`), centered frosted Play button, crimson progress bar, and episode code
  - Tapping a card launches **directly into the Player** at the exact saved timestamp with every selection intact (gracefully falls back to Detail if no stream snapshot exists yet)
- **Unit Tests:** Added `SubtitleCueParserAndResumeTest` covering SRT/WebVTT parsing, HTML/ASS tag stripping, delay-adjusted cue lookup, and full `PlaybackResumeState` round-trip serialization

### Fixed
- Fixed invisible dark-black section headers (`Continue Watching`, `Trending Movies`, and all catalog row titles) on Home by explicitly setting `Color.White`
- Fixed hero banner genre pill wrapping awkwardly (`Actio` / `n`) by enforcing `maxLines = 1, softWrap = false` in `MetadataTag`
- Loosed track restore matching in `VlcPlayerController` to match saved tracks by either ID or name

### Changed
- Bumped `versionCode` to `16`, `versionName` to `1.5.0`

## [v1.4.2] - 2026-12-28

Reverted the custom animated splash screen and intro chime added in `v1.4.1`, returning to the original instant launch flow while keeping all `v1.4.0` **Playback & Subtitle Studio** features intact.

### Reverted
- Removed `SplashIntroOverlay`, `aritraflix_logo_anim.gif`, `aritraflix_intro.wav`, `SplashIntroAudioPolicyTest`, and `Theme.AritraFlix.Splash`
- Removed `androidx.core:core-splashscreen` and `io.coil-kt:coil-gif` dependencies
- Restored original `MainActivity`, `AndroidManifest.xml`, and `themes.xml`

### Changed
- Bumped `versionCode` to `15`, `versionName` to `1.4.2`

## [v1.4.0] - 2026-12-28

Major **Playback & Subtitle Studio** update inspired by [Euthopiar](https://github.com/TheARCreactorGUY/Euthopiar), engineered with battery-safe defaults and zero breaking changes to existing features.

### Added
- **Dedicated Playback Settings Screen** (accessible via **Settings → Playback**)
  - **Video & streaming:** Default stream quality (`Auto`, `1080p`, `720p`, `480p`), Video buffer size (`25M`, `50M`, `75M`, `100M`), Smart stream failover toggle, Allow P2P torrent streams toggle, and Hardware acceleration toggle (synced cleanly with LibVLC `DecoderMode`)
  - **Audio:** Default audio language picker (`PlaybackLanguageOptions` with 25+ languages including Hindi, Tamil, Telugu, Malayalam, Bengali, English, etc.), Audio passthrough (`--spdif`), and Audio decoder selector (`Auto`, `System`, `FFmpeg (SW)`)
  - **Controls & automation:** Configurable seek interval (`5s`, `10s`, `15s`, `30s`) applied to both double-tap gestures and rewind/forward buttons, Auto-play next episode toggle, Countdown duration stepper (`3s`–`30s`), and Auto-skip intro toggle with expandable Intro/Outro duration steppers
  - **Subtitles & captions:** Single-shot **Live preview** cinema stage with `Dark`/`Bright` scene toggle, `Replay` button, preset summary readout, full **Subtitle Studio** sheet (1-tap presets: `Cinema`, `Netflix`, `Glass`, `Anime`, `Contrast`; font size, style, bold, 6 color swatches, edge/outline style, background style + opacity slider, caption animation, vertical position, horizontal alignment, and sync delay), Default subtitle language picker, and External online subtitles toggle
  - **Reset playback defaults** pill button with confirmation dialog
- **Battery-Safe Engineering**
  - Zero background services, polling loops, or continuous idle animations — the Live Preview animation runs only once on open, preset/animation change, or tapping `Replay`
  - Auto-skip intro piggybacks purely on existing LibVLC `TimeChanged` events; disabling External online subtitles skips subtitle network fetches entirely
  - Bounded buffer durations keep RAM & radio wakeups conservative
- **Unit Tests:** Added `PlaybackSettingsAndLanguageTest` covering ISO language matching, subtitle presets, LibVLC options, and stream quality/P2P ranking

### Changed
- Bumped `versionCode` to `13`, `versionName` to `1.4.0`

## [v1.3.1] - 2026-12-27

Hotfix resolving the `NeedRemoteConsent` error when authorizing **Google Drive AppData** cloud sync after signing in with Google.

### Fixed
- **Google Drive AppData OAuth Consent Prompt (`NeedRemoteConsent`)**
  - Updated `GoogleAuthManager.getDriveAccessToken()` to return a typed `DriveTokenResult` and explicitly catch `UserRecoverableAuthException` (preserving `e.intent` instead of swallowing it into a plain error message)
  - Propagated `CloudSyncResult.ConsentRequired(intent)` through `CloudSyncRepository` and `ProfileViewModel` without flashing a red `NeedRemoteConsent` error banner
  - Launched Google's recoverable consent intent in `ProfileScreen` via `rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult())` and immediately retried Drive AppData sync when `Activity.RESULT_OK` is returned (guarded against infinite consent loops)
  - Added clean cancellation &amp; launch-failure feedback if the user dismisses the consent dialog
  - Added automatic single retry with `GoogleAuthUtil.clearToken()` when Drive returns `HTTP 401` (expired/revoked cached token)

### Changed
- Bumped `versionCode` to `12`, `versionName` to `1.3.1`
- Updated `README.md` and `docs/index.html` references to `v1.3.1`

## [v1.3.0] - 2026-12-27 (Stable Release)

**Stable Release** introducing a dedicated **Profile** section with custom **gallery &amp; preinstalled avatars**, **Google Sign-In** (modeled after [Euthopiar](https://github.com/TheARCreactorGUY/Euthopiar)'s multi-tier flow), and private **Google Drive AppData cloud sync** for your watchlists, playlists, add-ons, plugins, and watch history across devices.

### Added
- **Profile Section** (accessible via the new circular avatar shortcut on **Home** and the top card in **Settings** — keeping the clean 5-tab navigation bar intact)
  - Custom **display name** editor persisted across sessions and cloud syncs
  - **8 preinstalled cinema vector avatars** in a sleek 4×2 picker grid
  - **Custom gallery avatar upload** via Android's Photo Picker (`PickVisualMedia`), center-cropped to crisp `512×512` JPEG with up to 3 recent custom avatars saved locally
  - Automatic Google profile photo support when signed in
- **Google Sign-In (Multi-Tier Flow inspired by Euthopiar)**
  - Implements Credential Manager (`GetSignInWithGoogleOption` → `GetGoogleIdOption`) with graceful Play Services `GoogleSignInClient` fallback (`androidx.credentials` + `googleid` + `play-services-auth`)
  - Displays a polished Account card with official Google logo, email visibility mask toggle, last-synced timestamp, **Sync Now**, and **Sign Out**
  - Includes a collapsible **Cloud Setup Guide** with one-tap copy for package name (`com.aritraflix.app`) &amp; release `SHA-1` fingerprint, plus optional custom **Web Client ID** input
- **Private Cloud Sync (`Google Drive appDataFolder`)**
  - Syncs **watchlists &amp; custom playlists**, **installed add-ons &amp; plugins** (enabled state &amp; sort order), **watch progress**, **watched status**, **watch stats**, and **profile** across phones using your own private Google Drive AppData file (`aritraflix_cloud_sync_v1.json`) — no third-party server required
  - Powered by deterministic conflict-free two-way merging (`CloudSyncMerger`): unions playlists &amp; add-ons, keeps the newest `updatedAtMs` state for progress/watched markers, aggregates `max(watchedMs)` &amp; genres in stats, and preserves non-Guest profiles
  - Per-category sync switches (`Add-ons & Plugins`, `Watchlist & Playlists`, `Watch History & Stats`)
- **Unit Tests:** Added `CloudSyncMergerTest` covering profile resolution, add-on union merge, default/custom playlist merge, progress/watched/stats aggregation, and selective sync toggles

### Notes for Google Sign-In &amp; Cloud Sync
- To authorize Google Sign-In &amp; Drive `appDataFolder` on Play Services without `DEVELOPER_ERROR (10)`, register an Android OAuth 2.0 Client (with Google Drive API enabled) in Google Cloud Console for package `com.aritraflix.app` and release certificate `SHA-1: 6E:02:C8:B0:88:0B:26:FE:ED:F1:76:09:3F:BE:C9:06:1B:B0:30:A6`. Self-builders can also supply `GOOGLE_WEB_CLIENT_ID` via build secret or the in-app **Cloud Setup Guide**.

### Changed
- Bumped `versionCode` to `11`, `versionName` to `1.3.0`
- Passed optional `GOOGLE_WEB_CLIENT_ID` secret in GitHub Actions release workflow
- Verified all existing features remain intact: LibVLC `3.7.8` exclusive playback (zero ExoPlayer/Media3), Netflix-style seekbar, plain Nuvio-style subtitles, Library &amp; Watch Stats, and Trakt/Simkl sync

## [v1.2.1] - 2026-12-26

Sleek new **Netflix-style player seekbar**, completely redesigned Aperture-inspired repository homepage &amp; GitHub Pages landing website, flagship **iQOO 13 &amp; Vivo X300** hero banner with authentic screenshots, and full credits.

### Improved
- **Netflix-Style Player Seekbar**
  - Replaced stock Material `Slider` with a custom slim rounded crimson track (`3.5dp` resting → `6dp` while scrubbing) with buffered progress indicator and smooth spring-animated circular thumb (`13dp` → `19dp` with soft outer halo while dragging)
  - Added a **floating live timestamp preview pill** directly above the thumb while scrubbing, showing target time + seek delta (`+1m 25s`), committing cleanly on drag release for zero stutter
  - Added **Netflix-style remaining time** on the right (`-01:12:04`), tappable to toggle between remaining time and total duration
- **Repository Homepage &amp; Landing Webpage**
  - Redesigned `README.md` inspired by [Clash-Projects/aperture](https://github.com/Clash-Projects/aperture) with adaptive dark/light divider, 3-step flow, and 6-card features SVGs
  - Generated studio **hero banner** showcasing authentic AritraFlix captures inside **iQOO 13** and **Vivo X300** flagship phone mockups, plus a 4-phone **Screenshots** showcase (`Home`, `Library & Watch Stats`, `Trakt & Simkl`, `Playback & LibVLC`)
  - Added responsive dark landing webpage at `docs/index.html` with interactive screenshot lightbox and live GitHub Releases download links
  - Added comprehensive **Credits &amp; Acknowledgments**, **Privacy**, **FAQ**, and **Build from Source** sections

### Changed
- Bumped `versionCode` to `10`, `versionName` to `1.2.1`

## [v1.2.0] - 2026-12-26

Restored plain, crisp Nuvio-style subtitles (zero drop shadow, zero background box) and introduced the new **Library** tab with custom playlists, categorized Watching/Completed/Movies/Series views, detailed Watch Stats, and Trakt/Simkl/Nuvio Library sync.

### Fixed
- **Plain, Normal Nuvio-Style Subtitles**
  - Completely removed **Subtle drop shadow** and **Background box / opacity** options that caused LibVLC's detached offset shadow and large grey rectangle
  - Hard-set `--freetype-shadow-opacity=0`, `--freetype-shadow-distance=0`, and `--freetype-background-opacity=0` unconditionally — leaving crisp outlined text with Font, Bold, Size, Color, Outline (`0–4`), Vertical Offset, and live Sync (`±0.100s`)

### Added
- **New `Library` Tab** (Home · Search · **Library** · Add-ons · Settings)
  - **Watch Stats Dashboard:** Total watch time (hours & minutes), Finished Titles, Series Finished, Top Quality (`4K` / `1080p` / `720p` / `480p`), **Favorite Genres** breakdown (top genres by distinct titles), and **Quality Breakdown** share bars
  - **Categorized History:** Filter cleanly across `All`, `Playlists`, `Watching`, `Completed`, `Movies`, and `Series`
  - **Playlists & Default Watchlist:** Create/delete custom playlists, browse saved items, and tap the new **Playlist** button on any title's **Detail** screen to add/remove titles or create a playlist inline
  - **Trakt, Simkl & Nuvio Library Sync:** Two-way sync via the **Sync** button — custom playlists & Watchlist sync with Trakt (`users/me/lists` & `sync/watchlist`), additions sync into Simkl Watchlist (`plantowatch` via `sync/add-to-list` & `sync/all-items`), and all lists persist locally in the Nuvio Library (Room v2 non-destructive `MIGRATION_1_2`)
- **Pure Stats Engine & Unit Tests:** Added `LibraryStatsCalculator` + `LibraryStatsCalculatorTest`

### Changed
- Bumped Room database to `version = 2` with non-destructive `MIGRATION_1_2` (preserves all existing add-ons, watch progress, and watched markers)
- Bumped `versionCode` to `9`, `versionName` to `1.2.0`

## [v1.1.2] - 2026-12-26

Restored clean normal subtitle rendering (zero ghost/double-vision text), redesigned landscape Subtitle Style panel with draft Apply mode, fixed playback restart & audio track reset when changing subtitle style, and surfaced direct Picture controls (Brightness, Contrast, Saturation) right in the player bar.

### Fixed
- **Clean, Normal Subtitle Rendering**
  - Removed LibVLC `--freetype-shadow-color` glow & soft-blur hacks that caused duplicate offset ghost text (inspired by [Notflix](https://github.com/DaoeZ/notflix) and [NuvioMobile-Fast](https://github.com/9000000/NuvioMobile-Fast))
  - Switched default subtitles to razor-sharp FreeType outline rendering (`shadowEnabled = false`, `showBackgroundBox = false`, `outlineThickness = 2`, black-only 1px optional shadow)
- **Preserve Playback Position, Paused State & Audio/Subtitle Tracks on Subtitle/Decoder Changes**
  - Changing subtitle style inside the player now edits a live **draft preview** and applies once when tapping **Apply** — zero mid-drag restarts
  - `VlcPlayerController` now preserves the exact timestamp (`lastKnownPositionMs` with retry on `Playing`/`SeekableChanged`/`TimeChanged`), paused state, selected **Audio track** (ID + name fallback), selected **Subtitle track** (including Off), and any loaded external subtitles across reloads and decoder switches
- **Landscape-Friendly Subtitle Style Panel**
  - Replaced the narrow scrolling dialog with a responsive 2-column modal with Font (`Default`, `Sans`, `Serif`, `Mono`), **Bold** toggle, Size, Color swatches, Background Box + opacity, Outline Thickness, Vertical Offset, Subtle Drop Shadow, and live `±0.100s` Sync controls

### Improved
- **Direct `Picture` Controls in Player UI**
  - Added a dedicated **`Picture`** pill button directly in the player top bar for 1-tap access to **Brightness** (`50%–150%`), **Contrast** (`50%–180%`), and **Saturation** (`0%–200%`) + Reset Picture
  - Applied `RenderEffect.createColorFilterEffect` directly on `VLCVideoLayout` (`TextureView`) with lighter background dimming (`12%`) while adjusting picture settings so changes are unmistakably visible live on the video

### Changed
- Bumped `versionCode` to `8`, `versionName` to `1.1.2`

## [v1.1.1] - 2026-12-26

Instant `0ms` Home → Detail opening (inspired by Euthopiar), working TextureView Fit/Fill/Zoom aspect switching, horizontal drag-seek gesture, live GPU Brightness/Contrast/Saturation, upgraded Subtitle fonts/glow/soft blur/sync, and live Stream Info stats.

### Fixed
- **Aspect Ratio Toggle (`Auto` / `Fit` / `Fill` / `Zoom`)**
  - Switched LibVLC video surface to **`TextureView`** (`useTextureView = true`) and applied guaranteed proportional viewport scaling (`scaleX == scaleY`, zero stretch, smooth spring animation) so switching between **Fit**, **Fill**, **Zoom**, and **Auto** responds instantaneously across all codecs and devices
- **Home → Detail & Stream Selection Delay**
  - Added `DetailPreviewHolder` (inspired by [Euthopiar](https://github.com/TheARCreactorGUY/Euthopiar)'s instant preview pattern) so clicking any title on Home or Search opens `DetailScreen` in **`0ms`** with its backdrop, logo, title, year, rating, synopsis, and **Play** button immediately ready
  - Fired `fetchMeta()` and speculative movie `observeStreamsProgressive()` **in parallel** on open, added a 10-minute `metaCache`, and raced fallback metadata add-ons concurrently

### Added
- **Horizontal Drag-Seek Gesture**
  - Dragging horizontally anywhere on the player scrubs ahead/behind smoothly (axis-locked separately from left vertical brightness and right vertical volume) with a live delta + target timestamp HUD badge, committing on release
- **Real-Time Brightness, Contrast & Saturation (GPU `RenderEffect`)**
  - Added **Picture** tab inside the in-player **Tune** overlay with live **Brightness** (`50%–150%`), **Contrast** (`50%–180%`), and **Saturation** (`0%–200%`) sliders + 1-tap **Reset Picture**, applied via hardware `ColorMatrixColorFilter` on the `TextureView` with zero stream reload
- **Upgraded Subtitle Customization & Audio/Subtitle Sync**
  - Added **Font Family** selector (`Default`, `Sans`, `Bold`, `Serif`, `Mono`), **Font Glow**, **Soft Blur Background** toggle + opacity slider, live styled preview banner, and **`±0.100s` + Reset** sync controls
  - Added dedicated **Sync** tab inside the player **Tune** overlay with both **Audio Delay** and **Subtitle Delay** controls
- **Live Stream Info Dialog (`Info` button in Player)**
  - Displays resolution, FPS, video codec, video bitrate, live input bitrate, dropped frames, audio codec, channels, sample rate, audio bitrate, stream/file size, decoder (`HW`/`SW`), aspect mode, and P2P speed/swarm stats (auto-refreshing every second while open)

### Changed
- Bumped `versionCode` to `7`, `versionName` to `1.1.1`

## [v1.1.0] - 2026-12-26

Simkl AUTH V2 + Trakt PKCE fixes, invisible button-text fix, Nuvio Sync Watch Progress selector, instant progressive search, haptics & soft blur polish, 3s player auto-hide, and proportional Fit / Fill / Zoom aspect modes.

### Fixed
- **Simkl AUTH V2 & Trakt PKCE Login**
  - Migrated Simkl sign-in to **AUTH V2** (`POST /oauth2/device` + `POST /oauth2/token`, RFC 8628, `scope=media:read media:write`) fixing the `HTTP 400: This client_id is an OAuth 2.0 app: use POST /oauth2/device instead of /oauth/pin` error, with automatic fallback to legacy V1 `/oauth/pin` for older Client IDs and automatic token refresh
  - Updated Trakt device flow to `https://auth.trakt.tv/` with **optional `client_secret`** so newly registered PKCE apps work without a secret, plus automatic refresh token renewal
  - Added 1-tap **Copy code** buttons inside both Trakt and Simkl auth cards and concise setup hints
- **Button Text Contrast Bug**
  - Removed hardcoded `color` from Material 3 `Typography` styles in `Theme.kt` and set explicit dark text on white pill buttons so `"Connect Trakt"` / `"Connect Simkl"` / `"Play"` are always crisp and readable

### Added
- **Watch Progress Source Selector (`Nuvio Sync`, `Trakt`, `Simkl`)**
  - Added **Sources → Watch Progress** bottom sheet in Settings letting you choose whether Continue Watching / resume reads from **Nuvio Sync** (local), **Trakt**, or **Simkl** (`GET /sync/playback`) while scrobbling stays active for every connected service
- **Instant Progressive Search**
  - Added `observeSearchProgressive()` emitting instant local catalog matches in `< 5ms`, 2-minute in-memory query caching, a `100ms` debounce, and parallel streaming results as each add-on responds
- **Dynamic Material 3 Expressive Polish, Haptics & Soft Blur**
  - Added tactile haptic feedback across bottom nav tabs, posters, hero actions, Settings controls, Watch Progress sheet, and Player controls
  - Added soft-blurred ambient glows behind the floating pill bottom bar and Trakt gradient card, plus snappier `140ms` opening transitions
- **Smart Aspect Ratio Modes (No Stretch!) & 3-Second Player Auto-Hide**
  - Added `Auto` (smartly selects Fit or Fill based on video vs display aspect ratio), `Fit` (`SURFACE_BEST_FIT`), `Fill` (`SURFACE_FIT_SCREEN`, proportional crop), and `Zoom` (proportional ~18% extra zoom) in both Settings and the in-player **Aspect** pill button
  - Changed player controls auto-hide timeout to **3 seconds** (resetting on any interaction)
  - Lowered loopback P2P caching to `500ms` network / `250ms` file caching with `--no-stats` for even faster start-to-play

### Changed
- Bumped `versionCode` to `6`, `versionName` to `1.1.0`

## [v1.0.4] - 2026-12-26

Material 3 Expressive dark redesign, Trakt & Simkl HTTP error fixes, faster P2P start-to-play latency, and native LibVLC Audio Boost + Night Mode controls.

### Fixed
- **Trakt & Simkl Integration (`HTTP` errors)**
  - Wrapped `TraktApi.requestDeviceCode()` and `SimklApi.requestPin()` in `Response<...>` so HTTP 4xx/5xx responses never crash or show opaque `HttpException` strings
  - Added an OkHttp interceptor injecting `User-Agent: AritraFlix/<version>`, `Accept: application/json`, and `Content-Type: application/json` on every `api.trakt.tv` and `api.simkl.com` request
  - Added `app-name`, `app-version`, and `client_id` query parameters across Simkl endpoints (matching NuvioMobile-Fast)
  - Added `TrackingErrorParser` to handle Trakt `400` pending, `429` slow-down backoff, `401/403` invalid credentials, `404/409/410/418`, Simkl `412` invalid Client ID, and `"KO"` / `"Authorization pending"` responses with clear actionable messages
  - Added `syncAccount()` (`Sync now` button) with persisted last-synced timestamps and a configurable **Watched threshold** slider (`50%–95%`, default `80%`)
- **Faster Initial P2P Playback Startup**
  - Lowered LibVLC caching specifically for loopback `127.0.0.1` P2P proxy streams (`--network-caching=650`, `--file-caching=350`, `--avcodec-fast`) while keeping comfortable buffering (`1500ms` / `800ms`) for remote HTTPS streams so playback begins as soon as seeders deliver bytes and continues buffering smoothly

### Added
- **In-Player Audio Boost & Night Mode Overlay (LibVLC Native DSP)**
  - New **Audio** pill button inside the player controls opening a dark translucent overlay featuring:
    - Active audio track pill (tap to switch tracks)
    - **Audio Delay** (`− | 0.000s | + | Reset`)
    - **Amplification** (`− | +dB | + | Keep for next videos` toggle, `-6..+12 dB`)
    - **Night Mode** (`Off | Light | Medium | Strong`) implemented via LibVLC's 10-band `MediaPlayer.Equalizer` (dialogue lift + rumble/peak taming across all codecs including E-AC-3 5.1)
  - Persisted Night Mode, amplification gain, and keep-for-next-videos defaults in DataStore
- **Material 3 Expressive Redesign & Big Posters**
  - Updated dark theme to deep obsidian (`#09090B`), expressive rounded cards/dialogs/bottom sheets, bold display typography, and pill buttons
  - Replaced docked bottom bar with a floating dark translucent pill navigation bar (strictly 4 tabs: `Home`, `Search`, `Add-ons`, `Settings`)
  - Upgraded `PosterCard` to big crisp rounded posters (`152.dp` wide, `16.dp` radius) with title + year underneath, plus a `500.dp` hero billboard on Home
  - Redesigned Tracking cards in Settings with a vibrant **Trakt** pink-to-crimson gradient card, sleek dark **Simkl** card, expandable key setup, `Sync now` pill button, `Visit` / `Disconnect` links, and last-synced readout

### Changed
- Bumped `versionCode` to `5`, `versionName` to `1.0.4`

## [v1.0.3] - 2026-12-26

Replaced `libtorrent4j` + `NanoHTTPD` with **Nuvio Engine `v0.1.9`** (`libnuvio_engine.so`) to permanently fix the `"Starting P2P engine…"` force-close on Android 14/15/16.

### Fixed
- **Root-Cause P2P Force-Close Elimination (`libtorrent4j` → `Nuvio Engine v0.1.9`)**
  - Replaced `libtorrent4j` (which ships `libdatachannel`/`libjuice` causing `Scudo ERROR: invalid chunk state` `SIGABRT` crashes in `RTC worker` / `juice poll` on Android 15/16 — `aldenml/libtorrent4j#316`, plus default `mmap` disk I/O aborts on Android 15 FUSE — `#317`) with **`NuvioMedia/nuvio-engine` `v0.1.9`** (`libnuvio_engine.so`)
  - Confirmed zero `RTC worker` / `juice poll` / `libdatachannel` symbols, POSIX disk I/O built-in, zero `libc++_shared.so` conflict (links only `libc.so`, `libm.so`, `libdl.so`), 16KB (`0x4000`) ELF page alignment on `arm64-v8a`, and built-in C++20 playback-aware piece scheduling + loopback HTTP `Range` streaming
  - Added RFC 4648 Base32 → lowercase hex `infoHash` conversion (`FormatUtils.normalizeInfoHashToHex`) so both hex and Base32 magnet links work seamlessly with `NuvioEngine`
  - Always appends deduplicated fast public trackers (`Constants.DEFAULT_TRACKERS`) to magnet URIs and hands `http://127.0.0.1:<port>/stream/<token>` directly to LibVLC on prepare for instant Nuvio/Stremio-speed playback startup
  - Removed obsolete `TorrentProxyServer.kt`, `org.libtorrent4j:*`, and `org.nanohttpd:nanohttpd` dependencies (smaller APK binaries)
- **Nuvio-Style P2P Streaming Settings**
  - Added `P2P Streaming` toggle, `Hide torrent stats` toggle (hides buffer/seeds/peers/speed in player overlays), `Torrent profile` (`Soft` / `Balanced` / `Fast`), `Torrent cache size` (`Memory` / `2 GB` / `5 GB` / `10 GB`), and async `Clear torrent cache` showing real used cache size

### Changed
- Bumped `versionCode` to `4`, `versionName` to `1.0.3`
- Updated ProGuard keep rules for `com.nuvio.engine.**`
- Added `THIRD_PARTY_NOTICES.md` and updated `README.md` crediting Nuvio Engine (`GPL-3.0-or-later`)

## [v1.0.2] - 2026-12-26

Major startup speed, progressive stream loading, and Play force-close fixes modeled on NuvioMobile-Fast patterns.

### Fixed
- **Play Force-Close & Native Compatibility (Android 14/15)**
  - Upgraded `libtorrent4j` from `2.1.0-35` to `2.1.0-39` (NDK r29, OpenSSL 3.5.5, Boost 1.90, high-priority tracker announcements, and improved Android mmap/filename stability & 16KB page compatibility)
  - Fixed Compose `LazyColumn`/`LazyRow`/`LazyVerticalGrid` duplicate-key crashes across `StreamSelectionBottomSheet`, `DetailScreen`, `HomeScreen`, `SearchScreen`, and `PlayerScreen` (`itemsIndexed` keys + unique `:$idx` suffix on `StreamSource.id`)
  - Removed invalid LibVLC 3.x flags (`:hw-dec=1`, `:mediacodec-all`, `--clock-synchro=0`, `--sout-mux-caching`) and moved HW/SW decoding control strictly to `media.setHWDecoderEnabled(hw, !hw)` with valid `:codec=` options
  - Removed eager remote subtitle `media.addSlave()` before `mp.play()` so slow/failing subtitle hosts cannot stall or break video playback (external subtitles remain selectable in the Audio & Subtitles dialog)
  - Fixed `PlayerViewModel.onClosePlayer()` cancelling `torrentEngine.stop()` before teardown completed by adding uncancellable `TorrentEngine.stopAsync()` on the engine's `SupervisorJob` scope
  - Added `TorrentStats.requestId` session tracking so closing one P2P stream and opening another can never attach LibVLC to a stale loopback URL
  - Stopped holding `synchronized(lock)` across native `SessionManager.start()` / `download()`, and guarded `ensureSessionStarted()` against native load errors
- **Faster App Startup & Manual Stream Loading**
  - Added progressive `observeHomeCatalogRowsProgressive()` Flow so each Home catalog row renders immediately as it finishes instead of waiting for the slowest catalog
  - Added progressive `observeStreamsProgressive()` Flow + 5-minute in-memory stream cache + live per-add-on status pills inside `StreamSelectionBottomSheet` (streams appear in real time as each add-on responds)
  - Decoupled external subtitle fetching from stream discovery so slow subtitle add-ons never block the Manual stream picker or Auto (Best Seed) playback
  - Added speculative movie stream pre-warming on `DetailScreen` load and immediate cancellation of remaining stream HTTP requests when the user presses Play
  - Tuned OkHttp `ConnectionPool(16, 5m)`, `Dispatcher(maxRequests = 48, maxRequestsPerHost = 12)`, and tighter `6s`/`8s`/`8s` timeouts
  - Added `Constants.DEFAULT_TRACKERS` (appended deduplicated to every magnet/`infoHash`) and lowered default P2P pre-buffer (`1.5%`, `1.5 MB` floor / `12 MB` cap) for dramatically faster peer discovery and start-to-play latency

### Changed
- Bumped `versionCode` to `3`, `versionName` to `1.0.2`
- Added ProGuard keep rule for `org.libtorrent4j.swig.**`

## [v1.0.1] - 2026-12-26

Stability, startup performance, and stream ranking release.

### Fixed
- **Instantaneous App Startup**
  - Deferred notification channel creation off the main thread in `AritraFlixApp`
  - Added atomic disk cache (`HomeCatalogCache`) for instant repeat-launch Home catalog rendering with background refresh
  - Added dark pulsing hero and poster carousel skeleton for cold first-ever launches
  - Switched `AddonDao`, `AddonApi`, and `TmdbApi` injections to `dagger.Lazy` and tightened OkHttp connect/read/write timeouts (`8s`/`12s`/`12s`)
- **Auto (Best Seed) Stream Selection**
  - Rewrote multi-format seed parser (`FormatUtils.parseSeeders`) to handle emoji (`👤`/`👥`/`🌱`/`⬆`/`▲`), labels (`seeders:`, `seeds:`, trailing `142 seeders`), compact `S: 142` / `[S: 42]`, comma-separated counts (`1,245`), and explicit JSON `seeders` / `behaviorHints.seeders` fields
  - Added strict 40-hex / 32-Base32 `infoHash` validation and rejected malformed `magnet:` URIs and negative `fileIdx` values
  - Strictly filtered out dead `0`-seed torrents and unplayable entries in `StreamRanker.rankForAutoBestSeed`, ranking healthy seeded P2P streams strictly by highest active seed count (resolution/HDR/size as tie-breakers only)
- **Manual Play Crash & Proxy Stability**
  - Moved `TorrentEngine.startStream()`, `TorrentEngineService` teardown, and `PlayerViewModel` P2P preparation off the main thread onto `Dispatchers.IO`
  - Hardened `TorrentEngineService` against Android 14/15 `ForegroundServiceStartNotAllowedException` / `SecurityException` crashes
  - Wrapped `TorrentProxyServer.serve()`, seek/read hooks, and range checks in strict error handling returning clean HTTP `500`/`503` responses instead of crashing
  - Hardened `TorrentEngine` alert listeners, metadata handling, status polling, seek deadline resets, `validate_https_trackers` tuning, and real file extension tokens for faster LibVLC demuxing
  - Dispatched LibVLC `Playing`, `ES*`, and `EncounteredError` HW→SW fallback callbacks off the native callback thread onto `mainHandler`, cleared listeners before teardown, enforced forced software decoding (`force = true`) on fallback, retained external subtitles across reloads, and added `--avcodec-fast`
  - Added duplicate teardown guard (`hasExited`) and switched deprecated `Icons.Rounded.VolumeUp` to `Icons.AutoMirrored.Rounded.VolumeUp` in `PlayerScreen`
  - Parallelized `fetchStreams` and `fetchSubtitles` in `DetailViewModel` on `Dispatchers.IO`

### Changed
- Upgraded `org.videolan.android:libvlc-all` from `3.7.6` to `3.7.8`
- Expanded unit tests for `StreamRanker` and `AddonJsonParser`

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
