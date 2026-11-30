package mw.muisa.pcfix.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight

// Palette from the MUISA logo (greens) + the yellow accent from the design reference
val MuisaGreen = Color(0xFF2E9E4A)
val MuisaDeepGreen = Color(0xFF1B5E32)
val MuisaLime = Color(0xFF8BC34A)
val MuisaYellow = Color(0xFFFFD54F)

private val Light = lightColorScheme(
    primary = MuisaGreen, onPrimary = Color.White,
    primaryContainer = Color(0xFFD7F0DC), onPrimaryContainer = MuisaDeepGreen,
    secondary = MuisaDeepGreen, tertiary = MuisaYellow,
    tertiaryContainer = Color(0xFFFFF0B3), onTertiaryContainer = Color(0xFF5A4500),
    background = Color(0xFFF4FAF5), surface = Color.White,
)
private val Dark = darkColorScheme(
    primary = MuisaLime, onPrimary = Color(0xFF0B2914),
    primaryContainer = MuisaDeepGreen, onPrimaryContainer = Color(0xFFD7F0DC),
    secondary = MuisaGreen, tertiary = MuisaYellow,
    tertiaryContainer = Color(0xFF5A4500), onTertiaryContainer = Color(0xFFFFE9A6),
    background = Color(0xFF0F1A13), surface = Color(0xFF16231B),
)

private val base = Typography()
private val Type = base.copy(
    headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
)

@Composable
fun MuisaTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, content = content)
