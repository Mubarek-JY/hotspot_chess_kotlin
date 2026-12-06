package com.example.hotspotchess.engine

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.example.hotspotchess.core.AnalysisResult
import java.io.File

/** Runs the Stockfish binary bundled in this APK on a worker thread and posts to the main looper. */
class StockfishClient(context: Context) {
    private val engine = StockfishEngine(engineBinary(context))
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var ready = false
    @Volatile private var closed = false

    fun isReady(): Boolean = ready && !closed

    fun connect(onReady: () -> Unit, onError: (String) -> Unit) {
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
        engine.bestMove(fen, skill, moveTimeMs) { res -> main.post { if (!closed) callback(res) } }

    fun bestMoveWithEval(
        fen: String,
        skill: Int,
        whiteToMove: Boolean,
        moveTimeMs: Long,
        callback: (Result<AnalysisResult>) -> Unit
    ) = engine.bestMoveWithEval(fen, skill, whiteToMove, moveTimeMs) { res ->
        main.post { if (!closed) callback(res) }
    }

    fun analyze(
        fen: String,
        whiteToMove: Boolean,
        moveTimeMs: Long,
        callback: (Result<AnalysisResult>) -> Unit
    ) = engine.analyze(fen, whiteToMove, moveTimeMs) { res ->
        main.post { if (!closed) callback(res) }
    }

    fun cancelSearch() = engine.cancelSearch()

    fun close() {
        closed = true
        ready = false
        engine.close()
    }

    companion object {
        fun engineBinary(context: Context): File =
            File(context.applicationInfo.nativeLibraryDir, "libstockfish.so")

        fun isBinaryPresent(context: Context): Boolean = engineBinary(context).isFile

        fun isAvailable(context: Context): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && isBinaryPresent(context)

        fun unavailableReason(context: Context): String? = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> "Stockfish requires Android 10 or newer"
            !isBinaryPresent(context) -> "Stockfish is unavailable for this device ABI"
            else -> null
        }
    }
}
