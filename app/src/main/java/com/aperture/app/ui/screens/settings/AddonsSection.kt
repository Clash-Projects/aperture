package com.aperture.app.ui.screens.settings

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.aperture.app.R
import com.aperture.app.data.addon.AddonContentCategory
import com.aperture.app.data.addon.AddonEcosystem
import com.aperture.app.data.addon.AddonHubConfig
import com.aperture.app.data.addon.AddonManifest
import com.aperture.app.data.addon.AddonProviderEntry
import com.aperture.app.data.addon.AddonTestResult
import com.aperture.app.data.addon.InstalledAddon
import com.aperture.app.data.addon.SavedAddonRepository
import com.aperture.app.data.addon.supportedCategories
import com.aperture.app.data.addon.supportedLanguages
import com.aperture.app.ui.components.GlassPanel
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.theme.ApertureColors
import java.util.Locale
import kotlin.math.roundToInt

private val PurpleGlassAccent = Color(0xFFA78BFA)
private val PurpleGlassBorder = Color(0x47A78BFA)
private val PurpleGlassTint = Color(0x1AA78BFA)

private enum class CategoryAddonTab(val label: String) {
    INSTALLED("Installed"),
    AVAILABLE("Available"),
}

private data class AvailableRepoProvider(
    val repo: SavedAddonRepository,
    val provider: AddonProviderEntry,
)

@Composable
fun AddonsSection(
    addons: List<InstalledAddon>,
    repositories: List<SavedAddonRepository> = emptyList(),
    testResults: Map<String, AddonTestResult> = emptyMap(),
    testingAddonIds: Set<String> = emptySet(),
    onInstallUrl: (String, String, (Result<InstalledAddon>) -> Unit) -> Unit,
    onInstallJson: (String, String, (Result<InstalledAddon>) -> Unit) -> Unit = { _, _, _ -> },
    onInstallUri: (Uri, String, (Result<InstalledAddon>) -> Unit) -> Unit = { _, _, _ -> },
    onFetchRepoUrl: (String, String, (Result<SavedAddonRepository>) -> Unit) -> Unit = { _, _, _ -> },
    onFetchRepoJson: (String, String, (Result<SavedAddonRepository>) -> Unit) -> Unit = { _, _, _ -> },
    onFetchRepoUri: (Uri, String, (Result<SavedAddonRepository>) -> Unit) -> Unit = { _, _, _ -> },
    onRefreshRepo: (String, (Result<SavedAddonRepository>) -> Unit) -> Unit = { _, _ -> },
    onRemoveRepo: (String) -> Unit = {},
    onInstallSelectedProviders: (String, Set<String>, String, (Result<InstalledAddon>) -> Unit) -> Unit = { _, _, _, _ -> },
    onRefresh: (String, (Result<InstalledAddon>) -> Unit) -> Unit,
    onCheckUpdates: ((Result<Int>) -> Unit) -> Unit = {},
    onUpdateAll: ((Result<Int>) -> Unit) -> Unit = {},
    onToggle: (String, Boolean) -> Unit,
    onToggleProvider: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onToggleAllProviders: (String, Boolean) -> Unit = { _, _ -> },
    onSetPreferredLanguage: (String, String) -> Unit = { _, _ -> },
    onReorderAddons: (List<String>) -> Unit = {},
    onMoveAddon: (String, Int) -> Unit = { _, _ -> },
    onRemove: (String) -> Unit,
    onTestAddon: (String) -> Unit = {},
    onTestAllAddons: () -> Unit = {},
    onStatusMessage: (String) -> Unit,
) {
    val isTv = LocalIsTv.current
    var selectedCategory by remember { mutableStateOf<AddonContentCategory?>(null) }
    var showRepoDialog by remember { mutableStateOf(false) }
    var showTestingDialog by remember { mutableStateOf(false) }
    var settingsTargetAddonId by remember { mutableStateOf<String?>(null) }
    var selectedEcosystemFilter by remember { mutableStateOf<AddonEcosystem?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Top header with Repository Management & Addon Testing icon buttons in the top-right corner
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = selectedCategory?.label ?: "Addon Marketplace",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = ApertureColors.TextPrimary,
                )
                Text(
                    text = selectedCategory?.description
                        ?: "${addons.size} installed • ${repositories.size} repositories",
                    style = MaterialTheme.typography.labelSmall,
                    color = ApertureColors.TextTertiary,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PurpleGlassTint,
                    border = BorderStroke(0.75.dp, PurpleGlassBorder),
                ) {
                    IconButton(
                        onClick = { showRepoDialog = true },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                            .apertureFocusRing(shape = RoundedCornerShape(12.dp))
                            .testTag("addons_repo_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Inventory2,
                            contentDescription = "Repository Management",
                            tint = PurpleGlassAccent,
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ApertureColors.CharcoalElevated,
                    border = BorderStroke(0.75.dp, ApertureColors.GlassBorder),
                ) {
                    IconButton(
                        onClick = { showTestingDialog = true },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                            .apertureFocusRing(shape = RoundedCornerShape(12.dp))
                            .testTag("addons_test_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Science,
                            contentDescription = "Addon Testing",
                            tint = ApertureColors.AccentWhite,
                        )
                    }
                }
            }
        }

        AnimatedContent(
            targetState = selectedCategory,
            transitionSpec = {
                if (isTv) {
                    fadeIn(tween(150)) togetherWith fadeOut(tween(120))
                } else {
                    (fadeIn(tween(220)) + scaleIn(initialScale = 0.94f, animationSpec = tween(220))) togetherWith
                        (fadeOut(tween(160)) + scaleOut(targetScale = 0.97f, animationSpec = tween(160)))
                }
            },
            label = "addon_category_zoom",
        ) { category ->
            if (category == null) {
                CategoryOverviewGrid(
                    addons = addons,
                    repositories = repositories,
                    onSelectCategory = { selectedCategory = it },
                    onOpenRepositories = { showRepoDialog = true },
                    onOpenTesting = { showTestingDialog = true },
                )
            } else {
                CategoryAddonsWorkspace(
                    category = category,
                    allAddons = addons,
                    repositories = repositories,
                    selectedEcosystemFilter = selectedEcosystemFilter,
                    onSelectEcosystemFilter = { selectedEcosystemFilter = it },
                    onSelectCategory = { selectedCategory = it },
                    onBackToCategories = { selectedCategory = null },
                    onOpenRepositories = { showRepoDialog = true },
                    onInstallSelectedProviders = onInstallSelectedProviders,
                    onRefresh = onRefresh,
                    onCheckUpdates = onCheckUpdates,
                    onUpdateAll = onUpdateAll,
                    onToggle = onToggle,
                    onReorderAddons = onReorderAddons,
                    onRemove = onRemove,
                    onOpenSettings = { settingsTargetAddonId = it },
                    onStatusMessage = onStatusMessage,
                )
            }
        }
    }

    if (showRepoDialog) {
        RepositoryManagementDialog(
            repositories = repositories,
            installedAddons = addons,
            initialEcosystem = selectedEcosystemFilter,
            onDismiss = { showRepoDialog = false },
            onFetchRepoUrl = onFetchRepoUrl,
            onFetchRepoJson = onFetchRepoJson,
            onFetchRepoUri = onFetchRepoUri,
            onInstallDirectUrl = onInstallUrl,
            onRefreshRepo = onRefreshRepo,
            onRemoveRepo = onRemoveRepo,
            onInstallSelectedProviders = onInstallSelectedProviders,
            onStatusMessage = onStatusMessage,
        )
    }

    if (showTestingDialog) {
        AddonTestingDialog(
            addons = addons,
            testResults = testResults,
            testingAddonIds = testingAddonIds,
            onTestAddon = onTestAddon,
            onTestAll = onTestAllAddons,
            onDismiss = { showTestingDialog = false },
        )
    }

    val settingsAddon = settingsTargetAddonId?.let { targetId ->
        addons.firstOrNull { it.manifest.id == targetId }
    }
    if (settingsAddon != null) {
        val idx = addons.indexOfFirst { it.manifest.id == settingsAddon.manifest.id }
        AddonSettingsAndDetailsDialog(
            addon = settingsAddon,
            canMoveUp = idx > 0,
            canMoveDown = idx in 0 until addons.lastIndex,
            onDismiss = { settingsTargetAddonId = null },
            onToggleEnabled = { enabled -> onToggle(settingsAddon.manifest.id, enabled) },
            onRefresh = {
                onRefresh(settingsAddon.manifest.id) { res ->
                    res.onSuccess {
                        onStatusMessage("Updated ${AddonHubConfig.displayNameFor(it.manifest)} v${it.manifest.version}")
                    }.onFailure { err ->
                        onStatusMessage(err.message ?: "Refresh failed.")
                    }
                }
            },
            onSetPreferredLanguage = { lang ->
                onSetPreferredLanguage(settingsAddon.manifest.id, lang)
            },
            onToggleProvider = { providerId, enabled ->
                onToggleProvider(settingsAddon.manifest.id, providerId, enabled)
            },
            onToggleAllProviders = { enabled ->
                onToggleAllProviders(settingsAddon.manifest.id, enabled)
            },
            onMoveUp = { onMoveAddon(settingsAddon.manifest.id, -1) },
            onMoveDown = { onMoveAddon(settingsAddon.manifest.id, 1) },
            onRemove = {
                val name = AddonHubConfig.displayNameFor(settingsAddon.manifest)
                onRemove(settingsAddon.manifest.id)
                onStatusMessage("Removed $name")
            },
        )
    }
}

@Composable
private fun CategoryOverviewGrid(
    addons: List<InstalledAddon>,
    repositories: List<SavedAddonRepository>,
    onSelectCategory: (AddonContentCategory) -> Unit,
    onOpenRepositories: () -> Unit,
    onOpenTesting: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val columns = if (maxWidth >= 640.dp) 4 else 2
            val rows = AddonContentCategory.entries.chunked(columns)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { rowCategories ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowCategories.forEach { category ->
                            val installedInCat = addons.filter { category in it.manifest.supportedCategories() }
                            val activeInCat = installedInCat.count { it.isEnabled }
                            CategoryTileCard(
                                category = category,
                                installedCount = installedInCat.size,
                                activeCount = activeInCat,
                                onClick = { onSelectCategory(category) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(columns - rowCategories.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Quick summary & repository prompt
        GlassPanel(
            shape = RoundedCornerShape(18.dp),
            borderColor = PurpleGlassBorder,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(PurpleGlassTint, Color.Transparent),
                        ),
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Inventory2,
                    contentDescription = null,
                    tint = PurpleGlassAccent,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (repositories.isEmpty()) {
                            "Add a Repository to Discover Providers"
                        } else {
                            "${repositories.size} Repositories Connected"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = ApertureColors.TextPrimary,
                    )
                    Text(
                        text = "Aperture relies 100% on user-installed addons for catalogs, metadata, and streams.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ApertureColors.TextTertiary,
                    )
                }
                OutlinedButton(
                    onClick = onOpenRepositories,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(0.75.dp, PurpleGlassBorder),
                ) {
                    Text("Repos", color = PurpleGlassAccent)
                }
            }
        }

        // Quick overview of all installed addons across categories
        if (addons.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "All Installed (${addons.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = ApertureColors.TextSecondary,
                    fontWeight = FontWeight.SemiBold,
                )
                TextButton(onClick = onOpenTesting) {
                    Text("Test All", color = PurpleGlassAccent, style = MaterialTheme.typography.labelMedium)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                addons.forEach { addon ->
                    val cats = addon.manifest.supportedCategories()
                    GlassPanel(shape = RoundedCornerShape(16.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectCategory(cats.firstOrNull() ?: AddonContentCategory.MOVIES_TV) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AddonBrandAvatar(
                                manifest = addon.manifest,
                                displayName = AddonHubConfig.displayNameFor(addon.manifest),
                                accent = ecosystemAccentColor(addon.manifest.resolvedEcosystem),
                                size = 34.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = AddonHubConfig.displayNameFor(addon.manifest),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = ApertureColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${addon.manifest.resolvedEcosystem.displayName} • ${cats.joinToString(", ") { it.shortLabel }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ApertureColors.TextTertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (addon.isEnabled) Color(0xFF4ADE80).copy(alpha = 0.14f) else ApertureColors.CharcoalElevated,
                            ) {
                                Text(
                                    text = if (addon.isEnabled) "Active" else "Off",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (addon.isEnabled) Color(0xFF4ADE80) else ApertureColors.TextTertiary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryTileCard(
    category: AddonContentCategory,
    installedCount: Int,
    activeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val icon = categoryIcon(category)
    GlassPanel(
        modifier = modifier
            .defaultMinSize(minHeight = 112.dp)
            .clip(RoundedCornerShape(20.dp))
            .apertureFocusRing(shape = RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("addon_category_${category.key}"),
        shape = RoundedCornerShape(20.dp),
        borderColor = PurpleGlassBorder,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(PurpleGlassTint, Color.Transparent),
                    ),
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(PurpleGlassTint)
                        .border(0.75.dp, PurpleGlassBorder, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = PurpleGlassAccent,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ApertureColors.PureBlack.copy(alpha = 0.55f),
                    border = BorderStroke(0.5.dp, ApertureColors.GlassBorderSubtle),
                ) {
                    Text(
                        text = "$activeCount/$installedCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (activeCount > 0) PurpleGlassAccent else ApertureColors.TextTertiary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = category.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = ApertureColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = category.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = ApertureColors.TextTertiary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryAddonsWorkspace(
    category: AddonContentCategory,
    allAddons: List<InstalledAddon>,
    repositories: List<SavedAddonRepository>,
    selectedEcosystemFilter: AddonEcosystem?,
    onSelectEcosystemFilter: (AddonEcosystem?) -> Unit,
    onSelectCategory: (AddonContentCategory) -> Unit,
    onBackToCategories: () -> Unit,
    onOpenRepositories: () -> Unit,
    onInstallSelectedProviders: (String, Set<String>, String, (Result<InstalledAddon>) -> Unit) -> Unit,
    onRefresh: (String, (Result<InstalledAddon>) -> Unit) -> Unit,
    onCheckUpdates: ((Result<Int>) -> Unit) -> Unit,
    onUpdateAll: ((Result<Int>) -> Unit) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onReorderAddons: (List<String>) -> Unit,
    onRemove: (String) -> Unit,
    onOpenSettings: (String) -> Unit,
    onStatusMessage: (String) -> Unit,
) {
    var activeTab by remember(category) { mutableStateOf(CategoryAddonTab.INSTALLED) }
    var searchQuery by remember(category) { mutableStateOf("") }
    var selectedLanguage by remember(category) { mutableStateOf<String?>(null) }
    var availableInstallLanguage by remember(category) { mutableStateOf("") }

    val categoryAddons = remember(allAddons, category) {
        allAddons.filter { category in it.manifest.supportedCategories() }
    }

    val installedProviderIds = remember(allAddons) {
        allAddons.flatMap { it.manifest.resolvedProviders.map { p -> p.id } }.toSet()
    }

    val availableFromRepos = remember(repositories, category, installedProviderIds) {
        repositories.flatMap { repo ->
            repo.providers
                .filter { prov ->
                    prov.id !in installedProviderIds &&
                        category in prov.supportedCategories(repo.manifest)
                }
                .map { prov -> AvailableRepoProvider(repo = repo, provider = prov) }
        }
    }

    val availableLanguages = remember(categoryAddons, availableFromRepos) {
        buildSet {
            categoryAddons.forEach { addAll(it.manifest.supportedLanguages()) }
            availableFromRepos.forEach { item ->
                item.provider.languages.forEach { lang ->
                    val clean = lang.trim().lowercase(Locale.ROOT)
                    if (clean.isNotEmpty()) add(clean)
                }
            }
        }.sorted()
    }

    val filteredInstalled = remember(categoryAddons, searchQuery, selectedEcosystemFilter, selectedLanguage) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        categoryAddons.filter { addon ->
            val ecoOk = selectedEcosystemFilter == null || addon.manifest.resolvedEcosystem == selectedEcosystemFilter
            val langOk = selectedLanguage == null ||
                addon.manifest.supportedLanguages().any { it.equals(selectedLanguage, true) } ||
                addon.preferredLanguage.equals(selectedLanguage, true)
            val queryOk = q.isEmpty() ||
                AddonHubConfig.displayNameFor(addon.manifest).lowercase(Locale.ROOT).contains(q) ||
                addon.manifest.id.lowercase(Locale.ROOT).contains(q) ||
                addon.manifest.description.lowercase(Locale.ROOT).contains(q)
            ecoOk && langOk && queryOk
        }
    }

    val filteredAvailable = remember(availableFromRepos, searchQuery, selectedEcosystemFilter, selectedLanguage) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        availableFromRepos.filter { item ->
            val ecoOk = selectedEcosystemFilter == null || item.repo.resolvedEcosystem == selectedEcosystemFilter
            val langOk = selectedLanguage == null ||
                item.provider.languages.any { it.equals(selectedLanguage, true) }
            val queryOk = q.isEmpty() ||
                item.provider.name.lowercase(Locale.ROOT).contains(q) ||
                item.provider.description.lowercase(Locale.ROOT).contains(q) ||
                item.repo.name.lowercase(Locale.ROOT).contains(q)
            ecoOk && langOk && queryOk
        }
    }

    val pendingUpdates = remember(categoryAddons) {
        categoryAddons.filter { it.availableUpdateVersion.isNotBlank() }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Back & Category quick-switch bar
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item(key = "cat_back") {
                FilterChip(
                    selected = false,
                    onClick = onBackToCategories,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "All Categories",
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text("Categories") },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = ApertureColors.CharcoalElevated,
                        labelColor = ApertureColors.TextPrimary,
                        iconColor = ApertureColors.TextPrimary,
                    ),
                    modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(10.dp)),
                )
            }
            items(AddonContentCategory.entries, key = { "cat_pill_${it.key}" }) { cat ->
                val selected = cat == category
                FilterChip(
                    selected = selected,
                    onClick = { onSelectCategory(cat) },
                    label = { Text(cat.shortLabel) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PurpleGlassAccent,
                        selectedLabelColor = ApertureColors.PureBlack,
                        containerColor = ApertureColors.Charcoal,
                        labelColor = ApertureColors.TextSecondary,
                    ),
                    modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(10.dp)),
                )
            }
        }

        // Installed / Available segmented tabs
        GlassPanel(shape = RoundedCornerShape(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CategoryAddonTab.entries.forEach { tab ->
                    val isSelected = activeTab == tab
                    val count = if (tab == CategoryAddonTab.INSTALLED) categoryAddons.size else availableFromRepos.size
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) PurpleGlassAccent else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .apertureFocusRing(shape = RoundedCornerShape(12.dp))
                            .clickable { activeTab = tab }
                            .testTag("category_tab_${tab.name.lowercase()}"),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                            Text(
                                text = "${tab.label} ($count)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isSelected) ApertureColors.PureBlack else ApertureColors.TextSecondary,
                            )
                        }
                    }
                }
            }
        }

        // Pending Updates section & Update All button
        if (activeTab == CategoryAddonTab.INSTALLED) {
            GlassPanel(
                shape = RoundedCornerShape(16.dp),
                borderColor = if (pendingUpdates.isNotEmpty()) PurpleGlassBorder else ApertureColors.GlassBorderSubtle,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (pendingUpdates.isNotEmpty()) {
                                "${pendingUpdates.size} Pending Update${if (pendingUpdates.size == 1) "" else "s"}"
                            } else {
                                "Updates"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = ApertureColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (pendingUpdates.isNotEmpty()) {
                                pendingUpdates.joinToString(", ") {
                                    "${AddonHubConfig.displayNameFor(it.manifest)} → v${it.availableUpdateVersion}"
                                }
                            } else {
                                "Check remote repositories & manifests for newer versions"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = ApertureColors.TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = {
                                onCheckUpdates { res ->
                                    res.onSuccess { count ->
                                        onStatusMessage(
                                            if (count > 0) "$count update(s) available" else "All addons are up to date",
                                        )
                                    }.onFailure {
                                        onStatusMessage(it.message ?: "Could not check updates.")
                                    }
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(0.75.dp, ApertureColors.GlassBorder),
                        ) {
                            Text("Check", color = ApertureColors.TextPrimary, style = MaterialTheme.typography.labelSmall)
                        }
                        if (pendingUpdates.isNotEmpty()) {
                            Button(
                                onClick = {
                                    onUpdateAll { res ->
                                        res.onSuccess { count ->
                                            onStatusMessage("Updated $count addon(s)")
                                        }.onFailure {
                                            onStatusMessage(it.message ?: "Update failed.")
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PurpleGlassAccent,
                                    contentColor = ApertureColors.PureBlack,
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("addons_update_all_button"),
                            ) {
                                Text("Update All", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        // Rounded Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search ${category.shortLabel} providers...", color = ApertureColors.TextTertiary) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = ApertureColors.TextTertiary) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = ApertureColors.TextSecondary)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = PurpleGlassAccent,
                unfocusedBorderColor = ApertureColors.GlassBorder,
                focusedContainerColor = ApertureColors.Charcoal,
                unfocusedContainerColor = ApertureColors.Charcoal,
                focusedTextColor = ApertureColors.TextPrimary,
                unfocusedTextColor = ApertureColors.TextPrimary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("addons_search_input"),
        )

        // Ecosystem Filter Chips with Official/Distinct Logos
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "eco_filter_all") {
                val selected = selectedEcosystemFilter == null
                FilterChip(
                    selected = selected,
                    onClick = { onSelectEcosystemFilter(null) },
                    label = { Text("All Ecosystems") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ApertureColors.AccentWhite,
                        selectedLabelColor = ApertureColors.PureBlack,
                        containerColor = ApertureColors.Charcoal,
                        labelColor = ApertureColors.TextSecondary,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(12.dp)),
                )
            }
            items(AddonEcosystem.entries, key = { "eco_chip_${it.key}" }) { eco ->
                val selected = selectedEcosystemFilter == eco
                FilterChip(
                    selected = selected,
                    onClick = { onSelectEcosystemFilter(if (selected) null else eco) },
                    leadingIcon = {
                        Image(
                            painter = painterResource(id = ecosystemLogoRes(eco)),
                            contentDescription = eco.displayName,
                            modifier = Modifier
                                .size(18.dp)
                                .clip(RoundedCornerShape(4.dp)),
                        )
                    },
                    label = { Text(eco.displayName) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PurpleGlassAccent,
                        selectedLabelColor = ApertureColors.PureBlack,
                        containerColor = ApertureColors.Charcoal,
                        labelColor = ApertureColors.TextPrimary,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .apertureFocusRing(shape = RoundedCornerShape(12.dp))
                        .testTag("ecosystem_filter_${eco.key}"),
                )
            }
        }

        // Language Filter Chips (from actual provider/addon languages)
        if (availableLanguages.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item(key = "lang_all") {
                    FilterChip(
                        selected = selectedLanguage == null,
                        onClick = { selectedLanguage = null },
                        label = { Text("All Languages") },
                        shape = RoundedCornerShape(10.dp),
                    )
                }
                items(availableLanguages, key = { "lang_$it" }) { lang ->
                    FilterChip(
                        selected = selectedLanguage == lang,
                        onClick = { selectedLanguage = if (selectedLanguage == lang) null else lang },
                        label = { Text(lang.uppercase()) },
                        shape = RoundedCornerShape(10.dp),
                    )
                }
            }
        }

        // Content List: Installed vs Available
        when (activeTab) {
            CategoryAddonTab.INSTALLED -> {
                if (filteredInstalled.isEmpty()) {
                    EmptyAddonStateCard(
                        title = "No ${category.shortLabel} addons installed",
                        subtitle = "Add a repository or manifest to discover ${category.shortLabel.lowercase()} providers.",
                        actionLabel = "Open Repositories",
                        onAction = onOpenRepositories,
                    )
                } else {
                    DraggableInstalledAddonsList(
                        addons = filteredInstalled,
                        onReorder = { reorderedIds ->
                            // Merge reordered subset back into full list order
                            val fullIds = allAddons.map { it.manifest.id }.toMutableList()
                            val subsetPositions = fullIds.indices.filter { fullIds[it] in reorderedIds }
                            subsetPositions.forEachIndexed { i, pos ->
                                fullIds[pos] = reorderedIds[i]
                            }
                            onReorderAddons(fullIds)
                        },
                        onToggle = onToggle,
                        onUpdate = { addon ->
                            onRefresh(addon.manifest.id) { res ->
                                res.onSuccess {
                                    onStatusMessage("Updated ${AddonHubConfig.displayNameFor(it.manifest)} v${it.manifest.version}")
                                }.onFailure { err ->
                                    onStatusMessage(err.message ?: "Update failed.")
                                }
                            }
                        },
                        onDelete = { addon ->
                            val name = AddonHubConfig.displayNameFor(addon.manifest)
                            onRemove(addon.manifest.id)
                            onStatusMessage("Removed $name")
                        },
                        onSettings = { addon -> onOpenSettings(addon.manifest.id) },
                    )
                }
            }

            CategoryAddonTab.AVAILABLE -> {
                if (filteredAvailable.isEmpty()) {
                    EmptyAddonStateCard(
                        title = if (repositories.isEmpty()) {
                            "No repositories added yet"
                        } else {
                            "No uninstalled ${category.shortLabel} providers"
                        },
                        subtitle = "Add a repository URL or manifest in Repository Management to browse and select individual providers.",
                        actionLabel = "Manage Repositories",
                        onAction = onOpenRepositories,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        filteredAvailable.forEach { item ->
                            AvailableProviderCard(
                                item = item,
                                selectedLanguage = availableInstallLanguage,
                                onSelectLanguage = { availableInstallLanguage = it },
                                onInstall = {
                                    val chosenLang = availableInstallLanguage.ifBlank {
                                        item.provider.languages.firstOrNull().orEmpty()
                                    }
                                    onInstallSelectedProviders(
                                        item.repo.id,
                                        setOf(item.provider.id),
                                        chosenLang,
                                    ) { res ->
                                        res.onSuccess {
                                            onStatusMessage("Installed ${item.provider.name}")
                                        }.onFailure { err ->
                                            onStatusMessage(err.message ?: "Install failed.")
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DraggableInstalledAddonsList(
    addons: List<InstalledAddon>,
    onReorder: (List<String>) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onUpdate: (InstalledAddon) -> Unit,
    onDelete: (InstalledAddon) -> Unit,
    onSettings: (InstalledAddon) -> Unit,
) {
    val density = LocalDensity.current
    val itemHeightPx = with(density) { 126.dp.toPx() }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var localOrder by remember(addons) { mutableStateOf(addons) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        localOrder.forEachIndexed { index, addon ->
            val id = addon.manifest.id
            val isDragging = draggingId == id
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (isDragging) 1f else 0f)
                    .offset { IntOffset(0, if (isDragging) dragOffsetY.roundToInt() else 0) },
            ) {
                InstalledAddonHorizontalCard(
                    addon = addon,
                    onToggle = { onToggle(id, it) },
                    onUpdate = { onUpdate(addon) },
                    onDelete = { onDelete(addon) },
                    onSettings = { onSettings(addon) },
                    dragHandleModifier = Modifier.pointerInput(id, localOrder.size) {
                        detectDragGestures(
                            onDragStart = {
                                draggingId = id
                                dragOffsetY = 0f
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragOffsetY += dragAmount.y
                                val currentIdx = localOrder.indexOfFirst { it.manifest.id == id }
                                if (currentIdx >= 0) {
                                    val shift = (dragOffsetY / itemHeightPx).roundToInt()
                                    val targetIdx = (currentIdx + shift).coerceIn(0, localOrder.lastIndex)
                                    if (targetIdx != currentIdx) {
                                        val mutable = localOrder.toMutableList()
                                        val moved = mutable.removeAt(currentIdx)
                                        mutable.add(targetIdx, moved)
                                        localOrder = mutable
                                        dragOffsetY -= (targetIdx - currentIdx) * itemHeightPx
                                    }
                                }
                            },
                            onDragEnd = {
                                draggingId = null
                                dragOffsetY = 0f
                                onReorder(localOrder.map { it.manifest.id })
                            },
                            onDragCancel = {
                                draggingId = null
                                dragOffsetY = 0f
                                localOrder = addons
                            },
                        )
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InstalledAddonHorizontalCard(
    addon: InstalledAddon,
    onToggle: (Boolean) -> Unit,
    onUpdate: () -> Unit,
    onDelete: () -> Unit,
    onSettings: () -> Unit,
    dragHandleModifier: Modifier,
) {
    val manifest = addon.manifest
    val displayName = AddonHubConfig.displayNameFor(manifest)
    val ecosystem = manifest.resolvedEcosystem
    val accent = ecosystemAccentColor(ecosystem)
    val languages = remember(manifest, addon.preferredLanguage) {
        buildList {
            if (addon.preferredLanguage.isNotBlank()) add(addon.preferredLanguage)
            addAll(manifest.supportedLanguages())
        }.distinct()
    }
    val categories = remember(manifest) { manifest.supportedCategories() }
    val hasPendingUpdate = addon.availableUpdateVersion.isNotBlank()

    GlassPanel(
        shape = RoundedCornerShape(18.dp),
        borderColor = if (hasPendingUpdate) PurpleGlassBorder else ApertureColors.GlassBorder,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .testTag("addon_item_${manifest.id}"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DragHandle,
                    contentDescription = "Reorder $displayName",
                    tint = ApertureColors.TextTertiary,
                    modifier = dragHandleModifier.size(22.dp),
                )

                AddonBrandAvatar(
                    manifest = manifest,
                    displayName = displayName,
                    accent = accent,
                    size = 42.dp,
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ApertureColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = ApertureColors.CharcoalElevated,
                        ) {
                            Text(
                                text = "v${manifest.version}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ApertureColors.TextSecondary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (addon.isEnabled) Color(0xFF4ADE80) else ApertureColors.TextTertiary),
                        )
                        Text(
                            text = if (addon.isEnabled) {
                                "${ecosystem.displayName} • Enabled"
                            } else {
                                "${ecosystem.displayName} • Disabled"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = ApertureColors.TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Switch(
                    checked = addon.isEnabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier
                        .apertureFocusRing(shape = RoundedCornerShape(50), borderWidth = 2.dp)
                        .testTag("addon_toggle_${manifest.id}"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ApertureColors.PureBlack,
                        checkedTrackColor = PurpleGlassAccent,
                    ),
                )
            }

            // Supported categories & languages badges
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                categories.forEach { cat ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = PurpleGlassTint,
                        border = BorderStroke(0.5.dp, PurpleGlassBorder),
                    ) {
                        Text(
                            text = cat.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = PurpleGlassAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                languages.take(4).forEach { lang ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ApertureColors.PureBlack.copy(alpha = 0.5f),
                        border = BorderStroke(0.5.dp, ApertureColors.GlassBorderSubtle),
                    ) {
                        Text(
                            text = lang.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = ApertureColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            // Action row: Update, Settings, Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (addon.sourceUrl.isNotBlank()) {
                    TextButton(
                        onClick = onUpdate,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .apertureFocusRing(shape = RoundedCornerShape(10.dp))
                            .testTag("addon_refresh_${manifest.id}"),
                    ) {
                        Icon(
                            imageVector = if (hasPendingUpdate) Icons.Rounded.SystemUpdateAlt else Icons.Rounded.Refresh,
                            contentDescription = "Update $displayName",
                            tint = if (hasPendingUpdate) PurpleGlassAccent else ApertureColors.TextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (hasPendingUpdate) "Update v${addon.availableUpdateVersion}" else "Update",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (hasPendingUpdate) PurpleGlassAccent else ApertureColors.TextSecondary,
                        )
                    }
                }
                TextButton(
                    onClick = onSettings,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(10.dp))
                        .testTag("addon_settings_${manifest.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Settings for $displayName",
                        tint = ApertureColors.TextPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Settings", style = MaterialTheme.typography.labelMedium, color = ApertureColors.TextPrimary)
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
                        .apertureFocusRing(shape = CircleShape)
                        .testTag("addon_remove_${manifest.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete $displayName",
                        tint = ApertureColors.ErrorRed,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AvailableProviderCard(
    item: AvailableRepoProvider,
    selectedLanguage: String,
    onSelectLanguage: (String) -> Unit,
    onInstall: () -> Unit,
) {
    val provider = item.provider
    val ecosystem = item.repo.resolvedEcosystem
    val categories = remember(provider, item.repo) { provider.supportedCategories(item.repo.manifest) }

    GlassPanel(shape = RoundedCornerShape(18.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ProviderEntryLogo(
                    provider = provider,
                    ecosystem = ecosystem,
                    modifier = Modifier.size(38.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = provider.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = ApertureColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${ecosystem.displayName} • ${item.repo.name}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ApertureColors.TextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Button(
                    onClick = onInstall,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PurpleGlassAccent,
                        contentColor = ApertureColors.PureBlack,
                    ),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Install", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                }
            }

            if (provider.description.isNotBlank()) {
                Text(
                    text = provider.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = ApertureColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                categories.forEach { cat ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = PurpleGlassTint,
                    ) {
                        Text(
                            text = cat.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = PurpleGlassAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                provider.languages.forEach { lang ->
                    val clean = lang.trim().lowercase(Locale.ROOT)
                    if (clean.isNotEmpty()) {
                        FilterChip(
                            selected = selectedLanguage.equals(clean, true),
                            onClick = { onSelectLanguage(if (selectedLanguage.equals(clean, true)) "" else clean) },
                            label = { Text(clean.uppercase()) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyAddonStateCard(
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    GlassPanel(shape = RoundedCornerShape(18.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Extension,
                    contentDescription = null,
                    tint = PurpleGlassAccent,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = ApertureColors.TextPrimary,
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = ApertureColors.TextTertiary,
            )
            OutlinedButton(
                onClick = onAction,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(0.75.dp, PurpleGlassBorder),
            ) {
                Text(actionLabel, color = PurpleGlassAccent)
            }
        }
    }
}

@Composable
internal fun AddonBrandAvatar(
    manifest: AddonManifest,
    displayName: String,
    accent: Color,
    size: Dp = 36.dp,
) {
    val boxMod = Modifier
        .size(size)
        .clip(RoundedCornerShape(11.dp))
        .background(ApertureColors.PureBlack)
        .border(0.75.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(11.dp))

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
            Box(modifier = boxMod, contentAlignment = Alignment.Center) {
                Image(
                    painter = painterResource(id = ecosystemLogoRes(manifest.resolvedEcosystem)),
                    contentDescription = manifest.resolvedEcosystem.displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(size * 0.62f),
                )
            }
        }
    }
}

private fun categoryIcon(category: AddonContentCategory): ImageVector = when (category) {
    AddonContentCategory.MOVIES_TV -> Icons.Rounded.Movie
    AddonContentCategory.ANIME -> Icons.Rounded.AutoAwesome
    AddonContentCategory.MANGA -> Icons.Rounded.MenuBook
    AddonContentCategory.NOVELS -> Icons.Rounded.Book
}

@Composable
internal fun ecosystemAccentColor(ecosystem: AddonEcosystem): Color = when (ecosystem) {
    AddonEcosystem.STREMIO -> Color(0xFFA78BFA)
    AddonEcosystem.NUVIO -> Color(0xFF38BDF8)
    AddonEcosystem.CLOUDSTREAM -> Color(0xFF60A5FA)
    AddonEcosystem.ZANGETSU -> Color(0xFFF97316)
    AddonEcosystem.ANIYOMI -> Color(0xFF818CF8)
    AddonEcosystem.SORA -> Color(0xFFC084FC)
    AddonEcosystem.APERTURE -> Color(0xFF4ADE80)
}
