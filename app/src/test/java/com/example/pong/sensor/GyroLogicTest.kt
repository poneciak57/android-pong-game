package com.example.pong.sensor

import com.example.pong.engine.GameEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure logic tests for gravity-based absolute paddle position calculation.
 * Extracted math mirrors GyroscopeController without requiring SensorManager (Android API).
 *
 * Formula:
 *   normalized = clamp(sign * rawGravity / (GRAVITY / sensitivity), -1, 1)
 *   paddleX    = clamp(CENTER_X + normalized * CENTER_X, 0, 1 - PADDLE_WIDTH)
 *
 * Phone flat (rawGravity = 0) → paddleX = CENTER_X = 0.425 (center).
 * No integration, no drift.
 */
class GyroLogicTest {

    private val gravity = 9.81f
    private val centerX = 0.425f
    private val maxX = 1f - GameEngine.PADDLE_WIDTH  // 0.85

    private fun computePaddleX(
        rawGravity: Float,
        sensitivity: Float,
        inverted: Boolean = false
    ): Float {
        val sign = if (inverted) -1f else 1f
        val maxTilt = gravity / sensitivity
        val normalized = (sign * rawGravity / maxTilt).coerceIn(-1f, 1f)
        return (centerX + normalized * centerX).coerceIn(0f, maxX)
    }

    // -------------------------------------------------------------------------
    // Center position
    // -------------------------------------------------------------------------

    @Test
    fun `flat phone (gravity=0) produces center paddle position`() {
        assertEquals(centerX, computePaddleX(rawGravity = 0f, sensitivity = 3.0f), 0.0001f)
    }

    @Test
    fun `center is independent of sensitivity`() {
        assertEquals(
            computePaddleX(0f, sensitivity = 1.0f),
            computePaddleX(0f, sensitivity = 6.0f),
            0.0001f
        )
    }

    // -------------------------------------------------------------------------
    // Movement direction
    // -------------------------------------------------------------------------

    @Test
    fun `positive gravity component moves paddle right of center`() {
        val x = computePaddleX(rawGravity = 2f, sensitivity = 3.0f)
        assertTrue("Expected $x > $centerX", x > centerX)
    }

    @Test
    fun `negative gravity component moves paddle left of center`() {
        val x = computePaddleX(rawGravity = -2f, sensitivity = 3.0f)
        assertTrue("Expected $x < $centerX", x < centerX)
    }

    @Test
    fun `inverted flag reverses direction`() {
        val normal = computePaddleX(rawGravity = 2f, sensitivity = 3.0f, inverted = false)
        val flipped = computePaddleX(rawGravity = 2f, sensitivity = 3.0f, inverted = true)
        assertTrue("Inverted should move opposite direction", flipped < centerX)
        assertTrue("Normal should move right", normal > centerX)
    }

    // -------------------------------------------------------------------------
    // Boundary clamping
    // -------------------------------------------------------------------------

    @Test
    fun `extreme positive tilt clamps to right boundary`() {
        val x = computePaddleX(rawGravity = 100f, sensitivity = 3.0f)
        assertEquals(maxX, x, 0.0001f)
    }

    @Test
    fun `extreme negative tilt clamps to left boundary`() {
        val x = computePaddleX(rawGravity = -100f, sensitivity = 3.0f)
        assertEquals(0f, x, 0.0001f)
    }

    // -------------------------------------------------------------------------
    // Sensitivity scaling
    // -------------------------------------------------------------------------

    @Test
    fun `higher sensitivity produces larger displacement for same tilt`() {
        val tilt = 3f
        val lowSensX = computePaddleX(tilt, sensitivity = 1.0f)
        val highSensX = computePaddleX(tilt, sensitivity = 6.0f)
        assertTrue("High sensitivity should displace more", highSensX > lowSensX)
    }

    @Test
    fun `at max tilt (gravity div sensitivity) paddle reaches edge`() {
        // When rawGravity == gravity / sensitivity, normalized == 1 → paddle at maxX
        val sensitivity = 3.0f
        val maxTiltInput = gravity / sensitivity  // exactly 1.0 in normalized
        assertEquals(maxX, computePaddleX(maxTiltInput, sensitivity), 0.0001f)
    }

    @Test
    fun `displacement is proportional to tilt angle`() {
        val sensitivity = 3.0f
        val tilt1 = 1.0f
        val tilt2 = 2.0f
        val disp1 = computePaddleX(tilt1, sensitivity) - centerX
        val disp2 = computePaddleX(tilt2, sensitivity) - centerX
        assertEquals(2.0f, disp2 / disp1, 0.01f)
    }
}
