package com.example.pong.ui.menu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun MenuScreen(
    onNewGame: () -> Unit,
    onJoin: () -> Unit,
    onStats: () -> Unit,
    onSettings: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "PONG",
                fontSize = 48.sp,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(32.dp))
            MenuButton(text = "Nowa gra", onClick = onNewGame)
            Spacer(modifier = Modifier.height(12.dp))
            MenuButton(text = "Dolacz do gry", onClick = onJoin)
            Spacer(modifier = Modifier.height(12.dp))
            MenuButton(text = "Statystyki", onClick = onStats)
            Spacer(modifier = Modifier.height(12.dp))
            MenuButton(text = "Ustawienia", onClick = onSettings)
        }
    }
}

@Composable
private fun MenuButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.width(200.dp)
    ) {
        Text(text = text)
    }
}
