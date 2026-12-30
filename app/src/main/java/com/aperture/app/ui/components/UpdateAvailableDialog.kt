package com.aperture.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
            isExpressive || LocalUiStyle.current == ApertureUiStyle.IOS -> ApertureColors.ModalSurface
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
                        color = ApertureColors.CharcoalElevated.copy(alpha = 0.72f),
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
                    ReleaseNotesMarkdown(
                        markdown = info.changelog,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (ApertureColors.IsLight) Color(0xFFECEEF2) else Color.Black.copy(alpha = 0.35f),
                                RoundedCornerShape(12.dp),
                            )
                            .padding(12.dp),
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
                                color = ApertureColors.AccentWhite,
                                trackColor = ApertureColors.TextPrimary.copy(alpha = 0.14f),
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
                            color = if (ApertureColors.IsLight) Color(0xFF1E7E34) else Color(0xFF81C784),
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
                            containerColor = Color.White,
                            contentColor = Color.Black,
                            disabledContainerColor = Color.White.copy(alpha = 0.75f),
                            disabledContentColor = Color.Black,
                        ),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .apertureFocusRing(shape = RoundedCornerShape(50), borderWidth = 2.dp)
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
                        border = if (isExpressive) null else BorderStroke(0.75.dp, ApertureColors.GlassBorder),
                        colors = if (isExpressive) {
                            ButtonDefaults.outlinedButtonColors(
                                containerColor = ApertureColors.SecondaryContainer.copy(alpha = 0.88f),
                                contentColor = ApertureColors.OnSecondaryContainer,
                            )
                        } else {
                            ButtonDefaults.outlinedButtonColors()
                        },
                        shape = RoundedCornerShape(if (isExpressive) 50 else 12),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .apertureFocusRing(shape = RoundedCornerShape(if (isExpressive) 50 else 12), borderWidth = 2.dp)
                            .testTag("update_github_link_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = if (isExpressive) ApertureColors.OnSecondaryContainer else ApertureColors.AccentWhite,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "GitHub",
                            color = if (isExpressive) ApertureColors.OnSecondaryContainer else ApertureColors.AccentWhite,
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

private val INLINE_MD_REGEX = Regex(
    """\*\*(.+?)\*\*|__(.+?)__|(?<!\*)\*([^*\n]+)\*(?!\*)|`([^`\n]+)`|\[([^\]]+)]\(([^)]+)\)""",
)
private val HEADING_REGEX = Regex("""^(#{1,6})\s+(.*)$""")
private val BULLET_REGEX = Regex("""^\s*[-*+]\s+(.*)$""")
private val RULE_REGEX = Regex("""^\s*([-*_])\1{2,}\s*$""")

private fun parseInlineMarkdown(
    raw: String,
    primaryColor: Color,
    accentColor: Color,
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (match in INLINE_MD_REGEX.findAll(raw)) {
        if (match.range.first > cursor) {
            append(raw.substring(cursor, match.range.first))
        }
        val bold = match.groupValues[1].ifEmpty { match.groupValues[2] }
        val italic = match.groupValues[3]
        val code = match.groupValues[4]
        val linkText = match.groupValues[5]
        when {
            bold.isNotEmpty() -> {
                val start = length
                append(bold)
                addStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = primaryColor), start, length)
            }
            italic.isNotEmpty() -> {
                val start = length
                append(italic)
                addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, length)
            }
            code.isNotEmpty() -> {
                val start = length
                append(code)
                addStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = primaryColor,
                        background = Color.White.copy(alpha = 0.12f),
                    ),
                    start,
                    length,
                )
            }
            linkText.isNotEmpty() -> {
                val start = length
                append(linkText)
                addStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Medium), start, length)
            }
        }
        cursor = match.range.last + 1
    }
    if (cursor < raw.length) {
        append(raw.substring(cursor))
    }
}

@Composable
private fun ReleaseNotesMarkdown(
    markdown: String,
    modifier: Modifier = Modifier,
) {
    val primaryColor = ApertureColors.TextPrimary
    val secondaryColor = ApertureColors.TextSecondary
    val tertiaryColor = ApertureColors.TextTertiary
    val accentColor = ApertureColors.AccentWhite
    val dividerColor = ApertureColors.GlassBorderSubtle

    val lines = remember(markdown) {
        markdown.replace("\r\n", "\n").lines()
    }
    val parsedLines = remember(lines, primaryColor, accentColor) {
        lines.map { rawLine ->
            val trimmed = rawLine.trim()
            val headingMatch = HEADING_REGEX.matchEntire(trimmed)
            val bulletMatch = BULLET_REGEX.matchEntire(rawLine)
            when {
                trimmed.isEmpty() -> Triple("blank", 0, AnnotatedString(""))
                RULE_REGEX.matches(trimmed) -> Triple("rule", 0, AnnotatedString(""))
                headingMatch != null -> Triple(
                    "heading",
                    headingMatch.groupValues[1].length,
                    parseInlineMarkdown(headingMatch.groupValues[2].trim(), primaryColor, accentColor),
                )
                trimmed.startsWith(">") -> Triple(
                    "quote",
                    0,
                    parseInlineMarkdown(trimmed.removePrefix(">").trim(), primaryColor, accentColor),
                )
                bulletMatch != null -> Triple(
                    "bullet",
                    0,
                    parseInlineMarkdown(bulletMatch.groupValues[1].trim(), primaryColor, accentColor),
                )
                else -> Triple("body", 0, parseInlineMarkdown(trimmed, primaryColor, accentColor))
            }
        }
    }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        parsedLines.forEachIndexed { idx, (kind, level, text) ->
            when (kind) {
                "blank" -> if (idx in 1 until parsedLines.lastIndex) {
                    Spacer(Modifier.height(2.dp))
                }
                "rule" -> HorizontalDivider(
                    color = dividerColor,
                    modifier = Modifier.padding(vertical = 2.dp),
                )
                "heading" -> {
                    if (idx > 0) Spacer(Modifier.height(2.dp))
                    Text(
                        text = text,
                        style = if (level <= 2) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = primaryColor,
                    )
                }
                "quote" -> Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Spacer(
                        modifier = Modifier
                            .width(3.dp)
                            .height(18.dp)
                            .background(Color.White.copy(alpha = 0.35f), RoundedCornerShape(2.dp)),
                    )
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall,
                        color = tertiaryColor,
                        modifier = Modifier.weight(1f),
                    )
                }
                "bullet" -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryColor,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryColor,
                        modifier = Modifier.weight(1f),
                    )
                }
                else -> Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = secondaryColor,
                )
            }
        }
    }
}
