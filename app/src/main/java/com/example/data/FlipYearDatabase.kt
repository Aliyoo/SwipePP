package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PhotoItemEntity::class,
        VaultSelectionEntity::class,
        DeviceFavoriteTimestampEntity::class,
        PhotoEmbeddingEntity::class,
        PhotoTextIndexEntity::class,
        PhotoTextFtsEntity::class,
        MonthStampEntity::class,
        CleanupStatsEntity::class,
        CleanupSessionEntity::class,
        CleanupSessionCardEntity::class,
        CleanupSessionActionEntity::class,
        YearbookCoverConfigEntity::class,
        RecommendationFeedbackEntity::class,
        MediaOperationJournalEntity::class,
        SimilarityGroupEntity::class,
        SimilarityEdgeEntity::class,
        PrivateVaultItemEntity::class,
        SubjectClusterEntity::class,
        SubjectClusterMemberEntity::class,
        SubjectPhotoIndexEntity::class,
        TodayImpressionEntity::class,
        PhotoVisualFingerprintEntity::class
    ],
    version = 25,
    exportSchema = true
)
abstract class FlipYearDatabase : RoomDatabase() {
    abstract fun flipYearDao(): FlipYearDao

    companion object {
        @Volatile
        private var INSTANCE: FlipYearDatabase? = null

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE photos ADD COLUMN gpsScanned INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "UPDATE photos SET gpsScanned = 1 WHERE latitude IS NOT NULL AND longitude IS NOT NULL AND locationName IS NOT NULL AND locationName != ''"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_photos_status_takenAtMillis ON photos(status, takenAtMillis)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_photos_year_month_status ON photos(year, month, status)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_photos_isSample_gpsScanned_status ON photos(isSample, gpsScanned, status)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_photos_burstGroupId ON photos(burstGroupId)")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `yearbook_covers` (" +
                        "`year` INTEGER NOT NULL, " +
                        "`mode` TEXT NOT NULL, " +
                        "`selectedPhotoIdsCsv` TEXT NOT NULL, " +
                        "`intervalSeconds` INTEGER NOT NULL, " +
                        "`updatedAtMillis` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`year`))"
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE cleanup_stats ADD COLUMN totalCompressedSavedBytes INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE cleanup_stats ADD COLUMN totalCompressedCount INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE yearbook_covers ADD COLUMN collageTemplateId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE yearbook_covers ADD COLUMN collageSpacingDp REAL NOT NULL DEFAULT 4.0")
                db.execSQL("ALTER TABLE yearbook_covers ADD COLUMN collageBackdrop TEXT NOT NULL DEFAULT 'edition'")
                db.execSQL("ALTER TABLE yearbook_covers ADD COLUMN slotTransformsCsv TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE photos ADD COLUMN contentLabels TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE photos ADD COLUMN contentLabelVersion INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `photo_embeddings` (" +
                        "`photoId` INTEGER NOT NULL, " +
                        "`embeddingFp16` BLOB NOT NULL, " +
                        "`updatedAtMillis` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`photoId`))"
                )
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE photos ADD COLUMN mediaProbeVersion INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Existing favorites predate this timestamp field; keep null rather than inventing a migration time.
                db.execSQL("ALTER TABLE photos ADD COLUMN favoritedAtMillis INTEGER")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `device_favorite_timestamps` (" +
                        "`mediaStoreKey` TEXT NOT NULL, " +
                        "`favoritedAtMillis` INTEGER NOT NULL, " +
                        "`takenAtMillis` INTEGER NOT NULL, " +
                        "`fileSizeBytes` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`mediaStoreKey`))"
                )
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE photos ADD COLUMN mediaVisibility TEXT NOT NULL DEFAULT 'VISIBLE'")
                db.execSQL("ALTER TABLE photos ADD COLUMN lastSeenAtMillis INTEGER")
                db.execSQL("ALTER TABLE photos ADD COLUMN missingSinceMillis INTEGER")
                db.execSQL("ALTER TABLE photos ADD COLUMN missingScanCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE photos ADD COLUMN reclaimStage TEXT NOT NULL DEFAULT 'NONE'")
                db.execSQL("ALTER TABLE photos ADD COLUMN systemTrashedAtMillis INTEGER")
                db.execSQL("ALTER TABLE photos ADD COLUMN spaceReleaseVerifiedAtMillis INTEGER")
                db.execSQL("ALTER TABLE cleanup_stats ADD COLUMN pendingSystemTrashBytes INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE cleanup_stats ADD COLUMN pendingSystemTrashCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE photos SET reclaimStage = 'APP_STAGED' WHERE status = 'TRASHED'")
                db.execSQL("UPDATE photos SET reclaimStage = 'FREED_CONFIRMED', systemTrashedAtMillis = COALESCE(trashedAtMillis, 0), spaceReleaseVerifiedAtMillis = COALESCE(trashedAtMillis, 0) WHERE status = 'PURGED'")
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE photos ADD COLUMN trashSource TEXT NOT NULL DEFAULT 'NONE'")
                db.execSQL("UPDATE photos SET trashSource = 'USER' WHERE status = 'TRASHED'")
            }
        }

        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cleanup_sessions` (" +
                        "`sessionId` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`source` TEXT NOT NULL, " +
                        "`year` INTEGER, " +
                        "`month` INTEGER, " +
                        "`day` INTEGER, " +
                        "`locationKey` TEXT, " +
                        "`includeReviewed` INTEGER NOT NULL, " +
                        "`isCustom` INTEGER NOT NULL, " +
                        "`customPhotoIdsCsv` TEXT NOT NULL, " +
                        "`createdAtMillis` INTEGER NOT NULL, " +
                        "`updatedAtMillis` INTEGER NOT NULL, " +
                        "`state` TEXT NOT NULL DEFAULT 'ACTIVE', " +
                        "`keptCount` INTEGER NOT NULL DEFAULT 0, " +
                        "`favoritedCount` INTEGER NOT NULL DEFAULT 0, " +
                        "`trashedCount` INTEGER NOT NULL DEFAULT 0, " +
                        "`trashedBytes` INTEGER NOT NULL DEFAULT 0, " +
                        "`trashedPhotoIdsCsv` TEXT NOT NULL DEFAULT '', " +
                        "PRIMARY KEY(`sessionId`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cleanup_session_cards` (" +
                        "`sessionId` TEXT NOT NULL, " +
                        "`cardKey` TEXT NOT NULL, " +
                        "`ordinal` INTEGER NOT NULL, " +
                        "`processed` INTEGER NOT NULL DEFAULT 0, " +
                        "`processedAtMillis` INTEGER, " +
                        "`decisionRecorded` INTEGER NOT NULL DEFAULT 0, " +
                        "PRIMARY KEY(`sessionId`, `cardKey`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_cleanup_session_cards_sessionId_processed ON cleanup_session_cards(sessionId, processed)")
            }
        }

        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `recommendation_feedback` (" +
                        "`photoId` INTEGER NOT NULL, " +
                        "`action` TEXT NOT NULL, " +
                        "`createdAtMillis` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`photoId`))"
                )
            }
        }

        internal val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `media_operation_journal` (" +
                        "`operationId` TEXT NOT NULL PRIMARY KEY, " +
                        "`operationType` TEXT NOT NULL, " +
                        "`sourcePhotoId` INTEGER NOT NULL, " +
                        "`sourceContentUri` TEXT NOT NULL, " +
                        "`targetDisplayName` TEXT NOT NULL, " +
                        "`targetContentUri` TEXT, " +
                        "`stage` TEXT NOT NULL, " +
                        "`createdAtMillis` INTEGER NOT NULL, " +
                        "`updatedAtMillis` INTEGER NOT NULL, " +
                        "`lastError` TEXT)"
                )
            }
        }

        internal val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `media_operation_journal` (" +
                        "`operationId` TEXT NOT NULL PRIMARY KEY, " +
                        "`operationType` TEXT NOT NULL, " +
                        "`sourcePhotoId` INTEGER NOT NULL, " +
                        "`sourceContentUri` TEXT NOT NULL, " +
                        "`targetDisplayName` TEXT NOT NULL, " +
                        "`targetContentUri` TEXT, " +
                        "`stage` TEXT NOT NULL, " +
                        "`createdAtMillis` INTEGER NOT NULL, " +
                        "`updatedAtMillis` INTEGER NOT NULL, " +
                        "`lastError` TEXT)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `similarity_groups` (" +
                        "`groupId` TEXT NOT NULL, " +
                        "`algorithmVersion` INTEGER NOT NULL, " +
                        "`representativePhotoId` INTEGER NOT NULL, " +
                        "`photoIdsCsv` TEXT NOT NULL, " +
                        "`photoCount` INTEGER NOT NULL, " +
                        "`totalBytes` INTEGER NOT NULL, " +
                        "`updatedAtMillis` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`groupId`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `similarity_edges` (" +
                        "`groupId` TEXT NOT NULL, " +
                        "`firstPhotoId` INTEGER NOT NULL, " +
                        "`secondPhotoId` INTEGER NOT NULL, " +
                        "`score` REAL NOT NULL, " +
                        "PRIMARY KEY(`groupId`, `firstPhotoId`, `secondPhotoId`))"
                )
            }
        }

        internal val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE vault_selection (operationId TEXT NOT NULL, photoId INTEGER NOT NULL, mediaStoreKey TEXT, stagedAtMillis INTEGER, consent TEXT NOT NULL, resolved INTEGER NOT NULL, PRIMARY KEY(operationId, photoId))")
                db.execSQL("ALTER TABLE photos ADD COLUMN retainedCopyBytes INTEGER")
                db.execSQL("ALTER TABLE cleanup_stats ADD COLUMN legacyUnverifiedBytes INTEGER NOT NULL DEFAULT 0")
                db.execSQL("""UPDATE cleanup_sessions SET trashedBytes = MAX(0, trashedBytes - (
                    SELECT COALESCE(SUM(fileSizeBytes), 0) FROM photos WHERE isSample = 1
                    AND INSTR(',' || cleanup_sessions.trashedPhotoIdsCsv || ',', ',' || id || ',') > 0))""")
                // Completed compression journals identify the actual copy. Never assign a global
                // estimate back to individual originals on the basis of matching sizes alone.
                db.execSQL("""UPDATE photos SET retainedCopyBytes = (
                    SELECT SUM(copy.fileSizeBytes) FROM media_operation_journal op JOIN photos copy
                    ON copy.contentUri = op.targetContentUri AND copy.isSample = 0
                    WHERE op.operationType = 'COMPRESSION' AND op.stage = 'COMPLETED'
                    AND op.sourcePhotoId = photos.id AND op.sourceContentUri = photos.contentUri)
                    WHERE isSample = 0""")
                // Pre-v11 migration populated both timestamps identically even without evidence.
                val verified = """FROM photos WHERE isSample = 0 AND status = 'PURGED'
                    AND reclaimStage = 'FREED_CONFIRMED'
                    AND spaceReleaseVerifiedAtMillis IS NOT systemTrashedAtMillis"""
                val netBytes = """CASE WHEN retainedCopyBytes IS NOT NULL THEN MAX(0, fileSizeBytes - retainedCopyBytes)
                    WHEN trashSource = 'COMPRESSION_ORIGINAL' THEN 0 ELSE fileSizeBytes END"""
                val release = "(SELECT COALESCE(SUM($netBytes), 0) $verified)"
                // Old aggregate totals cannot prove whether unreconciled bytes came from demo or real media.
                db.execSQL("""UPDATE cleanup_stats SET
                    legacyUnverifiedBytes = MAX(0, totalPurgedBytes - $release),
                    totalPurgedBytes = $release, totalPurgedCount = (SELECT COUNT(*) $verified),
                    pendingSystemTrashBytes = (SELECT COALESCE(SUM(fileSizeBytes), 0) FROM photos
                        WHERE isSample = 0 AND status = 'PURGED' AND reclaimStage IN ('SYSTEM_TRASH_PENDING', 'UNKNOWN')),
                    pendingSystemTrashCount = (SELECT COUNT(*) FROM photos
                        WHERE isSample = 0 AND status = 'PURGED' AND reclaimStage IN ('SYSTEM_TRASH_PENDING', 'UNKNOWN')),
                    totalCompressedSavedBytes = 0, totalCompressedCount = 0""")
            }
        }

        internal val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cleanup_session_actions` (" +
                        "`sessionId` TEXT NOT NULL, " +
                        "`actionId` TEXT NOT NULL, " +
                        "`snapshotId` INTEGER NOT NULL, " +
                        "`cardKey` TEXT NOT NULL, " +
                        "`operationId` TEXT NOT NULL, " +
                        "`photoStatesJson` TEXT NOT NULL, " +
                        "`description` TEXT NOT NULL, " +
                        "`actionLabel` TEXT NOT NULL, " +
                        "`undoScope` TEXT, " +
                        "`createdAtMillis` INTEGER NOT NULL, " +
                        "`undoneAtMillis` INTEGER, " +
                        "PRIMARY KEY(`sessionId`, `actionId`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_cleanup_session_actions_sessionId_createdAtMillis ON cleanup_session_actions(sessionId, createdAtMillis)")
            }
        }

        internal val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE photos ADD COLUMN bestInStackUserPinned INTEGER NOT NULL DEFAULT 0")
                // Before real quality analysis, the scanner always marked a highest-heuristic-score
                // frame as best. A lower-scored marked frame therefore represents a manual user choice.
                db.execSQL(
                    "UPDATE photos SET bestInStackUserPinned = 1 WHERE isBestInStack = 1 " +
                        "AND burstGroupId IS NOT NULL AND EXISTS (" +
                        "SELECT 1 FROM photos other WHERE other.burstGroupId = photos.burstGroupId " +
                        "AND other.status != 'PURGED' AND other.qualityScore > photos.qualityScore)"
                )
            }
        }

        internal val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE photos ADD COLUMN ocrReceiptScore INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `photo_text_index` (" +
                        "`photoId` INTEGER NOT NULL, " +
                        "`mediaStoreKey` TEXT, " +
                        "`sourceSignature` TEXT NOT NULL, " +
                        "`ocrText` TEXT NOT NULL, " +
                        "`ocrVersion` INTEGER NOT NULL, " +
                        "`updatedAtMillis` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`photoId`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_photo_text_index_mediaStoreKey` ON `photo_text_index`(`mediaStoreKey`)")
                db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS `photo_text_fts` USING FTS4(`searchText` TEXT NOT NULL)")
            }
        }
        internal val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE photos ADD COLUMN isPrivate INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `private_vault_items` (" +
                        "`photoId` INTEGER NOT NULL PRIMARY KEY, " +
                        "`operationId` TEXT NOT NULL, " +
                        "`state` TEXT NOT NULL, " +
                        "`originalContentUri` TEXT NOT NULL, " +
                        "`originalMediaStoreKey` TEXT, " +
                        "`originalDisplayName` TEXT NOT NULL, " +
                        "`encryptedFileName` TEXT NOT NULL, " +
                        "`plainSha256` TEXT NOT NULL, " +
                        "`plainBytes` INTEGER NOT NULL, " +
                        "`restoreTargetUri` TEXT, " +
                        "`restoreDisplayName` TEXT, " +
                        "`createdAtMillis` INTEGER NOT NULL, " +
                        "`updatedAtMillis` INTEGER NOT NULL, " +
                        "`lastError` TEXT)"
                )
            }
        }



        internal val MIGRATION_22_23 = object : Migration(22, 23) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Camera exposure/blur heuristics are meaningless for screenshots and
                // document-like images: their large flat white areas are intentional, not
                // camera overexposure. Reset earlier false positives to the neutral values
                // used when smart indexing is cleared. Videos keep their unscored 90 value.
                db.execSQL(
                    "UPDATE photos SET qualityScore = 85, visualVariant = 'CRISP' " +
                        "WHERE mediaType = 'IMAGE' AND (" +
                        "mediaSubtype IN ('SCREENSHOT', 'LONG_SCREENSHOT', 'DOCUMENT') OR " +
                        "(',' || contentLabels || ',') LIKE '%,DOCUMENT,%')"
                )
                refreshAutomaticBestInStack(db)
                refreshSimilarityRepresentatives(db)
            }
        }

        internal val MIGRATION_23_24 = object : Migration(23, 24) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `today_impressions` (" +
                        "`photoId` INTEGER NOT NULL, " +
                        "`line` TEXT NOT NULL, " +
                        "`firstShownEpochDay` INTEGER NOT NULL, " +
                        "`lastShownEpochDay` INTEGER NOT NULL, " +
                        "`shownDays` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`photoId`, `line`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_today_impressions_lastShownEpochDay` " +
                        "ON `today_impressions` (`lastShownEpochDay`)"
                )
            }
        }

        internal val MIGRATION_24_25 = object : Migration(24, 25) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `photo_visual_fingerprints` (" +
                        "`photoId` INTEGER NOT NULL, " +
                        "`sourceSignature` TEXT NOT NULL, " +
                        "`dHash64` INTEGER NOT NULL, " +
                        "`aHash64` INTEGER NOT NULL, " +
                        "`colorSignature` BLOB NOT NULL, " +
                        "`aspectMilli` INTEGER NOT NULL, " +
                        "`fingerprintVersion` INTEGER NOT NULL, " +
                        "`updatedAtMillis` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`photoId`))"
                )
                db.execSQL(
                    "ALTER TABLE `similarity_groups` ADD COLUMN `groupCategory` TEXT NOT NULL DEFAULT 'SAME_SCENE_RETAKE'"
                )
                db.execSQL(
                    "ALTER TABLE `similarity_groups` ADD COLUMN `bestReasonSummary` TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE `similarity_groups` ADD COLUMN `reclaimableBytes` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE `similarity_groups` ADD COLUMN `engineSource` TEXT NOT NULL DEFAULT 'CLIP_ONLY'"
                )
            }
        }

        private data class BurstMemberCandidate(
            val id: Long,
            val qualityScore: Int,
            val takenAtMillis: Long,
            val isBestInStack: Boolean,
            val isUserPinned: Boolean,
            val isTrashed: Boolean
        )

        private data class SimilarityRepresentativeCandidate(
            val id: Long,
            val qualityScore: Int,
            val isBestInStack: Boolean,
            val isFavorite: Boolean
        )

        private fun refreshAutomaticBestInStack(db: SupportSQLiteDatabase) {
            val groupIds = ArrayList<String>()
            db.query(
                "SELECT DISTINCT burstGroupId FROM photos " +
                    "WHERE burstGroupId IS NOT NULL AND length(trim(burstGroupId)) > 0"
            ).use { cursor ->
                while (cursor.moveToNext()) groupIds += cursor.getString(0)
            }
            for (groupId in groupIds) {
                val members = ArrayList<BurstMemberCandidate>()
                db.query(
                    "SELECT id, qualityScore, takenAtMillis, isBestInStack, bestInStackUserPinned, status FROM photos " +
                        "WHERE burstGroupId = ? AND status != 'PURGED'",
                    arrayOf<Any>(groupId)
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        members += BurstMemberCandidate(
                            id = cursor.getLong(0),
                            qualityScore = cursor.getInt(1),
                            takenAtMillis = cursor.getLong(2),
                            isBestInStack = cursor.getInt(3) != 0,
                            isUserPinned = cursor.getInt(4) != 0,
                            isTrashed = cursor.getString(5) == "TRASHED"
                        )
                    }
                }
                if (members.any { it.isUserPinned }) continue
                val activeMembers = members.filter { !it.isTrashed }
                if (activeMembers.size < 2) continue
                val maxQuality = activeMembers.maxOf { it.qualityScore }
                val tied = activeMembers.filter { it.qualityScore == maxQuality }
                val best = tied.firstOrNull { it.isBestInStack } ?: tied.minByOrNull { it.takenAtMillis } ?: continue
                if (activeMembers.any { it.isBestInStack != (it.id == best.id) }) {
                    db.execSQL(
                        "UPDATE photos SET isBestInStack = CASE WHEN id = ? THEN 1 ELSE 0 END, " +
                            "bestInStackUserPinned = 0 WHERE burstGroupId = ?",
                        arrayOf<Any>(best.id, groupId)
                    )
                }
            }
        }

        private fun refreshSimilarityRepresentatives(db: SupportSQLiteDatabase) {
            val groups = ArrayList<Pair<String, List<Long>>>()
            db.query("SELECT groupId, photoIdsCsv FROM similarity_groups").use { cursor ->
                while (cursor.moveToNext()) {
                    val ids = cursor.getString(1).split(',')
                        .mapNotNull { it.trim().toLongOrNull() }
                        .distinct()
                    if (ids.isNotEmpty()) groups += cursor.getString(0) to ids
                }
            }
            for ((groupId, ids) in groups) {
                val candidates = ArrayList<SimilarityRepresentativeCandidate>()
                for (chunk in ids.chunked(500)) {
                    val placeholders = chunk.joinToString(",") { "?" }
                    val args = chunk.map { it as Any }.toTypedArray()
                    db.query(
                        "SELECT id, qualityScore, isBestInStack, isFavorite FROM photos " +
                            "WHERE id IN ($placeholders) AND status NOT IN ('TRASHED', 'PURGED') " +
                            "AND isPrivate = 0 AND mediaVisibility = 'VISIBLE'",
                        args
                    ).use { cursor ->
                        while (cursor.moveToNext()) {
                            candidates += SimilarityRepresentativeCandidate(
                                id = cursor.getLong(0),
                                qualityScore = cursor.getInt(1),
                                isBestInStack = cursor.getInt(2) != 0,
                                isFavorite = cursor.getInt(3) != 0
                            )
                        }
                    }
                }
                val best = candidates.minWithOrNull(
                    compareByDescending<SimilarityRepresentativeCandidate> { it.isFavorite }
                        .thenByDescending { it.isBestInStack }
                        .thenByDescending { it.qualityScore }
                        .thenBy { it.id }
                ) ?: continue
                db.execSQL(
                    "UPDATE similarity_groups SET representativePhotoId = ? WHERE groupId = ?",
                    arrayOf<Any>(best.id, groupId)
                )
            }
        }

        internal val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `subject_clusters` (" +
                        "`id` INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT, " +
                        "`kind` TEXT NOT NULL, `centroidFp16` BLOB NOT NULL, " +
                        "`coverPhotoId` INTEGER, `itemCount` INTEGER NOT NULL, " +
                        "`createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `subject_cluster_members` (" +
                        "`clusterId` INTEGER NOT NULL, `photoId` INTEGER NOT NULL, " +
                        "`score` REAL NOT NULL, `faceIndex` INTEGER NOT NULL, " +
                        "`updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`clusterId`, `photoId`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_subject_cluster_members_photoId` ON `subject_cluster_members`(`photoId`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `subject_photo_index` (" +
                        "`photoId` INTEGER NOT NULL PRIMARY KEY, `subjectVersion` INTEGER NOT NULL, `scannedAtMillis` INTEGER NOT NULL)"
                )
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE photos ADD COLUMN mimeType TEXT")
                db.execSQL("ALTER TABLE photos ADD COLUMN imageFormat TEXT NOT NULL DEFAULT 'UNKNOWN'")
                db.execSQL("ALTER TABLE photos ADD COLUMN mediaSubtype TEXT NOT NULL DEFAULT 'STANDARD'")
                db.execSQL("ALTER TABLE photos ADD COLUMN isAnimated INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE photos ADD COLUMN motionPhotoType TEXT NOT NULL DEFAULT 'NONE'")
                db.execSQL("ALTER TABLE photos ADD COLUMN motionVideoUri TEXT")
                db.execSQL("ALTER TABLE photos ADD COLUMN motionVideoDurationMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE photos ADD COLUMN motionVideoOffset INTEGER")
                db.execSQL("ALTER TABLE photos ADD COLUMN motionVideoLength INTEGER")
                db.execSQL("ALTER TABLE photos ADD COLUMN pairedMediaStoreKey TEXT")
            }
        }

        fun getInstance(context: Context): FlipYearDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FlipYearDatabase::class.java,
                    "flipyear_cleaner.db"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
