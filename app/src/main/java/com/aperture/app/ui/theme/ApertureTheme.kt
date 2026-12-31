package com.aperture.app.ui.theme

import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aperture.app.R
import com.aperture.app.domain.model.ApertureUiStyle
import com.aperture.app.domain.model.ExpressiveColorTheme

@Immutable
data class AperturePalette(
    val pureBlack: Color,
    val surfaceDark: Color,
    val charcoal: Color,
    val charcoalElevated: Color,
    val expressiveSurface: Color,
    val expressiveContainer: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val glassBorderSubtle: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accentWhite: Color,
    val onAccent: Color,
    val expressiveSilver: Color,
    val expressiveGlow: Color,
    val accentContainer: Color,
    val onAccentContainer: Color,
    val secondaryAccent: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val tertiaryAccent: Color,
    val tertiaryContainer: Color,
    val onTertiaryContainer: Color,
    val heroTopScrim: Color,
    val heroBottomScrim: Color,
    val dockSurface: Color,
    val modalSurface: Color,
    val cardSurfaceTranslucent: Color,
    val errorRed: Color = Color(0xFFE5484D),
    val ratingGold: Color = Color(0xFFE5B84B),
    val isLight: Boolean = false,
    val outline: Color = glassBorder,
    val outlineVariant: Color = glassBorderSubtle,
    val surfaceContainerHighest: Color = Color.Unspecified,
)

private val ExpressiveBlackPalette = AperturePalette(
    pureBlack = Color(0xFF000000),
    surfaceDark = Color(0xFF0A0A0A),
    charcoal = Color(0xFF141416),
    charcoalElevated = Color(0xFF1C1C1F),
    expressiveSurface = Color(0xD015171F),
    expressiveContainer = Color(0xE01E212B),
    glassSurface = Color(0xCC111113),
    glassBorder = Color(0x28FFFFFF),
    glassBorderSubtle = Color(0x16FFFFFF),
    textPrimary = Color(0xFFF5F5F7),
    textSecondary = Color(0xFFA9AAB4),
    textTertiary = Color(0xFF767883),
    accentWhite = Color(0xFFF5F5F7),
    onAccent = Color(0xFF000000),
    expressiveSilver = Color(0xFFE6E9F2),
    expressiveGlow = Color(0x22E8ECF6),
    accentContainer = Color(0xFF2B2F3D),
    onAccentContainer = Color(0xFFF5F7FC),
    secondaryAccent = Color(0xFFDADEE8),
    secondaryContainer = Color(0xFF1F222C),
    onSecondaryContainer = Color(0xFFE6E9F2),
    tertiaryAccent = Color(0xFFE6E9F2),
    tertiaryContainer = Color(0xFF262A36),
    onTertiaryContainer = Color(0xFFF0F2FA),
    heroTopScrim = Color(0xFF101218),
    heroBottomScrim = Color(0xFF060608),
    dockSurface = Color(0xCC151720),
    modalSurface = Color(0xF0151720),
    cardSurfaceTranslucent = Color(0x9917171D),
)

private fun AperturePalette.withExpressiveTonalRoles(
    surfaceContainer: Color,
    surfaceContainerHigh: Color,
    surfaceContainerHighest: Color,
    outline: Color,
    outlineVariant: Color,
    modalSurface: Color = surfaceContainerHigh,
    dockSurface: Color = surfaceContainerHigh,
): AperturePalette = copy(
    charcoal = surfaceContainer,
    charcoalElevated = surfaceContainerHigh,
    expressiveSurface = surfaceContainer,
    expressiveContainer = surfaceContainerHigh,
    dockSurface = dockSurface,
    modalSurface = modalSurface,
    cardSurfaceTranslucent = surfaceContainer,
    outline = outline,
    outlineVariant = outlineVariant,
    surfaceContainerHighest = surfaceContainerHighest,
)

private val ExpressiveGrayPalette = AperturePalette(
    pureBlack = Color(0xFF14161B),
    surfaceDark = Color(0xFF1C1E25),
    charcoal = Color(0xFF252831),
    charcoalElevated = Color(0xFF313540),
    expressiveSurface = Color(0xD8252831),
    expressiveContainer = Color(0xE6333845),
    glassSurface = Color(0xCC21242C),
    glassBorder = Color(0x36FFFFFF),
    glassBorderSubtle = Color(0x1EFFFFFF),
    textPrimary = Color(0xFFF3F4F7),
    textSecondary = Color(0xFFBEC3CD),
    textTertiary = Color(0xFF8C929E),
    accentWhite = Color(0xFFE5E8F0),
    onAccent = Color(0xFF15171C),
    expressiveSilver = Color(0xFFD4D8E2),
    expressiveGlow = Color(0x2ED4D8E2),
    accentContainer = Color(0xFF434957),
    onAccentContainer = Color(0xFFF5F7FA),
    secondaryAccent = Color(0xFFC8CDD7),
    secondaryContainer = Color(0xFF2F333E),
    onSecondaryContainer = Color(0xFFE6EAF2),
    tertiaryAccent = Color(0xFFB5BCCB),
    tertiaryContainer = Color(0xFF383D4A),
    onTertiaryContainer = Color(0xFFEBF0F8),
    heroTopScrim = Color(0xFF242730),
    heroBottomScrim = Color(0xFF181A20),
    dockSurface = Color(0xDC272B35),
    modalSurface = Color(0xF4262932),
    cardSurfaceTranslucent = Color(0xB8272A34),
)

/**
 * Official Google Material 3 Expressive dark tonal baseline palette:
 * deep plum-charcoal canvas (#141218), violet-tinted surface containers (#211F26 / #2B2930),
 * M3 Primary Lavender (#D0BCFF), Secondary (#CCC2DC), and Tertiary Rose (#EFB8C8).
 */
private val ExpressiveGoogleDefaultPalette = AperturePalette(
    pureBlack = Color(0xFF141218),
    surfaceDark = Color(0xFF1D1B20),
    charcoal = Color(0xFF211F26),
    charcoalElevated = Color(0xFF2B2930),
    expressiveSurface = Color(0xD8211F29),
    expressiveContainer = Color(0xE82D2A37),
    glassSurface = Color(0xCC1E1C25),
    glassBorder = Color(0x42D0BCFF),
    glassBorderSubtle = Color(0x24E6E0E9),
    textPrimary = Color(0xFFE6E0E9),
    textSecondary = Color(0xFFCAC4D0),
    textTertiary = Color(0xFF938F99),
    accentWhite = Color(0xFFD0BCFF),
    onAccent = Color(0xFF381E72),
    expressiveSilver = Color(0xFFEADDFF),
    expressiveGlow = Color(0x38D0BCFF),
    accentContainer = Color(0xFF4F378B),
    onAccentContainer = Color(0xFFEADDFF),
    secondaryAccent = Color(0xFFCCC2DC),
    secondaryContainer = Color(0xFF4A4458),
    onSecondaryContainer = Color(0xFFE8DEF8),
    tertiaryAccent = Color(0xFFEFB8C8),
    tertiaryContainer = Color(0xFF633B48),
    onTertiaryContainer = Color(0xFFFFD8E4),
    heroTopScrim = Color(0xFF261E36),
    heroBottomScrim = Color(0xFF17141D),
    dockSurface = Color(0xDF24212E),
    modalSurface = Color(0xF625222E),
    cardSurfaceTranslucent = Color(0xBC23202B),
)

/**
 * Rich Pixel Material You tonal blue/indigo fallback for Android versions below API 31 (Android 12)
 * or non-Android unit test hosts where [dynamicDarkColorScheme] is unavailable.
 */
private val ExpressiveDynamicFallbackPalette = AperturePalette(
    pureBlack = Color(0xFF11131A),
    surfaceDark = Color(0xFF191C24),
    charcoal = Color(0xFF1F232D),
    charcoalElevated = Color(0xFF2A2F3C),
    expressiveSurface = Color(0xD81D212B),
    expressiveContainer = Color(0xE8282E3B),
    glassSurface = Color(0xCC191D26),
    glassBorder = Color(0x44A8C7FA),
    glassBorderSubtle = Color(0x24C4C7D0),
    textPrimary = Color(0xFFE3E7F0),
    textSecondary = Color(0xFFC2C7D4),
    textTertiary = Color(0xFF8E94A4),
    accentWhite = Color(0xFFA8C7FA),
    onAccent = Color(0xFF062E6F),
    expressiveSilver = Color(0xFFD3E3FD),
    expressiveGlow = Color(0x38A8C7FA),
    accentContainer = Color(0xFF0842A0),
    onAccentContainer = Color(0xFFD3E3FD),
    secondaryAccent = Color(0xFFBFC6DC),
    secondaryContainer = Color(0xFF3A4458),
    onSecondaryContainer = Color(0xFFDBE2F9),
    tertiaryAccent = Color(0xFFDFB8F6),
    tertiaryContainer = Color(0xFF56396B),
    onTertiaryContainer = Color(0xFFF6D9FF),
    heroTopScrim = Color(0xFF182238),
    heroBottomScrim = Color(0xFF11131A),
    dockSurface = Color(0xDF1D222E),
    modalSurface = Color(0xF61F2430),
    cardSurfaceTranslucent = Color(0xBC1F2430),
)

private fun paletteFromDynamicScheme(
    scheme: ColorScheme,
    amoledBlack: Boolean,
): AperturePalette {
    val backgroundBase = if (amoledBlack) Color(0xFF090A0E) else scheme.surfaceContainerLowest
    val surfaceLow = if (amoledBlack) {
        scheme.surfaceContainerLow.copy(alpha = 0.85f)
    } else {
        scheme.surfaceContainerLow
    }
    return AperturePalette(
        pureBlack = backgroundBase,
        surfaceDark = surfaceLow,
        charcoal = scheme.surfaceContainer,
        charcoalElevated = scheme.surfaceContainerHigh,
        expressiveSurface = scheme.surfaceContainer,
        expressiveContainer = scheme.surfaceContainerHigh,
        glassSurface = scheme.surfaceContainerLow.copy(alpha = 0.86f),
        glassBorder = scheme.primary.copy(alpha = 0.28f),
        glassBorderSubtle = scheme.outlineVariant.copy(alpha = 0.35f),
        textPrimary = scheme.onSurface,
        textSecondary = scheme.onSurfaceVariant,
        textTertiary = scheme.outline,
        accentWhite = scheme.primary,
        onAccent = scheme.onPrimary,
        expressiveSilver = scheme.onPrimaryContainer,
        expressiveGlow = scheme.primary.copy(alpha = 0.22f),
        accentContainer = scheme.primaryContainer,
        onAccentContainer = scheme.onPrimaryContainer,
        secondaryAccent = scheme.secondary,
        secondaryContainer = scheme.secondaryContainer,
        onSecondaryContainer = scheme.onSecondaryContainer,
        tertiaryAccent = scheme.tertiary,
        tertiaryContainer = scheme.tertiaryContainer,
        onTertiaryContainer = scheme.onTertiaryContainer,
        heroTopScrim = scheme.surfaceContainerHigh,
        heroBottomScrim = backgroundBase,
        dockSurface = scheme.surfaceContainerHigh,
        modalSurface = scheme.surfaceContainerHigh,
        cardSurfaceTranslucent = scheme.surfaceContainer,
        errorRed = scheme.error,
        outline = scheme.outline,
        outlineVariant = scheme.outlineVariant,
        surfaceContainerHighest = scheme.surfaceContainerHighest,
    )
}

private val OceanPalette = AperturePalette(
    pureBlack = Color(0xFF070E1A),
    surfaceDark = Color(0xFF0B1424),
    charcoal = Color(0xFF101C30),
    charcoalElevated = Color(0xFF172640),
    expressiveSurface = Color(0xDC101C30),
    expressiveContainer = Color(0xE81A2C4A),
    glassSurface = Color(0xC80D1728),
    glassBorder = Color(0x3D58A6FF),
    glassBorderSubtle = Color(0x1E9EC5FF),
    textPrimary = Color(0xFFEAF2FF),
    textSecondary = Color(0xFFB0C4E2),
    textTertiary = Color(0xFF7289AB),
    accentWhite = Color(0xFF58A6FF),
    onAccent = Color(0xFF041A33),
    expressiveSilver = Color(0xFFCDE2FF),
    expressiveGlow = Color(0x2E58A6FF),
    accentContainer = Color(0xFF153B6B),
    onAccentContainer = Color(0xFFD6E9FF),
    secondaryAccent = Color(0xFF79C0FF),
    secondaryContainer = Color(0xFF142D4C),
    onSecondaryContainer = Color(0xFFD2E6FF),
    tertiaryAccent = Color(0xFF9EBBFF),
    tertiaryContainer = Color(0xFF1F3058),
    onTertiaryContainer = Color(0xFFE0EAFF),
    heroTopScrim = Color(0xFF0F213B),
    heroBottomScrim = Color(0xFF060C16),
    dockSurface = Color(0xD80F1B2E),
    modalSurface = Color(0xF60F1B2E),
    cardSurfaceTranslucent = Color(0xB8111E33),
)

private val EmeraldPalette = AperturePalette(
    pureBlack = Color(0xFF06110D),
    surfaceDark = Color(0xFF0B1914),
    charcoal = Color(0xFF10241C),
    charcoalElevated = Color(0xFF163026),
    expressiveSurface = Color(0xDC10241C),
    expressiveContainer = Color(0xE819382C),
    glassSurface = Color(0xC80C1C16),
    glassBorder = Color(0x3D30D158),
    glassBorderSubtle = Color(0x1E8CF0B2),
    textPrimary = Color(0xFFE8FBF0),
    textSecondary = Color(0xFFA7CBB6),
    textTertiary = Color(0xFF6B917B),
    accentWhite = Color(0xFF30D158),
    onAccent = Color(0xFF04220D),
    expressiveSilver = Color(0xFFC9F7D4),
    expressiveGlow = Color(0x2E30D158),
    accentContainer = Color(0xFF124724),
    onAccentContainer = Color(0xFFC8F7D6),
    secondaryAccent = Color(0xFF6EE7B7),
    secondaryContainer = Color(0xFF163829),
    onSecondaryContainer = Color(0xFFD1FAE5),
    tertiaryAccent = Color(0xFF5EEAD4),
    tertiaryContainer = Color(0xFF153A36),
    onTertiaryContainer = Color(0xFFCCFBF1),
    heroTopScrim = Color(0xFF112C22),
    heroBottomScrim = Color(0xFF050E0B),
    dockSurface = Color(0xD80E211A),
    modalSurface = Color(0xF60E211A),
    cardSurfaceTranslucent = Color(0xB810241C),
)

private val SunsetPalette = AperturePalette(
    pureBlack = Color(0xFF120C08),
    surfaceDark = Color(0xFF1B120C),
    charcoal = Color(0xFF261911),
    charcoalElevated = Color(0xFF332217),
    expressiveSurface = Color(0xDC261911),
    expressiveContainer = Color(0xE83A261A),
    glassSurface = Color(0xC81E140E),
    glassBorder = Color(0x3DFF9F0A),
    glassBorderSubtle = Color(0x1EFFD180),
    textPrimary = Color(0xFFFFF3E6),
    textSecondary = Color(0xFFD8B89A),
    textTertiary = Color(0xFF9C7B60),
    accentWhite = Color(0xFFFF9F0A),
    onAccent = Color(0xFF261400),
    expressiveSilver = Color(0xFFFFE0B2),
    expressiveGlow = Color(0x2EFF9F0A),
    accentContainer = Color(0xFF5C3508),
    onAccentContainer = Color(0xFFFFE4BF),
    secondaryAccent = Color(0xFFFFC168),
    secondaryContainer = Color(0xFF422814),
    onSecondaryContainer = Color(0xFFFFE6C7),
    tertiaryAccent = Color(0xFFFFAB70),
    tertiaryContainer = Color(0xFF4A2516),
    onTertiaryContainer = Color(0xFFFFDEC8),
    heroTopScrim = Color(0xFF301D12),
    heroBottomScrim = Color(0xFF0E0906),
    dockSurface = Color(0xD8241710),
    modalSurface = Color(0xF6241710),
    cardSurfaceTranslucent = Color(0xB8261911),
)

private val CrimsonPalette = AperturePalette(
    pureBlack = Color(0xFF14080C),
    surfaceDark = Color(0xFF1E0D13),
    charcoal = Color(0xFF2A121B),
    charcoalElevated = Color(0xFF381924),
    expressiveSurface = Color(0xDC2A121B),
    expressiveContainer = Color(0xE8401C29),
    glassSurface = Color(0xC8210E15),
    glassBorder = Color(0x3DFF453A),
    glassBorderSubtle = Color(0x1EFF9AA2),
    textPrimary = Color(0xFFFFEDF0),
    textSecondary = Color(0xFFD9B0BA),
    textTertiary = Color(0xFF9E707D),
    accentWhite = Color(0xFFFF453A),
    onAccent = Color(0xFF2D0406),
    expressiveSilver = Color(0xFFFFD0D6),
    expressiveGlow = Color(0x2EFF453A),
    accentContainer = Color(0xFF5E1722),
    onAccentContainer = Color(0xFFFFD9DE),
    secondaryAccent = Color(0xFFFF7A8A),
    secondaryContainer = Color(0xFF451924),
    onSecondaryContainer = Color(0xFFFFDCE0),
    tertiaryAccent = Color(0xFFFF9EC4),
    tertiaryContainer = Color(0xFF4D1E34),
    onTertiaryContainer = Color(0xFFFFE0EC),
    heroTopScrim = Color(0xFF361420),
    heroBottomScrim = Color(0xFF100609),
    dockSurface = Color(0xD8261018),
    modalSurface = Color(0xF6261018),
    cardSurfaceTranslucent = Color(0xB82A121B),
)

fun expressivePaletteFor(
    colorTheme: ExpressiveColorTheme,
    amoledBlack: Boolean = true,
    context: Context? = null,
): AperturePalette = when (colorTheme) {
    ExpressiveColorTheme.DYNAMIC -> {
        if (context != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                paletteFromDynamicScheme(
                    scheme = dynamicDarkColorScheme(context),
                    amoledBlack = amoledBlack,
                )
            }.getOrElse {
                ExpressiveDynamicFallbackPalette
            }
        } else {
            ExpressiveDynamicFallbackPalette
        }
    }
    ExpressiveColorTheme.BLACK -> if (amoledBlack) {
        ExpressiveBlackPalette
    } else {
        ExpressiveBlackPalette.copy(
            pureBlack = Color(0xFF0A0B10),
            surfaceDark = Color(0xFF13151D),
        )
    }
    ExpressiveColorTheme.GRAY -> if (amoledBlack) {
        ExpressiveGrayPalette.copy(pureBlack = Color(0xFF000000))
    } else {
        ExpressiveGrayPalette
    }
    ExpressiveColorTheme.GOOGLE_DEFAULT -> if (amoledBlack) {
        ExpressiveGoogleDefaultPalette.copy(pureBlack = Color(0xFF000000))
    } else {
        ExpressiveGoogleDefaultPalette
    }
    ExpressiveColorTheme.OCEAN -> if (amoledBlack) {
        OceanPalette.copy(pureBlack = Color(0xFF000000))
    } else {
        OceanPalette
    }
    ExpressiveColorTheme.EMERALD -> if (amoledBlack) {
        EmeraldPalette.copy(pureBlack = Color(0xFF000000))
    } else {
        EmeraldPalette
    }
    ExpressiveColorTheme.SUNSET -> if (amoledBlack) {
        SunsetPalette.copy(pureBlack = Color(0xFF000000))
    } else {
        SunsetPalette
    }
    ExpressiveColorTheme.CRIMSON -> if (amoledBlack) {
        CrimsonPalette.copy(pureBlack = Color(0xFF000000))
    } else {
        CrimsonPalette
    }
}

fun classicPaletteFor(amoledBlack: Boolean = true): AperturePalette = if (amoledBlack) {
    ExpressiveBlackPalette
} else {
    ExpressiveBlackPalette.copy(
        pureBlack = Color(0xFF0A0A0C),
        surfaceDark = Color(0xFF121215),
    )
}

val LocalAperturePalette = compositionLocalOf { ExpressiveDynamicFallbackPalette }

object ApertureColors {
    val PureBlack: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.pureBlack

    val SurfaceDark: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.surfaceDark

    val Charcoal: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.charcoal

    val CharcoalElevated: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.charcoalElevated

    val ExpressiveSurface: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.expressiveSurface

    val ExpressiveContainer: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.expressiveContainer

    val GlassSurface: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.glassSurface

    val GlassBorder: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.glassBorder

    val GlassBorderSubtle: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.glassBorderSubtle

    val TextPrimary: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.textPrimary

    val TextSecondary: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.textSecondary

    val TextTertiary: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.textTertiary

    val AccentWhite: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.accentWhite

    val OnAccent: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.onAccent

    val ExpressiveSilver: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.expressiveSilver

    val ExpressiveGlow: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.expressiveGlow

    val AccentContainer: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.accentContainer

    val OnAccentContainer: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.onAccentContainer

    val SecondaryAccent: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.secondaryAccent

    val SecondaryContainer: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.secondaryContainer

    val OnSecondaryContainer: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.onSecondaryContainer

    val TertiaryAccent: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.tertiaryAccent

    val TertiaryContainer: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.tertiaryContainer

    val OnTertiaryContainer: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.onTertiaryContainer

    val HeroTopScrim: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.heroTopScrim

    val HeroBottomScrim: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.heroBottomScrim

    val DockSurface: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.dockSurface

    val ModalSurface: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.modalSurface

    val CardSurfaceTranslucent: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.cardSurfaceTranslucent

    val ErrorRed: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.errorRed

    val RatingGold: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.ratingGold

    val IsLight: Boolean
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.isLight

    val Outline: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.outline

    val OutlineVariant: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.outlineVariant

    val SurfaceContainerHighest: Color
        @Composable @ReadOnlyComposable get() {
            val p = LocalAperturePalette.current
            return if (p.surfaceContainerHighest != Color.Unspecified) {
                p.surfaceContainerHighest
            } else {
                p.accentContainer
            }
        }
}

/**
 * Material 3 Expressive spring tokens tuned for crisp spatial movement and
 * responsive micro-interactions without sluggish overshoot on TV hardware.
 */
object ApertureMotion {
    fun <T> spatialFast(): SpringSpec<T> = spring(
        dampingRatio = 0.78f,
        stiffness = Spring.StiffnessMedium,
    )

    fun <T> spatialDefault(): SpringSpec<T> = spring(
        dampingRatio = 0.74f,
        stiffness = 380f,
    )

    fun <T> spatialExpressiveBounce(): SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = 340f,
    )

    fun <T> spatialSlow(): SpringSpec<T> = spring(
        dampingRatio = 0.80f,
        stiffness = 220f,
    )

    fun <T> effectsDefault(): SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )

    /** Global unified horizontal slide timing for push/pop screen navigation. */
    fun <T> pageSlideSpec(): TweenSpec<T> = tween(
        durationMillis = 300,
        easing = FastOutSlowInEasing,
    )
}

private fun colorSchemeFromPalette(
    palette: AperturePalette,
    isExpressive: Boolean,
): ColorScheme = if (palette.isLight) {
    lightColorScheme(
        primary = palette.accentWhite,
        onPrimary = palette.onAccent,
        primaryContainer = palette.accentContainer,
        onPrimaryContainer = palette.onAccentContainer,
        secondary = palette.secondaryAccent,
        onSecondary = palette.onAccent,
        secondaryContainer = palette.secondaryContainer,
        onSecondaryContainer = palette.onSecondaryContainer,
        tertiary = palette.tertiaryAccent,
        onTertiary = palette.onAccent,
        tertiaryContainer = palette.tertiaryContainer,
        onTertiaryContainer = palette.onTertiaryContainer,
        background = palette.pureBlack,
        onBackground = palette.textPrimary,
        surface = palette.surfaceDark,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.charcoal,
        onSurfaceVariant = palette.textSecondary,
        surfaceContainerLowest = palette.surfaceDark,
        surfaceContainerLow = palette.pureBlack,
        surfaceContainer = palette.charcoal,
        surfaceContainerHigh = palette.charcoalElevated,
        surfaceContainerHighest = palette.accentContainer,
        outline = palette.glassBorder,
        outlineVariant = palette.glassBorderSubtle,
        error = palette.errorRed,
        onError = Color.White,
    )
} else {
    darkColorScheme(
        primary = palette.accentWhite,
        onPrimary = palette.onAccent,
        primaryContainer = palette.accentContainer,
        onPrimaryContainer = palette.onAccentContainer,
        secondary = palette.secondaryAccent,
        onSecondary = palette.onAccent,
        secondaryContainer = palette.secondaryContainer,
        onSecondaryContainer = palette.onSecondaryContainer,
        tertiary = if (isExpressive) palette.tertiaryAccent else palette.expressiveSilver,
        onTertiary = palette.onAccent,
        tertiaryContainer = palette.tertiaryContainer,
        onTertiaryContainer = palette.onTertiaryContainer,
        background = palette.pureBlack,
        onBackground = palette.textPrimary,
        surface = palette.surfaceDark,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.charcoal,
        onSurfaceVariant = palette.textSecondary,
        surfaceContainerLowest = palette.pureBlack,
        surfaceContainerLow = palette.surfaceDark,
        surfaceContainer = palette.charcoal,
        surfaceContainerHigh = palette.charcoalElevated,
        surfaceContainerHighest = if (palette.surfaceContainerHighest != Color.Unspecified) {
            palette.surfaceContainerHighest
        } else {
            palette.accentContainer
        },
        outline = palette.outline,
        outlineVariant = palette.outlineVariant,
        error = palette.errorRed,
        onError = palette.textPrimary,
    )
}

@OptIn(ExperimentalTextApi::class)
private val Figtree = FontFamily(
    listOf(400, 500, 600, 700, 800).map { weight ->
        Font(
            resId = R.font.figtree,
            weight = FontWeight(weight),
            variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
        )
    },
)

private fun figtree(weight: FontWeight, size: Double, line: Int, tracking: Double = 0.0) = TextStyle(
    fontFamily = Figtree,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
)

private val ApertureTypography = Typography(
    displayLarge = figtree(FontWeight.ExtraBold, 52.0, 56, -1.6),
    displayMedium = figtree(FontWeight.ExtraBold, 42.0, 46, -1.2),
    displaySmall = figtree(FontWeight.ExtraBold, 34.0, 38, -0.9),
    headlineLarge = figtree(FontWeight.ExtraBold, 30.0, 35, -0.7),
    headlineMedium = figtree(FontWeight.ExtraBold, 27.0, 32, -0.6),
    headlineSmall = figtree(FontWeight.Bold, 22.0, 27, -0.4),
    titleLarge = figtree(FontWeight.Bold, 19.0, 24, -0.25),
    titleMedium = figtree(FontWeight.Bold, 16.0, 21, -0.1),
    titleSmall = figtree(FontWeight.SemiBold, 14.0, 19, -0.05),
    bodyLarge = figtree(FontWeight.Normal, 15.0, 23),
    bodyMedium = figtree(FontWeight.Normal, 14.0, 20),
    bodySmall = figtree(FontWeight.Normal, 12.5, 17),
    labelLarge = figtree(FontWeight.SemiBold, 14.0, 18),
    labelMedium = figtree(FontWeight.SemiBold, 12.0, 16),
    labelSmall = figtree(FontWeight.SemiBold, 11.0, 14, 0.1),
)

private val ApertureClassicShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val ApertureExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(34.dp),
)

private fun iosLightPaletteFor(
    colorTheme: ExpressiveColorTheme,
): AperturePalette {
    val accent = when (colorTheme) {
        ExpressiveColorTheme.OCEAN -> Color(0xFF0A6FD6)
        ExpressiveColorTheme.EMERALD -> Color(0xFF0F8A5F)
        ExpressiveColorTheme.SUNSET -> Color(0xFFD95B2B)
        ExpressiveColorTheme.CRIMSON -> Color(0xFFC82849)
        ExpressiveColorTheme.GOOGLE_DEFAULT -> Color(0xFF5647B2)
        else -> Color(0xFF111216)
    }
    val canvas = when (colorTheme) {
        ExpressiveColorTheme.OCEAN -> Color(0xFFF3F7FC)
        ExpressiveColorTheme.EMERALD -> Color(0xFFF2F9F6)
        ExpressiveColorTheme.SUNSET -> Color(0xFFFBF6F3)
        ExpressiveColorTheme.CRIMSON -> Color(0xFFFCF4F6)
        ExpressiveColorTheme.GOOGLE_DEFAULT -> Color(0xFFF5F4FB)
        else -> Color(0xFFF6F7FA)
    }
    val elevated = when (colorTheme) {
        ExpressiveColorTheme.OCEAN -> Color(0xFFE6EFF8)
        ExpressiveColorTheme.EMERALD -> Color(0xFFE4F2EC)
        ExpressiveColorTheme.SUNSET -> Color(0xFFF4E9E3)
        ExpressiveColorTheme.CRIMSON -> Color(0xFFF6E6EA)
        ExpressiveColorTheme.GOOGLE_DEFAULT -> Color(0xFFECEAF6)
        else -> Color(0xFFECEEF2)
    }
    return AperturePalette(
        pureBlack = canvas,
        surfaceDark = Color(0xFFFFFFFF),
        charcoal = Color(0xFFFFFFFF),
        charcoalElevated = elevated,
        expressiveSurface = Color(0xE6FFFFFF),
        expressiveContainer = elevated,
        glassSurface = Color(0xE8FFFFFF),
        glassBorder = Color(0x1F000000),
        glassBorderSubtle = Color(0x12000000),
        textPrimary = Color(0xFF0D0E12),
        textSecondary = Color(0xFF5E6270),
        textTertiary = Color(0xFF8C919E),
        accentWhite = accent,
        onAccent = Color.White,
        expressiveSilver = Color(0xFF3E424E),
        expressiveGlow = accent.copy(alpha = 0.10f),
        accentContainer = accent.copy(alpha = 0.12f),
        onAccentContainer = accent,
        secondaryAccent = accent.copy(alpha = 0.85f),
        secondaryContainer = elevated,
        onSecondaryContainer = Color(0xFF191B22),
        tertiaryAccent = Color(0xFF5E6270),
        tertiaryContainer = elevated,
        onTertiaryContainer = Color(0xFF191B22),
        heroTopScrim = canvas,
        heroBottomScrim = canvas,
        dockSurface = Color(0xEBFFFFFF),
        modalSurface = Color(0xFFFFFFFF),
        cardSurfaceTranslucent = Color(0xD9FFFFFF),
        errorRed = Color(0xFFD92D3B),
        ratingGold = Color(0xFFD39C08),
        isLight = true,
    )
}

internal fun iosPaletteFor(
    colorTheme: ExpressiveColorTheme,
    amoledBlack: Boolean,
    context: Context?,
): AperturePalette {
    val base = expressivePaletteFor(colorTheme = colorTheme, amoledBlack = amoledBlack, context = context)
    val isNeutral = colorTheme == ExpressiveColorTheme.BLACK || colorTheme == ExpressiveColorTheme.GRAY
    val accent = if (isNeutral) Color(0xFFF5F5F7) else base.accentWhite
    val onAccent = if (isNeutral) Color(0xFF0A0A0C) else base.onAccent
    return base.copy(
        pureBlack = if (amoledBlack) Color(0xFF000000) else Color(0xFF111216),
        surfaceDark = if (amoledBlack) base.surfaceDark else Color(0xFF16181E),
        charcoal = when {
            amoledBlack && colorTheme == ExpressiveColorTheme.BLACK -> Color(0xFF16161A)
            !amoledBlack -> Color(0xFF1C1E25)
            else -> base.charcoal
        },
        charcoalElevated = when {
            amoledBlack && colorTheme == ExpressiveColorTheme.BLACK -> Color(0xFF232329)
            !amoledBlack -> Color(0xFF262933)
            else -> base.charcoalElevated
        },
        glassSurface = when {
            amoledBlack && colorTheme == ExpressiveColorTheme.BLACK -> Color(0xCC18181D)
            !amoledBlack -> Color(0xCC1D2028)
            else -> base.glassSurface
        },
        glassBorder = Color(0x28FFFFFF),
        glassBorderSubtle = Color(0x16FFFFFF),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xB3EBEBF5),
        textTertiary = Color(0x70EBEBF5),
        accentWhite = accent,
        onAccent = onAccent,
        errorRed = Color(0xFFFF5C61),
        ratingGold = Color(0xFFFFD60A),
        isLight = false,
    )
}

private fun expressiveTonalPaletteFor(
    base: AperturePalette,
    colorTheme: ExpressiveColorTheme,
    amoledBlack: Boolean,
): AperturePalette {
    // Dynamic palettes from Android 12+ already carry exact tonal roles from Material You.
    if (base.surfaceContainerHighest != Color.Unspecified && colorTheme == ExpressiveColorTheme.DYNAMIC) {
        return base.copy(
            pureBlack = if (amoledBlack) Color(0xFF000000) else base.pureBlack,
        )
    }
    return when (colorTheme) {
        ExpressiveColorTheme.DYNAMIC -> base.withExpressiveTonalRoles(
            surfaceContainer = Color(0xFF1E2026),
            surfaceContainerHigh = Color(0xFF282A31),
            surfaceContainerHighest = Color(0xFF33353E),
            outline = Color(0xFF8E909A),
            outlineVariant = Color(0xFF44474F),
        ).copy(
            pureBlack = if (amoledBlack) Color(0xFF000000) else Color(0xFF111318),
            surfaceDark = if (amoledBlack) Color(0xFF111318) else Color(0xFF191C22),
        )
        ExpressiveColorTheme.GOOGLE_DEFAULT -> base.withExpressiveTonalRoles(
            surfaceContainer = Color(0xFF211F26),
            surfaceContainerHigh = Color(0xFF2B2930),
            surfaceContainerHighest = Color(0xFF36343B),
            outline = Color(0xFF938F99),
            outlineVariant = Color(0xFF49454F),
        ).copy(
            pureBlack = if (amoledBlack) Color(0xFF000000) else Color(0xFF141218),
            surfaceDark = Color(0xFF1D1B20),
        )
        ExpressiveColorTheme.BLACK -> base.withExpressiveTonalRoles(
            surfaceContainer = Color(0xFF18191D),
            surfaceContainerHigh = Color(0xFF232429),
            surfaceContainerHighest = Color(0xFF2E3036),
            outline = Color(0xFF8F9199),
            outlineVariant = Color(0xFF44464D),
        ).copy(
            pureBlack = if (amoledBlack) Color(0xFF000000) else Color(0xFF101114),
            surfaceDark = Color(0xFF121317),
        )
        ExpressiveColorTheme.GRAY -> base.withExpressiveTonalRoles(
            surfaceContainer = Color(0xFF20222A),
            surfaceContainerHigh = Color(0xFF2A2D36),
            surfaceContainerHighest = Color(0xFF353842),
            outline = Color(0xFF9195A1),
            outlineVariant = Color(0xFF464A54),
        ).copy(
            pureBlack = if (amoledBlack) Color(0xFF000000) else Color(0xFF121318),
            surfaceDark = Color(0xFF191B21),
        )
        ExpressiveColorTheme.OCEAN -> base.withExpressiveTonalRoles(
            surfaceContainer = Color(0xFF132033),
            surfaceContainerHigh = Color(0xFF1B2B43),
            surfaceContainerHighest = Color(0xFF243652),
            outline = Color(0xFF8296B3),
            outlineVariant = Color(0xFF394B66),
        ).copy(
            pureBlack = if (amoledBlack) Color(0xFF000000) else Color(0xFF0A1220),
            surfaceDark = Color(0xFF0E1828),
        )
        ExpressiveColorTheme.EMERALD -> base.withExpressiveTonalRoles(
            surfaceContainer = Color(0xFF12231B),
            surfaceContainerHigh = Color(0xFF1A2F25),
            surfaceContainerHighest = Color(0xFF243C31),
            outline = Color(0xFF7FA390),
            outlineVariant = Color(0xFF374F43),
        ).copy(
            pureBlack = if (amoledBlack) Color(0xFF000000) else Color(0xFF09130F),
            surfaceDark = Color(0xFF0E1B15),
        )
        ExpressiveColorTheme.SUNSET -> base.withExpressiveTonalRoles(
            surfaceContainer = Color(0xFF241B15),
            surfaceContainerHigh = Color(0xFF2F241C),
            surfaceContainerHighest = Color(0xFF3B2E25),
            outline = Color(0xFFA68E7C),
            outlineVariant = Color(0xFF524236),
        ).copy(
            pureBlack = if (amoledBlack) Color(0xFF000000) else Color(0xFF130D09),
            surfaceDark = Color(0xFF1B140E),
        )
        ExpressiveColorTheme.CRIMSON -> base.withExpressiveTonalRoles(
            surfaceContainer = Color(0xFF27151C),
            surfaceContainerHigh = Color(0xFF331D26),
            surfaceContainerHighest = Color(0xFF402631),
            outline = Color(0xFFA9838F),
            outlineVariant = Color(0xFF553A44),
        ).copy(
            pureBlack = if (amoledBlack) Color(0xFF000000) else Color(0xFF140A0E),
            surfaceDark = Color(0xFF1E1016),
        )
    }
}

private val ApertureIosShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ApertureTheme(
    amoledBlack: Boolean = true,
    uiStyle: ApertureUiStyle = ApertureUiStyle.EXPRESSIVE,
    expressiveColorTheme: ExpressiveColorTheme = ExpressiveColorTheme.DYNAMIC,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val isExpressive = uiStyle == ApertureUiStyle.EXPRESSIVE
    val isIos = uiStyle == ApertureUiStyle.IOS
    val basePalette = when (uiStyle) {
        ApertureUiStyle.IOS -> iosPaletteFor(
            colorTheme = expressiveColorTheme,
            amoledBlack = amoledBlack,
            context = context,
        )
        ApertureUiStyle.EXPRESSIVE,
        ApertureUiStyle.GLASS,
        ApertureUiStyle.CLASSIC,
        -> expressivePaletteFor(
            colorTheme = expressiveColorTheme,
            amoledBlack = amoledBlack,
            context = context,
        )
    }
    val palette = if (isExpressive) {
        expressiveTonalPaletteFor(
            base = basePalette,
            colorTheme = expressiveColorTheme,
            amoledBlack = amoledBlack,
        )
    } else {
        basePalette
    }
    val scheme = colorSchemeFromPalette(palette = palette, isExpressive = isExpressive)
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = palette.isLight
            controller.isAppearanceLightNavigationBars = palette.isLight
        }
    }

    CompositionLocalProvider(LocalAperturePalette provides palette) {
        MaterialTheme(
            colorScheme = scheme,
            typography = ApertureTypography,
            shapes = when {
                isIos -> ApertureIosShapes
                isExpressive -> ApertureExpressiveShapes
                else -> ApertureClassicShapes
            },
            content = content,
        )
    }
}
