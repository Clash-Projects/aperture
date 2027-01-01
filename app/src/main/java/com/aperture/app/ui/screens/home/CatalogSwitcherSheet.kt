package com.aperture.app.ui.screens.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aperture.app.R
import com.aperture.app.data.addon.AddonContentCategory
import com.aperture.app.data.addon.AddonEcosystem
import com.aperture.app.data.addon.AddonHubConfig
import com.aperture.app.data.addon.AddonProviderEntry
import com.aperture.app.data.addon.InstalledAddon
import com.aperture.app.data.addon.primaryCategory
import com.aperture.app.data.addon.supportedCategories
import com.aperture.app.ui.components.ApertureChip
import com.aperture.app.ui.components.ApertureSwitch
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.LocalSubtleBlur
import com.aperture.app.ui.components.LocalUiStyle
import com.aperture.app.ui.components.LocalUseGlassUi
import com.aperture.app.ui.components.PillButton
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.components.aperturePressScale
import com.aperture.app.ui.components.tvDpadVerticalFocusExit
import com.aperture.app.domain.model.ApertureUiStyle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.yield
import com.aperture.app.ui.screens.settings.ecosystemAccentColor
import com.aperture.app.ui.theme.ApertureColors
import com.aperture.app.ui.theme.ApertureMotion

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CatalogSwitcherSheet(
    installedAddons: List<InstalledAddon>,
    activeHomeAddonId: String,
    homeCatalogMode: String,
    installError: String?,
    onSelectCatalogMode: (String) -> Unit,
    onSelectAddon: (String) -> Unit,
    onToggleAddon: (String, Boolean) -> Unit,
    onToggleProvider: (String, String, Boolean) -> Unit,
    onToggleAllProviders: (String, Boolean) -> Unit,
    onAddAddonClick: () -> Unit,
    onUploadAddonFile: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCategorySettings: (AddonContentCategory) -> Unit = { onOpenSettings() },
    onDismiss: () -> Unit,
    hazeState: HazeState? = null,
    visible: Boolean = true,
) {
    val activeCategory = remember(homeCatalogMode, activeHomeAddonId, installedAddons) {
        when (homeCatalogMode) {
            AddonHubConfig.ANILIST_ANIME_CATALOG_ID -> AddonContentCategory.ANIME
            AddonHubConfig.ANILIST_MANGA_CATALOG_ID -> AddonContentCategory.MANGA
            AddonHubConfig.MDBLIST_MOVIES_TV_CATALOG_ID -> AddonContentCategory.MOVIES_TV
            AddonHubConfig.TRAKT_MOVIES_TV_CATALOG_ID -> AddonContentCategory.MOVIES_TV
            AddonHubConfig.SIMKL_MOVIES_TV_CATALOG_ID -> AddonContentCategory.MOVIES_TV
            else -> installedAddons.firstOrNull { it.manifest.id == activeHomeAddonId }
                ?.manifest
                ?.supportedCategories()
                ?.firstOrNull()
                ?: AddonContentCategory.MOVIES_TV
        }
    }
    var selectedCategory by remember(activeCategory) { mutableStateOf(activeCategory) }
    var expandedAddonIds by remember(activeHomeAddonId) { mutableStateOf(emptySet<String>()) }
    var providerSearchQuery by remember { mutableStateOf("") }

    val addonsByCategory = remember(installedAddons) {
        AddonContentCategory.entries.associateWith { cat ->
            installedAddons.filter { it.manifest.primaryCategory() == cat }
        }
    }
    val activeSubtitle = remember(homeCatalogMode, activeHomeAddonId, installedAddons) {
        when (homeCatalogMode) {
            AddonHubConfig.ANILIST_ANIME_CATALOG_ID -> "Active · AniList Anime"
            AddonHubConfig.ANILIST_MANGA_CATALOG_ID -> "Active · AniList Manga"
            AddonHubConfig.MDBLIST_MOVIES_TV_CATALOG_ID -> "Active · MDBList Movies & TV"
            AddonHubConfig.TRAKT_MOVIES_TV_CATALOG_ID -> "Active · Trakt Movies & TV"
            AddonHubConfig.SIMKL_MOVIES_TV_CATALOG_ID -> "Active · SIMKL Movies, TV & Anime"
            else -> installedAddons.firstOrNull { it.manifest.id == activeHomeAddonId }
                ?.let { "Active · ${AddonHubConfig.displayNameFor(it.manifest)}" }
                ?: "Pick a catalog or connected addon"
        }
    }

    val isTvSheet = LocalIsTv.current
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val sheetContent: @Composable ColumnScope.() -> Unit = {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 22.dp, end = 12.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Browse source",
                        style = MaterialTheme.typography.headlineSmall,
                        color = ApertureColors.TextPrimary,
                    )
                    Text(
                        text = activeSubtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = ApertureColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = { onOpenCategorySettings(selectedCategory) },
                    modifier = Modifier
                        .size(48.dp)
                        .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                        .testTag("addon_switcher_manage_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Manage ${selectedCategory.shortLabel} addons",
                        tint = ApertureColors.TextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            // Category pills
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .then(if (LocalIsTv.current) Modifier.focusGroup() else Modifier)
                    .padding(bottom = 14.dp),
            ) {
                items(AddonContentCategory.entries, key = { "loader_cat_${it.key}" }) { category ->
                    val isSelected = selectedCategory == category
                    val count = addonsByCategory[category]?.size ?: 0
                    val hasActiveInCategory = activeCategory == category
                    CategorySwitcherPill(
                        label = category.shortLabel,
                        icon = iconForCategory(category),
                        selected = isSelected,
                        count = count,
                        showActiveDot = hasActiveInCategory && !isSelected,
                        onClick = {
                            selectedCategory = category
                            providerSearchQuery = ""
                        },
                        modifier = Modifier.testTag("catalog_loader_tab_${category.key}"),
                    )
                }
            }

            // Scrollable category content with smooth crossfade
            AnimatedContent(
                targetState = selectedCategory,
                transitionSpec = {
                    fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(140))
                },
                label = "catalog_switcher_category",
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
            ) { currentCategory ->
                val listForCat = addonsByCategory[currentCategory].orEmpty()
                val totalProviderCount = remember(listForCat) {
                    listForCat.sumOf { it.manifest.resolvedProviders.size }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Built-in Trakt & MDBList Catalogs for Movies & TV
                    if (currentCategory == AddonContentCategory.MOVIES_TV) {
                        val isTraktActive = homeCatalogMode == AddonHubConfig.TRAKT_MOVIES_TV_CATALOG_ID
                        BuiltInCatalogRow(
                            title = "Trakt · Movies & TV",
                            subtitle = if (isTraktActive) {
                                "Active on Home · Watchlist, history, favorites & trending"
                            } else {
                                "Sign in via Settings → Trakt.tv · Streams with your addons"
                            },
                            icon = Icons.Rounded.LiveTv,
                            isActive = isTraktActive,
                            onClick = { onSelectCatalogMode(AddonHubConfig.TRAKT_MOVIES_TV_CATALOG_ID) },
                            modifier = Modifier.testTag("catalog_loader_trakt_movies_tv"),
                        )
                        val isActiveCatalog = homeCatalogMode == AddonHubConfig.MDBLIST_MOVIES_TV_CATALOG_ID
                        BuiltInCatalogRow(
                            title = "MDBList · Movies & TV",
                            subtitle = if (isActiveCatalog) {
                                "Active on Home · Watchlist, custom lists & search"
                            } else {
                                "Sign in via Settings → MDBList · Streams with your addons"
                            },
                            icon = Icons.Rounded.LiveTv,
                            isActive = isActiveCatalog,
                            onClick = { onSelectCatalogMode(AddonHubConfig.MDBLIST_MOVIES_TV_CATALOG_ID) },
                            modifier = Modifier.testTag("catalog_loader_mdblist_movies_tv"),
                        )
                        val isSimklActive = homeCatalogMode == AddonHubConfig.SIMKL_MOVIES_TV_CATALOG_ID
                        BuiltInCatalogRow(
                            title = "SIMKL · Movies, TV & Anime",
                            subtitle = if (isSimklActive) {
                                "Active on Home · Watchlist, watching, history & trending"
                            } else {
                                "Sign in via Settings → SIMKL · Streams with your addons"
                            },
                            icon = Icons.Rounded.LiveTv,
                            isActive = isSimklActive,
                            onClick = { onSelectCatalogMode(AddonHubConfig.SIMKL_MOVIES_TV_CATALOG_ID) },
                            modifier = Modifier.testTag("catalog_loader_simkl_movies_tv"),
                        )
                    }

                    // Built-in AniList Catalog for Anime & Manga
                    if (currentCategory == AddonContentCategory.ANIME || currentCategory == AddonContentCategory.MANGA) {
                        val isAnime = currentCategory == AddonContentCategory.ANIME
                        val catalogId = if (isAnime) {
                            AddonHubConfig.ANILIST_ANIME_CATALOG_ID
                        } else {
                            AddonHubConfig.ANILIST_MANGA_CATALOG_ID
                        }
                        val isActiveCatalog = homeCatalogMode == catalogId
                        BuiltInCatalogRow(
                            title = if (isAnime) "AniList · Anime" else "AniList · Manga",
                            subtitle = when {
                                isActiveCatalog -> "Active on Home · Trending, genres & search"
                                isAnime -> "Built-in discovery · Plays via connected addons"
                                else -> "Built-in manga catalog & chapter details"
                            },
                            icon = if (isAnime) Icons.Rounded.LiveTv else Icons.AutoMirrored.Rounded.MenuBook,
                            isActive = isActiveCatalog,
                            onClick = { onSelectCatalogMode(catalogId) },
                            modifier = Modifier.testTag("catalog_loader_anilist_${currentCategory.key}"),
                        )
                    }

                    if (totalProviderCount > 6) {
                        var isProviderSearchEditing by remember { mutableStateOf(false) }
                        val providerSearchFocusRequester = remember { FocusRequester() }
                        val focusManager = LocalFocusManager.current
                        val keyboard = LocalSoftwareKeyboardController.current
                        LaunchedEffect(isProviderSearchEditing) {
                            if (isTvSheet && isProviderSearchEditing) {
                                yield()
                                runCatching { providerSearchFocusRequester.requestFocus() }
                                keyboard?.show()
                            }
                        }
                        if (isTvSheet && !isProviderSearchEditing) {
                            Surface(
                                onClick = { isProviderSearchEditing = true },
                                shape = RoundedCornerShape(16.dp),
                                color = ApertureColors.SurfaceDark,
                                border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.16f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .apertureFocusRing(shape = RoundedCornerShape(16.dp), borderWidth = 2.dp)
                                    .testTag("catalog_switcher_provider_search_pill"),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = "Filter providers",
                                        tint = ApertureColors.TextTertiary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = providerSearchQuery.ifBlank { "Filter providers... (Press OK)" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (providerSearchQuery.isBlank()) ApertureColors.TextTertiary else ApertureColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = providerSearchQuery,
                                onValueChange = { providerSearchQuery = it },
                                placeholder = {
                                    Text(
                                        "Filter providers...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = ApertureColors.TextTertiary,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = ApertureColors.TextTertiary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = {
                                        keyboard?.hide()
                                        if (isTvSheet) isProviderSearchEditing = false
                                        focusManager.moveFocus(FocusDirection.Down)
                                    },
                                ),
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = ApertureColors.SurfaceDark,
                                    unfocusedContainerColor = ApertureColors.SurfaceDark,
                                    focusedBorderColor = ApertureColors.AccentWhite.copy(alpha = 0.6f),
                                    unfocusedBorderColor = Color.Transparent,
                                    focusedTextColor = ApertureColors.TextPrimary,
                                    unfocusedTextColor = ApertureColors.TextPrimary,
                                    cursorColor = ApertureColors.AccentWhite,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(providerSearchFocusRequester)
                                    .onFocusChanged { focusState ->
                                        if (isTvSheet && isProviderSearchEditing && !focusState.isFocused && !focusState.hasFocus) {
                                            isProviderSearchEditing = false
                                        }
                                    }
                                    .tvDpadVerticalFocusExit()
                                    .apertureFocusRing(shape = RoundedCornerShape(16.dp), borderWidth = 2.dp),
                            )
                        }
                    }

                    if (listForCat.isEmpty()) {
                        EmptyCategoryCard(category = currentCategory)
                    } else {
                        Text(
                            text = "${currentCategory.label} (${listForCat.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = ApertureColors.TextTertiary,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                        )

                        listForCat.forEach { addon ->
                            val manifest = addon.manifest
                            val isRunning = homeCatalogMode.isBlank() &&
                                addon.isEnabled &&
                                manifest.id == activeHomeAddonId
                            val isExpanded = manifest.id in expandedAddonIds
                            AddonSwitcherCard(
                                addon = addon,
                                isRunning = isRunning,
                                isExpanded = isExpanded,
                                providerSearchQuery = providerSearchQuery,
                                onSelect = { onSelectAddon(manifest.id) },
                                onToggleAddon = { enabled -> onToggleAddon(manifest.id, enabled) },
                                onToggleExpand = {
                                    expandedAddonIds = if (isExpanded) {
                                        expandedAddonIds - manifest.id
                                    } else {
                                        expandedAddonIds + manifest.id
                                    }
                                },
                                onToggleProvider = { providerId, enabled ->
                                    onToggleProvider(manifest.id, providerId, enabled)
                                },
                                onToggleAllProviders = { enabled ->
                                    onToggleAllProviders(manifest.id, enabled)
                                },
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                }
            }

            if (!installError.isNullOrBlank()) {
                Text(
                    text = installError,
                    style = MaterialTheme.typography.bodySmall,
                    color = ApertureColors.ErrorRed,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
                )
            }

            // Bottom action bar matching PillButton aesthetic
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PillButton(
                    label = "Connect addon",
                    icon = Icons.Rounded.Add,
                    onClick = onAddAddonClick,
                    prominent = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("addon_switcher_add_url_button"),
                )
                PillButton(
                    label = "Import file",
                    icon = Icons.Rounded.UploadFile,
                    onClick = onUploadAddonFile,
                    prominent = false,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("addon_switcher_upload_file_button"),
                )
            }
    }

    if (isTvSheet) {
        if (visible) {
            ModalBottomSheet(
                onDismissRequest = onDismiss,
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                shape = sheetShape,
                containerColor = ApertureColors.Charcoal,
                contentColor = ApertureColors.TextPrimary,
                dragHandle = null,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .align(Alignment.CenterHorizontally)
                        .navigationBarsPadding()
                        .padding(top = 20.dp, bottom = 18.dp),
                    content = sheetContent,
                )
            }
        }
    } else {
        BackHandler(enabled = visible) { onDismiss() }
        val useGlass = LocalUseGlassUi.current
        val isIos = LocalUiStyle.current == ApertureUiStyle.IOS
        val subtleBlur = LocalSubtleBlur.current
        val isLight = ApertureColors.IsLight
        val charcoalColor = ApertureColors.Charcoal
        val borderColor = ApertureColors.GlassBorder
        val useSheetBlur = hazeState != null && subtleBlur && (useGlass || isIos)
        val density = LocalDensity.current
        val dismissThresholdPx = remember(density) { with(density) { 110.dp.toPx() } }
        var dragOffsetPx by remember { mutableFloatStateOf(0f) }
        var isDragging by remember { mutableStateOf(false) }
        LaunchedEffect(visible) {
            if (visible) {
                dragOffsetPx = 0f
                isDragging = false
            }
        }
        val animatedDragOffset by animateFloatAsState(
            targetValue = dragOffsetPx,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 400f),
            label = "browse_sheet_drag_offset",
        )
        val sheetHazeStyle = remember(charcoalColor, isLight) {
            HazeStyle(
                backgroundColor = charcoalColor,
                tints = listOf(HazeTint(charcoalColor.copy(alpha = if (isLight) 0.56f else 0.52f))),
                blurRadius = 26.dp,
                noiseFactor = 0f,
                fallbackTint = HazeTint(charcoalColor.copy(alpha = if (isLight) 0.90f else 0.88f)),
            )
        }
        val sheetBorderBrush = remember(borderColor) {
            Brush.verticalGradient(
                colors = listOf(borderColor, borderColor.copy(alpha = 0.08f)),
            )
        }
        val dragModifier = Modifier.draggable(
            orientation = Orientation.Vertical,
            state = rememberDraggableState { delta ->
                isDragging = true
                dragOffsetPx = (dragOffsetPx + delta).coerceAtLeast(0f)
            },
            onDragStopped = { velocity ->
                isDragging = false
                if (dragOffsetPx >= dismissThresholdPx || velocity > 900f) {
                    dragOffsetPx = 0f
                    onDismiss()
                } else {
                    dragOffsetPx = 0f
                }
            },
        )

        Box(modifier = Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(220, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(180, easing = FastOutSlowInEasing)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = if (useSheetBlur) 0.36f else 0.52f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss,
                        ),
                )
            }
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(
                    animationSpec = tween(260, easing = FastOutSlowInEasing),
                    initialOffsetY = { it },
                ) + fadeIn(tween(200, easing = FastOutSlowInEasing)),
                exit = slideOutVertically(
                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                    targetOffsetY = { it },
                ) + fadeOut(tween(160, easing = FastOutSlowInEasing)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                        .graphicsLayer {
                            translationY = if (isDragging) dragOffsetPx else animatedDragOffset
                        }
                        .clip(sheetShape)
                        .then(
                            if (useSheetBlur) {
                                Modifier
                                    .hazeEffect(state = hazeState!!, style = sheetHazeStyle) {
                                        blurEnabled = true
                                    }
                                    .border(width = 0.8.dp, brush = sheetBorderBrush, shape = sheetShape)
                            } else {
                                Modifier.background(charcoalColor, shape = sheetShape)
                            },
                        )
                        // Consume clicks inside the sheet so taps don't dismiss through the scrim.
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(bottom = 18.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(dragModifier),
                            contentAlignment = Alignment.Center,
                        ) {
                            BottomSheetDefaults.DragHandle(
                                color = ApertureColors.TextTertiary.copy(alpha = 0.42f),
                            )
                        }
                        sheetContent()
                    }
                }
            }
        }
    }
}

@Composable
private fun CategorySwitcherPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    count: Int,
    showActiveDot: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val container by animateColorAsState(
        targetValue = if (selected) {
            ApertureColors.AccentWhite
        } else {
            ApertureColors.CharcoalElevated.copy(alpha = 0.86f)
        },
        animationSpec = ApertureMotion.effectsDefault(),
        label = "switcher_cat_bg",
    )
    val content = if (selected) ApertureColors.OnAccent else ApertureColors.TextSecondary

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .aperturePressScale(interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics { this.selected = selected },
    ) {
        Row(
            modifier = Modifier
                .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp, interactionSource = interaction)
                .clip(CircleShape)
                .background(container)
                .padding(horizontal = 15.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = content,
                maxLines = 1,
            )
            if (count > 0) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (selected) ApertureColors.OnAccent.copy(alpha = 0.14f)
                            else Color.White.copy(alpha = 0.10f),
                        )
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = content,
                    )
                }
            } else if (showActiveDot) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(ApertureColors.AccentWhite),
                )
            }
        }
    }
}

@Composable
private fun BuiltInCatalogRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(20.dp)
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        shape = shape,
        color = ApertureColors.CharcoalElevated,
        border = if (isActive) BorderStroke(1.5.dp, ApertureColors.AccentWhite.copy(alpha = 0.85f)) else null,
        interactionSource = interaction,
        modifier = modifier
            .fillMaxWidth()
            .aperturePressScale(interaction)
            .apertureFocusRing(shape = shape, borderWidth = 2.dp, interactionSource = interaction),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 64.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ApertureColors.AccentContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = ApertureColors.OnAccentContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = ApertureColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isActive) ApertureColors.TextPrimary.copy(alpha = 0.84f) else ApertureColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isActive) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Active",
                    tint = ApertureColors.AccentWhite,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun EmptyCategoryCard(category: AddonContentCategory) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ApertureColors.SurfaceDark)
            .padding(horizontal = 20.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(ApertureColors.CharcoalElevated),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = iconForCategory(category),
                contentDescription = null,
                tint = ApertureColors.TextSecondary,
                modifier = Modifier.size(22.dp),
            )
        }
        Text(
            text = "No ${category.shortLabel} addons yet",
            style = MaterialTheme.typography.titleSmall,
            color = ApertureColors.TextPrimary,
            textAlign = TextAlign.Center,
        )
        Text(
            text = when (category) {
                AddonContentCategory.MOVIES_TV -> "Connect a Stremio, Nuvio, CloudStream, or Aperture addon below."
                AddonContentCategory.ANIME -> "Pick AniList above or connect your own anime addon below."
                AddonContentCategory.MANGA -> "Pick AniList above or connect a manga extension below."
                AddonContentCategory.NOVELS -> "Connect a novel addon by URL or import a file below."
                AddonContentCategory.SPORTS -> "Add an M3U/M3U8 playlist, Stremio, or JS sports addon to watch matches."
                AddonContentCategory.LIVE -> "Add a CloudStream, M3U/M3U8, IPTV, or Stremio live addon to watch live streams."
            },
            style = MaterialTheme.typography.bodySmall,
            color = ApertureColors.TextSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun AddonSwitcherCard(
    addon: InstalledAddon,
    isRunning: Boolean,
    isExpanded: Boolean,
    providerSearchQuery: String,
    onSelect: () -> Unit,
    onToggleAddon: (Boolean) -> Unit,
    onToggleExpand: () -> Unit,
    onToggleProvider: (String, Boolean) -> Unit,
    onToggleAllProviders: (Boolean) -> Unit,
) {
    val manifest = addon.manifest
    val ecoColor = ecosystemAccentColor(manifest.resolvedEcosystem)
    val shape = RoundedCornerShape(20.dp)
    val providers = manifest.resolvedProviders
    val activeProviderCount = providers.count { it.isEnabled }
    val resolvedAddonLogoUrl = remember(manifest.logoUrl, providers) {
        manifest.logoUrl.ifBlank {
            providers.firstOrNull { it.logoUrl.isNotBlank() }?.logoUrl.orEmpty()
        }
    }
    val filteredProviders = remember(providers, providerSearchQuery) {
        if (providerSearchQuery.isBlank()) {
            providers
        } else {
            providers.filter {
                it.name.contains(providerSearchQuery, ignoreCase = true) ||
                    it.types.any { t -> t.contains(providerSearchQuery, ignoreCase = true) }
            }
        }
    }
    val interaction = remember { MutableInteractionSource() }

    Surface(
        shape = shape,
        color = ApertureColors.CharcoalElevated,
        border = if (isRunning) BorderStroke(1.5.dp, ApertureColors.AccentWhite.copy(alpha = 0.85f)) else null,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("addon_switcher_item_${manifest.id}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 64.dp)
                    .aperturePressScale(interaction)
                    .apertureFocusRing(shape = shape, borderWidth = 2.dp, interactionSource = interaction)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = onSelect,
                    )
                    .padding(start = 14.dp, end = if (providers.size > 1) 6.dp else 12.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AddonLogoTile(
                    displayName = AddonHubConfig.displayNameFor(manifest),
                    manifestId = manifest.id,
                    manifestName = manifest.name,
                    logoUrl = resolvedAddonLogoUrl,
                    ecoColor = ecoColor,
                    isEnabled = addon.isEnabled,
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
                            text = AddonHubConfig.displayNameFor(manifest),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (addon.isEnabled) ApertureColors.TextPrimary else ApertureColors.TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isRunning) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Active",
                                tint = ApertureColors.AccentWhite,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            append(manifest.resolvedEcosystem.displayName)
                            append(" · ")
                            append(
                                when {
                                    isRunning -> "Active on Home"
                                    !addon.isEnabled -> "Off · Toggle to enable"
                                    else -> "Tap to browse"
                                },
                            )
                            if (providers.size > 1) {
                                append(" · $activeProviderCount/${providers.size}")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            isRunning -> ApertureColors.TextPrimary.copy(alpha = 0.84f)
                            !addon.isEnabled -> ApertureColors.TextTertiary
                            else -> ApertureColors.TextSecondary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                ApertureSwitch(
                    checked = addon.isEnabled,
                    onCheckedChange = onToggleAddon,
                    modifier = Modifier
                        .apertureFocusRing(shape = RoundedCornerShape(50), borderWidth = 2.dp)
                        .testTag("addon_switcher_toggle_${manifest.id}"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ApertureColors.OnAccent,
                        checkedTrackColor = ApertureColors.AccentWhite,
                    ),
                )
                if (providers.size > 1) {
                    IconButton(
                        onClick = onToggleExpand,
                        modifier = Modifier
                            .size(48.dp)
                            .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp),
                    ) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (isExpanded) "Hide providers" else "Show providers",
                            tint = ApertureColors.TextSecondary,
                        )
                    }
                }
            }

            AnimatedVisibility(visible = providers.size > 1 && isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ApertureColors.SurfaceDark)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Providers ($activeProviderCount/${providers.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = ApertureColors.TextSecondary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            TextButton(
                                onClick = { onToggleAllProviders(true) },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                            ) {
                                Text("All on", style = MaterialTheme.typography.labelMedium, color = ApertureColors.AccentWhite)
                            }
                            TextButton(
                                onClick = { onToggleAllProviders(false) },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
                            ) {
                                Text("All off", style = MaterialTheme.typography.labelMedium, color = ApertureColors.TextTertiary)
                            }
                        }
                    }
                    filteredProviders.forEach { provider ->
                        ProviderToggleRow(
                            provider = provider,
                            fallbackLogoUrl = resolvedAddonLogoUrl,
                            manifestId = manifest.id,
                            manifestName = manifest.name,
                            badgeLabel = provider.displayFormatBadge(manifest.resolvedEcosystem),
                            ecoColor = ecoColor,
                            onToggle = { checked -> onToggleProvider(provider.id, checked) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddonLogoTile(
    displayName: String,
    manifestId: String,
    manifestName: String,
    logoUrl: String,
    ecoColor: Color,
    sizeDp: androidx.compose.ui.unit.Dp = 40.dp,
    isEnabled: Boolean = true,
) {
    val logoRes = when {
        AddonHubConfig.isMovieBoxAddon(manifestId, manifestName) -> R.drawable.ic_aperture_logo
        AddonHubConfig.isAniPmAddon(manifestId, manifestName) -> R.drawable.ic_anipm_logo
        else -> null
    }
    val tileShape = RoundedCornerShape(if (sizeDp >= 36.dp) 12.dp else 8.dp)
    var imageFailed by remember(logoUrl) { mutableStateOf(false) }
    val alpha = if (isEnabled) 1f else 0.45f
    Box(
        modifier = Modifier
            .size(sizeDp)
            .clip(tileShape)
            .background(
                when {
                    logoUrl.isNotBlank() && !imageFailed -> ApertureColors.SurfaceDark
                    logoRes != null -> ApertureColors.SurfaceDark
                    else -> ecoColor.copy(alpha = if (isEnabled) 0.16f else 0.08f)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        when {
            logoUrl.isNotBlank() && !imageFailed -> {
                AsyncImage(
                    model = logoUrl,
                    contentDescription = displayName,
                    contentScale = ContentScale.Crop,
                    alpha = alpha,
                    onError = { imageFailed = true },
                    modifier = Modifier.matchParentSize(),
                )
            }
            logoRes != null -> {
                Image(
                    painter = painterResource(id = logoRes),
                    contentDescription = displayName,
                    contentScale = ContentScale.Crop,
                    alpha = alpha,
                    modifier = Modifier.matchParentSize(),
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Rounded.Extension,
                    contentDescription = displayName,
                    tint = ecoColor.copy(alpha = alpha),
                    modifier = Modifier.size(if (sizeDp >= 36.dp) 20.dp else 16.dp),
                )
            }
        }
    }
}

@Composable
private fun ProviderToggleRow(
    provider: AddonProviderEntry,
    fallbackLogoUrl: String,
    manifestId: String,
    manifestName: String,
    badgeLabel: String,
    ecoColor: Color,
    onToggle: (Boolean) -> Unit,
) {
    val rowShape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .apertureFocusRing(shape = rowShape, borderWidth = 2.dp)
            .clip(rowShape)
            .background(ApertureColors.CharcoalElevated.copy(alpha = 0.65f))
            .clickable { onToggle(!provider.isEnabled) }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AddonLogoTile(
            displayName = provider.name,
            manifestId = manifestId,
            manifestName = manifestName,
            logoUrl = provider.logoUrl.ifBlank { fallbackLogoUrl },
            ecoColor = ecoColor,
            sizeDp = 28.dp,
            isEnabled = provider.isEnabled,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = provider.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (provider.isEnabled) ApertureColors.TextPrimary else ApertureColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (badgeLabel.isNotBlank()) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (provider.isEnabled) ecoColor else ApertureColors.TextTertiary,
                    )
                }
            }
            val subtitle = buildList {
                if (provider.types.isNotEmpty()) add(provider.types.joinToString(" · "))
                if (provider.languages.isNotEmpty()) add(provider.languages.joinToString(", ").uppercase())
            }.joinToString(" · ")
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = ApertureColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        ApertureSwitch(
            checked = provider.isEnabled,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ApertureColors.OnAccent,
                checkedTrackColor = ApertureColors.AccentWhite,
            ),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeQuickAddAddonSheet(
    onDismiss: () -> Unit,
    onInstallUrl: (String, String) -> Unit,
    onInstallJson: (String, String) -> Unit,
    onUploadFile: () -> Unit,
) {
    var mode by remember { mutableStateOf("URL") }
    var selectedEcosystem by remember { mutableStateOf<AddonEcosystem?>(null) }
    var urlInput by remember { mutableStateOf("") }
    var jsonInput by remember { mutableStateOf("") }

    val canSubmit = when (mode) {
        "URL" -> urlInput.isNotBlank()
        else -> jsonInput.isNotBlank()
    }

    val isTvSheet = LocalIsTv.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = ApertureColors.Charcoal,
        contentColor = ApertureColors.TextPrimary,
        dragHandle = if (isTvSheet) {
            null
        } else {
            {
                BottomSheetDefaults.DragHandle(
                    color = ApertureColors.TextTertiary.copy(alpha = 0.42f),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = if (isTvSheet) 20.dp else 0.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Connect addon",
                    style = MaterialTheme.typography.headlineSmall,
                    color = ApertureColors.TextPrimary,
                )
                Text(
                    text = "Stremio, Nuvio, CloudStream, Zangetsu, Aperture, or M3U playlists",
                    style = MaterialTheme.typography.bodySmall,
                    color = ApertureColors.TextSecondary,
                )
            }

            LazyRow(
                modifier = if (LocalIsTv.current) Modifier.focusGroup() else Modifier,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "home_add_eco_auto") {
                    ApertureChip(
                        label = "Auto",
                        selected = selectedEcosystem == null,
                        onClick = { selectedEcosystem = null },
                    )
                }
                items(AddonEcosystem.entries, key = { "home_add_eco_${it.key}" }) { eco ->
                    ApertureChip(
                        label = eco.displayName,
                        selected = selectedEcosystem == eco,
                        onClick = { selectedEcosystem = eco },
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("URL", "JSON").forEach { option ->
                    ApertureChip(
                        label = option,
                        selected = mode == option,
                        onClick = { mode = option },
                    )
                }
            }

            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = ApertureColors.SurfaceDark,
                unfocusedContainerColor = ApertureColors.SurfaceDark,
                focusedBorderColor = ApertureColors.AccentWhite.copy(alpha = 0.65f),
                unfocusedBorderColor = Color.Transparent,
                focusedTextColor = ApertureColors.TextPrimary,
                unfocusedTextColor = ApertureColors.TextPrimary,
                cursorColor = ApertureColors.AccentWhite,
            )

            if (mode == "URL") {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    placeholder = { Text("https://.../manifest.json or .m3u8", color = ApertureColors.TextTertiary) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .apertureFocusRing(shape = RoundedCornerShape(16.dp), borderWidth = 2.dp),
                )
            } else {
                OutlinedTextField(
                    value = jsonInput,
                    onValueChange = { jsonInput = it },
                    placeholder = { Text("{\"id\":\"example.addon\",...}", color = ApertureColors.TextTertiary) },
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                    ),
                    shape = RoundedCornerShape(16.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 200.dp)
                        .apertureFocusRing(shape = RoundedCornerShape(16.dp), borderWidth = 2.dp),
                )
            }

            val hint = selectedEcosystem?.key.orEmpty()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PillButton(
                    label = "Install",
                    icon = Icons.Rounded.Add,
                    onClick = {
                        if (mode == "URL") {
                            onInstallUrl(urlInput.trim(), hint)
                        } else {
                            onInstallJson(jsonInput.trim(), hint)
                        }
                    },
                    prominent = true,
                    enabled = canSubmit,
                    modifier = Modifier.weight(1f),
                )
                PillButton(
                    label = "Import file",
                    icon = Icons.Rounded.UploadFile,
                    onClick = onUploadFile,
                    prominent = false,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private fun iconForCategory(category: AddonContentCategory): ImageVector = when (category) {
    AddonContentCategory.MOVIES_TV -> Icons.Rounded.Movie
    AddonContentCategory.ANIME -> Icons.Rounded.AutoAwesome
    AddonContentCategory.MANGA -> Icons.AutoMirrored.Rounded.MenuBook
    AddonContentCategory.NOVELS -> Icons.Rounded.Book
    AddonContentCategory.SPORTS -> Icons.Rounded.SportsSoccer
    AddonContentCategory.LIVE -> Icons.Rounded.LiveTv
}
