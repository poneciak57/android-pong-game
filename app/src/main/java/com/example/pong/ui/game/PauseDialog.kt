package com.example.pong.ui.game

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

@Composable
fun PauseDialog(
    onResume: () -> Unit,
    onQuit: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onResume,
        title = { Text("Pauza") },
        text = { Text("Gra zatrzymana") },
        confirmButton = {
            Button(onClick = onResume) {
                Text("Wznów")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onQuit) {
                Text("Zakończ")
            }
        }
    )
}
