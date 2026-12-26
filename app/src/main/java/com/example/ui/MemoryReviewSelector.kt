package com.example.ui

import com.example.data.MediaSubtype
import com.example.data.MediaType
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import java.util.Calendar
import kotlin.random.Random

enum class MemoryReviewMode(val prefKey: String) {
    RANDOM("random"),
    ON_THIS_DAY("on_this_day")
}

data class MemoryReviewExclusions(
    val blockedStartDateKey: Int? = null,
    val blockedEndDateKey: Int? = null,
    val excludeVideos: Boolean = false,
    val excludeScreenshots: Boolean = false,
    val excludeDocuments: Boolean = false
) {
    val hasBlockedDateRange: Boolean
        get() = blockedStartDateKey != null || blockedEndDateKey != null
}

fun PhotoItemEntity.isMemoryReviewBlocked(exclusions: MemoryReviewExclusions): Boolean {
    if (photoStatus == PhotoStatus.TRASHED) return true
    if (exclusions.excludeVideos && mediaType == MediaType.VIDEO.name) return true
    if (exclusions.excludeScreenshots && mediaSubtypeKind in setOf(
            MediaSubtype.SCREENSHOT,
            MediaSubtype.LONG_SCREENSHOT,
            MediaSubtype.SCREEN_RECORD
        )
    ) return true
    if (exclusions.excludeDocuments && mediaSubtypeKind == MediaSubtype.DOCUMENT) return true
    if (exclusions.hasBlockedDateRange) {
        val key = DateRangeFilter.encodeDateKey(year, month, day)
        val afterStart = exclusions.blockedStartDateKey == null || key >= exclusions.blockedStartDateKey
        val beforeEnd = exclusions.blockedEndDateKey == null || key <= exclusions.blockedEndDateKey
        if (afterStart && beforeEnd) return true
    }
    return false
}

/**
 * Selects a small low-pressure review queue. Random mode samples across the library; on-this-day
 * mode prefers prior-year media matching today's month/day and never pads with unrelated photos.
 */
fun selectMemoryReviewCandidates(
    photos: List<PhotoItemEntity>,
    mode: MemoryReviewMode,
    exclusions: MemoryReviewExclusions = MemoryReviewExclusions(),
    targetCount: Int = 24,
    randomSeed: Long = System.currentTimeMillis(),
    nowMillis: Long = System.currentTimeMillis(),
    reviewYear: Int? = null,
    priorityPhotoId: Long? = null
): List<PhotoItemEntity> {
    val eligible = photos.filter {
        (reviewYear == null || it.year == reviewYear) && !it.isMemoryReviewBlocked(exclusions)
    }
    if (eligible.isEmpty() || targetCount <= 0) return emptyList()

    val pool = when (mode) {
        MemoryReviewMode.RANDOM -> eligible
        MemoryReviewMode.ON_THIS_DAY -> {
            val today = Calendar.getInstance().apply { timeInMillis = nowMillis }
            val currentYear = today.get(Calendar.YEAR)
            val month = today.get(Calendar.MONTH) + 1
            val day = today.get(Calendar.DAY_OF_MONTH)
            eligible.filter { (reviewYear != null || it.year < currentYear) && it.month == month && it.day == day }
        }
    }
    if (pool.isEmpty()) return emptyList()
    val cap = targetCount.coerceIn(1, 30)
    val pinned = priorityPhotoId?.let { id -> pool.firstOrNull { it.id == id } }
    val selected = if (pinned != null) {
        listOf(pinned) + pool.filterNot { it.id == pinned.id }.shuffled(Random(randomSeed)).take(cap - 1)
    } else {
        pool.shuffled(Random(randomSeed)).take(cap)
    }
    if (mode == MemoryReviewMode.ON_THIS_DAY) {
        val byYear = selected.sortedWith(compareBy({ it.year }, { it.takenAtMillis }, { it.id }))
        // Start at the photo that was opened and wrap, so every year is still reached in order.
        val start = pinned?.let { byYear.indexOf(it) }?.coerceAtLeast(0) ?: 0
        return byYear.drop(start) + byYear.take(start)
    }
    // Annual rounds read as a timeline; stored rounds retain their original order.
    return if (reviewYear == null) selected else selected.sortedWith(
        compareBy({ it.month }, { it.day }, { it.takenAtMillis }, { it.id })
    )
}

/**
 * Verifies whether a persisted ON_THIS_DAY review session still matches the current calendar day.
 * Legacy sessions without a recorded sessionDateKey are treated as stale so they re-align immediately.
 */
internal fun isOnThisDaySessionFresh(
    mode: MemoryReviewMode,
    sessionDateKey: Int?,
    sessionIds: List<Long>,
    photosById: Map<Long, PhotoItemEntity>,
    todayYear: Int,
    todayMonth: Int,
    todayDay: Int
): Boolean {
    if (mode != MemoryReviewMode.ON_THIS_DAY) return true
    val todayDateKey = DateRangeFilter.encodeDateKey(todayYear, todayMonth, todayDay)
    if (sessionDateKey != todayDateKey) return false
    val resolved = sessionIds.mapNotNull { photosById[it] }
    return resolved.none { it.year >= todayYear || it.month != todayMonth || it.day != todayDay }
}

/** Keep the pre-scope session key for the global entry only. */
internal fun memoryReviewSessionPreferenceName(year: Int?): String =
    if (year == null) "memory_review" else "memory_review_year_$year"

/** Walk displayable IDs without changing the underlying review status. */
internal fun memoryReviewNeighbor(
    ids: List<Long>,
    from: Int,
    direction: Int,
    availableIds: Set<Long>,
    actedIds: Set<Long>
): Int? {
    require(direction == -1 || direction == 1)
    var index = from + direction
    while (index in ids.indices) {
        if (ids[index] in availableIds && ids[index] !in actedIds) return index
        index += direction
    }
    return null
}
