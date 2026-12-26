# Third-Party Notices

AritraFlix incorporates and builds upon the following open-source software:

## Nuvio Engine (`com.nuvio.engine` / `libnuvio_engine.so` v0.1.9)
- **Source:** https://github.com/NuvioMedia/nuvio-engine (release `v0.1.9`)
- **License:** GNU General Public License v3.0 or later (GPL-3.0-or-later)
- **SHA-256 (`nuvio-engine-android-0.1.9.aar`):** `cdfc993c98a6cd9c28b6807ffddcde8aed7bcc5574ef68040f086de744559c23`
- Provides the native C++20 libtorrent-based streaming engine (POSIX disk I/O, playback-aware piece scheduling, caching, and loopback HTTP Range streaming) and its Kotlin JNI wrapper (`app/src/main/java/com/nuvio/engine/`).

## LibVLC (`org.videolan.android:libvlc-all` 3.7.8)
- **Source:** https://www.videolan.org/vlc/libvlc.html
- **License:** GNU Lesser General Public License v2.1 or later (LGPL-2.1-or-later)

## Other Android Libraries
- Jetpack Compose, Room, DataStore, Navigation, Hilt — Apache License 2.0
- Retrofit, OkHttp, Coil, Kotlin Coroutines, Kotlinx Serialization — Apache License 2.0
