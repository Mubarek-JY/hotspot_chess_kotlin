package com.example.hotspotchess.ui.screens

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.text.method.DigitsKeyListener
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.hotspotchess.net.NetworkDiscovery
import com.example.hotspotchess.ui.theme.AppTheme
import com.example.hotspotchess.ui.theme.Palette

/** Host/Join local multiplayer entry screen. */
object PlayFriendScreen {
    fun build(
        activity: Activity,
        p: Palette,
        onBack: () -> Unit,
        onHostGame: () -> Unit,
        onJoinIp: (String) -> Unit,
        onScanQr: () -> Unit,
        onHelp: () -> Unit
    ): View {
        val address = EditText(activity).apply {
            setText(NetworkDiscovery.defaultHostIp(activity))
            hint = "Host address, e.g. 192.168.43.1"
            isSingleLine = true
            keyListener = DigitsKeyListener.getInstance("0123456789.")
            setRawInputType(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
            setTextColor(p.textPrimary)
            setHintTextColor(p.textMuted)
            setPadding(AppTheme.dp(activity, 12), 0, AppTheme.dp(activity, 4), 0)
            background = ColorDrawable(Color.TRANSPARENT)
        }
        val scan = TextView(activity).apply {
            text = "▦"
            textSize = 24f
            gravity = Gravity.CENTER
            setTextColor(p.textSecondary)
            contentDescription = "Scan host QR code"
            setOnClickListener { onScanQr() }
        }
        val addressRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                setColor(p.bg)
                setStroke(AppTheme.dp(activity, 1), p.border)
                cornerRadius = AppTheme.dp(activity, 5).toFloat()
            }
            addView(address, LinearLayout.LayoutParams(0, AppTheme.dp(activity, 48), 1f))
            addView(scan, LinearLayout.LayoutParams(AppTheme.dp(activity, 48), AppTheme.dp(activity, 48)))
        }
        val hostCard = AppTheme.card(activity, p, "HOST", AppTheme.button(activity, p, "Host Game", onHostGame))
        val joinCard = AppTheme.card(activity, p, "JOIN", LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(addressRow)
            addView(
                AppTheme.button(activity, p, "Join Game") { onJoinIp(address.text.toString().trim()) },
                LinearLayout.LayoutParams(MATCH_PARENT, AppTheme.dp(activity, 50)).apply { topMargin = AppTheme.dp(activity, 12) }
            )
        })
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(AppTheme.dp(activity, 18), AppTheme.dp(activity, 8), AppTheme.dp(activity, 18), AppTheme.dp(activity, 12))
            setBackgroundColor(p.bg)
            addView(AppTheme.toolbar(activity, p, "PLAY FRIEND", "←", onBack))
            addView(hostCard, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = AppTheme.dp(activity, 18) })
            addView(AppTheme.label(activity, p, "— OR —", 14f).apply {
                setTextColor(p.textMuted)
                setPadding(0, AppTheme.dp(activity, 12), 0, AppTheme.dp(activity, 12))
            })
            addView(joinCard, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(View(activity), LinearLayout.LayoutParams(1, 0, 1f))
            addView(AppTheme.label(activity, p, "? Need help? Tap for connection guide.", 13f).apply {
                setTextColor(p.textMuted)
                setOnClickListener { onHelp() }
            })
        }
        return ScrollView(activity).apply {
            setBackgroundColor(p.bg)
            isFillViewport = true
            addView(root, MATCH_PARENT, MATCH_PARENT)
        }
    }
}
