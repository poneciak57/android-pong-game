package com.example.pong.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GameDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: GameDao

    @Before
    fun setup() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        dao = db.gameDao()
    }

    @After
    fun teardown() = db.close()

    @Test
    fun insertAndQuery() = runTest {
        val record = GameRecord(
            playedAt = 1000L,
            myScore = 7,
            oppScore = 5,
            won = true,
            durationSeconds = 120,
            btDeviceName = "TestDevice"
        )
        dao.insert(record)

        val all = dao.getAll().first()
        assertEquals(1, all.size)
        with(all[0]) {
            assertEquals(7, myScore)
            assertEquals(5, oppScore)
            assertTrue(won)
            assertEquals("TestDevice", btDeviceName)
            assertEquals(120, durationSeconds)
        }
    }

    @Test
    fun resultsOrderedByNewest() = runTest {
        dao.insert(GameRecord(playedAt = 1000L, myScore = 1, oppScore = 0, won = true, durationSeconds = 10, btDeviceName = "A"))
        dao.insert(GameRecord(playedAt = 3000L, myScore = 3, oppScore = 0, won = true, durationSeconds = 30, btDeviceName = "C"))
        dao.insert(GameRecord(playedAt = 2000L, myScore = 2, oppScore = 0, won = false, durationSeconds = 20, btDeviceName = "B"))

        val all = dao.getAll().first()
        assertEquals(3, all.size)
        assertEquals(3000L, all[0].playedAt)
        assertEquals(2000L, all[1].playedAt)
        assertEquals(1000L, all[2].playedAt)
    }
}
