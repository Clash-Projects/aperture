<div align="center">
  <img src="app/src/main/res/drawable/ic_aperture_logo.png" alt="Aperture Logo" width="120" height="120" />
  <h1>Aperture</h1>
  <p>
    <strong>A Material 3 Expressive media hub for movies, series, anime, manga, novels, and live sports — built for Android phones, tablets, and Android TV.</strong>
  </p>

  <p>
    <a href="https://github.com/Clash-Projects/aperture/releases/latest">
      <img src="https://img.shields.io/badge/Version-2.1.2-111111?style=for-the-badge" alt="Version 2.1.2" />
    </a>
    <img src="https://img.shields.io/badge/Kotlin-2.1.20-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin 2.1.20" />
    <img src="https://img.shields.io/badge/Compose-M3_Expressive-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose Material 3 Expressive" />
    <img src="https://img.shields.io/badge/Android-8.0%2B_%7C_Tablet_%7C_TV-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+, Tablet, and Android TV" />
    <a href="LICENSE">
      <img src="https://img.shields.io/badge/License-GPL--3.0-222222?style=for-the-badge" alt="GPL-3.0 License" />
    </a>
  </p>

  <p>
    <a href="https://github.com/Clash-Projects/aperture/releases/latest">
      <img src="https://img.shields.io/badge/Download_APK-Latest_Release-FFFFFF?style=flat-square&logo=github&logoColor=111111" alt="Download Latest APK" />
    </a>
    &nbsp;
    <a href="#features">
      <img src="https://img.shields.io/badge/Explore-Features-1E1F26?style=flat-square" alt="Features" />
    </a>
    &nbsp;
    <a href="#building-from-source">
      <img src="https://img.shields.io/badge/Build-From_Source-1E1F26?style=flat-square" alt="Build from Source" />
    </a>
    &nbsp;
    <a href="https://github.com/Clash-Projects/aperture/issues">
      <img src="https://img.shields.io/badge/Report-Issue-1E1F26?style=flat-square" alt="Report Issue" />
    </a>
  </p>
</div>

---

## Overview

**Aperture** brings discovery, library tracking, video playback, live sports streaming, manga and novel reading, offline downloads, and optional cloud sync into one fast, distraction-free Jetpack Compose app. It adapts cleanly from single-handed phones to widescreen tablets and 10-foot Android TV / Google TV screens.

By default, Aperture ships with **no bundled media, streams, or addon manifests** — connect your own compatible sources or browse the built-in AniList catalog for anime and manga discovery.

---

## Screenshots

> Add your clean exported screenshots to `docs/screenshots/` (or run the manual **[App screenshots](.github/workflows/screenshots.yml)** GitHub Action to capture phone, tablet, and TV screens) and uncomment the gallery below.

<!--
<div align="center">
  <table>
    <tr>
      <td align="center" width="33%">
        <img src="docs/screenshots/phone-home.png" alt="Phone Home" width="220" /><br />
        <sub><b>Phone · Home</b></sub>
      </td>
      <td align="center" width="33%">
        <img src="docs/screenshots/phone-details.png" alt="Details" width="220" /><br />
        <sub><b>Details &amp; Episodes</b></sub>
      </td>
      <td align="center" width="33%">
        <img src="docs/screenshots/phone-settings.png" alt="Settings" width="220" /><br />
        <sub><b>Grouped Settings</b></sub>
      </td>
    </tr>
  </table>
  <br />
  <table>
    <tr>
      <td align="center" width="50%">
        <img src="docs/screenshots/tablet-home.png" alt="Tablet Home" width="420" /><br />
        <sub><b>Tablet · Home</b></sub>
      </td>
      <td align="center" width="50%">
        <img src="docs/screenshots/player-live.png" alt="Player" width="420" /><br />
        <sub><b>Player &amp; Episode Drawer</b></sub>
      </td>
    </tr>
  </table>
</div>
-->

---

## Features

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>Discovery &amp; Media Hubs</h3>
      <ul>
        <li><b>Five Content Categories</b> — Movies &amp; TV, Anime, Manga, Novels, and Live Sports.</li>
        <li><b>Built-in AniList Discovery</b> — Browse trending anime &amp; manga, genres, airing countdowns, and episode details.</li>
        <li><b>Rich Detail Views</b> — Cast rows, trailers, related titles, season/episode breakdowns, thumbnails, runtimes, air dates, and filler tags.</li>
        <li><b>Smart Source Switcher</b> — Modern bottom-sheet switcher with animated category pills, counts, and inline provider toggles.</li>
        <li><b>Search &amp; Shortcuts</b> — Voice search, library sorting/filtering, and launcher shortcuts straight to Search or Library.</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>Playback &amp; Live Sports</h3>
      <ul>
        <li><b>Media3 / ExoPlayer Engine</b> — HLS, ClearKey-encrypted DASH, MP4, MKV, RTSP, and local file playback with exact custom request headers.</li>
        <li><b>Live DVR &amp; Behind-Live Indicator</b> — Shows how far back you are (e.g., <code>-00:25 • LIVE</code>) with one-tap jump to live and DVR scrubbing.</li>
        <li><b>Full Player Controls</b> — Audio &amp; subtitle pickers, speed presets, aspect ratio modes, intro/outro skips, sleep timer, and Picture-in-Picture.</li>
        <li><b>In-Player Episode Drawer</b> — Right-side drawer with episode banners, season switcher, search, progress bars, and Next Up card.</li>
        <li><b>Gestures, External Players &amp; TV</b> — Vertical volume/brightness swipes, hold for 2×, external player handoff, and Android TV remote keys.</li>
      </ul>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>Readers, Library &amp; Offline</h3>
      <ul>
        <li><b>Manga &amp; Novel Readers</b> — Built-in image chapter reader for manga and customizable text reader for novels with saved progress.</li>
        <li><b>Personal Library</b> — Watchlist, Favorites, Continue Watching, Watch History, and one-tap watched marks (single or up to current episode).</li>
        <li><b>Offline Downloads</b> — Save videos and subtitles to <code>Downloads/Aperture/&lt;Title&gt;/</code> and watch offline anytime.</li>
        <li><b>Backup &amp; Restore</b> — Export and restore your watchlist, favorites, history, and addon list as one JSON file.</li>
        <li><b>Long-Press Actions</b> — Save, favorite, share, or hide unwanted Home categories right from any poster or chip.</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>Adaptive Design, Sync &amp; Safety</h3>
      <ul>
        <li><b>M3 Expressive, Glass &amp; Classic</b> — Switch styles anytime, with Dynamic (Material You), Google Default, Gray, and Black palettes plus AMOLED mode.</li>
        <li><b>Phone, Tablet &amp; TV UI</b> — Cohesive rounded hero cards with ambient artwork tinting on phone &amp; tablet, full-width grouped tablet Settings, and a TV side rail with D-pad focus rings.</li>
        <li><b>Zero-Login or Google Sync</b> — Works fully offline/local, or sign in with Google for cloud sync and up to <b>6 watch profiles</b> (with Kids Profile support &amp; one-tap account deletion).</li>
        <li><b>Trakt.tv Integration</b> — Optional OAuth 2.0 PKCE scrobbling to keep finished films and episodes synced.</li>
        <li><b>Safety &amp; Diagnostics</b> — Built-in 18+ content filter (plus <code>-PsafeOnly=true</code> builds), tracker blocking, and a dedicated Debug &amp; Logs screen.</li>
      </ul>
    </td>
  </tr>
</table>

---

## Modular Extensions

Connect compatible external catalogs and providers inside **Home → Source Switcher** or **Settings → Addons**, supporting Stremio, Nuvio, CloudStream, Zangetsu, Aperture, and M3U/M3U8 playlists across **Movies & TV**, **Anime**, **Manga**, **Novels**, and **Sports**.

- **Strict Category Isolation** — Fallback resolution stays strictly within the matching content category (e.g., Sports never falls back to Movie or Anime providers).
- **Per-Provider Controls** — Enable/disable addons or sub-providers, run health checks, reorder priority, and transfer setups to TV via QR code.

---

## Tech Stack

| Layer | Technologies |
| --- | --- |
| **Language** | Kotlin `2.1.20` (JVM 17) |
| **UI & Styling** | Jetpack Compose (`BOM 2025.05.00`), Material 3 Expressive, Figtree typography, Haze `1.6.10` |
| **Navigation & DI** | Navigation Compose `2.8.9`, Clean MVVM (`StateFlow` / Coroutines), Hilt `2.56.1` + KSP |
| **Media & Playback** | AndroidX Media3 `1.6.1` (ExoPlayer, HLS, DASH ClearKey, RTSP, OkHttp DataSource, Session / PiP) |
| **Storage & Networking** | Room `2.7.1`, DataStore `1.1.4`, Coil `2.7.0`, OkHttp `4.12.0`, Jsoup `1.18.3`, ZXing `3.5.3` |
| **Cloud & Auth (Optional)** | Firebase BoM `34.0.0` (Auth + Cloud Firestore), Credential Manager `1.5.0` |
| **Build & Security** | Gradle Kotlin DSL (`AGP 8.9.1`), R8 Full Mode, Firebase Security Rules |

---

## Building from Source

### Prerequisites
- **JDK 17** and **Android SDK 35** (`minSdk 26`, `targetSdk 35`)
- Place `google-services.json` in `app/` matching `com.aperture.app` (for optional Google Sign-In & Firestore sync)

### Commands

```bash
# Clone the repository
git clone https://github.com/Clash-Projects/aperture.git
cd aperture

# Run JVM unit tests
./gradlew :app:testDebugUnitTest

# Build Debug APK
./gradlew assembleDebug

# Build Safe-Only Debug APK (18+ filtering locked on)
./gradlew assembleDebug -PsafeOnly=true

# Build R8-minified Release APK
./gradlew assembleRelease
```

---

## Project Structure

```text
app/src/main/java/com/aperture/app/
├── data/        # Addons, Room DB, DataStore, cloud sync, Trakt, logging, updates
├── di/          # Hilt dependency modules
├── domain/      # Models, playback preference resolution, content safety filters
└── ui/          # Theme, shared components, navigation, and feature screens
firestore.rules  # Owner-only Firestore security rules
AGENT.md         # Architecture & contributor conventions
```

---

## Disclaimer

Aperture is a standalone client player and reader application. It does not bundle, host, or distribute any copyrighted media, streams, or third-party addon code. Users are solely responsible for the external sources they choose to connect and for complying with applicable laws.

---

<div align="center">
  <img src="app/src/main/res/drawable/ic_aperture_logo.png" alt="Aperture" width="56" height="56" />
  <br />
  <br />
  <a href="https://github.com/Ayush9942">
    <img src="https://img.shields.io/badge/GitHub-Profile-181717?style=for-the-badge&logo=github&logoColor=white" alt="GitHub Profile" />
  </a>
  &nbsp;
  <a href="https://t.me/ayush9942">
    <img src="https://img.shields.io/badge/Telegram-Contact-26A5E4?style=for-the-badge&logo=telegram&logoColor=white" alt="Contact on Telegram" />
  </a>
  &nbsp;
  <a href="https://t.me/Ayuuu_Release">
    <img src="https://img.shields.io/badge/Telegram-Updates-1C2331?style=for-the-badge&logo=telegram&logoColor=26A5E4" alt="Updates Channel" />
  </a>
  &nbsp;
  <a href="https://github.com/Clash-Projects/aperture/releases">
    <img src="https://img.shields.io/badge/Releases-Download-24292F?style=for-the-badge&logo=android&logoColor=3DDC84" alt="Download Releases" />
  </a>
  <br />
  <br />
  <sub>Released under the <a href="LICENSE">GNU General Public License v3.0</a></sub>
</div>
