package com.example.hotspotchess.data

import android.content.Context

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System default")
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val defaultTimeMinutes: Int = TimeControls.DEFAULT_MINUTES,
    val showCoordinates: Boolean = true,
    val animateMoves: Boolean = true,
    val showLegalDots: Boolean = true
) {
    val defaultTimeIndex: Int get() = TimeControls.indexOf(defaultTimeMinutes)
    val defaultTimeMs: Long get() = TimeControls.millisecondsAt(defaultTimeIndex)
}

/** Stores user theme and gameplay preferences locally in SharedPreferences. */
object SettingsStore {
    private const val PREFS = "passed_pawn_settings"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_DEFAULT_TIME = "default_time_minutes"
    private const val KEY_COORDS = "show_coords"
    private const val KEY_ANIMATE = "animate_moves"
    private const val KEY_DOTS = "show_dots"

    fun load(ctx: Context): AppSettings {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val theme = ThemeMode.values().firstOrNull { it.name == p.getString(KEY_THEME, null) } ?: ThemeMode.LIGHT
        val timeMinutes = p.getInt(KEY_DEFAULT_TIME, TimeControls.DEFAULT_MINUTES)
            .takeIf { it in TimeControls.MINUTES } ?: TimeControls.DEFAULT_MINUTES
        return AppSettings(
            themeMode = theme,
            defaultTimeMinutes = timeMinutes,
            showCoordinates = p.getBoolean(KEY_COORDS, true),
            animateMoves = p.getBoolean(KEY_ANIMATE, true),
            showLegalDots = p.getBoolean(KEY_DOTS, true)
        )
    }

    fun save(ctx: Context, settings: AppSettings) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_THEME, settings.themeMode.name)
            .putInt(KEY_DEFAULT_TIME, settings.defaultTimeMinutes)
            .putBoolean(KEY_COORDS, settings.showCoordinates)
            .putBoolean(KEY_ANIMATE, settings.animateMoves)
            .putBoolean(KEY_DOTS, settings.showLegalDots)
            .apply()
    }
}
