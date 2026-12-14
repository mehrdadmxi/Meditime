package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = MediGreenPrimary,
    onPrimary = MediGreenOnPrimary,
    primaryContainer = MediGreenPrimaryContainer,
    onPrimaryContainer = MediGreenOnPrimaryContainer,
    secondary = MediMintSecondary,
    onSecondary = MediMintOnSecondary,
    secondaryContainer = MediMintSecondaryContainer,
    onSecondaryContainer = MediMintOnSecondaryContainer,
    tertiary = MediCoralTertiary,
    onTertiary = MediCoralOnTertiary,
    tertiaryContainer = MediCoralTertiaryContainer,
    onTertiaryContainer = MediCoralOnTertiaryContainer,
    background = MediBackgroundLight,
    onBackground = MediOnSurfaceLight,
    surface = MediSurfaceLight,
    onSurface = MediOnSurfaceLight,
    surfaceVariant = MediSurfaceVariantLight,
    onSurfaceVariant = MediOnSurfaceVariantLight,
    outline = MediOutlineLight,
    outlineVariant = MediOutlineVariantLight,
    error = StatusDanger,
    onError = Color.White,
    errorContainer = StatusDangerBg,
    onErrorContainer = Color(0xFF7F1D1D),
)

private val DarkColorScheme = darkColorScheme(
    primary = MediDarkPrimary,
    onPrimary = MediDarkOnPrimary,
    primaryContainer = MediDarkPrimaryContainer,
    onPrimaryContainer = MediDarkOnPrimaryContainer,
    secondary = MediDarkSecondary,
    onSecondary = MediDarkOnSecondary,
    secondaryContainer = MediDarkSecondaryContainer,
    onSecondaryContainer = MediDarkOnSecondaryContainer,
    tertiary = MediDarkTertiary,
    onTertiary = MediDarkOnTertiary,
    tertiaryContainer = MediDarkTertiaryContainer,
    onTertiaryContainer = MediDarkOnTertiaryContainer,
    background = MediBackgroundDark,
    onBackground = MediOnSurfaceDark,
    surface = MediSurfaceDark,
    onSurface = MediOnSurfaceDark,
    surfaceVariant = MediSurfaceVariantDark,
    onSurfaceVariant = MediOnSurfaceVariantDark,
    outline = MediOutlineDark,
    outlineVariant = MediOutlineVariantDark,
    error = StatusDangerDark,
    onError = Color(0xFF450A0A),
    errorContainer = StatusDangerBgDark,
    onErrorContainer = Color(0xFFFECACA),
)

@Immutable
data class MediExtendedColors(
    val isDark: Boolean,
    val heroGradientStart: Color,
    val heroGradientEnd: Color,
    val ambientTopGlow: Color,
    val ambientOrbPrimary: Color,
    val ambientOrbSecondary: Color,
    val softCardSurface: Color,
    val activeCardSurface: Color,
    val glassSurface: Color,
    val glassSurfaceElevated: Color,
    val glassBorder: Color,
    val glassHighlight: Color,
    val chartTrack: Color,
    val successFg: Color,
    val successBg: Color,
    val warningFg: Color,
    val warningBg: Color,
    val warningBannerText: Color,
    val dangerFg: Color,
    val dangerBg: Color,
    val infoFg: Color,
    val infoBg: Color,
    val neutralFg: Color,
    val neutralBg: Color,
) {
    val heroBrush: Brush
        get() = Brush.linearGradient(listOf(heroGradientStart, heroGradientEnd))

    val screenBackgroundBrush: Brush
        get() = Brush.verticalGradient(
            colors = listOf(
                ambientTopGlow,
                if (isDark) MediBackgroundDark else MediBackgroundLight,
                if (isDark) MediBackgroundDark else MediBackgroundLight,
            )
        )

    val glassCardBrush: Brush
        get() = Brush.verticalGradient(
            colors = listOf(
                glassHighlight,
                glassSurface,
            )
        )
}

private val LightExtendedColors = MediExtendedColors(
    isDark = false,
    heroGradientStart = MediHeroStartLight,
    heroGradientEnd = MediHeroEndLight,
    ambientTopGlow = Color(0xFFD8EFE8),
    ambientOrbPrimary = Color(0x3814B8A6),
    ambientOrbSecondary = Color(0x2E38BDF8),
    softCardSurface = Color(0xFFF7FBF9),
    activeCardSurface = Color(0xFFE7F7F2),
    glassSurface = Color(0xDCFFFFFF),
    glassSurfaceElevated = Color(0xECFFFFFF),
    glassBorder = Color(0xCCFFFFFF),
    glassHighlight = Color(0xE8FFFFFF),
    chartTrack = ChartTrackLight,
    successFg = StatusSuccess,
    successBg = StatusSuccessBg,
    warningFg = StatusWarning,
    warningBg = StatusWarningBg,
    warningBannerText = StatusWarningTextLight,
    dangerFg = StatusDanger,
    dangerBg = StatusDangerBg,
    infoFg = StatusInfo,
    infoBg = StatusInfoBg,
    neutralFg = StatusNeutral,
    neutralBg = StatusNeutralBg,
)

private val DarkExtendedColors = MediExtendedColors(
    isDark = true,
    heroGradientStart = MediHeroStartDark,
    heroGradientEnd = MediHeroEndDark,
    ambientTopGlow = Color(0xFF0C2A25),
    ambientOrbPrimary = Color(0x3314B8A6),
    ambientOrbSecondary = Color(0x290EA5E9),
    softCardSurface = Color(0xFF152824),
    activeCardSurface = Color(0xFF16352F),
    glassSurface = Color(0xCC132622),
    glassSurfaceElevated = Color(0xE0162D28),
    glassBorder = Color(0x457AE8D2),
    glassHighlight = Color(0xCC1B342E),
    chartTrack = ChartTrackDark,
    successFg = StatusSuccessDark,
    successBg = StatusSuccessBgDark,
    warningFg = StatusWarningDark,
    warningBg = StatusWarningBgDark,
    warningBannerText = StatusWarningTextDark,
    dangerFg = StatusDangerDark,
    dangerBg = StatusDangerBgDark,
    infoFg = StatusInfoDark,
    infoBg = StatusInfoBgDark,
    neutralFg = StatusNeutralDark,
    neutralBg = StatusNeutralBgDark,
)

val LocalMediExtendedColors = staticCompositionLocalOf { LightExtendedColors }

val MediThemeExtras: MediExtendedColors
    @Composable
    @ReadOnlyComposable
    get() = LocalMediExtendedColors.current

val MediTimeShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun MediTimeTheme(
    themeMode: String = "system",
    isPersian: Boolean = true,
    seniorMode: Boolean = false,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(
        LocalMediExtendedColors provides extendedColors,
        LocalContentColor provides colorScheme.onBackground,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildMediTimeTypography(isPersian = isPersian, seniorMode = seniorMode),
            shapes = MediTimeShapes,
            content = content,
        )
    }
}
