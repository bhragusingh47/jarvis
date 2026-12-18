package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val JarvisColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = VoidBlack,
    primaryContainer = DeepCobaltContainer,
    onPrimaryContainer = CyanGlow,
    secondary = CobaltBlue,
    onSecondary = IceBlueText,
    secondaryContainer = ElevatedNavy,
    onSecondaryContainer = IceBlueText,
    tertiary = EmeraldOnline,
    onTertiary = VoidBlack,
    tertiaryContainer = Color(0xFF0A332A),
    onTertiaryContainer = EmeraldOnline,
    background = VoidBlack,
    onBackground = IceBlueText,
    surface = MidnightSurface,
    onSurface = IceBlueText,
    surfaceVariant = DeepSlateNavy,
    onSurfaceVariant = MutedBlueText,
    surfaceContainerLowest = VoidBlack,
    surfaceContainerLow = MidnightSurface,
    surfaceContainer = DeepSlateNavy,
    surfaceContainerHigh = ElevatedNavy,
    surfaceContainerHighest = Color(0xFF1A2C4E),
    outline = GlassBorderBlue,
    outlineVariant = Color(0xFF162745),
    error = CrimsonAlert,
    onError = VoidBlack,
    errorContainer = Color(0xFF3E1020),
    onErrorContainer = CrimsonAlert,
)

private val JarvisShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun JarvisTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = JarvisColorScheme,
        typography = JarvisTypography,
        shapes = JarvisShapes,
        content = content
    )
}
