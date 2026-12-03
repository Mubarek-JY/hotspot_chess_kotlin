package com.example.hotspotchess.data

import android.content.Context

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System default")
}

enum class BoardPalette(val label: String, val darkSquare: Int, val lightSquare: Int) {
    SLATE("Slate Dark", 0xFF2C2C2C.toInt(), 0xFF4A4A4A.toInt()),
    WOOD("Classic Wood", 0xFFB58863.toInt(), 0xFFF0D9B5.toInt()),
    GREEN("Tournament Green", 0xFF769656.toInt(), 0xFFEEEED2.toInt()),
    BLUE("Ocean Blue", 0xFF4B7399.toInt(), 0xFFEAE9D2.toInt())
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val boardPalette: BoardPalette = BoardPalette.SLATE,
    val showCoordinates: Boolean = true,
    val animateMoves: Boolean = true,
    val showLegalDots: Boolean = true
)

/** Stores user theme and gameplay preferences locally in SharedPreferences. */
object SettingsStore {
    private const val PREFS = "passed_pawn_settings"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_BOARD = "board_palette"
    private const val KEY_COORDS = "show_coords"
    private const val KEY_ANIMATE = "animate_moves"
    private const val KEY_DOTS = "show_dots"

    fun load(ctx: Context): AppSettings {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val theme = ThemeMode.values().firstOrNull { it.name == p.getString(KEY_THEME, null) } ?: ThemeMode.DARK
        val palette = BoardPalette.values().firstOrNull { it.name == p.getString(KEY_BOARD, null) } ?: BoardPalette.SLATE
        return AppSettings(
            themeMode = theme,
            boardPalette = palette,
            showCoordinates = p.getBoolean(KEY_COORDS, true),
            animateMoves = p.getBoolean(KEY_ANIMATE, true),
            showLegalDots = p.getBoolean(KEY_DOTS, true)
        )
    }

    fun save(ctx: Context, settings: AppSettings) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_THEME, settings.themeMode.name)
            .putString(KEY_BOARD, settings.boardPalette.name)
            .putBoolean(KEY_COORDS, settings.showCoordinates)
            .putBoolean(KEY_ANIMATE, settings.animateMoves)
            .putBoolean(KEY_DOTS, settings.showLegalDots)
            .apply()
    }
}
