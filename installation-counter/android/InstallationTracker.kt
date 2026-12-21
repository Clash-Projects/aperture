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
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aperture.app.BuildConfig
import com.aperture.app.data.logging.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Isolated DataStore dedicated solely to installation tracking.
 * Does NOT conflict with `aperture_prefs` in UserPreferencesRepository.
 */
private val Context.installCounterDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "aperture_install_counter",
)

/**
 * Configuration for your deployed Cloudflare Worker.
 *
 * Replace [WORKER_BASE_URL] with your own HTTPS Worker URL (no trailing slash), e.g.:
 *   "https://aperture-install-counter.your-subdomain.workers.dev"
 *
 * Do NOT place ADMIN_PASSWORD or SESSION_SECRET anywhere in the Android app.
 */
object InstallCounterConfig {
    const val WORKER_BASE_URL: String = "" // <-- Set your deployed https://...workers.dev URL
    const val INSTALL_ENDPOINT_PATH: String = "/api/install"

    val APP_ID: String = BuildConfig.APPLICATION_ID
    val APP_VERSION: String = BuildConfig.VERSION_NAME
    val VERSION_CODE: Int = BuildConfig.VERSION_CODE
}

/**
 * Privacy-friendly, one-time Android installation counter.
 *
 * Collects ONLY on first launch:
 * - app_id (e.g. com.aperture.app)
 * - install_id (random UUID v4 generated locally; NOT a device ID or Advertising ID)
 * - app_version (e.g. 1.0.0)
 * - version_code (e.g. 1)
 *
 * Never collects names, emails, phone numbers, accounts, IMEI, ANDROID_ID, or IP addresses.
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
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sendMutex = Mutex()
    private val callbackRegistered = AtomicBoolean(false)
    private val started = AtomicBoolean(false)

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
        scope.launch {
            runWithBackoff()
        }
    }

    /**
     * Safe to call from MainActivity.onStart(). Retries only if not yet registered.
     */
    fun retryIfPending() {
        scope.launch {
            if (isAlreadyRegistered()) return@launch
            ensureNetworkCallbackRegistered()
            attemptRegistration()
        }
    }

    private suspend fun runWithBackoff() {
        if (isAlreadyRegistered()) return

        val endpointUrl = resolveHttpsEndpointUrl()
        if (endpointUrl == null) {
            appLogger.w(TAG, "Install counter skipped: WORKER_BASE_URL is blank or not HTTPS.")
            return
        }

        getOrCreateInstallId()
        ensureNetworkCallbackRegistered()

        val retryDelaysMs = longArrayOf(0L, 15_000L, 60_000L, 180_000L, 600_000L)
        for (delayMs in retryDelaysMs) {
            if (delayMs > 0L) delay(delayMs)
            if (isAlreadyRegistered()) {
                unregisterNetworkCallback()
                return
            }
            val result = attemptRegistration()
            if (result == AttemptOutcome.DONE_NO_RETRY) {
                unregisterNetworkCallback()
                return
            }
        }
    }

    private suspend fun attemptRegistration(): AttemptOutcome = sendMutex.withLock {
        if (isAlreadyRegistered()) {
            unregisterNetworkCallback()
            return AttemptOutcome.DONE_NO_RETRY
        }

        val endpointUrl = resolveHttpsEndpointUrl() ?: return AttemptOutcome.DONE_NO_RETRY
        if (!isNetworkConnected()) {
            return AttemptOutcome.RETRY_LATER
        }

        val installId = getOrCreateInstallId()
        val jsonBody = JSONObject().apply {
            put("app_id", InstallCounterConfig.APP_ID)
            put("install_id", installId)
            put("app_version", InstallCounterConfig.APP_VERSION)
            put("version_code", InstallCounterConfig.VERSION_CODE)
        }.toString()

        val request = Request.Builder()
            .url(endpointUrl)
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
            .build()

        return try {
            httpClient.newCall(request).execute().use { response ->
                val code = response.code
                val bodyString = response.body?.string().orEmpty()
                val ok = parseOkFlag(bodyString)

                when {
                    (code == 200 || code == 201) && ok -> {
                        markRegistered()
                        unregisterNetworkCallback()
                        appLogger.i(TAG, "Installation registered (HTTP $code).")
                        AttemptOutcome.DONE_NO_RETRY
                    }
                    code == 429 || code in 500..599 -> {
                        appLogger.w(TAG, "Temporary server error (HTTP $code). Will retry later.")
                        AttemptOutcome.RETRY_LATER
                    }
                    code in 400..499 -> {
                        appLogger.e(TAG, "Install counter rejected (HTTP $code): ${bodyString.take(180)}")
                        AttemptOutcome.DONE_NO_RETRY
                    }
                    else -> {
                        AttemptOutcome.RETRY_LATER
                    }
                }
            }
        } catch (e: IOException) {
            appLogger.w(TAG, "Network unavailable for install counter; will retry later.")
            AttemptOutcome.RETRY_LATER
        } catch (e: Exception) {
            appLogger.e(TAG, "Unexpected install counter error", e)
            AttemptOutcome.RETRY_LATER
        }
    }

    private suspend fun isAlreadyRegistered(): Boolean {
        return runCatching {
            context.installCounterDataStore.data.first()[Keys.IS_REGISTERED] == true
        }.getOrDefault(false)
    }

    private suspend fun getOrCreateInstallId(): String {
        var resolved = ""
        context.installCounterDataStore.edit { prefs ->
            val existing = prefs[Keys.INSTALL_ID].orEmpty()
            if (UUID_V4_REGEX.matches(existing)) {
                resolved = existing
            } else {
                val generated = UUID.randomUUID().toString().lowercase(Locale.ROOT)
                prefs[Keys.INSTALL_ID] = generated
                resolved = generated
            }
        }
        return resolved
    }

    private suspend fun markRegistered() {
        context.installCounterDataStore.edit { prefs ->
            prefs[Keys.IS_REGISTERED] = true
        }
    }

    private fun resolveHttpsEndpointUrl(): String? {
        val base = InstallCounterConfig.WORKER_BASE_URL.trim().trimEnd('/')
        if (base.isEmpty() || !base.startsWith("https://", ignoreCase = true)) {
            return null
        }
        return base + InstallCounterConfig.INSTALL_ENDPOINT_PATH
    }

    private fun isNetworkConnected(): Boolean {
        val cm = connectivityManager ?: return true
        val activeNetwork = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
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
        const val TAG = "InstallationTracker"
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        val UUID_V4_REGEX = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")
    }
}
