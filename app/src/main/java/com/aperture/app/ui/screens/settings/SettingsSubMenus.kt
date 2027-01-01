package com.aperture.app.ui.screens.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.SwipeRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aperture.app.BuildConfig
import com.aperture.app.R
import com.aperture.app.data.logging.DiagnosticsLogSummary
import com.aperture.app.data.update.AppUpdateChecker
import com.aperture.app.data.update.UpdateCheckState
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.domain.model.AudioNightMode
import com.aperture.app.domain.model.ExpressiveColorTheme
import com.aperture.app.domain.model.MangaPageAnimation
import com.aperture.app.domain.model.MangaReaderTheme
import com.aperture.app.domain.model.MangaReadingModePref
import com.aperture.app.domain.model.MangaSpreadMode
import com.aperture.app.domain.model.PlaybackPreferenceResolver
import com.aperture.app.domain.model.PlayerTarget
import com.aperture.app.domain.model.PlayerUiScale
import com.aperture.app.domain.model.UserPreferences
import com.aperture.app.ui.components.ApertureSwitch
import com.aperture.app.ui.components.ApertureWavyProgressBar
import com.aperture.app.ui.components.GlassPanel
import com.aperture.app.ui.components.LocalUiStyle
import com.aperture.app.ui.components.LocalUseGlassUi
import com.aperture.app.ui.components.RoundIconButton
import com.aperture.app.ui.components.apertureFocusRing
import com.aperture.app.ui.components.aperturePressScale
import com.aperture.app.ui.screens.player.ExternalVideoApp
import com.aperture.app.ui.screens.player.queryInstalledVideoPlayers
import com.aperture.app.ui.theme.ApertureColors
import com.aperture.app.ui.theme.ApertureMotion
import com.aperture.app.ui.theme.expressivePaletteFor

@Composable
internal fun SettingsSubMenuHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    showBackButton: Boolean = true,
) {
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        if (showBackButton) {
            RoundIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                label = "Back to Settings",
                onClick = onBack,
                modifier = Modifier.offset(x = (-4).dp).testTag("settings_submenu_back_button"),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineLarge,
            color = ApertureColors.TextPrimary,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = ApertureColors.TextTertiary)
    }
}

@Composable
internal fun AppearanceSubMenu(
    prefs: UserPreferences,
    onSelectUiStyle: (ApertureUiStyle) -> Unit,
    onSelectExpressiveColor: (ExpressiveColorTheme) -> Unit,
    onSetAmoledBlack: (Boolean) -> Unit,
    onSetSubtleBlur: (Boolean) -> Unit,
    onSetNavBlur: (Boolean) -> Unit = {},
    onSetStatusBarBlur: (Boolean) -> Unit = {},
    onSetPredictiveGestures: (Boolean) -> Unit = {},
) {
    val selectedStyle = ApertureUiStyle.fromKey(prefs.uiStyle)
    val selectedColorTheme = ExpressiveColorTheme.fromKey(prefs.expressiveColorTheme)

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SettingsSection(title = "UI Style") {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE) {
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                        } else {
                            Modifier
                        },
                    )
                    .padding(14.dp),
            ) {
                val isWideRow = maxWidth >= 560.dp
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Choose how cards, loaders, player controls, navigation bar, and glass depth behave across Aperture",
                        style = MaterialTheme.typography.bodySmall,
                        color = ApertureColors.TextTertiary,
                    )
                    if (isWideRow) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            UiStyleOptionCard(
                                style = ApertureUiStyle.IOS,
                                selected = selectedStyle == ApertureUiStyle.IOS,
                                expressiveColorTheme = selectedColorTheme,
                                onClick = { onSelectUiStyle(ApertureUiStyle.IOS) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_ui_style_ios"),
                            )
                            UiStyleOptionCard(
                                style = ApertureUiStyle.EXPRESSIVE,
                                selected = selectedStyle == ApertureUiStyle.EXPRESSIVE,
                                expressiveColorTheme = selectedColorTheme,
                                onClick = { onSelectUiStyle(ApertureUiStyle.EXPRESSIVE) },
                                isFeatured = false,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_ui_style_expressive"),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            UiStyleOptionCard(
                                style = ApertureUiStyle.GLASS,
                                selected = selectedStyle == ApertureUiStyle.GLASS,
                                expressiveColorTheme = selectedColorTheme,
                                onClick = { onSelectUiStyle(ApertureUiStyle.GLASS) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_ui_style_glass"),
                            )
                            UiStyleOptionCard(
                                style = ApertureUiStyle.CLASSIC,
                                selected = selectedStyle == ApertureUiStyle.CLASSIC,
                                expressiveColorTheme = selectedColorTheme,
                                onClick = { onSelectUiStyle(ApertureUiStyle.CLASSIC) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_ui_style_classic"),
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            UiStyleOptionCard(
                                style = ApertureUiStyle.IOS,
                                selected = selectedStyle == ApertureUiStyle.IOS,
                                expressiveColorTheme = selectedColorTheme,
                                onClick = { onSelectUiStyle(ApertureUiStyle.IOS) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_ui_style_ios"),
                            )
                            UiStyleOptionCard(
                                style = ApertureUiStyle.EXPRESSIVE,
                                selected = selectedStyle == ApertureUiStyle.EXPRESSIVE,
                                expressiveColorTheme = selectedColorTheme,
                                onClick = { onSelectUiStyle(ApertureUiStyle.EXPRESSIVE) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_ui_style_expressive"),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            UiStyleOptionCard(
                                style = ApertureUiStyle.GLASS,
                                selected = selectedStyle == ApertureUiStyle.GLASS,
                                expressiveColorTheme = selectedColorTheme,
                                onClick = { onSelectUiStyle(ApertureUiStyle.GLASS) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_ui_style_glass"),
                            )
                            UiStyleOptionCard(
                                style = ApertureUiStyle.CLASSIC,
                                selected = selectedStyle == ApertureUiStyle.CLASSIC,
                                expressiveColorTheme = selectedColorTheme,
                                onClick = { onSelectUiStyle(ApertureUiStyle.CLASSIC) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_ui_style_classic"),
                            )
                        }
                    }
                }
            }
        }

        SettingsSection(title = "Color Palette") {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE) {
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                        } else {
                            Modifier
                        },
                    )
                    .padding(14.dp),
            ) {
                val columns = if (maxWidth >= 540.dp) 4 else 2
                val rows = ExpressiveColorTheme.entries.chunked(columns)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Applies to ${selectedStyle.label} — changes background, cards, glass tint, and accents",
                        style = MaterialTheme.typography.bodySmall,
                        color = ApertureColors.TextTertiary,
                    )
                    rows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rowItems.forEach { colorTheme ->
                                ExpressiveColorOptionCard(
                                    colorTheme = colorTheme,
                                    selected = selectedColorTheme == colorTheme,
                                    onClick = { onSelectExpressiveColor(colorTheme) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_expressive_color_${colorTheme.key}"),
                                )
                            }
                            repeat(columns - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        SettingsSection(title = "Display") {
            SettingsToggleRow(
                icon = Icons.Rounded.Contrast,
                title = "AMOLED Pure Black",
                subtitle = "True #000000 black background to save battery on OLED screens",
                checked = prefs.amoledBlackMode,
                onCheckedChange = onSetAmoledBlack,
                modifier = Modifier.testTag("settings_amoled_black"),
            )
            if (selectedStyle != ApertureUiStyle.CLASSIC) {
                SettingsDivider()
                SettingsToggleRow(
                    icon = Icons.Rounded.BlurOn,
                    title = "Glass Highlights",
                    subtitle = "Soft specular sheen on glass panels and floating dock",
                    checked = prefs.subtleBlurEnabled,
                    onCheckedChange = onSetSubtleBlur,
                    modifier = Modifier.testTag("settings_subtle_blur"),
                )
                SettingsDivider()
                SettingsToggleRow(
                    icon = Icons.Rounded.BlurOn,
                    title = "Navigation Bar Blur",
                    subtitle = "Subtle frosted blur behind the bottom navigation bar",
                    checked = prefs.navBlurEnabled,
                    onCheckedChange = onSetNavBlur,
                    modifier = Modifier.testTag("settings_nav_blur"),
                )
                SettingsDivider()
                SettingsToggleRow(
                    icon = Icons.Rounded.BlurOn,
                    title = "Status Bar Scrim Blur",
                    subtitle = "Progressive blur behind the clock and battery while scrolling",
                    checked = prefs.statusBarBlurEnabled,
                    onCheckedChange = onSetStatusBarBlur,
                    modifier = Modifier.testTag("settings_status_bar_blur"),
                )
            }
            SettingsDivider()
            SettingsToggleRow(
                icon = Icons.Rounded.SwipeRight,
                title = "Predictive gestures",
                subtitle = "Follow your finger while swiping back; off plays a slide animation.",
                checked = prefs.predictiveGesturesEnabled,
                onCheckedChange = onSetPredictiveGestures,
                modifier = Modifier.testTag("settings_predictive_gestures"),
            )
        }
    }
}

@Composable
private fun ExpressiveColorOptionCard(
    colorTheme: ExpressiveColorTheme,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val palette = remember(colorTheme, context) {
        expressivePaletteFor(colorTheme, amoledBlack = false, context = context)
    }
    val shape = RoundedCornerShape(18.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val borderColor by animateColorAsState(
        targetValue = if (selected) palette.accentWhite else ApertureColors.GlassBorderSubtle,
        animationSpec = ApertureMotion.spatialDefault(),
        label = "expressive_color_border",
    )

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 112.dp)
            .aperturePressScale(interactionSource = interactionSource)
            .clip(shape)
            .background(
                if (selected) palette.expressiveContainer else palette.expressiveSurface,
            )
            .border(
                width = if (selected) 1.5.dp else 0.75.dp,
                color = borderColor,
                shape = shape,
            )
            .apertureFocusRing(shape = shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
            )
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Mini color preview showing canvas + primary/secondary/tertiary swatches + M3 CTA pill
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.pureBlack)
                .border(0.5.dp, palette.glassBorder, RoundedCornerShape(12.dp))
                .padding(6.dp),
        ) {
            Row(
                modifier = Modifier.align(Alignment.TopStart),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(palette.accentWhite),
                )
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(palette.tertiaryAccent),
                )
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(palette.accentContainer),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .width(28.dp)
                    .height(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(palette.accentWhite),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = colorTheme.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selected",
                    tint = palette.accentWhite,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

@Composable
private fun UiStyleOptionCard(
    style: ApertureUiStyle,
    selected: Boolean,
    expressiveColorTheme: ExpressiveColorTheme,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isFeatured: Boolean = false,
) {
    val context = LocalContext.current
    val isExpressiveOption = style == ApertureUiStyle.EXPRESSIVE
    val isIosOption = style == ApertureUiStyle.IOS
    val isGlassLike = style == ApertureUiStyle.GLASS || isIosOption
    val previewPalette = remember(style, expressiveColorTheme, context) {
        if (isExpressiveOption) {
            expressivePaletteFor(expressiveColorTheme, amoledBlack = true, context = context)
        } else {
            expressivePaletteFor(ExpressiveColorTheme.BLACK, amoledBlack = true)
        }
    }
    val shape = RoundedCornerShape(if (isIosOption) 14.dp else if (isExpressiveOption) 24.dp else 18.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            if (isIosOption) Color(0xFF0A84FF) else ApertureColors.AccentWhite
        } else {
            ApertureColors.GlassBorderSubtle
        },
        animationSpec = if (isExpressiveOption) ApertureMotion.spatialDefault() else tween(200),
        label = "ui_style_border",
    )
    val bgColor = when {
        isIosOption && ApertureColors.IsLight && selected -> Color(0xFFE6EAF2)
        isIosOption && ApertureColors.IsLight -> Color(0xFFFFFFFF)
        isIosOption && selected -> Color(0xFF1C2330)
        isIosOption -> Color(0xFF1C1C1E)
        selected && isExpressiveOption -> previewPalette.accentContainer.copy(alpha = 0.55f)
        isExpressiveOption -> previewPalette.charcoalElevated
        selected && isGlassLike -> Color(0xAA1C1C24)
        isGlassLike -> Color(0x7014141A)
        selected -> ApertureColors.CharcoalElevated
        else -> ApertureColors.Charcoal
    }

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = if (isFeatured) 136.dp else 140.dp)
            .aperturePressScale(interactionSource = interactionSource)
            .clip(shape)
            .background(bgColor)
            .border(
                width = if (selected) 2.dp else if (isExpressiveOption) 0.dp else 0.75.dp,
                color = if (isExpressiveOption && !selected) Color.Transparent else borderColor,
                shape = shape,
            )
            .apertureFocusRing(shape = shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Mini UI preview showing the card + curved nav bar + wavy bar difference
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(if (isExpressiveOption) 14.dp else 12.dp))
                .background(
                    when {
                        isExpressiveOption -> Brush.verticalGradient(
                            colors = listOf(previewPalette.charcoal, previewPalette.surfaceDark),
                        )
                        isGlassLike -> Brush.verticalGradient(
                            colors = listOf(Color(0xFF1A1B24), Color(0xFF0A0A0E)),
                        )
                        else -> Brush.verticalGradient(
                            colors = listOf(Color(0xFF0A0A0A), Color(0xFF000000)),
                        )
                    },
                )
                .then(
                    if (isExpressiveOption) {
                        Modifier
                    } else {
                        Modifier.border(0.5.dp, previewPalette.glassBorderSubtle, RoundedCornerShape(12.dp))
                    },
                )
                .padding(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopStart),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isExpressiveOption) {
                    // Mini M3 Expressive toggle pill
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(14.dp)
                            .clip(CircleShape)
                            .background(previewPalette.accentWhite)
                            .padding(end = 2.dp),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(previewPalette.onAccent),
                        )
                    }
                    // Mini M3 Expressive thick wavy bar
                    ApertureWavyProgressBar(
                        progress = 0.68f,
                        animateWave = true,
                        height = 10.dp,
                        strokeWidth = 2.5.dp,
                        waveAmplitude = 1.6.dp,
                        wavelength = 12.dp,
                        color = previewPalette.accentWhite,
                        trackColor = previewPalette.secondaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .weight(0.68f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(if (isGlassLike) 8.dp else 5.dp))
                            .background(
                                if (isGlassLike) Color.White.copy(alpha = 0.14f)
                                else ApertureColors.CharcoalElevated,
                            )
                            .border(
                                0.5.dp,
                                if (isGlassLike) Color.White.copy(alpha = 0.28f)
                                else ApertureColors.GlassBorderSubtle,
                                RoundedCornerShape(if (isGlassLike) 8.dp else 5.dp),
                            ),
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(18.dp)
                        .clip(if (isExpressiveOption) CircleShape else RoundedCornerShape(if (isGlassLike) 12.dp else 7.dp))
                        .background(
                            if (isExpressiveOption) previewPalette.charcoalElevated
                            else if (isGlassLike) Color(0xB31B1B22)
                            else Color(0xFF151517),
                        )
                        .then(
                            if (isExpressiveOption) {
                                Modifier
                            } else {
                                Modifier.border(
                                    0.75.dp,
                                    if (isGlassLike) Color.White.copy(alpha = 0.32f)
                                    else ApertureColors.GlassBorderSubtle,
                                    RoundedCornerShape(if (isGlassLike) 12.dp else 7.dp),
                                )
                            },
                        ),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Box(
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .width(24.dp)
                            .height(11.dp)
                            .clip(CircleShape)
                            .background(
                                if (isExpressiveOption) previewPalette.secondaryContainer
                                else if (isGlassLike) Color.White.copy(alpha = 0.30f)
                                else ApertureColors.CharcoalElevated,
                            ),
                    )
                }
                if (isExpressiveOption) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(previewPalette.accentContainer),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = if (isGlassLike) Icons.Rounded.AutoAwesome else Icons.Rounded.Layers,
                    contentDescription = null,
                    tint = if (selected) ApertureColors.AccentWhite else ApertureColors.TextSecondary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = style.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = ApertureColors.TextPrimary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selected",
                    tint = ApertureColors.AccentWhite,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Text(
            text = style.description,
            style = MaterialTheme.typography.labelSmall,
            color = ApertureColors.TextTertiary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun PlaybackSubMenu(
    prefs: UserPreferences,
    viewModel: SettingsViewModel,
) {
    val context = LocalContext.current
    var showPlayerTargetDialog by remember { mutableStateOf(false) }
    var showQualityMenu by remember { mutableStateOf(false) }
    var showAudioLanguageMenu by remember { mutableStateOf(false) }
    var showNightModeMenu by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showAspectMenu by remember { mutableStateOf(false) }
    var showSubtitleLanguageMenu by remember { mutableStateOf(false) }
    var showSubtitleSizeMenu by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        SettingsSection(title = "Video & Audio") {
            SettingsValueRow(
                icon = Icons.Rounded.OpenInNew,
                title = "Default Video Player",
                subtitle = if (PlayerTarget.isExternal(prefs.playerTarget)) {
                    "Prompts for quality before opening ${prefs.playerTargetName}"
                } else {
                    "Choose Aperture Player or any external video app"
                },
                value = prefs.playerTargetName,
                onClick = { showPlayerTargetDialog = true },
                modifier = Modifier.testTag("settings_player_target"),
            )
            SettingsDivider()
            SettingsDropdownRow(
                icon = Icons.Rounded.HighQuality,
                title = "Preferred Quality",
                subtitle = "Default resolution when starting playback",
                value = prefs.preferredQuality,
                expanded = showQualityMenu,
                onOpen = { showQualityMenu = true },
                onDismiss = { showQualityMenu = false },
                options = PlaybackPreferenceResolver.qualityOptions,
                onSelect = { q ->
                    showQualityMenu = false
                    viewModel.setPreferredQuality(q)
                },
                modifier = Modifier.testTag("settings_preferred_quality"),
            )
            SettingsDivider()
            SettingsDropdownRow(
                icon = Icons.Rounded.RecordVoiceOver,
                title = "Preferred Audio Language",
                subtitle = "Auto-selected dub or track when available",
                value = PlaybackPreferenceResolver.displayNameForAudio(prefs.preferredAudioLanguage),
                expanded = showAudioLanguageMenu,
                onOpen = { showAudioLanguageMenu = true },
                onDismiss = { showAudioLanguageMenu = false },
                options = PlaybackPreferenceResolver.audioLanguageOptions.map { it.label },
                onSelect = { label ->
                    showAudioLanguageMenu = false
                    val code = PlaybackPreferenceResolver.audioLanguageOptions
                        .firstOrNull { it.label == label }?.code ?: "en"
                    viewModel.setPreferredAudioLanguage(code)
                },
                modifier = Modifier.testTag("settings_preferred_audio_language"),
            )
            SettingsDivider()
            val currentNightMode = AudioNightMode.fromKey(prefs.audioNightMode)
            SettingsDropdownRow(
                icon = Icons.Rounded.GraphicEq,
                title = "Audio Night Mode",
                subtitle = currentNightMode.description,
                value = currentNightMode.label,
                expanded = showNightModeMenu,
                onOpen = { showNightModeMenu = true },
                onDismiss = { showNightModeMenu = false },
                options = AudioNightMode.entries.map { it.label },
                onSelect = { label ->
                    showNightModeMenu = false
                    val mode = AudioNightMode.entries
                        .firstOrNull { it.label == label } ?: AudioNightMode.OFF
                    viewModel.setAudioNightMode(mode.key)
                },
                modifier = Modifier.testTag("settings_audio_night_mode"),
            )
            SettingsDivider()
            SettingsDropdownRow(
                icon = Icons.Rounded.Speed,
                title = "Default Playback Speed",
                subtitle = "Applied automatically when starting playback",
                value = "${prefs.defaultPlaybackSpeed}x",
                expanded = showSpeedMenu,
                onOpen = { showSpeedMenu = true },
                onDismiss = { showSpeedMenu = false },
                options = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f).map { "${it}x" },
                onSelect = { label ->
                    showSpeedMenu = false
                    label.removeSuffix("x").toFloatOrNull()?.coerceIn(0.25f, 4.0f)?.let(viewModel::setPlaybackSpeed)
                },
                modifier = Modifier.testTag("settings_playback_speed"),
            )
            SettingsDivider()
            SettingsDropdownRow(
                icon = Icons.Rounded.AspectRatio,
                title = "Default Aspect Ratio",
                subtitle = "How videos fit the screen on launch",
                value = prefs.defaultAspectMode,
                expanded = showAspectMenu,
                onOpen = { showAspectMenu = true },
                onDismiss = { showAspectMenu = false },
                options = listOf("Fit", "Slight Zoom", "Fill", "Zoom", "Stretch"),
                onSelect = { mode ->
                    showAspectMenu = false
                    viewModel.setDefaultAspectMode(mode)
                },
                modifier = Modifier.testTag("settings_default_aspect_mode"),
            )
            SettingsDivider()
            PlayerUiScaleSelectorRow(
                selectedScale = PlayerUiScale.fromKey(prefs.playerUiScale),
                onSelect = { scale -> viewModel.setPlayerUiScale(scale.key) },
            )
            SettingsDivider()
            SettingsToggleRow(
                icon = Icons.Rounded.PictureInPictureAlt,
                title = "Auto-Enter Picture-in-Picture",
                subtitle = "Minimize into a playable floating window when leaving",
                checked = prefs.autoEnterPip,
                onCheckedChange = viewModel::setAutoEnterPip,
                modifier = Modifier.testTag("settings_auto_enter_pip"),
            )
            SettingsDivider()
            SettingsToggleRow(
                icon = Icons.Rounded.WbSunny,
                title = "Keep Screen On",
                subtitle = "Prevent the display from sleeping while playing",
                checked = prefs.keepScreenOn,
                onCheckedChange = viewModel::setKeepScreenOn,
                modifier = Modifier.testTag("settings_keep_screen_on"),
            )
            SettingsDivider()
            SettingsToggleRow(
                icon = Icons.Rounded.PlayCircleOutline,
                title = "Resume Playback",
                subtitle = "Continue from your last saved timestamp",
                checked = prefs.resumePlayback,
                onCheckedChange = viewModel::setResumePlayback,
                modifier = Modifier.testTag("settings_resume_playback"),
            )
            SettingsDivider()
            SettingsToggleRow(
                icon = Icons.Rounded.SkipNext,
                title = "Auto-Play Next Episode",
                subtitle = "Automatically advance in series and anime",
                checked = prefs.autoPlayNextEpisode,
                onCheckedChange = viewModel::setAutoPlayNext,
                modifier = Modifier.testTag("settings_autoplay_next"),
            )
        }

        SettingsSection(title = "Subtitles") {
            SettingsToggleRow(
                icon = Icons.Rounded.ClosedCaption,
                title = "Enable Subtitles by Default",
                subtitle = "Auto-select matching captions when available",
                checked = prefs.subtitleEnabled,
                onCheckedChange = viewModel::setSubtitleEnabled,
                modifier = Modifier.testTag("settings_subtitle_enabled"),
            )
            SettingsDivider()
            SettingsDropdownRow(
                icon = Icons.Rounded.Translate,
                title = "Preferred Subtitle Language",
                value = PlaybackPreferenceResolver.displayNameForSubtitle(prefs.subtitleLanguage),
                expanded = showSubtitleLanguageMenu,
                onOpen = { showSubtitleLanguageMenu = true },
                onDismiss = { showSubtitleLanguageMenu = false },
                options = PlaybackPreferenceResolver.subtitleLanguageOptions.map { it.label },
                onSelect = { label ->
                    showSubtitleLanguageMenu = false
                    val code = PlaybackPreferenceResolver.subtitleLanguageOptions
                        .firstOrNull { it.label == label }?.code ?: "en"
                    viewModel.setSubtitleLanguage(code)
                },
                modifier = Modifier.testTag("settings_subtitle_language"),
            )
            SettingsDivider()
            val sizeOptions = listOf(14f, 16f, 18f, 22f, 26f, 30f)
            SettingsDropdownRow(
                icon = Icons.Rounded.FormatSize,
                title = "Subtitle Text Size",
                value = "${prefs.subtitleFontSizeSp.toInt()}sp",
                expanded = showSubtitleSizeMenu,
                onOpen = { showSubtitleSizeMenu = true },
                onDismiss = { showSubtitleSizeMenu = false },
                options = sizeOptions.map { "${it.toInt()}sp" },
                onSelect = { label ->
                    showSubtitleSizeMenu = false
                    label.removeSuffix("sp").toFloatOrNull()?.let(viewModel::setSubtitleFontSize)
                },
                modifier = Modifier.testTag("settings_subtitle_size"),
            )
        }
    }

    if (showPlayerTargetDialog) {
        SelectVideoPlayerDialog(
            selectedTarget = prefs.playerTarget,
            context = context,
            onSelectTarget = { target, label ->
                viewModel.setPlayerTarget(target, label)
                showPlayerTargetDialog = false
            },
            onDismiss = { showPlayerTargetDialog = false },
        )
    }
}

@Composable
private fun PlayerUiScaleSelectorRow(
    selectedScale: PlayerUiScale,
    onSelect: (PlayerUiScale) -> Unit,
) {
    val useGlass = LocalUseGlassUi.current
    val previewFactor = selectedScale.factor
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsLeadingIcon(icon = Icons.Rounded.FormatSize)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Player Controls Size",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = ApertureColors.TextPrimary,
                )
                Text(
                    text = selectedScale.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = ApertureColors.TextTertiary,
                )
            }
        }

        // Frosted segmented selector for Small / Normal / Zoomed
        val isExpressiveScale = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
        if (isExpressiveScale) {
            val scheme = MaterialTheme.colorScheme
            val presets = PlayerUiScale.entries
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                presets.forEachIndexed { index, preset ->
                    val isSelected = preset == selectedScale
                    val startRadius by animateDpAsState(
                        targetValue = if (isSelected || index == 0) 24.dp else 8.dp,
                        animationSpec = ApertureMotion.spatialExpressiveBounce(),
                        label = "m3e_player_scale_start_$index",
                    )
                    val endRadius by animateDpAsState(
                        targetValue = if (isSelected || index == presets.lastIndex) 24.dp else 8.dp,
                        animationSpec = ApertureMotion.spatialExpressiveBounce(),
                        label = "m3e_player_scale_end_$index",
                    )
                    val chipShape = RoundedCornerShape(
                        topStart = startRadius,
                        bottomStart = startRadius,
                        topEnd = endRadius,
                        bottomEnd = endRadius,
                    )
                    val bgColor by animateColorAsState(
                        targetValue = if (isSelected) scheme.primary else scheme.surfaceContainerHigh,
                        animationSpec = ApertureMotion.effectsDefault(),
                        label = "m3e_player_scale_bg_$index",
                    )
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) scheme.onPrimary else scheme.onSurfaceVariant,
                        animationSpec = ApertureMotion.effectsDefault(),
                        label = "m3e_player_scale_fg_$index",
                    )
                    Surface(
                        shape = chipShape,
                        color = bgColor,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .apertureFocusRing(shape = chipShape)
                            .clip(chipShape)
                            .clickable { onSelect(preset) }
                            .testTag("settings_player_scale_${preset.key}"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = textColor,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Borderless tonal M3 Expressive preview container
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = scheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "04:12 / 24:00",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = MaterialTheme.typography.labelSmall.fontSize * previewFactor,
                            ),
                            fontWeight = FontWeight.Medium,
                            color = scheme.onSurfaceVariant,
                        )
                        Surface(
                            shape = CircleShape,
                            color = scheme.secondaryContainer,
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    horizontal = (12f * previewFactor).dp,
                                    vertical = (5f * previewFactor).dp,
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy((4f * previewFactor).dp),
                            ) {
                                Text(
                                    text = "Skip Intro",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = MaterialTheme.typography.labelSmall.fontSize * previewFactor,
                                    ),
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSecondaryContainer,
                                )
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = null,
                                    tint = scheme.onSecondaryContainer,
                                    modifier = Modifier.size((14f * previewFactor).dp),
                                )
                            }
                        }
                    }
                    ApertureWavyProgressBar(
                        progress = 0.42f,
                        animateWave = false,
                        height = (12f * previewFactor).dp,
                        strokeWidth = (3.4f * previewFactor).dp,
                        waveAmplitude = (2.4f * previewFactor).dp,
                        wavelength = (22f * previewFactor).dp,
                        color = scheme.primary,
                        trackColor = scheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (useGlass) ApertureColors.DockSurface.copy(alpha = 0.7f) else ApertureColors.CharcoalElevated,
                border = BorderStroke(0.75.dp, ApertureColors.GlassBorder.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    PlayerUiScale.entries.forEach { preset ->
                        val isSelected = preset == selectedScale
                        val chipShape = RoundedCornerShape(10.dp)
                        val bgColor by animateColorAsState(
                            targetValue = if (isSelected) ApertureColors.AccentWhite else Color.Transparent,
                            animationSpec = tween(180),
                            label = "player_scale_chip_bg",
                        )
                        val textColor by animateColorAsState(
                            targetValue = if (isSelected) ApertureColors.OnAccent else ApertureColors.TextSecondary,
                            animationSpec = tween(180),
                            label = "player_scale_chip_fg",
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .apertureFocusRing(shape = chipShape)
                                .clip(chipShape)
                                .background(bgColor)
                                .clickable { onSelect(preset) }
                                .testTag("settings_player_scale_${preset.key}"),
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = textColor,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Compact live visual preview of seekbar + Skip Intro pill at the chosen scale
            GlassPanel(
                shape = RoundedCornerShape(14.dp),
                borderColor = ApertureColors.GlassBorder.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "04:12 / 24:00",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = MaterialTheme.typography.labelSmall.fontSize * previewFactor,
                            ),
                            color = ApertureColors.TextSecondary,
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = ApertureColors.DockSurface.copy(alpha = 0.85f),
                            border = BorderStroke(0.75.dp, ApertureColors.GlassBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    horizontal = (10f * previewFactor).dp,
                                    vertical = (4f * previewFactor).dp,
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy((4f * previewFactor).dp),
                            ) {
                                Text(
                                    text = "Skip Intro",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = MaterialTheme.typography.labelSmall.fontSize * previewFactor,
                                    ),
                                    fontWeight = FontWeight.SemiBold,
                                    color = ApertureColors.TextPrimary,
                                )
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = null,
                                    tint = ApertureColors.TextPrimary,
                                    modifier = Modifier.size((13f * previewFactor).dp),
                                )
                            }
                        }
                    }
                    ApertureWavyProgressBar(
                        progress = 0.42f,
                        animateWave = false,
                        height = (10f * previewFactor).dp,
                        strokeWidth = (2.6f * previewFactor).dp,
                        waveAmplitude = (1.8f * previewFactor).dp,
                        wavelength = (20f * previewFactor).dp,
                        color = ApertureColors.AccentWhite,
                        trackColor = ApertureColors.TextPrimary.copy(alpha = 0.18f),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectVideoPlayerDialog(
    selectedTarget: String,
    context: android.content.Context,
    onSelectTarget: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val useGlass = LocalUseGlassUi.current
    var installedPlayers by remember { mutableStateOf(queryInstalledVideoPlayers(context)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (useGlass) ApertureColors.ModalSurface else ApertureColors.CharcoalElevated,
        title = {
            Text(
                text = "Default Video Player",
                color = ApertureColors.TextPrimary,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "External players let you pick stream quality right before launching.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ApertureColors.TextTertiary,
                )

                PlayerOptionCard(
                    title = "Aperture Player",
                    subtitle = "Built-in player with gestures, PiP & subtitles",
                    selected = selectedTarget == PlayerTarget.APERTURE,
                    icon = Icons.Rounded.PlayArrow,
                    onClick = { onSelectTarget(PlayerTarget.APERTURE, "Aperture Player") },
                    modifier = Modifier.testTag("settings_player_option_aperture"),
                )

                PlayerOptionCard(
                    title = "Ask Every Time",
                    subtitle = "Choose quality, then pick an installed video app",
                    selected = selectedTarget == PlayerTarget.EXTERNAL_ASK,
                    icon = Icons.Rounded.OpenInNew,
                    onClick = { onSelectTarget(PlayerTarget.EXTERNAL_ASK, "Ask Every Time") },
                    modifier = Modifier.testTag("settings_player_option_external_ask"),
                )

                if (installedPlayers.isEmpty()) {
                    Text(
                        text = "No external video player apps detected on this device.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ApertureColors.TextTertiary,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                } else {
                    Text(
                        text = "Installed Video Players",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ApertureColors.TextSecondary,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    installedPlayers.forEach { app: ExternalVideoApp ->
                        val sanitizedPkg = app.packageName.lowercase().replace(Regex("[^a-z0-9]+"), "_")
                        PlayerOptionCard(
                            title = app.appName,
                            subtitle = app.packageName,
                            selected = selectedTarget == app.packageName,
                            icon = Icons.Rounded.OpenInNew,
                            onClick = { onSelectTarget(app.packageName, app.appName) },
                            modifier = Modifier.testTag("settings_player_option_$sanitizedPkg"),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { installedPlayers = queryInstalledVideoPlayers(context) },
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = ApertureColors.AccentWhite,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Refresh", color = ApertureColors.AccentWhite)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .apertureFocusRing(shape = RoundedCornerShape(10.dp), borderWidth = 2.dp),
            ) {
                Text("Close", color = ApertureColors.TextSecondary)
            }
        },
    )
}

@Composable
private fun PlayerOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    val interactionSource = remember { MutableInteractionSource() }
    GlassPanel(
        shape = shape,
        modifier = modifier
            .fillMaxWidth()
            .aperturePressScale(interactionSource = interactionSource)
            .apertureFocusRing(shape = shape, borderWidth = 2.dp)
            .clip(shape)
            .then(
                if (selected) {
                    Modifier.border(1.dp, Color.White.copy(alpha = 0.35f), shape)
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsLeadingIcon(icon)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = ApertureColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = ApertureColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selected",
                    tint = ApertureColors.AccentWhite,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
internal fun MangaReaderSubMenu(
    prefs: UserPreferences,
    viewModel: SettingsViewModel,
) {
    var showModeMenu by remember { mutableStateOf(false) }
    var showAnimationMenu by remember { mutableStateOf(false) }
    var showSpreadMenu by remember { mutableStateOf(false) }
    var showThemeMenu by remember { mutableStateOf(false) }
    var showDimMenu by remember { mutableStateOf(false) }
    var showMangaLangMenu by remember { mutableStateOf(false) }

    val mangaLangOptions = listOf(
        "all" to "All Languages",
        "en" to "English",
        "ja" to "Japanese",
        "es" to "Spanish",
        "fr" to "French",
        "pt-br" to "Portuguese (BR)",
        "ko" to "Korean",
        "zh" to "Chinese",
        "ru" to "Russian",
        "id" to "Indonesian",
        "de" to "German",
        "it" to "Italian",
        "hi" to "Hindi",
    )
    val currentLangLabel = mangaLangOptions
        .firstOrNull { it.first.equals(prefs.mangaPreferredLanguage, ignoreCase = true) }
        ?.second ?: prefs.mangaPreferredLanguage.uppercase()

    val readingMode = MangaReadingModePref.fromKey(prefs.mangaReadingMode)
    val pageAnimation = MangaPageAnimation.fromKey(prefs.mangaPageAnimation)
    val spreadMode = MangaSpreadMode.fromKey(prefs.mangaSpreadMode)
    val readerTheme = MangaReaderTheme.fromKey(prefs.mangaReaderTheme)
    val dimPercent = (prefs.mangaPageDim * 100f).toInt()
    val dimOptions = listOf(0, 15, 30, 45)

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        SettingsSection(title = "Page Preview") {
            val bgColor = when (readerTheme) {
                MangaReaderTheme.DEFAULT -> Color(0xFFFAFAFA)
                MangaReaderTheme.SEPIA -> Color(0xFFF1E6D0)
                MangaReaderTheme.DARK -> Color(0xFF15161A)
            }
            val inkColor = when (readerTheme) {
                MangaReaderTheme.DEFAULT -> Color(0xFF1D1E22)
                MangaReaderTheme.SEPIA -> Color(0xFF3E3122)
                MangaReaderTheme.DARK -> Color(0xFFE6E6EA)
            }
            val isSpreadPreview = spreadMode == MangaSpreadMode.TWO_PAGE || spreadMode == MangaSpreadMode.AUTO
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE) {
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                        } else {
                            Modifier
                        },
                    ),
            ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .height(104.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0A0A0D)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (isSpreadPreview) 0.72f else 0.36f)
                        .height(78.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(bgColor),
                ) {
                    if (isSpreadPreview) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            Column(
                                verticalArrangement = Arrangement.SpaceEvenly,
                                modifier = Modifier.weight(1f).padding(8.dp),
                            ) {
                                Box(Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(2.dp)).background(inkColor.copy(alpha = 0.22f)))
                                Box(Modifier.fillMaxWidth(0.75f).height(10.dp).clip(RoundedCornerShape(2.dp)).background(inkColor.copy(alpha = 0.14f)))
                                Box(Modifier.fillMaxWidth().height(18.dp).clip(RoundedCornerShape(2.dp)).background(inkColor.copy(alpha = 0.18f)))
                            }
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .fillMaxHeight()
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                Color.Transparent,
                                                Color.Black.copy(alpha = if (readerTheme == MangaReaderTheme.DARK) 0.65f else 0.26f),
                                                Color.Transparent,
                                            ),
                                        ),
                                    ),
                            )
                            Column(
                                verticalArrangement = Arrangement.SpaceEvenly,
                                modifier = Modifier.weight(1f).padding(8.dp),
                            ) {
                                Box(Modifier.fillMaxWidth(0.85f).height(12.dp).clip(RoundedCornerShape(2.dp)).background(inkColor.copy(alpha = 0.16f)))
                                Box(Modifier.fillMaxWidth().height(24.dp).clip(RoundedCornerShape(2.dp)).background(inkColor.copy(alpha = 0.22f)))
                                Box(Modifier.fillMaxWidth(0.6f).height(8.dp).clip(RoundedCornerShape(2.dp)).background(inkColor.copy(alpha = 0.12f)))
                            }
                        }
                    } else {
                        Column(
                            verticalArrangement = Arrangement.SpaceEvenly,
                            modifier = Modifier.fillMaxSize().padding(10.dp),
                        ) {
                            Box(Modifier.fillMaxWidth().height(18.dp).clip(RoundedCornerShape(2.dp)).background(inkColor.copy(alpha = 0.22f)))
                            Box(Modifier.fillMaxWidth(0.8f).height(10.dp).clip(RoundedCornerShape(2.dp)).background(inkColor.copy(alpha = 0.14f)))
                            Box(Modifier.fillMaxWidth().height(18.dp).clip(RoundedCornerShape(2.dp)).background(inkColor.copy(alpha = 0.18f)))
                        }
                    }
                    if (prefs.mangaPageDim > 0.01f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = prefs.mangaPageDim)),
                        )
                    }
                }
            }
            Text(
                text = "${readingMode.shortLabel} · ${pageAnimation.shortLabel} · ${spreadMode.shortLabel} · ${readerTheme.label}",
                style = MaterialTheme.typography.labelMedium,
                color = ApertureColors.TextSecondary,
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp),
            )
            }
        }

        SettingsSection(title = "Reading Experience") {
            SettingsDropdownRow(
                icon = Icons.Rounded.AutoStories,
                title = "Default Reading Mode",
                subtitle = readingMode.description,
                value = readingMode.label,
                expanded = showModeMenu,
                onOpen = { showModeMenu = true },
                onDismiss = { showModeMenu = false },
                options = MangaReadingModePref.entries.map { it.label },
                onSelect = { label ->
                    showModeMenu = false
                    val chosen = MangaReadingModePref.entries.firstOrNull { it.label == label } ?: MangaReadingModePref.LTR
                    viewModel.setMangaReadingMode(chosen.key)
                },
                modifier = Modifier.testTag("settings_manga_reading_mode"),
            )
            SettingsDivider()
            SettingsDropdownRow(
                icon = Icons.Rounded.AutoAwesome,
                title = "Page Turn Animation",
                subtitle = pageAnimation.description,
                value = pageAnimation.label,
                expanded = showAnimationMenu,
                onOpen = { showAnimationMenu = true },
                onDismiss = { showAnimationMenu = false },
                options = MangaPageAnimation.entries.map { it.label },
                onSelect = { label ->
                    showAnimationMenu = false
                    val chosen = MangaPageAnimation.entries.firstOrNull { it.label == label } ?: MangaPageAnimation.BOOK_FLIP
                    viewModel.setMangaPageAnimation(chosen.key)
                },
                modifier = Modifier.testTag("settings_manga_page_animation"),
            )
            SettingsDivider()
            SettingsDropdownRow(
                icon = Icons.Rounded.Layers,
                title = "Page Layout",
                subtitle = spreadMode.description,
                value = spreadMode.label,
                expanded = showSpreadMenu,
                onOpen = { showSpreadMenu = true },
                onDismiss = { showSpreadMenu = false },
                options = MangaSpreadMode.entries.map { it.label },
                onSelect = { label ->
                    showSpreadMenu = false
                    val chosen = MangaSpreadMode.entries.firstOrNull { it.label == label } ?: MangaSpreadMode.AUTO
                    viewModel.setMangaSpreadMode(chosen.key)
                },
                modifier = Modifier.testTag("settings_manga_spread_mode"),
            )
            SettingsDivider()
            SettingsDropdownRow(
                icon = Icons.Rounded.DarkMode,
                title = "Reader Theme & Night Mode",
                subtitle = readerTheme.description,
                value = readerTheme.label,
                expanded = showThemeMenu,
                onOpen = { showThemeMenu = true },
                onDismiss = { showThemeMenu = false },
                options = MangaReaderTheme.entries.map { it.label },
                onSelect = { label ->
                    showThemeMenu = false
                    val chosen = MangaReaderTheme.entries.firstOrNull { it.label == label } ?: MangaReaderTheme.DEFAULT
                    viewModel.setMangaReaderTheme(chosen.key)
                },
                modifier = Modifier.testTag("settings_manga_reader_theme"),
            )
            SettingsDivider()
            SettingsDropdownRow(
                icon = Icons.Rounded.BrightnessLow,
                title = "Page Dimming",
                subtitle = "Soften bright pages for late-night reading",
                value = if (dimPercent == 0) "Off" else "$dimPercent%",
                expanded = showDimMenu,
                onOpen = { showDimMenu = true },
                onDismiss = { showDimMenu = false },
                options = dimOptions.map { if (it == 0) "Off" else "$it%" },
                onSelect = { label ->
                    showDimMenu = false
                    val pct = label.removeSuffix("%").toFloatOrNull() ?: 0f
                    viewModel.setMangaPageDim((pct / 100f).coerceIn(0f, 0.55f))
                },
                modifier = Modifier.testTag("settings_manga_page_dim"),
            )
            SettingsDivider()
            SettingsDropdownRow(
                icon = Icons.Rounded.Translate,
                title = "Preferred Chapter Language",
                subtitle = "Auto-selected when a source offers multiple languages",
                value = currentLangLabel,
                expanded = showMangaLangMenu,
                onOpen = { showMangaLangMenu = true },
                onDismiss = { showMangaLangMenu = false },
                options = mangaLangOptions.map { it.second },
                onSelect = { label ->
                    showMangaLangMenu = false
                    val code = mangaLangOptions.firstOrNull { it.second == label }?.first ?: "all"
                    viewModel.setMangaPreferredLanguage(code)
                },
                modifier = Modifier.testTag("settings_manga_preferred_language"),
            )
        }

        val savedReadingPrefs by viewModel.savedReadingPreferences.collectAsStateWithLifecycle()
        if (savedReadingPrefs.isNotEmpty()) {
            SettingsSection(title = "Saved Manga & Novel Preferences") {
                savedReadingPrefs.forEachIndexed { idx, (prefKeyName, choice) ->
                    if (idx > 0) SettingsDivider()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE) {
                                    Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                } else {
                                    Modifier
                                },
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = choice.titleLabel.ifBlank { if (choice.isNovel) "Saved Novel" else "Saved Manga" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = ApertureColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = choice.summaryLabel().ifBlank { "Saved preference" },
                                style = MaterialTheme.typography.labelSmall,
                                color = ApertureColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(
                            onClick = { viewModel.clearSavedReadingPreference(prefKeyName) },
                        ) {
                            Text("Clear", color = ApertureColors.TextSecondary)
                        }
                    }
                }
                if (savedReadingPrefs.size > 1) {
                    SettingsDivider()
                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE) {
                                    Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                } else {
                                    Modifier
                                },
                            )
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        TextButton(onClick = { viewModel.clearAllSavedReadingPreferences() }) {
                            Text("Clear all saved", color = ApertureColors.TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun GesturesSubMenu(
    prefs: UserPreferences,
    viewModel: SettingsViewModel,
) {
    var showSeekStepMenu by remember { mutableStateOf(false) }
    var showAutoHideMenu by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        SettingsSection(title = "Touch & Player Gestures") {
            SettingsToggleRow(
                icon = Icons.Rounded.VolumeUp,
                title = "Volume Swipe Gesture",
                subtitle = "Swipe up or down on the right side to adjust audio",
                checked = prefs.volumeGestureEnabled,
                onCheckedChange = viewModel::setVolumeGestureEnabled,
                modifier = Modifier.testTag("settings_volume_gesture"),
            )
            SettingsDivider()
            SettingsToggleRow(
                icon = Icons.Rounded.BrightnessMedium,
                title = "Brightness Swipe Gesture",
                subtitle = "Swipe up or down on the left side to adjust brightness",
                checked = prefs.brightnessGestureEnabled,
                onCheckedChange = viewModel::setBrightnessGestureEnabled,
                modifier = Modifier.testTag("settings_brightness_gesture"),
            )
            SettingsDivider()
            SettingsToggleRow(
                icon = Icons.Rounded.FastForward,
                title = "Hold for 2x Speed",
                subtitle = "Press and hold anywhere on the video to play at 2x",
                checked = prefs.holdTo2xEnabled,
                onCheckedChange = viewModel::setHoldTo2xEnabled,
                modifier = Modifier.testTag("settings_hold_to_2x"),
            )
        }

        SettingsSection(title = "Seek & Controls Timing") {
            SettingsDropdownRow(
                icon = Icons.Rounded.FastForward,
                title = "Seek Step Duration",
                subtitle = "Used by double-tap, skip buttons, remote keys, and PiP",
                value = "${prefs.seekStepSeconds}s",
                expanded = showSeekStepMenu,
                onOpen = { showSeekStepMenu = true },
                onDismiss = { showSeekStepMenu = false },
                options = listOf("5s", "10s", "15s", "30s"),
                onSelect = { label ->
                    showSeekStepMenu = false
                    label.removeSuffix("s").toIntOrNull()?.let(viewModel::setSeekStepSeconds)
                },
                modifier = Modifier.testTag("settings_seek_step"),
            )
            SettingsDivider()
            val autoHideOptions = listOf(2000L to "2s", 3500L to "3.5s", 5000L to "5s", 8000L to "8s")
            val currentAutoHideLabel = autoHideOptions.firstOrNull { it.first == prefs.controlsAutoHideMs }?.second ?: "3.5s"
            SettingsDropdownRow(
                icon = Icons.Rounded.Timer,
                title = "Auto-Hide Controls",
                subtitle = "Hide player overlay after inactivity",
                value = currentAutoHideLabel,
                expanded = showAutoHideMenu,
                onOpen = { showAutoHideMenu = true },
                onDismiss = { showAutoHideMenu = false },
                options = autoHideOptions.map { it.second },
                onSelect = { label ->
                    showAutoHideMenu = false
                    autoHideOptions.firstOrNull { it.second == label }?.first?.let(viewModel::setControlsAutoHideMs)
                },
                modifier = Modifier.testTag("settings_controls_auto_hide"),
            )
        }
    }
}

@Composable
internal fun SafetySubMenu(
    prefs: UserPreferences,
    onToggleNsfw: (Boolean) -> Unit,
) {
    SettingsSection(title = "Content Filtering") {
        SettingsToggleRow(
            icon = Icons.Rounded.Shield,
            title = "Allow NSFW / 18+ Content",
            subtitle = "When off, adult posters, search results, and playback are blocked",
            checked = prefs.allowNsfwContent,
            onCheckedChange = onToggleNsfw,
            modifier = Modifier.testTag("settings_allow_nsfw_toggle"),
        )
    }
}

@Composable
internal fun StorageSubMenu(
    cacheSize: String,
    logSize: String,
    hiddenCount: Int,
    onRefreshCache: () -> Unit,
    onClearCache: () -> Unit,
    onOpenClearHistory: () -> Unit,
    onOpenClearSearches: () -> Unit,
    onOpenHiddenCategories: () -> Unit,
    onSaveDataJson: () -> Unit,
    onShareDataJson: () -> Unit,
    onRestoreData: () -> Unit,
    onOpenLogs: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        SettingsSection(title = "Storage") {
            SettingsValueRow(
                icon = Icons.Rounded.Storage,
                title = "Cached images and details",
                subtitle = "Tap to measure again",
                value = cacheSize,
                onClick = onRefreshCache,
                modifier = Modifier.testTag("settings_cache_size"),
            )
            SettingsDivider()
            SettingsValueRow(
                icon = Icons.Rounded.CleaningServices,
                title = "Clear cache",
                subtitle = "Posters, catalogs, and downloadable addon listings",
                value = "Clear",
                onClick = onClearCache,
                modifier = Modifier.testTag("settings_clear_cache"),
            )
            SettingsDivider()
            SettingsValueRow(
                icon = Icons.Rounded.History,
                title = "Clear watch history",
                subtitle = "Reset Continue Watching and watched progress",
                value = "Reset",
                valueColor = ApertureColors.ErrorRed,
                onClick = onOpenClearHistory,
                modifier = Modifier.testTag("settings_clear_history"),
            )
            SettingsDivider()
            SettingsValueRow(
                icon = Icons.Rounded.SearchOff,
                title = "Clear recent searches",
                subtitle = "Remove saved search terms",
                value = "Reset",
                valueColor = ApertureColors.ErrorRed,
                onClick = onOpenClearSearches,
                modifier = Modifier.testTag("settings_clear_searches"),
            )
            SettingsDivider()
            SettingsValueRow(
                icon = Icons.Rounded.VisibilityOff,
                title = "Hidden categories",
                subtitle = "Bring back rows you removed from Home",
                value = if (hiddenCount == 0) "None" else "$hiddenCount hidden",
                onClick = onOpenHiddenCategories,
                modifier = Modifier.testTag("settings_hidden_categories"),
            )
        }

        SettingsSection(title = "Backup") {
            SettingsValueRow(
                icon = Icons.Rounded.Download,
                title = "Save a backup",
                subtitle = "Watchlist, favorites, history and addons in one file",
                value = "Save",
                onClick = onSaveDataJson,
                modifier = Modifier.testTag("settings_export_json_save"),
            )
            SettingsDivider()
            SettingsValueRow(
                icon = Icons.Rounded.Share,
                title = "Share a backup",
                subtitle = "Send the file to another app or device",
                value = "Share",
                onClick = onShareDataJson,
                modifier = Modifier.testTag("settings_export_json_share"),
            )
            SettingsDivider()
            SettingsValueRow(
                icon = Icons.Rounded.Restore,
                title = "Restore a backup",
                subtitle = "Adds a saved backup to this profile",
                value = "Choose",
                onClick = onRestoreData,
                modifier = Modifier.testTag("settings_import_json"),
            )
        }
    }
}

@Composable
internal fun AboutDeveloperSubMenu(
    autoCheckUpdates: Boolean,
    updateState: UpdateCheckState,
    onCheckUpdates: () -> Unit,
    onToggleAutoCheckUpdates: (Boolean) -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val updateBadge = when (updateState) {
        is UpdateCheckState.Checking -> "Checking…"
        is UpdateCheckState.UpdateAvailable -> "v${updateState.info.latestVersion}"
        is UpdateCheckState.UpToDate -> "Up to date"
        is UpdateCheckState.Error -> "Retry"
        UpdateCheckState.Idle -> "Check"
    }
    val updateSubtitle = when (updateState) {
        is UpdateCheckState.Checking -> "Checking Clash-Projects/aperture releases on GitHub…"
        is UpdateCheckState.UpdateAvailable -> "New release v${updateState.info.latestVersion} is available — tap to download"
        is UpdateCheckState.UpToDate -> "Running the latest release (v${updateState.currentVersion})"
        is UpdateCheckState.Error -> updateState.message
        UpdateCheckState.Idle -> "Check GitHub releases for newer APK builds"
    }

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        SettingsSection(title = "App Updates") {
            SettingsValueRow(
                icon = Icons.Rounded.SystemUpdate,
                title = "Check for Updates",
                subtitle = updateSubtitle,
                value = updateBadge,
                valueColor = if (updateState is UpdateCheckState.UpdateAvailable) {
                    ApertureColors.AccentWhite
                } else {
                    ApertureColors.TextSecondary
                },
                onClick = onCheckUpdates,
                modifier = Modifier.testTag("settings_check_updates"),
            )
            SettingsDivider()
            SettingsToggleRow(
                icon = Icons.Rounded.NewReleases,
                title = "Auto-Check on Startup",
                subtitle = "Notify with a popup when a new release or beta arrives",
                checked = autoCheckUpdates,
                onCheckedChange = onToggleAutoCheckUpdates,
                modifier = Modifier.testTag("settings_auto_update_check"),
            )
            SettingsDivider()
            SettingsValueRow(
                icon = Icons.Rounded.OpenInNew,
                title = "GitHub Releases",
                subtitle = "Clash-Projects/aperture",
                value = "Open",
                onClick = { runCatching { uriHandler.openUri(AppUpdateChecker.RELEASES_PAGE_URL) } },
                modifier = Modifier.testTag("settings_github_releases"),
            )
        }

        SettingsSection(title = "About") {
            SettingsValueRow(
                icon = Icons.Rounded.Info,
                title = "Aperture",
                subtitle = "Android & Android TV Media Platform",
                value = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                onClick = null,
            )
        }

        SettingsSection(title = "Developer") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE) {
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                        } else {
                            Modifier
                        },
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Ayush Ranjan",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = ApertureColors.TextPrimary,
                    )
                    Text(
                        text = "Creator & Developer",
                        style = MaterialTheme.typography.bodySmall,
                        color = ApertureColors.TextTertiary,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Top,
                ) {
                    DeveloperSocialCircle(
                        iconRes = R.drawable.ic_social_telegram,
                        contentDescription = "Open Telegram @ayush9942",
                        label = "Telegram",
                        handle = "@ayush9942",
                        isAppLogo = false,
                        containerColor = Color(0xFF229ED9),
                        onClick = { runCatching { uriHandler.openUri("https://t.me/ayush9942") } },
                        modifier = Modifier.testTag("dev_link_telegram"),
                    )
                    DeveloperSocialCircle(
                        iconRes = R.drawable.ic_aperture_logo,
                        contentDescription = "Open Updates Channel @Ayuuu_Release",
                        label = "Updates",
                        handle = "@Ayuuu_Release",
                        isAppLogo = true,
                        containerColor = ApertureColors.PureBlack,
                        onClick = { runCatching { uriHandler.openUri("https://t.me/Ayuuu_Release") } },
                        modifier = Modifier.testTag("dev_link_updates"),
                    )
                    DeveloperSocialCircle(
                        iconRes = R.drawable.ic_social_github,
                        contentDescription = "Open GitHub Ayush9942",
                        label = "GitHub",
                        handle = "Ayush9942",
                        isAppLogo = false,
                        containerColor = Color(0xFF24292F),
                        onClick = { runCatching { uriHandler.openUri("https://github.com/Ayush9942") } },
                        modifier = Modifier.testTag("dev_link_github"),
                    )
                }
            }
        }
    }
}

@Composable
internal fun DebugDiagnosticsSubMenu(
    logSize: String,
    logSummary: DiagnosticsLogSummary,
    onOpenLogs: () -> Unit,
    onRefreshLogs: () -> Unit,
    onClearLogs: () -> Unit,
) {
    val hasIssues = logSummary.crashes > 0 || logSummary.errors > 0
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        SettingsSection(title = "Logs & Diagnostics") {
            SettingsValueRow(
                icon = Icons.Rounded.BugReport,
                title = "App and crash logs",
                subtitle = "Inspect, filter, copy or share full diagnostic logs",
                value = logSize,
                onClick = onOpenLogs,
                modifier = Modifier.testTag("settings_debug_view_logs"),
            )
            SettingsDivider()
            SettingsValueRow(
                icon = Icons.Rounded.Info,
                title = "Event summary",
                subtitle = "Crashes ${logSummary.crashes} • Errors ${logSummary.errors} • Warnings ${logSummary.warnings} • JS ${logSummary.jsEvents}",
                value = if (hasIssues) "${logSummary.crashes + logSummary.errors} issues" else "Healthy",
                valueColor = if (hasIssues) ApertureColors.ErrorRed else ApertureColors.AccentWhite,
                onClick = onRefreshLogs,
                modifier = Modifier.testTag("settings_debug_log_summary"),
            )
            SettingsDivider()
            SettingsValueRow(
                icon = Icons.Rounded.CleaningServices,
                title = "Clear diagnostic logs",
                subtitle = "Remove saved crash and runtime log entries",
                value = "Clear",
                valueColor = ApertureColors.ErrorRed,
                onClick = onClearLogs,
                modifier = Modifier.testTag("settings_debug_clear_logs"),
            )
        }

        SettingsSection(title = "Build & Runtime") {
            SettingsValueRow(
                icon = Icons.Rounded.Info,
                title = "Version",
                subtitle = "Installed Aperture release",
                value = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                onClick = null,
            )
            SettingsDivider()
            SettingsValueRow(
                icon = Icons.Rounded.Layers,
                title = "Build type",
                subtitle = "Current compilation variant",
                value = "${BuildConfig.FLAVOR} / ${BuildConfig.BUILD_TYPE}",
                onClick = null,
            )
            SettingsDivider()
            SettingsValueRow(
                icon = Icons.Rounded.Shield,
                title = "Safe-only mode",
                subtitle = "Restricts 18+ content toggles in this build",
                value = if (BuildConfig.SAFE_ONLY) "Enabled" else "Disabled",
                onClick = null,
            )
            SettingsDivider()
            SettingsValueRow(
                icon = Icons.Rounded.Storage,
                title = "Application ID",
                subtitle = "Android package identifier",
                value = BuildConfig.APPLICATION_ID,
                onClick = null,
            )
        }
    }
}

@Composable
internal fun SettingsSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val uiStyle = LocalUiStyle.current
    val isIos = uiStyle == ApertureUiStyle.IOS
    val isExpressive = uiStyle == ApertureUiStyle.EXPRESSIVE
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (isIos) 8.dp else 10.dp),
    ) {
        Text(
            text = if (isIos) title.uppercase() else title,
            style = when {
                isIos -> MaterialTheme.typography.labelSmall
                isExpressive -> MaterialTheme.typography.labelLarge
                else -> MaterialTheme.typography.titleSmall
            },
            fontWeight = when {
                isIos -> FontWeight.Medium
                isExpressive -> FontWeight.Bold
                else -> FontWeight.SemiBold
            },
            color = when {
                isIos -> ApertureColors.TextSecondary.copy(alpha = 0.72f)
                isExpressive -> MaterialTheme.colorScheme.primary
                else -> ApertureColors.TextSecondary
            },
            modifier = Modifier.padding(start = 16.dp),
        )
        SettingsPanel(content = content)
    }
}

@Composable
internal fun SettingsPanel(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val uiStyle = LocalUiStyle.current
    val isIos = uiStyle == ApertureUiStyle.IOS
    val isExpressive = uiStyle == ApertureUiStyle.EXPRESSIVE
    when {
        isIos -> {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = ApertureColors.Charcoal,
                border = BorderStroke(0.5.dp, ApertureColors.GlassBorderSubtle),
                modifier = modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) { content() }
            }
        }
        isExpressive -> {
            // M3 Expressive segmented group: outer corners clipped to 24dp while inner rows use 6dp corners with 2dp gaps.
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp)),
            ) {
                content()
            }
        }
        else -> {
            GlassPanel(
                shape = RoundedCornerShape(26.dp),
                modifier = modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) { content() }
            }
        }
    }
}

@Composable
internal fun SettingsDivider() {
    val uiStyle = LocalUiStyle.current
    val isIos = uiStyle == ApertureUiStyle.IOS
    val isExpressive = uiStyle == ApertureUiStyle.EXPRESSIVE
    if (isExpressive) {
        Spacer(modifier = Modifier.height(2.dp))
    } else {
        HorizontalDivider(
            thickness = if (isIos) 0.5.dp else 1.dp,
            color = ApertureColors.GlassBorderSubtle,
            modifier = Modifier.padding(start = if (isIos) 60.dp else 64.dp),
        )
    }
}

@Composable
internal fun SettingsLeadingIcon(
    icon: ImageVector,
    iosBadgeColor: Color = Color(0xFF0A84FF),
) {
    val uiStyle = LocalUiStyle.current
    val isExpressive = uiStyle == ApertureUiStyle.EXPRESSIVE
    val isIos = uiStyle == ApertureUiStyle.IOS
    when {
        isIos -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (ApertureColors.IsLight) Color(0xFFECEEF2) else Color.White.copy(alpha = 0.08f)),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = ApertureColors.TextPrimary,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
        isExpressive -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        else -> {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = ApertureColors.TextSecondary,
                modifier = Modifier.padding(horizontal = 4.dp).size(24.dp),
            )
        }
    }
}

@Composable
internal fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiStyle = LocalUiStyle.current
    val isExpressive = uiStyle == ApertureUiStyle.EXPRESSIVE
    val isIos = uiStyle == ApertureUiStyle.IOS
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (isIos) 56.dp else 68.dp)
            .then(
                if (isExpressive) {
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                } else {
                    Modifier
                },
            )
            .apertureFocusRing(shape = RoundedCornerShape(if (isIos) 12.dp else if (isExpressive) 6.dp else 20.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = if (isExpressive) 16.dp else 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsLeadingIcon(icon)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = ApertureColors.TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = ApertureColors.TextTertiary)
        }
        ApertureSwitch(
            checked = checked,
            onCheckedChange = null,
            colors = when {
                isIos -> SwitchDefaults.colors(
                    checkedThumbColor = ApertureColors.OnAccent,
                    checkedTrackColor = ApertureColors.AccentWhite,
                    uncheckedThumbColor = Color.White,
                    uncheckedTrackColor = if (ApertureColors.IsLight) Color(0xFFD2D5DD) else Color.White.copy(alpha = 0.16f),
                    uncheckedBorderColor = Color.Transparent,
                )
                else -> SwitchDefaults.colors(
                    checkedThumbColor = ApertureColors.OnAccent,
                    checkedTrackColor = ApertureColors.AccentWhite,
                    checkedIconColor = ApertureColors.OnAccent,
                )
            },
        )
    }
}

@Composable
internal fun SettingsValueRow(
    icon: ImageVector,
    title: String,
    value: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    valueColor: Color = Color.Unspecified,
    leadingSlot: (@Composable () -> Unit)? = null,
) {
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    val resolvedValueColor = valueColor.takeOrElse {
        if (isExpressive && onClick != null) ApertureColors.OnSecondaryContainer else ApertureColors.TextSecondary
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 68.dp)
            .then(
                if (isExpressive) {
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                } else {
                    Modifier
                },
            )
            .then(
                if (onClick != null) {
                    Modifier
                        .apertureFocusRing(shape = RoundedCornerShape(if (isExpressive) 6.dp else 20.dp))
                        .clickable(onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = if (isExpressive) 16.dp else 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingSlot != null) leadingSlot() else SettingsLeadingIcon(icon)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = ApertureColors.TextPrimary)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = ApertureColors.TextTertiary)
            }
        }
        if (isExpressive && onClick != null && value.isNotBlank()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = resolvedValueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 144.dp),
                )
            }
        } else {
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = resolvedValueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 160.dp),
            )
        }
    }
}

@Composable
internal fun SettingsDropdownRow(
    icon: ImageVector,
    title: String,
    value: String,
    expanded: Boolean,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    options: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val isExpressive = LocalUiStyle.current == ApertureUiStyle.EXPRESSIVE
    Box(modifier = modifier.fillMaxWidth()) {
        SettingsValueRow(
            icon = icon,
            title = title,
            subtitle = subtitle,
            value = value,
            onClick = onOpen,
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(if (isExpressive) 20.dp else 12.dp),
            containerColor = if (isExpressive) MaterialTheme.colorScheme.surfaceContainerHigh else ApertureColors.CharcoalElevated,
        ) {
            options.forEach { option ->
                val selected = option == value
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option,
                            color = when {
                                selected && isExpressive -> MaterialTheme.colorScheme.onSecondaryContainer
                                selected -> ApertureColors.AccentWhite
                                else -> ApertureColors.TextSecondary
                            },
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    },
                    trailingIcon = if (selected && isExpressive) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        null
                    },
                    onClick = { onSelect(option) },
                    modifier = Modifier
                        .padding(horizontal = if (isExpressive) 6.dp else 0.dp)
                        .clip(RoundedCornerShape(if (isExpressive) 14.dp else 0.dp))
                        .background(
                            if (selected && isExpressive) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                Color.Transparent
                            },
                        )
                        .apertureFocusRing(shape = RoundedCornerShape(14.dp), borderWidth = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun DeveloperSocialCircle(
    iconRes: Int,
    contentDescription: String,
    label: String,
    handle: String,
    isAppLogo: Boolean,
    containerColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .defaultMinSize(minWidth = 80.dp, minHeight = 48.dp)
            .aperturePressScale(interactionSource = interactionSource)
            .clip(RoundedCornerShape(14.dp))
            .apertureFocusRing(shape = RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
            )
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(containerColor)
                .border(0.75.dp, ApertureColors.GlassBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (isAppLogo) {
                Image(
                    painter = painterResource(id = iconRes),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape),
                )
            } else {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = contentDescription,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = ApertureColors.TextPrimary,
        )
        Text(
            text = handle,
            style = MaterialTheme.typography.labelSmall,
            color = ApertureColors.TextTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
