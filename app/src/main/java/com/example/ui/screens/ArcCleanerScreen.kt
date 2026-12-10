package com.example.ui.screens

import android.content.res.Configuration
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.FlipYearImageLoaders
import com.example.ui.LocalMediaAccessEpoch
import com.example.ui.screens.cleaner.GalleryCardDrag
import com.example.ui.screens.cleaner.detectGalleryCardDrag
import com.example.data.PhotoItemEntity
import com.example.sensor.ShakeDetector
import com.example.sensor.rememberHapticEngine
import com.example.ui.CleanerEntrySource
import com.example.ui.CleanerMutationRejection
import com.example.ui.CleanerSessionUndoNotice
import com.example.ui.ActiveCleanerSession
import com.example.ui.CleanupCardItem
import com.example.ui.components.ArcTimeScaleScrubber
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.GalleryActionButton
import com.example.ui.components.GalleryButtonTone
import com.example.ui.components.DecoOrbTone
import com.example.ui.components.DecoPaperGround
import com.example.ui.components.DecoSealButton
import com.example.ui.components.DecoSealOrb
import com.example.ui.components.DecoSheetDragHandle
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.PhotoDetailLightbox
import com.example.ui.components.formatPhotoDateTime
import com.example.ui.components.formatStorageSize
import com.example.ui.components.modalSheetTopClearance
import com.example.ui.components.formatVideoDuration
import com.example.ui.screens.cleaner.BurstComparisonSheet
import com.example.ui.screens.cleaner.CleanupCompletedCelebration
import com.example.ui.screens.cleaner.DecoVermStripButton
import com.example.ui.screens.cleaner.ModernArcSwipeCard
import com.example.ui.screens.gallery.BulkMoveDestinationSheet
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.DecoVermInk
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.TimelineSortOrder
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

private fun CleanupCardItem.matchesDay(day: Int): Boolean = when (this) {
    is CleanupCardItem.SinglePhoto -> photo.day == day
    is CleanupCardItem.BurstStack -> primaryPhoto.day == day || photos.any { it.day == day }
}

data class SessionDecisionRecord(
    val cardKey: String,
    val keptDelta: Int = 0,
    val treasuredKeptDelta: Int = 0,
    val trashedIds: Set<Long> = emptySet(),
    val trashedBytes: Long = 0L
) : java.io.Serializable {
    companion object {
        private const val serialVersionUID = 1L
    }
}

private data class CleanerSessionRestoredSnapshot(
    val processedCount: Int,
    val processedKeys: Set<String>,
    val totalCount: Int,
    val keptCount: Int,
    val favoritedCount: Int,
    val trashedCount: Int,
    val trashedBytes: Long,
    val trashedPhotoIds: Set<Long>
)

// ---------------------------------------------------------------------------
// 摩登画报 · 屏内一次性构件（design-demos/deco-app.html：PaperGround / SealBtn / 印钮）
// ---------------------------------------------------------------------------

/** 干支纪年副标：2026丙午 2025乙巳 2024甲辰 2023癸卯 2022壬寅（含通用六十甲子推算） */
private fun ganzhiOfYear(year: Int): String {
    if (year < 1) return ""
    val stems = arrayOf("甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸")
    val branches = arrayOf("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥")
    val i = Math.floorMod(year - 4, 10)
    val j = Math.floorMod(year - 4, 12)
    return "${stems[i]}${branches[j]}"
}

// 纸地、方章与决断印钮收敛到共享组件 com.example.ui.components.DecoPaperGround /
// DecoSealButton / DecoSealOrb（纸纹 alpha 统一 0.016；方章衬线金墨字 + 48dp 命中区；
// 印钮金环/朱红实印三态，弧形清理与灯箱共用）

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArcCleanerScreen(
    title: String,
    monthNumber: Int?,
    yearNumber: Int? = null,
    queue: List<CleanupCardItem>,
    undoStackDepth: Int,
    onBack: () -> Unit,
    onKeepPhoto: (PhotoItemEntity, Boolean, (Boolean) -> Unit) -> Unit,
    onTrashPhoto: (PhotoItemEntity, (Boolean) -> Unit) -> Unit,
    onKeepEntireStack: (CleanupCardItem.BurstStack, Boolean, (Boolean) -> Unit) -> Unit,
    onKeepBestInStack: (CleanupCardItem.BurstStack, PhotoItemEntity, (Boolean) -> Unit) -> Unit,
    onTrashEntireStack: (CleanupCardItem.BurstStack, (Boolean) -> Unit) -> Unit,
    onAssignPhotosToAlbum: (List<PhotoItemEntity>, String, String?, Int?, Int?, (Boolean) -> Unit) -> Unit = { _, _, _, _, _, done -> done(false) },
    existingAlbums: List<String> = emptyList(),
    availableYears: List<Int> = emptyList(),
    onSelectBestInStack: (String, Long) -> Unit,
    onUndoSession: (Boolean) -> String?,
    onOpenVaultForSession: (Set<Long>) -> Unit = {},
    onOpenTreasureGallery: (year: Int, month: Int) -> Unit = { _, _ -> },
    cleanerMutationRejection: CleanerMutationRejection? = null,
    onConsumeCleanerMutationRejection: () -> Unit = {},
    cleanerSessionUndoNotice: CleanerSessionUndoNotice? = null,
    onConsumeCleanerSessionUndoNotice: () -> Unit = {},
    cleanerSessionId: String = "",
    includeReviewed: Boolean = false,
    entrySource: CleanerEntrySource = CleanerEntrySource.BOOKSHELF,
    initialFocusDay: Int? = null,
    timelineSortOrder: TimelineSortOrder = TimelineSortOrder.NEWEST_FIRST,
    onToggleFavorite: (PhotoItemEntity, Boolean) -> Unit = { p, f -> onKeepPhoto(p, f) {} },
    lightboxPhotoStateSource: List<PhotoItemEntity> = emptyList(),
    restoredSession: ActiveCleanerSession? = null,
    canPersistCompletion: Boolean = true,
    waitingForMedia: Boolean = false,
    galleryPrintModifier: (@Composable (Long) -> Modifier)? = null,
    canActOnMedia: (List<PhotoItemEntity>) -> Boolean = { true },
    onSessionDecision: (SessionDecisionRecord) -> Unit = {},
    onSessionDecisionRollback: (SessionDecisionRecord) -> Unit = {},
    onSessionDecisionReplace: (SessionDecisionRecord, SessionDecisionRecord) -> Unit = { _, _ -> },
    onSessionCompleted: () -> Unit = {},
    shakeUndoEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val galleryMotion = entrySource == CleanerEntrySource.GALLERY
    val mediaAccessEpoch = LocalMediaAccessEpoch.current
    val configuration = LocalConfiguration.current
    val compactLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE && configuration.screenHeightDp < 430
    val largeActionText = LocalDensity.current.fontScale >= 1.25f
    val reflowActions = largeActionText || configuration.screenWidthDp <= 360
    val singleActionHeight = if (reflowActions) 52.dp else 54.dp
    val burstActionHeight = if (reflowActions) 52.dp else 48.dp
    val burstBestHeight = if (largeActionText) 60.dp else 54.dp
    val haptics = rememberHapticEngine()
    val scope = rememberCoroutineScope()

    BackHandler { onBack() }

    var processedCardKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var sessionHistory by remember { mutableStateOf<List<SessionDecisionRecord>>(emptyList()) }
    var restoredSnapshot by remember { mutableStateOf<CleanerSessionRestoredSnapshot?>(null) }
    var lastGalleryLedger by remember(cleanerSessionId) { mutableStateOf<CleanerSessionRestoredSnapshot?>(null) }
    val liveLedger = remember(restoredSession) {
        restoredSession?.let { session ->
            CleanerSessionRestoredSnapshot(
                processedCount = session.processedCount,
                processedKeys = session.cards.filter { it.processed }.mapTo(HashSet()) { it.cardKey },
                totalCount = session.totalCount,
                keptCount = session.entity.keptCount,
                favoritedCount = session.entity.favoritedCount,
                trashedCount = session.entity.trashedCount,
                trashedBytes = session.entity.trashedBytes,
                trashedPhotoIds = session.entity.trashedPhotoIds
            )
        }
    }
    LaunchedEffect(liveLedger) {
        if (liveLedger == null) return@LaunchedEffect
        if (restoredSnapshot == null) restoredSnapshot = liveLedger
        if (galleryMotion) lastGalleryLedger = liveLedger
    }
    val ledger = if (galleryMotion) liveLedger ?: lastGalleryLedger else restoredSnapshot
    val restoredProcessedCount = ledger?.processedCount ?: 0
    val restoredProcessedKeys = ledger?.processedKeys ?: emptySet()
    val restoredTotalCount = ledger?.totalCount ?: 0
    val restoredTrashedPhotoIds = ledger?.trashedPhotoIds ?: emptySet()
    val localUnreflected = remember(sessionHistory, restoredProcessedKeys, galleryMotion) {
        if (galleryMotion) sessionHistory.filterNot { it.cardKey in restoredProcessedKeys } else sessionHistory
    }
    val localTrashedIds = remember(localUnreflected) {
        localUnreflected.flatMapTo(LinkedHashSet()) { it.trashedIds }
    }
    val sessionTrashedIds = restoredTrashedPhotoIds + localTrashedIds
    val sessionKeptCount = (ledger?.keptCount ?: 0) + localUnreflected.sumOf { it.keptDelta }
    val sessionFavoritedCount = (ledger?.favoritedCount ?: 0) + localUnreflected.sumOf { it.treasuredKeptDelta }
    val sessionTrashedCount = (ledger?.trashedCount ?: 0) + localTrashedIds.count { it !in restoredTrashedPhotoIds }
    val sessionTrashedBytes = (ledger?.trashedBytes ?: 0L) + localUnreflected.sumOf { it.trashedBytes }

    var pendingRestoreFocusKey by remember(cleanerSessionId) { mutableStateOf<String?>(null) }
    var galleryRestoredFocus by remember(cleanerSessionId) { mutableStateOf<Pair<String, Long>?>(null) }
    var galleryRevealRequest by remember(cleanerSessionId) { mutableStateOf<Pair<String, Long>?>(null) }

    fun recordDecision(record: SessionDecisionRecord) {
        val supersededRecord = sessionHistory.lastOrNull { it.cardKey == record.cardKey }
        if (supersededRecord != null) {
            sessionHistory = sessionHistory.filterNot { it.cardKey == record.cardKey }
        }
        processedCardKeys = processedCardKeys + record.cardKey
        sessionHistory = sessionHistory + record
        if (supersededRecord != null) {
            onSessionDecisionReplace(supersededRecord, record)
        } else {
            onSessionDecision(record)
        }
    }

    LaunchedEffect(cleanerMutationRejection) {
        val rejection = cleanerMutationRejection ?: return@LaunchedEffect
        if (rejection.cardKey in processedCardKeys) {
            processedCardKeys = processedCardKeys - rejection.cardKey
            val rejectedRecord = sessionHistory.lastOrNull { it.cardKey == rejection.cardKey }
            sessionHistory = sessionHistory.filterNot { it.cardKey == rejection.cardKey }
            rejectedRecord?.let(onSessionDecisionRollback)
        }
        onConsumeCleanerMutationRejection()
    }

    LaunchedEffect(cleanerSessionUndoNotice) {
        val notice = cleanerSessionUndoNotice ?: return@LaunchedEffect
        if (notice.sessionId == cleanerSessionId) {
            processedCardKeys = processedCardKeys - notice.cardKey
            val rolledBackRecord = sessionHistory.lastOrNull { it.cardKey == notice.cardKey }
            sessionHistory = sessionHistory.filterNot { it.cardKey == notice.cardKey }
            if (galleryMotion) {
                // The restore and ledger rollback were committed atomically by the ViewModel.
                pendingRestoreFocusKey = notice.cardKey
                galleryRevealRequest = notice.cardKey to notice.requestId
            } else {
                rolledBackRecord?.let(onSessionDecisionRollback)
            }
        }
        onConsumeCleanerSessionUndoNotice()
    }

    var onlyFocusedDay by rememberSaveable(initialFocusDay) { mutableStateOf(false) }

    val liveProcessedSessionKeys = restoredSession?.cards
        ?.filter { it.processed }
        ?.mapTo(HashSet()) { it.cardKey }
        ?: emptySet()
    val activeSessionQueue = remember(queue, processedCardKeys, restoredProcessedKeys, liveProcessedSessionKeys) {
        val hiddenKeys = processedCardKeys + restoredProcessedKeys + liveProcessedSessionKeys
        if (hiddenKeys.isEmpty()) queue
        else queue.filter { it.stableKey !in hiddenKeys }
    }

    val focusedDayCount = remember(activeSessionQueue, initialFocusDay) {
        if (initialFocusDay != null) activeSessionQueue.count { it.matchesDay(initialFocusDay) } else 0
    }
    val displayedQueue = remember(activeSessionQueue, initialFocusDay, onlyFocusedDay) {
        if (initialFocusDay != null && onlyFocusedDay) {
            activeSessionQueue.filter { it.matchesDay(initialFocusDay) }
        } else {
            activeSessionQueue
        }
    }

    var inspectingStack by remember { mutableStateOf<CleanupCardItem.BurstStack?>(null) }
    var assignmentTarget by remember { mutableStateOf<CleanupCardItem?>(null) }
    var lightboxPhoto by remember { mutableStateOf<PhotoItemEntity?>(null) }
    var lightboxContextPhotos by remember { mutableStateOf<List<PhotoItemEntity>>(emptyList()) }
    var resumeBurstGroupIdAfterLightbox by remember { mutableStateOf<String?>(null) }
    var shakeVisualPulse by remember { mutableStateOf(false) }
    var previousQueueKeys by remember { mutableStateOf<List<String>>(emptyList()) }
    var awaitingUndoRestore by remember { mutableStateOf(false) }
    val initialQueueCount = maxOf(
        restoredTotalCount,
        if (galleryMotion && restoredTotalCount > 0) restoredTotalCount
        else displayedQueue.size + restoredProcessedCount + processedCardKeys.size,
        1
    )

    fun performSessionUndo(triggeredByShake: Boolean): Boolean {
        val restoredKey = onUndoSession(triggeredByShake) ?: return false
        if (galleryMotion) return true // wait for the persisted undo notice before moving cards
        awaitingUndoRestore = true
        processedCardKeys = processedCardKeys - restoredKey
        val lastIdx = sessionHistory.indexOfLast { it.cardKey == restoredKey }
        val rolledBackRecord = if (lastIdx >= 0) {
            sessionHistory[lastIdx].also {
                sessionHistory = sessionHistory.toMutableList().also { mutable -> mutable.removeAt(lastIdx) }
            }
        } else {
            null
        }
        rolledBackRecord?.let(onSessionDecisionRollback)
        pendingRestoreFocusKey = restoredKey
        return true
    }

    val committingCards = remember { mutableSetOf<String>() }
    fun commitDecision(record: SessionDecisionRecord, apply: ((Boolean) -> Unit) -> Unit) {
        if (!committingCards.add(record.cardKey)) return
        apply { success ->
            committingCards.remove(record.cardKey)
            if (success) recordDecision(record)
        }
    }
    val handleTrashSingle: (PhotoItemEntity) -> Unit = trashSingle@{ photo ->
        if (!canActOnMedia(listOf(photo))) return@trashSingle
        commitDecision(
            SessionDecisionRecord(
                cardKey = "single_${photo.id}",
                trashedIds = setOf(photo.id),
                trashedBytes = if (photo.isSample) 0 else photo.fileSizeBytes
            )
        ) { done -> onTrashPhoto(photo, done) }
    }
    val handleKeepSingle: (PhotoItemEntity, Boolean) -> Unit = keepSingle@{ photo, favorite ->
        if (!canActOnMedia(listOf(photo))) return@keepSingle
        commitDecision(
            SessionDecisionRecord(
                cardKey = "single_${photo.id}",
                keptDelta = 1,
                treasuredKeptDelta = if (favorite || photo.isFavorite) 1 else 0
            )
        ) { done -> onKeepPhoto(photo, favorite, done) }
    }
    val handleKeepEntireStack: (CleanupCardItem.BurstStack, Boolean) -> Unit = keepStack@{ stack, favorite ->
        if (!canActOnMedia(stack.photos)) return@keepStack
        commitDecision(
            SessionDecisionRecord(
                cardKey = stack.stableKey,
                keptDelta = stack.photos.size,
                treasuredKeptDelta = stack.photos.count { it.isFavorite } +
                    if (favorite && !stack.bestPhoto.isFavorite) 1 else 0
            )
        ) { done -> onKeepEntireStack(stack, favorite, done) }
    }
    val handleKeepBestInStack: (CleanupCardItem.BurstStack, PhotoItemEntity) -> Unit = keepBest@{ stack, chosen ->
        if (!canActOnMedia(stack.photos)) return@keepBest
        val others = stack.photos.filter { it.id != chosen.id }
        commitDecision(
            SessionDecisionRecord(
                cardKey = stack.stableKey,
                keptDelta = 1,
                treasuredKeptDelta = if (chosen.isFavorite) 1 else 0,
                trashedIds = others.mapTo(HashSet()) { it.id },
                trashedBytes = others.filterNot { it.isSample }.sumOf { it.fileSizeBytes }
            )
        ) { done -> onKeepBestInStack(stack, chosen, done) }
    }
    val handleTrashEntireStack: (CleanupCardItem.BurstStack) -> Unit = trashStack@{ stack ->
        if (!canActOnMedia(stack.photos)) return@trashStack
        commitDecision(
            SessionDecisionRecord(
                cardKey = stack.stableKey,
                trashedIds = stack.photos.mapTo(HashSet()) { it.id },
                trashedBytes = stack.photos.filterNot { it.isSample }.sumOf { it.fileSizeBytes }
            )
        ) { done -> onTrashEntireStack(stack, done) }
    }

    val shakeDetector = remember(context) { ShakeDetector(context) }
    LaunchedEffect(shakeDetector, shakeUndoEnabled) {
        if (!shakeUndoEnabled) return@LaunchedEffect
        shakeDetector.shakeEvents.collect {
            val undone = performSessionUndo(triggeredByShake = true)
            if (undone) {
                haptics.undoPulse()
                shakeVisualPulse = true
                delay(1600)
                shakeVisualPulse = false
            }
        }
    }

    LaunchedEffect(displayedQueue) {
        val currentKeys = displayedQueue.map { it.stableKey }
        if (awaitingUndoRestore && currentKeys.size > previousQueueKeys.size) {
            val prevSet = previousQueueKeys.toHashSet()
            val newlyRestored = currentKeys.firstOrNull { it !in prevSet }
            if (newlyRestored != null) {
                pendingRestoreFocusKey = newlyRestored
            }
            awaitingUndoRestore = false
        }
        previousQueueKeys = currentKeys

        val currentInspect = inspectingStack ?: return@LaunchedEffect
        val updated = displayedQueue.filterIsInstance<CleanupCardItem.BurstStack>()
            .firstOrNull { it.groupId == currentInspect.groupId }
        inspectingStack = updated
    }

    DecoPaperGround(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Bar — 方章返回/撤销 + 画报题名 + 已释放空间朱红计费章
            val isDarkHeader = LocalIsDarkTheme.current
            val vermInk = DecoVermInk
            val stackedHeader = !compactLandscape && (configuration.screenWidthDp <= 360 || largeActionText)
            @Composable fun headerTitle(modifier: Modifier) {
                Column(modifier = modifier) {
                    Text(
                        text = title,
                        modifier = Modifier.testTag("cleaner_header_title"),
                        style = if (stackedHeader) DecoType.Heading else DecoType.Page,
                        color = DecoInkOnGround,
                        maxLines = if (stackedHeader) 2 else 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            displayedQueue.isEmpty() -> stringResource(R.string.cleaner_finished)
                            onlyFocusedDay && initialFocusDay != null -> stringResource(R.string.cleaner_remaining_day, initialFocusDay, displayedQueue.size)
                            includeReviewed && restoredProcessedCount > 0 -> stringResource(R.string.cleaner_restored_remaining, displayedQueue.size)
                            includeReviewed -> stringResource(R.string.cleaner_revisit_remaining, displayedQueue.size)
                            restoredProcessedCount > 0 -> stringResource(R.string.cleaner_restored_pending, displayedQueue.size)
                            else -> stringResource(R.string.cleaner_remaining_pending, displayedQueue.size)
                        },
                        style = DecoType.Meta,
                        color = DecoGold,
                        modifier = Modifier.semantics {
                            liveRegion = LiveRegionMode.Polite
                        }
                    )
                }
            }
            @Composable fun backSeal() {
                DecoSealButton(
                    labelTop = stringResource(R.string.cleaner_seal_back_top),
                    labelBottom = stringResource(R.string.cleaner_seal_back_bottom),
                    onClick = onBack,
                    modifier = Modifier.testTag("cleaner_back_button")
                )
            }
            @Composable fun storageCounter() {
                // Dynamic Session Reclaimable Storage Chip (deco 画片章 · 等价迁移)
                val hasTrashedInSession = sessionTrashedBytes > 0L
                Surface(
                    shape = RoundedCornerShape(3.dp),
                    color = DecoMat.copy(alpha = 0.9f),
                    border = BorderStroke(
                        1.dp,
                        if (hasTrashedInSession) DecoVerm.copy(alpha = 0.6f) else DecoGold.copy(alpha = 0.55f)
                    ),
                    shadowElevation = 0.dp,
                    modifier = Modifier.testTag("dynamic_storage_counter")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (hasTrashedInSession) DecoVerm else DecoGold.copy(alpha = 0.45f))
                        )
                        Text(
                            text = formatStorageSize(sessionTrashedBytes),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = if (hasTrashedInSession) vermInk else DecoInkOnGround.copy(alpha = 0.72f)
                        )
                    }
                }
            }
            @Composable fun undoSeal() {
                DecoSealButton(
                    labelTop = stringResource(R.string.cleaner_seal_undo_top),
                    labelBottom = stringResource(R.string.cleaner_seal_undo_bottom),
                    onClick = {
                        if (performSessionUndo(triggeredByShake = false)) {
                            haptics.undoPulse()
                        }
                    },
                    enabled = undoStackDepth > 0,
                    modifier = Modifier.testTag("cleaner_undo_button")
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    backSeal()
                    if (stackedHeader) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        headerTitle(Modifier.weight(1f))
                    }
                    storageCounter()
                    undoSeal()
                }
                if (stackedHeader) {
                    headerTitle(Modifier.fillMaxWidth().padding(horizontal = 4.dp))
                }
            }

            // 金刻度进度：24 格金尺（已决=实金 / 未决=弱金）
            if (initialQueueCount > 0) {
                val progressTarget = (1f - (displayedQueue.size.toFloat() / initialQueueCount.toFloat())).coerceIn(0.04f, 1f)
                // State<Float> 不解构：动画值只在 Canvas 绘制期读取，弹簧推进期间 0 重组
                // （此前 24 个 Box 随 animateFloatAsState 每帧整体重组）
                val animatedProgressState = animateFloatAsState(
                    targetValue = if (displayedQueue.isEmpty()) 1f else progressTarget,
                    animationSpec = spring(stiffness = Spring.StiffnessLow),
                    label = "cleaner_progress"
                )
                val rulerGold = DecoGold
                val queueDrained = displayedQueue.isEmpty()
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 4.dp)
                        .height(4.dp)
                ) {
                    val segmentCount = 24
                    val gapPx = 3.dp.toPx()
                    val segmentWidth = (size.width - gapPx * (segmentCount - 1)) / segmentCount
                    val corner = CornerRadius(1.dp.toPx())
                    val filledSegments = (animatedProgressState.value * segmentCount)
                        .roundToInt()
                        .coerceIn(0, segmentCount)
                    val dimGold = rulerGold.copy(alpha = 0.22f)
                    for (index in 0 until segmentCount) {
                        drawRoundRect(
                            color = if (index < filledSegments || queueDrained) rulerGold else dimGold,
                            topLeft = Offset(index * (segmentWidth + gapPx), 0f),
                            size = Size(segmentWidth, size.height),
                            cornerRadius = corner
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = shakeVisualPulse,
                enter = fadeIn() + slideInVertically(),
                exit = fadeOut() + slideOutVertically()
            ) {
                // 摇一摇撤销 · 朱红通栏脉冲 toast（纸黄字压朱红底）
                Surface(
                    shape = RoundedCornerShape(3.dp),
                    color = DecoVerm,
                    border = BorderStroke(1.dp, DecoPaperCream.copy(alpha = 0.22f)),
                    modifier = Modifier.padding(bottom = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DecoIcon(
                            kind = DecoIconKind.PHONE,
                            color = DecoPaperCream,
                            iconSize = 15.dp
                        )
                        Text(
                            text = stringResource(R.string.shake_undo_toast),
                            style = DecoType.Reading,
                            color = DecoPaperCream
                        )
                    }
                }
            }

            var completionPersisted by rememberSaveable { mutableStateOf(false) }
            val queueKeys = remember(queue) { queue.mapTo(HashSet()) { it.stableKey } }
            val waitingForAccess = restoredSession?.cards.orEmpty().any {
                !it.processed && it.cardKey !in processedCardKeys && it.cardKey !in queueKeys
            }
            val completionBlocked = waitingForAccess || waitingForMedia
            LaunchedEffect(activeSessionQueue.isEmpty(), canPersistCompletion, completionBlocked) {
                if (!completionBlocked && !completionPersisted && canPersistCompletion && activeSessionQueue.isEmpty() &&
                    (processedCardKeys.isNotEmpty() || restoredTotalCount > 0)
                ) {
                    completionPersisted = true
                    onSessionCompleted()
                }
            }

            if (displayedQueue.isEmpty() && activeSessionQueue.isEmpty() && waitingForMedia) {
                Box(Modifier.weight(1f).fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.scan_cleaner_waiting_for_media), color = DecoInkOnGround)
                }
            } else if (displayedQueue.isEmpty() && waitingForAccess) {
                Text(stringResource(R.string.cleaner_access_paused), color = DecoInkOnGround, modifier = Modifier.padding(20.dp))
            } else if (displayedQueue.isEmpty()) {
                CleanupCompletedCelebration(
                    title = title,
                    monthNumber = monthNumber,
                    completedDay = if (onlyFocusedDay) initialFocusDay else null,
                    remainingInFullQueue = if (onlyFocusedDay) activeSessionQueue.size else 0,
                    sessionKeptCount = sessionKeptCount,
                    sessionFavoritedCount = sessionFavoritedCount,
                    sessionTrashedCount = sessionTrashedCount,
                    sessionTrashedBytes = sessionTrashedBytes,
                    entrySource = entrySource,
                    onContinueFullMonth = { onlyFocusedDay = false },
                    onOpenVault = { onOpenVaultForSession(sessionTrashedIds) },
                    onOpenMonthlyTreasures = if (yearNumber != null && monthNumber != null) {
                        { onOpenTreasureGallery(yearNumber, monthNumber) }
                    } else {
                        null
                    },
                    onUndoLast = if (undoStackDepth > 0) {
                        {
                            if (performSessionUndo(triggeredByShake = false)) haptics.undoPulse()
                        }
                    } else {
                        null
                    },
                    onDone = onBack,
                    modifier = Modifier.weight(1f)
                )
            } else {
                val initialFocusIndex = remember(initialFocusDay) {
                    if (initialFocusDay != null) {
                        displayedQueue.indexOfFirst { it.matchesDay(initialFocusDay) }.coerceAtLeast(0)
                    } else {
                        0
                    }
                }
                val pagerState = rememberPagerState(
                    initialPage = initialFocusIndex.coerceIn(0, displayedQueue.lastIndex),
                    pageCount = { displayedQueue.size }
                )
                var hasAppliedInitialFocus by remember(initialFocusDay) {
                    mutableStateOf(initialFocusDay == null || displayedQueue.isNotEmpty())
                }
                var previousOnlyFocusedDay by remember(initialFocusDay) { mutableStateOf(onlyFocusedDay) }

                val safePage = pagerState.currentPage.coerceIn(0, displayedQueue.lastIndex)
                val activeItem = displayedQueue[safePage]
                val legacyDragOffsetY = remember(activeItem.stableKey) { mutableFloatStateOf(0f) }
                val galleryDrag = if (galleryMotion) remember(activeItem.stableKey) { GalleryCardDrag() } else null
                val activeDragOffsetY = galleryDrag?.offset ?: legacyDragOffsetY
                if (galleryDrag != null) DisposableEffect(galleryDrag) {
                    onDispose { galleryDrag.cancel() }
                }

                val pendingRestoreIndex = pendingRestoreFocusKey?.let { key ->
                    displayedQueue.indexOfFirst { it.stableKey == key }
                } ?: -1
                LaunchedEffect(displayedQueue.size, pendingRestoreFocusKey, pendingRestoreIndex, onlyFocusedDay) {
                    if (displayedQueue.isEmpty()) return@LaunchedEffect
                    val restoreKey = pendingRestoreFocusKey
                    if (restoreKey != null) {
                        val restoreIdx = pendingRestoreIndex
                        if (restoreIdx in displayedQueue.indices) {
                            if (restoreIdx != pagerState.currentPage) pagerState.scrollToPage(restoreIdx)
                            if (galleryMotion) galleryRestoredFocus = galleryRevealRequest?.takeIf { it.first == restoreKey }
                            pendingRestoreFocusKey = null
                        } else if (!galleryMotion) {
                            pendingRestoreFocusKey = null
                        }
                    } else if (onlyFocusedDay != previousOnlyFocusedDay) {
                        previousOnlyFocusedDay = onlyFocusedDay
                        val targetIdx = if (!onlyFocusedDay && initialFocusDay != null) {
                            displayedQueue.indexOfFirst { it.matchesDay(initialFocusDay) }.coerceAtLeast(0)
                        } else {
                            0
                        }
                        if (targetIdx in displayedQueue.indices) {
                            runCatching { pagerState.scrollToPage(targetIdx) }
                        }
                    } else if (!hasAppliedInitialFocus && initialFocusDay != null) {
                        hasAppliedInitialFocus = true
                        val targetIdx = displayedQueue.indexOfFirst { it.matchesDay(initialFocusDay) }.coerceAtLeast(0)
                        if (targetIdx in displayedQueue.indices && targetIdx != pagerState.currentPage) {
                            runCatching { pagerState.scrollToPage(targetIdx) }
                        }
                    } else if (pagerState.currentPage >= displayedQueue.size) {
                        runCatching { pagerState.scrollToPage(displayedQueue.lastIndex.coerceAtLeast(0)) }
                    }
                }

                LaunchedEffect(pagerState) {
                    snapshotFlow { pagerState.currentPage }
                        .drop(1)
                        .distinctUntilChanged()
                        .collect {
                            haptics.pageFlipLift()
                        }
                }

                @Composable
                fun cleanerDateStrip() {
                // Frameless Live Date Status Strip & Optional Single-Day Isolation Toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (compactLandscape) 4.dp else 20.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(DecoGround.copy(alpha = 0.42f))
                            .border(1.dp, DecoGold.copy(alpha = 0.5f), RoundedCornerShape(3.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .semantics(mergeDescendants = true) {}
                            .testTag("cleaner_active_date_pill")
                    ) {
                        DecoIcon(
                            kind = DecoIconKind.CALENDAR,
                            color = DecoGold,
                            iconSize = 12.dp
                        )
                        Text(
                            text = stringResource(R.string.cleaner_active_date_progress, activeItem.primaryPhoto.month, activeItem.primaryPhoto.day, safePage + 1, displayedQueue.size),
                            style = DecoType.Meta,
                            color = DecoInkOnGround
                        )
                    }

                    if (initialFocusDay != null && (focusedDayCount > 0 || onlyFocusedDay)) {
                        val onGold = if (isDarkHeader) DecoGround else DecoMat
                        Surface(
                            onClick = { onlyFocusedDay = !onlyFocusedDay },
                            shape = RoundedCornerShape(3.dp),
                            color = if (onlyFocusedDay) DecoGold else Color.Transparent,
                            border = BorderStroke(1.dp, if (onlyFocusedDay) DecoGold else DecoGold.copy(alpha = 0.5f)),
                            modifier = Modifier.testTag("cleaner_day_filter_toggle")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                DecoIcon(
                                    kind = DecoIconKind.FILTER,
                                    color = if (onlyFocusedDay) onGold else DecoGold,
                                    iconSize = 12.dp
                                )
                                Text(
                                    text = if (onlyFocusedDay) {
                                        stringResource(R.string.cleaner_only_day_active, initialFocusDay)
                                    } else {
                                        stringResource(R.string.cleaner_only_day_enable, initialFocusDay, focusedDayCount)
                                    },
                                    fontSize = 12.sp,
                                    fontFamily = DecoDisplayFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (onlyFocusedDay) onGold else DecoInkOnGround
                                    )
                            }
                        }
                    }
                }

                }

                @Composable
                fun cleanerMediaStage(modifier: Modifier = Modifier) {
                // Curved Chronological Arc Stage
                BoxWithConstraints(
                    modifier = modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    // 卡宽同时受宽与高约束：卡比例 0.75（宽:高），纵向溢出会压住日期 pill 与金刻度
                    val widthShare = if (compactLandscape) 0.82f else 0.75f
                    val cardWidth = minOf(
                        (maxWidth * widthShare).coerceAtMost(326.dp),
                        (maxHeight * 0.92f) * 0.75f
                    ).coerceAtLeast(96.dp)
                    val sidePad = ((maxWidth - cardWidth) / 2f).coerceAtLeast(24.dp)
                    val liveDensity = LocalDensity.current
                    val heroArtworkSize = if (galleryMotion) with(liveDensity) {
                        (cardWidth.toPx() / 0.75f).roundToInt().coerceIn(480, 960)
                    } else 960
                    val nextPhoto = displayedQueue.getOrNull(safePage + 1)?.primaryPhoto
                    if (galleryMotion && nextPhoto != null && !nextPhoto.isVideo && !nextPhoto.isAnimated) {
                        val uri = nextPhoto.contentUri
                        if (!uri.isNullOrBlank() && uri.startsWith("content://media/")) {
                            DisposableEffect(uri, nextPhoto.mediaStoreKey, mediaAccessEpoch, heroArtworkSize) {
                                val loader = FlipYearImageLoaders.getMediaImageLoader(context)
                                val request = FlipYearImageLoaders.buildPhotoImageRequest(
                                    context, uri, nextPhoto.mediaStoreKey, mediaAccessEpoch,
                                    isVideo = false, tier = ImageDownsampleTier.HERO_CARD,
                                    overrideSizePx = heroArtworkSize
                                )
                                val preload = loader.enqueue(request)
                                onDispose { preload.dispose() }
                            }
                        }
                    }

                    HorizontalPager(
                        state = pagerState,
                        key = if (galleryMotion) { index -> displayedQueue.getOrNull(index)?.stableKey ?: index } else null,
                        pageSize = PageSize.Fixed(cardWidth),
                        contentPadding = PaddingValues(horizontal = sidePad),
                        pageSpacing = 12.dp,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("arc_timeline_pager")
                    ) { index ->
                        val item = displayedQueue.getOrNull(index) ?: return@HorizontalPager
                        val isFocused = index == safePage

                        key(item.stableKey) {
                            Box(
                                contentAlignment = if (compactLandscape) Alignment.Center else Alignment.BottomCenter,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(bottom = if (compactLandscape) 0.dp else 4.dp)
                            ) {
                                ModernArcSwipeCard(
                                    item = item,
                                    pageOffsetProvider = {
                                        val raw = pagerState.currentPageOffsetFraction
                                        val safeFrac = if (raw.isFinite()) raw else 0f
                                        (pagerState.currentPage - index) + safeFrac
                                    },
                                    isFocused = isFocused,
                                    isVideoPlaybackActive = isFocused && lightboxPhoto == null,
                                    haptics = haptics,
                                    onSwipeUpTrash = {
                                        if (!galleryMotion) haptics.swipeDeleteConfirm()
                                        when (item) {
                                            is CleanupCardItem.SinglePhoto -> handleTrashSingle(item.photo)
                                            is CleanupCardItem.BurstStack -> handleTrashEntireStack(item)
                                        }
                                    },
                                    onSwipeDownKeep = {
                                        if (!galleryMotion) haptics.swipeKeepConfirm()
                                        when (item) {
                                            is CleanupCardItem.SinglePhoto -> handleKeepSingle(item.photo, false)
                                            is CleanupCardItem.BurstStack -> handleKeepEntireStack(item, false)
                                        }
                                    },
                                    onFavoriteAction = {
                                        haptics.swipeKeepConfirm()
                                        when (item) {
                                            is CleanupCardItem.SinglePhoto -> handleKeepSingle(item.photo, true)
                                            is CleanupCardItem.BurstStack -> handleKeepEntireStack(item, true)
                                        }
                                    },
                                    onTapCard = {
                                        when {
                                            !isFocused -> scope.launch {
                                                if (index in displayedQueue.indices) {
                                                    runCatching { pagerState.animateScrollToPage(index) }
                                                }
                                            }
                                            item is CleanupCardItem.BurstStack -> inspectingStack = item
                                            item is CleanupCardItem.SinglePhoto -> {
                                                resumeBurstGroupIdAfterLightbox = null
                                                lightboxContextPhotos = displayedQueue.map { it.primaryPhoto }
                                                lightboxPhoto = item.photo
                                            }
                                        }
                                    },
                                    onOpenFullscreen = { photo ->
                                        resumeBurstGroupIdAfterLightbox = null
                                        lightboxContextPhotos = if (item is CleanupCardItem.BurstStack) {
                                            item.photos
                                        } else {
                                            displayedQueue.map { it.primaryPhoto }
                                        }
                                        lightboxPhoto = photo
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    externalDragOffsetY = if (isFocused) activeDragOffsetY else null,
                                    galleryMotion = galleryMotion,
                                    galleryDrag = if (isFocused) galleryDrag else null,
                                    heroArtworkSizePx = heroArtworkSize,
                                    galleryUndoRequest = galleryRestoredFocus?.takeIf { it.first == item.stableKey }?.second,
                                    onGalleryUndoRevealed = { request ->
                                        if (galleryRestoredFocus?.second == request) galleryRestoredFocus = null
                                    },
                                    gallerySharedPrint = if (galleryMotion && isFocused && item is CleanupCardItem.SinglePhoto) {
                                        galleryPrintModifier?.invoke(item.photo.id) ?: Modifier
                                    } else Modifier
                                )
                            }
                        }
                    }
                }

                }

                @Composable
                fun cleanerScrubber() {
                // Interactive "Arc as Time Scale" scrubber with Burst markers
                if (!compactLandscape) {
                    ArcTimeScaleScrubber(
                        queue = displayedQueue,
                        currentIndex = safePage,
                        sortOrder = timelineSortOrder,
                        onJumpToIndex = { targetIdx ->
                            if (targetIdx in displayedQueue.indices && targetIdx != pagerState.currentPage) {
                                scope.launch {
                                    runCatching { pagerState.scrollToPage(targetIdx) }
                                }
                            }
                        },
                        modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                    )
                }

                }

                @Composable
                fun cleanerMetadataRow() {
                    val photo = activeItem.primaryPhoto
                    val location = photo.locationName.orEmpty()
                    val showDuration = !compactLandscape && photo.isVideo
                    val size = formatStorageSize(activeItem.totalBytes).replace(' ', '\u00a0')
                    val metadataLine = buildString {
                        append(formatPhotoDateTime(photo.takenAtMillis))
                        if (location.isNotEmpty()) {
                            append(" · ")
                            append(location)
                        }
                        if (showDuration) {
                            append(" · ")
                            append(formatVideoDuration(photo.durationMs))
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .padding(horizontal = if (compactLandscape) 4.dp else 24.dp)
                            .testTag("cleaner_metadata"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = metadataLine,
                            style = DecoType.Data,
                            color = DecoInkOnGround,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).testTag("cleaner_metadata_datetime")
                        )
                        Text(
                            text = size,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = DecoInkOnGround.copy(alpha = 0.72f),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.testTag("cleaner_metadata_size")
                        )
                    }
                }

                @Composable
                fun cleanerBurstBestAccessory(current: CleanupCardItem.BurstStack) {
                    // 朱红通栏主 CTA：最佳帧缩图 + 画质/省空间徽章
                    val keepBestTitle = stringResource(R.string.cleaner_keep_best_only)
                    val keepBestDetail = stringResource(R.string.cleaner_keep_best_detail, current.bestPhoto.qualityScore, current.photos.size - 1)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(burstBestHeight)
                            .clip(RoundedCornerShape(3.dp))
                            .background(DecoVerm)
                            .border(1.dp, DecoPaperCream.copy(alpha = 0.22f), RoundedCornerShape(3.dp))
                            .semantics(mergeDescendants = true) {
                                contentDescription = "$keepBestTitle。$keepBestDetail"
                            }
                            .clickable(role = Role.Button) {
                                haptics.swipeDeleteConfirm()
                                handleKeepBestInStack(current, current.bestPhoto)
                            }
                            .padding(horizontal = 10.dp)
                            .testTag("keep_best_burst_button")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .border(1.2.dp, DecoGold, RoundedCornerShape(2.dp))
                                    .clickable {
                                        resumeBurstGroupIdAfterLightbox = null
                                        lightboxContextPhotos = current.photos
                                        lightboxPhoto = current.bestPhoto
                                    }
                                    .testTag("burst_best_thumb_preview")
                            ) {
                                PhotoArtwork(
                                    photo = current.bestPhoto,
                                    contentDescription = stringResource(R.string.cleaner_open_best_preview_cd),
                                    showVideoBadge = false,
                                    downsampleTier = ImageDownsampleTier.GRID_THUMB,
                                    targetSizePx = 128,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.cleaner_keep_best_only),
                                    fontSize = if (largeActionText) 15.sp else 18.sp,
                                    fontFamily = DecoDisplayFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                    color = DecoPaperCream,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.cleaner_keep_best_detail, current.bestPhoto.qualityScore, current.photos.size - 1),
                                    fontSize = 12.sp,
                                    fontFamily = DecoDisplayFontFamily,
                                    color = DecoPaperCream.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!largeActionText) Surface(
                                shape = RoundedCornerShape(2.dp),
                                color = DecoPaperCream.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.7f))
                            ) {
                                Text(
                                    text = stringResource(R.string.cleaner_save_size, formatStorageSize(current.nonBestBytes)),
                                    style = DecoType.Meta,
                                    color = DecoPaperCream,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                fun settlePadGesture(
                    velocityY: Float,
                    cancelled: Boolean,
                    trashThresholdPx: Float,
                    keepThresholdPx: Float,
                    flingMinDistancePx: Float,
                    flingVelocityPxPerSec: Float,
                    exitUpPx: Float,
                    exitDownPx: Float,
                    current: CleanupCardItem.SinglePhoto
                ) {
                    val currentY = activeDragOffsetY.floatValue
                    val shouldTrash = !cancelled && (currentY < -trashThresholdPx ||
                        (velocityY < -flingVelocityPxPerSec && currentY < -flingMinDistancePx))
                    val shouldKeep = !cancelled && (currentY > keepThresholdPx ||
                        (velocityY > flingVelocityPxPerSec && currentY > flingMinDistancePx))
                    scope.launch {
                        when {
                            shouldTrash -> {
                                animate(
                                    initialValue = activeDragOffsetY.floatValue,
                                    targetValue = -exitUpPx,
                                    initialVelocity = velocityY,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                ) { value, _ -> activeDragOffsetY.floatValue = value }
                                haptics.swipeDeleteConfirm()
                                handleTrashSingle(current.photo)
                                delay(320L)
                                activeDragOffsetY.floatValue = 0f
                            }
                            shouldKeep -> {
                                animate(
                                    initialValue = activeDragOffsetY.floatValue,
                                    targetValue = exitDownPx,
                                    initialVelocity = velocityY,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                ) { value, _ -> activeDragOffsetY.floatValue = value }
                                haptics.swipeKeepConfirm()
                                handleKeepSingle(current.photo, false)
                                delay(320L)
                                activeDragOffsetY.floatValue = 0f
                            }
                            else -> {
                                animate(
                                    initialValue = activeDragOffsetY.floatValue,
                                    targetValue = 0f,
                                    initialVelocity = velocityY,
                                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                                ) { value, _ -> activeDragOffsetY.floatValue = value }
                            }
                        }
                    }
                }

                @Composable
                fun cleanerSingleGesturePad(current: CleanupCardItem.SinglePhoto) {
                    val padCd = stringResource(R.string.cleaner_gesture_pad_cd)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(burstBestHeight)
                            .clip(RoundedCornerShape(3.dp))
                            .background(DecoGround.copy(alpha = 0.42f))
                            .border(1.dp, DecoGold.copy(alpha = 0.45f), RoundedCornerShape(3.dp))
                            .semantics(mergeDescendants = true) { contentDescription = padCd }
                            .pointerInput(current.stableKey, galleryDrag) {
                                if (galleryDrag != null) {
                                    detectGalleryCardDrag(
                                        galleryDrag, scope, haptics,
                                        recycle = { handleTrashSingle(current.photo) },
                                        keep = { handleKeepSingle(current.photo, false) }
                                    )
                                    return@pointerInput
                                }
                                val trashThresholdPx = 78.dp.toPx()
                                val keepThresholdPx = 76.dp.toPx()
                                val flingMinDistancePx = 42.dp.toPx()
                                val maxUpDragPx = 260.dp.toPx()
                                val maxDownDragPx = 180.dp.toPx()
                                val exitUpPx = 420.dp.toPx()
                                val exitDownPx = 320.dp.toPx()
                                val flingVelocityPxPerSec = 560.dp.toPx()
                                var velocityTracker = VelocityTracker()
                                var lastDragPosition = Offset.Zero
                                var crossedDirection = 0
                                detectVerticalDragGestures(
                                    onDragStart = { offset ->
                                        velocityTracker = VelocityTracker()
                                        velocityTracker.addPosition(SystemClock.uptimeMillis(), offset)
                                        lastDragPosition = offset
                                        crossedDirection = 0
                                    },
                                    onVerticalDrag = { change, dragAmount ->
                                        change.consume()
                                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                                        lastDragPosition = change.position
                                        val next = (activeDragOffsetY.floatValue + dragAmount).coerceIn(-maxUpDragPx, maxDownDragPx)
                                        val nextDirection = when {
                                            next < -trashThresholdPx -> -1
                                            next > keepThresholdPx -> 1
                                            else -> 0
                                        }
                                        if (nextDirection != 0 && nextDirection != crossedDirection) {
                                            haptics.swipeThresholdDetent(isTrash = nextDirection == -1)
                                        }
                                        crossedDirection = nextDirection
                                        activeDragOffsetY.floatValue = next
                                    },
                                    onDragEnd = {
                                        velocityTracker.addPosition(SystemClock.uptimeMillis(), lastDragPosition)
                                        settlePadGesture(
                                            velocityY = velocityTracker.calculateVelocity().y,
                                            cancelled = false,
                                            trashThresholdPx = trashThresholdPx,
                                            keepThresholdPx = keepThresholdPx,
                                            flingMinDistancePx = flingMinDistancePx,
                                            flingVelocityPxPerSec = flingVelocityPxPerSec,
                                            exitUpPx = exitUpPx,
                                            exitDownPx = exitDownPx,
                                            current = current
                                        )
                                    },
                                    onDragCancel = {
                                        settlePadGesture(
                                            velocityY = 0f,
                                            cancelled = true,
                                            trashThresholdPx = trashThresholdPx,
                                            keepThresholdPx = keepThresholdPx,
                                            flingMinDistancePx = flingMinDistancePx,
                                            flingVelocityPxPerSec = flingVelocityPxPerSec,
                                            exitUpPx = exitUpPx,
                                            exitDownPx = exitDownPx,
                                            current = current
                                        )
                                    }
                                )
                            }
                            .padding(horizontal = 14.dp)
                            .testTag("single_swipe_gesture_pad")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            DecoIcon(
                                kind = DecoIconKind.ARROW_UP,
                                color = DecoVerm,
                                iconSize = 15.dp
                            )
                            Text(
                                text = stringResource(R.string.cleaner_hint_swipe_up_trash),
                                fontSize = 13.sp,
                                fontFamily = DecoDisplayFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                color = DecoVerm
                            )
                        }
                        DecoIcon(
                            kind = DecoIconKind.SWIPE_VERTICAL,
                            color = DecoGold,
                            iconSize = 18.dp
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.cleaner_hint_swipe_down_keep),
                                fontSize = 13.sp,
                                fontFamily = DecoDisplayFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                color = DecoGold
                            )
                            DecoIcon(
                                kind = DecoIconKind.ARROW_DOWN,
                                color = DecoGold,
                                iconSize = 15.dp
                            )
                        }
                    }
                }

                @Composable
                fun cleanerAdaptiveAccessory() {
                    if (compactLandscape && activeItem !is CleanupCardItem.BurstStack) return
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (compactLandscape) 0.dp else 20.dp)
                            .padding(top = 4.dp, bottom = if (compactLandscape) 4.dp else 8.dp)
                    ) {
                        when (val current = activeItem) {
                            is CleanupCardItem.BurstStack -> cleanerBurstBestAccessory(current)
                            is CleanupCardItem.SinglePhoto -> cleanerSingleGesturePad(current)
                        }
                    }
                }

                @Composable
                fun cleanerActionDeck() {
                // Bottom-anchored core action deck. The burst-only recommendation lives in the
                // adaptive accessory slot, so single photos no longer reserve empty space for it.
                @Composable
                fun secondaryActionRow(onAssign: () -> Unit) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val assignCd = stringResource(R.string.cleaner_action_assign_album_cd)
                        TextButton(
                            onClick = onAssign,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .semantics { contentDescription = assignCd }
                                .testTag("arc_assign_album_button")
                        ) {
                            DecoIcon(
                                kind = DecoIconKind.FOLDER,
                                color = DecoGold,
                                iconSize = 12.dp
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.cleaner_action_assign_album),
                                style = DecoType.Action,
                                color = DecoInkOnGround.copy(alpha = 0.72f)
                            )
                        }
                        if (displayedQueue.size > 1 && !compactLandscape) {
                            val skipCd = stringResource(R.string.cleaner_action_skip_cd)
                            TextButton(
                                onClick = {
                                    val nextPage = (safePage + 1) % displayedQueue.size
                                    scope.launch {
                                        runCatching { pagerState.animateScrollToPage(nextPage) }
                                    }
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .semantics {
                                        contentDescription = skipCd
                                    }
                                    .testTag("arc_skip_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.cleaner_action_skip),
                                    style = DecoType.Action,
                                    color = DecoInkOnGround.copy(alpha = 0.72f)
                                )
                                Spacer(Modifier.width(4.dp))
                                DecoIcon(
                                    kind = DecoIconKind.CHEVRON_RIGHT,
                                    color = DecoGold,
                                    iconSize = 12.dp
                                )
                            }
                        }
                    }
                }

                Box(
                    contentAlignment = Alignment.BottomCenter,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (compactLandscape) {
                                Modifier.heightIn(min = 76.dp)
                            } else {
                                Modifier.heightIn(min = maxOf(singleActionHeight, burstActionHeight) + 56.dp)
                            }
                        )
                ) {
                    AnimatedContent(
                        targetState = activeItem,
                        contentKey = { it is CleanupCardItem.BurstStack },
                        transitionSpec = {
                            fadeIn(tween(170)) togetherWith fadeOut(tween(130))
                        },
                        label = "arc_action_deck"
                    ) { current ->
                        when (current) {
                            is CleanupCardItem.BurstStack -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CleanerActionRows(
                                        reflow = reflowActions,
                                        first = { slot ->
                                            GalleryActionButton(
                                                text = stringResource(R.string.cleaner_keep_all),
                                                onClick = {
                                                    haptics.swipeKeepConfirm()
                                                    handleKeepEntireStack(current, false)
                                                },
                                                tone = GalleryButtonTone.IMMERSIVE,
                                                // 次要钮去图标：三钮等分窄屏放不下「整组回收」，图标让位给朱红主 CTA
                                                height = burstActionHeight,
                                                shape = RoundedCornerShape(3.dp),
                                                modifier = slot
                                                    .height(burstActionHeight)
                                                    .testTag("keep_all_burst_button")
                                            )
                                        },
                                        second = { slot ->
                                            GalleryActionButton(
                                                text = stringResource(R.string.cleaner_compare_count, current.photos.size),
                                                onClick = { inspectingStack = current },
                                                tone = GalleryButtonTone.IMMERSIVE,
                                                height = burstActionHeight,
                                                shape = RoundedCornerShape(3.dp),
                                                modifier = slot
                                                    .height(burstActionHeight)
                                                    .testTag("compare_burst_button")
                                            )
                                        },
                                        destructive = { slot ->
                                            DecoVermStripButton(
                                                title = stringResource(R.string.cleaner_trash_stack),
                                                // 三钮等分下 24dp 图标会挤掉 4 字标题被省略，让位给文字；
                                                // 字号/字距收窄与同排 IMMERSIVE 按钮齐平，避免窄格 4 字截断
                                                height = burstActionHeight,
                                                titleFontSize = 14.sp,
                                                titleLetterSpacing = 1.sp,
                                                horizontalPadding = if (reflowActions) 14.dp else 8.dp,
                                                centerTitle = reflowActions,
                                                onClick = {
                                                    haptics.swipeDeleteConfirm()
                                                    handleTrashEntireStack(current)
                                                },
                                                modifier = slot
                                                    .height(burstActionHeight)
                                                    .testTag("trash_burst_button")
                                            )
                                        }
                                    )
                                    secondaryActionRow { assignmentTarget = current }
                                }
                            }

                            is CleanupCardItem.SinglePhoto -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CleanerActionRows(
                                        reflow = reflowActions,
                                        first = { slot ->
                                            GalleryActionButton(
                                                text = stringResource(R.string.action_keep),
                                                onClick = {
                                                    haptics.swipeKeepConfirm()
                                                    handleKeepSingle(current.photo, false)
                                                },
                                                tone = GalleryButtonTone.IMMERSIVE,
                                                height = singleActionHeight,
                                                shape = RoundedCornerShape(3.dp),
                                                modifier = slot
                                                    .height(singleActionHeight)
                                                    .testTag("arc_keep_button")
                                            )
                                        },
                                        second = { slot ->
                                            GalleryActionButton(
                                                text = stringResource(R.string.action_add_treasure),
                                                onClick = {
                                                    haptics.swipeKeepConfirm()
                                                    handleKeepSingle(current.photo, true)
                                                },
                                                tone = GalleryButtonTone.IMMERSIVE,
                                                height = singleActionHeight,
                                                shape = RoundedCornerShape(3.dp),
                                                modifier = slot
                                                    .height(singleActionHeight)
                                                    .testTag("arc_favorite_button")
                                            )
                                        },
                                        destructive = { slot ->
                                            DecoVermStripButton(
                                                title = stringResource(R.string.action_trash),
                                                height = singleActionHeight,
                                                titleFontSize = 14.sp,
                                                titleLetterSpacing = 0.5.sp,
                                                horizontalPadding = if (reflowActions) 14.dp else 8.dp,
                                                centerTitle = reflowActions,
                                                onClick = {
                                                    haptics.swipeDeleteConfirm()
                                                    handleTrashSingle(current.photo)
                                                },
                                                modifier = slot
                                                    .height(singleActionHeight)
                                                    .testTag("arc_trash_button")
                                            )
                                        }
                                    )
                                    secondaryActionRow { assignmentTarget = current }
                                }
                            }
                        }
                    }
                }

                }

                if (compactLandscape) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(0.58f)
                                .fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            cleanerDateStrip()
                            cleanerMediaStage(Modifier.weight(1f))
                        }
                        Column(
                            modifier = Modifier
                                .weight(0.42f)
                                .fillMaxHeight()
                                .padding(end = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            cleanerMetadataRow()
                            Spacer(modifier = Modifier.height(6.dp))
                            cleanerAdaptiveAccessory()
                            cleanerActionDeck()
                        }
                    }
                } else {
                    cleanerDateStrip()
                    cleanerMediaStage(Modifier.weight(1f))
                    cleanerScrubber()
                    cleanerMetadataRow()
                    cleanerAdaptiveAccessory()
                    cleanerActionDeck()
                }
            }
        }
    }

    assignmentTarget?.let { target ->
        val photos = when (target) {
            is CleanupCardItem.SinglePhoto -> listOf(target.photo)
            is CleanupCardItem.BurstStack -> target.photos
        }
        BulkMoveDestinationSheet(
            selectedCount = photos.size,
            selectedBytes = photos.sumOf { it.fileSizeBytes },
            existingAlbums = existingAlbums,
            availableYears = availableYears.ifEmpty { listOf(target.primaryPhoto.year) },
            defaultYear = target.primaryPhoto.year,
            defaultMonth = target.primaryPhoto.month,
            title = stringResource(R.string.cleaner_assign_sheet_title),
            confirmText = stringResource(R.string.cleaner_assign_confirm_count, photos.size),
            requireAlbum = true,
            allowDateRetarget = false,
            onDismiss = { assignmentTarget = null },
            onConfirmMove = { albumName, targetYear, targetMonth ->
                assignmentTarget = null
                if (!canActOnMedia(photos)) return@BulkMoveDestinationSheet
                haptics.swipeKeepConfirm()
                commitDecision(
                    SessionDecisionRecord(
                        cardKey = target.stableKey,
                        keptDelta = photos.size,
                        treasuredKeptDelta = photos.count { it.isFavorite }
                    )
                ) { done ->
                    onAssignPhotosToAlbum(photos, target.stableKey, albumName, targetYear, targetMonth, done)
                }
            }
        )
    }

    lightboxPhoto?.let { photo ->
        val flatPhotos = remember(lightboxContextPhotos, displayedQueue) {
            lightboxContextPhotos.ifEmpty { displayedQueue.map { it.primaryPhoto } }
        }
        val startIdx = remember(photo, flatPhotos) {
            flatPhotos.indexOfFirst { it.id == photo.id }.coerceAtLeast(0)
        }
        val isFromBurstStack = resumeBurstGroupIdAfterLightbox != null ||
            displayedQueue.any { it is CleanupCardItem.BurstStack && it.photos.any { p -> p.id == photo.id } }
        PhotoDetailLightbox(
            photo = photo,
            photos = flatPhotos,
            initialIndex = startIdx,
            onDismiss = {
                lightboxPhoto = null
                val resumeId = resumeBurstGroupIdAfterLightbox
                resumeBurstGroupIdAfterLightbox = null
                if (resumeId != null) {
                    inspectingStack = displayedQueue.filterIsInstance<CleanupCardItem.BurstStack>()
                        .firstOrNull { it.groupId == resumeId }
                }
            },
            onKeep = { target, fav ->
                // A lightbox opened from a burst still represents a single media
                // decision. Route it through the same session-aware handler as a
                // standalone card; calling the callback directly skips progress,
                // history/undo and summary accounting.
                handleKeepSingle(target, fav)
            },
            onTrash = { target ->
                handleTrashSingle(target)
            },
            onToggleFavorite = { target, newFavorite ->
                val isActiveSingleCard = displayedQueue.any {
                    it is CleanupCardItem.SinglePhoto && it.photo.id == target.id
                }
                if (!isFromBurstStack && newFavorite && isActiveSingleCard) {
                    handleKeepSingle(target, true)
                } else {
                    onToggleFavorite(target, newFavorite)
                }
            },
            livePhotoSource = lightboxPhotoStateSource
        )
    }

    inspectingStack?.let { stack ->
        ModalBottomSheet(
            onDismissRequest = { inspectingStack = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = DecoMat,
            // 画片语法：全 App BottomSheet 统一 3dp 微圆角（此前漏传回落 M3 默认 28dp）
            shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp),
            dragHandle = { DecoSheetDragHandle() },
            modifier = Modifier.modalSheetTopClearance()
        ) {
            BurstComparisonSheet(
                stack = stack,
                onConfirmKeepBest = { chosen ->
                    inspectingStack = null
                    handleKeepBestInStack(stack, chosen)
                },
                onInspectPhoto = { targetPhoto ->
                    // Dismiss sheet window temporarily so FullScreenOverlayHost Lightbox renders cleanly on top,
                    // then restore BurstComparisonSheet upon Lightbox dismissal
                    resumeBurstGroupIdAfterLightbox = stack.groupId
                    inspectingStack = null
                    lightboxContextPhotos = stack.photos
                    lightboxPhoto = targetPhoto
                }
            )
        }
    }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun CleanerActionRows(
    reflow: Boolean,
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit,
    destructive: @Composable (Modifier) -> Unit
) {
    Column(
        modifier = Modifier.semantics { testTagsAsResourceId = true },
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            first(Modifier.weight(1f))
            second(Modifier.weight(1f))
            if (!reflow) destructive(Modifier.weight(1f))
        }
        if (reflow) destructive(Modifier.fillMaxWidth())
    }
}
