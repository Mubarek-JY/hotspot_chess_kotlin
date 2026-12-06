package com.example.hotspotchess.ui

import com.example.hotspotchess.data.SavedGame
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatClockMs(ms: Long): String {
    val totalSeconds = (ms + 999) / 1000
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

fun formatDate(ts: Long): String =
    if (ts <= 0L) "" else SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(ts))

/** Short, human-readable outcome for a saved game from the local player's perspective. */
fun SavedGame.outcomeLabel(): String = when {
    "White wins" in result -> if (youWhite) "Win" else "Loss"
    "Black wins" in result -> if (youWhite) "Loss" else "Win"
    result.contains("Draw", ignoreCase = true) -> "Draw"
    result.contains("Connection lost", ignoreCase = true) -> "Disconnected"
    result.contains("Engine", ignoreCase = true) -> "Aborted"
    else -> result
}
