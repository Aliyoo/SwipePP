package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.FlipYearDatabase
import com.example.data.TodayImpressionEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TodayImpressionsRobolectricTest {
    private lateinit var db: FlipYearDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            FlipYearDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun recordImpressionsIsIdempotentWithinDayAndIncrementsAcrossDays() = runTest {
        val dao = db.flipYearDao()
        dao.recordTodayImpressions("NEAR", listOf(7L), 100L)
        val first = TodayImpressionEntity(7L, "NEAR", 100L, 100L, 1)
        assertEquals(first, dao.getTodayImpressionsSince(100L).single())

        dao.recordTodayImpressions("NEAR", listOf(7L), 100L)
        assertEquals(first, dao.getTodayImpressionsSince(100L).single())

        dao.recordTodayImpressions("NEAR", listOf(7L), 101L)
        assertEquals(TodayImpressionEntity(7L, "NEAR", 100L, 101L, 2), dao.getTodayImpressionsSince(101L).single())
    }
}
