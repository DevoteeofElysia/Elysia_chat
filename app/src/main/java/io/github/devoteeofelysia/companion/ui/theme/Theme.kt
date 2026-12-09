package io.github.devoteeofelysia.companion.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class ElysiaPalette(
    val isDark: Boolean,
    val backdropGradient: List<Color>,
    val glowPink: Color,
    val glowBlue: Color,
    val glowPurple: Color,
    val topBarGlass: Color,
    val topBarBorder: Color,
    val userBubbleGradient: List<Color>,
    val elysiaBubbleBg: Color,
    val elysiaBubbleBorder: List<Color>,
    val cardBg: Color,
    val cardBorder: Color,
    val iconChipBg: Color,
    val iconChipTint: Color,
    val capsuleBg: Color,
    val capsuleBorder: Color,
    val subtitleColor: Color,
    val watermarkPink: Color,
    val watermarkBlue: Color,
    val avatarRingColors: List<Color>,
    val onlineDot: Color,
    val pillPinkBg: Color,
    val pillPinkFg: Color,
    val pillTealBg: Color,
    val pillTealFg: Color,
    val pillPurpleBg: Color,
    val pillPurpleFg: Color,
)

private val LightElysiaPalette = ElysiaPalette(
    isDark = false,
    backdropGradient = listOf(Color(0xFFFFF9FC), Color(0xFFFDF2F8), Color(0xFFF6EFFA)),
    glowPink = Color(0x40F7B2D2),
    glowBlue = Color(0x45A9D1F5),
    glowPurple = Color(0x38D4B4F5),
    topBarGlass = Color(0xCCFFF9FC),
    topBarBorder = Color(0x24E0729E),
    userBubbleGradient = listOf(Color(0xFFE874A5), Color(0xFFC67CD9)),
    elysiaBubbleBg = Color(0xF2FFFDFF),
    elysiaBubbleBorder = listOf(Color(0xBFF28FBB), Color(0x8CBA9EF2), Color(0xA691D4F2)),
    cardBg = Color(0xE6FFFDFF),
    cardBorder = Color(0x47E494BE),
    iconChipBg = Color(0x26F4A9CA),
    iconChipTint = Color(0xFFD96298),
    capsuleBg = Color(0xF5FFFCFE),
    capsuleBorder = Color(0x57E874A5),
    subtitleColor = Color(0xFF9F5A82),
    watermarkPink = Color(0x21E874A5),
    watermarkBlue = Color(0x2E9BC4F5),
    avatarRingColors = listOf(Color(0xFFF6A2C7), Color(0xFFC99CEB), Color(0xFF90D4F2)),
    onlineDot = Color(0xFF6BE0C8),
    pillPinkBg = Color(0x29E874A5),
    pillPinkFg = Color(0xFFB04478),
    pillTealBg = Color(0x387FD6D2),
    pillTealFg = Color(0xFF2A7A76),
    pillPurpleBg = Color(0x29B97CE6),
    pillPurpleFg = Color(0xFF7544A8),
)

private val DarkElysiaPalette = ElysiaPalette(
    isDark = true,
    backdropGradient = listOf(Color(0xFF141022), Color(0xFF1C142E), Color(0xFF19152B)),
    glowPink = Color(0x2EE874A5),
    glowBlue = Color(0x2872B3EB),
    glowPurple = Color(0x429B76E8),
    topBarGlass = Color(0xCC181127),
    topBarBorder = Color(0x24D6A2E8),
    userBubbleGradient = listOf(Color(0xFF9B4374), Color(0xFF6F4596)),
    elysiaBubbleBg = Color(0xF0261B38),
    elysiaBubbleBorder = listOf(Color(0x73F4A5CC), Color(0x61A484EB), Color(0x527ECCEB)),
    cardBg = Color(0xEB251A36),
    cardBorder = Color(0x4DF4A5CC),
    iconChipBg = Color(0x1FF4A5CC),
    iconChipTint = Color(0xFFF4A5CC),
    capsuleBg = Color(0xF0271C3A),
    capsuleBorder = Color(0x47E09BD4),
    subtitleColor = Color(0xFFD6A8CB),
    watermarkPink = Color(0x24F4A5CC),
    watermarkBlue = Color(0x1F9BC4F5),
    avatarRingColors = listOf(Color(0xFFF6A2C7), Color(0xFFC99CEB), Color(0xFF90D4F2)),
    onlineDot = Color(0xFF6BE0C8),
    pillPinkBg = Color(0x33F4A5CC),
    pillPinkFg = Color(0xFFFFCFE4),
    pillTealBg = Color(0x2E7FD6D2),
    pillTealFg = Color(0xFF9DECE8),
    pillPurpleBg = Color(0x33B97CE6),
    pillPurpleFg = Color(0xFFE0C2FA),
)

val LocalElysiaPalette = staticCompositionLocalOf { LightElysiaPalette }

private val LightScheme = lightColorScheme(
    primary = PinkPrimary,
    onPrimary = Color.White,
    primaryContainer = PinkContainer,
    onPrimaryContainer = PinkDeep,
    secondary = IrisPurple,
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
    onSurfaceVariant = Color(0xFF7D5A76),
    outline = PlumOutline,
    error = Color(0xFFB3261E),
)

private val DarkScheme = darkColorScheme(
    primary = PinkSoft,
    onPrimary = Color(0xFF3A1224),
    primaryContainer = Color(0xFF5A2A40),
    onPrimaryContainer = Color(0xFFFFD9E6),
    secondary = Color(0xFFC99CEB),
    onSecondary = Color(0xFF28123D),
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
    val palette = if (darkTheme) DarkElysiaPalette else LightElysiaPalette
    CompositionLocalProvider(LocalElysiaPalette provides palette) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkScheme else LightScheme,
            content = content,
        )
    }
}
