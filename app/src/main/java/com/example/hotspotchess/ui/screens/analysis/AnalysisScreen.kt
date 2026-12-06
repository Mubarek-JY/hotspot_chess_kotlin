package com.example.hotspotchess.ui.screens.analysis

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.hotspotchess.core.AnalysisResult
import com.example.hotspotchess.core.EvalMath
import com.example.hotspotchess.core.Move
import com.example.hotspotchess.core.MoveQuality
import com.example.hotspotchess.core.Pos
import com.example.hotspotchess.data.AppSettings
import com.example.hotspotchess.data.GameHistoryStore
import com.example.hotspotchess.data.SavedGame
import com.example.hotspotchess.engine.StockfishClient
import com.example.hotspotchess.game.GameAnalyzer
import com.example.hotspotchess.ui.components.BorderedButton
import com.example.hotspotchess.ui.components.DetailTopBar
import com.example.hotspotchess.ui.components.EmptyState
import com.example.hotspotchess.ui.components.Panel
import com.example.hotspotchess.ui.components.PgnExportDialog
import com.example.hotspotchess.ui.components.SectionLabel
import com.example.hotspotchess.ui.formatDate
import com.example.hotspotchess.ui.outcomeLabel
import com.example.hotspotchess.ui.screens.game.ChessBoard
import com.example.hotspotchess.ui.theme.BlunderRed
import com.example.hotspotchess.ui.theme.InaccuracyAmber
import com.example.hotspotchess.ui.theme.MistakeOrange
import com.example.hotspotchess.ui.theme.MonoFont
import com.example.hotspotchess.ui.theme.MonoTheme
import kotlin.math.roundToInt

private class Replay(val entry: SavedGame, val positions: List<Pos>, val moves: List<Move?>)

private fun buildReplay(entry: SavedGame): Replay {
    val positions = ArrayList<Pos>()
    val moves = ArrayList<Move?>()
    var pos = Pos.start()
    positions.add(pos)
    moves.add(null)
    for (uci in entry.uciMoves) {
        val move = pos.uciToMove(uci) ?: break
        moves.add(move)
        pos = pos.apply(move)
        positions.add(pos)
    }
    return Replay(entry, positions, moves)
}

@Composable
fun AnalysisScreen(
    gameId: Long,
    settings: AppSettings,
    onAnalysisSaved: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val game = remember(gameId) { GameHistoryStore.load(context).firstOrNull { it.id == gameId } }

    if (game == null) {
        Column(
            modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp)
        ) {
            DetailTopBar(title = "Analysis", onBack = onBack)
            Spacer(Modifier.height(20.dp))
            Panel(contentPadding = PaddingValues(0.dp)) {
                EmptyState(title = "Game not found")
            }
        }
        return
    }

    val replay = remember(game.id) { buildReplay(game) }
    val engineAvailable = remember { StockfishClient.isAvailable(context) }
    val analyzer = remember(game.id) {
        GameAnalyzer(context.applicationContext, game, replay.positions, game.uciMoves)
    }
    DisposableEffect(analyzer) {
        onDispose { analyzer.close() }
    }

    var entry by remember { mutableStateOf(game) }
    var ply by remember { mutableIntStateOf(replay.positions.lastIndex) }
    var flipped by remember { mutableStateOf(!game.youWhite) }
    var version by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var progressText by remember { mutableStateOf("Stop") }
    var error by remember { mutableStateOf<String?>(null) }
    var showExportPgn by remember { mutableStateOf(false) }

    // Read version so engine callbacks trigger recomposition.
    @Suppress("UNUSED_VARIABLE")
    val frame = version

    LaunchedEffect(ply, engineAvailable, running) {
        if (!engineAvailable || running) return@LaunchedEffect
        if (analyzer.plyEvals.getOrNull(ply) != null || error != null) return@LaunchedEffect
        analyzer.analyzeSinglePly(
            ply = ply,
            onUpdate = { version++ },
            onError = { message ->
                error = message
                version++
            }
        )
    }

    val currentPos = replay.positions[ply]
    val currentMove = replay.moves.getOrNull(ply)
    val currentEval = analyzer.plyEvals.getOrNull(ply)
    val prevEval = if (ply > 0) analyzer.plyEvals.getOrNull(ply - 1) else null
    val quality = analyzer.moveQualityAt(ply)
    val whiteProb = currentEval?.let { EvalMath.whiteWinProb(it) } ?: 0.5f
    val bestArrowMove = remember(currentPos, currentEval) {
        currentEval?.bestMoveUci?.takeIf { it.isNotEmpty() }?.let { currentPos.uciToMove(it) }
    }
    val moveBadge = if (currentMove != null && quality != null && quality.badge.isNotEmpty()) {
        currentMove.to to quality
    } else null

    val movesRows = remember(entry.sanMoves) {
        entry.sanMoves.chunked(2).mapIndexed { index, pair -> index + 1 to pair }
    }
    val moveListState = rememberLazyListState()
    LaunchedEffect(ply, movesRows.size) {
        if (ply > 0 && movesRows.isNotEmpty()) {
            val rowIndex = ((ply - 1) / 2).coerceIn(0, movesRows.lastIndex)
            moveListState.animateScrollToItem(rowIndex)
        }
    }

    val evalPoints = replay.positions.indices.map { i ->
        analyzer.plyEvals.getOrNull(i)?.let { ev ->
            EvalGraphPoint(EvalMath.whiteWinProb(ev), analyzer.moveQualityAt(i))
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
    ) {
        DetailTopBar(title = "Analysis", onBack = onBack)
        Text(
            text = "${entry.opponent} · ${formatDate(entry.timestamp)} · ${entry.outcomeLabel()}",
            style = MaterialTheme.typography.bodySmall,
            color = MonoTheme.colors.textMuted,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
        Spacer(Modifier.height(8.dp))

        EvalStrip(whiteProb = whiteProb, text = currentEval?.let { EvalMath.formatEval(it) } ?: "…")
        Spacer(Modifier.height(8.dp))

        ChessBoard(
            board = currentPos.b.toList(),
            flipped = flipped,
            selected = null,
            targets = emptyList(),
            lastMove = currentMove,
            checkSquare = if (currentPos.inCheck()) currentPos.kingSq(currentPos.white) else -1,
            showCoordinates = settings.showCoordinates,
            showLegalDots = false,
            animateMoves = false,
            bestMoveArrow = bestArrowMove,
            moveBadge = moveBadge,
            onSquareTap = {},
            modifier = Modifier.padding(horizontal = 6.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BorderedButton("|<", { ply = 0 }, Modifier.weight(1f), enabled = ply > 0)
            BorderedButton("<", { ply = (ply - 1).coerceAtLeast(0) }, Modifier.weight(1f), enabled = ply > 0)
            BorderedButton(
                ">",
                { ply = (ply + 1).coerceAtMost(replay.positions.lastIndex) },
                Modifier.weight(1f),
                enabled = ply < replay.positions.lastIndex
            )
            BorderedButton(
                ">|",
                { ply = replay.positions.lastIndex },
                Modifier.weight(1f),
                enabled = ply < replay.positions.lastIndex
            )
            BorderedButton("Flip", { flipped = !flipped }, Modifier.weight(1f))
        }

        if (replay.positions.size > 1) {
            EvalGraph(
                totalPlies = replay.positions.lastIndex,
                points = evalPoints,
                selectedPly = ply,
                onSelectPly = { ply = it }
            )
            Spacer(Modifier.height(10.dp))
        }

        Panel(contentPadding = PaddingValues(14.dp)) {
            Text(
                text = moveHeader(entry, ply, quality),
                style = MaterialTheme.typography.titleMedium,
                color = qualityColor(quality) ?: MonoTheme.colors.textPrimary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = when {
                    error != null -> "Stockfish unavailable: $error"
                    currentEval != null -> evalDetail(
                        pos = currentPos,
                        eval = currentEval,
                        prevPos = if (ply > 0) replay.positions[ply - 1] else null,
                        prevEval = prevEval,
                        quality = quality
                    )
                    engineAvailable -> "Analysing position…"
                    else -> "Not analysed"
                },
                fontFamily = MonoFont,
                style = MaterialTheme.typography.bodySmall,
                color = MonoTheme.colors.textSecondary
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = summary(analyzer, entry, replay.positions.size),
                style = MaterialTheme.typography.bodySmall,
                color = MonoTheme.colors.textMuted
            )
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (engineAvailable) {
                    BorderedButton(
                        text = when {
                            running -> progressText
                            analyzer.isFullyAnalyzed() -> "Re-run review"
                            else -> "Analyse game"
                        },
                        onClick = {
                            if (running) {
                                analyzer.stopFullReview()
                                running = false
                                progressText = "Stop"
                                version++
                            } else {
                                error = null
                                running = true
                                progressText = "Stop (0/${replay.positions.size})"
                                analyzer.startFullReview(
                                    forceRerun = analyzer.isFullyAnalyzed(),
                                    onProgress = { completed, total ->
                                        progressText = "Stop ($completed/$total)"
                                        version++
                                    },
                                    onComplete = { updated ->
                                        entry = updated
                                        running = false
                                        progressText = "Stop"
                                        onAnalysisSaved()
                                        version++
                                    },
                                    onError = { message ->
                                        error = message
                                        running = false
                                        progressText = "Stop"
                                        version++
                                    }
                                )
                            }
                        },
                        modifier = Modifier.weight(1.3f)
                    )
                }
                BorderedButton(
                    text = "Export PGN",
                    onClick = { showExportPgn = true },
                    modifier = Modifier.weight(1f)
                )
            }
            if (!engineAvailable) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = StockfishClient.unavailableReason(context) ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MonoTheme.colors.textMuted
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        SectionLabel("Moves")
        Spacer(Modifier.height(8.dp))
        Panel(contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
            if (movesRows.isEmpty()) {
                Text(
                    "No moves",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MonoTheme.colors.textMuted,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                LazyColumn(
                    state = moveListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                ) {
                    items(movesRows, key = { it.first }) { (number, sanMoves) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "$number.",
                                fontFamily = MonoFont,
                                style = MaterialTheme.typography.bodySmall,
                                color = MonoTheme.colors.textMuted,
                                modifier = Modifier.width(34.dp)
                            )
                            sanMoves.forEachIndexed { index, san ->
                                val movePly = (number - 1) * 2 + index + 1
                                val selected = movePly == ply
                                val moveQuality = analyzer.moveQualityAt(movePly)
                                Text(
                                    text = if (moveQuality?.badge?.isNotEmpty() == true) "$san ${moveQuality.badge}" else san,
                                    fontFamily = MonoFont,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = qualityColor(moveQuality)
                                        ?: if (selected) MonoTheme.colors.textPrimary else MonoTheme.colors.textSecondary,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { ply = movePly }
                                        .background(if (selected) MonoTheme.colors.surfaceAlt else Color.Transparent)
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                            if (sanMoves.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(32.dp))
    }

    if (showExportPgn) {
        PgnExportDialog(
            game = entry,
            onDismiss = { showExportPgn = false }
        )
    }
}

private data class EvalGraphPoint(
    val winProb: Float,
    val quality: MoveQuality? = null
)

@Composable
private fun EvalStrip(whiteProb: Float, text: String) {
    val mono = MonoTheme.colors
    val whiteSide = Color(0xFFF2F2F2)
    val blackSide = Color(0xFF1E1E1E)
    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .height(12.dp)
                .background(blackSide)
                .border(1.dp, mono.textMuted.copy(alpha = 0.6f))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(whiteProb.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(whiteSide)
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = text,
            fontFamily = MonoFont,
            style = MaterialTheme.typography.bodySmall,
            color = mono.textSecondary,
            modifier = Modifier.align(Alignment.End)
        )
    }
}

@Composable
private fun EvalGraph(
    totalPlies: Int,
    points: List<EvalGraphPoint?>,
    selectedPly: Int,
    onSelectPly: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val mono = MonoTheme.colors
    val currentOnSelectPly by rememberUpdatedState(onSelectPly)
    val bgColor = Color(0xFF1E1E1E)
    val whiteAreaColor = Color(0xFFEDEDEB)
    val lineColor = Color(0xFFFFFFFF)
    val midLineColor = Color(0x668A8A8A)
    val cursorColor = if (mono.isDark) Color(0xFFE0E0E0) else Color(0xFF0A0A0A)
    val padPx = with(LocalDensity.current) { 6.dp.toPx() }

    fun dispatchX(x: Float, width: Float) {
        if (totalPlies <= 0 || width <= 0f) return
        val chartW = (width - 2f * padPx).coerceAtLeast(1f)
        val fraction = ((x - padPx) / chartW).coerceIn(0f, 1f)
        val targetPly = (fraction * totalPlies).roundToInt().coerceIn(0, totalPlies)
        currentOnSelectPly(targetPly)
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp)
            .background(bgColor)
            .border(1.dp, mono.textMuted.copy(alpha = 0.6f))
            .pointerInput(totalPlies) {
                detectTapGestures { offset ->
                    dispatchX(offset.x, size.width.toFloat())
                }
            }
            .pointerInput(totalPlies) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    dispatchX(change.position.x, size.width.toFloat())
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val pad = padPx
        val chartW = (w - 2f * pad).coerceAtLeast(1f)
        val chartH = (h - 2f * pad).coerceAtLeast(1f)
        val bottomY = pad + chartH

        fun xAt(plyIndex: Int): Float =
            if (totalPlies <= 0) pad + chartW / 2f else pad + (plyIndex.toFloat() / totalPlies) * chartW

        fun yAt(winProb: Float): Float = pad + (1f - winProb.coerceIn(0f, 1f)) * chartH

        // Draw continuous evaluated segments.
        val count = minOf(points.size, totalPlies + 1)
        var segStart = -1
        for (i in 0..count) {
            val pt = if (i < count) points[i] else null
            if (pt != null && segStart < 0) {
                segStart = i
            } else if (pt == null && segStart >= 0) {
                val segEnd = i - 1
                val first = points[segStart]!!
                val x0 = xAt(segStart)
                val y0 = yAt(first.winProb)
                if (segStart == segEnd) {
                    drawRect(
                        color = whiteAreaColor,
                        topLeft = Offset((x0 - 2.dp.toPx()).coerceAtLeast(0f), y0),
                        size = androidx.compose.ui.geometry.Size(4.dp.toPx(), bottomY - y0)
                    )
                } else {
                    val areaPath = Path().apply {
                        moveTo(x0, bottomY)
                        lineTo(x0, y0)
                        for (k in (segStart + 1)..segEnd) {
                            val p = points[k] ?: continue
                            lineTo(xAt(k), yAt(p.winProb))
                        }
                        lineTo(xAt(segEnd), bottomY)
                        close()
                    }
                    val curvePath = Path().apply {
                        moveTo(x0, y0)
                        for (k in (segStart + 1)..segEnd) {
                            val p = points[k] ?: continue
                            lineTo(xAt(k), yAt(p.winProb))
                        }
                    }
                    drawPath(areaPath, color = whiteAreaColor)
                    drawPath(curvePath, color = lineColor, style = Stroke(width = 1.5.dp.toPx()))
                }
                segStart = -1
            }
        }

        // Center equality line.
        val midY = pad + chartH / 2f
        drawLine(
            color = midLineColor,
            start = Offset(0f, midY),
            end = Offset(w, midY),
            strokeWidth = 1.dp.toPx()
        )

        // Semantic dots for inaccuracies, mistakes, and blunders.
        for (i in 0 until count) {
            val pt = points[i] ?: continue
            val dotColor = qualityColor(pt.quality) ?: continue
            drawCircle(
                color = dotColor,
                radius = 3.2.dp.toPx(),
                center = Offset(xAt(i), yAt(pt.winProb))
            )
        }

        // Selected ply cursor.
        val cursorX = xAt(selectedPly.coerceIn(0, totalPlies))
        drawLine(
            color = cursorColor.copy(alpha = 0.85f),
            start = Offset(cursorX, 0f),
            end = Offset(cursorX, h),
            strokeWidth = 1.5.dp.toPx()
        )
        points.getOrNull(selectedPly)?.let { pt ->
            val cy = yAt(pt.winProb)
            drawCircle(color = cursorColor, radius = 4.5.dp.toPx(), center = Offset(cursorX, cy))
            drawCircle(color = Color.White, radius = 2.dp.toPx(), center = Offset(cursorX, cy))
        }
    }
}

private fun moveHeader(entry: SavedGame, ply: Int, quality: MoveQuality?): String {
    if (ply == 0) return "Starting position"
    val number = (ply - 1) / 2 + 1
    val dots = if ((ply - 1) % 2 == 0) "." else "..."
    val san = entry.sanMoves.getOrNull(ply - 1) ?: "?"
    val qTag = if (quality != null && quality.badge.isNotEmpty()) {
        " · ${quality.badge} (${quality.label})"
    } else ""
    return "Move $number$dots $san$qTag"
}

private fun evalDetail(
    pos: Pos,
    eval: AnalysisResult,
    prevPos: Pos?,
    prevEval: AnalysisResult?,
    quality: MoveQuality?
): String {
    val best = if (eval.bestMoveUci.isNotEmpty()) {
        pos.uciToMove(eval.bestMoveUci)?.let { pos.san(it) } ?: eval.bestMoveUci
    } else "—"
    val missed = if (quality != null && quality.badge.isNotEmpty() && prevPos != null && prevEval != null && prevEval.bestMoveUci.isNotEmpty()) {
        val prevBest = prevPos.uciToMove(prevEval.bestMoveUci)?.let { prevPos.san(it) } ?: prevEval.bestMoveUci
        " · Best was $prevBest"
    } else ""
    val pv = if (eval.pvUci.isNotEmpty()) " · ${pos.pvSan(eval.pvUci, 4)}" else ""
    return "Eval ${EvalMath.formatEval(eval)} (d${eval.depth}) · Best $best$missed$pv"
}

private fun summary(analyzer: GameAnalyzer, entry: SavedGame, totalPlies: Int): String {
    val analyzedCount = analyzer.plyEvals.count { it != null }
    val qualities = (1..analyzer.plyEvals.lastIndex).mapNotNull { analyzer.moveQualityAt(it) }
    if (qualities.isEmpty()) {
        return "${entry.result} · $analyzedCount/$totalPlies plies analysed"
    }
    val blunders = qualities.count { it == MoveQuality.BLUNDER }
    val mistakes = qualities.count { it == MoveQuality.MISTAKE }
    val inaccuracies = qualities.count { it == MoveQuality.INACCURACY }
    return "$blunders blunders · $mistakes mistakes · $inaccuracies inaccuracies · $analyzedCount/$totalPlies plies"
}

private fun qualityColor(quality: MoveQuality?): Color? = when (quality) {
    MoveQuality.INACCURACY -> InaccuracyAmber
    MoveQuality.MISTAKE -> MistakeOrange
    MoveQuality.BLUNDER -> BlunderRed
    else -> null
}
