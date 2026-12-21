package com.aperture.app.ui.screens.player

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aperture.app.domain.model.PlayerTarget
import com.aperture.app.domain.model.StreamSource
import com.aperture.app.ui.components.GlassPanel
import com.aperture.app.ui.components.LocalUseGlassUi
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.components.aperturePressScale
import com.aperture.app.ui.screens.details.PlaybackLaunchPayload
import com.aperture.app.ui.theme.ApertureColors
import java.util.Locale

data class ExternalVideoApp(
    val packageName: String,
    val appName: String,
)

fun queryInstalledVideoPlayers(context: Context): List<ExternalVideoApp> {
    val pm = context.packageManager
    val probeIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(Uri.parse("https://example.com/stream.mp4"), "video/*")
    }
    val matches = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
                probeIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(probeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        }
    }.getOrDefault(emptyList())

    return matches
        .asSequence()
        .mapNotNull { info ->
            val pkg = info.activityInfo?.packageName?.takeIf { it.isNotBlank() && it != context.packageName }
                ?: return@mapNotNull null
            val label = info.loadLabel(pm)?.toString()?.trim()?.takeIf { it.isNotBlank() } ?: pkg
            ExternalVideoApp(packageName = pkg, appName = label)
        }
        .distinctBy { it.packageName }
        .sortedBy { it.appName.lowercase(Locale.ROOT) }
        .toList()
}

fun launchExternalPlayer(
    context: Context,
    payload: PlaybackLaunchPayload,
    stream: StreamSource,
    targetPackage: String,
): Boolean {
    val parsedUri = runCatching { Uri.parse(stream.url) }.getOrNull() ?: return false
    val displayTitle = buildString {
        append(payload.title)
        if (payload.season > 0 && payload.episode > 0) {
            append(" • S${payload.season}E${payload.episode}")
        }
    }
    val resolvedMime = when {
        parsedUri.scheme.equals("content", ignoreCase = true) ->
            runCatching { context.contentResolver.getType(parsedUri) }.getOrNull() ?: "video/*"
        else -> "video/*"
    }

    fun buildBaseIntent(): Intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(parsedUri, resolvedMime)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        putExtra("title", displayTitle)
        if (stream.headers.isNotEmpty()) {
            val headerArray = stream.headers.entries
                .flatMap { listOf(it.key, it.value) }
                .toTypedArray()
            putExtra("headers", headerArray)
        }
        val firstSub = payload.subtitles.firstOrNull { it.url.startsWith("http", ignoreCase = true) }
        if (firstSub != null) {
            putExtra("subtitles_location", firstSub.url)
            putExtra("subs", arrayOf(Uri.parse(firstSub.url)))
            putExtra("subs.name", arrayOf(firstSub.languageName))
        }
    }

    val specificPackage = targetPackage.takeIf {
        it.isNotBlank() && it != PlayerTarget.APERTURE && it != PlayerTarget.EXTERNAL_ASK
    }

    if (specificPackage != null) {
        val targeted = buildBaseIntent().apply { setPackage(specificPackage) }
        val launched = runCatching {
            context.startActivity(targeted)
            true
        }.getOrDefault(false)
        if (launched) return true
    }

    val chooser = Intent.createChooser(buildBaseIntent(), "Play $displayTitle with…").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return runCatching {
        context.startActivity(chooser)
        true
    }.getOrElse {
        Toast.makeText(
            context,
            "No external video player found. Playing in Aperture Player.",
            Toast.LENGTH_SHORT,
        ).show()
        false
    }
}

@Composable
fun ExternalQualityPickerDialog(
    payload: PlaybackLaunchPayload,
    playerTargetName: String,
    onSelectStream: (StreamSource) -> Unit,
    onFallbackToAperture: () -> Unit,
    onDismiss: () -> Unit,
) {
    val useGlass = LocalUseGlassUi.current
    val recommendedIdx = payload.initialStreamIndex.coerceIn(0, (payload.streams.size - 1).coerceAtLeast(0))

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (useGlass) Color(0xEC16161C) else ApertureColors.CharcoalElevated,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.HighQuality,
                    contentDescription = null,
                    tint = ApertureColors.AccentWhite,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Select Quality",
                        color = ApertureColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val epTag = if (payload.season > 0 && payload.episode > 0) {
                        " • S${payload.season}E${payload.episode}"
                    } else {
                        ""
                    }
                    Text(
                        text = "${payload.title}$epTag",
                        style = MaterialTheme.typography.bodySmall,
                        color = ApertureColors.TextTertiary,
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = ApertureColors.TextSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = if (playerTargetName == "Ask Every Time") {
                            "Choose quality, then pick your external player"
                        } else {
                            "Opening in $playerTargetName after you choose quality"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = ApertureColors.TextSecondary,
                    )
                }

                payload.streams.forEachIndexed { index, stream ->
                    val isRecommended = index == recommendedIdx
                    val interactionSource = remember { MutableInteractionSource() }
                    val shape = RoundedCornerShape(16.dp)

                    GlassPanel(
                        shape = shape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aperturePressScale(interactionSource = interactionSource)
                            .apertureFocusRing(shape = shape, borderWidth = 2.dp)
                            .clip(shape)
                            .then(
                                if (isRecommended) {
                                    Modifier.border(
                                        1.dp,
                                        Color.White.copy(alpha = 0.32f),
                                        shape,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .clickable(
                                interactionSource = interactionSource,
                                indication = androidx.compose.material3.ripple(),
                                onClick = { onSelectStream(stream) },
                            )
                            .testTag("external_quality_option_$index"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 58.dp)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = stream.qualityLabel.ifBlank {
                                            if (stream.resolution > 0) "${stream.resolution}p" else "Auto"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ApertureColors.TextPrimary,
                                    )
                                    if (isRecommended) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = Color.White.copy(alpha = 0.14f),
                                            border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.25f)),
                                        ) {
                                            Text(
                                                text = "Preferred",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ApertureColors.AccentWhite,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                                val meta = listOfNotNull(
                                    stream.format.takeIf { it.isNotBlank() },
                                    stream.codec.takeIf { it.isNotBlank() },
                                    formatStreamSize(stream.sizeBytes),
                                    stream.providerName.takeIf { it.isNotBlank() },
                                ).joinToString(" • ")
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ApertureColors.TextTertiary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ApertureColors.AccentWhite),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Play ${stream.qualityLabel}",
                                    tint = ApertureColors.PureBlack,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onFallbackToAperture,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp)
                    .testTag("external_quality_use_aperture_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = ApertureColors.AccentWhite,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Aperture Player",
                    color = ApertureColors.AccentWhite,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
            ) {
                Text("Cancel", color = ApertureColors.TextSecondary)
            }
        },
    )
}

private fun formatStreamSize(bytes: Long): String? {
    if (bytes <= 0L) return null
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(Locale.US, "%.2f GB", mb / 1024.0)
    } else {
        String.format(Locale.US, "%.0f MB", mb)
    }
}
