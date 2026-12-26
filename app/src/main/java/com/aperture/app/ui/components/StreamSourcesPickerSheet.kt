package com.aperture.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aperture.app.domain.model.ProviderResolutionResult
import com.aperture.app.domain.model.StreamSource
import com.aperture.app.ui.theme.ApertureColors

/**
 * In-app themed bottom sheet listing every actual playable stream across addons.
 * Features a top "Remember this for me" toggle so next time the user presses Play
 * on that exact movie, series, or anime it launches the chosen stream automatically
 * (while still letting them pick any other stream via Sources).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreamSourcesPickerSheet(
    title: String,
    subtitle: String = "",
    isLoading: Boolean,
    results: List<ProviderResolutionResult>,
    hasRememberedChoice: Boolean = false,
    onSelectStream: (providerId: String, providerName: String, stream: StreamSource, rememberForTitle: Boolean) -> Unit,
    onForgetRemembered: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val isTv = LocalIsTv.current
    var rememberChoice by remember { mutableStateOf(hasRememberedChoice) }
    val allEntries = remember(results) {
        results.flatMap { res ->
            res.streams.map { stream ->
                Triple(res.providerId, res.providerName, stream)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = ApertureColors.Charcoal,
        contentColor = ApertureColors.TextPrimary,
        dragHandle = if (isTv) null else {
            { BottomSheetDefaults.DragHandle(color = ApertureColors.TextTertiary.copy(alpha = 0.42f)) }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .align(Alignment.CenterHorizontally)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = if (isTv) 18.dp else 10.dp)
                .testTag("stream_sources_picker_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = ApertureColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (hasRememberedChoice) {
                    TextButton(
                        onClick = onForgetRemembered,
                        modifier = Modifier.apertureFocusRing(shape = CircleShape),
                    ) {
                        Text("Forget saved", color = ApertureColors.TextSecondary)
                    }
                }
            }

            // Top "Remember this for me" toggle bar
            Surface(
                onClick = { rememberChoice = !rememberChoice },
                shape = RoundedCornerShape(16.dp),
                color = if (rememberChoice) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.06f),
                border = BorderStroke(
                    width = 0.75.dp,
                    color = if (rememberChoice) Color.White.copy(alpha = 0.32f) else Color.White.copy(alpha = 0.12f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .apertureFocusRing(shape = RoundedCornerShape(16.dp))
                    .testTag("stream_remember_toggle"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = if (rememberChoice) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = "Remember this for me",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                            Text(
                                text = "Auto-play your selected stream next time for this title (change anytime in Sources)",
                                style = MaterialTheme.typography.labelSmall,
                                color = ApertureColors.TextTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Switch(
                        checked = rememberChoice,
                        onCheckedChange = null,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = Color.White,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = Color.White.copy(alpha = 0.2f),
                        ),
                    )
                }
            }

            when {
                isLoading && allEntries.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ApertureLoadingIndicator(size = 32.dp, color = Color.White, strokeWidth = 2.dp)
                            Text(
                                text = "Finding streams across your addons…",
                                style = MaterialTheme.typography.bodySmall,
                                color = ApertureColors.TextSecondary,
                            )
                        }
                    }
                }

                allEntries.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "No playable streams found. Check your enabled addons in Settings → Addons.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ApertureColors.TextSecondary,
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 340.dp),
                    ) {
                        items(
                            items = allEntries,
                            key = { (provId, _, st) -> "${provId}_${st.id}_${st.url}" },
                        ) { (provId, provName, stream) ->
                            val rowShape = RoundedCornerShape(16.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .apertureFocusRing(shape = rowShape)
                                    .clip(rowShape)
                                    .background(Color.White.copy(alpha = 0.06f))
                                    .clickable {
                                        onSelectStream(provId, provName, stream, rememberChoice)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                // Quality badge
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (stream.resolution >= 2160) Color(0xFF38BDF8).copy(alpha = 0.24f) else Color.White.copy(alpha = 0.14f),
                                ) {
                                    Text(
                                        text = when {
                                            stream.resolution >= 2160 -> "4K"
                                            stream.resolution >= 1080 -> "1080p"
                                            stream.resolution >= 720 -> "720p"
                                            stream.resolution > 0 -> "${stream.resolution}p"
                                            else -> "HD"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (stream.resolution >= 2160) Color(0xFF7DD3FC) else Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = stream.qualityLabel.ifBlank { stream.label.ifBlank { provName } },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val meta = listOf(
                                        provName,
                                        stream.format,
                                        stream.audioLang.uppercase().takeIf { it.isNotBlank() }.orEmpty(),
                                        stream.codec.takeIf { it.isNotBlank() }.orEmpty(),
                                    ).filter { it.isNotBlank() }.joinToString(" · ")
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ApertureColors.TextTertiary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Play stream",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
