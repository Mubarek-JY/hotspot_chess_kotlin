package com.example.hotspotchess.engine

import com.example.hotspotchess.core.AnalysisResult
import com.example.hotspotchess.core.KING
import com.example.hotspotchess.core.Move
import com.example.hotspotchess.core.PAWN
import com.example.hotspotchess.core.Pos
import kotlin.math.abs
import kotlin.math.pow
import kotlin.random.Random

/** Static tactical and positional features used to gauge how hard a move is for a human. */
data class PositionComplexity(
    val legalCount: Int,
    val isForced: Boolean,
    val inCheck: Boolean,
    val captureCount: Int,
    val checkCount: Int,
    val promotionCount: Int,
    val isRecapture: Boolean,
    val attackedOwnValuableCount: Int,
    val majorMinorPieces: Int,
    val complexity: Float
)

/**
 * Estimates human-like thinking durations for Stockfish: brisk on forced, opening,
 * and obvious moves (~0.4–1.2s), noticeably longer on complex/tactical positions (~2–6s),
 * and compressed automatically under low-clock pressure.
 */
object HumanThinkTime {
    private const val MIN_SEARCH_MS = 100L
    private const val MAX_HUMAN_THINK_MS = 6_500L

    fun assessPosition(
        pos: Pos,
        lastMove: Move?,
        prevPos: Pos?,
        ply: Int
    ): PositionComplexity {
        val legalMoves = pos.legal()
        val legalCount = legalMoves.size
        val inCheck = pos.inCheck()

        if (legalCount <= 1) {
            return PositionComplexity(
                legalCount = legalCount,
                isForced = true,
                inCheck = inCheck,
                captureCount = 0,
                checkCount = 0,
                promotionCount = 0,
                isRecapture = false,
                attackedOwnValuableCount = 0,
                majorMinorPieces = countMajorMinor(pos),
                complexity = 0f
            )
        }

        var captureCount = 0
        var checkCount = 0
        var promotionCount = 0
        for (move in legalMoves) {
            if (isCapture(pos, move)) captureCount++
            if (move.promo != 0) promotionCount++
            if (pos.apply(move).inCheck()) checkCount++
        }

        val lastWasCapture = lastMove != null && prevPos != null && isCapture(prevPos, lastMove)
        val isRecapture = lastWasCapture && lastMove != null && legalMoves.any { it.to == lastMove.to }

        var majorMinorPieces = 0
        var nonKingPieces = 0
        var attackedOwnValuableCount = 0
        val ownSign = if (pos.white) 1 else -1
        for (sq in 0..63) {
            val piece = pos.b[sq]
            if (piece == 0) continue
            val absPiece = abs(piece)
            if (absPiece != KING) nonKingPieces++
            if (absPiece != KING && absPiece != PAWN) {
                majorMinorPieces++
                if (piece * ownSign > 0 && pos.attacked(sq, !pos.white)) {
                    attackedOwnValuableCount++
                }
            }
        }

        val branchFactor = ((legalCount - 8) / 30f).coerceIn(0f, 1f)
        val pieceRichness = ((majorMinorPieces - 2) / 10f).coerceIn(0f, 1f)
        val baseComplexity = 0.24f * branchFactor + 0.14f * pieceRichness

        val captureTension = (captureCount / 5f).coerceIn(0f, 1f) * 0.22f
        val checkTension = (checkCount / 3f).coerceIn(0f, 1f) * 0.18f
        val inCheckComplexity = if (inCheck) 0.18f + ((legalCount - 2).coerceIn(0, 5) * 0.03f) else 0f
        val threatComplexity = (attackedOwnValuableCount.coerceAtMost(3) / 3f) * 0.16f
        val promoComplexity = if (promotionCount > 0) 0.12f else 0f
        val endgameDetail = if (majorMinorPieces <= 2 && nonKingPieces in 3..7 && legalCount >= 6) 0.08f else 0f

        var score = baseComplexity + captureTension + checkTension +
            inCheckComplexity + threatComplexity + promoComplexity + endgameDetail

        if (ply < 2) {
            score *= 0.22f
        } else if (ply < 8) {
            val quietOpening = !inCheck && captureCount == 0 && attackedOwnValuableCount == 0
            score *= if (quietOpening) 0.35f else 0.68f
        }

        if (isRecapture && !inCheck && captureCount <= 2 && checkCount <= 1) {
            score *= 0.55f
        }

        return PositionComplexity(
            legalCount = legalCount,
            isForced = false,
            inCheck = inCheck,
            captureCount = captureCount,
            checkCount = checkCount,
            promotionCount = promotionCount,
            isRecapture = isRecapture,
            attackedOwnValuableCount = attackedOwnValuableCount,
            majorMinorPieces = majorMinorPieces,
            complexity = score.coerceIn(0f, 1f)
        )
    }

    /** Allocates Stockfish's actual `go movetime` budget based on complexity, skill, and remaining clock. */
    fun searchTimeMs(
        assessment: PositionComplexity,
        skill: Int,
        remainingMs: Long,
        ply: Int
    ): Long {
        if (assessment.isForced) return MIN_SEARCH_MS

        val (minSearch, maxSearch) = when {
            skill <= 4 -> 140L to 380L
            skill <= 10 -> 240L to 850L
            skill <= 16 -> 380L to 1_550L
            else -> 500L to 2_400L
        }

        val raw = minSearch + ((maxSearch - minSearch) * assessment.complexity).toLong()
        if (ply == 0) return minOf(raw, 550L).coerceAtLeast(MIN_SEARCH_MS)
        if (remainingMs <= 0L) return raw.coerceAtLeast(MIN_SEARCH_MS)

        val clockCap = (remainingMs * 0.08).toLong().coerceAtLeast(MIN_SEARCH_MS)
        val scrambleCap = when {
            remainingMs < 15_000L -> 250L
            remainingMs < 30_000L -> 600L
            else -> Long.MAX_VALUE
        }
        return minOf(raw, clockCap, scrambleCap).coerceAtLeast(MIN_SEARCH_MS)
    }

    /** Combines static complexity with engine evaluation to produce natural human think duration. */
    fun targetThinkMs(
        assessment: PositionComplexity,
        analysis: AnalysisResult?,
        prevEngineWhiteCp: Int?,
        engineIsWhite: Boolean,
        skill: Int,
        baseTimeMs: Long,
        remainingMs: Long,
        ply: Int,
        jitterFactor: Float = Random.nextDouble(0.86, 1.14).toFloat()
    ): Long {
        val jitter = jitterFactor.coerceIn(0.75f, 1.25f)

        if (assessment.isForced) {
            val forced = (420f * jitter).toLong()
            return clampToClock(forced, remainingMs, minFloor = 150L)
        }

        val refined = refineComplexity(assessment, analysis, prevEngineWhiteCp, engineIsWhite, ply)

        if (ply == 0) {
            val opening = ((520f + refined * 450f) * jitter).toLong()
            return opening.coerceIn(380L, 1_050L)
        }

        val baseTarget = 450f + (5_400f - 450f) * refined.pow(1.30f)
        val tcScale = when {
            baseTimeMs <= 0L -> 1.12f
            baseTimeMs <= 90_000L -> 0.55f
            baseTimeMs <= 210_000L -> 0.80f
            baseTimeMs <= 450_000L -> 1.00f
            baseTimeMs <= 750_000L -> 1.08f
            else -> 1.12f
        }
        val skillScale = when {
            skill <= 4 -> 0.85f
            skill <= 10 -> 0.95f
            skill <= 16 -> 1.00f
            else -> 1.05f
        }
        val clockScale = clockPressureScale(remainingMs)

        val target = (baseTarget * tcScale * skillScale * clockScale * jitter).toLong()
        val floor = if (remainingMs in 1L..2_999L) 150L else 350L
        return clampToClock(target, remainingMs, minFloor = floor).coerceAtMost(MAX_HUMAN_THINK_MS)
    }

    /** Converts [AnalysisResult] to an approximate centipawn score from White's perspective for swing tracking. */
    fun whiteScoreCp(analysis: AnalysisResult): Int? {
        analysis.whiteCp?.let { return it }
        val mate = analysis.whiteMate ?: return null
        return if (mate > 0) 10_000 - mate * 50 else -10_000 - mate * 50
    }

    private fun refineComplexity(
        assessment: PositionComplexity,
        analysis: AnalysisResult?,
        prevEngineWhiteCp: Int?,
        engineIsWhite: Boolean,
        ply: Int
    ): Float {
        var c = assessment.complexity
        if (analysis == null) return c

        val engineCp = analysis.whiteCp?.let { if (engineIsWhite) it else -it }
        val engineMate = analysis.whiteMate?.let { if (engineIsWhite) it else -it }

        if (engineMate == 1) {
            return minOf(c, 0.12f)
        }
        if (engineMate != null && engineMate in 2..6) {
            c = maxOf(c, 0.58f)
        } else if (engineMate != null && engineMate in -4..-1) {
            c = minOf(c, 0.45f)
        }

        if (prevEngineWhiteCp != null && engineCp != null && ply >= 6) {
            val prevCp = if (engineIsWhite) prevEngineWhiteCp else -prevEngineWhiteCp
            if (abs(engineCp - prevCp) >= 150) {
                c += 0.16f
            }
        }

        if (ply >= 8 && engineMate == null && engineCp != null) {
            if (abs(engineCp) >= 650 && !assessment.inCheck && assessment.captureCount <= 2) {
                c *= 0.72f
            } else if (abs(engineCp) <= 120 && assessment.majorMinorPieces >= 4) {
                c += 0.08f
            }
        }

        return c.coerceIn(0f, 1f)
    }

    private fun clockPressureScale(remainingMs: Long): Float {
        if (remainingMs <= 0L) return 1f
        return when {
            remainingMs >= 60_000L -> 1f
            remainingMs >= 20_000L -> 0.45f + 0.55f * ((remainingMs - 20_000f) / 40_000f)
            remainingMs >= 5_000L -> 0.22f + 0.23f * ((remainingMs - 5_000f) / 15_000f)
            else -> 0.15f
        }
    }

    private fun clampToClock(targetMs: Long, remainingMs: Long, minFloor: Long): Long {
        if (remainingMs <= 0L) return targetMs.coerceAtLeast(minFloor)
        val fractionCap = when {
            remainingMs < 10_000L -> (remainingMs * 0.12).toLong()
            remainingMs < 30_000L -> (remainingMs * 0.10).toLong()
            else -> (remainingMs * 0.18).toLong()
        }.coerceAtLeast(150L)
        return targetMs.coerceAtMost(fractionCap).coerceAtLeast(minOf(minFloor, fractionCap))
    }

    private fun isCapture(pos: Pos, move: Move): Boolean =
        pos.b[move.to] != 0 || (abs(pos.b[move.from]) == PAWN && move.to == pos.ep)

    private fun countMajorMinor(pos: Pos): Int {
        var count = 0
        for (piece in pos.b) {
            val absPiece = abs(piece)
            if (absPiece != 0 && absPiece != KING && absPiece != PAWN) count++
        }
        return count
    }
}
