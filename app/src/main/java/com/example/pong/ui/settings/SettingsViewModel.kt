package com.example.pong.ui.settings

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("pong_prefs", Context.MODE_PRIVATE)

    private val _scoreLimit = MutableStateFlow(prefs.getInt("score_limit", 7))
    val scoreLimit: StateFlow<Int> = _scoreLimit.asStateFlow()

    val scoreLimitOptions = listOf(5, 7, 10, 15)

    fun setScoreLimit(value: Int) {
        _scoreLimit.value = value
        prefs.edit().putInt("score_limit", value).apply()
    }
}
