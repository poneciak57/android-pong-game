package com.example.pong.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "game_records")
data class GameRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playedAt: Long,
    val myScore: Int,
    val oppScore: Int,
    val won: Boolean,
    val durationSeconds: Int,
    val btDeviceName: String
)
