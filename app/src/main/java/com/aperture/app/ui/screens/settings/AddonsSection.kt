package com.aperture.app.ui.screens.settings

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aperture.app.R
import com.aperture.app.data.addon.AddonEcosystem
import com.aperture.app.data.addon.AddonHubConfig
import com.aperture.app.data.addon.AddonManifest
import com.aperture.app.data.addon.InstalledAddon
import com.aperture.app.ui.components.GlassPanel
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.theme.ApertureColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddonsSection(
    addons: List<InstalledAddon>,
    onInstallUrl: (String, String, (Result<InstalledAddon>) -> Unit) -> Unit,
    onInstallJson: (String, String, (Result<InstalledAddon>) -> Unit) -> Unit,
    onInstallUri: (Uri, String, (Result<InstalledAddon>) -> Unit) -> Unit,
    onRefresh: (String, (Result<InstalledAddon>) -> Unit) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onToggleProvider: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onToggleAllProviders: (String, Boolean) -> Unit = { _, _ -> },
    onRemove: (String) -> Unit,
    onStatusMessage: (String) -> Unit,
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var selectedEcosystemFilter by remember { mutableStateOf<AddonEcosystem?>(null) }
    var expandedAddonIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val directFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val hint = selectedEcosystemFilter?.key.orEmpty()
            onInstallUri(uri, hint) { res ->
                res.onSuccess {
                    onStatusMessage(
                        "Installed ${AddonHubConfig.displayNameFor(it.manifest)} (${it.manifest.resolvedEcosystem.displayName}) v${it.manifest.version}",
                    )
                }.onFailure { err ->
                    onStatusMessage(err.message ?: "Failed to import addon file.")
                }
            }
        }
    }

    val ecosystemCounts = remember(addons) {
        AddonEcosystem.entries.associateWith { eco ->
            addons.count { it.manifest.resolvedEcosystem == eco }
        }
    }

    val filteredAddons = remember(addons, selectedEcosystemFilter) {
        if (selectedEcosystemFilter == null) {
            addons
        } else {
            addons.filter { it.manifest.resolvedEcosystem == selectedEcosystemFilter }
        }
    }

    val groupedAddons = remember(filteredAddons) {
        AddonEcosystem.entries.mapNotNull { eco ->
            val list = filteredAddons.filter { it.manifest.resolvedEcosystem == eco }
            if (list.isEmpty()) null else eco to list
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Addons & Providers",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = ApertureColors.TextSecondary,
                modifier = Modifier.padding(start = 4.dp),
            )
            TextButton(
                onClick = { showAddDialog = true },
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .apertureFocusRing(shape = RoundedCornerShape(10.dp))
                    .testTag("settings_add_addon_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = ApertureColors.AccentWhite,
                    modifier = Modifier.size(18.dp),
                )
                Text("Add Addon", color = ApertureColors.AccentWhite, modifier = Modifier.padding(start = 4.dp))
            }
        }

        // Install by URL / JSON or upload local .json manifest
        GlassPanel(shape = RoundedCornerShape(18.dp)) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 58.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(14.dp))
                        .clickable { showAddDialog = true }
                        .padding(horizontal = 14.dp, vertical = 11.dp)
                        .testTag("settings_add_addon_url_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SettingsLeadingIcon(Icons.Rounded.Link)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Install by URL or JSON",
                            style = MaterialTheme.typography.titleSmall,
                            color = ApertureColors.TextPrimary,
                        )
                        Text(
                            text = "Stremio, Nuvio (.json / .js), CloudStream (repo / .cs3), Zangetsu & Aperture",
                            style = MaterialTheme.typography.labelSmall,
                            color = ApertureColors.TextTertiary,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ApertureColors.CharcoalElevated,
                        border = BorderStroke(0.5.dp, ApertureColors.GlassBorderSubtle),
                    ) {
                        Text(
                            text = "Install",
                            style = MaterialTheme.typography.labelMedium,
                            color = ApertureColors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
                SettingsDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 58.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(14.dp))
                        .clickable {
                            runCatching {
                                directFileLauncher.launch(arrayOf("*/*"))
                            }.onFailure {
                                onStatusMessage("No file picker available on this device. Tap Install to paste URL or JSON.")
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 11.dp)
                        .testTag("settings_upload_addon_file"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SettingsLeadingIcon(Icons.Rounded.UploadFile)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Upload .json, .js, or .cs3 File",
                            style = MaterialTheme.typography.titleSmall,
                            color = ApertureColors.TextPrimary,
                        )
                        Text(
                            text = "Import manifests, Nuvio .js plugins, or CloudStream .cs3 / plugins lists",
                            style = MaterialTheme.typography.labelSmall,
                            color = ApertureColors.TextTertiary,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ApertureColors.CharcoalElevated,
                        border = BorderStroke(0.5.dp, ApertureColors.GlassBorderSubtle),
                    ) {
                        Text(
                            text = "Browse",
                            style = MaterialTheme.typography.labelMedium,
                            color = ApertureColors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }

        // Ecosystem filter bar
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            item(key = "eco_all") {
                val selected = selectedEcosystemFilter == null
                FilterChip(
                    selected = selected,
                    onClick = { selectedEcosystemFilter = null },
                    label = { Text("All (${addons.size})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ApertureColors.AccentWhite,
                        selectedLabelColor = ApertureColors.PureBlack,
                        containerColor = ApertureColors.Charcoal,
                        labelColor = ApertureColors.TextSecondary,
                    ),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp)
                        .testTag("ecosystem_filter_all"),
                )
            }
            items(AddonEcosystem.entries, key = { "eco_${it.key}" }) { eco ->
                val count = ecosystemCounts[eco] ?: 0
                val selected = selectedEcosystemFilter == eco
                FilterChip(
                    selected = selected,
                    onClick = {
                        selectedEcosystemFilter = if (selected) null else eco
                    },
                    label = {
                        Text(if (count > 0) "${eco.displayName} ($count)" else eco.displayName)
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ApertureColors.AccentWhite,
                        selectedLabelColor = ApertureColors.PureBlack,
                        containerColor = ApertureColors.Charcoal,
                        labelColor = if (count > 0) ApertureColors.TextPrimary else ApertureColors.TextTertiary,
                    ),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp)
                        .testTag("ecosystem_filter_${eco.key}"),
                )
            }
        }

        // Installed addons & providers grouped by ecosystem
        if (filteredAddons.isEmpty()) {
            GlassPanel(shape = RoundedCornerShape(18.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SettingsLeadingIcon(Icons.Rounded.Extension)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (selectedEcosystemFilter == null) {
                                "No addons installed yet"
                            } else {
                                "No ${selectedEcosystemFilter!!.displayName} addons installed"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = ApertureColors.TextPrimary,
                        )
                        Text(
                            text = "Add any HTTPS or stremio:// manifest.json URL or upload a .json manifest for Stremio, Nuvio, CloudStream, Zangetsu, or Aperture.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ApertureColors.TextTertiary,
                        )
                    }
                }
            }
        } else {
            groupedAddons.forEach { (ecosystem, ecoAddons) ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(ecosystemAccentColor(ecosystem)),
                            )
                            Text(
                                text = ecosystem.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = ApertureColors.TextPrimary,
                            )
                        }
                        val activeCount = ecoAddons.count { it.isEnabled }
                        Text(
                            text = "$activeCount/${ecoAddons.size} active",
                            style = MaterialTheme.typography.labelSmall,
                            color = ApertureColors.TextTertiary,
                        )
                    }

                    GlassPanel(shape = RoundedCornerShape(18.dp)) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            ecoAddons.forEachIndexed { idx, addon ->
                                if (idx > 0) SettingsDivider()
                                InstalledAddonRow(
                                    addon = addon,
                                    isExpanded = addon.manifest.id in expandedAddonIds,
                                    onToggleExpand = {
                                        expandedAddonIds = if (addon.manifest.id in expandedAddonIds) {
                                            expandedAddonIds - addon.manifest.id
                                        } else {
                                            expandedAddonIds + addon.manifest.id
                                        }
                                    },
                                    onRefresh = {
                                        onRefresh(addon.manifest.id) { res ->
                                            res.onSuccess {
                                                onStatusMessage(
                                                    "Refreshed ${AddonHubConfig.displayNameFor(it.manifest)} v${it.manifest.version}",
                                                )
                                            }.onFailure { err ->
                                                onStatusMessage(err.message ?: "Could not refresh addon.")
                                            }
                                        }
                                    },
                                    onRemove = {
                                        val name = AddonHubConfig.displayNameFor(addon.manifest)
                                        onRemove(addon.manifest.id)
                                        onStatusMessage("Removed $name")
                                    },
                                    onToggle = { enabled -> onToggle(addon.manifest.id, enabled) },
                                    onToggleProvider = { providerId, enabled ->
                                        onToggleProvider(addon.manifest.id, providerId, enabled)
                                    },
                                    onToggleAllProviders = { enabled ->
                                        onToggleAllProviders(addon.manifest.id, enabled)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddAddonDialog(
            initialEcosystem = selectedEcosystemFilter,
            onDismiss = { showAddDialog = false },
            onInstallUrl = { url, ecosystemHint ->
                showAddDialog = false
                onInstallUrl(url, ecosystemHint) { res ->
                    res.onSuccess {
                        onStatusMessage(
                            "Installed ${AddonHubConfig.displayNameFor(it.manifest)} (${it.manifest.resolvedEcosystem.displayName}) v${it.manifest.version}",
                        )
                    }.onFailure { err ->
                        onStatusMessage(err.message ?: "Failed to install addon.")
                    }
                }
            },
            onInstallJson = { rawJson, ecosystemHint ->
                showAddDialog = false
                onInstallJson(rawJson, ecosystemHint) { res ->
                    res.onSuccess {
                        onStatusMessage(
                            "Installed ${AddonHubConfig.displayNameFor(it.manifest)} (${it.manifest.resolvedEcosystem.displayName}) v${it.manifest.version}",
                        )
                    }.onFailure { err ->
                        onStatusMessage(err.message ?: "Invalid addon manifest JSON.")
                    }
                }
            },
            onInstallUri = { uri, ecosystemHint ->
                showAddDialog = false
                onInstallUri(uri, ecosystemHint) { res ->
                    res.onSuccess {
                        onStatusMessage(
                            "Installed ${AddonHubConfig.displayNameFor(it.manifest)} (${it.manifest.resolvedEcosystem.displayName}) v${it.manifest.version}",
                        )
                    }.onFailure { err ->
                        onStatusMessage(err.message ?: "Failed to import addon file.")
                    }
                }
            },
            onPickerUnavailable = {
                onStatusMessage("No file picker available on this device. Use URL or JSON paste instead.")
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InstalledAddonRow(
    addon: InstalledAddon,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onRefresh: () -> Unit,
    onRemove: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onToggleProvider: (String, Boolean) -> Unit,
    onToggleAllProviders: (Boolean) -> Unit,
) {
    val manifest = addon.manifest
    val displayName = AddonHubConfig.displayNameFor(manifest)
    val ecosystem = manifest.resolvedEcosystem
    val providers = manifest.resolvedProviders
    val accent = ecosystemAccentColor(ecosystem)
    val hostLabel = manifest.baseUrl.removePrefix("https://").substringBefore('/')

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("addon_item_${manifest.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AddonAvatarIcon(manifest = manifest, displayName = displayName, accent = accent)

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "$displayName v${manifest.version}",
                        style = MaterialTheme.typography.titleSmall,
                        color = ApertureColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accent.copy(alpha = 0.16f),
                        border = BorderStroke(0.5.dp, accent.copy(alpha = 0.45f)),
                    ) {
                        Text(
                            text = ecosystem.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
                Text(
                    text = buildAddonSummaryLine(manifest, hostLabel),
                    style = MaterialTheme.typography.labelSmall,
                    color = ApertureColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (addon.sourceUrl.isNotBlank()) {
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                            .testTag("addon_refresh_${manifest.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh $displayName",
                            tint = ApertureColors.TextTertiary,
                        )
                    }
                }
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                        .testTag("addon_remove_${manifest.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Remove $displayName",
                        tint = ApertureColors.TextTertiary,
                    )
                }
                Switch(
                    checked = addon.isEnabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier
                        .apertureFocusRing(shape = RoundedCornerShape(50), borderWidth = 2.dp)
                        .testTag("addon_toggle_${manifest.id}"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ApertureColors.PureBlack,
                        checkedTrackColor = ApertureColors.AccentWhite,
                    ),
                )
            }
        }

        // Provider / catalog badges preview
        if (providers.isNotEmpty() || manifest.stremioCatalogs.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                providers.take(3).forEach { provider ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ApertureColors.PureBlack.copy(alpha = 0.45f),
                        border = BorderStroke(0.5.dp, ApertureColors.GlassBorderSubtle),
                    ) {
                        val langBadge = provider.languages.joinToString(", ")
                        Text(
                            text = if (langBadge.isNotBlank()) {
                                "${provider.name} ($langBadge)"
                            } else {
                                provider.name
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = ApertureColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                if (providers.size > 3) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ApertureColors.CharcoalElevated,
                    ) {
                        Text(
                            text = "+${providers.size - 3} providers",
                            style = MaterialTheme.typography.labelSmall,
                            color = ApertureColors.TextTertiary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                if (providers.isEmpty() && manifest.stremioCatalogs.isNotEmpty()) {
                    manifest.stremioCatalogs.take(3).forEach { cat ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ApertureColors.PureBlack.copy(alpha = 0.45f),
                            border = BorderStroke(0.5.dp, ApertureColors.GlassBorderSubtle),
                        ) {
                            Text(
                                text = cat.name.ifBlank { cat.id },
                                style = MaterialTheme.typography.labelSmall,
                                color = ApertureColors.TextSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        }

        // Expandable details trigger (providers, catalogs, capabilities, endpoints)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp)
                .clickable { onToggleExpand() }
                .padding(horizontal = 6.dp, vertical = 6.dp)
                .testTag("addon_expand_${manifest.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (isExpanded) {
                    "Hide providers & manifest info"
                } else {
                    val count = providers.size
                    if (count > 0) "View $count provider${if (count == 1) "" else "s"} & details" else "View addon details"
                },
                style = MaterialTheme.typography.labelMedium,
                color = ApertureColors.TextSecondary,
            )
            Icon(
                imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (isExpanded) "Collapse details" else "Expand details",
                tint = ApertureColors.TextTertiary,
                modifier = Modifier.size(18.dp),
            )
        }

        AnimatedVisibility(visible = isExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ApertureColors.PureBlack.copy(alpha = 0.42f))
                    .border(0.5.dp, ApertureColors.GlassBorderSubtle, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (manifest.description.isNotBlank()) {
                    Text(
                        text = manifest.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = ApertureColors.TextSecondary,
                    )
                }
                if (providers.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val activeProvidersCount = providers.count { it.isEnabled }
                        Text(
                            text = "Providers ($activeProvidersCount/${providers.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = ApertureColors.TextPrimary,
                        )
                        if (providers.size > 1) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = { onToggleAllProviders(true) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                ) {
                                    Text("All On", style = MaterialTheme.typography.labelSmall, color = ApertureColors.AccentWhite)
                                }
                                TextButton(
                                    onClick = { onToggleAllProviders(false) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                ) {
                                    Text("All Off", style = MaterialTheme.typography.labelSmall, color = ApertureColors.TextTertiary)
                                }
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        providers.forEach { provider ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ApertureColors.Charcoal.copy(alpha = 0.55f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = provider.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (provider.isEnabled) ApertureColors.TextPrimary else ApertureColors.TextTertiary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (provider.format.isNotBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(5.dp),
                                                color = ApertureColors.PureBlack.copy(alpha = 0.6f),
                                            ) {
                                                Text(
                                                    text = provider.format.uppercase(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = accent,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                                )
                                            }
                                        }
                                    }
                                    val metaParts = buildList {
                                        if (provider.types.isNotEmpty()) add(provider.types.joinToString("/").uppercase())
                                        if (provider.languages.isNotEmpty()) add(provider.languages.joinToString(", "))
                                    }
                                    if (metaParts.isNotEmpty()) {
                                        Text(
                                            text = metaParts.joinToString(" • "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ApertureColors.TextTertiary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (providers.size > 1) {
                                    Switch(
                                        checked = provider.isEnabled,
                                        onCheckedChange = { onToggleProvider(provider.id, it) },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = ApertureColors.PureBlack,
                                            checkedTrackColor = ApertureColors.AccentWhite,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
                if (manifest.stremioCatalogs.isNotEmpty()) {
                    Text(
                        text = "Catalogs (${manifest.stremioCatalogs.size}): " +
                            manifest.stremioCatalogs.joinToString(", ") { "${it.name.ifBlank { it.id }} (${it.type})" },
                        style = MaterialTheme.typography.labelSmall,
                        color = ApertureColors.TextSecondary,
                    )
                }
                val techMeta = buildList {
                    add("Protocol: ${manifest.type}")
                    if (manifest.capabilities.isNotEmpty()) add("Caps: ${manifest.capabilities.joinToString(", ")}")
                    if (manifest.stremioIdPrefixes.isNotEmpty()) add("IDs: ${manifest.stremioIdPrefixes.joinToString(", ")}")
                    if (manifest.endpoints.streamPath.isNotBlank()) add("Stream: ${manifest.endpoints.streamPath}")
                    add("Host: ${manifest.baseUrl}")
                }
                Text(
                    text = techMeta.joinToString("\n"),
                    style = MaterialTheme.typography.labelSmall,
                    color = ApertureColors.TextTertiary,
                )
            }
        }
    }
}

@Composable
private fun AddonAvatarIcon(
    manifest: AddonManifest,
    displayName: String,
    accent: Color,
) {
    val boxMod = Modifier
        .size(36.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(ApertureColors.PureBlack)
        .border(0.75.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))

    when {
        manifest.logoUrl.isNotBlank() -> {
            Box(modifier = boxMod) {
                AsyncImage(
                    model = manifest.logoUrl,
                    contentDescription = displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        AddonHubConfig.isMovieBoxAddon(manifest.id, manifest.name) -> {
            Box(modifier = boxMod) {
                Image(
                    painter = painterResource(id = R.drawable.ic_aperture_logo),
                    contentDescription = displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        AddonHubConfig.isAniPmAddon(manifest.id, manifest.name) -> {
            Box(modifier = boxMod) {
                Image(
                    painter = painterResource(id = R.drawable.ic_anipm_logo),
                    contentDescription = displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        else -> {
            Box(
                modifier = boxMod,
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = manifest.resolvedEcosystem.displayName.take(2).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
            }
        }
    }
}

@Composable
internal fun ecosystemAccentColor(ecosystem: AddonEcosystem): Color = when (ecosystem) {
    AddonEcosystem.STREMIO -> Color(0xFFA78BFA)
    AddonEcosystem.NUVIO -> Color(0xFF38BDF8)
    AddonEcosystem.CLOUDSTREAM -> Color(0xFF60A5FA)
    AddonEcosystem.ZANGETSU -> Color(0xFFF97316)
    AddonEcosystem.APERTURE -> Color(0xFF4ADE80)
}

private fun buildAddonSummaryLine(manifest: AddonManifest, hostLabel: String): String = buildString {
    if (manifest.isStremioHttp) {
        append("Stremio HTTP")
        if (manifest.stremioCatalogs.isNotEmpty()) append(" • Catalog")
        if (manifest.supportsStremioStream) append(" • Stream")
    } else {
        append(manifest.type)
        if (manifest.supportsStreamResolution) append(" • Stream")
    }
    if (manifest.resolvedProviders.isNotEmpty()) {
        append(" • ${manifest.resolvedProviders.size} provider")
        if (manifest.resolvedProviders.size != 1) append("s")
    }
    if (hostLabel.isNotBlank()) {
        append(" • ")
        append(hostLabel)
    }
    if (manifest.isEmbedOnly) append(" • Embed")
}

@Composable
private fun AddAddonDialog(
    initialEcosystem: AddonEcosystem?,
    onDismiss: () -> Unit,
    onInstallUrl: (String, String) -> Unit,
    onInstallJson: (String, String) -> Unit,
    onInstallUri: (Uri, String) -> Unit,
    onPickerUnavailable: () -> Unit,
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf("URL") }
    var selectedEcosystem by remember(initialEcosystem) { mutableStateOf(initialEcosystem) }
    var urlInput by remember { mutableStateOf("") }
    var jsonInput by remember { mutableStateOf("") }
    var selectedFileUri by remember { mutableStateOf<Uri?>(null) }
    var selectedFileName by remember { mutableStateOf("") }

    val dialogFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            selectedFileUri = uri
            selectedFileName = resolveDisplayFileName(context, uri) ?: "manifest.json"
        }
    }

    val canSubmit = when (mode) {
        "URL" -> urlInput.isNotBlank()
        "File" -> selectedFileUri != null
        else -> jsonInput.isNotBlank()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ApertureColors.CharcoalElevated,
        title = { Text("Add Addon", color = ApertureColors.TextPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Install Stremio, Nuvio (.json / .js), CloudStream (repo / .cs3), Zangetsu, or Aperture addons by URL, pasted JSON/JS, or local file upload.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ApertureColors.TextSecondary,
                )

                Text(
                    text = "Ecosystem",
                    style = MaterialTheme.typography.labelMedium,
                    color = ApertureColors.TextSecondary,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item(key = "add_eco_auto") {
                        FilterChip(
                            selected = selectedEcosystem == null,
                            onClick = { selectedEcosystem = null },
                            label = { Text("Auto") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ApertureColors.AccentWhite,
                                selectedLabelColor = ApertureColors.PureBlack,
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                        )
                    }
                    items(AddonEcosystem.entries, key = { "add_eco_${it.key}" }) { eco ->
                        FilterChip(
                            selected = selectedEcosystem == eco,
                            onClick = { selectedEcosystem = eco },
                            label = { Text(eco.displayName) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ApertureColors.AccentWhite,
                                selectedLabelColor = ApertureColors.PureBlack,
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("URL", "File", "JSON").forEach { option ->
                        FilterChip(
                            selected = mode == option,
                            onClick = { mode = option },
                            label = { Text(option) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ApertureColors.AccentWhite,
                                selectedLabelColor = ApertureColors.PureBlack,
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp)
                                .testTag("addon_mode_${option.lowercase()}"),
                        )
                    }
                }
                when (mode) {
                    "URL" -> {
                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            label = { Text("Manifest / Repo / .js / .cs3 URL") },
                            placeholder = { Text("https://.../manifest.json or plugins.json") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("addon_url_input"),
                        )
                    }
                    "File" -> {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    dialogFileLauncher.launch(arrayOf("*/*"))
                                }.onFailure {
                                    onPickerUnavailable()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.75.dp, ApertureColors.GlassBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 52.dp)
                                .apertureFocusRing(shape = RoundedCornerShape(12.dp))
                                .testTag("addon_pick_file_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.UploadFile,
                                contentDescription = null,
                                tint = ApertureColors.AccentWhite,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (selectedFileName.isBlank()) "Choose .json / .js / .cs3 File" else "Change File",
                                color = ApertureColors.AccentWhite,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        if (selectedFileName.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ApertureColors.PureBlack.copy(alpha = 0.5f),
                                border = BorderStroke(0.5.dp, ApertureColors.GlassBorderSubtle),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Description,
                                        contentDescription = null,
                                        tint = ApertureColors.AccentWhite,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = selectedFileName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ApertureColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        OutlinedTextField(
                            value = jsonInput,
                            onValueChange = { jsonInput = it },
                            label = { Text("Manifest JSON") },
                            placeholder = { Text("{\"id\":\"example.addon\",...}") },
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 220.dp)
                                .testTag("addon_json_input"),
                        )
                    }
                }
            }
        },
        confirmButton = {
            val ecoHint = selectedEcosystem?.key.orEmpty()
            TextButton(
                onClick = {
                    when (mode) {
                        "URL" -> onInstallUrl(urlInput.trim(), ecoHint)
                        "File" -> selectedFileUri?.let { onInstallUri(it, ecoHint) }
                        else -> onInstallJson(jsonInput.trim(), ecoHint)
                    }
                },
                enabled = canSubmit,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp)
                    .testTag("addon_submit_button"),
            ) {
                Text(
                    "Install",
                    color = if (canSubmit) ApertureColors.AccentWhite else ApertureColors.TextTertiary,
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

private fun resolveDisplayFileName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) cursor.getString(idx) else null
        } else {
            null
        }
    }
}.getOrNull()?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/')
