package com.example.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.MediaType
import com.example.data.MotionPhotoPlaybackResolver
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.sensor.rememberHapticEngine
import com.example.ui.DateRangeFilter
import com.example.ui.FlipYearUiState
import com.example.ui.MemoryReviewExclusions
import com.example.ui.MemoryReviewMode
import com.example.ui.ReviewDragAxis
import com.example.ui.components.DecoBottomDrawer
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconControl
import com.example.ui.components.DecoIconKind
import com.example.ui.components.DecoPaperGround
import com.example.ui.components.InlineVideoPlayer
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.PhotoDetailLightbox
import com.example.ui.components.PhotoMat
import com.example.ui.components.ReviewCardPlayCue
import com.example.ui.components.TimelineDateRangePickerDialog
import com.example.ui.components.formatVideoDuration
import com.example.ui.isMemoryReviewBlocked
import com.example.ui.isOnThisDaySessionFresh
import com.example.ui.memoryReviewNeighbor
import com.example.ui.memoryReviewSessionPreferenceName
import com.example.ui.reviewDragAxis
import com.example.ui.reviewPageDirection
import com.example.ui.reviewTimelinePosition
import com.example.ui.screens.issue.DoubleRule
import com.example.ui.screens.issue.EditorialText
import com.example.ui.screens.issue.MonoLine
import com.example.ui.selectMemoryReviewCandidates
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGoldOnPhoto
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoScrimInk
import com.example.ui.theme.DecoType
import com.example.ui.theme.LocalMotion
import com.example.ui.theme.DecoVerm
import java.util.Calendar
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

private const val PREFS_NAME = "memory_review"
private const val KEY_MODE = "mode"
private const val KEY_IDS = "ids"
private const val KEY_INDEX = "index"
private const val KEY_CURRENT_ID = "current_id"
private const val KEY_RESTORED_FOCUS_ID = "restored_focus_id"
private const val KEY_KEPT = "kept"
private const val KEY_TREASURED = "treasured"
private const val KEY_TRASHED = "trashed"
private const val KEY_ACTIONS = "actions"
private const val KEY_IDENTIFIED_ACTIONS = "identified_actions"
private const val KEY_ROUND_ID = "round_id"
private const val KEY_SESSION_DATE_KEY = "session_date_key"
private const val KEY_BLOCK_START = "block_start"
private const val KEY_BLOCK_END = "block_end"
private const val KEY_EXCLUDE_VIDEOS = "exclude_videos"
private const val KEY_EXCLUDE_SCREENSHOTS = "exclude_screenshots"
private const val KEY_EXCLUDE_DOCUMENTS = "exclude_documents"

private enum class MemoryAction { KEEP, TREASURE, TRASH }
private data class RecordedMemoryAction(val photoId: Long, val action: MemoryAction)
private data class ReviewStop(val index: Int, val photo: PhotoItemEntity)

private data class StoredMemorySession(
    val mode: MemoryReviewMode,
    val ids: List<Long>,
    val index: Int,
    val kept: Int,
    val treasured: Int,
    val trashed: Int,
    val currentPhotoId: Long?,
    val actions: List<RecordedMemoryAction>,
    val roundId: String,
    val restoredFocusPhotoId: Long? = null,
    val sessionDateKey: Int? = null
)

private fun loadStoredSession(prefs: android.content.SharedPreferences): StoredMemorySession? {
    val modeKey = prefs.getString(KEY_MODE, null) ?: return null
    val mode = MemoryReviewMode.entries.firstOrNull { it.prefKey == modeKey } ?: return null
    val ids = prefs.getString(KEY_IDS, null)
        ?.split(',')
        ?.mapNotNull { it.toLongOrNull() }
        .orEmpty()
    if (ids.isEmpty()) return null
    val position = prefs.getInt(KEY_INDEX, 0).coerceIn(0, ids.size)
    val trimLegacyPrefix = !prefs.contains(KEY_IDENTIFIED_ACTIONS) && position in 1 until ids.size
    return StoredMemorySession(
        mode = mode,
        ids = if (trimLegacyPrefix) ids.drop(position) else ids,
        index = if (trimLegacyPrefix) 0 else position,
        kept = prefs.getInt(KEY_KEPT, 0),
        treasured = prefs.getInt(KEY_TREASURED, 0),
        trashed = prefs.getInt(KEY_TRASHED, 0),
        currentPhotoId = prefs.getLong(KEY_CURRENT_ID, -1L).takeIf { it > 0L },
        actions = prefs.getString(KEY_IDENTIFIED_ACTIONS, null)
            ?.split(',')
            ?.mapNotNull { record ->
                val id = record.substringBefore(':').toLongOrNull() ?: return@mapNotNull null
                val kind = MemoryAction.entries.firstOrNull { it.name == record.substringAfter(':') }
                    ?: return@mapNotNull null
                RecordedMemoryAction(id, kind).takeIf { id in ids }
            }
            .orEmpty(),
        roundId = prefs.getString(KEY_ROUND_ID, null).orEmpty(),
        restoredFocusPhotoId = prefs.getLong(KEY_RESTORED_FOCUS_ID, -1L).takeIf { it > 0L },
        sessionDateKey = prefs.getInt(KEY_SESSION_DATE_KEY, -1).takeIf { it > 0 }
    )
}

private fun storeSession(prefs: android.content.SharedPreferences, session: StoredMemorySession) {
    prefs.edit()
        .putString(KEY_MODE, session.mode.prefKey)
        .putString(KEY_IDS, session.ids.joinToString(","))
        .putInt(KEY_INDEX, session.index)
        .putInt(KEY_KEPT, session.kept)
        .putInt(KEY_TREASURED, session.treasured)
        .putInt(KEY_TRASHED, session.trashed)
        .putLong(KEY_CURRENT_ID, session.currentPhotoId ?: -1L)
        .putString(KEY_IDENTIFIED_ACTIONS, session.actions.joinToString(",") { "${it.photoId}:${it.action.name}" })
        .remove(KEY_ACTIONS)
        .putString(KEY_ROUND_ID, session.roundId)
        .putLong(KEY_RESTORED_FOCUS_ID, session.restoredFocusPhotoId ?: -1L)
        .apply {
            if (session.sessionDateKey != null) putInt(KEY_SESSION_DATE_KEY, session.sessionDateKey)
            else remove(KEY_SESSION_DATE_KEY)
        }
        .apply()
}

private fun clearSession(prefs: android.content.SharedPreferences) {
    prefs.edit()
        .remove(KEY_MODE)
        .remove(KEY_IDS)
        .remove(KEY_INDEX)
        .remove(KEY_KEPT)
        .remove(KEY_TREASURED)
        .remove(KEY_TRASHED)
        .remove(KEY_CURRENT_ID)
        .remove(KEY_ACTIONS)
        .remove(KEY_IDENTIFIED_ACTIONS)
        .remove(KEY_ROUND_ID)
        .remove(KEY_RESTORED_FOCUS_ID)
        .remove(KEY_SESSION_DATE_KEY)
        .apply()
}

private fun currentCalendarTriple(): Triple<Int, Int, Int> {
    val now = Calendar.getInstance()
    return Triple(now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1, now.get(Calendar.DAY_OF_MONTH))
}

private fun loadExclusions(prefs: android.content.SharedPreferences): MemoryReviewExclusions {
    val start = prefs.getInt(KEY_BLOCK_START, -1).takeIf { it > 0 }
    val end = prefs.getInt(KEY_BLOCK_END, -1).takeIf { it > 0 }
    return MemoryReviewExclusions(
        blockedStartDateKey = start,
        blockedEndDateKey = end,
        excludeVideos = prefs.getBoolean(KEY_EXCLUDE_VIDEOS, false),
        excludeScreenshots = prefs.getBoolean(KEY_EXCLUDE_SCREENSHOTS, false),
        excludeDocuments = prefs.getBoolean(KEY_EXCLUDE_DOCUMENTS, false)
    )
}

internal fun loadMemoryReviewExclusions(context: Context): MemoryReviewExclusions =
    loadExclusions(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))

private fun storeExclusions(prefs: android.content.SharedPreferences, exclusions: MemoryReviewExclusions) {
    prefs.edit()
        .putInt(KEY_BLOCK_START, exclusions.blockedStartDateKey ?: -1)
        .putInt(KEY_BLOCK_END, exclusions.blockedEndDateKey ?: -1)
        .putBoolean(KEY_EXCLUDE_VIDEOS, exclusions.excludeVideos)
        .putBoolean(KEY_EXCLUDE_SCREENSHOTS, exclusions.excludeScreenshots)
        .putBoolean(KEY_EXCLUDE_DOCUMENTS, exclusions.excludeDocuments)
        .apply()
}

/**
 * Low-pressure editorial memory review flow.
 * Year-scoped review auto-starts directly on the card stage (no redundant single-choice interstitial);
 * global review shows curated edition cards with live counts for Random and On This Day.
 */
@Composable
fun MemoryReviewScreen(
    uiState: FlipYearUiState,
    reviewYear: Int? = null,
    autoStartMode: MemoryReviewMode? = null,
    autoStartFocusPhotoId: Long? = null,
    autoStartLaunchToken: Long = 0L,
    curatedPhotoIds: List<Long> = emptyList(),
    onKeepPhoto: (PhotoItemEntity, Boolean, String, (Boolean) -> Unit) -> Unit,
    onTrashPhoto: (PhotoItemEntity, String, (Boolean) -> Unit) -> Unit,
    onUndoLastAction: (String, Long, (Boolean) -> Unit) -> Unit,
    undoableRoundIds: Set<String>,
    onOpenVault: () -> Unit,
    onBack: () -> Unit,
    canActOnMedia: (List<PhotoItemEntity>) -> Boolean = { true },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hasCuratedList = curatedPhotoIds.isNotEmpty()
    val prefs = remember(context, reviewYear, hasCuratedList) {
        val prefName = if (hasCuratedList) "memory_review_curated" else memoryReviewSessionPreferenceName(reviewYear)
        context.getSharedPreferences(prefName, Context.MODE_PRIVATE)
    }
    val rulePrefs = remember(context) { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    var storedSession by remember(prefs) { mutableStateOf(loadStoredSession(prefs)) }
    var exclusions by remember(rulePrefs) { mutableStateOf(loadExclusions(rulePrefs)) }
    val scopedPhotos = remember(uiState.allAccessiblePhotos, reviewYear) {
        uiState.allAccessiblePhotos.filter { reviewYear == null || it.year == reviewYear }
    }
    val eligiblePhotos = remember(scopedPhotos, exclusions) {
        scopedPhotos.filterNot { it.isMemoryReviewBlocked(exclusions) }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    var todayTriple by remember { mutableStateOf(currentCalendarTriple()) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val refreshed = currentCalendarTriple()
                if (refreshed != todayTriple) todayTriple = refreshed
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val (todayYear, todayMonth, todayDay) = todayTriple
    val todayDateKey = remember(todayYear, todayMonth, todayDay) {
        DateRangeFilter.encodeDateKey(todayYear, todayMonth, todayDay)
    }

    val byId = remember(eligiblePhotos) { eligiblePhotos.associateBy { it.id } }
    val onThisDayPreviewPool = remember(eligiblePhotos, reviewYear, todayDateKey) {
        if (reviewYear != null) emptyList()
        else selectMemoryReviewCandidates(
            photos = eligiblePhotos,
            mode = MemoryReviewMode.ON_THIS_DAY,
            exclusions = MemoryReviewExclusions(),
            targetCount = 30,
            randomSeed = 17L,
            reviewYear = null
        )
    }

    var showSettings by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showEmptyStartNotice by remember { mutableStateOf(false) }
    var actionInProgress by remember(prefs) { mutableStateOf(false) }
    var actionFailed by remember(prefs) { mutableStateOf(false) }
    var exiting by remember(prefs) { mutableStateOf(false) }
    var fullscreenPhoto by remember { mutableStateOf<PhotoItemEntity?>(null) }
    val haptics = rememberHapticEngine()

    fun persist(session: StoredMemorySession?) {
        storedSession = session
        if (session == null) clearSession(prefs) else storeSession(prefs, session)
    }

    fun startSession(mode: MemoryReviewMode, priorityPhotoId: Long? = null) {
        val (curYear, curMonth, curDay) = currentCalendarTriple()
        todayTriple = Triple(curYear, curMonth, curDay)
        val curDateKey = DateRangeFilter.encodeDateKey(curYear, curMonth, curDay)
        val selected = selectMemoryReviewCandidates(
            photos = scopedPhotos,
            mode = mode,
            exclusions = exclusions,
            targetCount = 24,
            reviewYear = reviewYear,
            priorityPhotoId = priorityPhotoId
        )
        showEmptyStartNotice = selected.isEmpty()
        if (selected.isEmpty()) {
            persist(null)
        } else {
            persist(
                StoredMemorySession(
                    mode = mode,
                    ids = selected.map { it.id },
                    index = 0,
                    kept = 0,
                    treasured = 0,
                    trashed = 0,
                    currentPhotoId = selected.firstOrNull()?.id,
                    actions = emptyList(),
                    roundId = UUID.randomUUID().toString(),
                    sessionDateKey = curDateKey
                )
            )
        }
    }

    fun startCuratedSession(ids: List<Long>, priorityPhotoId: Long?) {
        val (curYear, curMonth, curDay) = currentCalendarTriple()
        todayTriple = Triple(curYear, curMonth, curDay)
        val curDateKey = DateRangeFilter.encodeDateKey(curYear, curMonth, curDay)
        val available = ids.distinct().filter { it in byId }
        val startIndex = priorityPhotoId?.let { available.indexOf(it).takeIf { idx -> idx >= 0 } } ?: 0
        showEmptyStartNotice = available.isEmpty()
        if (available.isEmpty()) {
            persist(null)
        } else {
            persist(
                StoredMemorySession(
                    mode = autoStartMode ?: MemoryReviewMode.RANDOM,
                    ids = available,
                    index = startIndex,
                    kept = 0,
                    treasured = 0,
                    trashed = 0,
                    currentPhotoId = available.getOrNull(startIndex),
                    actions = emptyList(),
                    roundId = UUID.randomUUID().toString(),
                    sessionDateKey = curDateKey
                )
            )
        }
    }

    // Annual review has only one mode (Random within that year): enter directly into the card stage.
    // Widget deep links with autoStartMode (e.g. On This Day) also launch directly and align with
    // the current calendar day and the specific photo shown on the widget.
    var lastConsumedLaunchToken by rememberSaveable(reviewYear, autoStartMode, curatedPhotoIds) { mutableStateOf(-1L) }
    val validAutoStartFocusId = autoStartFocusPhotoId?.takeIf { it > 0L }
    val deviceCatalogHydrating = uiState.mediaAccessLevel != com.example.data.MediaAccessLevel.NONE &&
        uiState.hasDeviceMedia &&
        uiState.allAccessiblePhotos.none { !it.isSample } &&
        uiState.inaccessibleMediaIds.isNotEmpty()
    val awaitingCatalogForAutoStart = (autoStartMode != null || hasCuratedList) &&
        lastConsumedLaunchToken != autoStartLaunchToken &&
        (
            uiState.isLoading ||
                deviceCatalogHydrating ||
                (
                    uiState.isScanningDevice &&
                        (
                            (hasCuratedList && curatedPhotoIds.none { it in byId }) ||
                                (autoStartMode == MemoryReviewMode.ON_THIS_DAY && onThisDayPreviewPool.isEmpty()) ||
                                (validAutoStartFocusId != null && validAutoStartFocusId !in byId) ||
                                eligiblePhotos.isEmpty()
                            )
                    )
            )
    val awaitingAutoStartTransition = !exiting && (
        (reviewYear != null && storedSession == null && (uiState.isLoading || uiState.isScanningDevice || deviceCatalogHydrating || eligiblePhotos.isNotEmpty())) ||
            (
                reviewYear == null &&
                    (autoStartMode != null || hasCuratedList) &&
                    lastConsumedLaunchToken != autoStartLaunchToken
                )
        )

    LaunchedEffect(
        reviewYear,
        autoStartMode,
        curatedPhotoIds,
        validAutoStartFocusId,
        autoStartLaunchToken,
        todayDateKey,
        storedSession,
        eligiblePhotos.size,
        onThisDayPreviewPool.size,
        awaitingCatalogForAutoStart,
        uiState.isLoading,
        uiState.isScanningDevice,
        exiting
    ) {
        if (uiState.isLoading || exiting) return@LaunchedEffect
        val active = storedSession
        val activeIsFresh = active == null || isOnThisDaySessionFresh(
            mode = active.mode,
            sessionDateKey = active.sessionDateKey,
            sessionIds = active.ids,
            photosById = byId,
            todayYear = todayYear,
            todayMonth = todayMonth,
            todayDay = todayDay
        )

        if (reviewYear != null) {
            if (active == null && eligiblePhotos.isNotEmpty()) {
                startSession(MemoryReviewMode.RANDOM)
            }
            return@LaunchedEffect
        }

        if (hasCuratedList && lastConsumedLaunchToken != autoStartLaunchToken) {
            if (awaitingCatalogForAutoStart) return@LaunchedEffect
            lastConsumedLaunchToken = autoStartLaunchToken
            startCuratedSession(curatedPhotoIds, validAutoStartFocusId)
            return@LaunchedEffect
        }

        if (autoStartMode != null && lastConsumedLaunchToken != autoStartLaunchToken) {
            if (awaitingCatalogForAutoStart) return@LaunchedEffect
            lastConsumedLaunchToken = autoStartLaunchToken
            val activeActedIds = active?.actions.orEmpty().mapTo(HashSet()) { it.photoId }
            val needsFreshStart = active == null ||
                active.mode != autoStartMode ||
                !activeIsFresh ||
                active.index >= active.ids.size
            if (needsFreshStart) {
                startSession(autoStartMode, priorityPhotoId = validAutoStartFocusId)
            } else if (validAutoStartFocusId != null && active != null) {
                val existingIndex = active.ids.indexOf(validAutoStartFocusId)
                if (existingIndex >= 0 && validAutoStartFocusId in byId && validAutoStartFocusId !in activeActedIds) {
                    if (active.index != existingIndex) {
                        persist(
                            active.copy(
                                index = existingIndex,
                                currentPhotoId = validAutoStartFocusId,
                                restoredFocusPhotoId = null
                            )
                        )
                    }
                } else {
                    startSession(autoStartMode, priorityPhotoId = validAutoStartFocusId)
                }
            }
            return@LaunchedEffect
        }

        if (active != null && !activeIsFresh) {
            // Never keep serving a stale ON_THIS_DAY queue from a previous calendar day.
            if (autoStartMode == MemoryReviewMode.ON_THIS_DAY) {
                if (!uiState.isScanningDevice || onThisDayPreviewPool.isNotEmpty()) {
                    startSession(MemoryReviewMode.ON_THIS_DAY, priorityPhotoId = validAutoStartFocusId)
                }
            } else {
                persist(null)
            }
        }
    }

    fun updateExclusions(next: MemoryReviewExclusions) {
        exclusions = next
        storeExclusions(rulePrefs, next)
        com.example.widget.DecoMemoryWidgetProvider.requestRefresh(context)
        storedSession?.let { active ->
            val focus = active.restoredFocusPhotoId
            if (focus != null && scopedPhotos.any { it.id == focus && it.isMemoryReviewBlocked(next) }) {
                persist(active.copy(restoredFocusPhotoId = null))
            }
        }
    }

    fun goTo(active: StoredMemorySession, index: Int) {
        actionFailed = false
        persist(active.copy(index = index, currentPhotoId = active.ids.getOrNull(index), restoredFocusPhotoId = null))
    }

    val session = storedSession
    val actedIds = remember(session?.actions) { session?.actions.orEmpty().mapTo(HashSet()) { it.photoId } }
    fun neighbor(active: StoredMemorySession, direction: Int): Int? =
        memoryReviewNeighbor(active.ids, active.index, direction, byId.keys, actedIds)

    // A completed undo pins the original cursor until the person browses away.
    // Room may still emit a queued trash snapshot after the undo callback; never
    // let that stale emission skip the restored item.
    val awaitingRestoredPhotoId = session?.let { active ->
        active.restoredFocusPhotoId?.takeIf { id -> id == active.currentPhotoId && id !in byId }
    }
    var canSkipRestored by remember(awaitingRestoredPhotoId) { mutableStateOf(false) }
    LaunchedEffect(awaitingRestoredPhotoId) {
        if (awaitingRestoredPhotoId != null) {
            delay(2500)
            canSkipRestored = true
        }
    }
    LaunchedEffect(session, byId, uiState.inaccessibleMediaIds, uiState.isLoading, actionInProgress) {
        val active = session ?: return@LaunchedEffect
        if (active.index !in active.ids.indices || uiState.isLoading || actionInProgress) return@LaunchedEffect
        val currentId = active.ids[active.index]
        if ((currentId in byId && currentId !in actedIds) || currentId in uiState.inaccessibleMediaIds ||
            currentId == active.restoredFocusPhotoId
        ) return@LaunchedEffect
        goTo(active, neighbor(active, 1) ?: neighbor(active, -1) ?: active.ids.size)
    }
    val finished = session != null && session.index >= session.ids.size
    val canUndo = session?.let { it.roundId in undoableRoundIds && it.actions.isNotEmpty() } == true &&
        !actionInProgress && awaitingRestoredPhotoId == null
    val hasActiveRules = exclusions.hasAnyRule()

    DecoPaperGround(modifier = modifier.testTag("memory_review_screen")) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter)
        ) {
            // Editorial Masthead Top Bar
            val titleText = when {
                reviewYear != null -> stringResource(R.string.memory_review_year_title, reviewYear)
                hasCuratedList -> stringResource(R.string.memory_review_curated_title)
                else -> when (session?.mode ?: autoStartMode) {
                    MemoryReviewMode.RANDOM -> stringResource(R.string.memory_review_random_title)
                    MemoryReviewMode.ON_THIS_DAY -> stringResource(R.string.memory_review_on_this_day_title)
                    null -> stringResource(R.string.memory_review_title)
                }
            }
            val rulesCd = stringResource(
                if (hasActiveRules) R.string.memory_review_rules_active_cd else R.string.memory_review_block_rules
            )
            val roomyHeader = LocalDensity.current.fontScale >= 1.25f

            @Composable fun backControl() {
                DecoIconControl(
                    kind = DecoIconKind.ARROW_BACK,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = DecoInkOnGround,
                    onClick = {
                        exiting = true
                        onBack()
                    },
                    modifier = Modifier.testTag("memory_review_back_button")
                )
            }

            @Composable fun titleHeader(modifier: Modifier = Modifier) {
                Column(
                    modifier = modifier,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = titleText,
                        style = EditorialText.disp(20.sp, DecoInkOnGround),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("memory_review_scope_title")
                    )
                }
            }

            @Composable fun toolSeals() {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    DecoIconControl(
                        kind = DecoIconKind.UNDO,
                        contentDescription = stringResource(R.string.action_undo),
                        tint = if (canUndo) DecoGold else DecoInkOnGround.copy(alpha = 0.34f),
                        enabled = canUndo,
                        onClick = {
                            val current = storedSession ?: return@DecoIconControl
                            val record = current.actions.lastOrNull() ?: return@DecoIconControl
                            val index = current.ids.indexOf(record.photoId)
                            if (index < 0 || !canUndo) return@DecoIconControl
                            actionInProgress = true
                            actionFailed = false
                            onUndoLastAction(current.roundId, record.photoId) { success ->
                                actionInProgress = false
                                actionFailed = !success
                                if (success) {
                                    haptics.undoPulse()
                                    persist(
                                        current.copy(
                                            index = index,
                                            kept = (current.kept - if (record.action == MemoryAction.KEEP) 1 else 0).coerceAtLeast(0),
                                            treasured = (current.treasured - if (record.action == MemoryAction.TREASURE) 1 else 0).coerceAtLeast(0),
                                            trashed = (current.trashed - if (record.action == MemoryAction.TRASH) 1 else 0).coerceAtLeast(0),
                                            currentPhotoId = record.photoId,
                                            actions = current.actions.dropLast(1),
                                            restoredFocusPhotoId = record.photoId
                                        )
                                    )
                                }
                            }
                        },
                        modifier = Modifier.testTag("memory_review_undo_button")
                    )
                    Box(contentAlignment = Alignment.Center) {
                        DecoIconControl(
                            kind = DecoIconKind.FILTER,
                            contentDescription = rulesCd,
                            tint = if (hasActiveRules) DecoGold else DecoInkOnGround.copy(alpha = 0.82f),
                            onClick = { showSettings = !showSettings },
                            modifier = Modifier.testTag("memory_review_settings_button")
                        )
                        if (hasActiveRules) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 10.dp, end = 10.dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(DecoGold)
                            )
                        }
                    }
                }
            }

            if (roomyHeader) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        backControl()
                        Spacer(Modifier.weight(1f))
                        toolSeals()
                    }
                    titleHeader(Modifier.padding(bottom = 4.dp))
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Box(Modifier.align(Alignment.CenterStart)) { backControl() }
                    titleHeader(
                        Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 96.dp)
                    )
                    Box(Modifier.align(Alignment.CenterEnd)) { toolSeals() }
                }
            }

            DoubleRule(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                color = DecoGold.copy(alpha = 0.55f)
            )

            if (actionFailed) {
                Text(
                    text = stringResource(R.string.memory_review_action_not_saved),
                    style = DecoType.Meta,
                    color = DecoVerm,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
            }

            when {
                awaitingAutoStartTransition -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("memory_review_auto_loading"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(
                                color = DecoGold,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = stringResource(R.string.memory_review_loading_on_this_day),
                                style = DecoType.Meta,
                                color = DecoInkOnGround.copy(alpha = 0.72f)
                            )
                        }
                    }
                }
                session == null -> MemoryReviewModeSelection(
                    reviewYear = reviewYear,
                    hasPhotos = scopedPhotos.isNotEmpty(),
                    eligibleRandomCount = eligiblePhotos.size,
                    onThisDayCount = onThisDayPreviewPool.size,
                    randomPreviewPhoto = eligiblePhotos.firstOrNull { it.isFavorite } ?: eligiblePhotos.firstOrNull(),
                    onThisDayPreviewPhoto = onThisDayPreviewPool.firstOrNull(),
                    showEmptyStartNotice = showEmptyStartNotice,
                    hasActiveRules = hasActiveRules,
                    onOpenRules = { showSettings = true },
                    onStart = { mode -> startSession(mode) }
                )
                finished -> {
                    val treasuredInRound = remember(session.actions, scopedPhotos) {
                        val photoLookup = scopedPhotos.associateBy { it.id }
                        session.actions
                            .filter { it.action == MemoryAction.TREASURE }
                            .mapNotNull { photoLookup[it.photoId] }
                    }
                    MemoryReviewCompletion(
                        reviewYear = reviewYear,
                        kept = session.kept,
                        treasured = session.treasured,
                        trashed = session.trashed,
                        treasuredPhotos = treasuredInRound,
                        onNextRound = {
                            if (reviewYear != null) startSession(MemoryReviewMode.RANDOM)
                            else persist(null)
                        },
                        onOpenVault = {
                            exiting = true
                            persist(null)
                            onOpenVault()
                        },
                        onBack = {
                            exiting = true
                            persist(null)
                            onBack()
                        }
                    )
                }
                else -> {
                    val current = byId[session.ids.getOrNull(session.index)]
                    if (current == null) {
                        if (awaitingRestoredPhotoId != null) {
                            MemoryReviewWaitingForMedia(
                                restoring = !canSkipRestored,
                                onContinue = if (canSkipRestored) {
                                    { goTo(session, neighbor(session, 1) ?: neighbor(session, -1) ?: session.ids.size) }
                                } else null
                            )
                        } else if (session.ids.getOrNull(session.index) in uiState.inaccessibleMediaIds || uiState.isLoading) {
                            MemoryReviewWaitingForMedia()
                        } else {
                            MemoryReviewEmptySession(
                                onRestart = {
                                    if (reviewYear != null) startSession(MemoryReviewMode.RANDOM)
                                    else persist(null)
                                }
                            )
                        }
                    } else {
                        val displayedPhoto = current
                        val previous = neighbor(session, -1)
                        val next = neighbor(session, 1)
                        val stops = remember(session.ids, byId, actedIds) {
                            session.ids.mapIndexedNotNull { index, id ->
                                byId[id]?.takeUnless { id in actedIds }?.let { ReviewStop(index, it) }
                            }
                        }
                        key(session.roundId) {
                            MemoryReviewCard(
                                photo = displayedPhoto,
                                previousPhoto = previous?.let { byId[session.ids[it]] },
                                nextPhoto = next?.let { byId[session.ids[it]] },
                                stops = stops,
                                canAct = !actionInProgress && awaitingRestoredPhotoId == null && !showSettings && !showDatePicker,
                                onSeek = { index, expectedId ->
                                    val active = storedSession
                                    if (active != null && active == session && !actionInProgress && awaitingRestoredPhotoId == null &&
                                        active.ids.getOrNull(index) == expectedId && expectedId in byId &&
                                        expectedId !in actedIds && index != active.index
                                    ) {
                                        goTo(active, index)
                                    }
                                },
                                onFinish = { goTo(session, session.ids.size) },
                                onInspectFullscreen = { photoToView -> fullscreenPhoto = photoToView },
                                onAction = { action ->
                                    if (!actionInProgress && awaitingRestoredPhotoId == null && canActOnMedia(listOf(displayedPhoto))) {
                                        actionInProgress = true
                                        actionFailed = false
                                        fun completeAction(success: Boolean) {
                                            actionInProgress = false
                                            actionFailed = !success
                                            if (!success) return
                                            if (action == MemoryAction.TRASH) haptics.swipeDeleteConfirm()
                                            else haptics.swipeKeepConfirm()
                                            val nextIndex = next ?: previous ?: session.ids.size
                                            persist(
                                                session.copy(
                                                    index = nextIndex,
                                                    kept = session.kept + if (action == MemoryAction.KEEP) 1 else 0,
                                                    treasured = session.treasured + if (action == MemoryAction.TREASURE) 1 else 0,
                                                    trashed = session.trashed + if (action == MemoryAction.TRASH) 1 else 0,
                                                    currentPhotoId = session.ids.getOrNull(nextIndex),
                                                    actions = session.actions + RecordedMemoryAction(displayedPhoto.id, action),
                                                    restoredFocusPhotoId = null
                                                )
                                            )
                                        }
                                        when (action) {
                                            MemoryAction.KEEP -> onKeepPhoto(displayedPhoto, false, session.roundId, ::completeAction)
                                            MemoryAction.TREASURE -> onKeepPhoto(displayedPhoto, true, session.roundId, ::completeAction)
                                            MemoryAction.TRASH -> onTrashPhoto(displayedPhoto, session.roundId, ::completeAction)
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    fullscreenPhoto?.let { photo ->
        PhotoDetailLightbox(
            photo = photo,
            photos = listOf(photo),
            initialIndex = 0,
            onDismiss = { fullscreenPhoto = null }
        )
    }

    if (showSettings) {
        DecoBottomDrawer(onDismiss = { showSettings = false }) {
            MemoryReviewExclusionPanel(
                exclusions = exclusions,
                onChange = ::updateExclusions,
                onOpenDatePicker = {
                    showSettings = false
                    showDatePicker = true
                },
                onDismiss = { showSettings = false }
            )
        }
    }

    if (showDatePicker) {
        TimelineDateRangePickerDialog(
            initialRange = if (exclusions.hasBlockedDateRange) {
                DateRangeFilter(exclusions.blockedStartDateKey, exclusions.blockedEndDateKey)
            } else null,
            onConfirm = { range ->
                updateExclusions(
                    exclusions.copy(
                        blockedStartDateKey = range?.startDateKey,
                        blockedEndDateKey = range?.endDateKey
                    )
                )
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
            titleText = stringResource(R.string.memory_review_block_dialog_title)
        )
    }
}

@Composable
private fun MemoryReviewCard(
    photo: PhotoItemEntity,
    previousPhoto: PhotoItemEntity?,
    nextPhoto: PhotoItemEntity?,
    stops: List<ReviewStop>,
    canAct: Boolean,
    onSeek: (Int, Long) -> Unit,
    onFinish: () -> Unit,
    onInspectFullscreen: (PhotoItemEntity) -> Unit,
    onAction: (MemoryAction) -> Unit
) {
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalMotion.current.reduced
    var visualDragX by remember { mutableFloatStateOf(0f) }
    var settling by remember { mutableStateOf(false) }
    var movingToPage by remember { mutableStateOf(false) }
    var preview by remember(photo.id, stops) { mutableStateOf<ReviewStop?>(null) }
    val action by rememberUpdatedState(onAction)
    val seek by rememberUpdatedState(onSeek)
    val enabled by rememberUpdatedState(canAct)
    val currentId by rememberUpdatedState(photo.id)
    val isScrubbing by rememberUpdatedState(preview != null)
    val density = LocalDensity.current
    val pageThreshold = with(density) { 66.dp.toPx() }
    val flickMinDistance = with(density) { 30.dp.toPx() }
    val flickVelocity = with(density) { 900.dp.toPx() }
    val edgeLimit = with(density) { 40.dp.toPx() }
    val cardInset = with(density) { 16.dp.toPx() }
    var stageWidth by remember { mutableIntStateOf(0) }
    val pageStep = (stageWidth - cardInset).coerceAtLeast(1f)
    val previousStop = stops.firstOrNull { it.photo.id == previousPhoto?.id }
    val nextStop = stops.firstOrNull { it.photo.id == nextPhoto?.id }
    val latestPrevious by rememberUpdatedState(previousStop)
    val latestNext by rememberUpdatedState(nextStop)

    fun settle(direction: Int = 0, velocity: Float = 0f) {
        if (settling) return
        val stop = if (direction > 0) latestNext else if (direction < 0) latestPrevious else null
        val origin = currentId
        val startX = visualDragX
        if (startX == 0f && stop == null) return
        settling = true
        movingToPage = stop != null
        scope.launch {
            try {
                if (!reduceMotion) {
                    val destination = if (stop == null) 0f else -direction * pageStep
                    val fling = if (stop != null && velocity * direction < 0f) {
                        velocity.coerceIn(-pageStep * 4f, pageStep * 4f)
                    } else 0f
                    animate(
                        initialValue = startX,
                        targetValue = destination,
                        initialVelocity = fling,
                        animationSpec = spring(
                            dampingRatio = if (stop == null) 0.84f else Spring.DampingRatioNoBouncy,
                            stiffness = if (stop == null) Spring.StiffnessMedium else Spring.StiffnessMediumLow,
                            visibilityThreshold = 0.8f
                        )
                    ) { value, _ ->
                        visualDragX = value.coerceIn(-pageStep, pageStep)
                    }
                }
                val stillAdjacent = if (direction > 0) latestNext else latestPrevious
                if (stop != null && enabled && currentId == origin && stillAdjacent?.photo?.id == stop.photo.id) {
                    // Dock the already-composed print; resetting its position and changing
                    // the cursor in one main-thread turn avoids reloading the incoming image.
                    visualDragX = 0f
                    seek(stop.index, stop.photo.id)
                } else if (stop == null && direction == 0) {
                    visualDragX = 0f
                }
            } finally {
                visualDragX = 0f
                settling = false
                movingToPage = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .onSizeChanged { stageWidth = it.width }
                .clipToBounds()
                .testTag("memory_review_deck")
                .pointerInput(photo.id, canAct, pageStep, reduceMotion) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!enabled || settling || isScrubbing) return@awaitEachGesture
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        var axis: ReviewDragAxis? = null
                        var exceededSlop = false
                        var distance = 0f
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!enabled || event.changes.any { it.id != down.id && it.pressed }) {
                                    event.changes.forEach { it.consume() }
                                    break
                                }
                                if (!change.pressed) {
                                    if (axis == ReviewDragAxis.HORIZONTAL && !change.isConsumed) {
                                        val velocity = tracker.calculateVelocity().x
                                        settle(reviewPageDirection(distance, velocity, pageThreshold, flickMinDistance, flickVelocity), velocity)
                                    }
                                    break
                                }
                                if (change.isConsumed) break
                                val delta = change.position - down.position
                                distance = delta.x
                                if (!exceededSlop && delta.getDistance() <= viewConfiguration.touchSlop) continue
                                exceededSlop = true
                                if (axis == null) axis = reviewDragAxis(delta.x, delta.y)
                                // Crossing the slop cancels the media tap, but only an
                                // intentional horizontal turn has any navigation meaning.
                                change.consume()
                                if (axis == ReviewDragAxis.HORIZONTAL) {
                                    tracker.addPosition(change.uptimeMillis, change.position)
                                    val hasPage = if (distance < 0f) latestNext != null else latestPrevious != null
                                    visualDragX = if (hasPage) {
                                        distance.coerceIn(-pageStep, pageStep)
                                    } else {
                                        (distance * 0.23f).coerceIn(-edgeLimit, edgeLimit)
                                    }
                                }
                            }
                        } finally {
                            if (!settling && visualDragX != 0f) settle()
                        }
                    }
                }
        ) {
            @Composable fun neighborArtwork(media: PhotoItemEntity, direction: Int) {
                EditorialPhotoPrintMount(
                    photo = media,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp)
                        .graphicsLayer {
                            val shift = direction * pageStep + visualDragX
                            val depth = (abs(shift) / pageStep).coerceIn(0f, 1f)
                            translationX = shift
                            if (!reduceMotion) {
                                rotationZ = (shift / pageStep).coerceIn(-1f, 1f) * 1.8f
                                scaleX = 1f - 0.045f * depth
                                scaleY = scaleX
                                alpha = 1f - 0.36f * depth
                            }
                        }
                ) {
                    PhotoArtwork(
                        photo = media,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                        showVideoBadge = false,
                        showFormatBadge = false,
                        containerColor = Color.Transparent
                    )
                }
            }

            previousPhoto?.let { neighborArtwork(it, -1) }
            nextPhoto?.let { neighborArtwork(it, 1) }

            EditorialPhotoPrintMount(
                photo = photo,
                isPrimary = true,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp)
                    .zIndex(1f)
                    .graphicsLayer {
                        val depth = (abs(visualDragX) / pageStep).coerceIn(0f, 1f)
                        translationX = visualDragX
                        if (!reduceMotion) {
                            rotationZ = (visualDragX / pageStep).coerceIn(-1f, 1f) * 2.2f
                            alpha = 1f - 0.34f * depth
                            scaleX = 1f - 0.045f * depth
                            scaleY = scaleX
                        }
                    }
                    .testTag("memory_review_photo_card")
            ) {
                ReviewCardMedia(
                    photo = photo,
                    playable = canAct && !settling && preview == null,
                    leaving = movingToPage || !canAct || (preview != null && preview?.photo?.id != photo.id),
                    onInspectStill = { onInspectFullscreen(photo) }
                )
            }

            preview?.takeIf { it.photo.id != photo.id }?.let { stop ->
                EditorialPhotoPrintMount(
                    photo = stop.photo,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp)
                        .zIndex(2f)
                        .testTag("memory_review_timeline_preview")
                ) {
                    PhotoArtwork(
                        photo = stop.photo,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                        showVideoBadge = false,
                        showFormatBadge = false,
                        downsampleTier = ImageDownsampleTier.PREVIEW_CARD,
                        targetSizePx = 480,
                        containerColor = Color.Transparent
                    )
                }
            }

            // 拖拽日期线时在相框底部上方浮出日期签，避免手指遮挡下方图注。
            val reviewMotion = LocalMotion.current
            val scrubDateLabel = preview?.let { stop ->
                stringResource(R.string.memory_review_photo_date, stop.photo.year, stop.photo.month, stop.photo.day)
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = scrubDateLabel != null,
                enter = reviewMotion.chipEnter(),
                exit = reviewMotion.chipExit(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
                    .zIndex(3f)
            ) {
                Surface(
                    shape = RoundedCornerShape(3.dp),
                    color = DecoScrimInk.copy(alpha = 0.86f),
                    border = BorderStroke(1.dp, DecoGoldOnPhoto.copy(alpha = 0.62f)),
                    modifier = Modifier.testTag("memory_review_scrub_date_pill")
                ) {
                    Text(
                        text = scrubDateLabel.orEmpty(),
                        style = EditorialText.mono(12.sp, DecoPaperCream),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        ReviewDateRail(
            stops = stops,
            currentPhotoId = photo.id,
            preview = preview,
            dateLabel = stringResource(R.string.memory_review_photo_date, (preview?.photo ?: photo).year, (preview?.photo ?: photo).month, (preview?.photo ?: photo).day),
            enabled = canAct && !settling,
            onPreview = { preview = it },
            onSeek = seek,
            modifier = Modifier.fillMaxWidth()
        )

        MemoryReviewActionBar(
            canAct = canAct && !settling && preview == null,
            hasPrevious = previousPhoto != null,
            hasNext = nextPhoto != null,
            onPrevious = { settle(-1) },
            onKeep = { onAction(MemoryAction.KEEP) },
            onTreasure = { onAction(MemoryAction.TREASURE) },
            onTrash = { onAction(MemoryAction.TRASH) },
            onNextOrFinish = { if (nextPhoto != null) settle(1) else onFinish() },
            modifier = Modifier.padding(bottom = 8.dp)
        )
    }
}

@Composable
private fun ReviewDateRail(
    stops: List<ReviewStop>,
    currentPhotoId: Long,
    preview: ReviewStop?,
    dateLabel: String,
    enabled: Boolean,
    onPreview: (ReviewStop?) -> Unit,
    onSeek: (Int, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val ink = DecoInkOnGround
    val accent = DecoInkOnGround
    // 即使只剩最后 1 张也保留等高槽位，防止底部印章栏在末张突然下沉跳动。
    if (stops.size < 2) {
        Box(
            modifier = modifier
                .heightIn(min = 48.dp)
                .drawBehind {
                    if (stops.isNotEmpty()) {
                        val inset = 8.dp.toPx().coerceAtMost(size.width * 0.5f)
                        val y = center.y
                        drawLine(ink.copy(alpha = 0.22f), Offset(inset, y), Offset(size.width - inset, y), 1.dp.toPx())
                        drawCircle(accent, 4.dp.toPx(), Offset(center.x, y))
                    }
                }
        )
        return
    }
    val selected = stops.indexOfFirst { it.photo.id == currentPhotoId }.coerceAtLeast(0)
    val progress = preview?.let(stops::indexOf)?.takeIf { it >= 0 } ?: selected
    val last = stops.lastIndex.coerceAtLeast(0)
    val draggable = enabled && last > 0
    val previewStop by rememberUpdatedState(onPreview)
    val seekStop by rememberUpdatedState(onSeek)
    val haptic = LocalHapticFeedback.current
    val label = stringResource(R.string.memory_review_timeline)
    Box(
        modifier
            .heightIn(min = 48.dp)
            .testTag("memory_review_timeline")
            .semantics {
                contentDescription = label
                stateDescription = dateLabel
                progressBarRangeInfo = ProgressBarRangeInfo(selected.toFloat(), 0f..last.toFloat(), (last - 1).coerceAtLeast(0))
                if (draggable) {
                    setProgress { value ->
                        if (!value.isFinite()) return@setProgress false
                        val stop = stops.getOrNull(value.roundToInt().coerceIn(0, last))
                        if (stop == null || stop.photo.id == currentPhotoId) false
                        else {
                            seekStop(stop.index, stop.photo.id)
                            true
                        }
                    }
                }
            }
            .pointerInput(draggable, currentPhotoId, stops) {
                if (!draggable) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val inset = 8.dp.toPx()
                    fun stopAt(x: Float) = stops[reviewTimelinePosition(x, size.width.toFloat(), inset, stops.size)]
                    var lastPreview = stopAt(down.position.x)
                    previewStop(lastPreview)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed || event.changes.any { it.id != down.id && it.pressed }) break
                            val delta = change.position - down.position
                            if (abs(delta.y) > viewConfiguration.touchSlop && abs(delta.y) > abs(delta.x) * 1.2f) break
                            val stop = stopAt(change.position.x)
                            change.consume()
                            if (!change.pressed) {
                                seekStop(stop.index, stop.photo.id)
                                break
                            }
                            if (stop != lastPreview) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                previewStop(stop)
                                lastPreview = stop
                            }
                        }
                    } finally {
                        previewStop(null)
                    }
                }
            }
            .drawBehind {
                val inset = 8.dp.toPx().coerceAtMost(size.width * 0.5f)
                val y = center.y
                val span = size.width - 2f * inset
                fun xOf(index: Int) = if (last == 0) center.x else inset + span * index / last
                drawLine(ink.copy(alpha = 0.25f), Offset(inset, y), Offset(size.width - inset, y), 1.dp.toPx())
                for (index in stops.indices) {
                    drawCircle(ink.copy(alpha = 0.42f), 1.4.dp.toPx(), Offset(xOf(index), y))
                }
                drawCircle(accent, if (preview == null) 4.dp.toPx() else 5.dp.toPx(), Offset(xOf(progress), y))
            }
    )
}

/**
 * Editorial print mount: outer paper mat with fine gold border, recessed darkroom well,
 * and an integrated plate-caption bar below the photograph.
 */
@Composable
private fun EditorialPhotoPrintMount(
    photo: PhotoItemEntity,
    isPrimary: Boolean = false,
    modifier: Modifier = Modifier,
    mediaContent: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(DecoMat.copy(alpha = 0.94f))
            .border(1.dp, DecoGold.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(2.dp))
                .background(DecoGroundDeep)
                .border(0.75.dp, DecoGold.copy(alpha = 0.30f), RoundedCornerShape(2.dp))
        ) {
            PhotoMat(
                photo = photo,
                modifier = Modifier.fillMaxSize(),
                showEditorialMargins = true,
                testTag = if (isPrimary) "memory_review_photo_mat" else null
            )
            mediaContent()
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.memory_review_photo_date, photo.year, photo.month, photo.day),
                style = EditorialText.mono(11.sp, DecoGold),
                maxLines = 1,
                modifier = if (isPrimary) Modifier.testTag("memory_review_card_date") else Modifier
            )
            photo.locationName?.takeIf { it.isNotBlank() }?.let { location ->
                Text(
                    text = "· $location",
                    style = DecoType.Meta,
                    color = DecoInkOnGround.copy(alpha = 0.76f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            } ?: Spacer(Modifier.weight(1f))
            if (photo.isFavorite) {
                DecoIcon(
                    kind = DecoIconKind.FAVORITE,
                    color = DecoGold,
                    iconSize = 13.dp
                )
            }
            if (photo.isVideo && photo.durationMs > 0L) {
                MonoLine(
                    text = formatVideoDuration(photo.durationMs),
                    color = DecoInkOnGround.copy(alpha = 0.68f)
                )
            }
        }
    }
}

@Composable
private fun ReviewCardMedia(
    photo: PhotoItemEntity,
    playable: Boolean,
    leaving: Boolean,
    onInspectStill: () -> Unit
) {
    val motion = photo.isLivePhoto
    val canPlay = photo.isVideo || motion
    val context = LocalContext.current
    var requested by remember(photo.id) { mutableStateOf(false) }
    var resolvedClip by remember(photo.id, photo.contentUri, photo.motionVideoUri) { mutableStateOf<PhotoItemEntity?>(null) }
    var failed by remember(photo.id) { mutableStateOf(false) }

    LaunchedEffect(leaving) {
        if (leaving) requested = false
    }

    LaunchedEffect(requested, photo.id, photo.contentUri, photo.motionVideoUri) {
        if (!requested || !motion) return@LaunchedEffect
        val uri = withContext(Dispatchers.IO) {
            MotionPhotoPlaybackResolver.resolvePlaybackUri(context, photo)
        }
        if (uri == null) {
            requested = false
            failed = true
        } else {
            resolvedClip = photo.copy(
                contentUri = uri,
                mediaType = MediaType.VIDEO.name,
                mimeType = "video/mp4",
                durationMs = photo.motionVideoDurationMs
            )
        }
    }

    val video = if (photo.isVideo) photo else resolvedClip
    if (requested && !leaving && video != null) {
        InlineVideoPlayer(
            photo = video,
            posterPhoto = photo,
            playWhenReady = !leaving,
            showFullControls = false,
            cardPlayback = true,
            cardInputEnabled = playable,
            pauseAfterCompletion = true,
            onOpenFullscreen = onInspectStill,
            modifier = Modifier.fillMaxSize()
        )
        return
    }

    val playLabel = stringResource(if (motion) R.string.memory_review_play_motion_photo else R.string.cd_play_video)
    val inspectLabel = stringResource(R.string.memory_review_open_lightbox_cd)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (canPlay) {
                    Modifier
                        .testTag("memory_review_card_playback")
                        .clickable(
                            enabled = playable && !requested,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClickLabel = playLabel
                        ) {
                            failed = false
                            requested = true
                        }
                } else {
                    Modifier.clickable(
                        enabled = playable,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClickLabel = inspectLabel
                    ) { onInspectStill() }
                }
            )
    ) {
        PhotoArtwork(
            photo = photo,
            contentDescription = photo.caption,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
            containerColor = Color.Transparent
        )
        if (canPlay) {
            if (requested) CircularProgressIndicator(Modifier.size(24.dp), color = DecoGold, strokeWidth = 2.dp)
            else ReviewCardPlayCue()
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(CircleShape)
                    .clickable(enabled = playable, role = Role.Button, onClickLabel = inspectLabel) {
                        onInspectStill()
                    }
                    .semantics { contentDescription = inspectLabel }
                    .testTag("memory_review_media_fullscreen")
            ) {
                Surface(
                    shape = CircleShape,
                    color = DecoScrimInk.copy(alpha = 0.58f),
                    border = BorderStroke(1.dp, DecoGoldOnPhoto.copy(alpha = 0.62f)),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        DecoIcon(
                            kind = DecoIconKind.FULLSCREEN,
                            color = DecoPaperCream,
                            iconSize = 17.dp,
                            contentDescription = null
                        )
                    }
                }
            }
        }
        if (failed) {
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).padding(10.dp),
                shape = RoundedCornerShape(3.dp),
                color = DecoGroundDeep.copy(alpha = 0.92f)
            ) {
                Text(
                    stringResource(R.string.video_decode_error),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    fontSize = 12.sp,
                    color = DecoPaperCream
                )
            }
        }
    }
}
