package com.example.hotspotchess

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.io.File
import kotlin.math.abs
import kotlin.math.exp

data class AnalysisResult(
    val depth: Int,
    val whiteCp: Int?,
    val whiteMate: Int?,
    val terminalWinnerWhite: Boolean?,
    val bestMoveUci: String,
    val pvUci: List<String>
)

/** Runs the Stockfish binary bundled in this APK. */
class StockfishClient(context: Context) {
    private val engine = StockfishEngine(
        File(context.applicationInfo.nativeLibraryDir, "libstockfish.so")
    )
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var ready = false
    @Volatile private var closed = false

    fun isReady(): Boolean = ready && !closed

    fun connect(onReady: () -> Unit, onError: (String) -> Unit, onDisconnected: () -> Unit) {
        Thread {
            try {
                engine.initialize()
                if (!closed) {
                    ready = true
                    main.post { if (!closed) onReady() }
                }
            } catch (e: Exception) {
                if (!closed) main.post { onError(e.message ?: "Could not start Stockfish") }
            }
        }.apply { name = "stockfish-start"; isDaemon = true; start() }
    }

    fun bestMove(fen: String, skill: Int, moveTimeMs: Long, callback: (Result<String>) -> Unit) =
        engine.bestMove(fen, skill, moveTimeMs, callback)

    fun analyze(
        fen: String,
        whiteToMove: Boolean,
        moveTimeMs: Long,
        callback: (Result<AnalysisResult>) -> Unit
    ) = engine.analyze(fen, whiteToMove, moveTimeMs) { result ->
        callback(result.map { AnalysisResult(it.depth, it.whiteCp, it.whiteMate, null, it.bestMoveUci, it.pvUci) })
    }

    fun cancelSearch() = engine.cancelSearch()

    fun close() {
        closed = true
        ready = false
        engine.close()
    }

    companion object {
        /** Returns White's expected score in [0f, 1f] (0.5f = equal). */
        fun whiteWinProb(whiteCp: Int?, whiteMate: Int?, terminalWinnerWhite: Boolean? = null): Float {
            if (terminalWinnerWhite != null) return if (terminalWinnerWhite) 1f else 0f
            if (whiteMate != null) return if (whiteMate > 0) 1f else 0f
            val cp = whiteCp ?: return 0.5f
            return (1.0 / (1.0 + exp(-0.00368 * cp))).toFloat().coerceIn(0f, 1f)
        }

        fun formatEval(whiteCp: Int?, whiteMate: Int?, terminalWinnerWhite: Boolean? = null): String {
            if (terminalWinnerWhite != null) return if (terminalWinnerWhite) "1-0" else "0-1"
            if (whiteMate != null) return if (whiteMate > 0) "+M$whiteMate" else "-M${abs(whiteMate)}"
            val cp = whiteCp ?: return "0.00"
            val pawns = cp / 100.0
            return if (cp > 0) "+%.2f".format(pawns) else "%.2f".format(pawns)
        }

        fun fen(pos: Pos, fullMoveNumber: Int): String {
            val placement = (7 downTo 0).joinToString("/") { rank ->
                val row = StringBuilder()
                var empty = 0
                for (file in 0..7) {
                    val piece = pos.b[rank * 8 + file]
                    if (piece == 0) empty++ else {
                        if (empty > 0) { row.append(empty); empty = 0 }
                        val c = when (abs(piece)) {
                            PAWN -> 'p'; KNIGHT -> 'n'; BISHOP -> 'b'; ROOK -> 'r'; QUEEN -> 'q'; else -> 'k'
                        }
                        row.append(if (piece > 0) c.uppercaseChar() else c)
                    }
                }
                if (empty > 0) row.append(empty)
                row.toString()
            }
            val castle = buildString {
                if ((pos.castle and 1) != 0) append('K')
                if ((pos.castle and 2) != 0) append('Q')
                if ((pos.castle and 4) != 0) append('k')
                if ((pos.castle and 8) != 0) append('q')
            }.ifEmpty { "-" }
            val ep = if (pos.ep < 0) "-" else sqName(pos.ep)
            return "$placement ${if (pos.white) "w" else "b"} $castle $ep ${pos.half} ${fullMoveNumber.coerceAtLeast(1)}"
        }
    }
}
