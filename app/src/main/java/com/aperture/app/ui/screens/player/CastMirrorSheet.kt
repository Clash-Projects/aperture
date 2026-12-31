package com.aperture.app.ui.screens.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aperture.app.data.addon.TvTransferSecurity
import com.aperture.app.data.cast.CastDeviceAdapter
import com.aperture.app.data.cast.CastServerSession
import com.aperture.app.data.cast.DlnaCastDevice
import com.aperture.app.data.cast.DlnaCastManager
import com.aperture.app.data.cast.LocalLanMediaServer
import com.aperture.app.domain.model.StreamSource
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.GlassPanel
import com.aperture.app.ui.components.LocalUseGlassUi
import com.aperture.app.ui.theme.ApertureColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

/**
 * Holds an active cast / web-share session so playback controls remain alive
 * after closing the picker dialog.
 */
class ActiveCastController(
    private val okHttpClient: OkHttpClient,
) {
    var activeDevice by mutableStateOf<DlnaCastDevice?>(null)
    var adaptedReason by mutableStateOf("")
    var isRemotePlaying by mutableStateOf(false)
    var mediaServer by mutableStateOf<LocalLanMediaServer?>(null)
    var webSession by mutableStateOf<CastServerSession?>(null)

    val isActive: Boolean get() = activeDevice != null || webSession != null

    fun ensureServer(
        context: Context,
        stream: StreamSource,
        title: String,
        positionMs: Long,
    ): Result<CastServerSession> {
        webSession?.let { return Result.success(it) }
        val server = LocalLanMediaServer(
            context = context.applicationContext,
            sourceUrl = stream.url,
            sourceHeaders = stream.headers,
            title = title,
            initialPositionSec = (positionMs / 1000L).coerceAtLeast(0L),
            baseOkHttpClient = okHttpClient,
        )
        return server.start().onSuccess { sess ->
            mediaServer = server
            webSession = sess
        }
    }

    suspend fun stopAll() {
        val device = activeDevice
        activeDevice = null
        adaptedReason = ""
        isRemotePlaying = false
        if (device != null) {
            runCatching { DlnaCastManager.stop(device) }
        }
        val srv = mediaServer
        mediaServer = null
        webSession = null
        withContext(Dispatchers.IO) { srv?.stop() }
    }

    fun releaseImmediate() {
        activeDevice = null
        adaptedReason = ""
        isRemotePlaying = false
        val srv = mediaServer
        mediaServer = null
        webSession = null
        srv?.stop()
    }
}

@Composable
fun CastMirrorDialog(
    title: String,
    stream: StreamSource?,
    allStreams: List<StreamSource> = emptyList(),
    currentPositionMs: Long,
    controller: ActiveCastController,
    onPauseLocalPlayer: () -> Unit,
    onStatusToast: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val useGlass = LocalUseGlassUi.current

    var devices by remember { mutableStateOf<List<DlnaCastDevice>>(emptyList()) }
    var isScanning by remember { mutableStateOf(false) }
    var isConnecting by remember { mutableStateOf(false) }
    var castError by remember { mutableStateOf<String?>(null) }
    var showQrCode by remember { mutableStateOf(controller.webSession != null) }
    var trackedPositionMs by remember { mutableLongStateOf(currentPositionMs) }

    suspend fun scanDevices() {
        isScanning = true
        castError = null
        devices = DlnaCastManager.discoverDevices(context)
        isScanning = false
    }

    LaunchedEffect(Unit) {
        scanDevices()
    }

    val qrBitmap = remember(controller.webSession?.watchPageUrl) {
        val url = controller.webSession?.watchPageUrl.orEmpty()
        if (url.isNotBlank()) TvTransferSecurity.generateQrBitmap(url, sizePx = 440) else null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (useGlass) ApertureColors.ModalSurface else ApertureColors.CharcoalElevated,
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(ApertureColors.SecondaryContainer),
                ) {
                    Icon(
                        imageVector = if (controller.isActive) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                        contentDescription = null,
                        tint = ApertureColors.AccentWhite,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cast & Mirror",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ApertureColors.TextPrimary,
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodySmall,
                        color = ApertureColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Active cast controls
                val connected = controller.activeDevice
                if (connected != null) {
                    GlassPanel(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Casting to ${connected.name}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = ApertureColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (controller.adaptedReason.isNotBlank()) {
                                Text(
                                    text = "${connected.profile.kind.label} • ${controller.adaptedReason}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ApertureColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = {
                                        val nextPos = (trackedPositionMs - 15_000L).coerceAtLeast(0L)
                                        trackedPositionMs = nextPos
                                        scope.launch {
                                            DlnaCastManager.seekTo(connected, nextPos)
                                        }
                                    },
                                ) {
                                    Icon(Icons.Rounded.Replay10, contentDescription = "Back 15s", tint = ApertureColors.TextPrimary)
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            if (controller.isRemotePlaying) {
                                                DlnaCastManager.pause(connected)
                                                controller.isRemotePlaying = false
                                            } else {
                                                DlnaCastManager.resume(connected)
                                                controller.isRemotePlaying = true
                                            }
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = if (controller.isRemotePlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (controller.isRemotePlaying) "Pause" else "Resume",
                                        tint = ApertureColors.AccentWhite,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val nextPos = trackedPositionMs + 15_000L
                                        trackedPositionMs = nextPos
                                        scope.launch {
                                            DlnaCastManager.seekTo(connected, nextPos)
                                        }
                                    },
                                ) {
                                    Icon(Icons.Rounded.Forward10, contentDescription = "Forward 15s", tint = ApertureColors.TextPrimary)
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            controller.stopAll()
                                            onStatusToast("Stopped casting")
                                        }
                                    },
                                ) {
                                    Icon(Icons.Rounded.Stop, contentDescription = "Stop casting", tint = Color(0xFFFF6B6B))
                                }
                            }
                        }
                    }
                }

                // 1) System Screen Mirror / Wireless Display
                GlassPanel(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable {
                            if (!openWirelessDisplaySettings(context)) {
                                Toast.makeText(
                                    context,
                                    "Wireless Display settings unavailable on this device.",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ScreenShare,
                            contentDescription = null,
                            tint = ApertureColors.AccentWhite,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Screen Mirror / Cast Display",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = ApertureColors.TextPrimary,
                            )
                            Text(
                                text = "Chromecast, Smart View, Miracast, Roku & Fire TV",
                                style = MaterialTheme.typography.bodySmall,
                                color = ApertureColors.TextSecondary,
                            )
                        }
                    }
                }

                // 2) Smart TVs on Wi-Fi (DLNA / UPnP)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Smart TVs on Wi-Fi (DLNA)",
                            style = MaterialTheme.typography.labelLarge,
                            color = ApertureColors.TextPrimary,
                        )
                        IconButton(
                            onClick = { scope.launch { scanDevices() } },
                            enabled = !isScanning && !isConnecting,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Scan again",
                                tint = ApertureColors.TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    if (isScanning || isConnecting) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 8.dp),
                        ) {
                            ApertureLoadingIndicator(size = 20.dp)
                            Text(
                                text = if (isConnecting) "Connecting to TV…" else "Scanning Wi-Fi for Smart TVs…",
                                style = MaterialTheme.typography.bodySmall,
                                color = ApertureColors.TextSecondary,
                            )
                        }
                    } else if (devices.isEmpty()) {
                        Text(
                            text = "No DLNA TVs found on Wi-Fi yet. Make sure both devices are on the same network, or use Screen Mirror / QR Browser Cast below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ApertureColors.TextSecondary,
                        )
                    } else {
                        devices.forEach { device ->
                            GlassPanel(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable(enabled = !isConnecting && stream != null) {
                                        val activeStream = stream ?: return@clickable
                                        scope.launch {
                                            isConnecting = true
                                            castError = null
                                            val plan = CastDeviceAdapter.selectBestStreamForDevice(
                                                currentStream = activeStream,
                                                allStreams = allStreams,
                                                profile = device.profile,
                                            )
                                            val targetUrl: String
                                            val mimeType: String
                                            if (plan.useLocalRelay) {
                                                // Restart relay if adapting switched to a different stream URL
                                                if (controller.webSession != null && controller.mediaServer != null) {
                                                    withContext(Dispatchers.IO) { controller.stopAll() }
                                                }
                                                val srvRes = withContext(Dispatchers.IO) {
                                                    controller.ensureServer(
                                                        context = context,
                                                        stream = plan.stream,
                                                        title = title,
                                                        positionMs = currentPositionMs,
                                                    )
                                                }
                                                val sess = srvRes.getOrElse {
                                                    castError = it.message ?: "Unable to start local cast relay."
                                                    isConnecting = false
                                                    return@launch
                                                }
                                                targetUrl = sess.mediaUrl
                                                mimeType = sess.mimeType
                                            } else {
                                                targetUrl = plan.stream.url
                                                mimeType = plan.mimeType
                                            }

                                            val castRes = DlnaCastManager.castStream(
                                                device = device,
                                                mediaUrl = targetUrl,
                                                title = title,
                                                mimeType = mimeType,
                                                initialPositionMs = if (plan.stream.isLive) 0L else currentPositionMs,
                                            )
                                            isConnecting = false
                                            castRes.onSuccess {
                                                controller.activeDevice = device
                                                controller.adaptedReason = plan.reason
                                                controller.isRemotePlaying = true
                                                trackedPositionMs = currentPositionMs
                                                onPauseLocalPlayer()
                                                onStatusToast("Casting to ${device.name} (${plan.reason})")
                                            }.onFailure { err ->
                                                castError = err.message ?: "Failed to start playback on ${device.name}."
                                            }
                                        }
                                    },
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tv,
                                        contentDescription = null,
                                        tint = ApertureColors.AccentWhite,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = device.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = ApertureColors.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val sub = device.profile.summary.ifBlank {
                                            listOf(device.manufacturer, device.modelName)
                                                .filter { it.isNotBlank() }
                                                .joinToString(" • ")
                                        }
                                        if (sub.isNotBlank()) {
                                            Text(
                                                text = sub,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = ApertureColors.TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3) Web Browser Cast (QR code)
                if (stream != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    castError = null
                                    val res = withContext(Dispatchers.IO) {
                                        controller.ensureServer(
                                            context = context,
                                            stream = stream,
                                            title = title,
                                            positionMs = currentPositionMs,
                                        )
                                    }
                                    res.onSuccess {
                                        showQrCode = true
                                    }.onFailure { err ->
                                        castError = err.message ?: "Unable to start browser cast server."
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Web / QR Cast", maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, title)
                                    putExtra(Intent.EXTRA_TEXT, controller.webSession?.mediaUrl ?: stream.url)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(sendIntent, "Cast with app"))
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Cast App", maxLines = 1)
                        }
                    }

                    val sess = controller.webSession
                    if (showQrCode && sess != null) {
                        GlassPanel(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Scan on any TV, laptop, or tablet on same Wi-Fi",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ApertureColors.TextSecondary,
                                )
                                if (qrBitmap != null) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color.White,
                                    ) {
                                        Image(
                                            bitmap = qrBitmap.asImageBitmap(),
                                            contentDescription = "Browser cast QR code",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .size(164.dp)
                                                .padding(8.dp),
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = sess.watchPageUrl,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = ApertureColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("Aperture Cast URL", sess.watchPageUrl))
                                            Toast.makeText(context, "Cast link copied", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy link", tint = ApertureColors.AccentWhite, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                if (!castError.isNullOrBlank()) {
                    Text(
                        text = castError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFF8A8A),
                    )
                }
            }
        },
        confirmButton = {
            if (controller.webSession != null && controller.activeDevice == null) {
                Button(
                    onClick = {
                        scope.launch {
                            controller.stopAll()
                            showQrCode = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ApertureColors.SecondaryContainer),
                ) {
                    Text("Stop Server", color = ApertureColors.TextPrimary)
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("Done", color = ApertureColors.AccentWhite)
                }
            }
        },
    )
}

fun openWirelessDisplaySettings(context: Context): Boolean {
    val candidates = listOf(
        Intent(Settings.ACTION_CAST_SETTINGS),
        Intent("android.settings.WIFI_DISPLAY_SETTINGS"),
        Intent().setComponent(
            ComponentName("com.samsung.android.smartmirroring", "com.samsung.android.smartmirroring.CastingDialog"),
        ),
        Intent().setComponent(
            ComponentName("com.miui.wfd", "com.miui.wfd.WfdActivity"),
        ),
        Intent(Settings.ACTION_DISPLAY_SETTINGS),
    )
    for (intent in candidates) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val launched = runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (launched) return true
    }
    return false
}
