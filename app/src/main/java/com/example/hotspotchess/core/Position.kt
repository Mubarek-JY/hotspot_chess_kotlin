package com.example.hotspotchess.core

import kotlin.math.abs

private const val OFF = 99 // sentinel returned for off-board lookups

/** Immutable chess position. Square index = rank * 8 + file (a1 = 0, h8 = 63). */
class Pos(
    val b: IntArray,
    val white: Boolean,
    val castle: Int, // bits: 1 = white O-O, 2 = white O-O-O, 4 = black O-O, 8 = black O-O-O
    val ep: Int,     // en-passant target square or -1
    val half: Int    // half-move clock for the 50-move rule
) {
    companion object {
        fun start(): Pos {
            val b = IntArray(64)
            val back = intArrayOf(ROOK, KNIGHT, BISHOP, QUEEN, KING, BISHOP, KNIGHT, ROOK)
            for (f in 0..7) {
                b[f] = back[f]
                b[8 + f] = PAWN
                b[48 + f] = -PAWN
                b[56 + f] = -back[f]
            }
            return Pos(b, true, 15, -1, 0)
        }
    }

    private fun at(f: Int, r: Int): Int = if (f in 0..7 && r in 0..7) b[r * 8 + f] else OFF

    fun key(): String = b.joinToString(",") + "|" + white + "|" + castle + "|" + ep

    fun kingSq(isWhite: Boolean): Int = b.indexOf(if (isWhite) KING else -KING)

    fun inCheck(): Boolean = attacked(kingSq(white), !white)

    /** Is [sq] attacked by a piece of the given colour? */
    fun attacked(sq: Int, byWhite: Boolean): Boolean {
        val f = sq % 8
        val r = sq / 8
        val s = if (byWhite) 1 else -1
        // A white pawn attacks upward, so it sits one rank below the target.
        if (at(f - 1, r - s) == PAWN * s || at(f + 1, r - s) == PAWN * s) return true
        for ((df, dr) in KNIGHT_STEPS) if (at(f + df, r + dr) == KNIGHT * s) return true
        for ((df, dr) in KING_STEPS) if (at(f + df, r + dr) == KING * s) return true
        if (attackedByRay(f, r, DIAG_DIRS, BISHOP * s, QUEEN * s)) return true
        if (attackedByRay(f, r, ORTH_DIRS, ROOK * s, QUEEN * s)) return true
        return false
    }

    private fun attackedByRay(f: Int, r: Int, dirs: List<Pair<Int, Int>>, pieceA: Int, pieceB: Int): Boolean {
        for ((df, dr) in dirs) {
            var x = f + df
            var y = r + dr
            while (true) {
                val p = at(x, y)
                if (p == 0) { x += df; y += dr; continue }
                if (p == pieceA || p == pieceB) return true
                break
            }
        }
        return false
    }

    private fun addPawn(out: MutableList<Move>, from: Int, x: Int, y: Int, promoRank: Int) {
        val to = y * 8 + x
        if (y == promoRank) {
            for (p in intArrayOf(QUEEN, ROOK, BISHOP, KNIGHT)) out.add(Move(from, to, p))
        } else {
            out.add(Move(from, to))
        }
    }

    private fun step(out: MutableList<Move>, from: Int, x: Int, y: Int, s: Int) {
        val t = at(x, y)
        if (t == OFF) return
        if (t == 0 || t * s < 0) out.add(Move(from, y * 8 + x))
    }

    private fun slide(out: MutableList<Move>, from: Int, dirs: List<Pair<Int, Int>>, s: Int) {
        val f = from % 8
        val r = from / 8
        for ((df, dr) in dirs) {
            var x = f + df
            var y = r + dr
            while (true) {
                val t = at(x, y)
                if (t == OFF) break
                if (t == 0) {
                    out.add(Move(from, y * 8 + x))
                } else {
                    if (t * s < 0) out.add(Move(from, y * 8 + x))
                    break
                }
                x += df
                y += dr
            }
        }
    }

    private fun pseudo(): List<Move> {
        val out = ArrayList<Move>()
        val s = if (white) 1 else -1
        for (i in 0..63) {
            val p = b[i] * s
            if (p <= 0) continue
            val f = i % 8
            val r = i / 8
            when (p) {
                PAWN -> {
                    val promoRank = if (white) 7 else 0
                    val startRank = if (white) 1 else 6
                    val r1 = r + s
                    if (r1 in 0..7) {
                        if (at(f, r1) == 0) {
                            addPawn(out, i, f, r1, promoRank)
                            if (r == startRank && at(f, r + 2 * s) == 0) out.add(Move(i, (r + 2 * s) * 8 + f))
                        }
                        for (df in intArrayOf(-1, 1)) {
                            val x = f + df
                            if (x !in 0..7) continue
                            val t = at(x, r1)
                            if (t * s < 0 || r1 * 8 + x == ep) addPawn(out, i, x, r1, promoRank)
                        }
                    }
                }
                KNIGHT -> for ((df, dr) in KNIGHT_STEPS) step(out, i, f + df, r + dr, s)
                BISHOP -> slide(out, i, DIAG_DIRS, s)
                ROOK -> slide(out, i, ORTH_DIRS, s)
                QUEEN -> { slide(out, i, DIAG_DIRS, s); slide(out, i, ORTH_DIRS, s) }
                KING -> {
                    for ((df, dr) in KING_STEPS) step(out, i, f + df, r + dr, s)
                    val base = if (white) 0 else 56
                    if (i == base + 4) {
                        val kBit = if (white) 1 else 4
                        val qBit = if (white) 2 else 8
                        if ((castle and kBit) != 0 && b[base + 5] == 0 && b[base + 6] == 0 &&
                            b[base + 7] == ROOK * s &&
                            !attacked(base + 4, !white) && !attacked(base + 5, !white) && !attacked(base + 6, !white)
                        ) out.add(Move(i, base + 6))
                        if ((castle and qBit) != 0 && b[base + 1] == 0 && b[base + 2] == 0 && b[base + 3] == 0 &&
                            b[base] == ROOK * s &&
                            !attacked(base + 4, !white) && !attacked(base + 3, !white) && !attacked(base + 2, !white)
                        ) out.add(Move(i, base + 2))
                    }
                }
            }
        }
        return out
    }

    fun apply(m: Move): Pos {
        val nb = b.copyOf()
        val p = nb[m.from]
        val s = if (white) 1 else -1
        var capture = nb[m.to] != 0
        nb[m.to] = p
        nb[m.from] = 0
        if (abs(p) == PAWN) {
            if (m.to == ep) { nb[m.to - 8 * s] = 0; capture = true }
            if (m.promo != 0) nb[m.to] = m.promo * s
        }
        if (abs(p) == KING && abs(m.to - m.from) == 2) {
            if (m.to > m.from) { nb[m.to - 1] = nb[m.to + 1]; nb[m.to + 1] = 0 }
            else { nb[m.to + 1] = nb[m.to - 2]; nb[m.to - 2] = 0 }
        }
        var c = castle
        for (sq in intArrayOf(m.from, m.to)) {
            c = c and when (sq) {
                4 -> 3.inv()
                0 -> 2.inv()
                7 -> 1.inv()
                60 -> 12.inv()
                56 -> 8.inv()
                63 -> 4.inv()
                else -> -1
            }
        }
        val nep = if (abs(p) == PAWN && abs(m.to - m.from) == 16) (m.from + m.to) / 2 else -1
        val nh = if (abs(p) == PAWN || capture) 0 else half + 1
        return Pos(nb, !white, c, nep, nh)
    }

    fun legal(): List<Move> = pseudo().filter {
        val n = apply(it)
        !n.attacked(n.kingSq(white), !white)
    }

    fun insufficient(): Boolean {
        val rest = b.filter { it != 0 && abs(it) != KING }
        return rest.isEmpty() || (rest.size == 1 && (abs(rest[0]) == KNIGHT || abs(rest[0]) == BISHOP))
    }

    /** Standard Algebraic Notation for legal move [m] played from this position. */
    fun san(m: Move): String {
        val piece = abs(b[m.from])
        val base = if (piece == KING && abs(m.to - m.from) == 2) {
            if (m.to > m.from) "O-O" else "O-O-O"
        } else {
            val isCapture = b[m.to] != 0 || (piece == PAWN && m.to == ep)
            val dest = sqName(m.to)
            if (piece == PAWN) {
                val prefix = if (isCapture) "${'a' + m.from % 8}x" else ""
                val promo = if (m.promo != 0) "=${pieceLetter(m.promo)}" else ""
                "$prefix$dest$promo"
            } else {
                val others = legal().filter {
                    it.from != m.from && it.to == m.to && abs(b[it.from]) == piece
                }
                val disambig = when {
                    others.isEmpty() -> ""
                    others.none { it.from % 8 == m.from % 8 } -> "${'a' + m.from % 8}"
                    others.none { it.from / 8 == m.from / 8 } -> "${m.from / 8 + 1}"
                    else -> sqName(m.from)
                }
                val cap = if (isCapture) "x" else ""
                "${pieceLetter(piece)}$disambig$cap$dest"
            }
        }
        val next = apply(m)
        val suffix = when {
            next.inCheck() && next.legal().isEmpty() -> "#"
            next.inCheck() -> "+"
            else -> ""
        }
        return "$base$suffix"
    }

    /** Parse a UCI string like "e2e4" or "e7e8q" into a legal [Move] in this position. */
    fun uciToMove(s: String): Move? {
        if (s.length !in 4..5 || s[0] !in 'a'..'h' || s[1] !in '1'..'8' ||
            s[2] !in 'a'..'h' || s[3] !in '1'..'8') return null
        val promo = if (s.length == 5) when (s[4].lowercaseChar()) {
            'n' -> KNIGHT
            'b' -> BISHOP
            'r' -> ROOK
            'q' -> QUEEN
            else -> return null
        } else 0
        val from = sqIndex(s, 0)
        val to = sqIndex(s, 2)
        return legal().firstOrNull { it.from == from && it.to == to && it.promo == promo }
    }

    /** Convert a UCI principal variation line starting from this position into SAN text. */
    fun pvSan(uciMoves: List<String>, maxMoves: Int = 6): String {
        var cur = this
        val out = ArrayList<String>(maxMoves)
        for (uci in uciMoves) {
            if (out.size >= maxMoves) break
            val m = cur.uciToMove(uci) ?: break
            out.add(cur.san(m))
            cur = cur.apply(m)
        }
        return out.joinToString(" ")
    }

    /** Standard FEN string for this position. */
    fun fen(fullMoveNumber: Int = 1): String {
        val placement = (7 downTo 0).joinToString("/") { rank ->
            val row = StringBuilder()
            var empty = 0
            for (file in 0..7) {
                val piece = b[rank * 8 + file]
                if (piece == 0) empty++ else {
                    if (empty > 0) { row.append(empty); empty = 0 }
                    val c = when (abs(piece)) {
                        PAWN -> 'p'; KNIGHT -> 'n'; BISHOP -> 'b'; ROOK -> 'r'; QUEEN -> 'q'; else -> 'k'
                    }
                    row.append(if (piece > 0) c.uppercaseChar() else c)
                }
            }
            if (empty > 0) row.append(empty)
            row.toString()
        }
        val castleStr = buildString {
            if ((castle and 1) != 0) append('K')
            if ((castle and 2) != 0) append('Q')
            if ((castle and 4) != 0) append('k')
            if ((castle and 8) != 0) append('q')
        }.ifEmpty { "-" }
        val epStr = if (ep < 0) "-" else sqName(ep)
        return "$placement ${if (white) "w" else "b"} $castleStr $epStr $half ${fullMoveNumber.coerceAtLeast(1)}"
    }
}
