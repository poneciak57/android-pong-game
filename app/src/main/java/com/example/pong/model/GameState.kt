package com.example.pong.model

data class GameState(
    val ballX: Float = 0.5f,
    val ballY: Float = 0.5f,
    val hostPaddleX: Float = 0.425f,
    val clientPaddleX: Float = 0.425f,
    val scoreHost: Int = 0,
    val scoreClient: Int = 0,
    val phase: GamePhase = GamePhase.IDLE,
    val winner: Winner = Winner.NONE
)

enum class GamePhase { IDLE, PLAYING, PAUSED, GAME_OVER }

enum class Winner { NONE, HOST, CLIENT }
