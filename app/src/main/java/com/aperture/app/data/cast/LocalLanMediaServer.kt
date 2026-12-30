package com.aperture.app.data.cast

import android.content.Context
import android.net.Uri
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

data class CastByteRange(
    val start: Long,
    val endInclusive: Long,
)

data class CastServerSession(
    val lanIp: String,
    val port: Int,
    val token: String,
    val mediaUrl: String,
    val watchPageUrl: String,
    val mimeType: String,
)

/**
 * Lightweight single-session local LAN HTTP server for casting:
 *  - Local downloaded video files (`file://`, `content://`) with full HTTP 206 byte-range seeking
 *  - Header-protected remote streams (proxies custom Referer/Origin/User-Agent/Cookie headers)
 *  - A sleek fullscreen HTML5 watch page at `/cast/<token>/watch` for browser/QR casting
 *
 * Uses a random 128-bit session token per cast and shuts down cleanly when casting stops.
 */
class LocalLanMediaServer(
    private val context: Context,
    private val sourceUrl: String,
    private val sourceHeaders: Map<String, String>,
    private val title: String,
    private val initialPositionSec: Long = 0L,
    baseOkHttpClient: OkHttpClient,
) {
    private val running = AtomicBoolean(false)
    private val lifecycleLock = Any()
    private val executor = Executors.newFixedThreadPool(8)
    private val proxyClient: OkHttpClient = buildProxyClient(baseOkHttpClient)
    private val activeCalls = Collections.newSetFromMap(ConcurrentHashMap<Call, Boolean>())

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    var session: CastServerSession? = null
        private set

    fun start(): Result<CastServerSession> = synchronized(lifecycleLock) {
        val existing = session
        if (running.get() && existing != null) return Result.success(existing)
        val lanIp = findLocalLanIpv4()
            ?: return Result.failure(IllegalStateException("Connect to Wi-Fi to cast on your local network."))
        return runCatching {
            val socket = ServerSocket(0)
            serverSocket = socket
            val port = socket.localPort
            val token = generateToken()
            val mimeType = inferVideoMimeType(sourceUrl)
            val ext = inferExtension(mimeType, sourceUrl)
            val mediaUrl = "http://$lanIp:$port/cast/$token/media.$ext"
            val watchPageUrl = "http://$lanIp:$port/cast/$token/watch"
            val created = CastServerSession(
                lanIp = lanIp,
                port = port,
                token = token,
                mediaUrl = mediaUrl,
                watchPageUrl = watchPageUrl,
                mimeType = mimeType,
            )
            session = created
            running.set(true)
            executor.execute { acceptLoop(socket, token, mimeType) }
            created
        }.onFailure {
            stop()
        }
    }

    fun stop() = synchronized(lifecycleLock) {
        running.set(false)
        session = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        executor.shutdownNow()
        activeCalls.forEach { call -> runCatching { call.cancel() } }
        activeCalls.clear()
    }

    private fun acceptLoop(socket: ServerSocket, token: String, mimeType: String) {
        while (running.get() && !socket.isClosed) {
            val client = try {
                socket.accept()
            } catch (_: Throwable) {
                break
            }
            try {
                executor.execute { handleClient(client, token, mimeType) }
            } catch (_: java.util.concurrent.RejectedExecutionException) {
                runCatching { client.close() }
                break
            }
        }
    }

    private fun handleClient(client: Socket, token: String, mimeType: String) {
        client.use { sock ->
            runCatching {
                sock.soTimeout = 120_000
                runCatching { sock.tcpNoDelay = true }
                runCatching { sock.sendBufferSize = 512 * 1024 }
                val input = BufferedInputStream(sock.getInputStream(), 32 * 1024)
                val output = BufferedOutputStream(sock.getOutputStream(), STREAM_BUFFER_BYTES)
                val requestLine = readLineAscii(input) ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) return
                val method = parts[0].uppercase(Locale.ROOT)
                val rawPath = parts[1].substringBefore('?')

                val headers = mutableMapOf<String, String>()
                while (true) {
                    val line = readLineAscii(input) ?: break
                    if (line.isEmpty()) break
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        headers[line.substring(0, colon).trim().lowercase(Locale.ROOT)] =
                            line.substring(colon + 1).trim()
                    }
                }

                val expectedPrefix = "/cast/$token/"
                if (!rawPath.startsWith(expectedPrefix)) {
                    writeSimpleResponse(output, 404, "Not Found", "text/plain", "Not found".toByteArray())
                    return
                }
                val route = rawPath.removePrefix(expectedPrefix)
                when {
                    route == "watch" -> {
                        val html = buildWatchPageHtml(
                            title = title,
                            mediaUrl = "media.${inferExtension(mimeType, sourceUrl)}",
                            mimeType = mimeType,
                            startSec = initialPositionSec,
                        )
                        writeSimpleResponse(output, 200, "OK", "text/html; charset=utf-8", html.toByteArray(Charsets.UTF_8))
                    }
                    route.startsWith("media.") -> {
                        val rangeHeader = headers["range"]
                        if (isLocalSource(sourceUrl)) {
                            serveLocalMedia(output, method, mimeType, rangeHeader)
                        } else {
                            proxyRemoteMedia(output, method, mimeType, rangeHeader)
                        }
                    }
                    else -> {
                        writeSimpleResponse(output, 404, "Not Found", "text/plain", "Not found".toByteArray())
                    }
                }
                output.flush()
            }
        }
    }

    private fun serveLocalMedia(
        output: BufferedOutputStream,
        method: String,
        mimeType: String,
        rangeHeader: String?,
    ) {
        val uri = Uri.parse(sourceUrl)
        val file = when (uri.scheme?.lowercase(Locale.ROOT)) {
            "file", null -> uri.path?.let { File(it) }
            else -> null
        }

        if (file != null && file.exists() && file.isFile) {
            val totalLen = file.length()
            val range = rangeHeader?.let { parseByteRange(it, totalLen) }
            if (range != null) {
                val len = (range.endInclusive - range.start) + 1L
                val head = buildString {
                    append("HTTP/1.1 206 Partial Content\r\n")
                    append("Content-Type: $mimeType\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("Content-Range: bytes ${range.start}-${range.endInclusive}/$totalLen\r\n")
                    append("Content-Length: $len\r\n")
                    append("Access-Control-Allow-Origin: *\r\n")
                    append("Connection: close\r\n\r\n")
                }
                output.write(head.toByteArray(Charsets.US_ASCII))
                if (method != "HEAD") {
                    RandomAccessFile(file, "r").use { raf ->
                        raf.seek(range.start)
                        val buf = ByteArray(STREAM_BUFFER_BYTES)
                        var remaining = len
                        while (remaining > 0L && running.get()) {
                            val toRead = minOf(buf.size.toLong(), remaining).toInt()
                            val read = raf.read(buf, 0, toRead)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            remaining -= read
                        }
                    }
                }
            } else {
                val head = buildString {
                    append("HTTP/1.1 200 OK\r\n")
                    append("Content-Type: $mimeType\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("Content-Length: $totalLen\r\n")
                    append("Access-Control-Allow-Origin: *\r\n")
                    append("Connection: close\r\n\r\n")
                }
                output.write(head.toByteArray(Charsets.US_ASCII))
                if (method != "HEAD") {
                    FileInputStream(file).use { fis ->
                        val buf = ByteArray(STREAM_BUFFER_BYTES)
                        while (running.get()) {
                            val read = fis.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                        }
                    }
                }
            }
            return
        }

        // content:// fallback (streamed sequentially)
        val inputStream = context.contentResolver.openInputStream(uri)
        if (inputStream == null) {
            writeSimpleResponse(output, 404, "Not Found", "text/plain", "Local file unavailable".toByteArray())
            return
        }
        inputStream.use { ins ->
            val head = buildString {
                append("HTTP/1.1 200 OK\r\n")
                append("Content-Type: $mimeType\r\n")
                append("Access-Control-Allow-Origin: *\r\n")
                append("Connection: close\r\n\r\n")
            }
            output.write(head.toByteArray(Charsets.US_ASCII))
            if (method != "HEAD") {
                val buf = ByteArray(STREAM_BUFFER_BYTES)
                while (running.get()) {
                    val read = ins.read(buf)
                    if (read <= 0) break
                    output.write(buf, 0, read)
                }
            }
        }
    }

    private fun proxyRemoteMedia(
        output: BufferedOutputStream,
        method: String,
        mimeType: String,
        rangeHeader: String?,
    ) {
        val reqBuilder = Request.Builder().url(sourceUrl)
        sourceHeaders.forEach { (k, v) ->
            if (!k.equals("host", ignoreCase = true) && !k.equals("content-length", ignoreCase = true)) {
                reqBuilder.header(k, v)
            }
        }
        if (!rangeHeader.isNullOrBlank()) {
            reqBuilder.header("Range", rangeHeader)
        }
        if (method == "HEAD") {
            reqBuilder.head()
        } else {
            reqBuilder.get()
        }

        val call = proxyClient.newCall(reqBuilder.build())
        activeCalls.add(call)
        try {
            call.execute().use { resp ->
                val statusCode = resp.code
                val statusMsg = resp.message.ifBlank { if (statusCode == 206) "Partial Content" else "OK" }
                val resolvedType = resp.header("Content-Type")?.takeIf { it.isNotBlank() } ?: mimeType
                val contentLen = resp.header("Content-Length")
                val contentRange = resp.header("Content-Range")
                val acceptRanges = resp.header("Accept-Ranges")
                val head = buildString {
                    append("HTTP/1.1 $statusCode $statusMsg\r\n")
                    append("Content-Type: $resolvedType\r\n")
                    if (!contentLen.isNullOrBlank()) append("Content-Length: $contentLen\r\n")
                    if (!contentRange.isNullOrBlank()) append("Content-Range: $contentRange\r\n")
                    append("Accept-Ranges: ${acceptRanges?.takeIf { it.isNotBlank() } ?: "bytes"}\r\n")
                    append("Cache-Control: no-store\r\n")
                    append("Access-Control-Allow-Origin: *\r\n")
                    append("Connection: close\r\n\r\n")
                }
                output.write(head.toByteArray(Charsets.US_ASCII))
                output.flush()
                if (method != "HEAD") {
                    val body = resp.body?.byteStream() ?: return
                    val buf = ByteArray(STREAM_BUFFER_BYTES)
                    while (running.get()) {
                        val read = body.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                    }
                }
            }
        } finally {
            activeCalls.remove(call)
        }
    }

    private fun writeSimpleResponse(
        output: BufferedOutputStream,
        code: Int,
        reason: String,
        contentType: String,
        body: ByteArray,
    ) {
        val head = buildString {
            append("HTTP/1.1 $code $reason\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(head.toByteArray(Charsets.US_ASCII))
        output.write(body)
    }

    private fun readLineAscii(input: BufferedInputStream): String? {
        val out = ByteArrayOutputStream()
        var sawByte = false
        while (out.size() < 8192) {
            val b = input.read()
            if (b == -1) return if (sawByte) out.toString("US-ASCII") else null
            sawByte = true
            if (b == '\n'.code) break
            if (b != '\r'.code) out.write(b)
        }
        return out.toString("US-ASCII")
    }

    companion object {
        private const val STREAM_BUFFER_BYTES = 256 * 1024

        internal fun buildProxyClient(baseOkHttpClient: OkHttpClient): OkHttpClient =
            baseOkHttpClient.newBuilder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .followRedirects(true)
                .build()

        fun isLocalSource(url: String): Boolean {
            val lower = url.trim().lowercase(Locale.ROOT)
            return lower.startsWith("file://") || lower.startsWith("content://") || lower.startsWith("/")
        }

        fun generateToken(): String {
            val bytes = ByteArray(16)
            SecureRandom().nextBytes(bytes)
            return bytes.joinToString("") { "%02x".format(it) }
        }

        fun parseByteRange(header: String, totalLength: Long): CastByteRange? {
            if (totalLength <= 0L) return null
            val trimmed = header.trim()
            if (!trimmed.startsWith("bytes=", ignoreCase = true)) return null
            val spec = trimmed.substringAfter('=').substringBefore(',').trim()
            val dash = spec.indexOf('-')
            if (dash < 0) return null
            val startStr = spec.substring(0, dash).trim()
            val endStr = spec.substring(dash + 1).trim()
            if (startStr.isEmpty()) {
                val suffix = endStr.toLongOrNull() ?: return null
                if (suffix <= 0L) return null
                val start = (totalLength - suffix).coerceAtLeast(0L)
                return CastByteRange(start, totalLength - 1L)
            }
            val start = startStr.toLongOrNull() ?: return null
            if (start < 0L || start >= totalLength) return null
            val end = if (endStr.isEmpty()) {
                totalLength - 1L
            } else {
                (endStr.toLongOrNull() ?: return null).coerceAtMost(totalLength - 1L)
            }
            if (end < start) return null
            return CastByteRange(start, end)
        }

        fun inferVideoMimeType(url: String): String {
            val clean = url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
            return when {
                clean.endsWith(".m3u8") -> "application/vnd.apple.mpegurl"
                clean.endsWith(".mpd") -> "application/dash+xml"
                clean.endsWith(".mkv") -> "video/x-matroska"
                clean.endsWith(".webm") -> "video/webm"
                clean.endsWith(".ts") -> "video/mp2t"
                else -> "video/mp4"
            }
        }

        private fun inferExtension(mimeType: String, url: String): String = when {
            mimeType.contains("mpegurl") || url.contains(".m3u8", ignoreCase = true) -> "m3u8"
            mimeType.contains("dash") || url.contains(".mpd", ignoreCase = true) -> "mpd"
            mimeType.contains("matroska") -> "mkv"
            mimeType.contains("webm") -> "webm"
            mimeType.contains("mp2t") -> "ts"
            else -> "mp4"
        }

        fun findLocalLanIpv4(): String? = runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            val candidates = mutableListOf<String>()
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                for (addr in iface.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        val ip = addr.hostAddress.orEmpty()
                        if (ip.isNotBlank()) candidates.add(ip)
                    }
                }
            }
            candidates.firstOrNull { it.startsWith("192.168.") }
                ?: candidates.firstOrNull { it.startsWith("10.") }
                ?: candidates.firstOrNull()
        }.getOrNull()

        private fun buildWatchPageHtml(
            title: String,
            mediaUrl: String,
            mimeType: String,
            startSec: Long,
        ): String {
            val safeTitle = escapeXmlForCast(title.ifBlank { "Aperture Cast" })
            val isHls = mimeType.contains("mpegurl")
            val hlsScript = if (isHls) {
                """<p style="color:#a0a6b3;font-size:13px">HLS stream — native playback works on Safari, Smart TVs, and modern mobile browsers.</p>"""
            } else {
                ""
            }
            return """
                <!doctype html>
                <html lang="en">
                <head>
                  <meta charset="utf-8" />
                  <meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover" />
                  <title>$safeTitle</title>
                  <style>
                    html,body{margin:0;padding:0;height:100%;background:#090a0e;color:#fff;font-family:system-ui,-apple-system,sans-serif;overflow:hidden}
                    .wrap{display:flex;flex-direction:column;height:100%;align-items:center;justify-content:center;gap:12px;padding:12px;box-sizing:border-box}
                    h1{font-size:clamp(14px,2.2vw,22px);font-weight:600;margin:0;text-align:center;max-width:92vw;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
                    .hint{color:#9ca3af;font-size:12px;text-align:center}
                    video{width:100%;max-width:96vw;max-height:82vh;background:#000;border-radius:12px;outline:none}
                    @media (min-width:1200px){h1{font-size:24px} video{max-height:86vh;border-radius:16px}}
                  </style>
                </head>
                <body>
                  <div class="wrap">
                    <h1>$safeTitle</h1>
                    <video id="v" controls autoplay playsinline src="$mediaUrl"></video>
                    <div id="hint" class="hint">Space: Play/Pause · ←/→: ±10s · F: Fullscreen · M: Mute</div>
                    $hlsScript
                  </div>
                  <script>
                    const v=document.getElementById('v');
                    const hint=document.getElementById('hint');
                    const start=${startSec.coerceAtLeast(0L)};
                    if(start>2){v.addEventListener('loadedmetadata',()=>{try{v.currentTime=start;}catch(_){}},{once:true});}
                    if(window.matchMedia('(pointer:coarse)').matches){hint.style.display='none';}
                    v.addEventListener('error',()=>{hint.style.display='block';hint.textContent='Format not natively supported by this browser. Try MP4 or an external player.';});
                    document.addEventListener('keydown',(e)=>{
                      if(e.code==='Space'){e.preventDefault();v.paused?v.play():v.pause();}
                      else if(e.code==='ArrowRight'){v.currentTime=Math.min(v.duration||1e9,v.currentTime+10);}
                      else if(e.code==='ArrowLeft'){v.currentTime=Math.max(0,v.currentTime-10);}
                      else if(e.key==='f'||e.key==='F'){if(document.fullscreenElement){document.exitFullscreen();}else if(v.requestFullscreen){v.requestFullscreen();}}
                      else if(e.key==='m'||e.key==='M'){v.muted=!v.muted;}
                    });
                  </script>
                </body>
                </html>
            """.trimIndent()
        }
    }
}
