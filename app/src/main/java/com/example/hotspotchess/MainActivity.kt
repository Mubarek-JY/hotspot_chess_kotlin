package com.example.hotspotchess

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.example.hotspotchess.core.BISHOP
import com.example.hotspotchess.core.KNIGHT
import com.example.hotspotchess.core.Move
import com.example.hotspotchess.core.Pgn
import com.example.hotspotchess.core.QUEEN
import com.example.hotspotchess.core.ROOK
import com.example.hotspotchess.data.AppSettings
import com.example.hotspotchess.data.GameHistoryStore
import com.example.hotspotchess.data.SavedGame
import com.example.hotspotchess.data.SettingsStore
import com.example.hotspotchess.engine.StockfishClient
import com.example.hotspotchess.game.ChatMessage
import com.example.hotspotchess.game.GameSession
import com.example.hotspotchess.net.Connection
import com.example.hotspotchess.net.GameProtocol
import com.example.hotspotchess.net.NetMsg
import com.example.hotspotchess.net.NetworkDiscovery
import com.example.hotspotchess.net.QrHelper
import com.example.hotspotchess.net.QrScanOutcome
import com.example.hotspotchess.net.Server
import com.example.hotspotchess.net.connectTo
import com.example.hotspotchess.ui.board.ChessPieces
import com.example.hotspotchess.ui.screens.ChatSheet
import com.example.hotspotchess.ui.screens.ChatSheetHandle
import com.example.hotspotchess.ui.screens.DrawerDest
import com.example.hotspotchess.ui.screens.GameOverDialog
import com.example.hotspotchess.ui.screens.GameOverDialogHandle
import com.example.hotspotchess.ui.screens.GameScreenController
import com.example.hotspotchess.ui.screens.HelpScreen
import com.example.hotspotchess.ui.screens.HistoryListScreen
import com.example.hotspotchess.ui.screens.HostColorChoice
import com.example.hotspotchess.ui.screens.HostLobbyController
import com.example.hotspotchess.ui.screens.MenuScreen
import com.example.hotspotchess.ui.screens.MoveHistorySheet
import com.example.hotspotchess.ui.screens.NavigationDrawer
import com.example.hotspotchess.ui.screens.PlayFriendScreen
import com.example.hotspotchess.ui.screens.ReplayScreenController
import com.example.hotspotchess.ui.screens.SettingsScreen
import com.example.hotspotchess.ui.screens.StockfishSetupScreen
import com.example.hotspotchess.ui.theme.AppTheme
import com.example.hotspotchess.ui.theme.Palette
import kotlin.random.Random

/** Main entry activity coordinating screens, local TCP networking, Stockfish matches, and clocks. */
class MainActivity : Activity() {

    private enum class Screen {
        MENU,
        PLAY_FRIEND,
        HOST_LOBBY,
        CONNECTING,
        STOCKFISH_SETUP,
        GAME,
        HISTORY,
        REPLAY,
        HELP,
        SETTINGS
    }

    private var screen = Screen.MENU
    private var helpReturnScreen = Screen.MENU
    private var replayReturnScreen = Screen.HISTORY

    private lateinit var settings: AppSettings
    private val mainHandler = Handler(Looper.getMainLooper())

    private var server: Server? = null
    private var conn: Connection? = null
    private var hostLobby: HostLobbyController? = null

    private var stockfish: StockfishClient? = null
    private var stockfishGen = 0

    private var session: GameSession? = null
    private var gameScreen: GameScreenController? = null
    private var replayScreen: ReplayScreenController? = null
    private var chatSheet: ChatSheetHandle? = null
    private var gameOverDialog: GameOverDialogHandle? = null

    private val tick = object : Runnable {
        override fun run() {
            updateLiveClocks()
            val s = session
            if (screen == Screen.GAME && s != null && !s.over) {
                mainHandler.postDelayed(this, 200L)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = SettingsStore.load(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        showMenu()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(tick)
        replayScreen?.close()
        chatSheet?.dismiss()
        gameOverDialog?.dismiss()
        stopNet()
        stopStockfish()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        when (val outcome = QrHelper.handleActivityResult(requestCode, resultCode, data)) {
            null -> super.onActivityResult(requestCode, resultCode, data)
            QrScanOutcome.Canceled -> Unit
            QrScanOutcome.Invalid ->
                Toast.makeText(this, "Not a Passed Pawn QR code", Toast.LENGTH_SHORT).show()
            is QrScanOutcome.HostIp -> joinHost(outcome.ip)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when (screen) {
            Screen.MENU -> finish()
            Screen.PLAY_FRIEND, Screen.STOCKFISH_SETUP, Screen.HISTORY, Screen.SETTINGS -> showMenu()
            Screen.HELP -> when (helpReturnScreen) {
                Screen.PLAY_FRIEND -> showPlayFriend()
                else -> showMenu()
            }
            Screen.HOST_LOBBY, Screen.CONNECTING -> {
                stopNet()
                showPlayFriend()
            }
            Screen.REPLAY -> {
                replayScreen?.close()
                replayScreen = null
                if (replayReturnScreen == Screen.GAME && session != null && gameScreen != null) {
                    showExistingGameScreen()
                } else {
                    showHistory()
                }
            }
            Screen.GAME -> confirmExitGame()
        }
    }

    private fun currentPalette(): Palette {
        val p = AppTheme.palette(this, settings)
        AppTheme.applyWindowTheme(this, p)
        return p
    }

    // region Screen navigation

    private fun showMenu() {
        screen = Screen.MENU
        stopAllMatchState()
        val p = currentPalette()
        val savedCount = GameHistoryStore.load(this).size
        setContentView(
            MenuScreen.build(
                activity = this,
                p = p,
                savedCount = savedCount,
                onOpenDrawer = { openDrawer() },
                onPlayFriend = { showPlayFriend() },
                onPlayStockfish = { showStockfishSetup() },
                onGameHistory = { showHistory() }
            )
        )
    }

    private fun openDrawer() {
        val p = currentPalette()
        val savedCount = GameHistoryStore.load(this).size
        NavigationDrawer.show(this, p, savedCount) { dest ->
            when (dest) {
                DrawerDest.HOME -> if (screen != Screen.MENU) showMenu()
                DrawerDest.PLAY_FRIEND -> showPlayFriend()
                DrawerDest.PLAY_STOCKFISH -> showStockfishSetup()
                DrawerDest.GAME_HISTORY -> showHistory()
                DrawerDest.HELP -> showHelp(Screen.MENU)
                DrawerDest.SETTINGS -> showSettings()
            }
        }
    }

    private fun showPlayFriend() {
        screen = Screen.PLAY_FRIEND
        stopAllMatchState()
        val p = currentPalette()
        setContentView(
            PlayFriendScreen.build(
                activity = this,
                p = p,
                onBack = { showMenu() },
                onHostGame = { startHostLobby() },
                onJoinIp = { ip -> joinHost(ip) },
                onScanQr = { QrHelper.launchScanner(this) },
                onHelp = { showHelp(Screen.PLAY_FRIEND) }
            )
        )
    }

    private fun showStockfishSetup() {
        screen = Screen.STOCKFISH_SETUP
        stopAllMatchState()
        val p = currentPalette()
        setContentView(
            StockfishSetupScreen.build(
                activity = this,
                p = p,
                onBack = { showMenu() },
                onStart = { skill, playerWhite, baseTimeMs ->
                    startStockfishMatch(skill, playerWhite, baseTimeMs)
                }
            )
        )
    }

    private fun showHistory() {
        screen = Screen.HISTORY
        val p = currentPalette()
        setContentView(
            HistoryListScreen.build(
                activity = this,
                p = p,
                onBack = { showMenu() },
                onOpenAnalysis = { saved -> showReplay(saved, Screen.HISTORY) },
                onRefreshRequested = { showHistory() }
            )
        )
    }

    private fun showReplay(entry: SavedGame, returnTo: Screen) {
        replayReturnScreen = returnTo
        screen = Screen.REPLAY
        replayScreen?.close()
        val p = currentPalette()
        val controller = ReplayScreenController(
            activity = this,
            p = p,
            settings = settings,
            entry = entry,
            onBack = {
                replayScreen?.close()
                replayScreen = null
                if (replayReturnScreen == Screen.GAME && session != null && gameScreen != null) {
                    showExistingGameScreen()
                } else {
                    showHistory()
                }
            }
        )
        replayScreen = controller
        setContentView(controller.buildView())
    }

    private fun showHelp(returnTo: Screen) {
        helpReturnScreen = returnTo
        screen = Screen.HELP
        val p = currentPalette()
        setContentView(
            HelpScreen.build(this, p) {
                if (helpReturnScreen == Screen.PLAY_FRIEND) showPlayFriend() else showMenu()
            }
        )
    }

    private fun showSettings() {
        screen = Screen.SETTINGS
        val p = currentPalette()
        setContentView(
            SettingsScreen.build(
                activity = this,
                p = p,
                currentSettings = settings,
                onSettingsChanged = { updated ->
                    val needsRebuild = updated.themeMode != settings.themeMode ||
                        updated.boardPalette != settings.boardPalette
                    settings = updated
                    SettingsStore.save(this, updated)
                    if (needsRebuild) {
                        showSettings()
                    }
                },
                onBack = { showMenu() }
            )
        )
    }

    private fun showExistingGameScreen() {
        val controller = gameScreen ?: return showMenu()
        screen = Screen.GAME
        currentPalette()
        setContentView(controller.buildView())
        val s = session
        if (s != null && !s.over && s.moveHistory.isNotEmpty()) {
            mainHandler.removeCallbacks(tick)
            mainHandler.post(tick)
        }
    }

    // endregion

    // region Local Wi-Fi Host & Join

    private fun startHostLobby() {
        stopAllMatchState()
        screen = Screen.HOST_LOBBY
        val p = currentPalette()
        val lobby = HostLobbyController(this, p) {
            stopNet()
            showPlayFriend()
        }
        hostLobby = lobby
        setContentView(lobby.buildView())

        val srv = Server()
        server = srv
        srv.start(
            onConn = { c ->
                runOnUiThread {
                    if (screen != Screen.HOST_LOBBY) {
                        c.close()
                        return@runOnUiThread
                    }
                    onHostConnected(c)
                }
            },
            onError = { err ->
                runOnUiThread {
                    if (screen == Screen.HOST_LOBBY) {
                        Toast.makeText(this, "Host failed: $err", Toast.LENGTH_LONG).show()
                        stopNet()
                        showPlayFriend()
                    }
                }
            }
        )
    }

    private fun onHostConnected(c: Connection) {
        val lobby = hostLobby
        val colorChoice = lobby?.selectedColor ?: HostColorChoice.RANDOM
        val timeMs = lobby?.selectedTimeMs ?: (5 * 60 * 1000L)
        val hostWhite = when (colorChoice) {
            HostColorChoice.RANDOM -> Random.nextBoolean()
            HostColorChoice.WHITE -> true
            HostColorChoice.BLACK -> false
        }
        hostLobby = null
        conn = c
        c.listen(
            onLine = { line -> runOnUiThread { onNetLine(line) } },
            onClose = { runOnUiThread { onNetDisconnected() } }
        )
        c.send(GameProtocol.encode(NetMsg.Start(white = !hostWhite, baseTimeMs = timeMs)))
        startFriendMatch(white = hostWhite, baseTimeMs = timeMs)
    }

    private fun joinHost(ip: String) {
        stopNet()
        stopStockfish()
        screen = Screen.CONNECTING
        val p = currentPalette()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(AppTheme.dp(this@MainActivity, 24), AppTheme.dp(this@MainActivity, 24), AppTheme.dp(this@MainActivity, 24), AppTheme.dp(this@MainActivity, 24))
            setBackgroundColor(p.bg)
            addView(ProgressBar(this@MainActivity), LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                bottomMargin = AppTheme.dp(this@MainActivity, 16)
            })
            addView(AppTheme.label(this@MainActivity, p, "Connecting to $ip…", 18f))
            addView(AppTheme.label(this@MainActivity, p, "Make sure both phones are on the same hotspot or Wi-Fi network.", 13f).apply {
                setTextColor(p.textMuted)
                setPadding(0, AppTheme.dp(this@MainActivity, 4), 0, AppTheme.dp(this@MainActivity, 20))
            })
            addView(AppTheme.secondaryButton(this@MainActivity, p, "Cancel") {
                stopNet()
                showPlayFriend()
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        setContentView(box)

        NetworkDiscovery.bindToWifi(this)
        connectTo(
            ip = ip,
            onOk = { c ->
                runOnUiThread {
                    if (screen != Screen.CONNECTING) {
                        c.close()
                        return@runOnUiThread
                    }
                    conn = c
                    c.listen(
                        onLine = { line -> runOnUiThread { onNetLine(line) } },
                        onClose = { runOnUiThread { onNetDisconnected() } }
                    )
                }
            },
            onError = { err ->
                runOnUiThread {
                    if (screen == Screen.CONNECTING) {
                        Toast.makeText(this, "Could not connect: $err", Toast.LENGTH_LONG).show()
                        stopNet()
                        showPlayFriend()
                    }
                }
            }
        )
    }

    private fun onNetDisconnected() {
        val s = session
        if (screen == Screen.GAME && s != null && !s.over) {
            finishGame("Connection lost", "Disconnected")
        }
    }

    private fun onNetLine(line: String) {
        val msg = GameProtocol.parse(line) ?: return
        val s = session
        when (msg) {
            is NetMsg.Start -> startFriendMatch(msg.white, msg.baseTimeMs)
            is NetMsg.MoveMsg -> {
                if (s == null || s.over) return
                val move = s.game.pos.uciToMove(msg.uci) ?: return
                s.game.play(move)
                s.recordMove(move)
                if (msg.whiteMs != null && msg.blackMs != null) {
                    s.clockWhiteMs = msg.whiteMs
                    s.clockBlackMs = msg.blackMs
                }
                s.clockAnchor = SystemClock.elapsedRealtime()
                gameScreen?.apply {
                    updateBoardView(move)
                    updateCapturedPieces()
                    updateClocks(s.clockWhiteMs, s.clockBlackMs)
                }
                val res = s.game.result
                if (res != null) {
                    s.pendingPremoves.clear()
                    gameScreen?.board()?.clearPremoves()
                    finishGame(res, titleForResult(res, s.iAmWhite))
                    return
                }
                mainHandler.removeCallbacks(tick)
                mainHandler.post(tick)
                processNextPremove()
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
                AlertDialog.Builder(this)
                    .setTitle("Draw Offer")
                    .setMessage("Your opponent offers a draw.")
                    .setPositiveButton("Accept") { _, _ ->
                        s.opponentDrawOfferPending = false
                        conn?.send(GameProtocol.encode(NetMsg.Accept))
                        finishGame("Draw by agreement", "Draw")
                    }
                    .setNegativeButton("Decline") { _, _ ->
                        s.opponentDrawOfferPending = false
                        conn?.send(GameProtocol.encode(NetMsg.Decline))
                    }
                    .show()
            }
            NetMsg.Accept -> {
                if (s == null || s.over) return
                s.myDrawOfferPending = false
                finishGame("Draw by agreement", "Draw")
            }
            NetMsg.Decline -> {
                s?.myDrawOfferPending = false
                Toast.makeText(this, "Draw offer declined", Toast.LENGTH_SHORT).show()
            }
            is NetMsg.Chat -> {
                if (s == null || s.againstStockfish) return
                s.chatMessages.add(ChatMessage(fromMe = false, text = msg.text, timestampMs = System.currentTimeMillis()))
                if (chatSheet?.isShowing() == true) {
                    chatSheet?.refresh()
                } else {
                    s.unreadChatCount++
                    gameScreen?.updateChatBadge()
                    Toast.makeText(this, "Friend: ${msg.text}", Toast.LENGTH_SHORT).show()
                }
            }
            NetMsg.Rematch -> {
                if (s == null || !s.over) return
                AlertDialog.Builder(this)
                    .setTitle("Rematch Request")
                    .setMessage("Your friend wants to play again (colors swapped).")
                    .setPositiveButton("Accept") { _, _ ->
                        gameOverDialog?.dismiss()
                        conn?.send(GameProtocol.encode(NetMsg.RematchAccept))
                        startFriendMatch(white = !s.iAmWhite, baseTimeMs = s.baseTimeMs)
                    }
                    .setNegativeButton("Decline") { _, _ ->
                        conn?.send(GameProtocol.encode(NetMsg.RematchDecline))
                    }
                    .show()
            }
            NetMsg.RematchAccept -> {
                if (s == null || !s.over) return
                gameOverDialog?.dismiss()
                startFriendMatch(white = !s.iAmWhite, baseTimeMs = s.baseTimeMs)
            }
            NetMsg.RematchDecline -> {
                gameOverDialog?.setRematchButtonState("Rematch declined", enabled = false)
                Toast.makeText(this, "Friend declined the rematch", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // endregion

    // region Match start & gameplay

    private fun startFriendMatch(white: Boolean, baseTimeMs: Long) {
        stopStockfish()
        startMatchInternal(
            GameSession(
                againstStockfish = false,
                iAmWhite = white,
                baseTimeMs = baseTimeMs
            )
        )
    }

    private fun startStockfishMatch(skill: Int, playerWhite: Boolean, baseTimeMs: Long) {
        stopNet()
        stopStockfish()
        val reason = StockfishClient.unavailableReason(this)
        if (reason != null) {
            Toast.makeText(this, reason, Toast.LENGTH_LONG).show()
            return
        }
        val matchSession = GameSession(
            againstStockfish = true,
            iAmWhite = playerWhite,
            baseTimeMs = baseTimeMs,
            engineSkill = skill
        )
        startMatchInternal(matchSession)

        val gen = ++stockfishGen
        val client = StockfishClient(this)
        stockfish = client
        gameScreen?.updateStatus("Starting Stockfish…")
        client.connect(
            onReady = {
                if (gen != stockfishGen || session !== matchSession) return@connect
                gameScreen?.updateStatus()
                maybeTriggerStockfishMove()
            },
            onError = { err ->
                if (gen != stockfishGen) return@connect
                Toast.makeText(this, "Stockfish error: $err", Toast.LENGTH_LONG).show()
                if (!matchSession.over) {
                    finishGame("Engine unavailable", "Error")
                }
            }
        )
    }

    private fun startMatchInternal(newSession: GameSession) {
        mainHandler.removeCallbacks(tick)
        chatSheet?.dismiss()
        chatSheet = null
        gameOverDialog?.dismiss()
        gameOverDialog = null
        replayScreen?.close()
        replayScreen = null

        session = newSession
        screen = Screen.GAME
        val p = currentPalette()
        val controller = GameScreenController(
            activity = this,
            p = p,
            settings = settings,
            session = newSession,
            onMoveInput = { from, to -> tryLocalMove(from, to) },
            onPremoveInput = { from, to, promo -> queuePremove(from, to, promo) },
            onClearPremoves = { clearPremoves() },
            onOptionsPressed = { openGameOptions() },
            onChatPressed = { openChatSheet() },
            onMovesPressed = { openMovesSheet() },
            onSelectPly = { targetPly -> selectGamePly(targetPly) }
        )
        gameScreen = controller
        setContentView(controller.buildView())
    }

    private fun selectGamePly(targetPly: Int) {
        val s = session ?: return
        val clamped = targetPly.coerceIn(0, s.positionHistory.lastIndex)
        s.viewedPly = clamped
        gameScreen?.updateBoardView()
    }

    private fun tryLocalMove(from: Int, to: Int) {
        val s = session ?: return
        if (s.over || !s.myTurn() || s.viewedPly != s.positionHistory.lastIndex) return
        if (s.game.needsPromotion(from, to)) {
            showPromotionDialog { promo ->
                val move = s.game.find(from, to, promo) ?: return@showPromotionDialog
                applyLocalMove(move)
            }
        } else {
            val move = s.game.find(from, to) ?: return
            applyLocalMove(move)
        }
    }

    private fun applyLocalMove(move: Move) {
        val s = session ?: return
        if (s.over) return
        commitClockElapsed(s)
        s.game.play(move)
        s.recordMove(move)
        s.clockAnchor = SystemClock.elapsedRealtime()

        if (!s.againstStockfish) {
            conn?.send(GameProtocol.encode(NetMsg.MoveMsg(move.uci(), s.clockWhiteMs, s.clockBlackMs)))
        }

        gameScreen?.apply {
            updateBoardView(move)
            updateCapturedPieces()
            updateClocks(s.clockWhiteMs, s.clockBlackMs)
        }

        val res = s.game.result
        if (res != null) {
            finishGame(res, titleForResult(res, s.iAmWhite))
            return
        }

        mainHandler.removeCallbacks(tick)
        mainHandler.post(tick)
        if (s.againstStockfish) {
            maybeTriggerStockfishMove()
        }
    }

    private fun queuePremove(from: Int, to: Int, promo: Int) {
        val s = session ?: return
        if (s.over || s.myTurn() || s.viewedPly != s.positionHistory.lastIndex) return
        s.pendingPremoves.add(Move(from, to, promo))
        gameScreen?.board()?.setPremoves(s.pendingPremoves)
        gameScreen?.updateStatus()
    }

    private fun clearPremoves() {
        val s = session ?: return
        s.pendingPremoves.clear()
        gameScreen?.board()?.clearPremoves()
        gameScreen?.updateStatus()
    }

    private fun processNextPremove() {
        val s = session ?: return
        if (s.over || !s.myTurn() || s.pendingPremoves.isEmpty()) return
        val next = s.pendingPremoves.removeAt(0)
        val legal = s.game.find(next.from, next.to, next.promo)
            ?: if (s.game.needsPromotion(next.from, next.to)) s.game.find(next.from, next.to, QUEEN) else null
        if (legal == null) {
            clearPremoves()
            return
        }
        gameScreen?.board()?.setPremoves(s.pendingPremoves)
        applyLocalMove(legal)
    }

    private fun maybeTriggerStockfishMove() {
        val s = session ?: return
        val client = stockfish ?: return
        if (!s.againstStockfish || s.over || s.game.pos.white != s.engineWhite || !client.isReady()) return

        val gen = stockfishGen
        val plyBefore = s.moveHistory.size
        val thinkMs = when (s.engineSkill) {
            3 -> 200L
            8 -> 450L
            14 -> 800L
            else -> 1200L
        }
        val fen = s.game.pos.fen(plyBefore / 2 + 1)
        client.bestMove(fen, s.engineSkill, thinkMs) { res ->
            if (gen != stockfishGen || session !== s || s.over || s.moveHistory.size != plyBefore) return@bestMove
            res.fold(
                onSuccess = { uci ->
                    val m = s.game.pos.uciToMove(uci) ?: return@fold
                    commitClockElapsed(s)
                    s.game.play(m)
                    s.recordMove(m)
                    s.clockAnchor = SystemClock.elapsedRealtime()
                    gameScreen?.apply {
                        updateBoardView(m)
                        updateCapturedPieces()
                        updateClocks(s.clockWhiteMs, s.clockBlackMs)
                    }
                    val gameRes = s.game.result
                    if (gameRes != null) {
                        s.pendingPremoves.clear()
                        gameScreen?.board()?.clearPremoves()
                        finishGame(gameRes, titleForResult(gameRes, s.iAmWhite))
                    } else {
                        mainHandler.removeCallbacks(tick)
                        mainHandler.post(tick)
                        processNextPremove()
                    }
                },
                onFailure = { err ->
                    if (!s.over) {
                        Toast.makeText(this, "Stockfish error: ${err.message}", Toast.LENGTH_LONG).show()
                        finishGame("Engine stopped", "Error")
                    }
                }
            )
        }
    }

    private fun commitClockElapsed(s: GameSession) {
        if (s.moveHistory.isEmpty() || s.clockAnchor <= 0L) return
        val now = SystemClock.elapsedRealtime()
        val elapsed = (now - s.clockAnchor).coerceAtLeast(0L)
        if (s.game.pos.white) {
            s.clockWhiteMs = (s.clockWhiteMs - elapsed).coerceAtLeast(0L)
        } else {
            s.clockBlackMs = (s.clockBlackMs - elapsed).coerceAtLeast(0L)
        }
    }

    private fun updateLiveClocks() {
        val s = session ?: return
        val screenCtrl = gameScreen ?: return
        if (screen != Screen.GAME || s.over) return
        if (s.moveHistory.isEmpty() || s.clockAnchor <= 0L) {
            screenCtrl.updateClocks(s.clockWhiteMs, s.clockBlackMs)
            return
        }
        val elapsed = (SystemClock.elapsedRealtime() - s.clockAnchor).coerceAtLeast(0L)
        val liveWhite = if (s.game.pos.white) (s.clockWhiteMs - elapsed).coerceAtLeast(0L) else s.clockWhiteMs
        val liveBlack = if (!s.game.pos.white) (s.clockBlackMs - elapsed).coerceAtLeast(0L) else s.clockBlackMs
        screenCtrl.updateClocks(liveWhite, liveBlack)

        if (liveWhite == 0L && s.game.pos.white) {
            s.clockWhiteMs = 0L
            onSideFlagged(whiteFlagged = true)
        } else if (liveBlack == 0L && !s.game.pos.white) {
            s.clockBlackMs = 0L
            onSideFlagged(whiteFlagged = false)
        }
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

    private fun finishGame(resultMessage: String, dialogTitle: String) {
        val s = session ?: return
        if (s.over) return
        s.over = true
        mainHandler.removeCallbacks(tick)
        stockfish?.cancelSearch()

        s.viewedPly = s.positionHistory.lastIndex
        gameScreen?.apply {
            board().canMove = false
            board().premoveEnabled = false
            updateBoardView()
            updateStatus(resultMessage)
        }

        val saved = if (!s.gameSaved && s.moveHistory.isNotEmpty()) {
            s.gameSaved = true
            s.toSavedGame(resultMessage).also {
                s.lastSavedGame = it
                GameHistoryStore.save(this, it)
            }
        } else {
            s.lastSavedGame ?: s.toSavedGame(resultMessage)
        }

        val p = currentPalette()
        gameOverDialog = GameOverDialog.show(
            activity = this,
            p = p,
            session = s,
            savedGame = saved,
            title = dialogTitle,
            subtitle = resultMessage,
            onRematch = {
                if (s.againstStockfish) {
                    gameOverDialog?.dismiss()
                    startStockfishMatch(s.engineSkill, !s.iAmWhite, s.baseTimeMs)
                } else {
                    conn?.send(GameProtocol.encode(NetMsg.Rematch))
                    gameOverDialog?.setRematchButtonState("Waiting for friend…", enabled = false)
                }
            },
            onAnalysis = { targetGame ->
                showReplay(targetGame, Screen.GAME)
            },
            onNewGame = {
                stopAllMatchState()
                showMenu()
            }
        )
    }

    // endregion

    // region In-game sheets & dialogs

    private fun openChatSheet() {
        val s = session ?: return
        if (s.againstStockfish) {
            Toast.makeText(this, "Chat is available in Friend matches", Toast.LENGTH_SHORT).show()
            return
        }
        val p = currentPalette()
        chatSheet?.dismiss()
        chatSheet = ChatSheet.show(
            activity = this,
            p = p,
            session = s,
            onSendMessage = { text ->
                conn?.send(GameProtocol.encode(NetMsg.Chat(text)))
                s.chatMessages.add(ChatMessage(fromMe = true, text = text, timestampMs = System.currentTimeMillis()))
            },
            onDismissed = {
                chatSheet = null
                gameScreen?.updateChatBadge()
            }
        )
        gameScreen?.updateChatBadge()
    }

    private fun openMovesSheet() {
        val s = session ?: return
        val p = currentPalette()
        MoveHistorySheet.show(this, p, s) { targetPly ->
            selectGamePly(targetPly)
        }
    }

    private fun openGameOptions() {
        val s = session ?: return
        val items = ArrayList<Pair<String, () -> Unit>>()
        if (!s.over) {
            if (!s.againstStockfish) {
                items.add((if (s.myDrawOfferPending) "Draw Offer Sent…" else "Offer Draw") to {
                    if (!s.myDrawOfferPending) {
                        s.myDrawOfferPending = true
                        conn?.send(GameProtocol.encode(NetMsg.Draw))
                        Toast.makeText(this, "Draw offer sent", Toast.LENGTH_SHORT).show()
                    }
                })
            }
            items.add("Resign" to { confirmResign() })
        } else {
            val saved = s.lastSavedGame ?: s.toSavedGame(s.game.result ?: "Game over")
            items.add("Game Analysis" to { showReplay(saved, Screen.GAME) })
            items.add("Export PGN" to {
                HistoryListScreen.showPgnDialog(this, currentPalette(), saved)
            })
        }
        items.add("Flip Board" to { gameScreen?.toggleFlip() })
        items.add("Return to Menu" to { confirmExitGame() })

        AlertDialog.Builder(this)
            .setTitle("Match Options")
            .setItems(items.map { it.first }.toTypedArray()) { _, idx ->
                items[idx].second()
            }
            .show()
    }

    private fun confirmResign() {
        val s = session ?: return
        if (s.over) return
        AlertDialog.Builder(this)
            .setTitle("Resign Game?")
            .setMessage("Are you sure you want to resign?")
            .setPositiveButton("Resign") { _, _ ->
                if (!s.againstStockfish) {
                    conn?.send(GameProtocol.encode(NetMsg.Resign))
                }
                val resultMsg = if (s.iAmWhite) "Resignation - Black wins" else "Resignation - White wins"
                finishGame(resultMsg, "You resigned")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmExitGame() {
        val s = session
        if (s == null || s.over) {
            stopAllMatchState()
            showMenu()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Leave Match?")
            .setMessage("Leaving will forfeit this ongoing match.")
            .setPositiveButton("Leave") { _, _ ->
                if (!s.againstStockfish) {
                    conn?.send(GameProtocol.encode(NetMsg.Resign))
                }
                stopAllMatchState()
                showMenu()
            }
            .setNegativeButton("Stay", null)
            .show()
    }

    private fun showPromotionDialog(onChoose: (Int) -> Unit) {
        val p = currentPalette()
        val amWhite = session?.iAmWhite ?: true
        val choices = listOf(
            QUEEN to "Queen",
            ROOK to "Rook",
            BISHOP to "Bishop",
            KNIGHT to "Knight"
        )
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(AppTheme.dp(this@MainActivity, 18), AppTheme.dp(this@MainActivity, 18), AppTheme.dp(this@MainActivity, 18), AppTheme.dp(this@MainActivity, 18))
            background = GradientDrawable().apply {
                setColor(p.surface)
                setStroke(AppTheme.dp(this@MainActivity, 1), p.border)
                cornerRadius = AppTheme.dp(this@MainActivity, 10).toFloat()
            }
            addView(TextView(this@MainActivity).apply {
                text = "Promote Pawn"
                textSize = 18f
                setTextColor(p.textPrimary)
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, AppTheme.dp(this@MainActivity, 14))
            })
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        lateinit var dialog: AlertDialog
        for ((index, pair) in choices.withIndex()) {
            val (pieceType, name) = pair
            val signed = if (amWhite) pieceType else -pieceType
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(AppTheme.dp(this@MainActivity, 6), AppTheme.dp(this@MainActivity, 10), AppTheme.dp(this@MainActivity, 6), AppTheme.dp(this@MainActivity, 8))
                background = GradientDrawable().apply {
                    setColor(p.surfaceAlt)
                    setStroke(AppTheme.dp(this@MainActivity, 1), p.border)
                    cornerRadius = AppTheme.dp(this@MainActivity, 8).toFloat()
                }
                val icon = ImageView(this@MainActivity).apply {
                    ChessPieces.drawableRes(signed)?.let { setImageResource(it) }
                }
                addView(icon, LinearLayout.LayoutParams(AppTheme.dp(this@MainActivity, 44), AppTheme.dp(this@MainActivity, 44)))
                addView(TextView(this@MainActivity).apply {
                    text = name
                    textSize = 12f
                    setTextColor(p.textSecondary)
                    gravity = Gravity.CENTER
                    setPadding(0, AppTheme.dp(this@MainActivity, 4), 0, 0)
                })
                setOnClickListener {
                    dialog.dismiss()
                    onChoose(pieceType)
                }
            }
            row.addView(cell, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                if (index < choices.lastIndex) rightMargin = AppTheme.dp(this@MainActivity, 6)
            })
        }
        container.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        dialog = AlertDialog.Builder(this)
            .setView(container)
            .setCancelable(false)
            .create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
    }

    // endregion

    // region Helpers & cleanup

    private fun titleForResult(result: String, iAmWhite: Boolean): String = when {
        "White wins" in result -> if (iAmWhite) "You win!" else "White wins"
        "Black wins" in result -> if (!iAmWhite) "You win!" else "Black wins"
        else -> "Draw"
    }

    private fun stopNet() {
        hostLobby = null
        server?.stop()
        server = null
        conn?.close()
        conn = null
        NetworkDiscovery.clearNetworkBinding(this)
    }

    private fun stopStockfish() {
        stockfishGen++
        stockfish?.close()
        stockfish = null
    }

    private fun stopAllMatchState() {
        mainHandler.removeCallbacks(tick)
        chatSheet?.dismiss()
        chatSheet = null
        gameOverDialog?.dismiss()
        gameOverDialog = null
        replayScreen?.close()
        replayScreen = null
        stopNet()
        stopStockfish()
        session = null
        gameScreen = null
    }

    // endregion
}
