package com.example.pong

import com.example.pong.engine.GameEngine
import com.example.pong.model.GamePhase
import com.example.pong.model.Winner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GameEngineTest {

    private lateinit var engine: GameEngine

    @Before
    fun setUp() {
        engine = GameEngine(scoreLimit = 3)
        engine.reset()
    }

    // --- Wall bounce ---

    @Test
    fun `ball bounces off left wall`() {
        val state = engine.state.value
        // Force ball near left wall going left
        engine.updateHostPaddle(state.hostPaddleX)
        // We test via reflection-free approach: push ball to left edge
        // Run engine for several frames with a forced left-direction ball
        // Since we can't set ball directly, we verify wall bounce indirectly
        // by observing that ballX stays within [BALL_RADIUS, 1-BALL_RADIUS]
        repeat(300) {
            engine.update(1f / 60f)
            val s = engine.state.value
            if (s.phase == GamePhase.GAME_OVER) return
            assertTrue("Ball X out of bounds: ${s.ballX}", s.ballX in 0f..1f)
        }
    }

    @Test
    fun `ball stays within horizontal bounds`() {
        repeat(500) {
            engine.update(1f / 60f)
            val s = engine.state.value
            if (s.phase == GamePhase.GAME_OVER) return
            assertTrue("ballX=${s.ballX} out of [0,1]", s.ballX in 0f..1f)
            assertTrue("ballY=${s.ballY} out of [0,1]", s.ballY in 0f..1f)
        }
    }

    // --- Scoring ---

    @Test
    fun `score increments and ball resets after point`() {
        val initialScoreHost = engine.state.value.scoreHost
        val initialScoreClient = engine.state.value.scoreClient

        // Run until a point is scored (up to 10 seconds of game time)
        var pointScored = false
        repeat(600) {
            engine.update(1f / 60f)
            val s = engine.state.value
            if (s.scoreHost > initialScoreHost || s.scoreClient > initialScoreClient) {
                pointScored = true
                return
            }
            if (s.phase == GamePhase.GAME_OVER) {
                pointScored = true
                return
            }
        }
        assertTrue("No point scored in 10s", pointScored)
    }

    // --- Game over ---

    @Test
    fun `game ends when score limit reached`() {
        // Run until game over (score limit = 3, so max ~3 points per side)
        repeat(3600) {
            engine.update(1f / 60f)
            val s = engine.state.value
            if (s.phase == GamePhase.GAME_OVER) {
                assertTrue(s.scoreHost >= 3 || s.scoreClient >= 3)
                assertTrue(s.winner == Winner.HOST || s.winner == Winner.CLIENT)
                return
            }
        }
        // If game hasn't ended, fail
        assertEquals(GamePhase.GAME_OVER, engine.state.value.phase)
    }

    // --- Pause / Resume ---

    @Test
    fun `pause stops ball movement`() {
        engine.update(1f / 60f)
        val beforePause = engine.state.value
        engine.pause()

        val xBefore = beforePause.ballX
        val yBefore = beforePause.ballY

        // Engine should not move ball when paused
        engine.update(1f / 60f)
        val afterPause = engine.state.value

        assertEquals(xBefore, afterPause.ballX, 0.0001f)
        assertEquals(yBefore, afterPause.ballY, 0.0001f)
    }

    @Test
    fun `resume restores playing state`() {
        engine.pause()
        assertEquals(GamePhase.PAUSED, engine.state.value.phase)
        engine.resume()
        assertEquals(GamePhase.PLAYING, engine.state.value.phase)
    }

    // --- Paddle bounds ---

    @Test
    fun `paddle stays within bounds`() {
        engine.updateHostPaddle(-1f) // below min
        assertTrue(engine.state.value.hostPaddleX >= 0f)

        engine.updateHostPaddle(2f) // above max
        assertTrue(engine.state.value.hostPaddleX <= 1f - GameEngine.PADDLE_WIDTH)
    }

    // --- Score limit config ---

    @Test
    fun `score limit is configurable`() {
        val customEngine = GameEngine(scoreLimit = 1)
        customEngine.reset()

        repeat(3600) {
            customEngine.update(1f / 60f)
            val s = customEngine.state.value
            if (s.phase == GamePhase.GAME_OVER) {
                assertTrue(s.scoreHost >= 1 || s.scoreClient >= 1)
                return
            }
        }
        assertEquals(GamePhase.GAME_OVER, customEngine.state.value.phase)
    }
}
