package com.example.pong.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    @Insert
    suspend fun insert(record: GameRecord)

    @Query("SELECT * FROM game_records ORDER BY playedAt DESC")
    fun getAll(): Flow<List<GameRecord>>
}
