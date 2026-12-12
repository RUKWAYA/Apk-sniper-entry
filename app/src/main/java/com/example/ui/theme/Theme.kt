package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = BullionGold,
    onPrimary = ObsidianBg,
    primaryContainer = BullionGoldDarkContainer,
    onPrimaryContainer = BullionGoldOnDarkContainer,
    secondary = BullGreenDark,
    onSecondary = ObsidianBg,
    secondaryContainer = BullGreenContainerDark,
    onSecondaryContainer = OnBullGreenContainerDark,
    error = BearRedDark,
    onError = ObsidianTextPrimary,
    errorContainer = BearRedContainerDark,
    onErrorContainer = OnBearRedContainerDark,
    background = ObsidianBg,
    onBackground = ObsidianTextPrimary,
    surface = ObsidianSurface,
    onSurface = ObsidianTextPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = ObsidianTextSecondary,
    outline = ObsidianBorder,
    outlineVariant = ChartGridDark,
)

private val LightColorScheme = lightColorScheme(
    primary = BurnishedGold,
    onPrimary = IvorySurface,
    primaryContainer = BurnishedGoldLightContainer,
    onPrimaryContainer = BurnishedGoldOnLightContainer,
    secondary = BullGreenLight,
    onSecondary = IvorySurface,
    secondaryContainer = BullGreenContainerLight,
    onSecondaryContainer = OnBullGreenContainerLight,
    error = BearRedLight,
    onError = IvorySurface,
    errorContainer = BearRedContainerLight,
    onErrorContainer = OnBearRedContainerLight,
    background = IvoryBg,
    onBackground = IvoryTextPrimary,
    surface = IvorySurface,
    onSurface = IvoryTextPrimary,
    surfaceVariant = IvorySurfaceElevated,
    onSurfaceVariant = IvoryTextSecondary,
    outline = IvoryBorder,
    outlineVariant = ChartGridLight,
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun IgicwacoinTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val marketColors = if (darkTheme) DarkMarketColors else LightMarketColors

    CompositionLocalProvider(LocalMarketColors provides marketColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
