package com.example.hotspotchess.ui.screens

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.example.hotspotchess.core.Pgn
import com.example.hotspotchess.data.GameHistoryStore
import com.example.hotspotchess.data.SavedGame
import com.example.hotspotchess.ui.theme.AppTheme
import com.example.hotspotchess.ui.theme.Palette

/** Game History screen with local/Stockfish match archive, PGN import/export, and analysis launch. */
object HistoryListScreen {
    fun build(
        activity: Activity,
        p: Palette,
        onBack: () -> Unit,
        onOpenAnalysis: (SavedGame) -> Unit,
        onRefreshRequested: () -> Unit
    ): View {
        val games = GameHistoryStore.load(activity)
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(AppTheme.dp(activity, 18), AppTheme.dp(activity, 8), AppTheme.dp(activity, 18), AppTheme.dp(activity, 20))
            setBackgroundColor(p.bg)
            addView(AppTheme.toolbar(activity, p, "GAME HISTORY", "←", onBack))
        }

        val topActions = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, AppTheme.dp(activity, 4), 0, AppTheme.dp(activity, 12))
            addView(AppTheme.button(activity, p, "Import PGN") {
                showImportPgnDialog(activity, p) { imported ->
                    GameHistoryStore.save(activity, imported)
                    onOpenAnalysis(imported)
                }
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                if (games.isNotEmpty()) rightMargin = AppTheme.dp(activity, 8)
            })
            if (games.isNotEmpty()) {
                addView(AppTheme.secondaryButton(activity, p, "Clear All") {
                    AlertDialog.Builder(activity)
                        .setTitle("Clear Game History?")
                        .setMessage("Delete all ${games.size} saved games?")
                        .setPositiveButton("Delete") { _, _ ->
                            GameHistoryStore.clear(activity)
                            onRefreshRequested()
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            }
        }
        root.addView(topActions, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        if (games.isEmpty()) {
            val emptyCard = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(AppTheme.dp(activity, 8), AppTheme.dp(activity, 24), AppTheme.dp(activity, 8), AppTheme.dp(activity, 24))
                addView(AppTheme.label(activity, p, "No saved games yet", 17f))
                addView(AppTheme.label(activity, p, "Finish a match against a friend or Stockfish, or import a PGN file above.", 13f).apply {
                    setTextColor(p.textMuted)
                })
            }
            root.addView(AppTheme.card(activity, p, null, emptyCard), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        } else {
            for (g in games) {
                root.addView(
                    buildGameCard(activity, p, g, onOpenAnalysis, onDelete = {
                        GameHistoryStore.delete(activity, g.id)
                        onRefreshRequested()
                    }),
                    LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = AppTheme.dp(activity, 12) }
                )
            }
        }

        return AppTheme.scrollPage(activity, p, root)
    }

    private fun buildGameCard(
        activity: Activity,
        p: Palette,
        g: SavedGame,
        onOpenAnalysis: (SavedGame) -> Unit,
        onDelete: () -> Unit
    ): View {
        val colorTag = if (g.youWhite) "White" else "Black"
        val fullMoves = (g.uciMoves.size + 1) / 2
        val mins = (g.baseTimeMs / 60_000L).coerceAtLeast(1L)
        val analyzedTag = if (g.analysis != null && g.analysis.size == g.uciMoves.size + 1) " · Analyzed" else ""
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL

            val topRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(TextView(activity).apply {
                    text = "You ($colorTag) vs ${g.opponent}"
                    textSize = 15f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(p.textPrimary)
                }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(TextView(activity).apply {
                    text = AppTheme.formatTimestamp(g.timestamp)
                    textSize = 12f
                    setTextColor(p.textMuted)
                })
            }
            addView(topRow)

            addView(TextView(activity).apply {
                text = g.result
                textSize = 14f
                setTextColor(p.textSecondary)
                setPadding(0, AppTheme.dp(activity, 4), 0, AppTheme.dp(activity, 2))
            })

            addView(TextView(activity).apply {
                text = "$fullMoves moves · ${mins}m$analyzedTag"
                textSize = 12f
                setTextColor(p.textMuted)
                setPadding(0, 0, 0, AppTheme.dp(activity, 10))
            })

            val btnRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(AppTheme.accentButton(activity, p, "Analyze / Replay") {
                    onOpenAnalysis(g)
                }.apply {
                    minHeight = AppTheme.dp(activity, 40)
                    minimumHeight = AppTheme.dp(activity, 40)
                    textSize = 12f
                }, LinearLayout.LayoutParams(0, AppTheme.dp(activity, 40), 1.4f).apply {
                    rightMargin = AppTheme.dp(activity, 6)
                })

                addView(AppTheme.secondaryButton(activity, p, "PGN") {
                    showPgnDialog(activity, p, g)
                }.apply {
                    minHeight = AppTheme.dp(activity, 40)
                    minimumHeight = AppTheme.dp(activity, 40)
                    textSize = 12f
                }, LinearLayout.LayoutParams(0, AppTheme.dp(activity, 40), 0.7f).apply {
                    rightMargin = AppTheme.dp(activity, 6)
                })

                addView(AppTheme.secondaryButton(activity, p, "Delete") {
                    onDelete()
                }.apply {
                    minHeight = AppTheme.dp(activity, 40)
                    minimumHeight = AppTheme.dp(activity, 40)
                    textSize = 12f
                }, LinearLayout.LayoutParams(0, AppTheme.dp(activity, 40), 0.75f))
            }
            addView(btnRow)
        }
        return AppTheme.card(activity, p, null, content)
    }

    fun showPgnDialog(activity: Activity, p: Palette, g: SavedGame) {
        val pgn = g.toPgn()
        val body = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(AppTheme.dp(activity, 18), AppTheme.dp(activity, 16), AppTheme.dp(activity, 18), AppTheme.dp(activity, 12))
            setBackgroundColor(p.surface)
        }
        body.addView(TextView(activity).apply {
            text = "PGN Export"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(p.textPrimary)
            setPadding(0, 0, 0, AppTheme.dp(activity, 10))
        })
        val pgnBox = TextView(activity).apply {
            text = pgn
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextColor(p.textSecondary)
            setTextIsSelectable(true)
            setPadding(AppTheme.dp(activity, 10), AppTheme.dp(activity, 10), AppTheme.dp(activity, 10), AppTheme.dp(activity, 10))
            background = GradientDrawable().apply {
                setColor(p.bg)
                setStroke(AppTheme.dp(activity, 1), p.border)
                cornerRadius = AppTheme.dp(activity, 6).toFloat()
            }
        }
        val maxH = (activity.resources.displayMetrics.heightPixels * 0.35f).toInt()
        body.addView(ScrollView(activity).apply { addView(pgnBox) }, LinearLayout.LayoutParams(MATCH_PARENT, maxH))

        AlertDialog.Builder(activity)
            .setView(body)
            .setPositiveButton("Copy") { _, _ ->
                val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Passed Pawn PGN", pgn))
                Toast.makeText(activity, "PGN copied to clipboard", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("Share") { _, _ ->
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Passed Pawn Game PGN")
                    putExtra(Intent.EXTRA_TEXT, pgn)
                }
                activity.startActivity(Intent.createChooser(intent, "Share PGN"))
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showImportPgnDialog(activity: Activity, p: Palette, onImported: (SavedGame) -> Unit) {
        val input = EditText(activity).apply {
            hint = "Paste PGN moves or full PGN headers here…"
            textSize = 13f
            typeface = Typeface.MONOSPACE
            minLines = 6
            maxLines = 10
            gravity = Gravity.TOP or Gravity.START
            setTextColor(p.textPrimary)
            setHintTextColor(p.textMuted)
            setPadding(AppTheme.dp(activity, 12), AppTheme.dp(activity, 10), AppTheme.dp(activity, 12), AppTheme.dp(activity, 10))
            background = GradientDrawable().apply {
                setColor(p.bg)
                setStroke(AppTheme.dp(activity, 1), p.border)
                cornerRadius = AppTheme.dp(activity, 6).toFloat()
            }
        }
        val wrap = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(AppTheme.dp(activity, 18), AppTheme.dp(activity, 16), AppTheme.dp(activity, 18), AppTheme.dp(activity, 8))
            setBackgroundColor(p.surface)
            addView(TextView(activity).apply {
                text = "Import PGN"
                textSize = 18f
                setTypeface(null, Typeface.BOLD)
                setTextColor(p.textPrimary)
                setPadding(0, 0, 0, AppTheme.dp(activity, 10))
            })
            addView(input, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        AlertDialog.Builder(activity)
            .setView(wrap)
            .setPositiveButton("Import & Analyze") { _, _ ->
                val parsed = Pgn.parse(input.text.toString())
                if (parsed == null || parsed.uciMoves.isEmpty()) {
                    Toast.makeText(activity, "Could not parse valid chess moves from PGN", Toast.LENGTH_LONG).show()
                } else {
                    val saved = SavedGame(
                        id = System.currentTimeMillis(),
                        timestamp = System.currentTimeMillis(),
                        opponent = "${parsed.white} vs ${parsed.black}",
                        youWhite = true,
                        result = parsed.resultText,
                        uciMoves = parsed.uciMoves,
                        sanMoves = parsed.sanMoves,
                        baseTimeMs = 5 * 60 * 1000L
                    )
                    onImported(saved)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
