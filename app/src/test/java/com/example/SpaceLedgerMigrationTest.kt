package com.example

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.FlipYearDatabase
import com.example.data.TodayImpressionEntity
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SpaceLedgerMigrationTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    private fun schemaFixture(name: String, version: Int = 16, seed: SQLiteDatabase.() -> Unit) {
        context.deleteDatabase(name)
        val schema = File("schemas/com.example.data.FlipYearDatabase/$version.json")
        val database = JSONObject(schema.readText()).getJSONObject("database")
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
            val tables = database.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val table = tables.getJSONObject(i)
                val nameToken = "\${TABLE_NAME}"
                val tableName = table.getString("tableName")
                db.execSQL(table.getString("createSql").replace(nameToken, tableName))
                table.optJSONArray("indices")?.let { indices ->
                    for (j in 0 until indices.length()) {
                        db.execSQL(indices.getJSONObject(j).getString("createSql").replace(nameToken, tableName))
                    }
                }
            }
            val setupQueries = database.getJSONArray("setupQueries")
            for (i in 0 until setupQueries.length()) db.execSQL(setupQueries.getString(i))
            db.version = version
            db.seed()
        }
    }

    private fun SQLiteDatabase.photo(id: Long, sample: Boolean, extra: ContentValues.() -> Unit = {}) {
        val values = ContentValues()
        rawQuery("PRAGMA table_info(photos)", null).use { columns ->
            while (columns.moveToNext()) {
                if (columns.getInt(3) == 0) continue
                val column = columns.getString(1)
                if (columns.getString(2) == "TEXT") values.put(column, "") else values.put(column, 0)
            }
        }
        values.put("id", id)
        values.put("isSample", sample)
        values.put("status", "KEPT")
        values.put("fileSizeBytes", 1000)
        values.extra()
        insertOrThrow("photos", null, values)
    }

    private fun open(name: String) = Room.databaseBuilder(context, FlipYearDatabase::class.java, name)
        .addMigrations(
            FlipYearDatabase.MIGRATION_14_15,
            FlipYearDatabase.MIGRATION_15_16,
            FlipYearDatabase.MIGRATION_16_17,
            FlipYearDatabase.MIGRATION_17_18,
            FlipYearDatabase.MIGRATION_18_19,
            FlipYearDatabase.MIGRATION_19_20,
            FlipYearDatabase.MIGRATION_20_21,
            FlipYearDatabase.MIGRATION_21_22,
            FlipYearDatabase.MIGRATION_22_23,
            FlipYearDatabase.MIGRATION_23_24,
            FlipYearDatabase.MIGRATION_24_25
        ).allowMainThreadQueries().build()

    private suspend fun withMigratedDatabase(name: String, check: suspend (FlipYearDatabase) -> Unit) {
        val room = open(name)
        try {
            check(room)
        } finally {
            room.close()
        }
    }

    @Test
    fun migrationResetsNonCameraQualityFalsePositives() = runTest {
        val name = "quality-subtype-v16"
        schemaFixture(name) {
            photo(1, false) {
                put("mediaType", "IMAGE")
                put("mediaSubtype", "SCREENSHOT")
                put("qualityScore", 28)
                put("visualVariant", "OVEREXPOSED")
            }
            photo(2, false) {
                put("mediaType", "IMAGE")
                put("mediaSubtype", "CAMERA")
                put("qualityScore", 28)
                put("visualVariant", "OVEREXPOSED")
            }
            photo(3, false) {
                put("mediaType", "VIDEO")
                put("mediaSubtype", "SCREEN_RECORD")
                put("qualityScore", 90)
                put("visualVariant", "CRISP")
            }
            photo(4, false) {
                put("mediaType", "IMAGE")
                put("mediaSubtype", "CHAT_SAVE")
                put("qualityScore", 28)
                put("visualVariant", "OVEREXPOSED")
                put("contentLabels", "DOCUMENT")
            }
        }
        withMigratedDatabase(name) { room ->
            val photos = room.flipYearDao().getPhotosByIds(listOf(1, 2, 3, 4)).associateBy { it.id }
            assertEquals(85, photos.getValue(1).qualityScore)
            assertEquals("CRISP", photos.getValue(1).visualVariant)
            assertEquals(28, photos.getValue(2).qualityScore)
            assertEquals("OVEREXPOSED", photos.getValue(2).visualVariant)
            assertEquals(90, photos.getValue(3).qualityScore)
            assertEquals(85, photos.getValue(4).qualityScore)
            assertEquals("CRISP", photos.getValue(4).visualVariant)
        }
    }

    @Test
    fun migrationRefreshesSimilarityRepresentativeAfterQualityReset() = runTest {
        val name = "quality-similarity-v16"
        schemaFixture(name) {
            for ((id, quality) in listOf(10L to 28, 11L to 80)) {
                photo(id, false) {
                    put("mediaType", "IMAGE")
                    put("mediaSubtype", if (id == 10L) "SCREENSHOT" else "CAMERA")
                    put("mediaVisibility", "VISIBLE")
                    put("qualityScore", quality)
                    put("visualVariant", if (id == 10L) "OVEREXPOSED" else "CRISP")
                }
            }
            execSQL(
                "INSERT INTO similarity_groups VALUES " +
                    "('sim-test',1,11,'10,11',2,2000,100)"
            )
        }
        withMigratedDatabase(name) { room ->
            val groups = room.flipYearDao().getSimilarityEdgesForGroups(listOf("sim-test"))
            assertEquals(emptyList<com.example.data.SimilarityEdgeEntity>(), groups)
            val group = room.openHelper.readableDatabase
                .query("SELECT representativePhotoId FROM similarity_groups WHERE groupId = 'sim-test'")
                .use { cursor ->
                    cursor.moveToFirst()
                    cursor.getLong(0)
                }
            assertEquals(10L, group)
        }
    }

    @Test
    fun migrationRefreshesAutomaticBestInBurstAfterQualityReset() = runTest {
        val name = "quality-burst-v16"
        schemaFixture(name) {
            photo(20, false) {
                put("mediaType", "IMAGE")
                put("mediaSubtype", "CAMERA")
                put("mediaVisibility", "VISIBLE")
                put("contentLabels", "DOCUMENT")
                put("burstGroupId", "burst-quality")
                put("qualityScore", 28)
                put("visualVariant", "OVEREXPOSED")
                put("takenAtMillis", 100)
                put("isBestInStack", 0)
            }
            photo(21, false) {
                put("mediaType", "IMAGE")
                put("mediaSubtype", "CAMERA")
                put("mediaVisibility", "VISIBLE")
                put("burstGroupId", "burst-quality")
                put("qualityScore", 80)
                put("visualVariant", "CRISP")
                put("takenAtMillis", 200)
                put("isBestInStack", 1)
            }
        }
        withMigratedDatabase(name) { room ->
            val photos = room.flipYearDao().getPhotosByIds(listOf(20, 21)).associateBy { it.id }
            assertEquals(85, photos.getValue(20).qualityScore)
            assertEquals(true, photos.getValue(20).isBestInStack)
            assertEquals(false, photos.getValue(20).bestInStackUserPinned)
            assertEquals(false, photos.getValue(21).isBestInStack)
        }
    }

    @Test
    fun migrationPreservesTrashedUserPinnedBurstBest() = runTest {
        val name = "quality-burst-trashed-pin-v16"
        schemaFixture(name, version = 19) {
            photo(30, false) {
                put("mediaType", "IMAGE")
                put("mediaSubtype", "CAMERA")
                put("mediaVisibility", "VISIBLE")
                put("burstGroupId", "burst-trashed-pin")
                put("status", "TRASHED")
                put("qualityScore", 68)
                put("isBestInStack", 1)
                put("bestInStackUserPinned", 1)
            }
            photo(31, false) {
                put("mediaType", "IMAGE")
                put("mediaSubtype", "CAMERA")
                put("mediaVisibility", "VISIBLE")
                put("burstGroupId", "burst-trashed-pin")
                put("qualityScore", 80)
            }
            photo(32, false) {
                put("mediaType", "IMAGE")
                put("mediaSubtype", "CAMERA")
                put("mediaVisibility", "VISIBLE")
                put("burstGroupId", "burst-trashed-pin")
                put("qualityScore", 85)
            }
        }
        withMigratedDatabase(name) { room ->
            val photos = room.flipYearDao().getPhotosByIds(listOf(30, 31, 32)).associateBy { it.id }
            assertEquals(true, photos.getValue(30).isBestInStack)
            assertEquals(true, photos.getValue(30).bestInStackUserPinned)
            assertEquals(false, photos.getValue(31).isBestInStack)
            assertEquals(false, photos.getValue(32).isBestInStack)
        }
    }

    @Test
    fun sampleOnlyLegacyBalanceIsNotCountedAsVerified() = runTest {
        val name = "demo-v16"
        schemaFixture(name) {
            photo(1, true)
            execSQL("INSERT INTO cleanup_stats VALUES (1,28600000,7,1,0,0,0,0)")
        }
        withMigratedDatabase(name) { room ->
            val stats = room.flipYearDao().getCleanupStatsSync()!!
            assertEquals(0, stats.totalPurgedBytes)
            assertEquals(28_600_000L, stats.legacyUnverifiedBytes)
        }
    }

    @Test
    fun unfinishedGrantedSelectionSurvivesRoomCloseAndReopen() = runTest {
        val name = "vault-process-restart"
        schemaFixture(name) {
            for (id in 1L..2L) photo(id, false) {
                put("status", "TRASHED")
                put("trashedAtMillis", 100)
                put("contentUri", "content://media/external_primary/images/media/$id")
                put("mediaStoreKey", "external_primary|img_$id|v1|g$id")
            }
        }
        withMigratedDatabase(name) { room ->
            val dao = room.flipYearDao()
            dao.beginVaultSelection("op", dao.getPhotosByIds(listOf(1, 2)))
            dao.recordVaultResult("op", "GRANTED")
        }
        withMigratedDatabase(name) { room ->
            val dao = room.flipYearDao()
            assertEquals(listOf("op"), dao.grantedVaultOperations())
            assertEquals(setOf(2L), dao.commitVaultEvidence("op", setOf(2), false, 200).confirmedIds)
        }
        withMigratedDatabase(name) { room ->
            val dao = room.flipYearDao()
            assertEquals(listOf(1L), dao.openVaultSelection("op").map { it.photoId })
            assertEquals(emptySet<Long>(), dao.commitVaultEvidence("op", setOf(2), false, 300).confirmedIds)
            assertEquals(1000, dao.getCleanupStatsSync()!!.pendingSystemTrashBytes)
        }
    }

    @Test
    fun oldAggregateWithoutProvenanceStaysUnverified() = runTest {
        val name = "removed-demo-v16"
        schemaFixture(name) {
            photo(1, false)
            execSQL("INSERT INTO cleanup_stats VALUES (1,28600000,7,3,0,0,0,0)")
        }
        withMigratedDatabase(name) { room ->
            val stats = room.flipYearDao().getCleanupStatsSync()!!
            assertEquals(0, stats.totalPurgedBytes)
            assertEquals(28_600_000L, stats.legacyUnverifiedBytes)
        }
    }

    @Test
    fun v14UpgradeKeepsExistingPhotoStateAndInitializesRecoveryJournal() = runTest {
        val name = "history-v14-to-v18"
        val uri = "content://media/external_primary/images/media/40"
        schemaFixture(name, version = 14) {
            photo(40, false) {
                put("mediaStoreKey", "img_40")
                put("contentUri", uri)
                put("status", "TRASHED")
                put("isFavorite", 1)
                put("trashedAtMillis", 100L)
            }
        }
        repeat(2) {
            withMigratedDatabase(name) { room ->
                val dao = room.flipYearDao()
                val saved = dao.getPhotosByIds(listOf(40L)).single()
                assertEquals(uri, saved.contentUri)
                assertEquals("TRASHED", saved.status)
                assertEquals(true, saved.isFavorite)
                assertEquals(100L, saved.trashedAtMillis)
                assertEquals(emptyList<com.example.data.MediaOperationJournalEntity>(), dao.getUnresolvedMediaOperations())
            }
        }
    }

    @Test
    fun v15UpgradePreservesFavoriteTrashStateAndCompressionJournal() = runTest {
        val name = "history-v15-to-v18"
        val uri = "content://media/external_primary/images/media/41"
        schemaFixture(name, version = 15) {
            photo(41, false) {
                put("mediaStoreKey", "img_41")
                put("contentUri", uri)
                put("status", "TRASHED")
                put("isFavorite", 1)
                put("trashedAtMillis", 100L)
            }
            val operation = ContentValues().apply {
                put("operationId", "interrupted-v15")
                put("operationType", "COMPRESSION")
                put("sourcePhotoId", 41L)
                put("sourceContentUri", uri)
                put("targetDisplayName", "interrupted.jpg")
                put("stage", "NEEDS_RECONCILIATION")
                put("createdAtMillis", 200L)
                put("updatedAtMillis", 300L)
            }
            insertOrThrow("media_operation_journal", null, operation)
        }
        repeat(2) {
            withMigratedDatabase(name) { room ->
                val dao = room.flipYearDao()
                val saved = dao.getPhotosByIds(listOf(41L)).single()
                assertEquals(uri, saved.contentUri)
                assertEquals("TRASHED", saved.status)
                assertEquals(true, saved.isFavorite)
                val operation = dao.getMediaOperation("interrupted-v15")!!
                assertEquals(41L, operation.sourcePhotoId)
                assertEquals(uri, operation.sourceContentUri)
                assertEquals("NEEDS_RECONCILIATION", operation.stage)
                assertEquals("interrupted.jpg", operation.targetDisplayName)
            }
        }
    }

    @Test
    fun realLegacyReleaseMatchingDemoTotalsIsNotDiscarded() = runTest {
        val name = "legacy-matches-old-demo-totals"
        schemaFixture(name) {
            for (id in 1L..7L) photo(id, false) {
                put("status", "PURGED")
                put("reclaimStage", "FREED_CONFIRMED")
                put("systemTrashedAtMillis", 200L)
                put("spaceReleaseVerifiedAtMillis", 200L)
                put("fileSizeBytes", if (id == 7L) 4_085_716L else 4_085_714L)
            }
            execSQL("INSERT INTO cleanup_stats VALUES (1,28600000,7,1,0,0,0,0)")
        }
        withMigratedDatabase(name) { room ->
            val stats = room.flipYearDao().getCleanupStatsSync()!!
            assertEquals(0L, stats.totalPurgedBytes)
            assertEquals(28_600_000L, stats.legacyUnverifiedBytes)
        }
    }

    @Test
    fun onlyProvenRealReleasesCountAndReopenIsIdempotent() = runTest {
        val name = "mixed-v16"
        schemaFixture(name) {
            photo(1, false) {
                put("status", "PURGED")
                put("reclaimStage", "FREED_CONFIRMED")
                put("systemTrashedAtMillis", 200)
                put("spaceReleaseVerifiedAtMillis", 300)
            }
            photo(2, false) {
                put("status", "PURGED")
                put("reclaimStage", "FREED_CONFIRMED")
                put("systemTrashedAtMillis", 200)
                put("spaceReleaseVerifiedAtMillis", 200)
            }
            photo(3, false) {
                put("status", "TRASHED")
                put("isFavorite", 1)
            }
            photo(4, true)
            execSQL("INSERT INTO cleanup_stats VALUES (1,3000,2,1,0,0,0,0)")
        }
        repeat(2) {
            withMigratedDatabase(name) { room ->
                val dao = room.flipYearDao()
                val stats = dao.getCleanupStatsSync()!!
                assertEquals(1000, stats.totalPurgedBytes)
                assertEquals(1, stats.totalPurgedCount)
                assertEquals(2000, stats.legacyUnverifiedBytes)
                val saved = dao.getPhotosByIds(listOf(3)).single()
                assertEquals("TRASHED", saved.status)
                assertEquals(true, saved.isFavorite)
            }
        }
    }

    @Test
    fun v20UpgradeAddsPrivateVaultStateWithoutChangingExistingMedia() = runTest {
        val name = "history-v20-private-vault"
        schemaFixture(name, version = 20) {
            photo(50, false) {
                put("mediaStoreKey", "external|img_50|v1|g50")
                put("contentUri", "content://media/external/images/media/50")
                put("status", "KEPT")
            }
        }
        withMigratedDatabase(name) { room ->
            val dao = room.flipYearDao()
            val saved = dao.getPhotosByIds(listOf(50L)).single()
            assertEquals(false, saved.isPrivate)
            assertEquals("KEPT", saved.status)
            assertEquals(null, dao.getPrivateVaultItem(50L))
        }
    }

    @Test
    fun v21UpgradeAddsSubjectClusterTablesAndLeavesPhotosPending() = runTest {
        val name = "history-v21-subject-clusters"
        schemaFixture(name, version = 21) {
            photo(60, true) {
                put("mediaType", "IMAGE")
                put("mediaVisibility", "VISIBLE")
                put("drawableName", "sample_pet")
                put("contentLabelVersion", 8)
                put("contentLabels", "PET")
                put("status", "KEPT")
            }
        }
        withMigratedDatabase(name) { room ->
            val dao = room.flipYearDao()
            assertEquals(emptyList<Any>(), dao.getSubjectClusters())
            assertEquals(1, dao.countPendingSubjectPhotos(8, 1, includeDevice = false))
            assertEquals("PET", dao.getPhotosByIds(listOf(60L)).single().contentLabels)
        }
    }

    @Test
    fun v23UpgradeCreatesTodayImpressionsTableAndIndex() = runTest {
        val name = "today-impressions-v23"
        schemaFixture(name, version = 23) {}
        withMigratedDatabase(name) { room ->
            val dao = room.flipYearDao()
            assertEquals(emptyList<TodayImpressionEntity>(), dao.getTodayImpressionsSince(0L))
            dao.recordTodayImpressions("NEAR", listOf(5L), 100L)
            assertEquals(TodayImpressionEntity(5L, "NEAR", 100L, 100L, 1), dao.getTodayImpressionsSince(100L).single())
        }
    }

    @Test
    fun v24UpgradeCreatesVisualFingerprintsTableAndExtendsSimilarityGroups() = runTest {
        val name = "smart-cleanup-v24-to-v25"
        schemaFixture(name, version = 24) {
            photo(70, false) {
                put("mediaType", "IMAGE")
                put("mediaVisibility", "VISIBLE")
                put("status", "UNREVIEWED")
            }
            photo(71, false) {
                put("mediaType", "IMAGE")
                put("mediaVisibility", "VISIBLE")
                put("status", "UNREVIEWED")
            }
            execSQL(
                "INSERT INTO similarity_groups VALUES " +
                    "('sim-v24',1,70,'70,71',2,2000,500)"
            )
        }
        withMigratedDatabase(name) { room ->
            val dao = room.flipYearDao()
            val fp = com.example.data.PhotoVisualFingerprintEntity(
                photoId = 70L,
                sourceSignature = "sig-70",
                dHash64 = 123456789L,
                aHash64 = 987654321L,
                colorSignature = ByteArray(27) { it.toByte() },
                aspectMilli = 1333,
                fingerprintVersion = 1,
                updatedAtMillis = 1000L
            )
            dao.upsertVisualFingerprints(listOf(fp))
            val loaded = dao.getVisualFingerprintsForIds(listOf(70L)).single()
            assertEquals(123456789L, loaded.dHash64)
            assertEquals(1333, loaded.aspectMilli)
            val groupCursor = room.openHelper.readableDatabase.query(
                "SELECT groupCategory, bestReasonSummary, reclaimableBytes, engineSource FROM similarity_groups WHERE groupId = 'sim-v24'"
            )
            groupCursor.use { cursor ->
                cursor.moveToFirst()
                assertEquals("SAME_SCENE_RETAKE", cursor.getString(0))
                assertEquals("", cursor.getString(1))
                assertEquals(0L, cursor.getLong(2))
                assertEquals("CLIP_ONLY", cursor.getString(3))
            }
        }
    }
}
