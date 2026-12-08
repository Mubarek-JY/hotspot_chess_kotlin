package com.example.hotspotchess.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Monochrome design tokens. The app is intentionally built from white, gray and near-black.
 * Colour only appears as a rare, semantic exception (move quality badges).
 */
@Immutable
data class MonoPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val hairline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    /** Filled primary action (near-black in light mode, near-white in dark mode). */
    val accent: Color,
    val onAccent: Color
)

val LightMonoPalette = MonoPalette(
    isDark = false,
    background = Color(0xFFF7F7F7),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFF0F0F0),
    hairline = Color(0xFFE2E2E2),
    textPrimary = Color(0xFF0A0A0A),
    textSecondary = Color(0xFF5C5C5C),
    textMuted = Color(0xFF8A8A8A),
    accent = Color(0xFF0A0A0A),
    onAccent = Color(0xFFFFFFFF)
)

val DarkMonoPalette = MonoPalette(
    isDark = true,
    background = Color(0xFF0A0A0A),
    surface = Color(0xFF121212),
    surfaceAlt = Color(0xFF1A1A1A),
    hairline = Color(0xFF2A2A2A),
    textPrimary = Color(0xFFF5F5F5),
    textSecondary = Color(0xFFB0B0B0),
    textMuted = Color(0xFF7A7A7A),
    accent = Color(0xFFF5F5F5),
    onAccent = Color(0xFF0A0A0A)
)

// Rare semantic colour exceptions for move quality.
val InaccuracyAmber = Color(0xFFE0A400)
val MistakeOrange = Color(0xFFE06C00)
val BlunderRed = Color(0xFFD32F2F)

/** Monochrome board colours; dark mode preserves light-mode contrast so both piece sets stay crisp. */
@Immutable
data class BoardPalette(
    val lightSquare: Color,
    val darkSquare: Color,
    val lastMoveLightSquare: Color,
    val lastMoveDarkSquare: Color,
    val lastMoveBracketColor: Color,
    val markColor: Color,
    val coordinateColor: Color,
    val arrowHaloColor: Color,
    val arrowFillColor: Color
)

val LightBoardPalette = BoardPalette(
    lightSquare = Color(0xFFE9E9E9),
    darkSquare = Color(0xFFBDBDBD),
    lastMoveLightSquare = Color(0xFFFAFAFA),
    lastMoveDarkSquare = Color(0xFF969696),
    lastMoveBracketColor = Color(0xFF141414),
    markColor = Color.Black,
    coordinateColor = Color(0xFF666666),
    arrowHaloColor = Color.White.copy(alpha = 0.7f),
    arrowFillColor = Color(0xCC2E2E2E)
)

val DarkBoardPalette = BoardPalette(
    lightSquare = Color(0xFFDEDEDE),
    darkSquare = Color(0xFFB2B2B2),
    lastMoveLightSquare = Color(0xFFF5F5F5),
    lastMoveDarkSquare = Color(0xFF8C8C8C),
    lastMoveBracketColor = Color(0xFF141414),
    markColor = Color.Black,
    coordinateColor = Color(0xFF5C5C5C),
    arrowHaloColor = Color.White.copy(alpha = 0.7f),
    arrowFillColor = Color(0xCC2E2E2E)
)

fun boardPalette(isDark: Boolean): BoardPalette =
    if (isDark) DarkBoardPalette else LightBoardPalette

val LocalMonoPalette = staticCompositionLocalOf { LightMonoPalette }
