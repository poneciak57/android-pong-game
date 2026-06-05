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

    /** Gyroscope sensitivity in range [1.0, 6.0], step 0.5. Default 3.0. */
    private val _gyroSensitivity = MutableStateFlow(
        prefs.getFloat("gyro_sensitivity", 3.0f)
    )
    val gyroSensitivity: StateFlow<Float> = _gyroSensitivity.asStateFlow()

    /** Gyroscope axis index: 0=X, 1=Y, 2=Z. Default 1 (Y — best for flat landscape). */
    private val _gyroAxis = MutableStateFlow(prefs.getInt("gyro_axis", 1))
    val gyroAxis: StateFlow<Int> = _gyroAxis.asStateFlow()

    /** Whether to invert the gyroscope direction. */
    private val _gyroInverted = MutableStateFlow(prefs.getBoolean("gyro_inverted", false))
    val gyroInverted: StateFlow<Boolean> = _gyroInverted.asStateFlow()

    fun setScoreLimit(value: Int) {
        _scoreLimit.value = value
        prefs.edit().putInt("score_limit", value).apply()
    }

    fun setGyroSensitivity(value: Float) {
        // Round to nearest 0.5
        val rounded = (Math.round(value * 2) / 2.0f).coerceIn(1.0f, 6.0f)
        _gyroSensitivity.value = rounded
        prefs.edit().putFloat("gyro_sensitivity", rounded).apply()
    }

    fun setGyroAxis(value: Int) {
        _gyroAxis.value = value
        prefs.edit().putInt("gyro_axis", value).apply()
    }

    fun setGyroInverted(value: Boolean) {
        _gyroInverted.value = value
        prefs.edit().putBoolean("gyro_inverted", value).apply()
    }
}
