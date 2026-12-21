package com.aperture.app.ui.screens.settings

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aperture.app.R
import com.aperture.app.data.addon.AddonHubConfig
import com.aperture.app.data.addon.InstalledAddon
import com.aperture.app.ui.components.GlassPanel
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.theme.ApertureColors

@Composable
fun AddonsSection(
    addons: List<InstalledAddon>,
    onInstallUrl: (String, (Result<InstalledAddon>) -> Unit) -> Unit,
    onInstallJson: (String, (Result<InstalledAddon>) -> Unit) -> Unit,
    onInstallUri: (Uri, (Result<InstalledAddon>) -> Unit) -> Unit,
    onRefresh: (String, (Result<InstalledAddon>) -> Unit) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onRemove: (String) -> Unit,
    onStatusMessage: (String) -> Unit,
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var installingAddonId by remember { mutableStateOf<String?>(null) }
    val uriHandler = LocalUriHandler.current

    val directFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onInstallUri(uri) { res ->
                res.onSuccess {
                    onStatusMessage("Installed ${AddonHubConfig.displayNameFor(it.manifest)} v${it.manifest.version}")
                }.onFailure { err ->
                    onStatusMessage(err.message ?: "Failed to import addon file.")
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Addons",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = ApertureColors.TextSecondary,
                modifier = Modifier.padding(start = 4.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = { runCatching { uriHandler.openUri(AddonHubConfig.ADDONS_REPO_URL) } },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(10.dp))
                        .testTag("settings_addons_website_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInNew,
                        contentDescription = "Open addons website",
                        tint = ApertureColors.TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text("Website", color = ApertureColors.TextSecondary, modifier = Modifier.padding(start = 4.dp))
                }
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
                    Text("Custom", color = ApertureColors.AccentWhite)
                }
            }
        }

        // Direct in-app download cards for MovieBox Aperture & Ani.pm
        GlassPanel(shape = RoundedCornerShape(18.dp)) {
            Column(modifier = Modifier.fillMaxWidth()) {
                AddonHubConfig.featuredAddons.forEachIndexed { idx, featured ->
                    if (idx > 0) SettingsDivider()
                    val isInstalled = addons.any { installed ->
                        if (featured.isMovieBox) {
                            AddonHubConfig.isMovieBoxAddon(installed.manifest.id, installed.manifest.name)
                        } else {
                            AddonHubConfig.isAniPmAddon(installed.manifest.id, installed.manifest.name)
                        }
                    }
                    val isInstalling = installingAddonId == featured.id
                    val logoRes = if (featured.isMovieBox) R.drawable.ic_aperture_logo else R.drawable.ic_anipm_logo
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("featured_addon_row_${featured.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ApertureColors.PureBlack)
                                .border(0.5.dp, ApertureColors.GlassBorderSubtle, RoundedCornerShape(10.dp)),
                        ) {
                            Image(
                                painter = painterResource(id = logoRes),
                                contentDescription = featured.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = featured.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = ApertureColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = featured.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = ApertureColors.TextTertiary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (isInstalled) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color(0xFF4ADE80).copy(alpha = 0.14f),
                                border = androidx.compose.foundation.BorderStroke(
                                    0.75.dp,
                                    Color(0xFF4ADE80).copy(alpha = 0.45f),
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Installed",
                                        tint = Color(0xFF4ADE80),
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "Installed",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFFD1FAE5),
                                    )
                                }
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (installingAddonId != null) return@Button
                                    installingAddonId = featured.id
                                    onInstallUrl(featured.manifestUrl) { res ->
                                        installingAddonId = null
                                        res.onSuccess {
                                            onStatusMessage("Installed ${AddonHubConfig.displayNameFor(it.manifest)} v${it.manifest.version}")
                                        }.onFailure { err ->
                                            onStatusMessage(err.message ?: "Could not install ${featured.name}.")
                                        }
                                    }
                                },
                                enabled = installingAddonId == null,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ApertureColors.AccentWhite,
                                    contentColor = ApertureColors.PureBlack,
                                ),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .apertureFocusRing(shape = RoundedCornerShape(10.dp))
                                    .testTag("featured_addon_install_${featured.id}"),
                            ) {
                                if (isInstalling) {
                                    CircularProgressIndicator(
                                        color = ApertureColors.PureBlack,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Text(
                                    text = if (isInstalling) "Installing" else "Download",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(start = 4.dp),
                                )
                            }
                        }
                    }
                }
                SettingsDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 56.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(14.dp))
                        .clickable {
                            runCatching {
                                directFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            }.onFailure {
                                onStatusMessage("No file picker available on this device. Tap Custom to use URL or JSON.")
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("settings_upload_addon_file"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SettingsLeadingIcon(Icons.Rounded.UploadFile)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Upload Addon File",
                            style = MaterialTheme.typography.titleSmall,
                            color = ApertureColors.TextPrimary,
                        )
                        Text(
                            text = "Import an Aperture .json manifest from device storage",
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

        GlassPanel(shape = RoundedCornerShape(18.dp)) {
            if (addons.isEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SettingsLeadingIcon(Icons.Rounded.Extension)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "No addons installed yet",
                            style = MaterialTheme.typography.titleSmall,
                            color = ApertureColors.TextPrimary,
                        )
                        Text(
                            text = "Tap Download on MovieBox Aperture or Ani.pm above to start streaming.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ApertureColors.TextTertiary,
                        )
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    addons.forEachIndexed { idx, addon ->
                        if (idx > 0) SettingsDivider()
                        val manifest = addon.manifest
                        val displayName = AddonHubConfig.displayNameFor(manifest)
                        val isMovieBox = AddonHubConfig.isMovieBoxAddon(manifest.id, manifest.name)
                        val isAniPm = AddonHubConfig.isAniPmAddon(manifest.id, manifest.name)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                                .testTag("addon_item_${manifest.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            when {
                                isMovieBox -> {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(ApertureColors.PureBlack)
                                            .border(0.5.dp, ApertureColors.GlassBorderSubtle, RoundedCornerShape(10.dp)),
                                    ) {
                                        Image(
                                            painter = painterResource(id = R.drawable.ic_aperture_logo),
                                            contentDescription = displayName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                                isAniPm -> {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(ApertureColors.PureBlack)
                                            .border(0.5.dp, ApertureColors.GlassBorderSubtle, RoundedCornerShape(10.dp)),
                                    ) {
                                        Image(
                                            painter = painterResource(id = R.drawable.ic_anipm_logo),
                                            contentDescription = displayName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                                else -> SettingsLeadingIcon(Icons.Rounded.Extension)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$displayName v${manifest.version}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = ApertureColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = buildString {
                                        if (manifest.isStremioHttp) {
                                            append("Stremio HTTP")
                                            if (manifest.stremioCatalogs.isNotEmpty()) append(" • Catalog")
                                            if (manifest.supportsStremioStream) append(" • Stream")
                                        } else {
                                            append(manifest.type)
                                        }
                                        append(" • ")
                                        append(manifest.baseUrl.removePrefix("https://"))
                                        if (manifest.isEmbedOnly) append(" • Embed")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ApertureColors.TextTertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (addon.sourceUrl.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            onRefresh(manifest.id) { res ->
                                                res.onSuccess {
                                                    onStatusMessage("Refreshed ${AddonHubConfig.displayNameFor(it.manifest)} v${it.manifest.version}")
                                                }.onFailure { err ->
                                                    onStatusMessage(err.message ?: "Could not refresh addon.")
                                                }
                                            }
                                        },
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
                                    onClick = {
                                        onRemove(manifest.id)
                                        onStatusMessage("Removed $displayName")
                                    },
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
                                    onCheckedChange = { enabled -> onToggle(manifest.id, enabled) },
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
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddAddonDialog(
            onDismiss = { showAddDialog = false },
            onInstallUrl = { url ->
                showAddDialog = false
                onInstallUrl(url) { res ->
                    res.onSuccess {
                        onStatusMessage("Installed ${AddonHubConfig.displayNameFor(it.manifest)} v${it.manifest.version}")
                    }.onFailure { err ->
                        onStatusMessage(err.message ?: "Failed to install addon.")
                    }
                }
            },
            onInstallJson = { rawJson ->
                showAddDialog = false
                onInstallJson(rawJson) { res ->
                    res.onSuccess {
                        onStatusMessage("Installed ${AddonHubConfig.displayNameFor(it.manifest)} v${it.manifest.version}")
                    }.onFailure { err ->
                        onStatusMessage(err.message ?: "Invalid addon manifest JSON.")
                    }
                }
            },
            onInstallUri = { uri ->
                showAddDialog = false
                onInstallUri(uri) { res ->
                    res.onSuccess {
                        onStatusMessage("Installed ${AddonHubConfig.displayNameFor(it.manifest)} v${it.manifest.version}")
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

@Composable
private fun AddAddonDialog(
    onDismiss: () -> Unit,
    onInstallUrl: (String) -> Unit,
    onInstallJson: (String) -> Unit,
    onInstallUri: (Uri) -> Unit,
    onPickerUnavailable: () -> Unit,
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf("URL") }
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
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Supports Aperture (.json) and Stremio / Nuvio HTTP addons (HTTPS or stremio:// manifest.json). Local .js scraper scripts are not executed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ApertureColors.TextSecondary,
                )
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
                            label = { Text("Manifest URL (https:// or stremio://)") },
                            placeholder = { Text("https://.../manifest.json") },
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
                                    dialogFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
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
                                text = if (selectedFileName.isBlank()) "Choose .json File" else "Change File",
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
                            placeholder = { Text("{\"id\":\"pm.ani.official\",...}") },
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
            TextButton(
                onClick = {
                    when (mode) {
                        "URL" -> onInstallUrl(urlInput.trim())
                        "File" -> selectedFileUri?.let(onInstallUri)
                        else -> onInstallJson(jsonInput.trim())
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
