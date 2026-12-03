package com.example.hotspotchess.ui.board

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.example.hotspotchess.core.Game
import com.example.hotspotchess.core.KING
import com.example.hotspotchess.core.Move
import com.example.hotspotchess.core.MoveQuality
import com.example.hotspotchess.core.PAWN
import com.example.hotspotchess.core.Pos
import com.example.hotspotchess.core.QUEEN
import com.example.hotspotchess.core.applyPremoveBoard
import com.example.hotspotchess.core.premoveTargets
import com.example.hotspotchess.data.BoardPalette
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Draws the board with plain Canvas calls (no image assets, no libraries). */
class BoardView(ctx: Context) : View(ctx) {
    var game: Game = Game()
    var flipped = false
    var myWhite = true
    var displayPosition: Pos? = null
    var displayLastMove: Move? = null
    var canMove = false
    var premoveEnabled = false
    var boardPalette: BoardPalette = BoardPalette.SLATE
    var showCoordinates = true
    var animateMoves = true
    var showLegalDots = true
    var onMove: ((Int, Int) -> Unit)? = null
    var onPremove: ((Int, Int, Int) -> Unit)? = null
    var onClearPremoves: (() -> Unit)? = null

    private var selected = -1
    private var premoves: List<Move> = emptyList()
    private var targets: List<Int> = emptyList()
    private var bestMoveArrow: Move? = null
    private var badgeSquare: Int = -1
    private var badgeQuality: MoveQuality? = null

    private var animMove: Move? = null
    private var animPiece: Int = 0
    private var animRookFrom: Int = -1
    private var animRookTo: Int = -1
    private var animRookPiece: Int = 0
    private var animProgress: Float = 1f
    private var moveAnimator: ValueAnimator? = null

    private val sq = Paint()
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x88D0D0D0.toInt() }
    private val premoveDot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x668D8170 }
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCC7CB342.toInt()
        strokeCap = Paint.Cap.ROUND
    }
    private val arrowHead = Path()
    private val coordPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val badgeFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val badgeRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
    }
    private val badgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = Color.WHITE
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val pieceDrawables: Map<Int, Drawable> = ChessPieces.loadAll(ctx)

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

    /** Displays a Chess.com-style move quality badge (e.g. red ?? for blunder) at the top-right of [square]. */
    fun setMoveBadge(square: Int, quality: MoveQuality?) {
        badgeSquare = square
        badgeQuality = quality
        invalidate()
    }

    fun animateMove(m: Move, pos: Pos = game.pos) {
        if (!animateMoves) {
            cancelAnimation()
            invalidate()
            return
        }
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
        coordPaint.textSize = cell * 0.21f
        val shown = displayPosition ?: game.pos
        val showPreview = displayPosition == null && !canMove && premoveEnabled && premoves.isNotEmpty()
        val shownBoard = if (showPreview) previewBoard() else shown.b
        val premoveSquares = if (showPreview) premoves.flatMap { listOf(it.from, it.to) }.toSet() else emptySet()
        val last = displayLastMove ?: if (displayPosition == null) game.last else null
        val checkedKing = if (shown.inCheck()) shown.kingSq(shown.white) else -1
        val activeAnim = if (!showPreview && displayPosition == null) animMove else null
        val slate = boardPalette == BoardPalette.SLATE

        for (row in 0..7) for (col in 0..7) {
            val file = if (flipped) 7 - col else col
            val rank = if (flipped) row else 7 - row
            val i = rank * 8 + file
            val x = col * cell
            val y = row * cell
            val isDarkSq = (file + rank) % 2 == 0
            sq.color = if (isDarkSq) boardPalette.darkSquare else boardPalette.lightSquare
            c.drawRect(x, y, x + cell, y + cell, sq)
            if (last != null && i == last.from) {
                sq.color = if (slate) 0xFF58634E.toInt() else 0x55FFEB3B
                c.drawRect(x, y, x + cell, y + cell, sq)
            }
            if (last != null && i == last.to) {
                sq.color = if (slate) 0xFF76733E.toInt() else 0x66FFEB3B
                c.drawRect(x, y, x + cell, y + cell, sq)
            }
            if (i == checkedKing) {
                sq.color = 0xAA9F5757.toInt()
                c.drawRect(x, y, x + cell, y + cell, sq)
            }
            if (i in premoveSquares) {
                sq.color = 0x778D8170
                c.drawRect(x, y, x + cell, y + cell, sq)
            }
            if (i == selected) {
                sq.color = if (canMove) 0x887A8A68.toInt() else 0x888A6F60.toInt()
                c.drawRect(x, y, x + cell, y + cell, sq)
            }
            if (showCoordinates) {
                val oppositeSq = if (isDarkSq) boardPalette.lightSquare else boardPalette.darkSquare
                coordPaint.color = if (slate) 0xAACCCCCC.toInt() else oppositeSq
                if (col == 0) {
                    coordPaint.textAlign = Paint.Align.LEFT
                    c.drawText("${rank + 1}", x + cell * 0.06f, y + cell * 0.24f, coordPaint)
                }
                if (row == 7) {
                    coordPaint.textAlign = Paint.Align.RIGHT
                    c.drawText("${'a' + file}", x + cell * 0.94f, y + cell * 0.94f, coordPaint)
                }
            }
            val p = shownBoard[i]
            val hiddenForAnim = activeAnim != null && (i == activeAnim.to || i == animRookTo)
            if (p != 0 && !hiddenForAnim) {
                drawPiece(c, p, x + cell / 2, y + cell / 2, cell)
            }
            if (showLegalDots && i in targets) {
                c.drawCircle(x + cell / 2, y + cell / 2, cell * 0.14f, if (canMove) dot else premoveDot)
            }
        }
        if (activeAnim != null) {
            val (fx, fy) = squareCenter(activeAnim.from, cell)
            val (tx, ty) = squareCenter(activeAnim.to, cell)
            drawPiece(c, animPiece, fx + (tx - fx) * animProgress, fy + (ty - fy) * animProgress, cell)
            if (animRookFrom >= 0 && animRookTo >= 0 && animRookPiece != 0) {
                val (rfx, rfy) = squareCenter(animRookFrom, cell)
                val (rtx, rty) = squareCenter(animRookTo, cell)
                drawPiece(c, animRookPiece, rfx + (rtx - rfx) * animProgress, rfy + (rty - rfy) * animProgress, cell)
            }
        }
        val arrow = bestMoveArrow
        if (arrow != null && activeAnim == null) {
            drawArrow(c, arrow.from, arrow.to, cell)
        }
        val q = badgeQuality
        if (q != null && q.badge.isNotEmpty() && badgeSquare in 0..63 && activeAnim == null) {
            drawSquareBadge(c, badgeSquare, q, cell)
        }
    }

    private fun drawSquareBadge(c: Canvas, square: Int, quality: MoveQuality, cell: Float) {
        val file = square % 8
        val rank = square / 8
        val col = if (flipped) 7 - file else file
        val row = if (flipped) rank else 7 - rank
        val bx = col * cell + cell * 0.80f
        val by = row * cell + cell * 0.20f
        val radius = cell * 0.19f
        badgeFill.color = quality.color
        badgeRing.strokeWidth = cell * 0.025f
        c.drawCircle(bx, by, radius, badgeFill)
        c.drawCircle(bx, by, radius, badgeRing)
        badgeText.textSize = cell * 0.20f
        val ty = badgeText.descent() + badgeText.ascent()
        c.drawText(quality.badge, bx, by - ty / 2f, badgeText)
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

    private fun drawPiece(c: Canvas, piece: Int, cx: Float, cy: Float, cell: Float) {
        val drawable = pieceDrawables[piece] ?: return
        val halfSize = (cell * 0.47f).roundToInt()
        val left = cx.roundToInt() - halfSize
        val top = cy.roundToInt() - halfSize
        drawable.setBounds(left, top, left + halfSize * 2, top + halfSize * 2)
        drawable.draw(c)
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
