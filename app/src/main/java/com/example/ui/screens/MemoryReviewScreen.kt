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
import com.example.data.PhotoItemEntity
import com.example.ui.DateRangeFilter
import com.example.ui.FlipYearUiState
import com.example.ui.MemoryReviewExclusions
import com.example.ui.MemoryReviewMode
import com.example.ui.components.DecoPaperGround
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.PhotoDetailLightbox
import com.example.ui.components.TimelineDateRangePickerDialog
import com.example.ui.isMemoryReviewBlocked
import com.example.ui.selectMemoryReviewCandidates
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoVerm
import java.util.UUID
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
private const val KEY_ROUND_ID = "round_id"
private const val KEY_BLOCK_START = "block_start"
private const val KEY_BLOCK_END = "block_end"
private const val KEY_EXCLUDE_VIDEOS = "exclude_videos"
private const val KEY_EXCLUDE_SCREENSHOTS = "exclude_screenshots"
private const val KEY_EXCLUDE_DOCUMENTS = "exclude_documents"

private enum class MemoryAction { KEEP, TREASURE, TRASH }

private data class StoredMemorySession(
    val mode: MemoryReviewMode,
    val ids: List<Long>,
    val index: Int,
    val kept: Int,
    val treasured: Int,
    val trashed: Int,
    val currentPhotoId: Long?,
    val actions: List<MemoryAction>,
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
    return StoredMemorySession(
        mode = mode,
        ids = ids,
        index = prefs.getInt(KEY_INDEX, 0).coerceIn(0, ids.size),
        kept = prefs.getInt(KEY_KEPT, 0),
        treasured = prefs.getInt(KEY_TREASURED, 0),
        trashed = prefs.getInt(KEY_TRASHED, 0),
        currentPhotoId = prefs.getLong(KEY_CURRENT_ID, -1L).takeIf { it > 0L },
        actions = prefs.getString(KEY_ACTIONS, null)
            ?.split(',')
            ?.mapNotNull { name -> MemoryAction.entries.firstOrNull { it.name == name } }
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
        .putString(KEY_ACTIONS, session.actions.joinToString(",") { it.name })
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
    onKeepPhoto: (PhotoItemEntity, Boolean, String, (Boolean) -> Unit) -> Unit,
    onTrashPhoto: (PhotoItemEntity, String, (Boolean) -> Unit) -> Unit,
    onUndoLastAction: (String) -> Boolean,
    canUndoLastAction: Boolean,
    onOpenVault: () -> Unit,
    onBack: () -> Unit,
    canActOnMedia: (List<PhotoItemEntity>) -> Boolean = { true },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    var storedSession by remember { mutableStateOf(loadStoredSession(prefs)) }
    var exclusions by remember { mutableStateOf(loadExclusions(prefs)) }
    val byId = remember(uiState.allAccessiblePhotos) { uiState.allAccessiblePhotos.associateBy { it.id } }
    var showSettings by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showEmptyStartNotice by remember { mutableStateOf(false) }
    var actionInProgress by remember { mutableStateOf(false) }
    var playbackPhoto by remember { mutableStateOf<PhotoItemEntity?>(null) }

    fun persist(session: StoredMemorySession?) {
        storedSession = session
        if (session == null) clearSession(prefs) else storeSession(prefs, session)
    }

    fun startSession(mode: MemoryReviewMode) {
        val selected = selectMemoryReviewCandidates(
            photos = uiState.allAccessiblePhotos,
            mode = mode,
            exclusions = exclusions,
            targetCount = 24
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
        storeExclusions(prefs, next)
        val active = storedSession
        if (active != null) {
            val remaining = active.ids.drop(active.index).filterNot { id -> byId[id]?.isMemoryReviewBlocked(next) == true }
            persist(active.copy(ids = active.ids.take(active.index) + remaining, currentPhotoId = remaining.firstOrNull()))
        }
    }

    val session = storedSession
    LaunchedEffect(session?.ids, session?.index, byId, uiState.inaccessibleMediaIds) {
        val active = session ?: return@LaunchedEffect
        if (active.index >= active.ids.size) return@LaunchedEffect
        val currentId = active.ids[active.index]
        if (byId[currentId] != null || currentId in uiState.inaccessibleMediaIds) return@LaunchedEffect
        val nextIndex = (active.index until active.ids.size).firstOrNull { index ->
            val id = active.ids[index]
            byId[id] != null || id in uiState.inaccessibleMediaIds
        }
        persist(
            if (nextIndex == null) {
                active.copy(index = active.ids.size, currentPhotoId = null)
            } else {
                active.copy(index = nextIndex, currentPhotoId = active.ids.getOrNull(nextIndex))
            }
        )
    }
    val finished = session != null && session.index >= session.ids.size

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
                    text = when (session?.mode) {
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
                            val action = current.actions.lastOrNull() ?: return@TextButton
                            if (current.index > 0 && onUndoLastAction(current.roundId)) {
                                val previousIndex = current.index - 1
                                val previousId = current.ids.getOrNull(previousIndex)
                                persist(
                                    current.copy(
                                        index = previousIndex,
                                        kept = current.kept - if (action == MemoryAction.KEEP) 1 else 0,
                                        treasured = current.treasured - if (action == MemoryAction.TREASURE) 1 else 0,
                                        trashed = current.trashed - if (action == MemoryAction.TRASH) 1 else 0,
                                        currentPhotoId = previousId,
                                        actions = current.actions.dropLast(1)
                                    )
                                )
                            }
                        },
                        enabled = (storedSession?.index ?: 0) > 0 && storedSession?.actions?.isNotEmpty() == true && canUndoLastAction,
                        modifier = Modifier.testTag("memory_review_undo_button")
                    ) {
                        Text(stringResource(R.string.action_undo), fontFamily = DecoDisplayFontFamily, color = if ((storedSession?.index ?: 0) > 0 && storedSession?.actions?.isNotEmpty() == true && canUndoLastAction) DecoGold else DecoInkOnGround.copy(alpha = 0.36f), fontWeight = FontWeight.Bold)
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


            when {
                session == null -> MemoryReviewModeSelection(
                    hasPhotos = uiState.allAccessiblePhotos.isNotEmpty(),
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
                        if (session.ids.getOrNull(session.index) in uiState.inaccessibleMediaIds) {
                            MemoryReviewWaitingForMedia()
                        } else {
                            MemoryReviewEmptySession(onRestart = { persist(null) })
                        }
                    } else {
                        val displayedPhoto = current
                        MemoryReviewCard(
                            photo = displayedPhoto,
                            onPlayback = if (displayedPhoto.isVideo || displayedPhoto.isLivePhoto) {
                                { playbackPhoto = displayedPhoto }
                            } else null,
                            onAction = { action ->
                                if (!actionInProgress && canActOnMedia(listOf(displayedPhoto))) {
                                    actionInProgress = true
                                    fun completeAction(success: Boolean) {
                                        actionInProgress = false
                                        if (!success) return
                                        val nextIndex = session.index + 1
                                        persist(
                                            session.copy(
                                                index = nextIndex,
                                                kept = session.kept + if (action == MemoryAction.KEEP) 1 else 0,
                                                treasured = session.treasured + if (action == MemoryAction.TREASURE) 1 else 0,
                                                trashed = session.trashed + if (action == MemoryAction.TRASH) 1 else 0,
                                                currentPhotoId = session.ids.getOrNull(nextIndex),
                                                actions = session.actions + action
                                            )
                                        )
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
            subtitle = stringResource(R.string.memory_review_random_subtitle),
            enabled = hasPhotos,
            testTag = "memory_review_random_button",
            onClick = { onStart(MemoryReviewMode.RANDOM) }
        )
        Spacer(modifier = Modifier.height(12.dp))
        MemoryReviewModeButton(
            title = stringResource(R.string.memory_review_on_this_day_title),
            subtitle = stringResource(R.string.memory_review_on_this_day_subtitle),
            enabled = hasPhotos,
            testTag = "memory_review_on_this_day_button",
            onClick = { onStart(MemoryReviewMode.ON_THIS_DAY) }
        )
        if (!hasPhotos) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.memory_review_empty),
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
    onPlayback: (() -> Unit)? = null,
    onAction: (MemoryAction) -> Unit
) {
    var visualDragY by remember(photo.id) { mutableFloatStateOf(0f) }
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(3.dp))
                .background(DecoGroundDeep)
                .border(1.5.dp, DecoGold.copy(alpha = 0.72f), RoundedCornerShape(3.dp))
                .graphicsLayer { translationY = visualDragY * 0.24f }
                .pointerInput(photo.id) {
                    var dragX = 0f
                    var dragY = 0f
                    detectDragGestures(
                        onDrag = { change, amount ->
                            change.consume()
                            dragX += amount.x
                            dragY += amount.y
                            visualDragY = dragY
                        },
                        onDragEnd = {
                            val x = dragX
                            val y = dragY
                            dragX = 0f
                            dragY = 0f
                            visualDragY = 0f
                            if (abs(y) > abs(x) && y < -140f) {
                                onAction(MemoryAction.TRASH)
                            } else if (abs(y) > abs(x) && y > 140f) {
                                onAction(MemoryAction.KEEP)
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
            if (visualDragY < -28f) {
                Box(
                    modifier = Modifier.fillMaxSize().background(DecoVerm.copy(alpha = 0.20f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(stringResource(R.string.action_trash), fontFamily = DecoDisplayFontFamily, fontWeight = FontWeight.Bold, color = DecoPaperCream)
                }
            } else if (visualDragY > 28f) {
                Box(
                    modifier = Modifier.fillMaxSize().background(DecoGold.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(stringResource(R.string.action_keep), fontFamily = DecoDisplayFontFamily, fontWeight = FontWeight.Bold, color = DecoPaperCream)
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
            modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp).height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MemoryActionButton(stringResource(R.string.action_trash), DecoVerm, "memory_review_trash_button", Modifier.weight(1.4f).fillMaxHeight()) {
                onAction(MemoryAction.TRASH)
            }
            MemoryActionButton(stringResource(R.string.action_keep), DecoGold, "memory_review_keep_button", Modifier.weight(1f).fillMaxHeight()) {
                onAction(MemoryAction.KEEP)
            }
            MemoryActionButton(stringResource(R.string.action_add_treasure), DecoGold, "memory_review_treasure_button", Modifier.weight(1f).fillMaxHeight()) {
                onAction(MemoryAction.TREASURE)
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
private fun MemoryActionButton(
    label: String,
    color: androidx.compose.ui.graphics.Color,
    testTag: String,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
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
