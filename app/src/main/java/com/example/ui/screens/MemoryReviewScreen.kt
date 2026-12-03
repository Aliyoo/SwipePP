package com.example.ui.screens

import androidx.compose.ui.res.stringResource
import com.example.R
import android.content.Context
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.example.ui.isMemoryReviewBlocked
import com.example.ui.memoryReviewNeighbor
import com.example.ui.memoryReviewSessionPreferenceName
import com.example.ui.selectMemoryReviewCandidates
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoVerm
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

private const val PREFS_NAME = "memory_review"
private const val KEY_MODE = "mode"
private const val KEY_IDS = "ids"
private const val KEY_INDEX = "index"
private const val KEY_CURRENT_ID = "current_id"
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
    val roundId: String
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
        roundId = prefs.getString(KEY_ROUND_ID, null).orEmpty()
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
    var pendingUndoPhotoId by remember(prefs) { mutableStateOf<Long?>(null) }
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
    }

    fun goTo(active: StoredMemorySession, index: Int) {
        actionFailed = false
        persist(active.copy(index = index, currentPhotoId = active.ids.getOrNull(index)))
    }

    val session = storedSession
    val actedIds = remember(session?.actions) { session?.actions.orEmpty().mapTo(HashSet()) { it.photoId } }
    fun neighbor(active: StoredMemorySession, direction: Int): Int? =
        memoryReviewNeighbor(active.ids, active.index, direction, byId.keys, actedIds)

    LaunchedEffect(pendingUndoPhotoId, byId) {
        val id = pendingUndoPhotoId ?: return@LaunchedEffect
        if (id !in byId) delay(2500)
        pendingUndoPhotoId = null
    }
    LaunchedEffect(session, byId, uiState.inaccessibleMediaIds, uiState.isLoading, pendingUndoPhotoId, actionInProgress) {
        val active = session ?: return@LaunchedEffect
        if (active.index !in active.ids.indices || uiState.isLoading || actionInProgress) return@LaunchedEffect
        val currentId = active.ids[active.index]
        if ((currentId in byId && currentId !in actedIds) || currentId in uiState.inaccessibleMediaIds ||
            currentId == pendingUndoPhotoId
        ) return@LaunchedEffect
        goTo(active, neighbor(active, 1) ?: neighbor(active, -1) ?: active.ids.size)
    }
    val finished = session != null && session.index >= session.ids.size
    val canUndo = session?.let { it.roundId in undoableRoundIds && it.actions.isNotEmpty() } == true &&
        !actionInProgress && pendingUndoPhotoId == null

    DecoPaperGround(modifier = modifier.testTag("memory_review_screen")) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            @Composable fun backControl() {
                TextButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("memory_review_back_button")
                ) {
                    Text(stringResource(R.string.cd_back), fontFamily = DecoDisplayFontFamily, color = DecoGold, fontWeight = FontWeight.Bold)
                }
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
                    fontFamily = DecoDisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = DecoInkOnGround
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
                                    pendingUndoPhotoId = record.photoId.takeIf { it !in byId }
                                    persist(current.copy(
                                        index = index,
                                        kept = (current.kept - if (record.action == MemoryAction.KEEP) 1 else 0).coerceAtLeast(0),
                                        treasured = (current.treasured - if (record.action == MemoryAction.TREASURE) 1 else 0).coerceAtLeast(0),
                                        trashed = (current.trashed - if (record.action == MemoryAction.TRASH) 1 else 0).coerceAtLeast(0),
                                        currentPhotoId = record.photoId,
                                        actions = current.actions.dropLast(1)
                                    ))
                                }
                            }
                        },
                        enabled = canUndo,
                        modifier = Modifier.testTag("memory_review_undo_button")
                    ) {
                        Text(stringResource(R.string.action_undo), fontFamily = DecoDisplayFontFamily, color = if (canUndo) DecoGold else DecoInkOnGround.copy(alpha = 0.36f), fontWeight = FontWeight.Bold)
                    }
                    TextButton(
                        onClick = { showSettings = !showSettings },
                        modifier = Modifier.testTag("memory_review_settings_button")
                    ) {
                        Text(stringResource(R.string.memory_review_block_rules), fontFamily = DecoDisplayFontFamily, color = DecoGold, fontWeight = FontWeight.Bold)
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
                        if (session.ids.getOrNull(session.index) in uiState.inaccessibleMediaIds || pendingUndoPhotoId != null || uiState.isLoading) {
                            MemoryReviewWaitingForMedia()
                        } else {
                            MemoryReviewEmptySession(onRestart = { persist(null) })
                        }
                    } else {
                        val displayedPhoto = current
                        val previous = neighbor(session, -1)
                        val next = neighbor(session, 1)
                        key(displayedPhoto.id) {
                            MemoryReviewCard(
                                photo = displayedPhoto,
                                previousPhoto = previous?.let { byId[session.ids[it]] },
                                nextPhoto = next?.let { byId[session.ids[it]] },
                                canAct = !actionInProgress && pendingUndoPhotoId == null,
                                onPrevious = previous?.let { index -> { goTo(session, index) } },
                                onNext = next?.let { index -> { goTo(session, index) } },
                                onFinish = { goTo(session, session.ids.size) },
                                onAction = { action ->
                                    if (!actionInProgress && pendingUndoPhotoId == null && canActOnMedia(listOf(displayedPhoto))) {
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
                                                actions = session.actions + RecordedMemoryAction(displayedPhoto.id, action)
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
            containerColor = DecoPaperCream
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
            fontFamily = DecoDisplayFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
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
            title = stringResource(R.string.memory_review_random_title),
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
            Text(title, fontFamily = DecoDisplayFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = DecoInkOnGround)
            Spacer(modifier = Modifier.height(4.dp))
            Text(subtitle, fontSize = 12.sp, color = DecoInkOnGround.copy(alpha = 0.64f), textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun MemoryReviewCard(
    photo: PhotoItemEntity,
    previousPhoto: PhotoItemEntity?,
    nextPhoto: PhotoItemEntity?,
    canAct: Boolean,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
    onFinish: () -> Unit,
    onAction: (MemoryAction) -> Unit
) {
    val scope = rememberCoroutineScope()
    var visualDragX by remember(photo.id) { mutableFloatStateOf(0f) }
    var visualDragY by remember(photo.id) { mutableFloatStateOf(0f) }
    var settling by remember(photo.id) { mutableStateOf(false) }
    var movingToPage by remember(photo.id) { mutableStateOf(false) }
    val action by rememberUpdatedState(onAction)
    val previous by rememberUpdatedState(onPrevious)
    val next by rememberUpdatedState(onNext)
    val enabled by rememberUpdatedState(canAct)
    val density = LocalDensity.current
    val verticalThreshold = with(density) { 66.dp.toPx() }
    val previewThreshold = with(density) { 23.dp.toPx() }
    val pageThreshold = with(density) { 66.dp.toPx() }
    val flickMinDistance = with(density) { 30.dp.toPx() }
    val flickVelocity = with(density) { 900.dp.toPx() }
    val cardInset = with(density) { 24.dp.toPx() }
    var stageWidth by remember { mutableIntStateOf(0) }
    val pageStep = (stageWidth - cardInset).coerceAtLeast(1f)

    fun settle(pageStep: Float, direction: Int = 0, endVelocity: Float = 0f, verticalAction: MemoryAction? = null) {
        if (settling) return
        val startX = visualDragX
        val startY = visualDragY
        settling = true
        movingToPage = direction != 0
        scope.launch {
            var pageChanged = false
            try {
                val target = -direction * pageStep
                // A page docks before the cursor or playback changes. Quiet spring
                // return for cancelled swipes; no artificial bounce on a full turn.
                animate(
                    initialValue = startX,
                    targetValue = target,
                    initialVelocity = if (direction == 0) 0f else endVelocity.coerceIn(-pageStep * 5, pageStep * 5),
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = if (direction == 0) Spring.StiffnessMedium else Spring.StiffnessMediumLow,
                        visibilityThreshold = 0.8f
                    )
                ) { value, _ ->
                    visualDragX = value.coerceIn(-pageStep, pageStep)
                }
                if (startY != 0f) {
                    animate(startY, 0f, animationSpec = spring(stiffness = Spring.StiffnessMedium, visibilityThreshold = 0.8f)) { value, _ ->
                        visualDragY = value
                    }
                }
                if (enabled) {
                    val destination = if (direction < 0) previous else if (direction > 0) next else null
                    if (destination != null) {
                        destination()
                        pageChanged = true
                    } else if (verticalAction != null) action(verticalAction)
                }
            } finally {
                // Do not re-center the outgoing card before the keyed composition
                // is replaced. A cancellation/failure leaves the current card intact.
                if (!pageChanged) {
                    visualDragX = 0f
                    visualDragY = 0f
                    settling = false
                    movingToPage = false
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .padding(bottom = 12.dp)
                .fillMaxWidth(0.22f)
                .height(1.dp)
                .background(DecoGold.copy(alpha = 0.30f))
        )
        Box(Modifier.fillMaxWidth().weight(1f).onSizeChanged { stageWidth = it.width }.clipToBounds()) {
            val travelLimit = with(density) { 68.dp.toPx() }
            val edgeLimit = with(density) { 40.dp.toPx() }
            @Composable fun neighborArtwork(media: PhotoItemEntity, direction: Int) {
                Box(
                    Modifier.fillMaxSize().padding(horizontal = 12.dp).graphicsLayer {
                        val shift = direction * pageStep + visualDragX
                        val depth = (abs(shift) / pageStep).coerceIn(0f, 1f)
                        translationX = shift
                        scaleX = 1f - 0.045f * depth
                        scaleY = scaleX
                        alpha = 1f - 0.36f * depth
                    }.then(reviewCardFrame())
                ) {
                    PhotoArtwork(media, null, Modifier.fillMaxSize(), ContentScale.Fit, showVideoBadge = false, showFormatBadge = false)
                }
            }
            previousPhoto?.let { neighborArtwork(it, -1) }
            nextPhoto?.let { neighborArtwork(it, 1) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp)
                    .pointerInput(photo.id, pageStep, verticalThreshold) {
                        var x = 0f
                        var y = 0f
                        var axis: ReviewDragAxis? = null
                        var tracker = VelocityTracker()
                        detectDragGestures(
                            onDragStart = {
                                x = 0f; y = 0f; axis = null; tracker = VelocityTracker()
                            },
                            onDragCancel = { if (!settling && (visualDragX != 0f || visualDragY != 0f)) settle(pageStep) },
                            onDrag = { change, amount ->
                                if (!enabled || settling) return@detectDragGestures
                                change.consume()
                                x += amount.x
                                y += amount.y
                                tracker.addPosition(change.uptimeMillis, change.position)
                                if (axis == null) axis = reviewDragAxis(x, y)
                                when (axis) {
                                    ReviewDragAxis.HORIZONTAL -> {
                                        val hasPage = if (x < 0f) next != null else previous != null
                                        visualDragX = if (hasPage) {
                                            (x * 0.96f).coerceIn(-pageStep, pageStep)
                                        } else {
                                            (x * 0.25f).coerceIn(-edgeLimit, edgeLimit)
                                        }
                                    }
                                    ReviewDragAxis.VERTICAL -> visualDragY = (y * 0.55f).coerceIn(-travelLimit, travelLimit)
                                    null -> Unit
                                }
                            },
                            onDragEnd = {
                                if (!settling && (visualDragX != 0f || visualDragY != 0f)) {
                                    val velocity = if (axis == ReviewDragAxis.HORIZONTAL) tracker.calculateVelocity().x else 0f
                                    val requested = reviewPageDirection(x, velocity, pageThreshold, flickMinDistance, flickVelocity)
                                    val direction = if (enabled && axis == ReviewDragAxis.HORIZONTAL &&
                                        ((requested == 1 && next != null) || (requested == -1 && previous != null))
                                    ) requested else 0
                                    val verticalAction = if (enabled && axis == ReviewDragAxis.VERTICAL) when {
                                        y < -verticalThreshold -> MemoryAction.TRASH
                                        y > verticalThreshold -> MemoryAction.KEEP
                                        else -> null
                                    } else null
                                    settle(pageStep, direction, velocity, verticalAction)
                                }
                            }
                        )
                    }
                    .graphicsLayer {
                        val depth = (abs(visualDragX) / pageStep).coerceIn(0f, 1f)
                        translationX = visualDragX
                        translationY = visualDragY
                        rotationZ = (visualDragX / pageStep) * 2.2f + (visualDragY / travelLimit) * 1.1f
                        alpha = 1f - 0.34f * depth
                        scaleX = 1f - 0.045f * depth
                        scaleY = scaleX
                    }
                    .then(reviewCardFrame())
                    .testTag("memory_review_photo_card")
            ) {
                ReviewCardMedia(photo, playable = canAct && !settling, leaving = movingToPage)
                val vertical = visualDragY
                if (abs(vertical) > previewThreshold) {
                    val isTrash = vertical < 0f
                    val label = if (isTrash) R.string.action_trash else R.string.action_keep
                    val tint = if (isTrash) DecoVerm else DecoGold
                    Box(
                        modifier = Modifier.fillMaxSize().background(tint.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(shape = RoundedCornerShape(3.dp), color = if (isTrash) DecoVerm else DecoGroundDeep) {
                            Text(
                                stringResource(label),
                                fontFamily = DecoDisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = DecoPaperCream,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = if (photo.locationName.isNullOrBlank()) {
                            stringResource(R.string.memory_review_photo_date, photo.year, photo.month, photo.day)
                        } else {
                            stringResource(R.string.memory_review_photo_date_location, photo.year, photo.month, photo.day, photo.locationName)
                        },
            fontFamily = DecoDisplayFontFamily,
            color = DecoInkOnGround.copy(alpha = 0.68f),
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                enabled = canAct && !settling && previousPhoto != null,
                onClick = { settle(pageStep, -1) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("memory_review_previous_button")
            ) {
                Text(stringResource(R.string.memory_review_previous), fontFamily = DecoDisplayFontFamily)
            }
            TextButton(
                enabled = canAct && !settling,
                onClick = { if (nextPhoto != null) settle(pageStep, 1) else onFinish() },
                modifier = Modifier.heightIn(min = 48.dp).testTag("memory_review_next_button")
            ) {
                Text(stringResource(if (nextPhoto != null) R.string.memory_review_next else R.string.memory_review_finish),
                    fontFamily = DecoDisplayFontFamily)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MemoryActionButton(stringResource(R.string.action_keep), DecoGold, "memory_review_keep_button", Modifier.weight(1f).fillMaxHeight(), canAct && !settling) {
                onAction(MemoryAction.KEEP)
            }
            MemoryActionButton(stringResource(R.string.action_favorite), DecoGold, "memory_review_treasure_button", Modifier.weight(1f).fillMaxHeight(), canAct && !settling) {
                onAction(MemoryAction.TREASURE)
            }
            MemoryActionButton(stringResource(R.string.action_trash), DecoVerm, "memory_review_trash_button", Modifier.weight(1.4f).fillMaxHeight(), canAct && !settling) {
                onAction(MemoryAction.TRASH)
            }
        }
        Text(
            text = stringResource(R.string.memory_review_gesture_hint),
            fontSize = 11.sp,
            color = DecoInkOnGround.copy(alpha = 0.52f),
            modifier = Modifier.padding(bottom = 10.dp)
        )
    }
}

@Composable
private fun reviewCardFrame() = Modifier
    .clip(RoundedCornerShape(3.dp))
    .background(DecoGroundDeep)
    .border(1.5.dp, DecoGold.copy(alpha = 0.72f), RoundedCornerShape(3.dp))

@Composable
private fun ReviewCardMedia(photo: PhotoItemEntity, playable: Boolean, leaving: Boolean) {
    val motion = photo.isLivePhoto
    val canPlay = photo.isVideo || motion
    val context = LocalContext.current
    var requested by remember(photo.id) { mutableStateOf(false) }
    var resolvedClip by remember(photo.id, photo.contentUri, photo.motionVideoUri) { mutableStateOf<PhotoItemEntity?>(null) }
    var failed by remember(photo.id) { mutableStateOf(false) }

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
    if (requested && video != null) {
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
        modifier = Modifier.fillMaxSize().then(
            if (canPlay) Modifier
                .testTag("memory_review_card_playback")
                .clickable(
                    enabled = playable && !requested,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClickLabel = playLabel
                ) { failed = false; requested = true }
            else Modifier
        )
    ) {
        PhotoArtwork(photo, photo.caption, Modifier.fillMaxSize(), ContentScale.Fit)
        if (canPlay) {
            if (requested) CircularProgressIndicator(Modifier.size(24.dp), color = DecoGold, strokeWidth = 2.dp)
            else ReviewCardPlayCue()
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
            fontFamily = DecoDisplayFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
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
            Text(stringResource(R.string.cd_back), fontFamily = DecoDisplayFontFamily, color = DecoGold, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun MemoryReviewWaitingForMedia() {
    Column(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.memory_review_photo_unavailable),
            fontFamily = DecoDisplayFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            color = DecoInkOnGround,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.memory_review_progress_kept),
            color = DecoInkOnGround.copy(alpha = 0.66f),
            textAlign = TextAlign.Center
        )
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
            fontFamily = DecoDisplayFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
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
            Text(stringResource(R.string.memory_review_restart), fontFamily = DecoDisplayFontFamily, color = DecoGold, fontWeight = FontWeight.Bold)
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
        Text(stringResource(R.string.memory_review_block_rules), fontFamily = DecoDisplayFontFamily, fontWeight = FontWeight.Bold, color = DecoInkOnGround)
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
