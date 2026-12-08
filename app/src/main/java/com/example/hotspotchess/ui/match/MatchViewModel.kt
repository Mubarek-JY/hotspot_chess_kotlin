package com.example.hotspotchess.ui.match

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.hotspotchess.core.AnalysisResult
import com.example.hotspotchess.core.Move
import com.example.hotspotchess.core.PAWN
import com.example.hotspotchess.core.Pos
import com.example.hotspotchess.core.QUEEN
import com.example.hotspotchess.core.applyPremoveBoard
import com.example.hotspotchess.core.capturedFromBoard
import com.example.hotspotchess.core.materialValue
import com.example.hotspotchess.core.premoveTargets
import com.example.hotspotchess.data.GameHistoryStore
import com.example.hotspotchess.engine.HumanThinkTime
import com.example.hotspotchess.engine.StockfishClient
import com.example.hotspotchess.game.ChatMessage
import com.example.hotspotchess.game.GameSession
import com.example.hotspotchess.net.Connection
import com.example.hotspotchess.net.GameProtocol
import com.example.hotspotchess.net.NetMsg
import com.example.hotspotchess.net.NetworkDiscovery
import com.example.hotspotchess.net.QrHelper
import com.example.hotspotchess.net.Server
import com.example.hotspotchess.net.connectTo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

data class PromotionPrompt(val from: Int, val to: Int)

private val START_BOARD = Pos.start().b.toList()

/**
 * Everything the game screen needs to draw one frame of the current match.
 * Immutable on purpose: the ViewModel swaps in a fresh copy after every event.
 */
data class MatchState(
    val started: Boolean = false,
    val board: List<Int> = START_BOARD,
    val whiteToMove: Boolean = true,
    val iAmWhite: Boolean = true,
    val againstStockfish: Boolean = false,
    val unlimitedTime: Boolean = false,
    val whiteMs: Long = 0L,
    val blackMs: Long = 0L,
    val moveHistory: List<String> = emptyList(),
    val viewedPly: Int = 0,
    val lastPly: Int = 0,
    val lastMove: Move? = null,
    val checkSquare: Int = -1,
    val over: Boolean = false,
    val result: String? = null,
    val overTitle: String? = null,
    val canMove: Boolean = false,
    val flipped: Boolean = false,
    val promotion: PromotionPrompt? = null,
    val premoves: List<Move> = emptyList(),
    val premoveSquares: Set<Int> = emptySet(),
    val capturedWhitePieces: List<Int> = emptyList(),
    val capturedBlackPieces: List<Int> = emptyList(),
    val whiteMaterialLead: Int = 0,
    val blackMaterialLead: Int = 0,
    val drawSent: Boolean = false,
    val drawIncoming: Boolean = false,
    val rematchSent: Boolean = false,
    val rematchIncoming: Boolean = false,
    val rematchDeclined: Boolean = false,
    val takebackSent: Boolean = false,
    val takebackPlies: Int = 0,
    val takebackIncoming: Int? = null,
    val takebackDeclined: Boolean = false,
    val addTimeSentMs: Long = 0L,
    val addTimeIncomingMs: Long? = null,
    val addTimeDeclined: Boolean = false,
    val peerDisconnected: Boolean = false,
    val canResume: Boolean = false,
    val savedGameId: Long? = null,
    val engineThinking: Boolean = false,
    val opponentName: String = "Friend",
    val hosting: Boolean = false,
    val connecting: Boolean = false,
    val lobbyConnected: Boolean = false,
    val lobbyIp: String = "",
    val lobbyError: String? = null,
    val chat: List<ChatMessage> = emptyList(),
    val unreadChat: Int = 0
) {
    val bottomIsWhite: Boolean get() = !flipped
    val canPremove: Boolean get() = started && !over && !peerDisconnected && !canMove && viewedPly == lastPly &&
        takebackIncoming == null && !takebackSent
    val canTakeback: Boolean get() = started && !over && !peerDisconnected && viewedPly == lastPly &&
        takebackIncoming == null && !takebackSent && !drawIncoming && !drawSent &&
        moveHistory.size >= if (whiteToMove == iAmWhite) 2 else 1
    val canRequestAddTime: Boolean get() = started && !over && !againstStockfish && !unlimitedTime &&
        !peerDisconnected && addTimeIncomingMs == null && addTimeSentMs == 0L &&
        !drawIncoming && takebackIncoming == null
}

/**
 * Owns the active match: local friend games over TCP, Stockfish games, clocks,
 * premoves, draw/resign/rematch, chat, and history saving.
 *
 * All mutation happens on the main thread. Network and engine callbacks are
 * marshalled here with [viewModelScope] before touching the session.
 */
class MatchViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(MatchState())
    val state: StateFlow<MatchState> = _state.asStateFlow()

    private var session: GameSession? = null
    private var conn: Connection? = null
    private var server: Server? = null
    private var engine: StockfishClient? = null
    private var engineGen = 0
    private var engineThinkJob: Job? = null
    private var ticker: Job? = null
    private var addTimeRequestedAtPly: Int = -1
    private var lastPeerIp: String = 

    override fun onCleared() {
        stopAll()
        super.onCleared()
    }

    // region Friend lobby

    fun host(baseTimeMs: Long, hostWhite: Boolean) {
        stopAll()
        val ip = resolveHostIp()
        lastPeerIp = ""
        _state.value = MatchState(hosting = true, lobbyIp = ip)

        val srv = Server()
        server = srv
        srv.start(
            onConn = { c ->
                viewModelScope.launch(Dispatchers.Main) {
                    if (server !== srv) {
                        c.close()
                        return@launch
                    }
                    server = null
                    conn = c
                    c.listen(
                        onLine = { line -> viewModelScope.launch(Dispatchers.Main) { onNetLine(line) } },
                        onClose = { viewModelScope.launch(Dispatchers.Main) { onNetDisconnected() } }
                    )
                    c.send(GameProtocol.encode(NetMsg.Start(white = !hostWhite, baseTimeMs = baseTimeMs)))
                    startFriendMatch(hostWhite, baseTimeMs, hostRole = true)
                }
            },
            onError = { err ->
                viewModelScope.launch(Dispatchers.Main) {
                    if (server === srv) {
                        server = null
                        _state.value = _state.value.copy(hosting = false, lobbyError = err)
                    }
                }
            }
        )
    }

    fun refreshLobbyIp() {
        if (!_state.value.hosting) return
        _state.value = _state.value.copy(lobbyIp = resolveHostIp())
    }

    private fun resolveHostIp(): String =
        NetworkDiscovery.localIps().firstOrNull { QrHelper.isValidIpv4(it) }.orEmpty()

    fun join(ip: String) {
        stopAll()
        val target = ip.trim()
        lastPeerIp = target
        _state.value = MatchState(connecting = true, lobbyIp = target)
        NetworkDiscovery.bindToWifi(getApplication())

        connectTo(
            ip = target,
            onOk = { c ->
                viewModelScope.launch(Dispatchers.Main) {
                    if (!_state.value.connecting) {
                        c.close()
                        return@launch
                    }
                    conn = c
                    c.listen(
                        onLine = { line -> viewModelScope.launch(Dispatchers.Main) { onNetLine(line) } },
                        onClose = { viewModelScope.launch(Dispatchers.Main) { onNetDisconnected() } }
                    )
                    _state.value = _state.value.copy(lobbyConnected = true)
                }
            },
            onError = { err ->
                viewModelScope.launch(Dispatchers.Main) {
                    if (_state.value.connecting) {
                        _state.value = _state.value.copy(
                            connecting = false,
                            lobbyConnected = false,
                            lobbyError = err
                        )
                    }
                }
            }
        )
    }

    /** Reconnect a disconnected friend match and continue from the saved local state. */
    fun resume() {
        val s = session ?: return
        if (s.againstStockfish || !s.over || _state.value.canResume.not()) return
        val hostRole = s.hostRole ?: return
        val ip = if (hostRole) resolveHostIp() else _state.value.lobbyIp.trim().ifEmpty { lastPeerIp }
        if (!hostRole && !QrHelper.isValidIpv4(ip)) {
            _state.value = _state.value.copy(lobbyError = "Host address missing. Go back and rejoin using the host IP.")
            return
        }

        server?.stop()
        server = null
        conn?.close()
        conn = null
        NetworkDiscovery.clearNetworkBinding(getApplication())

        _state.value = _state.value.copy(
            hosting = hostRole,
            connecting = !hostRole,
            lobbyConnected = false,
            lobbyIp = ip,
            lobbyError = null,
            rematchSent = false,
            rematchIncoming = false,
            rematchDeclined = false
        )
        if (!hostRole) NetworkDiscovery.bindToWifi(getApplication())

        if (hostRole) {
            val srv = Server()
            server = srv
            srv.start(
                onConn = { c ->
                    viewModelScope.launch(Dispatchers.Main) {
                        if (server !== srv || session !== s) {
                            c.close()
                            return@launch
                        }
                        server = null
                        attachFriendConnection(c)
                        _state.value = _state.value.copy(hosting = false, connecting = false, lobbyConnected = true, lobbyError = null)
                        sendResumeSnapshot(s)
                        // Resume locally too; peer's snapshot will also be handled (idempotent).
                        resumeSession(s)
                    }
                },
                onError = { err ->
                    viewModelScope.launch(Dispatchers.Main) {
                        if (server === srv && session === s) {
                            server = null
                            _state.value = _state.value.copy(hosting = false, connecting = false, lobbyError = err)
                        }
                    }
                }
            )
        } else {
            connectTo(
                ip = ip,
                onOk = { c ->
                    viewModelScope.launch(Dispatchers.Main) {
                        if (session !== s) {
                            c.close()
                            return@launch
                        }
                        attachFriendConnection(c)
                        _state.value = _state.value.copy(hosting = false, connecting = false, lobbyConnected = true, lobbyError = null)
                        sendResumeSnapshot(s)
                        // Wait for host snapshot to arrive; but also resume locally so both sides can continue
                        // even if messages cross. Receiving RESUME is idempotent.
                        resumeSession(s)
                    }
                },
                onError = { err ->
                    viewModelScope.launch(Dispatchers.Main) {
                        if (session === s) {
                            _state.value = _state.value.copy(hosting = false, connecting = false, lobbyConnected = false, lobbyError = err)
                        }
                    }
                }
            )
        }
    }

    fun cancelLobby() {
        val s = session
        // Don't wipe an active/resumable match when canceling a reconnect attempt.
        if (s != null && !s.againstStockfish && (s.over || _state.value.canResume || _state.value.peerDisconnected)) {
            server?.stop(); server = null
            conn?.close(); conn = null
            NetworkDiscovery.clearNetworkBinding(getApplication())
            _state.value = _state.value.copy(hosting = false, connecting = false, lobbyConnected = false)
            return
        }
        stopAll()
    }

    // endregion

    // region Stockfish

    fun startStockfish(skill: Int, playerWhite: Boolean, baseTimeMs: Long) {
        stopAll()
        val newSession = GameSession(
            againstStockfish = true,
            iAmWhite = playerWhite,
            baseTimeMs = baseTimeMs,
            engineSkill = skill
        )
        beginSession(newSession)

        val gen = ++engineGen
        val client = StockfishClient(getApplication())
        engine = client
        client.connect(
            onReady = {
                if (gen != engineGen || session !== newSession) return@connect
                maybeTriggerEngineMove()
            },
            onError = { err ->
                if (gen != engineGen || session !== newSession) return@connect
                finishGame("Engine unavailable ($err)", "Error")
            }
        )
    }

    private fun maybeTriggerEngineMove() {
        val s = session ?: return
        val client = engine ?: return
        if (!s.againstStockfish || s.over || s.game.pos.white != s.engineWhite || !client.isReady()) return

        engineThinkJob?.cancel()
        engineThinkJob = null

        val gen = engineGen
        val plyBefore = s.moveHistory.size
        val prevPos = if (plyBefore > 0) s.positionHistory.getOrNull(plyBefore - 1) else null
        val assessment = HumanThinkTime.assessPosition(s.game.pos, s.game.last, prevPos, plyBefore)
        val remainingMs = if (s.engineWhite) s.clockWhiteMs else s.clockBlackMs
        val searchMs = HumanThinkTime.searchTimeMs(assessment, s.engineSkill, remainingMs, plyBefore)
        val searchStartedAt = SystemClock.elapsedRealtime()
        val fen = s.game.pos.fen(plyBefore / 2 + 1)
        _state.value = _state.value.copy(engineThinking = true)

        client.bestMoveWithEval(fen, s.engineSkill, s.game.pos.white, searchMs) { res ->
            viewModelScope.launch(Dispatchers.Main) {
                if (gen != engineGen || session !== s || s.over || s.moveHistory.size != plyBefore) return@launch
                res.fold(
                    onSuccess = { analysis ->
                        val elapsedMs = (SystemClock.elapsedRealtime() - searchStartedAt).coerceAtLeast(0L)
                        val targetMs = HumanThinkTime.targetThinkMs(
                            assessment = assessment,
                            analysis = analysis,
                            prevEngineWhiteCp = s.lastEngineWhiteCp,
                            engineIsWhite = s.engineWhite,
                            skill = s.engineSkill,
                            baseTimeMs = s.baseTimeMs,
                            remainingMs = remainingMs,
                            ply = plyBefore
                        )
                        val remainingPauseMs = (targetMs - elapsedMs).coerceAtLeast(0L)
                        if (remainingPauseMs > 0L) {
                            engineThinkJob = viewModelScope.launch(Dispatchers.Main) {
                                delay(remainingPauseMs)
                                completeEngineMove(s, gen, plyBefore, analysis)
                            }
                        } else {
                            completeEngineMove(s, gen, plyBefore, analysis)
                        }
                    },
                    onFailure = { err ->
                        _state.value = _state.value.copy(engineThinking = false)
                        if (!s.over) finishGame("Engine stopped: ${err.message}", "Error")
                    }
                )
            }
        }
    }

    private fun completeEngineMove(
        s: GameSession,
        gen: Int,
        plyBefore: Int,
        analysis: AnalysisResult
    ) {
        if (gen != engineGen || session !== s || s.over || s.moveHistory.size != plyBefore) return
        engineThinkJob = null
        _state.value = _state.value.copy(engineThinking = false)
        HumanThinkTime.whiteScoreCp(analysis)?.let { s.lastEngineWhiteCp = it }
        val move = s.game.pos.uciToMove(analysis.bestMoveUci) ?: return
        applyMoveInternal(move)
        if (!s.over && s.myTurn()) {
            processNextPremove()
        }
    }

    // endregion

    // region Move input & premoves

    fun legalTargets(from: Int): List<Int> {
        val s = session ?: return emptyList()
        if (s.over || !s.myTurn() || s.viewedPly != s.positionHistory.lastIndex) return emptyList()
        return s.game.legalMoves(from).map { it.to }.distinct()
    }

    fun premoveTargets(from: Int): List<Int> {
        val s = session ?: return emptyList()
        if (s.over || s.myTurn() || s.viewedPly != s.positionHistory.lastIndex) return emptyList()
        val board = previewBoard(s, s.game.pos.b)
        return premoveTargets(board, from, s.iAmWhite)
    }

    fun playMove(from: Int, to: Int) {
        val s = session ?: return
        if (s.over || !s.myTurn() || s.viewedPly != s.positionHistory.lastIndex) return
        if (s.game.needsPromotion(from, to)) {
            _state.value = _state.value.copy(promotion = PromotionPrompt(from, to))
            return
        }
        val move = s.game.find(from, to) ?: return
        applyMoveInternal(move)
    }

    fun queuePremove(from: Int, to: Int) {
        val s = session ?: return
        if (s.over || s.myTurn() || s.viewedPly != s.positionHistory.lastIndex) return
        val board = previewBoard(s, s.game.pos.b)
        val piece = board.getOrNull(from) ?: 0
        if (piece == 0 || (piece > 0) != s.iAmWhite) return
        if (to !in premoveTargets(board, from, s.iAmWhite)) return
        val promoRank = if (s.iAmWhite) 7 else 0
        val promo = if (abs(piece) == PAWN && to / 8 == promoRank) QUEEN else 0
        s.pendingPremoves.add(Move(from, to, promo))
        refresh(rebuildBoard = true, liveClocks = true)
    }

    fun clearPremoves() {
        val s = session ?: return
        if (s.pendingPremoves.isEmpty()) return
        s.pendingPremoves.clear()
        refresh(rebuildBoard = true, liveClocks = true)
    }

    private fun processNextPremove() {
        val s = session ?: return
        if (s.over || !s.myTurn() || s.pendingPremoves.isEmpty()) return
        val next = s.pendingPremoves.removeAt(0)
        val legal = s.game.find(next.from, next.to, next.promo)
            ?: if (s.game.needsPromotion(next.from, next.to)) s.game.find(next.from, next.to, QUEEN) else null
        if (legal == null) {
            s.pendingPremoves.clear()
            refresh()
            return
        }
        applyMoveInternal(legal)
    }

    fun confirmPromotion(pieceType: Int) {
        val s = session ?: return
        val prompt = _state.value.promotion ?: return
        val move = s.game.find(prompt.from, prompt.to, pieceType)
            ?: s.game.find(prompt.from, prompt.to, QUEEN)
        _state.value = _state.value.copy(promotion = null)
        if (move != null) applyMoveInternal(move)
    }

    fun cancelPromotion() {
        _state.value = _state.value.copy(promotion = null)
        refresh(rebuildBoard = false)
    }

    private fun applyMoveInternal(move: Move) {
        val s = session ?: return
        if (s.over) return
        _state.value = _state.value.copy(
            takebackSent = false,
            takebackPlies = 0,
            takebackDeclined = false,
            addTimeDeclined = false
        )
        commitClockElapsed(s)
        s.game.play(move)
        s.recordMove(move)
        s.clockAnchor = SystemClock.elapsedRealtime()

        if (!s.againstStockfish) {
            conn?.send(GameProtocol.encode(NetMsg.MoveMsg(move.uci(), s.clockWhiteMs, s.clockBlackMs)))
        }

        val result = s.game.result
        if (result != null) {
            finishGame(result, titleForResult(result, s.iAmWhite))
            return
        }
        refresh()
        if (s.againstStockfish) maybeTriggerEngineMove()
    }

    fun viewPly(ply: Int) {
        val s = session ?: return
        s.viewedPly = ply.coerceIn(0, s.positionHistory.lastIndex)
        refresh(rebuildBoard = true, liveClocks = true)
    }

    fun flip() {
        _state.value = _state.value.copy(flipped = !_state.value.flipped)
    }

    // endregion

    // region Match lifecycle

    private fun startFriendMatch(white: Boolean, baseTimeMs: Long, hostRole: Boolean) {
        stopStockfish()
        val newSession = GameSession(
            againstStockfish = false,
            iAmWhite = white,
            baseTimeMs = baseTimeMs,
            hostRole = hostRole
        )
        beginSession(newSession)
    }

    private fun attachFriendConnection(c: Connection) {
        conn = c
        c.listen(
            onLine = { line -> viewModelScope.launch(Dispatchers.Main) { onNetLine(line) } },
            onClose = { viewModelScope.launch(Dispatchers.Main) { onNetDisconnected() } }
        )
    }

    private fun sendResumeSnapshot(s: GameSession) {
        commitClockElapsed(s)
        conn?.send(
            GameProtocol.encode(
                NetMsg.Resume(
                    youAreWhite = !s.iAmWhite,
                    baseTimeMs = s.baseTimeMs,
                    whiteMs = s.clockWhiteMs,
                    blackMs = s.clockBlackMs,
                    ucis = s.moveSnapshots.drop(1).mapNotNull { it?.uci() }
                )
            )
        )
    }

    private fun resumeSession(s: GameSession) {
        s.over = false
        s.opponentDrawOfferPending = false
        s.myDrawOfferPending = false
        s.gameSaved = false
        s.lastSavedGame = null
        s.pendingPremoves.clear()
        s.clockAnchor = SystemClock.elapsedRealtime()
        addTimeRequestedAtPly = -1
        _state.value = _state.value.copy(
            started = true,
            over = false,
            result = null,
            overTitle = null,
            peerDisconnected = false,
            canResume = false,
            connecting = false,
            hosting = false,
            lobbyConnected = false,
            lobbyError = null,
            rematchSent = false,
            rematchIncoming = false,
            rematchDeclined = false,
            drawSent = false,
            drawIncoming = false,
            takebackSent = false,
            takebackPlies = 0,
            takebackIncoming = null,
            takebackDeclined = false,
            addTimeSentMs = 0L,
            addTimeIncomingMs = null,
            addTimeDeclined = false,
            engineThinking = false,
            savedGameId = null
        )
        refresh(rebuildBoard = true)
        if (!s.isUnlimited) startTicker()
    }

    private fun beginSession(newSession: GameSession) {
        session = newSession
        newSession.clockAnchor = 0L
        addTimeRequestedAtPly = -1
        _state.value = MatchState(
            started = true,
            iAmWhite = newSession.iAmWhite,
            againstStockfish = newSession.againstStockfish,
            unlimitedTime = newSession.isUnlimited,
            whiteMs = newSession.clockWhiteMs,
            blackMs = newSession.clockBlackMs,
            flipped = !newSession.iAmWhite,
            opponentName = if (newSession.againstStockfish) "Stockfish (${newSession.stockfishLevelName()})" else "Friend"
        )
        refresh(rebuildBoard = true)
        if (!newSession.isUnlimited) startTicker()
    }

    private fun beginSessionFromResume(s: GameSession) {
        s.clockAnchor = SystemClock.elapsedRealtime()
        s.over = false
        s.opponentDrawOfferPending = false
        s.myDrawOfferPending = false
        s.pendingPremoves.clear()
        addTimeRequestedAtPly = -1
        _state.value = MatchState(
            started = true,
            iAmWhite = s.iAmWhite,
            againstStockfish = s.againstStockfish,
            unlimitedTime = s.isUnlimited,
            whiteMs = s.clockWhiteMs,
            blackMs = s.clockBlackMs,
            flipped = !s.iAmWhite,
            opponentName = "Friend"
        )
        refresh(rebuildBoard = true)
        if (!s.isUnlimited) startTicker()
    }

    private fun tryRestoreSession(msg: NetMsg.Resume): GameSession? {
        val existing = session
        val hostRole = existing?.hostRole ?: false
        if (existing != null && !existing.againstStockfish) {
            // If we already have the same game, keep local session (host/authoritative local state).
            val localUcis = existing.moveSnapshots.drop(1).mapNotNull { it?.uci() }
            if (existing.iAmWhite == msg.youAreWhite && existing.baseTimeMs == msg.baseTimeMs && localUcis == msg.ucis) {
                existing.clockWhiteMs = msg.whiteMs
                existing.clockBlackMs = msg.blackMs
                existing.hostRole = hostRole
                return existing
            }
        }

        val rebuilt = GameSession(
            againstStockfish = false,
            iAmWhite = msg.youAreWhite,
            baseTimeMs = msg.baseTimeMs,
            hostRole = hostRole
        )
        rebuilt.replayMoves(msg.ucis)
        // Validate replay produced exactly requested moves.
        val replayed = rebuilt.moveSnapshots.drop(1).mapNotNull { it?.uci() }
        if (replayed != msg.ucis) return null
        rebuilt.clockWhiteMs = msg.whiteMs
        rebuilt.clockBlackMs = msg.blackMs
        rebuilt.viewedPly = rebuilt.positionHistory.lastIndex
        return rebuilt
    }

    private fun finishGame(resultMessage: String, dialogTitle: String) {
        val s = session ?: return
        if (s.over) return
        s.over = true
        s.pendingPremoves.clear()
        s.myDrawOfferPending = false
        s.opponentDrawOfferPending = false
        addTimeRequestedAtPly = -1
        ticker?.cancel()
        ticker = null
        engineThinkJob?.cancel()
        engineThinkJob = null
        engine?.cancelSearch()
        s.viewedPly = s.positionHistory.lastIndex

        val saved = if (!s.gameSaved && s.moveHistory.isNotEmpty()) {
            s.gameSaved = true
            s.toSavedGame(resultMessage).also {
                s.lastSavedGame = it
                GameHistoryStore.save(getApplication(), it)
            }
        } else {
            s.lastSavedGame
        }

        _state.value = _state.value.copy(
            over = true,
            result = resultMessage,
            overTitle = dialogTitle,
            engineThinking = false,
            canMove = false,
            promotion = null,
            drawSent = false,
            drawIncoming = false,
            takebackSent = false,
            takebackPlies = 0,
            takebackIncoming = null,
            takebackDeclined = false,
            addTimeSentMs = 0L,
            addTimeIncomingMs = null,
            addTimeDeclined = false,
            premoves = emptyList(),
            premoveSquares = emptySet(),
            savedGameId = saved?.id
        )
        refresh(rebuildBoard = true, liveClocks = false)
    }

    fun leaveMatch() {
        stopAll()
    }

    private fun stopAll() {
        ticker?.cancel()
        ticker = null
        server?.stop()
        server = null
        conn?.close()
        conn = null
        NetworkDiscovery.clearNetworkBinding(getApplication())
        stopStockfish()
        session = null
        addTimeRequestedAtPly = -1
        lastPeerIp = ""
        _state.value = MatchState()
    }

    private fun stopStockfish() {
        engineGen++
        engineThinkJob?.cancel()
        engineThinkJob = null
        engine?.close()
        engine = null
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (isActive) {
                delay(200)
                val s = session ?: break
                if (s.over) break
                updateLiveClocks(s)
            }
        }
    }

    private fun updateLiveClocks(s: GameSession) {
        if (s.isUnlimited || s.over || s.moveHistory.isEmpty() || s.clockAnchor <= 0L) return
        val now = SystemClock.elapsedRealtime()
        val elapsed = (now - s.clockAnchor).coerceAtLeast(0L)
        val liveWhite = if (s.game.pos.white) (s.clockWhiteMs - elapsed).coerceAtLeast(0L) else s.clockWhiteMs
        val liveBlack = if (!s.game.pos.white) (s.clockBlackMs - elapsed).coerceAtLeast(0L) else s.clockBlackMs

        _state.value = _state.value.copy(whiteMs = liveWhite, blackMs = liveBlack)

        if (liveWhite == 0L && s.game.pos.white) {
            s.clockWhiteMs = 0L
            onSideFlagged(whiteFlagged = true)
        } else if (liveBlack == 0L && !s.game.pos.white) {
            s.clockBlackMs = 0L
            onSideFlagged(whiteFlagged = false)
        }
    }

    private fun commitClockElapsed(s: GameSession) {
        if (s.isUnlimited) return
        val now = SystemClock.elapsedRealtime()
        if (s.moveHistory.isEmpty() || s.clockAnchor <= 0L) {
            s.clockAnchor = now
            return
        }
        val elapsed = (now - s.clockAnchor).coerceAtLeast(0L)
        if (s.game.pos.white) {
            s.clockWhiteMs = (s.clockWhiteMs - elapsed).coerceAtLeast(0L)
        } else {
            s.clockBlackMs = (s.clockBlackMs - elapsed).coerceAtLeast(0L)
        }
        s.clockAnchor = now
    }

    private fun onSideFlagged(whiteFlagged: Boolean) {
        val s = session ?: return
        if (s.over) return
        if (!s.againstStockfish && whiteFlagged == s.iAmWhite) {
            conn?.send(GameProtocol.encode(NetMsg.Flag(whiteFlagged)))
        }
        val resultMsg = if (whiteFlagged) "Time out - Black wins" else "Time out - White wins"
        val won = whiteFlagged != s.iAmWhite
        finishGame(resultMsg, if (won) "You win!" else "Time out")
    }

    // endregion

    // region Networking

    private fun onNetLine(line: String) {
        val msg = GameProtocol.parse(line) ?: return
        val s = session
        when (msg) {
            is NetMsg.Start -> {
                _state.value = _state.value.copy(
                    connecting = false,
                    hosting = false,
                    lobbyConnected = false
                )
                startFriendMatch(msg.white, msg.baseTimeMs, hostRole = false)
            }

            is NetMsg.Resume -> {
                val resumed = tryRestoreSession(msg)
                if (resumed != null) {
                    session = resumed
                    beginSessionFromResume(resumed)
                    _state.value = _state.value.copy(
                        connecting = false,
                        hosting = false,
                        lobbyConnected = false,
                        lobbyError = null
                    )
                } else {
                    _state.value = _state.value.copy(
                        connecting = false,
                        hosting = false,
                        lobbyConnected = false,
                        lobbyError = "Could not resume game (state mismatch)"
                    )
                }
            }

            is NetMsg.MoveMsg -> {
                if (s == null || s.over) return
                val move = s.game.pos.uciToMove(msg.uci) ?: return
                _state.value = _state.value.copy(
                    takebackSent = false,
                    takebackPlies = 0,
                    takebackDeclined = false,
                    addTimeDeclined = false
                )
                if (msg.whiteMs == null || msg.blackMs == null) {
                    commitClockElapsed(s)
                }
                s.game.play(move)
                s.recordMove(move)
                if (msg.whiteMs != null && msg.blackMs != null) {
                    s.clockWhiteMs = msg.whiteMs
                    s.clockBlackMs = msg.blackMs
                }
                s.clockAnchor = SystemClock.elapsedRealtime()
                val res = s.game.result
                if (res != null) {
                    finishGame(res, titleForResult(res, s.iAmWhite))
                } else {
                    refresh()
                    processNextPremove()
                }
            }

            is NetMsg.Flag -> {
                if (s == null || s.over) return
                if (msg.whiteFlagged) s.clockWhiteMs = 0L else s.clockBlackMs = 0L
                val resultMsg = if (msg.whiteFlagged) "Time out - Black wins" else "Time out - White wins"
                val won = msg.whiteFlagged != s.iAmWhite
                finishGame(resultMsg, if (won) "You win!" else "Time out")
            }

            NetMsg.Resign -> {
                if (s == null || s.over) return
                val resultMsg = if (s.iAmWhite) "Resignation - White wins" else "Resignation - Black wins"
                finishGame(resultMsg, "Opponent resigned")
            }

            NetMsg.Draw -> {
                if (s == null || s.over) return
                s.opponentDrawOfferPending = true
                _state.value = _state.value.copy(drawIncoming = true)
            }

            NetMsg.Accept -> {
                if (s == null || s.over) return
                s.myDrawOfferPending = false
                finishGame("Draw by agreement", "Draw")
            }

            NetMsg.Decline -> {
                s?.myDrawOfferPending = false
                _state.value = _state.value.copy(drawSent = false)
            }

            is NetMsg.Chat -> {
                if (s == null || s.againstStockfish) return
                s.chatMessages.add(ChatMessage(fromMe = false, text = msg.text, timestampMs = System.currentTimeMillis()))
                _state.value = _state.value.copy(
                    chat = s.chatMessages.toList(),
                    unreadChat = _state.value.unreadChat + 1
                )
            }

            NetMsg.Rematch -> {
                if (s == null || !s.over) return
                _state.value = _state.value.copy(rematchIncoming = true)
            }

            NetMsg.RematchAccept -> {
                if (s == null || !s.over) return
                startFriendMatch(!s.iAmWhite, s.baseTimeMs, hostRole = s.hostRole == true)
            }

            NetMsg.RematchDecline -> {
                _state.value = _state.value.copy(rematchSent = false, rematchDeclined = true)
            }

            is NetMsg.Takeback -> {
                if (s == null || s.over || s.moveHistory.size < msg.plies) {
                    conn?.send(GameProtocol.encode(NetMsg.TakebackDecline))
                    return
                }
                _state.value = _state.value.copy(takebackIncoming = msg.plies, takebackDeclined = false)
            }

            NetMsg.TakebackAccept -> {
                if (s == null || s.over) return
                val plies = _state.value.takebackPlies
                if (plies <= 0) return
                commitClockElapsed(s)
                s.undoPlies(plies)
                s.clockAnchor = SystemClock.elapsedRealtime()
                _state.value = _state.value.copy(
                    takebackSent = false,
                    takebackPlies = 0,
                    takebackDeclined = false,
                    addTimeDeclined = false
                )
                refresh()
            }

            NetMsg.TakebackDecline -> {
                _state.value = _state.value.copy(
                    takebackSent = false,
                    takebackPlies = 0,
                    takebackDeclined = true
                )
            }

            is NetMsg.AddTime -> {
                if (s == null || s.over || s.isUnlimited || _state.value.addTimeIncomingMs != null) {
                    conn?.send(GameProtocol.encode(NetMsg.AddTimeDecline))
                    return
                }
                _state.value = _state.value.copy(addTimeIncomingMs = msg.extraMs, addTimeDeclined = false)
            }

            is NetMsg.AddTimeAccept -> {
                if (s == null || s.over || s.isUnlimited) return
                val sentMs = _state.value.addTimeSentMs
                if (sentMs <= 0L) return
                val extraMs = if (msg.extraMs == sentMs) msg.extraMs else sentMs
                commitClockElapsed(s)
                s.addTime(forWhite = s.iAmWhite, extraMs = extraMs)
                val movedWhilePending = addTimeRequestedAtPly in 0 until s.moveHistory.size
                addTimeRequestedAtPly = -1
                _state.value = _state.value.copy(addTimeSentMs = 0L, addTimeDeclined = false)
                if (movedWhilePending) {
                    conn?.send(GameProtocol.encode(NetMsg.ClockSync(s.clockWhiteMs, s.clockBlackMs)))
                }
                refresh()
            }

            NetMsg.AddTimeDecline -> {
                addTimeRequestedAtPly = -1
                _state.value = _state.value.copy(addTimeSentMs = 0L, addTimeDeclined = true)
            }

            is NetMsg.ClockSync -> {
                if (s == null || s.over || s.isUnlimited) return
                s.clockWhiteMs = msg.whiteMs
                s.clockBlackMs = msg.blackMs
                s.clockAnchor = SystemClock.elapsedRealtime()
                refresh()
            }
        }
    }

    private fun onNetDisconnected() {
        val s = session
        conn = null
        if (s != null && !s.againstStockfish && !s.over) {
            // Freeze the match so it can be resumed from the last known position.
            commitClockElapsed(s)
            ticker?.cancel()
            ticker = null
            engineThinkJob?.cancel()
            engineThinkJob = null
            s.pendingPremoves.clear()
            s.myDrawOfferPending = false
            s.opponentDrawOfferPending = false
            _state.value = _state.value.copy(
                peerDisconnected = true,
                canResume = true,
                result = "Connection lost",
                overTitle = "Disconnected",
                canMove = false,
                drawSent = false,
                drawIncoming = false,
                takebackSent = false,
                takebackPlies = 0,
                takebackIncoming = null,
                addTimeSentMs = 0L,
                addTimeIncomingMs = null,
                rematchSent = false,
                rematchIncoming = false,
                engineThinking = false
            )
            refresh(rebuildBoard = true, liveClocks = false)
        } else if (s != null && !s.againstStockfish && s.over) {
            _state.value = _state.value.copy(
                peerDisconnected = true,
                canResume = false,
                rematchSent = false,
                rematchIncoming = false
            )
        } else if (_state.value.hosting || _state.value.connecting) {
            _state.value = _state.value.copy(
                hosting = false,
                connecting = false,
                lobbyConnected = false,
                lobbyError = "Connection closed"
            )
        }
    }

    // endregion

    // region In-match actions

    fun offerDraw() {
        val s = session ?: return
        if (s.over || s.againstStockfish || s.myDrawOfferPending) return
        s.myDrawOfferPending = true
        conn?.send(GameProtocol.encode(NetMsg.Draw))
        _state.value = _state.value.copy(drawSent = true)
    }

    fun respondDraw(accept: Boolean) {
        val s = session ?: return
        s.opponentDrawOfferPending = false
        conn?.send(GameProtocol.encode(if (accept) NetMsg.Accept else NetMsg.Decline))
        _state.value = _state.value.copy(drawIncoming = false)
        if (accept) finishGame("Draw by agreement", "Draw")
    }

    fun resign() {
        val s = session ?: return
        if (s.over) return
        if (!s.againstStockfish) conn?.send(GameProtocol.encode(NetMsg.Resign))
        val resultMsg = if (s.iAmWhite) "Resignation - Black wins" else "Resignation - White wins"
        finishGame(resultMsg, "You resigned")
    }

    fun requestRematch() {
        val s = session ?: return
        if (!s.over) return
        if (s.againstStockfish) {
            startStockfish(s.engineSkill, !s.iAmWhite, s.baseTimeMs)
        } else {
            if (_state.value.peerDisconnected) return
            conn?.send(GameProtocol.encode(NetMsg.Rematch))
            _state.value = _state.value.copy(rematchSent = true, rematchDeclined = false)
        }
    }

    fun respondRematch(accept: Boolean) {
        val s = session ?: return
        if (!s.over) return
        _state.value = _state.value.copy(rematchIncoming = false)
        if (accept) {
            if (_state.value.peerDisconnected) return
            conn?.send(GameProtocol.encode(NetMsg.RematchAccept))
            startFriendMatch(!s.iAmWhite, s.baseTimeMs, hostRole = s.hostRole == true)
        } else {
            conn?.send(GameProtocol.encode(NetMsg.RematchDecline))
        }
    }

    fun sendChat(text: String) {
        val s = session ?: return
        val body = text.trim()
        if (body.isEmpty() || s.againstStockfish || _state.value.peerDisconnected) return
        conn?.send(GameProtocol.encode(NetMsg.Chat(body)))
        s.chatMessages.add(ChatMessage(fromMe = true, text = body, timestampMs = System.currentTimeMillis()))
        _state.value = _state.value.copy(chat = s.chatMessages.toList())
    }

    fun markChatRead() {
        _state.value = _state.value.copy(unreadChat = 0)
    }

    /**
     * Ask to take back the last move. Against Stockfish this happens immediately.
     * Against a friend the opponent has to accept, and both sides then undo together.
     */
    fun requestTakeback() {
        val s = session ?: return
        if (!_state.value.canTakeback) return
        val plies = if (s.game.pos.white == s.iAmWhite) 2 else 1

        if (s.againstStockfish) {
            if (engineThinkJob != null || _state.value.engineThinking) {
                engineThinkJob?.cancel()
                engineThinkJob = null
                engine?.cancelSearch()
            }
            commitClockElapsed(s)
            if (!s.undoPlies(plies)) return
            s.clockAnchor = SystemClock.elapsedRealtime()
            _state.value = _state.value.copy(engineThinking = false, takebackSent = false, takebackPlies = 0)
            refresh()
            return
        }

        if (_state.value.peerDisconnected || _state.value.takebackSent) return
        conn?.send(GameProtocol.encode(NetMsg.Takeback(plies)))
        _state.value = _state.value.copy(
            takebackSent = true,
            takebackPlies = plies,
            takebackDeclined = false
        )
    }

    fun respondTakeback(accept: Boolean) {
        val s = session ?: return
        val plies = _state.value.takebackIncoming ?: return
        if (s.over) {
            _state.value = _state.value.copy(takebackIncoming = null)
            return
        }
        _state.value = _state.value.copy(takebackIncoming = null)
        if (accept) {
            conn?.send(GameProtocol.encode(NetMsg.TakebackAccept))
            commitClockElapsed(s)
            s.undoPlies(plies)
            s.clockAnchor = SystemClock.elapsedRealtime()
            refresh()
        } else {
            conn?.send(GameProtocol.encode(NetMsg.TakebackDecline))
        }
    }

    /** Ask the opponent to add [extraMs] milliseconds to the requester's clock. */
    fun requestAddTime(extraMs: Long) {
        val s = session ?: return
        if (!_state.value.canRequestAddTime || extraMs <= 0L) return
        addTimeRequestedAtPly = s.moveHistory.size
        conn?.send(GameProtocol.encode(NetMsg.AddTime(extraMs)))
        _state.value = _state.value.copy(addTimeSentMs = extraMs, addTimeDeclined = false)
    }

    fun respondAddTime(accept: Boolean) {
        val s = session ?: return
        val extraMs = _state.value.addTimeIncomingMs ?: return
        _state.value = _state.value.copy(addTimeIncomingMs = null)
        if (s.over || s.isUnlimited) return
        if (accept) {
            commitClockElapsed(s)
            s.addTime(forWhite = !s.iAmWhite, extraMs = extraMs)
            conn?.send(GameProtocol.encode(NetMsg.AddTimeAccept(extraMs)))
            refresh()
        } else {
            conn?.send(GameProtocol.encode(NetMsg.AddTimeDecline))
        }
    }

    // endregion

    // region State projection

    private fun previewBoard(s: GameSession, base: IntArray): IntArray {
        if (s.pendingPremoves.isEmpty()) return base
        var board = base
        for (move in s.pendingPremoves) {
            board = applyPremoveBoard(board, move, s.iAmWhite)
        }
        return board
    }

    private fun refresh(rebuildBoard: Boolean = true, liveClocks: Boolean = true) {
        val s = session
        if (s == null) {
            _state.value = MatchState()
            return
        }
        val pos = s.positionHistory.getOrNull(s.viewedPly) ?: s.game.pos
        val lastPly = s.positionHistory.lastIndex
        val live = s.viewedPly == lastPly
        val lastMove = s.moveSnapshots.getOrNull(s.viewedPly)

        val showPremovePreview = live && !s.over && !s.myTurn() && s.pendingPremoves.isNotEmpty()
        val displayBoard = if (showPremovePreview) previewBoard(s, pos.b) else pos.b
        val premoveSquares = if (showPremovePreview) {
            s.pendingPremoves.flatMap { listOf(it.from, it.to) }.toSet()
        } else emptySet()

        val capturedWhite = capturedFromBoard(pos.b, whitePieces = true)
        val capturedBlack = capturedFromBoard(pos.b, whitePieces = false)
        val whiteMat = materialValue(capturedBlack)
        val blackMat = materialValue(capturedWhite)

        val now = SystemClock.elapsedRealtime()
        val elapsed = if (liveClocks && !s.isUnlimited && s.moveHistory.isNotEmpty() && s.clockAnchor > 0L && !s.over) {
            (now - s.clockAnchor).coerceAtLeast(0L)
        } else 0L
        val white = if (liveClocks && !s.isUnlimited && s.moveHistory.isNotEmpty() && !s.over && s.game.pos.white) {
            (s.clockWhiteMs - elapsed).coerceAtLeast(0L)
        } else s.clockWhiteMs
        val black = if (liveClocks && !s.isUnlimited && s.moveHistory.isNotEmpty() && !s.over && !s.game.pos.white) {
            (s.clockBlackMs - elapsed).coerceAtLeast(0L)
        } else s.clockBlackMs

        _state.value = _state.value.copy(
            started = true,
            board = if (rebuildBoard) displayBoard.toList() else _state.value.board,
            whiteToMove = pos.white,
            iAmWhite = s.iAmWhite,
            againstStockfish = s.againstStockfish,
            unlimitedTime = s.isUnlimited,
            whiteMs = white,
            blackMs = black,
            moveHistory = s.moveHistory.toList(),
            viewedPly = s.viewedPly,
            lastPly = lastPly,
            lastMove = lastMove,
            checkSquare = if (pos.inCheck()) pos.kingSq(pos.white) else -1,
            over = s.over,
            result = s.game.result ?: _state.value.result,
            canMove = !s.over && !_state.value.peerDisconnected && s.myTurn() && live,
            premoves = if (showPremovePreview) s.pendingPremoves.toList() else emptyList(),
            premoveSquares = premoveSquares,
            capturedWhitePieces = capturedWhite,
            capturedBlackPieces = capturedBlack,
            whiteMaterialLead = (whiteMat - blackMat).coerceAtLeast(0),
            blackMaterialLead = (blackMat - whiteMat).coerceAtLeast(0),
            drawSent = s.myDrawOfferPending,
            drawIncoming = s.opponentDrawOfferPending,
            chat = s.chatMessages.toList()
        )
    }

    private fun titleForResult(result: String, iAmWhite: Boolean): String = when {
        "White wins" in result -> if (iAmWhite) "You win!" else "White wins"
        "Black wins" in result -> if (!iAmWhite) "You win!" else "Black wins"
        else -> "Draw"
    }

    // endregion
}
