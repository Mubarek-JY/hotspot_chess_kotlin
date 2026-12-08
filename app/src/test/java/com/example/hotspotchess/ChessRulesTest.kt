package com.example.hotspotchess

import com.example.hotspotchess.core.Game
import com.example.hotspotchess.core.Move
import com.example.hotspotchess.core.PAWN
import com.example.hotspotchess.core.Pos
import com.example.hotspotchess.core.QUEEN
import com.example.hotspotchess.core.ROOK
import com.example.hotspotchess.core.applyPremoveBoard
import com.example.hotspotchess.core.capturedFromBoard
import com.example.hotspotchess.core.materialValue
import com.example.hotspotchess.core.premoveTargets
import com.example.hotspotchess.core.sqIndex
import org.junit.Assert.assertArrayEquals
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

    @Test
    fun premovePreviewBoardMovesPieceAndCastlingRook() {
        val start = Pos.start().b
        val afterPawn = applyPremoveBoard(start, Move(sqIndex("e2"), sqIndex("e4")), forWhite = true)
        assertEquals(0, afterPawn[sqIndex("e2")])
        assertEquals(PAWN, afterPawn[sqIndex("e4")])

        val castleBoard = Pos.start().b.copyOf()
        castleBoard[sqIndex("f1")] = 0
        castleBoard[sqIndex("g1")] = 0
        val afterCastle = applyPremoveBoard(castleBoard, Move(sqIndex("e1"), sqIndex("g1")), forWhite = true)
        assertEquals(0, afterCastle[sqIndex("h1")])
        assertEquals(ROOK, afterCastle[sqIndex("f1")])
    }

    @Test
    fun undoRestoresPreviousPositionAndMoveInfo() {
        val game = Game()
        for (uci in listOf("e2e4", "e7e5", "g1f3")) {
            assertTrue(game.playText(uci))
        }
        assertEquals("Nf3", game.lastSan)
        assertEquals(Move(sqIndex("g1"), sqIndex("f3")), game.last)

        assertTrue(game.canUndo())
        assertTrue(game.undo())
        assertEquals(Move(sqIndex("e7"), sqIndex("e5")), game.last)
        assertEquals("e5", game.lastSan)
        assertTrue("After Black's reply it is White to move", game.pos.white)

        assertTrue(game.undo())
        assertEquals("e4", game.lastSan)
        assertFalse(game.pos.white)

        assertTrue(game.undo())
        assertFalse("Undo stack should be empty at the start", game.undo())
        assertNull(game.last)
        assertNull(game.lastSan)
        assertArrayEquals(Pos.start().b, game.pos.b)
        assertTrue(game.pos.white)
    }

    @Test
    fun undoAfterCheckmateClearsResult() {
        val game = Game()
        val ucis = listOf("e2e4", "e7e5", "d1h5", "b8c6", "f1c4", "g8f6", "h5f7")
        for (uci in ucis) {
            assertTrue(game.playText(uci))
        }
        assertEquals("Checkmate - White wins", game.result)

        assertTrue(game.undo())
        assertNull(game.result)
        assertEquals(Move(sqIndex("g8"), sqIndex("f6")), game.last)

        assertTrue(game.playText("h5f7"))
        assertEquals("Checkmate - White wins", game.result)
    }

    @Test
    fun capturedPiecesAndMaterialValueMatchMissingMaterial() {
        val game = Game()
        for (uci in listOf("e2e4", "d7d5", "e4d5", "d8d5")) {
            assertTrue(game.playText(uci))
        }
        val missingWhite = capturedFromBoard(game.pos.b, whitePieces = true)
        val missingBlack = capturedFromBoard(game.pos.b, whitePieces = false)
        assertEquals(listOf(PAWN), missingWhite)
        assertEquals(listOf(PAWN), missingBlack)
        assertEquals(1, materialValue(missingWhite))
        assertEquals(1, materialValue(missingBlack))
    }
}
