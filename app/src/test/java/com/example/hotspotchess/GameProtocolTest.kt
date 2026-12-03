package com.example.hotspotchess

import com.example.hotspotchess.net.GameProtocol
import com.example.hotspotchess.net.NetMsg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class GameProtocolTest {
    @Test
    fun controlMessagesRoundTrip() {
        val messages = listOf(
            NetMsg.Start(white = true, baseTimeMs = 300_000L),
            NetMsg.Start(white = false, baseTimeMs = 60_000L),
            NetMsg.MoveMsg("e2e4", whiteMs = 299_100L, blackMs = 300_000L),
            NetMsg.MoveMsg("e7e8q", whiteMs = null, blackMs = null),
            NetMsg.Flag(whiteFlagged = true),
            NetMsg.Resign,
            NetMsg.Draw,
            NetMsg.Accept,
            NetMsg.Decline,
            NetMsg.Rematch,
            NetMsg.RematchAccept,
            NetMsg.RematchDecline
        )
        for (msg in messages) {
            val encoded = GameProtocol.encode(msg)
            assertFalse("Wire message must be single line", encoded.contains('\n'))
            assertEquals(msg, GameProtocol.parse(encoded))
        }
    }

    @Test
    fun chatEscapesNewlinesAndBackslashesOnWire() {
        val raw = "Hello friend!\nPath: C:\\temp\\chess"
        val wire = GameProtocol.encode(NetMsg.Chat(raw))
        assertFalse(wire.contains('\n'))
        assertFalse(wire.contains('\r'))
        assertEquals(NetMsg.Chat(raw), GameProtocol.parse(wire))
    }

    @Test
    fun emptyChatAndUnknownLinesReturnNull() {
        assertNull(GameProtocol.parse("CHAT    "))
        assertNull(GameProtocol.parse("UNKNOWN_CMD 123"))
        assertNull(GameProtocol.parse("   "))
    }
}
