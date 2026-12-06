package com.example.hotspotchess.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.hotspotchess.core.Pgn
import com.example.hotspotchess.data.AppSettings
import com.example.hotspotchess.data.GameHistoryStore
import com.example.hotspotchess.data.SavedGame
import com.example.hotspotchess.data.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** App-wide state holder for user settings and persisted game history. */
class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val _settings = MutableStateFlow(SettingsStore.load(app))
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _history = MutableStateFlow(GameHistoryStore.load(app))
    val history: StateFlow<List<SavedGame>> = _history.asStateFlow()

    fun updateSettings(next: AppSettings) {
        _settings.value = next
        SettingsStore.save(getApplication(), next)
    }

    fun refreshHistory() {
        _history.value = GameHistoryStore.load(getApplication())
    }

    fun deleteGame(id: Long) {
        GameHistoryStore.delete(getApplication(), id)
        refreshHistory()
    }

    fun clearHistory() {
        GameHistoryStore.clear(getApplication())
        refreshHistory()
    }

    /** Parses [rawPgn], saves it to history if valid, and returns the saved entry. */
    fun importPgn(rawPgn: String): SavedGame? {
        val parsed = Pgn.parse(rawPgn) ?: return null
        if (parsed.uciMoves.isEmpty()) return null
        val now = System.currentTimeMillis()
        val existingMaxId = _history.value.maxOfOrNull { it.id } ?: 0L
        val saved = SavedGame(
            id = maxOf(now, existingMaxId + 1L),
            timestamp = now,
            opponent = "${parsed.white} vs ${parsed.black}",
            youWhite = true,
            result = parsed.resultText,
            uciMoves = parsed.uciMoves,
            sanMoves = parsed.sanMoves,
            baseTimeMs = 5 * 60 * 1000L
        )
        GameHistoryStore.save(getApplication(), saved)
        refreshHistory()
        return saved
    }
}
