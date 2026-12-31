package com.example.ui

import android.content.Context
import com.example.data.MediaSubtype
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.TodayImpressionEntity
import com.example.data.smarttag.SmartCategory
import com.example.data.smarttag.smartCategories
import com.example.data.textindex.PhotoTextSearchProcessor
import java.util.Calendar
import kotlin.math.abs
import kotlin.random.Random

data class CalendarDay(val year: Int, val month: Int, val day: Int) {
    /** Days since the epoch (1970-01-01), independent of the device zone and without allocations. */
    fun epochDay(): Long {
        val y = year.toLong() - if (month <= 2) 1L else 0L
        val era = (if (y >= 0L) y else y - 399L) / 400L
        val yoe = y - era * 400L
        val m = month.toLong()
        val doy = (153L * (m + if (m > 2L) -3L else 9L) + 2L) / 5L + day.toLong() - 1L
        val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
        return era * 146_097L + doe - 719_468L
    }

    companion object {
        fun today(): CalendarDay = Calendar.getInstance().run {
            CalendarDay(get(Calendar.YEAR), get(Calendar.MONTH) + 1, get(Calendar.DAY_OF_MONTH))
        }

        /** Inverse of [epochDay], converting days since 1970-01-01 back to a calendar date without allocations. */
        fun fromEpochDay(epochDay: Long): CalendarDay {
            val z = epochDay + 719_468L
            val era = (if (z >= 0L) z else z - 146_096L) / 146_097L
            val doe = z - era * 146_097L
            val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
            val y = yoe + era * 400L
            val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
            val mp = (5L * doy + 2L) / 153L
            val d = doy - (153L * mp + 2L) / 5L + 1L
            val m = mp + if (mp < 10L) 3L else -9L
            val year = y + if (m <= 2L) 1L else 0L
            return CalendarDay(year.toInt(), m.toInt(), d.toInt())
        }
    }
}

/** True only when a photo is unreviewed and not favorited, so Today tidy actions never trash protected memories. */
fun PhotoItemEntity.isTidyRemovable(): Boolean =
    photoStatus == PhotoStatus.UNREVIEWED && !isFavorite

enum class TodayEditionKind { NEAR_DAYS, SAME_MONTH, LATEST }

data class TodayPick(
    val year: Int,
    val days: Map<Int, List<PhotoItemEntity>>,
    val defaultOffset: Int,
    val seen: Set<Long> = emptySet()
) {
    fun photoAt(offset: Int): PhotoItemEntity {
        val pool = days[offset].orEmpty()
        .ifEmpty { days[defaultOffset].orEmpty() }
        .ifEmpty { days.values.flatten() }
        return pool.filterNot { it.id in seen }.maxWithOrNull(::compareBest)
            ?: pool.maxWith(::compareBest)
    }
    val photo: PhotoItemEntity get() = photoAt(defaultOffset)
}

data class TodayEdition(val kind: TodayEditionKind, val picks: List<TodayPick>, val totalCount: Int) {
    val photos: List<PhotoItemEntity> get() = picks.map { it.photo }
}

enum class ReunionKind { SCENE, PLACE, CHANCE }

data class TodayReunion(
    val kind: ReunionKind,
    val themeKey: String,
    val category: SmartCategory?,
    val place: String?,
    val photos: List<PhotoItemEntity>
)

enum class TidyKind { BURST, OLD_SCREENSHOTS }

data class TodayTidy(
    val kind: TidyKind,
    val keep: PhotoItemEntity?,
    val candidates: List<PhotoItemEntity>,
    val year: Int,
    val month: Int
)

data class TodayIssue(val near: TodayEdition?, val reunion: TodayReunion?, val tidy: TodayTidy?) {
    val isEmpty: Boolean get() = near == null && reunion == null && tidy == null
}

enum class TodayLine { NEAR, REUNION, TIDY }

data class TodayHistory(
    val nearSeen: Set<Long> = emptySet(),
    val reunionLastShown: Map<Long, Long> = emptyMap(),
    val reunionShownToday: Set<Long> = emptySet(),
    val tidySnoozed: Set<Long> = emptySet(),
    val offerTidy: Boolean = true
) {
    companion object {
        fun from(
            rows: List<TodayImpressionEntity>,
            todayEpochDay: Long,
            offerTidy: Boolean
        ): TodayHistory {
            val nearSeen = rows.asSequence()
                .filter {
                    it.line == TodayLine.NEAR.name &&
                        it.lastShownEpochDay >= todayEpochDay - 7L &&
                        it.lastShownEpochDay < todayEpochDay
                }
                .map { it.photoId }
                .toSet()
            val reunionRows = rows.filter { it.line == TodayLine.REUNION.name }
            val reunionLastShown = reunionRows.asSequence()
                .filter { it.lastShownEpochDay < todayEpochDay }
                .associate { it.photoId to it.lastShownEpochDay }
            val reunionShownToday = reunionRows.asSequence()
                .filter { it.lastShownEpochDay == todayEpochDay }
                .map { it.photoId }
                .toSet()
            val tidySnoozed = rows.asSequence()
                .filter {
                    it.line == TodayLine.TIDY.name &&
                        it.lastShownEpochDay < todayEpochDay &&
                        it.shownDays >= 3 &&
                        todayEpochDay - it.lastShownEpochDay < 30L
                }
                .map { it.photoId }
                .toSet()
            return TodayHistory(nearSeen, reunionLastShown, reunionShownToday, tidySnoozed, offerTidy)
        }
    }
}

object TodayCurator {
    private const val DAY_MILLIS = 86_400_000L
    private const val NEAR_RADIUS_DAYS = 3L
    private const val REUNION_MIN_AGE_DAYS = 30L
    private const val OLD_SCREENSHOT_AGE_DAYS = 90L
    private val reunionCategories = setOf(
        SmartCategory.FOOD, SmartCategory.DRINK, SmartCategory.PET, SmartCategory.ANIMAL,
        SmartCategory.NATURE, SmartCategory.WATER, SmartCategory.SNOW, SmartCategory.SUNSET,
        SmartCategory.SKY, SmartCategory.CITY, SmartCategory.NIGHT, SmartCategory.FLOWER,
        SmartCategory.LANDMARK, SmartCategory.SPORT, SmartCategory.ART, SmartCategory.VEHICLE
    )

    fun issue(
        photos: List<PhotoItemEntity>,
        today: CalendarDay,
        nowMillis: Long,
        exclusions: MemoryReviewExclusions = MemoryReviewExclusions(),
        shuffle: Int = 0,
        mutedThemes: Set<String> = emptySet(),
        history: TodayHistory = TodayHistory()
    ): TodayIssue {
        val near = curate(photos, today, exclusions, history.nearSeen)
        val excluded = near?.picks.orEmpty().flatMap { it.days.values.flatten() }.mapTo(mutableSetOf()) { it.id }
        val todayEpochDay = today.epochDay()
        val shownToday = if (shuffle > 0) history.reunionShownToday else emptySet()
        val reunionBlocks = listOf(
            history.reunionLastShown.filterValues { todayEpochDay - it <= 90L }.keys + shownToday,
            history.reunionLastShown.filterValues { todayEpochDay - it <= 30L }.keys + shownToday,
            emptySet()
        )
        val reunion = reunionBlocks.firstNotNullOfOrNull { blockedIds ->
            reunion(
                photos = photos,
                today = today,
                nowMillis = nowMillis,
                exclusions = exclusions,
                excludeIds = excluded,
                shuffle = shuffle,
                mutedThemes = mutedThemes,
                extraBlockedIds = blockedIds
            )
        }
        return TodayIssue(
            near = near,
            reunion = reunion,
            tidy = if (history.offerTidy) tidy(photos, nowMillis, history.tidySnoozed) else null
        )
    }

    fun curate(
        photos: List<PhotoItemEntity>,
        today: CalendarDay,
        exclusions: MemoryReviewExclusions = MemoryReviewExclusions(),
        seen: Set<Long> = emptySet()
    ): TodayEdition? {
        val eligible = photos.filter(::isLive).filter {
            !it.isMemoryReviewBlocked(exclusions) && !YearbookCoverCurator.isLikelyScreenshotOrUtility(it)
        }

        val anniversaryDays = mutableMapOf<Int, MutableMap<Int, MutableList<PhotoItemEntity>>>()
        eligible.forEach { photo ->
            val taken = CalendarDay(photo.year, photo.month, photo.day).epochDay()
            var bestYear = Int.MIN_VALUE
            var bestTarget = 0L
            var bestDiff = Long.MAX_VALUE
            for (year in photo.year - 1..photo.year + 1) {
                if (year >= today.year) continue
                val target = CalendarDay(year, today.month, today.day).epochDay()
                val diff = abs(taken - target)
                if (diff < bestDiff || (diff == bestDiff && target < bestTarget)) {
                    bestDiff = diff
                    bestTarget = target
                    bestYear = year
                }
            }
            if (bestYear == Int.MIN_VALUE) return@forEach
            val offset = (taken - bestTarget).toInt()
            if (abs(offset.toLong()) <= NEAR_RADIUS_DAYS) {
                anniversaryDays.getOrPut(bestYear) { mutableMapOf() }
                    .getOrPut(offset) { mutableListOf() }.add(photo)
            }
        }
        if (anniversaryDays.isNotEmpty()) {
            val picks = anniversaryDays.toSortedMap().map { (year, days) ->
                val frozenDays = days.mapValues { (_, pool) -> pool.sortedBy { it.id } }
                val unseenOffsets = frozenDays.filterValues { pool -> pool.any { it.id !in seen } }.keys
                val defaultOffset = (unseenOffsets.ifEmpty { frozenDays.keys })
                    .minWith(compareBy<Int>({ abs(it) }, { it }))
                TodayPick(year, frozenDays, defaultOffset, seen)
            }
            return TodayEdition(TodayEditionKind.NEAR_DAYS, picks, picks.sumOf { pick -> pick.days.values.sumOf { it.size } })
        }

        val sameMonth = eligible.filter { it.year < today.year && it.month == today.month }
        sameMonth.edition(TodayEditionKind.SAME_MONTH, seen)?.let { return it }

        val latest = eligible.maxByOrNull { it.takenAtMillis } ?: return null
        val latestDay = eligible.filter {
            it.year == latest.year && it.month == latest.month && it.day == latest.day
        }
        return TodayEdition(
            TodayEditionKind.LATEST,
            listOf(TodayPick(latest.year, mapOf(0 to latestDay), 0, seen)),
            latestDay.size
        )
    }

    fun reunion(
        photos: List<PhotoItemEntity>,
        today: CalendarDay,
        nowMillis: Long,
        exclusions: MemoryReviewExclusions,
        excludeIds: Set<Long>,
        shuffle: Int,
        mutedThemes: Set<String>,
        extraBlockedIds: Set<Long> = emptySet()
    ): TodayReunion? {
        val eligible = photos.filter { photo ->
            isLive(photo) &&
                photo.takenAtMillis < nowMillis - REUNION_MIN_AGE_DAYS * DAY_MILLIS &&
                !photo.isMemoryReviewBlocked(exclusions) &&
                !YearbookCoverCurator.isLikelyScreenshotOrUtility(photo) &&
                !photo.isVideo &&
                photo.mediaSubtypeKind in setOf(MediaSubtype.STANDARD, MediaSubtype.CAMERA) &&
                photo.id !in excludeIds &&
                photo.id !in extraBlockedIds
        }
        val days = eligible.groupBy { it.year to it.month to it.day }
        if (days.size < 3) return null

        val perDayBest = days.mapValues { (_, pool) -> pool.maxWith(::compareBest) }
        val byTheme = linkedMapOf<String, MutableList<PhotoItemEntity>>()
        eligible.forEach { photo ->
            photo.smartCategories().filter { it in reunionCategories }.forEach { category ->
                byTheme.getOrPut("scene:${category.key}") { mutableListOf() }.add(photo)
            }
            photo.locationName?.trim()?.takeIf(String::isNotEmpty)?.let { place ->
                byTheme.getOrPut("place:$place") { mutableListOf() }.add(photo)
            }
        }
        val validThemes = byTheme.mapNotNull { (key, pool) ->
            if (key in mutedThemes) return@mapNotNull null
            val bestByDate = pool.groupBy { Triple(it.year, it.month, it.day) }
                .mapValues { (_, sameDate) -> sameDate.maxWith(::compareBest) }
            if (bestByDate.size < 3 || bestByDate.keys.map { it.first }.distinct().size < 2) null
            else key to bestByDate.values.sortedWith(compareBy({ it.takenAtMillis }, { it.id }))
        }.sortedBy { it.first }

        val random = Random(today.epochDay() * 31 + shuffle)
        val selectedTheme = validThemes.takeIf { it.isNotEmpty() }?.get(random.nextInt(validThemes.size))
        if (selectedTheme != null) {
            val (key, themePhotos) = selectedTheme
            val result = pickAcrossYears(themePhotos, random, 5)
            val category = key.takeIf { it.startsWith("scene:") }
                ?.substringAfter("scene:")?.let(SmartCategory::fromKey)
            val place = key.takeIf { it.startsWith("place:") }?.substringAfter("place:")
            return TodayReunion(ReunionKind.SCENE.takeIf { category != null } ?: ReunionKind.PLACE, key, category, place, result)
        }

        return TodayReunion(
            ReunionKind.CHANCE,
            "chance",
            null,
            null,
            pickAcrossYears(perDayBest.values.toList(), random, 4)
        )
    }

    fun tidy(
        photos: List<PhotoItemEntity>,
        nowMillis: Long,
        snoozed: Set<Long> = emptySet()
    ): TodayTidy? {
        val live = photos.filter(::isLive)
        val burst = live.filter { it.burstGroupId != null }
            .groupBy { it.burstGroupId }
            .mapNotNull { (_, group) ->
                val keep = group.maxWithOrNull(
                    compareBy<PhotoItemEntity>({ it.bestInStackUserPinned }, { it.isBestInStack })
                    .thenBy { it.qualityScore }
                        .thenBy { it.id }
                ) ?: return@mapNotNull null
                val candidates = group.filter {
                    it.id != keep.id && it.id !in snoozed && it.isTidyRemovable()
                }
                if (candidates.isEmpty()) null else keep to candidates
            }
        if (burst.isNotEmpty()) {
            val (keep, candidates) = burst.maxWith(
                compareBy<Pair<PhotoItemEntity, List<PhotoItemEntity>>>({ pair -> pair.second.sumOf { it.fileSizeBytes } })
                    .thenBy { pair -> pair.second.maxOfOrNull { it.takenAtMillis } ?: Long.MIN_VALUE }
            )
            return TodayTidy(TidyKind.BURST, keep, candidates, keep.year, keep.month)
        }

        val cutoff = nowMillis - OLD_SCREENSHOT_AGE_DAYS * DAY_MILLIS
        val screenshots = live.filter {
            it.mediaSubtypeKind in setOf(MediaSubtype.SCREENSHOT, MediaSubtype.LONG_SCREENSHOT) &&
                it.takenAtMillis < cutoff &&
                it.isTidyRemovable() &&
                it.id !in snoozed &&
                it.ocrReceiptScore < PhotoTextSearchProcessor.RECEIPT_DOCUMENT_THRESHOLD &&
                SmartCategory.DOCUMENT !in it.smartCategories()
        }
        val selectedMonth = screenshots.groupBy { it.year to it.month }.entries
            .sortedWith(compareByDescending<Map.Entry<Pair<Int, Int>, List<PhotoItemEntity>>> { it.value.size }
                .thenBy { it.key.first }.thenBy { it.key.second })
            .firstOrNull() ?: return null
        val oldestFirst = selectedMonth.value.sortedWith(compareBy({ it.takenAtMillis }, { it.id })).take(12)
        return TodayTidy(TidyKind.OLD_SCREENSHOTS, null, oldestFirst, selectedMonth.key.first, selectedMonth.key.second)
    }

    private fun List<PhotoItemEntity>.edition(kind: TodayEditionKind, seen: Set<Long>): TodayEdition? {
        if (isEmpty()) return null
        val picks = groupBy { it.year }.toSortedMap().map { (year, pool) ->
            TodayPick(year, mapOf(0 to pool.sortedBy { it.id }), 0, seen)
        }
        return TodayEdition(kind, picks, size)
    }

    private fun isLive(photo: PhotoItemEntity): Boolean =
        photo.photoStatus != PhotoStatus.TRASHED && photo.photoStatus != PhotoStatus.PURGED

    private fun pickAcrossYears(photos: List<PhotoItemEntity>, random: Random, limit: Int): List<PhotoItemEntity> {
        val stablePhotos = photos.sortedWith(compareBy({ it.takenAtMillis }, { it.id }))
        val byYear = stablePhotos.groupBy { it.year }
        val selected = byYear.keys.sorted().shuffled(random).mapNotNull { year ->
            byYear.getValue(year).shuffled(random).firstOrNull()
        }.take(limit).toMutableList()
        if (selected.size < limit) {
            val selectedIds = selected.mapTo(mutableSetOf()) { it.id }
            val remaining = stablePhotos.filterNot { it.id in selectedIds }
            selected += remaining.shuffled(random).take(limit - selected.size)
        }
        return selected.sortedBy { it.takenAtMillis }
    }
}

class TodayPreferences(context: Context) {
    private val preferences = context.getSharedPreferences("today_prefs", Context.MODE_PRIVATE)

    fun recordTidyShown(day: Long) {
        val lastShown = preferences.getLong(KEY_TIDY_LAST_SHOWN_DAY, NO_EPOCH_DAY)
        if (lastShown == day) return
        val lastAction = preferences.getLong(KEY_TIDY_LAST_ACTION_DAY, NO_EPOCH_DAY)
        val streak = preferences.getInt(KEY_TIDY_IGNORED_STREAK, 0)
        preferences.edit()
            .putLong(KEY_TIDY_LAST_SHOWN_DAY, day)
            .putInt(
                KEY_TIDY_IGNORED_STREAK,
                if (lastShown != NO_EPOCH_DAY && lastAction < lastShown) streak + 1 else streak
            )
            .apply()
    }

    fun recordTidyAction(day: Long) {
        preferences.edit()
            .putInt(KEY_TIDY_IGNORED_STREAK, 0)
            .putLong(KEY_TIDY_LAST_ACTION_DAY, day)
            .apply()
    }

    fun offerTidy(day: Long): Boolean {
        val lastShown = preferences.getLong(KEY_TIDY_LAST_SHOWN_DAY, NO_EPOCH_DAY)
        if (lastShown == day) return true
        val streak = preferences.getInt(KEY_TIDY_IGNORED_STREAK, 0)
        return when {
            streak < 3 -> true
            streak < 6 -> day - lastShown >= 3L
            else -> day - lastShown >= 7L
        }
    }

    fun mutedThemes(nowMillis: Long): Set<String> {
        val cutoff = nowMillis - 90L * 86_400_000L
        return preferences.getStringSet(KEY_MUTED_THEMES, emptySet()).orEmpty().mapNotNull { entry ->
            val split = entry.lastIndexOf('|')
            if (split <= 0) return@mapNotNull null
            val key = entry.substring(0, split)
            val timestamp = entry.substring(split + 1).toLongOrNull() ?: return@mapNotNull null
            key.takeIf { key != "chance" && timestamp in cutoff..nowMillis }
        }.toSet()
    }

    fun mute(themeKey: String, nowMillis: Long) {
        if (themeKey == "chance") return
        val updated = preferences.getStringSet(KEY_MUTED_THEMES, emptySet()).orEmpty()
            .filterNot { it.substringBeforeLast('|', "") == themeKey }
            .toMutableSet()
            .apply { add("$themeKey|$nowMillis") }
        preferences.edit().putStringSet(KEY_MUTED_THEMES, updated).apply()
    }

    fun recordIssueRead(day: CalendarDay): Int {
        val monthPrefix = "%04d-%02d-".format(day.year, day.month)
        val entry = "%04d-%02d-%02d".format(day.year, day.month, day.day)
        val current = preferences.getStringSet(KEY_READ_DAYS, emptySet()).orEmpty()
            .filter { it.startsWith(monthPrefix) }
            .toMutableSet()
            .apply { add(entry) }
        preferences.edit().putStringSet(KEY_READ_DAYS, current).apply()
        return current.size
    }

    fun hasReadIssue(day: CalendarDay): Boolean {
        val entry = "%04d-%02d-%02d".format(day.year, day.month, day.day)
        return entry in preferences.getStringSet(KEY_READ_DAYS, emptySet()).orEmpty()
    }

    fun monthlyIssuesReadCount(day: CalendarDay): Int {
        val monthPrefix = "%04d-%02d-".format(day.year, day.month)
        return preferences.getStringSet(KEY_READ_DAYS, emptySet()).orEmpty()
            .count { it.startsWith(monthPrefix) }
            .coerceAtLeast(1)
    }

    private companion object {
        const val KEY_MUTED_THEMES = "muted_themes"
        const val KEY_TIDY_IGNORED_STREAK = "tidy_ignored_streak"
        const val KEY_TIDY_LAST_SHOWN_DAY = "tidy_last_shown_day"
        const val KEY_TIDY_LAST_ACTION_DAY = "tidy_last_action_day"
        const val KEY_READ_DAYS = "today_read_days"
        const val NO_EPOCH_DAY = Long.MIN_VALUE
    }
}

private fun compareBest(first: PhotoItemEntity, second: PhotoItemEntity): Int =
    compareValuesBy(first, second, YearbookCoverCurator::scoreCoverCandidate, { it.takenAtMillis }, { it.id })
