package com.example.hotspotchess.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.example.hotspotchess.net.NetworkDiscovery
import com.example.hotspotchess.net.QrHelper
import com.example.hotspotchess.ui.theme.AppTheme
import com.example.hotspotchess.ui.theme.Palette

enum class HostColorChoice(val label: String) {
    RANDOM("Random"),
    WHITE("White"),
    BLACK("Black")
}

/**
 * Host Lobby / Waiting Screen: displays generated QR code, local IP, color & time options,
 * and live waiting status while the TCP server listens for a friend.
 */
class HostLobbyController(
    private val activity: Activity,
    private val p: Palette,
    private val onCancel: () -> Unit
) {
    var selectedColor: HostColorChoice = HostColorChoice.RANDOM
        private set
    var selectedTimeMs: Long = 5 * 60 * 1000L
        private set

    private val timeChoices = listOf(
        1 * 60 * 1000L to "1 min",
        3 * 60 * 1000L to "3 min",
        5 * 60 * 1000L to "5 min",
        10 * 60 * 1000L to "10 min",
        15 * 60 * 1000L to "15 min"
    )

    private lateinit var qrContainer: LinearLayout
    private lateinit var ipLabel: TextView
    private lateinit var statusLabel: TextView
    private var currentPrimaryIp: String? = null

    fun buildView(): View {
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(AppTheme.dp(activity, 18), AppTheme.dp(activity, 8), AppTheme.dp(activity, 18), AppTheme.dp(activity, 18))
            setBackgroundColor(p.bg)
            addView(AppTheme.toolbar(activity, p, "HOST LOBBY", "←", onCancel))
        }

        statusLabel = AppTheme.label(activity, p, "Waiting for your friend to connect…", 15f).apply {
            setTextColor(p.textSecondary)
        }
        root.addView(statusLabel, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            topMargin = AppTheme.dp(activity, 6)
            bottomMargin = AppTheme.dp(activity, 8)
        })

        // QR + Local IP card
        qrContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        ipLabel = AppTheme.label(activity, p, "", 20f).apply {
            typeface = Typeface.MONOSPACE
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val ipActions = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            val copyBtn = AppTheme.secondaryButton(activity, p, "Copy IP") {
                val ip = currentPrimaryIp
                if (ip.isNullOrEmpty()) {
                    Toast.makeText(activity, "No IP address to copy", Toast.LENGTH_SHORT).show()
                } else {
                    val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Host IP", ip))
                    Toast.makeText(activity, "Copied $ip", Toast.LENGTH_SHORT).show()
                }
            }
            val refreshBtn = AppTheme.secondaryButton(activity, p, "Refresh IP") { refreshAddress() }
            addView(copyBtn, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                rightMargin = AppTheme.dp(activity, 8)
            })
            addView(refreshBtn, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        val qrCardContent = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(AppTheme.label(activity, p, "Friend joins your hotspot/Wi-Fi, then scans:", 13f).apply {
                setTextColor(p.textMuted)
                setPadding(0, 0, 0, AppTheme.dp(activity, 8))
            })
            addView(qrContainer, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(ipLabel, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(ipActions, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                topMargin = AppTheme.dp(activity, 6)
            })
        }
        root.addView(AppTheme.card(activity, p, "CONNECTION INFO", qrCardContent),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = AppTheme.dp(activity, 12) })

        // Match options card (Color + Time Control)
        val colorRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        fun rebuildColorRow() {
            colorRow.removeAllViews()
            HostColorChoice.values().forEachIndexed { idx, choice ->
                val chip = AppTheme.chipButton(activity, p, choice.label, selectedColor == choice) {
                    selectedColor = choice
                    rebuildColorRow()
                }
                colorRow.addView(chip, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                    if (idx < HostColorChoice.values().lastIndex) rightMargin = AppTheme.dp(activity, 6)
                })
            }
        }
        rebuildColorRow()

        val timeRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        fun rebuildTimeRow() {
            timeRow.removeAllViews()
            timeChoices.forEachIndexed { idx, (ms, text) ->
                val chip = AppTheme.chipButton(activity, p, text, selectedTimeMs == ms) {
                    selectedTimeMs = ms
                    rebuildTimeRow()
                }
                timeRow.addView(chip, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                    if (idx < timeChoices.lastIndex) rightMargin = AppTheme.dp(activity, 4)
                })
            }
        }
        rebuildTimeRow()

        val optionsContent = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(AppTheme.label(activity, p, "Your color", 13f).apply {
                gravity = Gravity.START
                setTextColor(p.textMuted)
            })
            addView(colorRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = AppTheme.dp(activity, 10)
            })
            addView(AppTheme.label(activity, p, "Time per player", 13f).apply {
                gravity = Gravity.START
                setTextColor(p.textMuted)
            })
            addView(timeRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        root.addView(AppTheme.card(activity, p, "MATCH OPTIONS", optionsContent),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = AppTheme.dp(activity, 14) })

        root.addView(AppTheme.secondaryButton(activity, p, "Cancel", onCancel),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        refreshAddress()
        return AppTheme.scrollPage(activity, p, root)
    }

    fun refreshAddress() {
        val ips = NetworkDiscovery.localIps()
        val primary = ips.firstOrNull { it.matches(Regex("\\d{1,3}(?:\\.\\d{1,3}){3}")) }
        currentPrimaryIp = primary
        qrContainer.removeAllViews()
        if (primary != null) {
            val qrView = ImageView(activity).apply {
                setImageBitmap(QrHelper.generateBitmap(primary))
                setBackgroundColor(Color.WHITE)
                val pad = AppTheme.dp(activity, 8)
                setPadding(pad, pad, pad, pad)
                adjustViewBounds = true
                contentDescription = "QR code to join $primary"
            }
            val size = AppTheme.dp(activity, 200)
            qrContainer.addView(qrView, LinearLayout.LayoutParams(size, size).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = AppTheme.dp(activity, 6)
            })
            ipLabel.text = ips.joinToString("\n")
            ipLabel.textSize = 20f
            statusLabel.text = "Waiting for your friend to connect…"
        } else {
            ipLabel.text = "No local IPv4 address found.\nTurn on your hotspot or Wi-Fi, then tap Refresh IP."
            ipLabel.textSize = 14f
            statusLabel.text = "Turn on Hotspot / Wi-Fi to generate QR code"
        }
    }
}
