package com.example.hotspotchess.game

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.example.hotspotchess.core.AnalysisResult
import com.example.hotspotchess.core.EvalMath
import com.example.hotspotchess.core.MoveQuality
import com.example.hotspotchess.core.Pos
import com.example.hotspotchess.data.GameHistoryStore
import com.example.hotspotchess.data.SavedEval
import com.example.hotspotchess.data.SavedGame
import com.example.hotspotchess.engine.StockfishClient

/** Coordinates offline single-ply and full-game Stockfish analysis for a [SavedGame]. */
class GameAnalyzer(
    private val context: Context,
    private val entry: SavedGame,
    private val positions: List<Pos>,
    private val uciMoves: List<String>
) {
    val plyEvals = ArrayList<AnalysisResult?>(positions.size)
    var fullReviewRunning = false
        private set

    private val main = Handler(Looper.getMainLooper())
    private var client: StockfishClient? = null
    private var ready = false
    private var gen = 0
    private var savedEntry: SavedGame = entry

    init {
        val cached = entry.analysis
        for (ply in positions.indices) {
            val saved = cached?.getOrNull(ply)?.toAnalysisResult()
            plyEvals.add(saved ?: EvalMath.terminalEval(positions[ply]))
        }
    }

    fun currentEntry(): SavedGame = savedEntry

    fun isFullyAnalyzed(): Boolean = plyEvals.isNotEmpty() && plyEvals.none { it == null }

    fun moveQualityAt(ply: Int): MoveQuality? {
        if (ply <= 0 || ply >= positions.size) return null
        val prev = plyEvals.getOrNull(ply - 1) ?: return null
        val curr = plyEvals.getOrNull(ply) ?: return null
        val playedUci = uciMoves.getOrNull(ply - 1)
        return EvalMath.classifyMove(prev, curr, playedUci, whiteMoved = (ply - 1) % 2 == 0)
    }

    fun analyzeSinglePly(
        ply: Int,
        onUpdate: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (fullReviewRunning) return
        val pos = positions.getOrNull(ply) ?: return
        val myGen = ++gen
        ensureClient(
            onReady = { engine ->
                if (myGen != gen || fullReviewRunning) return@ensureClient
                engine.analyze(pos.fen(ply / 2 + 1), pos.white, 350L) { res ->
                    main.post {
                        if (myGen != gen || fullReviewRunning) return@post
                        res.fold(
                            onSuccess = {
                                if (ply in plyEvals.indices) plyEvals[ply] = it
                                onUpdate()
                            },
                            onFailure = { err -> onError(err.message ?: "engine error") }
                        )
                    }
                }
            },
            onError = { err -> onError(err) }
        )
    }

    fun startFullReview(
        forceRerun: Boolean,
        onProgress: (completedPly: Int, totalPlies: Int) -> Unit,
        onComplete: (SavedGame) -> Unit,
        onError: (String) -> Unit
    ) {
        if (positions.isEmpty()) return
        if (forceRerun) {
            for (i in plyEvals.indices) plyEvals[i] = EvalMath.terminalEval(positions[i])
        }
        fullReviewRunning = true
        val myGen = ++gen

        ensureClient(
            onReady = { engine ->
                if (myGen != gen || !fullReviewRunning) return@ensureClient

                fun step(startPly: Int) {
                    if (myGen != gen || !fullReviewRunning) return
                    var ply = startPly
                    while (ply < positions.size && plyEvals.getOrNull(ply) != null) ply++
                    if (ply >= positions.size) {
                        fullReviewRunning = false
                        val completed = plyEvals.map { it ?: return@step }
                        val saved = completed.map { SavedEval.fromAnalysisResult(it) }
                        GameHistoryStore.updateAnalysis(context, savedEntry.id, saved)
                        savedEntry = savedEntry.copy(analysis = saved)
                        onComplete(savedEntry)
                        return
                    }
                    onProgress(ply, positions.size)
                    val pos = positions[ply]
                    engine.analyze(pos.fen(ply / 2 + 1), pos.white, 240L) { res ->
                        main.post {
                            if (myGen != gen || !fullReviewRunning) return@post
                            res.fold(
                                onSuccess = {
                                    if (ply in plyEvals.indices) plyEvals[ply] = it
                                    onProgress(ply, positions.size)
                                    step(ply + 1)
                                },
                                onFailure = { err ->
                                    fullReviewRunning = false
                                    onError(err.message ?: "engine error")
                                }
                            )
                        }
                    }
                }
                step(0)
            },
            onError = { err ->
                fullReviewRunning = false
                onError(err)
            }
        )
    }

    fun stopFullReview() {
        fullReviewRunning = false
        gen++
        client?.cancelSearch()
    }

    fun close() {
        gen++
        fullReviewRunning = false
        ready = false
        client?.close()
        client = null
    }

    private fun ensureClient(onReady: (StockfishClient) -> Unit, onError: (String) -> Unit) {
        val reason = StockfishClient.unavailableReason(context)
        if (reason != null) {
            onError(reason)
            return
        }
        val existing = client
        if (existing != null && ready && existing.isReady()) {
            onReady(existing)
            return
        }
        client?.close()
        ready = false
        val newClient = StockfishClient(context)
        client = newClient
        newClient.connect(
            onReady = {
                if (client !== newClient) return@connect
                ready = true
                onReady(newClient)
            },
            onError = { err ->
                if (client === newClient) {
                    ready = false
                    onError(err)
                }
            }
        )
    }
}
