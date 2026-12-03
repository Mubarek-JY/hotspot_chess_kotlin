package com.example.hotspotchess.ui.screens

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import com.example.hotspotchess.engine.StockfishClient
import com.example.hotspotchess.ui.theme.AppTheme
import com.example.hotspotchess.ui.theme.Palette
import kotlin.random.Random

/**
 * Play Stockfish Setup Screen: lets you choose Stockfish difficulty, your color (including Random),
 * and time control before starting the match.
 */
object StockfishSetupScreen {
    private val difficulties = listOf(
        3 to "Easy",
        8 to "Medium",
        14 to "Hard",
        20 to "Full"
    )
    private val colorChoices = listOf(
        "Random",
        "White",
        "Black"
    )
    private val timeControls = listOf(
        1 * 60 * 1000L to "1m",
        3 * 60 * 1000L to "3m",
        5 * 60 * 1000L to "5m",
        10 * 60 * 1000L to "10m",
        15 * 60 * 1000L to "15m"
    )

    fun build(
        activity: Activity,
        p: Palette,
        onBack: () -> Unit,
        onStart: (skill: Int, playerWhite: Boolean, baseTimeMs: Long) -> Unit
    ): View {
        var selectedSkill = 8
        var selectedColorIdx = 0 // Random by default
        var selectedTimeMs = 5 * 60 * 1000L

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(AppTheme.dp(activity, 18), AppTheme.dp(activity, 8), AppTheme.dp(activity, 18), AppTheme.dp(activity, 20))
            setBackgroundColor(p.bg)
            addView(AppTheme.toolbar(activity, p, "PLAY STOCKFISH", "←", onBack))
        }

        // Difficulty
        val diffRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        val diffHint = AppTheme.label(activity, p, "", 13f).apply {
            gravity = Gravity.START
            setTextColor(p.textMuted)
        }
        fun rebuildDiff() {
            diffRow.removeAllViews()
            difficulties.forEachIndexed { idx, (skill, name) ->
                val chip = AppTheme.chipButton(activity, p, name, selectedSkill == skill) {
                    selectedSkill = skill
                    rebuildDiff()
                }
                diffRow.addView(chip, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                    if (idx < difficulties.lastIndex) rightMargin = AppTheme.dp(activity, 6)
                })
            }
            diffHint.text = when (selectedSkill) {
                3 -> "Skill Level 3 — casual play"
                8 -> "Skill Level 8 — intermediate challenge"
                14 -> "Skill Level 14 — strong club level"
                else -> "Skill Level 20 — full Stockfish 19 strength"
            }
        }
        rebuildDiff()
        root.addView(
            AppTheme.card(activity, p, "DIFFICULTY", LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                addView(diffRow)
                addView(diffHint, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                    topMargin = AppTheme.dp(activity, 6)
                })
            }),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                topMargin = AppTheme.dp(activity, 14)
                bottomMargin = AppTheme.dp(activity, 12)
            }
        )

        // Color
        val colorRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        fun rebuildColor() {
            colorRow.removeAllViews()
            colorChoices.forEachIndexed { idx, name ->
                val chip = AppTheme.chipButton(activity, p, name, selectedColorIdx == idx) {
                    selectedColorIdx = idx
                    rebuildColor()
                }
                colorRow.addView(chip, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                    if (idx < colorChoices.lastIndex) rightMargin = AppTheme.dp(activity, 6)
                })
            }
        }
        rebuildColor()
        root.addView(
            AppTheme.card(activity, p, "YOUR COLOR", colorRow),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = AppTheme.dp(activity, 12) }
        )

        // Time control
        val timeRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        fun rebuildTime() {
            timeRow.removeAllViews()
            timeControls.forEachIndexed { idx, (ms, label) ->
                val chip = AppTheme.chipButton(activity, p, label, selectedTimeMs == ms) {
                    selectedTimeMs = ms
                    rebuildTime()
                }
                timeRow.addView(chip, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                    if (idx < timeControls.lastIndex) rightMargin = AppTheme.dp(activity, 4)
                })
            }
        }
        rebuildTime()
        root.addView(
            AppTheme.card(activity, p, "TIME PER PLAYER", timeRow),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = AppTheme.dp(activity, 16) }
        )

        val reason = StockfishClient.unavailableReason(activity)
        if (reason != null) {
            root.addView(AppTheme.label(activity, p, reason, 13f).apply {
                setTextColor(0xFFE57373.toInt())
            })
        }

        root.addView(
            AppTheme.accentButton(activity, p, "Start Game") {
                val playerWhite = when (selectedColorIdx) {
                    1 -> true
                    2 -> false
                    else -> Random.nextBoolean()
                }
                onStart(selectedSkill, playerWhite, selectedTimeMs)
            }.apply { isEnabled = reason == null; alpha = if (reason == null) 1f else 0.5f },
            LinearLayout.LayoutParams(MATCH_PARENT, AppTheme.dp(activity, 52)).apply {
                bottomMargin = AppTheme.dp(activity, 10)
            }
        )
        root.addView(
            AppTheme.secondaryButton(activity, p, "Back", onBack),
            LinearLayout.LayoutParams(MATCH_PARENT, AppTheme.dp(activity, 48))
        )

        return AppTheme.scrollPage(activity, p, root)
    }
}
