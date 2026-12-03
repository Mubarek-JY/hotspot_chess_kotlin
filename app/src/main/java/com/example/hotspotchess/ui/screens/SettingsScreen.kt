package com.example.hotspotchess.ui.screens

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import com.example.hotspotchess.data.AppSettings
import com.example.hotspotchess.data.BoardPalette
import com.example.hotspotchess.data.ThemeMode
import com.example.hotspotchess.ui.board.BoardView
import com.example.hotspotchess.ui.theme.AppTheme
import com.example.hotspotchess.ui.theme.Palette

/** Theme & Settings drawer screen for app appearance, board palette, and gameplay toggles. */
object SettingsScreen {
    fun build(
        activity: Activity,
        p: Palette,
        currentSettings: AppSettings,
        onSettingsChanged: (AppSettings) -> Unit,
        onBack: () -> Unit
    ): View {
        var settings = currentSettings

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(AppTheme.dp(activity, 18), AppTheme.dp(activity, 8), AppTheme.dp(activity, 18), AppTheme.dp(activity, 20))
            setBackgroundColor(p.bg)
            addView(AppTheme.toolbar(activity, p, "THEME & SETTINGS", "←", onBack))
        }

        // Theme Mode
        val themeRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        for ((idx, mode) in ThemeMode.values().withIndex()) {
            val btn = AppTheme.chipButton(activity, p, mode.label, settings.themeMode == mode) {
                if (settings.themeMode != mode) {
                    settings = settings.copy(themeMode = mode)
                    onSettingsChanged(settings)
                }
            }
            themeRow.addView(btn, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                if (idx < ThemeMode.values().lastIndex) rightMargin = AppTheme.dp(activity, 6)
            })
        }
        root.addView(AppTheme.card(activity, p, "APP THEME", themeRow),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = AppTheme.dp(activity, 14) })

        // Live Board Preview + Board Palette
        val previewBoard = BoardView(activity).apply {
            boardPalette = settings.boardPalette
            showCoordinates = settings.showCoordinates
            animateMoves = settings.animateMoves
            showLegalDots = settings.showLegalDots
            canMove = false
            premoveEnabled = false
        }
        val previewSize = AppTheme.dp(activity, 170)

        val paletteRow1 = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        val paletteRow2 = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, AppTheme.dp(activity, 6), 0, 0)
        }
        val paletteButtons = ArrayList<Pair<BoardPalette, android.widget.Button>>()

        fun updatePaletteChips() {
            for ((bp, btn) in paletteButtons) {
                val sel = (bp == settings.boardPalette)
                val updated = AppTheme.chipButton(activity, p, bp.label, sel) {}
                btn.background = updated.background
                btn.setTextColor(updated.textColors)
                btn.typeface = updated.typeface
            }
            previewBoard.boardPalette = settings.boardPalette
            previewBoard.showCoordinates = settings.showCoordinates
            previewBoard.invalidate()
        }

        val palettes = BoardPalette.values()
        for ((idx, bp) in palettes.withIndex()) {
            val btn = AppTheme.chipButton(activity, p, bp.label, settings.boardPalette == bp) {
                settings = settings.copy(boardPalette = bp)
                onSettingsChanged(settings)
            }
            paletteButtons.add(bp to btn)
            val targetRow = if (idx < 2) paletteRow1 else paletteRow2
            targetRow.addView(btn, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                if (idx % 2 == 0) rightMargin = AppTheme.dp(activity, 6)
            })
        }

        val boardContent = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(previewBoard, LinearLayout.LayoutParams(previewSize, previewSize).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = AppTheme.dp(activity, 12)
            })
            addView(paletteRow1, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(paletteRow2, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        root.addView(AppTheme.card(activity, p, "BOARD STYLE", boardContent),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = AppTheme.dp(activity, 14) })

        // Gameplay toggles
        val togglesBox = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

        fun addToggle(title: String, subtitle: String, checked: Boolean, onToggle: (Boolean) -> AppSettings) {
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, AppTheme.dp(activity, 6), 0, AppTheme.dp(activity, 6))
                val labelCol = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(TextView(activity).apply {
                        text = title
                        textSize = 15f
                        setTextColor(p.textPrimary)
                    })
                    addView(TextView(activity).apply {
                        text = subtitle
                        textSize = 12f
                        setTextColor(p.textMuted)
                    })
                }
                addView(labelCol, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                    rightMargin = AppTheme.dp(activity, 8)
                })
                addView(Switch(activity).apply {
                    isChecked = checked
                    setOnCheckedChangeListener { _, isChecked ->
                        settings = onToggle(isChecked)
                        updatePaletteChips()
                        onSettingsChanged(settings)
                    }
                })
            }
            togglesBox.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }

        addToggle(
            "Board coordinates",
            "Show rank numbers and file letters on squares",
            settings.showCoordinates
        ) { settings.copy(showCoordinates = it) }

        addToggle(
            "Animate pieces",
            "Smoothly slide pieces when moves are played",
            settings.animateMoves
        ) { settings.copy(animateMoves = it) }

        addToggle(
            "Legal move dots",
            "Highlight destination squares when a piece is selected",
            settings.showLegalDots
        ) { settings.copy(showLegalDots = it) }

        root.addView(AppTheme.card(activity, p, "BOARD PREFERENCES", togglesBox),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = AppTheme.dp(activity, 14) })

        root.addView(AppTheme.secondaryButton(activity, p, "Reset to Defaults") {
            val defaults = AppSettings()
            settings = defaults
            onSettingsChanged(defaults)
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        return AppTheme.scrollPage(activity, p, root)
    }
}
