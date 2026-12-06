package com.example.hotspotchess.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.hotspotchess.data.AppSettings
import com.example.hotspotchess.data.ThemeMode
import com.example.hotspotchess.data.TimeControls
import com.example.hotspotchess.ui.components.BorderedButton
import com.example.hotspotchess.ui.components.Hairline
import com.example.hotspotchess.ui.components.Panel
import com.example.hotspotchess.ui.components.ScreenTitle
import com.example.hotspotchess.ui.components.SectionLabel
import com.example.hotspotchess.ui.components.SegmentedSelector
import com.example.hotspotchess.ui.components.ToggleRow

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(20.dp))
        ScreenTitle(title = "Settings")

        Spacer(Modifier.height(24.dp))
        SectionLabel("Appearance")
        Spacer(Modifier.height(8.dp))
        val themeIndex = when (settings.themeMode) {
            ThemeMode.SYSTEM -> 0
            ThemeMode.LIGHT -> 1
            ThemeMode.DARK -> 2
        }
        Panel(contentPadding = PaddingValues(12.dp)) {
            SegmentedSelector(
                options = listOf("System", "Light", "Dark"),
                selectedIndex = themeIndex,
                onSelect = { index ->
                    val mode = when (index) {
                        0 -> ThemeMode.SYSTEM
                        1 -> ThemeMode.LIGHT
                        else -> ThemeMode.DARK
                    }
                    onSettingsChange(settings.copy(themeMode = mode))
                }
            )
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel("Board")
        Spacer(Modifier.height(8.dp))
        Panel(contentPadding = PaddingValues(horizontal = 16.dp)) {
            ToggleRow(
                title = "Coordinates",
                checked = settings.showCoordinates,
                onCheckedChange = { onSettingsChange(settings.copy(showCoordinates = it)) }
            )
            Hairline()
            ToggleRow(
                title = "Animate moves",
                checked = settings.animateMoves,
                onCheckedChange = { onSettingsChange(settings.copy(animateMoves = it)) }
            )
            Hairline()
            ToggleRow(
                title = "Legal move dots",
                checked = settings.showLegalDots,
                onCheckedChange = { onSettingsChange(settings.copy(showLegalDots = it)) }
            )
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel("Default time control")
        Spacer(Modifier.height(8.dp))
        Panel(contentPadding = PaddingValues(12.dp)) {
            SegmentedSelector(
                options = TimeControls.LABELS,
                selectedIndex = settings.defaultTimeIndex,
                onSelect = { index ->
                    onSettingsChange(settings.copy(defaultTimeMinutes = TimeControls.minutesAt(index)))
                }
            )
        }

        Spacer(Modifier.height(24.dp))
        BorderedButton(
            text = "Reset defaults",
            onClick = { onSettingsChange(AppSettings()) }
        )

        Spacer(Modifier.height(32.dp))
    }
}
