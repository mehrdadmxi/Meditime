package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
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
    tertiary = MediTealTertiary,
    tertiaryContainer = MediTealTertiaryContainer,
    background = MediBackgroundLight,
    onBackground = MediOnSurfaceLight,
    surface = MediSurfaceLight,
    onSurface = MediOnSurfaceLight,
    surfaceVariant = MediSurfaceVariantLight,
    onSurfaceVariant = MediOnSurfaceVariantLight,
    outline = MediOutlineLight,
    error = StatusDanger,
    errorContainer = StatusDangerBg,
)

private val ColorTokensDarkPrimary = androidx.compose.ui.graphics.Color(0xFF6CD4B1)

private val DarkColorScheme = darkColorScheme(
    primary = ColorTokensDarkPrimary,
    onPrimary = MediGreenOnPrimaryContainer,
    primaryContainer = MediGreenPrimary,
    onPrimaryContainer = MediGreenPrimaryContainer,
    secondary = MediMintSecondaryContainer,
    onSecondary = MediMintOnSecondaryContainer,
    secondaryContainer = MediSurfaceVariantDark,
    onSecondaryContainer = MediOnSurfaceDark,
    background = MediBackgroundDark,
    onBackground = MediOnSurfaceDark,
    surface = MediSurfaceDark,
    onSurface = MediOnSurfaceDark,
    surfaceVariant = MediSurfaceVariantDark,
    onSurfaceVariant = MediOnSurfaceVariantDark,
    outline = MediOutlineDark,
    error = StatusDanger,
    errorContainer = StatusDangerBg,
)

val MediTimeShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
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

    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = buildMediTimeTypography(isPersian = isPersian, seniorMode = seniorMode),
        shapes = MediTimeShapes,
        content = content,
    )
}
