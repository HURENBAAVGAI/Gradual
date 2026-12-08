package com.gradual.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF7C98E0),
    primaryContainer = Color(0xFF4C6BC8),
    secondary = Color(0xFFB0C4F0),
    secondaryContainer = Color(0xFF3D5ABF),
    tertiary = Color(0xFF90CAF9),
    tertiaryContainer = Color(0xFF006DB3),
    background = Color(0xFF121212),
    surface = Color(0xFF1E1E1E),
    surfaceVariant = Color(0xFF2C2C2C),
    error = Color(0xFFCF6679),
    onPrimary = Color(0xFF000000),
    onPrimaryContainer = Color(0xFFFFFFFF),
    onSecondary = Color(0xFF000000),
    onSecondaryContainer = Color(0xFFFFFFFF),
    onTertiary = Color(0xFF000000),
    onTertiaryContainer = Color(0xFFFFFFFF),
    onBackground = Color(0xFFFFFFFF),
    onSurface = Color(0xFFFFFFFF),
    onSurfaceVariant = Color(0xFFB0B0B0),
    onError = Color(0xFF000000),
    onErrorContainer = Color(0xFFFFFFFF),
    outline = Color(0xFF707070),
    outlineVariant = Color(0xFF404040),
    shadow = Color(0xFF000000),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFFE0E0E0),
    inverseOnSurface = Color(0xFF121212),
    inversePrimary = Color(0xFF3D5ABF)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF3D5ABF),
    primaryContainer = Color(0xFFD0DAFD),
    secondary = Color(0xFF5C6BC0),
    secondaryContainer = Color(0xFFE0E4FF),
    tertiary = Color(0xFF006DB3),
    tertiaryContainer = Color(0xFFD7E4F0),
    background = Color(0xFFF8F9FF),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE0E4FF),
    error = Color(0xFFB3261E),
    onPrimary = Color(0xFFFFFFFF),
    onPrimaryContainer = Color(0xFF001D4A),
    onSecondary = Color(0xFFFFFFFF),
    onSecondaryContainer = Color(0xFF1A215B),
    onTertiary = Color(0xFFFFFFFF),
    onTertiaryContainer = Color(0xFF00203A),
    onBackground = Color(0xFF1A1C1E),
    onSurface = Color(0xFF1A1C1E),
    onSurfaceVariant = Color(0xFF44474D),
    onError = Color(0xFFFFFFFF),
    onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF707070),
    outlineVariant = Color(0xFFC0C4CC),
    shadow = Color(0xFF000000),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFF2C2C2C),
    inverseOnSurface = Color(0xFFF8F9FF),
    inversePrimary = Color(0xFFB0C4F0)
)

@Composable
fun GradualTheme(
    darkTheme: Boolean = androidx.compose.ui.platform.isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = androidx.compose.material3.Typography(),
        content = content
    )
}