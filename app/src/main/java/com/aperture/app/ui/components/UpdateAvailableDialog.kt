package com.aperture.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.aperture.app.data.update.UpdateErrorKind
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.ui.theme.ApertureColors
import java.util.Locale

private val BetaAccent = Color(0xFFFFB74D)

@OptIn(ExperimentalMaterial3Api::class)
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
    val isTv = LocalIsTv.current
    val useGlass = LocalUseGlassUi.current
    val uiStyle = LocalUiStyle.current
    val isExpressive = uiStyle == ApertureUiStyle.EXPRESSIVE
    val headerAccent = if (info.isBeta) BetaAccent else ApertureColors.AccentWhite
    val containerColor = when {
        isExpressive || uiStyle == ApertureUiStyle.IOS -> ApertureColors.ModalSurface
        useGlass -> Color(0xEC16161C)
        else -> ApertureColors.CharcoalElevated
    }

    if (isTv) {
        UpdateTvDialog(
            info = info,
            downloadState = downloadState,
            headerAccent = headerAccent,
            containerColor = containerColor,
            isExpressive = isExpressive,
            onDownloadHere = onDownloadHere,
            onInstallApk = onInstallApk,
            onOpenGitHub = onOpenGitHub,
            onSkipVersion = onSkipVersion,
            onDismiss = onDismiss,
        )
        return
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = containerColor,
        contentColor = ApertureColors.TextPrimary,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = ApertureColors.TextTertiary.copy(alpha = 0.42f),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .align(Alignment.CenterHorizontally)
                .navigationBarsPadding()
                .padding(horizontal = 22.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            UpdateSheetHeader(info = info, headerAccent = headerAccent)

            // Version / date / size metadata chips
            UpdateMetaSummaryRow(info = info)

            // Scrollable changelog (keeps primary actions always pinned below)
            if (info.changelog.isNotBlank()) {
                ReleaseNotesMarkdown(
                    markdown = info.changelog,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (ApertureColors.IsLight) Color(0xFFECEEF2) else Color.Black.copy(alpha = 0.28f),
                        )
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                )
            } else {
                Text(
                    text = if (info.isBeta) {
                        "A new beta build is ready to download and test."
                    } else {
                        "Includes the latest improvements and fixes for Aperture."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = ApertureColors.TextSecondary,
                )
            }

            // Smooth state card for Downloading / Ready / Error
            AnimatedContent(
                targetState = downloadState,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) },
                label = "update_download_state",
            ) { state ->
                when (state) {
                    is UpdateDownloadState.Downloading -> UpdateDownloadingCard(state)
                    is UpdateDownloadState.Ready -> UpdateReadyCard()
                    is UpdateDownloadState.Error -> UpdateErrorCard(state.kind)
                    UpdateDownloadState.Idle -> Unit
                }
            }

            // Pinned primary & secondary actions
            UpdateSheetActions(
                info = info,
                downloadState = downloadState,
                onDownloadHere = onDownloadHere,
                onInstallApk = onInstallApk,
                onOpenGitHub = onOpenGitHub,
                onSkipVersion = onSkipVersion,
                onDismiss = onDismiss,
            )
        }
    }
}

@Composable
private fun UpdateSheetHeader(
    info: AppUpdateInfo,
    headerAccent: Color,
) {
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
                .background(headerAccent.copy(alpha = 0.14f)),
        ) {
            Icon(
                imageVector = if (info.isBeta) Icons.Rounded.BugReport else Icons.Rounded.NewReleases,
                contentDescription = null,
                tint = headerAccent,
                modifier = Modifier.size(22.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (info.isBeta) "A new beta is ready" else "A new update is ready",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = ApertureColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (info.isBeta) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = BetaAccent.copy(alpha = 0.18f),
                        border = BorderStroke(0.5.dp, BetaAccent.copy(alpha = 0.55f)),
                    ) {
                        Text(
                            text = "BETA",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = BetaAccent,
                            modifier = Modifier
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .testTag("update_beta_banner"),
                        )
                    }
                }
            }
            Text(
                text = "v${BuildConfig.VERSION_NAME} → v${info.latestVersion}",
                style = MaterialTheme.typography.labelLarge,
                color = headerAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun UpdateMetaSummaryRow(info: AppUpdateInfo) {
    val sizeLabel = formatApkSize(info.apkSizeBytes)
    val metaParts = buildList {
        add("Current v${BuildConfig.VERSION_NAME}")
        if (info.publishedDateLabel.isNotBlank()) add(info.publishedDateLabel)
        if (sizeLabel != null) add(sizeLabel)
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ApertureColors.CharcoalElevated.copy(alpha = 0.65f),
        border = BorderStroke(0.5.dp, ApertureColors.GlassBorderSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = metaParts.joinToString("  •  "),
            style = MaterialTheme.typography.labelSmall,
            color = ApertureColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
        )
    }
}

@Composable
private fun UpdateDownloadingCard(state: UpdateDownloadState.Downloading) {
    val statusText = when {
        state.bytesDownloaded <= 0L -> "Preparing download…"
        state.progressPercent >= 95 -> "Almost ready…"
        state.progressPercent > 0 -> "Downloading update… ${state.progressPercent}%"
        else -> "Downloading update…"
    }
    val downLabel = formatApkSize(state.bytesDownloaded)
    val totalLabel = formatApkSize(state.totalBytes)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ApertureColors.CharcoalElevated.copy(alpha = 0.7f),
        border = BorderStroke(0.5.dp, ApertureColors.GlassBorderSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelLarge,
                    color = ApertureColors.TextPrimary,
                )
                if (downLabel != null && totalLabel != null) {
                    Text(
                        text = "$downLabel / $totalLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = ApertureColors.TextSecondary,
                    )
                }
            }
            if (state.totalBytes > 0L) {
                LinearProgressIndicator(
                    progress = { (state.progressPercent / 100f).coerceIn(0f, 1f) },
                    color = ApertureColors.AccentWhite,
                    trackColor = ApertureColors.TextPrimary.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(50)),
                )
            } else {
                LinearProgressIndicator(
                    color = ApertureColors.AccentWhite,
                    trackColor = ApertureColors.TextPrimary.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(50)),
                )
            }
        }
    }
}

@Composable
private fun UpdateReadyCard() {
    val okColor = if (ApertureColors.IsLight) Color(0xFF1E7E34) else Color(0xFF81C784)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = okColor.copy(alpha = 0.12f),
        border = BorderStroke(0.75.dp, okColor.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = okColor, modifier = Modifier.size(20.dp))
            Text(
                text = "Update downloaded and verified. Tap Install Update to finish.",
                style = MaterialTheme.typography.bodySmall,
                color = ApertureColors.TextPrimary,
            )
        }
    }
}

@Composable
private fun UpdateErrorCard(kind: UpdateErrorKind) {
    val icon: ImageVector = when (kind) {
        UpdateErrorKind.OFFLINE -> Icons.Rounded.WifiOff
        UpdateErrorKind.CONNECTION_FAILED, UpdateErrorKind.TIMEOUT -> Icons.Rounded.CloudOff
        UpdateErrorKind.INSUFFICIENT_STORAGE -> Icons.Rounded.Storage
        else -> Icons.Rounded.ErrorOutline
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ApertureColors.ErrorRed.copy(alpha = 0.10f),
        border = BorderStroke(0.75.dp, ApertureColors.ErrorRed.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, contentDescription = null, tint = ApertureColors.ErrorRed, modifier = Modifier.size(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = kind.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = ApertureColors.TextPrimary,
                )
                Text(
                    text = kind.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = ApertureColors.TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun UpdateSheetActions(
    info: AppUpdateInfo,
    downloadState: UpdateDownloadState,
    onDownloadHere: () -> Unit,
    onInstallApk: () -> Unit,
    onOpenGitHub: () -> Unit,
    onSkipVersion: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isDownloading = downloadState is UpdateDownloadState.Downloading
    val isReady = downloadState is UpdateDownloadState.Ready
    val isError = downloadState is UpdateDownloadState.Error

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = if (isReady) onInstallApk else onDownloadHere,
            enabled = !isDownloading,
            colors = ButtonDefaults.buttonColors(
                containerColor = ApertureColors.AccentWhite,
                contentColor = ApertureColors.OnAccent,
                disabledContainerColor = ApertureColors.AccentWhite.copy(alpha = 0.55f),
                disabledContentColor = ApertureColors.OnAccent,
            ),
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .apertureFocusRing(shape = RoundedCornerShape(50), borderWidth = 2.dp)
                .testTag("update_download_here_button"),
        ) {
            Icon(
                imageVector = when {
                    isReady -> Icons.Rounded.InstallMobile
                    isError -> Icons.Rounded.Refresh
                    else -> Icons.Rounded.Download
                },
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = when {
                    isReady -> "Install Update"
                    isDownloading -> "Downloading… ${downloadState.progressPercent}%"
                    isError -> "Try Again"
                    else -> "Download Update"
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = onSkipVersion,
                modifier = Modifier
                    .defaultMinSize(minHeight = 44.dp)
                    .testTag("update_skip_button"),
            ) {
                Text("Skip v${info.latestVersion}", color = ApertureColors.TextTertiary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = onOpenGitHub,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .testTag("update_github_link_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = ApertureColors.TextSecondary,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("GitHub", color = ApertureColors.TextSecondary)
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .testTag("update_later_button"),
                ) {
                    Text("Later", color = ApertureColors.TextPrimary, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun UpdateTvDialog(
    info: AppUpdateInfo,
    downloadState: UpdateDownloadState,
    headerAccent: Color,
    containerColor: Color,
    isExpressive: Boolean,
    onDownloadHere: () -> Unit,
    onInstallApk: () -> Unit,
    onOpenGitHub: () -> Unit,
    onSkipVersion: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(if (isExpressive) 30.dp else 24.dp),
        containerColor = containerColor,
        title = { UpdateSheetHeader(info = info, headerAccent = headerAccent) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                UpdateMetaSummaryRow(info = info)
                if (info.changelog.isNotBlank()) {
                    ReleaseNotesMarkdown(
                        markdown = info.changelog,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.32f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                    )
                }
                when (downloadState) {
                    is UpdateDownloadState.Downloading -> UpdateDownloadingCard(downloadState)
                    is UpdateDownloadState.Ready -> UpdateReadyCard()
                    is UpdateDownloadState.Error -> UpdateErrorCard(downloadState.kind)
                    UpdateDownloadState.Idle -> Unit
                }
            }
        },
        confirmButton = {
            val isDownloading = downloadState is UpdateDownloadState.Downloading
            val isReady = downloadState is UpdateDownloadState.Ready
            val isError = downloadState is UpdateDownloadState.Error
            Button(
                onClick = if (isReady) onInstallApk else onDownloadHere,
                enabled = !isDownloading,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ApertureColors.AccentWhite,
                    contentColor = ApertureColors.OnAccent,
                ),
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .apertureFocusRing(shape = RoundedCornerShape(50), borderWidth = 2.dp)
                    .testTag("update_download_here_button"),
            ) {
                Text(
                    text = when {
                        isReady -> "Install Update"
                        isDownloading -> "${downloadState.progressPercent}%"
                        isError -> "Try Again"
                        else -> "Download Update"
                    },
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = onSkipVersion,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp)
                        .testTag("update_skip_button"),
                ) {
                    Text("Skip v${info.latestVersion}", color = ApertureColors.TextSecondary)
                }
                TextButton(
                    onClick = onOpenGitHub,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp)
                        .testTag("update_github_link_button"),
                ) {
                    Text("GitHub", color = ApertureColors.TextSecondary)
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp)
                        .testTag("update_later_button"),
                ) {
                    Text("Later", color = ApertureColors.AccentWhite)
                }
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
                bulletMatch != null -> Triple(
                    "bullet",
                    0,
                    parseInlineMarkdown(bulletMatch.groupValues[1].trim(), primaryColor, accentColor),
                )
                else -> Triple("text", 0, parseInlineMarkdown(trimmed, primaryColor, accentColor))
            }
        }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        parsedLines.forEach { (type, level, text) ->
            when (type) {
                "blank" -> Spacer(Modifier.height(2.dp))
                "rule" -> HorizontalDivider(color = dividerColor, modifier = Modifier.padding(vertical = 4.dp))
                "heading" -> Text(
                    text = text,
                    style = if (level <= 2) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = primaryColor,
                    modifier = Modifier.padding(top = 4.dp),
                )
                "bullet" -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("•", style = MaterialTheme.typography.bodySmall, color = tertiaryColor)
                    Text(text = text, style = MaterialTheme.typography.bodySmall, color = secondaryColor)
                }
                else -> Text(text = text, style = MaterialTheme.typography.bodySmall, color = secondaryColor)
            }
        }
    }
}
