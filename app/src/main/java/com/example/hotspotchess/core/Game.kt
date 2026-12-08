package com.example.hotspotchess.core

import kotlin.math.abs

/** Geometrically valid premove destination squares for the piece at [from] on [board]. */
fun premoveTargets(board: IntArray, from: Int, forWhite: Boolean): List<Int> {
    val p = board[from]
    if (p == 0 || (p > 0) != forWhite) return emptyList()
    val f = from % 8
    val r = from / 8
    val s = if (forWhite) 1 else -1
    val out = ArrayList<Int>()
    fun add(x: Int, y: Int) {
        if (x in 0..7 && y in 0..7) out.add(y * 8 + x)
    }
    fun addRays(dirs: List<Pair<Int, Int>>) {
        for ((df, dr) in dirs) {
            var x = f + df
            var y = r + dr
            while (x in 0..7 && y in 0..7) {
                out.add(y * 8 + x)
                x += df
                y += dr
            }
        }
    }
    when (abs(p)) {
        PAWN -> {
            val startRank = if (forWhite) 1 else 6
            add(f, r + s)
            if (r == startRank) add(f, r + 2 * s)
            add(f - 1, r + s)
            add(f + 1, r + s)
        }
        KNIGHT -> for ((df, dr) in KNIGHT_STEPS) add(f + df, r + dr)
        BISHOP -> addRays(DIAG_DIRS)
        ROOK -> addRays(ORTH_DIRS)
        QUEEN -> { addRays(DIAG_DIRS); addRays(ORTH_DIRS) }
        KING -> {
            for ((df, dr) in KING_STEPS) add(f + df, r + dr)
            val base = if (forWhite) 0 else 56
            if (from == base + 4) {
                if (board[base + 7] == ROOK * s) out.add(base + 6)
                if (board[base] == ROOK * s) out.add(base + 2)
            }
        }
    }
    return out.distinct()
}

/** Apply [m] to a 64-square array for visual premove chaining (no legality checks). */
fun applyPremoveBoard(board: IntArray, m: Move, forWhite: Boolean): IntArray {
    val nb = board.copyOf()
    val p = nb[m.from]
    if (p == 0) return nb
    val s = if (forWhite) 1 else -1
    nb[m.to] = if (abs(p) == PAWN && m.promo != 0) m.promo * s else p
    nb[m.from] = 0
    if (abs(p) == KING && abs(m.to - m.from) == 2) {
        if (m.to > m.from) {
            nb[m.to - 1] = nb[m.to + 1]
            nb[m.to + 1] = 0
        } else {
            nb[m.to + 1] = nb[m.to - 2]
            nb[m.to - 2] = 0
        }
    }
    return nb
}

private data class UndoFrame(
    val pos: Pos,
    val last: Move?,
    val lastSan: String?,
    val result: String?
)

/** A game in progress: current position, history for repetition, result. */
class Game {
    var pos: Pos = Pos.start()
        private set
    var last: Move? = null
        private set
    var lastSan: String? = null
        private set
    var result: String? = null
        private set
    private val seen = HashMap<String, Int>()
    private val undoStack = ArrayDeque<UndoFrame>()

    init { seen[pos.key()] = 1 }

    fun legalMoves(from: Int): List<Move> = pos.legal().filter { it.from == from }

    fun needsPromotion(from: Int, to: Int): Boolean =
        pos.legal().any { it.from == from && it.to == to && it.promo != 0 }

    fun find(from: Int, to: Int, promo: Int = 0): Move? =
        pos.legal().firstOrNull { it.from == from && it.to == to && it.promo == promo }

    fun play(m: Move) {
        undoStack.addLast(UndoFrame(pos, last, lastSan, result))
        lastSan = pos.san(m)
        pos = pos.apply(m)
        last = m
        val k = pos.key()
        val n = (seen[k] ?: 0) + 1
        seen[k] = n
        val moves = pos.legal()
        result = when {
            moves.isEmpty() && pos.inCheck() -> if (pos.white) "Checkmate - Black wins" else "Checkmate - White wins"
            moves.isEmpty() -> "Draw by stalemate"
            n >= 3 -> "Draw by repetition"
            pos.half >= 100 -> "Draw (50-move rule)"
            pos.insufficient() -> "Draw - insufficient material"
            else -> null
        }
    }

    fun canUndo(): Boolean = undoStack.isNotEmpty()

    /** Revert the last move, restoring the position, SAN, last-move marker and result. */
    fun undo(): Boolean {
        val frame = undoStack.removeLastOrNull() ?: return false
        val key = pos.key()
        val count = (seen[key] ?: 1) - 1
        if (count <= 0) seen.remove(key) else seen[key] = count
        pos = frame.pos
        last = frame.last
        lastSan = frame.lastSan
        result = frame.result
        return true
    }

    /** Apply a move received as UCI text like "e2e4" or "e7e8q". */
    fun playText(s: String): Boolean {
        val m = pos.uciToMove(s) ?: return false
        play(m)
        return true
    }

    /** Captured pieces missing from the board for the given side ([whitePieces] = true for captured White pieces). */
    fun capturedByOpponent(whitePieces: Boolean): List<Int> =
        capturedFromBoard(pos.b, whitePieces)
}

/** Piece types missing from [board] for the given side ([whitePieces] = true for White pieces). */
fun capturedFromBoard(board: IntArray, whitePieces: Boolean): List<Int> {
    val sign = if (whitePieces) 1 else -1
    val expected = listOf(QUEEN to 1, ROOK to 2, BISHOP to 2, KNIGHT to 2, PAWN to 8)
    val counts = board.filter { it * sign > 0 }.groupingBy { abs(it) }.eachCount()
    return expected.flatMap { (piece, total) ->
        List((total - (counts[piece] ?: 0)).coerceIn(0, total)) { piece }
    }
}

/** Standard material value sum for a list of captured piece types. */
fun materialValue(pieces: List<Int>): Int {
    var total = 0
    for (pieceType in pieces) {
        total += when (abs(pieceType)) {
            PAWN -> 1
            KNIGHT, BISHOP -> 3
            ROOK -> 5
            QUEEN -> 9
            else -> 0
        }
    }
    return total
}
