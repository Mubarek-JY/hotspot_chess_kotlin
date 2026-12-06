package com.example.hotspotchess.ui.screens.help

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.hotspotchess.net.PORT
import com.example.hotspotchess.ui.components.DetailTopBar
import com.example.hotspotchess.ui.components.Panel
import com.example.hotspotchess.ui.components.SectionLabel
import com.example.hotspotchess.ui.theme.MonoTheme

@Composable
fun HelpScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
    ) {
        DetailTopBar(title = "How to connect", onBack = onBack)
        Spacer(Modifier.height(18.dp))

        GuideSection(
            label = "1. Same network",
            body = "Hotspot (no router): on Phone A, enable Portable Hotspot in Android Settings and connect Phone B to it.\n\n" +
                "Shared Wi-Fi: connect both phones to the same Wi-Fi network. Internet access is not required."
        )
        Spacer(Modifier.height(20.dp))

        GuideSection(
            label = "2. Host a game",
            body = "On Phone A, open Play a friend, pick your color and time control, and tap Host game. Phone A displays a QR code and its local IP address."
        )
        Spacer(Modifier.height(20.dp))

        GuideSection(
            label = "3. Join the game",
            body = "On Phone B, open Play a friend and tap Scan QR code to scan Phone A's screen, or verify the prefilled host IP address and tap Join game."
        )
        Spacer(Modifier.height(20.dp))

        GuideSection(
            label = "Troubleshooting",
            body = "• If no IP address appears on the host screen, enable the hotspot first and tap Refresh.\n" +
                "• If Android warns \"Connected without Internet\", keep the Wi-Fi connection—Passed Pawn binds sockets to Wi-Fi automatically.\n" +
                "• Both phones communicate directly over local TCP port $PORT."
        )

        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun GuideSection(label: String, body: String) {
    SectionLabel(label)
    Spacer(Modifier.height(8.dp))
    Panel(contentPadding = PaddingValues(16.dp)) {
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MonoTheme.colors.textSecondary
        )
    }
}
