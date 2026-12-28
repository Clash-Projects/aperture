package com.aperture.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aperture.app.BuildConfig
import com.aperture.app.data.update.AppUpdateInfo
import com.aperture.app.data.update.UpdateDownloadState
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.ui.theme.ApertureColors
import java.util.Locale

private val BetaAccent = Color(0xFFFFB74D)

@Composable
fun UpdateAvailableDialog(
    info: AppUpdateInfo,
    downloadState: UpdateDownloadState = UpdateDownloadState.Idle,
    onDownloadHere: () -> Unit,
    onInstallApk: () -> Unit = {},
    onOpenGitHub: () -> Unit,
    onSkipVersion: () -> Unit,
    onDismiss: () -> Unit,
) {
    val useGlass = LocalUseGlassUi.current
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val headerAccent = if (info.isBeta) BetaAccent else ApertureColors.AccentWhite

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(if (isExpressive) 30.dp else 24.dp),
        containerColor = when {
            isExpressive -> ApertureColors.ModalSurface
            useGlass -> Color(0xEC16161C)
            else -> ApertureColors.CharcoalElevated
        },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (info.isBeta) Icons.Rounded.BugReport else Icons.Rounded.NewReleases,
                    contentDescription = null,
                    tint = headerAccent,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = if (info.isBeta) "Beta Update Released" else "Update Available",
                            color = ApertureColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (info.isBeta) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = BetaAccent.copy(alpha = 0.20f),
                                border = BorderStroke(0.5.dp, BetaAccent.copy(alpha = 0.6f)),
                            ) {
                                Text(
                                    text = "BETA",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = BetaAccent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = "v${BuildConfig.VERSION_NAME} → v${info.latestVersion}",
                        style = MaterialTheme.typography.bodySmall,
                        color = headerAccent,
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
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (info.isBeta) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BetaAccent.copy(alpha = 0.12f),
                        border = BorderStroke(0.75.dp, BetaAccent.copy(alpha = 0.4f)),
                    ) {
                        Text(
                            text = "A new beta update has been released! Download it, check for bugs, and help improve the development of Aperture.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ApertureColors.TextPrimary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                                .testTag("update_beta_banner"),
                        )
                    }
                }

                Text(
                    text = info.releaseTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = ApertureColors.TextPrimary,
                )

                if (!info.apkFileName.isNullOrBlank()) {
                    val sizeLabel = formatApkSize(info.apkSizeBytes)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(0.5.dp, ApertureColors.GlassBorderSubtle),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = headerAccent,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = if (sizeLabel != null) {
                                    "${info.apkFileName} • $sizeLabel"
                                } else {
                                    info.apkFileName
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = ApertureColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (info.changelog.isNotBlank()) {
                    Text(
                        text = info.changelog,
                        style = MaterialTheme.typography.bodySmall,
                        color = ApertureColors.TextSecondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Color.Black.copy(alpha = 0.35f),
                                RoundedCornerShape(12.dp),
                            )
                            .padding(10.dp),
                    )
                } else {
                    Text(
                        text = if (info.isBeta) {
                            "Try this beta build from GitHub and report any issues you spot."
                        } else {
                            "A new Aperture release is published on GitHub."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = ApertureColors.TextTertiary,
                    )
                }

                when (downloadState) {
                    is UpdateDownloadState.Downloading -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinearProgressIndicator(
                                progress = { (downloadState.progressPercent / 100f).coerceIn(0f, 1f) },
                                color = headerAccent,
                                trackColor = Color.White.copy(alpha = 0.14f),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            val downLabel = formatApkSize(downloadState.bytesDownloaded) ?: "0.0 MB"
                            val totalLabel = formatApkSize(downloadState.totalBytes)
                            Text(
                                text = if (totalLabel != null) {
                                    "Downloading inside app… ${downloadState.progressPercent}% ($downLabel / $totalLabel)"
                                } else {
                                    "Downloading inside app… $downLabel"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = ApertureColors.TextSecondary,
                            )
                        }
                    }
                    is UpdateDownloadState.Ready -> {
                        Text(
                            text = "Download complete. Tap Install Update to finish.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF81C784),
                        )
                    }
                    is UpdateDownloadState.Error -> {
                        Text(
                            text = downloadState.message,
                            style = MaterialTheme.typography.labelSmall,
                            color = ApertureColors.ErrorRed,
                        )
                    }
                    UpdateDownloadState.Idle -> Unit
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val isDownloading = downloadState is UpdateDownloadState.Downloading
                    val isReady = downloadState is UpdateDownloadState.Ready
                    Button(
                        onClick = if (isReady) onInstallApk else onDownloadHere,
                        enabled = !isDownloading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = headerAccent,
                            contentColor = ApertureColors.OnAccent,
                        ),
                        shape = RoundedCornerShape(if (isExpressive) 50 else 12),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .apertureFocusRing(shape = RoundedCornerShape(if (isExpressive) 50 else 12), borderWidth = 2.dp)
                            .testTag("update_download_here_button"),
                    ) {
                        Icon(
                            imageVector = if (isReady) Icons.Rounded.InstallMobile else Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = when {
                                isReady -> "Install Update"
                                isDownloading -> "${downloadState.progressPercent}%"
                                else -> "Download in App"
                            },
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }

                    OutlinedButton(
                        onClick = onOpenGitHub,
                        border = BorderStroke(0.75.dp, ApertureColors.GlassBorder),
                        shape = RoundedCornerShape(if (isExpressive) 50 else 12),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .apertureFocusRing(shape = RoundedCornerShape(if (isExpressive) 50 else 12), borderWidth = 2.dp)
                            .testTag("update_github_link_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = ApertureColors.AccentWhite,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "GitHub",
                            color = ApertureColors.AccentWhite,
                            maxLines = 1,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp)
                    .testTag("update_later_button"),
            ) {
                Text("Later", color = ApertureColors.AccentWhite)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onSkipVersion,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp)
                    .testTag("update_skip_button"),
            ) {
                Text("Skip v${info.latestVersion}", color = ApertureColors.TextSecondary)
            }
        },
    )
}

private fun formatApkSize(bytes: Long): String? {
    if (bytes <= 0L) return null
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}
