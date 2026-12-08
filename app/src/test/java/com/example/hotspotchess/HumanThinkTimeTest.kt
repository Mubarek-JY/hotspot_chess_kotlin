package com.example.hotspotchess

import com.example.hotspotchess.core.AnalysisResult
import com.example.hotspotchess.core.Game
import com.example.hotspotchess.core.KING
import com.example.hotspotchess.core.Move
import com.example.hotspotchess.core.PAWN
import com.example.hotspotchess.core.Pos
import com.example.hotspotchess.core.ROOK
import com.example.hotspotchess.core.sqIndex
import com.example.hotspotchess.engine.HumanThinkTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HumanThinkTimeTest {

    @Test
    fun forcedSingleLegalMoveIsFastAndMinimalSearch() {
        val b = IntArray(64)
        b[sqIndex("a1")] = KING
        b[sqIndex("b2")] = PAWN
        b[sqIndex("h1")] = -ROOK
        b[sqIndex("h8")] = -KING
        val pos = Pos(b, white = true, castle = 0, ep = -1, half = 0)

        val assessment = HumanThinkTime.assessPosition(pos, lastMove = null, prevPos = null, ply = 30)
        assertEquals(1, assessment.legalCount)
        assertTrue(assessment.isForced)
        assertEquals(100L, HumanThinkTime.searchTimeMs(assessment, skill = 20, remainingMs = 300_000L, ply = 30))

        val thinkMs = HumanThinkTime.targetThinkMs(
            assessment = assessment,
            analysis = null,
            prevEngineWhiteCp = 0,
            engineIsWhite = true,
            skill = 20,
            baseTimeMs = 300_000L,
            remainingMs = 300_000L,
            ply = 30,
            jitterFactor = 1.0f
        )
        assertTrue("Expected forced move think time in 300..650ms, got $thinkMs", thinkMs in 300L..650L)
    }

    @Test
    fun openingAndRecaptureMovesAreFasterThanComplexTacticalPositions() {
        // Opening move 1 (ply 0) and move 2 (ply 2)
        val openGame = Game()
        val opening0 = HumanThinkTime.assessPosition(openGame.pos, null, null, ply = 0)
        val thinkOpening0 = HumanThinkTime.targetThinkMs(
            opening0, null, null, engineIsWhite = true, skill = 8,
            baseTimeMs = 300_000L, remainingMs = 300_000L, ply = 0, jitterFactor = 1.0f
        )
        assertTrue("Expected opening move 1 <= 1000ms, got $thinkOpening0", thinkOpening0 in 380L..1_000L)

        assertTrue(openGame.playText("e2e4"))
        assertTrue(openGame.playText("e7e5"))
        val opening2 = HumanThinkTime.assessPosition(openGame.pos, openGame.last, Pos.start(), ply = 2)
        val thinkOpening2 = HumanThinkTime.targetThinkMs(
            opening2, null, null, engineIsWhite = true, skill = 8,
            baseTimeMs = 300_000L, remainingMs = 300_000L, ply = 2, jitterFactor = 1.0f
        )
        assertTrue("Expected early opening <= 1200ms, got $thinkOpening2", thinkOpening2 in 400L..1_200L)

        // Obvious recapture: 1. e4 d5 2. exd5 (Black recaptures Qxd5)
        val recapGame = Game()
        assertTrue(recapGame.playText("e2e4"))
        assertTrue(recapGame.playText("d7d5"))
        val beforeRecapCapture = recapGame.pos
        assertTrue(recapGame.playText("e4d5"))
        val recapAssess = HumanThinkTime.assessPosition(recapGame.pos, recapGame.last, beforeRecapCapture, ply = 3)
        assertTrue(recapAssess.isRecapture)
        val thinkRecap = HumanThinkTime.targetThinkMs(
            recapAssess, null, null, engineIsWhite = false, skill = 8,
            baseTimeMs = 300_000L, remainingMs = 300_000L, ply = 3, jitterFactor = 1.0f
        )
        assertTrue("Expected intuitive recapture <= 1400ms, got $thinkRecap", thinkRecap in 380L..1_400L)

        // Complex middlegame tactical position (many legal moves, captures, checks, threats)
        val tacticalGame = Game()
        val moves = listOf(
            "e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6",
            "d2d4", "e5d4", "e4e5", "d7d5", "c4b5", "f6e4",
            "f3d4", "f8c5", "b1c3", "e8g8"
        )
        var prev = tacticalGame.pos
        for (uci in moves) {
            prev = tacticalGame.pos
            assertTrue(tacticalGame.playText(uci))
        }
        val complexAssess = HumanThinkTime.assessPosition(
            tacticalGame.pos, tacticalGame.last, prev, ply = moves.size
        )
        assertFalse(complexAssess.isForced)
        assertTrue("Expected complex middlegame score > 0.45, got ${complexAssess.complexity}", complexAssess.complexity > 0.45f)

        val closeEval = AnalysisResult(14, whiteCp = 25, whiteMate = null, terminalWinnerWhite = null, bestMoveUci = "d4c6", pvUci = emptyList())
        val thinkComplex = HumanThinkTime.targetThinkMs(
            complexAssess, closeEval, prevEngineWhiteCp = 20, engineIsWhite = true,
            skill = 14, baseTimeMs = 300_000L, remainingMs = 300_000L, ply = moves.size, jitterFactor = 1.0f
        )
        assertTrue("Expected complex tactical think time in 2000..6000ms, got $thinkComplex", thinkComplex in 2_000L..6_000L)
        assertTrue(thinkComplex > thinkOpening2 * 2)
    }

    @Test
    fun mateInOneIsQuickWhileMultiMoveMateAndEvalSwingTakeLonger() {
        val game = Game()
        for (uci in listOf("e2e4", "e7e5", "d1h5", "b8c6", "f1c4", "g8f6")) {
            assertTrue(game.playText(uci))
        }
        val assess = HumanThinkTime.assessPosition(game.pos, game.last, null, ply = 6)

        val mateInOne = AnalysisResult(12, null, whiteMate = 1, null, "h5f7", listOf("h5f7"))
        val mateInThree = AnalysisResult(12, null, whiteMate = 3, null, "h5f7", emptyList())
        val quietEqual = AnalysisResult(12, whiteCp = 10, whiteMate = null, null, "h5f3", emptyList())
        val bigSwing = AnalysisResult(12, whiteCp = 320, whiteMate = null, null, "c4f7", emptyList())

        val tMate1 = HumanThinkTime.targetThinkMs(
            assess, mateInOne, 0, engineIsWhite = true, skill = 14,
            baseTimeMs = 300_000L, remainingMs = 300_000L, ply = 6, jitterFactor = 1.0f
        )
        val tMate3 = HumanThinkTime.targetThinkMs(
            assess, mateInThree, 0, engineIsWhite = true, skill = 14,
            baseTimeMs = 300_000L, remainingMs = 300_000L, ply = 6, jitterFactor = 1.0f
        )
        val tQuiet = HumanThinkTime.targetThinkMs(
            assess, quietEqual, 10, engineIsWhite = true, skill = 14,
            baseTimeMs = 300_000L, remainingMs = 300_000L, ply = 6, jitterFactor = 1.0f
        )
        val tSwing = HumanThinkTime.targetThinkMs(
            assess, bigSwing, 10, engineIsWhite = true, skill = 14,
            baseTimeMs = 300_000L, remainingMs = 300_000L, ply = 6, jitterFactor = 1.0f
        )

        assertTrue("Mate in 1 should be fast (<=1000ms), got $tMate1", tMate1 <= 1_000L)
        assertTrue("Mate in 3 ($tMate3) should take longer than mate in 1 ($tMate1)", tMate3 > tMate1 * 2)
        assertTrue("Eval swing ($tSwing) should take longer than steady eval ($tQuiet)", tSwing > tQuiet)
    }

    @Test
    fun lowClockAndHigherSkillScaleSearchAndThinkTimesSafely() {
        val game = Game()
        for (uci in listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6", "b5a4", "g8f6", "e1g1", "f8e7")) {
            assertTrue(game.playText(uci))
        }
        val assess = HumanThinkTime.assessPosition(game.pos, game.last, null, ply = 10)
        val eval = AnalysisResult(14, whiteCp = 30, whiteMate = null, null, "f1e1", emptyList())

        val plenty = HumanThinkTime.targetThinkMs(
            assess, eval, 25, engineIsWhite = true, skill = 14,
            baseTimeMs = 300_000L, remainingMs = 240_000L, ply = 10, jitterFactor = 1.0f
        )
        val low = HumanThinkTime.targetThinkMs(
            assess, eval, 25, engineIsWhite = true, skill = 14,
            baseTimeMs = 300_000L, remainingMs = 15_000L, ply = 10, jitterFactor = 1.0f
        )
        val critical = HumanThinkTime.targetThinkMs(
            assess, eval, 25, engineIsWhite = true, skill = 14,
            baseTimeMs = 300_000L, remainingMs = 3_000L, ply = 10, jitterFactor = 1.0f
        )

        assertTrue("Low clock ($low) must be faster than plenty ($plenty)", low < plenty)
        assertTrue("Critical clock ($critical) must be <= 400ms", critical <= 400L)
        assertTrue("Low clock search must stay safe", HumanThinkTime.searchTimeMs(assess, 20, 3_000L, 10) <= 250L)

        val easySearch = HumanThinkTime.searchTimeMs(assess, skill = 3, remainingMs = 300_000L, ply = 10)
        val fullSearch = HumanThinkTime.searchTimeMs(assess, skill = 20, remainingMs = 300_000L, ply = 10)
        assertTrue("Full skill search ($fullSearch) should exceed Easy ($easySearch)", fullSearch > easySearch)
    }

    @Test
    fun unlimitedTimeUsesRelaxedPaceRatherThanBulletScale() {
        val game = Game()
        for (uci in listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6")) {
            assertTrue(game.playText(uci))
        }
        val assess = HumanThinkTime.assessPosition(game.pos, game.last, null, ply = 6)
        val eval = AnalysisResult(14, whiteCp = 25, whiteMate = null, null, "b5a4", emptyList())

        val bulletThink = HumanThinkTime.targetThinkMs(
            assess, eval, 25, engineIsWhite = true, skill = 14,
            baseTimeMs = 60_000L, remainingMs = 55_000L, ply = 6, jitterFactor = 1.0f
        )
        val unlimitedThink = HumanThinkTime.targetThinkMs(
            assess, eval, 25, engineIsWhite = true, skill = 14,
            baseTimeMs = 0L, remainingMs = 0L, ply = 6, jitterFactor = 1.0f
        )
        assertTrue(
            "Unlimited think ($unlimitedThink) should exceed bullet think ($bulletThink)",
            unlimitedThink > bulletThink
        )
    }
}
