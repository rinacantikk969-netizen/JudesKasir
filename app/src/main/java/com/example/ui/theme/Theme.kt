package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = ChiliCrimson,
    onPrimary = Color.White,
    primaryContainer = ChiliSoft,
    onPrimaryContainer = ChiliDeep,
    secondary = FlameAmber,
    onSecondary = Color.White,
    secondaryContainer = AmberSoft,
    onSecondaryContainer = EspressoInk,
    tertiary = HerbGreen,
    onTertiary = Color.White,
    tertiaryContainer = HerbSoft,
    onTertiaryContainer = Color(0xFF0E3810),
    background = WarmIvory,
    onBackground = EspressoInk,
    surface = WarmIvory,
    onSurface = EspressoInk,
    surfaceVariant = WarmSurfaceVariant,
    onSurfaceVariant = RoastedBrown,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = WarmCream,
    surfaceContainer = Color(0xFFFAF0E6),
    surfaceContainerHigh = Color(0xFFF3E4D7),
    outline = SubtleOutline,
    outlineVariant = Color(0xFFEBD9CE)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFFF897D),
    onPrimary = Color(0xFF680400),
    primaryContainer = ChiliContainerDark,
    onPrimaryContainer = ChiliSoft,
    secondary = Color(0xFFFFB74D),
    onSecondary = Color(0xFF471F00),
    secondaryContainer = AmberContainerDark,
    onSecondaryContainer = AmberSoft,
    tertiary = Color(0xFF81C784),
    onTertiary = Color(0xFF0A390D),
    background = DarkCanvas,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = Color(0xFF120C0B),
    surfaceContainerLow = Color(0xFF1D1513),
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = Color(0xFF2B201E),
    outline = DarkOutline,
    outlineVariant = Color(0xFF3A2C28)
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun JudesKasirTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
