package com.example.hotspotchess

import com.example.hotspotchess.game.GameSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameSessionTest {
    @Test
    fun undoPliesKeepsMoveAndPositionHistoryInSync() {
        val session = GameSession(againstStockfish = true, iAmWhite = true, baseTimeMs = 60_000)
        for (uci in listOf("e2e4", "e7e5", "g1f3")) {
            val move = session.game.pos.uciToMove(uci) ?: error("$uci should be legal")
            session.game.play(move)
            session.recordMove(move)
        }
        assertEquals(3, session.moveHistory.size)
        assertEquals(4, session.positionHistory.size)
        assertEquals(4, session.moveSnapshots.size)
        assertEquals(3, session.viewedPly)

        assertTrue(session.undoPlies(2))
        assertEquals(listOf("e4"), session.moveHistory)
        assertEquals(2, session.positionHistory.size)
        assertEquals(2, session.moveSnapshots.size)
        assertEquals(1, session.viewedPly)
        assertEquals("e2e4", session.moveSnapshots.last()?.uci())

        assertTrue(session.undoPlies(2))
        assertTrue(session.moveHistory.isEmpty())
        assertEquals(1, session.positionHistory.size)
        assertEquals(1, session.moveSnapshots.size)
        assertEquals(0, session.viewedPly)

        assertFalse(session.undoPlies(1))
    }

    @Test
    fun addTimeUpdatesOnlyTargetTimedClockAndSkipsUnlimited() {
        val timed = GameSession(againstStockfish = false, iAmWhite = true, baseTimeMs = 300_000L)
        assertFalse(timed.isUnlimited)
        timed.addTime(forWhite = true, extraMs = 60_000L)
        assertEquals(360_000L, timed.clockWhiteMs)
        assertEquals(300_000L, timed.clockBlackMs)
        timed.addTime(forWhite = false, extraMs = 180_000L)
        assertEquals(360_000L, timed.clockWhiteMs)
        assertEquals(480_000L, timed.clockBlackMs)

        val unlimited = GameSession(againstStockfish = true, iAmWhite = true, baseTimeMs = 0L)
        assertTrue(unlimited.isUnlimited)
        unlimited.addTime(forWhite = true, extraMs = 60_000L)
        assertEquals(0L, unlimited.clockWhiteMs)
        assertEquals(0L, unlimited.clockBlackMs)
    }
}
