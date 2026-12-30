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
import com.aperture.app.BuildConfig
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

private val Context.simklStore: DataStore<Preferences> by preferencesDataStore(name = "aperture_simkl")

data class SimklSessionState(
    val isConfigured: Boolean = BuildConfig.SIMKL_CLIENT_ID.isNotBlank(),
    val clientId: String = BuildConfig.SIMKL_CLIENT_ID.trim(),
    val isConnected: Boolean = false,
    val isSigningIn: Boolean = false,
    val username: String = "",
    val deviceUserCode: String? = null,
    val deviceVerificationUrl: String? = null,
    val errorMessage: String? = null,
)

@Serializable
private data class SimklPinResponse(
    val result: String = "",
    @SerialName("device_code") val deviceCode: String = "",
    @SerialName("user_code") val userCode: String = "",
    @SerialName("verification_url") val verificationUrl: String = "",
    @SerialName("verification_uri") val verificationUri: String = "",
    @SerialName("expires_in") val expiresIn: Int = 900,
    val interval: Int = 5,
    val message: String? = null,
    @SerialName("access_token") val accessToken: String? = null,
    @SerialName("refresh_token") val refreshToken: String? = null,
    val error: String? = null,
)

@Serializable
private data class SimklTokenResponse(
    @SerialName("access_token") val accessToken: String = "",
    @SerialName("refresh_token") val refreshToken: String = "",
    @SerialName("expires_in") val expiresInSeconds: Long = 0L,
    val error: String? = null,
    @SerialName("error_description") val errorDescription: String? = null,
    val message: String? = null,
)

/**
 * Handles SIMKL OAuth 2.0 PKCE (`aperture://simkl/callback`) and TV Device PIN
 * authentication. Uses [BuildConfig.SIMKL_CLIENT_ID] or a user-supplied Client ID
 * saved in Settings.
 */
@Singleton
class SimklAuthRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val appLogger: AppLogger,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val tokenLock = Mutex()
    private var pinPollJob: Job? = null
    private var authExchangeJob: Job? = null

    private val _sessionState = MutableStateFlow(
        SimklSessionState(
            isConfigured = BuildConfig.SIMKL_CLIENT_ID.isNotBlank(),
            clientId = BuildConfig.SIMKL_CLIENT_ID.trim(),
        ),
    )
    val sessionState: StateFlow<SimklSessionState> = _sessionState.asStateFlow()

    init {
        scope.launch { restoreSession() }
    }

    private suspend fun restoreSession() {
        val prefs = context.simklStore.data.first()
        val storedClientId = prefs[KEY_CLIENT_ID].orEmpty().ifBlank { BuildConfig.SIMKL_CLIENT_ID.trim() }
        val token = prefs[KEY_ACCESS_TOKEN].orEmpty()
        val username = prefs[KEY_USERNAME].orEmpty()
        _sessionState.value = SimklSessionState(
            isConfigured = storedClientId.isNotBlank(),
            clientId = storedClientId,
            isConnected = token.isNotBlank(),
            username = username,
        )
    }

    suspend fun currentClientId(): String {
        val prefs = context.simklStore.data.first()
        return prefs[KEY_CLIENT_ID].orEmpty().trim().ifBlank { BuildConfig.SIMKL_CLIENT_ID.trim() }
    }

    suspend fun currentAccessToken(): String = tokenLock.withLock {
        val prefs = context.simklStore.data.first()
        val token = prefs[KEY_ACCESS_TOKEN].orEmpty()
        val refreshToken = prefs[KEY_REFRESH_TOKEN].orEmpty()
        val expiresAtMs = prefs[KEY_EXPIRES_AT_MS] ?: 0L
        if (token.isNotBlank() && expiresAtMs > 0L && System.currentTimeMillis() + RENEW_BEFORE_MS >= expiresAtMs && refreshToken.isNotBlank()) {
            val clientId = currentClientId()
            val refreshed = refreshAccessToken(refreshToken, clientId)
            if (refreshed != null && refreshed.accessToken.isNotBlank()) {
                saveAccessTokenAndProfile(
                    accessToken = refreshed.accessToken,
                    clientId = clientId,
                    refreshToken = refreshed.refreshToken.ifBlank { refreshToken },
                    expiresInSeconds = refreshed.expiresInSeconds,
                )
                return@withLock refreshed.accessToken
            }
            return@withLock context.simklStore.data.first()[KEY_ACCESS_TOKEN].orEmpty()
        }
        return@withLock token
    }

    fun saveClientId(rawClientId: String) {
        val trimmed = rawClientId.trim()
        scope.launch {
            context.simklStore.edit { prefs ->
                if (trimmed.isBlank()) prefs.remove(KEY_CLIENT_ID) else prefs[KEY_CLIENT_ID] = trimmed
            }
            val effective = trimmed.ifBlank { BuildConfig.SIMKL_CLIENT_ID.trim() }
            _sessionState.value = _sessionState.value.copy(
                isConfigured = effective.isNotBlank(),
                clientId = effective,
                errorMessage = null,
            )
        }
    }

    fun startPkceSignIn(activityContext: Context) {
        scope.launch {
            val clientId = currentClientId()
            if (clientId.isBlank()) {
                _sessionState.value = _sessionState.value.copy(
                    isConfigured = false,
                    errorMessage = "Enter your SIMKL Client ID first.",
                )
                return@launch
            }
            val verifier = generateRandomUrlSafe(48)
            val state = generateRandomUrlSafe(24)
            val challenge = sha256Base64Url(verifier)
            context.simklStore.edit { prefs ->
                prefs[KEY_PENDING_VERIFIER] = verifier
                prefs[KEY_PENDING_STATE] = state
            }
            val authUrl = Uri.parse(AUTHORIZE_URL)
                .buildUpon()
                .appendQueryParameter("response_type", "code")
                .appendQueryParameter("client_id", clientId)
                .appendQueryParameter("redirect_uri", REDIRECT_URI)
                .appendQueryParameter("state", state)
                .appendQueryParameter("code_challenge", challenge)
                .appendQueryParameter("code_challenge_method", "S256")
                .build()
                .toString()

            _sessionState.value = _sessionState.value.copy(
                isSigningIn = true,
                deviceUserCode = null,
                deviceVerificationUrl = null,
                errorMessage = null,
            )
            withContext(Dispatchers.Main) {
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)).apply {
                        if (activityContext !is android.app.Activity) {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    }
                    activityContext.startActivity(intent)
                }.onFailure { err ->
                    appLogger.e(TAG, "Failed to open SIMKL browser login", err)
                    _sessionState.value = _sessionState.value.copy(
                        isSigningIn = false,
                        errorMessage = "No browser available for SIMKL login.",
                    )
                }
            }
        }
    }

    fun handleAuthRedirect(uri: Uri?) {
        if (uri == null || uri.scheme != REDIRECT_SCHEME || uri.host != REDIRECT_HOST) return
        val error = uri.getQueryParameter("error")
        if (!error.isNullOrBlank()) {
            _sessionState.value = _sessionState.value.copy(
                isSigningIn = false,
                errorMessage = "SIMKL login cancelled: ${uri.getQueryParameter("error_description") ?: error}",
            )
            return
        }
        val code = uri.getQueryParameter("code").orEmpty()
        val returnedState = uri.getQueryParameter("state").orEmpty()
        if (code.isBlank()) return

        authExchangeJob?.cancel()
        authExchangeJob = scope.launch {
            val prefs = context.simklStore.data.first()
            val expectedState = prefs[KEY_PENDING_STATE].orEmpty()
            val verifier = prefs[KEY_PENDING_VERIFIER].orEmpty()
            context.simklStore.edit {
                it.remove(KEY_PENDING_STATE)
                it.remove(KEY_PENDING_VERIFIER)
            }
            if (expectedState.isBlank() || returnedState != expectedState || verifier.isBlank()) {
                _sessionState.value = _sessionState.value.copy(
                    isSigningIn = false,
                    errorMessage = "SIMKL login state mismatch. Please try again.",
                )
                return@launch
            }
            exchangeCodeForToken(code = code, codeVerifier = verifier)
        }
    }

    private suspend fun exchangeCodeForToken(code: String, codeVerifier: String) {
        val clientId = currentClientId()
        val formBuilder = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("client_id", clientId)
            .add("code", code)
            .add("redirect_uri", REDIRECT_URI)
        if (codeVerifier.isNotBlank()) {
            formBuilder.add("code_verifier", codeVerifier)
        }
        val reqV2 = Request.Builder()
            .url(TOKEN_URL)
            .header("Accept", "application/json")
            .post(formBuilder.build())
            .build()

        runCatching {
            okHttpClient.newCall(reqV2).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val parsed = runCatching { json.decodeFromString<SimklTokenResponse>(raw) }.getOrNull()
                    val msg = parsed?.errorDescription ?: parsed?.message ?: parsed?.error ?: raw.take(120)
                    error("SIMKL token exchange failed (HTTP ${resp.code}): $msg")
                }
                json.decodeFromString<SimklTokenResponse>(raw)
            }
        }.onSuccess { tokenRes ->
            if (tokenRes.accessToken.isBlank()) {
                _sessionState.value = _sessionState.value.copy(
                    isSigningIn = false,
                    errorMessage = tokenRes.errorDescription ?: tokenRes.message ?: tokenRes.error ?: "Empty SIMKL access token.",
                )
                return
            }
            saveAccessTokenAndProfile(
                accessToken = tokenRes.accessToken,
                clientId = clientId,
                refreshToken = tokenRes.refreshToken,
                expiresInSeconds = tokenRes.expiresInSeconds,
            )
        }.onFailure { err ->
            appLogger.w(TAG, "SIMKL token exchange failed: ${err.message}")
            _sessionState.value = _sessionState.value.copy(
                isSigningIn = false,
                errorMessage = err.message ?: "SIMKL login failed.",
            )
        }
    }

    private suspend fun refreshAccessToken(refreshToken: String, clientId: String): SimklTokenResponse? = try {
        val form = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("client_id", clientId)
            .add("refresh_token", refreshToken)
            .build()
        val req = Request.Builder()
            .url(TOKEN_URL)
            .header("Accept", "application/json")
            .post(form)
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                if (resp.code in listOf(400, 401, 403)) {
                    context.simklStore.edit { prefs ->
                        prefs.remove(KEY_ACCESS_TOKEN)
                        prefs.remove(KEY_REFRESH_TOKEN)
                        prefs.remove(KEY_EXPIRES_AT_MS)
                    }
                    _sessionState.value = _sessionState.value.copy(
                        isConnected = false,
                        errorMessage = "SIMKL session expired. Please sign in again.",
                    )
                }
                return null
            }
            json.decodeFromString<SimklTokenResponse>(resp.body?.string().orEmpty())
                .takeIf { it.accessToken.isNotBlank() }
        }
    } catch (err: IOException) {
        appLogger.w(TAG, "SIMKL token refresh failed: ${err.message}")
        null
    } catch (_: Exception) {
        null
    }

    fun startPinSignIn() {
        pinPollJob?.cancel()
        pinPollJob = scope.launch {
            val clientId = currentClientId()
            if (clientId.isBlank()) {
                _sessionState.value = _sessionState.value.copy(
                    isConfigured = false,
                    errorMessage = "Enter your SIMKL Client ID first.",
                )
                return@launch
            }
            _sessionState.value = _sessionState.value.copy(
                isSigningIn = true,
                deviceUserCode = null,
                deviceVerificationUrl = null,
                errorMessage = null,
            )

            // Prefer SIMKL Auth V2 device flow (POST /oauth2/device + POST /oauth2/token).
            val v2Req = Request.Builder()
                .url(DEVICE_CODE_URL)
                .header("Accept", "application/json")
                .header("simkl-api-key", clientId)
                .post(FormBody.Builder().add("client_id", clientId).build())
                .build()
            val v2Res = runCatching {
                okHttpClient.newCall(v2Req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        appLogger.w(TAG, "SIMKL /oauth2/device returned HTTP ${resp.code}: ${raw.take(120)}")
                        return@use null
                    }
                    json.decodeFromString<SimklPinResponse>(raw)
                }
            }.getOrNull()

            if (v2Res != null && v2Res.userCode.isNotBlank() && v2Res.deviceCode.isNotBlank()) {
                _sessionState.value = _sessionState.value.copy(
                    deviceUserCode = v2Res.userCode,
                    deviceVerificationUrl = v2Res.verificationUri.ifBlank { v2Res.verificationUrl }.ifBlank { "https://simkl.com/pin" },
                )
                val intervalMs = (v2Res.interval.coerceAtLeast(3)) * 1000L
                val deadline = System.currentTimeMillis() + (v2Res.expiresIn.coerceAtLeast(120)) * 1000L
                while (System.currentTimeMillis() < deadline) {
                    delay(intervalMs)
                    val pollForm = FormBody.Builder()
                        .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
                        .add("client_id", clientId)
                        .add("device_code", v2Res.deviceCode)
                        .build()
                    val pollReq = Request.Builder()
                        .url(TOKEN_URL)
                        .header("Accept", "application/json")
                        .post(pollForm)
                        .build()
                    val poll = try {
                        okHttpClient.newCall(pollReq).execute().use { resp ->
                            val raw = resp.body?.string().orEmpty()
                            runCatching { json.decodeFromString<SimklTokenResponse>(raw) }.getOrNull()
                        }
                    } catch (_: IOException) {
                        null
                    }
                    val pollToken = poll?.accessToken.orEmpty()
                    if (pollToken.isNotBlank()) {
                        saveAccessTokenAndProfile(
                            accessToken = pollToken,
                            clientId = clientId,
                            refreshToken = poll?.refreshToken.orEmpty(),
                            expiresInSeconds = poll?.expiresInSeconds ?: 0L,
                        )
                        return@launch
                    }
                    if (poll?.error == "access_denied" || poll?.error == "expired_token") {
                        _sessionState.value = _sessionState.value.copy(
                            isSigningIn = false,
                            deviceUserCode = null,
                            deviceVerificationUrl = null,
                            errorMessage = poll?.errorDescription ?: poll?.message ?: "SIMKL PIN authorization failed.",
                        )
                        return@launch
                    }
                }
                _sessionState.value = _sessionState.value.copy(
                    isSigningIn = false,
                    deviceUserCode = null,
                    deviceVerificationUrl = null,
                    errorMessage = "SIMKL PIN code expired. Please try again.",
                )
                return@launch
            }

            // Fallback to legacy V1 PIN endpoint (GET /oauth/pin) for older apps.
            val pinReq = Request.Builder()
                .url("$API_BASE/oauth/pin?client_id=${Uri.encode(clientId)}")
                .get()
                .header("simkl-api-key", clientId)
                .build()
            val pinRes = runCatching {
                okHttpClient.newCall(pinReq).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error("PIN request failed (HTTP ${resp.code})")
                    json.decodeFromString<SimklPinResponse>(raw)
                }
            }.getOrElse { err ->
                appLogger.w(TAG, "SIMKL PIN request failed: ${err.message}")
                _sessionState.value = _sessionState.value.copy(
                    isSigningIn = false,
                    errorMessage = err.message ?: "Unable to start SIMKL PIN sign-in.",
                )
                return@launch
            }

            if (pinRes.userCode.isBlank()) {
                _sessionState.value = _sessionState.value.copy(
                    isSigningIn = false,
                    errorMessage = "SIMKL did not return a PIN code.",
                )
                return@launch
            }

            _sessionState.value = _sessionState.value.copy(
                deviceUserCode = pinRes.userCode,
                deviceVerificationUrl = pinRes.verificationUrl.ifBlank { pinRes.verificationUri }.ifBlank { "https://simkl.com/pin" },
            )

            val intervalMs = (pinRes.interval.coerceAtLeast(3)) * 1000L
            val deadline = System.currentTimeMillis() + (pinRes.expiresIn.coerceAtLeast(120)) * 1000L
            while (System.currentTimeMillis() < deadline) {
                delay(intervalMs)
                val pollReq = Request.Builder()
                    .url("$API_BASE/oauth/pin/${Uri.encode(pinRes.userCode)}?client_id=${Uri.encode(clientId)}")
                    .get()
                    .header("simkl-api-key", clientId)
                    .build()
                val poll = try {
                    okHttpClient.newCall(pollReq).execute().use { resp ->
                        if (!resp.isSuccessful) null
                        else runCatching { json.decodeFromString<SimklPinResponse>(resp.body?.string().orEmpty()) }.getOrNull()
                    }
                } catch (_: IOException) {
                    null
                }
                if (poll?.result.equals("OK", ignoreCase = true) && !poll?.accessToken.isNullOrBlank()) {
                    saveAccessTokenAndProfile(poll!!.accessToken!!, clientId)
                    return@launch
                }
            }

            _sessionState.value = _sessionState.value.copy(
                isSigningIn = false,
                deviceUserCode = null,
                deviceVerificationUrl = null,
                errorMessage = "SIMKL PIN code expired. Please try again.",
            )
        }
    }

    private suspend fun saveAccessTokenAndProfile(
        accessToken: String,
        clientId: String,
        refreshToken: String = "",
        expiresInSeconds: Long = 0L,
    ) {
        val username = fetchUsername(accessToken, clientId)
        val expiresAtMs = if (expiresInSeconds > 0L) {
            System.currentTimeMillis() + expiresInSeconds * 1000L
        } else {
            0L
        }
        context.simklStore.edit { prefs ->
            prefs[KEY_ACCESS_TOKEN] = accessToken
            if (refreshToken.isNotBlank()) prefs[KEY_REFRESH_TOKEN] = refreshToken else prefs.remove(KEY_REFRESH_TOKEN)
            if (expiresAtMs > 0L) prefs[KEY_EXPIRES_AT_MS] = expiresAtMs else prefs.remove(KEY_EXPIRES_AT_MS)
            prefs[KEY_USERNAME] = username
            prefs.remove(KEY_PENDING_STATE)
            prefs.remove(KEY_PENDING_VERIFIER)
        }
        _sessionState.value = SimklSessionState(
            isConfigured = true,
            clientId = clientId,
            isConnected = true,
            isSigningIn = false,
            username = username,
            deviceUserCode = null,
            deviceVerificationUrl = null,
            errorMessage = null,
        )
    }

    private fun fetchUsername(accessToken: String, clientId: String): String =
        runCatching {
            val req = Request.Builder()
                .url("$API_BASE/users/settings")
                .get()
                .header("Authorization", "Bearer $accessToken")
                .header("simkl-api-key", clientId)
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use ""
                val root = json.parseToJsonElement(resp.body?.string().orEmpty()) as? JsonObject ?: return@use ""
                val userObj = root["user"] as? JsonObject ?: return@use ""
                (userObj["name"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            }
        }.getOrDefault("")

    fun cancelPendingSignIn() {
        pinPollJob?.cancel()
        pinPollJob = null
        authExchangeJob?.cancel()
        authExchangeJob = null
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
            context.simklStore.edit { prefs ->
                prefs.remove(KEY_ACCESS_TOKEN)
                prefs.remove(KEY_REFRESH_TOKEN)
                prefs.remove(KEY_EXPIRES_AT_MS)
                prefs.remove(KEY_USERNAME)
                prefs.remove(KEY_PENDING_STATE)
                prefs.remove(KEY_PENDING_VERIFIER)
            }
            val effectiveClientId = currentClientId()
            _sessionState.value = SimklSessionState(
                isConfigured = effectiveClientId.isNotBlank(),
                clientId = effectiveClientId,
                isConnected = false,
            )
        }
    }

    companion object {
        private const val TAG = "SimklAuthRepository"
        const val API_BASE = "https://api.simkl.com"
        const val REDIRECT_SCHEME = "aperture"
        const val REDIRECT_HOST = "simkl"
        const val REDIRECT_URI = "$REDIRECT_SCHEME://$REDIRECT_HOST/callback"
        private const val AUTHORIZE_URL = "https://simkl.com/oauth2/authorize"
        private const val TOKEN_URL = "$API_BASE/oauth2/token"
        private const val DEVICE_CODE_URL = "$API_BASE/oauth2/device"
        private const val RENEW_BEFORE_MS = 5 * 60_000L

        private val KEY_CLIENT_ID = stringPreferencesKey("client_id")
        private val KEY_ACCESS_TOKEN = stringPreferencesKey("access_token")
        private val KEY_REFRESH_TOKEN = stringPreferencesKey("refresh_token")
        private val KEY_EXPIRES_AT_MS = longPreferencesKey("expires_at_ms")
        private val KEY_USERNAME = stringPreferencesKey("username")
        private val KEY_PENDING_VERIFIER = stringPreferencesKey("pending_verifier")
        private val KEY_PENDING_STATE = stringPreferencesKey("pending_state")

        internal fun generateRandomUrlSafe(byteCount: Int): String {
            val bytes = ByteArray(byteCount)
            SecureRandom().nextBytes(bytes)
            return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        }

        internal fun sha256Base64Url(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(input.toByteArray(Charsets.US_ASCII))
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
        }
    }
}
