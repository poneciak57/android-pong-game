package com.example.pong.ui.game

import android.app.Application
import android.content.Context
import android.hardware.SensorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.pong.PongApp
import com.example.pong.audio.AudioController
import com.example.pong.db.GameRecord
import com.example.pong.engine.AudioEvent
import com.example.pong.engine.GameEngine
import com.example.pong.model.GamePhase
import com.example.pong.model.GameState
import com.example.pong.model.Winner
import com.example.pong.repository.GameRepoEvent
import com.example.pong.repository.GameRepository
import com.example.pong.sensor.GyroscopeController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed class GameNavEvent {
    data class GameOver(val scoreHost: Int, val scoreClient: Int, val winner: String) : GameNavEvent()
    object Quit : GameNavEvent()
    object Disconnected : GameNavEvent()
}

class GameViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("pong_prefs", Context.MODE_PRIVATE)
    private val scoreLimit = prefs.getInt("score_limit", 7)

    private val localEngine = GameEngine(scoreLimit)

    private val _gameState = MutableStateFlow(GameState())
    val gameState: StateFlow<GameState> = _gameState.asStateFlow()

    private val _navEvents = MutableSharedFlow<GameNavEvent>(extraBufferCapacity = 1)
    val navEvents: SharedFlow<GameNavEvent> = _navEvents.asSharedFlow()

    private var gameLoopJob: Job? = null
    private var gameRepository: GameRepository? = null

    private val audioController = AudioController(app)
    private var gameStartMs = 0L
    private var lastScoreHost = 0
    private var lastScoreClient = 0

    fun startGame(role: String) {
        gameStartMs = System.currentTimeMillis()
        lastScoreHost = 0
        lastScoreClient = 0
        when (role) {
            "LOCAL" -> startLocalGame()
            "HOST", "CLIENT" -> startBtGame(role)
        }
    }

    fun updateHostPaddle(normalizedX: Float) {
        localEngine.updateHostPaddle(normalizedX - GameEngine.PADDLE_WIDTH / 2f)
    }

    fun pause() {
        localEngine.pause()
        gameRepository?.pause()
    }

    fun resume() {
        localEngine.resume()
        gameRepository?.resume()
    }

    fun quit() {
        gameLoopJob?.cancel()
        gameRepository?.stop()
        _navEvents.tryEmit(GameNavEvent.Quit)
    }

    override fun onCleared() {
        super.onCleared()
        gameLoopJob?.cancel()
        gameRepository?.stop()
        audioController.release()
    }

    private fun startLocalGame() {
        gameLoopJob?.cancel()
        localEngine.reset()

        viewModelScope.launch {
            localEngine.state.collect { state ->
                checkAudioEvents(state)
                _gameState.value = state
            }
        }
        viewModelScope.launch {
            localEngine.audioEvents.collect { event ->
                when (event) {
                    AudioEvent.HIT -> audioController.playHit()
                    AudioEvent.WALL -> audioController.playWall()
                }
            }
        }

        gameLoopJob = viewModelScope.launch {
            var lastNanos = System.nanoTime()
            while (isActive) {
                delay(16L)
                val now = System.nanoTime()
                val dt = ((now - lastNanos) / 1_000_000_000f).coerceAtMost(0.05f)
                lastNanos = now

                val state = _gameState.value
                when (state.phase) {
                    GamePhase.PLAYING -> {
                        val cpuTarget = state.ballX - GameEngine.PADDLE_WIDTH / 2f
                        val newClientX = state.clientPaddleX +
                                (cpuTarget - state.clientPaddleX) * 0.05f * (dt * 60f)
                        localEngine.updateClientPaddle(newClientX)
                        localEngine.update(dt)

                        if (_gameState.value.phase == GamePhase.GAME_OVER) {
                            handleLocalGameOver(_gameState.value)
                        }
                    }
                    else -> lastNanos = now
                }
            }
        }
    }

    private fun handleLocalGameOver(state: GameState) {
        gameLoopJob?.cancel()
        val winnerStr = when (state.winner) {
            Winner.HOST -> "HOST"
            Winner.CLIENT -> "CLIENT"
            Winner.NONE -> "HOST"
        }
        audioController.playWin()
        saveGameRecord(
            myScore = state.scoreHost,
            oppScore = state.scoreClient,
            won = state.winner == Winner.HOST,
            btDeviceName = "LOCAL"
        )
        _navEvents.tryEmit(GameNavEvent.GameOver(state.scoreHost, state.scoreClient, winnerStr))
    }

    private fun startBtGame(role: String) {
        val app = getApplication<PongApp>()
        val btManager = app.btManager

        val sensitivity = prefs.getFloat("gyro_sensitivity", 3.0f)
        val gyroAxis = prefs.getInt("gyro_axis", 2)
        val gyroInverted = prefs.getBoolean("gyro_inverted", false)
        val sensorManager = app.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val gyroController = GyroscopeController(sensorManager, sensitivity, gyroAxis, gyroInverted)

        val engine = if (role == "HOST") GameEngine(scoreLimit) else null

        val repo = GameRepository(
            btManager = btManager,
            gyroController = gyroController,
            engine = engine,
            role = role,
            scope = viewModelScope
        )
        gameRepository = repo

        viewModelScope.launch {
            repo.gameState.collect { state ->
                checkAudioEvents(state)
                _gameState.value = state
            }
        }

        val btEventHandled = AtomicBoolean(false)
        viewModelScope.launch {
            repo.events.collect { event ->
                if (btEventHandled.getAndSet(true)) return@collect
                when (event) {
                    is GameRepoEvent.GameOver -> {
                        val winnerStr = when (event.winner) {
                            Winner.HOST -> "HOST"
                            Winner.CLIENT -> "CLIENT"
                            Winner.NONE -> "HOST"
                        }
                        val iWon = (role == "HOST" && event.winner == Winner.HOST) ||
                                   (role == "CLIENT" && event.winner == Winner.CLIENT)
                        if (iWon) audioController.playWin() else audioController.playLose()
                        saveGameRecord(
                            myScore = if (role == "HOST") event.scoreHost else event.scoreClient,
                            oppScore = if (role == "HOST") event.scoreClient else event.scoreHost,
                            won = iWon,
                            btDeviceName = btManager.connectedDeviceName.ifBlank { "Unknown" }
                        )
                        _navEvents.tryEmit(
                            GameNavEvent.GameOver(event.scoreHost, event.scoreClient, winnerStr)
                        )
                    }
                    is GameRepoEvent.Disconnected -> {
                        repo.stop()
                        _navEvents.tryEmit(GameNavEvent.Disconnected)
                    }
                }
            }
        }

        repo.start()
    }

    private fun checkAudioEvents(state: GameState) {
        if (state.scoreHost != lastScoreHost || state.scoreClient != lastScoreClient) {
            if (state.scoreHost != lastScoreHost || state.scoreClient != lastScoreClient) {
                audioController.playPoint()
            }
            lastScoreHost = state.scoreHost
            lastScoreClient = state.scoreClient
        }
    }

    private fun saveGameRecord(myScore: Int, oppScore: Int, won: Boolean, btDeviceName: String) {
        val duration = ((System.currentTimeMillis() - gameStartMs) / 1000).toInt()
        viewModelScope.launch {
            getApplication<PongApp>().statsRepository.saveGame(
                GameRecord(
                    playedAt = System.currentTimeMillis(),
                    myScore = myScore,
                    oppScore = oppScore,
                    won = won,
                    durationSeconds = duration,
                    btDeviceName = btDeviceName
                )
            )
        }
    }
}
