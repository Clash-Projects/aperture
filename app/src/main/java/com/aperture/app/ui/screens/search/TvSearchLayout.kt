package com.aperture.app.ui.screens.search

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.aperture.app.data.remote.MediaApiConfig
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.AperturePosterCard
import com.aperture.app.ui.components.ErrorStateView
import com.aperture.app.ui.components.LocalTvNavMenu
import com.aperture.app.ui.components.SortMenuButton
import com.aperture.app.ui.components.TvCornerNavMenuButton
import com.aperture.app.ui.components.tvFocusRowScale
import com.aperture.app.ui.theme.ApertureColors

private val TV_KEY_ROWS = listOf(
    listOf("A", "B", "C", "D", "E", "F"),
    listOf("G", "H", "I", "J", "K", "L"),
    listOf("M", "N", "O", "P", "Q", "R"),
    listOf("S", "T", "U", "V", "W", "X"),
    listOf("Y", "Z", "0", "1", "2", "3"),
    listOf("4", "5", "6", "7", "8", "9"),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TvSearchContent(
    state: SearchUiState,
    recentSearches: List<String>,
    popularSuggestions: List<String>,
    showCategoryChips: Boolean,
    categories: List<MediaApiConfig.SubjectType>,
    hasVoiceSearch: Boolean,
    onVoiceSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onSelectCategory: (MediaApiConfig.SubjectType) -> Unit,
    onSelectSort: (SearchSortOption) -> Unit,
    onClearRecent: () -> Unit,
    onItemClick: (MediaItem) -> Unit,
    onLoadMore: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val firstKeyFocusRequester = remember { FocusRequester() }
    var hasFocusedFirstKey by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!hasFocusedFirstKey) {
            hasFocusedFirstKey = true
            delay(140)
            withFrameNanos { }
            runCatching { firstKeyFocusRequester.requestFocus() }
        }
    }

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
            (recentSearches.take(4) + popularSuggestions).distinct().take(8)
        } else {
            val fromServer = state.typeaheadSuggestions
            val fromResults = state.displayedResults.map { it.title }
            val fromLocal = (recentSearches + popularSuggestions + state.trendingTitles.map { it.title })
                .filter { it.contains(q, ignoreCase = true) }
            (fromServer + fromResults + fromLocal)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }
                .take(8)
        }
    }

    val cursorAlpha by rememberInfiniteTransition(label = "tv_search_cursor").animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "tv_search_cursor_alpha",
    )

    val rightListState = rememberLazyListState()
    val showTopFade by remember { derivedStateOf { rightListState.canScrollBackward } }
    val showBottomFade by remember { derivedStateOf { rightListState.canScrollForward } }

    val gridColumns = 3
    val posterItems = if (state.query.isBlank() && !state.hasSearched) {
        state.trendingTitles
    } else {
        state.displayedResults
    }
    val posterRows = remember(posterItems, gridColumns) { posterItems.chunked(gridColumns) }
    val shouldLoadMore by remember(posterRows.size, state.query) {
        derivedStateOf {
            if (state.query.isBlank()) return@derivedStateOf false
            val total = rightListState.layoutInfo.totalItemsCount
            if (total == 0) return@derivedStateOf false
            val lastVisible = rightListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible >= total - 2
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) onLoadMore()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF171B26).copy(alpha = 0.65f),
                        Color(0xFF0A0B0F).copy(alpha = 0.92f),
                        ApertureColors.PureBlack,
                    ),
                ),
            )
            .statusBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp),
        ) {
            // 1) Top row: Search + all navigation on top-left as normal, category chips beside it
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp, bottom = 10.dp)
                    .focusGroup(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (LocalTvNavMenu.current != null) {
                    TvCornerNavMenuButton()
                }
                if (showCategoryChips) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        items(items = categories, key = { it.name }) { cat ->
                            TvMinimalTextToggle(
                                label = cat.label,
                                selected = state.selectedCategory == cat,
                                onClick = { onSelectCategory(cat) },
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (state.rawResults.isNotEmpty()) {
                    SortMenuButton(
                        selected = state.sortOption,
                        options = SearchSortOption.entries,
                        label = { it.label },
                        onSelect = onSelectSort,
                    )
                }
            }

            // 2) Full-stretched search bar directly below navigation
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.07f))
                    .padding(horizontal = 18.dp)
                    .testTag("search_input"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = if (state.query.isNotEmpty()) 0.92f else 0.52f),
                    modifier = Modifier.size(22.dp),
                )
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.query.isEmpty()) {
                        Text(
                            text = if (state.activeAddonName.isNotBlank()) {
                                "Search ${state.activeAddonName}…"
                            } else {
                                "Search movies, TV shows, anime…"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White.copy(alpha = 0.40f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Text(
                            text = state.query,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(2.dp))
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height(22.dp)
                            .graphicsLayer { alpha = cursorAlpha }
                            .background(Color.White.copy(alpha = 0.85f)),
                    )
                }
                if (state.query.isEmpty() && hasVoiceSearch) {
                    TvIconOnlyAction(
                        icon = Icons.Rounded.Mic,
                        contentDescription = "Search by voice",
                        onClick = onVoiceSearch,
                        testTag = "search_voice_button",
                    )
                }
                if (state.query.isNotEmpty()) {
                    TvIconOnlyAction(
                        icon = Icons.Rounded.Clear,
                        contentDescription = "Clear search",
                        onClick = { onQueryChange("") },
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // 3) Split Body: Left = Compact on-screen keyboard | Right = Live refreshing suggestions & results
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // LEFT PORTION: Compact borderless translucent TV Keyboard
                val parentViewConfig = LocalViewConfiguration.current
                val compactViewConfig = remember(parentViewConfig) {
                    object : ViewConfiguration by parentViewConfig {
                        override val minimumTouchTargetSize: DpSize = DpSize.Zero
                    }
                }
                CompositionLocalProvider(LocalViewConfiguration provides compactViewConfig) {
                Column(
                    modifier = Modifier
                        .width(256.dp)
                        .focusGroup()
                        .testTag("tv_search_keyboard"),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "KEYBOARD",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.2.sp,
                        color = Color.White.copy(alpha = 0.36f),
                        modifier = Modifier.padding(start = 4.dp, bottom = 3.dp),
                    )
                    TV_KEY_ROWS.forEachIndexed { rowIdx, rowKeys ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            rowKeys.forEachIndexed { colIdx, keyLabel ->
                                TvKeyButton(
                                    label = keyLabel,
                                    focusRequester = if (rowIdx == 0 && colIdx == 0) firstKeyFocusRequester else null,
                                    onClick = {
                                        onQueryChange(state.query + keyLabel.lowercase())
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    // Action row: Space, Backspace, Clear, Go
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        TvActionKey(
                            icon = Icons.Rounded.SpaceBar,
                            label = null,
                            contentDescription = "Space",
                            onClick = {
                                if (state.query.isNotEmpty() && !state.query.endsWith(" ")) {
                                    onQueryChange(state.query + " ")
                                }
                            },
                            modifier = Modifier.weight(1.15f),
                        )
                        TvActionKey(
                            icon = Icons.AutoMirrored.Rounded.Backspace,
                            label = null,
                            contentDescription = "Backspace",
                            onClick = {
                                if (state.query.isNotEmpty()) {
                                    onQueryChange(state.query.dropLast(1))
                                }
                            },
                            modifier = Modifier.weight(0.95f),
                        )
                        TvActionKey(
                            icon = null,
                            label = "Clear",
                            onClick = { onQueryChange("") },
                            modifier = Modifier.weight(1.1f),
                        )
                        TvActionKey(
                            icon = Icons.Rounded.Search,
                            label = "Go",
                            emphasize = true,
                            onClick = onSubmitSearch,
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("search_submit_button"),
                        )
                    }

                    if (state.activeTargetKind == SearchTargetKind.JS_REPO) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Press Go to search ${state.activeAddonName}",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = Color.White.copy(alpha = 0.42f),
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                }
                }

                // Whisper-soft translucent hairline between keyboard and suggestions/results
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .padding(vertical = 12.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.10f),
                                    Color.White.copy(alpha = 0.10f),
                                    Color.Transparent,
                                ),
                            ),
                        ),
                )

                // RIGHT PORTION: Live suggestions refreshing on every word + live results grid
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("tv_search_results_pane"),
                ) {
                    // Header row for suggestions
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (state.query.isBlank()) "SUGGESTIONS" else "LIVE SUGGESTIONS",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.4.sp,
                            color = Color.White.copy(alpha = 0.36f),
                        )
                        if (state.query.isBlank() && recentSearches.isNotEmpty()) {
                            TvMinimalTextToggle(
                                label = "Clear recent",
                                selected = false,
                                onClick = onClearRecent,
                            )
                        }
                    }

                    if (liveSuggestions.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                                .focusGroup(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            liveSuggestions.forEach { suggestion ->
                                TvSuggestionItem(
                                    label = suggestion,
                                    isRecent = state.query.isBlank() && suggestion in recentSearches,
                                    onClick = {
                                        onQueryChange(suggestion)
                                        onSubmitSearch()
                                    },
                                )
                            }
                        }
                    }

                    when {
                        state.hasLoadedAddons && state.activeTargetKind == SearchTargetKind.NONE -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = "No active addon selected",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White,
                                    )
                                    Button(onClick = onOpenSettings) {
                                        Text("Open Settings")
                                    }
                                }
                            }
                        }
                        state.isLoading -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                ApertureLoadingIndicator(
                                    size = 42.dp,
                                    contained = true,
                                    color = ApertureColors.AccentWhite,
                                )
                            }
                        }
                        state.error != null && state.displayedResults.isEmpty() -> {
                            ErrorStateView(
                                message = state.error ?: "Search failed",
                                onRetry = onSubmitSearch,
                            )
                        }
                        state.query.isNotBlank() && state.hasSearched && state.displayedResults.isEmpty() -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "No results found for \"${state.query}\"",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Color.White.copy(alpha = 0.58f),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        else -> {
                            Text(
                                text = if (state.query.isBlank()) "NEW & POPULAR" else "RESULTS",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.4.sp,
                                color = Color.White.copy(alpha = 0.36f),
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                            LazyColumn(
                                state = rightListState,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                    .drawWithContent {
                                        drawContent()
                                        if (showTopFade || showBottomFade) {
                                            val h = size.height.coerceAtLeast(1f)
                                            val topFrac = if (showTopFade) (22.dp.toPx() / h).coerceIn(0f, 0.2f) else 0f
                                            val bottomFrac = if (showBottomFade) (1f - (30.dp.toPx() / h).coerceIn(0f, 0.2f)) else 1f
                                            drawRect(
                                                brush = Brush.verticalGradient(
                                                    colorStops = arrayOf(
                                                        0f to if (showTopFade) Color.Transparent else Color.Black,
                                                        topFrac to Color.Black,
                                                        bottomFrac to Color.Black,
                                                        1f to if (showBottomFade) Color.Transparent else Color.Black,
                                                    ),
                                                ),
                                                blendMode = BlendMode.DstIn,
                                            )
                                        }
                                    },
                                contentPadding = PaddingValues(top = 4.dp, bottom = 36.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(
                                    items = posterRows,
                                    key = { rowIdx, row -> "tv_search_r${rowIdx}_${row.firstOrNull()?.id.orEmpty()}" },
                                ) { _, rowItems ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .tvFocusRowScale(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        rowItems.forEach { item ->
                                            AperturePosterCard(
                                                item = item,
                                                onClick = { onItemClick(item) },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        repeat((gridColumns - rowItems.size).coerceAtLeast(0)) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                                if (state.isLoadingMore) {
                                    item(key = "tv_search_more") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            ApertureLoadingIndicator(size = 26.dp, color = ApertureColors.AccentWhite)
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

@Composable
private fun TvKeyButton(
    label: String,
    focusRequester: FocusRequester?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.18f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "tv_key_scale",
    )
    val bgAlpha by animateFloatAsState(
        targetValue = if (isFocused) 0.16f else 0f,
        animationSpec = tween(120, easing = FastOutSlowInEasing),
        label = "tv_key_bg",
    )
    val textColor by animateColorAsState(
        targetValue = if (isFocused) Color.White else Color.White.copy(alpha = 0.62f),
        animationSpec = tween(120, easing = FastOutSlowInEasing),
        label = "tv_key_color",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(34.dp)
            .zIndex(if (isFocused) 1f else 0f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { isFocused = it.isFocused }
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = bgAlpha))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontSize = 14.sp,
            fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
            color = textColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun TvActionKey(
    icon: ImageVector?,
    label: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    emphasize: Boolean = false,
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.09f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "tv_action_key_scale",
    )
    val bgAlpha by animateFloatAsState(
        targetValue = when {
            isFocused && emphasize -> 0.24f
            isFocused -> 0.16f
            emphasize -> 0.10f
            else -> 0.05f
        },
        animationSpec = tween(120, easing = FastOutSlowInEasing),
        label = "tv_action_key_bg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isFocused || emphasize) Color.White else Color.White.copy(alpha = 0.68f),
        animationSpec = tween(120, easing = FastOutSlowInEasing),
        label = "tv_action_key_fg",
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
        modifier = modifier
            .height(34.dp)
            .zIndex(if (isFocused) 1f else 0f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { isFocused = it.isFocused }
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = bgAlpha))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 5.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription ?: label ?: "Action",
                tint = contentColor,
                modifier = Modifier.size(15.dp),
            )
        }
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontSize = 11.sp,
                fontWeight = if (isFocused || emphasize) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun TvSuggestionItem(
    label: String,
    isRecent: Boolean,
    onClick: () -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.09f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "tv_sug_scale",
    )
    val fgColor by animateColorAsState(
        targetValue = if (isFocused) Color.White else Color.White.copy(alpha = 0.66f),
        animationSpec = tween(130, easing = FastOutSlowInEasing),
        label = "tv_sug_fg",
    )
    val bgAlpha by animateFloatAsState(
        targetValue = if (isFocused) 0.14f else 0.05f,
        animationSpec = tween(130, easing = FastOutSlowInEasing),
        label = "tv_sug_bg",
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .zIndex(if (isFocused) 1f else 0f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { isFocused = it.isFocused }
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = bgAlpha))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        if (isRecent) {
            Icon(
                imageVector = Icons.Rounded.History,
                contentDescription = null,
                tint = fgColor.copy(alpha = 0.75f),
                modifier = Modifier.size(14.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (isFocused) FontWeight.SemiBold else FontWeight.Normal,
            color = fgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TvMinimalTextToggle(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.12f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "tv_cat_scale",
    )
    val color by animateColorAsState(
        targetValue = when {
            isFocused || selected -> Color.White
            else -> Color.White.copy(alpha = 0.48f)
        },
        animationSpec = tween(130, easing = FastOutSlowInEasing),
        label = "tv_cat_color",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .zIndex(if (isFocused) 1f else 0f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { isFocused = it.isFocused }
            .clip(RoundedCornerShape(50))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (isFocused || selected) FontWeight.Bold else FontWeight.Medium,
            color = color,
            maxLines = 1,
        )
    }
}

@Composable
private fun TvIconOnlyAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String? = null,
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.18f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "tv_icon_act_scale",
    )
    val color by animateColorAsState(
        targetValue = if (isFocused) Color.White else Color.White.copy(alpha = 0.62f),
        animationSpec = tween(120, easing = FastOutSlowInEasing),
        label = "tv_icon_act_color",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(36.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { isFocused = it.isFocused }
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = color,
            modifier = Modifier.size(20.dp),
        )
    }
}
