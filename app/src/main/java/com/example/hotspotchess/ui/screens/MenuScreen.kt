package com.example.hotspotchess.ui.screens

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import com.example.hotspotchess.R
import com.example.hotspotchess.ui.theme.AppTheme
import com.example.hotspotchess.ui.theme.Palette

/** Home screen with quick actions and navigation drawer access. */
object MenuScreen {
    fun build(
        activity: Activity,
        p: Palette,
        savedCount: Int,
        onOpenDrawer: () -> Unit,
        onPlayFriend: () -> Unit,
        onPlayStockfish: () -> Unit,
        onGameHistory: () -> Unit
    ): View {
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(AppTheme.dp(activity, 24), AppTheme.dp(activity, 8), AppTheme.dp(activity, 24), AppTheme.dp(activity, 20))
            setBackgroundColor(p.bg)
            addView(AppTheme.toolbar(activity, p, "Passed Pawn", "☰", onOpenDrawer))

            val hero = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                addView(ImageView(activity).apply {
                    setImageResource(R.drawable.piece_wn)
                    contentDescription = "Passed Pawn logo"
                }, LinearLayout.LayoutParams(AppTheme.dp(activity, 56), AppTheme.dp(activity, 56)).apply {
                    bottomMargin = AppTheme.dp(activity, 4)
                })
                addView(AppTheme.label(activity, p, "Passed Pawn", 30f))
                addView(AppTheme.label(activity, p, "Play with a friend on the same Wi-Fi or hotspot,\nor challenge Stockfish completely offline.", 14f).apply {
                    setTextColor(p.textMuted)
                    setPadding(AppTheme.dp(activity, 8), 0, AppTheme.dp(activity, 8), 0)
                })
            }
            addView(hero, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(AppTheme.button(activity, p, "Play Friend", onPlayFriend),
                LinearLayout.LayoutParams(MATCH_PARENT, AppTheme.dp(activity, 52)).apply { bottomMargin = AppTheme.dp(activity, 12) })
            addView(AppTheme.button(activity, p, "Play Stockfish", onPlayStockfish),
                LinearLayout.LayoutParams(MATCH_PARENT, AppTheme.dp(activity, 52)).apply { bottomMargin = AppTheme.dp(activity, 12) })
            val historyText = if (savedCount > 0) "Game History ($savedCount)" else "Game History"
            addView(AppTheme.secondaryButton(activity, p, historyText, onGameHistory),
                LinearLayout.LayoutParams(MATCH_PARENT, AppTheme.dp(activity, 48)))
        }
        return ScrollView(activity).apply {
            setBackgroundColor(p.bg)
            isFillViewport = true
            addView(root, MATCH_PARENT, MATCH_PARENT)
        }
    }
}
