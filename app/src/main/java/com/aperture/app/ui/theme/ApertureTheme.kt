package com.aperture.app.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    val secondaryAccent: Color,
    val secondaryContainer: Color,
    val tertiaryAccent: Color,
    val tertiaryContainer: Color,
    val heroTopScrim: Color,
    val heroBottomScrim: Color,
    val dockSurface: Color,
    val modalSurface: Color,
    val cardSurfaceTranslucent: Color,
    val errorRed: Color = Color(0xFFE5484D),
    val ratingGold: Color = Color(0xFFE5B84B),
)

private val ExpressiveBlackPalette = AperturePalette(
    pureBlack = Color(0xFF000000),
    surfaceDark = Color(0xFF0A0A0A),
    charcoal = Color(0xFF141416),
    charcoalElevated = Color(0xFF1C1C1F),
    expressiveSurface = Color(0xB815171F),
    expressiveContainer = Color(0xCC1E212B),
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
    accentContainer = Color(0xFF232632),
    secondaryAccent = Color(0xFFDADEE8),
    secondaryContainer = Color(0xFF1A1C24),
    tertiaryAccent = Color(0xFFE6E9F2),
    tertiaryContainer = Color(0xFF232632),
    heroTopScrim = Color(0xFF101218),
    heroBottomScrim = Color(0xFF060608),
    dockSurface = Color(0xBD151720),
    modalSurface = Color(0xF0151720),
    cardSurfaceTranslucent = Color(0x8A17171D),
)

private val ExpressiveGrayPalette = AperturePalette(
    pureBlack = Color(0xFF15171C),
    surfaceDark = Color(0xFF1C1E24),
    charcoal = Color(0xFF24272F),
    charcoalElevated = Color(0xFF2F333D),
    expressiveSurface = Color(0xCC252831),
    expressiveContainer = Color(0xDC313540),
    glassSurface = Color(0xCC21242C),
    glassBorder = Color(0x36FFFFFF),
    glassBorderSubtle = Color(0x1EFFFFFF),
    textPrimary = Color(0xFFF3F4F7),
    textSecondary = Color(0xFFBEC3CD),
    textTertiary = Color(0xFF8C929E),
    accentWhite = Color(0xFFE3E6ED),
    onAccent = Color(0xFF15171C),
    expressiveSilver = Color(0xFFD4D8E2),
    expressiveGlow = Color(0x2AD4D8E2),
    accentContainer = Color(0xFF3C414D),
    secondaryAccent = Color(0xFFC8CDD7),
    secondaryContainer = Color(0xFF2A2D36),
    tertiaryAccent = Color(0xFFB5BCCB),
    tertiaryContainer = Color(0xFF343844),
    heroTopScrim = Color(0xFF242730),
    heroBottomScrim = Color(0xFF191B21),
    dockSurface = Color(0xD0262932),
    modalSurface = Color(0xF2262932),
    cardSurfaceTranslucent = Color(0xAA252831),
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
    expressiveSurface = Color(0xCC211F29),
    expressiveContainer = Color(0xDC2D2A37),
    glassSurface = Color(0xCC1E1C25),
    glassBorder = Color(0x3CD0BCFF),
    glassBorderSubtle = Color(0x20E6E0E9),
    textPrimary = Color(0xFFE6E0E9),
    textSecondary = Color(0xFFCAC4D0),
    textTertiary = Color(0xFF938F99),
    accentWhite = Color(0xFFD0BCFF),
    onAccent = Color(0xFF381E72),
    expressiveSilver = Color(0xFFEADDFF),
    expressiveGlow = Color(0x30D0BCFF),
    accentContainer = Color(0xFF4F378B),
    secondaryAccent = Color(0xFFCCC2DC),
    secondaryContainer = Color(0xFF4A4458),
    tertiaryAccent = Color(0xFFEFB8C8),
    tertiaryContainer = Color(0xFF633B48),
    heroTopScrim = Color(0xFF261E36),
    heroBottomScrim = Color(0xFF17141D),
    dockSurface = Color(0xD423202C),
    modalSurface = Color(0xF425222E),
    cardSurfaceTranslucent = Color(0xAA23202B),
)

fun expressivePaletteFor(
    colorTheme: ExpressiveColorTheme,
    amoledBlack: Boolean = true,
): AperturePalette = when (colorTheme) {
    ExpressiveColorTheme.BLACK -> if (amoledBlack) {
        ExpressiveBlackPalette
    } else {
        ExpressiveBlackPalette.copy(
            pureBlack = Color(0xFF0A0B10),
            surfaceDark = Color(0xFF13151D),
        )
    }
    ExpressiveColorTheme.GRAY -> ExpressiveGrayPalette
    ExpressiveColorTheme.GOOGLE_DEFAULT -> ExpressiveGoogleDefaultPalette
}

fun classicPaletteFor(amoledBlack: Boolean = true): AperturePalette = if (amoledBlack) {
    ExpressiveBlackPalette
} else {
    ExpressiveBlackPalette.copy(
        pureBlack = Color(0xFF0A0A0C),
        surfaceDark = Color(0xFF121215),
    )
}

val LocalAperturePalette = compositionLocalOf { ExpressiveBlackPalette }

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

    val SecondaryAccent: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.secondaryAccent

    val TertiaryAccent: Color
        @Composable @ReadOnlyComposable get() = LocalAperturePalette.current.tertiaryAccent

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
}

private fun colorSchemeFromPalette(
    palette: AperturePalette,
    isExpressive: Boolean,
): ColorScheme = darkColorScheme(
    primary = palette.accentWhite,
    onPrimary = palette.onAccent,
    primaryContainer = palette.accentContainer,
    onPrimaryContainer = palette.textPrimary,
    secondary = palette.secondaryAccent,
    onSecondary = palette.onAccent,
    secondaryContainer = palette.secondaryContainer,
    onSecondaryContainer = palette.textPrimary,
    tertiary = if (isExpressive) palette.tertiaryAccent else palette.expressiveSilver,
    onTertiary = palette.onAccent,
    tertiaryContainer = palette.tertiaryContainer,
    onTertiaryContainer = palette.textPrimary,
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
    surfaceContainerHighest = palette.accentContainer,
    outline = palette.glassBorder,
    outlineVariant = palette.glassBorderSubtle,
    error = palette.errorRed,
    onError = palette.textPrimary,
)

private val ApertureTypography = Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 25.sp,
        lineHeight = 31.sp,
        letterSpacing = (-0.35).sp,
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp,
    ),
)

private val ApertureClassicShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val ApertureExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun ApertureTheme(
    amoledBlack: Boolean = true,
    uiStyle: ApertureUiStyle = ApertureUiStyle.EXPRESSIVE,
    expressiveColorTheme: ExpressiveColorTheme = ExpressiveColorTheme.BLACK,
    content: @Composable () -> Unit,
) {
    val isExpressive = uiStyle == ApertureUiStyle.EXPRESSIVE
    val palette = if (isExpressive) {
        expressivePaletteFor(colorTheme = expressiveColorTheme, amoledBlack = amoledBlack)
    } else {
        classicPaletteFor(amoledBlack = amoledBlack)
    }
    val scheme = colorSchemeFromPalette(palette = palette, isExpressive = isExpressive)

    CompositionLocalProvider(LocalAperturePalette provides palette) {
        MaterialTheme(
            colorScheme = scheme,
            typography = ApertureTypography,
            shapes = if (isExpressive) ApertureExpressiveShapes else ApertureClassicShapes,
            content = content,
        )
    }
}
