package com.example.hotspotchess.core

import kotlin.math.abs

// Piece codes: positive = white, negative = black, 0 = empty.
const val PAWN = 1
const val KNIGHT = 2
const val BISHOP = 3
const val ROOK = 4
const val QUEEN = 5
const val KING = 6

internal val KNIGHT_STEPS = listOf(1 to 2, 2 to 1, 2 to -1, 1 to -2, -1 to -2, -2 to -1, -2 to 1, -1 to 2)
internal val KING_STEPS = listOf(1 to 0, 1 to 1, 0 to 1, -1 to 1, -1 to 0, -1 to -1, 0 to -1, 1 to -1)
internal val DIAG_DIRS = listOf(1 to 1, -1 to 1, -1 to -1, 1 to -1)
internal val ORTH_DIRS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)

fun sqName(i: Int): String = "${'a' + i % 8}${i / 8 + 1}"
fun sqIndex(s: String, o: Int = 0): Int = (s[o] - 'a') + (s[o + 1] - '1') * 8

fun pieceLetter(pieceType: Int): String = when (abs(pieceType)) {
    KNIGHT -> "N"
    BISHOP -> "B"
    ROOK -> "R"
    QUEEN -> "Q"
    KING -> "K"
    else -> ""
}

data class Move(val from: Int, val to: Int, val promo: Int = 0) {
    fun uci(): String = sqName(from) + sqName(to) + when (promo) {
        KNIGHT -> "n"
        BISHOP -> "b"
        ROOK -> "r"
        QUEEN -> "q"
        else -> ""
    }
}
