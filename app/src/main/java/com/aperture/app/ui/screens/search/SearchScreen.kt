package com.aperture.app.ui.screens.search

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aperture.app.data.addon.AniListMediaMeta
import com.aperture.app.data.remote.MediaApiConfig
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.ui.components.ApertureChip
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.AperturePosterCard
import com.aperture.app.ui.components.ApertureSearchResultCard
import com.aperture.app.ui.components.ErrorStateView
import com.aperture.app.ui.components.LocalCatalogId
import com.aperture.app.ui.components.LocalIsTv
import com.aperture.app.ui.components.LocalUseGlassUi
import com.aperture.app.ui.components.LocalTvNavMenu
import com.aperture.app.ui.components.LocalUiStyle
import com.aperture.app.ui.components.SectionHeader
import com.aperture.app.ui.components.SortMenuButton
import com.aperture.app.ui.components.TvCornerNavMenuButton
import com.aperture.app.ui.components.adaptiveMediaSection
import com.aperture.app.ui.components.adaptivePosterColumns
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.components.tvDpadVerticalFocusExit
import com.aperture.app.ui.components.tvFocusRowScale
import com.aperture.app.ui.theme.ApertureColors
import com.aperture.app.ui.theme.ApertureMotion

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    onMediaClick: (MediaItem) -> Unit,
    onAddonMediaClick: (addonId: String, item: MediaItem, aniListMeta: AniListMediaMeta?) -> Unit = { _, _, _ -> },
    onOpenSettings: () -> Unit = {},
    externalQuery: String? = null,
    onExternalQueryConsumed: () -> Unit = {},
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val keyboard = LocalSoftwareKeyboardController.current
    val isTv = LocalIsTv.current

    LaunchedEffect(externalQuery) {
        val q = externalQuery?.trim()
        if (!q.isNullOrEmpty()) {
            keyboard?.hide()
            viewModel.searchWithQuery(q)
            onExternalQueryConsumed()
        }
    }

    val openItem: (MediaItem) -> Unit = { item ->
        if (state.isDirectRestTarget) {
            onMediaClick(item)
        } else if (state.activeAddonId.isNotBlank()) {
            onAddonMediaClick(
                state.activeAddonId,
                item,
                viewModel.getCachedAniListMeta(item.id),
            )
        }
    }

    val context = LocalContext.current
    val voiceIntent = remember(context) {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a title")
            .takeIf { it.resolveActivity(context.packageManager) != null }
    }
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
        if (!spoken.isNullOrEmpty()) viewModel.searchWithQuery(spoken)
    }

    val showCategoryChips = state.activeTargetKind != SearchTargetKind.ANILIST_ANIME &&
        state.activeTargetKind != SearchTargetKind.ANILIST_MANGA &&
        state.activeTargetKind != SearchTargetKind.NONE

    val categories = listOf(
        MediaApiConfig.SubjectType.ALL,
        MediaApiConfig.SubjectType.MOVIES,
        MediaApiConfig.SubjectType.TV_SERIES,
        MediaApiConfig.SubjectType.ANIME,
    )
    val popularSuggestions = remember(state.activeTargetKind) {
        viewModel.popularSuggestionsFor(state.activeTargetKind)
    }

    CompositionLocalProvider(LocalCatalogId provides if (state.isDirectRestTarget) "" else state.activeAddonId) {
    if (isTv) {
        TvSearchContent(
            state = state,
            recentSearches = recentSearches,
            popularSuggestions = popularSuggestions,
            showCategoryChips = showCategoryChips,
            categories = categories,
            hasVoiceSearch = voiceIntent != null,
            onVoiceSearch = { voiceIntent?.let { intent -> runCatching { voiceLauncher.launch(intent) } } },
            onQueryChange = viewModel::onQueryChange,
            onSubmitSearch = viewModel::submitSearch,
            onSelectCategory = viewModel::selectCategory,
            onSelectSort = viewModel::selectSort,
            onClearRecent = viewModel::clearRecentSearches,
            onItemClick = openItem,
            onLoadMore = viewModel::loadNextPage,
            onOpenSettings = onOpenSettings,
        )
        return@CompositionLocalProvider
    }
    val useGlassUi = LocalUseGlassUi.current
    val rootBackgroundModifier = if (useGlassUi) {
        Modifier.background(
            Brush.verticalGradient(
                colors = listOf(
                    ApertureColors.HeroTopScrim,
                    ApertureColors.HeroBottomScrim,
                    ApertureColors.PureBlack,
                ),
            ),
        )
    } else {
        Modifier.background(ApertureColors.PureBlack)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(rootBackgroundModifier)
            .statusBarsPadding(),
    ) {
        // Search Input Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .then(if (isTv) Modifier.focusGroup() else Modifier),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isTv && LocalTvNavMenu.current != null) {
                TvCornerNavMenuButton()
            }
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::onQueryChange,
                placeholder = {
                    Text(
                        text = if (state.activeAddonName.isNotBlank()) {
                            "Search ${state.activeAddonName}..."
                        } else {
                            "Search movies, TV shows, anime..."
                        },
                        color = ApertureColors.TextTertiary,
                        maxLines = 1,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = ApertureColors.TextSecondary,
                    )
                },
                trailingIcon = {
                    if (state.query.isEmpty() && voiceIntent != null) {
                        IconButton(
                            onClick = { runCatching { voiceLauncher.launch(voiceIntent) } },
                            modifier = Modifier
                                .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                                .testTag("search_voice_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = "Search by voice",
                                tint = ApertureColors.TextSecondary,
                            )
                        }
                    }
                    if (state.query.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (state.activeTargetKind == SearchTargetKind.JS_REPO) {
                                IconButton(
                                    onClick = {
                                        keyboard?.hide()
                                        viewModel.submitSearch()
                                    },
                                    modifier = Modifier
                                        .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                                        .testTag("search_submit_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = "Search",
                                        tint = ApertureColors.AccentWhite,
                                    )
                                }
                            }
                            IconButton(
                                onClick = { viewModel.onQueryChange("") },
                                modifier = Modifier.apertureFocusRing(shape = CircleShape, borderWidth = 2.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Clear,
                                    contentDescription = "Clear",
                                    tint = ApertureColors.TextSecondary,
                                )
                            }
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    keyboard?.hide()
                    viewModel.submitSearch()
                }),
                shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = if (!isTv && LocalUiStyle.current == ApertureUiStyle.IOS) {
                        if (ApertureColors.IsLight) Color(0xFFECEEF2) else Color(0xFF1C1C22)
                    } else {
                        ApertureColors.CharcoalElevated
                    },
                    unfocusedContainerColor = if (!isTv && LocalUiStyle.current == ApertureUiStyle.IOS) {
                        if (ApertureColors.IsLight) Color(0xFFECEEF2) else Color(0xFF1C1C22)
                    } else {
                        ApertureColors.Charcoal
                    },
                    focusedBorderColor = if (!isTv && LocalUiStyle.current == ApertureUiStyle.IOS) Color.Transparent else ApertureColors.GlassBorder,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = ApertureColors.TextPrimary,
                    unfocusedTextColor = ApertureColors.TextPrimary,
                ),
                modifier = Modifier
                    .weight(1f)
                    .tvDpadVerticalFocusExit()
                    .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                    .testTag("search_input"),
            )

            if (state.rawResults.isNotEmpty()) {
                SortMenuButton(
                    selected = state.sortOption,
                    options = SearchSortOption.entries,
                    label = { it.label },
                    onSelect = viewModel::selectSort,
                )
            }
        }

        // Active addon label
        if (state.activeTargetKind == SearchTargetKind.JS_REPO) {
            Text(
                text = "Press search to look in ${state.activeAddonName}",
                style = MaterialTheme.typography.labelMedium,
                color = ApertureColors.TextTertiary,
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 6.dp)
                    .testTag("search_active_addon_label"),
            )
        }

        // Active addon subtle live-search progress strip when refreshing existing results
        if (state.isLoading && state.displayedResults.isNotEmpty()) {
            LinearProgressIndicator(
                color = ApertureColors.AccentWhite,
                trackColor = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .padding(horizontal = 24.dp),
            )
            Spacer(modifier = Modifier.height(4.dp))
        }

        // Category Filter Chips
        if (showCategoryChips) {
            LazyRow(
                modifier = if (isTv) Modifier.focusGroup() else Modifier,
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(items = categories, key = { it.name }) { cat ->
                    val selected = state.selectedCategory == cat
                    ApertureChip(cat.label, selected, onClick = { viewModel.selectCategory(cat) })
                }
            }
        }

        // Live Typeahead Suggestions (merges server, live results, recent & popular on every word)
        val liveSuggestions = remember(
            state.query,
            state.typeaheadSuggestions,
            state.displayedResults,
            recentSearches,
            popularSuggestions,
            state.trendingTitles,
        ) {
            val q = state.query.trim()
            if (q.isEmpty()) {
                emptyList()
            } else {
                val fromResults = state.displayedResults.map { it.title }
                val fromLocal = (recentSearches + popularSuggestions + state.trendingTitles.map { it.title })
                    .filter { it.contains(q, ignoreCase = true) }
                (state.typeaheadSuggestions + fromResults + fromLocal)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinctBy { it.lowercase() }
                    .take(10)
            }
        }
        if (liveSuggestions.isNotEmpty() && state.query.isNotBlank()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(
                    items = liveSuggestions,
                    key = { idx, suggestion -> "sug_${idx}_$suggestion" },
                ) { _, suggestion ->
                    ApertureChip(
                        label = suggestion,
                        selected = false,
                        onClick = {
                            viewModel.onQueryChange(suggestion)
                            viewModel.submitSearch()
                        },
                    )
                }
            }
        }

        // Genre Filter Chips when results exist (hidden on TV — keep only Movies / TV / Anime chips)
        if (!isTv && state.rawResults.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(
                    items = viewModel.availableGenres,
                    key = { idx, genre -> "genre_${idx}_$genre" },
                ) { _, genre ->
                    val selected = state.selectedGenre == genre
                    ApertureChip(genre, selected, onClick = { viewModel.selectGenre(genre) })
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        val searchContentState = when {
            state.hasLoadedAddons && state.activeTargetKind == SearchTargetKind.NONE -> "no_addon"
            !state.hasSearched && state.query.isBlank() -> "suggestions"
            state.isLoading && state.displayedResults.isEmpty() -> "loading"
            state.error != null && state.displayedResults.isEmpty() -> "error"
            state.displayedResults.isEmpty() -> "empty"
            else -> "results"
        }
        AnimatedContent(
            targetState = searchContentState,
            transitionSpec = {
                (fadeIn(tween(220)) +
                    slideInVertically(ApertureMotion.spatialDefault()) { it / 20 } +
                    scaleIn(initialScale = 0.98f, animationSpec = ApertureMotion.spatialDefault())) togetherWith
                    fadeOut(tween(140))
            },
            label = "search_state_transition",
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { targetSearchState ->
        when (targetSearchState) {
            "no_addon" -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "No active addon selected",
                        style = MaterialTheme.typography.titleMedium,
                        color = ApertureColors.TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Install or enable an addon in Settings or on Home to search its catalog.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ApertureColors.TextSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                            .testTag("search_open_settings_button"),
                    ) {
                        Text("Open Settings")
                    }
                }
            }
            "suggestions" -> {
                val search: (String) -> Unit = { term ->
                    viewModel.onQueryChange(term)
                    viewModel.submitSearch()
                }
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val gridColumns = adaptivePosterColumns(maxWidth)
                    val emptyListState = rememberLazyListState()
                    LazyColumn(
                        state = emptyListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 6.dp, bottom = 120.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        if (recentSearches.isNotEmpty()) {
                            item(key = "recent") {
                                Column {
                                    SectionHeader("Recent") {
                                        TextButton(
                                            onClick = viewModel::clearRecentSearches,
                                            modifier = Modifier.apertureFocusRing(shape = CircleShape, borderWidth = 2.dp),
                                        ) {
                                            Text("Clear", color = ApertureColors.TextSecondary)
                                        }
                                    }
                                    recentSearches.take(6).forEach { term ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .apertureFocusRing()
                                                .clickable { search(term) }
                                                .heightIn(min = 48.dp)
                                                .padding(horizontal = 20.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.History,
                                                contentDescription = null,
                                                tint = ApertureColors.TextTertiary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                            Text(
                                                text = term,
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = ApertureColors.TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        item(key = "popular_searches") {
                            Column {
                                SectionHeader("Try searching for")
                                FlowRow(
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    popularSuggestions.forEach { term ->
                                        ApertureChip(term, selected = false, onClick = { search(term) })
                                    }
                                }
                            }
                        }
                        if (state.trendingTitles.isNotEmpty()) {
                            adaptiveMediaSection(
                                keyPrefix = "search_popular",
                                title = "New & Popular",
                                items = state.trendingTitles,
                                columns = gridColumns,
                                onItemClick = openItem,
                                isTv = isTv,
                            )
                        }
                    }
                }
            }
            "loading" -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ApertureLoadingIndicator(
                        size = 44.dp,
                        contained = true,
                        color = ApertureColors.AccentWhite,
                    )
                }
            }
            "error" -> {
                ErrorStateView(
                    message = state.error ?: "Search failed",
                    onRetry = viewModel::submitSearch,
                )
            }
            "empty" -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No results found for \"${state.query}\"",
                        style = MaterialTheme.typography.bodyLarge,
                        color = ApertureColors.TextSecondary,
                    )
                }
            }
            else -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val gridColumns = adaptivePosterColumns(maxWidth)
                val listState = rememberLazyListState()
                val resultRows = remember(state.displayedResults, gridColumns) {
                    state.displayedResults.chunked(gridColumns)
                }
                val shouldLoadMore by remember(isTv, resultRows.size) {
                    derivedStateOf {
                        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                        lastVisible >= listState.layoutInfo.totalItemsCount - (if (isTv) 2 else 4)
                    }
                }
                LaunchedEffect(shouldLoadMore) {
                    if (shouldLoadMore) viewModel.loadNextPage()
                }

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(
                        start = if (isTv) 0.dp else 12.dp,
                        end = if (isTv) 0.dp else 12.dp,
                        top = 8.dp,
                        bottom = 110.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (isTv) {
                        itemsIndexed(
                            items = resultRows,
                            key = { rowIdx, row -> "search_grid_r${rowIdx}_${row.firstOrNull()?.id.orEmpty()}" },
                            contentType = { _, _ -> "media_poster_row" },
                        ) { _, rowItems ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp)
                                    .tvFocusRowScale(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                rowItems.forEach { item ->
                                    AperturePosterCard(
                                        item = item,
                                        onClick = { openItem(item) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat((gridColumns - rowItems.size).coerceAtLeast(0)) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        itemsIndexed(state.displayedResults, key = { idx, item -> "${idx}_${item.id}" }) { _, item ->
                            ApertureSearchResultCard(
                                item = item,
                                onClick = { openItem(item) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    if (state.isLoadingMore) {
                        item(key = "search_loading_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                ApertureLoadingIndicator(
                                    size = 26.dp,
                                    color = ApertureColors.AccentWhite,
                                    strokeWidth = 2.dp,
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
    }
}

