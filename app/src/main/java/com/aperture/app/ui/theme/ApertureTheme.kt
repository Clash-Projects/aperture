package com.aperture.app.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aperture.app.domain.model.ApertureUiStyle

object ApertureColors {
    val PureBlack = Color(0xFF000000)
    val SurfaceDark = Color(0xFF0A0A0A)
    val Charcoal = Color(0xFF141416)
    val CharcoalElevated = Color(0xFF1C1C1F)
    val ExpressiveSurface = Color(0xB815171F)
    val ExpressiveContainer = Color(0xCC1E212B)
    val GlassSurface = Color(0xCC111113)
    val GlassBorder = Color(0x28FFFFFF)
    val GlassBorderSubtle = Color(0x16FFFFFF)
    val TextPrimary = Color(0xFFF5F5F7)
    val TextSecondary = Color(0xFFA9AAB4)
    val TextTertiary = Color(0xFF767883)
    val AccentWhite = Color(0xFFF5F5F7)
    val ExpressiveSilver = Color(0xFFE6E9F2)
    val ExpressiveGlow = Color(0x22E8ECF6)
    val ErrorRed = Color(0xFFE5484D)
    val RatingGold = Color(0xFFE5B84B)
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

private val ApertureDarkColorScheme = darkColorScheme(
    primary = ApertureColors.AccentWhite,
    onPrimary = ApertureColors.PureBlack,
    primaryContainer = ApertureColors.CharcoalElevated,
    onPrimaryContainer = ApertureColors.TextPrimary,
    secondary = Color(0xFFD4D4D8),
    onSecondary = ApertureColors.PureBlack,
    secondaryContainer = ApertureColors.Charcoal,
    onSecondaryContainer = ApertureColors.TextPrimary,
    tertiary = ApertureColors.ExpressiveSilver,
    onTertiary = ApertureColors.PureBlack,
    tertiaryContainer = ApertureColors.ExpressiveContainer,
    onTertiaryContainer = ApertureColors.TextPrimary,
    background = ApertureColors.PureBlack,
    onBackground = ApertureColors.TextPrimary,
    surface = ApertureColors.SurfaceDark,
    onSurface = ApertureColors.TextPrimary,
    surfaceVariant = ApertureColors.Charcoal,
    onSurfaceVariant = ApertureColors.TextSecondary,
    outline = ApertureColors.GlassBorder,
    outlineVariant = ApertureColors.GlassBorderSubtle,
    error = ApertureColors.ErrorRed,
    onError = ApertureColors.TextPrimary,
)

private val ApertureExpressiveColorScheme = ApertureDarkColorScheme.copy(
    primary = ApertureColors.ExpressiveSilver,
    primaryContainer = Color(0xFF232632),
    onPrimaryContainer = ApertureColors.TextPrimary,
    secondary = Color(0xFFDADEE8),
    secondaryContainer = Color(0xFF1A1C24),
    surface = Color(0xFF0A0B0F),
    surfaceVariant = Color(0xFF171922),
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
    content: @Composable () -> Unit,
) {
    val baseScheme = if (uiStyle == ApertureUiStyle.EXPRESSIVE) {
        ApertureExpressiveColorScheme
    } else {
        ApertureDarkColorScheme
    }
    val scheme = if (amoledBlack) {
        baseScheme
    } else {
        baseScheme.copy(
            background = if (uiStyle == ApertureUiStyle.EXPRESSIVE) Color(0xFF0A0B10) else Color(0xFF0A0A0C),
            surface = if (uiStyle == ApertureUiStyle.EXPRESSIVE) Color(0xFF13151D) else Color(0xFF121215),
        )
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = ApertureTypography,
        shapes = if (uiStyle == ApertureUiStyle.EXPRESSIVE) ApertureExpressiveShapes else ApertureClassicShapes,
        content = content,
    )
}
