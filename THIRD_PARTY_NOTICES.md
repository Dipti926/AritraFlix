# Third-Party Notices

AritraFlix incorporates and builds upon the following open-source software:

## Nuvio Engine (`com.nuvio.engine` / `libnuvio_engine.so` v0.1.9)
- **Source:** https://github.com/NuvioMedia/nuvio-engine (release `v0.1.9`)
- **License:** GNU General Public License v3.0 or later (GPL-3.0-or-later)
- **SHA-256 (`nuvio-engine-android-0.1.9.aar`):** `cdfc993c98a6cd9c28b6807ffddcde8aed7bcc5574ef68040f086de744559c23`
- Provides the native C++20 libtorrent-based streaming engine (POSIX disk I/O, playback-aware piece scheduling, caching, and loopback HTTP Range streaming) and its Kotlin JNI wrapper (`app/src/main/java/com/nuvio/engine/`).

## libmpv-android (`dev.jdtech.mpv:libmpv` 0.5.1)
- **Source:** https://github.com/jarnedemeulemeester/libmpv-android (release `v0.5.1`)
- **License:** GNU General Public License v3.0 or later (GPL-3.0-or-later)
- Bundles `mpv 0.40.0`, `FFmpeg 7.1.1`, `libplacebo 7.351.0`, `libass 0.17.4`, `dav1d 1.5.1`, and `mbedtls 3.6.4` (with Android AAudio patch) built with 16 KB page-size alignment (`-Wl,-z,max-page-size=16384`).

## Other Android Libraries
- Jetpack Compose, Room, DataStore, Navigation, Hilt — Apache License 2.0
- Retrofit, OkHttp, Coil, Kotlin Coroutines, Kotlinx Serialization — Apache License 2.0

## Nuvio plugin runtime

- [quickjs-wrapper](https://github.com/HarlonWang/quickjs-wrapper) (Apache-2.0), which embeds [QuickJS](https://bellard.org/quickjs/) (MIT)
- [cheerio](https://github.com/cheeriojs/cheerio) (MIT) and its dependencies, bundled in `app/src/main/assets/nuvio/libs.js`
- [crypto-js](https://github.com/brix/crypto-js) (MIT), bundled in the same file

## User interface

- [Haze](https://github.com/chrisbanes/haze) (Apache-2.0): backdrop blur
