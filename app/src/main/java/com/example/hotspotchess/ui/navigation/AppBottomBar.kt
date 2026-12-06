package com.example.hotspotchess.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.hotspotchess.ui.components.Hairline
import com.example.hotspotchess.ui.theme.MonoTheme

private data class Tab(val route: String, val label: String)

private val tabs = listOf(
    Tab(Routes.PLAY, "Play"),
    Tab(Routes.HISTORY, "History"),
    Tab(Routes.SETTINGS, "Settings")
)

/** Text-only, hairline-topped bottom bar. No filled pill or icons — deliberately quiet. */
@Composable
fun AppBottomBar(currentRoute: String?, onSelect: (String) -> Unit) {
    val mono = MonoTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(mono.surface)
    ) {
        Hairline()
        Row(Modifier.fillMaxWidth().height(58.dp)) {
            tabs.forEach { tab ->
                val selected = currentRoute == tab.route
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelect(tab.route) },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier
                            .width(18.dp)
                            .height(2.dp)
                            .background(if (selected) mono.textPrimary else Color.Transparent)
                    )
                    Spacer(Modifier.height(9.dp))
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) mono.textPrimary else mono.textMuted
                    )
                }
            }
        }
    }
}
