package com.example.pong.sensor

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.example.pong.engine.GameEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Reads TYPE_GRAVITY sensor to derive absolute paddle position.
 *
 * Axis convention (device axes in natural/portrait orientation):
 *   values[0] = X  — along short edge (left/right in portrait)
 *   values[1] = Y  — along long edge  (up/down in portrait)
 *   values[2] = Z  — perpendicular to screen
 *
 * For a phone lying flat in landscape, tilting left/right changes values[1].
 * For a phone standing upright, tilting left/right changes values[0] or values[2]
 * depending on orientation. User can select the axis in Settings.
 *
 * Mapping:
 *   gravity component = 0  (phone flat on chosen axis) → paddle center (0.425)
 *   gravity component = ±(9.81 / sensitivity)         → paddle at edge
 *
 * Higher sensitivity = smaller tilt needed for full paddle range.
 * [inverted] flips the direction of movement.
 *
 * [paddleX] is in normalized [0, 1 - PADDLE_WIDTH] range.
 */
class GyroscopeController(
    private val sensorManager: SensorManager,
    var sensitivity: Float = 3.0f,
    var axisIndex: Int = 1,     // 0=X, 1=Y, 2=Z  (Y = best for flat landscape phones)
    var inverted: Boolean = false
) : SensorEventListener {

    companion object {
        const val GRAVITY = 9.81f
        const val CENTER_X = 0.425f  // = 0.5 - PADDLE_WIDTH/2
    }

    private val _paddleX = MutableStateFlow(CENTER_X)
    val paddleX: StateFlow<Float> = _paddleX.asStateFlow()

    // Always calibrated — no integration, no drift
    private val _isCalibrated = MutableStateFlow(true)
    val isCalibrated: StateFlow<Boolean> = _isCalibrated.asStateFlow()

    val hasGyroscope: Boolean
        get() = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY) != null

    fun register() {
        val gravity = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: return
        sensorManager.registerListener(this, gravity, SensorManager.SENSOR_DELAY_GAME)
    }

    fun unregister() {
        sensorManager.unregisterListener(this)
    }

    /** Resets paddle to center. Next sensor event will set it from current tilt. */
    fun reset() {
        _paddleX.value = CENTER_X
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_GRAVITY) return

        val raw = event.values[axisIndex]
        val sign = if (inverted) -1f else 1f
        val maxTilt = GRAVITY / sensitivity
        val normalized = (sign * raw / maxTilt).coerceIn(-1f, 1f)
        _paddleX.value = (CENTER_X + normalized * CENTER_X).coerceIn(0f, 1f - GameEngine.PADDLE_WIDTH)
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
        // Not used
    }
}
