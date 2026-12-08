package com.example.hotspotchess

import com.example.hotspotchess.net.GameProtocol
import com.example.hotspotchess.net.NetMsg
import com.example.hotspotchess.net.PORT
import com.example.hotspotchess.net.QrHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameProtocolTest {
    @Test
    fun controlMessagesRoundTrip() {
        val messages = listOf(
            NetMsg.Start(white = true, baseTimeMs = 300_000L),
            NetMsg.Start(white = false, baseTimeMs = 1_800_000L),
            NetMsg.MoveMsg("e2e4", whiteMs = 299_100L, blackMs = 300_000L),
            NetMsg.MoveMsg("e7e8q", whiteMs = null, blackMs = null),
            NetMsg.Flag(whiteFlagged = true),
            NetMsg.Resign,
            NetMsg.Draw,
            NetMsg.Accept,
            NetMsg.Decline,
            NetMsg.Rematch,
            NetMsg.RematchAccept,
            NetMsg.RematchDecline,
            NetMsg.Takeback(plies = 1),
            NetMsg.Takeback(plies = 2),
            NetMsg.TakebackAccept,
            NetMsg.TakebackDecline,
            NetMsg.AddTime(extraMs = 60_000L),
            NetMsg.AddTime(extraMs = 300_000L),
            NetMsg.AddTimeAccept(extraMs = 60_000L),
            NetMsg.AddTimeDecline,
            NetMsg.ClockSync(whiteMs = 359_000L, blackMs = 280_000L)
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

    @Test
    fun invalidTakebackCountsAreRejected() {
        assertNull(GameProtocol.parse("TAKEBACK"))
        assertNull(GameProtocol.parse("TAKEBACK 0"))
        assertNull(GameProtocol.parse("TAKEBACK 3"))
        assertNull(GameProtocol.parse("TAKEBACK nope"))
    }

    @Test
    fun invalidAddTimeAndClockSyncAreRejected() {
        assertNull(GameProtocol.parse("ADD_TIME"))
        assertNull(GameProtocol.parse("ADD_TIME 0"))
        assertNull(GameProtocol.parse("ADD_TIME 999"))
        assertNull(GameProtocol.parse("ADD_TIME 7200000"))
        assertNull(GameProtocol.parse("ADD_TIME nope"))
        assertNull(GameProtocol.parse("ADD_TIME_ACCEPT"))
        assertNull(GameProtocol.parse("ADD_TIME_ACCEPT 0"))
        assertNull(GameProtocol.parse("CLOCK_SYNC 1000"))
        assertNull(GameProtocol.parse("CLOCK_SYNC -1 1000"))
        assertNull(GameProtocol.parse("CLOCK_SYNC 1000 -5"))
    }

    @Test
    fun qrPayloadAndIpv4Validation() {
        val payload = QrHelper.buildPayload("192.168.43.1")
        assertEquals("HOTSPOT_CHESS:192.168.43.1:$PORT", payload)
        assertEquals("192.168.43.1", QrHelper.parsePayload(payload))
        assertEquals("192.168.1.42", QrHelper.parsePayload("  192.168.1.42  "))
        assertNull(QrHelper.parsePayload("HOTSPOT_CHESS:192.168.43.1:9999"))
        assertNull(QrHelper.parsePayload("HOTSPOT_CHESS:999.168.43.1:$PORT"))
        assertNull(QrHelper.parsePayload("not-an-ip"))
        assertTrue(QrHelper.isValidIpv4("10.0.0.1"))
        assertFalse(QrHelper.isValidIpv4("256.0.0.1"))
    }
}
