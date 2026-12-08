# KrizFlix

<p align="center">
  <img src="app/src/main/res/drawable/krizflix_app_icon_1796758727347.jpg" alt="KrizFlix" width="108" />
</p>

<p align="center">
  <strong>A fast, native Android media streaming &amp; catalog app built with Kotlin and Jetpack Compose.</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Platform Android" />
  <img src="https://img.shields.io/badge/Refresh%20Rate-120Hz%20%2F%20144Hz-E50914?style=flat-square" alt="120Hz / 144Hz Support" />
  <img src="https://img.shields.io/badge/Version-1.0.0%20(2009)-111111?style=flat-square" alt="Version 1.0.0" />
  <img src="https://img.shields.io/badge/Min%20SDK-24-blue?style=flat-square" alt="Min SDK 24" />
  <img src="https://img.shields.io/badge/License-MIT-brightgreen?style=flat-square" alt="MIT License" />
</p>

---

## Features

- **Native High Refresh Rate (120Hz / 144Hz)** — Automatically selects the display's highest native refresh rate with Android 14+ touch frame-rate boost, hardware-accelerated rendering, downsampled poster decoding, and optimized GPU blur passes for smooth scrolling.
- **Dark, AMOLED & Light Themes** — Seamlessly switch between Dark Mode, AMOLED Pure Black, and Light Mode from Settings or the navigation drawer.
- **Dynamic Edge-to-Edge Material 3 UI** — Built with Jetpack Compose featuring adaptive artwork color palettes, frosted glass floating navigation chrome, proper system bar insets, and fluid transitions.
- **Modular Source & Provider Manager** — Switch catalog sources directly from the **Choose source** drawer or open **Provider Manager** (`+ Add new source`) to install, manage, or test providers inside a sandboxed runtime.
- **Native Playback Engine** — Powered by AndroidX Media3 (ExoPlayer) with FFmpeg software audio/video decoding, HLS & DASH support, customizable subtitles, aspect ratios, playback speed, sleep timer, and Picture-in-Picture mode.
- **Google Cast Integration** — Cast directly to Chromecast-enabled TVs and speakers with a built-in mini cast bar and expanded playback controls.
- **Watchlist, Continue Watching & Offline Downloads** — Resume playback across providers or local video files, bookmark favorites, and download movies or episodes in the background via WorkManager.
- **Private & Clean** — Zero ads, zero analytics or crash-tracking SDKs, and zero intrusive pop-ups.

---

## App Information

| Property | Value |
| :--- | :--- |
| **App Name** | KrizFlix |
| **Application ID** | `com.kriztech.krizflix` |
| **Author** | [Kashif Raza](https://github.com/altkriz) (`@altkriz`) |
| **Repository** | [github.com/altkriz/KrizFlix](https://github.com/altkriz/KrizFlix) |
| **Version Name** | `1.0.0` |
| **Version Code** | `2009` |
| **Min SDK** | Android 7.0 (API 24) |
| **Target / Compile SDK** | Android 15 (API 35) |
| **Language & UI** | Kotlin, Jetpack Compose, Material 3 |

---

## Tech Stack

- **UI & Graphics**: Jetpack Compose, Material 3, Coil (`coil-compose`)
- **Media & Streaming**: AndroidX Media3 (ExoPlayer, HLS, DASH, MediaSession, UI), Jellyfin Media3 FFmpeg Decoder, NanoHTTPD, libtorrent4j
- **Casting**: Google Cast Framework (`play-services-cast-framework`), AndroidX MediaRouter
- **Networking & Background**: OkHttp, Kotlin Coroutines & Flow, AndroidX WorkManager

---

## Building from Source

### Prerequisites
- JDK 17
- Android SDK (API 35)
- Gradle 8.x (or Android Studio Ladybug+)

### Build Debug APK
```bash
git clone https://github.com/altkriz/KrizFlix.git
cd KrizFlix
./gradlew assembleDebug
```

The generated APK will be located at:
```text
app/build/outputs/apk/debug/app-debug.apk
```

---

## Project Structure

```text
.
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── assets/             # Sandboxed provider runtime & bundled catalog modules
│       ├── java/               # Kotlin source code (backend, player, downloads & Compose UI)
│       └── res/                # Drawables, adaptive KrizFlix launcher icon, fonts & strings
├── LICENSE                     # MIT License
└── README.md
```

---

## Author

Developed and maintained by **Kashif Raza** ([@altkriz](https://github.com/altkriz)).

---

## License

Copyright (c) 2026 **Kashif Raza** ([@altkriz](https://github.com/altkriz)).

This project is open source and licensed under the **MIT License**. See the [LICENSE](LICENSE) file for the full license text.
