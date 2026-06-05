package com.example.pong.repository

import com.example.pong.db.GameDao
import com.example.pong.db.GameRecord
import kotlinx.coroutines.flow.Flow

class StatsRepository(private val dao: GameDao) {
    fun getAll(): Flow<List<GameRecord>> = dao.getAll()

    suspend fun saveGame(record: GameRecord) = dao.insert(record)
}
