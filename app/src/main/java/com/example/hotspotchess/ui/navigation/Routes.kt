package com.example.hotspotchess.ui.navigation

/** Top-level destinations (shown in the bottom bar) and deeper routes. */
object Routes {
    const val PLAY = "play"
    const val HISTORY = "history"
    const val SETTINGS = "settings"

    const val FRIEND = "friend"
    const val LOBBY = "lobby"
    const val HELP = "help"
    const val ENGINE_SETUP = "engine_setup"
    const val GAME = "game"
    const val ANALYSIS = "analysis/{gameId}"

    val TABS = listOf(PLAY, HISTORY, SETTINGS)

    fun isTab(route: String?): Boolean = route in TABS
}
