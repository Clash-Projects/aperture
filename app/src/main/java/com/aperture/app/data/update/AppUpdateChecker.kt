package com.aperture.app.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.aperture.app.BuildConfig
import com.aperture.app.data.logging.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException

@Serializable
data class GitHubReleaseAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    val size: Long = 0L,
    @SerialName("content_type") val contentType: String = "",
)

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubReleaseAssetDto> = emptyList(),
)

data class AppUpdateInfo(
    val latestVersion: String,
    val releaseTag: String,
    val releaseTitle: String,
    val changelog: String,
    val releaseUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long,
    val isBeta: Boolean = false,
    val publishedDateLabel: String = "",
)

enum class UpdateErrorKind(
    val title: String,
    val description: String,
    val canRetry: Boolean = true,
) {
    OFFLINE(
        title = "You're offline",
        description = "Connect to the internet to download the latest update.",
    ),
    CONNECTION_FAILED(
        title = "Couldn't connect",
        description = "We couldn't reach the update server. Check your connection and try again.",
    ),
    DOWNLOAD_INTERRUPTED(
        title = "Download interrupted",
        description = "The update couldn't be downloaded. Please try again.",
    ),
    TIMEOUT(
        title = "Connection took too long",
        description = "The download is taking longer than expected. Check your connection and try again.",
    ),
    INVALID_FILE(
        title = "Update couldn't be verified",
        description = "The downloaded file wasn't complete or valid. Please download it again.",
    ),
    INSUFFICIENT_STORAGE(
        title = "Not enough storage",
        description = "Free up some storage space and try again.",
    ),
    GENERAL(
        title = "Something went wrong",
        description = "We couldn't complete the update. Please try again later.",
    ),
}

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(
        val progressPercent: Int,
        val bytesDownloaded: Long,
        val totalBytes: Long,
    ) : UpdateDownloadState
    data class Ready(val apkFile: File) : UpdateDownloadState
    data class Error(
        val message: String,
        val kind: UpdateErrorKind = UpdateErrorKind.GENERAL,
    ) : UpdateDownloadState
}

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class UpToDate(val currentVersion: String) : UpdateCheckState
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckState
    data class Error(
        val message: String,
        val kind: UpdateErrorKind = UpdateErrorKind.GENERAL,
    ) : UpdateCheckState
}

@Singleton
class AppUpdateChecker @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val appLogger: AppLogger,
) {
    private val _state = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val state: StateFlow<UpdateCheckState> = _state.asStateFlow()

    private val _popupInfo = MutableStateFlow<AppUpdateInfo?>(null)
    val popupInfo: StateFlow<AppUpdateInfo?> = _popupInfo.asStateFlow()

    private val _downloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val downloadState: StateFlow<UpdateDownloadState> = _downloadState.asStateFlow()

    @Volatile
    private var hasRunStartupCheck: Boolean = false

    suspend fun checkOnStartupIfNeeded(
        autoCheckEnabled: Boolean,
        skippedVersion: String,
        isTv: Boolean,
    ) {
        if (!autoCheckEnabled || hasRunStartupCheck) return
        hasRunStartupCheck = true
        val result = checkForUpdate(
            isTv = BuildConfig.IS_TV_BUILD,
            isSafeOnly = BuildConfig.SAFE_ONLY,
            currentVersion = BuildConfig.VERSION_NAME,
        )
        if (result is UpdateCheckState.UpdateAvailable) {
            val cleanSkipped = normalizeVersionLabel(skippedVersion)
            if (cleanSkipped.isBlank() || cleanSkipped != result.info.latestVersion) {
                _popupInfo.value = result.info
            }
        }
    }

    suspend fun checkManually(isTv: Boolean): UpdateCheckState {
        val result = checkForUpdate(
            isTv = BuildConfig.IS_TV_BUILD,
            isSafeOnly = BuildConfig.SAFE_ONLY,
            currentVersion = BuildConfig.VERSION_NAME,
        )
        if (result is UpdateCheckState.UpdateAvailable) {
            _popupInfo.value = result.info
        }
        return result
    }

    fun dismissPopup() {
        _popupInfo.value = null
        if (_downloadState.value !is UpdateDownloadState.Downloading) {
            _downloadState.value = UpdateDownloadState.Idle
        }
    }

    suspend fun downloadUpdateInApp(context: Context, info: AppUpdateInfo): Result<File> {
        val safeUrl = info.apkDownloadUrl?.let(::sanitizeGitHubHttpsUrl)
        if (safeUrl == null) {
            val kind = UpdateErrorKind.GENERAL
            _downloadState.value = UpdateDownloadState.Error(kind.description, kind)
            return Result.failure(IllegalStateException("No direct APK asset found for this release."))
        }
        if (_downloadState.value is UpdateDownloadState.Downloading) {
            return Result.failure(IllegalStateException("Download already in progress."))
        }

        _downloadState.value = UpdateDownloadState.Downloading(0, 0L, info.apkSizeBytes)
        val result = withContext(Dispatchers.IO) {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val safeName = (info.apkFileName ?: "aperture-${info.latestVersion}.apk")
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }
            val targetFile = File(updatesDir, safeName)
            val tempFile = File(updatesDir, "$safeName.part")

            runCatching {
                // Clean old cached APKs to keep storage tidy
                updatesDir.listFiles()?.forEach { f ->
                    if (f.name != tempFile.name && f.name != targetFile.name) f.delete()
                }
                if (tempFile.exists()) tempFile.delete()

                val request = Request.Builder()
                    .url(safeUrl)
                    .get()
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Download failed (HTTP ${response.code}).")
                    }
                    val body = response.body ?: throw IllegalStateException("Empty APK response.")
                    val contentLength = body.contentLength().takeIf { it > 0L } ?: info.apkSizeBytes
                    var downloaded = 0L
                    var lastReportedPct = -1

                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buf)
                                if (read == -1) break
                                downloaded += read
                                if (downloaded > MAX_UPDATE_APK_BYTES) {
                                    throw IllegalStateException("Invalid APK size.")
                                }
                                output.write(buf, 0, read)
                                val pct = if (contentLength > 0L) {
                                    ((downloaded * 100L) / contentLength).toInt().coerceIn(0, 99)
                                } else {
                                    0
                                }
                                if (pct != lastReportedPct) {
                                    lastReportedPct = pct
                                    _downloadState.value = UpdateDownloadState.Downloading(
                                        progressPercent = pct,
                                        bytesDownloaded = downloaded,
                                        totalBytes = contentLength,
                                    )
                                }
                            }
                            output.flush()
                        }
                    }
                }

                if (!hasZipMagicHeader(tempFile)) {
                    throw IllegalStateException("Downloaded file is not a valid APK archive.")
                }
                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }
                targetFile
            }.onFailure { err ->
                if (tempFile.exists()) tempFile.delete()
                if (err is CancellationException) throw err
            }
        }

        result.onSuccess { file ->
            _downloadState.value = UpdateDownloadState.Ready(file)
        }.onFailure { err ->
            val kind = classifyUpdateError(err, isDownload = true)
            appLogger.w("AppUpdateChecker", "In-app update download failed (${kind.name}): ${err.message}")
            _downloadState.value = UpdateDownloadState.Error(kind.description, kind)
        }
        return result
    }

    suspend fun checkForUpdate(
        isTv: Boolean,
        isSafeOnly: Boolean,
        currentVersion: String = BuildConfig.VERSION_NAME,
    ): UpdateCheckState {
        _state.value = UpdateCheckState.Checking
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(RELEASES_LIST_API_URL)
                    .header("Accept", "application/vnd.github+json")
                    .header("X-GitHub-Api-Version", "2022-11-28")
                    .get()
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val kind = if (response.code == 404) {
                            UpdateErrorKind.GENERAL
                        } else {
                            UpdateErrorKind.CONNECTION_FAILED
                        }
                        appLogger.w("AppUpdateChecker", "Update check HTTP ${response.code}")
                        return@runCatching UpdateCheckState.Error(kind.description, kind)
                    }

                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) {
                        val kind = UpdateErrorKind.CONNECTION_FAILED
                        return@runCatching UpdateCheckState.Error(kind.description, kind)
                    }

                    val releases = json.decodeFromString(ListSerializer(GitHubReleaseDto.serializer()), body)
                    evaluateReleases(
                        releases = releases,
                        currentVersion = currentVersion,
                        isTv = isTv,
                        isSafeOnly = isSafeOnly,
                    )
                }
            }.getOrElse { err ->
                if (err is CancellationException) throw err
                val kind = classifyUpdateError(err, isDownload = false)
                appLogger.w("AppUpdateChecker", "Update check failed (${kind.name}): ${err.message}")
                UpdateCheckState.Error(kind.description, kind)
            }
        }
        _state.value = result
        return result
    }

    companion object {
        const val REPO_URL = "https://github.com/Clash-Projects/aperture"
        const val RELEASES_PAGE_URL = "$REPO_URL/releases"
        const val RELEASES_LATEST_URL = "$REPO_URL/releases/latest"
        const val RELEASES_API_URL = "https://api.github.com/repos/Clash-Projects/aperture/releases/latest"
        const val RELEASES_LIST_API_URL = "https://api.github.com/repos/Clash-Projects/aperture/releases?per_page=10"
        private const val MAX_UPDATE_APK_BYTES = 200L * 1024L * 1024L

        fun openExternalUrl(context: Context, url: String): Boolean {
            val safe = sanitizeGitHubHttpsUrl(url) ?: return false
            return runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safe)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            }.getOrDefault(false)
        }

        /**
         * Launches Android's system package installer for a verified in-app downloaded APK.
         * Returns `false` if the user still needs to allow installs from unknown sources.
         */
        fun launchApkInstaller(context: Context, apkFile: File): Boolean {
            if (!apkFile.exists() || apkFile.length() <= 0L) return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
                runCatching {
                    val settingsIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}"),
                    ).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(settingsIntent)
                }
                return false
            }
            return runCatching {
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    apkFile,
                )
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(installIntent)
                true
            }.getOrDefault(false)
        }

        internal fun classifyUpdateError(
            throwable: Throwable,
            isDownload: Boolean = false,
        ): UpdateErrorKind {
            val message = throwable.message.orEmpty().lowercase(Locale.ROOT)
            return when {
                throwable is UnknownHostException -> UpdateErrorKind.OFFLINE
                throwable is SocketTimeoutException -> UpdateErrorKind.TIMEOUT
                throwable is ConnectException -> UpdateErrorKind.CONNECTION_FAILED
                message.contains("enospc") ||
                    message.contains("no space left") ||
                    message.contains("not enough space") -> UpdateErrorKind.INSUFFICIENT_STORAGE
                message.contains("not a valid apk") ||
                    message.contains("invalid apk") -> UpdateErrorKind.INVALID_FILE
                message.contains("timed out") || message.contains("timeout") -> UpdateErrorKind.TIMEOUT
                throwable is IOException -> {
                    if (isDownload) UpdateErrorKind.DOWNLOAD_INTERRUPTED else UpdateErrorKind.CONNECTION_FAILED
                }
                isDownload && message.contains("http") -> UpdateErrorKind.DOWNLOAD_INTERRUPTED
                else -> UpdateErrorKind.GENERAL
            }
        }

        internal fun formatPublishedDate(rawIso: String): String {
            val datePart = rawIso.trim().substringBefore("T")
            return if (Regex("""\d{4}-\d{2}-\d{2}""").matches(datePart)) datePart else ""
        }

        private fun hasZipMagicHeader(file: File): Boolean {
            if (!file.exists() || file.length() < 4L) return false
            return runCatching {
                file.inputStream().use { input ->
                    val header = ByteArray(4)
                    input.read(header) == 4 &&
                        header[0] == 0x50.toByte() &&
                        header[1] == 0x4B.toByte() &&
                        header[2] == 0x03.toByte() &&
                        header[3] == 0x04.toByte()
                }
            }.getOrDefault(false)
        }

        internal fun evaluateReleases(
            releases: List<GitHubReleaseDto>,
            currentVersion: String,
            isTv: Boolean,
            isSafeOnly: Boolean,
        ): UpdateCheckState {
            val candidates = releases.mapNotNull { release ->
                val res = evaluateRelease(release, currentVersion, isTv, isSafeOnly)
                (res as? UpdateCheckState.UpdateAvailable)?.info
            }
            if (candidates.isEmpty()) {
                return UpdateCheckState.UpToDate(normalizeVersionLabel(currentVersion))
            }
            val best = candidates.reduce { acc, candidate ->
                when {
                    isNewerVersion(candidate.latestVersion, acc.latestVersion) -> candidate
                    isNewerVersion(acc.latestVersion, candidate.latestVersion) -> acc
                    acc.isBeta && !candidate.isBeta -> candidate
                    else -> acc
                }
            }
            return UpdateCheckState.UpdateAvailable(best)
        }

        internal fun isBetaRelease(release: GitHubReleaseDto): Boolean {
            if (release.prerelease) return true
            val combined = "${release.tagName} ${release.name}".lowercase(Locale.ROOT)
            return combined.contains("beta") ||
                combined.contains("alpha") ||
                combined.contains("canary") ||
                combined.contains("pre-release") ||
                combined.contains("prerelease") ||
                Regex("""\brc\d*\b""").containsMatchIn(combined)
        }

        internal fun evaluateRelease(
            release: GitHubReleaseDto,
            currentVersion: String,
            isTv: Boolean,
            isSafeOnly: Boolean,
        ): UpdateCheckState {
            if (release.draft) {
                return UpdateCheckState.UpToDate(normalizeVersionLabel(currentVersion))
            }
            val latestClean = normalizeVersionLabel(release.tagName.ifBlank { release.name })
            if (latestClean.isBlank()) {
                return UpdateCheckState.UpToDate(normalizeVersionLabel(currentVersion))
            }

            if (!isNewerVersion(latestTag = latestClean, currentVersion = currentVersion)) {
                return UpdateCheckState.UpToDate(normalizeVersionLabel(currentVersion))
            }

            val bestApk = selectBestApkAsset(
                assets = release.assets,
                isTv = isTv,
                isSafeOnly = isSafeOnly,
            )
            val safeReleaseUrl = sanitizeGitHubHttpsUrl(release.htmlUrl) ?: RELEASES_LATEST_URL
            val safeApkUrl = bestApk?.browserDownloadUrl?.let(::sanitizeGitHubHttpsUrl)

            val info = AppUpdateInfo(
                latestVersion = latestClean,
                releaseTag = release.tagName.ifBlank { "v$latestClean" },
                releaseTitle = release.name.ifBlank { "Aperture v$latestClean" },
                changelog = release.body.trim(),
                releaseUrl = safeReleaseUrl,
                apkDownloadUrl = safeApkUrl,
                apkFileName = bestApk?.name?.takeIf { safeApkUrl != null },
                apkSizeBytes = bestApk?.size ?: 0L,
                isBeta = isBetaRelease(release),
                publishedDateLabel = formatPublishedDate(release.publishedAt),
            )
            return UpdateCheckState.UpdateAvailable(info)
        }

        internal fun normalizeVersionLabel(raw: String): String =
            raw.trim().removePrefix("v").removePrefix("V")

        internal fun isNewerVersion(latestTag: String, currentVersion: String): Boolean {
            val latest = parseSemVer(latestTag) ?: return false
            val current = parseSemVer(currentVersion) ?: return false

            val maxLen = maxOf(latest.parts.size, current.parts.size)
            for (i in 0 until maxLen) {
                val l = latest.parts.getOrElse(i) { 0 }
                val c = current.parts.getOrElse(i) { 0 }
                if (l != c) return l > c
            }

            // Equal numeric cores: stable (empty preRelease) > pre-release
            return when {
                latest.preRelease.isEmpty() && current.preRelease.isNotEmpty() -> true
                latest.preRelease.isNotEmpty() && current.preRelease.isEmpty() -> false
                latest.preRelease.isEmpty() && current.preRelease.isEmpty() -> false
                else -> latest.preRelease.compareTo(current.preRelease, ignoreCase = true) > 0
            }
        }

        internal fun selectBestApkAsset(
            assets: List<GitHubReleaseAssetDto>,
            isTv: Boolean,
            isSafeOnly: Boolean,
        ): GitHubReleaseAssetDto? {
            val apkAssets = assets.filter { asset ->
                asset.name.endsWith(".apk", ignoreCase = true) &&
                    sanitizeGitHubHttpsUrl(asset.browserDownloadUrl) != null
            }
            if (apkAssets.isEmpty()) return null

            // Prefer release (non-debug) assets; fall back to debug only if no release APK exists.
            val pool = apkAssets.filterNot { it.name.contains("debug", ignoreCase = true) }
                .ifEmpty { apkAssets }

            fun hasTv(name: String): Boolean = Regex("""(^|[-_.])tv([-_.]|$)""", RegexOption.IGNORE_CASE).containsMatchIn(name)
            fun hasSafe(name: String): Boolean = Regex("""(^|[-_.])safe([-_.]|$)""", RegexOption.IGNORE_CASE).containsMatchIn(name)

            return when {
                isTv && isSafeOnly ->
                    pool.firstOrNull { hasTv(it.name) && hasSafe(it.name) }
                        ?: pool.firstOrNull { hasTv(it.name) }
                        ?: pool.firstOrNull { hasSafe(it.name) }
                        ?: pool.first()
                isTv ->
                    pool.firstOrNull { hasTv(it.name) && !hasSafe(it.name) }
                        ?: pool.firstOrNull { hasTv(it.name) }
                        ?: pool.first()
                isSafeOnly ->
                    pool.firstOrNull { !hasTv(it.name) && hasSafe(it.name) }
                        ?: pool.firstOrNull { hasSafe(it.name) }
                        ?: pool.first()
                else ->
                    pool.firstOrNull { !hasTv(it.name) && !hasSafe(it.name) }
                        ?: pool.first()
            }
        }

        internal fun sanitizeGitHubHttpsUrl(raw: String): String? {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("https://", ignoreCase = true)) return null
            val parsed = trimmed.toHttpUrlOrNull() ?: return null
            if (!parsed.isHttps) return null
            val host = parsed.host.lowercase(Locale.ROOT)
            val allowed = host == "github.com" ||
                host.endsWith(".github.com") ||
                host.endsWith(".githubusercontent.com")
            return if (allowed) trimmed else null
        }

        private data class SemVer(
            val parts: List<Int>,
            val preRelease: String,
        )

        private fun parseSemVer(raw: String): SemVer? {
            val clean = normalizeVersionLabel(raw).substringBefore('+')
            if (clean.isBlank()) return null
            val dashIdx = clean.indexOf('-')
            val numericPart = if (dashIdx >= 0) clean.substring(0, dashIdx) else clean
            val preRelease = if (dashIdx >= 0) clean.substring(dashIdx + 1).trim() else ""
            val segments = numericPart.split('.')
                .mapNotNull { seg ->
                    val digits = seg.takeWhile { it.isDigit() }
                    digits.toIntOrNull()
                }
            if (segments.isEmpty()) return null
            return SemVer(parts = segments, preRelease = preRelease)
        }
    }
}
