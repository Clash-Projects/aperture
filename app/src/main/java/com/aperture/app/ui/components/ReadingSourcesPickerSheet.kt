package com.aperture.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Translate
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
import com.aperture.app.data.preferences.RememberedReadingMatcher
import com.aperture.app.data.preferences.RememberedReadingScope
import com.aperture.app.ui.screens.addon.MangaSourceOption
import com.aperture.app.ui.theme.ApertureColors

/**
 * In-app themed bottom sheet listing every matching manga/novel addon source and language
 * (modeled after [StreamSourcesPickerSheet] for movies & series).
 * Lets the user pick their preferred addon + language right before reading, and optionally
 * save that preference for the whole manga/novel or as a global default (still editable
 * anytime from Sources or Settings).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReadingSourcesPickerSheet(
    title: String,
    subtitle: String = "",
    isNovel: Boolean = false,
    isLoading: Boolean,
    sources: List<MangaSourceOption>,
    errorMessage: String? = null,
    initialLanguage: String = "all",
    hasRememberedChoice: Boolean = false,
    savedLabel: String = "",
    savedScope: RememberedReadingScope? = null,
    savedSourceKey: String = "",
    savedLanguage: String = "",
    onSelectSource: (sourceKey: String, languageCode: String, saveScope: RememberedReadingScope?) -> Unit,
    onForgetRemembered: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val isTv = LocalIsTv.current
    var rememberChoice by remember(hasRememberedChoice) { mutableStateOf(hasRememberedChoice) }
    var selectedSaveScope by remember(savedScope, isNovel) {
        mutableStateOf(savedScope ?: RememberedReadingScope.TITLE)
    }

    val allLanguages = remember(sources) {
        sources.flatMap { src ->
            src.detail.episodes.mapNotNull { ep ->
                ep.language.trim().lowercase().takeIf(String::isNotBlank)
            }
        }.distinct().sorted()
    }

    var selectedLang by remember(initialLanguage, allLanguages) {
        val clean = RememberedReadingMatcher.normalizeLanguage(initialLanguage)
        mutableStateOf(if (clean == "all" || clean in allLanguages) clean else "all")
    }

    val unitWord = if (isNovel) "novel" else "manga"
    val unitPlural = if (isNovel) "novels" else "manga"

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
                .testTag("reading_sources_picker_sheet"),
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
                        if (sources.isNotEmpty()) {
                            val srcLabel = if (sources.size == 1) "1 addon source" else "${sources.size} addon sources"
                            add(srcLabel)
                        }
                        if (allLanguages.isNotEmpty()) {
                            val langCount = if (allLanguages.size == 1) "1 language" else "${allLanguages.size} languages"
                            add(langCount)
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

            // Top "Save source & language" toggle card with scope chips
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (rememberChoice) ApertureColors.AccentWhite.copy(alpha = 0.14f) else ApertureColors.CharcoalElevated.copy(alpha = 0.65f),
                border = BorderStroke(
                    width = 0.75.dp,
                    color = if (rememberChoice) ApertureColors.AccentWhite.copy(alpha = 0.34f) else ApertureColors.GlassBorderSubtle,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reading_remember_toggle"),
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
                                    text = "Save addon & language",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ApertureColors.TextPrimary,
                                )
                                val helperText = when {
                                    rememberChoice && selectedSaveScope == RememberedReadingScope.ALL_READING ->
                                        "Uses this preference for all manga & novels (editable in Settings)"
                                    rememberChoice && selectedSaveScope == RememberedReadingScope.ALL_MANGA ->
                                        "Uses this preference for all manga (editable in Settings)"
                                    rememberChoice && selectedSaveScope == RememberedReadingScope.ALL_NOVELS ->
                                        "Uses this preference for all novels (editable in Settings)"
                                    rememberChoice ->
                                        "Saves for all chapters of this $unitWord (editable in Sources or Settings)"
                                    hasRememberedChoice && savedLabel.isNotBlank() -> {
                                        val scopeTag = when (savedScope) {
                                            RememberedReadingScope.ALL_MANGA -> "all manga"
                                            RememberedReadingScope.ALL_NOVELS -> "all novels"
                                            RememberedReadingScope.ALL_READING -> "manga & novels"
                                            else -> "this $unitWord"
                                        }
                                        "Saved for $scopeTag: $savedLabel"
                                    }
                                    else ->
                                        "Remember your chosen source & language for the whole $unitWord"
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
                        val categoryScope = if (isNovel) RememberedReadingScope.ALL_NOVELS else RememberedReadingScope.ALL_MANGA
                        val categoryLabel = if (isNovel) "All novels" else "All manga"
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                        ) {
                            listOf(
                                RememberedReadingScope.TITLE to "This $unitWord",
                                categoryScope to categoryLabel,
                                RememberedReadingScope.ALL_READING to "Manga & novels",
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

            // Language selector chips across all matched addon sources
            if (allLanguages.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Translate,
                        contentDescription = null,
                        tint = ApertureColors.TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Language",
                        style = MaterialTheme.typography.labelMedium,
                        color = ApertureColors.TextSecondary,
                    )
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    item(key = "reading_lang_all") {
                        FilterChip(
                            selected = selectedLang == "all",
                            onClick = { selectedLang = "all" },
                            label = { Text("All Languages", maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color.White.copy(alpha = 0.22f),
                                selectedLabelColor = Color.White,
                                containerColor = Color.White.copy(alpha = 0.06f),
                                labelColor = ApertureColors.TextSecondary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selectedLang == "all",
                                borderColor = Color.White.copy(alpha = 0.14f),
                                selectedBorderColor = Color.White.copy(alpha = 0.4f),
                            ),
                            modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(8.dp)),
                        )
                    }
                    items(allLanguages, key = { "reading_lang_$it" }) { code ->
                        val isSelected = selectedLang == code
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedLang = code },
                            label = { Text(RememberedReadingMatcher.displayLanguage(code), maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color.White.copy(alpha = 0.22f),
                                selectedLabelColor = Color.White,
                                containerColor = Color.White.copy(alpha = 0.06f),
                                labelColor = ApertureColors.TextSecondary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = Color.White.copy(alpha = 0.14f),
                                selectedBorderColor = Color.White.copy(alpha = 0.4f),
                            ),
                            modifier = Modifier.apertureFocusRing(shape = RoundedCornerShape(8.dp)),
                        )
                    }
                }
            }

            when {
                isLoading && sources.isEmpty() -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                    ) {
                        ApertureLoadingIndicator(size = 36.dp)
                        Text(
                            text = "Searching all enabled $unitWord addons…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ApertureColors.TextSecondary,
                        )
                    }
                }

                sources.isEmpty() -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoStories,
                            contentDescription = null,
                            tint = ApertureColors.TextTertiary,
                            modifier = Modifier.size(34.dp),
                        )
                        Text(
                            text = errorMessage?.takeIf { it.isNotBlank() }
                                ?: "No matching $unitWord addons found for \"$title\".",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ApertureColors.TextPrimary,
                        )
                        Text(
                            text = "Install or enable more $unitPlural addons in Settings → Addons.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ApertureColors.TextTertiary,
                        )
                    }
                }

                else -> {
                    val orderedSources = remember(sources, selectedLang) {
                        if (selectedLang == "all") {
                            sources
                        } else {
                            sources.sortedByDescending { src ->
                                src.detail.episodes.any {
                                    RememberedReadingMatcher.normalizeLanguage(it.language) == selectedLang
                                }
                            }
                        }
                    }

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                    ) {
                        if (isLoading) {
                            item(key = "still_searching") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(vertical = 4.dp),
                                ) {
                                    ApertureLoadingIndicator(size = 16.dp, strokeWidth = 2.dp)
                                    Text(
                                        text = "Checking remaining addons…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ApertureColors.TextTertiary,
                                    )
                                }
                            }
                        }

                        items(orderedSources, key = { it.key }) { src ->
                            val srcLangs = remember(src) {
                                src.detail.episodes.mapNotNull { ep ->
                                    ep.language.trim().lowercase().takeIf(String::isNotBlank)
                                }.distinct().sorted()
                            }
                            val matchingCount = remember(src, selectedLang) {
                                if (selectedLang == "all") {
                                    src.detail.episodes.size
                                } else {
                                    src.detail.episodes.count {
                                        RememberedReadingMatcher.normalizeLanguage(it.language) == selectedLang
                                    }
                                }
                            }
                            val hasSelectedLang = selectedLang == "all" || matchingCount > 0
                            val isSavedSource = hasRememberedChoice && savedSourceKey == src.key &&
                                (savedLanguage.isBlank() || savedLanguage == "all" || savedLanguage == selectedLang || selectedLang == "all")

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = when {
                                    isSavedSource -> Color.White.copy(alpha = 0.14f)
                                    hasSelectedLang -> Color.White.copy(alpha = 0.08f)
                                    else -> Color.White.copy(alpha = 0.04f)
                                },
                                border = BorderStroke(
                                    width = if (isSavedSource) 1.dp else 0.75.dp,
                                    color = if (isSavedSource) Color.White.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.12f),
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .apertureFocusRing(shape = RoundedCornerShape(16.dp))
                                    .clickable {
                                        val effectiveLang = if (hasSelectedLang) selectedLang else "all"
                                        val scope = if (rememberChoice) selectedSaveScope else null
                                        onSelectSource(src.key, effectiveLang, scope)
                                    },
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(ApertureColors.CharcoalElevated),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Extension,
                                            contentDescription = null,
                                            tint = ApertureColors.TextPrimary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }

                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = src.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (hasSelectedLang) Color.White else ApertureColors.TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            if (isSavedSource) {
                                                Text(
                                                    text = "Saved",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color.Black,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(Color.White)
                                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                        }

                                        val subtitleParts = buildList {
                                            val chTotal = src.detail.episodes.size
                                            if (selectedLang != "all" && matchingCount > 0) {
                                                add("$matchingCount ${RememberedReadingMatcher.displayLanguage(selectedLang)} ch")
                                            } else if (selectedLang != "all" && matchingCount == 0) {
                                                add("No ${RememberedReadingMatcher.displayLanguage(selectedLang)} · $chTotal total ch")
                                            } else {
                                                add("$chTotal ch")
                                            }
                                            if (srcLangs.isNotEmpty()) {
                                                add(
                                                    srcLangs.take(4).joinToString(", ") {
                                                        RememberedReadingMatcher.displayLanguage(it)
                                                    } + if (srcLangs.size > 4) " +${srcLangs.size - 4}" else "",
                                                )
                                            }
                                        }.joinToString(" · ")

                                        Text(
                                            text = subtitleParts,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ApertureColors.TextTertiary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    Icon(
                                        imageVector = Icons.Rounded.AutoStories,
                                        contentDescription = "Read from ${src.displayName}",
                                        tint = if (hasSelectedLang) Color.White else ApertureColors.TextTertiary,
                                        modifier = Modifier.size(20.dp),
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
