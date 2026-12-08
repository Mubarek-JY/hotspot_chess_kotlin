package com.example.hotspotchess.game

import com.example.hotspotchess.core.Game
import com.example.hotspotchess.core.Move
import com.example.hotspotchess.core.Pos
import com.example.hotspotchess.data.SavedGame

data class ChatMessage(
    val fromMe: Boolean,
    val text: String,
    val timestampMs: Long
)

/** Holds active match state, move/position snapshots, clocks, premoves, and chat history. */
class GameSession(
    val againstStockfish: Boolean,
    val iAmWhite: Boolean,
    val baseTimeMs: Long,
    val engineSkill: Int = 10,
    val hostRole: Boolean? = null,
    val peerIp: String = ""
) {
    val game = Game()
    val moveHistory = ArrayList<String>()
    val positionHistory = ArrayList<Pos>()
    val moveSnapshots = ArrayList<Move?>()
    val pendingPremoves = ArrayList<Move>()
    val chatMessages = ArrayList<ChatMessage>()

    var viewedPly = 0
    var over = false
    var clockWhiteMs = baseTimeMs
    var clockBlackMs = baseTimeMs
    var clockAnchor = 0L
    var myDrawOfferPending = false
    var opponentDrawOfferPending = false
    var unreadChatCount = 0
    var gameSaved = false
    var lastSavedGame: SavedGame? = null
    var lastEngineWhiteCp: Int? = null

    init {
        positionHistory.add(game.pos)
        moveSnapshots.add(null)
    }

    val isUnlimited: Boolean get() = baseTimeMs <= 0L
    val engineWhite: Boolean get() = !iAmWhite

    fun myTurn(): Boolean = !over && game.pos.white == iAmWhite

    /** Adds [extraMs] to the given player's clock on timed games. */
    fun addTime(forWhite: Boolean, extraMs: Long) {
        if (isUnlimited || extraMs <= 0L) return
        if (forWhite) clockWhiteMs += extraMs else clockBlackMs += extraMs
    }

    fun recordMove(move: Move) {
        moveHistory.add(game.lastSan ?: move.uci())
        positionHistory.add(game.pos)
        moveSnapshots.add(move)
        viewedPly = positionHistory.lastIndex
    }

    /** Undo up to [count] plies. Returns true if at least one ply was removed. */
    fun undoPlies(count: Int): Boolean {
        var undone = 0
        while (undone < count && moveHistory.isNotEmpty() && game.undo()) {
            moveHistory.removeAt(moveHistory.lastIndex)
            positionHistory.removeAt(positionHistory.lastIndex)
            moveSnapshots.removeAt(moveSnapshots.lastIndex)
            undone++
        }
        if (undone == 0) return false
        pendingPremoves.clear()
        viewedPly = positionHistory.lastIndex
        lastEngineWhiteCp = null
        return true
    }

    fun stockfishLevelName(): String = when (engineSkill) {
        3 -> "Easy"
        8 -> "Medium"
        14 -> "Hard"
        20 -> "Full"
        else -> "Lv $engineSkill"
    }

    fun toSavedGame(resultMessage: String): SavedGame {
        val ucis = moveSnapshots.drop(1).mapNotNull { it?.uci() }
        val opponent = if (againstStockfish) "Stockfish (${stockfishLevelName()})" else "Friend"
        return SavedGame(
            id = System.currentTimeMillis(),
            timestamp = System.currentTimeMillis(),
            opponent = opponent,
            youWhite = iAmWhite,
            result = resultMessage,
            uciMoves = ucis,
            sanMoves = moveHistory.toList(),
            baseTimeMs = baseTimeMs
        )
    }

    fun replayMoves(ucis: List<String>) {
        for (uci in ucis) {
            val move = game.pos.uciToMove(uci) ?: break
            game.play(move)
            recordMove(move)
        }
    }
}
