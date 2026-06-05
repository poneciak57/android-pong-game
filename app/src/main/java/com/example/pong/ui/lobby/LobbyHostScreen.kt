package com.example.pong.ui.lobby

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager as AndroidBtManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.pong.bt.BtConnectionState

@Composable
fun LobbyHostScreen(
    onConnected: () -> Unit,
    onBack: () -> Unit,
    onError: () -> Unit,
    vm: LobbyHostViewModel = viewModel()
) {
    val context = LocalContext.current
    val connectionState by vm.connectionState.collectAsState()

    // React to state changes
    LaunchedEffect(connectionState) {
        when (connectionState) {
            BtConnectionState.CONNECTED -> onConnected()
            BtConnectionState.ERROR -> onError()
            else -> {}
        }
    }

    // Permission launcher for Android 12+
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results.values.all { it }
        if (granted) {
            ensureBluetoothEnabled(context)
            vm.startHosting()
        } else {
            onBack()
        }
    }

    // Enable BT launcher
    val enableBtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        // Whether user enabled BT or not, try hosting (BtManager will error if BT still off)
        vm.startHosting()
    }

    // Start hosting when screen is first shown
    LaunchedEffect(Unit) {
        val perms = btPermissionsNeeded()
        val allGranted = perms.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        if (!allGranted) {
            permLauncher.launch(perms.toTypedArray())
        } else {
            val btAdapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as AndroidBtManager).adapter
            if (btAdapter == null || !btAdapter.isEnabled) {
                enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            } else {
                vm.startHosting()
            }
        }
    }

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
                text = "Nowa gra",
                fontSize = 28.sp,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(24.dp))

            when (connectionState) {
                BtConnectionState.CONNECTING -> {
                    CircularProgressIndicator(modifier = Modifier.size(48.dp))
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Czekam na gracza...",
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val btAdapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as AndroidBtManager).adapter
                    Text(
                        text = btAdapter?.name ?: "",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                        textAlign = TextAlign.Center
                    )
                }
                BtConnectionState.ERROR -> {
                    Text(
                        text = "Błąd połączenia Bluetooth",
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                else -> {
                    Text(
                        text = "Inicjalizacja...",
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
            Button(onClick = {
                vm.cancelHosting()
                onBack()
            }) {
                Text("Anuluj")
            }
        }
    }
}

private fun btPermissionsNeeded(): List<String> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        listOf(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN
        )
    } else {
        listOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }
}

private fun ensureBluetoothEnabled(context: Context) {
    // Check done in LaunchedEffect above — this is a no-op helper for clarity
}
