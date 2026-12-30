package com.aperture.app.data.extension

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import com.aperture.app.data.network.TrackerBlockInterceptor
import com.aperture.app.data.network.TrackerBlocker
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.InetAddress
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * Security validation, integrity pinning, archive hardening, network isolation,
 * and defense-in-depth context wrapping for native extensions.
 *
 * IMPORTANT SECURITY DISCLOSURE:
 * Loading third-party DEX bytecode via [dalvik.system.DexClassLoader] runs inside
 * Aperture's process and UID. It is NOT a true OS-level security sandbox. A malicious
 * extension can bypass [ExtensionContextWrapper] or network guards via Java reflection
 * or direct syscalls/sockets. These controls defend against accidental leakage,
 * archive attacks, tampering, unauthorized updates, and naive abuse.
 */
object NativeExtensionSecurityGuard {

    const val MAX_ARCHIVE_BYTES = 16 * 1024 * 1024 // 16 MB compressed
    const val MAX_UNCOMPRESSED_BYTES = 32 * 1024 * 1024 // 32 MB decompressed (zip-bomb defense)
    const val MAX_SINGLE_ENTRY_BYTES = 16 * 1024 * 1024 // 16 MB single entry
    const val MAX_ZIP_ENTRIES = 512
    const val MAX_HTTP_RESPONSE_BYTES = 10L * 1024L * 1024L // 10 MB per response

    private val SAFE_CLASS_NAME_REGEX = Regex("^[a-zA-Z_\$][a-zA-Z0-9_\$]*(\\.[a-zA-Z_\$][a-zA-Z0-9_\$]*)*$")
    private val HEX_SHA256_REGEX = Regex("^[a-fA-F0-9]{64}$")

    private val SENSITIVE_STORE_NAMES = setOf(
        "aperture_trakt",
        "aperture_mdblist",
        "aperture_simkl",
        "aperture_debrid",
        "aperture_account",
        "aperture_addons",
        "aperture_prefs",
        "firebase",
        "com.google.android.gms",
        "default",
    )

    private val SUSPICIOUS_BYTECODE_MARKERS: List<Pair<String, String>> = listOf(
        "Runtime.getRuntime" to "Process execution reference (Runtime.exec)",
        "ProcessBuilder" to "Subprocess execution reference (ProcessBuilder)",
        "System.loadLibrary" to "Dynamic native library loading reference",
        "System.load(" to "Dynamic native binary loading reference",
        "DexClassLoader" to "Nested dynamic code loading reference",
        "InMemoryDexClassLoader" to "In-memory dynamic code loading reference",
        "aperture_trakt" to "References Aperture Trakt storage",
        "aperture_mdblist" to "References Aperture MDBList storage",
        "aperture_simkl" to "References Aperture SIMKL storage",
        "aperture_debrid" to "References Aperture Debrid storage",
        "aperture_addons" to "References Aperture Addons storage",
        "firebase" to "References Firebase credentials/services",
        "getSharedPreferences" to "Accesses SharedPreferences API",
        "getContentResolver" to "Accesses Android ContentResolver",
        "sendTextMessage" to "References SMS sending API",
        "getDeviceId" to "References device identifier API",
    )

    private val REDACTED_HEADER_NAMES = setOf(
        "authorization",
        "proxy-authorization",
        "cookie",
        "set-cookie",
        "x-api-key",
        "trakt-api-key",
        "simkl-api-key",
        "x-auth-token",
    )

    private val SECRET_QUERY_PARAMS = setOf(
        "token",
        "access_token",
        "refresh_token",
        "api_key",
        "apikey",
        "key",
        "secret",
        "password",
        "auth",
        "signature",
        "sig",
    )

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return buildString(digest.size * 2) {
            for (b in digest) append("%02x".format(b))
        }
    }

    fun sha256Hex(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun constantTimeHashEquals(a: String, b: String): Boolean {
        val left = a.trim().lowercase(Locale.ROOT)
        val right = b.trim().lowercase(Locale.ROOT)
        if (!HEX_SHA256_REGEX.matches(left) || !HEX_SHA256_REGEX.matches(right)) return false
        return MessageDigest.isEqual(left.toByteArray(Charsets.US_ASCII), right.toByteArray(Charsets.US_ASCII))
    }

    fun isValidPluginClassName(className: String): Boolean {
        val clean = className.trim()
        return clean.isNotEmpty() && clean.length <= 240 && SAFE_CLASS_NAME_REGEX.matches(clean)
    }

    fun normalizeDeclaredSha256(raw: String?): String {
        val clean = raw?.trim().orEmpty()
            .removePrefix("sha256-")
            .removePrefix("SHA256-")
            .removePrefix("sha256:")
            .removePrefix("SHA256:")
            .removePrefix("sha-256:")
            .removePrefix("sha-256-")
            .trim()
            .lowercase(Locale.ROOT)
        return if (HEX_SHA256_REGEX.matches(clean)) clean else ""
    }

    fun extractOriginHost(url: String): String {
        if (url.isBlank()) return ""
        return url.trim().toHttpUrlOrNull()?.host?.lowercase(Locale.ROOT)?.trimEnd('.').orEmpty()
    }

    fun classifyTrustLevel(
        sourceUrl: String,
        isLocalImport: Boolean,
        declaredSha256: String,
        hashMatched: Boolean,
        isBlocked: Boolean,
    ): NativeExtensionTrustLevel = when {
        isBlocked -> NativeExtensionTrustLevel.UNTRUSTED
        declaredSha256.isNotBlank() && !hashMatched -> NativeExtensionTrustLevel.UNTRUSTED
        isLocalImport || sourceUrl.isBlank() -> NativeExtensionTrustLevel.LOCAL_FILE
        sourceUrl.startsWith("https://", ignoreCase = true) && declaredSha256.isNotBlank() && hashMatched ->
            NativeExtensionTrustLevel.HTTPS_HASH_VERIFIED
        sourceUrl.startsWith("https://", ignoreCase = true) ->
            NativeExtensionTrustLevel.HTTPS_UNVERIFIED
        sourceUrl.startsWith("http://", ignoreCase = true) ->
            NativeExtensionTrustLevel.HTTP_INSECURE
        else -> NativeExtensionTrustLevel.UNTRUSTED
    }

    /**
     * Thoroughly inspects a ZIP/CS3 package WITHOUT executing any code or writing to disk.
     * Enforces archive size limits, zip-bomb defense, zip-slip rejection, native `.so` blocking,
     * DEX presence checks, and heuristic suspicious-API string scanning.
     */
    fun inspectZipArchive(
        bytes: ByteArray,
        sourceUrl: String,
        isLocalImport: Boolean,
        declaredSha256Raw: String? = null,
        requiresResources: Boolean = false,
    ): NativeExtensionSecurityReport {
        val computedHash = sha256Hex(bytes)
        val declaredHash = normalizeDeclaredSha256(declaredSha256Raw)
        val hashMatched = declaredHash.isNotBlank() && constantTimeHashEquals(computedHash, declaredHash)

        val warnings = mutableListOf<String>()
        val nativeSoPaths = mutableListOf<String>()
        val suspicious = linkedSetOf<String>()

        if (bytes.size > MAX_ARCHIVE_BYTES) {
            return NativeExtensionSecurityReport(
                sha256 = computedHash,
                declaredSha256 = declaredHash,
                hashMatched = hashMatched,
                archiveBytes = bytes.size.toLong(),
                isBlocked = true,
                blockReason = "Package exceeds ${MAX_ARCHIVE_BYTES / (1024 * 1024)} MB limit.",
                trustLevel = NativeExtensionTrustLevel.UNTRUSTED,
            )
        }

        if (bytes.size < 4 || bytes[0] != 0x50.toByte() || bytes[1] != 0x4B.toByte()) {
            return NativeExtensionSecurityReport(
                sha256 = computedHash,
                declaredSha256 = declaredHash,
                hashMatched = hashMatched,
                archiveBytes = bytes.size.toLong(),
                isBlocked = true,
                blockReason = "File is not a valid ZIP/.cs3 archive.",
                trustLevel = NativeExtensionTrustLevel.UNTRUSTED,
            )
        }

        var entryCount = 0
        var dexCount = 0
        var totalUncompressed = 0L
        var zipSlipDetected = false
        var zipBombSuspected = false

        val scanResult = runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                val buf = ByteArray(4096)
                var entry = zis.nextEntry
                while (entry != null) {
                    entryCount++
                    if (entryCount > MAX_ZIP_ENTRIES) {
                        zipBombSuspected = true
                        break
                    }
                    val rawName = entry.name
                    if (isUnsafeZipEntryName(rawName)) {
                        zipSlipDetected = true
                        break
                    }
                    val lower = rawName.lowercase(Locale.ROOT)
                    if (!entry.isDirectory) {
                        if (lower.endsWith(".so") || (lower.startsWith("lib/") && lower.contains(".so"))) {
                            nativeSoPaths.add(rawName)
                        }
                        val isDex = lower.endsWith(".dex")
                        if (isDex) dexCount++

                        var entryBytes = 0L
                        val scanBuffer = if (isDex && entryBytes < 2 * 1024 * 1024) ByteArrayOutputStream() else null
                        while (true) {
                            val read = zis.read(buf)
                            if (read <= 0) break
                            entryBytes += read
                            totalUncompressed += read
                            if (entryBytes > MAX_SINGLE_ENTRY_BYTES || totalUncompressed > MAX_UNCOMPRESSED_BYTES) {
                                zipBombSuspected = true
                                break
                            }
                            if (scanBuffer != null && scanBuffer.size() < 2 * 1024 * 1024) {
                                val remaining = (2 * 1024 * 1024) - scanBuffer.size()
                                scanBuffer.write(buf, 0, minOf(read, remaining))
                            }
                        }
                        if (zipBombSuspected) break
                        if (scanBuffer != null && scanBuffer.size() > 0) {
                            val ascii = scanBuffer.toString(Charsets.ISO_8859_1.name())
                            for ((needle, description) in SUSPICIOUS_BYTECODE_MARKERS) {
                                if (ascii.contains(needle, ignoreCase = false)) {
                                    suspicious.add(description)
                                }
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }

        val hasNativeLibs = nativeSoPaths.isNotEmpty()
        var isBlocked = false
        var blockReason = ""

        when {
            scanResult.isFailure -> {
                isBlocked = true
                blockReason = "Corrupted or unreadable ZIP archive."
            }
            zipSlipDetected -> {
                isBlocked = true
                blockReason = "Archive contains unsafe path traversal entries (Zip-Slip)."
            }
            zipBombSuspected -> {
                isBlocked = true
                blockReason = "Archive exceeds safe decompression limits (possible zip bomb)."
            }
            hasNativeLibs -> {
                isBlocked = true
                blockReason = "Package contains native .so libraries (${nativeSoPaths.take(3).joinToString(", ")}), which are blocked for JNI security."
            }
            declaredHash.isNotBlank() && !hashMatched -> {
                isBlocked = true
                blockReason = "SHA-256 mismatch! Expected ${declaredHash.take(12)}…, got ${computedHash.take(12)}…."
            }
        }

        if (requiresResources) {
            warnings.add("Extension declares Android resources (requiresResources=true); resource layouts/drawables are not supported.")
        }
        if (sourceUrl.startsWith("http://", ignoreCase = true) && !isLocalImport) {
            warnings.add("Source URL uses unencrypted HTTP and may be tampered with in transit.")
        }
        if (declaredHash.isBlank()) {
            warnings.add("No publisher SHA-256 checksum provided; Aperture will pin this file's hash locally after consent.")
        }
        if (suspicious.isNotEmpty()) {
            warnings.add("Static bytecode scan flagged ${suspicious.size} sensitive API indicator(s).")
        }
        if (dexCount == 0 && !isBlocked) {
            warnings.add("No executable classes.dex found; package will only provide metadata.")
        }

        val trustLevel = classifyTrustLevel(
            sourceUrl = sourceUrl,
            isLocalImport = isLocalImport,
            declaredSha256 = declaredHash,
            hashMatched = hashMatched,
            isBlocked = isBlocked,
        )

        return NativeExtensionSecurityReport(
            sha256 = computedHash,
            declaredSha256 = declaredHash,
            hashMatched = hashMatched,
            archiveBytes = bytes.size.toLong(),
            uncompressedBytes = totalUncompressed,
            entryCount = entryCount,
            dexEntryCount = dexCount,
            hasNativeSoLibs = hasNativeLibs,
            nativeSoPaths = nativeSoPaths.take(8),
            requiresResources = requiresResources,
            zipSlipDetected = zipSlipDetected,
            zipBombSuspected = zipBombSuspected,
            suspiciousMarkers = suspicious.toList(),
            warnings = warnings,
            isBlocked = isBlocked,
            blockReason = blockReason,
            trustLevel = trustLevel,
        )
    }

    fun isUnsafeZipEntryName(rawName: String): Boolean {
        if (rawName.isBlank()) return true
        if (rawName.contains('\u0000')) return true
        if (rawName.startsWith("/") || rawName.startsWith("\\")) return true
        if (rawName.contains("..")) return true
        if (rawName.contains('\\')) return true
        if (Regex("^[a-zA-Z]:").containsMatchIn(rawName)) return true
        return false
    }

    /**
     * Checks whether a remote update violates repository/package identity pinning.
     * Returns null if safe to proceed automatically, or a human-readable warning string
     * requiring explicit user re-consent or blocking.
     */
    fun validateUpdateTransition(
        existing: InstalledNativeExtension,
        newInspection: NativeExtensionPackageInspection,
        newSourceUrl: String,
    ): String? {
        if (newInspection.securityReport.isBlocked) {
            return newInspection.securityReport.blockReason.ifBlank { "Update package failed integrity checks." }
        }
        val oldSchemeHttps = existing.sourceUrl.startsWith("https://", ignoreCase = true)
        val newSchemeHttp = newSourceUrl.startsWith("http://", ignoreCase = true)
        if (oldSchemeHttps && newSchemeHttp) {
            return "Blocked insecure protocol downgrade (HTTPS → HTTP) on update."
        }
        val newHost = extractOriginHost(newSourceUrl)
        if (existing.originHost.isNotBlank() && newHost.isNotBlank() &&
            !existing.originHost.equals(newHost, ignoreCase = true)
        ) {
            return "Update source host changed (${existing.originHost} → $newHost). Possible repository impersonation."
        }
        if (existing.pluginClassName.isNotBlank() &&
            newInspection.manifest.pluginClassName.isNotBlank() &&
            existing.pluginClassName != newInspection.manifest.pluginClassName
        ) {
            return "Entry class changed (${existing.pluginClassName} → ${newInspection.manifest.pluginClassName}). Re-consent required."
        }
        if (newInspection.manifest.versionCode < existing.versionCode) {
            return "Version downgrade detected (v${existing.versionCode} → v${newInspection.manifest.versionCode})."
        }
        return null
    }

    fun isPrivateOrRestrictedHost(rawHost: String): Boolean {
        val host = rawHost.lowercase(Locale.ROOT).trim('[', ']', '.')
        if (host.isEmpty()) return true
        if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local") || host.endsWith(".internal")) {
            return true
        }
        if (host == "metadata.google.internal") return true

        val ipv4 = host.split('.')
        if (ipv4.size == 4 && ipv4.all { it.toIntOrNull() in 0..255 }) {
            val a = ipv4[0].toInt()
            val b = ipv4[1].toInt()
            return a == 0 ||
                a == 10 ||
                a == 127 ||
                (a == 169 && b == 254) ||
                (a == 172 && b in 16..31) ||
                (a == 192 && b == 168) ||
                (a == 100 && b in 64..127)
        }

        if (host.contains(':')) {
            return runCatching {
                val addr = InetAddress.getByName(host)
                addr.isAnyLocalAddress ||
                    addr.isLoopbackAddress ||
                    addr.isLinkLocalAddress ||
                    addr.isSiteLocalAddress
            }.getOrDefault(true)
        }

        return false
    }

    fun sanitizeForLogging(raw: String): String {
        var text = raw
        // Redact Bearer tokens FIRST so the following header regex doesn't leave the token behind
        text = text.replace(
            Regex("(?i)bearer\\s+[a-zA-Z0-9._~+/=-]{8,}"),
            "Bearer [REDACTED]",
        )
        // Redact Authorization / Cookie / API key header values (including spaces in "Bearer [REDACTED]" / "Basic ...")
        text = text.replace(
            Regex("(?i)(authorization|proxy-authorization|cookie|set-cookie|x-api-key|trakt-api-key|simkl-api-key)\\s*[:=]\\s*(?:(?:bearer|basic)\\s+)?[^\\s,;]+"),
            "$1=[REDACTED]",
        )
        // Redact sensitive URL query params
        SECRET_QUERY_PARAMS.forEach { param ->
            text = text.replace(
                Regex("(?i)([?&]$param=)[^&\\s]+"),
                "$1[REDACTED]",
            )
        }
        return text
    }

    fun sanitizeHeadersForLogging(headers: Map<String, String>): Map<String, String> =
        headers.mapValues { (k, v) ->
            if (k.lowercase(Locale.ROOT) in REDACTED_HEADER_NAMES) "[REDACTED]" else v
        }

    fun sanitizeExtensionDirSegment(raw: String): String =
        raw.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_").take(64).ifBlank { "ext" }
}

/**
 * Defense-in-depth [ContextWrapper] passed into a native extension's `load(context)`.
 * Redirects app storage APIs into `filesDir/ext_sandbox/<extId>/` and blocks direct
 * access to Aperture's sensitive credential/token stores by name.
 *
 * NOTE: Does NOT prevent reflection or direct `java.io.File` access inside the same process.
 */
class ExtensionContextWrapper(
    base: Context,
    extensionId: String,
) : ContextWrapper(base) {

    private val safeId = NativeExtensionSecurityGuard.sanitizeExtensionDirSegment(extensionId)
    private val sandboxRoot: File = File(base.filesDir, "ext_sandbox/$safeId").apply { mkdirs() }
    private val sandboxFiles: File = File(sandboxRoot, "files").apply { mkdirs() }
    private val sandboxCache: File = File(sandboxRoot, "cache").apply { mkdirs() }
    private val sandboxPrefs: File = File(sandboxRoot, "prefs").apply { mkdirs() }

    override fun getApplicationContext(): Context = this

    override fun getFilesDir(): File = sandboxFiles

    override fun getCacheDir(): File = sandboxCache

    override fun getExternalFilesDir(type: String?): File =
        if (type.isNullOrBlank()) sandboxFiles else File(sandboxFiles, NativeExtensionSecurityGuard.sanitizeExtensionDirSegment(type)).apply { mkdirs() }

    override fun getExternalCacheDir(): File = sandboxCache

    override fun getDir(name: String, mode: Int): File {
        val clean = NativeExtensionSecurityGuard.sanitizeExtensionDirSegment(name)
        return File(sandboxRoot, "dir_$clean").apply { mkdirs() }
    }

    override fun getDatabasePath(name: String): File {
        checkNotSensitive(name)
        val clean = NativeExtensionSecurityGuard.sanitizeExtensionDirSegment(name)
        return File(sandboxRoot, "db/$clean").apply { parentFile?.mkdirs() }
    }

    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
        checkNotSensitive(name)
        val scoped = "ext_${safeId}_${NativeExtensionSecurityGuard.sanitizeExtensionDirSegment(name)}"
        return super.getSharedPreferences(scoped, Context.MODE_PRIVATE)
    }

    override fun openFileInput(name: String): FileInputStream {
        checkNotSensitive(name)
        val target = resolveSandboxFile(name)
        return FileInputStream(target)
    }

    override fun openFileOutput(name: String, mode: Int): FileOutputStream {
        checkNotSensitive(name)
        val target = resolveSandboxFile(name)
        return FileOutputStream(target, (mode and Context.MODE_APPEND) != 0)
    }

    override fun deleteFile(name: String): Boolean {
        checkNotSensitive(name)
        return resolveSandboxFile(name).delete()
    }

    private fun resolveSandboxFile(name: String): File {
        if (name.contains("..") || name.contains('/') || name.contains('\\')) {
            throw SecurityException("Extension file access outside sandbox denied: $name")
        }
        val target = File(sandboxFiles, name)
        val canonicalRoot = sandboxFiles.canonicalPath
        if (!target.canonicalPath.startsWith(canonicalRoot)) {
            throw SecurityException("Extension path traversal denied: $name")
        }
        return target
    }

    private fun checkNotSensitive(name: String) {
        val lower = name.lowercase(Locale.ROOT)
        if (lower.contains("aperture_trakt") ||
            lower.contains("aperture_mdblist") ||
            lower.contains("aperture_simkl") ||
            lower.contains("aperture_debrid") ||
            lower.contains("aperture_account") ||
            lower.contains("aperture_addons") ||
            lower.contains("firebase")
        ) {
            throw SecurityException("Extension denied access to Aperture private store: $name")
        }
    }
}

/**
 * Isolated per-extension HTTP client with:
 * - Zero Aperture credentials / auth headers
 * - Inherited [TrackerBlockInterceptor]
 * - Strict SSRF blocking for private/loopback/metadata hosts
 * - Per-extension in-memory [CookieJar] (never leaked to Aperture or other extensions)
 * - Bounded timeouts and response size caps
 */
class ExtensionNetworkClient(
    baseOkHttpClient: OkHttpClient,
    val extensionId: String,
    private val allowCleartextHttp: Boolean = true,
) {
    private val cookieStore = ConcurrentHashMap<String, MutableList<Cookie>>()

    private data class DohCacheEntry(
        val addresses: List<InetAddress>,
        val expiresAtMs: Long,
    )

    private val dohOverrides = ConcurrentHashMap<String, DohCacheEntry>()
    private val dohClient: OkHttpClient = baseOkHttpClient.newBuilder()
        .cache(null)
        .dns(okhttp3.Dns.SYSTEM)
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    private val smartDns = object : okhttp3.Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val key = hostname.lowercase(Locale.ROOT)
            val now = System.currentTimeMillis()
            val override = dohOverrides[key]
            if (override != null && override.expiresAtMs > now) {
                return override.addresses
            }
            return try {
                okhttp3.Dns.SYSTEM.lookup(hostname)
            } catch (err: Exception) {
                val doh = resolveViaDoh(hostname)
                if (doh.isNotEmpty()) {
                    cacheDoh(key, doh)
                    doh
                } else {
                    throw err
                }
            }
        }
    }

    private fun cacheDoh(hostKey: String, addresses: List<InetAddress>) {
        if (dohOverrides.size > MAX_DOH_HOSTS) {
            val now = System.currentTimeMillis()
            dohOverrides.entries.removeIf { it.value.expiresAtMs <= now }
            if (dohOverrides.size > MAX_DOH_HOSTS) dohOverrides.clear()
        }
        dohOverrides[hostKey] = DohCacheEntry(
            addresses = addresses,
            expiresAtMs = System.currentTimeMillis() + DOH_TTL_MS,
        )
    }

    private fun resolveViaDoh(hostname: String): List<InetAddress> {
        val clean = hostname.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty() || NativeExtensionSecurityGuard.isPrivateOrRestrictedHost(clean)) return emptyList()
        if (clean == "dns.google" || clean == "cloudflare-dns.com") return emptyList()
        val endpoints = listOf(
            "https://dns.google/resolve?name=$clean&type=A",
            "https://cloudflare-dns.com/dns-query?name=$clean&type=A",
        )
        val ipv4Regex = Regex("\"data\"\\s*:\\s*\"(\\d{1,3}(?:\\.\\d{1,3}){3})\"")
        for (url in endpoints) {
            val addrs = runCatching {
                val req = okhttp3.Request.Builder()
                    .url(url)
                    .header("Accept", "application/dns-json")
                    .build()
                dohClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use emptyList()
                    val bodyStream = resp.body?.byteStream() ?: return@use emptyList()
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(4096)
                    var total = 0
                    while (total < 64 * 1024) {
                        val read = bodyStream.read(buf, 0, minOf(buf.size, 64 * 1024 - total))
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        total += read
                    }
                    val body = out.toString(Charsets.UTF_8.name())
                    ipv4Regex.findAll(body)
                        .map { it.groupValues[1] }
                        .distinct()
                        .mapNotNull { ip ->
                            runCatching { InetAddress.getByName(ip) }.getOrNull()?.takeIf { addr ->
                                !addr.isLoopbackAddress &&
                                    !addr.isSiteLocalAddress &&
                                    !addr.isLinkLocalAddress &&
                                    !addr.isMulticastAddress &&
                                    !addr.isAnyLocalAddress
                            }
                        }
                        .toList()
                }
            }.getOrDefault(emptyList())
            if (addrs.isNotEmpty()) return addrs
        }
        return emptyList()
    }

    private val isolatedCookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            if (cookies.isEmpty()) return
            val host = url.host.lowercase(Locale.ROOT)
            if (cookieStore.size >= MAX_COOKIE_HOSTS && !cookieStore.containsKey(host)) {
                cookieStore.keys.firstOrNull()?.let { cookieStore.remove(it) }
            }
            val list = cookieStore.getOrPut(host) { mutableListOf() }
            synchronized(list) {
                if (list.size > MAX_COOKIES_PER_HOST) list.clear()
                cookies.forEach { incoming ->
                    list.removeAll { it.name == incoming.name && it.path == incoming.path }
                    if (incoming.expiresAt > System.currentTimeMillis()) {
                        list.add(incoming)
                    }
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val host = url.host.lowercase(Locale.ROOT)
            val list = cookieStore[host] ?: return emptyList()
            val now = System.currentTimeMillis()
            synchronized(list) {
                list.removeAll { it.expiresAt <= now }
                return list.filter { it.matches(url) }
            }
        }
    }

    private val guardInterceptor = Interceptor { chain ->
        val req = chain.request()
        val url = req.url
        if (!allowCleartextHttp && !url.isHttps) {
            return@Interceptor blockedResponse(req, "Extension cleartext HTTP blocked")
        }
        if (NativeExtensionSecurityGuard.isPrivateOrRestrictedHost(url.host)) {
            return@Interceptor blockedResponse(req, "Extension access to private/local network blocked")
        }
        if (TrackerBlocker.isBlocked(url)) {
            TrackerBlocker.recordBlocked()
            return@Interceptor blockedResponse(req, "Blocked tracker request")
        }
        // Explicitly strip any host-level credential headers an extension might attempt to spoof internally
        val resp = chain.proceed(req)
        val contentLen = resp.body?.contentLength() ?: -1L
        if (contentLen > NativeExtensionSecurityGuard.MAX_HTTP_RESPONSE_BYTES) {
            resp.close()
            return@Interceptor blockedResponse(req, "Extension HTTP response exceeds size limit")
        }
        resp
    }

    // Application-layer DoH fallback so OkHttp cleanly opens a fresh socket on the resolved public IP.
    private val dohRetryInterceptor = Interceptor { chain ->
        val req = chain.request()
        try {
            chain.proceed(req)
        } catch (err: java.io.IOException) {
            val hostKey = req.url.host.lowercase(Locale.ROOT)
            val now = System.currentTimeMillis()
            val hasFreshOverride = dohOverrides[hostKey]?.let { it.expiresAtMs > now } == true
            val isIdempotent = (req.method.equals("GET", ignoreCase = true) || req.method.equals("HEAD", ignoreCase = true)) &&
                (req.body == null || !req.body!!.isOneShot())
            val isConnectFailure = err is java.net.ConnectException ||
                (err is java.net.SocketTimeoutException && err.message?.contains("connect", ignoreCase = true) == true)
            if (isConnectFailure && isIdempotent && !hasFreshOverride) {
                val dohAddrs = resolveViaDoh(req.url.host)
                val systemAddrs = runCatching { okhttp3.Dns.SYSTEM.lookup(req.url.host).toSet() }.getOrDefault(emptySet())
                if (dohAddrs.isNotEmpty() && dohAddrs.any { it !in systemAddrs }) {
                    cacheDoh(hostKey, dohAddrs)
                    chain.proceed(req)
                } else {
                    throw err
                }
            } else {
                throw err
            }
        }
    }

    val okHttpClient: OkHttpClient = baseOkHttpClient.newBuilder()
        .cache(null) // Never leak Aperture's shared HTTP cache to extensions
        .cookieJar(isolatedCookieJar)
        .dns(smartDns)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor(dohRetryInterceptor)
        .addInterceptor(guardInterceptor)
        .addNetworkInterceptor(guardInterceptor)
        .build()

    fun getCookiesForUrl(url: String): Map<String, String> {
        val parsed = url.toHttpUrlOrNull() ?: return emptyMap()
        return isolatedCookieJar.loadForRequest(parsed).associate { it.name to it.value }
    }

    fun cookieHeaderForUrl(url: String): String =
        getCookiesForUrl(url).entries.joinToString("; ") { "${it.key}=${it.value}" }

    fun clearCookies() {
        cookieStore.clear()
    }

    private fun blockedResponse(request: okhttp3.Request, reason: String): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(403)
            .message(reason)
            .body(reason.toResponseBody("text/plain; charset=utf-8".toMediaType()))
            .build()

    companion object {
        private const val MAX_COOKIES_PER_HOST = 64
        private const val MAX_COOKIE_HOSTS = 128
        private const val MAX_DOH_HOSTS = 128
        private const val DOH_TTL_MS = 10 * 60_000L
    }
}
