package com.example.hotspotchess

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.abs
import kotlin.math.hypot

/** Draws the board with plain Canvas calls (no image assets, no libraries). */
class BoardView(ctx: Context) : View(ctx) {
    var game: Game = Game()
    var flipped = false
    var myWhite = true
    var displayPosition: Pos? = null
    var displayLastMove: Move? = null
    var canMove = false
    var premoveEnabled = false
    var onMove: ((Int, Int) -> Unit)? = null
    var onPremove: ((Int, Int, Int) -> Unit)? = null
    var onClearPremoves: (() -> Unit)? = null

    private var selected = -1
    private var premoves: List<Move> = emptyList()
    private var targets: List<Int> = emptyList()
    private var bestMoveArrow: Move? = null

    private var animMove: Move? = null
    private var animPiece: Int = 0
    private var animRookFrom: Int = -1
    private var animRookTo: Int = -1
    private var animRookPiece: Int = 0
    private var animProgress: Float = 1f
    private var moveAnimator: ValueAnimator? = null

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        style = Paint.Style.STROKE
        color = Color.BLACK
    }
    private val sq = Paint()
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66000000 }
    private val premoveDot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66D32F2F }
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCC66BB6A.toInt()
        strokeCap = Paint.Cap.ROUND
    }
    private val arrowHead = Path()

    // VS15 requests text presentation so Android does not substitute a black emoji.
    private val glyph = arrayOf("", "♟︎", "♞︎", "♝︎", "♜︎", "♛︎", "♚︎")

    fun refresh() {
        selected = -1
        targets = emptyList()
        invalidate()
    }

    fun setPremoves(list: List<Move>) {
        cancelAnimation()
        premoves = list.toList()
        invalidate()
    }

    fun clearPremoves() {
        premoves = emptyList()
        selected = -1
        targets = emptyList()
        invalidate()
    }

    fun setBestMoveArrow(move: Move?) {
        bestMoveArrow = move
        invalidate()
    }

    fun animateMove(m: Move, pos: Pos = game.pos) {
        cancelAnimation()
        val movedPiece = pos.b[m.to]
        if (movedPiece == 0) return
        animMove = m
        animPiece = movedPiece
        if (abs(movedPiece) == KING && abs(m.to - m.from) == 2) {
            val rankBase = (m.to / 8) * 8
            if (m.to > m.from) {
                animRookFrom = rankBase + 7
                animRookTo = m.to - 1
            } else {
                animRookFrom = rankBase
                animRookTo = m.to + 1
            }
            animRookPiece = pos.b[animRookTo]
        } else {
            animRookFrom = -1
            animRookTo = -1
            animRookPiece = 0
        }
        animProgress = 0f
        val animator = ValueAnimator.ofFloat(0f, 1f)
        moveAnimator = animator
        animator.apply {
            duration = 150L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                animProgress = it.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (moveAnimator === animation) {
                        moveAnimator = null
                        animMove = null
                        animRookFrom = -1
                        animRookTo = -1
                        animProgress = 1f
                        invalidate()
                    }
                }
            })
            start()
        }
    }

    fun cancelAnimation() {
        moveAnimator?.cancel()
        moveAnimator = null
        animMove = null
        animRookFrom = -1
        animRookTo = -1
        animProgress = 1f
    }

    override fun onDetachedFromWindow() {
        cancelAnimation()
        super.onDetachedFromWindow()
    }

    private fun previewBoard(): IntArray {
        var b = game.pos.b
        for (m in premoves) b = applyPremoveBoard(b, m, myWhite)
        return b
    }

    override fun onMeasure(w: Int, h: Int) {
        val s = MeasureSpec.getSize(w)
        setMeasuredDimension(s, s)
    }

    override fun onDraw(c: Canvas) {
        val cell = width / 8f
        fill.textSize = cell * 0.8f
        outline.textSize = cell * 0.8f
        outline.strokeWidth = cell * 0.03f
        val textY = fill.descent() + fill.ascent()
        val shown = displayPosition ?: game.pos
        val showPreview = displayPosition == null && !canMove && premoveEnabled && premoves.isNotEmpty()
        val shownBoard = if (showPreview) previewBoard() else shown.b
        val premoveSquares = if (showPreview) premoves.flatMap { listOf(it.from, it.to) }.toSet() else emptySet()
        val last = displayLastMove ?: if (displayPosition == null) game.last else null
        val checkedKing = if (shown.inCheck()) shown.kingSq(shown.white) else -1
        val activeAnim = if (!showPreview && displayPosition == null) animMove else null
        for (row in 0..7) for (col in 0..7) {
            val file = if (flipped) 7 - col else col
            val rank = if (flipped) row else 7 - row
            val i = rank * 8 + file
            val x = col * cell
            val y = row * cell
            sq.color = if ((file + rank) % 2 == 0) 0xFFB58863.toInt() else 0xFFF0D9B5.toInt()
            c.drawRect(x, y, x + cell, y + cell, sq)
            if (i == checkedKing) {
                sq.color = 0x88FF7777.toInt()
                c.drawRect(x, y, x + cell, y + cell, sq)
            }
            if (last != null && (i == last.from || i == last.to)) {
                sq.color = 0x66FFEB3B
                c.drawRect(x, y, x + cell, y + cell, sq)
            }
            if (i in premoveSquares) {
                sq.color = 0x77EF5350.toInt()
                c.drawRect(x, y, x + cell, y + cell, sq)
            }
            if (i == selected) {
                sq.color = if (canMove) 0x8800C853.toInt() else 0x88FF7043.toInt()
                c.drawRect(x, y, x + cell, y + cell, sq)
            }
            val p = shownBoard[i]
            val hiddenForAnim = activeAnim != null && (i == activeAnim.to || i == animRookTo)
            if (p != 0 && !hiddenForAnim) {
                drawPiece(c, p, x + cell / 2, y + cell / 2, textY)
            }
            if (i in targets) {
                c.drawCircle(x + cell / 2, y + cell / 2, cell * 0.14f, if (canMove) dot else premoveDot)
            }
        }
        if (activeAnim != null) {
            val (fx, fy) = squareCenter(activeAnim.from, cell)
            val (tx, ty) = squareCenter(activeAnim.to, cell)
            drawPiece(c, animPiece, fx + (tx - fx) * animProgress, fy + (ty - fy) * animProgress, textY)
            if (animRookFrom >= 0 && animRookTo >= 0 && animRookPiece != 0) {
                val (rfx, rfy) = squareCenter(animRookFrom, cell)
                val (rtx, rty) = squareCenter(animRookTo, cell)
                drawPiece(c, animRookPiece, rfx + (rtx - rfx) * animProgress, rfy + (rty - rfy) * animProgress, textY)
            }
        }
        val arrow = bestMoveArrow
        if (arrow != null && activeAnim == null) {
            drawArrow(c, arrow.from, arrow.to, cell)
        }
    }

    private fun drawArrow(c: Canvas, from: Int, to: Int, cell: Float) {
        val (fx, fy) = squareCenter(from, cell)
        val (tx, ty) = squareCenter(to, cell)
        val dx = tx - fx
        val dy = ty - fy
        val len = hypot(dx, dy)
        if (len < 1f) return
        val ux = dx / len
        val uy = dy / len
        val headLen = cell * 0.34f
        val headHalfW = cell * 0.20f
        val shaftEndX = tx - ux * headLen * 0.7f
        val shaftEndY = ty - uy * headLen * 0.7f

        arrowPaint.style = Paint.Style.STROKE
        arrowPaint.strokeWidth = cell * 0.14f
        c.drawLine(fx, fy, shaftEndX, shaftEndY, arrowPaint)

        val baseX = tx - ux * headLen
        val baseY = ty - uy * headLen
        val px = -uy * headHalfW
        val py = ux * headHalfW
        arrowHead.reset()
        arrowHead.moveTo(tx, ty)
        arrowHead.lineTo(baseX + px, baseY + py)
        arrowHead.lineTo(baseX - px, baseY - py)
        arrowHead.close()
        arrowPaint.style = Paint.Style.FILL
        c.drawPath(arrowHead, arrowPaint)
    }

    private fun squareCenter(square: Int, cell: Float): Pair<Float, Float> {
        val file = square % 8
        val rank = square / 8
        val col = if (flipped) 7 - file else file
        val row = if (flipped) rank else 7 - rank
        return (col + 0.5f) * cell to (row + 0.5f) * cell
    }

    private fun drawPiece(c: Canvas, piece: Int, cx: Float, cy: Float, textY: Float) {
        val lightPiece = piece > 0
        fill.color = if (lightPiece) Color.WHITE else Color.BLACK
        // Draw the contrasting edge first; painting it after the fill can
        // overwhelm the thin chess glyphs on high-density displays.
        outline.color = if (lightPiece) Color.BLACK else Color.WHITE
        val y = cy - textY / 2
        c.drawText(glyph[abs(piece)], cx, y, outline)
        c.drawText(glyph[abs(piece)], cx, y, fill)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_UP) {
            performClick()
            tap(e.x, e.y)
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    private fun tap(px: Float, py: Float) {
        val cell = width / 8f
        val col = (px / cell).toInt().coerceIn(0, 7)
        val row = (py / cell).toInt().coerceIn(0, 7)
        val file = if (flipped) 7 - col else col
        val rank = if (flipped) row else 7 - row
        val i = rank * 8 + file
        if (!canMove) {
            if (!premoveEnabled) return
            tapPremove(i)
            return
        }
        val p = game.pos.b[i]
        if (selected >= 0 && i in targets) {
            val from = selected
            selected = -1
            targets = emptyList()
            invalidate()
            onMove?.invoke(from, i)
        } else if (p != 0 && (p > 0) == game.pos.white) {
            selected = i
            targets = game.legalMoves(i).map { it.to }.distinct()
            invalidate()
        } else {
            selected = -1
            targets = emptyList()
            invalidate()
        }
    }

    private fun tapPremove(square: Int) {
        val board = previewBoard()
        val piece = board[square]
        val belongsToMe = piece != 0 && (piece > 0) == myWhite
        if (selected >= 0) {
            when {
                square == selected -> {
                    selected = -1
                    targets = emptyList()
                    invalidate()
                }
                square in targets -> {
                    val from = selected
                    val promoRank = if (myWhite) 7 else 0
                    val promo = if (abs(board[from]) == PAWN && square / 8 == promoRank) QUEEN else 0
                    selected = -1
                    targets = emptyList()
                    onPremove?.invoke(from, square, promo)
                }
                belongsToMe -> {
                    selected = square
                    targets = premoveTargets(board, square, myWhite)
                    invalidate()
                }
                else -> {
                    selected = -1
                    targets = emptyList()
                    if (premoves.isNotEmpty()) onClearPremoves?.invoke() else invalidate()
                }
            }
            return
        }
        if (belongsToMe) {
            selected = square
            targets = premoveTargets(board, square, myWhite)
            invalidate()
        } else if (premoves.isNotEmpty()) {
            onClearPremoves?.invoke()
        }
    }
}
