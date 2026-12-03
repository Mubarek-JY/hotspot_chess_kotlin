package com.example.hotspotchess.ui.screens

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import com.example.hotspotchess.net.PORT
import com.example.hotspotchess.ui.theme.AppTheme
import com.example.hotspotchess.ui.theme.Palette

/** Step-by-step Hotspot & Wi-Fi connection guide accessible from Play Friend and Drawer. */
object HelpScreen {
    fun build(activity: Activity, p: Palette, onBack: () -> Unit): View {
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(AppTheme.dp(activity, 18), AppTheme.dp(activity, 8), AppTheme.dp(activity, 18), AppTheme.dp(activity, 20))
            setBackgroundColor(p.bg)
            addView(AppTheme.toolbar(activity, p, "HOW TO CONNECT", "←", onBack))
        }

        fun stepCard(title: String, body: String) {
            val tv = TextView(activity).apply {
                text = body
                textSize = 14f
                setTextColor(p.textSecondary)
                setLineSpacing(AppTheme.dp(activity, 3).toFloat(), 1f)
                gravity = Gravity.START
            }
            root.addView(
                AppTheme.card(activity, p, title, tv),
                LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = AppTheme.dp(activity, 12) }
            )
        }

        stepCard(
            "1. PUT BOTH PHONES ON ONE NETWORK",
            "• Hotspot method (no router needed): On Phone A, turn on Portable Hotspot in Android Settings. On Phone B, connect to Phone A's Wi-Fi hotspot.\n" +
                "• Shared Wi-Fi method: Connect both phones to the same Wi-Fi router. Internet access is not required."
        )
        stepCard(
            "2. HOST A GAME (PHONE A)",
            "Open Passed Pawn → Play Friend → Host Game.\n" +
                "Choose your color (Random, White, or Black) and time control. Phone A displays a QR code and its local IP address."
        )
        stepCard(
            "3. JOIN THE GAME (PHONE B)",
            "Open Passed Pawn → Play Friend.\n" +
                "• Tap the QR icon (▦) to scan Phone A's QR code, OR\n" +
                "• Verify the prefilled gateway IP address (for example 192.168.43.1) and tap Join Game."
        )
        stepCard(
            "TROUBLESHOOTING",
            "• If Phone A shows 'No local IPv4 address found', turn on the hotspot first and tap Refresh IP.\n" +
                "• If Android warns 'Connected without Internet', keep the Wi-Fi connection—Passed Pawn binds sockets to Wi-Fi automatically.\n" +
                "• Both phones communicate directly over TCP port $PORT."
        )

        root.addView(
            AppTheme.secondaryButton(activity, p, "Back", onBack),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = AppTheme.dp(activity, 4) }
        )
        return AppTheme.scrollPage(activity, p, root)
    }
}
