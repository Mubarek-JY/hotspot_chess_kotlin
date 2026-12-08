package com.example.hotspotchess.net

/** Typed line protocol for local multiplayer matches (pure Kotlin for JVM testing). */
sealed class NetMsg {
    data class Start(val white: Boolean, val baseTimeMs: Long) : NetMsg()
    data class MoveMsg(val uci: String, val whiteMs: Long?, val blackMs: Long?) : NetMsg()
    data class Flag(val whiteFlagged: Boolean) : NetMsg()
    data object Resign : NetMsg()
    data object Draw : NetMsg()
    data object Accept : NetMsg()
    data object Decline : NetMsg()
    data object Rematch : NetMsg()
    data object RematchAccept : NetMsg()
    data object RematchDecline : NetMsg()
    data class Takeback(val plies: Int) : NetMsg()
    data object TakebackAccept : NetMsg()
    data object TakebackDecline : NetMsg()
    data class AddTime(val extraMs: Long) : NetMsg()
    data class AddTimeAccept(val extraMs: Long) : NetMsg()
    data object AddTimeDecline : NetMsg()
    data class ClockSync(val whiteMs: Long, val blackMs: Long) : NetMsg()
    data class Resume(
        val youAreWhite: Boolean,
        val baseTimeMs: Long,
        val whiteMs: Long,
        val blackMs: Long,
        val ucis: List<String>
    ) : NetMsg()
    data class Chat(val text: String) : NetMsg()
}

object GameProtocol {
    fun encode(msg: NetMsg): String = when (msg) {
        is NetMsg.Start -> "START ${if (msg.white) "w" else "b"} ${msg.baseTimeMs}"
        is NetMsg.MoveMsg -> if (msg.whiteMs != null && msg.blackMs != null) {
            "MOVE ${msg.uci} ${msg.whiteMs} ${msg.blackMs}"
        } else {
            "MOVE ${msg.uci}"
        }
        is NetMsg.Flag -> "FLAG ${if (msg.whiteFlagged) "w" else "b"}"
        NetMsg.Resign -> "RESIGN"
        NetMsg.Draw -> "DRAW"
        NetMsg.Accept -> "ACCEPT"
        NetMsg.Decline -> "DECLINE"
        NetMsg.Rematch -> "REMATCH"
        NetMsg.RematchAccept -> "REMATCH_ACCEPT"
        NetMsg.RematchDecline -> "REMATCH_DECLINE"
        is NetMsg.Takeback -> "TAKEBACK ${msg.plies}"
        NetMsg.TakebackAccept -> "TAKEBACK_ACCEPT"
        NetMsg.TakebackDecline -> "TAKEBACK_DECLINE"
        is NetMsg.AddTime -> "ADD_TIME ${msg.extraMs}"
        is NetMsg.AddTimeAccept -> "ADD_TIME_ACCEPT ${msg.extraMs}"
        NetMsg.AddTimeDecline -> "ADD_TIME_DECLINE"
        is NetMsg.ClockSync -> "CLOCK_SYNC ${msg.whiteMs} ${msg.blackMs}"
        is NetMsg.Resume -> buildString {
            append("RESUME ")
            append(if (msg.youAreWhite) "w" else "b")
            append(' ')
            append(msg.baseTimeMs)
            append(' ')
            append(msg.whiteMs)
            append(' ')
            append(msg.blackMs)
            if (msg.ucis.isNotEmpty()) {
                append(' ')
                append(msg.ucis.joinToString(","))
            }
        }
        is NetMsg.Chat -> "CHAT ${escapeChat(msg.text)}"
    }

    fun parse(line: String): NetMsg? {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("CHAT ")) {
            val text = unescapeChat(trimmed.substring(5)).trim()
            return if (text.isEmpty()) null else NetMsg.Chat(text)
        }
        val p = trimmed.split(" ")
        return when (p[0]) {
            "START" -> NetMsg.Start(
                white = p.getOrNull(1) == "w",
                baseTimeMs = p.getOrNull(2)?.toLongOrNull() ?: 5 * 60 * 1000L
            )
            "MOVE" -> {
                val uci = p.getOrNull(1) ?: return null
                NetMsg.MoveMsg(
                    uci = uci,
                    whiteMs = p.getOrNull(2)?.toLongOrNull(),
                    blackMs = p.getOrNull(3)?.toLongOrNull()
                )
            }
            "FLAG" -> NetMsg.Flag(whiteFlagged = p.getOrNull(1) == "w")
            "RESIGN" -> NetMsg.Resign
            "DRAW" -> NetMsg.Draw
            "ACCEPT" -> NetMsg.Accept
            "DECLINE" -> NetMsg.Decline
            "REMATCH" -> NetMsg.Rematch
            "REMATCH_ACCEPT" -> NetMsg.RematchAccept
            "REMATCH_DECLINE" -> NetMsg.RematchDecline
            "TAKEBACK" -> {
                val plies = p.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..2 } ?: return null
                NetMsg.Takeback(plies)
            }
            "TAKEBACK_ACCEPT" -> NetMsg.TakebackAccept
            "TAKEBACK_DECLINE" -> NetMsg.TakebackDecline
            "ADD_TIME" -> {
                val extraMs = p.getOrNull(1)?.toLongOrNull()?.takeIf { it in 1_000L..3_600_000L } ?: return null
                NetMsg.AddTime(extraMs)
            }
            "ADD_TIME_ACCEPT" -> {
                val extraMs = p.getOrNull(1)?.toLongOrNull()?.takeIf { it in 1_000L..3_600_000L } ?: return null
                NetMsg.AddTimeAccept(extraMs)
            }
            "ADD_TIME_DECLINE" -> NetMsg.AddTimeDecline
            "CLOCK_SYNC" -> {
                val whiteMs = p.getOrNull(1)?.toLongOrNull()?.takeIf { it >= 0L } ?: return null
                val blackMs = p.getOrNull(2)?.toLongOrNull()?.takeIf { it >= 0L } ?: return null
                NetMsg.ClockSync(whiteMs, blackMs)
            }
            "RESUME" -> {
                val youAreWhite = when (p.getOrNull(1)) {
                    "w" -> true
                    "b" -> false
                    else -> return null
                }
                val baseTimeMs = p.getOrNull(2)?.toLongOrNull() ?: return null
                val whiteMs = p.getOrNull(3)?.toLongOrNull()?.takeIf { it >= 0L } ?: return null
                val blackMs = p.getOrNull(4)?.toLongOrNull()?.takeIf { it >= 0L } ?: return null
                val ucis = p.getOrNull(5)
                    ?.takeIf { it.isNotBlank() }
                    ?.split(",")
                    ?.filter { it.isNotBlank() }
                    ?: emptyList()
                NetMsg.Resume(youAreWhite, baseTimeMs, whiteMs, blackMs, ucis)
            }
            else -> null
        }
    }

    private fun escapeChat(text: String): String =
        text.replace("\\", "\\\\").replace("\r", "\\r").replace("\n", "\\n")

    private fun unescapeChat(encoded: String): String {
        val out = StringBuilder(encoded.length)
        var i = 0
        while (i < encoded.length) {
            val ch = encoded[i]
            if (ch == '\\' && i + 1 < encoded.length) {
                when (encoded[i + 1]) {
                    'n' -> { out.append('\n'); i += 2; continue }
                    'r' -> { out.append('\r'); i += 2; continue }
                    '\\' -> { out.append('\\'); i += 2; continue }
                }
            }
            out.append(ch)
            i++
        }
        return out.toString()
    }
}
