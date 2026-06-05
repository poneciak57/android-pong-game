package com.example.pong.ui.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.pong.db.GameRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val dateFmt = SimpleDateFormat("dd MMM yyyy HH:mm", Locale.getDefault())

@Composable
fun StatsScreen(
    onBack: () -> Unit,
    vm: StatsViewModel = viewModel()
) {
    val records by vm.records.collectAsState()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
            Spacer(modifier = Modifier.height(16.dp))
            Text("Statystyki", fontSize = 28.sp, color = MaterialTheme.colorScheme.onBackground)
            Spacer(modifier = Modifier.height(12.dp))

            if (records.isNotEmpty()) {
                val wins = records.count { it.won }
                val total = records.size
                val ratio = wins * 100 / total
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    SummaryStat(label = "Wygrane", value = "$wins / $total")
                    SummaryStat(label = "Skuteczność", value = "$ratio%")
                }
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (records.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Zagraj swoją pierwszą grę!",
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                    )
                    Spacer(modifier = Modifier.height(32.dp))
                    Button(onClick = onBack) { Text("Wróć") }
                }
            } else {
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(records) { record ->
                        GameRecordItem(record)
                        HorizontalDivider(color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.1f))
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(onClick = onBack, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Wróć")
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SummaryStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 22.sp, color = MaterialTheme.colorScheme.primary)
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
    }
}

@Composable
private fun GameRecordItem(record: GameRecord) {
    val wonColor = if (record.won) Color(0xFF4CAF50) else Color(0xFFF44336)
    val wonLabel = if (record.won) "WYGRANA" else "PRZEGRANA"
    val mins = record.durationSeconds / 60
    val secs = record.durationSeconds % 60

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = dateFmt.format(Date(record.playedAt)),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
            )
            Text(
                text = record.btDeviceName,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
            )
        }
        Text(
            text = "${record.myScore} : ${record.oppScore}",
            fontSize = 20.sp,
            color = MaterialTheme.colorScheme.onBackground
        )
        Column(horizontalAlignment = Alignment.End) {
            Text(wonLabel, fontSize = 12.sp, color = wonColor)
            Text(
                text = "%d:%02d".format(mins, secs),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
            )
        }
    }
}
