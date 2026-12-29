package com.aperture.app.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aperture.app.domain.model.AudioNightMode
import com.aperture.app.domain.model.DubTrack
import com.aperture.app.domain.model.StreamSource
import com.aperture.app.domain.model.SubtitleTrack
import com.aperture.app.ui.components.ApertureLoadingIndicator
import kotlinx.coroutines.delay

@Composable
fun TvPlayerOptionsOverlay(
    activeTab: TvPlayerOptionTab?,
    title: String,
    episodeTag: String,
    isLive: Boolean,
    // Subtitles
    subtitles: List<SubtitleTrack>,
    embeddedSubtitles: List<EmbeddedSubtitleOption>,
    selectedSidecarIndex: Int,
    selectedEmbeddedTrack: Pair<Int, Int>?,
    subtitleDelayMs: Long,
    subtitleFontSizeSp: Float,
    subtitleBgStyle: SubtitleBackgroundStyle,
    subtitleColorPreset: SubtitleColorPreset,
    delayControlsSupported: Boolean,
    onSelectSubtitleOff: () -> Unit,
    onSelectSidecarSubtitle: (Int) -> Unit,
    onSelectEmbeddedSubtitle: (EmbeddedSubtitleOption) -> Unit,
    onAdjustSubtitleDelayMs: (Long) -> Unit,
    onResetSubtitleDelay: () -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onSelectSubtitleBgStyle: (SubtitleBackgroundStyle) -> Unit,
    onSelectSubtitleColorPreset: (SubtitleColorPreset) -> Unit,
    // Audio
    audioTracks: List<AudioTrackOption>,
    dubs: List<DubTrack>,
    activeSubjectId: String,
    isSwitchingDub: Boolean,
    audioNightMode: AudioNightMode,
    onSelectAudioTrack: (AudioTrackOption) -> Unit,
    onSelectDub: (DubTrack) -> Unit,
    onSelectAudioNightMode: (AudioNightMode) -> Unit,
    // Quality
    qualityOptions: List<QualityOption>,
    selectedQualityId: String,
    onSelectQuality: (QualityOption) -> Unit,
    // Playback / Info / Aspect
    playbackSpeed: Float,
    aspectMode: PlayerAspectMode,
    sleepTimerOption: SleepTimerOption,
    sleepRemainingSeconds: Int,
    bufferedPercent: Int,
    videoResolutionText: String,
    videoFpsText: String,
    currentStream: StreamSource?,
    activeAudioLabel: String,
    onSelectSpeed: (Float) -> Unit,
    onSelectAspectMode: (PlayerAspectMode) -> Unit,
    onSelectSleepTimer: (SleepTimerOption) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val firstItemRequester = remember { FocusRequester() }

    LaunchedEffect(activeTab) {
        if (activeTab != null) {
            delay(60L)
            runCatching { firstItemRequester.requestFocus() }
        }
    }

    AnimatedVisibility(
        visible = activeTab != null,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(130)),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.36f)),
        ) {
            AnimatedVisibility(
                visible = activeTab != null,
                enter = slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(220)) + fadeIn(tween(160)),
                exit = slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(180)) + fadeOut(tween(130)),
                modifier = Modifier.align(Alignment.CenterEnd),
            ) {
                activeTab?.let { tab ->
                    val headerIcon = when (tab) {
                        TvPlayerOptionTab.SUBTITLES -> Icons.Rounded.ClosedCaption
                        TvPlayerOptionTab.AUDIO -> Icons.Rounded.Audiotrack
                        TvPlayerOptionTab.QUALITY -> Icons.Rounded.HighQuality
                        TvPlayerOptionTab.INFO -> Icons.Rounded.Info
                        TvPlayerOptionTab.PLAYBACK -> Icons.Rounded.Tune
                    }
                    val headerTitle = when (tab) {
                        TvPlayerOptionTab.SUBTITLES -> "Subtitles"
                        TvPlayerOptionTab.AUDIO -> "Audio & Dubs"
                        TvPlayerOptionTab.QUALITY -> if (isLive) "Channels & Quality" else "Video Quality"
                        TvPlayerOptionTab.INFO -> "Playback Info"
                        TvPlayerOptionTab.PLAYBACK -> "Playback Controls"
                    }

                    Column(
                        modifier = Modifier
                            .width(340.dp)
                            .fillMaxHeight()
                            .padding(18.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xF20D0F15))
                            .padding(18.dp)
                            .testTag("tv_options_panel_${tab.name.lowercase()}"),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = headerIcon,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                                Text(
                                    text = headerTitle,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "Back",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.52f),
                            )
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.10f))

                        // Scrollable content
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            when (tab) {
                                TvPlayerOptionTab.SUBTITLES -> TvSubtitlesPanelContent(
                                    subtitles = subtitles,
                                    embeddedSubtitles = embeddedSubtitles,
                                    selectedSidecarIndex = selectedSidecarIndex,
                                    selectedEmbeddedTrack = selectedEmbeddedTrack,
                                    subtitleDelayMs = subtitleDelayMs,
                                    subtitleFontSizeSp = subtitleFontSizeSp,
                                    subtitleBgStyle = subtitleBgStyle,
                                    subtitleColorPreset = subtitleColorPreset,
                                    delayControlsSupported = delayControlsSupported,
                                    firstFocusRequester = firstItemRequester,
                                    onSelectOff = onSelectSubtitleOff,
                                    onSelectSidecar = onSelectSidecarSubtitle,
                                    onSelectEmbedded = onSelectEmbeddedSubtitle,
                                    onAdjustDelayMs = onAdjustSubtitleDelayMs,
                                    onResetDelay = onResetSubtitleDelay,
                                    onFontSizeChange = onFontSizeChange,
                                    onSelectBgStyle = onSelectSubtitleBgStyle,
                                    onSelectColorPreset = onSelectSubtitleColorPreset,
                                )

                                TvPlayerOptionTab.AUDIO -> TvAudioPanelContent(
                                    tracks = audioTracks,
                                    dubs = dubs,
                                    activeSubjectId = activeSubjectId,
                                    isSwitchingDub = isSwitchingDub,
                                    audioNightMode = audioNightMode,
                                    firstFocusRequester = firstItemRequester,
                                    onSelectTrack = onSelectAudioTrack,
                                    onSelectDub = onSelectDub,
                                    onSelectNightMode = onSelectAudioNightMode,
                                )

                                TvPlayerOptionTab.QUALITY -> TvQualityPanelContent(
                                    options = qualityOptions,
                                    selectedOptionId = selectedQualityId,
                                    firstFocusRequester = firstItemRequester,
                                    onSelectOption = onSelectQuality,
                                )

                                TvPlayerOptionTab.INFO -> TvInfoPanelContent(
                                    title = title,
                                    episodeTag = episodeTag,
                                    isLive = isLive,
                                    videoResolutionText = videoResolutionText,
                                    videoFpsText = videoFpsText,
                                    currentStream = currentStream,
                                    activeAudioLabel = activeAudioLabel,
                                    audioNightMode = audioNightMode,
                                    bufferedPercent = bufferedPercent,
                                    aspectMode = aspectMode,
                                    playbackSpeed = playbackSpeed,
                                    sleepTimerOption = sleepTimerOption,
                                    sleepRemainingSeconds = sleepRemainingSeconds,
                                    firstFocusRequester = firstItemRequester,
                                    onDismiss = onDismiss,
                                )

                                TvPlayerOptionTab.PLAYBACK -> TvPlaybackPanelContent(
                                    isLive = isLive,
                                    playbackSpeed = playbackSpeed,
                                    aspectMode = aspectMode,
                                    sleepTimerOption = sleepTimerOption,
                                    sleepRemainingSeconds = sleepRemainingSeconds,
                                    firstFocusRequester = firstItemRequester,
                                    onSelectSpeed = onSelectSpeed,
                                    onSelectAspectMode = onSelectAspectMode,
                                    onSelectSleepTimer = onSelectSleepTimer,
                                )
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
private fun TvSubtitlesPanelContent(
    subtitles: List<SubtitleTrack>,
    embeddedSubtitles: List<EmbeddedSubtitleOption>,
    selectedSidecarIndex: Int,
    selectedEmbeddedTrack: Pair<Int, Int>?,
    subtitleDelayMs: Long,
    subtitleFontSizeSp: Float,
    subtitleBgStyle: SubtitleBackgroundStyle,
    subtitleColorPreset: SubtitleColorPreset,
    delayControlsSupported: Boolean,
    firstFocusRequester: FocusRequester,
    onSelectOff: () -> Unit,
    onSelectSidecar: (Int) -> Unit,
    onSelectEmbedded: (EmbeddedSubtitleOption) -> Unit,
    onAdjustDelayMs: (Long) -> Unit,
    onResetDelay: () -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onSelectBgStyle: (SubtitleBackgroundStyle) -> Unit,
    onSelectColorPreset: (SubtitleColorPreset) -> Unit,
) {
    val isOff = selectedSidecarIndex == -1 && selectedEmbeddedTrack == null

    TvGlowOptionRow(
        title = "Off",
        selected = isOff,
        focusRequester = firstFocusRequester,
        onClick = onSelectOff,
    )

    if (subtitles.isNotEmpty()) {
        TvPanelSectionLabel("Available Tracks")
        subtitles.forEachIndexed { idx, sub ->
            TvGlowOptionRow(
                title = sub.languageName,
                subtitle = sub.languageCode.uppercase(),
                selected = idx == selectedSidecarIndex && selectedEmbeddedTrack == null,
                onClick = { onSelectSidecar(idx) },
            )
        }
    }

    if (embeddedSubtitles.isNotEmpty()) {
        TvPanelSectionLabel("Embedded Captions")
        embeddedSubtitles.forEach { emb ->
            val selected = selectedEmbeddedTrack == (emb.groupIndex to emb.trackIndex)
            TvGlowOptionRow(
                title = emb.label,
                subtitle = emb.languageCode.uppercase().takeIf { it.isNotBlank() },
                selected = selected,
                onClick = { onSelectEmbedded(emb) },
            )
        }
    }

    if (delayControlsSupported) {
        Spacer(Modifier.height(4.dp))
        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TvPanelSectionLabel("Sync Delay")
            val sec = subtitleDelayMs / 1000f
            val label = when {
                subtitleDelayMs > 0L -> "+%.1fs".format(sec)
                subtitleDelayMs < 0L -> "%.1fs".format(sec)
                else -> "0.0s"
            }
            Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White)
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TvGlowChip("-0.5s", selected = false) { onAdjustDelayMs(-500L) }
            TvGlowChip("-0.1s", selected = false) { onAdjustDelayMs(-100L) }
            TvGlowChip("Reset", icon = Icons.Rounded.RestartAlt, selected = false) { onResetDelay() }
            TvGlowChip("+0.1s", selected = false) { onAdjustDelayMs(100L) }
            TvGlowChip("+0.5s", selected = false) { onAdjustDelayMs(500L) }
        }
    }

    Spacer(Modifier.height(4.dp))
    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TvPanelSectionLabel("Text Size")
        Text("${subtitleFontSizeSp.toInt()}sp", style = MaterialTheme.typography.labelLarge, color = Color.White)
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TvGlowChip("Smaller", icon = Icons.Rounded.Remove, selected = false) {
            onFontSizeChange((subtitleFontSizeSp - 2f).coerceIn(14f, 30f))
        }
        TvGlowChip("Larger", icon = Icons.Rounded.Add, selected = false) {
            onFontSizeChange((subtitleFontSizeSp + 2f).coerceIn(14f, 30f))
        }
    }

    TvPanelSectionLabel("Background")
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SubtitleBackgroundStyle.entries.forEach { style ->
            TvGlowChip(style.label, selected = style == subtitleBgStyle) { onSelectBgStyle(style) }
        }
    }

    TvPanelSectionLabel("Text Color")
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SubtitleColorPreset.entries.forEach { preset ->
            TvGlowChip(
                label = preset.label,
                selected = preset == subtitleColorPreset,
                leadingDotColor = preset.color,
            ) { onSelectColorPreset(preset) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TvAudioPanelContent(
    tracks: List<AudioTrackOption>,
    dubs: List<DubTrack>,
    activeSubjectId: String,
    isSwitchingDub: Boolean,
    audioNightMode: AudioNightMode,
    firstFocusRequester: FocusRequester,
    onSelectTrack: (AudioTrackOption) -> Unit,
    onSelectDub: (DubTrack) -> Unit,
    onSelectNightMode: (AudioNightMode) -> Unit,
) {
    if (tracks.isNotEmpty()) {
        TvPanelSectionLabel("Stream Audio Tracks")
        tracks.forEachIndexed { idx, track ->
            TvGlowOptionRow(
                title = track.label,
                subtitle = track.details.takeIf { it.isNotBlank() },
                selected = track.isSelected,
                focusRequester = if (idx == 0) firstFocusRequester else null,
                onClick = { onSelectTrack(track) },
            )
        }
    } else {
        Text(
            text = "Using default stream audio track.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.65f),
            modifier = Modifier.padding(vertical = 8.dp),
        )
    }

    if (dubs.size > 1) {
        Spacer(Modifier.height(4.dp))
        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TvPanelSectionLabel("Dubbed Versions")
            if (isSwitchingDub) {
                ApertureLoadingIndicator(size = 18.dp, color = Color.White, strokeWidth = 2.dp)
            }
        }
        dubs.forEachIndexed { idx, dub ->
            val selected = dub.subjectId == activeSubjectId
            val sub = buildList {
                if (dub.languageCode.isNotBlank()) add(dub.languageCode.uppercase())
                if (dub.isOriginal) add("Original")
            }.joinToString(" · ")
            TvGlowOptionRow(
                title = dub.languageName.ifBlank { dub.languageCode.uppercase() },
                subtitle = sub.takeIf { it.isNotBlank() },
                selected = selected,
                focusRequester = if (tracks.isEmpty() && idx == 0) firstFocusRequester else null,
                onClick = { if (!isSwitchingDub) onSelectDub(dub) },
            )
        }
    }

    Spacer(Modifier.height(4.dp))
    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = Color.White.copy(alpha = 0.72f), modifier = Modifier.size(16.dp))
            TvPanelSectionLabel("Night Mode")
        }
        Text(
            text = audioNightMode.label,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
        )
    }
    Text(
        text = audioNightMode.description,
        style = MaterialTheme.typography.bodySmall,
        color = Color.White.copy(alpha = 0.65f),
    )
    val shouldFocusNightMode = tracks.isEmpty() && dubs.size <= 1
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AudioNightMode.entries.forEachIndexed { idx, mode ->
            TvGlowChip(
                label = mode.label,
                selected = mode == audioNightMode,
                focusRequester = if (shouldFocusNightMode && idx == 0) firstFocusRequester else null,
                onClick = { onSelectNightMode(mode) },
            )
        }
    }
}

@Composable
private fun TvQualityPanelContent(
    options: List<QualityOption>,
    selectedOptionId: String,
    firstFocusRequester: FocusRequester,
    onSelectOption: (QualityOption) -> Unit,
) {
    if (options.isEmpty()) {
        Text(
            text = "No alternate qualities available for this stream.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.65f),
        )
        return
    }
    val distinctGroups = remember(options) {
        options.mapNotNull { it.groupName.takeIf(String::isNotBlank) }.distinct()
    }
    if (distinctGroups.size > 1) {
        var assignedFocus = false
        options.filter { it.groupName.isBlank() }.forEach { opt ->
            TvGlowOptionRow(
                title = opt.label,
                subtitle = opt.sublabel.takeIf { it.isNotBlank() },
                selected = opt.id == selectedOptionId,
                focusRequester = if (!assignedFocus) { assignedFocus = true; firstFocusRequester } else null,
                onClick = { onSelectOption(opt) },
            )
        }
        distinctGroups.forEach { group ->
            val groupOpts = options.filter { it.groupName == group }
            TvPanelSectionLabel("$group (${groupOpts.size})")
            groupOpts.forEach { opt ->
                TvGlowOptionRow(
                    title = opt.label,
                    subtitle = opt.sublabel.takeIf { it.isNotBlank() },
                    selected = opt.id == selectedOptionId,
                    focusRequester = if (!assignedFocus) { assignedFocus = true; firstFocusRequester } else null,
                    onClick = { onSelectOption(opt) },
                )
            }
        }
    } else {
        options.forEachIndexed { idx, opt ->
            TvGlowOptionRow(
                title = opt.label,
                subtitle = opt.sublabel.takeIf { it.isNotBlank() },
                selected = opt.id == selectedOptionId,
                focusRequester = if (idx == 0) firstFocusRequester else null,
                onClick = { onSelectOption(opt) },
            )
        }
    }
}

@Composable
private fun TvInfoPanelContent(
    title: String,
    episodeTag: String,
    isLive: Boolean,
    videoResolutionText: String,
    videoFpsText: String,
    currentStream: StreamSource?,
    activeAudioLabel: String,
    audioNightMode: AudioNightMode,
    bufferedPercent: Int,
    aspectMode: PlayerAspectMode,
    playbackSpeed: Float,
    sleepTimerOption: SleepTimerOption,
    sleepRemainingSeconds: Int,
    firstFocusRequester: FocusRequester,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
        )
        if (episodeTag.isNotBlank()) {
            Text(
                text = episodeTag,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f),
            )
        }
    }

    TvInfoRow("Stream Type", if (isLive) "Live" else "On Demand")
    if (videoResolutionText.isNotBlank()) TvInfoRow("Resolution", videoResolutionText)
    if (videoFpsText.isNotBlank()) TvInfoRow("Frame Rate", videoFpsText)
    if (currentStream != null) {
        if (currentStream.format.isNotBlank()) TvInfoRow("Format", currentStream.format)
        if (currentStream.codec.isNotBlank()) TvInfoRow("Codec", currentStream.codec)
        if (currentStream.providerName.isNotBlank()) TvInfoRow("Provider", currentStream.providerName)
    }
    if (activeAudioLabel.isNotBlank()) TvInfoRow("Audio", activeAudioLabel)
    if (audioNightMode != AudioNightMode.OFF) TvInfoRow("Night Mode", audioNightMode.label)
    TvInfoRow("Buffered", "$bufferedPercent%")
    TvInfoRow("Aspect Mode", aspectMode.label)
    if (!isLive) TvInfoRow("Speed", formatSpeedLabel(playbackSpeed))
    val sleepText = when {
        sleepRemainingSeconds > 0 -> formatPlayerTime(sleepRemainingSeconds * 1000L)
        sleepTimerOption == SleepTimerOption.END_OF_EPISODE -> "End of episode"
        else -> "Off"
    }
    TvInfoRow("Sleep Timer", sleepText)

    Spacer(Modifier.height(6.dp))
    TvGlowOptionRow(
        title = "Close",
        selected = false,
        focusRequester = firstFocusRequester,
        onClick = onDismiss,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TvPlaybackPanelContent(
    isLive: Boolean,
    playbackSpeed: Float,
    aspectMode: PlayerAspectMode,
    sleepTimerOption: SleepTimerOption,
    sleepRemainingSeconds: Int,
    firstFocusRequester: FocusRequester,
    onSelectSpeed: (Float) -> Unit,
    onSelectAspectMode: (PlayerAspectMode) -> Unit,
    onSelectSleepTimer: (SleepTimerOption) -> Unit,
) {
    if (!isLive) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Speed, contentDescription = null, tint = Color.White.copy(alpha = 0.72f), modifier = Modifier.size(16.dp))
                TvPanelSectionLabel("Playback Speed")
            }
            Text(formatSpeedLabel(playbackSpeed), style = MaterialTheme.typography.labelLarge, color = Color.White)
        }
        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            speeds.forEach { spd ->
                val selected = kotlin.math.abs(playbackSpeed - spd) < 0.01f
                TvGlowChip(
                    label = formatSpeedLabel(spd),
                    selected = selected,
                    focusRequester = if (spd == 1.0f) firstFocusRequester else null,
                    onClick = { onSelectSpeed(spd) },
                )
            }
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
    }

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.AspectRatio, contentDescription = null, tint = Color.White.copy(alpha = 0.72f), modifier = Modifier.size(16.dp))
        TvPanelSectionLabel("Aspect Ratio")
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PlayerAspectMode.entries.forEachIndexed { idx, mode ->
            TvGlowChip(
                label = mode.label,
                selected = mode == aspectMode,
                focusRequester = if (isLive && idx == 0) firstFocusRequester else null,
                onClick = { onSelectAspectMode(mode) },
            )
        }
    }

    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Timer, contentDescription = null, tint = Color.White.copy(alpha = 0.72f), modifier = Modifier.size(16.dp))
            TvPanelSectionLabel("Sleep Timer")
        }
        if (sleepRemainingSeconds > 0) {
            Text(
                text = formatPlayerTime(sleepRemainingSeconds * 1000L),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
            )
        }
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SleepTimerOption.entries.forEach { opt ->
            TvGlowChip(
                label = opt.label,
                selected = opt == sleepTimerOption,
                onClick = { onSelectSleepTimer(opt) },
            )
        }
    }
}

@Composable
private fun TvPanelSectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
        ),
        color = Color.White.copy(alpha = 0.56f),
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun TvInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.58f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Outline-free TV option row that highlights with soft glow & bright frosted fill on focus.
 */
@Composable
private fun TvGlowOptionRow(
    title: String,
    subtitle: String? = null,
    selected: Boolean,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val isFocused by interaction.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.03f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "tv_row_scale",
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (isFocused) 0.24f else 0f,
        animationSpec = tween(140),
        label = "tv_row_glow",
    )
    val shape = RoundedCornerShape(14.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .drawBehind {
                if (glowAlpha > 0.01f) {
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            0.0f to Color.White.copy(alpha = glowAlpha),
                            1.0f to Color.White.copy(alpha = 0f),
                            center = center,
                            radius = size.maxDimension * 0.72f,
                        ),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(16.dp.toPx()),
                    )
                }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(
                when {
                    isFocused -> Color.White.copy(alpha = 0.94f)
                    selected -> Color.White.copy(alpha = 0.16f)
                    else -> Color.White.copy(alpha = 0.05f)
                }
            )
            .clickable(
                role = Role.Button,
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (isFocused) Color(0xFF0C0D10) else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isFocused) Color(0xFF0C0D10).copy(alpha = 0.68f) else Color.White.copy(alpha = 0.60f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Selected",
                tint = if (isFocused) Color(0xFF0C0D10) else Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Outline-free TV chip button with soft glow on focus.
 */
@Composable
private fun TvGlowChip(
    label: String,
    selected: Boolean,
    icon: ImageVector? = null,
    leadingDotColor: Color? = null,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val isFocused by interaction.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.08f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "tv_chip_scale",
    )
    val contentTint = if (isFocused) Color(0xFF0C0D10) else Color.White

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(50))
            .background(
                when {
                    isFocused -> Color.White.copy(alpha = 0.96f)
                    selected -> Color.White.copy(alpha = 0.28f)
                    else -> Color.White.copy(alpha = 0.10f)
                }
            )
            .clickable(
                role = Role.Button,
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 11.dp, vertical = 6.dp),
    ) {
        if (leadingDotColor != null) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(leadingDotColor),
            )
        }
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentTint,
                modifier = Modifier.size(15.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
            color = contentTint,
            maxLines = 1,
        )
    }
}
