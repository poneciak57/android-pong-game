package com.example.pong.repository

import com.example.pong.bt.BtConnectionState
import com.example.pong.bt.BtManager
import com.example.pong.bt.BtPacket
import com.example.pong.engine.GameEngine
import com.example.pong.model.GamePhase
import com.example.pong.model.GameState
import com.example.pong.model.Winner
import com.example.pong.sensor.GyroscopeController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Events emitted by GameRepository to the ViewModel layer.
 */
sealed class GameRepoEvent {
    data class GameOver(
        val scoreHost: Int,
        val scoreClient: Int,
        val winner: Winner
    ) : GameRepoEvent()

    object Disconnected : GameRepoEvent()
}

/**
 * Coordinates GameEngine + BtManager + GyroscopeController for one BT game session.
 *
 * HOST role:
 *  - Runs physics via GameEngine using [scope]'s coroutine (~60 fps)
 *  - Reads gyro → hostPaddleX in engine
 *  - Reads incoming BtPacket.Input → clientPaddleX in engine
 *  - Sends BtPacket.State every 4 frames
 *  - Emits GAME_OVER event when score limit reached
 *
 * CLIENT role:
 *  - No physics engine (engine param should be null)
 *  - Reads gyro → sends BtPacket.Input every frame
 *  - Receives BtPacket.State → interpolates between prev/next state
 *  - Emits GAME_OVER when EVENT(GAME_OVER) received
 *
 * Both roles: emit Disconnected when BtConnectionState.ERROR detected.
 */
class GameRepository(
    private val btManager: BtManager,
    private val gyroController: GyroscopeController,
    private val engine: GameEngine?,       // non-null for HOST, null for CLIENT
    private val role: String,
    private val scope: CoroutineScope
) {
    private val _gameState = MutableStateFlow(GameState())
    val gameState: StateFlow<GameState> = _gameState.asStateFlow()

    private val _events = MutableSharedFlow<GameRepoEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<GameRepoEvent> = _events.asSharedFlow()

    @Volatile private var gameOverEmitted = false

    // CLIENT-side interpolation state (volatile — written by packet collector, read by render loop)
    @Volatile private var prevBtState: BtPacket.State? = null
    @Volatile private var nextBtState: BtPacket.State? = null
    @Volatile private var nextStateArrivalMs: Long = 0L

    fun start() {
        gyroController.reset()
        gyroController.register()
        watchConnectionState()
        when (role) {
            "HOST" -> startAsHost()
            "CLIENT" -> startAsClient()
        }
    }

    fun pause() {
        engine?.pause()
        btManager.send(BtPacket.Event(BtPacket.Event.PAUSE))
    }

    fun resume() {
        engine?.resume()
        btManager.send(BtPacket.Event(BtPacket.Event.RESUME))
    }

    fun stop() {
        btManager.send(BtPacket.Disconnect)
        // close() sets IDLE immediately → prevents subsequent ERROR from firing
        btManager.close()
        gyroController.unregister()
    }

    // -------------------------------------------------------------------------
    // HOST
    // -------------------------------------------------------------------------

    private fun startAsHost() {
        checkNotNull(engine) { "HOST mode requires a non-null GameEngine" }
        engine.reset()

        // Gyro → host paddle (collect on scope = main thread, engine access safe)
        scope.launch {
            gyroController.paddleX.collect { x ->
                engine.updateHostPaddle(x)
            }
        }

        // Incoming BT packets
        scope.launch {
            btManager.incomingPackets.collect { packet ->
                when (packet) {
                    is BtPacket.Input -> engine.updateClientPaddle(packet.paddleX)
                    is BtPacket.Event -> handleIncomingEvent(packet)
                    is BtPacket.Disconnect -> _events.tryEmit(GameRepoEvent.Disconnected)
                    else -> {}
                }
            }
        }

        // Host game loop
        scope.launch {
            var frameCount = 0
            var lastNanos = System.nanoTime()
            while (isActive) {
                delay(16L)
                val now = System.nanoTime()
                val dt = ((now - lastNanos) / 1_000_000_000f).coerceAtMost(0.05f)
                lastNanos = now

                val phase = engine.state.value.phase
                if (phase == GamePhase.PLAYING) {
                    engine.update(dt)
                    frameCount++
                    val state = engine.state.value
                    _gameState.value = state

                    // Send STATE every 4 frames (~15 Hz)
                    if (frameCount % 4 == 0) {
                        btManager.send(
                            BtPacket.State(
                                paddleHostX = state.hostPaddleX,
                                paddleClientX = state.clientPaddleX,
                                ballX = state.ballX,
                                ballY = state.ballY,
                                scoreHost = state.scoreHost,
                                scoreClient = state.scoreClient
                            )
                        )
                    }

                    if (state.phase == GamePhase.GAME_OVER) {
                        // Flush final score to client BEFORE signaling game over
                        btManager.send(
                            BtPacket.State(
                                paddleHostX = state.hostPaddleX,
                                paddleClientX = state.clientPaddleX,
                                ballX = state.ballX,
                                ballY = state.ballY,
                                scoreHost = state.scoreHost,
                                scoreClient = state.scoreClient
                            )
                        )
                        btManager.send(BtPacket.Event(BtPacket.Event.GAME_OVER))
                        gameOverEmitted = true
                        _events.tryEmit(
                            GameRepoEvent.GameOver(state.scoreHost, state.scoreClient, state.winner)
                        )
                    }
                } else {
                    // Paused — keep emitting current state so UI stays responsive
                    _gameState.value = engine.state.value
                    lastNanos = now
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // CLIENT
    // -------------------------------------------------------------------------

    private fun startAsClient() {
        // Incoming STATE packets
        scope.launch {
            btManager.incomingPackets.collect { packet ->
                when (packet) {
                    is BtPacket.State -> {
                        prevBtState = nextBtState
                        nextBtState = packet
                        nextStateArrivalMs = System.currentTimeMillis()
                    }
                    is BtPacket.Event -> handleIncomingEvent(packet)
                    is BtPacket.Disconnect -> _events.tryEmit(GameRepoEvent.Disconnected)
                    else -> {}
                }
            }
        }

        // Client render loop: interpolate + send INPUT
        scope.launch {
            while (isActive) {
                delay(16L)

                val gyroX = gyroController.paddleX.value

                // Send INPUT to host every frame
                btManager.send(BtPacket.Input(paddleX = gyroX))

                // Interpolate between prev and next for smooth rendering
                val next = nextBtState
                if (next != null) {
                    val prev = prevBtState
                    val elapsed = System.currentTimeMillis() - nextStateArrivalMs
                    val alpha = if (prev != null) (elapsed / 67f).coerceIn(0f, 1f) else 1f

                    val state = if (prev != null && alpha < 1f) {
                        GameState(
                            hostPaddleX = lerp(prev.paddleHostX, next.paddleHostX, alpha),
                            clientPaddleX = lerp(prev.paddleClientX, next.paddleClientX, alpha),
                            ballX = lerp(prev.ballX, next.ballX, alpha),
                            ballY = lerp(prev.ballY, next.ballY, alpha),
                            scoreHost = next.scoreHost,
                            scoreClient = next.scoreClient,
                            phase = GamePhase.PLAYING
                        )
                    } else {
                        GameState(
                            hostPaddleX = next.paddleHostX,
                            clientPaddleX = next.paddleClientX,
                            ballX = next.ballX,
                            ballY = next.ballY,
                            scoreHost = next.scoreHost,
                            scoreClient = next.scoreClient,
                            phase = GamePhase.PLAYING
                        )
                    }
                    _gameState.value = state
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Common helpers
    // -------------------------------------------------------------------------

    private fun watchConnectionState() {
        scope.launch {
            btManager.connectionState.collect { state ->
                if (state == BtConnectionState.ERROR && !gameOverEmitted) {
                    _events.tryEmit(GameRepoEvent.Disconnected)
                }
            }
        }
    }

    private fun handleIncomingEvent(packet: BtPacket.Event) {
        when (packet.name) {
            BtPacket.Event.PAUSE -> engine?.pause()
            BtPacket.Event.RESUME -> engine?.resume()
            BtPacket.Event.GAME_OVER -> {
                // CLIENT receives GAME_OVER from HOST
                val next = nextBtState
                if (next != null) {
                    val winner = if (next.scoreHost > next.scoreClient) Winner.HOST else Winner.CLIENT
                    gameOverEmitted = true
                    _events.tryEmit(
                        GameRepoEvent.GameOver(next.scoreHost, next.scoreClient, winner)
                    )
                }
            }
        }
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
