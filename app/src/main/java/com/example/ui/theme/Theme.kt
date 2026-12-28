package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val BridgeDarkColorScheme = darkColorScheme(
    primary = InkPrimary,
    onPrimary = ObsidianBackground,
    primaryContainer = SurfaceHighest,
    onPrimaryContainer = InkPrimary,
    secondary = ConnectedGreen,
    onSecondary = OnConnectedGreen,
    secondaryContainer = ConnectedGreenContainer,
    onSecondaryContainer = ConnectedGreen,
    tertiary = WarningAmber,
    onTertiary = ObsidianBackground,
    tertiaryContainer = WarningAmberContainer,
    onTertiaryContainer = WarningAmber,
    background = ObsidianBackground,
    onBackground = InkPrimary,
    surface = ObsidianBackground,
    onSurface = InkPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = SurfaceElevated,
    surfaceContainer = SurfaceElevated,
    surfaceContainerHigh = SurfaceHigh,
    surfaceContainerHighest = SurfaceHighest,
    outline = OutlineStrong,
    outlineVariant = OutlineSubtle,
    error = DestructiveRed,
    onError = ObsidianBackground,
    errorContainer = DestructiveRedContainer,
    onErrorContainer = DestructiveRed
)

private val BridgeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun WiFiAudioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BridgeDarkColorScheme,
        typography = AppTypography,
        shapes = BridgeShapes,
        content = content
    )
}
