package io.github.devoteeofelysia.companion.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightScheme = lightColorScheme(
    primary = PinkPrimary,
    onPrimary = Color.White,
    primaryContainer = PinkContainer,
    onPrimaryContainer = PinkDeep,
    secondary = Champagne,
    onSecondary = Color.White,
    secondaryContainer = ChampagneSoft,
    onSecondaryContainer = Color(0xFF3B2A15),
    tertiary = TealRibbon,
    onTertiary = Color(0xFF00332F),
    background = Cream,
    onBackground = Plum,
    surface = CreamSurface,
    onSurface = Plum,
    surfaceVariant = CreamVariant,
    onSurfaceVariant = Color(0xFF6B4A57),
    outline = PlumOutline,
    error = Color(0xFFB3261E),
)

private val DarkScheme = darkColorScheme(
    primary = PinkSoft,
    onPrimary = Color(0xFF3A1224),
    primaryContainer = Color(0xFF5A2A40),
    onPrimaryContainer = Color(0xFFFFD9E6),
    secondary = ChampagneSoft,
    onSecondary = Color(0xFF3B2A15),
    secondaryContainer = Color(0xFF4A3823),
    onSecondaryContainer = Color(0xFFFFE9C8),
    tertiary = TealRibbon,
    onTertiary = Color(0xFF00332F),
    background = PlumDeep,
    onBackground = PlumOn,
    surface = PlumSurface,
    onSurface = PlumOn,
    surfaceVariant = PlumVariant,
    onSurfaceVariant = Color(0xFFD8BFCB),
    outline = Color(0xFF7A5A68),
    error = Color(0xFFFFB4AB),
)

@Composable
fun ElysiaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        content = content,
    )
}
