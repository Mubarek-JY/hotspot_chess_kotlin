package com.example.hotspotchess

import com.example.hotspotchess.core.AnalysisResult
import com.example.hotspotchess.core.EvalMath
import com.example.hotspotchess.core.MoveQuality
import com.example.hotspotchess.core.Pgn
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
}
