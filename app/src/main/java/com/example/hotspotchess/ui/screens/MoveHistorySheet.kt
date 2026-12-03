package com.example.hotspotchess.ui.screens

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.Window
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.hotspotchess.game.GameSession
import com.example.hotspotchess.ui.theme.AppTheme
import com.example.hotspotchess.ui.theme.Palette

/** Bottom sheet listing all played moves in pairs so players can inspect any ply mid-game. */
object MoveHistorySheet {
    fun show(
        activity: Activity,
        p: Palette,
        session: GameSession,
        onSelectPly: (Int) -> Unit
    ) {
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val sheet = AppTheme.sheetContainer(activity, p)

        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, AppTheme.dp(activity, 10))
            addView(TextView(activity).apply {
                text = "Move History (${session.moveHistory.size} half-moves)"
                textSize = 17f
                setTypeface(null, Typeface.BOLD)
                setTextColor(p.textPrimary)
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(TextView(activity).apply {
                text = "Close"
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(p.accentBg)
                setPadding(AppTheme.dp(activity, 10), AppTheme.dp(activity, 4), AppTheme.dp(activity, 4), AppTheme.dp(activity, 4))
                setOnClickListener { dialog.dismiss() }
            })
        }
        sheet.addView(header, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        val listBox = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }

        fun rebuildList() {
            listBox.removeAllViews()
            if (session.moveHistory.isEmpty()) {
                listBox.addView(AppTheme.label(activity, p, "No moves played yet.", 14f).apply {
                    setTextColor(p.textMuted)
                    setPadding(0, AppTheme.dp(activity, 24), 0, AppTheme.dp(activity, 24))
                })
                return
            }

            fun moveCell(ply: Int, text: String, weight: Float): TextView {
                val active = session.viewedPly == ply
                return TextView(activity).apply {
                    this.text = text
                    textSize = 15f
                    typeface = Typeface.MONOSPACE
                    if (active) setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
                    setTextColor(if (active) p.textPrimary else p.textSecondary)
                    setPadding(AppTheme.dp(activity, 10), AppTheme.dp(activity, 9), AppTheme.dp(activity, 10), AppTheme.dp(activity, 9))
                    background = GradientDrawable().apply {
                        setColor(if (active) p.chipSelectedBg else Color.TRANSPARENT)
                        if (active) setStroke(AppTheme.dp(activity, 1), p.chipSelectedBorder)
                        cornerRadius = AppTheme.dp(activity, 6).toFloat()
                    }
                    layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, weight)
                    setOnClickListener {
                        onSelectPly(ply)
                        rebuildList()
                    }
                }
            }

            var i = 0
            while (i < session.moveHistory.size) {
                val moveNum = i / 2 + 1
                val whiteSan = session.moveHistory[i]
                val whitePly = i + 1
                val blackSan = session.moveHistory.getOrNull(i + 1)
                val blackPly = i + 2

                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(AppTheme.dp(activity, 4), AppTheme.dp(activity, 2), AppTheme.dp(activity, 4), AppTheme.dp(activity, 2))
                    if ((moveNum % 2) == 0) setBackgroundColor(p.surfaceAlt)

                    addView(TextView(activity).apply {
                        this.text = "$moveNum."
                        textSize = 14f
                        typeface = Typeface.MONOSPACE
                        setTextColor(p.textMuted)
                        gravity = Gravity.END
                        setPadding(AppTheme.dp(activity, 4), 0, AppTheme.dp(activity, 10), 0)
                    }, LinearLayout.LayoutParams(AppTheme.dp(activity, 42), WRAP_CONTENT))

                    addView(moveCell(whitePly, whiteSan, 1f))
                    if (blackSan != null) {
                        addView(moveCell(blackPly, blackSan, 1f))
                    } else {
                        addView(View(activity), LinearLayout.LayoutParams(0, 1, 1f))
                    }
                }
                listBox.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
                i += 2
            }
        }

        rebuildList()

        val maxListHeight = (activity.resources.displayMetrics.heightPixels * 0.45f).toInt()
        val scroll = ScrollView(activity).apply {
            addView(listBox, MATCH_PARENT, WRAP_CONTENT)
        }
        sheet.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, maxListHeight))

        val navRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, AppTheme.dp(activity, 12), 0, 0)
        }
        fun navBtn(label: String, targetPly: () -> Int) {
            navRow.addView(AppTheme.secondaryButton(activity, p, label) {
                onSelectPly(targetPly())
                rebuildList()
            }, LinearLayout.LayoutParams(0, AppTheme.dp(activity, 44), 1f).apply {
                if (label != ">|") rightMargin = AppTheme.dp(activity, 6)
            })
        }
        navBtn("|<") { 0 }
        navBtn("<") { (session.viewedPly - 1).coerceAtLeast(0) }
        navBtn(">") { (session.viewedPly + 1).coerceAtMost(session.positionHistory.lastIndex) }
        navBtn(">|") { session.positionHistory.lastIndex }
        sheet.addView(navRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        dialog.setContentView(sheet)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(MATCH_PARENT, WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        }
        dialog.show()
    }
}
