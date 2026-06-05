package com.example.pong

import android.app.Application
import android.bluetooth.BluetoothManager as AndroidBtManager
import android.content.Context
import com.example.pong.bt.BtManager
import com.example.pong.db.AppDatabase
import com.example.pong.repository.StatsRepository

class PongApp : Application() {

    val btManager: BtManager by lazy {
        val androidBtManager = getSystemService(Context.BLUETOOTH_SERVICE) as AndroidBtManager
        BtManager(androidBtManager.adapter)
    }

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }

    val statsRepository: StatsRepository by lazy { StatsRepository(database.gameDao()) }
}
