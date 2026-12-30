package com.aperture.app.data.tracker

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aperture.app.BuildConfig
import com.aperture.app.data.addon.AniListMetadataClient
import com.aperture.app.data.logging.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

private val Context.aniListAuthStore: DataStore<Preferences> by preferencesDataStore(name = "aperture_anilist")

data class AniListSessionState(
    val clientId: String = "",
    val hasBuiltInClientId: Boolean = BuildConfig.ANILIST_CLIENT_ID.trim().let {
        it.isNotBlank() && it.all(Char::isDigit)
    },
    val isConnected: Boolean = false,
    val isSigningIn: Boolean = false,
    val isRefreshing: Boolean = false,
    val username: String = "",
    val userId: Int = 0,
    val avatarUrl: String = "",
    val animeCount: Int = 0,
    val mangaCount: Int = 0,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

/**
 * Handles official AniList OAuth 2.0 Implicit Grant (`aperture://anilist/callback#access_token=...`)
 * and direct token sign-in (ideal for Android TV). No client secret or hardcoded API key required.
 */
@Singleton
class AniListAuthRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val appLogger: AppLogger,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var signInJob: Job? = null

    private val _sessionState = MutableStateFlow(AniListSessionState())
    val sessionState: StateFlow<AniListSessionState> = _sessionState.asStateFlow()

    init {
        scope.launch { restoreSession() }
    }

    private suspend fun restoreSession() {
        val prefs = context.aniListAuthStore.data.first()
        val token = prefs[KEY_ACCESS_TOKEN].orEmpty()
        _sessionState.value = AniListSessionState(
            clientId = prefs[KEY_CLIENT_ID].orEmpty(),
            isConnected = token.isNotBlank(),
            username = prefs[KEY_USERNAME].orEmpty(),
            userId = prefs[KEY_USER_ID] ?: 0,
            avatarUrl = prefs[KEY_AVATAR_URL].orEmpty(),
            animeCount = prefs[KEY_ANIME_COUNT] ?: 0,
            mangaCount = prefs[KEY_MANGA_COUNT] ?: 0,
        )
    }

    suspend fun currentAccessToken(): String =
        context.aniListAuthStore.data.first()[KEY_ACCESS_TOKEN].orEmpty()

    fun saveClientId(rawClientId: String) {
        val trimmed = rawClientId.trim()
        _sessionState.value = _sessionState.value.copy(clientId = trimmed, errorMessage = null)
        scope.launch {
            context.aniListAuthStore.edit { prefs ->
                prefs[KEY_CLIENT_ID] = trimmed
            }
        }
    }

    private fun effectiveClientId(): String {
        val custom = _sessionState.value.clientId.trim()
        return custom.ifBlank { BuildConfig.ANILIST_CLIENT_ID.trim() }
    }

    fun startBrowserSignIn(activityContext: Context) {
        val clientId = effectiveClientId()
        if (clientId.isBlank() || !clientId.all { it.isDigit() }) {
            _sessionState.value = _sessionState.value.copy(
                errorMessage = "Enter your numeric AniList Client ID from anilist.co/settings/developer first.",
            )
            return
        }
        val authUri = Uri.parse(
            "https://anilist.co/api/v2/oauth/authorize?client_id=${Uri.encode(clientId)}&response_type=token",
        )
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, authUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activityContext.startActivity(intent)
            _sessionState.value = _sessionState.value.copy(
                isSigningIn = true,
                errorMessage = null,
                statusMessage = "Waiting for AniList authorization…",
            )
        }.onFailure { err ->
            _sessionState.value = _sessionState.value.copy(
                isSigningIn = false,
                errorMessage = err.message ?: "No browser app available on this device. Paste an access token instead.",
            )
        }
    }

    fun handleAuthRedirect(uri: Uri?) {
        if (uri == null || uri.scheme != "aperture" || uri.host != REDIRECT_HOST) return
        val fragment = uri.fragment.orEmpty()
        val params = parseFragmentParams(fragment)
        val token = (params["access_token"] ?: uri.getQueryParameter("access_token")).orEmpty().trim()
        if (token.isBlank()) {
            val err = params["error_description"]
                ?: params["error"]
                ?: uri.getQueryParameter("error_description")
                ?: uri.getQueryParameter("error")
                ?: "AniList did not return an access token."
            _sessionState.value = _sessionState.value.copy(
                isSigningIn = false,
                errorMessage = err,
            )
            return
        }
        signInWithToken(token)
    }

    fun signInWithToken(rawToken: String) {
        val token = rawToken.trim()
        if (token.isBlank()) {
            _sessionState.value = _sessionState.value.copy(
                errorMessage = "Paste a valid AniList access token.",
            )
            return
        }
        signInJob?.cancel()
        signInJob = scope.launch {
            _sessionState.value = _sessionState.value.copy(
                isSigningIn = true,
                errorMessage = null,
                statusMessage = "Verifying AniList account…",
            )
            val result = fetchViewerAndStats(token)
            result.onSuccess { info ->
                context.aniListAuthStore.edit { prefs ->
                    prefs[KEY_ACCESS_TOKEN] = token
                    prefs[KEY_USER_ID] = info.id
                    prefs[KEY_USERNAME] = info.name
                    prefs[KEY_AVATAR_URL] = info.avatarUrl
                    prefs[KEY_ANIME_COUNT] = info.animeCount
                    prefs[KEY_MANGA_COUNT] = info.mangaCount
                }
                _sessionState.value = _sessionState.value.copy(
                    isConnected = true,
                    isSigningIn = false,
                    username = info.name,
                    userId = info.id,
                    avatarUrl = info.avatarUrl,
                    animeCount = info.animeCount,
                    mangaCount = info.mangaCount,
                    statusMessage = "Connected (profile stats only) • ${info.animeCount} anime, ${info.mangaCount} manga",
                    errorMessage = null,
                )
                appLogger.i(TAG, "Connected AniList user '${info.name}' (${info.animeCount} anime, ${info.mangaCount} manga)")
            }.onFailure { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                _sessionState.value = _sessionState.value.copy(
                    isSigningIn = false,
                    statusMessage = null,
                    errorMessage = err.message ?: "Could not verify AniList token.",
                )
            }
        }
    }

    fun refreshProfile() {
        scope.launch {
            val token = currentAccessToken()
            if (token.isBlank()) return@launch
            _sessionState.value = _sessionState.value.copy(isRefreshing = true, errorMessage = null)
            fetchViewerAndStats(token).onSuccess { info ->
                context.aniListAuthStore.edit { prefs ->
                    prefs[KEY_USER_ID] = info.id
                    prefs[KEY_USERNAME] = info.name
                    prefs[KEY_AVATAR_URL] = info.avatarUrl
                    prefs[KEY_ANIME_COUNT] = info.animeCount
                    prefs[KEY_MANGA_COUNT] = info.mangaCount
                }
                _sessionState.value = _sessionState.value.copy(
                    isRefreshing = false,
                    username = info.name,
                    userId = info.id,
                    avatarUrl = info.avatarUrl,
                    animeCount = info.animeCount,
                    mangaCount = info.mangaCount,
                    statusMessage = "Refreshed • ${info.animeCount} anime, ${info.mangaCount} manga",
                )
            }.onFailure { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                if (err is UnauthorizedException) {
                    clearStoredSession()
                    _sessionState.value = AniListSessionState(
                        clientId = _sessionState.value.clientId,
                        errorMessage = "AniList session expired. Please sign in again.",
                    )
                } else {
                    _sessionState.value = _sessionState.value.copy(
                        isRefreshing = false,
                        errorMessage = err.message ?: "Failed to refresh AniList profile.",
                    )
                }
            }
        }
    }

    fun cancelPendingSignIn() {
        signInJob?.cancel()
        signInJob = null
        _sessionState.value = _sessionState.value.copy(isSigningIn = false, statusMessage = null)
    }

    private suspend fun clearStoredSession() {
        context.aniListAuthStore.edit { prefs ->
            prefs.remove(KEY_ACCESS_TOKEN)
            prefs.remove(KEY_USER_ID)
            prefs.remove(KEY_USERNAME)
            prefs.remove(KEY_AVATAR_URL)
            prefs.remove(KEY_ANIME_COUNT)
            prefs.remove(KEY_MANGA_COUNT)
        }
    }

    fun disconnect() {
        signInJob?.cancel()
        signInJob = null
        scope.launch {
            clearStoredSession()
            _sessionState.value = AniListSessionState(clientId = _sessionState.value.clientId)
        }
    }

    private class UnauthorizedException(message: String) : IllegalStateException(message)

    private data class ViewerInfo(
        val id: Int,
        val name: String,
        val avatarUrl: String,
        val animeCount: Int,
        val mangaCount: Int,
    )

    private suspend fun fetchViewerAndStats(token: String): Result<ViewerInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val query = """
                query {
                  Viewer {
                    id
                    name
                    avatar { medium }
                    statistics {
                      anime { count }
                      manga { count }
                    }
                  }
                }
            """.trimIndent()
            val payload = buildJsonObject {
                put("query", query)
            }.toString()
            val request = Request.Builder()
                .url(AniListMetadataClient.GRAPHQL_ENDPOINT)
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            okHttpClient.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    if (resp.code == 401) {
                        throw UnauthorizedException("AniList session expired or token was revoked.")
                    }
                    throw IllegalStateException("AniList returned HTTP ${resp.code}. Check your token and try again.")
                }
                val viewer = json.parseToJsonElement(body).jsonObject["data"]
                    ?.jsonObject?.get("Viewer")
                    ?.jsonObject
                    ?: throw IllegalStateException("AniList did not return a valid Viewer profile.")
                val id = viewer["id"]?.jsonPrimitive?.intOrNull ?: 0
                val name = viewer["name"]?.jsonPrimitive?.content.orEmpty()
                if (name.isBlank()) throw IllegalStateException("AniList profile response was incomplete.")
                val avatarUrl = viewer["avatar"]?.jsonObject?.get("medium")?.jsonPrimitive?.content.orEmpty()
                val stats = viewer["statistics"]?.jsonObject
                val animeCount = stats?.get("anime")?.jsonObject?.get("count")?.jsonPrimitive?.intOrNull ?: 0
                val mangaCount = stats?.get("manga")?.jsonObject?.get("count")?.jsonPrimitive?.intOrNull ?: 0
                ViewerInfo(
                    id = id,
                    name = name,
                    avatarUrl = avatarUrl,
                    animeCount = animeCount,
                    mangaCount = mangaCount,
                )
            }
        }
    }

    companion object {
        const val REDIRECT_HOST = "anilist"
        const val REDIRECT_URI = "https://ayush9942.github.io/aperture-auth/anilist/callback.html"
        private const val TAG = "AniListAuth"

        private val KEY_CLIENT_ID = stringPreferencesKey("client_id")
        private val KEY_ACCESS_TOKEN = stringPreferencesKey("access_token")
        private val KEY_USERNAME = stringPreferencesKey("username")
        private val KEY_USER_ID = intPreferencesKey("user_id")
        private val KEY_AVATAR_URL = stringPreferencesKey("avatar_url")
        private val KEY_ANIME_COUNT = intPreferencesKey("anime_count")
        private val KEY_MANGA_COUNT = intPreferencesKey("manga_count")

        internal fun parseFragmentParams(fragment: String): Map<String, String> {
            if (fragment.isBlank()) return emptyMap()
            val out = LinkedHashMap<String, String>()
            fragment.split('&').forEach { part ->
                val idx = part.indexOf('=')
                if (idx > 0) {
                    val key = Uri.decode(part.substring(0, idx)).trim()
                    val value = Uri.decode(part.substring(idx + 1)).trim()
                    if (key.isNotEmpty()) out[key] = value
                }
            }
            return out
        }
    }
}
