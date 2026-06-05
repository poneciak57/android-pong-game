package com.example.pong.engine

import com.example.pong.model.GamePhase
import com.example.pong.model.GameState
import com.example.pong.model.Winner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

enum class AudioEvent { HIT, WALL }

class GameEngine(val scoreLimit: Int = 7) {

    companion object {
        const val PADDLE_WIDTH = 0.15f
        const val PADDLE_HEIGHT = 0.02f
        const val BALL_RADIUS = 0.015f
        const val INITIAL_SPEED = 0.4f
        const val MAX_SPEED = 1.2f
        const val SPEED_MULTIPLIER = 1.05f
        const val HOST_PADDLE_Y = 0.88f
        const val CLIENT_PADDLE_Y = 0.10f
    }

    private val _state = MutableStateFlow(GameState())
    val state: StateFlow<GameState> = _state.asStateFlow()

    private val _audioEvents = MutableSharedFlow<AudioEvent>(extraBufferCapacity = 4)
    val audioEvents: SharedFlow<AudioEvent> = _audioEvents.asSharedFlow()

    // Mutable physics vars (not in StateFlow for performance — emitted each frame)
    private var ballX = 0.5f
    private var ballY = 0.5f
    private var ballVx = 0f
    private var ballVy = 0f
    private var speed = INITIAL_SPEED

    private var hostPaddleX = 0.425f
    private var clientPaddleX = 0.425f

    private var scoreHost = 0
    private var scoreClient = 0

    fun reset() {
        scoreHost = 0
        scoreClient = 0
        hostPaddleX = 0.425f
        clientPaddleX = 0.425f
        resetBall(towardHost = true)
        emitState(GamePhase.PLAYING)
    }

    fun pause() {
        _state.value = _state.value.copy(phase = GamePhase.PAUSED)
    }

    fun resume() {
        _state.value = _state.value.copy(phase = GamePhase.PLAYING)
    }

    fun updateHostPaddle(x: Float) {
        hostPaddleX = x.coerceIn(0f, 1f - PADDLE_WIDTH)
    }

    fun updateClientPaddle(x: Float) {
        clientPaddleX = x.coerceIn(0f, 1f - PADDLE_WIDTH)
    }

    fun update(dt: Float) {
        val currentPhase = _state.value.phase
        if (currentPhase != GamePhase.PLAYING) return

        // Move ball
        ballX += ballVx * dt
        ballY += ballVy * dt

        // Left / right wall bounce
        if (ballX - BALL_RADIUS < 0f) {
            ballX = BALL_RADIUS
            ballVx = abs(ballVx)
            _audioEvents.tryEmit(AudioEvent.WALL)
        } else if (ballX + BALL_RADIUS > 1f) {
            ballX = 1f - BALL_RADIUS
            ballVx = -abs(ballVx)
            _audioEvents.tryEmit(AudioEvent.WALL)
        }

        // Host paddle collision (bottom of screen, y ≈ 0.88)
        if (ballVy > 0 &&
            ballY + BALL_RADIUS >= HOST_PADDLE_Y &&
            ballY - BALL_RADIUS < HOST_PADDLE_Y + PADDLE_HEIGHT
        ) {
            if (ballX + BALL_RADIUS > hostPaddleX && ballX - BALL_RADIUS < hostPaddleX + PADDLE_WIDTH) {
                ballY = HOST_PADDLE_Y - BALL_RADIUS
                ballVy = -abs(ballVy)
                val hitOffset = (ballX - (hostPaddleX + PADDLE_WIDTH / 2f)) / (PADDLE_WIDTH / 2f)
                ballVx += hitOffset * 0.3f
                speed = minOf(speed * SPEED_MULTIPLIER, MAX_SPEED)
                normalizeToSpeed()
                _audioEvents.tryEmit(AudioEvent.HIT)
            }
        }

        // Client paddle collision (top of screen, y ≈ 0.10)
        if (ballVy < 0 &&
            ballY - BALL_RADIUS <= CLIENT_PADDLE_Y + PADDLE_HEIGHT &&
            ballY + BALL_RADIUS > CLIENT_PADDLE_Y
        ) {
            if (ballX + BALL_RADIUS > clientPaddleX && ballX - BALL_RADIUS < clientPaddleX + PADDLE_WIDTH) {
                ballY = CLIENT_PADDLE_Y + PADDLE_HEIGHT + BALL_RADIUS
                ballVy = abs(ballVy)
                val hitOffset = (ballX - (clientPaddleX + PADDLE_WIDTH / 2f)) / (PADDLE_WIDTH / 2f)
                ballVx += hitOffset * 0.3f
                speed = minOf(speed * SPEED_MULTIPLIER, MAX_SPEED)
                normalizeToSpeed()
                _audioEvents.tryEmit(AudioEvent.HIT)
            }
        }

        // Scoring: ball went past host paddle (bottom)
        if (ballY > 1.0f) {
            scoreClient++
            if (scoreClient >= scoreLimit) {
                emitState(GamePhase.GAME_OVER, Winner.CLIENT)
            } else {
                resetBall(towardHost = false)
                emitState(GamePhase.PLAYING)
            }
            return
        }

        // Scoring: ball went past client paddle (top)
        if (ballY < 0.0f) {
            scoreHost++
            if (scoreHost >= scoreLimit) {
                emitState(GamePhase.GAME_OVER, Winner.HOST)
            } else {
                resetBall(towardHost = true)
                emitState(GamePhase.PLAYING)
            }
            return
        }

        emitState(GamePhase.PLAYING)
    }

    private fun normalizeToSpeed() {
        val currentSpeed = sqrt(ballVx * ballVx + ballVy * ballVy)
        if (currentSpeed > 0f) {
            ballVx = ballVx / currentSpeed * speed
            ballVy = ballVy / currentSpeed * speed
        }
    }

    private fun resetBall(towardHost: Boolean) {
        ballX = 0.5f
        ballY = 0.5f
        speed = INITIAL_SPEED
        val angleDeg = (Math.random() * 60.0 - 30.0)
        val angleRad = Math.toRadians(angleDeg).toFloat()
        val direction = if (towardHost) 1f else -1f
        ballVx = sin(angleRad) * INITIAL_SPEED
        ballVy = direction * cos(angleRad) * INITIAL_SPEED
    }

    private fun emitState(phase: GamePhase, winner: Winner = Winner.NONE) {
        _state.value = GameState(
            ballX = ballX,
            ballY = ballY,
            hostPaddleX = hostPaddleX,
            clientPaddleX = clientPaddleX,
            scoreHost = scoreHost,
            scoreClient = scoreClient,
            phase = phase,
            winner = winner
        )
    }
}
