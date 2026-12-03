package com.example.hotspotchess.ui.screens

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.example.hotspotchess.data.SavedGame
import com.example.hotspotchess.game.GameSession
import com.example.hotspotchess.ui.theme.AppTheme
import com.example.hotspotchess.ui.theme.Palette

/** Controls visibility and live updates for the post-game popup dialog. */
class GameOverDialogHandle(
    private val dialog: AlertDialog,
    private val rematchButton: Button,
    private val subtitleLabel: TextView
) {
    fun isShowing(): Boolean = dialog.isShowing

    fun setRematchButtonState(text: String, enabled: Boolean) {
        rematchButton.text = text
        rematchButton.isEnabled = enabled
        rematchButton.alpha = if (enabled) 1f else 0.6f
    }

    fun setSubtitle(text: String) {
        subtitleLabel.text = text
    }

    fun dismiss() {
        if (dialog.isShowing) dialog.dismiss()
    }
}

/** Chess.com-style post-game modal with Rematch, Analysis, and New Game actions. */
object GameOverDialog {
    fun show(
        activity: Activity,
        p: Palette,
        session: GameSession,
        savedGame: SavedGame,
        title: String,
        subtitle: String,
        onRematch: () -> Unit,
        onAnalysis: (SavedGame) -> Unit,
        onNewGame: () -> Unit
    ): GameOverDialogHandle {
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(AppTheme.dp(activity, 22), AppTheme.dp(activity, 22), AppTheme.dp(activity, 22), AppTheme.dp(activity, 20))
            background = GradientDrawable().apply {
                setColor(p.surface)
                setStroke(AppTheme.dp(activity, 1), p.border)
                cornerRadius = AppTheme.dp(activity, 12).toFloat()
            }
        }

        card.addView(TextView(activity).apply {
            text = title
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
            setTextColor(p.textPrimary)
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        val subLabel = TextView(activity).apply {
            text = subtitle
            textSize = 14f
            setTextColor(p.textMuted)
            gravity = Gravity.CENTER
            setPadding(0, AppTheme.dp(activity, 4), 0, AppTheme.dp(activity, 16))
        }
        card.addView(subLabel, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        val matchRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(AppTheme.dp(activity, 12), AppTheme.dp(activity, 10), AppTheme.dp(activity, 12), AppTheme.dp(activity, 10))
            background = GradientDrawable().apply {
                setColor(p.surfaceAlt)
                cornerRadius = AppTheme.dp(activity, 8).toFloat()
            }
            addView(TextView(activity).apply {
                text = if (session.iAmWhite) "♔ You  vs  ♚ ${savedGame.opponent}" else "♚ You  vs  ♔ ${savedGame.opponent}"
                textSize = 14f
                setTextColor(p.textSecondary)
                gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        card.addView(matchRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            bottomMargin = AppTheme.dp(activity, 18)
        })

        lateinit var dialog: AlertDialog
        val rematchLabel = if (session.againstStockfish) "Play Again" else "Rematch"
        val rematchBtn = AppTheme.accentButton(activity, p, rematchLabel) {
            onRematch()
        }
        card.addView(rematchBtn, LinearLayout.LayoutParams(MATCH_PARENT, AppTheme.dp(activity, 48)).apply {
            bottomMargin = AppTheme.dp(activity, 10)
        })

        val analysisBtn = AppTheme.button(activity, p, "Game Analysis") {
            dialog.dismiss()
            onAnalysis(savedGame)
        }
        card.addView(analysisBtn, LinearLayout.LayoutParams(MATCH_PARENT, AppTheme.dp(activity, 48)).apply {
            bottomMargin = AppTheme.dp(activity, 10)
        })

        val newGameBtn = AppTheme.secondaryButton(activity, p, "New Game") {
            dialog.dismiss()
            onNewGame()
        }
        card.addView(newGameBtn, LinearLayout.LayoutParams(MATCH_PARENT, AppTheme.dp(activity, 46)))

        dialog = AlertDialog.Builder(activity)
            .setView(card)
            .setCancelable(true)
            .create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()

        return GameOverDialogHandle(dialog, rematchBtn, subLabel)
    }
}
