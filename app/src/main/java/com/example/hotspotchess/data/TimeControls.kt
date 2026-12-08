package com.example.hotspotchess.data

/** Time controls offered when starting a friend or Stockfish game. */
object TimeControls {
    val LABELS = listOf("1m", "3m", "5m", "10m", "15m", "30m")
    val MINUTES = listOf(1, 3, 5, 10, 15, 30)
    const val DEFAULT_MINUTES = 5
    const val UNLIMITED_MS = 0L

    fun indexOf(minutes: Int): Int =
        MINUTES.indexOf(minutes).takeIf { it >= 0 } ?: MINUTES.indexOf(DEFAULT_MINUTES)

    fun minutesAt(index: Int): Int =
        MINUTES.getOrNull(index) ?: DEFAULT_MINUTES

    fun millisecondsAt(index: Int): Long =
        minutesAt(index) * 60_000L
}
