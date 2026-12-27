# AGENT.md — Aperture Project Guide

This document describes the architecture, file layout, data flow, Firebase integration, native extension runtime, and build conventions for **Aperture** (Android & Android TV Media Platform, `v2.1.2` / `versionCode = 14`) so future contributors and AI agents can make safe, consistent changes.

---

## 1. Tech Stack & Build Configuration

- **Language & UI**: Kotlin `2.1.20`, Jetpack Compose (`BOM 2025.05.00`), Material 3 (pure-black `#000000` / `#0A0A0A` / charcoal surfaces with translucent glass panels), Haze `1.6.10`
- **DI**: Hilt `2.56.1` (`@HiltAndroidApp`, `@AndroidEntryPoint`, `@HiltViewModel`) with KSP `2.1.20-2.0.0`
- **Networking & Parsing**: OkHttp `4.12.0`, `kotlinx.serialization` `1.8.1`, Jackson `2.18.2` (`jackson-databind` + `jackson-module-kotlin`), Jsoup `1.18.3`, ZXing core `3.5.3`
- **Local Persistence**: Room `2.7.1` (`ApertureDatabase`, version `5`, `MIGRATION_2_3`, `MIGRATION_3_4`, `MIGRATION_4_5` with per-profile isolation and resumable download metadata) + isolated DataStores (`UserPreferencesRepository`, `AddonRepository`, `HiddenCategoriesRepository`, `AddonWatchHistoryRepository`, `ReadingProgressRepository`, `DefaultPlaybackAddonStore`, `RememberedStreamStore`) + read-only native extension storage (`NativeExtensionStore` under `filesDir/native_ext/`)
- **Cloud Auth & Sync (Optional)**: Firebase BoM `34.0.0`, Firebase Auth (`Google Sign-In` via Jetpack Credential Manager `GetSignInWithGoogleOption`), Cloud Firestore (named database via `R.string.firestore_database_id` in `app/src/main/res/values/firebase_applet_config.xml`)
- **Media Playback & Downloads**: AndroidX Media3 `1.7.1` (`ExoPlayer`, HLS, DASH, SmoothStreaming, `DefaultDataSource` + `OkHttpDataSource`, `media3-session`) + Jellyfin FFmpeg decoder (`1.6.1+2`), playable PiP with `RemoteAction`s, `MediaDownloadManager` (resumable HTTP downloads + headers/cookies persistence)
- **Image Loading**: Coil `2.7.0` (`ApertureApp` implements `ImageLoaderFactory`)
- **Min/Compile/Target SDK**: `26` / `35` / `35` (`app/build.gradle.kts`)
- **Application ID / Namespace**: `com.aperture.app` (product flavors: `mobile`, `tv`; `tv` keeps `com.aperture.app` by default unless `-PtvSeparateAppId=true` is passed)
- **Build Variants & Flags**:
  - `-PsafeOnly=true` sets `BuildConfig.SAFE_ONLY = true`, permanently locking NSFW/18+ filtering off at compile time.
  - `TRAKT_CLIENT_ID` and `SIMKL_CLIENT_ID` are passed via environment variables into `BuildConfig` (`SIMKL_CLIENT_ID` has public OAuth PKCE fallback IDs per flavor).
- **R8 & Signing**:
  - `android.enableR8.fullMode=true` in `gradle.properties`
  - `isMinifyEnabled = true`, `isShrinkResources = true` for `release` in `app/build.gradle.kts`
  - Keep rules in `app/proguard-rules.pro` cover `kotlinx.serialization`, `com.aperture.app.data.cloud.**`, `com.aperture.app.data.extension.**`, `com.lagradost.**`, `com.fasterxml.jackson.**`, `kotlin.**`, `kotlin.reflect.**`, `kotlinx.coroutines.**`, `kotlinx.serialization.**`, `okhttp3.**`, `okio.**`, `org.jsoup.**`, `@Keep`, `@DocumentId`/`@ServerTimestamp`, WebView `@JavascriptInterface` bridges (`NuvioJsRunner`), Media3 FFmpeg JNI bindings, `androidx.credentials.**`, and `com.google.android.libraries.identity.googleid.**`
  - Release signing reads `ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`

---

## 2. Project Structure (`app/src/main/java/`)

```text
app/src/main/java/
├── com/aperture/app/
│   ├── ApertureApp.kt                        # Application class: Coil ImageLoader + AppLogger crash handler
│   ├── MainActivity.kt                       # Single-activity Compose host + SplashScreen + deep-link OAuth callbacks
│   ├── di/
│   │   └── AppModule.kt                      # Hilt singletons: Json, OkHttpClient, Room DB v5 (migrations 2→5), DAOs, Firebase
│   ├── data/
│   │   ├── addon/
│   │   │   ├── AddonManifestParser.kt        # Parses Aperture, Stremio, Nuvio, CloudStream (repo/plugins + sha256), Zangetsu & M3U manifests
│   │   │   ├── AddonModels.kt                # @Serializable manifest/installed/repo DTOs + AddonHubConfig + AddonEcosystem + AddonValidator
│   │   │   ├── AddonRepository.kt            # Isolated DataStore ("aperture_addons") CRUD, repo installs, updates, native consent flow & testing
│   │   │   ├── AddonScriptStore.kt           # Disk + memory cache for JS plugin/extractor scripts ("filesDir/addon_scripts/")
│   │   │   ├── AniListMetadataClient.kt      # AniList GraphQL catalog/detail client for anime & manga
│   │   │   ├── ExtensionBridgeClient.kt      # Optional IPC client for companion bridge ContentProvider
│   │   │   ├── LegadoRuleEngine.kt           # Declarative Legado rule parser for reading sources
│   │   │   ├── M3uPlaylistParser.kt          # IPTV / M3U / M3U8 playlist parser
│   │   │   ├── NuvioJsRunner.kt              # WebView-based on-device JS plugin runner (Nuvio, Zangetsu, Sora, Seanime, LNReader)
│   │   │   ├── ReadingCatalogMerger.kt       # Merges reading catalogs across installed manga/novel providers
│   │   │   ├── RestEmbedAddonClient.kt       # REST addon & stream-bridge client using singleton OkHttpClient
│   │   │   ├── SourceHealthStore.kt          # Per-provider latency ranking, cooldowns & auto-disable failure tracking
│   │   │   ├── StreamCandidateMatcher.kt     # Episode/title stream matching helpers
│   │   │   ├── StremioHttpClient.kt          # HTTPS Stremio REST client (/catalog, /meta, /stream, /subtitles)
│   │   │   ├── StremioProtocolParser.kt      # Stremio response normalization & skip/subtitle parsing
│   │   │   └── TvAddonTransferServer.kt      # Local LAN HTTP server for TV QR addon transfer
│   │   ├── cloud/
│   │   │   ├── AccountRepository.kt          # Optional Google Sign-In, multi-profile CRUD, per-profile Firestore sync
│   │   │   ├── ActiveProfileStore.kt         # Persists active local/cloud profile ID
│   │   │   ├── AvatarImageHelper.kt          # Zero-permission Photo Picker JPEG compression (160x160 base64 data URI)
│   │   │   ├── CloudModels.kt                # @Keep Firestore models: UserAccount, WatchProfile, CloudLibraryItem, CloudWatchProgress
│   │   │   └── FirestoreErrorHandler.kt      # Structured JSON logging for Firestore errors
│   │   ├── debrid/
│   │   │   └── DebridResolver.kt             # Optional user-configured debrid resolver for magnet streams
│   │   ├── download/
│   │   │   └── MediaDownloadManager.kt       # Resumable HTTP downloader with persisted headers/cookies & offline playback payloads
│   │   ├── extension/                        # Universal native extension runtime (CloudStream .cs3 first; SPI-extensible)
│   │   │   ├── CloudStreamRuntime.kt         # CloudStreamNativeBackend (DexClassLoader, MainAPI/BasePlugin lifecycle, mapping)
│   │   │   ├── NativeExtensionBackend.kt     # Ecosystem-agnostic NativeExtensionBackend & LoadedNativePlugin SPI interfaces
│   │   │   ├── NativeExtensionManager.kt     # Orchestrator: inspect, consent staging, load/unload, home/search/detail/streams, test
│   │   │   ├── NativeExtensionModels.kt      # Ecosystem, trust level, security report, manifest, installed record & unified DTOs
│   │   │   ├── NativeExtensionSecurityGuard.kt # Archive hardening, SHA-256 pinning, update checks, SSRF/cookie guard, context wrapper, log redaction
│   │   │   └── NativeExtensionStore.kt       # Read-only verified .cs3 storage ("filesDir/native_ext/"), odex/sandbox dirs & index
│   │   ├── local/
│   │   │   └── ApertureDatabase.kt           # Room v5 entities (LibraryItem, WatchProgress, Provider, RecentSearch, Download) & DAOs
│   │   ├── logging/
│   │   │   └── AppLogger.kt                  # 4 MB rotating file logger with secret redaction + global UncaughtExceptionHandler
│   │   ├── network/
│   │   │   ├── RawIsoHttpSender.kt           # Isolated low-level HTTP request helper
│   │   │   ├── TrackerBlockInterceptor.kt    # OkHttp interceptor enforcing TrackerBlocker + DNT/Sec-GPC headers
│   │   │   └── TrackerBlocker.kt             # Ad/tracker/telemetry host & path blocking and tracking-param stripping
│   │   ├── preferences/
│   │   │   ├── AddonWatchHistoryRepository.kt # Per-profile DataStore attributing watch progress to originating addons
│   │   │   ├── DefaultPlaybackAddonStore.kt  # Per-category default playback addon preference
│   │   │   ├── HiddenCategoriesRepository.kt # Per-profile hidden Home rows & filter chips (DataStore + Firestore sync)
│   │   │   ├── ReadingProgressRepository.kt  # Per-profile manga/novel chapter progress store
│   │   │   ├── RememberedStreamStore.kt      # Remembers last chosen stream/source per title
│   │   │   └── UserPreferencesRepository.kt  # DataStore prefs (quality, audio, speed, aspect, seek, PiP, gestures, subtitles, NSFW, UI style)
│   │   ├── provider/
│   │   │   ├── IntroDbClient.kt              # Intro/outro/recap skip segment lookup
│   │   │   ├── PlaybackProvider.kt           # PlaybackProvider interface & PlaybackProviderManager (Addon, Stremio, REST, JS, CS3, Custom)
│   │   │   └── ReadingProvider.kt            # Reading provider contracts & chapter/page DTOs
│   │   ├── remote/
│   │   │   ├── MediaApiConfig.kt             # Centralized JSON API paths, TabId & SubjectType enums
│   │   │   ├── MediaHttpClient.kt            # Async OkHttp JSON client bound to active addon, mirror failover, TTL cache
│   │   │   └── model/
│   │   │       └── MediaRemoteModels.kt      # @Serializable DTOs for home, search, detail, play, captions, suggest
│   │   ├── repository/
│   │   │   ├── EpisodeMetadataRepository.kt  # Episode titles/metadata lookup and caching
│   │   │   ├── LibraryRepository.kt          # Watchlist, Favorites, History, Continue Watching, Recent Searches, cloud sync
│   │   │   ├── MediaRepository.kt            # Maps remote DTOs to domain models (deduplicated cast, NSFW checks)
│   │   │   └── UserDataExportRepository.kt   # JSON backup and restore of library, progress, addons & prefs
│   │   ├── tracker/
│   │   │   ├── MdblistAccountSync.kt, MdblistAuthRepository.kt, MdblistClient.kt
│   │   │   ├── SimklAccountSync.kt, SimklAuthRepository.kt, SimklClient.kt
│   │   │   ├── TrackerFullSyncManager.kt     # Coordinates full sync across connected trackers
│   │   │   └── TraktAccountSync.kt, TraktAuthRepository.kt, TraktClient.kt, TraktHistorySync.kt
│   │   └── update/
│   │       └── AppUpdateChecker.kt           # Checks GitHub Clash-Projects/aperture latest release
│   ├── domain/model/
│   │   ├── ContentSafetyFilter.kt            # Strict NSFW/18+ filtering for discovery, posters, details, and playback
│   │   ├── EpisodeQueryParser.kt             # Season/episode query parsing helpers
│   │   ├── LocalGenreCatalog.kt              # Curated local genre/filter catalog
│   │   ├── MediaDomainModels.kt              # Domain models: MediaItem, HomeFeed, MediaDetail, StreamSource, SubtitleTrack, UserPreferences
│   │   ├── PlaybackPreferenceResolver.kt     # Quality, audio, and subtitle preference matching
│   │   └── SkipSegmentParser.kt              # Parses intro/outro/recap/credits skip segments across ecosystems
│   └── ui/
│       ├── theme/
│       │   └── ApertureTheme.kt              # Color schemes, expressive themes, typography, shapes
│       ├── components/
│       │   ├── ApertureComponents.kt         # GlassPanel, apertureFocusRing, Poster/Search/Continue cards, Rows
│       │   ├── ApertureExpressiveLoading.kt  # Consistent monochrome loading indicators
│       │   ├── ArtworkTint.kt                # Background tint extracted from artwork
│       │   ├── Controls.kt                   # ApertureChip, PillButton, SortMenuButton, TitleMetaLine, StatusBarScrim, KeepScreenOn
│       │   ├── DetailParts.kt                # Shared title page parts: DetailHero, DetailAction, EpisodeRow, CastRow, ExpandableText
│       │   ├── HeroCarousel.kt               # Featured titles carousel on Home and addon catalogs
│       │   ├── PlaybackAddonPickerSheet.kt   # Picker sheet for choosing playback addon
│       │   ├── ProfileAvatar.kt              # Circular avatar (base64 data URI, HTTPS URL, or initial fallback)
│       │   ├── StreamSourcesPickerSheet.kt   # Sheet listing resolved streams grouped by source
│       │   ├── TitleActions.kt               # Long-press sheet on posters (save, favorite, share)
│       │   └── UpdateAvailableDialog.kt      # In-app update dialog
│       ├── navigation/
│       │   ├── ApertureNavigation.kt         # NavHost + adaptive bottom bar / TV side NavigationRail + LocalIsTv provider
│       │   ├── AppLifecycleCoordinator.kt    # Tracks foreground/reopen transitions
│       │   └── PlaybackSessionHolder.kt      # Holds active PlaybackLaunchPayload & EmbedPlaybackPayload across navigation
│       └── screens/
│           ├── startup/StartupViewModel.kt
│           ├── addon/AddonBrowserScreen.kt, AddonBrowserViewModel.kt & AddonDetailView.kt
│           ├── home/CatalogSwitcherSheet.kt, HomeScreen.kt & HomeViewModel.kt
│           ├── search/SearchScreen.kt & SearchViewModel.kt
│           ├── details/DetailsScreen.kt, DetailsViewModel.kt & DownloadOptionsSheet.kt
│           ├── player/
│           │   ├── ClearKeyDrmHelper.kt, ExternalPlayerHelper.kt, PlaybackHttpDiagnostics.kt
│           │   ├── EmbedPlayerScreen.kt, EmbedPlayerSheets.kt & EmbedPlayerViewModel.kt
│           │   ├── PlayerEpisodesPanel.kt, PlayerSeriesNavigation.kt, PlayerSheets.kt
│           │   ├── PlayerScreen.kt, PlayerUiComponents.kt, PlayerViewModel.kt, SubtitleParser.kt
│           │   ├── ScopedHttpStreamDataSource.kt # SSRF-guarded HTTP/1.1 IPTV DataSource (keeps usesCleartextTraffic="false")
│           │   └── TvPlayerControls.kt & TvPlayerOptionsOverlay.kt
│           ├── reader/MangaReaderScreen.kt & NovelReaderScreen.kt
│           ├── library/LibraryScreen.kt & LibraryViewModel.kt
│           └── settings/
│               ├── AccountSection.kt, AddonsDialogs.kt, AddonsSection.kt
│               ├── MdblistDialog.kt, SimklDialog.kt, TraktDialog.kt, TvQrTransferDialog.kt
│               └── SettingsScreen.kt, SettingsSubMenus.kt & SettingsViewModel.kt
└── com/lagradost/                            # CloudStream 3 & NiceHttp compatibility layer (routed via ExtensionNetworkClient)
    ├── api/Log.kt                            # Sanitized logcat bridge (NativeExtensionSecurityGuard.sanitizeForLogging)
    ├── cloudstream3/
    │   ├── APIHolder.kt                      # Provider registry scoped to loaded extension APIs
    │   ├── CloudStreamApp.kt                 # Isolated per-extension Application facade delegating to DataStore
    │   ├── CloudStreamModels.kt              # TvType, SearchResponse, LoadResponse, SubtitleFile, AudioFile, Episode, Score
    │   ├── CommonActivity.kt                 # Safe no-op CommonActivity facade (never leaks real Activity)
    │   ├── MainAPI.kt                        # Core MainAPI + MainAPIKt (mapper, json, fixUrl, new*Response, newEpisode)
    │   ├── MainActivity.kt                   # MainActivityKt.app backed by isolated ExtensionNetworkClient
    │   ├── MainActivityClass.kt              # MainActivity class stub (afterPluginsLoadedEvent, reloadHomeEvent)
    │   ├── ParCollections.kt                 # ParCollectionsKt (List/Map amap, apmap, amapIndexed, argamap, runAllAsync, cmap)
    │   ├── extractors/CommonExtractors.kt    # Open compatibility base extractors & packed/direct stream helpers
    │   ├── mvvm/ArchComponentExt.kt          # safe, safeAsync, safeApiCall, launchSafe, Resource, logError
    │   ├── network/CloudflareKiller.kt       # Safe Interceptor stubs for CloudflareKiller, DdosGuardKiller, WebViewResolver
    │   ├── plugins/CloudStreamPluginCompat.kt # @CloudstreamPlugin, BasePlugin, Plugin, PluginManager, registration sink
    │   ├── syncproviders/SyncProvidersCompat.kt # Isolated SyncIdName, AccountManager, AuthUser, SyncAPI, SyncRepo stubs
    │   └── utils/
    │       ├── CloudStreamUtilsCompat.kt     # ExtractorLink, ExtractorApi, AppUtils, JsUnpacker, M3u8Helper, Coroutines
    │       ├── DataStore.kt                  # Isolated SharedPreferences DataStore (getSharedPrefs, getKey, setKey, Editor)
    │       ├── DrmExtractorLink.kt           # ClearKey DrmExtractorLink + UUIDs + newDrmExtractorLink
    │       ├── EventAndUiText.kt             # Thread-safe Event<T> and UiText
    │       ├── ExtractorApi.kt               # ExtractorApiKt (extractorApis, loadExtractor, newExtractorLink, getQualityFromName)
    │       ├── StringUtils.kt                # encodeUrl / decodeUrl helpers
    │       └── SubtitleHelper.kt             # Locale-backed language code/tag helpers
    └── nicehttp/
        └── NiceHttpCompat.kt                 # Official Blatzar/NiceHttp Requests, NiceResponse (parser), ResponseParser, NiceFile
```

Documentation: [docs/native-extensions.md](docs/native-extensions.md) covers the native extension security model, audit notes, and unsupported CloudStream features.

---

## 3. Key Architectural Rules (Do Not Break)

1. **Always pass `detailPath` (slug) alongside `subjectId`**:
   - Detail and playback endpoints require `detailPath` (`slug`).
   - If metadata lookup fails for a poster on Home, `DetailsScreen` redirects via `onFallbackToSearch` so the user lands directly on Search with that title query.
2. **Prevent Compose LazyList Duplicate-Key Crashes & Duplicate Cast**:
   - Always use `itemsIndexed(..., key = { idx, item -> "${idx}_${item.id}" })` and `.distinctBy { it.id }` in repositories.
   - Deduplicate cast/crew entries by normalized name so each person appears once.
3. **Keep Playback Providers Independent of Metadata & Support Offline Files**:
   - `PlaybackProviderManager` resolves streams and subtitles independently of `MediaRepository` across REST, Stremio, JS (`NuvioJsRunner`), native `.cs3` (`NativeExtensionManager`), and custom providers.
   - `PlayerScreen` uses `DefaultDataSource.Factory(context, okHttpDataSourceFactory)` for HTTPS/local sources and routes explicit `http://` media/IPTV streams through `ScopedHttpStreamDataSource` (SSRF- & DNS-rebinding-blocked, headers/cookies/chunked/redirects + HTTPS redirect handoff) while keeping `android:usesCleartextTraffic="false"` globally in `AndroidManifest.xml`.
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
   - When updating existing Firestore documents, use partial `.update(...)` without overwriting immutable `userId`, `profileId`, or `createdAt` fields.
   - Encode profile pictures using `AvatarImageHelper` (`160x160` JPEG base64 `NO_WRAP` data URI under `110_000` chars).
   - Keep `firestore.rules`, `firebase-blueprint.json`, and `firestore.test.js` in sync whenever changing cloud schemas.
7. **Database Migrations & Backup Exclusions**:
   - `ApertureDatabase` is at `version = 5` with `MIGRATION_2_3` (`downloads` table), `MIGRATION_3_4` (per-profile isolation), and `MIGRATION_4_5` (resumable downloads/headers/status). Increment `version` and add a migration whenever modifying any `@Entity`.
   - Keep sensitive DataStores (`aperture_trakt`, `aperture_mdblist`, `aperture_simkl`, `aperture_debrid`), `native_ext/`, `ext_sandbox/`, and `logs/` excluded in `app/src/main/res/xml/backup_rules.xml` and `data_extraction_rules.xml`.
8. **Crash & Diagnostic Logging**:
   - `AppLogger` writes to `filesDir/logs/aperture.log` (4 MB total across `aperture.log` + `aperture.log.1`) and sanitizes secrets/headers via `NativeExtensionSecurityGuard.sanitizeForLogging`.
9. **Addons & Universal Native Extension Runtime (`data/addon/`, `data/extension/`)**:
   - Do not bundle or hardcode personal addon repositories or media manifests inside this app repo.
   - Native extensions (starting with CloudStream `.cs3`) live **directly inside the existing Addons section** (no separate boxes/sections) and reuse `DirectAddAddonDialog`, `InstalledAddonRowCard`, `AddonSettingsAndDetailsDialog`, and `ExtensionTestingWorkspaceContent`.
   - Always require **explicit user consent** (`NativeExtensionConsentRequiredException`) before saving or loading native `.cs3` bytecode; display SHA-256, trust tier, entry class, DEX count, `.so` status, scan flags, and disclose honestly that in-process `DexClassLoader` is **not** an OS-level security sandbox.
   - Enforce archive limits (16 MB compressed / 32 MB uncompressed / 512 entries), Zip-Slip rejection, `.so` blocking (`nativeLibraryDir = null`), read-only storage (`setReadOnly()`), SHA-256 verification on every load, update downgrade/hijack/class-swap checks, and per-extension isolated `ExtensionNetworkClient` (SSRF guard, tracker block, isolated cookies, zero Aperture credentials).
   - Keep `com.lagradost.**`, `com.fasterxml.jackson.**`, `kotlin.**`, `kotlin.reflect.**`, `kotlinx.coroutines.**`, `kotlinx.serialization.**`, `okhttp3.**`, `okio.**`, `org.jsoup.**`, and `com.aperture.app.data.extension.**` kept in `app/proguard-rules.pro`.
   - **CloudStream Loading Lifecycle (aligned with official `recloudstream/cloudstream`)**:
     - Deep links handle `cloudstreamrepo://` (opens repo in Download tab) and `stremio://` (installs addon directly); grouped repo installs create standalone `InstalledAddon` entries.
     - `NativeExtensionSecurityGuard` accepts both `sha256-` (official CloudStream `RepositoryManager` format) and `sha256:` prefixes.
     - `CloudStreamNativeBackend.loadPlugin()` creates a read-only `DexClassLoader` (`nativeLibraryDir = null`), falls back to `classLoader.getResourceAsStream("manifest.json")` if `pluginClassName` is blank, validates the class name, sets `instance.filename`, registers into `PluginManager` **before** calling `Plugin.load(extContext)` / `BasePlugin.load()`, runs `element.init()`, registers `MainAPI` / `ExtractorApi` into both the per-extension sink and `APIHolder` / `extractorApis`, prefers a `MainAPI` with an overridden `getMainPage()` when a plugin registers multiple APIs, and unregisters cleanly by `sourcePlugin` on unload.
     - `DataStore.getSharedPrefs()` and `CloudStreamApp` share the active extension's isolated `ExtensionContextWrapper` preferences (`ext_<safeId>_rebuild_preference`).
     - `NiceHttpCompat` matches official `Blatzar/NiceHttp` `ResponseParser` (`KClass<T>`), `NiceResponse.parser`, `NiceFile`, and `Requests` `$default` parameter signatures (`files: List<NiceFile>?`).
     - Unimplemented `MainAPI.getMainPage()` (detected via reflection or catching `NotImplementedError`) is skipped once with an `INFO` log while `search`, `load`, and `loadLinks` remain active.
     - `AddonContentCategory.LIVE` separates live TV/IPTV/M3U/channel addons from `SPORTS` and `MOVIES_TV` (TV series/multi-type addons remain in `Movie`).
     - Do **not** add Jio sign-in, hardcoded content APIs, or global cleartext flags.
   - Preserve existing JS (`NuvioJsRunner`), Nuvio, Zangetsu, Sora, Seanime, Stremio, REST bridge, M3U, LNReader, and Legado compatibility.
   - **Per-Addon Attribution (`AddonWatchHistoryRepository`)**: `PlayerViewModel` and `EmbedPlayerViewModel` tag watched `subjectId`s with their originating `addonId` so Continue Watching and Recently Watched stay scoped per addon.
   - **Hidden Categories (`HiddenCategoriesRepository`)**: Hidden Home rows and filter chips persist per profile / locally and sync to Firestore when signed in.
10. **Android TV / Google TV Compatibility**:
    - `ApertureNavigation` provides `LocalIsTv` (`isTelevisionDevice(context)`) and switches to a side `NavigationRail`.
    - Interactive UI elements use `Modifier.apertureFocusRing(...)`, drawing a high-contrast white ring above child layers, and avoid heavy card/icon scale animations & Coil crossfade on TV.
    - TV player uses `TvPlayerControls.kt` and `TvPlayerOptionsOverlay.kt` with deterministic D-pad focus routing and accelerated remote scrubbing.
11. **User Data Export & External Trackers (Trakt, MDBList, SIMKL)**:
    - **JSON Export (`UserDataExportRepository`)**: Exposed in **Settings → Storage and backup → Backup** (`schemaVersion = 1`).
    - **R8 Keep Rules**: Whenever adding `@kotlinx.serialization.Serializable` classes in a new package, add `-keep @kotlinx.serialization.Serializable` and `$$serializer` rules to `app/proguard-rules.pro`.
12. **Player State**:
    - The ExoPlayer listener is registered once. Values it reads that are not Compose state (current stream, next episode) must go through `rememberUpdatedState`.
    - The player owns audio focus and one `MediaSession`. Release the session before the player.

---

## 4. CI/CD (`.github/workflows/`)

- Workflows: `build.yml` (mobile release), `build-safe.yml` (mobile safe-only release), `build-tv.yml` (TV release + unit tests), `build-tv-safe.yml` (TV safe-only release), `build-debug.yml` (manual debug matrix), `screenshots.yml` (emulator UI & TV player capture).
- Release workflows restore `app/google-services.json` from secrets if absent, decode `KEYSTORE_BASE64`, pass `TRAKT_CLIENT_ID` (and optional `SIMKL_CLIENT_ID`), build via Gradle with R8 full mode, and upload APK artifacts.
- Ensure the **release keystore SHA-1 and SHA-256** fingerprints are registered in Firebase Console so Google Sign-In works in signed release builds as well as debug builds.
