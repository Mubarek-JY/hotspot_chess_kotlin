package com.example.hotspotchess.ui.screens.history

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.hotspotchess.data.SavedGame
import com.example.hotspotchess.ui.components.BorderedButton
import com.example.hotspotchess.ui.components.EmptyState
import com.example.hotspotchess.ui.components.Hairline
import com.example.hotspotchess.ui.components.Panel
import com.example.hotspotchess.ui.components.PgnExportDialog
import com.example.hotspotchess.ui.components.PgnImportDialog
import com.example.hotspotchess.ui.components.ScreenTitle
import com.example.hotspotchess.ui.formatBaseTimeLabel
import com.example.hotspotchess.ui.formatDate
import com.example.hotspotchess.ui.outcomeLabel
import com.example.hotspotchess.ui.theme.MonoTheme

@Composable
fun HistoryScreen(
    games: List<SavedGame>,
    onOpenGame: (SavedGame) -> Unit,
    onImportPgn: (String) -> SavedGame?,
    onDeleteGame: (Long) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showImport by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var exportTarget by remember { mutableStateOf<SavedGame?>(null) }
    var deleteTarget by remember { mutableStateOf<SavedGame?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 22.dp)
    ) {
        item {
            Spacer(Modifier.height(20.dp))
            ScreenTitle(title = "History")
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BorderedButton(
                    text = "Import PGN",
                    onClick = { showImport = true },
                    modifier = Modifier.weight(1f)
                )
                if (games.isNotEmpty()) {
                    BorderedButton(
                        text = "Clear all",
                        onClick = { confirmClear = true },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        if (games.isEmpty()) {
            item {
                Panel(contentPadding = PaddingValues(0.dp)) {
                    EmptyState(
                        title = "No games",
                        body = "Finish a match or import a PGN above."
                    )
                }
            }
        } else {
            items(games, key = { it.id }) { game ->
                Panel(
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.clickable { onOpenGame(game) }
                ) {
                    GameRow(
                        game = game,
                        onExportPgn = { exportTarget = game },
                        onDelete = { deleteTarget = game }
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }

        item { Spacer(Modifier.height(32.dp)) }
    }

    if (showImport) {
        PgnImportDialog(
            onImport = onImportPgn,
            onImported = { saved ->
                showImport = false
                onOpenGame(saved)
            },
            onDismiss = { showImport = false }
        )
    }

    exportTarget?.let { target ->
        PgnExportDialog(
            game = target,
            onDismiss = { exportTarget = null }
        )
    }

    deleteTarget?.let { target ->
        ConfirmDialog(
            title = "Delete game?",
            body = "${target.opponent} · ${formatDate(target.timestamp)}",
            confirmLabel = "Delete",
            onConfirm = {
                onDeleteGame(target.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )
    }

    if (confirmClear) {
        ConfirmDialog(
            title = "Clear history?",
            body = "Delete all ${games.size} saved games?",
            confirmLabel = "Delete all",
            onConfirm = {
                onClearAll()
                confirmClear = false
            },
            onDismiss = { confirmClear = false }
        )
    }
}

@Composable
private fun GameRow(
    game: SavedGame,
    onExportPgn: () -> Unit,
    onDelete: () -> Unit
) {
    val mono = MonoTheme.colors
    val colorTag = if (game.youWhite) "White" else "Black"
    val fullMoves = (game.uciMoves.size + 1) / 2
    val movesLabel = if (fullMoves == 1) "1 move" else "$fullMoves moves"
    val timeLabel = formatBaseTimeLabel(game.baseTimeMs)
    val analyzed = game.analysis != null && game.analysis.size == game.uciMoves.size + 1
    val metaParts = buildList {
        add(colorTag)
        add(movesLabel)
        add(timeLabel)
        if (analyzed) add("Analysed")
    }.joinToString(" · ")

    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    game.opponent,
                    style = MaterialTheme.typography.titleMedium,
                    color = mono.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${formatDate(game.timestamp)} · $metaParts",
                    style = MaterialTheme.typography.bodySmall,
                    color = mono.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                game.outcomeLabel(),
                style = MaterialTheme.typography.titleMedium,
                color = mono.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 120.dp)
            )
        }
        Hairline()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "PGN",
                style = MaterialTheme.typography.labelLarge,
                color = mono.textSecondary,
                modifier = Modifier
                    .clickable(onClick = onExportPgn)
                    .padding(vertical = 4.dp)
            )
            Text(
                text = "Delete",
                style = MaterialTheme.typography.labelLarge,
                color = mono.textMuted,
                modifier = Modifier
                    .clickable(onClick = onDelete)
                    .padding(vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun ConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val mono = MonoTheme.colors
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(mono.surface)
                .border(1.dp, mono.textMuted.copy(alpha = 0.6f))
                .padding(20.dp)
        ) {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = mono.textPrimary)
            Spacer(Modifier.height(8.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = mono.textSecondary)
            Spacer(Modifier.height(18.dp))
            BorderedButton(text = confirmLabel, onClick = onConfirm)
            Spacer(Modifier.height(8.dp))
            BorderedButton(text = "Cancel", onClick = onDismiss)
        }
    }
}
