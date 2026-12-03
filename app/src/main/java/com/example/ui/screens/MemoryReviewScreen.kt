package com.example.ui.screens

import androidx.compose.ui.res.stringResource
import com.example.R
import android.content.Context
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.sensor.rememberHapticEngine
import com.example.ui.DateRangeFilter
import com.example.ui.FlipYearUiState
import com.example.ui.MemoryReviewExclusions
import com.example.ui.MemoryReviewMode
import com.example.ui.components.DecoPaperGround
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.PhotoDetailLightbox
import com.example.ui.components.TimelineDateRangePickerDialog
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
import kotlinx.coroutines.delay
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
    var playbackPhoto by remember { mutableStateOf<PhotoItemEntity?>(null) }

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
                        MemoryReviewCard(
                            photo = displayedPhoto,
                            previousPhoto = previous?.let { byId[session.ids[it]] },
                            nextPhoto = next?.let { byId[session.ids[it]] },
                            canAct = !actionInProgress && pendingUndoPhotoId == null,
                            onPrevious = previous?.let { index -> { goTo(session, index) } },
                            onNext = next?.let { index -> { goTo(session, index) } },
                            onFinish = { goTo(session, session.ids.size) },
                            onPlayback = if (displayedPhoto.isVideo || displayedPhoto.isLivePhoto) {
                                { playbackPhoto = displayedPhoto }
                            } else null,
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

    playbackPhoto?.let { requested ->
        PhotoDetailLightbox(
            photo = byId[requested.id] ?: requested,
            photos = listOf(byId[requested.id] ?: requested),
            onDismiss = { playbackPhoto = null }
        )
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
    onPlayback: (() -> Unit)? = null,
    onAction: (MemoryAction) -> Unit
) {
    var visualDragY by remember(photo.id) { mutableFloatStateOf(0f) }
    var visualDragX by remember(photo.id) { mutableFloatStateOf(0f) }
    val action by rememberUpdatedState(onAction)
    val previous by rememberUpdatedState(onPrevious)
    val next by rememberUpdatedState(onNext)
    val threshold = with(LocalDensity.current) { 66.dp.toPx() }
    val previewThreshold = with(LocalDensity.current) { 20.dp.toPx() }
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
        Box(Modifier.fillMaxWidth().weight(1f)) {
            previousPhoto?.let {
                MemoryReviewNeighborArtwork(it, Modifier.align(Alignment.CenterStart))
            }
            nextPhoto?.let {
                MemoryReviewNeighborArtwork(it, Modifier.align(Alignment.CenterEnd))
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(DecoGroundDeep)
                    .border(1.5.dp, DecoGold.copy(alpha = 0.72f), RoundedCornerShape(3.dp))
                    .graphicsLayer {
                        translationY = visualDragY * 0.24f
                        translationX = visualDragX * 0.28f
                    }
                    .pointerInput(photo.id, canAct, threshold) {
                        if (!canAct) return@pointerInput
                        var dragX = 0f
                        var dragY = 0f
                        fun resetDrag() {
                            dragX = 0f
                            dragY = 0f
                            visualDragY = 0f
                            visualDragX = 0f
                        }
                        detectDragGestures(
                            onDragStart = { resetDrag() },
                            onDragCancel = { resetDrag() },
                            onDrag = { change, amount ->
                                change.consume()
                                dragX += amount.x
                                dragY += amount.y
                                val vertical = abs(dragY) > abs(dragX) * 1.15f
                                visualDragY = if (vertical) dragY else 0f
                                visualDragX = if (vertical) 0f else dragX
                            },
                            onDragEnd = {
                                val x = dragX
                                val y = dragY
                                resetDrag()
                                when {
                                    abs(x) > abs(y) * 1.15f && x < -threshold -> next?.invoke()
                                    abs(x) > abs(y) * 1.15f && x > threshold -> previous?.invoke()
                                    abs(y) > abs(x) * 1.15f && y < -threshold -> action(MemoryAction.TRASH)
                                    abs(y) > abs(x) * 1.15f && y > threshold -> action(MemoryAction.KEEP)
                                    else -> Unit
                                }
                            }
                        )
                    }
                    .testTag("memory_review_photo_card")
            ) {
                PhotoArtwork(
                    photo = photo,
                    contentDescription = photo.caption,
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                if (visualDragY < -previewThreshold) {
                    Box(
                        modifier = Modifier.fillMaxSize().background(DecoVerm.copy(alpha = 0.20f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(stringResource(R.string.action_trash), fontFamily = DecoDisplayFontFamily, fontWeight = FontWeight.Bold, color = DecoPaperCream)
                    }
                } else if (visualDragY > previewThreshold) {
                    Box(
                        modifier = Modifier.fillMaxSize().background(DecoGold.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(stringResource(R.string.action_keep), fontFamily = DecoDisplayFontFamily, fontWeight = FontWeight.Bold, color = DecoPaperCream)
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
        if (onPlayback != null) {
            Surface(
                onClick = onPlayback,
                shape = RoundedCornerShape(3.dp),
                color = DecoGold.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.68f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("memory_review_playback_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = if (photo.isVideo) stringResource(R.string.cd_play_video) else stringResource(R.string.memory_review_play_motion_photo),
                        fontFamily = DecoDisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = DecoInkOnGround
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                enabled = canAct && previousPhoto != null,
                onClick = { onPrevious?.invoke() },
                modifier = Modifier.heightIn(min = 48.dp).testTag("memory_review_previous_button")
            ) {
                Text(stringResource(R.string.memory_review_previous), fontFamily = DecoDisplayFontFamily)
            }
            TextButton(
                enabled = canAct,
                onClick = { if (onNext != null) onNext() else onFinish() },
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
            MemoryActionButton(stringResource(R.string.action_keep), DecoGold, "memory_review_keep_button", Modifier.weight(1f).fillMaxHeight(), canAct) {
                onAction(MemoryAction.KEEP)
            }
            MemoryActionButton(stringResource(R.string.action_favorite), DecoGold, "memory_review_treasure_button", Modifier.weight(1f).fillMaxHeight(), canAct) {
                onAction(MemoryAction.TREASURE)
            }
            MemoryActionButton(stringResource(R.string.action_trash), DecoVerm, "memory_review_trash_button", Modifier.weight(1.4f).fillMaxHeight(), canAct) {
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
private fun MemoryReviewNeighborArtwork(photo: PhotoItemEntity, modifier: Modifier) {
    PhotoArtwork(
        photo = photo,
        contentDescription = null,
        showVideoBadge = false,
        showFormatBadge = false,
        downsampleTier = ImageDownsampleTier.GRID_THUMB,
        targetSizePx = 128,
        modifier = modifier
            .size(width = 28.dp, height = 86.dp)
            .graphicsLayer { alpha = 0.64f }
            .clip(RoundedCornerShape(3.dp))
            .border(1.dp, DecoGold.copy(alpha = 0.65f), RoundedCornerShape(3.dp))
    )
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
