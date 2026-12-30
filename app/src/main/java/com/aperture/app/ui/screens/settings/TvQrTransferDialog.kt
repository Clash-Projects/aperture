package com.aperture.app.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aperture.app.data.addon.TvTransferPhase
import com.aperture.app.data.addon.TvTransferSecurity
import com.aperture.app.data.addon.TvTransferState
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.GlassPanel
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.LocalUseGlassUi
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.theme.ApertureColors

@Composable
fun TvQrTransferDialog(
    state: TvTransferState,
    onStartOrRestart: () -> Unit,
    onStop: () -> Unit,
    onDismiss: () -> Unit,
    onApproveNative: () -> Unit = {},
    onSkipNative: () -> Unit = {},
    onSendLogs: () -> Unit = {},
) {
    val useGlass = LocalUseGlassUi.current
    val isTv = LocalIsTv.current
    val approveFocusRequester = remember { FocusRequester() }
    val doneFocusRequester = remember { FocusRequester() }

    DisposableEffect(Unit) {
        onStartOrRestart()
        onDispose {
            onStop()
        }
    }

    LaunchedEffect(state.pendingNativeItems.size) {
        if (isTv && state.pendingNativeItems.isNotEmpty() && !state.isApprovingNative) {
            runCatching { approveFocusRequester.requestFocus() }
        }
    }

    val qrBitmap = remember(state.serverUrl) {
        if (state.serverUrl.isNotBlank()) {
            TvTransferSecurity.generateQrBitmap(state.serverUrl, sizePx = 600)
        } else {
            null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = if (useGlass) ApertureColors.ModalSurface else ApertureColors.CharcoalElevated,
            border = BorderStroke(1.dp, ApertureColors.GlassBorder),
            modifier = Modifier
                .fillMaxWidth(if (isTv) 0.86f else 0.94f)
                .widthIn(max = if (isTv) 860.dp else 500.dp)
                .heightIn(max = if (isTv) 620.dp else 720.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isTv) 28.dp else 20.dp, vertical = if (isTv) 22.dp else 18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(ApertureColors.SecondaryContainer),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tv,
                            contentDescription = null,
                            tint = ApertureColors.AccentWhite,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Link to TV",
                            style = if (isTv) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = ApertureColors.TextPrimary,
                        )
                        Text(
                            text = "Open Aperture on your phone → Settings → Link to TV, or scan the QR code",
                            style = MaterialTheme.typography.bodySmall,
                            color = ApertureColors.TextTertiary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .apertureFocusRing(CircleShape)
                            .testTag("qr_transfer_header_close"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = ApertureColors.TextSecondary,
                        )
                    }
                }

                when (state.phase) {
                    TvTransferPhase.ERROR -> {
                        GlassPanel(
                            shape = RoundedCornerShape(20.dp),
                            borderColor = Color(0xFFFF8E8E).copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WifiOff,
                                    contentDescription = null,
                                    tint = Color(0xFFFF8E8E),
                                    modifier = Modifier.size(36.dp),
                                )
                                Text(
                                    text = state.errorMessage
                                        ?: "Connect to a Wi-Fi network to start Link to TV.",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = ApertureColors.TextPrimary,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }

                    TvTransferPhase.STOPPED -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(ApertureColors.DockSurface),
                        ) {
                            ApertureLoadingIndicator(
                                size = 44.dp,
                                color = ApertureColors.AccentWhite,
                            )
                        }
                    }

                    else -> {
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f, fill = false)) {
                            val useSideBySide = maxWidth >= 560.dp || isTv

                            val qrColumn: @Composable (Modifier) -> Unit = { mod ->
                                Column(
                                    modifier = mod,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    if (qrBitmap != null) {
                                        Surface(
                                            shape = RoundedCornerShape(22.dp),
                                            color = Color.White,
                                            border = BorderStroke(1.dp, ApertureColors.GlassBorder),
                                            modifier = Modifier
                                                .size(if (useSideBySide) 216.dp else 196.dp)
                                                .testTag("qr_transfer_image_card"),
                                        ) {
                                            Image(
                                                bitmap = qrBitmap.asImageBitmap(),
                                                contentDescription = "QR code to send addons from phone",
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(12.dp),
                                            )
                                        }
                                    }
                                    if (state.shortHostLabel.isNotBlank()) {
                                        GlassPanel(
                                            shape = RoundedCornerShape(12.dp),
                                            borderColor = ApertureColors.GlassBorder.copy(alpha = 0.55f),
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = "Local Wi-Fi address",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ApertureColors.TextTertiary,
                                                )
                                                Text(
                                                    text = state.shortHostLabel,
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        fontFamily = FontFamily.Monospace,
                                                    ),
                                                    color = ApertureColors.TextPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            val infoColumn: @Composable (Modifier) -> Unit = { mod ->
                                Column(
                                    modifier = mod
                                        .heightIn(max = if (useSideBySide) 400.dp else 320.dp)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    // Prominent 6-digit pairing code card
                                    if (state.formattedCode.isNotBlank()) {
                                        GlassPanel(
                                            shape = RoundedCornerShape(20.dp),
                                            borderColor = ApertureColors.AccentWhite.copy(alpha = 0.28f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("tv_link_pairing_code_card"),
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 18.dp, vertical = 14.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Text(
                                                    text = "PAIRING CODE",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    letterSpacing = 1.6.sp,
                                                    color = ApertureColors.TextTertiary,
                                                )
                                                Text(
                                                    text = state.formattedCode,
                                                    style = MaterialTheme.typography.displaySmall.copy(
                                                        fontFamily = FontFamily.Monospace,
                                                        fontWeight = FontWeight.Bold,
                                                        letterSpacing = 4.sp,
                                                    ),
                                                    color = ApertureColors.AccentWhite,
                                                    maxLines = 1,
                                                    modifier = Modifier.testTag("tv_link_pairing_code_text"),
                                                )
                                                Text(
                                                    text = "Same Wi-Fi required • Expires when closed",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ApertureColors.TextTertiary,
                                                    textAlign = TextAlign.Center,
                                                )
                                            }
                                        }
                                    }

                                    // Live phase status badge
                                    val statusColor = when (state.phase) {
                                        TvTransferPhase.CONNECTED,
                                        TvTransferPhase.PREVIEWING,
                                        TvTransferPhase.INSTALLING -> Color(0xFFA7D8FF)
                                        TvTransferPhase.INSTALLED -> Color(0xFF8CF0B2)
                                        TvTransferPhase.ERROR -> Color(0xFFFF8E8E)
                                        else -> ApertureColors.TextSecondary
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = statusColor.copy(alpha = 0.14f),
                                        border = BorderStroke(0.75.dp, statusColor.copy(alpha = 0.38f)),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                imageVector = when (state.phase) {
                                                    TvTransferPhase.INSTALLED -> Icons.Rounded.CheckCircle
                                                    TvTransferPhase.CONNECTED,
                                                    TvTransferPhase.PREVIEWING,
                                                    TvTransferPhase.INSTALLING -> Icons.Rounded.PhoneAndroid
                                                    TvTransferPhase.ERROR -> Icons.Rounded.ErrorOutline
                                                    else -> Icons.Rounded.QrCode2
                                                },
                                                contentDescription = null,
                                                tint = statusColor,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                text = state.statusDetail.ifBlank { "Waiting for phone..." },
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Medium,
                                                color = statusColor,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }

                                    // Transfer progress bar
                                    if (state.phase == TvTransferPhase.INSTALLING && state.transferProgressText.isNotBlank()) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            LinearProgressIndicator(
                                                progress = { state.transferProgressFraction.coerceIn(0f, 1f) },
                                                color = ApertureColors.AccentWhite,
                                                trackColor = Color.White.copy(alpha = 0.14f),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(6.dp)
                                                    .clip(RoundedCornerShape(50)),
                                            )
                                            Text(
                                                text = state.transferProgressText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ApertureColors.TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }

                                    // Native (.cs3) consent approval card
                                    if (state.pendingNativeItems.isNotEmpty()) {
                                        GlassPanel(
                                            shape = RoundedCornerShape(18.dp),
                                            borderColor = Color(0xFFFBBF24).copy(alpha = 0.55f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("tv_link_native_consent_card"),
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Security,
                                                        contentDescription = null,
                                                        tint = Color(0xFFFBBF24),
                                                        modifier = Modifier.size(20.dp),
                                                    )
                                                    Text(
                                                        text = "Approve ${state.pendingNativeItems.size} .cs3 extension package(s)",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = ApertureColors.TextPrimary,
                                                    )
                                                }
                                                Text(
                                                    text = "These packages run compiled code inside Aperture (not sandboxed). Only install extensions you trust from your phone.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ApertureColors.TextSecondary,
                                                )
                                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    state.pendingNativeItems.take(6).forEach { pending ->
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically,
                                                        ) {
                                                            Text(
                                                                text = "${pending.name} v${pending.version}",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = ApertureColors.TextPrimary,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                modifier = Modifier.weight(1f),
                                                            )
                                                            Spacer(Modifier.width(8.dp))
                                                            Text(
                                                                text = "${pending.sha256Short}…",
                                                                style = MaterialTheme.typography.labelSmall.copy(
                                                                    fontFamily = FontFamily.Monospace,
                                                                ),
                                                                color = ApertureColors.TextTertiary,
                                                            )
                                                        }
                                                    }
                                                    if (state.pendingNativeItems.size > 6) {
                                                        Text(
                                                            text = "+${state.pendingNativeItems.size - 6} more package(s)",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = ApertureColors.TextTertiary,
                                                        )
                                                    }
                                                }
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .focusGroup(),
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                ) {
                                                    OutlinedButton(
                                                        onClick = onSkipNative,
                                                        enabled = !state.isApprovingNative,
                                                        border = BorderStroke(0.75.dp, ApertureColors.GlassBorder),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .apertureFocusRing(RoundedCornerShape(50))
                                                            .testTag("tv_link_native_skip_button"),
                                                    ) {
                                                        Text("Skip", color = ApertureColors.TextPrimary)
                                                    }
                                                    Button(
                                                        onClick = onApproveNative,
                                                        enabled = !state.isApprovingNative,
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = ApertureColors.AccentWhite,
                                                            contentColor = ApertureColors.OnAccent,
                                                        ),
                                                        modifier = Modifier
                                                            .weight(1.4f)
                                                            .focusRequester(approveFocusRequester)
                                                            .apertureFocusRing(RoundedCornerShape(50))
                                                            .testTag("tv_link_native_approve_button"),
                                                    ) {
                                                        Text(
                                                            text = if (state.isApprovingNative) "Installing…" else "Install on TV",
                                                            fontWeight = FontWeight.SemiBold,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Installed items list
                                    if (state.installedItems.isNotEmpty()) {
                                        GlassPanel(
                                            shape = RoundedCornerShape(16.dp),
                                            borderColor = Color(0xFF8CF0B2).copy(alpha = 0.35f),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Text(
                                                    text = "Added to TV (${state.installedItems.size})",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color(0xFF8CF0B2),
                                                )
                                                state.installedItems.reversed().take(8).forEach { item ->
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically,
                                                    ) {
                                                        Text(
                                                            text = item.name,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = ApertureColors.TextPrimary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f),
                                                        )
                                                        Spacer(Modifier.width(8.dp))
                                                        val suffix = buildString {
                                                            if (item.isNativePackage) append("CS3 • ")
                                                            append("${item.providerCount} src")
                                                            if (item.language.isNotBlank()) {
                                                                append(" • ${item.language.uppercase()}")
                                                            }
                                                            if (!item.enabled) append(" • Off")
                                                        }
                                                        Text(
                                                            text = suffix,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = ApertureColors.TextTertiary,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (useSideBySide) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    qrColumn(Modifier.width(236.dp))
                                    infoColumn(Modifier.weight(1f))
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState()),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    qrColumn(Modifier.fillMaxWidth())
                                    infoColumn(Modifier.fillMaxWidth())
                                }
                            }
                        }
                    }
                }

                if (state.logTransferStatus.isNotBlank()) {
                    Text(
                        text = state.logTransferStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.logTransferSentCount > 0) Color(0xFF8CF0B2) else ApertureColors.TextSecondary,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.End,
                    )
                }

                // Bottom action row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.phase != TvTransferPhase.STOPPED && state.phase != TvTransferPhase.ERROR) {
                        OutlinedButton(
                            onClick = onSendLogs,
                            border = BorderStroke(0.75.dp, ApertureColors.GlassBorder),
                            modifier = Modifier
                                .apertureFocusRing(shape = RoundedCornerShape(50))
                                .testTag("qr_transfer_send_logs_button"),
                        ) {
                            Text(
                                text = if (state.connectedCount > 0) "Send logs to mobile" else "Prepare logs",
                                color = ApertureColors.TextPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onStartOrRestart,
                        border = BorderStroke(0.75.dp, ApertureColors.GlassBorder),
                        modifier = Modifier
                            .apertureFocusRing(shape = RoundedCornerShape(50))
                            .testTag("qr_transfer_regenerate_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = ApertureColors.TextPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (state.phase == TvTransferPhase.ERROR) "Retry" else "New Code",
                            color = ApertureColors.TextPrimary,
                        )
                    }
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ApertureColors.AccentWhite,
                            contentColor = ApertureColors.OnAccent,
                        ),
                        modifier = Modifier
                            .focusRequester(doneFocusRequester)
                            .apertureFocusRing(shape = RoundedCornerShape(50))
                            .testTag("qr_transfer_close_button"),
                    ) {
                        Text("Done", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
