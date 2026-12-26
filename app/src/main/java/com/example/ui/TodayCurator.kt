package com.example.ui

import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

data class CalendarDay(val year: Int, val month: Int, val day: Int) {
    /** Days since the epoch, independent of the device zone. */
    fun epochDay(): Long = Calendar.getInstance(TimeZone.getTimeZone("UTC")).run {
        clear()
        set(year, month - 1, day)
        timeInMillis.floorDiv(86_400_000L)
    }

    companion object {
        fun today(): CalendarDay = Calendar.getInstance().run {
            CalendarDay(get(Calendar.YEAR), get(Calendar.MONTH) + 1, get(Calendar.DAY_OF_MONTH))
        }
    }
}

enum class TodayEditionKind { ON_THIS_DAY, SAME_WEEK, SAME_MONTH, LATEST }

/** One photo per year, oldest first. [totalCount] is every photo behind the edition. */
data class TodayEdition(
    val kind: TodayEditionKind,
    val photos: List<PhotoItemEntity>,
    val totalCount: Int
)

object TodayCurator {
    private const val WEEK_RADIUS_DAYS = 3L

    /** Widens from the exact day to the same week, the same month, and finally the latest good photo. */
    fun curate(
        photos: List<PhotoItemEntity>,
        today: CalendarDay,
        exclusions: MemoryReviewExclusions = MemoryReviewExclusions()
    ): TodayEdition? {
        val eligible = photos.filter {
            it.photoStatus != PhotoStatus.TRASHED && it.photoStatus != PhotoStatus.PURGED &&
                !it.isMemoryReviewBlocked(exclusions) &&
                !YearbookCoverCurator.isLikelyScreenshotOrUtility(it)
        }
        val past = eligible.filter { it.year < today.year }

        fun edition(kind: TodayEditionKind, pool: List<PhotoItemEntity>): TodayEdition? {
            if (pool.isEmpty()) return null
            val picks = pool.groupBy { it.year }.toSortedMap().values.map(::best)
            return TodayEdition(kind, picks, pool.size)
        }

        return edition(
            TodayEditionKind.ON_THIS_DAY,
            past.filter { it.month == today.month && it.day == today.day }
        ) ?: edition(
            TodayEditionKind.SAME_WEEK,
            past.filter { it.isWithinWeekOf(today) }
        ) ?: edition(
            TodayEditionKind.SAME_MONTH,
            past.filter { it.month == today.month }
        ) ?: eligible.maxByOrNull { it.takenAtMillis }?.let { latest ->
            val sameDay = eligible.filter {
                it.year == latest.year && it.month == latest.month && it.day == latest.day
            }
            TodayEdition(TodayEditionKind.LATEST, listOf(best(sameDay)), sameDay.size)
        }
    }

    private fun best(pool: List<PhotoItemEntity>): PhotoItemEntity = pool.maxWith(
        compareBy({ YearbookCoverCurator.scoreCoverCandidate(it) }, { it.takenAtMillis }, { it.id })
    )

    /** Measured against the anniversary in the neighbouring years so late December meets early January. */
    private fun PhotoItemEntity.isWithinWeekOf(today: CalendarDay): Boolean {
        val taken = CalendarDay(year, month, day).epochDay()
        return (year - 1..year + 1).any { anniversaryYear ->
            anniversaryYear < today.year &&
                abs(taken - today.copy(year = anniversaryYear).epochDay()) <= WEEK_RADIUS_DAYS
        }
    }
}
