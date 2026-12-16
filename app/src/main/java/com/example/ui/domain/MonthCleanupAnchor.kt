package com.example.ui.domain

import com.example.ui.CleanupCardItem
import kotlin.math.abs

/**
 * A calendar day only chooses the first card in a month's existing scope.
 * Equal distances preserve the caller's timeline order; a burst stays one card.
 */
internal fun monthCleanupStartCard(
    queue: List<CleanupCardItem>,
    requestedDay: Int?
): String? {
    val day = requestedDay?.takeIf { it in 1..31 } ?: return null
    return queue.minByOrNull { card ->
        when (card) {
            is CleanupCardItem.SinglePhoto -> abs(card.photo.day - day)
            is CleanupCardItem.BurstStack -> card.photos.minOfOrNull { abs(it.day - day) } ?: Int.MAX_VALUE
        }
    }?.stableKey
}

/** Wrap once through the existing order without adding, filtering or splitting cards. */
internal fun <T> rotateMonthCleanupAt(items: List<T>, anchorKey: String?, keyOf: (T) -> String): List<T> {
    if (anchorKey == null) return items
    val start = items.indexOfFirst { keyOf(it) == anchorKey }
    if (start <= 0) return items
    return items.subList(start, items.size) + items.subList(0, start)
}
