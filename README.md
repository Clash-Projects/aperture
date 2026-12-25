<div align="center">
  <img src="app/src/main/res/drawable/ic_aperture_logo.png" alt="Aperture App Logo" width="128" height="128" />
  <h1>Aperture</h1>
  <p>
    <strong>A Material 3 Expressive Android, Tablet &amp; Android TV media hub for movies, TV shows, anime, manga, and novels.</strong>
  </p>
  <p>
    <img src="https://img.shields.io/badge/Version-2.0.0-111111?style=for-the-badge" alt="Version 2.0.0" />
    <img src="https://img.shields.io/badge/Kotlin-2.1.20-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin 2.1.20" />
    <img src="https://img.shields.io/badge/Jetpack_Compose-M3_Expressive-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose Material 3 Expressive" />
    <img src="https://img.shields.io/badge/Android-8.0%2B_%7C_Tablet_%7C_TV-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+, Tablet, and Android TV" />
    <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-222222?style=for-the-badge" alt="GPL-3.0 License" /></a>
  </p>
</div>

---

## About Aperture

**Aperture** is a modern, unified entertainment app built with Kotlin and Jetpack Compose for **phones, tablets, and Android TV / Google TV**. It brings discovery, library management, video playback, manga and novel reading, offline downloads, and multi-profile sync together in one fast, distraction-free interface.

By default, Aperture ships with **no bundled media files or preloaded streams**—connect your preferred user sources or browse built-in AniList discovery to populate Home, Search, and your personal library.

---

## What the App Offers

### Design & Adaptive Layouts
- **Material 3 Expressive UI (Default):** Tactile spring animations, frosted-glass containers, wavy progress indicators, and expressive typography across four color palettes—**Dynamic** (Material You wallpaper colors on Android 12+), **Google Default**, **Gray**, and **Black**.
- **Glass & Classic Modes:** Switch anytime in **Settings → Appearance** between **M3 Expressive**, frosted **Glass** (with tab-swipe gestures and an interactive floating dock), and minimal **Classic** surfaces.
- **Phone, Tablet & TV Optimized:** Automatically adapts from a single-handed bottom dock on phones to multi-column grids and grouped settings on tablets, plus a dedicated **Android TV / Google TV** side navigation rail with high-contrast D-pad focus rings.

### Unified Discovery & Library
- **Four Content Hubs:** Organize your experience cleanly across **Movies & Series**, **Anime**, **Manga**, and **Novels**, complete with an inline **Catalog Loader** on Home and built-in **AniList** anime/manga browsing.
- **Rich Detail Pages:** View artwork, ratings, cast lists, season/episode breakdowns (thumbnails, runtime, air dates, filler/recap tags), dub tracks, and chapter lists in one place, plus **trailers**, **related titles**, and a **next-episode countdown** for airing anime.
- **Personal Library & Clean Feeds:** Manage **Watchlist**, **Favorites**, **Continue Watching**, **Watch History**, and **Recent Searches**—and long-press any Home row or chip to hide categories you don't want to see.
- **Watched Marks & Quick Actions:** Mark one episode, or everything up to it, as watched. Long-press any poster to save, favorite, or share it.
- **Voice Search, Sorting & Shortcuts:** Search by voice, sort and filter saved titles, and jump to Search or Library from the launcher icon.
- **Backup & Restore:** Save the library, history, and addon list as one JSON file and restore it on another device. Newer progress on the device is kept.
- **Trakt.tv:** Connect an account (OAuth 2.0 PKCE) to add finished films and episodes with an IMDb id to your Trakt history.

### Playback, Readers & Downloads
- **Aperture Player (Media3 / ExoPlayer):** Supports HLS, DASH, MP4, MKV, and local files with quality picking, audio track switching, styled subtitles (online & local `.srt`/`.vtt`), speed presets, aspect ratio modes (`Fit`, `Fill`, `Zoom`, `16:9`, `4:3`), intro/outro skip prompts, sleep timer, playable **Picture-in-Picture** controls, and headset, Bluetooth, and system media controls.
- **Touch & TV Controls:** Swipe vertically for volume and brightness, press-and-hold for **2× speed**, or use Android TV remote keys (`Rewind`/`Fast Forward`/`Left`/`Right`) for instant seeking without losing focus.
- **External Player Integration:** Launch streams directly in your favorite installed external video player (or choose **Ask Every Time**) with an in-app quality selector beforehand.
- **Manga & Novel Readers:** Built-in image chapter reader for manga and customizable text reader for novels with saved reading progress.
- **Offline Downloads:** Download videos and subtitles directly to `Downloads/Aperture/<Title>/` and watch offline from **Library → Downloads**.

### Profiles, Sync & Safety
- **Zero-Login Ready:** Everything works locally on your device with zero account requirement.
- **Optional Google Sync & Up to 6 Profiles:** Sign in with Google (via Credential Manager) to sync watchlists, favorites, watch progress, hidden categories, and up to **6 custom watch profiles** (each with its own avatar, accent color, isolated history, and **Kids Profile** badge), plus one-tap **Delete Google Account** to permanently erase all cloud data and disconnect your account.
- **Content Safety & Diagnostics:** Built-in **18+ / NSFW** content filter toggle (and a `-PsafeOnly=true` build variant), tracker host blocking, and an in-app rotating diagnostics log viewer/exporter.

---

## Extensions (Brief)

Aperture stays lightweight and modular—connect compatible external catalogs and providers inside **Home → Catalog Loader** or **Settings → Extensions**, neatly organized under **Movies & Series**, **Anime**, **Manga**, and **Novels**, with simple enable/disable switches, health checks, and per-addon watch history attribution.

---

## Tech Stack

| Layer | Technologies |
| --- | --- |
| **Language** | Kotlin `2.1.20` (JVM 17) |
| **UI & Navigation** | Jetpack Compose (`BOM 2025.05.00`), Material Design 3 Expressive, Navigation Compose |
| **Playback & Media** | AndroidX Media3 (`ExoPlayer 1.6.1` — HLS, DASH, RTSP, OkHttp DataSource), Picture-in-Picture |
| **Architecture & DI** | Clean MVVM (`StateFlow` / Coroutines), Hilt `2.56.1` + KSP |
| **Local Storage** | Room `2.7.1` (per-profile partitioned schema), Preferences DataStore `1.1.4`, Coil `2.7.0` |
| **Cloud & Auth (Optional)** | Firebase Auth, Jetpack Credential Manager (Google Sign-In), Cloud Firestore (`BoM 34.0.0`) |
| **Build & Security** | Gradle Kotlin DSL (`AGP 8.9.1`), R8 Full Mode, Firebase Security Rules |

---

## Building Locally

### Prerequisites
- **JDK 17** and **Android SDK 35** (`minSdk 26`, `targetSdk 35`)
- Firebase `google-services.json` placed in `app/` matching application ID `com.aperture.app` (for optional Google Sign-In & Firestore sync)

### Commands

```bash
# Run JVM unit tests
./gradlew :app:testDebugUnitTest

# Build Debug APK
./gradlew assembleDebug

# Build Safe-Only Debug APK (NSFW filtering locked on)
./gradlew assembleDebug -PsafeOnly=true

# Build R8-minified Release APK
./gradlew assembleRelease
```

---

## Project Structure

- `app/src/main/java/com/aperture/app/` — App source organized across `data/`, `domain/`, `di/`, and `ui/`
- `firestore.rules`, `firebase-blueprint.json`, `firestore.test.js` — Firestore schema, owner-only security rules, and tests
- `AGENT.md` — Architecture and contributor conventions

---

## Disclaimer

Aperture is a standalone client player and reader application and does not bundle, host, or distribute any copyrighted media content. Users are solely responsible for the external sources they choose to connect and for complying with applicable local laws.

---

## Developer & License

**Ayush Ranjan**
- GitHub: [github.com/Ayush9942](https://github.com/Ayush9942)
- Releases &amp; Updates: [@Ayuuu_Release](https://t.me/Ayuuu_Release)
- Telegram: [@ayush9942](https://t.me/ayush9942)

Released under the [GNU General Public License v3.0](LICENSE).
