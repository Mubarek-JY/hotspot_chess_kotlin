package com.example.hotspotchess.engine

import com.example.hotspotchess.core.AnalysisResult
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** UCI process wrapper for the Stockfish binary embedded in the app APK. */
class StockfishEngine(private val executable: File) {
    private val queue = LinkedBlockingQueue<String>()
    private val closed = AtomicBoolean(false)
    private val inSearch = AtomicBoolean(false)
    private val activeSearchId = AtomicInteger(0)
    private val searchLock = Any()

    @Volatile private var process: Process? = null
    @Volatile private var input: BufferedWriter? = null

    @Synchronized
    private fun ensureStarted() {
        if (closed.get()) error("Stockfish is closed")
        if (process?.isAlive == true) return
        check(executable.exists()) { "Stockfish engine binary is missing" }
        val p = ProcessBuilder(executable.absolutePath).redirectErrorStream(true).start()
        process = p
        input = BufferedWriter(OutputStreamWriter(p.outputStream))
        val reader = BufferedReader(InputStreamReader(p.inputStream))
        queue.clear()
        Thread {
            try {
                while (!closed.get()) {
                    val line = reader.readLine()?.trim() ?: break
                    queue.offer(line)
                }
            } catch (_: Exception) {}
        }.apply { name = "stockfish-output"; isDaemon = true; start() }
        send("uci")
        await("uciok", 15)
        send("setoption name Threads value 1")
        send("isready")
        await("readyok", 15)
    }

    fun initialize() = ensureStarted()

    fun cancelSearch() {
        activeSearchId.incrementAndGet()
        if (inSearch.get()) {
            try { send("stop") } catch (_: Exception) {}
        }
    }

    fun bestMove(fen: String, skill: Int, moveTimeMs: Long, callback: (Result<String>) -> Unit) {
        bestMoveWithEval(fen, skill, whiteToMove = true, moveTimeMs = moveTimeMs) { result ->
            callback(result.map { it.bestMoveUci })
        }
    }

    fun bestMoveWithEval(
        fen: String,
        skill: Int,
        whiteToMove: Boolean,
        moveTimeMs: Long,
        callback: (Result<AnalysisResult>) -> Unit
    ) {
        runSearch(fen, skill, moveTimeMs, whiteToMove = whiteToMove) { result ->
            callback(result.map { res ->
                check(res.bestMoveUci.isNotEmpty()) { "Stockfish returned no move" }
                res
            })
        }
    }

    fun analyze(
        fen: String,
        whiteToMove: Boolean,
        moveTimeMs: Long,
        callback: (Result<AnalysisResult>) -> Unit
    ) {
        runSearch(fen, skill = 20, moveTimeMs = moveTimeMs, whiteToMove = whiteToMove, callback = callback)
    }

    private fun runSearch(
        fen: String,
        skill: Int,
        moveTimeMs: Long,
        whiteToMove: Boolean,
        callback: (Result<AnalysisResult>) -> Unit
    ) {
        val myId = activeSearchId.incrementAndGet()
        if (inSearch.get()) {
            try { send("stop") } catch (_: Exception) {}
        }
        Thread {
            try {
                synchronized(searchLock) {
                    if (closed.get() || myId != activeSearchId.get()) return@Thread
                    ensureStarted()
                    queue.clear()
                    send("setoption name Skill Level value ${skill.coerceIn(0, 20)}")
                    send("position fen $fen")
                    inSearch.set(true)
                    send("go movetime ${moveTimeMs.coerceIn(100L, 10_000L)}")
                    val parsed = readSearchResult(whiteToMove, 20)
                    inSearch.set(false)
                    if (!closed.get() && myId == activeSearchId.get()) {
                        callback(Result.success(parsed))
                    }
                }
            } catch (e: Exception) {
                inSearch.set(false)
                if (!closed.get() && myId == activeSearchId.get()) {
                    callback(Result.failure(e))
                }
            }
        }.apply { name = "stockfish-search"; isDaemon = true; start() }
    }

    private fun readSearchResult(whiteToMove: Boolean, seconds: Long): AnalysisResult {
        var bestDepth = 0
        var latestCp: Int? = null
        var latestMate: Int? = null
        var latestPv: List<String> = emptyList()
        var lastExactDepth = -1

        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds)
        while (true) {
            val line = pollLine(deadline)
            if (line.startsWith("info string CRITICAL ERROR")) error(line)
            if (line.startsWith("info ")) {
                parseInfoLine(line, whiteToMove)?.let { info ->
                    val better = info.depth > lastExactDepth || (!info.isBound && info.depth >= bestDepth)
                    if (better || latestPv.isEmpty()) {
                        bestDepth = info.depth
                        latestCp = info.whiteCp
                        latestMate = info.whiteMate
                        if (info.pv.isNotEmpty()) latestPv = info.pv
                        if (!info.isBound) lastExactDepth = info.depth
                    }
                }
            } else if (line.startsWith("bestmove ")) {
                val raw = line.split(Regex("\\s+")).getOrNull(1).orEmpty()
                val move = if (raw == "(none)") "" else raw
                return AnalysisResult(bestDepth, latestCp, latestMate, null, move, latestPv)
            }
        }
    }

    private data class ParsedInfo(
        val depth: Int,
        val whiteCp: Int?,
        val whiteMate: Int?,
        val isBound: Boolean,
        val pv: List<String>
    )

    private fun parseInfoLine(line: String, whiteToMove: Boolean): ParsedInfo? {
        val tokens = line.split(Regex("\\s+"))
        var depth = 0
        var cp: Int? = null
        var mate: Int? = null
        var isBound = false
        var pvStart = -1
        var multipv = 1
        var i = 1
        while (i < tokens.size) {
            when (tokens[i]) {
                "depth" -> { depth = tokens.getOrNull(i + 1)?.toIntOrNull() ?: depth; i += 2 }
                "multipv" -> { multipv = tokens.getOrNull(i + 1)?.toIntOrNull() ?: 1; i += 2 }
                "score" -> {
                    val kind = tokens.getOrNull(i + 1)
                    val value = tokens.getOrNull(i + 2)?.toIntOrNull()
                    if (kind == "cp" && value != null) {
                        cp = if (whiteToMove) value else -value
                        mate = null
                    } else if (kind == "mate" && value != null) {
                        mate = if (whiteToMove) value else -value
                        cp = null
                    }
                    val bound = tokens.getOrNull(i + 3)
                    if (bound == "lowerbound" || bound == "upperbound") {
                        isBound = true
                        i += 4
                    } else {
                        i += 3
                    }
                }
                "pv" -> { pvStart = i + 1; break }
                else -> i++
            }
        }
        if (multipv != 1 || (cp == null && mate == null)) return null
        val pv = if (pvStart in 0 until tokens.size) tokens.subList(pvStart, tokens.size) else emptyList()
        return ParsedInfo(depth, cp, mate, isBound, pv)
    }

    @Synchronized
    private fun send(line: String) {
        val writer = input ?: error("Stockfish is not running")
        writer.write(line)
        writer.newLine()
        writer.flush()
    }

    private fun await(expected: String, seconds: Long) {
        awaitMatching(seconds) { it == expected }
    }

    private fun awaitMatching(seconds: Long, predicate: (String) -> Boolean): String {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds)
        while (true) {
            val line = pollLine(deadline)
            if (predicate(line)) return line
            if (line.startsWith("info string CRITICAL ERROR")) error(line)
        }
    }

    /**
     * Waits for the next output line, failing quickly when the engine process dies.
     * Without the liveness check a crashed binary would only surface as a 15 second timeout.
     */
    private fun pollLine(deadline: Long): String {
        while (true) {
            check(!closed.get()) { "Stockfish closed" }
            val proc = process
            check(proc?.isAlive == true) {
                val code = proc?.let { runCatching { it.exitValue() }.getOrNull() }
                if (code != null) "Stockfish stopped unexpectedly (exit $code)" else "Stockfish stopped unexpectedly"
            }
            val remaining = deadline - System.nanoTime()
            check(remaining > 0) { "Stockfish timed out" }
            val wait = minOf(remaining, TimeUnit.MILLISECONDS.toNanos(200))
            queue.poll(wait, TimeUnit.NANOSECONDS)?.let { return it }
        }
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        activeSearchId.incrementAndGet()
        try { input?.write("stop\nquit\n"); input?.flush() } catch (_: Exception) {}
        process?.destroy()
        process = null
        input = null
    }
}
