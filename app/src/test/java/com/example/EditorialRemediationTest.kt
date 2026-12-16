package com.example

import com.example.data.PhotoItemEntity
import com.example.ui.GalleryEntry
import com.example.ui.domain.VaultPurgeOutcome
import com.example.ui.domain.vaultPurgeOutcome
import com.example.ui.screens.galleryCleanupPhotoIds
import org.junit.Assert.assertEquals
import org.junit.Test

class EditorialRemediationTest {
    @Test fun allVaultOutcomesSeparateDemoFromIrreversibleDeletion() {
        assertEquals(VaultPurgeOutcome.NONE, vaultPurgeOutcome(0, 0, false))
        assertEquals(VaultPurgeOutcome.DEMO_ONLY, vaultPurgeOutcome(0, 1, false))
        assertEquals(VaultPurgeOutcome.DEMO_ONLY, vaultPurgeOutcome(0, 1, true))
        assertEquals(VaultPurgeOutcome.SYSTEM, vaultPurgeOutcome(1, 0, true))
        assertEquals(VaultPurgeOutcome.LEGACY, vaultPurgeOutcome(1, 0, false))
        assertEquals(VaultPurgeOutcome.MIXED_SYSTEM, vaultPurgeOutcome(1, 1, true))
        assertEquals(VaultPurgeOutcome.MIXED_LEGACY, vaultPurgeOutcome(1, 1, false))
    }

    @Test fun galleryQueueContainsOnlyTheMatchingBurstMembersAndAuthorizedGroups() {
        val first = photo(1, "burst")
        val second = photo(2, "burst")
        val single = photo(3, null)
        val trashed = photo(4, null).copy(status = "TRASHED")
        val burst = GalleryEntry.Burst("burst", listOf(first, second), first, searchMatchedPhotoIds = setOf(2L))
        val entries = listOf(burst, GalleryEntry.Single(single), GalleryEntry.Single(trashed))
        assertEquals(listOf(2L, 3L), galleryCleanupPhotoIds(entries, emptySet()).toList())
        assertEquals(setOf(3L), galleryCleanupPhotoIds(entries, setOf("burst")))
        assertEquals(setOf(1L, 2L), galleryCleanupPhotoIds(listOf(burst.copy(searchMatchedPhotoIds = null)), emptySet()))
    }

    private fun photo(id: Long, groupId: String?) = PhotoItemEntity(
        id = id, year = 2026, month = 2, day = 4, takenAtMillis = 1000L + id,
        fileSizeBytes = 1024, widthPx = 1080, heightPx = 1440, burstGroupId = groupId
    )
}
