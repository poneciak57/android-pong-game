package com.example.pong.ui.lobby

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.pong.PongApp
import com.example.pong.bt.BtConnectionState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class LobbyHostViewModel(app: Application) : AndroidViewModel(app) {

    private val btManager = (app as PongApp).btManager

    val connectionState: StateFlow<BtConnectionState> = btManager.connectionState
        .stateIn(viewModelScope, SharingStarted.Eagerly, BtConnectionState.IDLE)

    init {
        if (btManager.connectionState.value == BtConnectionState.ERROR) {
            btManager.close()
        }
    }

    val deviceName: String
        get() = btManager.connectedDeviceName

    fun startHosting() {
        btManager.startHosting()
    }

    fun cancelHosting() {
        btManager.stopHosting()
    }

    override fun onCleared() {
        super.onCleared()
        // If still waiting (not connected), cancel so socket is released
        if (connectionState.value != BtConnectionState.CONNECTED) {
            btManager.stopHosting()
        }
    }
}
