package com.example.hotspotchess

import com.example.hotspotchess.core.Game
import com.example.hotspotchess.core.Move
import com.example.hotspotchess.core.PAWN
import com.example.hotspotchess.core.Pos
import com.example.hotspotchess.core.QUEEN
import com.example.hotspotchess.core.premoveTargets
import com.example.hotspotchess.core.sqIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessRulesTest {
    @Test
    fun startingPositionHas20LegalMoves() {
        val pos = Pos.start()
        assertEquals(20, pos.legal().size)
        assertFalse(pos.inCheck())
    }

    @Test
    fun scholarsMateProducesCheckmate() {
        val game = Game()
        val ucis = listOf("e2e4", "e7e5", "d1h5", "b8c6", "f1c4", "g8f6", "h5f7")
        for (uci in ucis) {
            assertTrue("Move $uci should be legal", game.playText(uci))
        }
        assertEquals("Scholar's mate should end in White victory", "Checkmate - White wins", game.result)
        assertTrue(game.pos.inCheck())
        assertTrue(game.pos.legal().isEmpty())
    }

    @Test
    fun enPassantCaptureRemovesOpponentPawn() {
        val game = Game()
        for (uci in listOf("e2e4", "a7a6", "e4e5", "d7d5")) {
            assertTrue(game.playText(uci))
        }
        assertTrue(game.playText("e5d6"))
        assertEquals(0, game.pos.b[sqIndex("d5")])
        assertEquals(PAWN, game.pos.b[sqIndex("d6")])
        assertEquals(listOf(PAWN), game.capturedByOpponent(whitePieces = false))
    }

    @Test
    fun castlingMovesKingAndRookAndHandlesSan() {
        val game = Game()
        for (uci in listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1e2", "g8f6")) {
            assertTrue(game.playText(uci))
        }
        assertTrue(game.playText("e1g1"))
        assertEquals("O-O", game.lastSan)
        assertEquals(0, game.pos.b[sqIndex("h1")])
    }

    @Test
    fun premoveTargetsIncludeKingCastlingWhenRookPresent() {
        val pos = Pos.start()
        val targets = premoveTargets(pos.b, sqIndex("e1"), forWhite = true)
        assertTrue(targets.contains(sqIndex("g1")))
        assertTrue(targets.contains(sqIndex("c1")))
    }

    @Test
    fun illegalUciMoveReturnsNull() {
        val game = Game()
        assertFalse(game.playText("e2e5"))
        assertNull(game.result)
        assertEquals(Move(sqIndex("e2"), sqIndex("e4")).uci(), "e2e4")
        assertNotNull(game.find(sqIndex("e2"), sqIndex("e4")))
        assertFalse(game.needsPromotion(sqIndex("e2"), sqIndex("e4")))
        assertEquals("e7e8q", Move(sqIndex("e7"), sqIndex("e8"), QUEEN).uci())
    }
}
