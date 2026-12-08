package com.example.hotspotchess.ui.screens.engine

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.hotspotchess.data.TimeControls
import com.example.hotspotchess.engine.StockfishClient
import com.example.hotspotchess.ui.components.BorderedButton
import com.example.hotspotchess.ui.components.DetailTopBar
import com.example.hotspotchess.ui.components.Panel
import com.example.hotspotchess.ui.components.SectionLabel
import com.example.hotspotchess.ui.components.SegmentedSelector
import com.example.hotspotchess.ui.theme.MonoTheme
import kotlin.random.Random

private val DIFFICULTY_LABELS = listOf("Easy", "Medium", "Hard", "Full")
private val DIFFICULTY_SKILLS = listOf(3, 8, 14, 20)
private val DIFFICULTY_HINTS = listOf(
    "Skill Level 3 — casual play",
    "Skill Level 8 — intermediate challenge",
    "Skill Level 14 — strong club level",
    "Skill Level 20 — full Stockfish 19 strength"
)
private val COLOR_LABELS = listOf("Random", "White", "Black")

@Composable
fun EngineSetupScreen(
    onBack: () -> Unit,
    onStart: (skill: Int, playerWhite: Boolean, baseTimeMs: Long) -> Unit,
    defaultTimeIndex: Int = TimeControls.indexOf(TimeControls.DEFAULT_MINUTES),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val unavailable = remember { StockfishClient.unavailableReason(context) }

    var difficulty by remember { mutableIntStateOf(1) }
    var color by remember { mutableIntStateOf(0) }
    var timeIndex by remember(defaultTimeIndex) {
        mutableIntStateOf(defaultTimeIndex.coerceIn(0, TimeControls.MINUTES.lastIndex))
    }
    var unlimited by remember { mutableStateOf(false) }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
    ) {
        DetailTopBar(title = "Stockfish", onBack = onBack)
        Spacer(Modifier.height(18.dp))

        SectionLabel("Difficulty")
        Spacer(Modifier.height(8.dp))
        Panel(contentPadding = PaddingValues(14.dp)) {
            SegmentedSelector(
                options = DIFFICULTY_LABELS,
                selectedIndex = difficulty,
                onSelect = { difficulty = it }
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = DIFFICULTY_HINTS[difficulty],
                style = MaterialTheme.typography.bodySmall,
                color = MonoTheme.colors.textMuted
            )
        }

        Spacer(Modifier.height(22.dp))
        SectionLabel("Your color")
        Spacer(Modifier.height(8.dp))
        Panel(contentPadding = PaddingValues(14.dp)) {
            SegmentedSelector(
                options = COLOR_LABELS,
                selectedIndex = color,
                onSelect = { color = it }
            )
        }

        Spacer(Modifier.height(22.dp))
        SectionLabel("Time")
        Spacer(Modifier.height(8.dp))
        Panel(contentPadding = PaddingValues(14.dp)) {
            val mono = MonoTheme.colors
            SegmentedSelector(
                options = TimeControls.LABELS,
                selectedIndex = if (unlimited) -1 else timeIndex,
                onSelect = {
                    timeIndex = it
                    unlimited = false
                }
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .border(
                        width = if (unlimited) 1.5.dp else 1.dp,
                        color = mono.textMuted.copy(alpha = 0.6f),
                        shape = RectangleShape
                    )
                    .background(
                        color = if (unlimited) mono.surfaceAlt else Color.Transparent,
                        shape = RectangleShape
                    )
                    .clickable { unlimited = true }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Unlimited",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (unlimited) mono.textPrimary else mono.textSecondary
                )
            }
        }

        if (unavailable != null) {
            Spacer(Modifier.height(16.dp))
            Panel(contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = unavailable,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MonoTheme.colors.textSecondary
                )
            }
        }

        Spacer(Modifier.height(24.dp))
        BorderedButton(
            text = "Start game",
            onClick = {
                val playerWhite = when (color) {
                    1 -> true
                    2 -> false
                    else -> Random.nextBoolean()
                }
                val baseTimeMs = if (unlimited) TimeControls.UNLIMITED_MS else TimeControls.millisecondsAt(timeIndex)
                onStart(DIFFICULTY_SKILLS[difficulty], playerWhite, baseTimeMs)
            },
            enabled = unavailable == null
        )
        Spacer(Modifier.height(32.dp))
    }
}
