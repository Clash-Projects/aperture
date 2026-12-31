package com.aperture.app.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aperture.app.data.addon.TvDownloadedLogFile
import com.aperture.app.data.addon.TvPairedSession
import com.aperture.app.data.addon.TvPushProgress
import com.aperture.app.data.addon.TvPushSummary
import com.aperture.app.data.addon.TvTransferSecurity
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.ui.components.GlassPanel
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.LocalUiStyle
import com.aperture.app.ui.components.LocalUseGlassUi
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.theme.ApertureColors

data class LinkToTvUiState(
    val isPairing: Boolean = false,
    val isSending: Boolean = false,
    val isDownloadingLogs: Boolean = false,
    val pairedSession: TvPairedSession? = null,
    val progress: TvPushProgress? = null,
    val summary: TvPushSummary? = null,
    val downloadedLog: TvDownloadedLogFile? = null,
    val lastHandledLogSeq: Long = 0L,
    val errorMessage: String? = null,
)

@Composable
fun LinkToTvDialog(
    addonCount: Int,
    repoCount: Int,
    nativeAddonCount: Int,
    uiState: LinkToTvUiState,
    onPair: (code: String, manualAddress: String) -> Unit = { _, _ -> },
    onSendAddons: (code: String, manualAddress: String) -> Unit,
    onDownloadLogs: () -> Unit = {},
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val useGlass = LocalUseGlassUi.current
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val isTv = LocalIsTv.current
    val scheme = MaterialTheme.colorScheme
    var codeInput by remember { mutableStateOf("") }
    var showManualAddress by remember { mutableStateOf(false) }
    var manualAddress by remember { mutableStateOf("") }
    val normalizedCode = TvTransferSecurity.normalizePairingCode(codeInput)
    val isBusy = uiState.isPairing || uiState.isSending || uiState.isDownloadingLogs
    val canPair = normalizedCode.length == 6 && !isBusy
    val canSubmit = canPair && (addonCount > 0 || repoCount > 0)

    Dialog(
        onDismissRequest = { if (!uiState.isSending) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ApertureColors.PureBlack)
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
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
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (isExpressive) scheme.primaryContainer else ApertureColors.SecondaryContainer),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CastConnected,
                            contentDescription = null,
                            tint = if (isExpressive) scheme.onPrimaryContainer else ApertureColors.AccentWhite,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Link to TV",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = ApertureColors.TextPrimary,
                        )
                        Text(
                            text = "Enter the 6-digit code shown on your TV",
                            style = MaterialTheme.typography.bodySmall,
                            color = ApertureColors.TextTertiary,
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        enabled = !uiState.isSending,
                        modifier = Modifier.apertureFocusRing(CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = ApertureColors.TextSecondary,
                        )
                    }
                }

                // Inventory summary
                if (isExpressive) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = scheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tv,
                                contentDescription = null,
                                tint = scheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                val summaryLine = buildString {
                                    append("$addonCount addon${if (addonCount == 1) "" else "s"}")
                                    if (nativeAddonCount > 0) append(" ($nativeAddonCount .cs3)")
                                    if (repoCount > 0) append(" • $repoCount repo${if (repoCount == 1) "" else "s"}")
                                }
                                Text(
                                    text = summaryLine,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSurface,
                                )
                                Text(
                                    text = if (addonCount == 0 && repoCount == 0) {
                                        "Install addons on this device first to transfer them."
                                    } else {
                                        "Transfers every addon, repo, language setting, and .cs3 package over Wi-Fi."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    GlassPanel(
                        shape = RoundedCornerShape(16.dp),
                        borderColor = ApertureColors.GlassBorderSubtle,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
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
                                val summaryLine = buildString {
                                    append("$addonCount addon${if (addonCount == 1) "" else "s"}")
                                    if (nativeAddonCount > 0) append(" ($nativeAddonCount .cs3)")
                                    if (repoCount > 0) append(" • $repoCount repo${if (repoCount == 1) "" else "s"}")
                                }
                                Text(
                                    text = summaryLine,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ApertureColors.TextPrimary,
                                )
                                Text(
                                    text = if (addonCount == 0 && repoCount == 0) {
                                        "Install addons on this device first to transfer them."
                                    } else {
                                        "Transfers every addon, repo, language setting, and .cs3 package over Wi-Fi."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ApertureColors.TextSecondary,
                                )
                            }
                        }
                    }
                }

                val paired = uiState.pairedSession
                val downloadedLog = uiState.downloadedLog
                if (paired != null) {
                    GlassPanel(
                        shape = RoundedCornerShape(18.dp),
                        borderColor = Color(0xFF8CF0B2).copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF8CF0B2),
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = "Paired with ${paired.deviceName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ApertureColors.TextPrimary,
                                )
                            }
                            Text(
                                text = "Send addons to TV, or press \"Send logs to mobile\" on your TV to automatically download logs here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ApertureColors.TextSecondary,
                            )
                            if (downloadedLog != null) {
                                Text(
                                    text = "Saved ${downloadedLog.fileName} (${downloadedLog.sizeBytes / 1024} KB) → ${downloadedLog.savedLocation}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (ApertureColors.IsLight) Color(0xFF0E7A3A) else Color(0xFF8CF0B2),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = onDownloadLogs,
                                    enabled = !isBusy,
                                    border = BorderStroke(0.75.dp, ApertureColors.GlassBorder),
                                    modifier = Modifier.weight(1f).apertureFocusRing(RoundedCornerShape(50)),
                                ) {
                                    Text(
                                        text = if (uiState.isDownloadingLogs) "Downloading…" else "Download Logs",
                                        color = ApertureColors.TextPrimary,
                                        maxLines = 1,
                                    )
                                }
                                Button(
                                    onClick = { onSendAddons(normalizedCode, manualAddress) },
                                    enabled = !isBusy && (addonCount > 0 || repoCount > 0),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ApertureColors.AccentWhite,
                                        contentColor = ApertureColors.OnAccent,
                                    ),
                                    modifier = Modifier.weight(1f).apertureFocusRing(RoundedCornerShape(50)),
                                ) {
                                    Text(
                                        text = if (uiState.isSending) "Sending…" else "Send Addons",
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                val doneSummary = uiState.summary
                if (doneSummary != null) {
                    GlassPanel(
                        shape = RoundedCornerShape(18.dp),
                        borderColor = Color(0xFF8CF0B2).copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("link_to_tv_success_card"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF8CF0B2),
                                    modifier = Modifier.size(22.dp),
                                )
                                Text(
                                    text = "Sent to ${doneSummary.deviceName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ApertureColors.TextPrimary,
                                )
                            }
                            val lines = buildList {
                                if (doneSummary.standardInstalled > 0) {
                                    add("${doneSummary.standardInstalled} addon(s) installed automatically on TV.")
                                }
                                if (doneSummary.nativeStaged > 0) {
                                    add("${doneSummary.nativeStaged} .cs3 extension package(s) ready — press \"Install on TV\" on your TV screen to finish.")
                                }
                                if (doneSummary.reposSent > 0) {
                                    add("${doneSummary.reposSent} repository(ies) synced.")
                                }
                                if (doneSummary.failedAddons.isNotEmpty()) {
                                    add("Could not send: ${doneSummary.failedAddons.joinToString(", ")}")
                                }
                            }
                            lines.forEach { line ->
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ApertureColors.TextSecondary,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    ) {
                        OutlinedButton(
                            onClick = {
                                codeInput = ""
                                onReset()
                            },
                            border = BorderStroke(0.75.dp, ApertureColors.GlassBorder),
                            modifier = Modifier.apertureFocusRing(RoundedCornerShape(50)),
                        ) {
                            Text("Send Again", color = ApertureColors.TextPrimary)
                        }
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ApertureColors.AccentWhite,
                                contentColor = ApertureColors.OnAccent,
                            ),
                            modifier = Modifier.apertureFocusRing(RoundedCornerShape(50)),
                        ) {
                            Text("Done", fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    // 6-digit pairing code input
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { raw ->
                            val digits = TvTransferSecurity.normalizePairingCode(raw)
                            codeInput = TvTransferSecurity.formatPairingCode(digits)
                        },
                        enabled = !uiState.isSending,
                        singleLine = true,
                        label = { Text("TV Code (6 digits)") },
                        placeholder = {
                            Text(
                                text = "482 917",
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        },
                        textStyle = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            letterSpacing = 4.sp,
                        ),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Send,
                        ),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (canSubmit) onSendAddons(normalizedCode, manualAddress)
                            },
                        ),
                        colors = if (isExpressive) {
                            OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = scheme.surfaceContainerHigh,
                                unfocusedContainerColor = scheme.surfaceContainerHigh,
                                focusedBorderColor = scheme.primary,
                                unfocusedBorderColor = scheme.outlineVariant,
                                focusedTextColor = scheme.onSurface,
                                unfocusedTextColor = scheme.onSurface,
                                focusedLabelColor = scheme.primary,
                                unfocusedLabelColor = scheme.onSurfaceVariant,
                                cursorColor = scheme.primary,
                            )
                        } else {
                            OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ApertureColors.AccentWhite,
                                unfocusedBorderColor = ApertureColors.GlassBorder,
                                focusedTextColor = ApertureColors.TextPrimary,
                                unfocusedTextColor = ApertureColors.TextPrimary,
                                focusedLabelColor = ApertureColors.AccentWhite,
                                unfocusedLabelColor = ApertureColors.TextTertiary,
                                cursorColor = ApertureColors.AccentWhite,
                            )
                        },
                        shape = RoundedCornerShape(if (isExpressive) 20.dp else 18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (isTv) Modifier.apertureFocusRing(RoundedCornerShape(if (isExpressive) 20.dp else 18.dp)) else Modifier)
                            .testTag("link_to_tv_code_input"),
                    )

                    // Optional manual address toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !uiState.isSending) { showManualAddress = !showManualAddress }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Having trouble? Enter TV address manually",
                            style = MaterialTheme.typography.labelMedium,
                            color = ApertureColors.TextSecondary,
                        )
                        Icon(
                            imageVector = if (showManualAddress) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = ApertureColors.TextTertiary,
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    AnimatedVisibility(visible = showManualAddress) {
                        OutlinedTextField(
                            value = manualAddress,
                            onValueChange = { manualAddress = it },
                            enabled = !uiState.isSending,
                            singleLine = true,
                            label = { Text("TV Wi-Fi address") },
                            placeholder = { Text("192.168.1.45:47831") },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Send,
                            ),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (canSubmit) onSendAddons(normalizedCode, manualAddress)
                                },
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ApertureColors.AccentWhite,
                                unfocusedBorderColor = ApertureColors.GlassBorder,
                                focusedTextColor = ApertureColors.TextPrimary,
                                unfocusedTextColor = ApertureColors.TextPrimary,
                                focusedLabelColor = ApertureColors.AccentWhite,
                                unfocusedLabelColor = ApertureColors.TextTertiary,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("link_to_tv_manual_address_input"),
                        )
                    }

                    // Live progress
                    if ((uiState.isPairing || uiState.isSending || uiState.isDownloadingLogs) && uiState.progress != null) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (uiState.progress.total > 0) {
                                LinearProgressIndicator(
                                    progress = { uiState.progress.fraction },
                                    color = ApertureColors.AccentWhite,
                                    trackColor = Color.White.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(50)),
                                )
                            } else {
                                LinearProgressIndicator(
                                    color = ApertureColors.AccentWhite,
                                    trackColor = Color.White.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(50)),
                                )
                            }
                            Text(
                                text = uiState.progress.phaseLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = ApertureColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Error banner
                    val errMsg = uiState.errorMessage
                    if (!errMsg.isNullOrBlank()) {
                        GlassPanel(
                            shape = RoundedCornerShape(14.dp),
                            borderColor = Color(0xFFFF8E8E).copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = ApertureColors.ErrorRed,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = errMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (ApertureColors.IsLight) ApertureColors.ErrorRed else Color(0xFFFFC1C1),
                                )
                            }
                        }
                    }

                    // Bottom buttons
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    ) {
                        if (isExpressive) {
                            Button(
                                onClick = { onPair(normalizedCode, manualAddress) },
                                enabled = canPair,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = scheme.secondaryContainer,
                                    contentColor = scheme.onSecondaryContainer,
                                    disabledContainerColor = scheme.surfaceContainerHigh,
                                    disabledContentColor = scheme.onSurfaceVariant.copy(alpha = 0.5f),
                                ),
                                modifier = Modifier.apertureFocusRing(CircleShape),
                            ) {
                                Text(
                                    text = if (uiState.isPairing) "Pairing…" else "Pair Only",
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            Button(
                                onClick = { onSendAddons(normalizedCode, manualAddress) },
                                enabled = canSubmit,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = scheme.primary,
                                    contentColor = scheme.onPrimary,
                                    disabledContainerColor = scheme.surfaceContainerHighest,
                                    disabledContentColor = scheme.onSurfaceVariant.copy(alpha = 0.5f),
                                ),
                                modifier = Modifier
                                    .apertureFocusRing(CircleShape)
                                    .testTag("link_to_tv_send_button"),
                            ) {
                                Text(
                                    text = if (uiState.isSending) "Sending…" else "Send All Addons",
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onPair(normalizedCode, manualAddress) },
                                enabled = canPair,
                                border = BorderStroke(0.75.dp, ApertureColors.GlassBorder),
                                modifier = Modifier.apertureFocusRing(RoundedCornerShape(50)),
                            ) {
                                Text(
                                    text = if (uiState.isPairing) "Pairing…" else "Pair Only",
                                    color = ApertureColors.TextPrimary,
                                )
                            }
                            Button(
                                onClick = { onSendAddons(normalizedCode, manualAddress) },
                                enabled = canSubmit,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ApertureColors.AccentWhite,
                                    contentColor = ApertureColors.OnAccent,
                                ),
                                modifier = Modifier
                                    .apertureFocusRing(RoundedCornerShape(50))
                                    .testTag("link_to_tv_send_button"),
                            ) {
                                Text(
                                    text = if (uiState.isSending) "Sending…" else "Send All Addons",
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
