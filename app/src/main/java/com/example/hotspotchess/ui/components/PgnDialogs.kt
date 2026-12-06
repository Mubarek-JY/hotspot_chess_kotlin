package com.example.hotspotchess.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.hotspotchess.data.SavedGame
import com.example.hotspotchess.ui.theme.BlunderRed
import com.example.hotspotchess.ui.theme.MonoFont
import com.example.hotspotchess.ui.theme.MonoTheme
import kotlinx.coroutines.delay

@Composable
fun PgnExportDialog(
    game: SavedGame,
    onDismiss: () -> Unit
) {
    val mono = MonoTheme.colors
    val context = LocalContext.current
    val pgn = remember(game.id, game.result, game.sanMoves) { game.toPgn() }
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .background(mono.surface)
                .border(1.dp, mono.textMuted.copy(alpha = 0.6f))
                .padding(18.dp)
        ) {
            Text(
                text = "PGN Export",
                style = MaterialTheme.typography.headlineMedium,
                color = mono.textPrimary
            )
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .background(mono.background)
                    .border(1.dp, mono.textMuted.copy(alpha = 0.45f))
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                SelectionContainer {
                    Text(
                        text = pgn,
                        fontFamily = MonoFont,
                        style = MaterialTheme.typography.bodySmall,
                        color = mono.textSecondary
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BorderedButton(
                    text = if (copied) "Copied" else "Copy",
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Passed Pawn PGN", pgn))
                        copied = true
                    },
                    modifier = Modifier.weight(1f)
                )
                BorderedButton(
                    text = "Share",
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Passed Pawn Game PGN")
                            putExtra(Intent.EXTRA_TEXT, pgn)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share PGN"))
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            BorderedButton(text = "Close", onClick = onDismiss)
        }
    }
}

@Composable
fun PgnImportDialog(
    onImport: (String) -> SavedGame?,
    onImported: (SavedGame) -> Unit,
    onDismiss: () -> Unit
) {
    val mono = MonoTheme.colors
    var rawText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .background(mono.surface)
                .border(1.dp, mono.textMuted.copy(alpha = 0.6f))
                .padding(18.dp)
        ) {
            Text(
                text = "Import PGN",
                style = MaterialTheme.typography.headlineMedium,
                color = mono.textPrimary
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = rawText,
                onValueChange = {
                    rawText = it
                    error = null
                },
                label = { Text("Paste PGN") },
                placeholder = { Text("1. e4 e5 2. Nf3 Nc6 ...") },
                minLines = 5,
                maxLines = 9,
                shape = RectangleShape,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = mono.textPrimary,
                    unfocusedBorderColor = mono.textMuted.copy(alpha = 0.6f),
                    focusedTextColor = mono.textPrimary,
                    unfocusedTextColor = mono.textPrimary,
                    cursorColor = mono.textPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )
            if (error != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = error ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = BlunderRed
                )
            }
            Spacer(Modifier.height(14.dp))
            BorderedButton(
                text = "Import & analyse",
                onClick = {
                    val saved = onImport(rawText)
                    if (saved != null) {
                        onImported(saved)
                    } else {
                        error = "Could not parse valid chess moves from PGN"
                    }
                },
                enabled = rawText.isNotBlank()
            )
            Spacer(Modifier.height(8.dp))
            BorderedButton(text = "Cancel", onClick = onDismiss)
        }
    }
}
