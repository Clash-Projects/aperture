# Android Integration Guide — Aperture

This folder (`installation-counter/`) is completely outside `app/` and is NOT included in `settings.gradle.kts`, so it **never affects your APK build** until you choose to integrate it.

Matches your **Aperture project architecture**:
- **Language**: Kotlin `2.1.20`
- **Build system**: Gradle Kotlin DSL (`.gradle.kts`) with AGP `8.9.1`
- **Min / Target SDK**: `26` / `35`
- **DI**: Hilt (`@HiltAndroidApp`, `@AndroidEntryPoint`, `@Singleton`)
- **Networking**: OkHttp `4.12.0` (already provided in `AppModule.kt`)
- **Storage**: Jetpack DataStore Preferences `1.1.4`
- **Logging**: `AppLogger` (already injected in `ApertureApp.kt`)
- **Permissions**: `INTERNET` and `ACCESS_NETWORK_STATE` are already in `app/src/main/AndroidManifest.xml`
- **R8**: Uses Android's built-in `org.json.JSONObject` — **zero new dependencies** and **zero extra ProGuard/R8 rules** needed.

## Step 1: Copy `InstallationTracker.kt` into your app
Copy:
```text
installation-counter/android/InstallationTracker.kt
```
to:
```text
app/src/main/java/com/aperture/app/data/analytics/InstallationTracker.kt
```

## Step 2: Set your deployed Worker URL
Update `InstallCounterConfig.WORKER_BASE_URL` with your deployed HTTPS Cloudflare Worker URL (no trailing slash):
```kotlin
object InstallCounterConfig {
    const val WORKER_BASE_URL: String = "https://aperture-install-counter.YOUR-SUBDOMAIN.workers.dev"
    const val INSTALL_ENDPOINT_PATH: String = "/api/install"

    val APP_ID: String = BuildConfig.APPLICATION_ID   // "com.aperture.app"
    val APP_VERSION: String = BuildConfig.VERSION_NAME // "1.0.0"
    val VERSION_CODE: Int = BuildConfig.VERSION_CODE   // 1
}
```
Never put `ADMIN_PASSWORD` or `SESSION_SECRET` anywhere in the Android app.

## Step 3: Trigger tracking in `ApertureApp.kt`
```kotlin
import com.aperture.app.data.analytics.InstallationTracker
```
```kotlin
@Inject
lateinit var installationTracker: InstallationTracker

override fun onCreate() {
    super.onCreate()
    appLogger.installCrashHandler()
    installationTracker.startTracking()
}
```

## Step 4: (Recommended) Retry on foreground in `MainActivity.kt`
```kotlin
import com.aperture.app.data.analytics.InstallationTracker
```
```kotlin
@Inject
lateinit var installationTracker: InstallationTracker

override fun onStart() {
    super.onStart()
    installationTracker.retryIfPending()
    // ...keep existing onStart() logic below...
}
```

## Step 5: Optional — Android Auto Backup note
`AndroidManifest.xml` has `android:allowBackup="true"`. To make reinstalls count as fresh installs even if Android Auto Backup is active, exclude `aperture_install_counter.preferences_pb` in your backup rules XML. Otherwise, clearing app data always creates a new UUID and counts as a new install.
