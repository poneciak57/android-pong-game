package com.example.pong.ui.game

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.pong.engine.GameEngine
import com.example.pong.model.GamePhase
import com.example.pong.model.GameState
import com.example.pong.model.Winner
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed class GameNavEvent {
    data class GameOver(val scoreHost: Int, val scoreClient: Int, val winner: String) : GameNavEvent()
    object Quit : GameNavEvent()
}

class GameViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("pong_prefs", Context.MODE_PRIVATE)
    private val scoreLimit = prefs.getInt("score_limit", 7)

    val engine = GameEngine(scoreLimit)
    val gameState: StateFlow<GameState> = engine.state

    private val _navEvents = MutableSharedFlow<GameNavEvent>(extraBufferCapacity = 1)
    val navEvents: SharedFlow<GameNavEvent> = _navEvents.asSharedFlow()

    private var gameLoopJob: Job? = null

    fun startGame() {
        gameLoopJob?.cancel()
        engine.reset()
        startGameLoop()
    }

    private fun startGameLoop() {
        gameLoopJob = viewModelScope.launch {
            var lastNanos = System.nanoTime()
            while (isActive) {
                delay(16L)
                val now = System.nanoTime()
                val dt = ((now - lastNanos) / 1_000_000_000f).coerceAtMost(0.05f)
                lastNanos = now

                val state = gameState.value
                when (state.phase) {
                    GamePhase.PLAYING -> {
                        // CPU for client paddle (local mode)
                        val cpuTarget = state.ballX - GameEngine.PADDLE_WIDTH / 2f
                        val newClientX = state.clientPaddleX +
                                (cpuTarget - state.clientPaddleX) * 0.05f * (dt * 60f)
                        engine.updateClientPaddle(newClientX)
                        engine.update(dt)

                        if (gameState.value.phase == GamePhase.GAME_OVER) {
                            handleGameOver(gameState.value)
                        }
                    }
                    else -> lastNanos = now
                }
            }
        }
    }

    private fun handleGameOver(state: GameState) {
        gameLoopJob?.cancel()
        val winnerStr = when (state.winner) {
            Winner.HOST -> "HOST"
            Winner.CLIENT -> "CLIENT"
            Winner.NONE -> "HOST"
        }
        _navEvents.tryEmit(GameNavEvent.GameOver(state.scoreHost, state.scoreClient, winnerStr))
    }

    fun updateHostPaddle(normalizedX: Float) {
        engine.updateHostPaddle(normalizedX - GameEngine.PADDLE_WIDTH / 2f)
    }

    fun pause() {
        engine.pause()
    }

    fun resume() {
        engine.resume()
    }

    fun quit() {
        gameLoopJob?.cancel()
        _navEvents.tryEmit(GameNavEvent.Quit)
    }

    override fun onCleared() {
        super.onCleared()
        gameLoopJob?.cancel()
    }
}
