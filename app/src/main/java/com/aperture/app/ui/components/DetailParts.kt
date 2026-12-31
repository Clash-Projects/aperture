package com.aperture.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveDone
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.ui.theme.ApertureMotion
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aperture.app.domain.model.CastMember
import com.aperture.app.ui.theme.ApertureColors

/** Title page header. Phones center the poster on a backdrop tinted by the artwork; wide screens use the backdrop itself. */
@Composable
fun DetailHero(
    title: String,
    subtitle: String,
    posterUrl: String,
    backdropUrl: String,
    rating: String,
    facts: List<String>,
    genres: List<String>,
    onBack: () -> Unit,
    backTestTag: String,
    modifier: Modifier = Modifier,
    onShare: (() -> Unit)? = null,
) {
    val background = ApertureColors.PureBlack
    val tint by animateColorAsState(
        targetValue = rememberArtworkTint(posterUrl.ifBlank { backdropUrl }).takeOrElse { background },
        animationSpec = tween(700),
        label = "detail_tint",
    )
    BoxWithConstraints(modifier.fillMaxWidth().drawBehind { drawRect(Brush.verticalGradient(listOf(tint, tint.copy(alpha = 0f)))) }) {
        val wide = maxWidth >= 700.dp || LocalIsTv.current
        if (wide) {
            val rawHeight = (LocalConfiguration.current.screenHeightDp.dp * 0.66f).coerceIn(300.dp, 560.dp)
            val height = with(LocalDensity.current) { rawHeight.roundToPx().toDp() }
            Box(Modifier.fillMaxWidth().height(height).clipToBounds()) {
                HeroBackdrop(backdropUrl.ifBlank { posterUrl }, Modifier.fillMaxSize().clipToBounds())
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.horizontalGradient(0f to background.copy(alpha = 0.92f), 0.7f to background.copy(alpha = 0f)))
                        .background(Brush.verticalGradient(0.5f to background.copy(alpha = 0f), 0.94f to background, 1f to background)),
                )
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(background),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .widthIn(max = 620.dp)
                        .padding(horizontal = 28.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HeroText(title, subtitle, rating, facts, genres, TextAlign.Start, MaterialTheme.typography.displaySmall)
                }
            }
        } else {
            // Banners are far wider than tall, so a phone only gets a soft strip of one behind the poster.
            if (backdropUrl.isNotBlank() && backdropUrl != posterUrl) {
                HeroBackdrop(backdropUrl, Modifier.fillMaxWidth().height(300.dp).alpha(0.55f))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(301.dp)
                        .background(Brush.verticalGradient(0f to tint.copy(alpha = 0.35f), 1f to tint.copy(alpha = 0.72f)))
                        .background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to background.copy(alpha = 0.35f))),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 52.dp, start = 24.dp, end = 24.dp, bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AsyncImage(
                    model = posterUrl.ifBlank { backdropUrl },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(196.dp)
                        .aspectRatio(2f / 3f)
                        .shadow(28.dp, RoundedCornerShape(24.dp))
                        .clip(RoundedCornerShape(24.dp))
                        .background(ApertureColors.CharcoalElevated),
                )
                Spacer(Modifier.height(8.dp))
                HeroText(title, subtitle, rating, facts, genres, TextAlign.Center, MaterialTheme.typography.headlineLarge)
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            RoundIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack, Modifier.testTag(backTestTag))
            if (onShare != null) RoundIconButton(Icons.Rounded.Share, "Share", onShare)
        }
    }
}

@Composable
private fun HeroBackdrop(url: String, modifier: Modifier) {
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        alignment = Alignment.TopCenter,
        modifier = modifier,
    )
}

@Composable
private fun HeroText(
    title: String,
    subtitle: String,
    rating: String,
    facts: List<String>,
    genres: List<String>,
    align: TextAlign,
    titleStyle: TextStyle,
) {
    Text(title, style = titleStyle, color = Color.White, textAlign = align, maxLines = 3, overflow = TextOverflow.Ellipsis)
    if (subtitle.isNotBlank() && !subtitle.equals(title, ignoreCase = true)) {
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.6f),
            textAlign = align,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    val shownFacts = facts.filter { it.isNotBlank() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (hasRating(rating)) {
            Icon(Icons.Rounded.Star, contentDescription = "Rating", tint = ApertureColors.RatingGold, modifier = Modifier.size(17.dp))
            Text(
                text = " $rating" + if (shownFacts.isEmpty()) "" else "  ·  ",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
            )
        }
        Text(
            text = shownFacts.joinToString("  ·  "),
            style = MaterialTheme.typography.labelLarge,
            color = Color.White.copy(alpha = 0.82f),
            textAlign = align,
            maxLines = 2,
        )
    }
    if (genres.isNotEmpty()) {
        Text(
            text = genres.take(4).joinToString("  ·  "),
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.6f),
            textAlign = align,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun RoundIconButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val useGlass = LocalUseGlassUi.current
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val cornerPercent by animateIntAsState(
        targetValue = if ((isExpressive || useGlass) && pressed) 30 else 50,
        animationSpec = ApertureMotion.spatialExpressiveBounce(),
        label = "round_icon_corner",
    )
    val buttonShape = if (isExpressive || useGlass) RoundedCornerShape(percent = cornerPercent) else CircleShape
    val rimBrush = if (!isExpressive && useGlass) {
        remember {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.34f),
                    Color.White.copy(alpha = 0.08f),
                ),
            )
        }
    } else {
        null
    }
    IconButton(
        onClick = onClick,
        interactionSource = interaction,
        modifier = modifier
            .size(48.dp)
            .aperturePressScale(interaction)
            .apertureFocusRing(shape = buttonShape, borderWidth = 2.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(buttonShape)
                .background(
                    when {
                        isExpressive -> MaterialTheme.colorScheme.secondaryContainer
                        useGlass -> Color(0x700B0C10)
                        else -> Color.Black.copy(alpha = 0.62f)
                    },
                )
                .then(
                    if (rimBrush != null) {
                        Modifier.border(width = 0.75.dp, brush = rimBrush, shape = buttonShape)
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (isExpressive) MaterialTheme.colorScheme.onSecondaryContainer else Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
fun DetailPlayButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    busyLabel: String? = null,
) {
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val cornerPercent by animateIntAsState(
        targetValue = if (isExpressive && pressed && busyLabel == null) 28 else 50,
        animationSpec = ApertureMotion.spatialExpressiveBounce(),
        label = "detail_play_corner",
    )
    val buttonShape = if (isExpressive) RoundedCornerShape(percent = cornerPercent) else CircleShape
    val focusRequester = remember { FocusRequester() }
    val isTv = LocalIsTv.current
    // Saved, so scrolling back up to the button does not pull focus to it again.
    var hasTakenFocus by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (isTv && !hasTakenFocus) {
            hasTakenFocus = true
            withFrameNanos { }
            focusRequester.requestFocus()
        }
    }
    Button(
        // Stays enabled while busy: a disabled button would drop the TV focus.
        onClick = { if (busyLabel == null) onClick() },
        interactionSource = interaction,
        shape = buttonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = when {
                isExpressive && busyLabel == null -> ApertureColors.AccentWhite
                isExpressive -> ApertureColors.AccentWhite.copy(alpha = 0.78f)
                busyLabel == null -> Color.White
                else -> Color.White.copy(alpha = 0.75f)
            },
            contentColor = if (isExpressive) ApertureColors.OnAccent else Color.Black,
        ),
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .aperturePressScale(interaction)
            .apertureFocusRing(shape = buttonShape)
            .focusRequester(focusRequester),
    ) {
        if (busyLabel != null) {
            ApertureLoadingIndicator(size = 20.dp, color = Color.Black, strokeWidth = 2.dp)
        } else {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(busyLabel ?: label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Icon with its name below, five of which fit a phone row. */
@Composable
fun RowScope.DetailAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = ApertureColors.TextPrimary,
    active: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    if (isExpressive) {
        val pressed by interaction.collectIsPressedAsState()
        val scheme = MaterialTheme.colorScheme
        val isCustomErrorTint = tint == ApertureColors.ErrorRed && active
        val containerColor by animateColorAsState(
            targetValue = when {
                isCustomErrorTint -> scheme.errorContainer
                active -> scheme.secondaryContainer
                else -> scheme.surfaceContainerHigh
            },
            animationSpec = ApertureMotion.effectsDefault(),
            label = "m3e_detail_action_bg",
        )
        val iconColor by animateColorAsState(
            targetValue = when {
                isCustomErrorTint -> scheme.onErrorContainer
                active -> scheme.onSecondaryContainer
                tint != ApertureColors.TextPrimary -> tint
                else -> scheme.onSurface
            },
            animationSpec = ApertureMotion.effectsDefault(),
            label = "m3e_detail_action_icon",
        )
        val cornerRadius by animateDpAsState(
            targetValue = if (pressed) 14.dp else if (active) 16.dp else 24.dp,
            animationSpec = ApertureMotion.spatialExpressiveBounce(),
            label = "m3e_detail_action_corner",
        )
        val containerShape = RoundedCornerShape(cornerRadius)
        val outerShape = RoundedCornerShape(18.dp)
        Column(
            modifier = modifier
                .weight(1f)
                .apertureFocusRing(shape = outerShape, borderWidth = 2.dp)
                .clip(outerShape)
                .clickable(interactionSource = interaction, indication = null, onClick = onClick)
                .padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = containerShape,
                color = containerColor,
                modifier = Modifier.size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                color = if (active) scheme.onSurface else scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .weight(1f)
            .aperturePressScale(interaction, pressedScale = 0.9f)
            .apertureFocusRing(shape = shape, borderWidth = 2.dp)
            .clip(shape)
            .clickable(interactionSource = interaction, indication = ripple(), onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(25.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = ApertureColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ExpandableText(text: String, modifier: Modifier = Modifier) {
    var expanded by remember(text) { mutableStateOf(false) }
    var overflows by remember(text) { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .apertureFocusRing(shape = shape, borderWidth = 2.dp)
            .clip(shape)
            .clickable(enabled = overflows || expanded, onClickLabel = if (expanded) "Show less" else "Show more") { expanded = !expanded }
            .animateContentSize()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = ApertureColors.TextSecondary,
            maxLines = if (expanded) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
        )
        if (overflows || expanded) {
            Text(if (expanded) "Less" else "More", style = MaterialTheme.typography.labelLarge, color = ApertureColors.TextPrimary)
        }
    }
}

data class EpisodeRowState(
    val number: Int,
    val title: String,
    val thumbnailUrl: String,
    val facts: List<String>,
    val overview: String = "",
    val progress: Float = 0f,
    val watched: Boolean = false,
    val downloaded: Boolean = false,
    val busy: Boolean = false,
    val current: Boolean = false,
)

/** @param onSetWatched receives the new state and whether earlier episodes should follow. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EpisodeRow(
    state: EpisodeRowState,
    onPlay: () -> Unit,
    onSetWatched: (watched: Boolean, includeEarlier: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onSources: (() -> Unit)? = null,
    onDownload: (() -> Unit)? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .apertureFocusRing(shape = shape)
            .clip(shape)
            .background(if (state.current) ApertureColors.Charcoal else Color.Transparent)
            .combinedClickable(
                enabled = enabled,
                onLongClickLabel = "Episode options",
                onLongClick = { menuOpen = true },
                onClick = onPlay,
            )
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .width(142.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(14.dp))
                .background(ApertureColors.CharcoalElevated),
        ) {
            AsyncImage(
                model = state.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().alpha(if (state.watched) 0.45f else 1f),
            )
            when {
                state.busy -> ApertureLoadingIndicator(
                    size = 28.dp,
                    color = Color.White,
                    strokeWidth = 2.dp,
                    modifier = Modifier.align(Alignment.Center),
                )
                state.watched -> Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Watched",
                    tint = Color.White,
                    modifier = Modifier.align(Alignment.Center).size(26.dp),
                )
            }
            if (!state.watched && state.progress > 0f) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.5f)),
                ) {
                    Box(Modifier.fillMaxWidth(state.progress.coerceIn(0f, 1f)).height(4.dp).clip(CircleShape).background(Color.White))
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = state.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (state.watched) ApertureColors.TextSecondary else ApertureColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (state.downloaded) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Downloaded",
                        tint = ApertureColors.TextSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(
                    text = state.facts.filter { it.isNotBlank() }.joinToString("  ·  "),
                    style = MaterialTheme.typography.bodySmall,
                    color = ApertureColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (state.overview.isNotBlank()) {
                Text(
                    text = state.overview,
                    style = MaterialTheme.typography.bodySmall,
                    color = ApertureColors.TextTertiary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box {
            IconButton(
                onClick = { menuOpen = true },
                modifier = Modifier
                    .size(48.dp)
                    .apertureFocusRing(shape = CircleShape, borderWidth = 2.dp)
                    .testTag("episode_menu_${state.number}"),
            ) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Options for ${state.title}", tint = ApertureColors.TextTertiary)
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                shape = RoundedCornerShape(20.dp),
                containerColor = ApertureColors.CharcoalElevated,
            ) {
                val item = @Composable { icon: ImageVector, label: String, action: () -> Unit ->
                    DropdownMenuItem(
                        text = { Text(label, style = MaterialTheme.typography.bodyLarge) },
                        leadingIcon = { Icon(icon, contentDescription = null, tint = ApertureColors.TextSecondary) },
                        onClick = {
                            menuOpen = false
                            action()
                        },
                    )
                }
                if (state.watched) {
                    item(Icons.Rounded.RemoveDone, "Mark as not watched") { onSetWatched(false, false) }
                } else {
                    item(Icons.Rounded.CheckCircle, "Mark as watched") { onSetWatched(true, false) }
                }
                if (state.number > 1) {
                    item(Icons.AutoMirrored.Rounded.PlaylistAddCheck, "Watched up to here") { onSetWatched(true, true) }
                }
                if (onSources != null) item(Icons.Rounded.Dns, "Choose source", onSources)
                if (onDownload != null) item(Icons.Rounded.Download, "Download", onDownload)
            }
        }
    }
}

@Composable
fun CastRow(cast: List<CastMember>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        SectionHeader("Cast")
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(cast, key = { index, member -> "${index}_${member.name}" }) { _, member ->
                Column(
                    modifier = Modifier.width(92.dp).heightIn(min = 132.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(CircleShape)
                            .background(ApertureColors.CharcoalElevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(member.name.take(1), style = MaterialTheme.typography.headlineSmall, color = ApertureColors.TextTertiary)
                        AsyncImage(
                            model = member.avatarUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Text(
                        text = member.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = ApertureColors.TextPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 5.dp),
                    )
                    if (member.character.isNotBlank()) {
                        Text(
                            text = member.character,
                            style = MaterialTheme.typography.labelSmall,
                            color = ApertureColors.TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** "Episode 9 in 3d 4h", or blank once it has aired. */
fun nextEpisodeLabel(episode: Int?, airingAtSec: Long?, nowSec: Long): String {
    if (episode == null || airingAtSec == null) return ""
    val minutes = (airingAtSec - nowSec) / 60
    if (minutes <= 0) return ""
    val days = minutes / 1440
    val hours = minutes % 1440 / 60
    val wait = when {
        days > 0 -> "${days}d ${hours}h"
        hours > 0 -> "${hours}h ${minutes % 60}m"
        else -> "${minutes}m"
    }
    return "Episode $episode in $wait"
}

/**
 * Minimal horizontal episode card for TV carousels. Shows only the 16:9 thumbnail,
 * season/episode number, and episode name (plus a subtle progress bar if watched/started).
 */
@Composable
fun TvEpisodeCard(
    seasonNumber: Int,
    episodeNumber: Int,
    episodeName: String,
    thumbnailUrl: String,
    progress: Float = 0f,
    watched: Boolean = false,
    current: Boolean = false,
    enabled: Boolean = true,
    isChapter: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(18.dp)
    val label = if (isChapter) {
        "Ch $episodeNumber"
    } else if (seasonNumber >= 0) {
        "S$seasonNumber · E$episodeNumber"
    } else {
        "E$episodeNumber"
    }
    val request = remember(context, thumbnailUrl) {
        ImageRequest.Builder(context)
            .data(thumbnailUrl)
            .crossfade(0)
            .size(440, 248)
            .build()
    }
    Column(
        modifier = modifier
            .width(220.dp)
            .apertureFocusRing(shape = shape, focusedScale = 1.07f)
            .clip(shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(shape)
                .background(ApertureColors.CharcoalElevated),
        ) {
            if (thumbnailUrl.isNotBlank()) {
                AsyncImage(
                    model = request,
                    contentDescription = episodeName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (current && !watched) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.92f))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "Playing",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.Black,
                    )
                }
            }
            val barFraction = if (watched) 1f else progress.coerceIn(0f, 1f)
            if (barFraction > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.25f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(barFraction)
                            .height(3.dp)
                            .background(Color.White),
                    )
                }
            }
        }
        Column(
            modifier = Modifier.padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (current) Color.White else ApertureColors.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = episodeName,
                style = MaterialTheme.typography.titleSmall,
                color = ApertureColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Rounded info popup shown on TV when clicking the "i" button beside Sources.
 * Displays provider status, rating/facts, genres, full synopsis, and cast in one
 * uncluttered modal so the main detail page stays concise.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailInfoDialog(
    title: String,
    subtitle: String = "",
    providerLabel: String = "",
    providerDetail: String = "",
    rating: String = "",
    facts: List<String> = emptyList(),
    genres: List<String> = emptyList(),
    description: String = "",
    cast: List<CastMember> = emptyList(),
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = ApertureColors.ModalSurface,
            border = BorderStroke(0.75.dp, ApertureColors.GlassBorder),
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .widthIn(max = 700.dp)
                .heightIn(max = 460.dp)
                .testTag("detail_info_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = ApertureColors.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (subtitle.isNotBlank() && !subtitle.equals(title, ignoreCase = true)) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = ApertureColors.TextTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    PillButton("Close", null, onClick = onDismiss, prominent = true)
                }

                if (providerLabel.isNotBlank() || providerDetail.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ApertureColors.CharcoalElevated.copy(alpha = 0.72f),
                        border = BorderStroke(0.5.dp, ApertureColors.GlassBorderSubtle),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (providerLabel.isNotBlank()) {
                                Text(
                                    text = "Provider · $providerLabel",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ApertureColors.TextPrimary,
                                )
                            }
                            if (providerDetail.isNotBlank()) {
                                Text(
                                    text = providerDetail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ApertureColors.TextSecondary,
                                )
                            }
                        }
                    }
                }

                val metaParts = buildList {
                    if (hasRating(rating)) add("★ $rating")
                    addAll(facts.filter { it.isNotBlank() })
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString("  ·  "),
                        style = MaterialTheme.typography.labelLarge,
                        color = ApertureColors.TextPrimary.copy(alpha = 0.85f),
                    )
                }

                if (genres.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        genres.filter { it.isNotBlank() }.forEach { genre ->
                            Surface(
                                shape = CircleShape,
                                color = ApertureColors.CharcoalElevated,
                            ) {
                                Text(
                                    text = genre,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ApertureColors.TextPrimary.copy(alpha = 0.9f),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }

                if (description.isNotBlank()) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = ApertureColors.TextSecondary,
                    )
                }

                if (cast.isNotEmpty()) {
                    CastRow(cast)
                }
            }
        }
    }
}
