package com.example.fitnessgo.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// One emerald/slate palette for both modes: primary for actions, secondary for selection,
// tertiary for logged activity. Dynamic wallpaper colours are intentionally not used.
private val LightColors = lightColorScheme(
    primary = Color(0xFF006C4C), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF8CF8C9), onPrimaryContainer = Color(0xFF002116),
    inversePrimary = Color(0xFF6FDCAC),
    secondary = Color(0xFF4D6357), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCFE9D9), onSecondaryContainer = Color(0xFF0A1F16),
    tertiary = Color(0xFF7D5700), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDEA6), onTertiaryContainer = Color(0xFF281900),
    error = Color(0xFFBA1A1A), onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF6FBF6), onBackground = Color(0xFF181D1A),
    surface = Color(0xFFF6FBF6), onSurface = Color(0xFF181D1A),
    surfaceVariant = Color(0xFFDCE5DD), onSurfaceVariant = Color(0xFF404943),
    surfaceTint = Color(0xFF006C4C), inverseSurface = Color(0xFF2D322F), inverseOnSurface = Color(0xFFEEF2ED),
    outline = Color(0xFF707972), outlineVariant = Color(0xFFC0C9C1), scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFF6FBF6), surfaceDim = Color(0xFFD6DBD6),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF0F5F0),
    surfaceContainer = Color(0xFFEAF0EA), surfaceContainerHigh = Color(0xFFE4EAE4),
    surfaceContainerHighest = Color(0xFFDEE4DE)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF6FDCAC), onPrimary = Color(0xFF003825),
    primaryContainer = Color(0xFF005139), onPrimaryContainer = Color(0xFF8CF8C9),
    inversePrimary = Color(0xFF006C4C),
    secondary = Color(0xFFB3CCBC), onSecondary = Color(0xFF1F3529),
    secondaryContainer = Color(0xFF354B3F), onSecondaryContainer = Color(0xFFCFE9D9),
    tertiary = Color(0xFFF6BD5C), onTertiary = Color(0xFF432C00),
    tertiaryContainer = Color(0xFF5F4100), onTertiaryContainer = Color(0xFFFFDEA6),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF101410), onBackground = Color(0xFFE0E4DF),
    surface = Color(0xFF101410), onSurface = Color(0xFFE0E4DF),
    surfaceVariant = Color(0xFF404943), onSurfaceVariant = Color(0xFFC0C9C1),
    surfaceTint = Color(0xFF6FDCAC), inverseSurface = Color(0xFFE0E4DF), inverseOnSurface = Color(0xFF2D322F),
    outline = Color(0xFF8A938C), outlineVariant = Color(0xFF404943), scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF363B37), surfaceDim = Color(0xFF101410),
    surfaceContainerLowest = Color(0xFF0B0F0C), surfaceContainerLow = Color(0xFF181D1A),
    surfaceContainer = Color(0xFF1C211D), surfaceContainerHigh = Color(0xFF262B27),
    surfaceContainerHighest = Color(0xFF313632)
)

@Composable
fun FitnessGOTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, content = content)
}
