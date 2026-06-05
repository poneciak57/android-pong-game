package com.example.pong.ui.gameover

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun GameOverScreen(
    role: String,
    scoreHost: Int,
    scoreClient: Int,
    winner: String,
    onRematch: () -> Unit,
    onMenu: () -> Unit
) {
    // Determine if the current player (this device) won
    val iWon = when (role) {
        "HOST" -> winner == "HOST"
        "CLIENT" -> winner == "CLIENT"
        else -> winner == "HOST" // LOCAL: host perspective wins
    }

    val resultColor by animateColorAsState(
        targetValue = if (iWon) Color(0xFF4CAF50) else Color(0xFFF44336),
        animationSpec = tween(durationMillis = 600),
        label = "result_color"
    )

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
                text = if (iWon) "Wygrałeś!" else "Przegrałeś",
                fontSize = 36.sp,
                color = resultColor
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "$scoreHost : $scoreClient",
                fontSize = 48.sp,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(32.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(onClick = onRematch) {
                    Text("Zagraj ponownie")
                }
                OutlinedButton(onClick = onMenu) {
                    Text("Menu")
                }
            }
        }
    }
}
