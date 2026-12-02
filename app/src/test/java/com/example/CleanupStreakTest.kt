package com.example

import com.example.data.localEpochDayAtMillis
import com.example.data.millisUntilNextLocalDay
import com.example.data.nextCleanupStreak
import com.example.data.visibleCleanupStreak
import org.junit.Assert.assertEquals
import org.junit.Test

class CleanupStreakTest {
    @Test
    fun nextStreak_sameDayDoesNotDoubleCount() {
        assertEquals(4, nextCleanupStreak(currentStreak = 4, lastActivityEpochDay = 20L, todayEpochDay = 20L))
    }

    @Test
    fun nextStreak_consecutiveDayIncrements() {
        assertEquals(5, nextCleanupStreak(currentStreak = 4, lastActivityEpochDay = 19L, todayEpochDay = 20L))
    }

    @Test
    fun nextStreak_gapRestartsAtOne() {
        assertEquals(1, nextCleanupStreak(currentStreak = 9, lastActivityEpochDay = 10L, todayEpochDay = 20L))
        assertEquals(1, nextCleanupStreak(currentStreak = 9, lastActivityEpochDay = null, todayEpochDay = 20L))
    }

    @Test
    fun visibleStreak_survivesThroughYesterdayThenExpires() {
        assertEquals(3, visibleCleanupStreak(storedStreak = 3, lastActivityEpochDay = 19L, todayEpochDay = 20L))
        assertEquals(0, visibleCleanupStreak(storedStreak = 3, lastActivityEpochDay = 18L, todayEpochDay = 20L))
        assertEquals(0, visibleCleanupStreak(storedStreak = 3, lastActivityEpochDay = null, todayEpochDay = 20L))
    }

    @Test
    fun localEpochDay_isFiniteForCurrentTime() {
        assert(localEpochDayAtMillis(System.currentTimeMillis()) > 20_000L)
    }

    @Test
    fun millisUntilNextLocalDay_isPositiveAndWithinOneDay() {
        val millis = millisUntilNextLocalDay(System.currentTimeMillis())
        assert(millis >= 1_000L)
        assert(millis <= 86_400_000L)
    }
}
