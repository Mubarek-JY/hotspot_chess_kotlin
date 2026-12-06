package com.example.hotspotchess.ui.screens.game

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.example.hotspotchess.core.KING
import com.example.hotspotchess.core.Move
import com.example.hotspotchess.core.MoveQuality
import com.example.hotspotchess.ui.board.ChessPieces
import com.example.hotspotchess.ui.theme.MonoTheme
import kotlin.math.abs
import kotlin.math.hypot

private data class ActivePieceAnim(
    val move: Move,
    val piece: Int,
    val rookFrom: Int,
    val rookTo: Int,
    val rookPiece: Int
)

/**
 * Minimal grayscale chess board drawn with the bundled vector pieces.
 * Square index uses the core convention (a1 = 0, h8 = 63).
 */
@Composable
fun ChessBoard(
    board: List<Int>,
    flipped: Boolean,
    selected: Int?,
    targets: List<Int>,
    lastMove: Move?,
    checkSquare: Int,
    showCoordinates: Boolean,
    onSquareTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
    showLegalDots: Boolean = true,
    animateMoves: Boolean = false,
    premoveMode: Boolean = false,
    premoveSquares: Set<Int> = emptySet(),
    bestMoveArrow: Move? = null,
    moveBadge: Pair<Int, MoveQuality>? = null
) {
    val mono = MonoTheme.colors
    val context = LocalContext.current
    val pieces = remember { ChessPieces.loadAll(context) }
    val currentOnSquareTap by rememberUpdatedState(onSquareTap)

    val lightSquare = if (mono.isDark) Color(0xFF3B3B3B) else Color(0xFFE9E9E9)
    val darkSquare = if (mono.isDark) Color(0xFF1D1D1D) else Color(0xFFBDBDBD)
    val markColor = if (mono.isDark) Color.White else Color.Black
    val selectedColor = markColor.copy(alpha = 0.28f)
    val lastMoveColor = markColor.copy(alpha = 0.14f)
    val premoveColor = markColor.copy(alpha = 0.22f)
    val targetColor = markColor.copy(alpha = if (premoveMode) 0.22f else 0.34f)
    val coordinateColor = if (mono.isDark) Color(0xFF8C8C8C) else Color(0xFF666666)
    val coordinateText = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val badgeFillPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val badgeRingPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = android.graphics.Color.WHITE
        }
    }
    val badgeTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            color = android.graphics.Color.WHITE
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }

    val targetSet = remember(targets) { targets.toHashSet() }

    var prevAnimatedMove by remember { mutableStateOf(lastMove) }
    var activeAnim by remember { mutableStateOf<ActivePieceAnim?>(null) }
    val animProgress = remember { Animatable(1f) }

    LaunchedEffect(lastMove, animateMoves) {
        if (!animateMoves || lastMove == null || lastMove == prevAnimatedMove) {
            prevAnimatedMove = lastMove
            activeAnim = null
            animProgress.snapTo(1f)
            return@LaunchedEffect
        }
        prevAnimatedMove = lastMove
        val movedPiece = board.getOrNull(lastMove.to) ?: 0
        if (movedPiece == 0) {
            activeAnim = null
            animProgress.snapTo(1f)
            return@LaunchedEffect
        }
        var rookFrom = -1
        var rookTo = -1
        var rookPiece = 0
        if (abs(movedPiece) == KING && abs(lastMove.to - lastMove.from) == 2) {
            val rankBase = (lastMove.to / 8) * 8
            if (lastMove.to > lastMove.from) {
                rookFrom = rankBase + 7
                rookTo = lastMove.to - 1
            } else {
                rookFrom = rankBase
                rookTo = lastMove.to + 1
            }
            rookPiece = board.getOrNull(rookTo) ?: 0
        }
        activeAnim = ActivePieceAnim(lastMove, movedPiece, rookFrom, rookTo, rookPiece)
        animProgress.snapTo(0f)
        animProgress.animateTo(1f, tween(durationMillis = 140, easing = FastOutSlowInEasing))
        activeAnim = null
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .pointerInput(flipped) {
                detectTapGestures { offset ->
                    val cell = size.width / 8f
                    val col = (offset.x / cell).toInt()
                    val row = (offset.y / cell).toInt()
                    if (col in 0..7 && row in 0..7) {
                        val file = if (flipped) 7 - col else col
                        val rank = if (flipped) row else 7 - row
                        currentOnSquareTap(rank * 8 + file)
                    }
                }
            }
    ) {
        val cell = size.width / 8f
        val runningAnim = activeAnim

        fun topLeft(square: Int): Offset {
            val file = square % 8
            val rank = square / 8
            val col = if (flipped) 7 - file else file
            val row = if (flipped) rank else 7 - rank
            return Offset(col * cell, row * cell)
        }

        fun center(square: Int): Offset = topLeft(square) + Offset(cell / 2f, cell / 2f)

        // Squares, highlights, and legal targets.
        for (square in 0 until 64) {
            val file = square % 8
            val rank = square / 8
            val sqTopLeft = topLeft(square)
            val isDark = (file + rank) % 2 == 0
            drawRect(
                color = if (isDark) darkSquare else lightSquare,
                topLeft = sqTopLeft,
                size = Size(cell, cell)
            )

            val overlay = when {
                selected == square -> selectedColor
                square in premoveSquares -> premoveColor
                lastMove != null && (lastMove.from == square || lastMove.to == square) -> lastMoveColor
                else -> null
            }
            if (overlay != null) {
                drawRect(color = overlay, topLeft = sqTopLeft, size = Size(cell, cell))
            }

            if (checkSquare == square) {
                drawRect(
                    color = markColor.copy(alpha = 0.6f),
                    topLeft = sqTopLeft + Offset(cell * 0.04f, cell * 0.04f),
                    size = Size(cell * 0.92f, cell * 0.92f),
                    style = Stroke(width = cell * 0.055f)
                )
            }

            if (showLegalDots && square in targetSet) {
                val sqCenter = sqTopLeft + Offset(cell / 2f, cell / 2f)
                if ((board.getOrNull(square) ?: 0) != 0) {
                    drawCircle(
                        color = targetColor,
                        radius = cell * 0.42f,
                        center = sqCenter,
                        style = Stroke(width = cell * 0.06f)
                    )
                } else {
                    drawCircle(color = targetColor, radius = cell * 0.13f, center = sqCenter)
                }
            }
        }

        // Static pieces (excluding currently animating squares).
        for (square in 0 until 64) {
            if (runningAnim != null && (square == runningAnim.move.to || square == runningAnim.rookTo)) {
                continue
            }
            val piece = board.getOrNull(square) ?: 0
            if (piece == 0) continue
            val drawable = pieces[piece] ?: continue
            drawPieceDrawable(drawable, topLeft(square), cell)
        }

        // Animating piece(s).
        if (runningAnim != null) {
            val t = animProgress.value
            pieces[runningAnim.piece]?.let { drawable ->
                val fromPos = topLeft(runningAnim.move.from)
                val toPos = topLeft(runningAnim.move.to)
                val pos = Offset(
                    fromPos.x + (toPos.x - fromPos.x) * t,
                    fromPos.y + (toPos.y - fromPos.y) * t
                )
                drawPieceDrawable(drawable, pos, cell)
            }
            if (runningAnim.rookFrom >= 0 && runningAnim.rookTo >= 0 && runningAnim.rookPiece != 0) {
                pieces[runningAnim.rookPiece]?.let { drawable ->
                    val fromPos = topLeft(runningAnim.rookFrom)
                    val toPos = topLeft(runningAnim.rookTo)
                    val pos = Offset(
                        fromPos.x + (toPos.x - fromPos.x) * t,
                        fromPos.y + (toPos.y - fromPos.y) * t
                    )
                    drawPieceDrawable(drawable, pos, cell)
                }
            }
        }

        // Best move arrow (used in post-game analysis).
        if (bestMoveArrow != null && runningAnim == null) {
            drawArrow(
                from = center(bestMoveArrow.from),
                to = center(bestMoveArrow.to),
                cell = cell,
                isDark = mono.isDark
            )
        }

        // Move quality badge (used in post-game analysis).
        if (moveBadge != null && runningAnim == null) {
            val (badgeSq, quality) = moveBadge
            if (badgeSq in 0..63 && quality.badge.isNotEmpty()) {
                val sqTopLeft = topLeft(badgeSq)
                val bx = sqTopLeft.x + cell * 0.80f
                val by = sqTopLeft.y + cell * 0.20f
                val radius = cell * 0.185f
                badgeFillPaint.color = quality.color
                badgeRingPaint.strokeWidth = cell * 0.025f
                badgeTextPaint.textSize = cell * 0.19f
                drawIntoCanvas { canvas ->
                    val native = canvas.nativeCanvas
                    native.drawCircle(bx, by, radius, badgeFillPaint)
                    native.drawCircle(bx, by, radius, badgeRingPaint)
                    val ty = badgeTextPaint.descent() + badgeTextPaint.ascent()
                    native.drawText(quality.badge, bx, by - ty / 2f, badgeTextPaint)
                }
            }
        }

        // Coordinates along board edges.
        if (showCoordinates) {
            coordinateText.color = coordinateColor.toArgb()
            coordinateText.textSize = cell * 0.16f
            for (col in 0..7) {
                val file = if (flipped) 7 - col else col
                val fileLabel = ('a' + file).toString()
                drawIntoCanvas { canvas ->
                    coordinateText.textAlign = Paint.Align.RIGHT
                    canvas.nativeCanvas.drawText(
                        fileLabel,
                        (col + 1) * cell - cell * 0.06f,
                        size.height - cell * 0.07f,
                        coordinateText
                    )
                }
            }
            for (row in 0..7) {
                val rank = if (flipped) row + 1 else 8 - row
                val rankLabel = rank.toString()
                drawIntoCanvas { canvas ->
                    coordinateText.textAlign = Paint.Align.LEFT
                    canvas.nativeCanvas.drawText(
                        rankLabel,
                        cell * 0.06f,
                        row * cell + cell * 0.20f,
                        coordinateText
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawPieceDrawable(drawable: Drawable, topLeft: Offset, cell: Float) {
    val pad = cell * 0.06f
    drawable.setBounds(
        (topLeft.x + pad).toInt(),
        (topLeft.y + pad).toInt(),
        (topLeft.x + cell - pad).toInt(),
        (topLeft.y + cell - pad).toInt()
    )
    drawIntoCanvas { canvas -> drawable.draw(canvas.nativeCanvas) }
}

private fun DrawScope.drawArrow(from: Offset, to: Offset, cell: Float, isDark: Boolean) {
    val dx = to.x - from.x
    val dy = to.y - from.y
    val len = hypot(dx, dy)
    if (len < 1f) return
    val ux = dx / len
    val uy = dy / len
    val start = Offset(from.x + ux * cell * 0.12f, from.y + uy * cell * 0.12f)
    val headLen = cell * 0.34f
    val headHalfW = cell * 0.19f
    val shaftEnd = Offset(to.x - ux * headLen * 0.72f, to.y - uy * headLen * 0.72f)
    val base = Offset(to.x - ux * headLen, to.y - uy * headLen)
    val px = -uy * headHalfW
    val py = ux * headHalfW

    val headPath = Path().apply {
        moveTo(to.x, to.y)
        lineTo(base.x + px, base.y + py)
        lineTo(base.x - px, base.y - py)
        close()
    }

    val haloColor = if (isDark) Color.Black.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.7f)
    val fillColor = if (isDark) Color(0xCCDCDCDC) else Color(0xCC2E2E2E)

    drawLine(
        color = haloColor,
        start = start,
        end = shaftEnd,
        strokeWidth = cell * 0.17f,
        cap = StrokeCap.Round
    )
    drawPath(headPath, color = haloColor, style = Stroke(width = cell * 0.04f))

    drawLine(
        color = fillColor,
        start = start,
        end = shaftEnd,
        strokeWidth = cell * 0.115f,
        cap = StrokeCap.Round
    )
    drawPath(headPath, color = fillColor)
}
