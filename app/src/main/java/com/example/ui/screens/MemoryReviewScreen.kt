package com.example.ui.screens

import androidx.compose.ui.res.stringResource
import com.example.R
import android.content.Context
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.ImageDownsampleTier
import com.example.data.MediaType
import com.example.data.MotionPhotoPlaybackResolver
import com.example.data.PhotoItemEntity
import com.example.sensor.rememberHapticEngine
import com.example.ui.DateRangeFilter
import com.example.ui.FlipYearUiState
import com.example.ui.MemoryReviewExclusions
import com.example.ui.MemoryReviewMode
import com.example.ui.components.DecoPaperGround
import com.example.ui.components.InlineVideoPlayer
import com.example.ui.components.ReviewCardPlayCue
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.TimelineDateRangePickerDialog
import com.example.ui.ReviewDragAxis
import com.example.ui.reviewDragAxis
import com.example.ui.reviewPageDirection
import com.example.ui.reviewTimelinePosition
import com.example.ui.isMemoryReviewBlocked
import com.example.ui.memoryReviewNeighbor
import com.example.ui.memoryReviewSessionPreferenceName
import com.example.ui.selectMemoryReviewCandidates
import com.example.ui.components.DecoIconControl
import com.example.ui.components.DecoIconKind
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.isReducedMotionEnabled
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
private const val KEY_BLOCK_START = "block_start"
private const val KEY_BLOCK_END = "block_end"
private const val KEY_EXCLUDE_VIDEOS = "exclude_videos"
private const val KEY_EXCLUDE_SCREENSHOTS = "exclude_screenshots"
private const val KEY_EXCLUDE_DOCUMENTS = "exclude_documents"

private enum class MemoryAction { KEEP, TREASURE, TRASH }
private data class ReviewStop(val index: Int, val photo: PhotoItemEntity)
private data class RecordedMemoryAction(val photoId: Long, val action: MemoryAction)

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
    val restoredFocusPhotoId: Long? = null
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
        // Legacy entries only recorded action kinds; preserve their round and position,
        // but they cannot safely identify which photo should be restored by undo.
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
        restoredFocusPhotoId = prefs.getLong(KEY_RESTORED_FOCUS_ID, -1L).takeIf { it > 0L }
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
        .putLong(KEY_RESTORED_FOCUS_ID, session.restoredFocusPhotoId ?: -1L)
        .putString(KEY_IDENTIFIED_ACTIONS, session.actions.joinToString(",") { "${it.photoId}:${it.action.name}" })
        .remove(KEY_ACTIONS)
        .putString(KEY_ROUND_ID, session.roundId)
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
        .remove(KEY_RESTORED_FOCUS_ID)
        .remove(KEY_ACTIONS)
        .remove(KEY_IDENTIFIED_ACTIONS)
        .remove(KEY_ROUND_ID)
        .apply()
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
 * Low-pressure memory review flow. The queue is persisted as photo IDs so process death quietly
 * restores the current round, but the UI never presents it as a task or shows a remaining count.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoryReviewScreen(
    uiState: FlipYearUiState,
    reviewYear: Int? = null,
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
    val prefs = remember(context, reviewYear) {
        context.getSharedPreferences(memoryReviewSessionPreferenceName(reviewYear), Context.MODE_PRIVATE)
    }
    val rulePrefs = remember(context) { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    var storedSession by remember(prefs) { mutableStateOf(loadStoredSession(prefs)) }
    var exclusions by remember(rulePrefs) { mutableStateOf(loadExclusions(rulePrefs)) }
    val scopedPhotos = remember(uiState.allAccessiblePhotos, reviewYear) {
        uiState.allAccessiblePhotos.filter { reviewYear == null || it.year == reviewYear }
    }
    val byId = remember(scopedPhotos, exclusions) {
        scopedPhotos.filterNot { it.isMemoryReviewBlocked(exclusions) }.associateBy { it.id }
    }
    var showSettings by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showEmptyStartNotice by remember { mutableStateOf(false) }
    var actionInProgress by remember(prefs) { mutableStateOf(false) }
    var actionFailed by remember(prefs) { mutableStateOf(false) }
    val haptics = rememberHapticEngine()

    fun persist(session: StoredMemorySession?) {
        storedSession = session
        if (session == null) clearSession(prefs) else storeSession(prefs, session)
    }

    fun startSession(mode: MemoryReviewMode) {
        val selected = selectMemoryReviewCandidates(
            photos = scopedPhotos,
            mode = mode,
            exclusions = exclusions,
            targetCount = 24,
            reviewYear = reviewYear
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
                    roundId = UUID.randomUUID().toString()
                )
            )
        }
    }

    fun updateExclusions(next: MemoryReviewExclusions) {
        exclusions = next
        storeExclusions(rulePrefs, next)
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
    // Room may still emit a queued trash snapshot after the undo callback. Never
    // let that stale emission skip the restored item, and never render outside byId.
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

    DecoPaperGround(modifier = modifier.testTag("memory_review_screen")) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            @Composable fun backControl() {
                DecoIconControl(DecoIconKind.ARROW_BACK, stringResource(R.string.cd_back), DecoInkOnGround, onBack,
                    modifier = Modifier.testTag("memory_review_back_button"))
            }
            @Composable fun reviewTitle() {
                Text(
                    text = if (reviewYear != null) {
                        stringResource(R.string.memory_review_year_title, reviewYear)
                    } else when (session?.mode) {
                        MemoryReviewMode.RANDOM -> stringResource(R.string.memory_review_random_title)
                        MemoryReviewMode.ON_THIS_DAY -> stringResource(R.string.memory_review_on_this_day_title)
                        null -> stringResource(R.string.memory_review_title)
                    },
                    style = DecoType.Page,
                    color = DecoInkOnGround,
                    modifier = Modifier.testTag("memory_review_scope_title")
                )
            }
            @Composable fun reviewTools() {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = {
                            val current = storedSession ?: return@TextButton
                            val record = current.actions.lastOrNull() ?: return@TextButton
                            val index = current.ids.indexOf(record.photoId)
                            if (index < 0 || !canUndo) return@TextButton
                            actionInProgress = true
                            actionFailed = false
                            onUndoLastAction(current.roundId, record.photoId) { success ->
                                actionInProgress = false
                                actionFailed = !success
                                if (success) {
                                    persist(current.copy(
                                        index = index,
                                        kept = (current.kept - if (record.action == MemoryAction.KEEP) 1 else 0).coerceAtLeast(0),
                                        treasured = (current.treasured - if (record.action == MemoryAction.TREASURE) 1 else 0).coerceAtLeast(0),
                                        trashed = (current.trashed - if (record.action == MemoryAction.TRASH) 1 else 0).coerceAtLeast(0),
                                        currentPhotoId = record.photoId,
                                        actions = current.actions.dropLast(1),
                                        restoredFocusPhotoId = record.photoId
                                    ))
                                }
                            }
                        },
                        enabled = canUndo,
                        modifier = Modifier.testTag("memory_review_undo_button")
                    ) {
                        Text(stringResource(R.string.action_undo), style = DecoType.Action, color = if (canUndo) DecoGold else DecoInkOnGround.copy(alpha = 0.36f))
                    }
                    TextButton(
                        onClick = { showSettings = !showSettings },
                        modifier = Modifier.testTag("memory_review_settings_button")
                    ) {
                        Text(stringResource(R.string.memory_review_block_rules), style = DecoType.Action, color = DecoGold)
                    }
                }
            }
            val roomyReviewHeader = LocalDensity.current.fontScale >= 1.25f
            val headerPadding = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            if (roomyReviewHeader) {
                Column(headerPadding, horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        backControl()
                        Spacer(Modifier.weight(1f))
                        reviewTools()
                    }
                    reviewTitle()
                }
            } else {
                Row(headerPadding, verticalAlignment = Alignment.CenterVertically) {
                    backControl()
                    Spacer(Modifier.weight(1f))
                    reviewTitle()
                    Spacer(Modifier.weight(1f))
                    reviewTools()
                }
            }


            if (actionFailed) {
                Text(
                    stringResource(R.string.memory_review_action_not_saved),
                    color = DecoVerm,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
            }
            when {
                session == null -> MemoryReviewModeSelection(
                    reviewYear = reviewYear,
                    hasPhotos = scopedPhotos.isNotEmpty(),
                    showEmptyStartNotice = showEmptyStartNotice,
                    onStart = ::startSession
                )
                finished -> MemoryReviewCompletion(
                    kept = session.kept,
                    treasured = session.treasured,
                    trashed = session.trashed,
                    onNextRound = {
                        persist(null)
                    },
                    onOpenVault = {
                        persist(null)
                        onOpenVault()
                    },
                    onBack = {
                        persist(null)
                        onBack()
                    }
                )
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
                            MemoryReviewEmptySession(onRestart = { persist(null) })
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
                                    ) goTo(active, index)
                                },
                                onFinish = { goTo(session, session.ids.size) },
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
                                            persist(session.copy(
                                                index = nextIndex,
                                                kept = session.kept + if (action == MemoryAction.KEEP) 1 else 0,
                                                treasured = session.treasured + if (action == MemoryAction.TREASURE) 1 else 0,
                                                trashed = session.trashed + if (action == MemoryAction.TRASH) 1 else 0,
                                                currentPhotoId = session.ids.getOrNull(nextIndex),
                                                actions = session.actions + RecordedMemoryAction(displayedPhoto.id, action),
                                                restoredFocusPhotoId = null
                                            ))
                                        }
                                        when (action) {
                                            MemoryAction.KEEP -> onKeepPhoto(displayedPhoto, false, session.roundId) { success -> completeAction(success) }
                                            MemoryAction.TREASURE -> onKeepPhoto(displayedPhoto, true, session.roundId) { success -> completeAction(success) }
                                            MemoryAction.TRASH -> {
                                                onTrashPhoto(displayedPhoto, session.roundId, ::completeAction)
                                            }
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

    if (showSettings) {
        ModalBottomSheet(
            onDismissRequest = { showSettings = false },
            containerColor = DecoMat,
            contentColor = DecoInkOnGround
        ) {
            MemoryReviewExclusionPanel(
                exclusions = exclusions,
                onChange = ::updateExclusions,
                onOpenDatePicker = {
                    showSettings = false
                    showDatePicker = true
                }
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
private fun MemoryReviewModeSelection(
    reviewYear: Int?,
    hasPhotos: Boolean,
    showEmptyStartNotice: Boolean,
    onStart: (MemoryReviewMode) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.memory_review_intro_title),
            style = DecoType.Hero,
            color = DecoInkOnGround,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.memory_review_intro_body),
            style = MaterialTheme.typography.bodyMedium,
            color = DecoInkOnGround.copy(alpha = 0.70f),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        MemoryReviewModeButton(
            title = stringResource(if (reviewYear == null) R.string.memory_review_random_title else R.string.memory_review_year_start),
            subtitle = if (reviewYear == null) stringResource(R.string.memory_review_random_subtitle)
            else stringResource(R.string.memory_review_year_random_subtitle, reviewYear),
            enabled = hasPhotos,
            testTag = "memory_review_random_button",
            onClick = { onStart(MemoryReviewMode.RANDOM) }
        )
        if (reviewYear == null) {
            Spacer(modifier = Modifier.height(12.dp))
            MemoryReviewModeButton(
                title = stringResource(R.string.memory_review_on_this_day_title),
                subtitle = stringResource(R.string.memory_review_on_this_day_subtitle),
                enabled = hasPhotos,
                testTag = "memory_review_on_this_day_button",
                onClick = { onStart(MemoryReviewMode.ON_THIS_DAY) }
            )
        }
        if (!hasPhotos) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = if (reviewYear == null) stringResource(R.string.memory_review_empty)
                else stringResource(R.string.memory_review_year_empty, reviewYear),
                color = DecoInkOnGround.copy(alpha = 0.62f),
                fontFamily = DecoDisplayFontFamily
            )
        } else if (showEmptyStartNotice) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.memory_review_empty_filtered),
                color = DecoInkOnGround.copy(alpha = 0.62f),
                fontFamily = DecoDisplayFontFamily,
                modifier = Modifier.testTag("memory_review_no_candidates_notice")
            )
        }
    }
}

@Composable
private fun MemoryReviewModeButton(
    title: String,
    subtitle: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(3.dp),
        color = DecoMat.copy(alpha = if (enabled) 0.72f else 0.36f),
        border = BorderStroke(1.dp, DecoGold.copy(alpha = if (enabled) 0.72f else 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(title, style = DecoType.Heading, color = DecoInkOnGround)
            Spacer(modifier = Modifier.height(4.dp))
            Text(subtitle, fontSize = 12.sp, color = DecoInkOnGround.copy(alpha = 0.64f), textAlign = TextAlign.Center)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemoryReviewCard(
    photo: PhotoItemEntity,
    previousPhoto: PhotoItemEntity?,
    nextPhoto: PhotoItemEntity?,
    stops: List<ReviewStop>,
    canAct: Boolean,
    onSeek: (index: Int, expectedId: Long) -> Unit,
    onFinish: () -> Unit,
    onAction: (MemoryAction) -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val motionScale = scope.coroutineContext[MotionDurationScale]
    val fallbackReducedMotion = remember(context) { isReducedMotionEnabled(context) }
    val reduceMotion = motionScale?.scaleFactor?.let { it == 0f } ?: fallbackReducedMotion
    var dragX by remember { mutableFloatStateOf(0f) }
    var settling by remember { mutableStateOf(false) }
    var leavingForPage by remember { mutableStateOf(false) }
    var preview by remember(photo.id, stops) { mutableStateOf<ReviewStop?>(null) }
    val seek by rememberUpdatedState(onSeek)
    val enabled by rememberUpdatedState(canAct)
    val currentId by rememberUpdatedState(photo.id)
    val isScrubbing by rememberUpdatedState(preview != null)
    val previousStop = stops.firstOrNull { it.photo.id == previousPhoto?.id }
    val nextStop = stops.firstOrNull { it.photo.id == nextPhoto?.id }
    val latestPrevious by rememberUpdatedState(previousStop)
    val latestNext by rememberUpdatedState(nextStop)
    val density = LocalDensity.current
    val pageThreshold = with(density) { 66.dp.toPx() }
    val flickMinDistance = with(density) { 30.dp.toPx() }
    val flickVelocity = with(density) { 900.dp.toPx() }
    val edgeLimit = with(density) { 32.dp.toPx() }
    val cardInset = with(density) { 26.dp.toPx() }
    var stageWidth by remember { mutableIntStateOf(0) }
    val pageStep = (stageWidth - cardInset).coerceAtLeast(1f)

    fun settle(direction: Int = 0, velocity: Float = 0f) {
        if (settling) return
        val stop = if (direction > 0) latestNext else if (direction < 0) latestPrevious else null
        val origin = currentId
        val start = dragX
        if (start == 0f && stop == null) return
        settling = true
        leavingForPage = stop != null
        scope.launch {
            try {
                if (!reduceMotion) {
                    val destination = if (stop == null) 0f else -direction * pageStep
                    val fling = if (stop != null && velocity * direction < 0f) {
                        velocity.coerceIn(-pageStep * 4, pageStep * 4)
                    } else 0f
                    Animatable(start).animateTo(
                        targetValue = destination,
                        animationSpec = spring(
                            dampingRatio = if (stop == null) 0.84f else Spring.DampingRatioNoBouncy,
                            stiffness = if (stop == null) Spring.StiffnessMedium else Spring.StiffnessMediumLow,
                            visibilityThreshold = 0.8f
                        ),
                        initialVelocity = fling
                    ) { dragX = value.coerceIn(-pageStep, pageStep) }
                }
                val stillAdjacent = if (direction > 0) latestNext else latestPrevious
                if (stop != null && enabled && currentId == origin && stillAdjacent?.photo?.id == stop.photo.id) {
                    // Dock the already-composed poster; resetting its position and changing
                    // the cursor in one main-thread turn avoids reloading the incoming image.
                    dragX = 0f
                    seek(stop.index, stop.photo.id)
                }
            } finally {
                dragX = 0f
                settling = false
                leavingForPage = false
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.fillMaxWidth().weight(1f).onSizeChanged { stageWidth = it.width }.clipToBounds()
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
                                    dragX = if (hasPage) distance.coerceIn(-pageStep, pageStep)
                                    else (distance * 0.23f).coerceIn(-edgeLimit, edgeLimit)
                                }
                            }
                        } finally {
                            if (!settling && dragX != 0f) settle()
                        }
                    }
                }
        ) {
            val previewStop = preview
            listOfNotNull(previousPhoto, photo, nextPhoto).forEach { media ->
                key(media.id) {
                    val relative = when (media.id) {
                        photo.id -> 0
                        previousPhoto?.id -> -1
                        else -> 1
                    }
                    Box(
                        Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 4.dp)
                            .zIndex(if (relative == 0) 1f else 0f)
                            .graphicsLayer {
                                val shift = relative * pageStep + dragX
                                val depth = (abs(shift) / pageStep).coerceIn(0f, 1f)
                                translationX = shift
                                if (!reduceMotion) {
                                    translationY = depth * 7.dp.toPx()
                                    rotationZ = (shift / pageStep).coerceIn(-1f, 1f) * 1.8f
                                    scaleX = 1f - depth * 0.038f
                                    scaleY = scaleX
                                    alpha = 1f - depth * 0.27f
                                }
                            }.then(reviewCardFrame())
                            .then(if (relative == 0) Modifier.testTag("memory_review_photo_card") else Modifier)
                    ) {
                        val isForeground = relative == 0 && previewStop == null
                        val canPlay = media.isLivePhoto || media.isVideo
                        PhotoArtwork(
                            media, media.caption.takeIf { isForeground && !canPlay },
                            Modifier.fillMaxSize().then(
                                if (isForeground) Modifier.testTag("memory_review_media_${media.id}") else Modifier
                            ),
                            ContentScale.Fit, showVideoBadge = false, showFormatBadge = false
                        )
                        if (relative == 0 && canPlay) {
                            ReviewCardMedia(
                                media, playable = canAct && !settling && previewStop == null,
                                leaving = leavingForPage || !canAct || (previewStop != null && previewStop.photo.id != media.id)
                            )
                        }
                    }
                }
            }
            if (previewStop != null && previewStop.photo.id != photo.id) {
                val peek = previewStop.photo
                Box(
                    Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 4.dp)
                        .zIndex(2f).then(reviewCardFrame()).testTag("memory_review_timeline_preview")
                ) {
                    PhotoArtwork(
                        peek, null, Modifier.fillMaxSize(), ContentScale.Fit,
                        showVideoBadge = false, showFormatBadge = false,
                        downsampleTier = ImageDownsampleTier.PREVIEW_CARD, targetSizePx = 480
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        val shown = preview?.photo ?: photo
        val date = stringResource(R.string.memory_review_photo_date, shown.year, shown.month, shown.day)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                date, style = DecoType.Meta, color = DecoInkOnGround.copy(alpha = 0.88f),
                modifier = Modifier.testTag("memory_review_card_date")
            )
            shown.locationName?.takeIf { it.isNotBlank() }?.let { name ->
                Text(name, style = DecoType.Meta, color = DecoInkOnGround.copy(alpha = 0.70f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val canBrowse = canAct && !settling
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                enabled = canBrowse && preview == null && previousStop != null,
                onClick = { settle(-1) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("memory_review_previous_button")
            ) {
                Text(stringResource(R.string.memory_review_previous), style = DecoType.Action)
            }
            ReviewDateRail(
                stops = stops,
                currentPhotoId = photo.id,
                preview = preview,
                dateLabel = date,
                enabled = canBrowse,
                onPreview = { preview = it },
                onSeek = seek,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                enabled = canBrowse && preview == null,
                onClick = { if (nextStop != null) settle(1) else onFinish() },
                modifier = Modifier.heightIn(min = 48.dp).testTag("memory_review_next_button")
            ) {
                Text(stringResource(if (nextStop != null) R.string.memory_review_next else R.string.memory_review_finish),
                    style = DecoType.Action)
            }
        }
        val allowActions = canBrowse && preview == null
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 3.dp, bottom = 12.dp).height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MemoryActionButton(stringResource(R.string.action_keep), DecoGold, "memory_review_keep_button", Modifier.weight(1f).fillMaxHeight(), allowActions) {
                onAction(MemoryAction.KEEP)
            }
            MemoryActionButton(stringResource(R.string.action_favorite), DecoGold, "memory_review_treasure_button", Modifier.weight(1f).fillMaxHeight(), allowActions) {
                onAction(MemoryAction.TREASURE)
            }
            MemoryActionButton(stringResource(R.string.action_trash), DecoVerm, "memory_review_trash_button", Modifier.weight(1.4f).fillMaxHeight(), allowActions) {
                onAction(MemoryAction.TRASH)
            }
        }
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
    val selected = stops.indexOfFirst { it.photo.id == currentPhotoId }.coerceAtLeast(0)
    val progress = preview?.let(stops::indexOf)?.takeIf { it >= 0 } ?: selected
    val last = stops.lastIndex.coerceAtLeast(0)
    val draggable = enabled && last > 0
    val previewStop by rememberUpdatedState(onPreview)
    val seekStop by rememberUpdatedState(onSeek)
    val ink = DecoInkOnGround
    val accent = DecoVerm
    val label = stringResource(R.string.memory_review_timeline)
    Box(
        modifier.heightIn(min = 48.dp).testTag("memory_review_timeline")
            .semantics {
                contentDescription = label
                stateDescription = dateLabel
                if (last > 0) progressBarRangeInfo = ProgressBarRangeInfo(selected.toFloat(), 0f..last.toFloat(), last - 1)
                if (draggable) setProgress { value ->
                    if (!value.isFinite()) return@setProgress false
                    val stop = stops.getOrNull(value.roundToInt().coerceIn(0, last))
                    if (stop == null || stop.photo.id == currentPhotoId) false
                    else {
                        seekStop(stop.index, stop.photo.id)
                        true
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
                val span = size.width - 2 * inset
                fun xOf(index: Int) = if (last == 0) center.x else inset + span * index / last
                if (last > 0) {
                    drawLine(ink.copy(alpha = 0.25f), Offset(inset, y), Offset(size.width - inset, y), 1.dp.toPx())
                    for (index in stops.indices) drawCircle(ink.copy(alpha = 0.42f), 1.4.dp.toPx(), Offset(xOf(index), y))
                }
                drawCircle(accent, if (preview == null) 4.dp.toPx() else 5.dp.toPx(), Offset(xOf(progress), y))
            }
    )
}

@Composable
private fun reviewCardFrame() = Modifier
    .clip(RoundedCornerShape(3.dp))
    .background(DecoGroundDeep)
    .border(1.5.dp, DecoGold.copy(alpha = 0.72f), RoundedCornerShape(3.dp))

@Composable
private fun ReviewCardMedia(photo: PhotoItemEntity, playable: Boolean, leaving: Boolean) {
    val motion = photo.isLivePhoto
    val context = LocalContext.current
    var requested by remember(photo.id) { mutableStateOf(false) }
    var resolvedClip by remember(photo.id, photo.contentUri, photo.motionVideoUri) { mutableStateOf<PhotoItemEntity?>(null) }
    var failed by remember(photo.id) { mutableStateOf(false) }

    LaunchedEffect(leaving) {
        if (leaving) requested = false
    }

    LaunchedEffect(requested, leaving, photo.id, photo.contentUri, photo.motionVideoUri) {
        if (!requested || leaving || !motion || resolvedClip != null) return@LaunchedEffect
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
            modifier = Modifier.fillMaxSize()
        )
        return
    }

    val playLabel = stringResource(if (motion) R.string.memory_review_play_motion_photo else R.string.cd_play_video)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize()
            .testTag("memory_review_card_playback")
            .semantics { contentDescription = photo.caption?.takeIf { it.isNotBlank() } ?: playLabel }
            .clickable(
                enabled = playable && !requested,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = playLabel
            ) { failed = false; requested = true }
    ) {
        if (requested) CircularProgressIndicator(Modifier.size(24.dp), color = DecoGold, strokeWidth = 2.dp)
        else ReviewCardPlayCue()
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

@Composable
private fun MemoryActionButton(
    label: String,
    color: androidx.compose.ui.graphics.Color,
    testTag: String,
    modifier: Modifier,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(3.dp),
        color = color.copy(alpha = if (color == DecoVerm) 0.14f else 0.18f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.72f)),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)) {
            Text(label, fontFamily = DecoDisplayFontFamily, fontWeight = FontWeight.Bold, color = DecoInkOnGround, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun MemoryReviewCompletion(
    kept: Int,
    treasured: Int,
    trashed: Int,
    onNextRound: () -> Unit,
    onOpenVault: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            stringResource(R.string.memory_review_round_finished),
            style = DecoType.Hero,
            color = DecoInkOnGround
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            stringResource(R.string.memory_review_round_summary, kept, treasured, trashed),
            fontFamily = DecoDisplayFontFamily,
            color = DecoInkOnGround.copy(alpha = 0.72f),
            modifier = Modifier.testTag("memory_review_summary")
        )
        Spacer(modifier = Modifier.height(24.dp))
        MemoryReviewModeButton(stringResource(R.string.memory_review_next_round), stringResource(R.string.memory_review_next_round_subtitle), true, "memory_review_next_round_button", onNextRound)
        Spacer(modifier = Modifier.height(10.dp))
        MemoryReviewModeButton(stringResource(R.string.memory_review_open_vault), stringResource(R.string.memory_review_open_vault_subtitle), true, "memory_review_open_vault_button", onOpenVault)
        Spacer(modifier = Modifier.height(10.dp))
        TextButton(onClick = onBack, modifier = Modifier.testTag("memory_review_done_back_button")) {
            Text(stringResource(R.string.cd_back), style = DecoType.Action, color = DecoGold)
        }
    }
}

@Composable
private fun MemoryReviewWaitingForMedia(
    restoring: Boolean = false,
    onContinue: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(if (restoring) R.string.memory_review_restoring_photo else R.string.memory_review_photo_unavailable),
            style = DecoType.Sheet,
            color = DecoInkOnGround,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(if (restoring) R.string.memory_review_restoring_hint else R.string.memory_review_progress_kept),
            color = DecoInkOnGround.copy(alpha = 0.66f),
            textAlign = TextAlign.Center
        )
        if (onContinue != null) {
            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = onContinue,
                modifier = Modifier.heightIn(min = 48.dp).testTag("memory_review_skip_unavailable")
            ) { Text(stringResource(R.string.memory_review_skip_unavailable), style = DecoType.Action) }
        }
    }
}

@Composable
private fun MemoryReviewEmptySession(onRestart: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            stringResource(R.string.review_access_paused),
            style = DecoType.Page,
            color = DecoInkOnGround,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            stringResource(R.string.memory_review_media_missing),
            color = DecoInkOnGround.copy(alpha = 0.66f),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(18.dp))
        TextButton(onClick = onRestart, modifier = Modifier.testTag("memory_review_restart_button")) {
            Text(stringResource(R.string.memory_review_restart), style = DecoType.Action, color = DecoGold)
        }
    }
}

@Composable
private fun MemoryReviewExclusionPanel(
    exclusions: MemoryReviewExclusions,
    onChange: (MemoryReviewExclusions) -> Unit,
    onOpenDatePicker: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(DecoMat.copy(alpha = 0.46f))
            .border(1.dp, DecoGold.copy(alpha = 0.28f), RoundedCornerShape(3.dp))
            .padding(12.dp)
            .testTag("memory_review_exclusion_panel")
    ) {
        Text(stringResource(R.string.memory_review_block_rules), style = DecoType.Section, color = DecoInkOnGround)
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MemoryReviewToggle(stringResource(R.string.memory_review_media_video), exclusions.excludeVideos, Modifier.weight(1f), "memory_review_exclude_videos") {
                onChange(exclusions.copy(excludeVideos = !exclusions.excludeVideos))
            }
            MemoryReviewToggle(stringResource(R.string.memory_review_media_screenshots), exclusions.excludeScreenshots, Modifier.weight(1f), "memory_review_exclude_screenshots") {
                onChange(exclusions.copy(excludeScreenshots = !exclusions.excludeScreenshots))
            }
            MemoryReviewToggle(stringResource(R.string.memory_review_media_documents), exclusions.excludeDocuments, Modifier.weight(1f), "memory_review_exclude_documents") {
                onChange(exclusions.copy(excludeDocuments = !exclusions.excludeDocuments))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
            onClick = onOpenDatePicker,
            shape = RoundedCornerShape(3.dp),
            color = if (exclusions.hasBlockedDateRange) DecoGold.copy(alpha = 0.15f) else DecoMat.copy(alpha = 0.3f),
            border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.34f)),
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag("memory_review_blocked_dates_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = if (exclusions.hasBlockedDateRange) stringResource(R.string.memory_review_blocked_dates_set) else stringResource(R.string.memory_review_set_blocked_dates),
                    fontFamily = DecoDisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = DecoInkOnGround,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun MemoryReviewToggle(
    label: String,
    enabled: Boolean,
    modifier: Modifier,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(3.dp),
        color = if (enabled) DecoGold.copy(alpha = 0.18f) else DecoMat.copy(alpha = 0.28f),
        border = BorderStroke(1.dp, if (enabled) DecoGold else DecoGold.copy(alpha = 0.24f)),
        modifier = modifier.heightIn(min = 44.dp).testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                label,
                fontFamily = DecoDisplayFontFamily,
                fontWeight = if (enabled) FontWeight.Bold else FontWeight.Normal,
                fontSize = 12.sp,
                color = DecoInkOnGround,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
