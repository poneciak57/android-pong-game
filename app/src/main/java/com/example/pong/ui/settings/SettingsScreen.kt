package com.example.pong.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    vm: SettingsViewModel = viewModel()
) {
    val scoreLimit by vm.scoreLimit.collectAsState()
    val gyroSensitivity by vm.gyroSensitivity.collectAsState()
    val gyroAxis by vm.gyroAxis.collectAsState()
    val gyroInverted by vm.gyroInverted.collectAsState()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Ustawienia",
                fontSize = 28.sp,
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(modifier = Modifier.height(32.dp))

            // --- Score limit ---
            Text(
                text = "Limit punktów: $scoreLimit",
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                vm.scoreLimitOptions.forEach { option ->
                    if (option == scoreLimit) {
                        Button(onClick = { vm.setScoreLimit(option) }) {
                            Text("$option")
                        }
                    } else {
                        OutlinedButton(onClick = { vm.setScoreLimit(option) }) {
                            Text("$option")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // --- Gyroscope sensitivity ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Czułość żyroskopu:",
                    fontSize = 18.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "%.1f".format(gyroSensitivity),
                    fontSize = 18.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Slider(
                value = gyroSensitivity,
                onValueChange = { vm.setGyroSensitivity(it) },
                valueRange = 1.0f..6.0f,
                steps = 9, // steps between 1.0 and 6.0 at 0.5 intervals = 9 intermediate steps
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "1.0",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                )
                Text(
                    text = "6.0",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                )
            }

            Spacer(modifier = Modifier.height(32.dp))

            // --- Gyroscope axis ---
            Text(
                text = "Oś żyroskopu:",
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "X", 1 to "Y", 2 to "Z").forEach { (index, label) ->
                    if (index == gyroAxis) {
                        Button(onClick = { vm.setGyroAxis(index) }) { Text(label) }
                    } else {
                        OutlinedButton(onClick = { vm.setGyroAxis(index) }) { Text(label) }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // --- Gyroscope invert ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Odwróć żyroskop:",
                    fontSize = 18.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Switch(
                    checked = gyroInverted,
                    onCheckedChange = { vm.setGyroInverted(it) }
                )
            }

            Spacer(modifier = Modifier.height(32.dp))
            Button(onClick = onBack) {
                Text("Wróć")
            }
        }
    }
}
