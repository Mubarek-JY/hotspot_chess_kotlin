package com.example.hotspotchess.ui.screens

import android.app.Activity
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.DynamicDrawableSpan
import android.text.style.ImageSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.hotspotchess.R
import com.example.hotspotchess.core.BISHOP
import com.example.hotspotchess.core.KNIGHT
import com.example.hotspotchess.core.Move
import com.example.hotspotchess.core.PAWN
import com.example.hotspotchess.core.QUEEN
import com.example.hotspotchess.core.ROOK
import com.example.hotspotchess.data.AppSettings
import com.example.hotspotchess.game.GameSession
import com.example.hotspotchess.ui.board.BoardView
import com.example.hotspotchess.ui.board.ChessPieces
import com.example.hotspotchess.ui.theme.AppTheme
import com.example.hotspotchess.ui.theme.Palette

/** Live game screen controller holding the board, player bars, clocks, moves strip, and action bar. */
class GameScreenController(
    private val activity: Activity,
    private val p: Palette,
    private val settings: AppSettings,
    val session: GameSession,
    private val onMoveInput: (from: Int, to: Int) -> Unit,
    private val onPremoveInput: (from: Int, to: Int, promo: Int) -> Unit,
    private val onClearPremoves: () -> Unit,
    private val onOptionsPressed: () -> Unit,
    private val onChatPressed: () -> Unit,
    private val onMovesPressed: () -> Unit,
    private val onSelectPly: (Int) -> Unit
) {
    private lateinit var boardView: BoardView
    private lateinit var topAvatarView: ImageView
    private lateinit var bottomAvatarView: ImageView
    private lateinit var topNameView: TextView
    private lateinit var bottomNameView: TextView
    private lateinit var topCapturedView: TextView
    private lateinit var bottomCapturedView: TextView
    private lateinit var topClockView: TextView
    private lateinit var bottomClockView: TextView
    private lateinit var statusView: TextView
    private lateinit var movesStripView: TextView
    private lateinit var chatButton: Button

    fun buildView(): View {
        val boardSize = activity.resources.displayMetrics.widthPixels

        boardView = BoardView(activity).apply {
            game = session.game
            myWhite = session.iAmWhite
            flipped = !session.iAmWhite
            boardPalette = settings.boardPalette
            showCoordinates = settings.showCoordinates
            animateMoves = settings.animateMoves
            showLegalDots = settings.showLegalDots
            canMove = session.myTurn()
            premoveEnabled = !session.myTurn()
            onMove = onMoveInput
            onPremove = onPremoveInput
            onClearPremoves = onClearPremoves
        }

        topClockView = AppTheme.clockPill(activity)
        bottomClockView = AppTheme.clockPill(activity)
        topAvatarView = ImageView(activity)
        bottomAvatarView = ImageView(activity)
        topNameView = TextView(activity)
        bottomNameView = TextView(activity)
        topCapturedView = TextView(activity)
        bottomCapturedView = TextView(activity)

        val topBar = buildPlayerBar(topAvatarView, topNameView, topCapturedView, topClockView)
        val bottomBar = buildPlayerBar(bottomAvatarView, bottomNameView, bottomCapturedView, bottomClockView)

        statusView = TextView(activity).apply {
            textSize = 13f
            setTextColor(p.textMuted)
            gravity = Gravity.CENTER
            setPadding(AppTheme.dp(activity, 8), AppTheme.dp(activity, 4), AppTheme.dp(activity, 8), AppTheme.dp(activity, 4))
        }

        val liveNavRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(AppTheme.dp(activity, 10), AppTheme.dp(activity, 4), AppTheme.dp(activity, 10), AppTheme.dp(activity, 4))
            setBackgroundColor(p.surface)
        }
        movesStripView = TextView(activity).apply {
            textSize = 13f
            typeface = Typeface.MONOSPACE
            setTextColor(p.textSecondary)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.START
            setOnClickListener { onMovesPressed() }
        }
        liveNavRow.addView(movesStripView, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
            rightMargin = AppTheme.dp(activity, 6)
        })
        fun stepBtn(label: String, target: () -> Int) {
            liveNavRow.addView(TextView(activity).apply {
                text = label
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setTextColor(p.textSecondary)
                setPadding(AppTheme.dp(activity, 10), AppTheme.dp(activity, 6), AppTheme.dp(activity, 10), AppTheme.dp(activity, 6))
                setOnClickListener { onSelectPly(target()) }
            })
        }
        stepBtn("<") { (session.viewedPly - 1).coerceAtLeast(0) }
        stepBtn(">") { (session.viewedPly + 1).coerceAtMost(session.positionHistory.lastIndex) }

        val actionBar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(p.bg)
            setPadding(AppTheme.dp(activity, 4), AppTheme.dp(activity, 2), AppTheme.dp(activity, 4), AppTheme.dp(activity, 4))
            addView(AppTheme.actionButton(activity, p, "≡\nOptions", onOptionsPressed), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            chatButton = AppTheme.actionButton(activity, p, "💬\nChat", onChatPressed)
            if (session.againstStockfish) {
                chatButton.alpha = 0.4f
            }
            addView(chatButton, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(AppTheme.actionButton(activity, p, "⇄\nMoves", onMovesPressed), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(AppTheme.actionButton(activity, p, "⇅\nFlip") { toggleFlip() }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.bg)
            addView(topBar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                setMargins(AppTheme.dp(activity, 8), AppTheme.dp(activity, 6), AppTheme.dp(activity, 8), AppTheme.dp(activity, 4))
            })
            addView(boardView, LinearLayout.LayoutParams(boardSize, boardSize))
            addView(bottomBar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                setMargins(AppTheme.dp(activity, 8), AppTheme.dp(activity, 4), AppTheme.dp(activity, 8), AppTheme.dp(activity, 2))
            })
            addView(statusView, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(liveNavRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(View(activity), LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(actionBar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }

        syncPlayerLabels()
        updateBoardView()
        updateMovesStrip()
        updateCapturedPieces()
        updateClocks(session.clockWhiteMs, session.clockBlackMs)
        updateStatus()
        updateChatBadge()

        return root
    }

    fun board(): BoardView = boardView

    fun toggleFlip() {
        boardView.flipped = !boardView.flipped
        boardView.invalidate()
        syncPlayerLabels()
        updateCapturedPieces()
        updateClocks(session.clockWhiteMs, session.clockBlackMs)
    }

    fun updateBoardView(animatedMove: Move? = null) {
        val live = session.viewedPly == session.positionHistory.lastIndex
        val pos = session.positionHistory[session.viewedPly]
        boardView.displayPosition = if (live) null else pos
        boardView.displayLastMove = if (live) null else session.moveSnapshots[session.viewedPly]
        boardView.canMove = live && !session.over && session.myTurn()
        boardView.premoveEnabled = live && !session.over && !session.myTurn()
        if (animatedMove != null && live) {
            boardView.animateMove(animatedMove)
        } else {
            boardView.refresh()
        }
        updateMovesStrip()
        updateStatus()
    }

    fun updateStatus(overrideText: String? = null) {
        if (overrideText != null) {
            statusView.text = overrideText
            return
        }
        val viewingPast = session.viewedPly < session.positionHistory.lastIndex
        statusView.text = when {
            session.over -> session.game.result ?: "Game over"
            viewingPast -> "Viewing move ${session.viewedPly}/${session.moveHistory.size} (tap >| or Moves)"
            session.myTurn() && session.game.pos.inCheck() -> "Your turn — Check!"
            session.myTurn() -> "Your turn"
            session.pendingPremoves.isNotEmpty() -> "Premove queued (${session.pendingPremoves.size})"
            session.againstStockfish -> "Stockfish thinking…"
            else -> "Waiting for opponent…"
        }
    }

    fun updateMovesStrip() {
        if (session.moveHistory.isEmpty()) {
            movesStripView.text = "Moves appear here"
            return
        }
        val parts = ArrayList<String>()
        var i = 0
        while (i < session.moveHistory.size) {
            val whiteSan = session.moveHistory[i]
            val blackSan = session.moveHistory.getOrNull(i + 1)
            val num = i / 2 + 1
            parts.add(if (blackSan != null) "$num.$whiteSan $blackSan" else "$num.$whiteSan")
            i += 2
        }
        movesStripView.text = parts.joinToString("  ")
    }

    fun updateCapturedPieces() {
        val topWhite = boardView.flipped
        val bottomWhite = !topWhite
        val topLostEnemy = session.game.capturedByOpponent(whitePieces = !topWhite)
        val bottomLostEnemy = session.game.capturedByOpponent(whitePieces = !bottomWhite)
        val topVal = topLostEnemy.sumOf(::pieceValue)
        val bottomVal = bottomLostEnemy.sumOf(::pieceValue)

        topCapturedView.text = formatCaptures(topLostEnemy, enemyIsWhite = !topWhite, materialDelta = topVal - bottomVal)
        bottomCapturedView.text = formatCaptures(bottomLostEnemy, enemyIsWhite = !bottomWhite, materialDelta = bottomVal - topVal)
    }

    fun updateClocks(whiteMs: Long, blackMs: Long) {
        val topWhite = boardView.flipped
        val topMs = if (topWhite) whiteMs else blackMs
        val bottomMs = if (topWhite) blackMs else whiteMs
        val whiteToMove = !session.over && session.game.pos.white
        val blackToMove = !session.over && !session.game.pos.white
        val topActive = if (topWhite) whiteToMove else blackToMove
        val bottomActive = if (topWhite) blackToMove else whiteToMove

        AppTheme.styleClockPill(activity, p, topClockView, topMs, topActive)
        AppTheme.styleClockPill(activity, p, bottomClockView, bottomMs, bottomActive)
    }

    fun updateChatBadge() {
        if (session.againstStockfish) {
            chatButton.text = "💬\nChat"
            chatButton.setTextColor(p.textMuted)
            return
        }
        val n = session.unreadChatCount
        chatButton.text = if (n > 0) "💬\nChat ($n)" else "💬\nChat"
        chatButton.setTextColor(if (n > 0) p.accentBg else p.textSecondary)
    }

    private fun syncPlayerLabels() {
        val opponentLabel = if (session.againstStockfish) {
            "Stockfish (${session.stockfishLevelName()})"
        } else {
            "Friend"
        }
        val myLabel = "You"
        val topWhite = boardView.flipped
        val topIsOpponent = (topWhite == !session.iAmWhite)
        topNameView.text = if (topIsOpponent) opponentLabel else myLabel
        bottomNameView.text = if (topIsOpponent) myLabel else opponentLabel
        topAvatarView.setImageResource(if (topWhite) R.drawable.piece_wk else R.drawable.piece_bk)
        bottomAvatarView.setImageResource(if (topWhite) R.drawable.piece_bk else R.drawable.piece_wk)
    }

    private fun buildPlayerBar(
        avatarView: ImageView,
        nameView: TextView,
        capturedView: TextView,
        clockView: TextView
    ): LinearLayout = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(AppTheme.dp(activity, 4), AppTheme.dp(activity, 3), AppTheme.dp(activity, 4), AppTheme.dp(activity, 3))

        val pad = AppTheme.dp(activity, 4)
        avatarView.apply {
            setPadding(pad, pad, pad, pad)
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = GradientDrawable().apply {
                setColor(p.surfaceAlt)
                cornerRadius = AppTheme.dp(activity, 4).toFloat()
            }
        }
        addView(avatarView, LinearLayout.LayoutParams(AppTheme.dp(activity, 34), AppTheme.dp(activity, 34)).apply {
            rightMargin = AppTheme.dp(activity, 9)
        })

        nameView.apply {
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(p.textPrimary)
        }
        capturedView.apply {
            textSize = 12f
            setTextColor(p.textMuted)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(nameView)
            addView(capturedView)
        }
        addView(col, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        addView(clockView, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
    }

    private fun pieceValue(pieceType: Int): Int = when (pieceType) {
        PAWN -> 1
        KNIGHT, BISHOP -> 3
        ROOK -> 5
        QUEEN -> 9
        else -> 0
    }

    private fun formatCaptures(pieces: List<Int>, enemyIsWhite: Boolean, materialDelta: Int): CharSequence {
        if (pieces.isEmpty()) {
            return if (materialDelta > 0) "+$materialDelta" else " "
        }
        val sb = SpannableStringBuilder()
        val iconSize = AppTheme.dp(activity, 15)
        for (pieceType in pieces) {
            val signedCode = if (enemyIsWhite) pieceType else -pieceType
            val resId = ChessPieces.drawableRes(signedCode) ?: continue
            val d = ContextCompat.getDrawable(activity, resId)?.mutate() ?: continue
            d.setBounds(0, 0, iconSize, iconSize)
            val start = sb.length
            sb.append(" ")
            sb.setSpan(ImageSpan(d, DynamicDrawableSpan.ALIGN_BOTTOM), start, start + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (materialDelta > 0) {
            sb.append(" +$materialDelta")
        }
        return sb
    }
}
