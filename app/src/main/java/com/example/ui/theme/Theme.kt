package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val FramedDarkColorScheme = darkColorScheme(
    primary = ReticleGold,
    onPrimary = Obsidian,
    primaryContainer = ReticleGoldDim,
    onPrimaryContainer = ReticleGold,
    secondary = LockEmerald,
    onSecondary = Obsidian,
    secondaryContainer = LockEmeraldDim,
    onSecondaryContainer = LockEmerald,
    tertiary = AnalogAmber,
    onTertiary = Obsidian,
    background = Obsidian,
    onBackground = CrispWhite,
    surface = DarkroomSurface,
    onSurface = CrispWhite,
    surfaceVariant = MachinedGraphite,
    onSurfaceVariant = WarmSilver,
    surfaceContainerHigh = ElevatedGraphite,
    outline = HairlineBorder,
    outlineVariant = MutedSteel,
    error = FilmCrimson,
    onError = CrispWhite
)

private val FramedShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun FramedTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = FramedDarkColorScheme,
        typography = FramedTypography,
        shapes = FramedShapes,
        content = content
    )
}
