package com.aperture.app.ui.components

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import com.aperture.app.domain.model.ApertureUiStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import com.aperture.app.data.preferences.AddonWatchHistoryRepository
import com.aperture.app.data.repository.LibraryRepository
import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.ui.theme.ApertureColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Id of the addon or built-in catalog whose titles are on screen; blank for the direct catalog and the library. */
val LocalCatalogId = compositionLocalOf { "" }

val LocalTitleActions = compositionLocalOf { TitleActions() }

data class TitleActions(
    val watchlistIds: Set<String> = emptySet(),
    val favoriteIds: Set<String> = emptySet(),
    val toggleWatchlist: (item: MediaItem, catalogId: String) -> Unit = { _, _ -> },
    val showMenu: (item: MediaItem, catalogId: String, onOpen: () -> Unit) -> Unit = { _, _, _ -> },
)

@HiltViewModel
class TitleActionsViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val addonWatchHistoryRepository: AddonWatchHistoryRepository,
) : ViewModel() {
    val watchlistIds: StateFlow<Set<String>> = libraryRepository.observeWatchlist()
        .map { list -> list.map { it.subjectId }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val favoriteIds: StateFlow<Set<String>> = libraryRepository.observeFavorites()
        .map { list -> list.map { it.subjectId }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    fun toggleWatchlist(item: MediaItem, catalogId: String) {
        viewModelScope.launch {
            rememberCatalog(item, catalogId)
            libraryRepository.toggleWatchlist(item)
        }
    }

    fun toggleFavorite(item: MediaItem, catalogId: String) {
        viewModelScope.launch {
            rememberCatalog(item, catalogId)
            libraryRepository.toggleFavorite(item)
        }
    }

    // Without this a saved addon title would open in the wrong catalog.
    private suspend fun rememberCatalog(item: MediaItem, catalogId: String) {
        if (catalogId.isBlank()) return
        addonWatchHistoryRepository.recordAttribution(
            subjectId = item.id,
            addonId = catalogId,
            sourceItemId = item.id,
            sourceDetailPath = item.detailPath,
        )
    }
}

private data class MenuRequest(val item: MediaItem, val catalogId: String, val onOpen: () -> Unit)

@Composable
fun TitleActionsHost(
    viewModel: TitleActionsViewModel = hiltViewModel(),
    content: @Composable () -> Unit,
) {
    val watchlistIds by viewModel.watchlistIds.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf<MenuRequest?>(null) }
    val actions = remember(watchlistIds, favoriteIds) {
        TitleActions(
            watchlistIds = watchlistIds,
            favoriteIds = favoriteIds,
            toggleWatchlist = viewModel::toggleWatchlist,
            showMenu = { item, catalogId, onOpen -> menu = MenuRequest(item, catalogId, onOpen) },
        )
    }

    CompositionLocalProvider(LocalTitleActions provides actions, content = content)

    menu?.let { request ->
        TitleActionsSheet(
            item = request.item,
            inWatchlist = request.item.id in watchlistIds,
            isFavorite = request.item.id in favoriteIds,
            onOpen = {
                menu = null
                request.onOpen()
            },
            onToggleWatchlist = { viewModel.toggleWatchlist(request.item, request.catalogId) },
            onToggleFavorite = { viewModel.toggleFavorite(request.item, request.catalogId) },
            onDismiss = { menu = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TitleActionsSheet(
    item: MediaItem,
    inWatchlist: Boolean,
    isFavorite: Boolean,
    onOpen: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = if (isExpressive) RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp) else BottomSheetDefaults.ExpandedShape,
        containerColor = if (isExpressive) scheme.surfaceContainerLow else ApertureColors.Charcoal,
        contentColor = if (isExpressive) scheme.onSurface else ApertureColors.TextPrimary,
        dragHandle = {
            if (isExpressive) {
                BottomSheetDefaults.DragHandle(color = scheme.onSurfaceVariant.copy(alpha = 0.42f))
            } else {
                BottomSheetDefaults.DragHandle()
            }
        },
    ) {
        if (isExpressive) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 18.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = scheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = item.posterUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(56.dp)
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(scheme.surfaceContainerHighest),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            TitleMetaLine(item)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ActionRow(
                        icon = Icons.Rounded.Info,
                        label = "Open details",
                        onClick = onOpen,
                        isExpressive = true,
                        groupIndex = 0,
                        groupCount = 4,
                        badgeContainerColor = scheme.primaryContainer,
                        badgeContentColor = scheme.onPrimaryContainer,
                        showTrailingChevron = true,
                    )
                    ActionRow(
                        icon = if (inWatchlist) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        label = if (inWatchlist) "Remove from watchlist" else "Add to watchlist",
                        onClick = onToggleWatchlist,
                        isExpressive = true,
                        groupIndex = 1,
                        groupCount = 4,
                        badgeContainerColor = if (inWatchlist) scheme.secondaryContainer else scheme.surfaceContainerHighest,
                        badgeContentColor = if (inWatchlist) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                    )
                    ActionRow(
                        icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        label = if (isFavorite) "Remove from favorites" else "Add to favorites",
                        onClick = onToggleFavorite,
                        isExpressive = true,
                        groupIndex = 2,
                        groupCount = 4,
                        badgeContainerColor = if (isFavorite) scheme.errorContainer else scheme.surfaceContainerHighest,
                        badgeContentColor = if (isFavorite) scheme.onErrorContainer else scheme.onSurfaceVariant,
                    )
                    ActionRow(
                        icon = Icons.Rounded.Share,
                        label = "Share",
                        onClick = { shareTitle(context, item) },
                        isExpressive = true,
                        groupIndex = 3,
                        groupCount = 4,
                        badgeContainerColor = scheme.surfaceContainerHighest,
                        badgeContentColor = scheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = item.posterUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width(56.dp)
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ApertureColors.CharcoalElevated),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TitleMetaLine(item)
                    }
                }
                ActionRow(Icons.Rounded.Info, "Open details", onClick = onOpen)
                ActionRow(
                    icon = if (inWatchlist) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    label = if (inWatchlist) "Remove from watchlist" else "Add to watchlist",
                    onClick = onToggleWatchlist,
                )
                ActionRow(
                    icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    label = if (isFavorite) "Remove from favorites" else "Add to favorites",
                    tint = if (isFavorite) ApertureColors.ErrorRed else ApertureColors.TextPrimary,
                    onClick = onToggleFavorite,
                )
                ActionRow(Icons.Rounded.Share, "Share") { shareTitle(context, item) }
            }
        }
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    label: String,
    tint: Color = ApertureColors.TextPrimary,
    isExpressive: Boolean = false,
    groupIndex: Int = 0,
    groupCount: Int = 1,
    badgeContainerColor: Color = Color.Unspecified,
    badgeContentColor: Color = Color.Unspecified,
    showTrailingChevron: Boolean = false,
    onClick: () -> Unit,
) {
    if (isExpressive) {
        val scheme = MaterialTheme.colorScheme
        val shape = expressiveSegmentedShape(
            index = groupIndex,
            count = groupCount,
            outerRadius = 24.dp,
            innerRadius = 6.dp,
        )
        Surface(
            shape = shape,
            color = scheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .apertureFocusRing(shape = shape)
                .clip(shape)
                .clickable(onClick = onClick)
                .testTag("title_action_${label.lowercase().replace(' ', '_')}"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 58.dp)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (badgeContainerColor == Color.Unspecified) scheme.surfaceContainerHighest else badgeContainerColor,
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (badgeContentColor == Color.Unspecified) scheme.onSurfaceVariant else badgeContentColor,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (showTrailingChevron) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        return
    }
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .apertureFocusRing(shape = shape)
            .clickable(onClick = onClick)
            .heightIn(min = 54.dp)
            .padding(horizontal = 14.dp)
            .testTag("title_action_${label.lowercase().replace(' ', '_')}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = ApertureColors.TextPrimary)
    }
}

internal fun shareText(item: MediaItem): String {
    val name = if (item.releaseYear.isBlank()) item.title else "${item.title} (${item.releaseYear})"
    val aniListId = item.detailPath.removePrefix("anilist:").takeIf { it != item.detailPath }?.toIntOrNull()
        ?: return name
    val section = if (item.category == MediaCategory.MANGA || item.category == MediaCategory.NOVEL) "manga" else "anime"
    return "$name\nhttps://anilist.co/$section/$aniListId"
}

fun shareTitle(context: Context, item: MediaItem) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText(item))
    runCatching { context.startActivity(Intent.createChooser(send, "Share ${item.title}")) }
}
