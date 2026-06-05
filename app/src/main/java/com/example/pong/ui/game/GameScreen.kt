package com.example.pong.ui.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.pong.engine.GameEngine
import com.example.pong.model.GamePhase

@Composable
fun GameScreen(
    role: String,
    onGameOver: (scoreHost: Int, scoreClient: Int, winner: String) -> Unit,
    onDisconnected: () -> Unit,
    vm: GameViewModel = viewModel()
) {
    val gameState by vm.gameState.collectAsState()
    var showPause by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        vm.startGame(role)
        vm.navEvents.collect { event ->
            when (event) {
                is GameNavEvent.GameOver ->
                    onGameOver(event.scoreHost, event.scoreClient, event.winner)
                is GameNavEvent.Quit ->
                    onGameOver(gameState.scoreHost, gameState.scoreClient, "HOST")
                is GameNavEvent.Disconnected ->
                    onDisconnected()
            }
        }
    }

    // Perspective: CLIENT sees own paddle at bottom, opponent at top, ball Y flipped
    val isClient = role == "CLIENT"
    val displayBallY = if (isClient) 1f - gameState.ballY else gameState.ballY
    val myPaddleX = if (isClient) gameState.clientPaddleX else gameState.hostPaddleX
    val opponentPaddleX = if (isClient) gameState.hostPaddleX else gameState.clientPaddleX
    val myScore = if (isClient) gameState.scoreClient else gameState.scoreHost
    val opponentScore = if (isClient) gameState.scoreHost else gameState.scoreClient

    // Touch input only active in LOCAL mode (gyroscope handles HOST/CLIENT)
    val touchModifier = if (role == "LOCAL") {
        Modifier.pointerInput(Unit) {
            detectDragGestures { change, _ ->
                change.consume()
                val normalizedX = change.position.x / size.width.toFloat()
                vm.updateHostPaddle(normalizedX)
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(touchModifier)
        ) {
            val w = size.width
            val h = size.height

            // Center line
            drawLine(
                color = Color.Gray,
                start = Offset(0f, h / 2f),
                end = Offset(w, h / 2f),
                strokeWidth = 2f
            )

            // Opponent paddle (top)
            drawRect(
                color = Color.White,
                topLeft = Offset(
                    x = opponentPaddleX * w,
                    y = GameEngine.CLIENT_PADDLE_Y * h
                ),
                size = Size(GameEngine.PADDLE_WIDTH * w, GameEngine.PADDLE_HEIGHT * h)
            )

            // My paddle (bottom)
            drawRect(
                color = Color.White,
                topLeft = Offset(
                    x = myPaddleX * w,
                    y = GameEngine.HOST_PADDLE_Y * h
                ),
                size = Size(GameEngine.PADDLE_WIDTH * w, GameEngine.PADDLE_HEIGHT * h)
            )

            // Ball
            drawCircle(
                color = Color.White,
                radius = GameEngine.BALL_RADIUS * minOf(w, h),
                center = Offset(gameState.ballX * w, displayBallY * h)
            )
        }

        // HUD — score: opponent top : me bottom (standard Pong display)
        Text(
            text = "$opponentScore  :  $myScore",
            fontSize = 28.sp,
            color = Color.White,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 8.dp)
        )

        // Pause button
        Text(
            text = "⏸",
            fontSize = 22.sp,
            color = Color.White.copy(alpha = 0.6f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) {
                    if (gameState.phase == GamePhase.PLAYING) {
                        vm.pause()
                        showPause = true
                    }
                }
        )

        if (showPause) {
            PauseDialog(
                onResume = {
                    showPause = false
                    vm.resume()
                },
                onQuit = {
                    showPause = false
                    vm.quit()
                }
            )
        }
    }
}
