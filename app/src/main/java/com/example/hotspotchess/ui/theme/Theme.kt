package com.example.hotspotchess.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.example.hotspotchess.data.AppSettings
import com.example.hotspotchess.data.ThemeMode

private val LightColors = lightColorScheme(
    primary = LightMonoPalette.accent,
    onPrimary = LightMonoPalette.onAccent,
    background = LightMonoPalette.background,
    onBackground = LightMonoPalette.textPrimary,
    surface = LightMonoPalette.surface,
    onSurface = LightMonoPalette.textPrimary,
    surfaceVariant = LightMonoPalette.surfaceAlt,
    onSurfaceVariant = LightMonoPalette.textSecondary,
    outline = LightMonoPalette.hairline,
    outlineVariant = LightMonoPalette.hairline,
    error = BlunderRed
)

private val DarkColors = darkColorScheme(
    primary = DarkMonoPalette.accent,
    onPrimary = DarkMonoPalette.onAccent,
    background = DarkMonoPalette.background,
    onBackground = DarkMonoPalette.textPrimary,
    surface = DarkMonoPalette.surface,
    onSurface = DarkMonoPalette.textPrimary,
    surfaceVariant = DarkMonoPalette.surfaceAlt,
    onSurfaceVariant = DarkMonoPalette.textSecondary,
    outline = DarkMonoPalette.hairline,
    outlineVariant = DarkMonoPalette.hairline,
    error = BlunderRed
)

@Composable
fun isAppDark(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
}

@Composable
fun PassedPawnTheme(
    settings: AppSettings,
    content: @Composable () -> Unit
) {
    val dark = isAppDark(settings.themeMode)
    val mono = if (dark) DarkMonoPalette else LightMonoPalette
    val colors = if (dark) DarkColors else LightColors
    CompositionLocalProvider(LocalMonoPalette provides mono) {
        MaterialTheme(
            colorScheme = colors,
            typography = PassedPawnTypography,
            shapes = PassedPawnShapes,
            content = content
        )
    }
}

/** Convenience accessor: `MonoTheme.colors` inside composables. */
object MonoTheme {
    val colors: MonoPalette
        @Composable get() = LocalMonoPalette.current
}
