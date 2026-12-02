package com.example

import com.example.data.localEpochDayAtMillis
import com.example.data.millisUntilNextLocalDay
import com.example.data.nextCleanupStreak
import com.example.data.visibleCleanupStreak
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.GregorianCalendar
import java.util.TimeZone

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
    private fun millisAt(
        zone: TimeZone,
        year: Int,
        monthZeroBased: Int,
        day: Int,
        hour: Int,
        minute: Int = 0
    ): Long {
        val calendar = GregorianCalendar(zone)
        calendar.clear()
        calendar.set(year, monthZeroBased, day, hour, minute)
        return calendar.timeInMillis
    }

    private fun <T> withDefaultZone(zoneId: String, block: () -> T): T {
        val original = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone(zoneId))
        return try {
            block()
        } finally {
            TimeZone.setDefault(original)
        }
    }

    @Test
    fun localEpochDay_crossesMidnightInEachTimezone() {
        withDefaultZone("Pacific/Kiritimati") {
            val zone = TimeZone.getDefault()
            val before = millisAt(zone, 2026, 11, 31, 23, 30)
            val after = millisAt(zone, 2027, 0, 1, 0, 30)
            assertEquals(localEpochDayAtMillis(before) + 1, localEpochDayAtMillis(after))
        }
        withDefaultZone("Pacific/Midway") {
            val zone = TimeZone.getDefault()
            val before = millisAt(zone, 2026, 11, 31, 23, 30)
            val after = millisAt(zone, 2027, 0, 1, 0, 30)
            assertEquals(localEpochDayAtMillis(before) + 1, localEpochDayAtMillis(after))
        }
    }

    @Test
    fun localEpochDay_sameInstantCanUseDifferentLocalDaysAcrossZones() {
        val instant = millisAt(TimeZone.getTimeZone("UTC"), 2027, 0, 2, 12)
        val kiritimatiDay = withDefaultZone("Pacific/Kiritimati") { localEpochDayAtMillis(instant) }
        val midwayDay = withDefaultZone("Pacific/Midway") { localEpochDayAtMillis(instant) }
        assertEquals(kiritimatiDay, midwayDay + 1)
    }

    @Test
    fun nextLocalDay_accountsForSpringForward() {
        withDefaultZone("America/New_York") {
            val zone = TimeZone.getDefault()
            val noonBeforeDst = millisAt(zone, 2024, 2, 10, 0, 30)
            val remaining = millisUntilNextLocalDay(noonBeforeDst)
            assertEquals((22 * 60 + 30) * 60 * 1000L, remaining)
        }
    }

}
