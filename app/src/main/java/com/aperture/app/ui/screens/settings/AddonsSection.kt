package com.aperture.app.ui.screens.settings

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import com.aperture.app.R
import com.aperture.app.data.addon.AddonCapabilityValidator
import com.aperture.app.data.addon.AddonContentCategory
import com.aperture.app.data.addon.AddonEcosystem
import com.aperture.app.data.addon.AddonHubConfig
import com.aperture.app.data.addon.AddonManifest
import com.aperture.app.data.addon.AddonProviderEntry
import com.aperture.app.data.addon.AddonTestMode
import com.aperture.app.data.addon.AddonTestResult
import com.aperture.app.data.addon.BridgeStatus
import com.aperture.app.data.addon.ExtensionBridgeClient
import com.aperture.app.data.addon.InstalledAddon
import com.aperture.app.data.addon.SavedAddonRepository
import com.aperture.app.data.addon.TvTransferState
import com.aperture.app.data.addon.primaryCategory
import com.aperture.app.data.addon.resolvedContentType
import com.aperture.app.data.addon.supportedCategories
import com.aperture.app.data.addon.supportedLanguages
import com.aperture.app.data.extension.InstalledNativeExtension
import com.aperture.app.data.extension.NativeExtensionConsentRequiredException
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.ApertureSwitch
import com.aperture.app.ui.components.GlassPanel
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.LocalUiStyle
import com.aperture.app.ui.components.RoundIconButton
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.components.tvDpadVerticalFocusExit
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.ui.theme.ApertureColors
import com.aperture.app.ui.theme.ApertureMotion
import java.util.Locale
import kotlin.math.roundToInt

private enum class AddonWorkspace {
    EXTENSIONS,
    TESTING,
}

private enum class CategoryAddonTab(val label: String) {
    INSTALLED("Installed"),
    DOWNLOAD("Download"),
}

@Composable
private fun CompanionBridgeStatusCard(
    onStatusMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bridgeClient = remember(context) { ExtensionBridgeClient(context.applicationContext) }
    var status by remember { mutableStateOf<BridgeStatus?>(null) }
    var runnableCount by remember { mutableStateOf(0) }
    var isSyncing by remember { mutableStateOf(false) }

    suspend fun refreshStatus() {
        isSyncing = true
        val ping = bridgeClient.ping()
        status = ping
        runnableCount = if (ping.installed && ping.compatible) {
            bridgeClient.listExtensions().getOrDefault(emptyList()).count { it.isRunnable() }
        } else {
            0
        }
        isSyncing = false
    }

    LaunchedEffect(Unit) { refreshStatus() }

    val st = status
    val headline = when {
        st == null -> "Checking Aperture Extension bridge…"
        !st.installed -> "Aperture Extension bridge not installed"
        !st.compatible -> "Aperture Extension needs update (protocol v${st.protocolVersion})"
        else -> "Aperture Extension connected · v${st.versionName}"
    }
    val detail = when {
        st == null -> "JS addons run directly inside Aperture."
        !st.installed -> "JS addons run directly inside Aperture. Install Aperture Extension only for APK-based manga extensions."
        !st.compatible -> st.error ?: "Update Aperture Extension to match protocol v2."
        runnableCount > 0 -> "$runnableCount runnable extension(s) automatically active for Manga."
        st.extensionCount > 0 -> "${st.extensionCount} detected · 0 runnable APKs ready yet."
        else -> "Connected (Protocol v${st.protocolVersion}) · Install compatible manga APKs or paste JS repos directly into Aperture."
    }

    GlassPanel(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = if (st?.installed == true && st.compatible) Icons.Rounded.CheckCircle else Icons.Rounded.Extension,
                contentDescription = null,
                tint = if (st?.installed == true && st.compatible) ApertureColors.AccentWhite else ApertureColors.TextSecondary,
                modifier = Modifier.size(20.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = headline,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = ApertureColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = ApertureColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (st?.installed == true) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            refreshStatus()
                            val count = status?.extensionCount ?: 0
                            onStatusMessage("Bridge synced: $runnableCount runnable / $count detected")
                        }
                    },
                    enabled = !isSyncing,
                ) {
                    Text(if (isSyncing) "…" else "Sync")
                }
                OutlinedButton(
                    onClick = {
                        if (!bridgeClient.openBridgeApp()) {
                            onStatusMessage("Could not open Aperture Extension.")
                        }
                    },
                ) {
                    Text("Open")
                }
            }
        }
    }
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
    updatingAddonIds: Set<String> = emptySet(),
    isBulkUpdatingAddons: Boolean = false,
    showRepoCreatorBadge: Boolean = true,
    onNavigateBack: () -> Unit = {},
    onSetShowRepoCreatorBadge: (Boolean) -> Unit = {},
    onInstallUrl: (String, String, (Result<InstalledAddon>) -> Unit) -> Unit,
    onInstallJson: (String, String, (Result<InstalledAddon>) -> Unit) -> Unit = { _, _, _ -> },
    onInstallUri: (Uri, String, (Result<InstalledAddon>) -> Unit) -> Unit = { _, _, _ -> },
    onConfirmNativeInstall: (String, String, String, String, (Result<InstalledAddon>) -> Unit) -> Unit = { _, _, _, _, _ -> },
    onCancelNativeInstall: (String) -> Unit = {},
    getNativeExtensionInfo: (String) -> InstalledNativeExtension? = { null },
    onSetNativeExecutionEnabled: (String, Boolean) -> Unit = { _, _ -> },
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
    onTestAddon: (String, AddonTestMode, String) -> Unit = { _, _, _ -> },
    onTestAllAddons: (List<String>, AddonTestMode, String) -> Unit = { _, _, _ -> },
    onStatusMessage: (String) -> Unit,
    showBackButton: Boolean = true,
    initialCategory: AddonContentCategory? = null,
    hiddenCategoriesCount: Int = 0,
    onOpenHiddenCategories: (() -> Unit)? = null,
    tvTransferState: TvTransferState = TvTransferState(),
    onStartQrTransfer: () -> Unit = {},
    onStopQrTransfer: () -> Unit = {},
    onApproveNativeTransfers: () -> Unit = {},
    onSkipNativeTransfers: () -> Unit = {},
    onOpenLinkToTv: (() -> Unit)? = null,
) {
    val isTv = LocalIsTv.current
    var workspace by remember { mutableStateOf(AddonWorkspace.EXTENSIONS) }
    var selectedCategory by remember { mutableStateOf(initialCategory ?: AddonContentCategory.MOVIES_TV) }
    LaunchedEffect(initialCategory) {
        if (initialCategory != null) {
            selectedCategory = initialCategory
        }
    }
    var activeCategoryTab by remember { mutableStateOf(CategoryAddonTab.INSTALLED) }
    var selectedEcosystemFilter by remember { mutableStateOf<AddonEcosystem?>(null) }
    var showAddAddonDialog by remember { mutableStateOf(false) }
    var showQrTransferDialog by remember { mutableStateOf(false) }
    var settingsTargetAddonId by remember { mutableStateOf<String?>(null) }
    var pendingNativeConsent by remember { mutableStateOf<NativeExtensionConsentRequiredException?>(null) }
    var pendingNativeConsentRepoId by remember { mutableStateOf("") }
    var pendingNativeConsentLang by remember { mutableStateOf("") }
    var isConfirmingConsent by remember { mutableStateOf(false) }
    var consentError by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = workspace != AddonWorkspace.EXTENSIONS) {
        workspace = AddonWorkspace.EXTENSIONS
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Clean monochrome top bar
        ExtensionsWorkspaceTopBar(
            workspace = workspace,
            installedCount = addons.size,
            showBackButton = showBackButton,
            onBackClick = {
                if (workspace != AddonWorkspace.EXTENSIONS) {
                    workspace = AddonWorkspace.EXTENSIONS
                } else {
                    onNavigateBack()
                }
            },
            onSwitchWorkspace = { workspace = it },
            onOpenAddAddon = { showAddAddonDialog = true },
            onOpenHiddenCategories = onOpenHiddenCategories,
            hiddenCategoriesCount = hiddenCategoriesCount,
            onOpenQrTransfer = {
                if (!isTv && onOpenLinkToTv != null) {
                    onOpenLinkToTv()
                } else {
                    showQrTransferDialog = true
                }
            },
        )

        // Category bar: Movie | Anime | Manga | Novel
        CategorySelectorBar(
            selectedCategory = selectedCategory,
            onSelectCategory = { selectedCategory = it },
        )

        if (selectedCategory == AddonContentCategory.MANGA || selectedCategory == AddonContentCategory.ANIME) {
            CompanionBridgeStatusCard(onStatusMessage = onStatusMessage)
        }

        AnimatedContent(
            targetState = workspace,
            transitionSpec = {
                if (isTv) {
                    fadeIn(tween(140)) togetherWith fadeOut(tween(110))
                } else {
                    fadeIn(tween(200)) togetherWith fadeOut(tween(150))
                }
            },
            label = "addons_workspace_content",
        ) { activeWorkspace ->
            when (activeWorkspace) {
                AddonWorkspace.EXTENSIONS -> {
                    ExtensionsWorkspaceContent(
                        category = selectedCategory,
                        activeTab = activeCategoryTab,
                        onSelectTab = { activeCategoryTab = it },
                        allAddons = addons,
                        repositories = repositories,
                        selectedEcosystemFilter = selectedEcosystemFilter,
                        showRepoCreatorBadge = showRepoCreatorBadge,
                        onSelectEcosystemFilter = { selectedEcosystemFilter = it },
                        onOpenAddAddon = { showAddAddonDialog = true },
                        onInstallUri = { uri ->
                            onInstallUri(uri, selectedEcosystemFilter?.key.orEmpty()) { res ->
                                res.onSuccess { installed ->
                                    onStatusMessage("Installed ${AddonHubConfig.displayNameFor(installed.manifest)}")
                                }.onFailure { err ->
                                    if (err is NativeExtensionConsentRequiredException) {
                                        pendingNativeConsent = err
                                        pendingNativeConsentRepoId = ""
                                        pendingNativeConsentLang = ""
                                        consentError = null
                                    } else {
                                        onStatusMessage(err.message ?: "Failed to import addon file.")
                                    }
                                }
                            }
                        },
                        onInstallSelectedProviders = { repoId, provIds, lang, cb ->
                            onInstallSelectedProviders(repoId, provIds, lang) { res ->
                                val err = res.exceptionOrNull()
                                if (err is NativeExtensionConsentRequiredException) {
                                    pendingNativeConsent = err
                                    pendingNativeConsentRepoId = repoId
                                    pendingNativeConsentLang = lang
                                    consentError = null
                                }
                                cb(res)
                            }
                        },
                        getNativeExtensionInfo = getNativeExtensionInfo,
                        updatingAddonIds = updatingAddonIds,
                        isBulkUpdatingAddons = isBulkUpdatingAddons,
                        onRefresh = { id, cb ->
                            onRefresh(id) { res ->
                                val err = res.exceptionOrNull()
                                if (err is NativeExtensionConsentRequiredException) {
                                    pendingNativeConsent = err
                                    pendingNativeConsentRepoId = ""
                                    pendingNativeConsentLang = ""
                                    consentError = null
                                }
                                cb(res)
                            }
                        },
                        onCheckUpdates = onCheckUpdates,
                        onUpdateAll = onUpdateAll,
                        onToggle = onToggle,
                        onReorderAddons = onReorderAddons,
                        onRemove = onRemove,
                        onOpenSettings = { settingsTargetAddonId = it },
                        onStatusMessage = onStatusMessage,
                    )
                }

                AddonWorkspace.TESTING -> {
                    ExtensionTestingWorkspaceContent(
                        category = selectedCategory,
                        addons = addons,
                        testResults = testResults,
                        testingAddonIds = testingAddonIds,
                        onRunTests = { ids, mode, query ->
                            if (ids.size == 1) {
                                onTestAddon(ids.first(), mode, query)
                            } else if (ids.isNotEmpty()) {
                                onTestAllAddons(ids, mode, query)
                            }
                        },
                    )
                }
            }
        }
    }

    if (showAddAddonDialog) {
        DirectAddAddonDialog(
            initialEcosystem = selectedEcosystemFilter,
            onDismiss = { showAddAddonDialog = false },
            onInstallUrl = onInstallUrl,
            onInstallJson = onInstallJson,
            onInstallUri = onInstallUri,
            onConfirmNativeInstall = { token, sha256, cb ->
                onConfirmNativeInstall(token, sha256, "", "", cb)
            },
            onCancelNativeInstall = onCancelNativeInstall,
            onInstalled = { installed ->
                showAddAddonDialog = false
                onStatusMessage("Installed ${AddonHubConfig.displayNameFor(installed.manifest)}")
                val supported = installed.manifest.supportedCategories()
                if (supported.isNotEmpty() && selectedCategory !in supported) {
                    selectedCategory = supported.first()
                }
                activeCategoryTab = CategoryAddonTab.INSTALLED
            },
        )
    }

    if (showQrTransferDialog) {
        TvQrTransferDialog(
            state = tvTransferState,
            onStartOrRestart = onStartQrTransfer,
            onStop = onStopQrTransfer,
            onApproveNative = onApproveNativeTransfers,
            onSkipNative = onSkipNativeTransfers,
            onDismiss = {
                showQrTransferDialog = false
                onStopQrTransfer()
            },
        )
    }

    val activeConsent = pendingNativeConsent
    if (activeConsent != null) {
        NativeExtensionConsentDialog(
            consent = activeConsent,
            isInstalling = isConfirmingConsent,
            errorMessage = consentError,
            onCancel = {
                onCancelNativeInstall(activeConsent.consentToken)
                pendingNativeConsent = null
                consentError = null
            },
            onConfirm = {
                isConfirmingConsent = true
                consentError = null
                onConfirmNativeInstall(
                    activeConsent.consentToken,
                    activeConsent.inspection.securityReport.sha256,
                    pendingNativeConsentRepoId,
                    pendingNativeConsentLang,
                ) { res ->
                    isConfirmingConsent = false
                    res.onSuccess { installed ->
                        pendingNativeConsent = null
                        onStatusMessage("Installed ${AddonHubConfig.displayNameFor(installed.manifest)}")
                        val supported = installed.manifest.supportedCategories()
                        if (supported.isNotEmpty() && selectedCategory !in supported) {
                            selectedCategory = supported.first()
                        }
                        activeCategoryTab = CategoryAddonTab.INSTALLED
                    }.onFailure { err ->
                        consentError = err.message ?: "Failed to install native extension."
                    }
                }
            },
        )
    }

    val settingsAddon = settingsTargetAddonId?.let { targetId ->
        addons.firstOrNull { it.manifest.id == targetId }
    }
    if (settingsAddon != null) {
        val idx = addons.indexOfFirst { it.manifest.id == settingsAddon.manifest.id }
        AddonSettingsAndDetailsDialog(
            addon = settingsAddon,
            nativeExtensionInfo = getNativeExtensionInfo(settingsAddon.manifest.id),
            isUpdating = settingsAddon.manifest.id in updatingAddonIds,
            canMoveUp = idx > 0,
            canMoveDown = idx in 0 until addons.lastIndex,
            onDismiss = { settingsTargetAddonId = null },
            onToggleEnabled = { enabled -> onToggle(settingsAddon.manifest.id, enabled) },
            onToggleNativeExecution = { enabled ->
                onSetNativeExecutionEnabled(settingsAddon.manifest.id, enabled)
                onStatusMessage(if (enabled) "Native execution enabled" else "Native execution disabled")
            },
            onRefresh = {
                val name = AddonHubConfig.displayNameFor(settingsAddon.manifest)
                onStatusMessage("Updating $name…")
                onRefresh(settingsAddon.manifest.id) { res ->
                    res.onSuccess {
                        onStatusMessage("Updated ${AddonHubConfig.displayNameFor(it.manifest)} v${it.manifest.version}")
                    }.onFailure { err ->
                        onStatusMessage(err.message ?: "Update failed.")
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
private fun ExtensionsWorkspaceTopBar(
    workspace: AddonWorkspace,
    installedCount: Int,
    showBackButton: Boolean = true,
    onBackClick: () -> Unit,
    onSwitchWorkspace: (AddonWorkspace) -> Unit,
    onOpenAddAddon: () -> Unit,
    onOpenQrTransfer: () -> Unit,
    onOpenHiddenCategories: (() -> Unit)? = null,
    hiddenCategoriesCount: Int = 0,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showBackButton || workspace != AddonWorkspace.EXTENSIONS) {
                RoundIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    label = "Back",
                    onClick = onBackClick,
                    modifier = Modifier.testTag("addons_back_button"),
                )
            }
            Column {
                Text(
                    text = when (workspace) {
                        AddonWorkspace.EXTENSIONS -> "Addons"
                        AddonWorkspace.TESTING -> "Test addons"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = ApertureColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (workspace != AddonWorkspace.TESTING) {
                    Text(
                        text = if (installedCount == 0) "None installed yet" else "$installedCount installed",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ApertureColors.TextTertiary,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Right cluster pill: Repositories / Testing / Add Source
        if (workspace != AddonWorkspace.TESTING) {
            val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
            val scheme = MaterialTheme.colorScheme
            val toolbarContent: @Composable () -> Unit = {
                Row(
                    modifier = Modifier
                        .then(if (LocalIsTv.current) Modifier.focusGroup() else Modifier)
                        .padding(horizontal = if (isExpressive) 6.dp else 4.dp, vertical = if (isExpressive) 4.dp else 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (isExpressive) Arrangement.spacedBy(2.dp) else Arrangement.Start,
                ) {
                    if (onOpenHiddenCategories != null) {
                        IconButton(
                            onClick = onOpenHiddenCategories,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .apertureFocusRing(shape = CircleShape)
                                .testTag("addons_hidden_categories_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Menu,
                                contentDescription = if (hiddenCategoriesCount > 0) {
                                    "Browse categories ($hiddenCategoriesCount hidden)"
                                } else {
                                    "Browse categories"
                                },
                                tint = ApertureColors.TextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = { onSwitchWorkspace(AddonWorkspace.TESTING) },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                            .apertureFocusRing(shape = CircleShape)
                            .testTag("addons_test_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Science,
                            contentDescription = "Addon Testing",
                            tint = if (isExpressive) scheme.onSurfaceVariant else ApertureColors.TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = onOpenQrTransfer,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                            .apertureFocusRing(shape = CircleShape)
                            .testTag("addons_qr_transfer_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCode2,
                            contentDescription = "Send addons from phone via QR code",
                            tint = if (isExpressive) scheme.onSurface else ApertureColors.AccentWhite,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    if (isExpressive) {
                        Surface(
                            onClick = onOpenAddAddon,
                            shape = CircleShape,
                            color = scheme.primaryContainer,
                            modifier = Modifier
                                .size(40.dp)
                                .apertureFocusRing(shape = CircleShape)
                                .testTag("addons_add_source_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Add Addon",
                                    tint = scheme.onPrimaryContainer,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    } else {
                        IconButton(
                            onClick = onOpenAddAddon,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .apertureFocusRing(shape = CircleShape)
                                .testTag("addons_add_source_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add Addon",
                                tint = ApertureColors.AccentWhite,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
            if (isExpressive) {
                Surface(
                    shape = CircleShape,
                    color = scheme.surfaceContainerHigh,
                    shadowElevation = 2.dp,
                ) {
                    toolbarContent()
                }
            } else {
                GlassPanel(
                    shape = RoundedCornerShape(28.dp),
                    borderColor = ApertureColors.GlassBorder,
                ) {
                    toolbarContent()
                }
            }
        }
    }
}

@Composable
private fun CategorySelectorBar(
    selectedCategory: AddonContentCategory,
    onSelectCategory: (AddonContentCategory) -> Unit,
) {
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val showIcons = maxWidth >= 560.dp
        val useScroll = maxWidth < 480.dp
        if (isExpressive) {
            val entries = AddonContentCategory.entries
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (LocalIsTv.current) Modifier.focusGroup() else Modifier)
                    .then(if (useScroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                entries.forEachIndexed { index, cat ->
                    val selected = cat == selectedCategory
                    val label = categoryTabLabel(cat)
                    val startRadius by animateDpAsState(
                        targetValue = if (selected || index == 0) 24.dp else 8.dp,
                        animationSpec = ApertureMotion.spatialExpressiveBounce(),
                        label = "m3e_addon_cat_start_$index",
                    )
                    val endRadius by animateDpAsState(
                        targetValue = if (selected || index == entries.lastIndex) 24.dp else 8.dp,
                        animationSpec = ApertureMotion.spatialExpressiveBounce(),
                        label = "m3e_addon_cat_end_$index",
                    )
                    val segShape = RoundedCornerShape(
                        topStart = startRadius,
                        bottomStart = startRadius,
                        topEnd = endRadius,
                        bottomEnd = endRadius,
                    )
                    val bgColor by animateColorAsState(
                        targetValue = if (selected) scheme.primary else scheme.surfaceContainerHigh,
                        animationSpec = ApertureMotion.effectsDefault(),
                        label = "m3e_addon_cat_bg_$index",
                    )
                    val fgColor by animateColorAsState(
                        targetValue = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
                        animationSpec = ApertureMotion.effectsDefault(),
                        label = "m3e_addon_cat_fg_$index",
                    )
                    Surface(
                        shape = segShape,
                        color = bgColor,
                        modifier = Modifier
                            .then(if (useScroll) Modifier.widthIn(min = 76.dp) else Modifier.weight(1f))
                            .defaultMinSize(minHeight = 46.dp)
                            .clip(segShape)
                            .apertureFocusRing(shape = segShape)
                            .clickable { onSelectCategory(cat) }
                            .testTag("addon_category_${cat.key}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = if (useScroll) 16.dp else 8.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (showIcons) {
                                Icon(
                                    imageVector = categoryIcon(cat),
                                    contentDescription = label,
                                    tint = fgColor,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = fgColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            return@BoxWithConstraints
        }
        GlassPanel(shape = RoundedCornerShape(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (LocalIsTv.current) Modifier.focusGroup() else Modifier)
                    .then(if (useScroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AddonContentCategory.entries.forEach { cat ->
                    val selected = cat == selectedCategory
                    val label = categoryTabLabel(cat)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) ApertureColors.AccentWhite else Color.Transparent,
                        modifier = Modifier
                            .then(if (useScroll) Modifier.widthIn(min = 72.dp) else Modifier.weight(1f))
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .apertureFocusRing(shape = RoundedCornerShape(12.dp))
                            .clickable { onSelectCategory(cat) }
                            .testTag("addon_category_${cat.key}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = if (useScroll) 12.dp else 6.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (showIcons) {
                                Icon(
                                    imageVector = categoryIcon(cat),
                                    contentDescription = label,
                                    tint = if (selected) ApertureColors.OnAccent else ApertureColors.TextSecondary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) ApertureColors.OnAccent else ApertureColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun categoryTabLabel(category: AddonContentCategory): String = when (category) {
    AddonContentCategory.MOVIES_TV -> "Movie"
    AddonContentCategory.ANIME -> "Anime"
    AddonContentCategory.MANGA -> "Manga"
    AddonContentCategory.NOVELS -> "Novel"
    AddonContentCategory.SPORTS -> "Sports"
    AddonContentCategory.LIVE -> "Live"
}

@Composable
private fun ExtensionsWorkspaceContent(
    category: AddonContentCategory,
    activeTab: CategoryAddonTab,
    onSelectTab: (CategoryAddonTab) -> Unit,
    allAddons: List<InstalledAddon>,
    repositories: List<SavedAddonRepository>,
    selectedEcosystemFilter: AddonEcosystem?,
    showRepoCreatorBadge: Boolean,
    onSelectEcosystemFilter: (AddonEcosystem?) -> Unit,
    onOpenAddAddon: () -> Unit,
    onInstallUri: (Uri) -> Unit,
    onInstallSelectedProviders: (String, Set<String>, String, (Result<InstalledAddon>) -> Unit) -> Unit,
    getNativeExtensionInfo: (String) -> InstalledNativeExtension? = { null },
    updatingAddonIds: Set<String> = emptySet(),
    isBulkUpdatingAddons: Boolean = false,
    onRefresh: (String, (Result<InstalledAddon>) -> Unit) -> Unit,
    onCheckUpdates: ((Result<Int>) -> Unit) -> Unit,
    onUpdateAll: ((Result<Int>) -> Unit) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onReorderAddons: (List<String>) -> Unit,
    onRemove: (String) -> Unit,
    onOpenSettings: (String) -> Unit,
    onStatusMessage: (String) -> Unit,
) {
    var searchQuery by remember(category) { mutableStateOf("") }
    var selectedLanguage by remember(category) { mutableStateOf<String?>(null) }
    var showLanguageMenu by remember { mutableStateOf(false) }
    var installingProviderKey by remember { mutableStateOf<String?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val isTv = LocalIsTv.current
    var isSearchEditing by remember { mutableStateOf(false) }
    val searchFieldFocusRequester = remember { FocusRequester() }
    LaunchedEffect(isSearchEditing) {
        if (isTv && isSearchEditing) {
            runCatching { searchFieldFocusRequester.requestFocus() }
        }
    }

    val fileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onInstallUri(uri)
    }

    val categoryAddons = remember(allAddons, category) {
        allAddons.filter { it.manifest.primaryCategory() == category }
    }

    val installedKeys = remember(allAddons) {
        val ids = mutableSetOf<String>()
        val urls = mutableSetOf<String>()
        val names = mutableSetOf<String>()
        fun normUrl(raw: String): String = raw.trim().substringBefore('?').substringBefore('#').trimEnd('/').lowercase(Locale.ROOT)
        fun normName(raw: String): String = raw.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")

        allAddons.forEach { addon ->
            ids.add(addon.manifest.id.trim().lowercase(Locale.ROOT))
            normName(addon.manifest.name).takeIf { it.isNotEmpty() }?.let(names::add)
            normUrl(addon.sourceUrl).takeIf { it.isNotEmpty() }?.let(urls::add)
            addon.manifest.resolvedProviders.forEach { prov ->
                ids.add(prov.id.trim().lowercase(Locale.ROOT))
                normName(prov.name).takeIf { it.isNotEmpty() }?.let(names::add)
                normUrl(prov.sourceUrl).takeIf { it.isNotEmpty() }?.let(urls::add)
            }
        }
        Triple(ids, urls, names)
    }

    val availableFromRepos = remember(repositories, category, installedKeys) {
        val (installedIds, installedUrls, installedNames) = installedKeys
        fun normUrl(raw: String): String = raw.trim().substringBefore('?').substringBefore('#').trimEnd('/').lowercase(Locale.ROOT)
        fun normName(raw: String): String = raw.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")

        repositories.flatMap { repo ->
            repo.providers
                .filter { prov ->
                    val idMatch = prov.id.trim().lowercase(Locale.ROOT) in installedIds
                    val urlMatch = prov.sourceUrl.isNotBlank() && normUrl(prov.sourceUrl) in installedUrls
                    val nameMatch = normName(prov.name).let { it.isNotEmpty() && it in installedNames }
                    !idMatch && !urlMatch && !nameMatch &&
                        prov.primaryCategory(repo.manifest) == category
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
                addon.manifest.maintainer.lowercase(Locale.ROOT).contains(q)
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
                item.provider.maintainer.lowercase(Locale.ROOT).contains(q) ||
                item.repo.name.lowercase(Locale.ROOT).contains(q)
            ecoOk && langOk && queryOk
        }
    }

    val pendingUpdates = remember(categoryAddons) {
        categoryAddons.filter { it.availableUpdateVersion.isNotBlank() }
    }

    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val scheme = MaterialTheme.colorScheme

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Installed | Download Switcher
        if (isExpressive) {
            val tabs = CategoryAddonTab.entries
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                tabs.forEachIndexed { index, tab ->
                    val isSelected = activeTab == tab
                    val tabCount = when (tab) {
                        CategoryAddonTab.INSTALLED -> categoryAddons.size
                        CategoryAddonTab.DOWNLOAD -> availableFromRepos.size
                    }
                    val startRadius by animateDpAsState(
                        targetValue = if (isSelected || index == 0) 24.dp else 8.dp,
                        animationSpec = ApertureMotion.spatialExpressiveBounce(),
                        label = "m3e_addon_tab_start_$index",
                    )
                    val endRadius by animateDpAsState(
                        targetValue = if (isSelected || index == tabs.lastIndex) 24.dp else 8.dp,
                        animationSpec = ApertureMotion.spatialExpressiveBounce(),
                        label = "m3e_addon_tab_end_$index",
                    )
                    val tabShape = RoundedCornerShape(
                        topStart = startRadius,
                        bottomStart = startRadius,
                        topEnd = endRadius,
                        bottomEnd = endRadius,
                    )
                    val bgColor by animateColorAsState(
                        targetValue = if (isSelected) scheme.primary else scheme.surfaceContainerHigh,
                        animationSpec = ApertureMotion.effectsDefault(),
                        label = "m3e_addon_tab_bg_$index",
                    )
                    val fgColor by animateColorAsState(
                        targetValue = if (isSelected) scheme.onPrimary else scheme.onSurfaceVariant,
                        animationSpec = ApertureMotion.effectsDefault(),
                        label = "m3e_addon_tab_fg_$index",
                    )
                    Surface(
                        shape = tabShape,
                        color = bgColor,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(tabShape)
                            .apertureFocusRing(shape = tabShape)
                            .clickable { onSelectTab(tab) }
                            .testTag("category_tab_${tab.name.lowercase()}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = fgColor,
                            )
                            if (tabCount > 0) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = tabCount.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = fgColor.copy(alpha = 0.78f),
                                )
                            }
                        }
                    }
                }
            }
        } else {
            GlassPanel(shape = RoundedCornerShape(16.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CategoryAddonTab.entries.forEach { tab ->
                        val isSelected = activeTab == tab
                        val tabCount = when (tab) {
                            CategoryAddonTab.INSTALLED -> categoryAddons.size
                            CategoryAddonTab.DOWNLOAD -> availableFromRepos.size
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) ApertureColors.AccentWhite else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .apertureFocusRing(shape = RoundedCornerShape(12.dp))
                                .clickable { onSelectTab(tab) }
                                .testTag("category_tab_${tab.name.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSelected) ApertureColors.OnAccent else ApertureColors.TextSecondary,
                                )
                                if (tabCount > 0) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = tabCount.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) {
                                            ApertureColors.OnAccent.copy(alpha = 0.72f)
                                        } else {
                                            ApertureColors.TextTertiary
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Rounded Search Bar with Inline Import File & Language Filter icons
        // On TV, keep it a focusable pill until clicked so D-pad DOWN never triggers the soft keyboard trap.
        if (isTv && !isSearchEditing) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .focusGroup(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = if (isExpressive) CircleShape else RoundedCornerShape(24.dp),
                    color = if (isExpressive) scheme.surfaceContainerHigh else if (ApertureColors.IsLight) Color(0xFFECEEF2) else Color(0x66101218),
                    border = if (isExpressive) null else BorderStroke(1.dp, ApertureColors.GlassBorderSubtle),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 56.dp)
                        .apertureFocusRing(shape = if (isExpressive) CircleShape else RoundedCornerShape(24.dp), borderWidth = 2.dp)
                        .clip(if (isExpressive) CircleShape else RoundedCornerShape(24.dp))
                        .clickable { isSearchEditing = true }
                        .testTag("addons_search_input"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = ApertureColors.TextTertiary)
                        Text(
                            text = searchQuery.ifBlank { "Search addons..." },
                            color = if (searchQuery.isBlank()) ApertureColors.TextTertiary else ApertureColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { searchQuery = "" },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = ApertureColors.TextSecondary,
                        )
                    }
                }
                IconButton(
                    onClick = { runCatching { fileLauncher.launch(arrayOf("*/*")) } },
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                        .testTag("addons_inline_import_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.UploadFile,
                        contentDescription = "Import addon file",
                        tint = ApertureColors.TextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Box {
                    IconButton(
                        onClick = { showLanguageMenu = true },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                            .testTag("addons_inline_language_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = "Filter by language",
                            tint = if (selectedLanguage != null) ApertureColors.AccentWhite else ApertureColors.TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = showLanguageMenu,
                        onDismissRequest = { showLanguageMenu = false },
                        containerColor = ApertureColors.CharcoalElevated,
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "All Languages",
                                    color = if (selectedLanguage == null) ApertureColors.AccentWhite else ApertureColors.TextPrimary,
                                    fontWeight = if (selectedLanguage == null) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                selectedLanguage = null
                                showLanguageMenu = false
                            },
                            modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                        )
                        availableLanguages.forEach { lang ->
                            val isChosen = selectedLanguage.equals(lang, true)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = displayLanguageHeading(lang),
                                        color = if (isChosen) ApertureColors.AccentWhite else ApertureColors.TextPrimary,
                                        fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    selectedLanguage = if (isChosen) null else lang
                                    showLanguageMenu = false
                                },
                                modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                            )
                        }
                    }
                }
            }
        } else OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(
                    text = "Search addons...",
                    color = ApertureColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = ApertureColors.TextTertiary)
            },
            trailingIcon = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = 4.dp),
                ) {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = ApertureColors.TextSecondary,
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            runCatching { fileLauncher.launch(arrayOf("*/*")) }
                                .onFailure { onOpenAddAddon() }
                        },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                            .testTag("addons_import_file_inline_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.UploadFile,
                            contentDescription = "Import addon file",
                            tint = ApertureColors.TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { showLanguageMenu = true },
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                                .testTag("addons_language_filter_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Translate,
                                contentDescription = "Filter by language",
                                tint = if (selectedLanguage != null) {
                                    ApertureColors.AccentWhite
                                } else {
                                    ApertureColors.TextSecondary
                                },
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = showLanguageMenu,
                            onDismissRequest = { showLanguageMenu = false },
                            containerColor = ApertureColors.CharcoalElevated,
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "All Languages",
                                        color = if (selectedLanguage == null) ApertureColors.AccentWhite else ApertureColors.TextPrimary,
                                        fontWeight = if (selectedLanguage == null) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    selectedLanguage = null
                                    showLanguageMenu = false
                                },
                            )
                            availableLanguages.forEach { lang ->
                                val isChosen = selectedLanguage.equals(lang, true)
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = displayLanguageHeading(lang),
                                            color = if (isChosen) ApertureColors.AccentWhite else ApertureColors.TextPrimary,
                                            fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Normal,
                                        )
                                    },
                                    onClick = {
                                        selectedLanguage = if (isChosen) null else lang
                                        showLanguageMenu = false
                                    },
                                )
                            }
                        }
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    keyboard?.hide()
                    if (isTv) isSearchEditing = false
                    focusManager.moveFocus(FocusDirection.Down)
                },
            ),
            shape = if (isExpressive) CircleShape else RoundedCornerShape(24.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = if (isExpressive) Color.Transparent else ApertureColors.GlassBorder,
                unfocusedBorderColor = if (isExpressive) Color.Transparent else ApertureColors.GlassBorderSubtle,
                focusedContainerColor = if (isExpressive) scheme.surfaceContainerHighest else if (ApertureColors.IsLight) Color(0xFFECEEF2) else Color(0x88101218),
                unfocusedContainerColor = if (isExpressive) scheme.surfaceContainerHigh else if (ApertureColors.IsLight) Color(0xFFECEEF2) else Color(0x66101218),
                focusedTextColor = if (isExpressive) scheme.onSurface else ApertureColors.TextPrimary,
                unfocusedTextColor = if (isExpressive) scheme.onSurface else ApertureColors.TextPrimary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(searchFieldFocusRequester)
                .onFocusChanged { focusState ->
                    if (isTv && isSearchEditing && !focusState.isFocused && !focusState.hasFocus) {
                        isSearchEditing = false
                    }
                }
                .tvDpadVerticalFocusExit()
                .apertureFocusRing(shape = if (isExpressive) CircleShape else RoundedCornerShape(24.dp), borderWidth = 2.dp)
                .testTag("addons_search_input"),
        )

        // Ecosystem Filter Strip
        LazyRow(
            modifier = if (LocalIsTv.current) Modifier.focusGroup() else Modifier,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "eco_filter_all") {
                val selected = selectedEcosystemFilter == null
                val chipShape = if (isExpressive) CircleShape else RoundedCornerShape(14.dp)
                FilterChip(
                    selected = selected,
                    onClick = { onSelectEcosystemFilter(null) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Extension,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text("All", fontWeight = if (isExpressive && selected) FontWeight.SemiBold else FontWeight.Medium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = if (isExpressive) scheme.primary else ApertureColors.AccentWhite,
                        selectedLabelColor = if (isExpressive) scheme.onPrimary else ApertureColors.OnAccent,
                        selectedLeadingIconColor = if (isExpressive) scheme.onPrimary else ApertureColors.OnAccent,
                        containerColor = if (isExpressive) scheme.surfaceContainerHigh else ApertureColors.Charcoal,
                        labelColor = if (isExpressive) scheme.onSurfaceVariant else ApertureColors.TextSecondary,
                        iconColor = if (isExpressive) scheme.onSurfaceVariant else ApertureColors.TextSecondary,
                    ),
                    border = if (isExpressive) null else FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = ApertureColors.GlassBorderSubtle,
                        selectedBorderColor = ApertureColors.AccentWhite,
                    ),
                    shape = chipShape,
                    modifier = Modifier
                        .defaultMinSize(minHeight = if (isExpressive) 44.dp else 48.dp)
                        .apertureFocusRing(shape = chipShape),
                )
            }
            val orderedEcosystems = listOf(
                AddonEcosystem.CLOUDSTREAM,
                AddonEcosystem.STREMIO,
                AddonEcosystem.NUVIO,
                AddonEcosystem.ZANGETSU,
                AddonEcosystem.APERTURE,
                AddonEcosystem.OTHERS,
            )
            items(orderedEcosystems, key = { "eco_chip_${it.key}" }) { eco ->
                val selected = selectedEcosystemFilter == eco
                val chipShape = if (isExpressive) CircleShape else RoundedCornerShape(14.dp)
                FilterChip(
                    selected = selected,
                    onClick = { onSelectEcosystemFilter(if (selected) null else eco) },
                    leadingIcon = {
                        Image(
                            painter = painterResource(id = ecosystemLogoRes(eco)),
                            contentDescription = eco.displayName,
                            modifier = Modifier
                                .size(18.dp)
                                .clip(if (isExpressive) CircleShape else RoundedCornerShape(4.dp)),
                        )
                    },
                    label = { Text(eco.displayName, fontWeight = if (isExpressive && selected) FontWeight.SemiBold else FontWeight.Medium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = if (isExpressive) scheme.primary else ApertureColors.AccentWhite,
                        selectedLabelColor = if (isExpressive) scheme.onPrimary else ApertureColors.OnAccent,
                        containerColor = if (isExpressive) scheme.surfaceContainerHigh else ApertureColors.Charcoal,
                        labelColor = if (isExpressive) scheme.onSurface else ApertureColors.TextPrimary,
                    ),
                    border = if (isExpressive) null else FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = ApertureColors.GlassBorderSubtle,
                        selectedBorderColor = ApertureColors.AccentWhite,
                    ),
                    shape = chipShape,
                    modifier = Modifier
                        .defaultMinSize(minHeight = if (isExpressive) 44.dp else 48.dp)
                        .apertureFocusRing(shape = chipShape)
                        .testTag("ecosystem_filter_${eco.key}"),
                )
            }
        }

        when (activeTab) {
            CategoryAddonTab.INSTALLED -> {
                // Only show Updates Pending / Update All when this category actually has installed addons.
                if (categoryAddons.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (pendingUpdates.isNotEmpty()) {
                            "Updates Pending (${pendingUpdates.size})"
                        } else {
                            "Updates Pending"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = ApertureColors.TextPrimary,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            enabled = !isBulkUpdatingAddons,
                            onClick = {
                                onStatusMessage("Checking for addon updates…")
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
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                                .testTag("addons_check_updates_button"),
                        ) {
                            if (isBulkUpdatingAddons) {
                                ApertureLoadingIndicator(
                                    size = 18.dp,
                                    strokeWidth = 2.dp,
                                    color = ApertureColors.AccentWhite,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Check updates",
                                    tint = ApertureColors.TextSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Surface(
                            enabled = !isBulkUpdatingAddons,
                            onClick = {
                                onStatusMessage(
                                    if (pendingUpdates.isNotEmpty()) "Updating addons…" else "Checking and applying updates…",
                                )
                                onUpdateAll { res ->
                                    res.onSuccess { count ->
                                        onStatusMessage(
                                            if (count > 0) "Updated $count addon(s)" else "All addons are up to date",
                                        )
                                    }.onFailure {
                                        onStatusMessage(it.message ?: "Update failed.")
                                    }
                                }
                            },
                            shape = RoundedCornerShape(50),
                            color = if (isBulkUpdatingAddons) {
                                ApertureColors.AccentWhite.copy(alpha = 0.72f)
                            } else {
                                ApertureColors.AccentWhite
                            },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .apertureFocusRing(shape = RoundedCornerShape(50), borderWidth = 2.dp)
                                .testTag("addons_update_all_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (isBulkUpdatingAddons) {
                                    ApertureLoadingIndicator(
                                        size = 15.dp,
                                        strokeWidth = 2.dp,
                                        color = ApertureColors.OnAccent,
                                    )
                                }
                                Text(
                                    text = if (isBulkUpdatingAddons) "Updating…" else "Update All",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ApertureColors.OnAccent,
                                )
                            }
                        }
                    }
                }
                }

                if (filteredInstalled.isEmpty()) {
                    val catLabel = categoryTabLabel(category)
                    EmptyAddonStateCard(
                        title = "No $catLabel addons installed",
                        subtitle = "Install an addon from a URL, pasted JSON, or local file to get started.",
                        primaryLabel = "Add Addon",
                        onPrimaryAction = onOpenAddAddon,
                        secondaryLabel = "Download",
                        onSecondaryAction = { onSelectTab(CategoryAddonTab.DOWNLOAD) },
                    )
                } else {
                    DraggableInstalledAddonsList(
                        addons = filteredInstalled,
                        updatingAddonIds = updatingAddonIds,
                        showRepoCreatorBadge = showRepoCreatorBadge,
                        getNativeExtensionInfo = getNativeExtensionInfo,
                        onReorder = { reorderedIds ->
                            val fullIds = allAddons.map { it.manifest.id }.toMutableList()
                            val subsetPositions = fullIds.indices.filter { fullIds[it] in reorderedIds }
                            subsetPositions.forEachIndexed { i, pos ->
                                fullIds[pos] = reorderedIds[i]
                            }
                            onReorderAddons(fullIds)
                        },
                        onToggle = onToggle,
                        onUpdate = { addon ->
                            val name = AddonHubConfig.displayNameFor(addon.manifest)
                            onStatusMessage("Updating $name…")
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
                        onStatusMessage = onStatusMessage,
                    )
                }
            }

            CategoryAddonTab.DOWNLOAD -> {
                if (filteredAvailable.isEmpty()) {
                    val catLabel = categoryTabLabel(category)
                    EmptyAddonStateCard(
                        title = if (availableFromRepos.isEmpty()) {
                            "No downloadable $catLabel addons"
                        } else {
                            "No matching $catLabel addons"
                        },
                        subtitle = "Add an addon directly using a manifest URL, pasted JSON, or local file.",
                        primaryLabel = "Add Addon",
                        onPrimaryAction = onOpenAddAddon,
                        secondaryLabel = "Import File",
                        onSecondaryAction = {
                            runCatching { fileLauncher.launch(arrayOf("*/*")) }
                                .onFailure { onOpenAddAddon() }
                        },
                    )
                } else {
                    val groupedByLanguage = remember(filteredAvailable) {
                        filteredAvailable
                            .groupBy { item ->
                                displayLanguageHeading(item.provider.languages.firstOrNull().orEmpty())
                            }
                            .toSortedMap()
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        groupedByLanguage.forEach { (languageHeading, items) ->
                            Text(
                                text = languageHeading,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = ApertureColors.TextPrimary,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items.forEach { item ->
                                    val installKey = "${item.repo.id}:${item.provider.id}"
                                    AvailableProviderRowCard(
                                        item = item,
                                        showRepoCreatorBadge = showRepoCreatorBadge,
                                        isInstalling = installingProviderKey == installKey,
                                        onInstall = {
                                            val candidateManifest = item.repo.manifest?.copy(providers = listOf(item.provider))
                                                ?: AddonManifest(
                                                    id = item.provider.id,
                                                    name = item.provider.name,
                                                    baseUrl = item.repo.url.ifBlank { "https://addons.aperture.local" },
                                                    providers = listOf(item.provider),
                                                    contentType = item.provider.contentType,
                                                    capabilities = item.provider.capabilities,
                                                )
                                            val compat = AddonCapabilityValidator.validateInstallForCategory(
                                                manifest = candidateManifest,
                                                targetCategory = category,
                                            )
                                            if (compat.isFailure) {
                                                onStatusMessage(compat.exceptionOrNull()?.message ?: "Incompatible contentType.")
                                                return@AvailableProviderRowCard
                                            }
                                            installingProviderKey = installKey
                                            val chosenLang = item.provider.languages.firstOrNull().orEmpty()
                                            onInstallSelectedProviders(
                                                item.repo.id,
                                                setOf(item.provider.id),
                                                chosenLang,
                                            ) { res ->
                                                installingProviderKey = null
                                                res.onSuccess {
                                                    onStatusMessage("Installed ${item.provider.name}")
                                                }.onFailure { err ->
                                                    onStatusMessage(err.message ?: "Install failed.")
                                                }
                                            }
                                        },
                                        onStatusMessage = onStatusMessage,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExtensionTestingWorkspaceContent(
    category: AddonContentCategory,
    addons: List<InstalledAddon>,
    testResults: Map<String, AddonTestResult>,
    testingAddonIds: Set<String>,
    onRunTests: (List<String>, AddonTestMode, String) -> Unit,
) {
    val categoryAddons = remember(addons, category) {
        addons.filter { category in it.manifest.supportedCategories() }
    }
    var selectedMode by remember { mutableStateOf(AddonTestMode.BASIC) }
    var testQuery by remember(category) {
        mutableStateOf(
            when (category) {
                AddonContentCategory.MOVIES_TV -> "Inception"
                AddonContentCategory.ANIME -> "Chainsaw Man"
                AddonContentCategory.MANGA -> "Chainsaw Man"
                AddonContentCategory.NOVELS -> "Solo Leveling"
                AddonContentCategory.SPORTS -> "Live"
                AddonContentCategory.LIVE -> "Live"
            },
        )
    }
    var selectedAddonIds by remember(category, categoryAddons) {
        mutableStateOf(categoryAddons.map { it.manifest.id }.toSet())
    }

    val allSelected = categoryAddons.isNotEmpty() && selectedAddonIds.size == categoryAddons.size
    val isTesting = testingAddonIds.any { id -> categoryAddons.any { it.manifest.id == id } }
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val scheme = MaterialTheme.colorScheme

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Test Type",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (isExpressive) scheme.onSurface else ApertureColors.TextPrimary,
        )

        // Ping | Basic | Full Segmented Bar
        if (isExpressive) {
            val modes = AddonTestMode.entries
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                modes.forEachIndexed { index, mode ->
                    val selected = selectedMode == mode
                    val icon = when (mode) {
                        AddonTestMode.PING -> Icons.Rounded.Speed
                        AddonTestMode.BASIC -> Icons.Rounded.Tune
                        AddonTestMode.FULL -> Icons.Rounded.FactCheck
                    }
                    val startRadius by animateDpAsState(
                        targetValue = if (selected || index == 0) 24.dp else 8.dp,
                        animationSpec = ApertureMotion.spatialExpressiveBounce(),
                        label = "m3e_test_mode_start_$index",
                    )
                    val endRadius by animateDpAsState(
                        targetValue = if (selected || index == modes.lastIndex) 24.dp else 8.dp,
                        animationSpec = ApertureMotion.spatialExpressiveBounce(),
                        label = "m3e_test_mode_end_$index",
                    )
                    val segShape = RoundedCornerShape(
                        topStart = startRadius,
                        bottomStart = startRadius,
                        topEnd = endRadius,
                        bottomEnd = endRadius,
                    )
                    val bgColor by animateColorAsState(
                        targetValue = if (selected) scheme.primary else scheme.surfaceContainerHigh,
                        animationSpec = ApertureMotion.effectsDefault(),
                        label = "m3e_test_mode_bg_$index",
                    )
                    val fgColor by animateColorAsState(
                        targetValue = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
                        animationSpec = ApertureMotion.effectsDefault(),
                        label = "m3e_test_mode_fg_$index",
                    )
                    Surface(
                        shape = segShape,
                        color = bgColor,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(segShape)
                            .apertureFocusRing(shape = segShape)
                            .clickable { selectedMode = mode }
                            .testTag("test_mode_${mode.key}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = mode.label,
                                tint = fgColor,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = fgColor,
                            )
                        }
                    }
                }
            }
        } else {
            GlassPanel(shape = RoundedCornerShape(16.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AddonTestMode.entries.forEach { mode ->
                        val selected = selectedMode == mode
                        val icon = when (mode) {
                            AddonTestMode.PING -> Icons.Rounded.Speed
                            AddonTestMode.BASIC -> Icons.Rounded.Tune
                            AddonTestMode.FULL -> Icons.Rounded.FactCheck
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) ApertureColors.AccentWhite else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .apertureFocusRing(shape = RoundedCornerShape(12.dp))
                                .clickable { selectedMode = mode }
                                .testTag("test_mode_${mode.key}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = mode.label,
                                    tint = if (selected) ApertureColors.OnAccent else ApertureColors.TextSecondary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) ApertureColors.OnAccent else ApertureColors.TextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Query Field
        val testKeyboard = LocalSoftwareKeyboardController.current
        val isTvTest = LocalIsTv.current
        var isTestQueryEditing by remember { mutableStateOf(false) }
        val testQueryFocusRequester = remember { FocusRequester() }
        val testFocusManager = LocalFocusManager.current
        LaunchedEffect(isTestQueryEditing) {
            if (isTvTest && isTestQueryEditing) {
                yield()
                runCatching { testQueryFocusRequester.requestFocus() }
                testKeyboard?.show()
            }
        }
        if (isTvTest && !isTestQueryEditing) {
            Surface(
                onClick = { isTestQueryEditing = true },
                shape = if (isExpressive) CircleShape else RoundedCornerShape(24.dp),
                color = if (isExpressive) scheme.surfaceContainerHigh else ApertureColors.Charcoal,
                border = if (isExpressive) null else BorderStroke(0.75.dp, ApertureColors.GlassBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
                    .apertureFocusRing(shape = if (isExpressive) CircleShape else RoundedCornerShape(24.dp), borderWidth = 2.dp)
                    .testTag("test_query_input"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = ApertureColors.TextTertiary)
                    Text(
                        text = testQuery.ifBlank { "Enter test search title... (Press OK)" },
                        color = if (testQuery.isBlank()) ApertureColors.TextTertiary else ApertureColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else OutlinedTextField(
            value = testQuery,
            onValueChange = { testQuery = it },
            placeholder = { Text("Enter test search title...", color = ApertureColors.TextTertiary) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = ApertureColors.TextTertiary) },
            trailingIcon = {
                if (testQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { testQuery = "" },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear query", tint = ApertureColors.TextSecondary)
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    testKeyboard?.hide()
                    if (isTvTest) isTestQueryEditing = false
                    testFocusManager.moveFocus(FocusDirection.Down)
                },
            ),
            shape = if (isExpressive) CircleShape else RoundedCornerShape(24.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = if (isExpressive) Color.Transparent else ApertureColors.AccentWhite.copy(alpha = 0.7f),
                unfocusedBorderColor = if (isExpressive) Color.Transparent else ApertureColors.GlassBorder,
                focusedContainerColor = if (isExpressive) scheme.surfaceContainerHighest else ApertureColors.Charcoal,
                unfocusedContainerColor = if (isExpressive) scheme.surfaceContainerHigh else ApertureColors.Charcoal,
                focusedTextColor = if (isExpressive) scheme.onSurface else ApertureColors.TextPrimary,
                unfocusedTextColor = if (isExpressive) scheme.onSurface else ApertureColors.TextPrimary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(testQueryFocusRequester)
                .onFocusChanged { focusState ->
                    if (isTvTest && isTestQueryEditing && !focusState.isFocused && !focusState.hasFocus) {
                        isTestQueryEditing = false
                    }
                }
                .tvDpadVerticalFocusExit()
                .apertureFocusRing(shape = if (isExpressive) CircleShape else RoundedCornerShape(24.dp), borderWidth = 2.dp)
                .testTag("test_query_input"),
        )

        // Select Extensions + Select All
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Select Addons",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (isExpressive) scheme.onSurface else ApertureColors.TextPrimary,
            )
            Surface(
                onClick = {
                    selectedAddonIds = if (allSelected) emptySet() else categoryAddons.map { it.manifest.id }.toSet()
                },
                shape = CircleShape,
                color = if (isExpressive) scheme.secondaryContainer else ApertureColors.CharcoalElevated,
                border = if (isExpressive) null else BorderStroke(0.6.dp, ApertureColors.GlassBorderSubtle),
                modifier = Modifier
                    .defaultMinSize(minHeight = 40.dp)
                    .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                    .testTag("test_select_all_button"),
            ) {
                Text(
                    text = if (allSelected) "Clear all" else "Select all",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isExpressive) scheme.onSecondaryContainer else ApertureColors.TextPrimary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                )
            }
        }

        if (categoryAddons.isEmpty()) {
            if (isExpressive) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = scheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No ${category.shortLabel} addons installed to test.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp),
                    )
                }
            } else {
                GlassPanel(shape = RoundedCornerShape(18.dp)) {
                    Text(
                        text = "No ${category.shortLabel} addons installed to test.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ApertureColors.TextSecondary,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                categoryAddons.forEach { addon ->
                    val id = addon.manifest.id
                    val name = AddonHubConfig.displayNameFor(addon.manifest)
                    val checked = id in selectedAddonIds
                    val result = testResults[id]
                    val running = id in testingAddonIds
                    val langBadge = addon.preferredLanguage.ifBlank {
                        addon.manifest.supportedLanguages().firstOrNull().orEmpty()
                    }.ifBlank { "ALL" }.uppercase()

                    GlassPanel(
                        shape = RoundedCornerShape(18.dp),
                        borderColor = when {
                            result?.isSuccess == true -> Color(0xFF4ADE80).copy(alpha = 0.45f)
                            result?.isSuccess == false -> ApertureColors.ErrorRed.copy(alpha = 0.45f)
                            checked -> ApertureColors.GlassBorder
                            else -> ApertureColors.GlassBorderSubtle
                        },
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedAddonIds = if (checked) selectedAddonIds - id else selectedAddonIds + id
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AddonAvatarWithEcosystemBadge(
                                    manifest = addon.manifest,
                                    displayName = name,
                                    size = 38.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ApertureColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = langBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ApertureColors.TextTertiary,
                                    )
                                }
                                if (running) {
                                    ApertureLoadingIndicator(
                                        size = 24.dp,
                                        strokeWidth = 2.dp,
                                        color = ApertureColors.AccentWhite,
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(if (checked) ApertureColors.AccentWhite else Color.Transparent)
                                            .border(
                                                width = 1.5.dp,
                                                color = if (checked) ApertureColors.AccentWhite else ApertureColors.TextTertiary,
                                                shape = CircleShape,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (checked) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Selected",
                                                tint = ApertureColors.OnAccent,
                                                modifier = Modifier.size(15.dp),
                                            )
                                        }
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
                                        modifier = Modifier.size(15.dp),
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
                                            MetadataBadgePill(text = cap)
                                        }
                                        MetadataBadgePill(
                                            text = "${result.enabledProviders}/${result.totalProviders} providers",
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Start Test Pill CTA
        GlassPanel(shape = RoundedCornerShape(26.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Science,
                    contentDescription = null,
                    tint = ApertureColors.TextSecondary,
                    modifier = Modifier.size(20.dp),
                )
                Button(
                    enabled = selectedAddonIds.isNotEmpty() && !isTesting,
                    onClick = {
                        onRunTests(
                            selectedAddonIds.toList(),
                            selectedMode,
                            testQuery.trim().ifBlank { "Chainsaw Man" },
                        )
                    },
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ApertureColors.AccentWhite,
                        contentColor = ApertureColors.OnAccent,
                        disabledContainerColor = ApertureColors.CharcoalElevated,
                        disabledContentColor = ApertureColors.TextTertiary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 50.dp)
                        .testTag("start_extension_test_button"),
                ) {
                    if (isTesting) {
                        ApertureLoadingIndicator(
                            size = 20.dp,
                            strokeWidth = 2.dp,
                            color = ApertureColors.OnAccent,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Testing...", fontWeight = FontWeight.SemiBold)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Start Test", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DraggableInstalledAddonsList(
    addons: List<InstalledAddon>,
    updatingAddonIds: Set<String>,
    showRepoCreatorBadge: Boolean,
    getNativeExtensionInfo: (String) -> InstalledNativeExtension? = { null },
    onReorder: (List<String>) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onUpdate: (InstalledAddon) -> Unit,
    onDelete: (InstalledAddon) -> Unit,
    onSettings: (InstalledAddon) -> Unit,
    onStatusMessage: (String) -> Unit,
) {
    val density = LocalDensity.current
    val itemHeightPx = with(density) { 104.dp.toPx() }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var localOrder by remember(addons) { mutableStateOf(addons) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        localOrder.forEachIndexed { index, addon ->
            val id = addon.manifest.id
            val isDragging = draggingId == id
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (isDragging) 1f else 0f)
                    .offset { IntOffset(0, if (isDragging) dragOffsetY.roundToInt() else 0) },
            ) {
                InstalledAddonRowCard(
                    addon = addon,
                    nativeExtensionInfo = getNativeExtensionInfo(id),
                    isUpdating = id in updatingAddonIds,
                    showRepoCreatorBadge = showRepoCreatorBadge,
                    onToggle = { onToggle(id, it) },
                    onUpdate = { onUpdate(addon) },
                    onDelete = { onDelete(addon) },
                    onSettings = { onSettings(addon) },
                    onStatusMessage = onStatusMessage,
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

            if (index == 0 && localOrder.size > 1) {
                Text(
                    text = "Hold and drag any item to reorder",
                    style = MaterialTheme.typography.labelSmall,
                    color = ApertureColors.TextTertiary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InstalledAddonRowCard(
    addon: InstalledAddon,
    nativeExtensionInfo: InstalledNativeExtension? = null,
    isUpdating: Boolean,
    showRepoCreatorBadge: Boolean,
    onToggle: (Boolean) -> Unit,
    onUpdate: () -> Unit,
    onDelete: () -> Unit,
    onSettings: () -> Unit,
    onStatusMessage: (String) -> Unit,
    dragHandleModifier: Modifier,
) {
    val clipboard = LocalClipboardManager.current
    val manifest = addon.manifest
    val displayName = AddonHubConfig.displayNameFor(manifest)
    val primaryLang = remember(manifest, addon.preferredLanguage) {
        addon.preferredLanguage.ifBlank {
            manifest.supportedLanguages().firstOrNull().orEmpty()
        }
    }
    val hasPendingUpdate = addon.availableUpdateVersion.isNotBlank()
    val canUpdateRemotely = addon.sourceUrl.isNotBlank() || addon.repositoryId.isNotBlank()
    val repoUrlToCopy = addon.sourceUrl.ifBlank { manifest.websiteUrl.ifBlank { manifest.baseUrl } }

    GlassPanel(
        shape = RoundedCornerShape(18.dp),
        borderColor = if (hasPendingUpdate) ApertureColors.AccentWhite.copy(alpha = 0.45f) else ApertureColors.GlassBorderSubtle,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("addon_item_${manifest.id}"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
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
                    modifier = dragHandleModifier
                        .defaultMinSize(minWidth = 28.dp, minHeight = 40.dp)
                        .size(20.dp),
                )

                AddonAvatarWithEcosystemBadge(
                    manifest = manifest,
                    displayName = displayName,
                    size = 44.dp,
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (addon.isEnabled) ApertureColors.TextPrimary else ApertureColors.TextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        MetadataBadgePill(
                            text = manifest.resolvedContentType().uppercase(),
                            highlighted = true,
                        )
                        MetadataBadgePill(
                            text = languageChipText(primaryLang),
                        )
                        MetadataBadgePill(
                            text = "V${manifest.version}",
                        )
                        if (nativeExtensionInfo != null) {
                            MetadataBadgePill(
                                text = "CS3",
                            )
                            MetadataBadgePill(
                                text = nativeExtensionInfo.trustLevel.badgeText,
                                isWarning = nativeExtensionInfo.securityReport.isBlocked,
                            )
                        }
                        if (hasPendingUpdate) {
                            MetadataBadgePill(
                                text = if (isUpdating) "UPDATING…" else "UPDATE → V${addon.availableUpdateVersion}",
                                highlighted = true,
                            )
                        } else if (isUpdating) {
                            MetadataBadgePill(
                                text = "UPDATING…",
                                highlighted = true,
                            )
                        }
                        if (showRepoCreatorBadge && manifest.maintainer.isNotBlank()) {
                            MetadataBadgePill(
                                text = "@${manifest.maintainer.removePrefix("@")}",
                                onClick = {
                                    if (repoUrlToCopy.isNotBlank()) {
                                        clipboard.setText(AnnotatedString(repoUrlToCopy))
                                        onStatusMessage("Copied repository URL")
                                    }
                                },
                            )
                        }
                        if (manifest.isNsfw) {
                            MetadataBadgePill(
                                text = "18+",
                                isWarning = true,
                            )
                        }
                    }
                }

                ApertureSwitch(
                    checked = addon.isEnabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier
                        .apertureFocusRing(shape = RoundedCornerShape(50), borderWidth = 2.dp)
                        .testTag("addon_toggle_${manifest.id}"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ApertureColors.OnAccent,
                        checkedTrackColor = ApertureColors.AccentWhite,
                    ),
                )
            }

            // Compact square/pill action icons row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val activeCount = manifest.resolvedProviders.count { it.isEnabled }
                val totalCount = manifest.resolvedProviders.size
                Text(
                    text = if (totalCount > 1) {
                        "${manifest.resolvedEcosystem.displayName} • $activeCount/$totalCount providers"
                    } else {
                        manifest.resolvedEcosystem.displayName
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = ApertureColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (canUpdateRemotely) {
                        CompactSquareActionIcon(
                            icon = if (hasPendingUpdate) Icons.Rounded.SystemUpdateAlt else Icons.Rounded.Refresh,
                            contentDescription = "Update $displayName",
                            tint = if (hasPendingUpdate) ApertureColors.AccentWhite else ApertureColors.TextSecondary,
                            containerColor = if (hasPendingUpdate) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.08f),
                            enabled = !isUpdating,
                            isLoading = isUpdating,
                            onClick = onUpdate,
                            testTag = "addon_refresh_${manifest.id}",
                        )
                    }
                    CompactSquareActionIcon(
                        icon = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete $displayName",
                        tint = ApertureColors.ErrorRed,
                        containerColor = ApertureColors.ErrorRed.copy(alpha = 0.14f),
                        onClick = onDelete,
                        testTag = "addon_remove_${manifest.id}",
                    )
                    CompactSquareActionIcon(
                        icon = Icons.Rounded.Settings,
                        contentDescription = "Settings for $displayName",
                        tint = ApertureColors.TextPrimary,
                        containerColor = Color.White.copy(alpha = 0.08f),
                        onClick = onSettings,
                        testTag = "addon_settings_${manifest.id}",
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AvailableProviderRowCard(
    item: AvailableRepoProvider,
    showRepoCreatorBadge: Boolean,
    isInstalling: Boolean,
    onInstall: () -> Unit,
    onStatusMessage: (String) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val provider = item.provider
    val ecosystem = item.repo.resolvedEcosystem
    val primaryLang = provider.languages.firstOrNull().orEmpty()
    val versionMatch = remember(provider.description) {
        Regex("""v?\d+(?:\.\d+)+""", RegexOption.IGNORE_CASE).find(provider.description)?.value.orEmpty()
    }
    val maintainer = provider.maintainer.ifBlank { item.repo.manifest?.maintainer.orEmpty() }

    GlassPanel(shape = RoundedCornerShape(18.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(modifier = Modifier.size(44.dp)) {
                ProviderEntryLogo(
                    provider = provider,
                    ecosystem = ecosystem,
                    modifier = Modifier.fillMaxSize(),
                )
                EcosystemBadgeDot(
                    ecosystem = ecosystem,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 3.dp, y = 3.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = provider.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = ApertureColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MetadataBadgePill(
                        text = provider.resolvedContentType(item.repo.manifest).uppercase(),
                        highlighted = true,
                    )
                    MetadataBadgePill(
                        text = languageChipText(primaryLang),
                    )
                    val formatBadge = provider.displayFormatBadge(ecosystem)
                    if (versionMatch.isNotBlank()) {
                        MetadataBadgePill(text = versionMatch.uppercase())
                    } else if (formatBadge.isNotBlank()) {
                        MetadataBadgePill(text = formatBadge)
                    }
                    if (showRepoCreatorBadge && maintainer.isNotBlank()) {
                        MetadataBadgePill(
                            text = "@${maintainer.removePrefix("@")}",
                            onClick = {
                                if (item.repo.url.isNotBlank()) {
                                    clipboard.setText(AnnotatedString(item.repo.url))
                                    onStatusMessage("Copied repository URL")
                                }
                            },
                        )
                    }
                    if (provider.isNsfw) {
                        MetadataBadgePill(text = "18+", isWarning = true)
                    }
                }
            }

            IconButton(
                enabled = !isInstalling,
                onClick = onInstall,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("install_provider_${provider.id}"),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(ApertureColors.AccentWhite),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isInstalling) {
                        ApertureLoadingIndicator(
                            size = 20.dp,
                            strokeWidth = 2.dp,
                            color = ApertureColors.OnAccent,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Install ${provider.name}",
                            tint = ApertureColors.OnAccent,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactSquareActionIcon(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    containerColor: Color,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    onClick: () -> Unit,
    testTag: String,
) {
    IconButton(
        enabled = enabled,
        onClick = onClick,
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .apertureFocusRing(shape = RoundedCornerShape(10.dp))
            .testTag(testTag),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(containerColor)
                .border(0.5.dp, ApertureColors.GlassBorderSubtle, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (isLoading) {
                ApertureLoadingIndicator(
                    size = 16.dp,
                    strokeWidth = 2.dp,
                    color = ApertureColors.AccentWhite,
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = tint,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

@Composable
private fun MetadataBadgePill(
    text: String,
    highlighted: Boolean = false,
    isWarning: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val bgColor = when {
        isWarning -> ApertureColors.ErrorRed.copy(alpha = 0.22f)
        highlighted -> ApertureColors.AccentWhite
        else -> Color.White.copy(alpha = 0.12f)
    }
    val textColor = when {
        isWarning -> ApertureColors.ErrorRed
        highlighted -> ApertureColors.OnAccent
        else -> ApertureColors.TextPrimary
    }
    val shape = RoundedCornerShape(6.dp)
    val mod = if (onClick != null) {
        Modifier
            .clip(shape)
            .clickable(onClick = onClick)
    } else {
        Modifier
    }
    Surface(
        shape = shape,
        color = bgColor,
        modifier = mod,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            fontWeight = FontWeight.Bold,
            color = textColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun EmptyAddonStateCard(
    title: String,
    subtitle: String,
    primaryLabel: String,
    onPrimaryAction: () -> Unit,
    secondaryLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
) {
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    if (isExpressive) {
        val scheme = MaterialTheme.colorScheme
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = scheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = scheme.primaryContainer,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Extension,
                                contentDescription = null,
                                tint = scheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onPrimaryAction,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = scheme.primary,
                            contentColor = scheme.onPrimary,
                        ),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 46.dp)
                            .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp),
                    ) {
                        Text(primaryLabel, fontWeight = FontWeight.SemiBold)
                    }
                    if (secondaryLabel != null && onSecondaryAction != null) {
                        Button(
                            onClick = onSecondaryAction,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = scheme.secondaryContainer,
                                contentColor = scheme.onSecondaryContainer,
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 46.dp)
                                .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp),
                        ) {
                            Text(secondaryLabel, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        return
    }
    GlassPanel(shape = RoundedCornerShape(18.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Extension,
                    contentDescription = null,
                    tint = ApertureColors.AccentWhite,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = ApertureColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = ApertureColors.TextTertiary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onPrimaryAction,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ApertureColors.AccentWhite,
                        contentColor = ApertureColors.OnAccent,
                    ),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(12.dp), borderWidth = 2.dp),
                ) {
                    Text(primaryLabel, fontWeight = FontWeight.SemiBold)
                }
                if (secondaryLabel != null && onSecondaryAction != null) {
                    OutlinedButton(
                        onClick = onSecondaryAction,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.75.dp, ApertureColors.GlassBorder),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .apertureFocusRing(shape = RoundedCornerShape(12.dp), borderWidth = 2.dp),
                    ) {
                        Text(secondaryLabel, color = ApertureColors.TextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun AddonAvatarWithEcosystemBadge(
    manifest: AddonManifest,
    displayName: String,
    size: Dp,
) {
    val ecosystem = manifest.resolvedEcosystem
    Box(modifier = Modifier.size(size)) {
        AddonBrandAvatar(
            manifest = manifest,
            displayName = displayName,
            accent = ecosystemAccentColor(ecosystem),
            size = size,
        )
        EcosystemBadgeDot(
            ecosystem = ecosystem,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 3.dp, y = 3.dp),
        )
    }
}

@Composable
private fun EcosystemBadgeDot(
    ecosystem: AddonEcosystem,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(ApertureColors.PureBlack)
            .border(1.dp, ApertureColors.CharcoalElevated, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(id = ecosystemLogoRes(ecosystem)),
            contentDescription = ecosystem.displayName,
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape),
        )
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
        .border(0.75.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(11.dp))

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
            Box(modifier = boxMod) {
                Image(
                    painter = painterResource(id = ecosystemLogoRes(manifest.resolvedEcosystem)),
                    contentDescription = manifest.resolvedEcosystem.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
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
    AddonContentCategory.SPORTS -> Icons.Rounded.SportsSoccer
    AddonContentCategory.LIVE -> Icons.Rounded.LiveTv
}

private fun languageChipText(rawCode: String): String {
    val clean = rawCode.trim().lowercase(Locale.ROOT)
    return when (clean) {
        "", "all", "multi" -> "ALL"
        "en", "eng", "english" -> "ENGLISH"
        "de", "deu", "ger", "deutsch" -> "DEUTSCH"
        "es", "spa", "spanish" -> "ESPAÑOL"
        "fr", "fra", "french" -> "FRANÇAIS"
        "ja", "jp", "jpn", "japanese" -> "日本語"
        "hi", "hin", "hindi" -> "हिन्दी"
        "pt", "pt-br", "por", "portuguese" -> "PORTUGUÊS"
        "id", "ind", "indonesian" -> "INDONESIA"
        "ar", "ara", "arabic" -> "ARABIC"
        "it", "ita", "italian" -> "ITALIANO"
        else -> clean.uppercase(Locale.ROOT)
    }
}

private fun displayLanguageHeading(rawCode: String): String {
    val clean = rawCode.trim().lowercase(Locale.ROOT)
    if (clean.isEmpty() || clean == "all" || clean == "multi") return "All Languages"
    val locale = Locale.forLanguageTag(clean)
    val name = locale.getDisplayLanguage(Locale.ENGLISH)
    return if (name.isNotBlank() && !name.equals(clean, ignoreCase = true)) {
        name.replaceFirstChar { it.uppercase() }
    } else {
        clean.uppercase(Locale.ROOT)
    }
}

@Composable
internal fun ecosystemAccentColor(ecosystem: AddonEcosystem): Color = when (ecosystem) {
    AddonEcosystem.STREMIO -> Color(0xFFD4D4D8)
    AddonEcosystem.NUVIO -> Color(0xFF93C5FD)
    AddonEcosystem.CLOUDSTREAM -> Color(0xFFBFDBFE)
    AddonEcosystem.ZANGETSU -> Color(0xFFFCA5A5)
    AddonEcosystem.APERTURE -> Color(0xFF4ADE80)
    AddonEcosystem.OTHERS -> Color(0xFFA1A1AA)
}

internal fun ecosystemCreatorLabel(ecosystem: AddonEcosystem): String? = when (ecosystem) {
    AddonEcosystem.CLOUDSTREAM -> "by recloudstream"
    AddonEcosystem.ZANGETSU -> "by Spyou"
    AddonEcosystem.APERTURE -> "by @ayush9942"
    else -> null
}
