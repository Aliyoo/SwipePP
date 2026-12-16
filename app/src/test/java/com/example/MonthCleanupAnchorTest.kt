package com.example

import com.example.data.PhotoItemEntity
import com.example.ui.CleanupCardItem
import com.example.ui.domain.monthCleanupStartCard
import com.example.ui.domain.rotateMonthCleanupAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MonthCleanupAnchorTest {
    private fun photo(id: Long, day: Int) = PhotoItemEntity(
        id = id, year = 2026, month = 10, day = day, takenAtMillis = id,
        widthPx = 100, heightPx = 120, fileSizeBytes = 10
    )

    @Test fun dayStartsInsideFullMonthAndWrapsToEarlierPendingCards() {
        val cards = listOf(26, 21, 12, 3).map { CleanupCardItem.SinglePhoto(photo(it.toLong(), it)) }
        val start = monthCleanupStartCard(cards, 12)
        val ordered = rotateMonthCleanupAt(cards, start) { it.stableKey }
        assertEquals(listOf(12, 3, 26, 21), ordered.map { it.primaryPhoto.day })
        assertEquals(cards.map { it.stableKey }.toSet(), ordered.map { it.stableKey }.toSet())
        assertEquals(cards, rotateMonthCleanupAt(cards, null) { it.stableKey })
    }

    @Test fun nearestPendingDayUsesTheExistingTimelineOrderForTies() {
        val newest = listOf(20, 10).map { CleanupCardItem.SinglePhoto(photo(it.toLong(), it)) }
        assertEquals("single_20", monthCleanupStartCard(newest, 15))
        assertEquals("single_10", monthCleanupStartCard(newest.reversed(), 15))
        assertNull(monthCleanupStartCard(emptyList(), 15))
    }

    @Test fun anchorsWithinABurstWithoutSplittingAndKeepsWrapPointAfterFirstCardIsProcessed() {
        val burst = CleanupCardItem.BurstStack(
            "midnight", listOf(photo(1, 19), photo(2, 20)), photo(1, 19)
        )
        val cards = listOf(CleanupCardItem.SinglePhoto(photo(3, 27)), burst, CleanupCardItem.SinglePhoto(photo(4, 8)))
        val anchor = monthCleanupStartCard(cards, 20)
        assertEquals("burst_midnight", anchor)
        assertEquals(
            listOf("single_4", "single_3"),
            rotateMonthCleanupAt(cards, anchor) { it.stableKey }
                .filterNot { it.stableKey == anchor }.map { it.stableKey }
        )
    }
}
