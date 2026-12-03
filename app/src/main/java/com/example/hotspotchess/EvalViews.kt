package com.example.hotspotchess

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.roundToInt

enum class MoveQuality(val badge: String, val label: String, val color: Int) {
    BEST("", "Best", 0xFF81B64C.toInt()),
    GOOD("", "Good", 0xFF96BC4B.toInt()),
    INACCURACY("?!", "Inaccuracy", 0xFFF0C15C.toInt()),
    MISTAKE("?", "Mistake", 0xFFE6912C.toInt()),
    BLUNDER("??", "Blunder", 0xFFCA3431.toInt())
}

data class GraphPoint(
    val winProb: Float,
    val quality: MoveQuality? = null
)

/** Horizontal Chess.com-style evaluation bar (White advantage on left, Black on right). */
class EvalBarView(ctx: Context) : View(ctx) {
    private var winProb = 0.5f
    private var scoreText = "0.00"
    private val density = resources.displayMetrics.density

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2B2926.toInt() }
    private val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF2F2F2.toInt() }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density
        color = 0xFF555555.toInt()
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textSize = 12f * density
    }
    private val rect = RectF()
    private val clipPath = Path()

    fun setEval(whiteWinProb: Float, text: String) {
        winProb = whiteWinProb.coerceIn(0f, 1f)
        scoreText = text
        invalidate()
    }

    override fun onMeasure(w: Int, h: Int) {
        val width = MeasureSpec.getSize(w)
        val height = (22f * density).roundToInt()
        setMeasuredDimension(width, height)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val r = 5f * density
        rect.set(0f, 0f, w, h)

        c.save()
        clipPath.reset()
        clipPath.addRoundRect(rect, r, r, Path.Direction.CW)
        c.clipPath(clipPath)

        c.drawRect(0f, 0f, w, h, bgPaint)
        val splitX = w * winProb
        c.drawRect(0f, 0f, splitX, h, whitePaint)

        val whiteAdvantage = winProb >= 0.5f
        textPaint.color = if (whiteAdvantage) 0xFF222222.toInt() else 0xFFF2F2F2.toInt()
        textPaint.textAlign = if (whiteAdvantage) Paint.Align.LEFT else Paint.Align.RIGHT
        val textY = h / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
        val pad = 8f * density
        val textX = if (whiteAdvantage) pad else w - pad
        c.drawText(scoreText, textX, textY, textPaint)
        c.restore()

        c.drawRoundRect(rect, r, r, borderPaint)
    }
}

/** Interactive evaluation graph across game plies; tap or drag to scrub through moves. */
class EvalGraphView(ctx: Context) : View(ctx) {
    var onSelectPly: ((Int) -> Unit)? = null

    private var totalPlies = 0
    private var points: List<GraphPoint?> = emptyList()
    private var selectedPly = 0
    private var lastDispatchedPly = -1
    private val density = resources.displayMetrics.density

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2B2926.toInt() }
    private val whiteAreaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF0EFEA.toInt()
        style = Paint.Style.FILL
    }
    private val curvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val midLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x66888888
        strokeWidth = density
    }
    private val cursorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF81B64C.toInt()
        strokeWidth = 1.8f * density
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density
        color = 0xFF555555.toInt()
    }
    private val rect = RectF()
    private val clipPath = Path()
    private val areaPath = Path()
    private val linePath = Path()

    fun setData(totalPlies: Int, points: List<GraphPoint?>, selectedPly: Int) {
        this.totalPlies = max(0, totalPlies)
        this.points = points
        this.selectedPly = selectedPly.coerceIn(0, this.totalPlies)
        invalidate()
    }

    fun setSelectedPly(ply: Int) {
        selectedPly = ply.coerceIn(0, totalPlies)
        invalidate()
    }

    override fun onMeasure(w: Int, h: Int) {
        val width = MeasureSpec.getSize(w)
        val height = (104f * density).roundToInt()
        setMeasuredDimension(width, height)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val radius = 6f * density
        val pad = 6f * density
        val chartW = (w - 2f * pad).coerceAtLeast(1f)
        val chartH = (h - 2f * pad).coerceAtLeast(1f)
        rect.set(0f, 0f, w, h)

        c.save()
        clipPath.reset()
        clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW)
        c.clipPath(clipPath)

        c.drawRect(0f, 0f, w, h, bgPaint)

        fun xAt(ply: Int): Float =
            if (totalPlies == 0) pad + chartW / 2f else pad + (ply.toFloat() / totalPlies) * chartW

        fun yAt(winProb: Float): Float = pad + (1f - winProb.coerceIn(0f, 1f)) * chartH

        // Draw filled White-advantage area for contiguous analyzed segments.
        val count = minOf(points.size, totalPlies + 1)
        var segStart = -1
        for (i in 0..count) {
            val pt = if (i < count) points[i] else null
            if (pt != null && segStart < 0) {
                segStart = i
            } else if (pt == null && segStart >= 0) {
                drawSegment(c, segStart, i - 1, pad + chartH, ::xAt, ::yAt)
                segStart = -1
            }
        }

        // Draw 50% equal evaluation midline above the fill so it stays visible.
        val midY = pad + chartH / 2f
        c.drawLine(0f, midY, w, midY, midLinePaint)

        // Draw blunder/mistake/inaccuracy markers.
        for (i in 0 until count) {
            val pt = points[i] ?: continue
            val q = pt.quality ?: continue
            if (q == MoveQuality.INACCURACY || q == MoveQuality.MISTAKE || q == MoveQuality.BLUNDER) {
                dotPaint.color = q.color
                c.drawCircle(xAt(i), yAt(pt.winProb), 3.5f * density, dotPaint)
            }
        }

        // Draw selected ply cursor line + dot.
        val cursorX = xAt(selectedPly)
        c.drawLine(cursorX, 0f, cursorX, h, cursorPaint)
        points.getOrNull(selectedPly)?.let { pt ->
            val cy = yAt(pt.winProb)
            dotPaint.color = 0xFF81B64C.toInt()
            c.drawCircle(cursorX, cy, 4.8f * density, dotPaint)
            dotPaint.color = Color.WHITE
            c.drawCircle(cursorX, cy, 2.2f * density, dotPaint)
        }

        c.restore()
        c.drawRoundRect(rect, radius, radius, borderPaint)
    }

    private fun drawSegment(
        c: Canvas,
        start: Int,
        end: Int,
        bottomY: Float,
        xAt: (Int) -> Float,
        yAt: (Float) -> Float
    ) {
        val first = points[start] ?: return
        areaPath.reset()
        linePath.reset()
        val x0 = xAt(start)
        val y0 = yAt(first.winProb)
        if (start == end) {
            val left = (x0 - 2f * density).coerceAtLeast(0f)
            val right = (x0 + 2f * density).coerceAtMost(width.toFloat())
            c.drawRect(left, y0, right, bottomY, whiteAreaPaint)
            return
        }
        areaPath.moveTo(x0, bottomY)
        areaPath.lineTo(x0, y0)
        linePath.moveTo(x0, y0)
        for (i in (start + 1)..end) {
            val pt = points[i] ?: continue
            val x = xAt(i)
            val y = yAt(pt.winProb)
            areaPath.lineTo(x, y)
            linePath.lineTo(x, y)
        }
        areaPath.lineTo(xAt(end), bottomY)
        areaPath.close()
        c.drawPath(areaPath, whiteAreaPaint)
        c.drawPath(linePath, curvePaint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (totalPlies <= 0) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                lastDispatchedPly = -1
                dispatchPlyForX(e.x)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                dispatchPlyForX(e.x)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                performClick()
                return true
            }
        }
        return super.onTouchEvent(e)
    }

    override fun performClick(): Boolean = super.performClick()

    private fun dispatchPlyForX(rawX: Float) {
        val pad = 6f * density
        val chartW = (width - 2f * pad).coerceAtLeast(1f)
        val fraction = ((rawX - pad) / chartW).coerceIn(0f, 1f)
        val ply = (fraction * totalPlies).roundToInt().coerceIn(0, totalPlies)
        if (ply != lastDispatchedPly) {
            lastDispatchedPly = ply
            onSelectPly?.invoke(ply)
        }
    }
}
