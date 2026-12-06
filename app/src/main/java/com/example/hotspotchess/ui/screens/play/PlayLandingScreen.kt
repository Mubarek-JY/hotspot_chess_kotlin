package com.example.hotspotchess.ui.screens.play

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.hotspotchess.ui.components.BorderedButton

@Composable
fun PlayLandingScreen(
    onPlayFriend: () -> Unit,
    onPlayEngine: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp),
        verticalArrangement = Arrangement.Center
    ) {
        BorderedButton(text = "Play a friend", onClick = onPlayFriend)
        Spacer(Modifier.height(12.dp))
        BorderedButton(text = "Play Stockfish", onClick = onPlayEngine)
    }
}
