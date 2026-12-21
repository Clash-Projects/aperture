package com.aperture.app.ui.screens.addon

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.aperture.app.data.addon.AddonSeriesDetail
import com.aperture.app.data.addon.AniListMediaMeta
import com.aperture.app.data.addon.StremioEpisodeItem
import com.aperture.app.data.addon.StremioMetaDetail
import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.ui.components.GlassPanel
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.screens.player.DEFAULT_EMBED_QUALITIES
import com.aperture.app.ui.screens.player.formatLanguageLabel
import com.aperture.app.ui.screens.player.formatQualityLabel
import com.aperture.app.ui.theme.ApertureColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddonDetailView(
    addonName: String,
    item: MediaItem,
    aniListMeta: AniListMediaMeta?,
    detail: AddonSeriesDetail?,
    stremioMeta: StremioMetaDetail? = null,
    selectedSeason: Int = 1,
    onSelectSeason: (Int) -> Unit = {},
    isStremioAddon: Boolean = false,
    isLoadingDetail: Boolean,
    matchStatus: AddonMatchStatus,
    preferredLanguage: String,
    preferredQuality: String,
    isResolvingPlayback: Boolean = false,
    resolvingEpisode: Int = 0,
    retryEpisode: Int = 1,
    playbackError: String? = null,
    hasFallbackEmbed: Boolean = false,
    onDismissPlaybackError: () -> Unit = {},
    onLaunchFallbackEmbed: () -> Unit = {},
    downloadingEpisode: Int = 0,
    downloadStatusMessage: String? = null,
    downloadedEpisodes: Set<Int> = emptySet(),
    onDismissDownloadStatus: () -> Unit = {},
    onDownloadEpisode: (Int) -> Unit = {},
    onSelectLanguage: (String) -> Unit,
    onSelectQuality: (String) -> Unit,
    onPlayEpisode: (Int) -> Unit,
    onBack: () -> Unit,
    bottomContentPadding: Dp = 44.dp,
) {
    BackHandler(onBack = onBack)
    var showAllEpisodes by remember(item.id, selectedSeason) { mutableStateOf(false) }

    val title = stremioMeta?.title?.ifBlank { item.title }
        ?: aniListMeta?.title?.ifBlank { item.title }
        ?: detail?.title?.ifBlank { item.title }
        ?: item.title
    val backdrop = stremioMeta?.backdropUrl?.ifBlank { item.backdropUrl }?.ifBlank { item.posterUrl }
        ?: aniListMeta?.backdropUrl?.ifBlank { detail?.backdropUrl.orEmpty() }?.ifBlank { item.backdropUrl }?.ifBlank { item.posterUrl }
        ?: detail?.backdropUrl?.ifBlank { item.backdropUrl }?.ifBlank { item.posterUrl }
        ?: item.backdropUrl.ifBlank { item.posterUrl }
    val poster = stremioMeta?.posterUrl?.ifBlank { item.posterUrl }
        ?: aniListMeta?.posterUrl?.ifBlank { detail?.posterUrl.orEmpty() }?.ifBlank { item.posterUrl }
        ?: detail?.posterUrl?.ifBlank { item.posterUrl }
        ?: item.posterUrl
    val description = stremioMeta?.description?.ifBlank { item.description }
        ?: aniListMeta?.description?.ifBlank { detail?.description.orEmpty() }?.ifBlank { item.description }
        ?: detail?.description?.ifBlank { item.description }
        ?: item.description
    val stremioSeasons = stremioMeta?.seasons.orEmpty()
    val stremioEpisodes: List<StremioEpisodeItem> = stremioSeasons[selectedSeason].orEmpty()
    val isStremioMovie = isStremioAddon && stremioSeasons.isEmpty() && item.category == MediaCategory.MOVIE
    val totalEpisodes = when {
        stremioEpisodes.isNotEmpty() -> stremioEpisodes.size
        isStremioMovie -> 1
        else -> maxOf(detail?.totalEpisodes ?: 1, aniListMeta?.episodes ?: 1).coerceAtLeast(1)
    }
    val genres = stremioMeta?.genres?.takeIf { it.isNotEmpty() }
        ?: aniListMeta?.genres?.takeIf { it.isNotEmpty() }
        ?: item.genres
    val ratingLabel = stremioMeta?.rating?.takeIf { it.isNotBlank() }
        ?: aniListMeta?.averageScore?.takeIf { it > 0 }?.let {
            String.format(Locale.US, "%.1f", it / 10.0)
        }
        ?: item.rating
    val yearOrSeason = buildString {
        if (!aniListMeta?.season.isNullOrBlank()) {
            append(aniListMeta!!.season.lowercase().replaceFirstChar { it.uppercase() })
            append(' ')
        }
        val yr = stremioMeta?.releaseYear?.takeIf { it.isNotBlank() }
            ?: aniListMeta?.seasonYear?.toString()
            ?: item.releaseYear
        if (yr.isNotBlank()) append(yr)
    }.trim()
    val statusLabel = when (aniListMeta?.status) {
        "RELEASING" -> "Airing"
        "FINISHED" -> "Finished"
        "NOT_YET_RELEASED" -> "Upcoming"
        else -> ""
    }
    val formatLabel = when {
        isStremioMovie -> "Movie"
        isStremioAddon && stremioSeasons.isNotEmpty() -> "${stremioSeasons.size} Season" + if (stremioSeasons.size > 1) "s" else ""
        aniListMeta?.format == "TV" -> "TV"
        aniListMeta?.format == "TV_SHORT" -> "Short"
        aniListMeta?.format == "MOVIE" -> "Movie"
        aniListMeta?.format == "OVA" -> "OVA"
        aniListMeta?.format == "ONA" -> "ONA"
        aniListMeta?.format == "SPECIAL" -> "Special"
        else -> ""
    }
    val studioLabel = aniListMeta?.studios?.firstOrNull().orEmpty()

    val availableLanguages = detail?.availableLanguages?.takeIf { it.isNotEmpty() }
        ?: listOf("sub", "dub")
    val availableQualities = detail?.availableQualities?.takeIf { it.isNotEmpty() }
        ?: DEFAULT_EMBED_QUALITIES

    val shortAddonName = addonName.substringBefore(' ').ifBlank { addonName }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ApertureColors.PureBlack),
        contentPadding = PaddingValues(bottom = bottomContentPadding),
    ) {
        item(key = "addon_detail_hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(352.dp),
            ) {
                if (backdrop.isNotBlank()) {
                    AsyncImage(
                        model = backdrop,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.62f),
                                0.42f to Color.Transparent,
                                0.78f to Color.Black.copy(alpha = 0.84f),
                                1.0f to ApertureColors.PureBlack,
                            ),
                        ),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("addon_detail_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = ApertureColors.AccentWhite,
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(end = 6.dp),
                    ) {
                        if (aniListMeta != null) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.Black.copy(alpha = 0.55f),
                                border = BorderStroke(0.75.dp, ApertureColors.GlassBorderSubtle),
                            ) {
                                Text(
                                    text = "AniList",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ApertureColors.TextSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.Black.copy(alpha = 0.55f),
                            border = BorderStroke(0.75.dp, ApertureColors.GlassBorder),
                        ) {
                            Text(
                                text = shortAddonName,
                                style = MaterialTheme.typography.labelMedium,
                                color = ApertureColors.TextPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Box(
                        modifier = Modifier
                            .width(106.dp)
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ApertureColors.CharcoalElevated)
                            .border(0.75.dp, ApertureColors.GlassBorderSubtle, RoundedCornerShape(14.dp)),
                    ) {
                        if (poster.isNotBlank()) {
                            AsyncImage(
                                model = poster,
                                contentDescription = title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = ApertureColors.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (aniListMeta?.romajiTitle?.isNotBlank() == true &&
                            !aniListMeta.romajiTitle.equals(title, ignoreCase = true)
                        ) {
                            Text(
                                text = aniListMeta.romajiTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = ApertureColors.TextTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (yearOrSeason.isNotBlank()) MetaPill(yearOrSeason)
                            if (ratingLabel.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = ApertureColors.CharcoalElevated,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Star,
                                            contentDescription = null,
                                            tint = Color(0xFFFBBF24),
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = ratingLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ApertureColors.TextPrimary,
                                        )
                                    }
                                }
                            }
                            if (formatLabel.isNotBlank()) MetaPill(formatLabel)
                            if (statusLabel.isNotBlank()) MetaPill(statusLabel)
                            MetaPill("$totalEpisodes Ep")
                        }
                        if (studioLabel.isNotBlank()) {
                            Text(
                                text = studioLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = ApertureColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        item(key = "addon_detail_actions") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = { onPlayEpisode(1) },
                        enabled = !isResolvingPlayback,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ApertureColors.AccentWhite,
                            contentColor = ApertureColors.PureBlack,
                            disabledContainerColor = ApertureColors.AccentWhite.copy(alpha = 0.72f),
                            disabledContentColor = ApertureColors.PureBlack,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 50.dp)
                            .apertureFocusRing(shape = RoundedCornerShape(14.dp))
                            .testTag("addon_detail_play_button"),
                    ) {
                        if (isResolvingPlayback) {
                            CircularProgressIndicator(
                                color = ApertureColors.PureBlack,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = if (resolvingEpisode > 0 && !isStremioMovie) {
                                    "Opening Ep $resolvingEpisode..."
                                } else {
                                    "Resolving streams..."
                                },
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.size(6.dp))
                            val firstEp = stremioEpisodes.firstOrNull()?.episode ?: 1
                            Text(
                                text = if (isStremioAddon) {
                                    if (isStremioMovie) "Watch Now" else "Play S$selectedSeason Ep $firstEp"
                                } else {
                                    buildString {
                                        append(if (totalEpisodes > 1) "Play Ep 1" else "Watch Now")
                                        append(" • ")
                                        append(formatLanguageLabel(preferredLanguage))
                                        append(" • ")
                                        append(formatQualityLabel(preferredQuality))
                                    }
                                },
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    val ep1Downloaded = 1 in downloadedEpisodes
                    val ep1Downloading = downloadingEpisode == 1
                    OutlinedButton(
                        onClick = { onDownloadEpisode(1) },
                        enabled = downloadingEpisode == 0,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            if (ep1Downloaded) Color(0xFF4ADE80).copy(alpha = 0.6f) else ApertureColors.GlassBorder,
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = ApertureColors.Charcoal,
                            contentColor = if (ep1Downloaded) Color(0xFF4ADE80) else ApertureColors.AccentWhite,
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .defaultMinSize(minWidth = 56.dp, minHeight = 50.dp)
                            .testTag("addon_detail_download_button"),
                    ) {
                        when {
                            ep1Downloading -> CircularProgressIndicator(
                                color = ApertureColors.AccentWhite,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                            ep1Downloaded -> Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Downloaded Ep 1",
                                modifier = Modifier.size(20.dp),
                            )
                            else -> Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = if (totalEpisodes > 1) "Download Ep 1" else "Download",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                if (!downloadStatusMessage.isNullOrBlank()) {
                    GlassPanel(
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("addon_detail_download_status"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (downloadingEpisode > 0) {
                                    CircularProgressIndicator(
                                        color = ApertureColors.AccentWhite,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(15.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = null,
                                        tint = ApertureColors.TextSecondary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Text(
                                    text = downloadStatusMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ApertureColors.TextPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(
                                onClick = onDismissDownloadStatus,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            ) {
                                Text("Dismiss", color = ApertureColors.TextSecondary)
                            }
                        }
                    }
                }

                if (!playbackError.isNullOrBlank()) {
                    GlassPanel(
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("addon_detail_playback_error"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = playbackError,
                                style = MaterialTheme.typography.bodySmall,
                                color = ApertureColors.TextPrimary,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(
                                    onClick = { onPlayEpisode(retryEpisode.coerceAtLeast(1)) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                ) {
                                    Text("Retry", color = ApertureColors.AccentWhite, fontWeight = FontWeight.SemiBold)
                                }
                                if (hasFallbackEmbed) {
                                    TextButton(
                                        onClick = onLaunchFallbackEmbed,
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("addon_detail_fallback_embed_button"),
                                    ) {
                                        Text("Try Embed", color = ApertureColors.TextSecondary)
                                    }
                                }
                                TextButton(
                                    onClick = onDismissPlaybackError,
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                ) {
                                    Text("Dismiss", color = ApertureColors.TextTertiary)
                                }
                            }
                        }
                    }
                }

                // Playback source status row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when {
                        isLoadingDetail || matchStatus == AddonMatchStatus.RESOLVING -> {
                            CircularProgressIndicator(
                                color = ApertureColors.AccentWhite,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Syncing episode details with $shortAddonName...",
                                style = MaterialTheme.typography.labelSmall,
                                color = ApertureColors.TextTertiary,
                            )
                        }
                        matchStatus == AddonMatchStatus.MATCHED -> {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF4ADE80)),
                            )
                            Text(
                                text = "Plays in Aperture Player • Matched with $shortAddonName",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFD1FAE5),
                            )
                        }
                        else -> {
                            Text(
                                text = "Plays in Aperture Player",
                                style = MaterialTheme.typography.labelSmall,
                                color = ApertureColors.TextTertiary,
                            )
                        }
                    }
                }

                // Language & Quality pickers in a clean glass card (shown for anime/multi-dub addons)
                if (!isStremioAddon) {
                    GlassPanel(shape = RoundedCornerShape(16.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Language",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ApertureColors.TextSecondary,
                                    modifier = Modifier.width(66.dp),
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(availableLanguages, key = { "lang_$it" }) { code ->
                                        val selected = preferredLanguage == code
                                        FilterChip(
                                            selected = selected,
                                            onClick = { onSelectLanguage(code) },
                                            label = { Text(formatLanguageLabel(code)) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = ApertureColors.AccentWhite,
                                                selectedLabelColor = ApertureColors.PureBlack,
                                                containerColor = ApertureColors.Charcoal,
                                                labelColor = ApertureColors.TextSecondary,
                                            ),
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .apertureFocusRing(shape = RoundedCornerShape(8.dp), borderWidth = 2.dp)
                                                .testTag("addon_detail_lang_$code"),
                                        )
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Quality",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ApertureColors.TextSecondary,
                                    modifier = Modifier.width(66.dp),
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(availableQualities, key = { "qual_$it" }) { q ->
                                        val selected = preferredQuality == q
                                        FilterChip(
                                            selected = selected,
                                            onClick = { onSelectQuality(q) },
                                            label = { Text(formatQualityLabel(q)) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = ApertureColors.AccentWhite,
                                                selectedLabelColor = ApertureColors.PureBlack,
                                                containerColor = ApertureColors.Charcoal,
                                                labelColor = ApertureColors.TextSecondary,
                                            ),
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .apertureFocusRing(shape = RoundedCornerShape(8.dp), borderWidth = 2.dp)
                                                .testTag("addon_detail_quality_$q"),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (genres.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        genres.forEach { genre ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = ApertureColors.Charcoal,
                                border = BorderStroke(0.75.dp, ApertureColors.GlassBorderSubtle),
                            ) {
                                Text(
                                    text = genre,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ApertureColors.TextSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }

                if (description.isNotBlank()) {
                    GlassPanel(shape = RoundedCornerShape(16.dp)) {
                        Text(
                            text = description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = ApertureColors.TextSecondary,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            }
        }

        if (!isStremioMovie) {
            item(key = "addon_detail_episodes") {
                val episodeEntries: List<Pair<Int, String>> = if (stremioEpisodes.isNotEmpty()) {
                    stremioEpisodes.map { it.episode to it.title }
                } else {
                    (1..totalEpisodes.coerceAtMost(200)).map { it to "Episode $it" }
                }
                val displayedEpisodes = if (showAllEpisodes || episodeEntries.size <= 24) {
                    episodeEntries
                } else {
                    episodeEntries.take(24)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Episodes",
                            style = MaterialTheme.typography.titleLarge,
                            color = ApertureColors.TextPrimary,
                        )
                        Text(
                            text = "Downloads saved to Aperture",
                            style = MaterialTheme.typography.labelSmall,
                            color = ApertureColors.TextTertiary,
                        )
                    }

                    if (stremioSeasons.size > 1) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(bottom = 4.dp),
                        ) {
                            items(stremioSeasons.keys.toList(), key = { "season_$it" }) { seasonNum ->
                                val selected = seasonNum == selectedSeason
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectSeason(seasonNum) },
                                    label = { Text("Season $seasonNum") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ApertureColors.AccentWhite,
                                        selectedLabelColor = ApertureColors.PureBlack,
                                        containerColor = ApertureColors.Charcoal,
                                        labelColor = ApertureColors.TextSecondary,
                                    ),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .apertureFocusRing(shape = RoundedCornerShape(8.dp), borderWidth = 2.dp)
                                        .testTag("addon_detail_season_$seasonNum"),
                                )
                            }
                        }
                    }

                    displayedEpisodes.forEach { (epNum, epTitle) ->
                        val isEpDownloaded = epNum in downloadedEpisodes
                        val isEpDownloading = downloadingEpisode == epNum
                        val isEpResolving = isResolvingPlayback && resolvingEpisode == epNum

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ApertureColors.Charcoal,
                            border = BorderStroke(0.75.dp, ApertureColors.GlassBorderSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .apertureFocusRing(shape = RoundedCornerShape(14.dp), borderWidth = 2.dp)
                                .clickable(enabled = !isResolvingPlayback) { onPlayEpisode(epNum) }
                                .testTag("addon_episode_$epNum"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 52.dp)
                                    .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(ApertureColors.CharcoalElevated),
                                    ) {
                                        if (isEpResolving) {
                                            CircularProgressIndicator(
                                                color = ApertureColors.AccentWhite,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                tint = ApertureColors.AccentWhite,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = if (stremioEpisodes.isNotEmpty() && !epTitle.equals("Episode $epNum", ignoreCase = true)) {
                                                "$epNum. $epTitle"
                                            } else {
                                                "Episode $epNum"
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = ApertureColors.TextPrimary,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = when {
                                                isEpResolving -> "Opening in Aperture Player..."
                                                isEpDownloaded -> "Saved in Downloads"
                                                isStremioAddon -> "Tap to stream in Aperture Player"
                                                else -> "Tap to play • ${formatLanguageLabel(preferredLanguage)}"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isEpDownloaded) Color(0xFF4ADE80) else ApertureColors.TextTertiary,
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { onDownloadEpisode(epNum) },
                                    enabled = downloadingEpisode == 0,
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                                        .testTag("addon_episode_download_$epNum"),
                                ) {
                                    when {
                                        isEpDownloading -> CircularProgressIndicator(
                                            color = ApertureColors.AccentWhite,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        isEpDownloaded -> Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "Episode $epNum downloaded",
                                            tint = Color(0xFF4ADE80),
                                            modifier = Modifier.size(20.dp),
                                        )
                                        else -> Icon(
                                            imageVector = Icons.Rounded.Download,
                                            contentDescription = "Download Episode $epNum",
                                            tint = ApertureColors.TextSecondary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (episodeEntries.size > 24) {
                        OutlinedButton(
                            onClick = { showAllEpisodes = !showAllEpisodes },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ApertureColors.GlassBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = ApertureColors.Charcoal,
                                contentColor = ApertureColors.TextPrimary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .apertureFocusRing(shape = RoundedCornerShape(14.dp))
                                .testTag("addon_episodes_toggle_all"),
                        ) {
                            Text(
                                text = if (showAllEpisodes) "Show fewer episodes" else "Show all (${episodeEntries.size})",
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaPill(label: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = ApertureColors.CharcoalElevated,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = ApertureColors.TextSecondary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}
