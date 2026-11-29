package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val QuranCutDarkColorScheme = darkColorScheme(
    primary = BurnishedGold,
    onPrimary = ObsidianBg,
    primaryContainer = DeepGoldContainer,
    onPrimaryContainer = SoftGold,
    secondary = SoftGold,
    onSecondary = ObsidianBg,
    secondaryContainer = ObsidianCardElevated,
    onSecondaryContainer = TextPrimary,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = ObsidianBorder,
    error = StatusErrorRed,
    onError = ObsidianBg
)

@Composable
fun QuranCutTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = QuranCutDarkColorScheme,
        typography = AppTypography,
        content = content
    )
}
