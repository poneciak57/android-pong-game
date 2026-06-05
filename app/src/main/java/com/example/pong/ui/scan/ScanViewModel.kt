package com.example.pong.ui.scan

import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager as AndroidBtManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.pong.PongApp
import com.example.pong.bt.BtConnectionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn

@SuppressLint("MissingPermission")
class ScanViewModel(app: Application) : AndroidViewModel(app) {

    private val btManager = (app as PongApp).btManager
    private val adapter = (app.getSystemService(Context.BLUETOOTH_SERVICE) as AndroidBtManager).adapter

    private val _devices = MutableStateFlow<List<BluetoothDevice>>(emptyList())
    val devices: StateFlow<List<BluetoothDevice>> = _devices.asStateFlow()

    val connectionState: StateFlow<BtConnectionState> = btManager.connectionState
        .stateIn(viewModelScope, SharingStarted.Eagerly, BtConnectionState.IDLE)

    private val foundDeviceReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == BluetoothDevice.ACTION_FOUND) {
                val device: BluetoothDevice? =
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                device?.let { addDevice(it) }
            }
        }
    }

    init {
        if (btManager.connectionState.value == BtConnectionState.ERROR) {
            btManager.close()
        }
        // Register BroadcastReceiver for discovered devices
        val filter = IntentFilter(BluetoothDevice.ACTION_FOUND)
        app.registerReceiver(foundDeviceReceiver, filter)
    }

    fun startScan() {
        // Start with already-paired devices
        val paired = adapter?.bondedDevices?.toList() ?: emptyList()
        _devices.value = paired

        // Start active discovery for nearby devices
        if (adapter?.isDiscovering == true) adapter.cancelDiscovery()
        adapter?.startDiscovery()
    }

    fun stopScan() {
        if (adapter?.isDiscovering == true) adapter.cancelDiscovery()
    }

    fun connectTo(device: BluetoothDevice) {
        stopScan()
        btManager.connectToHost(device)
    }

    private fun addDevice(device: BluetoothDevice) {
        val current = _devices.value
        if (current.none { it.address == device.address }) {
            _devices.value = current + device
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopScan()
        try {
            getApplication<Application>().unregisterReceiver(foundDeviceReceiver)
        } catch (_: Exception) {}
        // If still connecting, abort
        if (connectionState.value != BtConnectionState.CONNECTED) {
            btManager.close()
        }
    }
}
