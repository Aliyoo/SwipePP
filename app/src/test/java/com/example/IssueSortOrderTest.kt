package com.example

import com.example.data.PhotoItemEntity
import com.example.ui.screens.issue.buildIssueContents
import com.example.ui.screens.issue.buildMonthFeature
import com.example.ui.theme.TimelineSortOrder
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

/** 目录和月特写跟随「最新优先 / 最早优先」；开篇图不随排序变。 */
class IssueSortOrderTest {

    private fun photo(id: Long, month: Int, day: Int, portrait: Boolean = true): PhotoItemEntity {
        val millis = Calendar.getInstance().apply { clear(); set(2026, month - 1, day, 12, 0) }.timeInMillis
        return PhotoItemEntity(
            id = id, year = 2026, month = month, day = day, takenAtMillis = millis,
            fileSizeBytes = 1_000L,
            widthPx = if (portrait) 3000 else 4000, heightPx = if (portrait) 4000 else 3000
        )
    }

    private val photos = listOf(
        photo(1, 5, 3), photo(2, 5, 12), photo(3, 7, 11), photo(4, 10, 18), photo(5, 10, 24), photo(6, 10, 21, portrait = false)
    )

    @Test fun contentsFollowTheSortSetting() {
        val newest = buildIssueContents(2026, photos, null, TimelineSortOrder.NEWEST_FIRST)
        assertEquals(listOf(10, 7, 5), newest.months.map { it.month })
        assertEquals("01", newest.months.first().page)
        val oldest = buildIssueContents(2026, photos, null, TimelineSortOrder.OLDEST_FIRST)
        assertEquals(listOf(5, 7, 10), oldest.months.map { it.month })
        assertEquals("01", oldest.months.first().page)
        // 开篇图不随排序变
        assertEquals(newest.cover?.id, oldest.cover?.id)
        assertEquals(5L, newest.cover?.id)
    }

    @Test fun monthFeatureFollowsTheSortSetting() {
        val newest = buildMonthFeature(2026, 10, photos, TimelineSortOrder.NEWEST_FIRST)
        val oldest = buildMonthFeature(2026, 10, photos, TimelineSortOrder.OLDEST_FIRST)
        assertEquals(newest.opener?.id, oldest.opener?.id)
        assertEquals(listOf(21, 18), newest.days.map { it.day })
        assertEquals(listOf(18, 21), oldest.days.map { it.day })
        assertEquals(listOf(1, 1), newest.days.map { it.count })
        assertEquals(listOf(1, 1), newest.days.map { it.photos.size })
    }
}
