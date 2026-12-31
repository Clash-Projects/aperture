package com.aperture.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aperture.app.data.preferences.RememberedStreamMatcher
import com.aperture.app.data.preferences.RememberedStreamScope
import com.aperture.app.domain.model.ProviderResolutionResult
import com.aperture.app.domain.model.StreamSource
import com.aperture.app.ui.theme.ApertureColors

private data class AddonStreamGroup(
    val groupKey: String,
    val providerId: String,
    val providerName: String,
    val streams: List<StreamSource>,
)

/**
 * In-app themed bottom sheet listing playable streams grouped by addon/provider.
 * Features quick addon filter chips when multiple addons respond, collapsible
 * addon sections, and a top "Remember this for me" toggle so next time the user
 * presses Play on that exact title it launches their chosen stream automatically.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StreamSourcesPickerSheet(
    title: String,
    subtitle: String = "",
    isSeries: Boolean = false,
    isLoading: Boolean,
    results: List<ProviderResolutionResult>,
    errorMessage: String? = null,
    hasRememberedChoice: Boolean = false,
    savedLabel: String = "",
    savedScope: RememberedStreamScope? = null,
    onSelectStream: (providerId: String, providerName: String, stream: StreamSource, saveScope: RememberedStreamScope?) -> Unit,
    onForgetRemembered: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val isTv = LocalIsTv.current
    var rememberChoice by remember(hasRememberedChoice) { mutableStateOf(hasRememberedChoice) }
    var selectedSaveScope by remember(savedScope, isSeries) {
        mutableStateOf(
            when (savedScope) {
                RememberedStreamScope.ALL_SERIES,
                RememberedStreamScope.ALL_MOVIES,
                RememberedStreamScope.ALL_TITLES,
                RememberedStreamScope.TITLE,
                -> savedScope
                null -> RememberedStreamScope.TITLE
            },
        )
    }
    var selectedGroupKey by remember { mutableStateOf<String?>(null) }
    val collapsedGroups = remember { mutableStateMapOf<String, Boolean>() }

    val groupedEntries = remember(results) {
        val buckets = LinkedHashMap<String, Triple<String, String, MutableList<StreamSource>>>()
        for (res in results) {
            if (res.streams.isEmpty()) continue
            val displayName = res.providerName.ifBlank { res.providerId.ifBlank { "Addon" } }
            val key = res.providerId.ifBlank { displayName }
            val bucket = buckets.getOrPut(key) {
                Triple(res.providerId, displayName, mutableListOf())
            }
            bucket.third.addAll(res.streams)
        }
        buckets.entries.map { (key, triple) ->
            AddonStreamGroup(
                groupKey = key,
                providerId = triple.first,
                providerName = triple.second,
                streams = triple.third,
            )
        }
    }

    val totalStreams = remember(groupedEntries) { groupedEntries.sumOf { it.streams.size } }
    val activeFilterKey = selectedGroupKey?.takeIf { key -> groupedEntries.any { it.groupKey == key } }
    val visibleGroups = remember(groupedEntries, activeFilterKey) {
        if (activeFilterKey == null) groupedEntries else groupedEntries.filter { it.groupKey == activeFilterKey }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = ApertureColors.Charcoal,
        contentColor = ApertureColors.TextPrimary,
        dragHandle = if (isTv) null else {
            { BottomSheetDefaults.DragHandle(color = ApertureColors.TextTertiary.copy(alpha = 0.42f)) }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .align(Alignment.CenterHorizontally)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = if (isTv) 18.dp else 10.dp)
                .testTag("stream_sources_picker_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = ApertureColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val combinedSubtitle = buildList {
                        if (subtitle.isNotBlank()) add(subtitle)
                        if (groupedEntries.isNotEmpty()) {
                            val addonLabel = if (groupedEntries.size == 1) "1 addon" else "${groupedEntries.size} addons"
                            val streamLabel = if (totalStreams == 1) "1 stream" else "$totalStreams streams"
                            add("$streamLabel · $addonLabel")
                        } else if (isLoading) {
                            add("Checking addons…")
                        }
                    }.joinToString(" • ")
                    if (combinedSubtitle.isNotBlank()) {
                        Text(
                            text = combinedSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = ApertureColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (hasRememberedChoice) {
                    TextButton(
                        onClick = onForgetRemembered,
                        modifier = Modifier.apertureFocusRing(shape = CircleShape),
                    ) {
                        Text("Forget saved", color = ApertureColors.TextSecondary)
                    }
                }
            }

            // Top "Remember language & quality" toggle bar with scope selector
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (rememberChoice) ApertureColors.AccentWhite.copy(alpha = 0.14f) else ApertureColors.CharcoalElevated.copy(alpha = 0.65f),
                border = BorderStroke(
                    width = 0.75.dp,
                    color = if (rememberChoice) ApertureColors.AccentWhite.copy(alpha = 0.34f) else ApertureColors.GlassBorderSubtle,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("stream_remember_toggle"),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .apertureFocusRing(shape = RoundedCornerShape(16.dp))
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { rememberChoice = !rememberChoice }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = if (rememberChoice) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = null,
                                tint = ApertureColors.TextPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                            Column {
                                Text(
                                    text = "Save language & quality",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ApertureColors.TextPrimary,
                                )
                                val helperText = when {
                                    rememberChoice && selectedSaveScope == RememberedStreamScope.ALL_TITLES ->
                                        "Auto-plays same language & quality for all movies & series"
                                    rememberChoice && selectedSaveScope == RememberedStreamScope.ALL_SERIES ->
                                        "Auto-plays same language & quality for all series"
                                    rememberChoice && selectedSaveScope == RememberedStreamScope.ALL_MOVIES ->
                                        "Auto-plays same language & quality for all movies"
                                    rememberChoice ->
                                        if (isSeries) "Auto-plays same language & quality for all episodes of this series"
                                        else "Auto-plays this stream next time for this movie"
                                    hasRememberedChoice && savedLabel.isNotBlank() -> {
                                        val scopeTag = when (savedScope) {
                                            RememberedStreamScope.ALL_SERIES -> "all series"
                                            RememberedStreamScope.ALL_MOVIES -> "all movies"
                                            RememberedStreamScope.ALL_TITLES -> "movies & series"
                                            else -> "this title"
                                        }
                                        "Saved for $scopeTag: $savedLabel"
                                    }
                                    else ->
                                        "Remember your chosen language & quality next time (change in Sources)"
                                }
                                Text(
                                    text = helperText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ApertureColors.TextTertiary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        ApertureSwitch(
                            checked = rememberChoice,
                            onCheckedChange = null,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.Black,
                                checkedTrackColor = Color.White,
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = Color.White.copy(alpha = 0.2f),
                            ),
                        )
                    }

                    if (rememberChoice) {
                        val categoryScope = if (isSeries) RememberedStreamScope.ALL_SERIES else RememberedStreamScope.ALL_MOVIES
                        val categoryLabel = if (isSeries) "All series" else "All movies"
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                        ) {
                            listOf(
                                RememberedStreamScope.TITLE to "This title",
                                categoryScope to categoryLabel,
                                RememberedStreamScope.ALL_TITLES to "Movies & series",
                            ).forEach { (scope, label) ->
                                val selected = selectedSaveScope == scope
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedSaveScope = scope },
                                    label = { Text(label, maxLines = 1) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color.White.copy(alpha = 0.24f),
                                        selectedLabelColor = Color.White,
                                        containerColor = Color.White.copy(alpha = 0.06f),
                                        labelColor = ApertureColors.TextSecondary,
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = Color.White.copy(alpha = 0.14f),
                                        selectedBorderColor = Color.White.copy(alpha = 0.4f),
                                    ),
                                    modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(8.dp)),
                                )
                            }
                        }
                    }
                }
            }

            if (groupedEntries.size > 1) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    item(key = "filter_all") {
                        FilterChip(
                            selected = activeFilterKey == null,
                            onClick = { selectedGroupKey = null },
                            label = { Text("All ($totalStreams)", maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color.White.copy(alpha = 0.20f),
                                selectedLabelColor = Color.White,
                                containerColor = Color.White.copy(alpha = 0.06f),
                                labelColor = ApertureColors.TextSecondary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = activeFilterKey == null,
                                borderColor = Color.White.copy(alpha = 0.14f),
                                selectedBorderColor = Color.White.copy(alpha = 0.36f),
                            ),
                            modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(8.dp)),
                        )
                    }
                    items(
                        items = groupedEntries,
                        key = { "chip_${it.groupKey}" },
                    ) { group ->
                        val selected = activeFilterKey == group.groupKey
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectedGroupKey = if (selected) null else group.groupKey
                                collapsedGroups[group.groupKey] = false
                            },
                            label = {
                                Text(
                                    text = "${group.providerName} (${group.streams.size})",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color.White.copy(alpha = 0.20f),
                                selectedLabelColor = Color.White,
                                containerColor = Color.White.copy(alpha = 0.06f),
                                labelColor = ApertureColors.TextSecondary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = Color.White.copy(alpha = 0.14f),
                                selectedBorderColor = Color.White.copy(alpha = 0.36f),
                            ),
                            modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(8.dp)),
                        )
                    }
                }
            }

            when {
                isLoading && groupedEntries.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ApertureLoadingIndicator(size = 34.dp, color = ApertureColors.AccentWhite, strokeWidth = 2.2.dp)
                            Text(
                                text = "Checking your addons for streams…",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                                color = ApertureColors.TextPrimary,
                            )
                            Text(
                                text = "Confirmed streams will appear here automatically.",
                                style = MaterialTheme.typography.labelSmall,
                                color = ApertureColors.TextTertiary,
                            )
                        }
                    }
                }

                !isLoading && groupedEntries.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = errorMessage?.takeIf { it.isNotBlank() }
                                ?: "No playable streams found. Check your enabled addons in Settings → Addons.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ApertureColors.TextSecondary,
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp),
                    ) {
                        if (isLoading) {
                            item(key = "stream_still_loading") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                ) {
                                    ApertureLoadingIndicator(
                                        size = 15.dp,
                                        color = ApertureColors.AccentWhite,
                                        strokeWidth = 2.dp,
                                    )
                                    Text(
                                        text = "$totalStreams confirmed · checking other addons…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ApertureColors.TextSecondary,
                                    )
                                }
                            }
                        }

                        visibleGroups.forEachIndexed { groupIdx, group ->
                            val isCollapsed = activeFilterKey == null && (collapsedGroups[group.groupKey] == true)
                            item(key = "header_${group.groupKey}") {
                                val headerShape = RoundedCornerShape(12.dp)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = if (groupIdx > 0) 6.dp else 0.dp)
                                        .apertureFocusRing(shape = headerShape)
                                        .clip(headerShape)
                                        .background(ApertureColors.CharcoalElevated.copy(alpha = 0.72f))
                                        .clickable(enabled = activeFilterKey == null) {
                                            collapsedGroups[group.groupKey] = !isCollapsed
                                        }
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Extension,
                                            contentDescription = null,
                                            tint = ApertureColors.TextPrimary.copy(alpha = 0.85f),
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = group.providerName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ApertureColors.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = ApertureColors.TextPrimary.copy(alpha = 0.12f),
                                        ) {
                                            Text(
                                                text = if (group.streams.size == 1) "1 stream" else "${group.streams.size} streams",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Medium,
                                                color = ApertureColors.TextPrimary.copy(alpha = 0.9f),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            )
                                        }
                                        if (activeFilterKey == null) {
                                            Icon(
                                                imageVector = if (isCollapsed) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                                                contentDescription = if (isCollapsed) "Expand" else "Collapse",
                                                tint = ApertureColors.TextSecondary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            if (!isCollapsed) {
                                itemsIndexed(
                                    items = group.streams,
                                    key = { idx, st -> "stream_${group.groupKey}_${st.id}_$idx" },
                                ) { _, stream ->
                                    val rowShape = RoundedCornerShape(16.dp)
                                    val detectedRes = RememberedStreamMatcher.extractResolution(stream)
                                    val detectedLang = RememberedStreamMatcher.displayLanguage(
                                        RememberedStreamMatcher.extractLanguage(stream),
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 6.dp)
                                            .apertureFocusRing(shape = rowShape)
                                            .clip(rowShape)
                                            .background(Color.White.copy(alpha = 0.05f))
                                            .clickable {
                                                val scopeToSave = if (rememberChoice) selectedSaveScope else null
                                                onSelectStream(group.providerId, group.providerName, stream, scopeToSave)
                                            }
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (detectedRes >= 2160) Color(0xFF38BDF8).copy(alpha = 0.24f) else Color.White.copy(alpha = 0.14f),
                                        ) {
                                            Text(
                                                text = when {
                                                    detectedRes >= 2160 -> "4K"
                                                    detectedRes >= 1080 -> "1080p"
                                                    detectedRes >= 720 -> "720p"
                                                    detectedRes > 0 -> "${detectedRes}p"
                                                    else -> "HD"
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (detectedRes >= 2160) Color(0xFF0284C7) else ApertureColors.TextPrimary,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = stream.qualityLabel.ifBlank { stream.label.ifBlank { group.providerName } },
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = ApertureColors.TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val meta = listOf(
                                                detectedLang,
                                                stream.format,
                                                stream.codec.takeIf { it.isNotBlank() }.orEmpty(),
                                            ).filter { it.isNotBlank() }.distinct().joinToString(" · ")
                                            if (meta.isNotBlank()) {
                                                Text(
                                                    text = meta,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ApertureColors.TextTertiary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = "Play stream",
                                            tint = ApertureColors.TextPrimary,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                            }
                        }

                        if (isLoading) {
                            item(key = "still_loading") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ApertureLoadingIndicator(size = 18.dp, color = ApertureColors.AccentWhite, strokeWidth = 2.dp)
                                    Text(
                                        text = "  Checking more addons…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ApertureColors.TextSecondary,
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
