package com.aperture.app.ui.screens.ios

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aperture.app.data.local.WatchProgressEntity
import com.aperture.app.data.remote.MediaApiConfig
import com.aperture.app.domain.model.HomeFeed
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.ui.components.ApertureBrandMark
import com.aperture.app.ui.components.ApertureLoadingIndicator
import com.aperture.app.ui.components.ErrorStateView
import com.aperture.app.ui.components.aperturePressScale
import com.aperture.app.ui.screens.search.SearchSortOption
import com.aperture.app.ui.screens.search.SearchTargetKind
import com.aperture.app.ui.screens.search.SearchUiState
import com.aperture.app.ui.theme.ApertureColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class IosPastelSet(
    val pinkBg: Color,
    val pinkIcon: Color,
    val skyBg: Color,
    val skyIcon: Color,
    val lavenderBg: Color,
    val lavenderIcon: Color,
    val topResultBg: Color,
)

@Composable
private fun rememberIosPastels(): IosPastelSet {
    val isLight = ApertureColors.IsLight
    return remember(isLight) {
        if (isLight) {
            IosPastelSet(
                pinkBg = Color(0xFFFFD0D5),
                pinkIcon = Color(0xFF1A1518),
                skyBg = Color(0xFFC6EEF5),
                skyIcon = Color(0xFF111C20),
                lavenderBg = Color(0xFFD0D4FF),
                lavenderIcon = Color(0xFF141522),
                topResultBg = Color(0xFFCFECEF),
            )
        } else {
            IosPastelSet(
                pinkBg = Color(0xFF3E2128),
                pinkIcon = Color(0xFFFFB5C0),
                skyBg = Color(0xFF19323C),
                skyIcon = Color(0xFF9BE6F7),
                lavenderBg = Color(0xFF272545),
                lavenderIcon = Color(0xFFC8C1FA),
                topResultBg = Color(0xFF1B3036),
            )
        }
    }
}

@Composable
internal fun IosPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLight = ApertureColors.IsLight
    val bg = when {
        selected && isLight -> Color(0xFF111216)
        selected -> ApertureColors.AccentWhite
        isLight -> Color(0xFFECEEF2)
        else -> Color(0xFF1E1E24)
    }
    val fg = when {
        selected && isLight -> Color.White
        selected -> ApertureColors.OnAccent
        else -> ApertureColors.TextPrimary
    }
    val interaction = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(36.dp)
            .aperturePressScale(interactionSource = interaction, pressedScale = 0.94f)
            .clip(CircleShape)
            .background(bg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontSize = 13.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
internal fun IosSectionHeader(
    overline: String? = null,
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val isLight = ApertureColors.IsLight
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            if (!overline.isNullOrBlank()) {
                Text(
                    text = overline.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.5.sp,
                    letterSpacing = 0.8.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ApertureColors.TextTertiary,
                    maxLines = 1,
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = ApertureColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isLight) Color(0xFFECEEF2) else Color.White.copy(alpha = 0.10f))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = ApertureColors.TextPrimary,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun mediaMetaLine(item: MediaItem): String = listOfNotNull(
    item.releaseYear.takeIf { it.isNotBlank() },
    item.category.label.takeIf { it.isNotBlank() && it != "All" },
    item.rating.takeIf { it.isNotBlank() }?.let { "★ $it" },
).joinToString(" · ")

private fun formatResumeSubtitle(entry: WatchProgressEntity): String =
    if (entry.season > 0 && entry.episode > 0) "S${entry.season} E${entry.episode}" else "Resume"

/**
 * Clean airy/OLED Home screen featuring greeting header, 3-up pastel Quick Access cards,
 * pill filters, and clean rounded horizontal carousels with titles below artwork.
 */
@Composable
fun IosHomeContent(
    addonName: String,
    logoRes: Int?,
    logoUrl: String,
    feed: HomeFeed?,
    isLoading: Boolean,
    error: String?,
    filterChips: List<String>,
    selectedFilter: String,
    filteredItems: List<MediaItem>,
    isLoadingFilter: Boolean,
    continueWatching: List<WatchProgressEntity>,
    recentlyWatched: List<MediaItem>,
    watchlist: List<MediaItem>,
    onSelectFilter: (String) -> Unit,
    onSourceClick: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
    onMediaClick: (MediaItem) -> Unit,
    onResumeClick: (WatchProgressEntity) -> Unit,
) {
    val isLight = ApertureColors.IsLight
    val pastels = rememberIosPastels()
    val listState = rememberLazyListState()
    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Welcome back"
        }
    }
    val dateText = remember {
        SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date())
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(ApertureColors.PureBlack),
        contentPadding = PaddingValues(bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        // 1) Greeting Header + inline brand mark + circular settings gear
        item(key = "ios_home_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        ApertureBrandMark(iconSize = 36.dp, showText = false)
                        Column {
                            Text(
                                text = greeting,
                                style = MaterialTheme.typography.headlineMedium,
                                fontSize = 25.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = ApertureColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = dateText,
                                style = MaterialTheme.typography.bodySmall,
                                color = ApertureColors.TextTertiary,
                                maxLines = 1,
                            )
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (isLight) Color(0xFFECEEF2) else Color.White.copy(alpha = 0.10f))
                            .clickable(onClick = onOpenSettings)
                            .testTag("ios_home_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings",
                            tint = ApertureColors.TextPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                // 2) Quick Access header + compact source switcher + 3-up pastel cards
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Quick Access",
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = ApertureColors.TextPrimary,
                        )
                        IosSourcePill(
                            addonName = addonName.ifBlank { "Choose source" },
                            logoRes = logoRes,
                            logoUrl = logoUrl,
                            onClick = onSourceClick,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        IosQuickAccessCard(
                            icon = Icons.Rounded.Favorite,
                            title = "Watchlist",
                            subtitle = "${watchlist.size} saved",
                            bgColor = pastels.pinkBg,
                            iconTint = pastels.pinkIcon,
                            onClick = onOpenLibrary,
                            modifier = Modifier.weight(1f),
                        )
                        IosQuickAccessCard(
                            icon = Icons.Rounded.PlayArrow,
                            title = "Continue",
                            subtitle = "${continueWatching.size} active",
                            bgColor = pastels.skyBg,
                            iconTint = pastels.skyIcon,
                            onClick = onOpenLibrary,
                            modifier = Modifier.weight(1f),
                        )
                        IosQuickAccessCard(
                            icon = Icons.Rounded.Schedule,
                            title = "History",
                            subtitle = "${recentlyWatched.size} played",
                            bgColor = pastels.lavenderBg,
                            iconTint = pastels.lavenderIcon,
                            onClick = onOpenLibrary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // 3) Pill category filter chips
        if (filterChips.size > 1) {
            item(key = "ios_home_chips") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filterChips, key = { "ios_chip_$it" }) { chip ->
                        IosPillChip(
                            label = chip,
                            selected = selectedFilter == chip,
                            onClick = { onSelectFilter(chip) },
                        )
                    }
                }
            }
        }

        // 4) Filtered grid or horizontal carousels
        if (selectedFilter != "All") {
            item(key = "ios_filtered_header") {
                IosSectionHeader(
                    overline = "Filtered",
                    title = selectedFilter,
                )
            }
            if (isLoadingFilter) {
                item(key = "ios_filter_loading") {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        ApertureLoadingIndicator(size = 28.dp, color = ApertureColors.AccentWhite)
                    }
                }
            } else {
                itemsIndexed(filteredItems.chunked(2), key = { idx, _ -> "ios_flt_$idx" }) { _, pair ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        pair.forEach { item ->
                            IosMediaCard(
                                title = item.title,
                                subtitle = mediaMetaLine(item),
                                imageUrl = item.posterUrl.ifBlank { item.backdropUrl },
                                onClick = { onMediaClick(item) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else {
            if (continueWatching.isNotEmpty()) {
                item(key = "ios_continue") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        IosSectionHeader(overline = "Jump back in", title = "Continue Watching")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(continueWatching, key = { "ios_cw_${it.key}" }) { entry ->
                                val progress = if (entry.durationMs > 0L) {
                                    (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
                                } else 0f
                                IosMediaCard(
                                    title = entry.title,
                                    subtitle = formatResumeSubtitle(entry),
                                    imageUrl = entry.posterUrl.ifBlank { entry.backdropUrl },
                                    progress = progress,
                                    onClick = { onResumeClick(entry) },
                                    modifier = Modifier.width(138.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (feed != null && feed.featuredBanners.isNotEmpty()) {
                item(key = "ios_featured") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        IosSectionHeader(overline = "Top picks", title = "Featured")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(feed.featuredBanners.take(12), key = { "ios_feat_${it.id}" }) { item ->
                                IosMediaCard(
                                    title = item.title,
                                    subtitle = mediaMetaLine(item),
                                    imageUrl = item.posterUrl.ifBlank { item.backdropUrl },
                                    onClick = { onMediaClick(item) },
                                    modifier = Modifier.width(142.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (recentlyWatched.isNotEmpty()) {
                item(key = "ios_recent") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        IosSectionHeader(overline = "Your activity", title = "Recently Watched")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(recentlyWatched.take(12), key = { "ios_rec_${it.id}" }) { item ->
                                IosMediaCard(
                                    title = item.title,
                                    subtitle = mediaMetaLine(item),
                                    imageUrl = item.posterUrl.ifBlank { item.backdropUrl },
                                    onClick = { onMediaClick(item) },
                                    modifier = Modifier.width(134.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (feed != null) {
                feed.sections.forEachIndexed { idx, section ->
                    if (section.items.isNotEmpty()) {
                        item(key = "ios_sec_${idx}_${section.title}") {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                IosSectionHeader(
                                    overline = if (idx == 0) "Trending now" else "Curated",
                                    title = section.title,
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    itemsIndexed(section.items, key = { i, m -> "ios_s${idx}_${i}_${m.id}" }) { _, item ->
                                        IosMediaCard(
                                            title = item.title,
                                            subtitle = mediaMetaLine(item),
                                            imageUrl = item.posterUrl.ifBlank { item.backdropUrl },
                                            onClick = { onMediaClick(item) },
                                            modifier = Modifier.width(134.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (isLoading) {
                item(key = "ios_home_loading") {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        ApertureLoadingIndicator(size = 32.dp, color = ApertureColors.AccentWhite)
                    }
                }
            } else if (!error.isNullOrBlank()) {
                item(key = "ios_home_error") {
                    ErrorStateView(message = error, onRetry = onRetry)
                }
            }
        }
    }
}

@Composable
private fun IosSourcePill(
    addonName: String,
    logoRes: Int?,
    logoUrl: String,
    onClick: () -> Unit,
) {
    val isLight = ApertureColors.IsLight
    val pillBg = if (isLight) Color(0xFFECEEF2) else Color.White.copy(alpha = 0.10f)
    Row(
        modifier = Modifier
            .height(34.dp)
            .clip(CircleShape)
            .background(pillBg)
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val logo = logoUrl.ifBlank { null } ?: logoRes
        if (logo != null) {
            AsyncImage(
                model = logo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape),
            )
        }
        Text(
            text = addonName,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = ApertureColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            tint = ApertureColors.TextSecondary,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun IosQuickAccessCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    bgColor: Color,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLight = ApertureColors.IsLight
    val textColor = if (isLight) Color(0xFF121318) else Color.White
    val subColor = if (isLight) Color(0xFF121318).copy(alpha = 0.60f) else Color.White.copy(alpha = 0.64f)
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .aperturePressScale(interactionSource = interaction, pressedScale = 0.95f)
            .clip(RoundedCornerShape(18.dp))
            .background(bgColor)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = iconTint,
                modifier = Modifier.size(22.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.sp,
                color = subColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun IosMediaCard(
    title: String,
    subtitle: String,
    imageUrl: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    progress: Float? = null,
) {
    val isLight = ApertureColors.IsLight
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .aperturePressScale(interactionSource = interaction, pressedScale = 0.96f)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.95f)
                .shadow(
                    elevation = if (isLight) 4.dp else 0.dp,
                    shape = RoundedCornerShape(14.dp),
                    ambientColor = Color.Black.copy(alpha = 0.14f),
                    spotColor = Color.Black.copy(alpha = 0.18f),
                )
                .clip(RoundedCornerShape(14.dp))
                .background(ApertureColors.CharcoalElevated),
        ) {
            AsyncImage(
                model = imageUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (progress != null && progress > 0f) {
                LinearProgressIndicator(
                    progress = { progress },
                    color = ApertureColors.AccentWhite,
                    trackColor = Color.Black.copy(alpha = 0.35f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = ApertureColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.5.sp,
                    color = ApertureColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Clean airy/OLED Search screen featuring flat pill search bar, solid-inverted filter chips,
 * pastel Top Result hero card, and compact thumbnail list rows.
 */
@Composable
fun IosSearchContent(
    state: SearchUiState,
    recentSearches: List<String>,
    popularSuggestions: List<String>,
    availableGenres: List<String>,
    showCategoryChips: Boolean,
    categories: List<MediaApiConfig.SubjectType>,
    hasVoiceSearch: Boolean,
    onVoiceSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onSelectCategory: (MediaApiConfig.SubjectType) -> Unit,
    onSelectGenre: (String) -> Unit,
    onClearRecent: () -> Unit,
    onItemClick: (MediaItem) -> Unit,
    onLoadMore: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val isLight = ApertureColors.IsLight
    val pastels = rememberIosPastels()
    val listState = rememberLazyListState()
    val searchBg = if (isLight) Color(0xFFECEEF2) else Color(0xFF1C1C22)

    val liveSuggestions = remember(
        state.query,
        state.typeaheadSuggestions,
        state.displayedResults,
        recentSearches,
        popularSuggestions,
        state.trendingTitles,
    ) {
        val q = state.query.trim()
        if (q.isEmpty()) emptyList()
        else {
            val fromResults = state.displayedResults.map { it.title }
            val fromLocal = (recentSearches + popularSuggestions + state.trendingTitles.map { it.title })
                .filter { it.contains(q, ignoreCase = true) }
            (state.typeaheadSuggestions + fromResults + fromLocal)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }
                .take(8)
        }
    }

    val shouldLoadMore by remember(state.displayedResults.size, state.hasMore, state.isLoadingMore) {
        derivedStateOf {
            state.hasMore && !state.isLoadingMore &&
                (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= listState.layoutInfo.totalItemsCount - 4
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore && state.displayedResults.isNotEmpty()) onLoadMore()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ApertureColors.PureBlack)
            .statusBarsPadding(),
    ) {
        // 1) Flat rounded pill search bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .height(48.dp)
                .clip(CircleShape)
                .background(searchBg)
                .padding(horizontal = 16.dp)
                .testTag("search_input"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = ApertureColors.TextSecondary,
                modifier = Modifier.size(20.dp),
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (state.query.isEmpty()) {
                    Text(
                        text = if (state.activeAddonName.isNotBlank()) "Search ${state.activeAddonName}" else "Search movies, shows, anime",
                        style = MaterialTheme.typography.bodyLarge,
                        color = ApertureColors.TextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = ApertureColors.TextPrimary,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    cursorBrush = SolidColor(ApertureColors.AccentWhite),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (state.query.isNotEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (isLight) Color(0xFF8E93A0) else Color.White.copy(alpha = 0.24f))
                        .clickable { onQueryChange("") },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Clear,
                        contentDescription = "Clear",
                        tint = if (isLight) Color.White else Color.Black,
                        modifier = Modifier.size(14.dp),
                    )
                }
            } else if (hasVoiceSearch) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = "Voice search",
                    tint = ApertureColors.TextSecondary,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable(onClick = onVoiceSearch),
                )
            }
        }

        if (state.isLoading && state.displayedResults.isNotEmpty()) {
            LinearProgressIndicator(
                color = ApertureColors.AccentWhite,
                trackColor = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .padding(horizontal = 24.dp),
            )
        }

        // 2) Horizontal solid-inverted pill category chips
        if (showCategoryChips) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(categories, key = { it.name }) { cat ->
                    IosPillChip(
                        label = cat.label,
                        selected = state.selectedCategory == cat,
                        onClick = { onSelectCategory(cat) },
                    )
                }
                if (state.rawResults.isNotEmpty()) {
                    itemsIndexed(availableGenres.take(6), key = { i, g -> "ig_${i}_$g" }) { _, genre ->
                        IosPillChip(
                            label = genre,
                            selected = state.selectedGenre == genre,
                            onClick = { onSelectGenre(genre) },
                        )
                    }
                }
            }
        }

        if (liveSuggestions.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(liveSuggestions, key = { i, s -> "isug_${i}_$s" }) { _, suggestion ->
                    IosPillChip(
                        label = suggestion,
                        selected = false,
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
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text("No active addon selected", style = MaterialTheme.typography.titleMedium, color = ApertureColors.TextPrimary)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onOpenSettings) { Text("Open Settings") }
                }
            }
            !state.hasSearched && state.query.isBlank() -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 10.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    if (recentSearches.isNotEmpty()) {
                        item(key = "ios_recent_searches") {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                IosSectionHeader(
                                    title = "Recent",
                                    actionLabel = "Clear",
                                    onAction = onClearRecent,
                                )
                                recentSearches.take(6).forEach { term ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onQueryChange(term)
                                                onSubmitSearch()
                                            }
                                            .padding(horizontal = 20.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.History,
                                            contentDescription = null,
                                            tint = ApertureColors.TextTertiary,
                                            modifier = Modifier.size(19.dp),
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

                    item(key = "ios_popular_terms") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            IosSectionHeader(title = "Popular searches")
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(popularSuggestions, key = { "pop_$it" }) { term ->
                                    IosPillChip(
                                        label = term,
                                        selected = false,
                                        onClick = {
                                            onQueryChange(term)
                                            onSubmitSearch()
                                        },
                                    )
                                }
                            }
                        }
                    }

                    if (state.trendingTitles.isNotEmpty()) {
                        item(key = "ios_trending_search") {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                IosSectionHeader(overline = "Trending", title = "New & Popular")
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(state.trendingTitles.take(12), key = { "itrend_${it.id}" }) { item ->
                                        IosMediaCard(
                                            title = item.title,
                                            subtitle = mediaMetaLine(item),
                                            imageUrl = item.posterUrl.ifBlank { item.backdropUrl },
                                            onClick = { onItemClick(item) },
                                            modifier = Modifier.width(134.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            state.isLoading && state.displayedResults.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ApertureLoadingIndicator(size = 36.dp, color = ApertureColors.AccentWhite)
                }
            }
            state.error != null && state.displayedResults.isEmpty() -> {
                ErrorStateView(message = state.error, onRetry = onSubmitSearch)
            }
            state.displayedResults.isEmpty() -> {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No results found for \"${state.query}\"",
                        style = MaterialTheme.typography.bodyLarge,
                        color = ApertureColors.TextSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            else -> {
                val topResult = state.displayedResults.first()
                val restResults = state.displayedResults.drop(1)
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // Top Result tinted pastel hero card
                    item(key = "ios_top_result") {
                        val cardTextColor = if (isLight) Color(0xFF0E1418) else Color.White
                        val cardSubColor = if (isLight) Color(0xFF0E1418).copy(alpha = 0.65f) else Color.White.copy(alpha = 0.68f)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(pastels.topResultBg)
                                .clickable { onItemClick(topResult) }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            AsyncImage(
                                model = topResult.posterUrl.ifBlank { topResult.backdropUrl },
                                contentDescription = topResult.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(ApertureColors.CharcoalElevated),
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Top Result",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cardSubColor,
                                )
                                Text(
                                    text = topResult.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = cardTextColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val meta = mediaMetaLine(topResult)
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cardSubColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                    }

                    if (restResults.isNotEmpty()) {
                        item(key = "ios_results_hdr") {
                            IosSectionHeader(
                                title = "Results",
                                actionLabel = "${state.displayedResults.size} found",
                                onAction = {},
                                modifier = Modifier.padding(bottom = 6.dp),
                            )
                        }
                        itemsIndexed(restResults, key = { i, item -> "ios_res_${i}_${item.id}" }) { _, item ->
                            IosCompactListRow(
                                title = item.title,
                                subtitle = mediaMetaLine(item),
                                imageUrl = item.posterUrl.ifBlank { item.backdropUrl },
                                onClick = { onItemClick(item) },
                            )
                        }
                    }

                    if (state.isLoadingMore) {
                        item(key = "ios_search_more") {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                ApertureLoadingIndicator(size = 24.dp, color = ApertureColors.AccentWhite)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun IosCompactListRow(
    title: String,
    subtitle: String,
    imageUrl: String,
    onClick: () -> Unit,
    trailingIcon: ImageVector = Icons.Rounded.MoreHoriz,
    modifier: Modifier = Modifier,
) {
    val isLight = ApertureColors.IsLight
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AsyncImage(
            model = imageUrl,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(ApertureColors.CharcoalElevated),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = ApertureColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(if (isLight) Color(0xFFECEEF2) else Color.White.copy(alpha = 0.08f)),
        ) {
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = ApertureColors.TextSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
