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

internal fun localEpochDayAtMillis(nowMillis: Long): Long =
    java.time.Instant.ofEpochMilli(nowMillis)
        .atZone(java.time.ZoneId.systemDefault())
        .toLocalDate()
        .toEpochDay()

internal fun millisUntilNextLocalDay(nowMillis: Long): Long {
    val zone = java.time.ZoneId.systemDefault()
    val now = java.time.Instant.ofEpochMilli(nowMillis).atZone(zone)
    val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay(zone)
    return java.time.Duration.between(now, nextMidnight).toMillis().coerceAtLeast(1_000L)
}
