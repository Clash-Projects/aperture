package com.aperture.app.data.addon

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.util.Base64
import com.aperture.app.data.extension.NativeExtensionManager
import com.aperture.app.data.extension.NativeExtensionPackageInspection
import com.aperture.app.data.extension.NativeExtensionSecurityGuard
import com.aperture.app.data.logging.AppLogger
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

enum class TvTransferPhase {
    STOPPED,
    WAITING,
    CONNECTED,
    PREVIEWING,
    INSTALLING,
    INSTALLED,
    ERROR,
}

data class TvTransferInstalledItem(
    val addonId: String,
    val name: String,
    val providerCount: Int,
    val language: String,
    val enabled: Boolean,
    val timestampMs: Long,
    val isNativePackage: Boolean = false,
)

data class TvTransferPendingNativeItem(
    val addonId: String,
    val name: String,
    val version: String,
    val providerCount: Int,
    val sha256Short: String,
    val trustBadge: String,
    val warnings: List<String> = emptyList(),
)

data class TvTransferState(
    val phase: TvTransferPhase = TvTransferPhase.STOPPED,
    val serverUrl: String = "",
    val shortHostLabel: String = "",
    val pairingCode: String = "",
    val formattedCode: String = "",
    val statusDetail: String = "",
    val errorMessage: String? = null,
    val connectedCount: Int = 0,
    val transferProgressText: String = "",
    val transferProgressFraction: Float = 0f,
    val installedItems: List<TvTransferInstalledItem> = emptyList(),
    val pendingNativeItems: List<TvTransferPendingNativeItem> = emptyList(),
    val isApprovingNative: Boolean = false,
    val logTransferSeq: Long = 0L,
    val logTransferFileName: String = "",
    val logTransferSentCount: Int = 0,
    val logTransferStatus: String = "",
)

/**
 * Pure validation & helper utilities for QR addon transfers (unit-testable without Android sockets).
 */
object TvTransferSecurity {
    private val BLOCKED_HOSTS = setOf(
        "localhost",
        "localhost.localdomain",
        "metadata.google.internal",
        "metadata.goog",
        "0.0.0.0",
    )

    fun generateSessionToken(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return buildString(bytes.size * 2) {
            bytes.forEach { b -> append("%02x".format(b)) }
        }
    }

    /** Generates a 6-digit numeric pairing code easy to read from a couch and type on a phone. */
    fun generatePairingCode(): String {
        val value = SecureRandom().nextInt(1_000_000)
        return "%06d".format(Locale.US, value)
    }

    fun normalizePairingCode(raw: String?): String =
        raw.orEmpty().filter { it.isDigit() }.take(6)

    fun formatPairingCode(code: String): String {
        val clean = normalizePairingCode(code)
        return if (clean.length > 3) "${clean.substring(0, 3)} ${clean.substring(3)}" else clean
    }

    fun codesMatch(expected: String, provided: String?): Boolean {
        val cleanExpected = normalizePairingCode(expected)
        val cleanProvided = normalizePairingCode(provided)
        if (cleanExpected.length != 6 || cleanProvided.length != 6) return false
        return MessageDigest.isEqual(
            cleanExpected.toByteArray(StandardCharsets.UTF_8),
            cleanProvided.toByteArray(StandardCharsets.UTF_8),
        )
    }

    /**
     * Parses a manual LAN TV address (e.g. `192.168.1.45` or `http://192.168.1.45:47831`).
     * Strictly accepts private site-local IPv4 addresses only.
     */
    fun parseManualTvAddress(raw: String, defaultPort: Int = DEFAULT_PAIR_PORT): Pair<String, Int>? {
        val trimmed = raw.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .substringBefore('/')
            .substringBefore('?')
            .trim()
        if (trimmed.isEmpty() || trimmed.contains('@') || trimmed.contains('[')) return null
        val parts = trimmed.split(':')
        if (parts.size > 2) return null
        val host = parts[0].trim()
        val port = if (parts.size == 2) {
            parts[1].trim().toIntOrNull()?.takeIf { it in 1024..65535 } ?: return null
        } else {
            defaultPort
        }
        val octets = host.split('.')
        if (octets.size != 4 || octets.any { it.toIntOrNull()?.let { n -> n in 0..255 } != true }) return null
        val addr = runCatching { InetAddress.getByName(host) }.getOrNull() as? Inet4Address ?: return null
        if (!addr.isSiteLocalAddress || addr.isLoopbackAddress) return null
        return host to port
    }

    const val DISCOVERY_PORT = 47830
    const val DEFAULT_PAIR_PORT = 47831
    const val DISCOVERY_PREFIX = "APERTURE_LINK_V1:"

    fun tokensMatch(expected: String, provided: String?): Boolean {
        if (expected.isBlank() || provided.isNullOrBlank()) return false
        return MessageDigest.isEqual(
            expected.toByteArray(StandardCharsets.UTF_8),
            provided.trim().toByteArray(StandardCharsets.UTF_8),
        )
    }

    fun isDisallowedIp(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress ||
            address.isLoopbackAddress ||
            address.isLinkLocalAddress ||
            address.isSiteLocalAddress ||
            address.isMulticastAddress
        ) {
            return true
        }
        if (address is Inet4Address) {
            val raw = address.address
            val b0 = raw[0].toInt() and 0xFF
            val b1 = raw[1].toInt() and 0xFF
            // Block 0.0.0.0/8, 100.64.0.0/10 (CGNAT), 169.254.0.0/16, 192.0.0.0/24, 240.0.0.0/4
            if (b0 == 0) return true
            if (b0 == 100 && b1 in 64..127) return true
            if (b0 == 169 && b1 == 254) return true
            if (b0 == 192 && b1 == 0) return true
            if (b0 >= 240) return true
        } else if (address is Inet6Address) {
            val raw = address.address
            val first = raw[0].toInt() and 0xFF
            // Block unique local fc00::/7
            if ((first and 0xFE) == 0xFC) return true
            // Block IPv4-mapped IPv6 addresses that map to disallowed IPv4 targets
            val isMapped = (0 until 10).all { raw[it].toInt() == 0 } &&
                (raw[10].toInt() and 0xFF) == 0xFF &&
                (raw[11].toInt() and 0xFF) == 0xFF
            if (isMapped) {
                val v4Bytes = raw.copyOfRange(12, 16)
                return isDisallowedIp(InetAddress.getByAddress(v4Bytes))
            }
        }
        return false
    }

    /**
     * Validates that a user-submitted URL uses HTTP, HTTPS, or stremio:// and targets a public host.
     * Blocks loopback, private LAN, link-local, metadata, and credentialed URLs.
     */
    fun validatePublicHttpUrl(
        rawUrl: String,
        resolveDns: Boolean = true,
    ): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.length > 2048) return null
        val normalized = if (trimmed.startsWith("stremio://", ignoreCase = true)) {
            "https://" + trimmed.substring("stremio://".length)
        } else {
            trimmed
        }
        val parsed = normalized.toHttpUrlOrNull() ?: return null
        if (parsed.scheme != "http" && parsed.scheme != "https") return null
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return null
        val host = parsed.host.lowercase(Locale.ROOT).trimEnd('.')
        if (host.isEmpty()) return null
        if (host in BLOCKED_HOSTS ||
            host.endsWith(".localhost") ||
            host.endsWith(".local") ||
            host.endsWith(".internal")
        ) {
            return null
        }
        if (AddonValidator.validateAddonEndpointUrl(parsed.toString()) == null) return null

        // Check numeric literal IPs even when resolveDns is false
        val strippedHost = host.removePrefix("[").removeSuffix("]")
        val looksLikeIp = strippedHost.contains(':') || strippedHost.all { it.isDigit() || it == '.' }
        if (looksLikeIp) {
            val addr = runCatching { InetAddress.getByName(strippedHost) }.getOrNull() ?: return null
            if (isDisallowedIp(addr)) return null
        } else if (resolveDns) {
            val resolved = runCatching { InetAddress.getAllByName(strippedHost) }.getOrNull()
                ?.takeIf { it.isNotEmpty() } ?: return null
            if (resolved.any { isDisallowedIp(it) }) return null
        }
        return parsed.toString()
    }

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        if (content.isBlank() || sizePx <= 0) return null
        return runCatching {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 2,
                EncodeHintType.CHARACTER_SET to "UTF-8",
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val width = matrix.width
            val height = matrix.height
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val rowOffset = y * width
                for (x in 0 until width) {
                    pixels[rowOffset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, width, 0, 0, width, height)
            }
        }.getOrNull()
    }
}

/**
 * Lightweight local Wi-Fi HTTP server enabling phones to scan a QR code on TV, paste repository
 * or addon URLs, pick specific providers & language options, and install straight onto the TV.
 */
@Singleton
class TvAddonTransferServer @Inject constructor(
    private val addonRepository: AddonRepository,
    private val nativeExtensionManager: NativeExtensionManager,
    private val appLogger: AppLogger,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val _state = MutableStateFlow(TvTransferState())
    val state: StateFlow<TvTransferState> = _state.asStateFlow()

    private data class StagedNativeTransfer(
        val addon: InstalledAddon,
        val packages: List<Pair<String, NativeExtensionPackageInspection>>,
    )

    @Volatile
    private var serverSocket: ServerSocket? = null
    @Volatile
    private var discoverySocket: DatagramSocket? = null
    @Volatile
    private var sessionToken: String = ""
    @Volatile
    private var pairingCode: String = ""
    @Volatile
    private var activeHost: String = ""
    @Volatile
    private var activePort: Int = 0
    private val failedPairAttempts = AtomicInteger(0)
    private val approvingNative = java.util.concurrent.atomic.AtomicBoolean(false)
    private val activeSockets = java.util.concurrent.ConcurrentHashMap.newKeySet<Socket>()
    private val pendingNativeTransfers = CopyOnWriteArrayList<StagedNativeTransfer>()
    private var scope: CoroutineScope? = null
    private var acceptJob: Job? = null
    private var discoveryJob: Job? = null

    fun start() {
        stop()
        val bindAddress = findLocalWifiIpv4()
        if (bindAddress == null) {
            _state.value = TvTransferState(
                phase = TvTransferPhase.ERROR,
                errorMessage = "Connect this device and your phone to the same Wi-Fi network, then try again.",
            )
            return
        }

        val token = TvTransferSecurity.generateSessionToken()
        val code = TvTransferSecurity.generatePairingCode()
        sessionToken = token
        pairingCode = code
        failedPairAttempts.set(0)
        pendingNativeTransfers.clear()
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = newScope

        try {
            val socket = bindPreferredPort(bindAddress)
            serverSocket = socket
            val host = bindAddress.hostAddress ?: bindAddress.toString()
            val port = socket.localPort
            activeHost = host
            activePort = port
            val fullUrl = "http://$host:$port/?token=$token&code=$code"
            val shortLabel = "$host:$port"
            _state.value = TvTransferState(
                phase = TvTransferPhase.WAITING,
                serverUrl = fullUrl,
                shortHostLabel = shortLabel,
                pairingCode = code,
                formattedCode = TvTransferSecurity.formatPairingCode(code),
                statusDetail = "Enter this code on your phone or scan the QR",
            )
            appLogger.i(TAG, "TV Link server started at $shortLabel")

            acceptJob = newScope.launch {
                while (isActive && !socket.isClosed) {
                    val client = try {
                        socket.accept()
                    } catch (e: SocketException) {
                        break
                    } catch (e: Exception) {
                        break
                    }
                    newScope.launch {
                        activeSockets.add(client)
                        handleClient(client)
                    }
                }
            }

            startUdpDiscovery(newScope, host, port)
        } catch (e: Exception) {
            appLogger.w(TAG, "Failed starting TV Link server: ${e.javaClass.simpleName}")
            stop()
            _state.value = TvTransferState(
                phase = TvTransferPhase.ERROR,
                errorMessage = "Could not open a local Wi-Fi transfer port. Please try again.",
            )
        }
    }

    private fun bindPreferredPort(bindAddress: InetAddress): ServerSocket {
        for (port in TvTransferSecurity.DEFAULT_PAIR_PORT..(TvTransferSecurity.DEFAULT_PAIR_PORT + 9)) {
            try {
                return ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(bindAddress, port), 16)
                }
            } catch (_: Exception) {
                // Try next port
            }
        }
        return ServerSocket(0, 16, bindAddress)
    }

    private fun startUdpDiscovery(targetScope: CoroutineScope, host: String, port: Int) {
        discoveryJob = targetScope.launch {
            val udp = try {
                DatagramSocket(null).apply {
                    reuseAddress = true
                    soTimeout = 1000
                    bind(InetSocketAddress(TvTransferSecurity.DISCOVERY_PORT))
                }
            } catch (_: Exception) {
                return@launch
            }
            discoverySocket = udp
            val buf = ByteArray(512)
            try {
                while (isActive && !udp.isClosed) {
                    val packet = DatagramPacket(buf, buf.size)
                    try {
                        udp.receive(packet)
                    } catch (_: SocketTimeoutException) {
                        continue
                    } catch (_: SocketException) {
                        break
                    }
                    val msg = String(packet.data, 0, packet.length, StandardCharsets.UTF_8).trim()
                    if (!msg.startsWith(TvTransferSecurity.DISCOVERY_PREFIX)) continue
                    if (failedPairAttempts.get() >= MAX_PAIR_ATTEMPTS) continue
                    val requestedCode = msg.removePrefix(TvTransferSecurity.DISCOVERY_PREFIX)
                    if (TvTransferSecurity.codesMatch(pairingCode, requestedCode)) {
                        val replyJson = buildJsonObject {
                            put("protocol", 2)
                            put("host", host)
                            put("port", port)
                            put("deviceName", deviceDisplayName())
                        }.toString().toByteArray(StandardCharsets.UTF_8)
                        val reply = DatagramPacket(replyJson, replyJson.size, packet.address, packet.port)
                        runCatching { udp.send(reply) }
                    }
                }
            } finally {
                runCatching { udp.close() }
                if (discoverySocket === udp) discoverySocket = null
            }
        }
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        discoveryJob?.cancel()
        discoveryJob = null
        runCatching { discoverySocket?.close() }
        discoverySocket = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        activeSockets.forEach { runCatching { it.close() } }
        activeSockets.clear()
        scope?.cancel()
        scope = null
        sessionToken = ""
        pairingCode = ""
        activeHost = ""
        activePort = 0
        failedPairAttempts.set(0)
        approvingNative.set(false)
        pendingNativeTransfers.clear()
        _state.value = TvTransferState(phase = TvTransferPhase.STOPPED)
    }

    /**
     * Flags the latest diagnostics log bundle for download by the paired mobile device.
     * The mobile app automatically downloads it as soon as it sees the updated sequence number.
     */
    fun triggerSendLogsToMobile() {
        val ts = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(java.util.Date())
        val fileName = "aperture_tv_logs_$ts.txt"
        _state.update { current ->
            if (current.phase == TvTransferPhase.STOPPED || current.phase == TvTransferPhase.ERROR) {
                current
            } else {
                current.copy(
                    logTransferSeq = current.logTransferSeq + 1L,
                    logTransferFileName = fileName,
                    logTransferStatus = if (current.connectedCount > 0) {
                        "Sending $fileName to paired mobile…"
                    } else {
                        "Ready — pair your mobile with the code above to download $fileName"
                    },
                )
            }
        }
    }

    /**
     * Installs all pending native (.cs3) extensions received from the linked phone
     * after the TV user explicitly presses "Install on TV".
     */
    fun approvePendingNativeTransfers() {
        val currentScope = scope ?: return
        if (!approvingNative.compareAndSet(false, true)) return
        val staged = pendingNativeTransfers.toList()
        if (staged.isEmpty()) {
            approvingNative.set(false)
            return
        }
        _state.update {
            it.copy(
                isApprovingNative = true,
                phase = TvTransferPhase.INSTALLING,
                statusDetail = "Installing ${staged.size} extension package(s) on TV...",
            )
        }
        currentScope.launch {
            try {
            var installedCount = 0
            val addedItems = mutableListOf<TvTransferInstalledItem>()
            for (item in staged) {
                var pkgInstalled = false
                for ((providerId, inspection) in item.packages) {
                    val res = nativeExtensionManager.installConsentedPackage(
                        addonId = item.addon.manifest.id,
                        providerId = providerId,
                        inspection = inspection,
                        consentedSha256 = inspection.securityReport.sha256,
                    )
                    if (res.isSuccess) pkgInstalled = true
                }
                if (pkgInstalled) {
                    addonRepository.importTransferredNativeAddon(item.addon).onSuccess { saved ->
                        installedCount++
                        addedItems.add(
                            TvTransferInstalledItem(
                                addonId = saved.manifest.id,
                                name = AddonHubConfig.displayNameFor(saved.manifest),
                                providerCount = saved.manifest.resolvedProviders.size,
                                language = saved.preferredLanguage,
                                enabled = saved.isEnabled,
                                timestampMs = System.currentTimeMillis(),
                                isNativePackage = true,
                            ),
                        )
                    }
                }
            }
            val approvedIds = staged.map { it.addon.manifest.id }.toSet()
            pendingNativeTransfers.removeAll { it.addon.manifest.id in approvedIds }
            val remainingPending = pendingNativeTransfers.map { item ->
                val firstInsp = item.packages.firstOrNull()?.second
                TvTransferPendingNativeItem(
                    addonId = item.addon.manifest.id,
                    name = AddonHubConfig.displayNameFor(item.addon.manifest),
                    version = item.addon.manifest.version,
                    providerCount = item.packages.size,
                    sha256Short = firstInsp?.securityReport?.sha256?.take(12).orEmpty(),
                    trustBadge = firstInsp?.securityReport?.trustLevel?.badgeText.orEmpty(),
                    warnings = firstInsp?.securityReport?.warnings?.take(2).orEmpty(),
                )
            }
            _state.update { cur ->
                val nextPhase = when {
                    remainingPending.isNotEmpty() -> if (cur.connectedCount > 0) TvTransferPhase.CONNECTED else TvTransferPhase.WAITING
                    installedCount > 0 || cur.installedItems.isNotEmpty() -> TvTransferPhase.INSTALLED
                    cur.connectedCount > 0 -> TvTransferPhase.CONNECTED
                    else -> TvTransferPhase.ERROR
                }
                cur.copy(
                    phase = nextPhase,
                    isApprovingNative = false,
                    pendingNativeItems = remainingPending,
                    installedItems = (cur.installedItems + addedItems).takeLast(30),
                    statusDetail = if (installedCount > 0) {
                        "Installed $installedCount extension package(s) on TV"
                    } else {
                        "No extension packages could be installed"
                    },
                )
            }
            } finally {
                approvingNative.set(false)
            }
        }
    }

    fun skipPendingNativeTransfers() {
        pendingNativeTransfers.clear()
        _state.update { cur ->
            cur.copy(
                pendingNativeItems = emptyList(),
                isApprovingNative = false,
                phase = if (cur.installedItems.isNotEmpty()) TvTransferPhase.INSTALLED else TvTransferPhase.CONNECTED,
                statusDetail = "Skipped incoming extension package(s)",
            )
        }
    }

    private fun deviceDisplayName(): String {
        val model = runCatching { Build.MODEL.orEmpty().trim() }.getOrDefault("")
        val brand = runCatching { Build.MANUFACTURER.orEmpty().trim() }.getOrDefault("")
        return when {
            model.isNotBlank() && brand.isNotBlank() && !model.startsWith(brand, ignoreCase = true) -> "$brand $model"
            model.isNotBlank() -> model
            else -> "Aperture TV"
        }
    }

    private suspend fun handleClient(socket: Socket) {
        try {
            socket.soTimeout = SOCKET_TIMEOUT_MS
            runCatching {
                socket.tcpNoDelay = true
                socket.sendBufferSize = 64 * 1024
                socket.receiveBufferSize = 64 * 1024
            }
            val input = BufferedInputStream(socket.getInputStream(), 32 * 1024)
            val output = java.io.BufferedOutputStream(socket.getOutputStream(), 32 * 1024)
            val req = readHttpRequest(input, expectedToken = sessionToken) ?: run {
                writeResponse(output, 400, "Bad Request", "application/json; charset=utf-8", """{"error":"Malformed request"}""")
                return
            }

            if (req.unauthorized) {
                writeResponse(
                    output,
                    403,
                    "Forbidden",
                    "application/json; charset=utf-8",
                    """{"error":"Invalid or expired QR session. Rescan the code on your TV."}""",
                )
                return
            }

            if (req.unsupportedEncoding) {
                writeResponse(output, 501, "Not Implemented", "application/json; charset=utf-8", """{"error":"Unsupported Transfer-Encoding"}""")
                return
            }

            if (req.tooLarge) {
                writeResponse(output, 413, "Payload Too Large", "application/json; charset=utf-8", """{"error":"Request exceeds size limit"}""")
                return
            }

            val path = req.path

            // Code verification endpoint for mobile "Link to TV" (rate-limited, constant-time)
            if (req.method == "GET" && path == "/api/pair/verify") {
                if (failedPairAttempts.get() >= MAX_PAIR_ATTEMPTS) {
                    writeResponse(
                        output,
                        429,
                        "Too Many Requests",
                        "application/json; charset=utf-8",
                        """{"error":"Too many wrong attempts. Press New Code on your TV."}""",
                    )
                    return
                }
                val providedCode = req.queryParams["code"]
                if (TvTransferSecurity.codesMatch(pairingCode, providedCode)) {
                    failedPairAttempts.set(0)
                    onPhoneConnected("Phone linked with code — ready to receive addons")
                    val installedCount = addonRepository.addons.first().size
                    val okPayload = buildJsonObject {
                        put("ok", true)
                        put("token", sessionToken)
                        put("host", activeHost)
                        put("port", activePort)
                        put("deviceName", deviceDisplayName())
                        put("installedCount", installedCount)
                    }.toString()
                    writeResponse(output, 200, "OK", "application/json; charset=utf-8", okPayload)
                } else {
                    failedPairAttempts.incrementAndGet()
                    writeResponse(
                        output,
                        403,
                        "Forbidden",
                        "application/json; charset=utf-8",
                        """{"error":"Wrong pairing code."}""",
                    )
                }
                return
            }

            val providedToken = req.headers["x-session-token"] ?: req.queryParams["token"]
            val expectedToken = sessionToken

            if (!TvTransferSecurity.tokensMatch(expectedToken, providedToken)) {
                writeResponse(
                    output,
                    403,
                    "Forbidden",
                    "application/json; charset=utf-8",
                    """{"error":"Invalid or expired QR session. Rescan the code on your TV."}""",
                )
                return
            }

            when {
                req.method == "GET" && (path == "/" || path == "/index.html") -> {
                    onPhoneConnected()
                    writeHtmlResponse(output, buildSenderHtml(expectedToken))
                }
                req.method == "GET" && path == "/api/status" -> {
                    val addonCount = addonRepository.addons.first().size
                    val repoCount = addonRepository.repositories.first().size
                    val cur = _state.value
                    val logBytes = runCatching { appLogger.getTotalLogBytes() }.getOrDefault(0L)
                    val payload = buildJsonObject {
                        put("phase", cur.phase.name)
                        put("installedCount", addonCount)
                        put("repoCount", repoCount)
                        put("logTransferSeq", cur.logTransferSeq)
                        put("logTransferFileName", cur.logTransferFileName)
                        put("logBytes", logBytes)
                        put(
                            "recentInstalls",
                            buildJsonArray {
                                cur.installedItems.takeLast(5).reversed().forEach { item ->
                                    add(
                                        buildJsonObject {
                                            put("name", item.name)
                                            put("providerCount", item.providerCount)
                                            put("language", item.language)
                                            put("enabled", item.enabled)
                                        },
                                    )
                                }
                            },
                        )
                    }.toString()
                    writeResponse(output, 200, "OK", "application/json; charset=utf-8", payload)
                }
                req.method == "GET" && path == "/api/logs/download" -> {
                    val acceptsGzip = req.headers["accept-encoding"]
                        ?.contains("gzip", ignoreCase = true) == true
                    handleDownloadLogs(output, acceptsGzip = acceptsGzip)
                }
                req.method == "POST" && path == "/api/preview" -> {
                    handlePreview(req.body, output)
                }
                req.method == "POST" && path == "/api/install" -> {
                    handleInstall(req.body, output)
                }
                req.method == "POST" && path == "/api/transfer/repos" -> {
                    handleTransferRepos(req.body, output)
                }
                req.method == "POST" && path == "/api/transfer/addon" -> {
                    handleTransferAddon(req.body, output)
                }
                req.method == "POST" && path == "/api/transfer/complete" -> {
                    handleTransferComplete(req.body, output)
                }
                else -> {
                    writeResponse(output, 404, "Not Found", "application/json; charset=utf-8", """{"error":"Not found"}""")
                }
            }
        } catch (_: Exception) {
            // Client disconnected or timed out — ignore cleanly
        } finally {
            activeSockets.remove(socket)
            runCatching { socket.close() }
        }
    }

    private fun handleDownloadLogs(output: OutputStream, acceptsGzip: Boolean = false) {
        val logFile = runCatching { appLogger.exportFullLogFile() }.getOrNull()
        val maxLogBytes = 8L * 1024L * 1024L
        val rawBytes = runCatching {
            if (logFile != null && logFile.exists() && logFile.length() > 0L) {
                val fileLen = logFile.length()
                if (fileLen <= maxLogBytes) {
                    logFile.readBytes()
                } else {
                    java.io.RandomAccessFile(logFile, "r").use { raf ->
                        val toRead = minOf(fileLen, maxLogBytes).toInt()
                        raf.seek(fileLen - toRead)
                        val tail = ByteArray(toRead)
                        raf.readFully(tail)
                        val notice = "--- Log truncated to latest 8 MB ---\n".toByteArray(StandardCharsets.UTF_8)
                        notice + tail
                    }
                }
            } else {
                "No logs recorded on TV yet.\n".toByteArray(StandardCharsets.UTF_8)
            }
        }.getOrElse {
            "Failed to read TV logs: ${it.message}\n".toByteArray(StandardCharsets.UTF_8)
        }
        val bodyBytes = if (acceptsGzip && rawBytes.size > 1024) {
            runCatching {
                val gzOut = ByteArrayOutputStream()
                java.util.zip.GZIPOutputStream(gzOut).use { it.write(rawBytes) }
                gzOut.toByteArray()
            }.getOrNull()
        } else {
            null
        }
        val sendGzip = bodyBytes != null
        val payloadBytes = bodyBytes ?: rawBytes
        val ts = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(java.util.Date())
        val safeFileName = _state.value.logTransferFileName
            .ifBlank { "aperture_tv_logs_$ts.txt" }
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: text/plain; charset=utf-8\r\n")
            if (sendGzip) {
                append("Content-Encoding: gzip\r\n")
            }
            append("Content-Disposition: attachment; filename=\"$safeFileName\"\r\n")
            append("X-Aperture-Log-Filename: $safeFileName\r\n")
            append("Content-Length: ${payloadBytes.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray(StandardCharsets.ISO_8859_1))
        output.write(payloadBytes)
        output.flush()
        _state.update { cur ->
            cur.copy(
                logTransferSentCount = cur.logTransferSentCount + 1,
                logTransferFileName = safeFileName,
                logTransferStatus = "Logs sent (${rawBytes.size / 1024} KB${if (sendGzip) ", compressed to ${payloadBytes.size / 1024} KB" else ""})",
            )
        }
    }

    private fun onPhoneConnected(message: String = "Phone connected — paste a repository or addon link") {
        val current = _state.value
        if (current.phase == TvTransferPhase.WAITING || current.phase == TvTransferPhase.ERROR) {
            _state.value = current.copy(
                phase = TvTransferPhase.CONNECTED,
                connectedCount = current.connectedCount + 1,
                statusDetail = message,
                errorMessage = null,
            )
        }
    }

    private suspend fun handleTransferRepos(body: String, output: OutputStream) {
        val repos = runCatching {
            json.decodeFromString<List<SavedAddonRepository>>(body)
        }.getOrNull()
        if (repos == null) {
            writeResponse(output, 400, "Bad Request", "application/json; charset=utf-8", """{"error":"Invalid repositories payload."}""")
            return
        }
        val imported = addonRepository.importTransferredRepositories(repos)
        val cur = _state.value
        _state.value = cur.copy(
            phase = TvTransferPhase.INSTALLING,
            statusDetail = "Synced $imported repository(ies) from phone",
            transferProgressText = "Syncing repositories ($imported)",
        )
        writeResponse(
            output,
            200,
            "OK",
            "application/json; charset=utf-8",
            buildJsonObject {
                put("ok", true)
                put("imported", imported)
            }.toString(),
        )
    }

    private suspend fun handleTransferAddon(body: String, output: OutputStream) {
        val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
        if (obj == null) {
            writeResponse(output, 400, "Bad Request", "application/json; charset=utf-8", """{"error":"Invalid addon transfer payload."}""")
            return
        }
        val addonEl = obj["addon"] ?: run {
            writeResponse(output, 400, "Bad Request", "application/json; charset=utf-8", """{"error":"Missing addon field."}""")
            return
        }
        val addon = runCatching { json.decodeFromString<InstalledAddon>(addonEl.toString()) }.getOrNull()
        if (addon == null) {
            writeResponse(output, 400, "Bad Request", "application/json; charset=utf-8", """{"error":"Could not decode addon metadata."}""")
            return
        }
        val index = obj["index"]?.jsonPrimitive?.intOrNull ?: 0
        val total = obj["total"]?.jsonPrimitive?.intOrNull ?: 1
        val displayName = AddonHubConfig.displayNameFor(addon.manifest)

        val inlineScripts = obj["inlineScripts"]?.let { el ->
            runCatching {
                el.jsonObject.mapValues { (_, v) -> v.jsonPrimitive.content }
            }.getOrDefault(emptyMap())
        }.orEmpty()
        val extractorScripts = obj["extractorScripts"]?.let { el ->
            runCatching {
                el.jsonObject.mapValues { (_, v) -> v.jsonPrimitive.content }
            }.getOrDefault(emptyMap())
        }.orEmpty()
        val nativeArray = obj["nativePackages"]?.let { el ->
            runCatching { el.jsonArray }.getOrNull()
        }

        val progressFraction = if (total > 0) ((index + 1).toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
        _state.value = _state.value.copy(
            phase = TvTransferPhase.INSTALLING,
            statusDetail = "Receiving ${index + 1} of $total: $displayName",
            transferProgressText = "${index + 1} / $total · $displayName",
            transferProgressFraction = progressFraction,
            errorMessage = null,
        )

        if (nativeArray != null && nativeArray.isNotEmpty()) {
            val inspectedPackages = mutableListOf<Pair<String, NativeExtensionPackageInspection>>()
            for (pkgEl in nativeArray) {
                val pkgObj = runCatching { pkgEl.jsonObject }.getOrNull() ?: continue
                val providerId = pkgObj["providerId"]?.jsonPrimitive?.content.orEmpty().ifBlank { addon.manifest.id }
                val expectedSha = pkgObj["sha256"]?.jsonPrimitive?.content.orEmpty()
                val fileName = pkgObj["fileName"]?.jsonPrimitive?.content.orEmpty().ifBlank { "plugin.cs3" }
                val base64Bytes = pkgObj["base64Bytes"]?.jsonPrimitive?.content.orEmpty()
                if (base64Bytes.isBlank()) continue
                val rawBytes = runCatching { Base64.decode(base64Bytes, Base64.DEFAULT) }.getOrNull() ?: continue
                val actualSha = NativeExtensionSecurityGuard.sha256Hex(rawBytes)
                if (expectedSha.isNotBlank() && !NativeExtensionSecurityGuard.constantTimeHashEquals(actualSha, expectedSha)) {
                    writeResponse(
                        output,
                        422,
                        "Unprocessable Entity",
                        "application/json; charset=utf-8",
                        buildJsonObject { put("error", "Checksum mismatch for $displayName") }.toString(),
                    )
                    return
                }
                val syntheticSource = addon.sourceUrl.ifBlank { "https://transfer.aperture.local/$fileName" }
                val inspection = nativeExtensionManager.inspectPackage(
                    bytes = rawBytes,
                    sourceUrl = syntheticSource,
                    isLocalImport = true,
                    declaredSha256 = expectedSha.ifBlank { null },
                ).getOrNull()
                if (inspection != null && !inspection.securityReport.isBlocked) {
                    inspectedPackages.add(providerId to inspection)
                }
            }

            if (inspectedPackages.isNotEmpty()) {
                val firstInsp = inspectedPackages.first().second
                pendingNativeTransfers.removeAll { it.addon.manifest.id == addon.manifest.id }
                pendingNativeTransfers.add(StagedNativeTransfer(addon = addon, packages = inspectedPackages))
                val pendingItem = TvTransferPendingNativeItem(
                    addonId = addon.manifest.id,
                    name = displayName,
                    version = addon.manifest.version,
                    providerCount = inspectedPackages.size,
                    sha256Short = firstInsp.securityReport.sha256.take(12),
                    trustBadge = firstInsp.securityReport.trustLevel.badgeText,
                    warnings = firstInsp.securityReport.warnings.take(2),
                )
                val cur = _state.value
                _state.value = cur.copy(
                    pendingNativeItems = (cur.pendingNativeItems.filterNot { it.addonId == addon.manifest.id } + pendingItem),
                )
                writeResponse(
                    output,
                    200,
                    "OK",
                    "application/json; charset=utf-8",
                    buildJsonObject {
                        put("ok", true)
                        put("mode", "native_staged")
                        put("addonId", addon.manifest.id)
                    }.toString(),
                )
                return
            }
        }

        // Standard addon (or metadata-only fallback if raw .cs3 archive was absent on phone)
        val result = addonRepository.importTransferredAddon(
            addon = addon,
            inlineScripts = inlineScripts,
            extractorScripts = extractorScripts,
        )
        val saved = result.getOrNull()
        if (saved == null) {
            writeResponse(
                output,
                422,
                "Unprocessable Entity",
                "application/json; charset=utf-8",
                buildJsonObject { put("error", result.exceptionOrNull()?.message ?: "Failed to save $displayName") }.toString(),
            )
            return
        }

        val summaryItem = TvTransferInstalledItem(
            addonId = saved.manifest.id,
            name = AddonHubConfig.displayNameFor(saved.manifest),
            providerCount = saved.manifest.resolvedProviders.size,
            language = saved.preferredLanguage,
            enabled = saved.isEnabled,
            timestampMs = System.currentTimeMillis(),
            isNativePackage = false,
        )
        val cur = _state.value
        _state.value = cur.copy(
            installedItems = (cur.installedItems.filterNot { it.addonId == saved.manifest.id } + summaryItem).takeLast(30),
        )
        writeResponse(
            output,
            200,
            "OK",
            "application/json; charset=utf-8",
            buildJsonObject {
                put("ok", true)
                put("mode", "installed")
                put("addonId", saved.manifest.id)
            }.toString(),
        )
    }

    private fun handleTransferComplete(body: String, output: OutputStream) {
        val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
        val standardCount = obj?.get("standardCount")?.jsonPrimitive?.intOrNull ?: 0
        val nativeCount = pendingNativeTransfers.size
        val statusMsg = when {
            nativeCount > 0 && standardCount > 0 ->
                "Added $standardCount addon(s) • Approve $nativeCount package(s) below"
            nativeCount > 0 ->
                "Approve $nativeCount incoming package(s) on your TV"
            standardCount > 0 ->
                "Received $standardCount addon(s) from phone"
            else -> "Sync complete"
        }
        _state.value = _state.value.copy(
            phase = TvTransferPhase.INSTALLED,
            statusDetail = statusMsg,
            transferProgressText = "",
            transferProgressFraction = 1f,
        )
        writeResponse(output, 200, "OK", "application/json; charset=utf-8", """{"ok":true}""")
    }

    private suspend fun handlePreview(body: String, output: OutputStream) {
        val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
        val rawUrl = obj?.get("url")?.jsonPrimitive?.content.orEmpty()
        val mode = obj?.get("mode")?.jsonPrimitive?.content.orEmpty().lowercase(Locale.ROOT)
        val safeUrl = TvTransferSecurity.validatePublicHttpUrl(rawUrl)
        if (safeUrl == null) {
            writeResponse(
                output,
                400,
                "Bad Request",
                "application/json; charset=utf-8",
                """{"error":"Enter a valid public HTTP, HTTPS, or stremio:// URL."}""",
            )
            return
        }

        _state.value = _state.value.copy(
            phase = TvTransferPhase.PREVIEWING,
            statusDetail = "Inspecting source from phone...",
            errorMessage = null,
        )

        if (mode == "direct") {
            val responseJson = buildJsonObject {
                put("mode", "direct")
                put("url", safeUrl)
                put("repoId", "")
                put("repoName", safeUrl.substringAfter("://").substringBefore('/'))
                put("description", "Direct addon URL ready to install on TV.")
                put("ecosystem", "")
                put("providers", JsonArray(emptyList()))
            }.toString()
            _state.value = _state.value.copy(
                phase = TvTransferPhase.CONNECTED,
                statusDetail = "Phone reviewing direct addon link",
            )
            writeResponse(output, 200, "OK", "application/json; charset=utf-8", responseJson)
            return
        }

        val repoResult = addonRepository.fetchRepositoryFromUrl(safeUrl)
        val repo = repoResult.getOrNull()
        if (repo == null) {
            val msg = repoResult.exceptionOrNull()?.message ?: "Could not load repository from that URL."
            _state.value = _state.value.copy(
                phase = TvTransferPhase.CONNECTED,
                statusDetail = "Preview failed — waiting for phone",
            )
            val err = buildJsonObject { put("error", msg) }.toString()
            writeResponse(output, 422, "Unprocessable Entity", "application/json; charset=utf-8", err)
            return
        }

        val providersJson = buildJsonArray {
            repo.providers.forEach { entry ->
                val cats = entry.supportedCategories(repo.manifest).map { it.label }.distinct()
                add(
                    buildJsonObject {
                        put("id", entry.id)
                        put("name", entry.name.ifBlank { entry.id })
                        put("description", entry.description)
                        put("format", entry.format.ifBlank { entry.scriptFormat.ifBlank { "addon" } })
                        put("isNsfw", entry.isNsfw)
                        put("categories", buildJsonArray { cats.forEach { add(JsonPrimitive(it)) } })
                        put("languages", buildJsonArray { entry.languages.distinct().forEach { add(JsonPrimitive(it)) } })
                    },
                )
            }
        }

        val isSingleDirect = repo.providers.size <= 1 && repo.manifest?.isProviderRepo != true
        val responseJson = buildJsonObject {
            put("mode", if (isSingleDirect) "direct" else "repo")
            put("url", safeUrl)
            put("repoId", repo.id)
            put("repoName", repo.name)
            put("description", repo.description)
            put("ecosystem", repo.resolvedEcosystem.displayName)
            put("providers", providersJson)
        }.toString()

        _state.value = _state.value.copy(
            phase = TvTransferPhase.CONNECTED,
            statusDetail = "Loaded ${repo.name} (${repo.providers.size} source${if (repo.providers.size == 1) "" else "s"})",
        )
        writeResponse(output, 200, "OK", "application/json; charset=utf-8", responseJson)
    }

    private suspend fun handleInstall(body: String, output: OutputStream) {
        val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
        if (obj == null) {
            writeResponse(output, 400, "Bad Request", "application/json; charset=utf-8", """{"error":"Invalid JSON body."}""")
            return
        }

        val mode = obj["mode"]?.jsonPrimitive?.content.orEmpty().lowercase(Locale.ROOT)
        val rawUrl = obj["url"]?.jsonPrimitive?.content.orEmpty()
        val repoId = obj["repoId"]?.jsonPrimitive?.content.orEmpty().trim()
        val preferredLanguage = obj["preferredLanguage"]?.jsonPrimitive?.content.orEmpty().trim().lowercase(Locale.ROOT)
        val enableImmediately = obj["enableImmediately"]?.jsonPrimitive?.booleanOrNull ?: true
        val selectedIds = obj["selectedProviderIds"]?.let { el ->
            runCatching { el.jsonArray.mapNotNull { it.jsonPrimitive.content.takeIf(String::isNotBlank) }.toSet() }.getOrNull()
        } ?: emptySet()

        _state.value = _state.value.copy(
            phase = TvTransferPhase.INSTALLING,
            statusDetail = "Installing selected sources on TV...",
            errorMessage = null,
        )

        val installResult: Result<InstalledAddon> = if (mode == "repo" && repoId.isNotBlank() && selectedIds.isNotEmpty()) {
            addonRepository.installSelectedProvidersFromRepository(
                repoId = repoId,
                selectedProviderIds = selectedIds,
                preferredLanguage = preferredLanguage,
            )
        } else {
            val safeUrl = TvTransferSecurity.validatePublicHttpUrl(rawUrl)
            if (safeUrl == null) {
                _state.value = _state.value.copy(
                    phase = TvTransferPhase.CONNECTED,
                    statusDetail = "Rejected invalid addon URL",
                )
                writeResponse(
                    output,
                    400,
                    "Bad Request",
                    "application/json; charset=utf-8",
                    """{"error":"Enter a valid public HTTP, HTTPS, or stremio:// URL."}""",
                )
                return
            }
            addonRepository.installFromUrl(safeUrl)
        }

        val installed = installResult.getOrNull()
        if (installed == null) {
            val msg = installResult.exceptionOrNull()?.message ?: "Installation failed."
            _state.value = _state.value.copy(
                phase = TvTransferPhase.CONNECTED,
                statusDetail = "Install failed — check URL on phone",
            )
            writeResponse(output, 422, "Unprocessable Entity", "application/json; charset=utf-8", buildJsonObject { put("error", msg) }.toString())
            return
        }

        if (preferredLanguage.isNotBlank()) {
            addonRepository.setAddonPreferredLanguage(installed.manifest.id, preferredLanguage)
        }
        addonRepository.setAddonEnabled(installed.manifest.id, enableImmediately)

        val displayName = AddonHubConfig.displayNameFor(installed.manifest)
        val count = if (mode == "repo" && selectedIds.isNotEmpty()) selectedIds.size else installed.manifest.resolvedProviders.size
        val summaryItem = TvTransferInstalledItem(
            addonId = installed.manifest.id,
            name = displayName,
            providerCount = count,
            language = preferredLanguage,
            enabled = enableImmediately,
            timestampMs = System.currentTimeMillis(),
        )
        _state.update { cur ->
            val nextItems = (cur.installedItems + summaryItem).takeLast(30)
            cur.copy(
                phase = TvTransferPhase.INSTALLED,
                statusDetail = "Installed $displayName ($count source${if (count == 1) "" else "s"})",
                installedItems = nextItems,
            )
        }

        val okJson = buildJsonObject {
            put("ok", true)
            put("addonId", installed.manifest.id)
            put("addonName", displayName)
            put("providerCount", count)
            put("enabled", enableImmediately)
            put("language", preferredLanguage)
        }.toString()
        writeResponse(output, 200, "OK", "application/json; charset=utf-8", okJson)
    }

    private data class ParsedHttpRequest(
        val method: String,
        val path: String,
        val queryParams: Map<String, String>,
        val headers: Map<String, String>,
        val body: String,
        val tooLarge: Boolean = false,
        val unauthorized: Boolean = false,
        val unsupportedEncoding: Boolean = false,
    )

    private fun readHttpRequest(input: BufferedInputStream, expectedToken: String): ParsedHttpRequest? {
        val headerBytes = ByteArrayOutputStream()
        var matched = 0
        while (true) {
            val b = input.read()
            if (b == -1) return null
            headerBytes.write(b)
            if (headerBytes.size() > MAX_HEADER_BYTES) {
                return ParsedHttpRequest("", "", emptyMap(), emptyMap(), "", tooLarge = true)
            }
            matched = when {
                (matched == 0 || matched == 2) && b == '\r'.code -> matched + 1
                (matched == 1 || matched == 3) && b == '\n'.code -> matched + 1
                b == '\r'.code -> 1
                else -> 0
            }
            if (matched == 4) break
        }

        val headerText = headerBytes.toString(StandardCharsets.ISO_8859_1.name())
        val lines = headerText.split("\r\n").filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        val requestParts = lines.first().split(' ')
        if (requestParts.size < 2) return null
        val method = requestParts[0].uppercase(Locale.ROOT)
        val rawTarget = requestParts[1]
        val path = rawTarget.substringBefore('?')
        val query = rawTarget.substringAfter('?', "")
        val queryParams = parseQuery(query)

        val headers = LinkedHashMap<String, String>()
        for (i in 1 until lines.size) {
            if (i > MAX_HEADERS) {
                return ParsedHttpRequest("", "", emptyMap(), emptyMap(), "", tooLarge = true)
            }
            val line = lines[i]
            val idx = line.indexOf(':')
            if (idx > 0) {
                headers[line.substring(0, idx).trim().lowercase(Locale.ROOT)] = line.substring(idx + 1).trim()
            }
        }

        if (headers["transfer-encoding"]?.isNotBlank() == true) {
            return ParsedHttpRequest(method, path, queryParams, headers, "", unsupportedEncoding = true)
        }
        // Validate session token BEFORE allocating/reading large request bodies to prevent LAN OOM DoS.
        val isPairVerify = method == "GET" && path == "/api/pair/verify"
        if (!isPairVerify) {
            val providedToken = headers["x-session-token"] ?: queryParams["token"]
            if (!TvTransferSecurity.tokensMatch(expectedToken, providedToken)) {
                return ParsedHttpRequest(method, path, queryParams, headers, "", unauthorized = true)
            }
        }
        val rawContentLen = headers["content-length"]
        val contentLength = if (rawContentLen == null) {
            0
        } else {
            val parsed = rawContentLen.toLongOrNull() ?: return null
            if (parsed < 0L) return null
            val maxAllowedBytesLong = when (path) {
                "/api/transfer/addon" -> MAX_TRANSFER_ADDON_BODY_BYTES.toLong()
                "/api/transfer/repos" -> MAX_TRANSFER_REPOS_BODY_BYTES.toLong()
                else -> MAX_BODY_BYTES.toLong()
            }
            if (parsed > maxAllowedBytesLong) {
                return ParsedHttpRequest(method, path, queryParams, headers, "", tooLarge = true)
            }
            parsed.toInt()
        }
        val bodyBytes = ByteArray(contentLength)
        var readTotal = 0
        while (readTotal < contentLength) {
            val read = input.read(bodyBytes, readTotal, contentLength - readTotal)
            if (read == -1) break
            readTotal += read
        }
        if (readTotal < contentLength) {
            return null
        }
        val body = String(bodyBytes, 0, readTotal, StandardCharsets.UTF_8)
        return ParsedHttpRequest(method, path, queryParams, headers, body)
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        query.split('&').forEach { pair ->
            if (pair.isBlank()) return@forEach
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val k = runCatching { URLDecoder.decode(pair.substring(0, idx), "UTF-8") }.getOrDefault("")
                val v = runCatching { URLDecoder.decode(pair.substring(idx + 1), "UTF-8") }.getOrDefault("")
                if (k.isNotEmpty()) result[k] = v
            }
        }
        return result
    }

    private fun writeHtmlResponse(output: OutputStream, html: String) {
        val bodyBytes = html.toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: text/html; charset=utf-8\r\n")
            append("Content-Length: ${bodyBytes.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Referrer-Policy: no-referrer\r\n")
            append("Content-Security-Policy: default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; img-src 'none'; base-uri 'none'; form-action 'none';\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(StandardCharsets.ISO_8859_1))
        output.write(bodyBytes)
        output.flush()
    }

    private fun writeResponse(
        output: OutputStream,
        code: Int,
        reason: String,
        contentType: String,
        body: String,
    ) {
        val bodyBytes = body.toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $code $reason\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bodyBytes.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Referrer-Policy: no-referrer\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(StandardCharsets.ISO_8859_1))
        output.write(bodyBytes)
        output.flush()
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

    private fun buildSenderHtml(token: String): String {
        val safeToken = token.filter { it in '0'..'9' || it in 'a'..'f' }
        return """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
<title>Aperture TV Setup</title>
<style>
  :root {
    --bg: #050507;
    --glass: rgba(24, 24, 30, 0.72);
    --glass-hi: rgba(255, 255, 255, 0.08);
    --border: rgba(255, 255, 255, 0.16);
    --text: #f5f5f7;
    --muted: rgba(245, 245, 247, 0.62);
    --accent: #ffffff;
    --on-accent: #070709;
    --ok: #8cf0b2;
    --err: #ff8e8e;
  }
  * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
  body {
    margin: 0;
    min-height: 100vh;
    background: radial-gradient(circle at 18% 0%, #1d1e28 0%, var(--bg) 52%),
                radial-gradient(circle at 85% 95%, #16171f 0%, var(--bg) 55%);
    color: var(--text);
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    padding: 18px 16px 40px;
  }
  .wrap { max-width: 520px; margin: 0 auto; display: flex; flex-direction: column; gap: 14px; }
  .card {
    background: var(--glass);
    border: 1px solid var(--border);
    border-radius: 22px;
    padding: 16px;
    backdrop-filter: blur(20px);
    -webkit-backdrop-filter: blur(20px);
  }
  .brand { display: flex; align-items: center; gap: 10px; }
  .dot {
    width: 10px; height: 10px; border-radius: 50%;
    background: var(--ok); box-shadow: 0 0 10px rgba(140, 240, 178, 0.7);
    flex-shrink: 0;
  }
  h1 { margin: 0; font-size: 18px; font-weight: 700; letter-spacing: -0.02em; }
  .sub { margin: 4px 0 0; font-size: 13px; color: var(--muted); line-height: 1.35; }
  label.lbl { display: block; font-size: 12px; font-weight: 600; color: var(--muted); margin-bottom: 6px; text-transform: uppercase; letter-spacing: 0.05em; }
  input[type="url"], input[type="search"], select {
    width: 100%;
    background: rgba(10, 10, 14, 0.85);
    border: 1px solid var(--border);
    border-radius: 14px;
    padding: 13px 14px;
    color: var(--text);
    font-size: 15px;
    outline: none;
  }
  input:focus, select:focus { border-color: rgba(255,255,255,0.55); }
  .seg {
    display: flex; gap: 6px; background: rgba(10,10,14,0.65);
    border: 1px solid rgba(255,255,255,0.1); border-radius: 14px; padding: 4px; margin-bottom: 12px;
  }
  .seg button {
    flex: 1; border: 0; background: transparent; color: var(--muted);
    padding: 10px 8px; border-radius: 10px; font-size: 13px; font-weight: 600; cursor: pointer;
  }
  .seg button.active { background: var(--accent); color: var(--on-accent); }
  .row { display: flex; gap: 8px; align-items: center; margin-top: 12px; }
  .btn {
    border: 0; border-radius: 14px; padding: 13px 16px; font-size: 15px; font-weight: 650;
    cursor: pointer; width: 100%;
  }
  .btn-primary { background: var(--accent); color: var(--on-accent); }
  .btn-primary:disabled { opacity: 0.45; cursor: default; }
  .btn-ghost {
    background: var(--glass-hi); color: var(--text);
    border: 1px solid var(--border); padding: 9px 12px; font-size: 12px; border-radius: 12px; width: auto;
  }
  .list { display: flex; flex-direction: column; gap: 8px; max-height: 320px; overflow-y: auto; margin-top: 10px; }
  .item {
    display: flex; gap: 11px; align-items: flex-start;
    background: rgba(255,255,255,0.04); border: 1px solid rgba(255,255,255,0.1);
    border-radius: 14px; padding: 11px 12px; cursor: pointer;
  }
  .item input[type="checkbox"] { width: 19px; height: 19px; margin-top: 2px; accent-color: #ffffff; flex-shrink: 0; }
  .item-title { font-size: 14px; font-weight: 600; }
  .item-meta { font-size: 11.5px; color: var(--muted); margin-top: 3px; }
  .toggle-row { display: flex; justify-content: space-between; align-items: center; margin-top: 12px; gap: 12px; }
  .toggle-row span { font-size: 14px; }
  .switch { width: 20px; height: 20px; accent-color: #ffffff; }
  .msg { font-size: 13px; padding: 11px 13px; border-radius: 14px; display: none; }
  .msg.show { display: block; }
  .msg.ok { background: rgba(140, 240, 178, 0.14); border: 1px solid rgba(140, 240, 178, 0.35); color: var(--ok); }
  .msg.err { background: rgba(255, 142, 142, 0.14); border: 1px solid rgba(255, 142, 142, 0.35); color: var(--err); }
  .hidden { display: none !important; }
</style>
</head>
<body>
<div class="wrap">
  <div class="card">
    <div class="brand">
      <div class="dot"></div>
      <div>
        <h1>Send Addons to TV</h1>
        <p class="sub">Paste a repository or addon link, pick exactly what you want, and install directly onto Aperture TV.</p>
      </div>
    </div>
  </div>

  <div class="card">
    <div class="seg">
      <button id="modeAuto" class="active" type="button">Repository / Auto</button>
      <button id="modeDirect" type="button">Direct Addon URL</button>
    </div>
    <label class="lbl" for="urlInput">Source URL</label>
    <input id="urlInput" type="url" inputmode="url" placeholder="https://example.com/repo.json" autocomplete="off" autocapitalize="none" spellcheck="false">
    <div class="row">
      <button id="fetchBtn" class="btn btn-primary" type="button">Fetch &amp; Preview</button>
    </div>
  </div>

  <div id="statusMsg" class="msg"></div>

  <div id="previewCard" class="card hidden">
    <div style="display:flex;justify-content:space-between;align-items:flex-start;gap:10px;">
      <div>
        <div id="repoName" style="font-size:16px;font-weight:700;"></div>
        <div id="repoMeta" class="sub"></div>
      </div>
    </div>

    <div id="providerSection" class="hidden" style="margin-top:12px;">
      <input id="filterInput" type="search" placeholder="Filter sources...">
      <div class="row" style="justify-content:space-between;">
        <span id="selectedCount" style="font-size:12px;color:var(--muted);">0 selected</span>
        <div style="display:flex;gap:6px;">
          <button id="selectAllBtn" class="btn btn-ghost" type="button">Select All</button>
          <button id="clearAllBtn" class="btn btn-ghost" type="button">Clear</button>
        </div>
      </div>
      <div id="providerList" class="list"></div>
    </div>

    <div style="margin-top:14px;">
      <label class="lbl" for="langSelect">Preferred Language</label>
      <select id="langSelect">
        <option value="">Default / Multi-language</option>
        <option value="en">English (en)</option>
        <option value="ja">Japanese (ja)</option>
        <option value="hi">Hindi (hi)</option>
        <option value="es">Spanish (es)</option>
        <option value="fr">French (fr)</option>
        <option value="de">German (de)</option>
        <option value="pt">Portuguese (pt)</option>
        <option value="ar">Arabic (ar)</option>
      </select>
    </div>

    <label class="toggle-row">
      <span>Enable immediately on TV</span>
      <input id="enableToggle" class="switch" type="checkbox" checked>
    </label>

    <div class="row" style="margin-top:16px;">
      <button id="installBtn" class="btn btn-primary" type="button">Install on TV</button>
    </div>
  </div>
</div>

<script>
(function() {
  const TOKEN = "$safeToken";
  let mode = "auto";
  let previewData = null;
  let selectedIds = new Set();

  const elModeAuto = document.getElementById("modeAuto");
  const elModeDirect = document.getElementById("modeDirect");
  const elUrl = document.getElementById("urlInput");
  const elFetch = document.getElementById("fetchBtn");
  const elMsg = document.getElementById("statusMsg");
  const elPreview = document.getElementById("previewCard");
  const elRepoName = document.getElementById("repoName");
  const elRepoMeta = document.getElementById("repoMeta");
  const elProviderSec = document.getElementById("providerSection");
  const elFilter = document.getElementById("filterInput");
  const elList = document.getElementById("providerList");
  const elCount = document.getElementById("selectedCount");
  const elSelectAll = document.getElementById("selectAllBtn");
  const elClearAll = document.getElementById("clearAllBtn");
  const elLang = document.getElementById("langSelect");
  const elEnable = document.getElementById("enableToggle");
  const elInstall = document.getElementById("installBtn");

  function showMessage(text, isError) {
    elMsg.textContent = text;
    elMsg.className = "msg show " + (isError ? "err" : "ok");
  }

  function clearMessage() {
    elMsg.className = "msg";
    elMsg.textContent = "";
  }

  function setMode(next) {
    mode = next;
    elModeAuto.classList.toggle("active", mode === "auto");
    elModeDirect.classList.toggle("active", mode === "direct");
    elUrl.placeholder = mode === "direct"
      ? "https://example.com/manifest.json"
      : "https://example.com/repo.json";
  }

  elModeAuto.addEventListener("click", () => setMode("auto"));
  elModeDirect.addEventListener("click", () => setMode("direct"));

  function updateCount() {
    elCount.textContent = selectedIds.size + " selected";
  }

  function renderProviders() {
    elList.textContent = "";
    if (!previewData || !Array.isArray(previewData.providers) || previewData.providers.length === 0) {
      elProviderSec.classList.add("hidden");
      return;
    }
    elProviderSec.classList.remove("hidden");
    const q = elFilter.value.trim().toLowerCase();
    previewData.providers.forEach(p => {
      const hay = ((p.name || "") + " " + (p.description || "") + " " + (p.categories || []).join(" ")).toLowerCase();
      if (q && !hay.includes(q)) return;

      const row = document.createElement("label");
      row.className = "item";
      const cb = document.createElement("input");
      cb.type = "checkbox";
      cb.checked = selectedIds.has(p.id);
      cb.addEventListener("change", () => {
        if (cb.checked) selectedIds.add(p.id);
        else selectedIds.delete(p.id);
        updateCount();
      });

      const body = document.createElement("div");
      const title = document.createElement("div");
      title.className = "item-title";
      title.textContent = p.name || p.id;
      const meta = document.createElement("div");
      meta.className = "item-meta";
      const parts = [];
      if (Array.isArray(p.categories) && p.categories.length) parts.push(p.categories.join(", "));
      if (Array.isArray(p.languages) && p.languages.length) parts.push(p.languages.slice(0, 3).join(", ").toUpperCase());
      if (p.format) parts.push(String(p.format).toUpperCase());
      if (p.isNsfw) parts.push("18+");
      meta.textContent = parts.join(" • ") || "Source";

      body.appendChild(title);
      body.appendChild(meta);
      row.appendChild(cb);
      row.appendChild(body);
      elList.appendChild(row);
    });
    updateCount();
  }

  elFilter.addEventListener("input", renderProviders);
  elSelectAll.addEventListener("click", () => {
    if (!previewData || !Array.isArray(previewData.providers)) return;
    const q = elFilter.value.trim().toLowerCase();
    previewData.providers.forEach(p => {
      const hay = ((p.name || "") + " " + (p.description || "")).toLowerCase();
      if (!q || hay.includes(q)) selectedIds.add(p.id);
    });
    renderProviders();
  });
  elClearAll.addEventListener("click", () => {
    selectedIds.clear();
    renderProviders();
  });

  elFetch.addEventListener("click", async () => {
    const url = elUrl.value.trim();
    if (!url) {
      showMessage("Paste a repository or addon URL first.", true);
      return;
    }
    clearMessage();
    elFetch.disabled = true;
    elFetch.textContent = "Fetching...";
    elPreview.classList.add("hidden");
    try {
      const res = await fetch("/api/preview", {
        method: "POST",
        headers: { "Content-Type": "application/json", "X-Session-Token": TOKEN },
        body: JSON.stringify({ url, mode })
      });
      const data = await res.json();
      if (!res.ok) {
        showMessage(data.error || "Could not load that URL.", true);
        return;
      }
      previewData = data;
      selectedIds = new Set();
      if (Array.isArray(data.providers) && data.providers.length > 0 && data.mode === "repo") {
        data.providers.forEach(p => { if (!p.isNsfw) selectedIds.add(p.id); });
        if (selectedIds.size === 0) data.providers.forEach(p => selectedIds.add(p.id));
      }
      elRepoName.textContent = data.repoName || "Source Ready";
      const metaBits = [];
      if (data.ecosystem) metaBits.push(data.ecosystem);
      if (Array.isArray(data.providers) && data.providers.length) {
        metaBits.push(data.providers.length + " source" + (data.providers.length === 1 ? "" : "s"));
      }
      if (data.description) metaBits.push(data.description);
      elRepoMeta.textContent = metaBits.join(" • ");
      elFilter.value = "";
      renderProviders();
      elPreview.classList.remove("hidden");
    } catch (e) {
      showMessage("Connection lost. Make sure you are on the same Wi-Fi network as your TV.", true);
    } finally {
      elFetch.disabled = false;
      elFetch.textContent = "Fetch & Preview";
    }
  });

  elInstall.addEventListener("click", async () => {
    if (!previewData) return;
    if (previewData.mode === "repo" && selectedIds.size === 0) {
      showMessage("Select at least one source to install.", true);
      return;
    }
    clearMessage();
    elInstall.disabled = true;
    elInstall.textContent = "Installing on TV...";
    try {
      const res = await fetch("/api/install", {
        method: "POST",
        headers: { "Content-Type": "application/json", "X-Session-Token": TOKEN },
        body: JSON.stringify({
          mode: previewData.mode,
          url: previewData.url,
          repoId: previewData.repoId || "",
          selectedProviderIds: Array.from(selectedIds),
          preferredLanguage: elLang.value,
          enableImmediately: elEnable.checked
        })
      });
      const data = await res.json();
      if (!res.ok) {
        showMessage(data.error || "Install failed.", true);
        return;
      }
      const stateText = data.enabled ? "active" : "disabled";
      showMessage("Installed " + data.addonName + " (" + data.providerCount + " source" + (data.providerCount === 1 ? "" : "s") + ", " + stateText + ") on your TV.", false);
    } catch (e) {
      showMessage("Could not reach TV. Keep the QR dialog open on TV and try again.", true);
    } finally {
      elInstall.disabled = false;
      elInstall.textContent = "Install on TV";
    }
  });
})();
</script>
</body>
</html>"""
    }

    companion object {
        private const val TAG = "TvAddonTransfer"
        private const val SOCKET_TIMEOUT_MS = 30_000
        private const val MAX_HEADER_BYTES = 16 * 1024
        private const val MAX_HEADERS = 48
        private const val MAX_BODY_BYTES = 64 * 1024
        private const val MAX_TRANSFER_REPOS_BODY_BYTES = 2 * 1024 * 1024
        private const val MAX_TRANSFER_ADDON_BODY_BYTES = 24 * 1024 * 1024
        private const val MAX_PAIR_ATTEMPTS = 10
    }
}
