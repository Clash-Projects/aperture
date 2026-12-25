# AGENT.md — Aperture Project Guide

This document describes the architecture, file layout, data flow, Firebase integration, and build conventions for **Aperture** (Android & Android TV Media Platform, `v2.0.0` / `versionCode = 2`) so future contributors and AI agents can make safe, consistent changes.

---

## 1. Tech Stack & Build Configuration

- **Language & UI**: Kotlin `2.1.20`, Jetpack Compose (`BOM 2025.05.00`), Material 3 (pure-black `#000000` / `#0A0A0A` / charcoal surfaces with translucent glass panels)
- **DI**: Hilt `2.56.1` (`@HiltAndroidApp`, `@AndroidEntryPoint`, `@HiltViewModel`) with KSP `2.1.20-2.0.0`
- **Networking**: OkHttp `4.12.0` + `kotlinx.serialization` `1.8.1`
- **Local Persistence**: Room `2.7.1` (`ApertureDatabase`, version `4`, `MIGRATION_2_3`, `MIGRATION_3_4` with per-profile isolation) + isolated DataStores (`UserPreferencesRepository`, `AddonRepository`, `HiddenCategoriesRepository`, `AddonWatchHistoryRepository`)
- **Cloud Auth & Sync (Optional)**: Firebase BoM `34.0.0`, Firebase Auth (`Google Sign-In` via Jetpack Credential Manager `GetSignInWithGoogleOption`), Cloud Firestore (named database via `R.string.firestore_database_id` in `app/src/main/res/values/firebase_applet_config.xml`)
- **Media Playback & Downloads**: AndroidX Media3 `1.6.1` (`ExoPlayer`, HLS, DASH, `DefaultDataSource` + `OkHttpDataSource`), playable PiP with `RemoteAction`s, Android `DownloadManager` saving to public `Downloads/Aperture/<Title>/`
- **Image Loading**: Coil `2.7.0` (`ApertureApp` implements `ImageLoaderFactory`)
- **Min/Compile/Target SDK**: `26` / `35` / `35` (`app/build.gradle.kts`)
- **Application ID / Namespace**: `com.aperture.app` (no `.debug` suffix on debug builds so SHA-1 and `google-services.json` match)
- **Build Variants & Flags**:
  - `-PsafeOnly=true` sets `BuildConfig.SAFE_ONLY = true`, permanently locking NSFW/18+ filtering off at compile time.
- **R8 & Signing**:
  - `android.enableR8.fullMode=true` in `gradle.properties`
  - `isMinifyEnabled = true`, `isShrinkResources = true` for `release` in `app/build.gradle.kts`
  - Keep rules in `app/proguard-rules.pro` cover `kotlinx.serialization`, `com.aperture.app.data.cloud.**`, `@Keep`, `@DocumentId`/`@ServerTimestamp`, `androidx.credentials.**`, and `com.google.android.libraries.identity.googleid.**`
  - Release signing reads `ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`

---

## 2. Project Structure (`app/src/main/java/com/aperture/app/`)

```text
com.aperture.app/
├── ApertureApp.kt                        # Application class: Coil ImageLoader + AppLogger crash handler
├── MainActivity.kt                       # Single-activity Compose host + SplashScreen + AccountSession wiring
├── di/
│   └── AppModule.kt                      # Hilt singletons: Json, OkHttpClient, Room DB v4, DAOs, FirebaseAuth, named FirebaseFirestore
├── data/
│   ├── addon/
│   │   ├── AddonManifestParser.kt      # Parses Aperture native + Stremio HTTP JSON manifests; blocks Nuvio .js scrapers
│   │   ├── AddonModels.kt                # @Serializable manifest/installed/featured DTOs + AddonHubConfig + AddonValidator
│   │   ├── AddonRepository.kt            # Isolated DataStore ("aperture_addons") CRUD + active Home/Catalog addon IDs
│   │   ├── AniListMetadataClient.kt      # AniList GraphQL catalog/detail client for anime addons (e.g., Ani.pm)
│   │   ├── RestEmbedAddonClient.kt       # Official REST addon client using singleton OkHttpClient + defensive JSON parsing
│   │   └── StremioHttpClient.kt          # Pure HTTPS Stremio-protocol REST client (/catalog, /meta, /stream, /subtitles)
│   ├── cloud/
│   │   ├── AccountRepository.kt          # Optional Google Sign-In, multi-profile CRUD (max 6), per-profile Firestore sync
│   │   ├── AvatarImageHelper.kt          # Zero-permission Photo Picker JPEG compression (160x160 base64 data URI) & safe decoding
│   │   ├── CloudModels.kt                # @Keep Firestore models: UserAccount, WatchProfile, CloudLibraryItem, CloudWatchProgress
│   │   └── FirestoreErrorHandler.kt      # Structured JSON logging for Firestore errors
│   ├── download/
│   │   └── MediaDownloadManager.kt       # DownloadManager wrapper, public Downloads/Aperture/ paths, in-app playback payload builder
│   ├── local/
│   │   └── ApertureDatabase.kt           # Room v4 entities (LibraryItem, WatchProgress, Provider, RecentSearch, Download) & DAOs
│   ├── logging/
│   │   └── AppLogger.kt                  # 4 MB rotating file logger + global UncaughtExceptionHandler
│   ├── network/
│   │   └── TrackerBlocker.kt             # Ad/tracker host blocking for addon requests and sandboxed EmbedPlayerScreen
│   ├── preferences/
│   │   ├── AddonWatchHistoryRepository.kt# Per-profile DataStore ("aperture_addon_history") attributing watch progress to addons
│   │   ├── HiddenCategoriesRepository.kt # Per-profile hidden Home rows & filter chips (DataStore + Firestore sync)
│   │   └── UserPreferencesRepository.kt  # DataStore preferences (quality, audio, speed, aspect, seek, PiP, gestures, subtitles, NSFW)
│   ├── provider/
│   │   └── PlaybackProvider.kt           # Modular PlaybackProvider interface & PlaybackProviderManager
│   ├── remote/
│   │   ├── MediaApiConfig.kt             # Centralized JSON API paths, TabId & SubjectType enums
│   │   ├── MediaHttpClient.kt            # Async OkHttp JSON client bound to active user-installed addon, mirror failover, TTL cache
│   │   └── model/
│   │       └── MediaRemoteModels.kt      # @Serializable DTOs for home, search, detail, play, captions, suggest
│   ├── repository/
│   │   ├── EpisodeMetadataRepository.kt  # Episode titles/metadata lookup and caching
│   │   ├── LibraryRepository.kt          # Watchlist, Favorites, History, Continue Watching, Recent Searches, cloud sync helpers
│   │   ├── MediaRepository.kt            # Maps remote DTOs to domain models (deduplicated cast, NSFW checks, fallback helpers)
│   │   └── UserDataExportRepository.kt   # Backup and restore of watchlist, favorites, history & addons as JSON
│   └── tracker/
│       ├── TraktAuthRepository.kt        # Trakt.tv OAuth 2.0 PKCE login and token renewal (BuildConfig.TRAKT_CLIENT_ID only, DataStore session)
│       └── TraktHistorySync.kt           # Adds finished items with an IMDb id to Trakt history
├── data/update/
│   └── AppUpdateChecker.kt               # Checks GitHub Clash-Projects/aperture latest release & opens release/APK links
├── domain/
│   └── model/
│       ├── ContentSafetyFilter.kt        # Strict NSFW/18+ filtering for discovery, posters, details, and playback
│       ├── EpisodeQueryParser.kt         # Season/episode query parsing helpers
│       ├── LocalGenreCatalog.kt          # Curated local genre/filter catalog
│       ├── MediaDomainModels.kt          # Domain models: MediaItem, HomeFeed, MediaDetail, StreamSource, SubtitleTrack, UserPreferences
│       └── PlaybackPreferenceResolver.kt # Quality, audio, and subtitle preference matching
└── ui/
    ├── theme/
    │   └── ApertureTheme.kt              # Color schemes, Figtree typography, shapes
    ├── components/
    │   ├── DetailParts.kt                # Shared title page: DetailHero, DetailAction, EpisodeRow, CastRow, ExpandableText
    │   ├── HeroCarousel.kt               # Featured titles on Home and addon catalogs
    │   ├── Controls.kt                   # ApertureChip, PillButton, SortMenuButton, TitleMetaLine, StatusBarScrim, KeepScreenOn
    │   ├── TitleActions.kt               # Long-press sheet on posters (save, favorite, share)
    │   ├── ArtworkTint.kt                # Background tint taken from artwork
    │   ├── ApertureComponents.kt         # GlassPanel, apertureFocusRing (on-top TV ring), Poster/Search/Continue cards, Rows
    │   ├── AppOpenRefreshHintPopup.kt    # Subtle launch/refresh status pill
    │   ├── ProfileAvatar.kt              # Reusable circular avatar (base64 data URI, HTTPS URL, or colored initial fallback)
    │   └── UpdateAvailableDialog.kt      # In-app update popup with Download Here & GitHub Release actions
    ├── navigation/
    │   ├── ApertureNavigation.kt         # NavHost + adaptive bottom bar / TV side NavigationRail + LocalIsTv provider
    │   ├── AppLifecycleCoordinator.kt    # Tracks foreground/reopen transitions
    │   └── PlaybackSessionHolder.kt      # Holds active PlaybackLaunchPayload & EmbedPlaybackPayload across navigation
    └── screens/
        ├── startup/StartupViewModel.kt
        ├── addon/AddonBrowserScreen.kt, AddonBrowserViewModel.kt & AddonDetailView.kt
        ├── home/HomeScreen.kt & HomeViewModel.kt
        ├── search/SearchScreen.kt & SearchViewModel.kt
        ├── details/DetailsScreen.kt, DetailsViewModel.kt & DownloadOptionsSheet.kt
        ├── player/PlayerScreen.kt, PlayerViewModel.kt, PlayerSheets.kt, PlayerUiComponents.kt, SubtitleParser.kt, ExternalPlayerHelper.kt, EmbedPlayerScreen.kt, EmbedPlayerSheets.kt & EmbedPlayerViewModel.kt
        ├── library/LibraryScreen.kt & LibraryViewModel.kt    # Watchlist, Favorites, History, and Downloads (in-app & external play)
        └── settings/AccountSection.kt, AddonsSection.kt, SettingsScreen.kt, SettingsSubMenus.kt & SettingsViewModel.kt
```

---

## 3. Key Architectural Rules (Do Not Break)

1. **Always pass `detailPath` (slug) alongside `subjectId`**:
   - Detail and playback endpoints require `detailPath` (`slug`).
   - If metadata lookup fails for a poster on Home, `DetailsScreen` redirects via `onFallbackToSearch` so the user lands directly on Search with that title query.
2. **Prevent Compose LazyList Duplicate-Key Crashes & Duplicate Cast**:
   - Always use `itemsIndexed(..., key = { idx, item -> "${idx}_${item.id}" })` and `.distinctBy { it.id }` in repositories.
   - Deduplicate cast/crew entries by normalized name so each person appears once.
3. **Keep Playback Providers Independent of Metadata & Support Offline Files**:
   - `PlaybackProviderManager` resolves streams and subtitles independently of `MediaRepository`.
   - `PlayerScreen` uses `DefaultDataSource.Factory(context, okHttpDataSourceFactory)` so both remote HTTP streams and local `content://`/`file://` downloads play inside the app.
   - `PlayerViewModel` supports reading local subtitle files alongside remote captions.
4. **Strict Content Safety (NSFW / 18+)**:
   - When `allowNsfwContent` is `false` (or `BuildConfig.SAFE_ONLY == true`), `ContentSafetyFilter` must prevent adult entries from displaying posters (`AperturePosterCard` checks `LocalAllowNsfw`), appearing in lists/search, or starting playback.
5. **Playable PiP & Gestures**:
   - Picture-in-Picture registers play/pause and seek `RemoteAction`s so users can control playback while minimized.
   - Vertical volume/brightness swipes and press-and-hold-for-2x speed are user-toggleable from Settings (`UserPreferencesRepository`).
6. **Optional Firebase Auth & Firestore Rules**:
   - **Never block the app behind login.** Home, Search, Library, Downloads, and Player must stay fully usable when signed out.
   - Always obtain Firestore via `FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))`.
   - Never attach Firestore snapshot listeners or execute queries when `auth.currentUser?.uid` is null or blank.
   - Only use Google Sign-In via Credential Manager (`GetSignInWithGoogleOption`); never call `signInAnonymously()` or `signInWithEmailAndPassword()`.
   - When updating existing Firestore documents (`users/{uid}`, `profiles/{profileId}`, `library/{subjectId}`, `progress/{progressId}`), use partial `.update(...)` without overwriting immutable `userId`, `profileId`, or `createdAt` fields.
   - Encode profile pictures using `AvatarImageHelper` (zero-permission `PickVisualMedia`, `160x160` JPEG base64 `NO_WRAP` data URI under `110_000` chars).
   - Keep `firestore.rules`, `firebase-blueprint.json`, and `firestore.test.js` in sync whenever changing cloud schemas.
7. **Database Migrations**:
   - `ApertureDatabase` is at `version = 4` with `MIGRATION_2_3` (`downloads` table) and `MIGRATION_3_4` (per-profile isolation). Increment `version` and add a migration whenever modifying any `@Entity`.
8. **Crash & Diagnostic Logging**:
   - `AppLogger` writes to `filesDir/logs/aperture.log` (4 MB total across `aperture.log` + `aperture.log.1`). Log errors with `appLogger.e(tag, msg, throwable)` for inspection from **Settings → Diagnostics**.
9. **Multi-Ecosystem Declarative JSON Addons & Per-Addon Watch History**:
   - Do not bundle or hardcode personal addon repositories or media manifests inside this app repo.
   - Stored in isolated DataStore `"aperture_addons"` with separate `activeHomeAddonId` and `activeCatalogAddonId`. Users can install third-party `https://` or `stremio://` `manifest.json` URLs, paste manifest JSON, or import local `.json` files (`AddonRepository.installFromUri` via zero-permission `OpenDocument`) from Home, Switcher, and Settings → Addons (on both mobile and TV), optionally tagging an `AddonEcosystem` (`STREMIO`, `NUVIO`, `CLOUDSTREAM`, `ZANGETSU`, `APERTURE`).
   - `AddonManifestParser` accepts `REST_EMBED`, `REST_DIRECT`, and `STREMIO_HTTP` public HTTPS JSON manifests (max 64 KB) with optional `providers`/`sources` lists and `endpoints.streamPath` REST bridges. Enabled Stremio and REST bridge addons resolve streams & subtitles across `PlaybackProviderManager` (`StremioAddonPlaybackProvider` & `RestBridgePlaybackProvider`) labeled `"Ecosystem • AddonName"`. Aperture performs **no HTML webpage scraping**, bundles no catalog data, and strictly prohibits compiled plugins (`.cs3`, `.apk`, `.dex`), JS scraper scripts (`.js`), P2P-only torrent hashes without direct HTTPS streams, and dynamic code loading.
   - All requests inherit `TrackerBlockInterceptor`, enforce `safetyParam` (e.g., `adult=0`) when `allowNsfwContent` is `false`, and play embeds inside `EmbedPlayerScreen` with `allowedEmbedHosts` allowlisting and `TrackerBlocker` subresource blocking.
   - **Per-Addon Attribution (`AddonWatchHistoryRepository`)**: `PlayerViewModel` and `EmbedPlayerViewModel` tag watched `subjectId`s with their originating `addonId` (embed titles use `addon:<addonId>:<itemId>`), so **Continue Watching** and **Recently Watched** render only entries belonging to the active addon (`HomeViewModel` for direct catalog addons, `AddonBrowserViewModel` for anime/Stremio/REST catalog addons). Pre-attribution legacy progress falls back to direct REST catalog addons.
   - **Hidden Categories (`HiddenCategoriesRepository`)**: Users can hide both Home category rows and Home filter chips (excluding `"All"`) via long-press or the hide button, saved per profile / locally and synced to Firestore when signed in.
10. **Android TV / Google TV Compatibility**:
    - `ApertureNavigation` provides `LocalIsTv` (`isTelevisionDevice(context)`) and switches to a side `NavigationRail`.
    - Interactive UI elements use `Modifier.apertureFocusRing(...)`, which draws a high-contrast white ring via `drawWithContent` **above** child layers so posters/backgrounds never obscure focus, and disables heavy card/icon scale animations & Coil crossfade on TV to prevent D-pad scroll lag.
    - Both `PlayerScreen` and `EmbedPlayerScreen` wire a focusable root with `onPreviewKeyEvent` + `playPauseFocusRequester` so pressing `Rewind` / `Fast Forward` / `Skip` / `Step` remote keys (or `DPAD_LEFT` / `DPAD_RIGHT` while controls are hidden) seeks immediately by the chosen step with a cumulative `-10s`/`+10s` HUD pill without moving D-pad highlight onto a button, while other remote keys wake playback controls and `Menu`/`Settings`/`Info` opens Playback Settings directly.
11. **User Data Export & External Trackers (Trakt PKCE)**:
    - **JSON Export (`UserDataExportRepository`)**: Exposed in **Settings → Storage and backup → Backup** (`Save a backup` via `CreateDocument("application/json")` and `Share a backup` via `FileProvider` `shared_logs/`). Exports `schemaVersion = 1` JSON with `watchlist`, `favorites`, `watchHistory`, `continueWatching`, `recentSearches`, `hiddenCategories`, `installedAddons`, `downloads`, and `preferences`.
    - **Restore**: `readBackup` only parses, the settings dialog names the addons that would be installed, and `restoreBackup` then merges: saved titles are united and newer progress on the device wins.
    - **Model Property Conventions**: `InstalledAddon` wraps `manifest: AddonManifest` (`id`, `name`, `ecosystem: String`, `type: String`) alongside `sourceUrl` and `isEnabled` (not top-level `id`/`name`/`manifestUrl`/`enabled`). `UserPreferences` uses `defaultPlaybackSpeed` (not `playbackSpeed`).
    - **Trakt PKCE (`TraktAuthRepository`)**: Uses OAuth 2.0 PKCE (`S256`) with `BuildConfig.TRAKT_CLIENT_ID` (from `TRAKT_CLIENT_ID` env/secret; no embedded client secret) and `aperture://trakt/callback` deep-link handling in `AndroidManifest.xml` + `MainActivity.handleLink` (first `onCreate` and `onNewIntent`).
    - **R8 Keep Rules**: Whenever adding `@kotlinx.serialization.Serializable` classes in a new package (e.g., `data.repository`, `data.tracker`), add `-keep @kotlinx.serialization.Serializable` and `$$serializer` rules to `app/proguard-rules.pro` because `android.enableR8.fullMode=true` is enabled.
12. **Player State**:
    - The ExoPlayer listener is registered once. Values it reads that are not Compose state (current stream, next episode) must go through `rememberUpdatedState`, or it keeps acting on the first episode.
    - The player owns audio focus and one `MediaSession`. Release the session before the player.

---

## 4. CI/CD (`.github/workflows/`)

- Workflows: `build.yml` (release), `build-tv.yml` (TV release), `build-safe.yml` (safe-only release), `build-debug.yml` (manual debug matrix).
- Release workflows restore `app/google-services.json` from `secrets.GOOGLE_SERVICES_JSON_BASE64` or `secrets.GOOGLE_SERVICES_JSON` if absent, decode `KEYSTORE_BASE64`, build via `./gradlew assembleRelease` (with `-PsafeOnly=true` on safe builds), and upload the APK artifact.
- All build workflows pass `TRAKT_CLIENT_ID: ${{ secrets.TRAKT_CLIENT_ID }}` into `app/build.gradle.kts` (`BuildConfig.TRAKT_CLIENT_ID`).
- Ensure the **release keystore SHA-1 and SHA-256** fingerprints are registered in Firebase Console so Google Sign-In works in signed release builds as well as debug builds.
