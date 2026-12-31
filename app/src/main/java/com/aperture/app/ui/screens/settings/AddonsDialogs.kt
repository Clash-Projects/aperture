package com.aperture.app.ui.screens.settings

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.aperture.app.data.addon.AddonProviderEntry
import com.aperture.app.data.addon.AddonTestResult
import com.aperture.app.data.addon.InstalledAddon
import com.aperture.app.data.addon.SavedAddonRepository
import com.aperture.app.data.addon.resolvedContentType
import com.aperture.app.data.addon.supportedCategories
import com.aperture.app.data.addon.supportedLanguages
import com.aperture.app.data.extension.InstalledNativeExtension
import com.aperture.app.data.extension.NativeExtensionConsentRequiredException
import com.aperture.app.data.extension.NativeExtensionTrustLevel
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.ApertureSwitch
import com.aperture.app.ui.components.LocalUiStyle
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.theme.ApertureColors
import com.aperture.app.ui.theme.ApertureMotion
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RepositoryManagementDialog(
    repositories: List<SavedAddonRepository>,
    installedAddons: List<InstalledAddon>,
    initialEcosystem: AddonEcosystem?,
    initialRepoId: String? = null,
    onDismiss: () -> Unit,
    onFetchRepoUrl: (String, String, (Result<SavedAddonRepository>) -> Unit) -> Unit,
    onFetchRepoJson: (String, String, (Result<SavedAddonRepository>) -> Unit) -> Unit,
    onFetchRepoUri: (Uri, String, (Result<SavedAddonRepository>) -> Unit) -> Unit,
    onInstallDirectUrl: (String, String, (Result<InstalledAddon>) -> Unit) -> Unit,
    onRefreshRepo: (String, (Result<SavedAddonRepository>) -> Unit) -> Unit,
    onRemoveRepo: (String) -> Unit,
    onInstallSelectedProviders: (String, Set<String>, String, (Result<InstalledAddon>) -> Unit) -> Unit,
    onStatusMessage: (String) -> Unit,
    onRepoAdded: (SavedAddonRepository) -> Unit = {},
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf("URL") }
    var selectedEcosystem by remember(initialEcosystem) { mutableStateOf(initialEcosystem) }
    var urlInput by remember { mutableStateOf("") }
    var jsonInput by remember { mutableStateOf("") }
    var selectedFileUri by remember { mutableStateOf<Uri?>(null) }
    var selectedFileName by remember { mutableStateOf("") }
    var isFetching by remember { mutableStateOf(false) }
    var dialogFeedback by remember { mutableStateOf<String?>(null) }
    var activeRepoId by remember(repositories, initialRepoId) {
        mutableStateOf(
            initialRepoId?.takeIf { target -> repositories.any { it.id == target } }
                ?: repositories.firstOrNull()?.id,
        )
    }
    var selectedProviderIds by remember(activeRepoId) { mutableStateOf<Set<String>>(emptySet()) }
    var preferredLanguage by remember(activeRepoId) { mutableStateOf("") }

    val fileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            selectedFileUri = uri
            selectedFileName = resolveDisplayFileName(context, uri) ?: "repository.json"
        }
    }

    val isAddOnlyMode = initialRepoId == null
    val activeRepo = if (isAddOnlyMode) null else repositories.firstOrNull { it.id == activeRepoId }
    val installedProviderIdsForRepo = remember(installedAddons, activeRepo) {
        if (activeRepo == null) emptySet()
        else installedAddons
            .firstOrNull { it.manifest.id == activeRepo.id }
            ?.manifest?.resolvedProviders?.map { it.id }?.toSet().orEmpty()
    }

    val isRepoExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val repoScheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = if (isRepoExpressive) RoundedCornerShape(28.dp) else androidx.compose.material3.AlertDialogDefaults.shape,
        containerColor = if (isRepoExpressive) repoScheme.surfaceContainerHigh else if (ApertureColors.IsLight) ApertureColors.ModalSurface else Color(0xE0101218),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isAddOnlyMode) "Add Repository" else (activeRepo?.name ?: "Repository"),
                    color = ApertureColors.TextPrimary,
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.apertureFocusRing(shape = CircleShape, borderWidth = 2.dp),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = ApertureColors.TextSecondary)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (isAddOnlyMode) {
                    Text(
                        text = "Paste a repository URL. Once added, all sources will appear under Available.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ApertureColors.TextSecondary,
                    )

                    if (!dialogFeedback.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ApertureColors.ErrorRed.copy(alpha = 0.14f),
                            border = BorderStroke(0.75.dp, ApertureColors.ErrorRed.copy(alpha = 0.42f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = dialogFeedback!!,
                                style = MaterialTheme.typography.labelMedium,
                                color = ApertureColors.TextPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            )
                        }
                    }

                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = {
                            urlInput = it
                            if (dialogFeedback != null) dialogFeedback = null
                        },
                        label = { Text("Repository URL") },
                        placeholder = { Text("https://.../repo.json") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .apertureFocusRing(shape = RoundedCornerShape(16.dp), borderWidth = 2.dp)
                            .testTag("repo_url_input"),
                    )

                    Button(
                        enabled = urlInput.isNotBlank() && !isFetching,
                        onClick = {
                            isFetching = true
                            dialogFeedback = null
                            onFetchRepoUrl(urlInput.trim(), selectedEcosystem?.key.orEmpty()) { res ->
                                isFetching = false
                                res.onSuccess { repo ->
                                    onStatusMessage("Added ${repo.name} — ${repo.providers.size} source(s) available")
                                    onRepoAdded(repo)
                                }.onFailure { err ->
                                    dialogFeedback = err.message ?: "Failed to add repository."
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ApertureColors.AccentWhite,
                            contentColor = ApertureColors.OnAccent,
                        ),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .apertureFocusRing(shape = RoundedCornerShape(50), borderWidth = 2.dp)
                            .testTag("repo_fetch_button"),
                    ) {
                        if (isFetching) {
                            ApertureLoadingIndicator(
                                size = 18.dp,
                                strokeWidth = 2.dp,
                                color = ApertureColors.OnAccent,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Installing…", fontWeight = FontWeight.SemiBold)
                        } else {
                            Text("Add Repository", fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    if (!dialogFeedback.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ApertureColors.AccentWhite.copy(alpha = 0.14f),
                            border = BorderStroke(0.5.dp, ApertureColors.AccentWhite.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = dialogFeedback!!,
                                style = MaterialTheme.typography.labelMedium,
                                color = ApertureColors.TextPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                // Active repository provider selector
                if (activeRepo != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ApertureColors.PureBlack.copy(alpha = 0.45f),
                        border = BorderStroke(0.5.dp, ApertureColors.GlassBorderSubtle),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = activeRepo.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = ApertureColors.TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    if (activeRepo.description.isNotBlank()) {
                                        Text(
                                            text = activeRepo.description,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ApertureColors.TextTertiary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Row {
                                    if (activeRepo.url.isNotBlank()) {
                                        IconButton(
                                            onClick = {
                                                isFetching = true
                                                onRefreshRepo(activeRepo.id) { res ->
                                                    isFetching = false
                                                    res.onSuccess {
                                                        dialogFeedback = "Refreshed ${it.name}"
                                                    }.onFailure {
                                                        dialogFeedback = it.message ?: "Refresh failed."
                                                    }
                                                }
                                            },
                                        ) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh repository", tint = ApertureColors.TextSecondary)
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            onRemoveRepo(activeRepo.id)
                                            dialogFeedback = "Removed repository ${activeRepo.name}"
                                        },
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove repository", tint = ApertureColors.ErrorRed)
                                    }
                                }
                            }

                            // Preferred language selector before installation
                            val repoLanguages = remember(activeRepo) {
                                activeRepo.providers
                                    .flatMap { it.languages }
                                    .map { it.trim().lowercase(Locale.ROOT) }
                                    .filter { it.isNotEmpty() }
                                    .distinct()
                            }
                            if (repoLanguages.isNotEmpty()) {
                                Text(
                                    text = "Preferred Language",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ApertureColors.TextSecondary,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    FilterChip(
                                        selected = preferredLanguage.isBlank(),
                                        onClick = { preferredLanguage = "" },
                                        label = { Text("All / Default") },
                                    )
                                    repoLanguages.forEach { lang ->
                                        FilterChip(
                                            selected = preferredLanguage == lang,
                                            onClick = { preferredLanguage = lang },
                                            label = { Text(lang.uppercase()) },
                                        )
                                    }
                                }
                            }

                            // Individual provider selection
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Select Providers (${selectedProviderIds.size}/${activeRepo.providers.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ApertureColors.TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(
                                        onClick = {
                                            selectedProviderIds = activeRepo.providers.map { it.id }.toSet()
                                        },
                                    ) {
                                        Text("Select All", style = MaterialTheme.typography.labelSmall, color = ApertureColors.AccentWhite)
                                    }
                                    TextButton(onClick = { selectedProviderIds = emptySet() }) {
                                        Text("Clear", style = MaterialTheme.typography.labelSmall, color = ApertureColors.TextTertiary)
                                    }
                                }
                            }

                            activeRepo.providers.forEach { provider ->
                                val isChecked = provider.id in selectedProviderIds
                                val alreadyInstalled = provider.id in installedProviderIdsForRepo
                                val categories = provider.supportedCategories(activeRepo.manifest)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ApertureColors.Charcoal.copy(alpha = 0.65f))
                                        .clickable {
                                            selectedProviderIds = if (isChecked) {
                                                selectedProviderIds - provider.id
                                            } else {
                                                selectedProviderIds + provider.id
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            selectedProviderIds = if (checked) {
                                                selectedProviderIds + provider.id
                                            } else {
                                                selectedProviderIds - provider.id
                                            }
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = ApertureColors.AccentWhite,
                                            checkmarkColor = ApertureColors.OnAccent,
                                        ),
                                    )
                                    ProviderEntryLogo(
                                        provider = provider,
                                        ecosystem = activeRepo.resolvedEcosystem,
                                        modifier = Modifier.size(30.dp),
                                    )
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
                                                style = MaterialTheme.typography.labelLarge,
                                                color = ApertureColors.TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            if (alreadyInstalled) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = Color(0xFF4ADE80).copy(alpha = 0.16f),
                                                ) {
                                                    Text(
                                                        text = "Installed",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color(0xFF4ADE80),
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                                    )
                                                }
                                            }
                                        }
                                        if (provider.description.isNotBlank()) {
                                            Text(
                                                text = provider.description,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ApertureColors.TextTertiary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        val meta = buildList {
                                            add(categories.joinToString(", ") { it.shortLabel })
                                            if (provider.languages.isNotEmpty()) {
                                                add(provider.languages.joinToString(", ") { it.uppercase() })
                                            }
                                            val badgeLabel = provider.displayFormatBadge(activeRepo.resolvedEcosystem)
                                            if (badgeLabel.isNotBlank()) add(badgeLabel)
                                        }.joinToString(" • ")
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ApertureColors.AccentWhite,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }

                            Button(
                                enabled = selectedProviderIds.isNotEmpty(),
                                onClick = {
                                    onInstallSelectedProviders(
                                        activeRepo.id,
                                        selectedProviderIds,
                                        preferredLanguage,
                                    ) { res ->
                                        res.onSuccess { addon ->
                                            val count = selectedProviderIds.size
                                            selectedProviderIds = emptySet()
                                            dialogFeedback = "Installed $count provider(s) from ${activeRepo.name}"
                                            onStatusMessage("Installed $count provider(s) from ${AddonHubConfig.displayNameFor(addon.manifest)}")
                                        }.onFailure { err ->
                                            dialogFeedback = err.message ?: "Failed to install selected providers."
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ApertureColors.AccentWhite,
                                    contentColor = ApertureColors.OnAccent,
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("repo_install_selected_button"),
                            ) {
                                Text(
                                    text = "Install Selected (${selectedProviderIds.size})",
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = if (isAddOnlyMode) "Cancel" else "Done",
                    color = if (isAddOnlyMode) ApertureColors.TextSecondary else ApertureColors.AccentWhite,
                )
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddonTestingDialog(
    addons: List<InstalledAddon>,
    testResults: Map<String, AddonTestResult>,
    testingAddonIds: Set<String>,
    onTestAddon: (String) -> Unit,
    onTestAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ApertureColors.CharcoalElevated,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Addon Testing", color = ApertureColors.TextPrimary)
                TextButton(
                    enabled = addons.isNotEmpty() && testingAddonIds.isEmpty(),
                    onClick = onTestAll,
                ) {
                    Text("Test All", color = ApertureColors.AccentWhite, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (addons.isEmpty()) {
                    Text(
                        text = "No installed addons to test. Add a repository or manifest first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ApertureColors.TextSecondary,
                    )
                } else {
                    addons.forEach { addon ->
                        val id = addon.manifest.id
                        val name = AddonHubConfig.displayNameFor(addon.manifest)
                        val result = testResults[id]
                        val isTesting = id in testingAddonIds

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ApertureColors.PureBlack.copy(alpha = 0.45f),
                            border = BorderStroke(0.5.dp, ApertureColors.GlassBorderSubtle),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    AddonBrandAvatar(
                                        manifest = addon.manifest,
                                        displayName = name,
                                        accent = ecosystemAccentColor(addon.manifest.resolvedEcosystem),
                                        size = 34.dp,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = ApertureColors.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${addon.manifest.resolvedEcosystem.displayName} • v${addon.manifest.version}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ApertureColors.TextTertiary,
                                        )
                                    }
                                    if (isTesting) {
                                        ApertureLoadingIndicator(
                                            size = 22.dp,
                                            strokeWidth = 2.dp,
                                            color = ApertureColors.AccentWhite,
                                        )
                                    } else {
                                        IconButton(onClick = { onTestAddon(id) }) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = "Test $name",
                                                tint = ApertureColors.AccentWhite,
                                            )
                                        }
                                    }
                                }

                                if (result != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (result.isSuccess) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                            contentDescription = null,
                                            tint = if (result.isSuccess) Color(0xFF4ADE80) else ApertureColors.ErrorRed,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = result.message,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (result.isSuccess) Color(0xFF4ADE80) else ApertureColors.ErrorRed,
                                        )
                                    }
                                    if (result.capabilities.isNotEmpty()) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            result.capabilities.forEach { cap ->
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = ApertureColors.CharcoalElevated,
                                                ) {
                                                    Text(
                                                        text = cap,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = ApertureColors.TextSecondary,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    )
                                                }
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = ApertureColors.CharcoalElevated,
                                            ) {
                                                Text(
                                                    text = "${result.enabledProviders}/${result.totalProviders} providers",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ApertureColors.TextSecondary,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = ApertureColors.AccentWhite)
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddonSettingsAndDetailsDialog(
    addon: InstalledAddon,
    nativeExtensionInfo: InstalledNativeExtension? = null,
    isUpdating: Boolean = false,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onDismiss: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleNativeExecution: (Boolean) -> Unit = {},
    onRefresh: () -> Unit,
    onSetPreferredLanguage: (String) -> Unit,
    onToggleProvider: (String, Boolean) -> Unit,
    onToggleAllProviders: (Boolean) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    val manifest = addon.manifest
    val displayName = AddonHubConfig.displayNameFor(manifest)
    val ecosystem = manifest.resolvedEcosystem
    val accent = ecosystemAccentColor(ecosystem)
    val providers = manifest.resolvedProviders
    val languages = remember(manifest) { manifest.supportedLanguages() }
    val categories = remember(manifest) { manifest.supportedCategories() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ApertureColors.CharcoalElevated,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AddonBrandAvatar(
                    manifest = manifest,
                    displayName = displayName,
                    accent = accent,
                    size = 38.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = ApertureColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${ecosystem.displayName} • v${manifest.version}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                    )
                }
                ApertureSwitch(
                    checked = addon.isEnabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(50), borderWidth = 2.dp),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ApertureColors.OnAccent,
                        checkedTrackColor = ApertureColors.AccentWhite,
                    ),
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (manifest.description.isNotBlank()) {
                    Text(
                        text = manifest.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = ApertureColors.TextSecondary,
                    )
                }

                // Actions row: Refresh / Update, Move Up, Move Down, Delete
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (addon.sourceUrl.isNotBlank() || addon.repositoryId.isNotBlank()) {
                        OutlinedButton(
                            enabled = !isUpdating,
                            onClick = onRefresh,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(0.75.dp, ApertureColors.AccentWhite.copy(alpha = 0.5f)),
                            modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                        ) {
                            if (isUpdating) {
                                ApertureLoadingIndicator(
                                    size = 16.dp,
                                    strokeWidth = 2.dp,
                                    color = ApertureColors.AccentWhite,
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Updating…", color = ApertureColors.AccentWhite)
                            } else {
                                Icon(
                                    imageVector = if (addon.availableUpdateVersion.isNotBlank()) {
                                        Icons.Rounded.SystemUpdateAlt
                                    } else {
                                        Icons.Rounded.Refresh
                                    },
                                    contentDescription = null,
                                    tint = ApertureColors.AccentWhite,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (addon.availableUpdateVersion.isNotBlank()) {
                                        "Update to v${addon.availableUpdateVersion}"
                                    } else {
                                        "Refresh"
                                    },
                                    color = ApertureColors.AccentWhite,
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        enabled = canMoveUp,
                        onClick = onMoveUp,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                    ) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Move Up")
                    }
                    OutlinedButton(
                        enabled = canMoveDown,
                        onClick = onMoveDown,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                    ) {
                        Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Move Down")
                    }
                    OutlinedButton(
                        onClick = {
                            onRemove()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.75.dp, ApertureColors.ErrorRed.copy(alpha = 0.5f)),
                        modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = ApertureColors.ErrorRed,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Delete", color = ApertureColors.ErrorRed)
                    }
                }

                // Supported categories
                Text(
                    text = "Supported Categories",
                    style = MaterialTheme.typography.labelMedium,
                    color = ApertureColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.forEach { cat ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ApertureColors.AccentWhite.copy(alpha = 0.14f),
                            border = BorderStroke(0.5.dp, ApertureColors.AccentWhite.copy(alpha = 0.35f)),
                        ) {
                            Text(
                                text = cat.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = ApertureColors.AccentWhite,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                // Actual language options declared by manifest/providers
                if (languages.isNotEmpty()) {
                    Text(
                        text = "Language Options",
                        style = MaterialTheme.typography.labelMedium,
                        color = ApertureColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = addon.preferredLanguage.isBlank(),
                            onClick = { onSetPreferredLanguage("") },
                            label = { Text("All") },
                            modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(8.dp), borderWidth = 2.dp),
                        )
                        languages.forEach { lang ->
                            FilterChip(
                                selected = addon.preferredLanguage.equals(lang, ignoreCase = true),
                                onClick = { onSetPreferredLanguage(lang) },
                                label = { Text(lang.uppercase()) },
                                modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(8.dp), borderWidth = 2.dp),
                            )
                        }
                    }
                }

                // Providers list
                if (providers.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val activeCount = providers.count { it.isEnabled }
                        Text(
                            text = "Providers ($activeCount/${providers.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = ApertureColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (providers.size > 1) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = { onToggleAllProviders(true) },
                                    modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                                ) {
                                    Text("All On", style = MaterialTheme.typography.labelSmall, color = ApertureColors.AccentWhite)
                                }
                                TextButton(
                                    onClick = { onToggleAllProviders(false) },
                                    modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                                ) {
                                    Text("All Off", style = MaterialTheme.typography.labelSmall, color = ApertureColors.TextTertiary)
                                }
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        providers.forEach { prov ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ApertureColors.PureBlack.copy(alpha = 0.45f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = prov.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (prov.isEnabled) ApertureColors.TextPrimary else ApertureColors.TextTertiary,
                                    )
                                    val sub = buildList {
                                        if (prov.types.isNotEmpty()) add(prov.types.joinToString("/").uppercase())
                                        if (prov.languages.isNotEmpty()) add(prov.languages.joinToString(", ").uppercase())
                                        val badgeLabel = prov.displayFormatBadge(ecosystem)
                                        if (badgeLabel.isNotBlank()) add(badgeLabel)
                                    }.joinToString(" • ")
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ApertureColors.TextTertiary,
                                        )
                                    }
                                }
                                if (providers.size > 1) {
                                    ApertureSwitch(
                                        checked = prov.isEnabled,
                                        onCheckedChange = { onToggleProvider(prov.id, it) },
                                        modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(50), borderWidth = 2.dp),
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = ApertureColors.OnAccent,
                                            checkedTrackColor = ApertureColors.AccentWhite,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }

                // Real manifest & capability details
                Text(
                    text = "Manifest & Capabilities",
                    style = MaterialTheme.typography.labelMedium,
                    color = ApertureColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ApertureColors.PureBlack.copy(alpha = 0.45f),
                    border = BorderStroke(0.5.dp, ApertureColors.GlassBorderSubtle),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val details = buildList {
                        add("ID: ${manifest.id}")
                        add("Protocol: ${manifest.type}")
                        add("Content Type: ${manifest.resolvedContentType().uppercase()}")
                        if (manifest.capabilities.isNotEmpty()) {
                            add("Capabilities: ${manifest.capabilities.joinToString(", ")}")
                        }
                        if (manifest.stremioResources.isNotEmpty()) {
                            add("Resources: ${manifest.stremioResources.joinToString(", ")}")
                        }
                        if (manifest.stremioCatalogs.isNotEmpty()) {
                            add("Catalogs: ${manifest.stremioCatalogs.size}")
                        }
                        if (manifest.stremioIdPrefixes.isNotEmpty()) {
                            add("ID Prefixes: ${manifest.stremioIdPrefixes.joinToString(", ")}")
                        }
                        if (manifest.stremioTypes.isNotEmpty()) {
                            add("Types: ${manifest.stremioTypes.joinToString(", ")}")
                        }
                        if (manifest.stremioConfigurationRequired) {
                            add("Status: Configuration required — reinstall with your configured manifest URL")
                        }
                        if (manifest.endpoints.streamPath.isNotBlank()) {
                            add("Stream Path: ${manifest.endpoints.streamPath}")
                        }
                        add("Base URL: ${manifest.baseUrl}")
                        if (addon.sourceUrl.isNotBlank()) {
                            add("Source URL: ${addon.sourceUrl}")
                        }
                        if (nativeExtensionInfo != null) {
                            add("Native Runtime: ${nativeExtensionInfo.ecosystem.displayName} (${if (nativeExtensionInfo.nativeExecutionEnabled) "Enabled" else "Disabled"})")
                            add("Trust: ${nativeExtensionInfo.trustLevel.label}")
                            add("SHA-256: ${nativeExtensionInfo.sha256}")
                            if (nativeExtensionInfo.pluginClassName.isNotBlank()) {
                                add("Entry Class: ${nativeExtensionInfo.pluginClassName}")
                            }
                            add("DEX Entries: ${nativeExtensionInfo.securityReport.dexEntryCount}")
                            add("Integrity: ${nativeExtensionInfo.securityReport.integritySummary}")
                            if (nativeExtensionInfo.securityReport.suspiciousMarkers.isNotEmpty()) {
                                add("Scan Flags: ${nativeExtensionInfo.securityReport.suspiciousMarkers.joinToString("; ")}")
                            }
                        }
                    }
                    Text(
                        text = details.joinToString("\n"),
                        style = MaterialTheme.typography.labelSmall,
                        color = ApertureColors.TextTertiary,
                        modifier = Modifier.padding(10.dp),
                    )
                }

                if (nativeExtensionInfo != null) {
                    var execEnabled by remember(nativeExtensionInfo.nativeExecutionEnabled) {
                        mutableStateOf(nativeExtensionInfo.nativeExecutionEnabled)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ApertureColors.PureBlack.copy(alpha = 0.45f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Native DEX Execution",
                                style = MaterialTheme.typography.labelMedium,
                                color = ApertureColors.TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "In-process (not sandboxed). Disable to block loading.",
                                style = MaterialTheme.typography.labelSmall,
                                color = ApertureColors.TextTertiary,
                            )
                        }
                        ApertureSwitch(
                            checked = execEnabled,
                            onCheckedChange = { enabled ->
                                execEnabled = enabled
                                onToggleNativeExecution(enabled)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = ApertureColors.OnAccent,
                                checkedTrackColor = ApertureColors.AccentWhite,
                            ),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = ApertureColors.AccentWhite)
            }
        },
    )
}

@Composable
internal fun ProviderEntryLogo(
    provider: AddonProviderEntry,
    ecosystem: AddonEcosystem,
    modifier: Modifier = Modifier,
) {
    val boxMod = modifier
        .clip(RoundedCornerShape(8.dp))
        .background(ApertureColors.PureBlack)
        .border(0.6.dp, ecosystemAccentColor(ecosystem).copy(alpha = 0.45f), RoundedCornerShape(8.dp))

    if (provider.logoUrl.isNotBlank()) {
        Box(modifier = boxMod) {
            AsyncImage(
                model = provider.logoUrl,
                contentDescription = provider.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    } else {
        Box(modifier = boxMod) {
            Image(
                painter = painterResource(id = ecosystemLogoRes(ecosystem)),
                contentDescription = ecosystem.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

internal fun ecosystemLogoRes(ecosystem: AddonEcosystem): Int = when (ecosystem) {
    AddonEcosystem.STREMIO -> R.drawable.ic_eco_stremio
    AddonEcosystem.NUVIO -> R.drawable.ic_eco_nuvio
    AddonEcosystem.CLOUDSTREAM -> R.drawable.ic_eco_cloudstream
    AddonEcosystem.ZANGETSU -> R.drawable.ic_eco_zangetsu
    AddonEcosystem.APERTURE -> R.drawable.ic_aperture_logo
    AddonEcosystem.OTHERS -> R.drawable.ic_eco_others
}

internal fun resolveDisplayFileName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) cursor.getString(idx) else null
        } else {
            null
        }
    }
}.getOrNull()?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/')

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DirectAddAddonDialog(
    initialEcosystem: AddonEcosystem?,
    initialPendingConsent: NativeExtensionConsentRequiredException? = null,
    onDismiss: () -> Unit,
    onInstallUrl: (String, String, (Result<InstalledAddon>) -> Unit) -> Unit,
    onInstallJson: (String, String, (Result<InstalledAddon>) -> Unit) -> Unit,
    onInstallUri: (Uri, String, (Result<InstalledAddon>) -> Unit) -> Unit,
    onConfirmNativeInstall: (String, String, (Result<InstalledAddon>) -> Unit) -> Unit = { _, _, _ -> },
    onCancelNativeInstall: (String) -> Unit = {},
    onInstalled: (InstalledAddon) -> Unit,
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf("URL") }
    var selectedEcosystem by remember(initialEcosystem) { mutableStateOf(initialEcosystem) }
    var urlInput by remember { mutableStateOf("") }
    var jsonInput by remember { mutableStateOf("") }
    var selectedFileUri by remember { mutableStateOf<Uri?>(null) }
    var selectedFileName by remember { mutableStateOf("") }
    var isInstalling by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var pendingConsent by remember(initialPendingConsent) { mutableStateOf(initialPendingConsent) }

    val fileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            selectedFileUri = uri
            selectedFileName = resolveDisplayFileName(context, uri) ?: "addon.json"
            feedback = null
        }
    }

    val ecoOptions = listOf(
        AddonEcosystem.STREMIO,
        AddonEcosystem.CLOUDSTREAM,
        AddonEcosystem.NUVIO,
        AddonEcosystem.ZANGETSU,
        AddonEcosystem.APERTURE,
    )

    val consent = pendingConsent
    if (consent != null) {
        NativeExtensionConsentDialog(
            consent = consent,
            isInstalling = isInstalling,
            errorMessage = feedback,
            onCancel = {
                onCancelNativeInstall(consent.consentToken)
                pendingConsent = null
                feedback = null
                if (initialPendingConsent != null) onDismiss()
            },
            onConfirm = {
                isInstalling = true
                feedback = null
                onConfirmNativeInstall(
                    consent.consentToken,
                    consent.inspection.securityReport.sha256,
                ) { res ->
                    isInstalling = false
                    res.onSuccess { installed ->
                        pendingConsent = null
                        onInstalled(installed)
                    }.onFailure { err ->
                        feedback = err.message ?: "Failed to install native extension."
                    }
                }
            },
        )
        return
    }

    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = if (isExpressive) RoundedCornerShape(28.dp) else androidx.compose.material3.AlertDialogDefaults.shape,
        containerColor = if (isExpressive) scheme.surfaceContainerHigh else if (ApertureColors.IsLight) ApertureColors.ModalSurface else Color(0xF0101218),
        tonalElevation = 0.dp,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Add Addon",
                    style = if (isExpressive) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isExpressive) scheme.onSurface else ApertureColors.TextPrimary,
                )
                if (isExpressive) {
                    Surface(
                        onClick = onDismiss,
                        shape = CircleShape,
                        color = scheme.surfaceContainerHighest,
                        modifier = Modifier
                            .size(40.dp)
                            .apertureFocusRing(CircleShape),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                } else {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .apertureFocusRing(CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = ApertureColors.TextSecondary,
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(if (isExpressive) 14.dp else 12.dp),
            ) {
                Text(
                    text = "Install directly from a manifest URL, pasted JSON, or local file.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isExpressive) scheme.onSurfaceVariant else ApertureColors.TextSecondary,
                )

                // URL | JSON | File selector
                if (isExpressive) {
                    val options = listOf("URL", "JSON", "File")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        options.forEachIndexed { index, option ->
                            val selected = mode == option
                            val startRadius by animateDpAsState(
                                targetValue = if (selected || index == 0) 24.dp else 8.dp,
                                animationSpec = ApertureMotion.spatialExpressiveBounce(),
                                label = "m3e_add_mode_start_$index",
                            )
                            val endRadius by animateDpAsState(
                                targetValue = if (selected || index == options.lastIndex) 24.dp else 8.dp,
                                animationSpec = ApertureMotion.spatialExpressiveBounce(),
                                label = "m3e_add_mode_end_$index",
                            )
                            val segShape = RoundedCornerShape(
                                topStart = startRadius,
                                bottomStart = startRadius,
                                topEnd = endRadius,
                                bottomEnd = endRadius,
                            )
                            val bgColor by animateColorAsState(
                                targetValue = if (selected) scheme.primary else scheme.surfaceContainerHighest,
                                animationSpec = ApertureMotion.effectsDefault(),
                                label = "m3e_add_mode_bg_$index",
                            )
                            val fgColor by animateColorAsState(
                                targetValue = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
                                animationSpec = ApertureMotion.effectsDefault(),
                                label = "m3e_add_mode_fg_$index",
                            )
                            Surface(
                                shape = segShape,
                                color = bgColor,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 46.dp)
                                    .clip(segShape)
                                    .apertureFocusRing(segShape)
                                    .clickable {
                                        mode = option
                                        feedback = null
                                    }
                                    .testTag("add_addon_mode_${option.lowercase()}"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = option,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = fgColor,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White.copy(alpha = 0.06f),
                        border = BorderStroke(0.5.dp, ApertureColors.GlassBorderSubtle),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            listOf("URL", "JSON", "File").forEach { option ->
                                val selected = mode == option
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) ApertureColors.AccentWhite else Color.Transparent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .apertureFocusRing(RoundedCornerShape(10.dp))
                                        .clickable {
                                            mode = option
                                            feedback = null
                                        }
                                        .testTag("add_addon_mode_${option.lowercase()}"),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = option,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) ApertureColors.OnAccent else ApertureColors.TextSecondary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Optional ecosystem hint chips
                LazyRow(horizontalArrangement = Arrangement.spacedBy(if (isExpressive) 8.dp else 6.dp)) {
                    item(key = "add_eco_auto") {
                        val selected = selectedEcosystem == null
                        val chipShape = if (isExpressive) CircleShape else RoundedCornerShape(12.dp)
                        FilterChip(
                            selected = selected,
                            onClick = { selectedEcosystem = null },
                            label = { Text("Auto", fontWeight = if (isExpressive && selected) FontWeight.SemiBold else FontWeight.Medium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = if (isExpressive) scheme.primary else ApertureColors.AccentWhite,
                                selectedLabelColor = if (isExpressive) scheme.onPrimary else ApertureColors.OnAccent,
                                containerColor = if (isExpressive) scheme.surfaceContainerHighest else ApertureColors.Charcoal,
                                labelColor = if (isExpressive) scheme.onSurfaceVariant else ApertureColors.TextSecondary,
                            ),
                            border = if (isExpressive) null else FilterChipDefaults.filterChipBorder(enabled = true, selected = selected),
                            shape = chipShape,
                            modifier = Modifier.defaultMinSize(minHeight = if (isExpressive) 44.dp else 48.dp),
                        )
                    }
                    items(ecoOptions, key = { "add_eco_${it.key}" }) { eco ->
                        val selected = selectedEcosystem == eco
                        val chipShape = if (isExpressive) CircleShape else RoundedCornerShape(12.dp)
                        FilterChip(
                            selected = selected,
                            onClick = { selectedEcosystem = if (selected) null else eco },
                            label = { Text(eco.displayName, fontWeight = if (isExpressive && selected) FontWeight.SemiBold else FontWeight.Medium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = if (isExpressive) scheme.primary else ApertureColors.AccentWhite,
                                selectedLabelColor = if (isExpressive) scheme.onPrimary else ApertureColors.OnAccent,
                                containerColor = if (isExpressive) scheme.surfaceContainerHighest else ApertureColors.Charcoal,
                                labelColor = if (isExpressive) scheme.onSurfaceVariant else ApertureColors.TextSecondary,
                            ),
                            border = if (isExpressive) null else FilterChipDefaults.filterChipBorder(enabled = true, selected = selected),
                            shape = chipShape,
                            modifier = Modifier.defaultMinSize(minHeight = if (isExpressive) 44.dp else 48.dp),
                        )
                    }
                }

                if (!feedback.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(if (isExpressive) 18.dp else 12.dp),
                        color = if (isExpressive) scheme.errorContainer else ApertureColors.ErrorRed.copy(alpha = 0.14f),
                        border = if (isExpressive) null else BorderStroke(0.75.dp, ApertureColors.ErrorRed.copy(alpha = 0.42f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = feedback!!,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isExpressive) scheme.onErrorContainer else ApertureColors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }

                when (mode) {
                    "URL" -> {
                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = {
                                urlInput = it
                                if (feedback != null) feedback = null
                            },
                            label = { Text("Addon URL") },
                            placeholder = { Text("https://.../manifest.json or playlist.m3u") },
                            singleLine = true,
                            shape = RoundedCornerShape(if (isExpressive) 20.dp else 16.dp),
                            colors = if (isExpressive) {
                                OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = scheme.surfaceContainerHighest,
                                    unfocusedContainerColor = scheme.surfaceContainerHighest,
                                    focusedBorderColor = scheme.primary,
                                    unfocusedBorderColor = Color.Transparent,
                                    focusedLabelColor = scheme.primary,
                                    unfocusedLabelColor = scheme.onSurfaceVariant,
                                    focusedTextColor = scheme.onSurface,
                                    unfocusedTextColor = scheme.onSurface,
                                    cursorColor = scheme.primary,
                                )
                            } else {
                                OutlinedTextFieldDefaults.colors()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("add_addon_url_input"),
                        )
                    }

                    "JSON" -> {
                        OutlinedTextField(
                            value = jsonInput,
                            onValueChange = {
                                jsonInput = it
                                if (feedback != null) feedback = null
                            },
                            label = { Text("Manifest JSON") },
                            placeholder = { Text("{ \"id\": \"...\", \"name\": \"...\" }") },
                            minLines = 4,
                            maxLines = 8,
                            shape = RoundedCornerShape(if (isExpressive) 20.dp else 16.dp),
                            colors = if (isExpressive) {
                                OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = scheme.surfaceContainerHighest,
                                    unfocusedContainerColor = scheme.surfaceContainerHighest,
                                    focusedBorderColor = scheme.primary,
                                    unfocusedBorderColor = Color.Transparent,
                                    focusedLabelColor = scheme.primary,
                                    unfocusedLabelColor = scheme.onSurfaceVariant,
                                    focusedTextColor = scheme.onSurface,
                                    unfocusedTextColor = scheme.onSurface,
                                    cursorColor = scheme.primary,
                                )
                            } else {
                                OutlinedTextFieldDefaults.colors()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("add_addon_json_input"),
                        )
                    }

                    "File" -> {
                        if (isExpressive) {
                            Button(
                                onClick = {
                                    runCatching { fileLauncher.launch(arrayOf("*/*")) }
                                        .onFailure { feedback = "No file picker available on this device." }
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = scheme.secondaryContainer,
                                    contentColor = scheme.onSecondaryContainer,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 52.dp)
                                    .testTag("add_addon_pick_file_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.UploadFile,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = selectedFileName.ifBlank { "Choose .json, .js, .cs3, or .m3u/.m3u8" },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    runCatching { fileLauncher.launch(arrayOf("*/*")) }
                                        .onFailure { feedback = "No file picker available on this device." }
                                },
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(0.75.dp, ApertureColors.GlassBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 52.dp)
                                    .testTag("add_addon_pick_file_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.UploadFile,
                                    contentDescription = null,
                                    tint = ApertureColors.AccentWhite,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = selectedFileName.ifBlank { "Choose .json, .js, .cs3, or .m3u/.m3u8" },
                                    color = ApertureColors.TextPrimary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                val canSubmit = !isInstalling && when (mode) {
                    "URL" -> urlInput.isNotBlank()
                    "JSON" -> jsonInput.isNotBlank()
                    else -> selectedFileUri != null
                }

                Button(
                    enabled = canSubmit,
                    onClick = {
                        isInstalling = true
                        feedback = null
                        val ecoHint = selectedEcosystem?.key.orEmpty()
                        val handleResult: (Result<InstalledAddon>) -> Unit = { res ->
                            isInstalling = false
                            res.onSuccess { installed ->
                                onInstalled(installed)
                            }.onFailure { err ->
                                if (err is NativeExtensionConsentRequiredException) {
                                    pendingConsent = err
                                    feedback = null
                                } else {
                                    feedback = err.message ?: "Failed to install addon."
                                }
                            }
                        }
                        when (mode) {
                            "URL" -> onInstallUrl(urlInput.trim(), ecoHint, handleResult)
                            "JSON" -> onInstallJson(jsonInput.trim(), ecoHint, handleResult)
                            else -> selectedFileUri?.let { uri -> onInstallUri(uri, ecoHint, handleResult) }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isExpressive) scheme.primary else ApertureColors.AccentWhite,
                        contentColor = if (isExpressive) scheme.onPrimary else ApertureColors.OnAccent,
                        disabledContainerColor = if (isExpressive) scheme.surfaceContainerHighest else ApertureColors.AccentWhite.copy(alpha = 0.12f),
                        disabledContentColor = if (isExpressive) scheme.onSurfaceVariant.copy(alpha = 0.5f) else ApertureColors.TextTertiary,
                    ),
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 50.dp)
                        .apertureFocusRing(CircleShape)
                        .testTag("add_addon_confirm_button"),
                ) {
                    if (isInstalling) {
                        ApertureLoadingIndicator(
                            size = 18.dp,
                            strokeWidth = 2.dp,
                            color = if (isExpressive) scheme.onPrimary else ApertureColors.OnAccent,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Installing…", fontWeight = FontWeight.SemiBold)
                    } else {
                        Text("Install Addon", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        confirmButton = {},
    )
}

@Composable
internal fun NativeExtensionConsentDialog(
    consent: NativeExtensionConsentRequiredException,
    isInstalling: Boolean,
    errorMessage: String?,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val inspection = consent.inspection
    val manifest = inspection.manifest
    val report = inspection.securityReport
    val trustColor = when (report.trustLevel) {
        NativeExtensionTrustLevel.HTTPS_HASH_VERIFIED -> Color(0xFF4ADE80)
        NativeExtensionTrustLevel.LOCAL_FILE,
        NativeExtensionTrustLevel.HTTPS_UNVERIFIED -> Color(0xFFFBBF24)
        NativeExtensionTrustLevel.HTTP_INSECURE,
        NativeExtensionTrustLevel.UNTRUSTED -> ApertureColors.ErrorRed
    }

    val isConsentExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val consentScheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onCancel,
        shape = if (isConsentExpressive) RoundedCornerShape(28.dp) else androidx.compose.material3.AlertDialogDefaults.shape,
        containerColor = if (isConsentExpressive) consentScheme.surfaceContainerHigh else if (ApertureColors.IsLight) ApertureColors.ModalSurface else Color(0xF5101218),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (consent.isUpdate) "Confirm Native Update" else "Trust Native Extension?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = ApertureColors.TextPrimary,
                )
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .apertureFocusRing(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = ApertureColors.TextSecondary,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "${manifest.name} v${manifest.version}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = ApertureColors.TextPrimary,
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = trustColor.copy(alpha = 0.14f),
                    border = BorderStroke(0.75.dp, trustColor.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = report.trustLevel.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = trustColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    )
                }

                if (consent.updateWarning.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ApertureColors.ErrorRed.copy(alpha = 0.14f),
                        border = BorderStroke(0.75.dp, ApertureColors.ErrorRed.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = consent.updateWarning,
                            style = MaterialTheme.typography.labelMedium,
                            color = ApertureColors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }
                }

                // Honest security disclosure (no false sandboxing claim)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White.copy(alpha = 0.06f),
                    border = BorderStroke(0.6.dp, ApertureColors.GlassBorderSubtle),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Native .cs3 extensions run compiled DEX code inside Aperture's process. This is NOT a security sandbox — malicious extensions can access app data or make unauthorized requests. Only install packages from sources you trust.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ApertureColors.TextSecondary,
                        modifier = Modifier.padding(10.dp),
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ApertureColors.PureBlack.copy(alpha = 0.55f),
                    border = BorderStroke(0.5.dp, ApertureColors.GlassBorderSubtle),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val details = buildList {
                        add("Ecosystem: ${manifest.ecosystem.displayName}")
                        add("Source: ${if (inspection.isLocalImport) "Local file" else inspection.originHost.ifBlank { inspection.sourceUrl }}")
                        if (manifest.pluginClassName.isNotBlank()) {
                            add("Entry Class: ${manifest.pluginClassName}")
                        }
                        add("Size: ${report.archiveBytes / 1024} KB • DEX files: ${report.dexEntryCount}")
                        add("Native .so libs: ${if (report.hasNativeSoLibs) "Detected (BLOCKED)" else "None"}")
                        add("Integrity: ${report.integritySummary}")
                        add("SHA-256: ${report.sha256}")
                    }
                    Text(
                        text = details.joinToString("\n"),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = ApertureColors.TextTertiary,
                        modifier = Modifier.padding(10.dp),
                    )
                }

                if (report.warnings.isNotEmpty() || report.suspiciousMarkers.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFBBF24).copy(alpha = 0.12f),
                        border = BorderStroke(0.6.dp, Color(0xFFFBBF24).copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        val allNotes = buildList {
                            report.warnings.forEach { add("• $it") }
                            report.suspiciousMarkers.forEach { add("• Scan flag: $it") }
                        }
                        Text(
                            text = allNotes.joinToString("\n"),
                            style = MaterialTheme.typography.labelSmall,
                            color = ApertureColors.TextPrimary,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.labelMedium,
                        color = ApertureColors.ErrorRed,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isInstalling && !report.isBlocked,
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ApertureColors.AccentWhite,
                    contentColor = ApertureColors.OnAccent,
                ),
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .defaultMinSize(minHeight = 44.dp)
                    .apertureFocusRing(RoundedCornerShape(50)),
            ) {
                if (isInstalling) {
                    ApertureLoadingIndicator(size = 16.dp, strokeWidth = 2.dp, color = ApertureColors.OnAccent)
                    Spacer(Modifier.width(6.dp))
                    Text("Installing…")
                } else {
                    Text(
                        text = if (consent.isUpdate) "Trust & Update" else "Install & Trust",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isInstalling,
                onClick = onCancel,
                modifier = Modifier.apertureFocusRing(RoundedCornerShape(50)),
            ) {
                Text("Cancel", color = ApertureColors.TextSecondary)
            }
        },
    )
}
