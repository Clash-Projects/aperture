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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.aperture.app.data.addon.AddonHubConfig
import com.aperture.app.data.addon.InstalledAddon
import com.aperture.app.data.addon.supportedCategories
import com.aperture.app.data.preferences.PlaybackDefaultCategory
import com.aperture.app.ui.theme.ApertureColors

/**
 * In-app themed bottom sheet shown when starting playback from a catalog title
 * (e.g. MDBList or AniList) when no valid default addon is configured for that category.
 * Lets the user pick an addon for this play OR set/clear a default for Movies / TV Series / Anime.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackAddonPickerSheet(
    title: String,
    category: PlaybackDefaultCategory,
    addons: List<InstalledAddon>,
    currentDefaultAddonId: String,
    onSelectAddon: (addon: InstalledAddon, saveAsDefault: Boolean) -> Unit,
    onClearDefault: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isTv = LocalIsTv.current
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
                .widthIn(max = 640.dp)
                .align(Alignment.CenterHorizontally)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = if (isTv) 18.dp else 10.dp)
                .testTag("playback_addon_picker_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Play with Addon",
                        style = MaterialTheme.typography.headlineSmall,
                        color = ApertureColors.TextPrimary,
                    )
                    Text(
                        text = "$title · ${category.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = ApertureColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (currentDefaultAddonId.isNotBlank()) {
                    TextButton(
                        onClick = onClearDefault,
                        modifier = Modifier.apertureFocusRing(shape = CircleShape),
                    ) {
                        Text("Clear default", color = ApertureColors.TextSecondary)
                    }
                }
            }

            if (addons.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No playable addons installed yet. Add one in Settings → Addons.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ApertureColors.TextSecondary,
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                ) {
                    items(addons, key = { it.manifest.id }) { addon ->
                        val manifest = addon.manifest
                        val isDefault = manifest.id == currentDefaultAddonId
                        val rowShape = RoundedCornerShape(18.dp)
                        val cats = manifest.supportedCategories().joinToString(" · ") { it.label }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .apertureFocusRing(shape = rowShape)
                                .clip(rowShape)
                                .background(if (isDefault) ApertureColors.AccentWhite.copy(alpha = 0.14f) else ApertureColors.CharcoalElevated.copy(alpha = 0.65f))
                                .clickable { onSelectAddon(addon, false) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ApertureColors.CharcoalElevated),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (manifest.logoUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = manifest.logoUrl,
                                        contentDescription = manifest.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(40.dp),
                                    )
                                } else {
                                    Icon(Icons.Rounded.Extension, contentDescription = null, tint = ApertureColors.TextPrimary, modifier = Modifier.size(20.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = AddonHubConfig.displayNameFor(manifest),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ApertureColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = cats.ifBlank { manifest.resolvedEcosystem.displayName },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ApertureColors.TextTertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Surface(
                                onClick = { onSelectAddon(addon, true) },
                                shape = CircleShape,
                                color = if (isDefault) ApertureColors.AccentWhite else ApertureColors.CharcoalElevated,
                                border = BorderStroke(0.5.dp, ApertureColors.GlassBorderSubtle),
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .apertureFocusRing(shape = CircleShape),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isDefault) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                        contentDescription = null,
                                        tint = if (isDefault) ApertureColors.OnAccent else ApertureColors.TextPrimary,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = if (isDefault) "Default" else "Set default",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isDefault) ApertureColors.OnAccent else ApertureColors.TextPrimary,
                                    )
                                }
                            }
                            Icon(
                                imageVector = if (isDefault) Icons.Rounded.Check else Icons.Rounded.PlayArrow,
                                contentDescription = "Play",
                                tint = ApertureColors.TextPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
