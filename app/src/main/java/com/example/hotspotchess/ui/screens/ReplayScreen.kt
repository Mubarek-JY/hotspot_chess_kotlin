package com.example.hotspotchess.ui.screens

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.hotspotchess.core.EvalMath
import com.example.hotspotchess.core.Move
import com.example.hotspotchess.core.MoveQuality
import com.example.hotspotchess.core.Pos
import com.example.hotspotchess.data.AppSettings
import com.example.hotspotchess.data.SavedGame
import com.example.hotspotchess.game.GameAnalyzer
import com.example.hotspotchess.ui.board.BoardView
import com.example.hotspotchess.ui.board.EvalBarView
import com.example.hotspotchess.ui.board.EvalGraphView
import com.example.hotspotchess.ui.board.GraphPoint
import com.example.hotspotchess.ui.theme.AppTheme
import com.example.hotspotchess.ui.theme.Palette

/**
 * Post-Game Analysis Screen: horizontal eval bar, best-move arrow, Chess.com-style move-quality
 * badges (including top-right red `??` for blunders), interactive eval graph, and move-by-move controls.
 */
class ReplayScreenController(
    private val activity: Activity,
    private val p: Palette,
    private val settings: AppSettings,
    entry: SavedGame,
    private val onBack: () -> Unit
) {
    private val positions = ArrayList<Pos>()
    private val moves = ArrayList<Move?>()
    private val analyzer: GameAnalyzer

    private var ply = 0
    private var flipped = !entry.youWhite

    private lateinit var boardView: BoardView
    private lateinit var evalBarView: EvalBarView
    private lateinit var evalGraphView: EvalGraphView
    private lateinit var moveHeaderLabel: TextView
    private lateinit var evalDetailLabel: TextView
    private lateinit var summaryLabel: TextView
    private lateinit var reviewBtn: Button
    private lateinit var movesListBox: LinearLayout
    private lateinit var movesScroll: ScrollView
    private var lastAnalyzedError: String? = null

    init {
        var cur = Pos.start()
        positions.add(cur)
        moves.add(null)
        for (uci in entry.uciMoves) {
            val m = cur.uciToMove(uci) ?: break
            moves.add(m)
            cur = cur.apply(m)
            positions.add(cur)
        }
        ply = positions.lastIndex
        analyzer = GameAnalyzer(activity, entry, positions, entry.uciMoves)
    }

    fun buildView(): View {
        val boardSize = activity.resources.displayMetrics.widthPixels - AppTheme.dp(activity, 20)

        evalBarView = EvalBarView(activity)
        boardView = BoardView(activity).apply {
            boardPalette = settings.boardPalette
            showCoordinates = settings.showCoordinates
            animateMoves = false
            showLegalDots = false
            flipped = this@ReplayScreenController.flipped
            canMove = false
            premoveEnabled = false
        }
        evalGraphView = EvalGraphView(activity).apply {
            onSelectPly = { targetPly -> selectPly(targetPly) }
        }

        moveHeaderLabel = TextView(activity).apply {
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(p.textPrimary)
        }
        evalDetailLabel = TextView(activity).apply {
            textSize = 12.5f
            typeface = Typeface.MONOSPACE
            setTextColor(p.textSecondary)
            setPadding(0, AppTheme.dp(activity, 2), 0, 0)
        }
        summaryLabel = TextView(activity).apply {
            textSize = 12f
            setTextColor(p.textMuted)
            setPadding(0, AppTheme.dp(activity, 4), 0, 0)
        }

        reviewBtn = AppTheme.accentButton(activity, p, "Analyze Game") {
            if (analyzer.fullReviewRunning) {
                analyzer.stopFullReview()
                refreshAll()
            } else {
                startFullReview(forceRerun = analyzer.isFullyAnalyzed())
            }
        }

        val infoCardContent = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(moveHeaderLabel)
            addView(evalDetailLabel)
            addView(summaryLabel)
            val actionRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, AppTheme.dp(activity, 8), 0, 0)
                addView(reviewBtn, LinearLayout.LayoutParams(0, AppTheme.dp(activity, 42), 1.4f).apply {
                    rightMargin = AppTheme.dp(activity, 8)
                })
                addView(AppTheme.secondaryButton(activity, p, "Export PGN") {
                    HistoryListScreen.showPgnDialog(activity, p, analyzer.currentEntry())
                }, LinearLayout.LayoutParams(0, AppTheme.dp(activity, 42), 1f))
            }
            addView(actionRow)
        }

        movesListBox = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        movesScroll = ScrollView(activity).apply {
            addView(movesListBox, MATCH_PARENT, WRAP_CONTENT)
        }

        val navRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, AppTheme.dp(activity, 6), 0, 0)
        }
        fun navButton(label: String, onTap: () -> Unit, weight: Float = 1f) {
            navRow.addView(AppTheme.secondaryButton(activity, p, label, onTap).apply {
                minHeight = AppTheme.dp(activity, 44)
                minimumHeight = AppTheme.dp(activity, 44)
            }, LinearLayout.LayoutParams(0, AppTheme.dp(activity, 44), weight).apply {
                rightMargin = AppTheme.dp(activity, 5)
            })
        }
        navButton("|<", { selectPly(0) })
        navButton("<", { selectPly((ply - 1).coerceAtLeast(0)) })
        navButton(">", { selectPly((ply + 1).coerceAtMost(positions.lastIndex)) })
        navButton(">|", { selectPly(positions.lastIndex) })
        navRow.addView(AppTheme.secondaryButton(activity, p, "Flip") {
            flipped = !flipped
            boardView.flipped = flipped
            boardView.invalidate()
        }.apply {
            minHeight = AppTheme.dp(activity, 44)
            minimumHeight = AppTheme.dp(activity, 44)
        }, LinearLayout.LayoutParams(0, AppTheme.dp(activity, 44), 1f))

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.bg)
            setPadding(AppTheme.dp(activity, 10), AppTheme.dp(activity, 4), AppTheme.dp(activity, 10), AppTheme.dp(activity, 10))
            addView(AppTheme.toolbar(activity, p, "GAME ANALYSIS", "←") {
                close()
                onBack()
            })
            addView(evalBarView, LinearLayout.LayoutParams(boardSize, WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = AppTheme.dp(activity, 6)
            })
            addView(boardView, LinearLayout.LayoutParams(boardSize, boardSize).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = AppTheme.dp(activity, 8)
            })
            addView(evalGraphView, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = AppTheme.dp(activity, 8)
            })
            addView(AppTheme.card(activity, p, null, infoCardContent), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = AppTheme.dp(activity, 8)
            })
            addView(AppTheme.card(activity, p, "MOVES", movesScroll), LinearLayout.LayoutParams(MATCH_PARENT, AppTheme.dp(activity, 180)).apply {
                bottomMargin = AppTheme.dp(activity, 6)
            })
            addView(navRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }

        val page = AppTheme.scrollPage(activity, p, root)
        refreshAll()
        if (!analyzer.isFullyAnalyzed()) {
            analyzeCurrentPlyIfNeeded()
        }
        return page
    }

    fun close() {
        analyzer.close()
    }

    private fun selectPly(targetPly: Int) {
        val clamped = targetPly.coerceIn(0, positions.lastIndex)
        ply = clamped
        refreshAll()
        if (!analyzer.fullReviewRunning) {
            analyzeCurrentPlyIfNeeded()
        }
    }

    private fun analyzeCurrentPlyIfNeeded() {
        if (analyzer.plyEvals.getOrNull(ply) != null) return
        val requestedPly = ply
        analyzer.analyzeSinglePly(
            ply = requestedPly,
            onUpdate = {
                lastAnalyzedError = null
                refreshAll()
            },
            onError = { err ->
                lastAnalyzedError = err
                refreshAll()
            }
        )
    }

    private fun startFullReview(forceRerun: Boolean) {
        lastAnalyzedError = null
        analyzer.startFullReview(
            forceRerun = forceRerun,
            onProgress = { completed, total ->
                reviewBtn.text = "Stop ($completed/$total)"
                refreshAll()
            },
            onComplete = {
                lastAnalyzedError = null
                refreshAll()
            },
            onError = { err ->
                lastAnalyzedError = err
                refreshAll()
            }
        )
        refreshAll()
    }

    private fun refreshAll() {
        val currentPos = positions[ply]
        val playedMove = moves.getOrNull(ply)
        val quality = analyzer.moveQualityAt(ply)
        val currEval = analyzer.plyEvals.getOrNull(ply)
        val prevEval = if (ply > 0) analyzer.plyEvals.getOrNull(ply - 1) else null

        boardView.displayPosition = currentPos
        boardView.displayLastMove = playedMove
        boardView.setMoveBadge(playedMove?.to ?: -1, quality)
        val arrowMove = currEval?.bestMoveUci?.takeIf { it.isNotEmpty() }?.let { currentPos.uciToMove(it) }
        boardView.setBestMoveArrow(arrowMove)
        boardView.invalidate()

        // Eval bar
        if (currEval != null) {
            evalBarView.setEval(EvalMath.whiteWinProb(currEval), EvalMath.formatEval(currEval))
        } else {
            evalBarView.setEval(0.5f, "…")
        }

        // Eval graph
        val graphPoints = positions.indices.map { i ->
            val ev = analyzer.plyEvals.getOrNull(i)
            ev?.let { GraphPoint(EvalMath.whiteWinProb(it), analyzer.moveQualityAt(i)) }
        }
        evalGraphView.setData(positions.lastIndex, graphPoints, ply)

        // Header & detail
        val entry = analyzer.currentEntry()
        val playedSan = if (ply == 0) "Starting position" else {
            val moveNo = (ply - 1) / 2 + 1
            val sideDots = if ((ply - 1) % 2 == 0) "." else "..."
            val san = entry.sanMoves.getOrNull(ply - 1) ?: "?"
            val qTag = if (quality != null && quality.badge.isNotEmpty()) " ${quality.badge} (${quality.label})" else ""
            "Move $moveNo$sideDots $san$qTag"
        }
        moveHeaderLabel.text = playedSan

        evalDetailLabel.text = when {
            lastAnalyzedError != null -> "Stockfish unavailable: $lastAnalyzedError"
            currEval != null -> {
                val bestSan = if (currEval.bestMoveUci.isNotEmpty()) {
                    currentPos.uciToMove(currEval.bestMoveUci)?.let { currentPos.san(it) } ?: currEval.bestMoveUci
                } else "—"
                val missedHint = if (ply > 0 && quality != null && quality.badge.isNotEmpty() && prevEval != null && prevEval.bestMoveUci.isNotEmpty()) {
                    val prevPos = positions[ply - 1]
                    val prevBestSan = prevPos.uciToMove(prevEval.bestMoveUci)?.let { prevPos.san(it) } ?: prevEval.bestMoveUci
                    "  |  Best was $prevBestSan"
                } else ""
                val pvText = if (currEval.pvUci.isNotEmpty()) "  ·  ${currentPos.pvSan(currEval.pvUci, 4)}" else ""
                "Eval ${EvalMath.formatEval(currEval)} (d${currEval.depth}) · Next best $bestSan$missedHint$pvText"
            }
            else -> "Analyzing position…"
        }

        val qualityCounts = (1..positions.lastIndex).mapNotNull { analyzer.moveQualityAt(it) }
        val blunders = qualityCounts.count { it == MoveQuality.BLUNDER }
        val mistakes = qualityCounts.count { it == MoveQuality.MISTAKE }
        val inaccuracies = qualityCounts.count { it == MoveQuality.INACCURACY }
        val analyzedCount = analyzer.plyEvals.count { it != null }
        summaryLabel.text = if (analyzedCount > 1) {
            "Review: $blunders Blunder(s) ??  ·  $mistakes Mistake(s) ?  ·  $inaccuracies Inaccuracy ?!  ($analyzedCount/${positions.size} plies)"
        } else {
            "${entry.result}  ·  Tap Analyze Game for full move-by-move review & blunder detection"
        }

        if (!analyzer.fullReviewRunning) {
            reviewBtn.text = if (analyzer.isFullyAnalyzed()) "Re-run Review" else "Analyze Game"
        }

        rebuildMoveList(entry)
    }

    private fun rebuildMoveList(entry: SavedGame) {
        movesListBox.removeAllViews()
        if (entry.sanMoves.isEmpty()) {
            movesListBox.addView(AppTheme.label(activity, p, "No moves in this game.", 13f).apply { setTextColor(p.textMuted) })
            return
        }

        fun moveBadgeText(targetPly: Int, san: String): CharSequence {
            val q = analyzer.moveQualityAt(targetPly)
            return if (q != null && q.badge.isNotEmpty()) "$san ${q.badge}" else san
        }

        fun cell(targetPly: Int, san: String): TextView {
            val selected = (ply == targetPly)
            val q = analyzer.moveQualityAt(targetPly)
            return TextView(activity).apply {
                text = moveBadgeText(targetPly, san)
                textSize = 13.5f
                typeface = Typeface.MONOSPACE
                if (selected) setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
                setTextColor(
                    when {
                        q == MoveQuality.BLUNDER -> q.color
                        q == MoveQuality.MISTAKE -> q.color
                        q == MoveQuality.INACCURACY -> q.color
                        selected -> p.textPrimary
                        else -> p.textSecondary
                    }
                )
                setPadding(AppTheme.dp(activity, 8), AppTheme.dp(activity, 6), AppTheme.dp(activity, 8), AppTheme.dp(activity, 6))
                background = GradientDrawable().apply {
                    setColor(if (selected) p.chipSelectedBg else Color.TRANSPARENT)
                    if (selected) setStroke(AppTheme.dp(activity, 1), p.chipSelectedBorder)
                    cornerRadius = AppTheme.dp(activity, 4).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
                setOnClickListener { selectPly(targetPly) }
            }
        }

        var i = 0
        while (i < entry.sanMoves.size) {
            val num = i / 2 + 1
            val wSan = entry.sanMoves[i]
            val bSan = entry.sanMoves.getOrNull(i + 1)
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                if (num % 2 == 0) setBackgroundColor(p.surfaceAlt)
                addView(TextView(activity).apply {
                    text = "$num."
                    textSize = 12.5f
                    typeface = Typeface.MONOSPACE
                    setTextColor(p.textMuted)
                    gravity = Gravity.END
                    setPadding(AppTheme.dp(activity, 4), 0, AppTheme.dp(activity, 8), 0)
                }, LinearLayout.LayoutParams(AppTheme.dp(activity, 36), WRAP_CONTENT))
                addView(cell(i + 1, wSan))
                if (bSan != null) {
                    addView(cell(i + 2, bSan))
                } else {
                    addView(View(activity), LinearLayout.LayoutParams(0, 1, 1f))
                }
            }
            movesListBox.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            i += 2
        }
    }
}
