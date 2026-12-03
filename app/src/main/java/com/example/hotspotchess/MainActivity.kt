package com.example.hotspotchess

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.text.method.DigitsKeyListener
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.google.zxing.BarcodeFormat
import com.google.zxing.client.android.Intents
import com.google.zxing.integration.android.IntentIntegrator
import com.google.zxing.qrcode.QRCodeWriter
import com.journeyapps.barcodescanner.CaptureActivity
import java.io.File
import java.net.Inet4Address
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

/** Single-activity app with an in-code UI and no XML layouts. */
class MainActivity : Activity() {

    private enum class Screen { MENU, LOBBY, GAME, HISTORY_LIST, HISTORY_REPLAY }

    private var server: Server? = null
    private var conn: Conn? = null
    private var game = Game()
    private var iAmWhite = true
    private var over = false
    private var inGame = false
    private var screen = Screen.MENU
    private var againstStockfish = false
    private var engineWhite = false
    private var engineSkill = 10
    private var engineSearchId = 0
    private var stockfish: StockfishClient? = null
    private var engineReady = false
    private var analysisClient: StockfishClient? = null
    private var analysisReady = false
    private var fullReviewRunning = false
    private var analysisGen = 0
    private var gameBaseTimeMs = 5 * 60 * 1000L
    private var gameSaved = false
    private var lastSavedGame: SavedGame? = null
    private var replayEntry: SavedGame? = null

    private var board: BoardView? = null
    private var status: TextView? = null
    private var topClockView: TextView? = null
    private var bottomClockView: TextView? = null
    private var historyScroll: ScrollView? = null
    private var drawBtn: Button? = null
    private var resignBtn: Button? = null
    private var postGameAnalyzeBtn: Button? = null
    private var menuBtn: Button? = null
    private var movesView: TextView? = null
    private var evalBarView: EvalBarView? = null
    private var evalGraphView: EvalGraphView? = null
    private var evalInfoView: TextView? = null
    private var evalSummaryView: TextView? = null
    private var analyzeBtn: Button? = null
    private val plyEvals = ArrayList<AnalysisResult?>()
    private val moveHistory = ArrayList<String>()
    private val positionHistory = ArrayList<Pos>()
    private val moveSnapshots = ArrayList<Move?>()
    private var viewedPly = 0
    private var startBtn: Button? = null
    private var previousBtn: Button? = null
    private var nextBtn: Button? = null
    private var currentBtn: Button? = null
    private var clockWhiteMs = 5 * 60 * 1000L
    private var clockBlackMs = 5 * 60 * 1000L
    private var clockAnchor = 0L
    private var myDrawOfferPending = false
    private var opponentDrawOfferPending = false
    private val pendingPremoves = ArrayList<Move>()
    private val clockHandler = Handler(Looper.getMainLooper())
    private val clockTick = object : Runnable {
        override fun run() {
            if (!inGame || over) return
            updateClock()
            if (!over) clockHandler.postDelayed(this, 200)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showMenu()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyThemeColors()
        when (screen) {
            Screen.MENU -> showMenu()
            Screen.HISTORY_LIST -> showSavedGames()
            else -> Unit
        }
    }

    override fun onDestroy() {
        clockHandler.removeCallbacks(clockTick)
        inGame = false
        stopAnalysis()
        server?.stop()
        conn?.close()
        stockfish?.close()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when (screen) {
            Screen.MENU -> super.onBackPressed()
            Screen.HISTORY_REPLAY -> showSavedGames()
            Screen.LOBBY, Screen.GAME, Screen.HISTORY_LIST -> showMenu()
        }
    }

    // ------------------------------------------------------------ helpers

    private fun formatTimestamp(ts: Long): String {
        if (ts <= 0L) return ""
        return SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(ts))
    }

    private fun stockfishLevelName(): String = when (engineSkill) {
        3 -> "Easy"
        8 -> "Medium"
        14 -> "Hard"
        20 -> "Full"
        else -> "Lv $engineSkill"
    }

    private fun historyCard(entry: SavedGame): LinearLayout {
        val dark = isDarkMode()
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                setColor(if (dark) 0xFF1F1F1F.toInt() else 0xFFFFFFFF.toInt())
                setStroke(dp(1), if (dark) 0xFF333333.toInt() else 0xFFDDDDDD.toInt())
                cornerRadius = dp(8).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
            val colorText = if (entry.youWhite) "White" else "Black"
            val title = TextView(this@MainActivity).apply {
                text = "You ($colorText) vs ${entry.opponent}"
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
            }
            val dateText = formatTimestamp(entry.timestamp)
            val metaParts = listOfNotNull(
                entry.result,
                "${entry.sanMoves.size} moves",
                dateText.takeIf { it.isNotEmpty() }
            )
            val subtitle = TextView(this@MainActivity).apply {
                text = metaParts.joinToString(" • ")
                textSize = 13f
                setTextColor(if (dark) 0xFFB0B0B0.toInt() else 0xFF666666.toInt())
                setPadding(0, dp(4), 0, 0)
            }
            addView(title)
            addView(subtitle)
            setOnClickListener { replaySavedGame(entry) }
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun isDarkMode(): Boolean =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    private fun applyThemeColors() {
        val dark = isDarkMode()
        window.decorView.setBackgroundColor(if (dark) 0xFF121212.toInt() else 0xFFF8F8F8.toInt())
        historyScroll?.setBackgroundColor(if (dark) 0xFF1E1E1E.toInt() else 0xFFEFEFEF.toInt())
        evalInfoView?.setBackgroundColor(if (dark) 0xFF1E1E1E.toInt() else 0xFFEFEFEF.toInt())
        if (inGame) updateClockDisplay()
    }

    private fun clockPill() = TextView(this).apply {
        textSize = 18f
        typeface = Typeface.MONOSPACE
        setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(6), dp(12), dp(6))
        minWidth = dp(84)
    }

    private fun playerBar(name: String, clock: TextView) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(4), dp(6), dp(4), dp(6))
        val nameView = TextView(this@MainActivity).apply {
            text = name
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
        }
        addView(nameView, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        addView(clock, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
    }

    private fun label(t: String, size: Float = 16f) = TextView(this).apply {
        text = t
        textSize = size
        gravity = Gravity.CENTER
        setPadding(0, dp(8), 0, dp(8))
    }

    private fun button(t: String, onClick: () -> Unit) = Button(this).apply {
        text = t
        setOnClickListener { onClick() }
    }

    private fun page(vararg views: View) {
        val l = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        views.forEach {
            l.addView(it, it.layoutParams ?: LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(l, MATCH_PARENT, WRAP_CONTENT)
        })
    }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    @Suppress("DEPRECATION")
    private fun defaultHostIp(): String {
        try {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val g = wm.dhcpInfo.gateway
            if (g != 0) {
                return "${g and 255}.${g shr 8 and 255}.${g shr 16 and 255}.${g shr 24 and 255}"
            }
        } catch (_: Exception) {
        }
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val networks = listOfNotNull(
                cm.allNetworks.firstOrNull {
                    cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
                },
                cm.activeNetwork
            ).distinct()
            for (net in networks) {
                val lp = cm.getLinkProperties(net) ?: continue
                val routeGw = lp.routes.firstOrNull {
                    it.isDefaultRoute && it.gateway is Inet4Address && !it.gateway!!.isAnyLocalAddress
                }?.gateway?.hostAddress
                if (!routeGw.isNullOrEmpty()) return routeGw
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val dhcp = lp.dhcpServerAddress
                    if (dhcp is Inet4Address && !dhcp.isAnyLocalAddress) {
                        return dhcp.hostAddress ?: ""
                    }
                }
                val dns = lp.dnsServers.firstOrNull { it is Inet4Address && !it.isAnyLocalAddress }?.hostAddress
                if (!dns.isNullOrEmpty()) return dns
                val localV4 = lp.linkAddresses
                    .mapNotNull { it.address as? Inet4Address }
                    .firstOrNull { !it.isLoopbackAddress }
                    ?.hostAddress
                if (!localV4.isNullOrEmpty()) return localV4.substringBeforeLast('.') + ".1"
            }
        } catch (_: Exception) {
        }
        val local = localIps().firstOrNull { it.matches(Regex("\\d{1,3}(?:\\.\\d{1,3}){3}")) }
        return if (local != null) local.substringBeforeLast('.') + ".1" else ""
    }

    /** Wi-Fi without Internet: make sure our sockets use Wi-Fi, not mobile data. */
    private fun bindToWifi() {
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.allNetworks.firstOrNull {
                cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            }?.let { cm.bindProcessToNetwork(it) }
        } catch (_: Exception) {
        }
    }

    // ------------------------------------------------------------ menu / lobby

    private fun cleanupActiveSession() {
        clockHandler.removeCallbacks(clockTick)
        engineSearchId++
        stockfish?.close()
        stockfish = null
        engineReady = false
        againstStockfish = false
        server?.stop(); server = null
        val old = conn; conn = null; old?.close()
        inGame = false
        joinToken = null
        stopAnalysis()
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.bindProcessToNetwork(null)
        } catch (_: Exception) { }
    }

    private fun showMenu() {
        cleanupActiveSession()
        moveHistory.clear()
        positionHistory.clear()
        moveSnapshots.clear()
        pendingPremoves.clear()
        plyEvals.clear()
        replayEntry = null
        topClockView = null
        bottomClockView = null
        historyScroll = null
        movesView = null
        postGameAnalyzeBtn = null
        evalBarView = null
        evalGraphView = null
        evalInfoView = null
        evalSummaryView = null
        analyzeBtn = null
        startBtn = null
        previousBtn = null
        nextBtn = null
        currentBtn = null
        screen = Screen.MENU
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        applyThemeColors()

        val savedCount = GameHistoryStore.load(this).size
        val historyText = if (savedCount > 0) "Game history ($savedCount)" else "Game history"

        val ip = EditText(this).apply {
            setText(defaultHostIp())
            hint = "Host address, e.g. 192.168.43.1"
            isSingleLine = true
            keyListener = DigitsKeyListener.getInstance("0123456789.")
            setRawInputType(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
            gravity = Gravity.CENTER
        }
        page(
            label("♞ Passed Pawn", 28f),
            label("Play with a friend on the same Wi-Fi or hotspot. No Internet needed."),
            button("Play Stockfish") { chooseStockfishGame() },
            button("Host a game") { chooseTimeControl() },
            label("— or —"),
            label("Connect to the host's hotspot first, then:"),
            ip,
            button("Join game") { showJoining(ip.text.toString().trim()) },
            button("Scan host QR code") { scanHostQr() },
            button(historyText) { showSavedGames() }
        )
    }

    private fun showSavedGames() {
        stopAnalysis()
        screen = Screen.HISTORY_LIST
        replayEntry = null
        evalBarView = null
        evalGraphView = null
        evalInfoView = null
        evalSummaryView = null
        analyzeBtn = null
        applyThemeColors()
        val games = GameHistoryStore.load(this)
        val views = ArrayList<View>()
        views.add(label("Game history", 24f))
        if (games.isEmpty()) {
            views.add(label("No completed games yet."))
        } else {
            for (g in games) views.add(historyCard(g))
            views.add(button("Clear history") {
                AlertDialog.Builder(this)
                    .setTitle("Clear game history?")
                    .setMessage("Delete all ${games.size} saved games?")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Clear") { _, _ ->
                        GameHistoryStore.clear(this)
                        showSavedGames()
                    }
                    .show()
            })
        }
        views.add(button("Back to menu") { showMenu() })
        page(*views.toTypedArray())
    }

    private fun replaySavedGame(entry: SavedGame) {
        cleanupActiveSession()
        screen = Screen.HISTORY_REPLAY
        replayEntry = entry
        inGame = false
        over = true
        againstStockfish = false
        iAmWhite = entry.youWhite
        game = Game()
        moveHistory.clear()
        positionHistory.clear()
        moveSnapshots.clear()
        pendingPremoves.clear()
        plyEvals.clear()
        positionHistory.add(game.pos)
        moveSnapshots.add(null)
        for ((idx, uci) in entry.uciMoves.withIndex()) {
            if (game.playText(uci)) {
                moveHistory.add(game.lastSan ?: entry.sanMoves.getOrNull(idx) ?: uci)
                positionHistory.add(game.pos)
                moveSnapshots.add(game.last)
            }
        }
        val cached = entry.analysis
        for (ply in positionHistory.indices) {
            val savedEval = cached?.getOrNull(ply)?.toAnalysisResult()
            plyEvals.add(savedEval ?: terminalEval(positionHistory[ply]))
        }
        viewedPly = positionHistory.lastIndex

        val st = label("", 18f)
        val meta = label(
            "You (${if (entry.youWhite) "White" else "Black"}) vs ${entry.opponent}" +
                    formatTimestamp(entry.timestamp).let { if (it.isEmpty()) "" else " • $it" },
            13f
        )
        val evalBar = EvalBarView(this).apply {
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            }
        }
        val evalInfo = TextView(this).apply {
            textSize = 13f
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                topMargin = dp(6)
                bottomMargin = dp(4)
            }
        }
        val evalSummary = TextView(this).apply {
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(4), dp(4), dp(4))
            visibility = View.GONE
        }
        val evalGraph = EvalGraphView(this).apply {
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                topMargin = dp(6)
                bottomMargin = dp(6)
            }
            onSelectPly = { ply -> showHistoryPosition(ply) }
        }
        val moves = label("Moves will appear here", 14f).apply {
            gravity = Gravity.TOP or Gravity.START
            typeface = Typeface.MONOSPACE
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        val history = ScrollView(this).apply {
            isFillViewport = true
            addView(moves, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        history.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(110))
        val first = button("|<") { showHistoryPosition(0) }
        val previous = button("◀") { showHistoryPosition(viewedPly - 1) }
        val next = button("▶") { showHistoryPosition(viewedPly + 1) }
        val last = button(">|") { showHistoryPosition(positionHistory.lastIndex) }
        val navRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(first, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(previous, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(next, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(last, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        startBtn = first; previousBtn = previous; nextBtn = next; currentBtn = last
        topClockView = null; bottomClockView = null

        val bv = BoardView(this).apply {
            game = this@MainActivity.game
            flipped = !entry.youWhite
            myWhite = entry.youWhite
            canMove = false
            premoveEnabled = false
        }
        val analyzeAllBtn = button(if (plyEvals.none { it == null }) "Re-analyze game" else "Analyze game") {
            if (fullReviewRunning) {
                fullReviewRunning = false
                analysisGen++
                analysisClient?.cancelSearch()
                updateAnalyzeButtonText()
                refreshCurrentPlyAnalysis()
            } else {
                startFullGameAnalysis(forceRerun = plyEvals.none { it == null })
            }
        }
        val del = button("Delete") {
            AlertDialog.Builder(this)
                .setTitle("Delete game?")
                .setMessage("Remove this game from history?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete") { _, _ ->
                    stopAnalysis()
                    GameHistoryStore.delete(this, entry.id)
                    showSavedGames()
                }
                .show()
        }
        val back = button("Back") { showSavedGames() }
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(del, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(back, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        board = bv; status = st; historyScroll = history; movesView = moves
        evalBarView = evalBar; evalGraphView = evalGraph; evalInfoView = evalInfo
        evalSummaryView = evalSummary; analyzeBtn = analyzeAllBtn; postGameAnalyzeBtn = null
        applyThemeColors()

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(12), dp(8), dp(8))
            addView(st, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(meta, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(evalBar)
            addView(bv, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(navRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(evalGraph)
            addView(evalInfo)
            addView(evalSummary, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(analyzeAllBtn, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(history)
            addView(actionRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(content, MATCH_PARENT, WRAP_CONTENT)
        })
        refreshMoveHistory()
        refreshAnalysisGraph()
        updateStatus()
        refreshCurrentPlyAnalysis()
    }

    private fun chooseStockfishGame() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            toast("Stockfish requires Android 10 or newer")
            return
        }
        if (!stockfishBinaryPresent()) {
            toast("Stockfish is unavailable for this device ABI")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Choose your color")
            .setItems(arrayOf("Play White", "Play Black")) { _, colorChoice ->
                engineWhite = colorChoice == 1
                AlertDialog.Builder(this)
                    .setTitle("Stockfish strength")
                    .setItems(arrayOf("Easy", "Medium", "Hard", "Full strength")) { _, skillChoice ->
                        engineSkill = intArrayOf(3, 8, 14, 20)[skillChoice]
                        val minutes = intArrayOf(1, 3, 5, 10, 15)
                        AlertDialog.Builder(this)
                            .setTitle("Choose time per player")
                            .setItems(arrayOf("1 minute", "3 minutes", "5 minutes", "10 minutes", "15 minutes")) { _, timeChoice ->
                                startStockfishGame(minutes[timeChoice] * 60 * 1000L)
                            }
                            .show()
                    }
                    .show()
            }
            .show()
    }

    private fun startStockfishGame(baseTimeMs: Long) {
        againstStockfish = true
        iAmWhite = !engineWhite
        engineReady = false
        val client = StockfishClient(this)
        stockfish = client
        startGame(baseTimeMs)
        client.connect(
            onReady = {
                runOnUiThread {
                    if (stockfish !== client || !inGame || over) return@runOnUiThread
                    engineReady = true
                    if (game.pos.white == engineWhite) requestStockfishMove()
                }
            },
            onError = { error ->
                runOnUiThread {
                    if (stockfish === client && inGame && !over) {
                        toast(error)
                        end("Stockfish Engine unavailable")
                    }
                }
            },
            onDisconnected = {
                runOnUiThread {
                    if (stockfish === client && inGame && !over) end("Stockfish Engine disconnected")
                }
            }
        )
    }

    private fun chooseTimeControl() {
        val minutes = intArrayOf(1, 3, 5, 10, 15)
        AlertDialog.Builder(this)
            .setTitle("Choose time per player")
            .setItems(arrayOf("1 minute", "3 minutes", "5 minutes", "10 minutes", "15 minutes")) { _, which ->
                showHosting(minutes[which] * 60 * 1000L)
            }
            .show()
    }

    private fun showHosting(baseTimeMs: Long) {
        againstStockfish = false
        screen = Screen.LOBBY
        val ips = localIps()
        val joinIp = ips.firstOrNull { it.matches(Regex("\\d{1,3}(?:\\.\\d{1,3}){3}")) }
        val addr = if (ips.isEmpty()) "No address found.\nTurn on your hotspot, then tap Back and Host again."
        else ips.joinToString("\n")
        val qr = joinIp?.let { makeJoinQr(it) }
        page(
            label("Waiting for your friend…", 22f),
            label("Turn on your hotspot. Your friend joins it, then scans this code:"),
            qr ?: label("QR unavailable. Enter this address manually:"),
            label(addr, 28f),
            button("Cancel") { showMenu() }
        )
        val srv = Server()
        server = srv
        srv.start(
            onConn = { c ->
                runOnUiThread {
                    if (server !== srv) { c.close(); return@runOnUiThread }
                    attach(c)
                    val hostWhite = Random.nextBoolean()
                    iAmWhite = hostWhite
                    c.send("START ${if (hostWhite) "b" else "w"} $baseTimeMs")
                    startGame(baseTimeMs)
                }
            },
            onError = { msg -> runOnUiThread { if (server === srv) { toast(msg); showMenu() } } }
        )
    }

    private fun makeJoinQr(ip: String): ImageView = ImageView(this).apply {
        val matrix = QRCodeWriter().encode("HOTSPOT_CHESS:$ip:$PORT", BarcodeFormat.QR_CODE, 640, 640)
        val bitmap = Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888)
        for (y in 0 until 640) for (x in 0 until 640) {
            bitmap.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
        }
        setImageBitmap(bitmap)
        setBackgroundColor(Color.WHITE)
        setPadding(dp(8), dp(8), dp(8), dp(8))
        adjustViewBounds = true
        layoutParams = LinearLayout.LayoutParams(dp(240), dp(240)).apply { gravity = Gravity.CENTER }
        contentDescription = "QR code to join $ip"
    }

    private fun scanHostQr() {
        try {
            IntentIntegrator(this)
                .setCaptureActivity(CaptureActivity::class.java)
                .setDesiredBarcodeFormats(IntentIntegrator.QR_CODE)
                .setPrompt("Scan the host's Passed Pawn QR code")
                .setOrientationLocked(false)
                .setBeepEnabled(false)
                .setBarcodeImageEnabled(false)
                .addExtra(
                    Intents.Scan.MISSING_CAMERA_PERMISSION_DIALOG_MESSAGE,
                    "Camera permission is required to scan the host QR code."
                )
                .initiateScan()
        } catch (_: Exception) {
            toast("Could not start the QR scanner")
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val result = IntentIntegrator.parseActivityResult(requestCode, resultCode, data)
        if (result != null) {
            val raw = result.contents ?: return
            val match = Regex("^HOTSPOT_CHESS:(\\d{1,3}(?:\\.\\d{1,3}){3}):(\\d+)$").matchEntire(raw)
            if (match == null || match.groupValues[2].toIntOrNull() != PORT) {
                toast("That QR code is not a Passed Pawn connection")
                return
            }
            showJoining(match.groupValues[1])
            return
        }
        super.onActivityResult(requestCode, resultCode, data)
    }

    private fun showJoining(ip: String) {
        if (ip.isEmpty()) { toast("Enter the host's address"); return }
        screen = Screen.LOBBY
        againstStockfish = false
        page(label("Connecting to $ip…", 22f), button("Cancel") { showMenu() })
        bindToWifi()
        val token = Any()
        joinToken = token
        connectTo(
            ip,
            onOk = { c ->
                runOnUiThread {
                    if (joinToken !== token) { c.close(); return@runOnUiThread }
                    attach(c)
                    page(label("Connected. Waiting for host…", 22f), button("Cancel") { showMenu() })
                }
            },
            onError = { msg ->
                runOnUiThread {
                    if (joinToken === token) {
                        toast("Could not connect. Are you on the host's hotspot?\n$msg")
                        showMenu()
                    }
                }
            }
        )
    }

    private var joinToken: Any? = null

    private fun attach(c: Conn) {
        conn = c
        c.listen(
            onLine = { line -> runOnUiThread { if (conn === c) handle(line) } },
            onClose = {
                runOnUiThread {
                    if (conn === c) {
                        if (inGame && !over) end("Opponent disconnected")
                        else if (!inGame) { toast("Disconnected"); showMenu() }
                    }
                }
            }
        )
    }

    // ------------------------------------------------------------ game

    private fun handle(line: String) {
        val p = line.trim().split(" ")
        when (p[0]) {
            "START" -> {
                iAmWhite = p.getOrNull(1) == "w"
                startGame(p.getOrNull(2)?.toLongOrNull() ?: 5 * 60 * 1000L)
            }
            "MOVE" -> if (inGame && !over && p.size >= 2 && game.playText(p[1])) {
                if (myDrawOfferPending) {
                    myDrawOfferPending = false
                    drawBtn?.isEnabled = true
                    toast("Draw offer declined")
                }
                if (p.size >= 4) {
                    clockWhiteMs = p[2].toLongOrNull() ?: clockWhiteMs
                    clockBlackMs = p[3].toLongOrNull() ?: clockBlackMs
                }
                clockAnchor = SystemClock.elapsedRealtime()
                recordPosition(game.last!!)
                afterMove()
                if (!over) playPendingPremove()
            }
            "FLAG" -> if (inGame && !over) {
                val flaggedWhite = p.getOrNull(1) == "w"
                end("Time out - ${if (flaggedWhite) "Black" else "White"} wins")
            }
            "RESIGN" -> if (inGame && !over) end("Opponent resigned - you win!")
            "DRAW" -> if (inGame && !over) {
                opponentDrawOfferPending = true
                drawBtn?.text = "Accept draw"
                status?.text = "Opponent offers a draw — move to decline"
            }
            "DECLINE" -> if (inGame && !over && myDrawOfferPending) {
                myDrawOfferPending = false
                drawBtn?.isEnabled = true
                drawBtn?.text = "Offer draw"
                toast("Draw offer declined")
            }
            "ACCEPT" -> if (inGame && !over) end("Draw agreed")
        }
    }

    private fun startGame(baseTimeMs: Long = 5 * 60 * 1000L) {
        stopAnalysis()
        game = Game()
        moveHistory.clear()
        positionHistory.clear()
        moveSnapshots.clear()
        positionHistory.add(game.pos)
        moveSnapshots.add(null)
        viewedPly = 0
        over = false
        inGame = true
        myDrawOfferPending = false
        opponentDrawOfferPending = false
        pendingPremoves.clear()
        clockWhiteMs = baseTimeMs
        clockBlackMs = baseTimeMs
        clockAnchor = SystemClock.elapsedRealtime()
        screen = Screen.GAME
        replayEntry = null
        gameBaseTimeMs = baseTimeMs
        gameSaved = false
        lastSavedGame = null
        plyEvals.clear()
        evalBarView = null
        evalGraphView = null
        evalInfoView = null
        evalSummaryView = null
        analyzeBtn = null
        startBtn = null
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val st = label("", 18f)
        val topClock = clockPill()
        val bottomClock = clockPill()
        val opponentName = if (againstStockfish) "Stockfish" else "Opponent"
        val topBar = playerBar("$opponentName (${if (iAmWhite) "Black" else "White"})", topClock)
        val bottomBar = playerBar("You (${if (iAmWhite) "White" else "Black"})", bottomClock)
        val moves = label("Moves will appear here", 14f).apply {
            gravity = Gravity.TOP or Gravity.START
            typeface = Typeface.MONOSPACE
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        val history = ScrollView(this).apply {
            isFillViewport = true
            addView(moves, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        history.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(100))
        val previous = button("◀ Previous") { showHistoryPosition(viewedPly - 1) }
        val next = button("Next ▶") { showHistoryPosition(viewedPly + 1) }
        val current = button("Current position") { showHistoryPosition(positionHistory.lastIndex) }
        val historyControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(previous, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(next, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        previousBtn = previous; nextBtn = next; currentBtn = current
        val bv = BoardView(this).apply {
            game = this@MainActivity.game
            flipped = !iAmWhite
            myWhite = iAmWhite
            premoveEnabled = true
            onMove = { from, to -> onUserMove(from, to) }
            onPremove = { from, to, promo ->
                pendingPremoves.add(Move(from, to, promo))
                setPremoves(pendingPremoves)
                updateStatus()
            }
            onClearPremoves = {
                pendingPremoves.clear()
                clearPremoves()
                updateStatus()
            }
        }
        val draw = button("Offer draw") {
            if (conn != null && !over && opponentDrawOfferPending) {
                opponentDrawOfferPending = false
                conn?.send("ACCEPT")
                end("Draw agreed")
            } else if (conn != null && !over) {
                conn?.send("DRAW")
                myDrawOfferPending = true
                drawBtn?.isEnabled = false
                status?.text = "Draw offered — waiting for reply"
            }
        }
        val resign = button("Resign") {
            AlertDialog.Builder(this)
                .setTitle("Resign game?")
                .setMessage("Are you sure you want to resign?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Resign") { _, _ ->
                    if (!over) {
                        conn?.send("RESIGN")
                        end("You resigned")
                    }
                }
                .show()
        }
        val analyzeAfter = button("Analyze game") { lastSavedGame?.let { replaySavedGame(it) } }
            .apply { visibility = View.GONE }
        val menu = button("Back to menu") { showMenu() }.apply { visibility = View.GONE }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(draw, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(resign, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        val endRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(analyzeAfter, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(menu, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        if (againstStockfish) draw.visibility = View.GONE
        board = bv; status = st; topClockView = topClock; bottomClockView = bottomClock
        historyScroll = history; drawBtn = draw; resignBtn = resign
        postGameAnalyzeBtn = analyzeAfter; menuBtn = menu; movesView = moves
        applyThemeColors()

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(12), dp(8), dp(8))
            addView(st, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(topBar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(bv, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(bottomBar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(historyControls, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(current, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(history)
            addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(endRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(content, MATCH_PARENT, WRAP_CONTENT)
        })
        clockHandler.removeCallbacks(clockTick)
        clockHandler.post(clockTick)
        updateStatus()
        if (againstStockfish && engineReady && game.pos.white == engineWhite) requestStockfishMove()
    }

    private fun myTurn() = !over && game.pos.white == iAmWhite

    private fun updateStatus() {
        updateDisplayedPosition()
        val replay = replayEntry
        if (screen == Screen.HISTORY_REPLAY && replay != null) {
            status?.text = if (viewedPly < positionHistory.lastIndex) {
                "${replay.result} — move $viewedPly/${positionHistory.lastIndex}"
            } else {
                replay.result
            }
        } else if (viewedPly < positionHistory.lastIndex) {
            val sideToMove = if (positionHistory[viewedPly].white) "White" else "Black"
            status?.text = "Reviewing position $viewedPly of ${positionHistory.lastIndex} — $sideToMove to move"
        } else if (againstStockfish && !over && game.pos.white == engineWhite) {
            status?.text = "Stockfish to move"
        } else if (!myTurn() && !over && pendingPremoves.isNotEmpty()) {
            val count = pendingPremoves.size
            status?.text = "$count premove${if (count > 1) "s" else ""} queued — tap empty square to cancel"
        } else {
            status?.text = (if (myTurn()) "Your turn" else "Opponent's turn") +
                    (if (game.pos.inCheck()) " - check!" else "") +
                    (if (opponentDrawOfferPending) " - draw offered (move to decline)" else "")
        }
    }

    private fun onUserMove(from: Int, to: Int) {
        if (!myTurn()) return
        if (game.needsPromotion(from, to)) {
            val pieces = intArrayOf(QUEEN, ROOK, BISHOP, KNIGHT)
            AlertDialog.Builder(this)
                .setTitle("Promote to")
                .setItems(arrayOf("Queen", "Rook", "Bishop", "Knight")) { _, i -> doMove(from, to, pieces[i]) }
                .setCancelable(false)
                .show()
        } else {
            doMove(from, to, 0)
        }
    }

    private fun doMove(from: Int, to: Int, promo: Int, clearPremoves: Boolean = true) {
        val m = game.find(from, to, promo) ?: return
        updateClock()
        if (over) return
        game.play(m)
        if (clearPremoves) {
            pendingPremoves.clear()
            board?.clearPremoves()
        } else {
            board?.setPremoves(pendingPremoves)
        }
        if (opponentDrawOfferPending) {
            opponentDrawOfferPending = false
            conn?.send("DECLINE")
            drawBtn?.isEnabled = true
            drawBtn?.text = "Offer draw"
            toast("Draw offer declined")
        }
        recordPosition(m)
        clockAnchor = SystemClock.elapsedRealtime()
        conn?.send("MOVE ${m.uci()} $clockWhiteMs $clockBlackMs")
        afterMove()
        if (againstStockfish && !over) {
            if (engineReady && game.pos.white == engineWhite) requestStockfishMove()
            else if (pendingPremoves.isNotEmpty()) playPendingPremove()
        }
    }

    private fun requestStockfishMove() {
        if (!againstStockfish || over || game.pos.white != engineWhite) return
        val engine = stockfish ?: return
        val requestId = ++engineSearchId
        val positionKey = game.pos.key()
        val fullMoveNumber = positionHistory.lastIndex / 2 + 1
        val fen = StockfishClient.fen(game.pos, fullMoveNumber)
        val remaining = if (engineWhite) clockWhiteMs else clockBlackMs
        val moveTime = (remaining / 30).coerceIn(400L, 3_000L)
        status?.text = "Stockfish is thinking…"
        engine.bestMove(fen, engineSkill, moveTime) { result ->
            runOnUiThread {
                if (requestId != engineSearchId || !inGame || over || !againstStockfish || game.pos.key() != positionKey) return@runOnUiThread
                result.fold(
                    onSuccess = { uci ->
                        if (uci.length !in 4..5) {
                            end("Stockfish returned an invalid move")
                        } else {
                            val promo = if (uci.length == 5) when (uci[4].lowercaseChar()) {
                                'n' -> KNIGHT; 'b' -> BISHOP; 'r' -> ROOK; 'q' -> QUEEN; else -> 0
                            } else 0
                            val move = game.find(sqIndex(uci, 0), sqIndex(uci, 2), promo)
                            if (move == null) end("Stockfish returned an illegal move") else doMove(move.from, move.to, move.promo)
                        }
                    },
                    onFailure = { error ->
                        toast("Stockfish could not start: ${error.message ?: "engine error"}")
                        end("Stockfish unavailable")
                    }
                )
            }
        }
    }

    private fun playPendingPremove() {
        if (pendingPremoves.isEmpty()) return
        val premove = pendingPremoves.removeAt(0)
        val legal = game.find(premove.from, premove.to, premove.promo)
        if (legal == null) {
            pendingPremoves.clear()
            board?.clearPremoves()
            updateStatus()
            toast("Premove canceled")
            return
        }
        doMove(legal.from, legal.to, legal.promo, clearPremoves = false)
    }

    private fun recordPosition(move: Move) {
        moveHistory.add(game.lastSan ?: move.uci())
        positionHistory.add(game.pos)
        moveSnapshots.add(move)
        viewedPly = positionHistory.lastIndex
        refreshMoveHistory()
        updateDisplayedPosition()
        board?.animateMove(move)
    }

    private fun showHistoryPosition(ply: Int) {
        if (positionHistory.isEmpty()) return
        board?.cancelAnimation()
        viewedPly = ply.coerceIn(0, positionHistory.lastIndex)
        updateDisplayedPosition()
        updateStatus()
        if (screen == Screen.HISTORY_REPLAY) refreshCurrentPlyAnalysis()
    }

    private fun updateDisplayedPosition() {
        val historical = viewedPly < positionHistory.lastIndex
        board?.apply {
            displayPosition = if (historical) positionHistory.getOrNull(viewedPly) else null
            displayLastMove = if (historical) moveSnapshots.getOrNull(viewedPly) else null
            canMove = !historical && myTurn()
            premoveEnabled = !againstStockfish && !historical && !myTurn() && !over
            refresh()
        }
        startBtn?.isEnabled = viewedPly > 0
        previousBtn?.isEnabled = viewedPly > 0
        nextBtn?.isEnabled = historical
        currentBtn?.isEnabled = historical
    }

    private fun refreshMoveHistory() {
        val view = movesView ?: return
        if (moveHistory.isEmpty()) {
            view.text = "Moves will appear here"
            return
        }
        val showBadges = screen == Screen.HISTORY_REPLAY
        val rows = moveHistory.chunked(2).mapIndexed { index, pair ->
            val wPly = index * 2 + 1
            val wBadge = if (showBadges) moveQualityAt(wPly)?.badge.orEmpty() else ""
            val w = pair[0] + wBadge
            if (pair.size > 1) {
                val bPly = index * 2 + 2
                val bBadge = if (showBadges) moveQualityAt(bPly)?.badge.orEmpty() else ""
                val b = pair[1] + bBadge
                "%2d. %-9s %s".format(index + 1, w, b)
            } else {
                "%2d. %s".format(index + 1, w)
            }
        }
        view.text = rows.joinToString("\n")
        if (screen == Screen.GAME) {
            (view.parent as? ScrollView)?.post { (view.parent as? ScrollView)?.fullScroll(View.FOCUS_DOWN) }
        }
    }

    // ------------------------------------------------------------ offline analysis

    private fun stockfishBinaryPresent(): Boolean =
        File(applicationInfo.nativeLibraryDir, "libstockfish.so").isFile

    private fun isStockfishAvailable(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && stockfishBinaryPresent()

    private fun stopAnalysis() {
        analysisGen++
        fullReviewRunning = false
        analysisReady = false
        analysisClient?.close()
        analysisClient = null
    }

    private fun terminalEval(pos: Pos): AnalysisResult? {
        if (pos.legal().isNotEmpty()) return null
        val winnerWhite = if (pos.inCheck()) !pos.white else null
        return AnalysisResult(
            depth = 0,
            whiteCp = if (winnerWhite == null) 0 else null,
            whiteMate = null,
            terminalWinnerWhite = winnerWhite,
            bestMoveUci = "",
            pvUci = emptyList()
        )
    }

    private fun moveQualityAt(ply: Int): MoveQuality? {
        if (ply <= 0 || ply >= positionHistory.size) return null
        val prev = plyEvals.getOrNull(ply - 1) ?: return null
        val curr = plyEvals.getOrNull(ply) ?: return null
        val playedUci = replayEntry?.uciMoves?.getOrNull(ply - 1)
        if (playedUci != null && playedUci == prev.bestMoveUci) return MoveQuality.BEST
        val beforeP = StockfishClient.whiteWinProb(prev.whiteCp, prev.whiteMate, prev.terminalWinnerWhite)
        val afterP = StockfishClient.whiteWinProb(curr.whiteCp, curr.whiteMate, curr.terminalWinnerWhite)
        val whiteMoved = (ply - 1) % 2 == 0
        val loss = if (whiteMoved) beforeP - afterP else afterP - beforeP
        return when {
            loss <= 0.01f -> MoveQuality.BEST
            loss <= 0.05f -> MoveQuality.GOOD
            loss <= 0.10f -> MoveQuality.INACCURACY
            loss <= 0.20f -> MoveQuality.MISTAKE
            else -> MoveQuality.BLUNDER
        }
    }

    private fun updateAnalyzeButtonText() {
        val btn = analyzeBtn ?: return
        btn.text = when {
            fullReviewRunning -> "Stop analysis"
            plyEvals.isNotEmpty() && plyEvals.none { it == null } -> "Re-analyze game"
            else -> "Analyze game"
        }
    }

    private fun refreshAnalysisGraph() {
        val points = List(positionHistory.size) { ply ->
            plyEvals.getOrNull(ply)?.let { res ->
                GraphPoint(
                    winProb = StockfishClient.whiteWinProb(res.whiteCp, res.whiteMate, res.terminalWinnerWhite),
                    quality = if (ply > 0) moveQualityAt(ply) else null
                )
            }
        }
        evalGraphView?.setData(positionHistory.lastIndex, points, viewedPly)

        var wIn = 0; var wMis = 0; var wBl = 0
        var bIn = 0; var bMis = 0; var bBl = 0
        var classified = 0
        for (ply in 1..moveHistory.size) {
            val q = moveQualityAt(ply) ?: continue
            classified++
            val white = (ply - 1) % 2 == 0
            when (q) {
                MoveQuality.INACCURACY -> if (white) wIn++ else bIn++
                MoveQuality.MISTAKE -> if (white) wMis++ else bMis++
                MoveQuality.BLUNDER -> if (white) wBl++ else bBl++
                else -> Unit
            }
        }
        val summary = evalSummaryView
        if (summary != null) {
            if (classified > 0) {
                summary.visibility = View.VISIBLE
                summary.text = "White: $wBl?? $wMis? $wIn?!   •   Black: $bBl?? $bMis? $bIn?!"
            } else {
                summary.visibility = View.GONE
            }
        }
        refreshMoveHistory()
    }

    private fun refreshCurrentPlyAnalysis() {
        val ply = viewedPly
        evalGraphView?.setSelectedPly(ply)
        val pos = positionHistory.getOrNull(ply)
        val res = plyEvals.getOrNull(ply)
        if (pos == null) {
            board?.setBestMoveArrow(null)
            return
        }
        if (res != null) {
            val prob = StockfishClient.whiteWinProb(res.whiteCp, res.whiteMate, res.terminalWinnerWhite)
            val evalStr = StockfishClient.formatEval(res.whiteCp, res.whiteMate, res.terminalWinnerWhite)
            evalBarView?.setEval(prob, evalStr)
            board?.setBestMoveArrow(if (res.bestMoveUci.isNotEmpty()) pos.uciToMove(res.bestMoveUci) else null)

            val lines = ArrayList<String>(3)
            if (ply > 0 && ply - 1 < moveHistory.size) {
                val moveNum = (ply - 1) / 2 + 1
                val dots = if ((ply - 1) % 2 == 0) "." else "..."
                val q = moveQualityAt(ply)
                val qStr = q?.let { " — ${it.label}" }.orEmpty()
                val prevPos = positionHistory.getOrNull(ply - 1)
                val prevBest = plyEvals.getOrNull(ply - 1)?.bestMoveUci.orEmpty()
                val altStr = if (q != null && q != MoveQuality.BEST && prevPos != null && prevBest.isNotEmpty()) {
                    val bestSan = prevPos.uciToMove(prevBest)?.let { prevPos.san(it) } ?: prevBest
                    " (best $bestSan)"
                } else ""
                lines.add("$moveNum$dots ${moveHistory[ply - 1]}$qStr$altStr")
            }
            val bestHere = if (res.bestMoveUci.isNotEmpty()) {
                val bestSan = pos.uciToMove(res.bestMoveUci)?.let { pos.san(it) } ?: res.bestMoveUci
                " • Best: $bestSan"
            } else ""
            val depthHere = if (res.depth > 0) " (d${res.depth})" else ""
            lines.add("Eval: $evalStr$bestHere$depthHere")
            if (res.pvUci.isNotEmpty()) {
                val pvText = pos.pvSan(res.pvUci, 6)
                if (pvText.isNotEmpty()) lines.add("Line: $pvText")
            }
            evalInfoView?.text = lines.joinToString("\n")
        } else {
            board?.setBestMoveArrow(null)
            if (fullReviewRunning) {
                evalInfoView?.text = "Analyzing full game…"
            } else if (!isStockfishAvailable()) {
                evalInfoView?.text = when {
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> "Offline analysis requires Android 10+"
                    !stockfishBinaryPresent() -> "Offline analysis is unavailable for this device ABI"
                    else -> "Stockfish is bundled in this app and works offline"
                }
            } else {
                evalInfoView?.text = "Analyzing position…"
                analyzeSinglePly(ply)
            }
        }
    }

    private fun ensureAnalysisClient(interactivePrompt: Boolean, onReady: (StockfishClient) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            if (interactivePrompt) toast("Stockfish requires Android 10 or newer")
            return
        }
        if (!stockfishBinaryPresent()) {
            if (interactivePrompt) toast("Stockfish is unavailable for this device ABI")
            return
        }
        val existing = analysisClient
        if (existing != null && analysisReady && existing.isReady()) {
            onReady(existing)
            return
        }
        analysisClient?.close()
        analysisReady = false
        val client = StockfishClient(this)
        analysisClient = client
        client.connect(
            onReady = {
                runOnUiThread {
                    if (analysisClient !== client || screen != Screen.HISTORY_REPLAY) return@runOnUiThread
                    analysisReady = true
                    onReady(client)
                }
            },
            onError = { err ->
                runOnUiThread {
                    if (analysisClient === client) {
                        analysisReady = false
                        fullReviewRunning = false
                        updateAnalyzeButtonText()
                        evalInfoView?.text = err
                        if (interactivePrompt) toast(err)
                    }
                }
            },
            onDisconnected = {
                runOnUiThread {
                    if (analysisClient === client) {
                        analysisReady = false
                        if (fullReviewRunning) {
                            fullReviewRunning = false
                            updateAnalyzeButtonText()
                            toast("Stockfish Engine disconnected")
                        }
                    }
                }
            }
        )
    }

    private fun analyzeSinglePly(ply: Int) {
        if (screen != Screen.HISTORY_REPLAY || fullReviewRunning) return
        val pos = positionHistory.getOrNull(ply) ?: return
        val gen = ++analysisGen
        ensureAnalysisClient(interactivePrompt = false) { client ->
            if (screen != Screen.HISTORY_REPLAY || gen != analysisGen || fullReviewRunning) return@ensureAnalysisClient
            val fen = StockfishClient.fen(pos, ply / 2 + 1)
            client.analyze(fen, pos.white, 350L) { result ->
                runOnUiThread {
                    if (screen != Screen.HISTORY_REPLAY || gen != analysisGen || fullReviewRunning) return@runOnUiThread
                    result.fold(
                        onSuccess = { res ->
                            if (ply in plyEvals.indices) plyEvals[ply] = res
                            refreshAnalysisGraph()
                            if (ply == viewedPly) refreshCurrentPlyAnalysis()
                        },
                        onFailure = { err ->
                            if (ply == viewedPly) evalInfoView?.text = "Analysis error: ${err.message ?: "engine error"}"
                        }
                    )
                }
            }
        }
    }

    private fun startFullGameAnalysis(forceRerun: Boolean) {
        val entry = replayEntry ?: return
        if (positionHistory.isEmpty()) return
        if (forceRerun) {
            for (i in plyEvals.indices) plyEvals[i] = terminalEval(positionHistory[i])
            refreshAnalysisGraph()
        }
        fullReviewRunning = true
        val gen = ++analysisGen
        updateAnalyzeButtonText()
        refreshCurrentPlyAnalysis()

        ensureAnalysisClient(interactivePrompt = true) { client ->
            if (screen != Screen.HISTORY_REPLAY || gen != analysisGen || !fullReviewRunning) return@ensureAnalysisClient

            fun step(startPly: Int) {
                if (screen != Screen.HISTORY_REPLAY || gen != analysisGen || !fullReviewRunning) return
                var ply = startPly
                while (ply < positionHistory.size && plyEvals.getOrNull(ply) != null) ply++
                if (ply >= positionHistory.size) {
                    fullReviewRunning = false
                    updateAnalyzeButtonText()
                    val completed = plyEvals.map { it ?: return@step }
                    val savedEvals = completed.map { SavedEval.fromAnalysisResult(it) }
                    GameHistoryStore.updateAnalysis(this, entry.id, savedEvals)
                    replayEntry = entry.copy(analysis = savedEvals)
                    refreshAnalysisGraph()
                    refreshCurrentPlyAnalysis()
                    return
                }
                analyzeBtn?.text = "Analyzing ${ply + 1}/${positionHistory.size}… (Stop)"
                val pos = positionHistory[ply]
                val fen = StockfishClient.fen(pos, ply / 2 + 1)
                client.analyze(fen, pos.white, 240L) { result ->
                    runOnUiThread {
                        if (screen != Screen.HISTORY_REPLAY || gen != analysisGen || !fullReviewRunning) return@runOnUiThread
                        result.fold(
                            onSuccess = { res ->
                                if (ply in plyEvals.indices) plyEvals[ply] = res
                                refreshAnalysisGraph()
                                if (ply == viewedPly || ply == viewedPly - 1) refreshCurrentPlyAnalysis()
                                step(ply + 1)
                            },
                            onFailure = { err ->
                                fullReviewRunning = false
                                updateAnalyzeButtonText()
                                toast("Analysis stopped: ${err.message ?: "engine error"}")
                            }
                        )
                    }
                }
            }
            step(0)
        }
        if (!isStockfishAvailable()) {
            fullReviewRunning = false
            updateAnalyzeButtonText()
        }
    }

    private fun afterMove() {
        updateClockDisplay()
        board?.refresh()
        val r = game.result
        if (r != null) end(r) else updateStatus()
    }

    private fun updateClock() {
        if (!inGame || over) return
        val now = SystemClock.elapsedRealtime()
        val elapsed = (now - clockAnchor).coerceAtLeast(0L)
        if (game.pos.white) clockWhiteMs = (clockWhiteMs - elapsed).coerceAtLeast(0L)
        else clockBlackMs = (clockBlackMs - elapsed).coerceAtLeast(0L)
        clockAnchor = now
        updateClockDisplay()
        if ((game.pos.white && clockWhiteMs == 0L) || (!game.pos.white && clockBlackMs == 0L)) {
            val flagged = if (game.pos.white) "w" else "b"
            conn?.send("FLAG $flagged")
            end("Time out - ${if (game.pos.white) "Black" else "White"} wins")
        }
    }

    private fun updateClockDisplay() {
        val topMs = if (iAmWhite) clockBlackMs else clockWhiteMs
        val bottomMs = if (iAmWhite) clockWhiteMs else clockBlackMs
        val topActive = !over && game.pos.white != iAmWhite
        val bottomActive = !over && game.pos.white == iAmWhite
        topClockView?.let { styleClockPill(it, topMs, topActive) }
        bottomClockView?.let { styleClockPill(it, bottomMs, bottomActive) }
    }

    private fun styleClockPill(view: TextView, ms: Long, active: Boolean) {
        view.text = formatClock(ms)
        val dark = isDarkMode()
        val lowTime = active && ms in 1..20_000L
        val bg = when {
            lowTime -> 0xFFC62828.toInt()
            active && dark -> 0xFFEEEEEE.toInt()
            active -> 0xFF222222.toInt()
            dark -> 0xFF2A2A2A.toInt()
            else -> 0xFFE0E0E0.toInt()
        }
        val fg = when {
            lowTime -> Color.WHITE
            active && dark -> Color.BLACK
            active -> Color.WHITE
            dark -> 0xFF9E9E9E.toInt()
            else -> 0xFF555555.toInt()
        }
        view.setTextColor(fg)
        view.background = GradientDrawable().apply {
            setColor(bg)
            cornerRadius = dp(6).toFloat()
        }
    }

    private fun formatClock(ms: Long): String {
        val seconds = (ms + 999) / 1000
        return "%d:%02d".format(seconds / 60, seconds % 60)
    }

    private fun end(msg: String) {
        over = true
        pendingPremoves.clear()
        viewedPly = positionHistory.lastIndex.coerceAtLeast(0)
        clockHandler.removeCallbacks(clockTick)
        board?.canMove = false
        board?.premoveEnabled = false
        board?.clearPremoves()
        updateDisplayedPosition()
        updateClockDisplay()
        board?.refresh()
        status?.text = msg
        drawBtn?.isEnabled = false
        resignBtn?.isEnabled = false
        postGameAnalyzeBtn?.visibility = View.VISIBLE
        menuBtn?.visibility = View.VISIBLE
        if (!gameSaved) {
            gameSaved = true
            val ucis = moveSnapshots.drop(1).mapNotNull { it?.uci() }
            val opponent = if (againstStockfish) "Stockfish (${stockfishLevelName()})" else "Friend"
            val saved = SavedGame(
                id = System.currentTimeMillis(),
                timestamp = System.currentTimeMillis(),
                opponent = opponent,
                youWhite = iAmWhite,
                result = msg,
                uciMoves = ucis,
                sanMoves = moveHistory.toList(),
                baseTimeMs = gameBaseTimeMs
            )
            lastSavedGame = saved
            GameHistoryStore.save(this, saved)
        }
    }

}
