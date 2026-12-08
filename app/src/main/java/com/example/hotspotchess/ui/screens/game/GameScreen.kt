package com.example.hotspotchess.ui.screens.game

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hotspotchess.core.BISHOP
import com.example.hotspotchess.core.KNIGHT
import com.example.hotspotchess.core.QUEEN
import com.example.hotspotchess.core.ROOK
import com.example.hotspotchess.data.AppSettings
import com.example.hotspotchess.ui.board.ChessPieces
import com.example.hotspotchess.ui.components.BackButton
import com.example.hotspotchess.ui.components.BorderedButton
import com.example.hotspotchess.ui.formatExtraTime
import com.example.hotspotchess.ui.formatMatchClock
import com.example.hotspotchess.ui.match.MatchState
import com.example.hotspotchess.ui.match.MatchViewModel
import com.example.hotspotchess.ui.theme.BlunderRed
import com.example.hotspotchess.ui.theme.DarkBoardPalette
import com.example.hotspotchess.ui.theme.MonoFont
import com.example.hotspotchess.ui.theme.MonoTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val QUICK_CHAT_PHRASES = listOf("Good luck!", "Nice move!", "Thanks!", "Good game!", "Rematch?")

@Composable
fun GameScreen(
    vm: MatchViewModel,
    settings: AppSettings,
    onExit: () -> Unit,
    onAnalysis: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by vm.state.collectAsStateWithLifecycle()

    var selected by remember { mutableStateOf<Int?>(null) }
    var targets by remember { mutableStateOf<List<Int>>(emptyList()) }
    var showMoves by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmResign by remember { mutableStateOf(false) }
    var showChat by remember { mutableStateOf(false) }
    var showAddTimeDialog by remember { mutableStateOf(false) }
    var showGameOverDialog by remember(state.over, state.result) { mutableStateOf(state.over) }
    var exited by remember { mutableStateOf(false) }

    LaunchedEffect(state.started) {
        if (!state.started && !exited) {
            exited = true
            onExit()
        }
    }

    LaunchedEffect(state.lastPly, state.viewedPly, state.over, state.canMove) {
        selected = null
        targets = emptyList()
    }

    LaunchedEffect(state.over, state.addTimeIncomingMs) {
        if (state.over) {
            confirmResign = false
            confirmLeave = false
            showAddTimeDialog = false
        } else if (state.addTimeIncomingMs != null) {
            showAddTimeDialog = false
        }
    }

    fun leave() {
        if (exited) return
        exited = true
        vm.leaveMatch()
        onExit()
    }

    fun tapSquare(square: Int) {
        val s = state
        if (s.over || s.viewedPly != s.lastPly) return
        val piece = s.board.getOrNull(square) ?: 0
        val mine = if (s.iAmWhite) piece > 0 else piece < 0
        if (s.canMove) {
            when {
                selected == null -> if (mine) {
                    selected = square
                    targets = vm.legalTargets(square)
                }

                selected == square -> {
                    selected = null
                    targets = emptyList()
                }

                targets.contains(square) -> {
                    val from = selected ?: return
                    selected = null
                    targets = emptyList()
                    vm.playMove(from, square)
                }

                mine -> {
                    selected = square
                    targets = vm.legalTargets(square)
                }

                else -> {
                    selected = null
                    targets = emptyList()
                }
            }
        } else if (s.canPremove) {
            when {
                selected == null -> if (mine) {
                    selected = square
                    targets = vm.premoveTargets(square)
                } else if (s.premoves.isNotEmpty()) {
                    vm.clearPremoves()
                }

                selected == square -> {
                    selected = null
                    targets = emptyList()
                }

                targets.contains(square) -> {
                    val from = selected ?: return
                    selected = null
                    targets = emptyList()
                    vm.queuePremove(from, square)
                }

                mine -> {
                    selected = square
                    targets = vm.premoveTargets(square)
                }

                else -> {
                    selected = null
                    targets = emptyList()
                    if (s.premoves.isNotEmpty()) vm.clearPremoves()
                }
            }
        }
    }

    BackHandler {
        if (state.over) leave() else confirmLeave = true
    }

    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp)
    ) {
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BackButton(onBack = { if (state.over) leave() else confirmLeave = true })
            Spacer(Modifier.width(6.dp))
            Text(
                text = state.opponentName,
                style = MaterialTheme.typography.titleLarge,
                color = MonoTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (!state.againstStockfish) {
                Text(
                    text = if (state.unreadChat > 0) "Chat (${state.unreadChat})" else "Chat",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (state.unreadChat > 0) MonoTheme.colors.textPrimary else MonoTheme.colors.textSecondary,
                    fontWeight = if (state.unreadChat > 0) FontWeight.SemiBold else FontWeight.Medium,
                    modifier = Modifier
                        .clickable {
                            showChat = true
                            vm.markChatRead()
                        }
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                )
            }
        }

        val topIsWhite = state.flipped
        val bottomIsWhite = !topIsWhite
        ClockRow(
            name = sideName(state, topIsWhite),
            capturedPieces = if (topIsWhite) state.capturedBlackPieces else state.capturedWhitePieces,
            enemyIsWhite = !topIsWhite,
            materialLead = if (topIsWhite) state.whiteMaterialLead else state.blackMaterialLead,
            ms = if (topIsWhite) state.whiteMs else state.blackMs,
            active = state.whiteToMove == topIsWhite && !state.over,
            unlimitedTime = state.unlimitedTime,
            showAddTime = !state.over && !state.againstStockfish && !state.unlimitedTime && topIsWhite == state.iAmWhite,
            addTimeSent = state.addTimeSentMs > 0L,
            addTimeEnabled = state.canRequestAddTime,
            onRequestAddTime = { showAddTimeDialog = true }
        )

        ChessBoard(
            board = state.board,
            flipped = state.flipped,
            selected = selected,
            targets = targets,
            lastMove = state.lastMove,
            checkSquare = state.checkSquare,
            showCoordinates = settings.showCoordinates,
            showLegalDots = settings.showLegalDots,
            animateMoves = settings.animateMoves && state.viewedPly == state.lastPly,
            premoveMode = state.canPremove,
            premoveSquares = state.premoveSquares,
            onSquareTap = ::tapSquare,
            dragEnabled = state.canMove || state.canPremove,
            canDragFrom = { square ->
                val piece = state.board.getOrNull(square) ?: 0
                piece != 0 && (piece > 0) == state.iAmWhite
            },
            onDragStart = { square ->
                selected = square
                targets = if (state.canMove) vm.legalTargets(square) else vm.premoveTargets(square)
            },
            onDragEnd = { from, to ->
                if (state.canMove) {
                    if (vm.legalTargets(from).contains(to)) vm.playMove(from, to)
                } else if (state.canPremove) {
                    if (vm.premoveTargets(from).contains(to)) vm.queuePremove(from, to)
                }
                selected = null
                targets = emptyList()
            },
            onDragCancel = {
                selected = null
                targets = emptyList()
            }
        )

        ClockRow(
            name = sideName(state, bottomIsWhite),
            capturedPieces = if (bottomIsWhite) state.capturedBlackPieces else state.capturedWhitePieces,
            enemyIsWhite = !bottomIsWhite,
            materialLead = if (bottomIsWhite) state.whiteMaterialLead else state.blackMaterialLead,
            ms = if (bottomIsWhite) state.whiteMs else state.blackMs,
            active = state.whiteToMove == bottomIsWhite && !state.over,
            unlimitedTime = state.unlimitedTime,
            showAddTime = !state.over && !state.againstStockfish && !state.unlimitedTime && bottomIsWhite == state.iAmWhite,
            addTimeSent = state.addTimeSentMs > 0L,
            addTimeEnabled = state.canRequestAddTime,
            onRequestAddTime = { showAddTimeDialog = true }
        )

        Spacer(Modifier.height(2.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StepButton(
                label = "<",
                enabled = state.viewedPly > 0,
                onClick = { vm.viewPly((state.viewedPly - 1).coerceAtLeast(0)) }
            )
            Spacer(Modifier.width(4.dp))
            StepButton(
                label = ">",
                enabled = state.viewedPly < state.lastPly,
                onClick = { vm.viewPly((state.viewedPly + 1).coerceAtMost(state.lastPly)) }
            )
            Text(
                text = statusText(state),
                style = MaterialTheme.typography.bodyMedium,
                color = MonoTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .clickable(
                        enabled = state.viewedPly != state.lastPly || state.premoves.isNotEmpty()
                    ) {
                        if (state.viewedPly != state.lastPly) {
                            vm.viewPly(state.lastPly)
                        } else if (state.premoves.isNotEmpty()) {
                            vm.clearPremoves()
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
            if (!state.over) {
                Spacer(Modifier.width(4.dp))
                StepButton(
                    label = if (state.takebackSent) "Sent" else "Undo",
                    enabled = state.canTakeback,
                    width = 56.dp,
                    onClick = vm::requestTakeback
                )
            }
        }

        Spacer(Modifier.weight(1f))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BorderedButton(
                text = "Moves",
                onClick = { showMoves = true },
                modifier = Modifier.weight(1f)
            )
            if (state.over) {
                BorderedButton(
                    text = "Result",
                    onClick = { showGameOverDialog = true },
                    modifier = Modifier.weight(1f)
                )
                if (state.savedGameId != null) {
                    BorderedButton(
                        text = "Analyse",
                        onClick = { state.savedGameId?.let(onAnalysis) },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    BorderedButton(
                        text = "New",
                        onClick = ::leave,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                if (!state.againstStockfish) {
                    BorderedButton(
                        text = if (state.drawSent) "Sent" else "Draw",
                        onClick = vm::offerDraw,
                        enabled = !state.drawSent,
                        modifier = Modifier.weight(1f)
                    )
                }
                BorderedButton(
                    text = "Resign",
                    onClick = { confirmResign = true },
                    modifier = Modifier.weight(1f)
                )
            }
            BorderedButton(
                text = "Flip",
                onClick = vm::flip,
                modifier = Modifier.weight(1f)
            )
        }
    }

    if (state.over && showGameOverDialog) {
        GameOverPanel(
            state = state,
            onRematch = vm::requestRematch,
            onResume = vm::resume,
            onAnalysis = {
                showGameOverDialog = false
                state.savedGameId?.let(onAnalysis)
            },
            onDismiss = { showGameOverDialog = false }
        )
    }

    if (!state.over && state.peerDisconnected && state.canResume) {
        SquareDialog(onDismiss = { }, dismissible = false) {
            DialogTitle("Connection lost")
            Spacer(Modifier.height(10.dp))
            Text(
                "The connection dropped. Keep this screen open and reconnect to continue from where you stopped.",
                style = MaterialTheme.typography.bodyMedium,
                color = MonoTheme.colors.textSecondary
            )
            if (state.lobbyError != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    state.lobbyError ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = BlunderRed
                )
            }
            Spacer(Modifier.height(16.dp))
            BorderedButton(
                text = when {
                    state.hosting -> "Waiting for opponent..."
                    state.connecting -> "Reconnecting..."
                    else -> "Resume game"
                },
                onClick = vm::resume,
                enabled = !state.hosting && !state.connecting
            )
            Spacer(Modifier.height(8.dp))
            BorderedButton(text = "Leave", onClick = ::leave)
        }
    }

    if (state.over && state.rematchIncoming) {
        SquareDialog(onDismiss = { vm.respondRematch(false) }) {
            DialogTitle("Rematch")
            Spacer(Modifier.height(10.dp))
            Text(
                "Your friend wants to play again.",
                style = MaterialTheme.typography.bodyMedium,
                color = MonoTheme.colors.textSecondary
            )
            Spacer(Modifier.height(16.dp))
            BorderedButton(text = "Accept", onClick = { vm.respondRematch(true) })
            Spacer(Modifier.height(8.dp))
            BorderedButton(text = "Decline", onClick = { vm.respondRematch(false) })
        }
    }

    state.promotion?.let {
        PromotionDialog(
            white = state.iAmWhite,
            onSelect = vm::confirmPromotion,
            onCancel = vm::cancelPromotion
        )
    }

    if (!state.over && state.drawIncoming) {
        SquareDialog(onDismiss = { vm.respondDraw(false) }) {
            DialogTitle("Draw offer")
            Spacer(Modifier.height(10.dp))
            Text(
                "Your friend offers a draw.",
                style = MaterialTheme.typography.bodyMedium,
                color = MonoTheme.colors.textSecondary
            )
            Spacer(Modifier.height(16.dp))
            BorderedButton(text = "Accept", onClick = { vm.respondDraw(true) })
            Spacer(Modifier.height(8.dp))
            BorderedButton(text = "Decline", onClick = { vm.respondDraw(false) })
        }
    }

    state.takebackIncoming?.let { plies ->
        SquareDialog(onDismiss = { vm.respondTakeback(false) }) {
            DialogTitle("Takeback")
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (plies == 1) {
                    "Your friend asks to take back their last move."
                } else {
                    "Your friend asks to take back the last 2 moves."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MonoTheme.colors.textSecondary
            )
            Spacer(Modifier.height(16.dp))
            BorderedButton(text = "Accept", onClick = { vm.respondTakeback(true) })
            Spacer(Modifier.height(8.dp))
            BorderedButton(text = "Decline", onClick = { vm.respondTakeback(false) })
        }
    }

    if (!state.over && showAddTimeDialog) {
        val options = listOf(60_000L to "+1 min", 180_000L to "+3 min", 300_000L to "+5 min")
        SquareDialog(onDismiss = { showAddTimeDialog = false }) {
            DialogTitle("Add time")
            Spacer(Modifier.height(10.dp))
            Text(
                "Ask your friend to add extra time to your clock.",
                style = MaterialTheme.typography.bodyMedium,
                color = MonoTheme.colors.textSecondary
            )
            Spacer(Modifier.height(16.dp))
            options.forEach { (extraMs, label) ->
                BorderedButton(
                    text = label,
                    onClick = {
                        showAddTimeDialog = false
                        vm.requestAddTime(extraMs)
                    }
                )
                Spacer(Modifier.height(8.dp))
            }
            BorderedButton(text = "Cancel", onClick = { showAddTimeDialog = false })
        }
    }

    state.addTimeIncomingMs?.let { extraMs ->
        SquareDialog(onDismiss = { vm.respondAddTime(false) }) {
            DialogTitle("Add time")
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Your friend asks for ${formatExtraTime(extraMs)} on their clock.",
                style = MaterialTheme.typography.bodyMedium,
                color = MonoTheme.colors.textSecondary
            )
            Spacer(Modifier.height(16.dp))
            BorderedButton(text = "Accept", onClick = { vm.respondAddTime(true) })
            Spacer(Modifier.height(8.dp))
            BorderedButton(text = "Decline", onClick = { vm.respondAddTime(false) })
        }
    }

    if (confirmResign) {
        SquareDialog(onDismiss = { confirmResign = false }) {
            DialogTitle("Resign?")
            Spacer(Modifier.height(16.dp))
            BorderedButton(text = "Resign", onClick = {
                confirmResign = false
                vm.resign()
            })
            Spacer(Modifier.height(8.dp))
            BorderedButton(text = "Cancel", onClick = { confirmResign = false })
        }
    }

    if (confirmLeave) {
        SquareDialog(onDismiss = { confirmLeave = false }) {
            DialogTitle("Leave match?")
            Spacer(Modifier.height(10.dp))
            Text(
                "Leaving forfeits the match.",
                style = MaterialTheme.typography.bodyMedium,
                color = MonoTheme.colors.textSecondary
            )
            Spacer(Modifier.height(16.dp))
            BorderedButton(text = "Leave", onClick = {
                confirmLeave = false
                vm.resign()
                leave()
            })
            Spacer(Modifier.height(8.dp))
            BorderedButton(text = "Stay", onClick = { confirmLeave = false })
        }
    }

    if (showMoves) {
        MoveListDialog(
            state = state,
            onSelect = vm::viewPly,
            onLive = { vm.viewPly(state.lastPly) },
            onDismiss = { showMoves = false }
        )
    }

    if (showChat) {
        ChatDialog(
            state = state,
            onSend = vm::sendChat,
            onDismiss = { showChat = false }
        )
    }
}

@Composable
private fun ClockRow(
    name: String,
    capturedPieces: List<Int>,
    enemyIsWhite: Boolean,
    materialLead: Int,
    ms: Long,
    active: Boolean,
    modifier: Modifier = Modifier,
    unlimitedTime: Boolean = false,
    showAddTime: Boolean = false,
    addTimeSent: Boolean = false,
    addTimeEnabled: Boolean = false,
    onRequestAddTime: () -> Unit = {}
) {
    val mono = MonoTheme.colors
    val lowTime = !unlimitedTime && active && ms in 1L..20_000L
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                color = if (active) mono.textPrimary else mono.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (capturedPieces.isNotEmpty() || materialLead > 0) {
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (capturedPieces.isNotEmpty()) {
                        val trayModifier = if (mono.isDark) {
                            Modifier
                                .background(DarkBoardPalette.darkSquare)
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        } else {
                            Modifier
                        }
                        Row(
                            modifier = trayModifier,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            capturedPieces.take(12).forEach { pieceType ->
                                val signedCode = if (enemyIsWhite) pieceType else -pieceType
                                val resId = ChessPieces.drawableRes(signedCode)
                                if (resId != null) {
                                    Image(
                                        painter = painterResource(resId),
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                    if (materialLead > 0) {
                        Spacer(Modifier.width(if (capturedPieces.isNotEmpty()) 5.dp else 0.dp))
                        Text(
                            text = "+$materialLead",
                            fontFamily = MonoFont,
                            style = MaterialTheme.typography.bodySmall,
                            color = mono.textMuted
                        )
                    }
                }
            }
        }
        if (showAddTime) {
            Spacer(Modifier.width(8.dp))
            StepButton(
                label = if (addTimeSent) "Sent" else "+Time",
                enabled = addTimeEnabled,
                width = 58.dp,
                height = 34.dp,
                onClick = onRequestAddTime
            )
            Spacer(Modifier.width(10.dp))
        } else {
            Spacer(Modifier.width(12.dp))
        }
        Text(
            text = formatMatchClock(ms, unlimitedTime),
            fontFamily = MonoFont,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = if (!unlimitedTime && active) FontWeight.Bold else FontWeight.Normal,
            color = when {
                unlimitedTime -> mono.textMuted
                lowTime -> BlunderRed
                active -> mono.textPrimary
                else -> mono.textMuted
            }
        )
    }
}

@Composable
private fun StepButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    width: Dp = 40.dp,
    height: Dp = 40.dp
) {
    val mono = MonoTheme.colors
    Box(
        modifier = Modifier
            .size(width = width, height = height)
            .border(1.dp, mono.textMuted.copy(alpha = if (enabled) 0.6f else 0.25f))
            .background(if (enabled) mono.surface else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = MonoFont,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) mono.textPrimary else mono.textMuted
        )
    }
}

private fun sideName(state: MatchState, white: Boolean): String {
    val colorLabel = if (white) "White" else "Black"
    val me = state.iAmWhite == white
    return if (me) "You · $colorLabel" else "${state.opponentName} · $colorLabel"
}

private fun statusText(state: MatchState): String {
    if (!state.started) return ""
    if (state.over) return state.result ?: "Game over"
    if (state.peerDisconnected && state.canResume) return "Disconnected · resume to continue"
    if (state.viewedPly != state.lastPly) return "Reviewing ${state.viewedPly}/${state.lastPly} · tap for live"
    if (state.premoves.isNotEmpty()) {
        return "Premove queued (${state.premoves.size}) · tap to clear"
    }
    if (state.takebackSent) return "Takeback requested"
    if (state.takebackDeclined) return "Takeback declined"
    if (state.addTimeSentMs > 0L) return "Time request sent"
    if (state.addTimeDeclined) return "Time request declined"
    if (state.engineThinking) return "Stockfish thinking"
    val inCheck = state.checkSquare >= 0
    return if (state.whiteToMove == state.iAmWhite) {
        if (inCheck) "Your move · Check" else "Your move"
    } else {
        if (inCheck) "Opponent's move · Check" else "Opponent's move"
    }
}

@Composable
private fun PromotionDialog(
    white: Boolean,
    onSelect: (Int) -> Unit,
    onCancel: () -> Unit
) {
    val mono = MonoTheme.colors
    val choices = listOf(
        QUEEN to "Queen",
        ROOK to "Rook",
        BISHOP to "Bishop",
        KNIGHT to "Knight"
    )
    SquareDialog(onDismiss = onCancel, dismissible = false) {
        DialogTitle("Promote")
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            choices.forEach { (piece, label) ->
                val signed = if (white) piece else -piece
                val resId = ChessPieces.drawableRes(signed)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, mono.textMuted.copy(alpha = 0.6f))
                        .background(mono.surfaceAlt)
                        .clickable { onSelect(piece) }
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (resId != null) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .background(if (mono.isDark) DarkBoardPalette.darkSquare else Color.Transparent),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(resId),
                                contentDescription = label,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = mono.textPrimary,
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        BorderedButton(text = "Cancel", onClick = onCancel)
    }
}

@Composable
private fun GameOverPanel(
    state: MatchState,
    onRematch: () -> Unit,
    onResume: () -> Unit,
    onAnalysis: () -> Unit,
    onDismiss: () -> Unit
) {
    val isFriend = !state.againstStockfish
    val rematchEnabled = when {
        isFriend && state.peerDisconnected -> false
        isFriend && state.rematchSent -> false
        else -> true
    }
    SquareDialog(onDismiss = onDismiss, dismissible = true) {
        Text(
            text = state.overTitle ?: "Game over",
            style = MaterialTheme.typography.headlineMedium,
            color = MonoTheme.colors.textPrimary
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = state.result ?: "",
            style = MaterialTheme.typography.bodyMedium,
            color = MonoTheme.colors.textSecondary
        )
        if (state.peerDisconnected && state.canResume) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Connection lost. You can resume from where the game stopped when both phones reconnect.",
                style = MaterialTheme.typography.bodySmall,
                color = MonoTheme.colors.textMuted
            )
        }
        Spacer(Modifier.height(18.dp))
        if (state.canResume) {
            BorderedButton(text = "Resume game", onClick = onResume)
            Spacer(Modifier.height(8.dp))
        }
        BorderedButton(
            text = when {
                isFriend && state.peerDisconnected -> "Opponent left"
                state.rematchSent -> "Rematch sent"
                state.rematchDeclined -> "Rematch declined"
                state.againstStockfish -> "Play again"
                else -> "Rematch"
            },
            onClick = onRematch,
            enabled = rematchEnabled
        )
        if (state.savedGameId != null) {
            Spacer(Modifier.height(8.dp))
            BorderedButton(text = "Analysis", onClick = onAnalysis)
        }
    }
}

@Composable
private fun MoveListDialog(
    state: MatchState,
    onSelect: (Int) -> Unit,
    onLive: () -> Unit,
    onDismiss: () -> Unit
) {
    val mono = MonoTheme.colors
    val rows = remember(state.moveHistory) {
        state.moveHistory.chunked(2).mapIndexed { index, pair -> index + 1 to pair }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .background(mono.surface)
                .border(1.dp, mono.textMuted.copy(alpha = 0.6f))
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Moves",
                    style = MaterialTheme.typography.titleLarge,
                    color = mono.textPrimary
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "Live",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (state.viewedPly == state.lastPly) mono.textMuted else mono.textPrimary,
                    modifier = Modifier
                        .clickable(enabled = state.viewedPly != state.lastPly, onClick = onLive)
                        .padding(8.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            if (rows.isEmpty()) {
                Text(
                    "No moves",
                    style = MaterialTheme.typography.bodyMedium,
                    color = mono.textMuted,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(rows, key = { it.first }) { (number, moves) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "$number.",
                                fontFamily = MonoFont,
                                style = MaterialTheme.typography.bodySmall,
                                color = mono.textMuted,
                                modifier = Modifier.width(38.dp)
                            )
                            moves.forEachIndexed { index, san ->
                                val ply = (number - 1) * 2 + index + 1
                                val selected = ply == state.viewedPly
                                Text(
                                    san,
                                    fontFamily = MonoFont,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) mono.textPrimary else mono.textSecondary,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onSelect(ply) }
                                        .background(if (selected) mono.surfaceAlt else mono.surface)
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                            if (moves.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BorderedButton(
                    text = "|<",
                    onClick = { onSelect(0) },
                    enabled = state.viewedPly > 0,
                    modifier = Modifier.weight(1f)
                )
                BorderedButton(
                    text = "<",
                    onClick = { onSelect((state.viewedPly - 1).coerceAtLeast(0)) },
                    enabled = state.viewedPly > 0,
                    modifier = Modifier.weight(1f)
                )
                BorderedButton(
                    text = ">",
                    onClick = { onSelect((state.viewedPly + 1).coerceAtMost(state.lastPly)) },
                    enabled = state.viewedPly < state.lastPly,
                    modifier = Modifier.weight(1f)
                )
                BorderedButton(
                    text = ">|",
                    onClick = onLive,
                    enabled = state.viewedPly < state.lastPly,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            BorderedButton(text = "Close", onClick = onDismiss)
        }
    }
}

@Composable
private fun ChatDialog(
    state: MatchState,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val mono = MonoTheme.colors
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    LaunchedEffect(state.chat.size) {
        if (state.chat.isNotEmpty()) {
            listState.animateScrollToItem(state.chat.lastIndex)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .background(mono.surface)
                .border(1.dp, mono.textMuted.copy(alpha = 0.6f))
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Chat", style = MaterialTheme.typography.titleLarge, color = mono.textPrimary)
                Spacer(Modifier.weight(1f))
                if (state.peerDisconnected) {
                    Text(
                        "Disconnected",
                        style = MaterialTheme.typography.labelMedium,
                        color = mono.textMuted
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            if (state.chat.isEmpty()) {
                Text(
                    "No messages yet",
                    style = MaterialTheme.typography.bodyMedium,
                    color = mono.textMuted,
                    modifier = Modifier.padding(vertical = 20.dp)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.heightIn(max = 220.dp)
                ) {
                    items(state.chat) { message ->
                        val who = if (message.fromMe) "You" else "Friend"
                        val time = timeFormatter.format(Date(message.timestampMs))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Text(
                                "$who · $time",
                                style = MaterialTheme.typography.bodySmall,
                                color = mono.textMuted
                            )
                            Text(
                                message.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (message.fromMe) mono.textPrimary else mono.textSecondary
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QUICK_CHAT_PHRASES.forEach { phrase ->
                    Box(
                        modifier = Modifier
                            .border(1.dp, mono.textMuted.copy(alpha = 0.5f))
                            .background(mono.surfaceAlt)
                            .clickable(enabled = !state.peerDisconnected) { onSend(phrase) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = phrase,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.peerDisconnected) mono.textMuted else mono.textPrimary
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                singleLine = true,
                enabled = !state.peerDisconnected,
                label = { Text("Message") },
                shape = RectangleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = mono.textPrimary,
                    unfocusedBorderColor = mono.textMuted.copy(alpha = 0.6f),
                    focusedTextColor = mono.textPrimary,
                    unfocusedTextColor = mono.textPrimary,
                    cursorColor = mono.textPrimary
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    if (draft.isNotBlank() && !state.peerDisconnected) {
                        onSend(draft)
                        draft = ""
                    }
                }),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            BorderedButton(
                text = "Send",
                onClick = {
                    onSend(draft)
                    draft = ""
                },
                enabled = draft.isNotBlank() && !state.peerDisconnected
            )
            Spacer(Modifier.height(8.dp))
            BorderedButton(text = "Close", onClick = onDismiss)
        }
    }
}

@Composable
private fun SquareDialog(
    onDismiss: () -> Unit,
    dismissible: Boolean = true,
    content: @Composable () -> Unit
) {
    val mono = MonoTheme.colors
    Dialog(
        onDismissRequest = { if (dismissible) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = dismissible,
            dismissOnClickOutside = dismissible
        )
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .background(mono.surface)
                .border(1.dp, mono.textMuted.copy(alpha = 0.6f))
                .padding(PaddingValues(horizontal = 20.dp, vertical = 18.dp))
        ) {
            Column { content() }
        }
    }
}

@Composable
private fun DialogTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineMedium,
        color = MonoTheme.colors.textPrimary
    )
}
