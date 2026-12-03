package com.example.hotspotchess.ui.screens

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import com.example.hotspotchess.ui.theme.AppTheme
import com.example.hotspotchess.ui.theme.Palette

enum class DrawerDest { HOME, PLAY_FRIEND, PLAY_STOCKFISH, GAME_HISTORY, HELP, SETTINGS }

/** Slide-out navigation drawer listing every top-level destination in the app. */
object NavigationDrawer {
    fun show(
        activity: Activity,
        palette: Palette,
        savedGamesCount: Int,
        onSelect: (DrawerDest) -> Unit
    ) {
        lateinit var popup: PopupWindow
        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(AppTheme.dp(activity, 20), AppTheme.dp(activity, 32), AppTheme.dp(activity, 20), AppTheme.dp(activity, 20))
            setBackgroundColor(palette.surface)

            addView(TextView(activity).apply {
                text = "♞ Passed Pawn"
                textSize = 21f
                setTypeface(null, Typeface.BOLD)
                setTextColor(palette.textPrimary)
            })
            addView(TextView(activity).apply {
                text = "Offline & local Wi-Fi chess"
                textSize = 13f
                setTextColor(palette.textMuted)
                setPadding(0, AppTheme.dp(activity, 4), 0, AppTheme.dp(activity, 18))
            })
            addView(View(activity).apply {
                setBackgroundColor(palette.border)
            }, LinearLayout.LayoutParams(MATCH_PARENT, AppTheme.dp(activity, 1)).apply {
                bottomMargin = AppTheme.dp(activity, 12)
            })

            fun item(icon: String, label: String, dest: DrawerDest) {
                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(AppTheme.dp(activity, 12), AppTheme.dp(activity, 13), AppTheme.dp(activity, 12), AppTheme.dp(activity, 13))
                    background = GradientDrawable().apply {
                        setColor(Color.TRANSPARENT)
                        cornerRadius = AppTheme.dp(activity, 6).toFloat()
                    }
                    addView(TextView(activity).apply {
                        text = icon
                        textSize = 18f
                        setTextColor(palette.textSecondary)
                        gravity = Gravity.CENTER
                    }, LinearLayout.LayoutParams(AppTheme.dp(activity, 30), WRAP_CONTENT).apply {
                        rightMargin = AppTheme.dp(activity, 12)
                    })
                    addView(TextView(activity).apply {
                        text = label
                        textSize = 15f
                        setTextColor(palette.textPrimary)
                    })
                    setOnClickListener {
                        popup.dismiss()
                        onSelect(dest)
                    }
                }
                addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                    bottomMargin = AppTheme.dp(activity, 4)
                })
            }

            item("⌂", "Home", DrawerDest.HOME)
            item("⚔", "Play Friend", DrawerDest.PLAY_FRIEND)
            item("⚙", "Play Stockfish", DrawerDest.PLAY_STOCKFISH)
            val histLabel = if (savedGamesCount > 0) "Game History ($savedGamesCount)" else "Game History"
            item("☰", histLabel, DrawerDest.GAME_HISTORY)
            item("?", "How to Connect (Help)", DrawerDest.HELP)
            item("◐", "Theme & Settings", DrawerDest.SETTINGS)
        }

        val scrollPanel = ScrollView(activity).apply {
            setBackgroundColor(palette.surface)
            isFillViewport = true
            addView(panel, MATCH_PARENT, WRAP_CONTENT)
        }
        val overlay = FrameLayout(activity).apply {
            setBackgroundColor(0x99000000.toInt())
            setOnClickListener { popup.dismiss() }
            addView(scrollPanel, FrameLayout.LayoutParams(AppTheme.dp(activity, 286), MATCH_PARENT, Gravity.START or Gravity.TOP))
        }
        scrollPanel.setOnClickListener { }
        popup = PopupWindow(overlay, MATCH_PARENT, MATCH_PARENT, true).apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            elevation = 0f
        }
        popup.showAtLocation(activity.window.decorView, Gravity.START or Gravity.TOP, 0, 0)
    }
}
