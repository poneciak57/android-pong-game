package com.example.pong

import android.app.Application
import android.bluetooth.BluetoothManager as AndroidBtManager
import android.content.Context
import com.example.pong.bt.BtManager

class PongApp : Application() {

    /**
     * Singleton BtManager shared across LobbyHostViewModel, ScanViewModel and GameViewModel.
     * Uses lazy init so it's only created when first accessed.
     */
    val btManager: BtManager by lazy {
        val androidBtManager = getSystemService(Context.BLUETOOTH_SERVICE) as AndroidBtManager
        BtManager(androidBtManager.adapter)
    }
}
