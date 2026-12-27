# Universal Native Extension Runtime (Aperture)

Aperture supports native compiled extensions directly inside the existing **Addons** section — no separate companion APK required and no separate UI boxes. CloudStream `.cs3` is the first implemented native backend, built on a modular SPI (`NativeExtensionBackend`) designed to accommodate future ecosystems.

---

## 1. Architecture

Package: `com.aperture.app.data.extension`

- **`NativeExtensionModels.kt`** — Ecosystem-agnostic manifest, security report, trust classification, persisted record, consent exception, and runtime DTOs (`NativeHomeSection`, `NativeCatalogItem`, `NativeDetailResult`, `NativeEpisode`, `NativeStream`, `NativeSubtitle`).
- **`NativeExtensionBackend.kt`** — Pluggable backend SPI (`NativeExtensionBackend` & `LoadedNativePlugin`). Future ecosystems (e.g., Aniyomi/Tachiyomi/Mangayomi) implement this interface and register in `NativeExtensionManager` without changing callers.
- **`NativeExtensionSecurityGuard.kt`** — Archive hardening, SHA-256 pinning, update transition checks, SSRF blocking, per-extension isolated cookie jars, `ExtensionContextWrapper`, and secret redaction.
- **`NativeExtensionStore.kt`** — Atomic read-only package storage (`filesDir/native_ext/<id>/plugin.cs3` with `setReadOnly()` for Android 14+ W^X compliance), per-extension ODEX dirs, and sandbox dirs. Both directories are excluded from Android cloud backup & device transfer.
- **`CloudStreamRuntime.kt`** — Genuine `.cs3` loader using `DexClassLoader`, instantiating `BasePlugin` subclasses, capturing registered `MainAPI` & `ExtractorApi` instances per extension ID, and executing `getMainPage`, `search`, `load`, and `loadLinks` with timeouts and crash containment.
- **`NativeExtensionManager.kt`** — Unified orchestrator wired into `AddonRepository`, `PlaybackProviderManager`, `AddonBrowserViewModel`, and `SettingsViewModel`.

### CloudStream Compatibility Layer

- `com.lagradost.cloudstream3.*` — `MainAPI`, `MainActivity` class stub, `MainActivityKt.app`, `MainAPIKt` (`mapper`, `json`, `mainPageOf`, `fixUrl`/`fixUrlNull`, `new*SearchResponse`, `new*LoadResponse`, `newEpisode`, `newHomePageResponse`, `newSearchResponseList`, `newSubtitleFile`, `getQualityFromString`, `add*` helpers), `ParCollectionsKt` (`List`/`Map` `amap`, `apmap`, `amapIndexed`, `argamap`, `runAllAsync`, `cmap`), `CommonActivity`, `APIHolder`, `SubtitleFile`, `AudioFile`, `TvType`, `DubStatus`, `ShowStatus`, `VPNStatus`, `ProviderType`, `SearchQuality`, `Score`, `SearchResponse` variants, `LoadResponse` variants (`Movie`, `TvSeries`, `Anime`, `Live`, `Torrent`), `Episode`, `HomePageResponse`, `MainPageData`/`MainPageRequest`, and `CloudStreamApp` (isolated per-extension key-value store backed by `filesDir/ext_sandbox/<extId>/files/cs_kv.json`; never exposes Aperture's real context or preferences).
- `com.lagradost.cloudstream3.extractors.*` — Open compatibility base extractors (`PixelDrain`, `StreamWishExtractor`, `VidHidePro`, `Filesim`, `Filemoon`, `Vidmoly`, `DoodLaExtractor`, `StreamTape`, `VidStack`, `StreamSB`, `ByseSX`, `GDMirrorbot`, `MixDrop`, `Mp4Upload`, `Voe`, `Uqload`, `Gofile`, `LuluStream`, `Sendvid`, `OkRuExtractor`, `VkExtractor`, `UpstreamExtractor`, `Streamlare`, `Streamhub`, `Supervideo`) using Aperture's guarded `app` client, `JsUnpacker`, and `M3u8Helper`.
- `com.lagradost.cloudstream3.syncproviders.*` — Isolated compatibility stubs (`SyncIdName`, `AccountManager`, `AuthUser`, `SyncAPI`, `SyncRepo`); never exposes Aperture's real tracker accounts or tokens.
- `com.lagradost.cloudstream3.mvvm.*` — `ArchComponentExtKt` (`safe`, `safeAsync`, `normalSafeApiCall`, `suspendSafeApiCall`, `safeApiCall`, `launchSafe`, `Resource`, `logError`, `throwAbleToResource`, debug no-ops).
- `com.lagradost.cloudstream3.network.*` — Safe `Interceptor` compatibility implementations of `CloudflareKiller`, `DdosGuardKiller`, and `WebViewResolver` (no global `CookieManager` wipe and no unguarded background WebView).
- `com.lagradost.cloudstream3.plugins.*` — `@CloudstreamPlugin`, `BasePlugin`, `Plugin`, `PluginRegistrationSink`, and `ExtensionRuntimeContextHolder` (propagates the active extension's isolated HTTP client, registration sink, and `ExtensionContextWrapper` across coroutine suspensions).
- `com.lagradost.cloudstream3.utils.*` — `ExtractorLink`, `DrmExtractorLink` (ClearKey `kid`/`key` forwarded to `ClearKeyDrmHelper`), `ExtractorLinkType`, `Qualities`, `INFER_TYPE`, `newExtractorLink`, `newDrmExtractorLink`, `ExtractorApi`, `ExtractorApiKt` (`loadExtractor` with plugin-first reverse priority, `getQualityFromName`, `getPacked`, `getAndUnpack`, `httpsify`), `AppUtils` (`toJson`/`parseJson`/`tryParseJson`), `DataStore` (delegates to isolated `CloudStreamApp` store), `Event`, `UiText`, `SubtitleHelper`, `StringUtils`, `Coroutines`, `JsUnpacker`, and `M3u8Helper`.
- `com.lagradost.nicehttp.*` — `Requests`, `NiceResponse`, `Session`, `ResponseParser`, and `Request.cookies` routed exclusively through `ExtensionNetworkClient`.
- `com.lagradost.api.Log` — Sanitized logging bridge forwarding through `NativeExtensionSecurityGuard.sanitizeForLogging`.
- `com.fasterxml.jackson.*` — Real bundled Jackson `2.18.2` (`jackson-databind` + `jackson-module-kotlin`) exposed via `MainAPIKt.mapper`.

### Existing Addon Integration (No New UI Boxes)

- Installed, managed, toggled, reordered, updated, tested, and deleted directly inside **Settings → Addons** alongside Stremio, Nuvio, Zangetsu, JavaScript, and Aperture addons.
- Uses existing `DirectAddAddonDialog` (with inline consent confirmation when installing `.cs3`), existing `MetadataBadgePill` badges (`CS3`, `VERIFIED`/`UNVERIFIED`/`LOCAL`/`HTTP`), existing `AddonSettingsAndDetailsDialog` (integrity details + Native DEX Execution kill-switch), and existing `ExtensionTestingWorkspaceContent` (`PING`, `BASIC`, `FULL` execute the real plugin).
- Extracted streams preserve HTTP `headers` and isolated session `Cookie` headers for both **ExoPlayer** and **`MediaDownloadManager`**.
- Existing JavaScript, Nuvio, Zangetsu, Sora, Seanime, Stremio, REST bridge, M3U, LNReader, and Legado flows are unchanged.

---

## 2. Security Model & Honest Limitations

### Controls Implemented
1. **Explicit Installation Consent**: Installing any `.cs3` (via URL, file picker, or repository) pauses for explicit user consent displaying name, version, entry class, source origin, trust tier, DEX count, `.so` status, SHA-256 fingerprint, static scan flags, and a non-sandbox disclosure.
2. **Archive Hardening**: Enforces 16 MB compressed max, 32 MB decompressed max (zip-bomb defense), 512 max entries, strict Zip-Slip rejection, and **blocks packages containing native `.so` libraries** (`nativeLibraryDir = null`).
3. **Integrity Pinning & Re-verification**: Computes SHA-256 on install, verifies repo-declared `sha256`/`checksum`/`hash` when present (constant-time compare), stores `.cs3` read-only (`setReadOnly()`), and re-verifies the hash on disk before every `DexClassLoader` load.
4. **Update Protections**: Blocks insecure HTTPS → HTTP downgrades, flags origin host changes (repository impersonation), entry class (`pluginClassName`) swaps, and version downgrades for explicit re-consent or rejection.
5. **Network Isolation (`ExtensionNetworkClient`)**: Derived from Aperture's OkHttpClient (inherits `TrackerBlockInterceptor` and strips tracking params). Uses a per-extension in-memory `CookieJar`, attaches zero Aperture credentials/tokens, blocks private/loopback/metadata IP ranges (SSRF guard), disables HTTP cache sharing, enforces strict timeouts, and caps responses at 10 MB.
6. **Defense-in-Depth `ExtensionContextWrapper`**: Redirects `filesDir`, `cacheDir`, `externalFilesDir`, `getDir`, `getDatabasePath`, and `getSharedPreferences` into `filesDir/ext_sandbox/<extId>/` and throws `SecurityException` for direct access to Aperture's sensitive DataStore names.
7. **Backup Exclusion & Log Redaction**: `backup_rules.xml` and `data_extraction_rules.xml` exclude token DataStores (`aperture_trakt`, `aperture_mdblist`, `aperture_simkl`, `aperture_debrid`), `native_ext/`, `ext_sandbox/`, and `logs/`. `AppLogger` redacts `Authorization`, `Cookie`, `Set-Cookie`, API keys, bearer tokens, and sensitive query parameters.
8. **Clean Removal & Kill Switch**: Disabling stops loading and unloads references; removing wipes `.cs3`, ODEX cache, sandbox dir, and in-memory cookies.

### Unresolved Security Risks (Read Carefully)
- **In-Process `DexClassLoader` Is NOT a Security Sandbox.** Third-party `.cs3` bytecode executes inside Aperture's Linux process and UID. A determined malicious extension can bypass `ExtensionContextWrapper` and `ExtensionNetworkClient` using Java reflection, raw `java.io.File` paths, or direct `java.net.Socket`/`HttpURLConnection` calls. True isolation would require an out-of-process isolated service / separate OS UID or containerization, which Android restricts for arbitrary `DexClassLoader` payloads with network access.
- **Static Bytecode Scanning Is Heuristic Only.** Obfuscated/encrypted DEX strings can evade marker detection.
- **No Cryptographic Publisher Signing Standard in CloudStream.** Upstream CloudStream `.cs3` repositories generally distribute unsigned ZIP archives without PGP/Ed25519 signatures; Aperture therefore relies on HTTPS transport, optional repo-declared SHA-256 checks, and local TOFU hash pinning.

---

## 3. Existing Code Secret / Config Audit

- **Tracked Git Files**: Verified no `google-services.json`, `.jks`, `.keystore`, `.pem`, `.key`, or `.env` files are tracked.
- **`TRAKT_CLIENT_ID`**: Properly read from environment variable (`BuildConfig.TRAKT_CLIENT_ID`); no embedded secret.
- **`SIMKL_CLIENT_ID` (`app/build.gradle.kts`)**: Contains hardcoded fallback public OAuth PKCE client IDs for `mobile` and `tv` flavors (overridable via `SIMKL_CLIENT_ID` env var). No client secret is embedded. Left intact to avoid breaking existing users' SIMKL OAuth sign-in; consider moving strictly to CI secrets or user-provided setup if strict zero-hardcoded-ID distribution is required.
- **`MdblistAuthRepository.CLIENT_ID` (`MdblistAuthRepository.kt`)**: Contains a hardcoded public OAuth PKCE client ID (no client secret). Left intact to preserve existing MDBList OAuth sign-in; API-key mode remains user-configurable.
- **Android Auto Backup**: Previously `backup_rules.xml` and `data_extraction_rules.xml` were empty (backing up token DataStores and logs). Now explicitly excluded.
- **Analytics & Tracking**: `AndroidManifest.xml` already disables Firebase Analytics, AD_ID, SSAID, Performance, and Crashlytics collection, and strips `com.google.android.gms.permission.AD_ID`. No undisclosed analytics added.

---

## 4. Unsupported CloudStream Features & Compatibility Limits

1. **Android Resource-Bearing Plugins (`requiresResources = true`)**: Layouts, drawables, strings, and custom settings UIs from plugin resources are not loaded (`resources` is null).
2. **Native `.so` / JNI Libraries**: Intentionally blocked for security.
3. **Interactive WebView / Cloudflare Turnstile Bypass (`WebViewResolver`, `CloudflareKiller`)**: Stubbed safely as non-blocking `Interceptor` classes so plugins load without `NoClassDefFoundError` and non-challenged requests succeed normally; interactive JS/CAPTCHA challenges are intentionally not solved via an unguarded WebView or global `CookieManager`.
4. **External Third-Party Libraries & Newer Coroutines ABI**:
   - Extensions depending on unbundled libraries such as `NewPipeExtractor` (`org.schabi.newpipe.extractor.ServiceList`, e.g., `YoutubeProvider.cs3`), Rhino, or Ktor client cannot resolve those classes.
   - Extensions compiled against **`kotlinx-coroutines:1.11.0`** (which emits `BuildersKt.runBlockingK`, e.g., recent builds of `HDhub4u`) fail to load on Aperture's Kotlin `2.1.20` / `kotlinx-coroutines:1.10.1` runtime (`1.11.0` requires `kotlin-stdlib:2.2.20`). Aperture explicitly classifies and reports this dependency mismatch instead of hiding it.

### Fallback Homepage Execution (`CloudStreamHomePageExecutor`)
When loading a CloudStream extension's homepage, Aperture uses a bounded, isolated multi-strategy pipeline (`app/src/main/java/com/aperture/app/data/extension/CloudStreamHomePageExecutor.kt`) without ever inventing generic/fake homepage content:
1. **`PRIMARY_DECLARED_PAGES`**: Executes `getMainPage(page, MainPageRequest)` across declared `mainPage` sections (concurrently, bounded, preserving order and `hasNext` pagination).
2. **`FALLBACK_SINGLE_HOME_REQUEST`**: If `mainPage` is empty or yields no usable items, retries once with a root `MainPageRequest(name, "", false)`.
3. **`FALLBACK_REFLECTIVE_DISPATCH`**: If direct coroutine dispatch hits an ABI/API mismatch, attempts reflective invocation against a compatible `getMainPage` / `getMainPage$suspendImpl` bridge on the concrete subclass (unwrapping `InvocationTargetException`).
4. **`SKIPPED_UNSUPPORTED`**: Permanently skips extensions whose `hasMainPage == false`, whose `getMainPage()` is not overridden, or that throw `NotImplementedError` — preventing infinite retries while keeping `search`, `load`, and `loadLinks` fully functional.

Failures are classified distinctly (`UNSUPPORTED_METHOD`, `API_MISMATCH`, `DEPENDENCY_MISSING`, `INCOMPATIBLE_RESPONSE`, `TIMEOUT`, `NETWORK_OR_RUNTIME`) and isolated per section/extension.
5. **Built-in Third-Party Hoster Extractor Suite**: Common base extractors (`PixelDrain`, `StreamWishExtractor`, `VidHidePro`, `Filesim`, `Vidmoly`, `DoodLaExtractor`, `StreamTape`, `VidStack`, `StreamSB`, `ByseSX`, `GDMirrorbot`, etc.) are provided for plugin inheritance and standard packed/direct extraction; CloudStream's full 100+ hoster suite (and AES/WebView-specific extractors) is not bundled.
6. **P2P / Torrent / Magnet Streaming**: Torrent-only links are passed through to existing debrid/external behavior where configured; Aperture does not embed a torrent engine.
7. **Other Native Ecosystems**: SPI (`NativeExtensionBackend`) is ready for future backends (e.g., Aniyomi/Tachiyomi/Mangayomi), but only CloudStream `.cs3` is implemented in this release.
