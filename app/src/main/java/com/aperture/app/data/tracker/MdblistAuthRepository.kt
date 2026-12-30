package com.aperture.app.data.tracker

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aperture.app.data.logging.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

private val Context.mdblistStore: DataStore<Preferences> by preferencesDataStore(name = "aperture_mdblist")

data class MdblistSessionState(
    val isConnected: Boolean = false,
    val isSigningIn: Boolean = false,
    val authMode: String = "",
    val username: String = "",
    val patronStatus: String = "",
    val deviceUserCode: String? = null,
    val deviceVerificationUrl: String? = null,
    val errorMessage: String? = null,
)

@Serializable
private data class MdblistTokenRequest(
    @SerialName("client_id") val clientId: String,
    @SerialName("grant_type") val grantType: String,
    val code: String? = null,
    @SerialName("redirect_uri") val redirectUri: String? = null,
    @SerialName("code_verifier") val codeVerifier: String? = null,
    @SerialName("refresh_token") val refreshToken: String? = null,
)

@Serializable
private data class MdblistTokenResponse(
    @SerialName("access_token") val accessToken: String = "",
    @SerialName("refresh_token") val refreshToken: String = "",
    @SerialName("expires_in") val expiresInSeconds: Long = 0L,
    val error: String? = null,
    @SerialName("error_description") val errorDescription: String? = null,
)

@Serializable
private data class MdblistDeviceCodeResponse(
    @SerialName("device_code") val deviceCode: String = "",
    @SerialName("user_code") val userCode: String = "",
    @SerialName("verification_url") val verificationUrl: String = "",
    @SerialName("verification_uri") val verificationUri: String = "",
    @SerialName("expires_in") val expiresInSeconds: Int = 600,
    val interval: Int = 5,
)

@Serializable
private data class MdblistUserResponse(
    val username: String = "",
    @SerialName("patron_status") val patronStatus: String? = null,
    @SerialName("user_id") val userId: Long? = null,
)

/**
 * Handles MDBList authentication via:
 *  - OAuth 2.0 PKCE (browser sign-in, bounced via GitHub Pages HTTPS callback)
 *  - OAuth Device Code flow (ideal for Android TV remotes)
 *  - Direct API key sign-in (universal fallback for any device)
 */
@Singleton
class MdblistAuthRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val appLogger: AppLogger,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val tokenLock = Mutex()
    private var devicePollJob: Job? = null
    private var authJob: Job? = null

    private val _sessionState = MutableStateFlow(MdblistSessionState())
    val sessionState: StateFlow<MdblistSessionState> = _sessionState.asStateFlow()

    init {
        scope.launch { restoreSession() }
    }

    private suspend fun restoreSession() {
        val prefs = context.mdblistStore.data.first()
        val hasOAuth = prefs[KEY_ACCESS_TOKEN].orEmpty().isNotBlank()
        val hasApiKey = prefs[KEY_API_KEY].orEmpty().isNotBlank()
        _sessionState.value = MdblistSessionState(
            isConnected = hasOAuth || hasApiKey,
            authMode = when {
                hasOAuth -> "oauth"
                hasApiKey -> "apikey"
                else -> ""
            },
            username = prefs[KEY_USERNAME].orEmpty(),
            patronStatus = prefs[KEY_PATRON_STATUS].orEmpty(),
        )
    }

    fun startPkceSignIn(activityContext: Context) {
        cancelPendingSignIn()
        val verifier = generateRandomUrlSafe(48)
        val state = generateRandomUrlSafe(24)
        val challenge = sha256Base64Url(verifier)
        scope.launch {
            context.mdblistStore.edit {
                it[KEY_PENDING_VERIFIER] = verifier
                it[KEY_PENDING_STATE] = state
            }
            _sessionState.value = _sessionState.value.copy(
                isSigningIn = true,
                deviceUserCode = null,
                deviceVerificationUrl = null,
                errorMessage = null,
            )
            val url = Uri.parse(AUTHORIZE_URL)
                .buildUpon()
                .appendQueryParameter("response_type", "code")
                .appendQueryParameter("client_id", CLIENT_ID)
                .appendQueryParameter("redirect_uri", REDIRECT_URI)
                .appendQueryParameter("state", state)
                .appendQueryParameter("code_challenge", challenge)
                .appendQueryParameter("code_challenge_method", "S256")
                .build()
            withContext(Dispatchers.Main) {
                runCatching {
                    activityContext.startActivity(
                        Intent(Intent.ACTION_VIEW, url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }.onFailure { err ->
                    _sessionState.value = _sessionState.value.copy(
                        isSigningIn = false,
                        errorMessage = "No browser available on this device (${err.message ?: "use Device Code or API Key"}).",
                    )
                }
            }
        }
    }

    fun startDeviceCodeSignIn() {
        cancelPendingSignIn()
        devicePollJob = scope.launch {
            _sessionState.value = _sessionState.value.copy(
                isSigningIn = true,
                deviceUserCode = null,
                deviceVerificationUrl = null,
                errorMessage = null,
            )
            val body = FormBody.Builder()
                .add("client_id", CLIENT_ID)
                .build()
            val req = Request.Builder()
                .url(DEVICE_CODE_URL)
                .post(body)
                .build()
            val codeResp = runCatching {
                okHttpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        error("HTTP ${resp.code}: ${raw.take(120)}")
                    }
                    json.decodeFromString<MdblistDeviceCodeResponse>(raw)
                }
            }.getOrElse { err ->
                _sessionState.value = _sessionState.value.copy(
                    isSigningIn = false,
                    errorMessage = "Device login unavailable right now (${err.message}). Try API Key sign-in.",
                )
                return@launch
            }
            if (codeResp.deviceCode.isBlank() || codeResp.userCode.isBlank()) {
                _sessionState.value = _sessionState.value.copy(
                    isSigningIn = false,
                    errorMessage = "MDBList returned an invalid device code. Try API Key sign-in.",
                )
                return@launch
            }
            val verifyUrl = codeResp.verificationUrl
                .ifBlank { codeResp.verificationUri }
                .ifBlank { DEVICE_VERIFY_URL_FALLBACK }
            _sessionState.value = _sessionState.value.copy(
                isSigningIn = true,
                deviceUserCode = codeResp.userCode,
                deviceVerificationUrl = verifyUrl,
                errorMessage = null,
            )
            val intervalMs = codeResp.interval.coerceIn(3, 15) * 1000L
            val deadline = System.currentTimeMillis() + codeResp.expiresInSeconds.coerceIn(60, 900) * 1000L
            while (System.currentTimeMillis() < deadline) {
                delay(intervalMs)
                val pollBody = FormBody.Builder()
                    .add("client_id", CLIENT_ID)
                    .add("device_code", codeResp.deviceCode)
                    .add("code", codeResp.deviceCode)
                    .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
                    .build()
                val pollReq = Request.Builder().url(TOKEN_URL).post(pollBody).build()
                val outcome = runCatching {
                    okHttpClient.newCall(pollReq).execute().use { resp ->
                        resp.code to resp.body?.string().orEmpty()
                    }
                }.getOrNull() ?: continue
                val (httpCode, raw) = outcome
                if (httpCode in 200..299) {
                    val parsed = runCatching { json.decodeFromString<MdblistTokenResponse>(raw) }.getOrNull()
                    if (parsed != null && parsed.accessToken.isNotBlank()) {
                        saveOAuthToken(parsed)
                        fetchAndSaveUserProfile()
                        return@launch
                    }
                } else if (httpCode == 400 || httpCode == 428) {
                    // authorization_pending or slow_down — keep polling
                    if (raw.contains("expired_token", ignoreCase = true) ||
                        raw.contains("access_denied", ignoreCase = true)
                    ) {
                        _sessionState.value = _sessionState.value.copy(
                            isSigningIn = false,
                            deviceUserCode = null,
                            deviceVerificationUrl = null,
                            errorMessage = "Authorization cancelled or expired.",
                        )
                        return@launch
                    }
                } else if (httpCode == 404 || httpCode == 410 || httpCode == 418) {
                    _sessionState.value = _sessionState.value.copy(
                        isSigningIn = false,
                        deviceUserCode = null,
                        deviceVerificationUrl = null,
                        errorMessage = "Device code expired or rejected.",
                    )
                    return@launch
                }
            }
            _sessionState.value = _sessionState.value.copy(
                isSigningIn = false,
                deviceUserCode = null,
                deviceVerificationUrl = null,
                errorMessage = "Timed out waiting for MDBList authorization.",
            )
        }
    }

    fun signInWithApiKey(rawKey: String) {
        val cleanKey = rawKey.trim()
        if (cleanKey.isBlank()) {
            _sessionState.value = _sessionState.value.copy(errorMessage = "Please enter your MDBList API key.")
            return
        }
        cancelPendingSignIn()
        authJob = scope.launch {
            _sessionState.value = _sessionState.value.copy(isSigningIn = true, errorMessage = null)
            val userUrl = "$API_BASE/user/".toHttpUrlOrNull()!!.newBuilder()
                .addQueryParameter("apikey", cleanKey)
                .build()
            val req = Request.Builder().url(userUrl).get().build()
            val result = runCatching {
                okHttpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    json.decodeFromString<MdblistUserResponse>(raw)
                }
            }
            result.onSuccess { user ->
                context.mdblistStore.edit {
                    it.remove(KEY_ACCESS_TOKEN)
                    it.remove(KEY_REFRESH_TOKEN)
                    it.remove(KEY_EXPIRES_AT_MS)
                    it[KEY_API_KEY] = cleanKey
                    it[KEY_USERNAME] = user.username
                    it[KEY_PATRON_STATUS] = user.patronStatus.orEmpty()
                }
                _sessionState.value = MdblistSessionState(
                    isConnected = true,
                    authMode = "apikey",
                    username = user.username,
                    patronStatus = user.patronStatus.orEmpty(),
                )
            }.onFailure { err ->
                appLogger.w(TAG, "MDBList API key validation failed: ${err.message}")
                _sessionState.value = _sessionState.value.copy(
                    isSigningIn = false,
                    errorMessage = "Invalid MDBList API key or network error (${err.message}).",
                )
            }
        }
    }

    fun handleAuthIntent(intent: Intent?): Boolean {
        val uri = intent?.data ?: return false
        if (uri.scheme != REDIRECT_SCHEME || uri.host != REDIRECT_HOST) return false
        val code = uri.getQueryParameter("code").orEmpty()
        val returnedState = uri.getQueryParameter("state").orEmpty()
        val err = uri.getQueryParameter("error")
        if (!err.isNullOrBlank()) {
            _sessionState.value = _sessionState.value.copy(
                isSigningIn = false,
                errorMessage = uri.getQueryParameter("error_description") ?: err,
            )
            return true
        }
        if (code.isBlank()) return true
        authJob?.cancel()
        authJob = scope.launch {
            val prefs = context.mdblistStore.data.first()
            val expectedState = prefs[KEY_PENDING_STATE].orEmpty()
            val verifier = prefs[KEY_PENDING_VERIFIER].orEmpty()
            context.mdblistStore.edit {
                it.remove(KEY_PENDING_STATE)
                it.remove(KEY_PENDING_VERIFIER)
            }
            if (expectedState.isBlank() || returnedState != expectedState || verifier.isBlank()) {
                _sessionState.value = _sessionState.value.copy(
                    isSigningIn = false,
                    errorMessage = "MDBList sign-in state mismatch. Please try again.",
                )
                return@launch
            }
            exchangeCodeForToken(code = code, verifier = verifier)
        }
        return true
    }

    private suspend fun exchangeCodeForToken(code: String, verifier: String) {
        val formBuilder = FormBody.Builder()
            .add("client_id", CLIENT_ID)
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("redirect_uri", REDIRECT_URI)
        if (verifier.isNotBlank()) {
            formBuilder.add("code_verifier", verifier)
        }
        val req = Request.Builder()
            .url(TOKEN_URL)
            .header("Accept", "application/json")
            .post(formBuilder.build())
            .build()
        val outcome = runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("Token exchange failed (HTTP ${resp.code}): ${raw.take(120)}")
                }
                json.decodeFromString<MdblistTokenResponse>(raw)
            }
        }
        outcome.onSuccess { token ->
            if (token.accessToken.isBlank()) {
                _sessionState.value = _sessionState.value.copy(
                    isSigningIn = false,
                    errorMessage = token.errorDescription ?: token.error ?: "Empty access token returned.",
                )
                return
            }
            saveOAuthToken(token)
            fetchAndSaveUserProfile()
        }.onFailure { err ->
            appLogger.w(TAG, "MDBList token exchange error: ${err.message}")
            _sessionState.value = _sessionState.value.copy(
                isSigningIn = false,
                errorMessage = err.message ?: "MDBList sign-in failed.",
            )
        }
    }

    private suspend fun saveOAuthToken(token: MdblistTokenResponse) {
        val expiresAt = if (token.expiresInSeconds > 0L) {
            System.currentTimeMillis() + token.expiresInSeconds * 1000L
        } else {
            0L
        }
        context.mdblistStore.edit {
            it.remove(KEY_API_KEY)
            it[KEY_ACCESS_TOKEN] = token.accessToken
            if (token.refreshToken.isNotBlank()) it[KEY_REFRESH_TOKEN] = token.refreshToken
            it[KEY_EXPIRES_AT_MS] = expiresAt
        }
        _sessionState.value = _sessionState.value.copy(
            isConnected = true,
            isSigningIn = false,
            authMode = "oauth",
            deviceUserCode = null,
            deviceVerificationUrl = null,
            errorMessage = null,
        )
    }

    private suspend fun fetchAndSaveUserProfile() {
        val req = buildAuthorizedRequest("$API_BASE/user/") ?: return
        runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return
                val user = json.decodeFromString<MdblistUserResponse>(resp.body?.string().orEmpty())
                context.mdblistStore.edit {
                    it[KEY_USERNAME] = user.username
                    it[KEY_PATRON_STATUS] = user.patronStatus.orEmpty()
                }
                _sessionState.value = _sessionState.value.copy(
                    username = user.username,
                    patronStatus = user.patronStatus.orEmpty(),
                    errorMessage = null,
                )
            }
        }
    }

    suspend fun buildAuthorizedRequest(rawUrl: String): Request? = tokenLock.withLock {
        val prefs = context.mdblistStore.data.first()
        val apiKey = prefs[KEY_API_KEY].orEmpty()
        var accessToken = prefs[KEY_ACCESS_TOKEN].orEmpty()
        val refreshToken = prefs[KEY_REFRESH_TOKEN].orEmpty()
        val expiresAt = prefs[KEY_EXPIRES_AT_MS] ?: 0L

        if (accessToken.isNotBlank() && expiresAt > 0L && System.currentTimeMillis() + RENEW_BEFORE_MS >= expiresAt && refreshToken.isNotBlank()) {
            val refreshed = refreshAccessToken(refreshToken)
            if (refreshed != null) {
                saveOAuthToken(refreshed)
                accessToken = refreshed.accessToken
            } else {
                // Re-read in case refresh cleared an expired/revoked OAuth session.
                accessToken = context.mdblistStore.data.first()[KEY_ACCESS_TOKEN].orEmpty()
            }
        }

        val parsed = rawUrl.toHttpUrlOrNull() ?: return@withLock null
        return@withLock when {
            accessToken.isNotBlank() -> Request.Builder()
                .url(parsed)
                .header("Authorization", "Bearer $accessToken")
                .header("Accept", "application/json")
                .get()
                .build()
            apiKey.isNotBlank() -> Request.Builder()
                .url(parsed.newBuilder().addQueryParameter("apikey", apiKey).build())
                .header("Accept", "application/json")
                .get()
                .build()
            else -> null
        }
    }

    suspend fun buildAuthorizedPostRequest(rawUrl: String, jsonBody: String): Request? {
        val base = buildAuthorizedRequest(rawUrl) ?: return null
        return base.newBuilder()
            .post(jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
    }

    private suspend fun refreshAccessToken(refreshToken: String): MdblistTokenResponse? = try {
        val formBody = FormBody.Builder()
            .add("client_id", CLIENT_ID)
            .add("grant_type", "refresh_token")
            .add("refresh_token", refreshToken)
            .build()
        val req = Request.Builder()
            .url(TOKEN_URL)
            .header("Accept", "application/json")
            .post(formBody)
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                if (resp.code in listOf(400, 401, 403)) {
                    context.mdblistStore.edit {
                        it.remove(KEY_ACCESS_TOKEN)
                        it.remove(KEY_REFRESH_TOKEN)
                        it.remove(KEY_EXPIRES_AT_MS)
                    }
                    _sessionState.value = _sessionState.value.copy(
                        isConnected = context.mdblistStore.data.first()[KEY_API_KEY].orEmpty().isNotBlank(),
                        errorMessage = "MDBList session expired. Please sign in again.",
                    )
                }
                return null
            }
            json.decodeFromString<MdblistTokenResponse>(resp.body?.string().orEmpty())
                .takeIf { it.accessToken.isNotBlank() }
        }
    } catch (err: IOException) {
        appLogger.w(TAG, "MDBList token refresh failed: ${err.message}")
        null
    } catch (_: Exception) {
        null
    }

    fun cancelPendingSignIn() {
        devicePollJob?.cancel()
        devicePollJob = null
        authJob?.cancel()
        authJob = null
        _sessionState.value = _sessionState.value.copy(
            isSigningIn = false,
            deviceUserCode = null,
            deviceVerificationUrl = null,
            errorMessage = null,
        )
    }

    fun disconnect() {
        cancelPendingSignIn()
        scope.launch {
            context.mdblistStore.edit { it.clear() }
            _sessionState.value = MdblistSessionState()
        }
    }

    companion object {
        private const val TAG = "MdblistAuthRepository"
        const val CLIENT_ID = "FmE7zW09uTgWW3AaDE1v4bbRQdcAUpG4wgtR6Ot7"
        const val REDIRECT_SCHEME = "aperture"
        const val REDIRECT_HOST = "mdblist"
        const val REDIRECT_URI = "https://ayush9942.github.io/aperture-auth/mdblist/callback.html"

        const val API_BASE = "https://api.mdblist.com"
        private const val AUTHORIZE_URL = "https://mdblist.com/oauth/authorize/"
        private const val TOKEN_URL = "$API_BASE/oauth/token/"
        private const val DEVICE_CODE_URL = "$API_BASE/oauth/device/code/"
        private const val DEVICE_VERIFY_URL_FALLBACK = "https://mdblist.com/oauth/device/"
        private const val RENEW_BEFORE_MS = 5 * 60_000L

        private val KEY_ACCESS_TOKEN = stringPreferencesKey("access_token")
        private val KEY_REFRESH_TOKEN = stringPreferencesKey("refresh_token")
        private val KEY_EXPIRES_AT_MS = longPreferencesKey("expires_at_ms")
        private val KEY_API_KEY = stringPreferencesKey("api_key")
        private val KEY_USERNAME = stringPreferencesKey("username")
        private val KEY_PATRON_STATUS = stringPreferencesKey("patron_status")
        private val KEY_PENDING_VERIFIER = stringPreferencesKey("pending_verifier")
        private val KEY_PENDING_STATE = stringPreferencesKey("pending_state")

        private fun generateRandomUrlSafe(byteCount: Int): String {
            val bytes = ByteArray(byteCount)
            SecureRandom().nextBytes(bytes)
            return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        }

        private fun sha256Base64Url(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(input.toByteArray(Charsets.US_ASCII))
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
        }
    }
}
