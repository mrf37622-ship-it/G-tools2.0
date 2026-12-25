package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorShiftHigh = androidx.compose.ui.graphics.Color(0xFF23324F)

private val GToolsDarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = TextPrimary,
    primaryContainer = ElectricBlueContainer,
    onPrimaryContainer = ElectricBlueOnContainer,
    secondary = StatusCyan,
    onSecondary = ObsidianBase,
    secondaryContainer = StatusCyanContainer,
    onSecondaryContainer = ElectricBlueOnContainer,
    tertiary = StatusAvailable,
    onTertiary = ObsidianBase,
    background = ObsidianBase,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBase,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ColorShiftHigh,
    outline = ObsidianBorder,
    outlineVariant = ObsidianBorderSubtle,
    error = StatusUnavailable,
    onError = TextPrimary,
    errorContainer = StatusUnavailableBg,
    onErrorContainer = StatusUnavailable
)

val GToolsShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun GToolsTheme(
    content: @Composable () -> Unit
) {
    // G Tools intentionally uses a focused dark Android diagnostic console palette with blue accents
    MaterialTheme(
        colorScheme = GToolsDarkColorScheme,
        typography = GToolsTypography,
        shapes = GToolsShapes,
        content = content
    )
}
