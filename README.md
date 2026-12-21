<div align="center">
  <img src="app/src/main/res/drawable/ic_aperture_logo.png" alt="Aperture App Logo" width="128" height="128" />
  <h1>Aperture v2.0</h1>
  <p>
    <strong>An addon-driven Android &amp; Android TV media player built with Kotlin and Jetpack Compose.</strong>
  </p>
  <p>
    <a href="https://ayush9942.github.io/Aperture-addons-/"><img src="https://img.shields.io/badge/Addons_Hub-ayush9942.github.io-000000?style=for-the-badge&logo=githubpages&logoColor=white" alt="Official Addons Hub" /></a>
    <img src="https://img.shields.io/badge/Version-2.0.0-111111?style=for-the-badge" alt="Version 2.0.0" />
    <img src="https://img.shields.io/badge/Kotlin-2.1.20-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin 2.1.20" />
    <img src="https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
    <img src="https://img.shields.io/badge/Android-8.0%2B_%7C_TV-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+ and Android TV" />
    <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-222222?style=for-the-badge" alt="MIT License" /></a>
  </p>
</div>

---

## Overview

**Aperture** is a pure-black, glassmorphic Android media player client for **phones, tablets, and Android TV / Google TV**.

> **Zero Built-In Data · Zero Web Scraping · 100% Addon-Driven**
>
> Aperture contains **no bundled media, no preloaded catalogs, and no web scrapers**. By itself, the app has no content to browse or watch—**everything runs on addons that the user chooses to install** (via HTTPS URL or local `.json` manifest upload). Aperture only reads the structured JSON responses returned by your installed addons and streams those media URLs in the player.

- **Official Addons Website:** [https://ayush9942.github.io/Aperture-addons-/](https://ayush9942.github.io/Aperture-addons-/)

---

## Languages & Tech Stack

| Layer | Technologies |
| --- | --- |
| **Primary Language** | Kotlin (`2.1.20`, JVM 17) |
| **UI & Design** | Jetpack Compose (`BOM 2025.05.00`), Material Design 3, Navigation Compose |
| **Media Playback** | AndroidX Media3 (`ExoPlayer 1.6.1` — HLS, DASH, MP4, local files, OkHttp DataSource) |
| **Dependency Injection** | Hilt (`2.56.1`) with KSP (`2.1.20-2.0.0`) |
| **Networking & Parsing** | OkHttp (`4.12.0`), Kotlinx Serialization JSON (`1.8.1`), Kotlin Coroutines &amp; Flow |
| **Storage & Images** | Room (`2.7.1`, v4 schema), Preferences DataStore (`1.1.4`), Coil (`2.7.0`) |
| **Cloud Sync (Optional)** | Firebase Auth (Google Sign-In via Credential Manager), Cloud Firestore (`BoM 34.0.0`) |
| **Build, Rules &amp; Tooling** | Gradle Kotlin DSL (`AGP 8.9.1`), R8 Full Mode, Firebase Security Rules &amp; JS Rules Tests |

---

## How Addons Work (No Scraping)

Aperture does **not** scrape HTML web pages, run JavaScript scraper plugins (such as `.js` providers), or include hidden catalog endpoints. Every catalog, detail lookup, subtitle, and playable stream comes strictly from declarative JSON addons installed by the user:

- **Supported Manifest Formats:** Validated public HTTPS JSON manifests (`REST_DIRECT`, `REST_EMBED`, and `STREMIO_HTTP` protocol URLs including `stremio://.../manifest.json`) as well as local `.json` manifest file imports in **Settings → Addons**.
- **Strict Rejection of Scrapers:** `.js` scraper bundles, provider scraper scripts, private/local network targets, and P2P-only torrent hashes without direct HTTPS streams are rejected by `AddonManifestParser`.
- **Direct In-App Addon Installation:** Install featured addons (**MovieBox Aperture** or **Ani.pm**) from Home's empty state, the **Addons** switcher, **Settings → Addons**, or paste any compatible HTTPS / Stremio manifest URL or upload a `.json` file.
- **Active Addon Switcher:** Tap the running addon pill at the top of **Home** to switch between installed addons seamlessly.
- **Per-Addon Watch History:** **Continue Watching** and **Recently Watched** stay scoped to the addon you watched from, with one-tap removal and Undo.
- **Hold-to-Hide Categories:** Long-press any Home category row header or filter chip to hide it persistently per profile—or locally on device when signed out—and restore it anytime.

---

## Key Features

- **Glass & Classic UI Styles:** Switch between the curved frosted **Glass** interface (with smooth tab-swipe gestures and an interactive sliding nav pill) and the crisp **Classic** dark layout in **Settings → Appearance & UI**.
- **Built-In Player & External Player Support:** Stream addon-provided URLs in **Aperture Player** (Media3/ExoPlayer with quality, audio, subtitles, speed, aspect ratio, volume/brightness swipes, hold-for-2x, sleep timer, and playable PiP), or select **Ask Every Time** / any installed external player app in **Settings → Playback & Subtitles** with a **stream quality selector** shown right before launching the outside player.
- **Sandboxed Embed Fallback:** When an installed addon provides only an allowlisted embed page (`REST_EMBED`), `EmbedPlayerScreen` plays it inside a host-allowlisted, tracker-blocked view with matched player controls.
- **Built for Android TV & Google TV:** Side navigation rail, high-contrast focus outlines, and instant remote skip (`Rewind`/`Fast Forward`/`Left`/`Right` ±10s without moving focus).
- **Offline Downloads:** Save direct addon streams and subtitles into `Downloads/Aperture/<Title>/` and play them offline from **Saved → Downloads**.
- **Optional Profiles & Cloud Sync:** Completely usable without an account, or sign in with Google to sync watchlists, favorites, watch progress, hidden categories, and up to **6 profiles**.
- **Content Safety (`SAFE_ONLY`):** Settings toggle for NSFW/18+ filtering, plus a `-PsafeOnly=true` build flag that locks adult content permanently off at compile time.
- **In-App Diagnostics:** Inspect rotating client logs (`4 MB` cap) directly from **Settings → Storage & Diagnostics**.

---

## Building

### Prerequisites

- **JDK 17** and **Android SDK 35** (`minSdk 26`, `targetSdk 35`)
- Firebase config at `app/google-services.json` (matching application ID `com.aperture.app`)
  - For public forks and CI, supply it via the `GOOGLE_SERVICES_JSON` or `GOOGLE_SERVICES_JSON_BASE64` repository secret rather than committing credentials.

### Gradle Commands

```bash
# Run JVM unit tests
./gradlew :app:testDebugUnitTest

# Build Debug APK
./gradlew assembleDebug

# Build Safe-Only Debug APK (NSFW/18+ locked off)
./gradlew assembleDebug -PsafeOnly=true

# Build R8-minified Release APK (uses ANDROID_KEYSTORE_* env vars)
./gradlew assembleRelease
```

---

## CI/CD Workflows

| Workflow | Trigger | Artifact |
| --- | --- | --- |
| `.github/workflows/build.yml` | Push to `main`/`master` or manual | Signed Release APK (`aperture-release-apk`) |
| `.github/workflows/build-tv.yml` | Push to `main`/`master` or manual | Signed Android TV / Google TV APK (`aperture-tv-release-apk`) |
| `.github/workflows/build-safe.yml` | Push to `main`/`master` or manual | Signed Safe-Only Release APK (`aperture-safe-release-apk`) |
| `.github/workflows/build-debug.yml` | Manual (`workflow_dispatch`) | Debug APKs (`standard`, `tv`, `safe`, or `all`) |

### Release Signing Secrets

| Secret | Description |
| --- | --- |
| `KEYSTORE_BASE64` | Base64-encoded release `.jks` keystore |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | Signing key alias |
| `KEY_PASSWORD` | Signing key password |
| `GOOGLE_SERVICES_JSON` / `GOOGLE_SERVICES_JSON_BASE64` | Firebase `app/google-services.json` (when omitted from the repo) |

---

## Project Structure

- `app/src/main/java/com/aperture/app/` — Kotlin source (`data/`, `domain/`, `di/`, `ui/`)
- `firestore.rules`, `firebase-blueprint.json`, `firestore.test.js` — Cloud Firestore schema, zero-trust security rules, and unit tests
- `installation-counter/` — Optional anonymous install counter utilities
- `AGENT.md` — Architecture reference and contributor conventions

---

## Disclaimer — No Media Data & No Scraping

Aperture is strictly a **client media player** for user-installed declarative JSON addons:

- **No Media Data Included:** This app and repository contain **zero** movies, TV shows, anime, catalogs, streaming links, or copyrighted files.
- **No Scraping:** Aperture does **not** scrape HTML websites, extract media from third-party web pages, or execute JavaScript scraper plugins.
- **User-Installed Addons Only:** All catalogs and playable streams come solely from external JSON addons manually downloaded/installed by the user; Aperture simply streams the URLs provided by those addons. Users are solely responsible for the addons they install and ensuring compliance with their local laws.

---

## Developer

**Ayush Ranjan**
- Addons Website: [ayush9942.github.io/Aperture-addons-](https://ayush9942.github.io/Aperture-addons-/)
- GitHub: [github.com/Ayush9942](https://github.com/Ayush9942)
- Releases &amp; Updates: [@Ayuuu_Release](https://t.me/Ayuuu_Release)
- Telegram: [@ayush9942](https://t.me/ayush9942)

## License

Released under the [MIT License](LICENSE).
