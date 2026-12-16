package com.example.data

internal fun nextCleanupStreak(
    currentStreak: Int,
    lastActivityEpochDay: Long?,
    todayEpochDay: Long
): Int = when (lastActivityEpochDay) {
    todayEpochDay -> currentStreak.coerceAtLeast(1)
    todayEpochDay - 1L -> currentStreak.coerceAtLeast(0) + 1
    else -> 1
}

internal fun visibleCleanupStreak(
    storedStreak: Int,
    lastActivityEpochDay: Long?,
    todayEpochDay: Long
): Int = when (lastActivityEpochDay) {
    todayEpochDay, todayEpochDay - 1L -> storedStreak.coerceAtLeast(0)
    else -> 0
}

private const val MILLIS_PER_DAY = 86_400_000L

private fun localMidnightCalendar(nowMillis: Long): java.util.GregorianCalendar {
    val calendar = java.util.GregorianCalendar(java.util.TimeZone.getDefault())
    calendar.timeInMillis = nowMillis
    calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
    calendar.set(java.util.Calendar.MINUTE, 0)
    calendar.set(java.util.Calendar.SECOND, 0)
    calendar.set(java.util.Calendar.MILLISECOND, 0)
    return calendar
}

internal fun localEpochDayAtMillis(nowMillis: Long): Long {
    val calendar = localMidnightCalendar(nowMillis)
    val midnightMillis = calendar.timeInMillis
    val zoneOffsetAtMidnight = calendar.timeZone.getOffset(midnightMillis)
    return Math.floorDiv(midnightMillis + zoneOffsetAtMidnight, MILLIS_PER_DAY)
}

internal fun millisUntilNextLocalDay(nowMillis: Long): Long {
    val calendar = localMidnightCalendar(nowMillis)
    calendar.add(java.util.Calendar.DAY_OF_YEAR, 1)
    return (calendar.timeInMillis - nowMillis).coerceAtLeast(1_000L)
}
