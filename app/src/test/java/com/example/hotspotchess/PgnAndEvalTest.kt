package com.example.hotspotchess

import com.example.hotspotchess.core.AnalysisResult
import com.example.hotspotchess.core.EvalMath
import com.example.hotspotchess.core.Game
import com.example.hotspotchess.core.MoveQuality
import com.example.hotspotchess.core.Pgn
import com.example.hotspotchess.data.SavedGame
import com.example.hotspotchess.ui.formatBaseTimeLabel
import com.example.hotspotchess.ui.formatClockMs
import com.example.hotspotchess.ui.formatExtraTime
import com.example.hotspotchess.ui.formatMatchClock
import com.example.hotspotchess.ui.outcomeLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PgnAndEvalTest {
    @Test
    fun pgnExportAndParseRoundTripsSafely() {
        val sans = listOf("e4", "e5", "Qh5", "Nc6", "Bc4", "Nf6", "Qxf7#")
        val exported = Pgn.export(
            whiteName = "You",
            blackName = "Stockfish",
            resultText = "Checkmate - White wins",
            sanMoves = sans,
            timestampMs = 1_700_000_000_000L,
            baseTimeMs = 5 * 60 * 1000L
        )
        assertTrue(exported.contains("[Result \"1-0\"]"))
        val parsed = Pgn.parse(exported)
        assertNotNull(parsed)
        assertEquals("You", parsed!!.white)
        assertEquals("Stockfish", parsed.black)
        assertEquals("1-0", Pgn.resultToken(parsed.resultText))
        assertEquals(sans, parsed.sanMoves)
        assertEquals(listOf("e2e4", "e7e5", "d1h5", "b8c6", "f1c4", "g8f6", "h5f7"), parsed.uciMoves)
    }

    @Test
    fun pgnParserStripsCommentsAndNagAnnotations() {
        val raw = """
            [White "Alice"]
            [Black "Bob"]
            [Result "1/2-1/2"]

            1. e4 {King's pawn} e5 (1... c5 2. Nf3) 2. Nf3! Nc6?? 1/2-1/2
        """.trimIndent()
        val parsed = Pgn.parse(raw)
        assertNotNull(parsed)
        assertEquals(listOf("e2e4", "e7e5", "g1f3", "b8c6"), parsed!!.uciMoves)
        assertEquals("Draw", parsed.resultText)
    }

    @Test
    fun invalidPgnMoveReturnsNull() {
        assertNull(Pgn.parse("1. e4 e5 2. Qh9"))
    }

    @Test
    fun evalMathClassifiesBlunderMistakeInaccuracyBest() {
        val prev = AnalysisResult(depth = 14, whiteCp = 50, whiteMate = null, terminalWinnerWhite = null, bestMoveUci = "e2e4", pvUci = listOf("e2e4"))
        val bestCurr = AnalysisResult(depth = 14, whiteCp = 45, whiteMate = null, terminalWinnerWhite = null, bestMoveUci = "e7e5", pvUci = emptyList())
        assertEquals(MoveQuality.BEST, EvalMath.classifyMove(prev, bestCurr, "e2e4", whiteMoved = true))

        val inaccuracyCurr = AnalysisResult(depth = 14, whiteCp = -40, whiteMate = null, terminalWinnerWhite = null, bestMoveUci = "d7d5", pvUci = emptyList())
        assertEquals(MoveQuality.INACCURACY, EvalMath.classifyMove(prev, inaccuracyCurr, "a2a3", whiteMoved = true))

        val blunderCurr = AnalysisResult(depth = 14, whiteCp = -450, whiteMate = null, terminalWinnerWhite = null, bestMoveUci = "d8h4", pvUci = emptyList())
        val quality = EvalMath.classifyMove(prev, blunderCurr, "f2f3", whiteMoved = true)
        assertEquals(MoveQuality.BLUNDER, quality)
        assertEquals("??", quality.badge)
    }

    @Test
    fun terminalEvalAndFormattingHelpersWork() {
        val game = Game()
        for (uci in listOf("e2e4", "e7e5", "d1h5", "b8c6", "f1c4", "g8f6", "h5f7")) {
            assertTrue(game.playText(uci))
        }
        val term = EvalMath.terminalEval(game.pos)
        assertNotNull(term)
        assertEquals(true, term!!.terminalWinnerWhite)
        assertEquals("1-0", EvalMath.formatEval(term))
        assertEquals(1f, EvalMath.whiteWinProb(term), 0.0001f)

        assertEquals("5:00", formatClockMs(300_000L))
        assertEquals("30:00", formatClockMs(1_800_000L))
        assertEquals("0:01", formatClockMs(1L))
        assertEquals("0:00", formatClockMs(0L))
        assertEquals("∞", formatMatchClock(0L, unlimited = true))
        assertEquals("5:00", formatMatchClock(300_000L, unlimited = false))
        assertEquals("Unlimited", formatBaseTimeLabel(0L))
        assertEquals("30m", formatBaseTimeLabel(1_800_000L))
        assertEquals("1 min", formatExtraTime(60_000L))
        assertEquals("3 min", formatExtraTime(180_000L))
        assertEquals("30 sec", formatExtraTime(30_000L))

        val unlimitedPgn = Pgn.export("You", "Stockfish", "1-0", listOf("e4"), 0L, baseTimeMs = 0L)
        assertTrue(unlimitedPgn.contains("[TimeControl \"-\"]"))
        val thirtyMinPgn = Pgn.export("You", "Stockfish", "1-0", listOf("e4"), 0L, baseTimeMs = 1_800_000L)
        assertTrue(thirtyMinPgn.contains("[TimeControl \"1800\"]"))

        val savedWin = SavedGame(1L, 0L, "Friend", true, "Checkmate - White wins", emptyList(), emptyList(), 300_000L)
        val savedLoss = savedWin.copy(youWhite = false)
        val savedDraw = savedWin.copy(result = "Draw by stalemate")
        val savedDisc = savedWin.copy(result = "Connection lost")
        val savedErr = savedWin.copy(result = "Engine unavailable (Stockfish stopped)")
        assertEquals("Win", savedWin.outcomeLabel())
        assertEquals("Loss", savedLoss.outcomeLabel())
        assertEquals("Draw", savedDraw.outcomeLabel())
        assertEquals("Disconnected", savedDisc.outcomeLabel())
        assertEquals("Aborted", savedErr.outcomeLabel())
    }
}
