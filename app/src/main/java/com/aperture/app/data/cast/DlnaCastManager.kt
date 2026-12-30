package com.aperture.app.data.cast

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import java.util.Locale

data class DlnaCastDevice(
    val id: String,
    val name: String,
    val manufacturer: String = "",
    val modelName: String = "",
    val locationUrl: String,
    val controlUrl: String,
    val connectionManagerControlUrl: String = "",
    val profile: CastDeviceProfile = CastDeviceAdapter.classifyDevice(name, manufacturer, modelName),
)

/**
 * Pure-Kotlin DLNA / UPnP MediaRenderer discovery (SSDP) and AVTransport SOAP control.
 * Communicates strictly with validated private LAN IPv4 addresses over raw sockets so
 * the app keeps `usesCleartextTraffic="false"` globally with zero public HTTP exposure.
 */
object DlnaCastManager {

    private const val SSDP_ADDRESS = "239.255.255.250"
    private const val SSDP_PORT = 1900

    private val SEARCH_TARGETS = listOf(
        "urn:schemas-upnp-org:service:AVTransport:1",
        "urn:schemas-upnp-org:device:MediaRenderer:1",
    )

    suspend fun discoverDevices(
        context: Context,
        timeoutMs: Int = 2600,
    ): List<DlnaCastDevice> = withContext(Dispatchers.IO) {
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = runCatching {
            wifiManager?.createMulticastLock("aperture_dlna_ssdp")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()

        val locations = LinkedHashSet<String>()
        try {
            DatagramSocket().use { socket ->
                socket.reuseAddress = true
                socket.soTimeout = 450
                val group = InetAddress.getByName(SSDP_ADDRESS)

                for (st in SEARCH_TARGETS) {
                    val payload = buildString {
                        append("M-SEARCH * HTTP/1.1\r\n")
                        append("HOST: $SSDP_ADDRESS:$SSDP_PORT\r\n")
                        append("MAN: \"ssdp:discover\"\r\n")
                        append("MX: 2\r\n")
                        append("ST: $st\r\n\r\n")
                    }.toByteArray(Charsets.US_ASCII)
                    runCatching {
                        socket.send(DatagramPacket(payload, payload.size, group, SSDP_PORT))
                    }
                }

                locations.addAll(collectSsdpLocations(timeoutMs) { packet -> socket.receive(packet) })
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            return@withContext emptyList()
        } finally {
            runCatching { if (lock?.isHeld == true) lock.release() }
        }

        locations.mapNotNull { loc ->
            currentCoroutineContext().ensureActive()
            val xml = rawLanHttpRequest(method = "GET", url = loc, headers = emptyMap(), body = null)
                .getOrNull()?.body
                ?: return@mapNotNull null
            val baseDevice = parseDeviceDescriptionXml(locationUrl = loc, xml = xml) ?: return@mapNotNull null
            val sinkMimes = if (baseDevice.connectionManagerControlUrl.isNotBlank()) {
                querySinkMimeTypes(baseDevice.connectionManagerControlUrl)
            } else {
                emptySet()
            }
            baseDevice.copy(
                profile = CastDeviceAdapter.classifyDevice(
                    friendlyName = baseDevice.name,
                    manufacturer = baseDevice.manufacturer,
                    modelName = baseDevice.modelName,
                    sinkMimeTypes = sinkMimes,
                ),
            )
        }.distinctBy { it.controlUrl.ifBlank { it.id } }
            .sortedBy { it.name.lowercase(Locale.ROOT) }
    }

    private fun querySinkMimeTypes(connectionManagerUrl: String): Set<String> {
        val body = """
            <?xml version="1.0" encoding="utf-8"?>
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
              <s:Body>
                <u:GetProtocolInfo xmlns:u="urn:schemas-upnp-org:service:ConnectionManager:1" />
              </s:Body>
            </s:Envelope>
        """.trimIndent()
        val headers = mapOf(
            "Content-Type" to "text/xml; charset=\"utf-8\"",
            "SOAPACTION" to "\"urn:schemas-upnp-org:service:ConnectionManager:1#GetProtocolInfo\"",
        )
        val xml = rawLanHttpRequest("POST", connectionManagerUrl, headers, body.toByteArray(Charsets.UTF_8))
            .getOrNull()
            ?.takeIf { it.statusCode in 200..299 }
            ?.body
            .orEmpty()
        return if (xml.isNotBlank()) CastDeviceAdapter.parseSinkProtocolInfo(xml) else emptySet()
    }

    suspend fun castStream(
        device: DlnaCastDevice,
        mediaUrl: String,
        title: String,
        mimeType: String,
        initialPositionMs: Long = 0L,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val protocolInfo = CastDeviceAdapter.formatProtocolInfo(mimeType, device.profile)
        val metadata = buildDidlMetadata(
            title = title,
            mediaUrl = mediaUrl,
            protocolInfo = protocolInfo,
        )
        val setUriBody = wrapSoapEnvelope(
            action = "SetAVTransportURI",
            innerXml = """
                <InstanceID>0</InstanceID>
                <CurrentURI>${escapeXmlForCast(mediaUrl)}</CurrentURI>
                <CurrentURIMetaData>${escapeXmlForCast(metadata)}</CurrentURIMetaData>
            """.trimIndent(),
        )
        var setRes = sendSoap(device.controlUrl, "SetAVTransportURI", setUriBody)
        // Many smart TVs reject strict DIDL metadata; retry cleanly with empty metadata.
        if (setRes.isFailure && device.profile.kind.fallbackToEmptyMetadata) {
            val bareSetUriBody = wrapSoapEnvelope(
                action = "SetAVTransportURI",
                innerXml = """
                    <InstanceID>0</InstanceID>
                    <CurrentURI>${escapeXmlForCast(mediaUrl)}</CurrentURI>
                    <CurrentURIMetaData></CurrentURIMetaData>
                """.trimIndent(),
            )
            setRes = sendSoap(device.controlUrl, "SetAVTransportURI", bareSetUriBody)
        }
        if (setRes.isFailure) return@withContext setRes

        val playBody = wrapSoapEnvelope(
            action = "Play",
            innerXml = "<InstanceID>0</InstanceID><Speed>1</Speed>",
        )
        val playRes = sendSoap(device.controlUrl, "Play", playBody)
        if (playRes.isSuccess && initialPositionMs > 5_000L) {
            runCatching { seekTo(device, initialPositionMs) }
        }
        playRes
    }

    suspend fun pause(device: DlnaCastDevice): Result<Unit> = withContext(Dispatchers.IO) {
        sendSoap(
            device.controlUrl,
            "Pause",
            wrapSoapEnvelope("Pause", "<InstanceID>0</InstanceID>"),
        )
    }

    suspend fun resume(device: DlnaCastDevice): Result<Unit> = withContext(Dispatchers.IO) {
        sendSoap(
            device.controlUrl,
            "Play",
            wrapSoapEnvelope("Play", "<InstanceID>0</InstanceID><Speed>1</Speed>"),
        )
    }

    suspend fun stop(device: DlnaCastDevice): Result<Unit> = withContext(Dispatchers.IO) {
        sendSoap(
            device.controlUrl,
            "Stop",
            wrapSoapEnvelope("Stop", "<InstanceID>0</InstanceID>"),
        )
    }

    suspend fun seekTo(device: DlnaCastDevice, positionMs: Long): Result<Unit> = withContext(Dispatchers.IO) {
        val target = formatDlnaRelTime(positionMs)
        sendSoap(
            device.controlUrl,
            "Seek",
            wrapSoapEnvelope("Seek", "<InstanceID>0</InstanceID><Unit>REL_TIME</Unit><Target>$target</Target>"),
        )
    }

    private fun sendSoap(controlUrl: String, action: String, xmlBody: String): Result<Unit> {
        val headers = mapOf(
            "Content-Type" to "text/xml; charset=\"utf-8\"",
            "SOAPACTION" to "\"urn:schemas-upnp-org:service:AVTransport:1#$action\"",
        )
        return rawLanHttpRequest(
            method = "POST",
            url = controlUrl,
            headers = headers,
            body = xmlBody.toByteArray(Charsets.UTF_8),
        ).mapCatching { resp ->
            if (resp.statusCode !in 200..299) {
                throw IllegalStateException("TV rejected $action (HTTP ${resp.statusCode})")
            }
        }
    }

    private data class RawHttpResponse(val statusCode: Int, val body: String)

    private fun rawLanHttpRequest(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: ByteArray?,
    ): Result<RawHttpResponse> = runCatching {
        val uri = URI(url)
        val host = uri.host ?: throw IllegalArgumentException("Invalid device URL host")
        if (!isPrivateLanHost(host)) {
            throw SecurityException("Blocked non-LAN cast target: $host")
        }
        val port = if (uri.port > 0) uri.port else 80
        val path = buildString {
            append(uri.rawPath.orEmpty().ifEmpty { "/" })
            if (!uri.rawQuery.isNullOrBlank()) append("?${uri.rawQuery}")
        }

        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), 4500)
            socket.soTimeout = 6000
            val out = socket.getOutputStream()
            val reqHead = buildString {
                append("$method $path HTTP/1.1\r\n")
                append("Host: $host:$port\r\n")
                append("Connection: close\r\n")
                headers.forEach { (k, v) -> append("$k: $v\r\n") }
                if (body != null) append("Content-Length: ${body.size}\r\n")
                append("\r\n")
            }
            out.write(reqHead.toByteArray(Charsets.US_ASCII))
            if (body != null) out.write(body)
            out.flush()

            val buf = ByteArrayOutputStream()
            val tmp = ByteArray(4096)
            val ins = socket.getInputStream()
            while (buf.size() < 512 * 1024) {
                val read = ins.read(tmp)
                if (read <= 0) break
                buf.write(tmp, 0, read)
            }
            val raw = buf.toString("UTF-8")
            val splitIdx = raw.indexOf("\r\n\r\n")
            val headText = if (splitIdx >= 0) raw.substring(0, splitIdx) else raw
            val bodyText = if (splitIdx >= 0) raw.substring(splitIdx + 4) else ""
            val statusCode = headText.lineSequence().firstOrNull()
                ?.split(' ')
                ?.getOrNull(1)
                ?.toIntOrNull()
                ?: 0
            RawHttpResponse(statusCode, bodyText)
        }
    }

    internal suspend fun collectSsdpLocations(
        timeoutMs: Int,
        receivePacket: (DatagramPacket) -> Unit,
    ): LinkedHashSet<String> {
        val locations = LinkedHashSet<String>()
        val deadline = System.currentTimeMillis() + timeoutMs.coerceIn(1000, 6000)
        val recvBuf = ByteArray(4096)
        while (System.currentTimeMillis() < deadline) {
            currentCoroutineContext().ensureActive()
            val packet = DatagramPacket(recvBuf, recvBuf.size)
            try {
                receivePacket(packet)
                val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                parseSsdpLocation(text)?.let { loc ->
                    if (isAllowedLanHttpUrl(loc)) locations.add(loc)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: SocketTimeoutException) {
                // Timeout slice; continue until deadline
            }
        }
        return locations
    }

    internal fun parseSsdpLocation(rawResponse: String): String? {
        for (line in rawResponse.lineSequence()) {
            val idx = line.indexOf(':')
            if (idx <= 0) continue
            val key = line.substring(0, idx).trim()
            if (key.equals("LOCATION", ignoreCase = true)) {
                return line.substring(idx + 1).trim().takeIf { it.isNotEmpty() }
            }
        }
        return null
    }

    internal fun parseDeviceDescriptionXml(locationUrl: String, xml: String): DlnaCastDevice? {
        val friendlyName = extractXmlTag(xml, "friendlyName").orEmpty().ifBlank { "Smart TV" }
        val manufacturer = extractXmlTag(xml, "manufacturer").orEmpty()
        val modelName = extractXmlTag(xml, "modelName").orEmpty()
        val udn = extractXmlTag(xml, "UDN").orEmpty().ifBlank { locationUrl }

        val serviceBlocks = Regex("""<service\b[^>]*>(.*?)</service>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .findAll(xml)
        var controlPath: String? = null
        var connMgrPath: String? = null
        for (match in serviceBlocks) {
            val block = match.groupValues[1]
            if (block.contains("AVTransport", ignoreCase = true) && controlPath.isNullOrBlank()) {
                controlPath = extractXmlTag(block, "controlURL")
            }
            if (block.contains("ConnectionManager", ignoreCase = true) && connMgrPath.isNullOrBlank()) {
                connMgrPath = extractXmlTag(block, "controlURL")
            }
        }
        val rawControl = controlPath?.trim().orEmpty()
        if (rawControl.isEmpty()) return null
        val urlBase = extractXmlTag(xml, "URLBase")?.takeIf { it.isNotBlank() } ?: locationUrl
        val resolvedControl = runCatching {
            URI(urlBase).resolve(rawControl).toString()
        }.getOrNull() ?: return null
        if (!isAllowedLanHttpUrl(resolvedControl)) return null
        val resolvedConnMgr = connMgrPath?.trim()?.takeIf { it.isNotEmpty() }?.let { path ->
            runCatching { URI(urlBase).resolve(path).toString() }.getOrNull()
                ?.takeIf { isAllowedLanHttpUrl(it) }
        }.orEmpty()

        return DlnaCastDevice(
            id = udn,
            name = friendlyName,
            manufacturer = manufacturer,
            modelName = modelName,
            locationUrl = locationUrl,
            controlUrl = resolvedControl,
            connectionManagerControlUrl = resolvedConnMgr,
            profile = CastDeviceAdapter.classifyDevice(friendlyName, manufacturer, modelName),
        )
    }

    internal fun isAllowedLanHttpUrl(url: String): Boolean = runCatching {
        val uri = URI(url)
        uri.scheme.equals("http", ignoreCase = true) && isPrivateLanHost(uri.host.orEmpty())
    }.getOrDefault(false)

    internal fun isPrivateLanHost(host: String): Boolean {
        val clean = host.trim()
        val parts = clean.split('.')
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        val (a, b) = octets[0] to octets[1]
        return a == 10 ||
            (a == 192 && b == 168) ||
            (a == 172 && b in 16..31)
    }

    internal fun formatDlnaRelTime(positionMs: Long): String {
        val totalSec = (positionMs / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }

    private fun extractXmlTag(xml: String, tag: String): String? {
        val regex = Regex("""<$tag\b[^>]*>(.*?)</$tag>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        return regex.find(xml)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun wrapSoapEnvelope(action: String, innerXml: String): String = """
        <?xml version="1.0" encoding="utf-8"?>
        <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
          <s:Body>
            <u:$action xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
              $innerXml
            </u:$action>
          </s:Body>
        </s:Envelope>
    """.trimIndent()

    private fun buildDidlMetadata(title: String, mediaUrl: String, protocolInfo: String): String {
        val safeTitle = escapeXmlForCast(title.ifBlank { "Aperture Video" })
        val safeUrl = escapeXmlForCast(mediaUrl)
        val safeProtocol = escapeXmlForCast(protocolInfo.ifBlank { "http-get:*:video/mp4:*" })
        return """
            <DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/">
              <item id="1" parentID="0" restricted="1">
                <dc:title>$safeTitle</dc:title>
                <upnp:class>object.item.videoItem</upnp:class>
                <res protocolInfo="$safeProtocol">$safeUrl</res>
              </item>
            </DIDL-Lite>
        """.trimIndent()
    }
}

internal fun escapeXmlForCast(raw: String): String = raw
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")
    .replace("'", "&apos;")
