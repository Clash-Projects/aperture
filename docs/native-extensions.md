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

- `com.lagradost.cloudstream3.*` — `MainAPI`, `TvType`, `DubStatus`, `ShowStatus`, `VPNStatus`, `ProviderType`, `SearchQuality`, `Score`, `SearchResponse` variants, `LoadResponse` variants (`Movie`, `TvSeries`, `Anime`, `Live`), `Episode`, `HomePageResponse`, `MainPageData`/`MainPageRequest`, `mainPageOf`, `fixUrl`/`fixUrlNull`, and builder helpers.
- `com.lagradost.cloudstream3.plugins.*` — `@CloudstreamPlugin`, `BasePlugin`, `Plugin`, `PluginRegistrationSink`, and `ExtensionRuntimeContextHolder` (propagates the active extension's isolated HTTP client across coroutine suspensions).
- `com.lagradost.cloudstream3.utils.*` — `ExtractorLink`, `ExtractorLinkType`, `Qualities`, `SubtitleFile`, `newExtractorLink`, `newSubtitleFile`, `ExtractorApi`, `loadExtractor`, `AppUtils` (`toJson`/`parseJson`/`tryParseJson`), `JsUnpacker`, `M3u8Helper`, `amap`/`apmap`.
- `com.lagradost.nicehttp.*` — `Requests`, `NiceResponse`, `Session`, `ResponseParser` routed exclusively through `ExtensionNetworkClient`.
- `com.fasterxml.jackson.annotation.*` — Minimal `@JsonProperty`, `@JsonIgnoreProperties`, `@JsonIgnore`, `@JsonAlias` shims for DTO verification.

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
3. **Interactive WebView / Cloudflare Bypass (`WebViewResolver`)**: Not provided.
4. **Full Jackson `ObjectMapper` APIs**: Standard `@JsonProperty` DTO deserialization is supported via a lightweight reflection mapper; custom Jackson deserializers/serializers/tree APIs are not bundled.
5. **Built-in Third-Party Hoster Extractor Suite**: `loadExtractor` dispatches to extractors registered by the plugin itself plus direct video/HLS/DASH URLs. CloudStream's full bundled library of 100+ external hoster extractors is not included.
6. **P2P / Torrent / Magnet Streaming**: Torrent-only links are passed through to existing debrid/external behavior where configured; Aperture does not embed a torrent engine.
7. **Other Native Ecosystems**: SPI (`NativeExtensionBackend`) is ready for future backends (e.g., Aniyomi/Tachiyomi/Mangayomi), but only CloudStream `.cs3` is implemented in this release.
