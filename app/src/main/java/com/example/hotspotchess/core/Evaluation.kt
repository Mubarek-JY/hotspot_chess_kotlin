package com.example.hotspotchess.core

import kotlin.math.abs
import kotlin.math.exp

enum class MoveQuality(val badge: String, val label: String, val color: Int) {
    BEST("", "Best", 0xFF81B64C.toInt()),
    GOOD("", "Good", 0xFF96BC4B.toInt()),
    INACCURACY("?!", "Inaccuracy", 0xFFF0C15C.toInt()),
    MISTAKE("?", "Mistake", 0xFFE6912C.toInt()),
    BLUNDER("??", "Blunder", 0xFFCA3431.toInt())
}

data class AnalysisResult(
    val depth: Int,
    val whiteCp: Int?,
    val whiteMate: Int?,
    val terminalWinnerWhite: Boolean?,
    val bestMoveUci: String,
    val pvUci: List<String>
)

object EvalMath {
    /** Returns White's expected score in [0f, 1f] (0.5f = equal). */
    fun whiteWinProb(whiteCp: Int?, whiteMate: Int?, terminalWinnerWhite: Boolean? = null): Float {
        if (terminalWinnerWhite != null) return if (terminalWinnerWhite) 1f else 0f
        if (whiteMate != null) return if (whiteMate > 0) 1f else 0f
        val cp = whiteCp ?: return 0.5f
        return (1.0 / (1.0 + exp(-0.00368 * cp))).toFloat().coerceIn(0f, 1f)
    }

    fun whiteWinProb(res: AnalysisResult): Float =
        whiteWinProb(res.whiteCp, res.whiteMate, res.terminalWinnerWhite)

    fun formatEval(whiteCp: Int?, whiteMate: Int?, terminalWinnerWhite: Boolean? = null): String {
        if (terminalWinnerWhite != null) return if (terminalWinnerWhite) "1-0" else "0-1"
        if (whiteMate != null) return if (whiteMate > 0) "+M$whiteMate" else "-M${abs(whiteMate)}"
        val cp = whiteCp ?: return "0.00"
        val pawns = cp / 100.0
        return if (cp > 0) "+%.2f".format(pawns) else "%.2f".format(pawns)
    }

    fun formatEval(res: AnalysisResult): String =
        formatEval(res.whiteCp, res.whiteMate, res.terminalWinnerWhite)

    fun terminalEval(pos: Pos): AnalysisResult? {
        if (pos.legal().isNotEmpty()) return null
        val winnerWhite = if (pos.inCheck()) !pos.white else null
        return AnalysisResult(
            depth = 0,
            whiteCp = if (winnerWhite == null) 0 else null,
            whiteMate = null,
            terminalWinnerWhite = winnerWhite,
            bestMoveUci = "",
            pvUci = emptyList()
        )
    }

    fun classifyMove(
        prev: AnalysisResult,
        curr: AnalysisResult,
        playedUci: String?,
        whiteMoved: Boolean
    ): MoveQuality {
        if (playedUci != null && playedUci == prev.bestMoveUci) return MoveQuality.BEST
        val beforeP = whiteWinProb(prev)
        val afterP = whiteWinProb(curr)
        val loss = if (whiteMoved) beforeP - afterP else afterP - beforeP
        return when {
            loss <= 0.01f -> MoveQuality.BEST
            loss <= 0.05f -> MoveQuality.GOOD
            loss <= 0.10f -> MoveQuality.INACCURACY
            loss <= 0.20f -> MoveQuality.MISTAKE
            else -> MoveQuality.BLUNDER
        }
    }
}
