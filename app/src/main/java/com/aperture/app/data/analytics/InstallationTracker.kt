package com.aperture.app.data.analytics

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aperture.app.BuildConfig
import com.aperture.app.data.logging.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Isolated DataStore dedicated solely to first-launch installation counting.
 * Does NOT reuse `aperture_prefs`.
 */
private val Context.installCounterDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "aperture_install_counter",
)

object InstallCounterConfig {
    const val WORKER_BASE_URL: String = "https://aperture-download-track.ayushranjan1492008.workers.dev"
    const val INSTALL_ENDPOINT_PATH: String = "/api/install"
    const val MAX_BODY_BYTES: Int = 2048

    val APP_ID: String = BuildConfig.APPLICATION_ID
    val APP_VERSION: String = BuildConfig.VERSION_NAME
    val VERSION_CODE: Int = BuildConfig.VERSION_CODE
}

/**
 * Pure validation & sanitization helpers matching the Worker's strict validation contract.
 */
internal object InstallCounterValidator {
    private val APP_ID_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+\$")
    private val UUID_V4_REGEX = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}\$")
    private val APP_VERSION_REGEX = Regex("^[a-zA-Z0-9][a-zA-Z0-9._+-]{0,63}\$")
    private val INVALID_VERSION_CHARS = Regex("[^a-zA-Z0-9._+-]+")

    fun isValidAppId(appId: String): Boolean =
        appId.length <= 128 && APP_ID_REGEX.matches(appId)

    fun isValidUuidV4(value: String): Boolean =
        UUID_V4_REGEX.matches(value)

    fun sanitizeAppVersion(rawVersion: String): String {
        val cleaned = rawVersion.trim()
            .replace(INVALID_VERSION_CHARS, "-")
            .trimStart('.', '_', '+', '-')
            .take(64)
        return if (cleaned.isNotEmpty() && APP_VERSION_REGEX.matches(cleaned)) cleaned else "1.0.0"
    }

    fun isValidVersionCode(code: Int): Boolean = code in 1..Int.MAX_VALUE

    /**
     * Returns true when a previously registered install should rotate its UUID v4
     * and register again because the app was updated to a newer version code.
     */
    fun shouldRotateForUpdate(
        isRegistered: Boolean,
        registeredVersionCode: Int,
        currentVersionCode: Int,
    ): Boolean = isRegistered && registeredVersionCode > 0 && currentVersionCode > registeredVersionCode

    fun buildEndpointUrl(baseUrl: String, path: String): String? {
        val cleanBase = baseUrl.trim().trimEnd('/')
        if (cleanBase.isEmpty() || !cleanBase.startsWith("https://", ignoreCase = true)) {
            return null
        }
        val cleanPath = if (path.startsWith("/")) path else "/$path"
        return cleanBase + cleanPath
    }

    fun buildPayloadJson(
        appId: String,
        installId: String,
        appVersion: String,
        versionCode: Int,
    ): String? {
        val normalizedId = installId.trim().lowercase(Locale.ROOT)
        val sanitizedVersion = sanitizeAppVersion(appVersion)
        if (!isValidAppId(appId) || !isValidUuidV4(normalizedId) || !isValidVersionCode(versionCode)) {
            return null
        }
        val json = JSONObject().apply {
            put("app_id", appId)
            put("install_id", normalizedId)
            put("app_version", sanitizedVersion)
            put("version_code", versionCode) // JSON integer, never string
        }.toString()
        return if (json.toByteArray(Charsets.UTF_8).size <= InstallCounterConfig.MAX_BODY_BYTES) {
            json
        } else {
            null
        }
    }
}

/**
 * Privacy-friendly, one-time first-launch unique installation counter.
 *
 * Sends ONLY 4 non-personal fields once per installation:
 * - app_id (`BuildConfig.APPLICATION_ID`)
 * - install_id (random UUID v4 generated locally; never a device or advertising ID)
 * - app_version (sanitized `BuildConfig.VERSION_NAME`)
 * - version_code (integer `BuildConfig.VERSION_CODE`)
 *
 * Never embeds admin credentials or calls `/api/stats`.
 * Never blocks app startup.
 */
@Singleton
class InstallationTracker @Inject constructor(
    @ApplicationContext private val context: Context,
    baseOkHttpClient: OkHttpClient,
    private val appLogger: AppLogger,
) {
    private object Keys {
        val INSTALL_ID = stringPreferencesKey("install_id")
        val IS_REGISTERED = booleanPreferencesKey("is_registered")
        val REGISTERED_VERSION_CODE = intPreferencesKey("registered_version_code")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sendMutex = Mutex()
    private val callbackRegistered = AtomicBoolean(false)
    private val started = AtomicBoolean(false)
    private val retryJobRef = AtomicReference<Job?>(null)

    private val httpClient: OkHttpClient = baseOkHttpClient.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

    private val connectivityManager: ConnectivityManager? =
        context.getSystemService(ConnectivityManager::class.java)

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            scope.launch {
                attemptRegistration()
            }
        }
    }

    /**
     * Call once from ApertureApp.onCreate(). Immediately returns without blocking startup.
     */
    fun startTracking() {
        if (!started.compareAndSet(false, true)) {
            retryIfPending()
            return
        }
        val job = scope.launch {
            runWithBackoff()
        }
        retryJobRef.getAndSet(job)?.cancel()
    }

    /**
     * Call from MainActivity.onStart(). No-op once `is_registered` is persisted as true.
     */
    fun retryIfPending() {
        scope.launch {
            if (isAlreadyRegistered()) {
                cleanupAfterRegistration()
                return@launch
            }
            ensureNetworkCallbackRegistered()
            attemptRegistration()
        }
    }

    private suspend fun runWithBackoff() {
        if (isAlreadyRegistered()) {
            appLogger.i(TAG, "Skipped: installation already registered.")
            cleanupAfterRegistration()
            return
        }

        val endpointUrl = InstallCounterValidator.buildEndpointUrl(
            InstallCounterConfig.WORKER_BASE_URL,
            InstallCounterConfig.INSTALL_ENDPOINT_PATH,
        )
        if (endpointUrl == null) {
            appLogger.w(TAG, "Skipped: invalid or non-HTTPS WORKER_BASE_URL.")
            return
        }

        // Persist random UUID v4 locally before attempting any network call
        getOrCreateInstallId()
        ensureNetworkCallbackRegistered()

        val retryDelaysMs = longArrayOf(0L, 5_000L, 15_000L, 45_000L)
        for (delayMs in retryDelaysMs) {
            if (delayMs > 0L) delay(delayMs)
            if (isAlreadyRegistered()) {
                cleanupAfterRegistration()
                return
            }
            val outcome = attemptRegistration()
            if (outcome == AttemptOutcome.DONE_NO_RETRY) {
                return
            }
        }
    }

    private suspend fun attemptRegistration(): AttemptOutcome = sendMutex.withLock {
        if (isAlreadyRegistered()) {
            cleanupAfterRegistration()
            return AttemptOutcome.DONE_NO_RETRY
        }

        val endpointUrl = InstallCounterValidator.buildEndpointUrl(
            InstallCounterConfig.WORKER_BASE_URL,
            InstallCounterConfig.INSTALL_ENDPOINT_PATH,
        )
        if (endpointUrl == null) {
            appLogger.w(TAG, "Skipped: invalid or non-HTTPS endpoint URL.")
            return AttemptOutcome.DONE_NO_RETRY
        }

        if (!hasInternetCapability()) {
            appLogger.i(TAG, "Skipped attempt: no internet capability; will retry when online.")
            return AttemptOutcome.RETRY_LATER
        }

        val installId = getOrCreateInstallId()
        val payloadJson = InstallCounterValidator.buildPayloadJson(
            appId = InstallCounterConfig.APP_ID,
            installId = installId,
            appVersion = InstallCounterConfig.APP_VERSION,
            versionCode = InstallCounterConfig.VERSION_CODE,
        )
        if (payloadJson == null) {
            appLogger.e(TAG, "Skipped: payload failed strict client-side validation.")
            return AttemptOutcome.DONE_NO_RETRY
        }

        val request = Request.Builder()
            .url(endpointUrl)
            .post(payloadJson.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json; charset=utf-8")
            .header("Accept", "application/json")
            .build()

        return try {
            httpClient.newCall(request).execute().use { response ->
                val code = response.code
                val body = response.body?.string().orEmpty()
                val ok = parseOkFlag(body)

                when {
                    (code == 200 || code == 201) && ok -> {
                        markRegistered()
                        val statusLabel = if (code == 201) "registered" else "already_registered"
                        appLogger.i(TAG, "Success: HTTP $code ok=$ok status=$statusLabel")
                        cleanupAfterRegistration()
                        AttemptOutcome.DONE_NO_RETRY
                    }
                    code == 429 || code == 503 || code in 500..599 -> {
                        appLogger.w(TAG, "Retryable failure: HTTP $code ok=$ok")
                        AttemptOutcome.RETRY_LATER
                    }
                    code == 400 || code == 403 || code == 413 -> {
                        appLogger.e(TAG, "Rejected: HTTP $code ok=$ok")
                        AttemptOutcome.DONE_NO_RETRY
                    }
                    else -> {
                        appLogger.w(TAG, "Unexpected response: HTTP $code ok=$ok")
                        AttemptOutcome.RETRY_LATER
                    }
                }
            }
        } catch (e: IOException) {
            appLogger.w(TAG, "Network error (${e.javaClass.simpleName}); will retry later.")
            AttemptOutcome.RETRY_LATER
        } catch (e: Exception) {
            appLogger.e(TAG, "Unexpected error (${e.javaClass.simpleName}).")
            AttemptOutcome.RETRY_LATER
        }
    }

    private suspend fun isAlreadyRegistered(): Boolean =
        runCatching {
            val prefs = context.installCounterDataStore.data.first()
            val registered = prefs[Keys.IS_REGISTERED] == true
            val registeredVersion = prefs[Keys.REGISTERED_VERSION_CODE] ?: 0
            val currentVersion = InstallCounterConfig.VERSION_CODE
            if (registered && InstallCounterValidator.shouldRotateForUpdate(
                    isRegistered = true,
                    registeredVersionCode = registeredVersion,
                    currentVersionCode = currentVersion,
                )
            ) {
                false
            } else {
                registered
            }
        }.getOrDefault(false)

    private suspend fun getOrCreateInstallId(): String {
        var resolved = ""
        val currentVersion = InstallCounterConfig.VERSION_CODE
        context.installCounterDataStore.edit { prefs ->
            val registered = prefs[Keys.IS_REGISTERED] == true
            val registeredVersion = prefs[Keys.REGISTERED_VERSION_CODE] ?: 0
            val isUpdate = InstallCounterValidator.shouldRotateForUpdate(
                isRegistered = registered,
                registeredVersionCode = registeredVersion,
                currentVersionCode = currentVersion,
            )
            if (isUpdate) {
                val freshId = UUID.randomUUID().toString().lowercase(Locale.ROOT)
                prefs[Keys.INSTALL_ID] = freshId
                prefs[Keys.IS_REGISTERED] = false
                resolved = freshId
                appLogger.i(TAG, "Update detected ($registeredVersion -> $currentVersion); queued registration.")
            } else {
                val existing = prefs[Keys.INSTALL_ID].orEmpty().lowercase(Locale.ROOT)
                if (InstallCounterValidator.isValidUuidV4(existing)) {
                    resolved = existing
                } else {
                    val generated = UUID.randomUUID().toString().lowercase(Locale.ROOT)
                    prefs[Keys.INSTALL_ID] = generated
                    resolved = generated
                }
            }
        }
        return resolved
    }

    private suspend fun markRegistered() {
        context.installCounterDataStore.edit { prefs ->
            prefs[Keys.IS_REGISTERED] = true
            prefs[Keys.REGISTERED_VERSION_CODE] = InstallCounterConfig.VERSION_CODE
        }
    }

    private fun cleanupAfterRegistration() {
        unregisterNetworkCallback()
        retryJobRef.getAndSet(null)?.cancel()
    }

    private fun hasInternetCapability(): Boolean {
        val cm = connectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun ensureNetworkCallbackRegistered() {
        val cm = connectivityManager ?: return
        if (!callbackRegistered.compareAndSet(false, true)) return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching {
            cm.registerNetworkCallback(request, networkCallback)
        }.onFailure {
            callbackRegistered.set(false)
        }
    }

    private fun unregisterNetworkCallback() {
        val cm = connectivityManager ?: return
        if (!callbackRegistered.compareAndSet(true, false)) return
        runCatching {
            cm.unregisterNetworkCallback(networkCallback)
        }
    }

    private fun parseOkFlag(body: String): Boolean {
        if (body.isBlank()) return false
        return runCatching { JSONObject(body).optBoolean("ok", false) }.getOrDefault(false)
    }

    private enum class AttemptOutcome {
        DONE_NO_RETRY,
        RETRY_LATER,
    }

    private companion object {
        const val TAG = "InstallTracker"
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
