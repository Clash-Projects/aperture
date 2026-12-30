package com.aperture.app.data.addon

import android.content.ContentValues
import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import java.io.File
import java.io.FileOutputStream
import com.aperture.app.data.extension.NativeExtensionManager
import com.aperture.app.data.logging.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

data class TvPairedSession(
    val host: String,
    val port: Int,
    val token: String,
    val deviceName: String,
    val installedCountOnTv: Int = 0,
)

data class TvPushProgress(
    val phaseLabel: String,
    val current: Int = 0,
    val total: Int = 0,
) {
    val fraction: Float
        get() = if (total > 0) (current.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
}

data class TvPushSummary(
    val deviceName: String,
    val totalAddons: Int,
    val standardInstalled: Int,
    val nativeStaged: Int,
    val reposSent: Int,
    val failedAddons: List<String> = emptyList(),
)

data class TvStatusSnapshot(
    val phase: String = "",
    val installedCount: Int = 0,
    val repoCount: Int = 0,
    val logTransferSeq: Long = 0L,
    val logTransferFileName: String = "",
    val logBytes: Long = 0L,
)

data class TvDownloadedLogFile(
    val fileName: String,
    val savedLocation: String,
    val sizeBytes: Long,
)

/**
 * Local Wi-Fi sender client allowing phones/tablets to discover a TV running [TvAddonTransferServer]
 * using its 6-digit pairing code and push all installed addons (including cached JS scripts,
 * repositories, preferences, and native `.cs3` archives).
 *
 * Uses raw private-LAN IPv4 sockets (matching `DlnaCastManager`) so `android:usesCleartextTraffic="false"`
 * remains enabled globally with zero public HTTP exposure.
 */
@Singleton
class TvAddonTransferClient @Inject constructor(
    @ApplicationContext private val context: Context,
    private val addonRepository: AddonRepository,
    private val nativeExtensionManager: NativeExtensionManager,
    private val appLogger: AppLogger,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private data class LanHttpReply(
        val statusCode: Int,
        val body: String,
    )

    suspend fun findAndVerifyTv(
        rawCode: String,
        manualAddress: String = "",
        onProgress: (TvPushProgress) -> Unit = {},
    ): Result<TvPairedSession> = withContext(Dispatchers.IO) {
        val code = TvTransferSecurity.normalizePairingCode(rawCode)
        if (code.length != 6) {
            return@withContext Result.failure(IllegalArgumentException("Enter the 6-digit code shown on your TV."))
        }

        // 1) Optional direct manual address override (for networks with strict AP isolation)
        if (manualAddress.isNotBlank()) {
            val parsed = TvTransferSecurity.parseManualTvAddress(manualAddress)
                ?: return@withContext Result.failure(
                    IllegalArgumentException("Enter a local Wi-Fi IP address like 192.168.1.45:47831."),
                )
            onProgress(TvPushProgress("Connecting to ${parsed.first}:${parsed.second}…"))
            return@withContext verifyTarget(parsed.first, parsed.second, code)
        }

        onProgress(TvPushProgress("Looking for your TV on Wi-Fi…"))

        // 2) Fast UDP broadcast discovery (~10-600ms on most home routers)
        val udpCandidate = discoverViaUdp(code)
        if (udpCandidate != null) {
            onProgress(TvPushProgress("Found ${udpCandidate.deviceName}. Linking…"))
            val verified = verifyTarget(udpCandidate.host, udpCandidate.port, code)
            if (verified.isSuccess) return@withContext verified
        }

        // 3) Parallel /24 LAN subnet scan fallback (handles routers that drop UDP broadcasts)
        val localIp = findLocalWifiIpv4()
            ?: return@withContext Result.failure(
                IllegalStateException("Connect your phone to the same Wi-Fi network as your TV."),
            )
        onProgress(TvPushProgress("Scanning local Wi-Fi for code ${TvTransferSecurity.formatPairingCode(code)}…"))
        val scanned = scanSubnetForCode(localIp, code)
        if (scanned != null) {
            return@withContext Result.success(scanned)
        }

        Result.failure(
            IllegalStateException(
                "Could not find a TV with code ${TvTransferSecurity.formatPairingCode(code)} on your Wi-Fi. " +
                    "Keep Link to TV open on your TV, verify both devices are on the same Wi-Fi, or enter the TV address manually.",
            ),
        )
    }

    suspend fun sendAllAddonsToTv(
        session: TvPairedSession,
        onProgress: (TvPushProgress) -> Unit = {},
    ): Result<TvPushSummary> = withContext(Dispatchers.IO) {
        val addons = addonRepository.addons.first()
        val repos = addonRepository.repositories.first()
        if (addons.isEmpty() && repos.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("You don't have any addons installed on this device yet."))
        }

        var reposSent = 0
        if (repos.isNotEmpty()) {
            onProgress(TvPushProgress("Sending ${repos.size} repository(ies)…", 0, addons.size.coerceAtLeast(1)))
            val reposPayload = json.encodeToString(repos)
            val reposReply = rawLanHttpRequest(
                host = session.host,
                port = session.port,
                method = "POST",
                path = "/api/transfer/repos",
                token = session.token,
                body = reposPayload,
                timeoutMs = 15_000,
            )
            if (reposReply != null && reposReply.statusCode in 200..299) {
                reposSent = runCatching {
                    json.parseToJsonElement(reposReply.body).jsonObject["imported"]?.jsonPrimitive?.intOrNull
                }.getOrNull() ?: repos.size
            }
        }

        var standardInstalled = 0
        var nativeStaged = 0
        val failed = mutableListOf<String>()
        val total = addons.size

        addons.forEachIndexed { index, addon ->
            val displayName = AddonHubConfig.displayNameFor(addon.manifest)
            onProgress(TvPushProgress("Sending $displayName…", index, total.coerceAtLeast(1)))

            val inlineScripts = LinkedHashMap<String, String>()
            for (prov in addon.manifest.providers) {
                val cached = addonRepository.readCachedScript(addon.manifest.id, prov.id)
                if (!cached.isNullOrBlank()) {
                    inlineScripts[prov.id] = cached
                }
            }
            val extractorScripts = LinkedHashMap<String, String>()
            for (ext in addon.manifest.extractors) {
                val cached = addonRepository.readCachedExtractorScript(addon.manifest.id, ext.id)
                if (!cached.isNullOrBlank()) {
                    extractorScripts[ext.id] = cached
                }
            }

            val nativeRecords = nativeExtensionManager.getInstalledForAddon(addon.manifest.id)
            val nativePackagesJson = buildJsonArray {
                for (rec in nativeRecords) {
                    val bytes = nativeExtensionManager.readVerifiedPackageBytes(rec).getOrNull() ?: continue
                    val ext = rec.ecosystem.fileExtensions.firstOrNull() ?: "cs3"
                    add(
                        buildJsonObject {
                            put("providerId", rec.providerId)
                            put("sha256", rec.sha256)
                            put("fileName", "${rec.extensionId}.$ext")
                            put("base64Bytes", Base64.encodeToString(bytes, Base64.NO_WRAP))
                        },
                    )
                }
            }

            val body = buildJsonObject {
                put("index", index)
                put("total", total)
                put("addon", json.parseToJsonElement(json.encodeToString(addon)))
                put(
                    "inlineScripts",
                    buildJsonObject {
                        inlineScripts.forEach { (k, v) -> put(k, v) }
                    },
                )
                put(
                    "extractorScripts",
                    buildJsonObject {
                        extractorScripts.forEach { (k, v) -> put(k, v) }
                    },
                )
                if (nativePackagesJson.isNotEmpty()) {
                    put("nativePackages", nativePackagesJson)
                }
            }.toString()

            val reply = rawLanHttpRequest(
                host = session.host,
                port = session.port,
                method = "POST",
                path = "/api/transfer/addon",
                token = session.token,
                body = body,
                timeoutMs = if (nativePackagesJson.isNotEmpty()) 40_000 else 15_000,
            )

            if (reply != null && reply.statusCode in 200..299) {
                val mode = runCatching {
                    json.parseToJsonElement(reply.body).jsonObject["mode"]?.jsonPrimitive?.content
                }.getOrNull()
                if (mode == "native_staged") {
                    nativeStaged++
                } else {
                    standardInstalled++
                }
            } else {
                failed.add(displayName)
                appLogger.w(TAG, "Failed sending '$displayName' to TV: status=${reply?.statusCode}")
            }
        }

        val completeBody = buildJsonObject {
            put("totalSent", standardInstalled + nativeStaged)
            put("standardCount", standardInstalled)
            put("nativeCount", nativeStaged)
            put("repoCount", reposSent)
        }.toString()
        rawLanHttpRequest(
            host = session.host,
            port = session.port,
            method = "POST",
            path = "/api/transfer/complete",
            token = session.token,
            body = completeBody,
            timeoutMs = 8_000,
        )

        onProgress(TvPushProgress("Done", total, total.coerceAtLeast(1)))
        Result.success(
            TvPushSummary(
                deviceName = session.deviceName,
                totalAddons = total,
                standardInstalled = standardInstalled,
                nativeStaged = nativeStaged,
                reposSent = reposSent,
                failedAddons = failed,
            ),
        )
    }

    private data class DiscoveredTv(val host: String, val port: Int, val deviceName: String)

    private fun discoverViaUdp(code: String): DiscoveredTv? {
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = runCatching {
            wifiManager?.createMulticastLock("aperture_tv_link")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()

        return try {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                socket.soTimeout = 350
                val payload = "${TvTransferSecurity.DISCOVERY_PREFIX}$code".toByteArray(StandardCharsets.UTF_8)
                val targets = buildSet {
                    add(InetAddress.getByName("255.255.255.255"))
                    findLocalWifiIpv4()?.address?.let { raw ->
                        val bcast = raw.copyOf()
                        bcast[3] = 255.toByte()
                        runCatching { add(InetAddress.getByAddress(bcast)) }
                    }
                }
                for (target in targets) {
                    runCatching {
                        socket.send(DatagramPacket(payload, payload.size, target, TvTransferSecurity.DISCOVERY_PORT))
                    }
                }

                val deadline = System.currentTimeMillis() + 750L
                val buf = ByteArray(1024)
                while (System.currentTimeMillis() < deadline) {
                    val packet = DatagramPacket(buf, buf.size)
                    try {
                        socket.receive(packet)
                        val text = String(packet.data, 0, packet.length, StandardCharsets.UTF_8)
                        val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: continue
                        val host = obj["host"]?.jsonPrimitive?.content.orEmpty()
                            .ifBlank { packet.address.hostAddress.orEmpty() }
                        val port = obj["port"]?.jsonPrimitive?.intOrNull ?: continue
                        val name = obj["deviceName"]?.jsonPrimitive?.content.orEmpty().ifBlank { "Aperture TV" }
                        if (isPrivateIpv4(host) && port in 1024..65535) {
                            return DiscoveredTv(host, port, name)
                        }
                    } catch (_: SocketTimeoutException) {
                        // Retry until deadline
                    }
                }
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { if (lock?.isHeld == true) lock.release() }
        }
    }

    private suspend fun scanSubnetForCode(localIp: Inet4Address, code: String): TvPairedSession? = coroutineScope {
        val raw = localIp.address
        val prefix = "${raw[0].toInt() and 0xFF}.${raw[1].toInt() and 0xFF}.${raw[2].toInt() and 0xFF}"
        val selfOctet = raw[3].toInt() and 0xFF
        val found = AtomicBoolean(false)
        val semaphore = Semaphore(64)
        val ports = listOf(
            TvTransferSecurity.DEFAULT_PAIR_PORT,
            TvTransferSecurity.DEFAULT_PAIR_PORT + 1,
            TvTransferSecurity.DEFAULT_PAIR_PORT + 2,
        )

        val tasks = (1..254).filter { it != selfOctet }.map { octet ->
            async(Dispatchers.IO) {
                if (found.get()) return@async null
                semaphore.withPermit {
                    if (found.get()) return@withPermit null
                    val host = "$prefix.$octet"
                    for (port in ports) {
                        if (found.get()) return@withPermit null
                        val reply = rawLanHttpRequest(
                            host = host,
                            port = port,
                            method = "GET",
                            path = "/api/pair/verify?code=$code",
                            token = "",
                            body = null,
                            connectTimeoutMs = 300,
                            timeoutMs = 700,
                        )
                        if (reply != null && reply.statusCode == 200) {
                            val parsed = parseVerifySession(host, port, reply.body)
                            if (parsed != null && found.compareAndSet(false, true)) {
                                return@withPermit parsed
                            }
                        }
                    }
                    null
                }
            }
        }
        tasks.awaitAll().firstOrNull { it != null }
    }

    private fun verifyTarget(host: String, port: Int, code: String): Result<TvPairedSession> {
        val reply = rawLanHttpRequest(
            host = host,
            port = port,
            method = "GET",
            path = "/api/pair/verify?code=$code",
            token = "",
            body = null,
            connectTimeoutMs = 1500,
            timeoutMs = 3500,
        ) ?: return Result.failure(IllegalStateException("Could not reach TV at $host:$port."))

        return when (reply.statusCode) {
            200 -> parseVerifySession(host, port, reply.body)?.let { Result.success(it) }
                ?: Result.failure(IllegalStateException("Unexpected response from TV."))
            429 -> Result.failure(IllegalStateException("Too many wrong attempts. Tap New Code on your TV."))
            403 -> Result.failure(IllegalStateException("Pairing code does not match the TV."))
            else -> Result.failure(IllegalStateException("TV returned HTTP ${reply.statusCode}."))
        }
    }

    private fun parseVerifySession(host: String, port: Int, body: String): TvPairedSession? {
        val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val token = obj["token"]?.jsonPrimitive?.content.orEmpty()
        if (token.isBlank()) return null
        val name = obj["deviceName"]?.jsonPrimitive?.content.orEmpty().ifBlank { "Aperture TV" }
        val count = obj["installedCount"]?.jsonPrimitive?.intOrNull ?: 0
        return TvPairedSession(
            host = host,
            port = port,
            token = token,
            deviceName = name,
            installedCountOnTv = count,
        )
    }

    suspend fun fetchStatus(session: TvPairedSession): Result<TvStatusSnapshot> = withContext(Dispatchers.IO) {
        val reply = rawLanHttpRequest(
            host = session.host,
            port = session.port,
            method = "GET",
            path = "/api/status",
            token = session.token,
            body = null,
            connectTimeoutMs = 1500,
            timeoutMs = 3500,
        ) ?: return@withContext Result.failure(IllegalStateException("TV connection lost."))
        if (reply.statusCode !in 200..299) {
            return@withContext Result.failure(IllegalStateException("TV returned HTTP ${reply.statusCode}."))
        }
        val obj = runCatching { json.parseToJsonElement(reply.body).jsonObject }.getOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Invalid status reply from TV."))
        Result.success(
            TvStatusSnapshot(
                phase = obj["phase"]?.jsonPrimitive?.content.orEmpty(),
                installedCount = obj["installedCount"]?.jsonPrimitive?.intOrNull ?: 0,
                repoCount = obj["repoCount"]?.jsonPrimitive?.intOrNull ?: 0,
                logTransferSeq = obj["logTransferSeq"]?.jsonPrimitive?.longOrNull ?: 0L,
                logTransferFileName = obj["logTransferFileName"]?.jsonPrimitive?.content.orEmpty(),
                logBytes = obj["logBytes"]?.jsonPrimitive?.longOrNull ?: 0L,
            ),
        )
    }

    suspend fun downloadLogsFromTv(
        session: TvPairedSession,
        onProgress: (TvPushProgress) -> Unit = {},
    ): Result<TvDownloadedLogFile> = withContext(Dispatchers.IO) {
        onProgress(TvPushProgress("Downloading logs from ${session.deviceName}…"))
        val reply = rawLanHttpBytesRequest(
            host = session.host,
            port = session.port,
            method = "GET",
            path = "/api/logs/download",
            token = session.token,
            connectTimeoutMs = 2500,
            timeoutMs = 30_000,
        ) ?: return@withContext Result.failure(IllegalStateException("Could not download logs from TV."))
        if (reply.statusCode !in 200..299) {
            return@withContext Result.failure(IllegalStateException("TV returned HTTP ${reply.statusCode} while sending logs."))
        }
        val ts = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(java.util.Date())
        val safeName = reply.suggestedFileName
            .ifBlank { "aperture_tv_logs_$ts.txt" }
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
        saveLogBytesToDownloads(safeName, reply.bytes).onSuccess {
            appLogger.i(TAG, "Downloaded TV logs '$safeName' (${reply.bytes.size} bytes)")
        }
    }

    private fun saveLogBytesToDownloads(fileName: String, bytes: ByteArray): Result<TvDownloadedLogFile> = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Aperture")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create file in Downloads.")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: error("Could not write log file.")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
            TvDownloadedLogFile(
                fileName = fileName,
                savedLocation = "Downloads/Aperture/$fileName",
                sizeBytes = bytes.size.toLong(),
            )
        } else {
            val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            val dir = File(baseDir, "Aperture").apply { mkdirs() }
            val outFile = File(dir, fileName)
            FileOutputStream(outFile).use { it.write(bytes) }
            TvDownloadedLogFile(
                fileName = fileName,
                savedLocation = outFile.absolutePath,
                sizeBytes = bytes.size.toLong(),
            )
        }
    }

    private data class LanBytesReply(
        val statusCode: Int,
        val suggestedFileName: String,
        val bytes: ByteArray,
    )

    private fun rawLanHttpBytesRequest(
        host: String,
        port: Int,
        method: String,
        path: String,
        token: String,
        connectTimeoutMs: Int = 2500,
        timeoutMs: Int = 30_000,
    ): LanBytesReply? {
        if (!isPrivateIpv4(host) || port !in 1..65535) return null
        return runCatching {
            Socket().use { socket ->
                runCatching {
                    socket.tcpNoDelay = true
                    socket.receiveBufferSize = 64 * 1024
                }
                socket.connect(InetSocketAddress(host, port), connectTimeoutMs)
                socket.soTimeout = timeoutMs
                val header = buildString {
                    append("$method $path HTTP/1.1\r\n")
                    append("Host: $host:$port\r\n")
                    append("Accept-Encoding: gzip\r\n")
                    if (token.isNotBlank()) {
                        append("X-Session-Token: $token\r\n")
                    }
                    append("Connection: close\r\n\r\n")
                }
                val out = java.io.BufferedOutputStream(socket.getOutputStream(), 16 * 1024)
                out.write(header.toByteArray(StandardCharsets.ISO_8859_1))
                out.flush()

                val input = java.io.BufferedInputStream(socket.getInputStream(), 32 * 1024)
                val rawOut = ByteArrayOutputStream()
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    rawOut.write(buf, 0, read)
                    if (rawOut.size() > 16 * 1024 * 1024) break
                }
                val allBytes = rawOut.toByteArray()
                val marker = "\r\n\r\n".toByteArray(StandardCharsets.ISO_8859_1)
                var sepIndex = -1
                for (i in 0..(allBytes.size - marker.size)) {
                    if (allBytes[i] == marker[0] && allBytes[i + 1] == marker[1] &&
                        allBytes[i + 2] == marker[2] && allBytes[i + 3] == marker[3]
                    ) {
                        sepIndex = i
                        break
                    }
                }
                if (sepIndex < 0) return@use null
                val headerStr = String(allBytes, 0, sepIndex, StandardCharsets.ISO_8859_1)
                val rawBodyBytes = allBytes.copyOfRange(sepIndex + 4, allBytes.size)
                val statusLine = headerStr.lineSequence().firstOrNull().orEmpty()
                val statusCode = statusLine.split(' ').getOrNull(1)?.toIntOrNull() ?: return@use null
                val isGzip = headerStr.lineSequence().any {
                    it.startsWith("Content-Encoding:", ignoreCase = true) &&
                        it.contains("gzip", ignoreCase = true)
                }
                val bodyBytes = if (isGzip && rawBodyBytes.isNotEmpty()) {
                    java.util.zip.GZIPInputStream(java.io.ByteArrayInputStream(rawBodyBytes)).use { gzIn ->
                        val decOut = ByteArrayOutputStream()
                        val decBuf = ByteArray(16 * 1024)
                        var total = 0
                        val maxUncompressed = 16 * 1024 * 1024
                        while (total < maxUncompressed) {
                            val n = gzIn.read(decBuf, 0, minOf(decBuf.size, maxUncompressed - total))
                            if (n <= 0) break
                            decOut.write(decBuf, 0, n)
                            total += n
                        }
                        decOut.toByteArray()
                    }
                } else {
                    rawBodyBytes
                }
                val fileNameHeader = headerStr.lineSequence()
                    .firstOrNull { it.startsWith("X-Aperture-Log-Filename:", ignoreCase = true) }
                    ?.substringAfter(':')
                    ?.trim()
                    .orEmpty()
                LanBytesReply(statusCode = statusCode, suggestedFileName = fileNameHeader, bytes = bodyBytes)
            }
        }.getOrNull()
    }

    private fun rawLanHttpRequest(
        host: String,
        port: Int,
        method: String,
        path: String,
        token: String,
        body: String?,
        connectTimeoutMs: Int = 2500,
        timeoutMs: Int = 10_000,
    ): LanHttpReply? {
        if (!isPrivateIpv4(host) || port !in 1..65535) return null
        return runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), connectTimeoutMs)
                socket.soTimeout = timeoutMs
                val bodyBytes = body?.toByteArray(StandardCharsets.UTF_8) ?: ByteArray(0)
                val header = buildString {
                    append("$method $path HTTP/1.1\r\n")
                    append("Host: $host:$port\r\n")
                    if (token.isNotBlank()) {
                        append("X-Session-Token: $token\r\n")
                    }
                    if (body != null) {
                        append("Content-Type: application/json; charset=utf-8\r\n")
                        append("Content-Length: ${bodyBytes.size}\r\n")
                    }
                    append("Connection: close\r\n\r\n")
                }
                val out = socket.getOutputStream()
                out.write(header.toByteArray(StandardCharsets.ISO_8859_1))
                if (bodyBytes.isNotEmpty()) out.write(bodyBytes)
                out.flush()

                val input = socket.getInputStream()
                val rawOut = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    rawOut.write(buf, 0, read)
                    if (rawOut.size() > 2 * 1024 * 1024) break
                }
                val rawStr = rawOut.toString(StandardCharsets.UTF_8.name())
                val sep = rawStr.indexOf("\r\n\r\n")
                val headerPart = if (sep >= 0) rawStr.substring(0, sep) else rawStr
                val bodyPart = if (sep >= 0) rawStr.substring(sep + 4) else ""
                val statusLine = headerPart.lineSequence().firstOrNull().orEmpty()
                val statusCode = statusLine.split(' ').getOrNull(1)?.toIntOrNull() ?: return@use null
                LanHttpReply(statusCode = statusCode, body = bodyPart)
            }
        }.getOrNull()
    }

    private fun isPrivateIpv4(host: String): Boolean {
        val addr = runCatching { InetAddress.getByName(host) }.getOrNull() as? Inet4Address ?: return false
        return addr.isSiteLocalAddress && !addr.isLoopbackAddress
    }

    private fun findLocalWifiIpv4(): Inet4Address? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val candidates = mutableListOf<Pair<Int, Inet4Address>>()
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                val name = iface.name.orEmpty().lowercase(Locale.ROOT)
                if (name.startsWith("rmnet") || name.startsWith("ccmni") || name.startsWith("tun") ||
                    name.startsWith("ppp") || name.startsWith("dummy") || name.startsWith("lo")
                ) {
                    continue
                }
                val priority = when {
                    name.startsWith("wlan") || name.startsWith("ap") -> 0
                    name.startsWith("eth") -> 1
                    else -> 2
                }
                for (addr in iface.inetAddresses.toList()) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        candidates.add(priority to addr)
                    }
                }
            }
            candidates.minByOrNull { it.first }?.second
        }.getOrNull()
    }

    companion object {
        private const val TAG = "TvAddonTransferClient"
    }
}
