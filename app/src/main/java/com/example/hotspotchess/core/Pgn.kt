package com.example.hotspotchess.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ParsedPgn(
    val white: String,
    val black: String,
    val resultText: String,
    val uciMoves: List<String>,
    val sanMoves: List<String>
)

/** Standard PGN exporter and parser using pure [Game] rules. */
object Pgn {
    fun resultToken(resultText: String): String {
        val lower = resultText.lowercase(Locale.ROOT)
        return when {
            "white wins" in lower -> "1-0"
            "black wins" in lower -> "0-1"
            "draw" in lower || "stalemate" in lower || "repetition" in lower ||
                "50-move" in lower || "insufficient" in lower -> "1/2-1/2"
            else -> "*"
        }
    }

    fun export(
        whiteName: String,
        blackName: String,
        resultText: String,
        sanMoves: List<String>,
        timestampMs: Long,
        baseTimeMs: Long
    ): String {
        val dateStr = if (timestampMs > 0L) {
            SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date(timestampMs))
        } else "????.??.??"
        val token = resultToken(resultText)
        val timeControl = if (baseTimeMs <= 0L) "-" else "${baseTimeMs / 1000L}"
        val sb = StringBuilder()
        sb.appendLine("[Event \"Passed Pawn Game\"]")
        sb.appendLine("[Site \"Local\"]")
        sb.appendLine("[Date \"$dateStr\"]")
        sb.appendLine("[White \"${whiteName.replace("\"", "")}\"]")
        sb.appendLine("[Black \"${blackName.replace("\"", "")}\"]")
        sb.appendLine("[Result \"$token\"]")
        sb.appendLine("[TimeControl \"$timeControl\"]")
        sb.appendLine()
        val moves = StringBuilder()
        for (i in sanMoves.indices) {
            if (i % 2 == 0) {
                if (moves.isNotEmpty()) moves.append(' ')
                moves.append("${i / 2 + 1}. ")
            } else {
                moves.append(' ')
            }
            moves.append(sanMoves[i])
        }
        if (moves.isNotEmpty()) moves.append(' ')
        moves.append(token)
        sb.appendLine(moves.toString())
        return sb.toString()
    }

    /** Parse a PGN string into validated UCI and SAN move lists; returns null if invalid. */
    fun parse(raw: String): ParsedPgn? {
        val headers = HashMap<String, String>()
        val headerRegex = Regex("""^\s*\[(\w+)\s+"([^"]*)"\]\s*$""")
        val bodyLines = ArrayList<String>()
        for (line in raw.lines()) {
            val m = headerRegex.matchEntire(line)
            if (m != null) headers[m.groupValues[1]] = m.groupValues[2]
            else bodyLines.add(line)
        }
        val body = stripCommentsAndVariations(bodyLines.joinToString("\n"))
        val tokens = body.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val game = Game()
        val ucis = ArrayList<String>()
        val sans = ArrayList<String>()
        var parsedToken = ""
        for (tok in tokens) {
            if (tok == "1-0" || tok == "0-1" || tok == "1/2-1/2" || tok == "*") {
                parsedToken = tok
                break
            }
            if (tok.startsWith("$") || tok.matches(Regex("\\d+\\.+"))) continue
            val cleaned = tok.replace(Regex("^\\d+\\.+"), "").trimEnd('!', '?')
            if (cleaned.isEmpty()) continue
            val move = findSanMove(game.pos, cleaned) ?: return null
            game.play(move)
            ucis.add(move.uci())
            sans.add(game.lastSan ?: move.uci())
        }
        if (ucis.isEmpty()) return null
        val resToken = parsedToken.ifEmpty { headers["Result"].orEmpty() }
        val resultText = game.result ?: when (resToken) {
            "1-0" -> "White wins"
            "0-1" -> "Black wins"
            "1/2-1/2" -> "Draw"
            else -> "Imported PGN (${ucis.size} moves)"
        }
        return ParsedPgn(
            white = headers["White"] ?: "White",
            black = headers["Black"] ?: "Black",
            resultText = resultText,
            uciMoves = ucis,
            sanMoves = sans
        )
    }

    private fun findSanMove(pos: Pos, targetSan: String): Move? {
        val normalized = normalizeSan(targetSan)
        return pos.legal().firstOrNull { move ->
            val candidate = pos.san(move)
            candidate == targetSan || normalizeSan(candidate) == normalized
        }
    }

    private fun normalizeSan(s: String): String =
        s.replace("0-0-0", "O-O-O").replace("0-0", "O-O").trimEnd('+', '#', '!', '?')

    private fun stripCommentsAndVariations(text: String): String {
        val out = StringBuilder(text.length)
        var inBrace = false
        var parenDepth = 0
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                inBrace -> if (ch == '}') inBrace = false
                parenDepth > 0 -> when (ch) {
                    '(' -> parenDepth++
                    ')' -> parenDepth--
                }
                ch == '{' -> inBrace = true
                ch == '(' -> parenDepth++
                ch == ';' -> while (i < text.length && text[i] != '\n') i++
                else -> out.append(ch)
            }
            i++
        }
        return out.toString()
    }
}
