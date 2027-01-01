package com.aperture.app.ui.components

import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.aperture.app.domain.model.ContentSafetyFilter
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.ui.theme.ApertureColors
import kotlinx.coroutines.delay
import kotlin.math.absoluteValue

private const val AUTO_ADVANCE_MS = 7000L

// Enough laps that nobody reaches an end; starting in the middle lets both directions wrap.
private const val LOOP_LAPS = 1000

/**
 * Stationary artwork-derived ambient backdrop rendered as a sibling behind PullToRefreshBox
 * so pulling the foreground LazyColumn downward never drags or clips the gradient.
 */
@Composable
internal fun StationaryHeroAmbientBackdrop(
    targetTint: Color,
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    val background = ApertureColors.PureBlack
    val tint by animateColorAsState(
        targetValue = targetTint.takeOrElse { background },
        animationSpec = tween(900),
        label = "stationary_hero_tint",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = if (listState.firstVisibleItemIndex > 0) {
                    0f
                } else {
                    (1f - listState.firstVisibleItemScrollOffset / (size.height * 0.85f).coerceAtLeast(1f))
                        .coerceIn(0f, 1f)
                }
            }
            .drawBehind {
                drawRect(
                    Brush.verticalGradient(
                        listOf(tint, tint.copy(alpha = 0.55f), tint.copy(alpha = 0f)),
                    ),
                )
            },
    )
}

/**
 * Featured titles at the top of Home. Phones get peeking poster cards on a backdrop tinted by the
 * artwork; tablets and TV get one full-width backdrop.
 */
@Composable
fun HeroCarousel(
    items: List<MediaItem>,
    onOpen: (MediaItem) -> Unit,
    onPlay: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    playLabel: String = "Play",
    onAmbientTintChanged: ((Color) -> Unit)? = null,
    header: @Composable () -> Unit,
) {
    val allowNsfw = LocalAllowNsfw.current
    val titles = remember(items, allowNsfw) {
        if (allowNsfw) items else items.filter { ContentSafetyFilter.isSafe(it) }
    }
    if (titles.isEmpty()) {
        header()
        return
    }
    val isTv = LocalIsTv.current
    key(titles.map { it.id }) {
        val pagerState = rememberPagerState(
            initialPage = if (!isTv && titles.size > 1) titles.size * LOOP_LAPS / 2 else 0,
            pageCount = { if (!isTv && titles.size > 1) titles.size * LOOP_LAPS else 1 },
        )
        var hasFocus by remember { mutableStateOf(false) }
        AutoAdvance(pagerState, enabled = !isTv && titles.size > 1 && !hasFocus)

        BoxWithConstraints(
            modifier
                .fillMaxWidth()
                .apertureContentEntrance(key = "hero_${titles.firstOrNull()?.id.orEmpty()}")
                .onFocusChanged { hasFocus = it.hasFocus }
                .testTag("home_hero"),
        ) {
            val screenHeight = LocalConfiguration.current.screenHeightDp.dp
            when {
                isTv -> {
                    StaticTvSpotlightHero(titles.first(), (screenHeight * 0.78f).coerceIn(360.dp, 640.dp), playLabel, onOpen, onPlay, header)
                }
                maxWidth >= 700.dp -> {
                    val cardHeight = (screenHeight * 0.62f).coerceIn(360.dp, 580.dp)
                    TabletCardHero(titles, pagerState, cardHeight, playLabel, onOpen, onPlay, onAmbientTintChanged, header)
                }
                else -> {
                    val cardHeight = ((maxWidth - 72.dp) * 1.38f).coerceAtMost(screenHeight * 0.6f)
                    PosterHero(titles, pagerState, cardHeight.coerceAtLeast(300.dp), playLabel, onOpen, onPlay, onAmbientTintChanged, header)
                }
            }
        }
    }
}

@Composable
private fun AutoAdvance(pagerState: PagerState, enabled: Boolean) {
    val isDragged by pagerState.interactionSource.collectIsDraggedAsState()
    val context = LocalContext.current
    // Content that moves by itself makes TalkBack lose its place.
    val screenReaderOn = remember(context) {
        context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
    }
    LaunchedEffect(pagerState.settledPage, isDragged, enabled) {
        if (!enabled || isDragged || screenReaderOn) return@LaunchedEffect
        delay(AUTO_ADVANCE_MS)
        if (pagerState.canScrollForward) {
            pagerState.animateScrollToPage(pagerState.currentPage + 1, animationSpec = tween(750, easing = FastOutSlowInEasing))
        }
    }
}

private fun PagerState.offsetOf(page: Int): Float = (currentPage - page) + currentPageOffsetFraction

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PosterHero(
    titles: List<MediaItem>,
    pagerState: PagerState,
    cardHeight: androidx.compose.ui.unit.Dp,
    playLabel: String,
    onOpen: (MediaItem) -> Unit,
    onPlay: (MediaItem) -> Unit,
    onAmbientTintChanged: ((Color) -> Unit)? = null,
    header: @Composable () -> Unit,
) {
    val background = ApertureColors.PureBlack
    val current = titles[pagerState.currentPage % titles.size]
    val rawTint = rememberArtworkTint(current.posterUrl)
    LaunchedEffect(rawTint, onAmbientTintChanged) {
        onAmbientTintChanged?.invoke(rawTint)
    }
    val tint by animateColorAsState(
        targetValue = rawTint.takeOrElse { background },
        animationSpec = tween(900),
        label = "hero_tint",
    )
    val actions = LocalTitleActions.current
    val catalogId = LocalCatalogId.current
    val shape = RoundedCornerShape(32.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onAmbientTintChanged == null) {
                    Modifier.drawBehind {
                        drawRect(Brush.verticalGradient(listOf(tint, tint.copy(alpha = 0.55f), tint.copy(alpha = 0f))))
                    }
                } else {
                    Modifier
                },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        header()
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 36.dp),
            pageSpacing = 12.dp,
        ) { page ->
            val item = titles[page % titles.size]
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(cardHeight)
                    .graphicsLayer {
                        val distance = pagerState.offsetOf(page).absoluteValue.coerceIn(0f, 1f)
                        scaleY = 1f - 0.08f * distance
                        alpha = 1f - 0.45f * distance
                    }
                    .clip(shape)
                    .background(ApertureColors.CharcoalElevated)
                    .combinedClickable(
                        onClickLabel = "Open details",
                        onLongClickLabel = "More options",
                        onLongClick = { actions.showMenu(item, catalogId) { onOpen(item) } },
                        onClick = { onOpen(item) },
                    ),
            ) {
                AsyncImage(
                    model = item.posterUrl.ifBlank { item.backdropUrl },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.12f
                            scaleY = 1.12f
                            translationX = pagerState.offsetOf(page).coerceIn(-1f, 1f) * size.width * 0.05f
                        },
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.40f to Color.Transparent,
                                0.72f to Color.Black.copy(alpha = 0.62f),
                                1f to Color.Black.copy(alpha = 0.92f),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.headlineLarge,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TitleMetaLine(item, color = Color.White.copy(alpha = 0.78f), maxGenres = 2)
                    HeroButtons(item, playLabel, onPlay, Modifier.fillMaxWidth().padding(top = 6.dp), fill = true)
                }
            }
        }
        HeroIndicator(titles.size, pagerState.currentPage % titles.size)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TabletCardHero(
    titles: List<MediaItem>,
    pagerState: PagerState,
    cardHeight: androidx.compose.ui.unit.Dp,
    playLabel: String,
    onOpen: (MediaItem) -> Unit,
    onPlay: (MediaItem) -> Unit,
    onAmbientTintChanged: ((Color) -> Unit)? = null,
    header: @Composable () -> Unit,
) {
    val background = ApertureColors.PureBlack
    val current = titles[pagerState.currentPage % titles.size]
    val rawTint = rememberArtworkTint(current.backdropUrl.ifBlank { current.posterUrl })
    LaunchedEffect(rawTint, onAmbientTintChanged) {
        onAmbientTintChanged?.invoke(rawTint)
    }
    val tint by animateColorAsState(
        targetValue = rawTint.takeOrElse { background },
        animationSpec = tween(900),
        label = "tablet_hero_tint",
    )
    val actions = LocalTitleActions.current
    val catalogId = LocalCatalogId.current
    val shape = RoundedCornerShape(32.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onAmbientTintChanged == null) {
                    Modifier.drawBehind {
                        drawRect(Brush.verticalGradient(listOf(tint, tint.copy(alpha = 0.50f), tint.copy(alpha = 0f))))
                    }
                } else {
                    Modifier
                },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        header()
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 40.dp),
            pageSpacing = 14.dp,
        ) { page ->
            val item = titles[page % titles.size]
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(cardHeight)
                    .graphicsLayer {
                        val distance = pagerState.offsetOf(page).absoluteValue.coerceIn(0f, 1f)
                        scaleY = 1f - 0.06f * distance
                        alpha = 1f - 0.40f * distance
                    }
                    .clip(shape)
                    .background(ApertureColors.CharcoalElevated)
                    .combinedClickable(
                        onClickLabel = "Open details",
                        onLongClickLabel = "More options",
                        onLongClick = { actions.showMenu(item, catalogId) { onOpen(item) } },
                        onClick = { onOpen(item) },
                    ),
            ) {
                AsyncImage(
                    model = item.backdropUrl.ifBlank { item.posterUrl },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.04f
                            scaleY = 1.04f
                            translationX = pagerState.offsetOf(page).coerceIn(-1f, 1f) * size.width * 0.04f
                        },
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.30f to Color.Transparent,
                                0.66f to Color.Black.copy(alpha = 0.58f),
                                1f to Color.Black.copy(alpha = 0.90f),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.displaySmall,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TitleMetaLine(item, color = Color.White.copy(alpha = 0.80f), maxGenres = 3)
                    if (item.description.isNotBlank()) {
                        Text(
                            text = item.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.70f),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    HeroButtons(
                        item = item,
                        playLabel = playLabel,
                        onPlay = onPlay,
                        modifier = Modifier.padding(top = 4.dp),
                        fill = false,
                        onOpen = onOpen,
                    )
                }
            }
        }
        HeroIndicator(titles.size, pagerState.currentPage % titles.size)
    }
}

@Composable
private fun StaticTvSpotlightHero(
    item: MediaItem,
    height: androidx.compose.ui.unit.Dp,
    playLabel: String,
    onOpen: (MediaItem) -> Unit,
    onPlay: (MediaItem) -> Unit,
    header: @Composable () -> Unit,
) {
    val background = ApertureColors.PureBlack
    val heroHeight = with(LocalDensity.current) { height.roundToPx().toDp() }
    val context = LocalContext.current
    val backdropUrl = item.backdropUrl.ifBlank { item.posterUrl }
    val backdropRequest = remember(context, backdropUrl) {
        ImageRequest.Builder(context)
            .data(backdropUrl)
            .crossfade(0)
            .size(1280, 720)
            .build()
    }
    val horizontalScrim = remember(background) {
        Brush.horizontalGradient(
            0f to background.copy(alpha = 0.96f),
            0.42f to background.copy(alpha = 0.78f),
            0.72f to background.copy(alpha = 0.24f),
            1f to background.copy(alpha = 0f),
        )
    }
    val verticalScrim = remember(background) {
        Brush.verticalGradient(
            0f to background.copy(alpha = 0.58f),
            0.18f to background.copy(alpha = 0.10f),
            0.55f to background.copy(alpha = 0f),
            0.94f to background,
            1f to background,
        )
    }
    Box(Modifier.fillMaxWidth().height(heroHeight).clipToBounds()) {
        AsyncImage(
            model = backdropRequest,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxSize().clipToBounds(),
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(horizontalScrim)
                .background(verticalScrim),
        )
        // Solid bottom mask guarantees zero 1px un-scrimmed bleed at the hero/background seam.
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
                .widthIn(max = 580.dp)
                .padding(start = 28.dp, end = 28.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.displayMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            TitleMetaLine(item, color = Color.White.copy(alpha = 0.88f))
            if (item.description.isNotBlank()) {
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.82f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            HeroButtons(item, playLabel, onPlay, Modifier.padding(top = 6.dp), onOpen = onOpen)
        }
        header()
    }
}

@Composable
private fun HeroButtons(
    item: MediaItem,
    playLabel: String,
    onPlay: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    fill: Boolean = false,
    onOpen: ((MediaItem) -> Unit)? = null,
) {
    val actions = LocalTitleActions.current
    val catalogId = LocalCatalogId.current
    val saved = item.id in actions.watchlistIds
    val isTv = LocalIsTv.current
    Row(
        modifier = modifier.then(if (isTv) Modifier.focusGroup() else Modifier),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val share = if (fill) Modifier.weight(1f) else Modifier
        val isIosLight = !isTv && LocalUiStyle.current == com.aperture.app.domain.model.ApertureUiStyle.IOS && ApertureColors.IsLight
        if (!isIosLight) {
            PillButton(playLabel, Icons.Rounded.PlayArrow, onClick = { onPlay(item) }, modifier = share, prominent = true, compact = true)
        }
        if (isTv) {
            val isExpressive = LocalUiStyle.current == com.aperture.app.domain.model.ApertureUiStyle.EXPRESSIVE
            val tonalBg = if (isExpressive) ApertureColors.SecondaryContainer.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.18f)
            val tonalFg = if (isExpressive) ApertureColors.OnSecondaryContainer else Color.White
            FilledTonalIconButton(
                onClick = { actions.toggleWatchlist(item, catalogId) },
                shape = CircleShape,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = tonalBg,
                    contentColor = tonalFg,
                ),
                modifier = Modifier
                    .size(44.dp)
                    .apertureFocusRing(shape = CircleShape)
                    .testTag("hero_watchlist_icon_button"),
            ) {
                Icon(
                    imageVector = if (saved) Icons.Rounded.Check else Icons.Rounded.Add,
                    contentDescription = if (saved) "Saved in My List" else "Add to My List",
                    modifier = Modifier.size(20.dp),
                )
            }
            if (onOpen != null) {
                FilledTonalIconButton(
                    onClick = { onOpen(item) },
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = tonalBg,
                        contentColor = tonalFg,
                    ),
                    modifier = Modifier
                        .size(44.dp)
                        .apertureFocusRing(shape = CircleShape)
                        .testTag("hero_details_icon_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = "Details",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        } else {
            if (isIosLight) {
                Button(
                    onClick = { onPlay(item) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF111216)),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = share.height(42.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(playLabel, style = MaterialTheme.typography.labelLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1)
                }
                Button(
                    onClick = { actions.toggleWatchlist(item, catalogId) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.22f), contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = share.height(42.dp),
                ) {
                    Icon(if (saved) Icons.Rounded.Check else Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(if (saved) "Saved" else "My List", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
                if (onOpen != null) {
                    Button(
                        onClick = { onOpen(item) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.22f), contentColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        modifier = Modifier.height(42.dp),
                    ) {
                        Text("Details", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            } else {
                PillButton(
                    label = if (saved) "Saved" else "My List",
                    icon = if (saved) Icons.Rounded.Check else Icons.Rounded.Add,
                    onClick = { actions.toggleWatchlist(item, catalogId) },
                    modifier = share,
                    compact = true,
                )
                if (onOpen != null) PillButton("Details", null, onClick = { onOpen(item) }, compact = true)
            }
        }
    }
}

@Composable
private fun HeroIndicator(count: Int, selected: Int) {
    if (count < 2) return
    val dotColor = if (ApertureColors.IsLight) Color(0xFF111216) else Color.White
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(count) { index ->
            val width by animateDpAsState(if (index == selected) 20.dp else 6.dp, label = "hero_dot")
            Box(
                Modifier
                    .size(width = width, height = 6.dp)
                    .clip(CircleShape)
                    .background(dotColor.copy(alpha = if (index == selected) 0.90f else 0.24f)),
            )
        }
    }
}
