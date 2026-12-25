# Contributing to Aperture

Thank you for your interest in contributing to **Aperture**! This guide covers everything you need to build the project locally, follow project conventions, and submit clean pull requests.

Please also read and follow our [Code of Conduct](CODE_OF_CONDUCT.md) in all issues, pull requests, and discussions.

---

## Table of Contents

- [Project Architecture](#project-architecture)
- [Prerequisites](#prerequisites)
- [Getting Started & Building Locally](#getting-started--building-locally)
- [Running Tests](#running-tests)
- [Branching & Pull Request Workflow](#branching--pull-request-workflow)
- [What to Do & What Not to Do](#what-to-do--what-not-to-do)
- [Versioning & Releases](#versioning--releases)
- [License](#license)

---

## Project Architecture

Aperture follows a clean **MVVM** architecture written entirely in **Kotlin** with **Jetpack Compose** across phones, tablets, foldables, and **Android TV / Google TV**:

- **UI Layer:** Jetpack Compose (`BOM 2025.05.00`), Material Design 3 Expressive / Glass / Classic themes, Navigation Compose, adaptive layouts (`NavigationBar` on mobile, `NavigationRail` + `apertureFocusRing` on Android TV).
- **Media Playback:** AndroidX Media3 (`ExoPlayer 1.6.1` — HLS, DASH, SmoothStreaming, progressive streams, Picture-in-Picture with `RemoteAction`s, `OkHttpDataSource`).
- **Dependency Injection:** Dagger Hilt (`2.56.1`) with KSP.
- **Local Storage:** Room (`2.7.1`, `ApertureDatabase` `version = 5` with per-profile partitioning) and Preferences DataStore (`1.1.4`).
- **Networking & Images:** OkHttp `4.12.0` (with `TrackerBlockInterceptor`), Kotlinx Serialization `1.8.1`, Jsoup, and Coil `2.7.0`.
- **Cloud Sync (Optional):** Firebase Auth (Google Sign-In via Jetpack Credential Manager) and Cloud Firestore (`firestore.rules`, `firebase-blueprint.json`, `firestore.test.js`).

For deeper codebase details and module layout, see [AGENT.md](AGENT.md).

---

## Prerequisites

- **Android Studio** (Ladybug / Meerkat or newer)
- **JDK 17** (Eclipse Temurin recommended)
- **Android SDK** with **API 35** (`compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`)
- **Firebase Config (`app/google-services.json`):** Required by the Google Services Gradle plugin to compile locally. Create a Firebase project with Android application ID `com.aperture.app` and place `google-services.json` inside `app/` (do not commit personal production configs).
- **Optional Environment Variable:** `TRAKT_CLIENT_ID` if you are testing Trakt.tv OAuth 2.0 PKCE authentication locally.

---

## Getting Started & Building Locally

1. **Fork & Clone** the repository:

   ```bash
   git clone https://github.com/Clash-Projects/aperture.git
   cd aperture
   ```

2. **Place `google-services.json`** in `app/google-services.json` (matching `com.aperture.app`).

3. **Build the app** using the Gradle wrapper:

   ```bash
   # Standard Debug APK
   ./gradlew assembleDebug

   # Safe-Only Debug APK (18+ / NSFW filtering locked off at compile time)
   ./gradlew assembleDebug -PsafeOnly=true

   # R8-minified Release APK (requires release keystore environment variables)
   ./gradlew assembleRelease
   ```

> **Note:** Debug signing uses the repository's `debug.keystore` configuration automatically. Do not commit a `local.properties` file or modify signing configs.

---

## Running Tests

Always verify your changes compile cleanly and pass unit tests before submitting a pull request:

```bash
# Run all JVM unit tests
./gradlew :app:testDebugUnitTest

# Run version-bump CI script tests (if modifying .github/scripts/)
python3 -m unittest discover -s .github/scripts -p "test_*.py" -v
```

If you modify `firestore.rules` or `firebase-blueprint.json`, also verify rules with `firestore.test.js`.

---

## Branching & Pull Request Workflow

1. **Create a branch from `main`** using a clear, descriptive prefix:
   - `feat/your-feature-name` — new features or capabilities
   - `fix/issue-description` — bug fixes
   - `refactor/scope` — internal code cleanup without behavior changes
   - `tv/description` — Android TV / D-pad / focus improvements
   - `docs/topic` — documentation updates
2. **Keep pull requests focused.** Smaller, single-purpose PRs are much faster to review and merge.
3. **Describe your changes clearly:**
   - What problem does the PR solve or what feature does it add?
   - How did you test it (phone, tablet, Android TV, unit tests)?
   - Attach screenshots or screen recordings for UI changes whenever possible.
4. **Ensure CI passes** and address any review feedback constructively.

---

## What to Do & What Not to Do

### What to Do

- **Use Jetpack Compose & Material 3:** Build UI with Compose and `MaterialTheme.colorScheme` / `ApertureColors` rather than XML layouts or hardcoded screen pixel dimensions.
- **Support Android TV & Accessibility:** Use `Modifier.apertureFocusRing(...)` on interactive controls, ensure at least `48.dp` touch targets, and provide meaningful `contentDescription` values on icons and images.
- **Keep Core Playback Account-Free:** All discovery, library, addon, download, and player flows must work cleanly even when signed out of Google/Firebase.
- **Respect Content Safety Guards:** Honor `ContentSafetyFilter` and `BuildConfig.SAFE_ONLY` across home feeds, posters, search, details, and playback.
- **Handle Schema & R8 Changes Properly:** Increment `ApertureDatabase` version and add a tested `Migration` for any Room `@Entity` change, and add ProGuard keep rules in `app/proguard-rules.pro` for `@Serializable` classes in new packages (`R8 fullMode` is enabled).
- **Write Clean Kotlin & Unit Tests:** Prefer `ViewModel` + `StateFlow`, avoid duplicate `LazyList` keys (always pair indices or distinct IDs), and add unit tests for parsing, business logic, or bug fixes.

### What Not to Do

- **Do NOT hardcode personal addons, private URLs, or secrets:** Never embed third-party repository URLs, copyrighted stream manifests, API keys, `TRAKT_CLIENT_ID` values, or Firebase secrets in source files.
- **Do NOT commit keystores, `local.properties`, or personal `google-services.json`:** Never alter `debug.keystore`, `debug.keystore.base64`, or remove `signingConfigs` in `app/build.gradle.kts`.
- **Do NOT bundle compiled binaries or unsafe scraping:** Aperture strictly prohibits compiled plugin binaries (`.cs3`, `.apk`, `.dex`), dynamic code loading, and bundled media/streams.
- **Do NOT disable or bypass privacy guards:** Never remove `TrackerBlockInterceptor` or introduce ad/analytics/tracking SDKs.
- **Do NOT create dead-end UI or break existing profiles:** Avoid non-functional buttons/toggles, and preserve multi-profile isolation (`profileId`) in Room and DataStore.
- **Do NOT submit uncompiled code or low-effort automated PRs:** Every PR should build cleanly and have human-verified changes.

---

## Versioning & Releases

- Manual version bumps are **not** required inside feature or fix PRs.
- On every push to `main` (or `master`), GitHub Actions automatically increments `versionName` by `0.0.1` (rolling `x.y.9` to `x.(y+1).0`), increments `versionCode` by `1`, tags the commit, and builds the Standard, TV, and Safe release APKs.

---

## License

By contributing to Aperture, you agree that your contributions will be licensed under the **GNU General Public License v3.0**. See [LICENSE](LICENSE) for full details.
