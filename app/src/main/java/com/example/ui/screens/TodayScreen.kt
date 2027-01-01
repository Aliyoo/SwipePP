package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.R
import com.example.data.MediaAccessLevel
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.TodayImpressionEntity
import com.example.sensor.rememberHapticEngine
import com.example.ui.CalendarDay
import com.example.ui.FlipYearUiState
import com.example.ui.ScanErrorKind
import com.example.ui.TodayCurator
import com.example.ui.TodayHistory
import com.example.ui.TodayLine
import com.example.ui.TodayPreferences
import com.example.ui.TodayTidy
import com.example.ui.TidyKind
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.DecoSheetHeading
import com.example.ui.components.PhotoDetailLightbox
import com.example.ui.isTidyRemovable
import com.example.ui.screens.today.EndIssuePage
import com.example.ui.screens.today.NearIssuePage
import com.example.ui.screens.today.ReunionIssuePage
import com.example.ui.screens.today.TidyIssuePage
import com.example.ui.screens.today.TodayAmbientCanvas
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGoldOnPhoto
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoThemeScrim
import com.example.ui.theme.DecoType
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalMotion
import kotlin.math.absoluteValue
import kotlinx.coroutines.launch

private val OnPhoto = Color(0xFFF8F5EE)

private enum class TodayPage { NEAR, REUNION, TIDY, END }

@Composable
fun TodayScreen(
    uiState: FlipYearUiState,
    onOpenMemory: (PhotoItemEntity) -> Unit,
    onOpenReunionPhoto: (PhotoItemEntity) -> Unit,
    onOpenMonth: (Int, Int) -> Unit,
    onOpenYearbook: () -> Unit,
    onOpenYearbookForYear: (Int) -> Unit = { onOpenYearbook() },
    onOpenGallery: (PhotoItemEntity) -> Unit = {},
    onOpenMap: (PhotoItemEntity) -> Unit = {},
    onTrash: (List<PhotoItemEntity>) -> Unit,
    onKeep: (List<PhotoItemEntity>) -> Unit,
    onRequestMediaPermission: () -> Unit,
    loadImpressions: suspend (Long) -> List<TodayImpressionEntity> = { emptyList() },
    onRecordImpressions: (TodayLine, List<Long>, Long) -> Unit = { _, _, _ -> },
    focusPhotoId: Long? = null,
    onFocusConsumed: () -> Unit = {},
    onOpenCuratedPhotos: (List<PhotoItemEntity>, PhotoItemEntity) -> Unit = { _, photo -> onOpenReunionPhoto(photo) },
    onOpenVault: (() -> Unit)? = null,
    onUndoTidy: (() -> Unit)? = null,
    onToggleFavorite: ((PhotoItemEntity, Boolean) -> Unit)? = null,
    onOpenSettings: (() -> Unit)? = null,
    onCloseToYearbook: (() -> Unit)? = null,
    onZenModeChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
    onRetryScan: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = rememberHapticEngine()
    val preferences = remember(context) { TodayPreferences(context) }
    val now = remember { System.currentTimeMillis() }
    var today by remember { mutableStateOf(CalendarDay.today()) }
    var exclusions by remember { mutableStateOf(loadMemoryReviewExclusions(context)) }
    var mutedThemes by remember { mutableStateOf(preferences.mutedThemes(now)) }
    var shuffle by rememberSaveable { mutableStateOf(0) }
    var selectedOffsetEntries by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var selectedPhotoInDayEntries by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var frozenTidyIds by rememberSaveable { mutableStateOf<List<Long>?>(null) }
    var frozenTidyKind by rememberSaveable { mutableStateOf<String?>(null) }
    var frozenKeepId by rememberSaveable { mutableStateOf<Long?>(null) }
    var frozenTidyYear by rememberSaveable { mutableStateOf(0) }
    var frozenTidyMonth by rememberSaveable { mutableStateOf(0) }
    var selectedTidyIds by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    var doneAction by rememberSaveable { mutableStateOf<String?>(null) }
    var doneCount by rememberSaveable { mutableStateOf(0) }
    var doneBytes by rememberSaveable { mutableStateOf(0L) }
    var donePhotoIds by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    var sawDonePhotosMutated by rememberSaveable { mutableStateOf(false) }
    var viewedIds by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    var favoritedInSessionIds by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    var currentNearPhotoId by rememberSaveable { mutableStateOf<Long?>(null) }
    var hasResumed by rememberSaveable { mutableStateOf(false) }
    var historyLoadKey by remember { mutableStateOf(0) }
    var history by remember { mutableStateOf<TodayHistory?>(null) }
    var focusNearYear by remember { mutableStateOf<Int?>(null) }
    var inspectPool by remember { mutableStateOf<List<PhotoItemEntity>>(emptyList()) }
    var inspectPhoto by remember { mutableStateOf<PhotoItemEntity?>(null) }
    var zenMode by rememberSaveable { mutableStateOf(false) }
    var reunionActivePhoto by remember { mutableStateOf<PhotoItemEntity?>(null) }
    var tidyActivePhoto by remember { mutableStateOf<PhotoItemEntity?>(null) }
    var monthlyReadCount by remember(today) { mutableStateOf(preferences.monthlyIssuesReadCount(today)) }

    LifecycleResumeEffect(Unit) {
        if (hasResumed) {
            val freshToday = CalendarDay.today()
            val dayChanged = freshToday != today
            today = freshToday
            exclusions = loadMemoryReviewExclusions(context)
            mutedThemes = preferences.mutedThemes(System.currentTimeMillis())
            if (dayChanged) {
                history = null
                frozenTidyIds = null
                frozenTidyKind = null
                frozenKeepId = null
                frozenTidyYear = 0
                frozenTidyMonth = 0
                selectedTidyIds = emptyList()
                doneAction = null
                doneCount = 0
                doneBytes = 0L
                donePhotoIds = emptyList()
                sawDonePhotosMutated = false
                viewedIds = emptyList()
                favoritedInSessionIds = emptyList()
                currentNearPhotoId = null
                selectedOffsetEntries = emptyList()
                selectedPhotoInDayEntries = emptyList()
            }
            historyLoadKey += 1
        }
        hasResumed = true
        onPauseOrDispose {}
    }

    LaunchedEffect(historyLoadKey, today) {
        val todayEpochDay = today.epochDay()
        val rows = loadImpressions(todayEpochDay)
        history = TodayHistory.from(rows, todayEpochDay, preferences.offerTidy(todayEpochDay))
    }

    val photos = remember(
        uiState.allAccessiblePhotos,
        uiState.allPhotos,
        uiState.inaccessibleMediaIds,
        uiState.mediaAccessLevel,
        uiState.mediaFilter
    ) { uiState.activePhotosForCurrentFilter() }
    val issue = remember(photos, today, exclusions, shuffle, mutedThemes, history) {
        history?.let {
            TodayCurator.issue(
                photos,
                today,
                System.currentTimeMillis(),
                exclusions,
                shuffle,
                mutedThemes,
                it
            )
        }
    }
    val photosById = remember(photos) { photos.associateBy { it.id } }

    // Synchronize TidyDone with external/inline Undo: once trashed or kept photos mutate in Room
    // and subsequently return to UNREVIEWED, automatically restore the tidy card.
    LaunchedEffect(doneAction, donePhotoIds, photosById) {
        val action = doneAction ?: return@LaunchedEffect
        if (donePhotoIds.isEmpty()) return@LaunchedEffect
        val mutatedNow = when (action) {
            "trash" -> donePhotoIds.any { id ->
                val current = photosById[id]
                current == null || current.photoStatus != PhotoStatus.UNREVIEWED
            }
            "keep" -> donePhotoIds.any { id ->
                photosById[id]?.photoStatus == PhotoStatus.KEPT
            }
            else -> false
        }
        if (mutatedNow) {
            sawDonePhotosMutated = true
        } else if (sawDonePhotosMutated) {
            doneAction = null
            doneCount = 0
            doneBytes = 0L
            donePhotoIds = emptyList()
            sawDonePhotosMutated = false
        }
    }

    val visibleTidy = remember(
        issue,
        photosById,
        frozenTidyIds,
        frozenTidyKind,
        frozenKeepId,
        frozenTidyYear,
        frozenTidyMonth
    ) {
        issue?.let { currentIssue ->
            frozenTidyIds?.let { ids ->
                TodayTidy(
                    kind = runCatching { TidyKind.valueOf(frozenTidyKind ?: currentIssue.tidy?.kind?.name.orEmpty()) }
                        .getOrDefault(currentIssue.tidy?.kind ?: TidyKind.BURST),
                    keep = frozenKeepId?.let(photosById::get) ?: currentIssue.tidy?.keep,
                    candidates = ids.mapNotNull(photosById::get),
                    year = frozenTidyYear.takeIf { it > 0 } ?: currentIssue.tidy?.year ?: 0,
                    month = frozenTidyMonth.takeIf { it > 0 } ?: currentIssue.tidy?.month ?: 0
                )
            } ?: currentIssue.tidy
        }
    }
    LaunchedEffect(issue?.tidy, frozenTidyIds) {
        val tidy = issue?.tidy ?: return@LaunchedEffect
        if (frozenTidyIds == null) {
            frozenTidyIds = tidy.candidates.map { it.id }
            frozenTidyKind = tidy.kind.name
            frozenKeepId = tidy.keep?.id
            frozenTidyYear = tidy.year
            frozenTidyMonth = tidy.month
            selectedTidyIds = tidy.candidates.filter { it.isTidyRemovable() }.map { it.id }
        }
    }

    val pages = remember(issue, frozenTidyIds, visibleTidy) {
        if (issue == null) {
            emptyList()
        } else {
            buildList {
                if (issue.near != null) add(TodayPage.NEAR)
                if (issue.reunion != null) add(TodayPage.REUNION)
                if (visibleTidy != null) add(TodayPage.TIDY)
                add(TodayPage.END)
            }
        }
    }
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val motion = LocalMotion.current
    val currentPage = pages.getOrNull(pagerState.currentPage) ?: TodayPage.END
    var dateIndexOpen by rememberSaveable { mutableStateOf(false) }
    var actionsSheetOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(currentPage) {
        if (currentPage != TodayPage.NEAR) {
            dateIndexOpen = false
            zenMode = false
        }
        actionsSheetOpen = false
    }
    LaunchedEffect(zenMode) {
        onZenModeChanged(zenMode)
    }
    DisposableEffect(Unit) {
        onDispose { onZenModeChanged(false) }
    }
    BackHandler(enabled = onCloseToYearbook != null && inspectPhoto == null) {
        when {
            actionsSheetOpen -> actionsSheetOpen = false
            dateIndexOpen -> dateIndexOpen = false
            zenMode -> zenMode = false
            else -> onCloseToYearbook?.invoke()
        }
    }
    val offsetMap = remember(selectedOffsetEntries) {
        selectedOffsetEntries.mapNotNull { entry ->
            val parts = entry.split(':')
            if (parts.size != 2) null else parts[0].toIntOrNull()?.let { year ->
                parts[1].toIntOrNull()?.let { year to it }
            }
        }.toMap()
    }
    val selectedPhotoInDayMap = remember(selectedPhotoInDayEntries) {
        selectedPhotoInDayEntries.mapNotNull { entry ->
            val parts = entry.split('=')
            if (parts.size != 2) null else parts[1].toLongOrNull()?.let { photoId ->
                parts[0] to photoId
            }
        }.toMap()
    }
    val selectedNearPhoto = currentNearPhotoId?.let(photosById::get)
    val overPortraitPhoto = currentPage == TodayPage.NEAR && selectedNearPhoto != null
    LightStatusBarIcons(enabled = overPortraitPhoto)

    fun markViewed(ids: Collection<Long>) {
        viewedIds = (viewedIds + ids).distinct()
    }

    val handleToggleFavorite: ((PhotoItemEntity, Boolean) -> Unit)? = onToggleFavorite?.let { delegate ->
        { photo: PhotoItemEntity, newFavorite: Boolean ->
            favoritedInSessionIds = if (newFavorite) {
                (favoritedInSessionIds + photo.id).distinct()
            } else {
                favoritedInSessionIds - photo.id
            }
            delegate(photo, newFavorite)
        }
    }

    LaunchedEffect(currentPage, selectedNearPhoto?.id, issue?.reunion, visibleTidy) {
        val currentIssue = issue ?: return@LaunchedEffect
        when (currentPage) {
            TodayPage.NEAR -> selectedNearPhoto?.id?.let {
                markViewed(listOf(it))
                onRecordImpressions(TodayLine.NEAR, listOf(it), today.epochDay())
            }
            TodayPage.REUNION -> currentIssue.reunion?.photos?.map { it.id }?.let {
                markViewed(it)
                onRecordImpressions(TodayLine.REUNION, it, today.epochDay())
            }
            TodayPage.TIDY -> visibleTidy?.let { tidy ->
                val ids = tidy.candidates.map { it.id }
                val viewedTidyIds = if (tidy.kind == TidyKind.BURST) {
                    listOfNotNull(frozenKeepId ?: tidy.keep?.id)
                } else {
                    ids.take(4)
                }
                markViewed(viewedTidyIds)
                onRecordImpressions(TodayLine.TIDY, ids, today.epochDay())
                preferences.recordTidyShown(today.epochDay())
            }
            TodayPage.END -> {
                monthlyReadCount = preferences.recordIssueRead(today)
            }
        }
    }

    fun jumpTo(page: Int) {
        if (page !in pages.indices) return
        scope.launch {
            if (motion.reduced) pagerState.scrollToPage(page)
            else pagerState.animateScrollToPage(page)
        }
    }

    fun selectOffset(year: Int, offset: Int) {
        selectedOffsetEntries = (offsetMap + (year to offset)).map { "${it.key}:${it.value}" }
    }

    fun selectPhotoInDay(year: Int, offset: Int, photoId: Long) {
        val key = "$year:$offset"
        selectedPhotoInDayEntries = (selectedPhotoInDayMap + (key to photoId)).map { "${it.key}=${it.value}" }
    }

    LaunchedEffect(focusPhotoId, issue?.near) {
        val requestedId = focusPhotoId ?: return@LaunchedEffect
        val currentIssue = issue ?: return@LaunchedEffect
        val target = currentIssue.near?.picks?.firstNotNullOfOrNull { pick ->
            pick.days.entries.firstOrNull { (_, pool) -> pool.any { it.id == requestedId } }
                ?.let { (offset, _) -> pick.year to offset }
        }
        if (target == null) {
            onFocusConsumed()
            return@LaunchedEffect
        }
        val nearPage = pages.indexOf(TodayPage.NEAR)
        if (nearPage < 0) {
            onFocusConsumed()
            return@LaunchedEffect
        }
        if (motion.reduced) pagerState.scrollToPage(nearPage)
        else pagerState.animateScrollToPage(nearPage)
        selectOffset(target.first, target.second)
        selectPhotoInDay(target.first, target.second, requestedId)
        focusNearYear = target.first
        onFocusConsumed()
    }

    val activeChapterPhoto = when (currentPage) {
        TodayPage.NEAR -> selectedNearPhoto
        TodayPage.REUNION -> reunionActivePhoto ?: issue?.reunion?.photos?.firstOrNull()
        TodayPage.TIDY -> tidyActivePhoto ?: visibleTidy?.keep ?: visibleTidy?.candidates?.firstOrNull()
        TodayPage.END -> viewedIds.lastOrNull()?.let(photosById::get) ?: uiState.yearbooks.maxByOrNull { it.year }?.coverPhoto
    }

    Box(modifier.fillMaxSize().background(DecoGround).testTag("today_screen")) {
        if (issue == null) {
            TodayEmpty(
                uiState = uiState,
                isPreparing = history == null,
                onRequestMediaPermission = onRequestMediaPermission,
                onRetryScan = onRetryScan,
                onCloseToYearbook = onCloseToYearbook
            )
        } else if (issue.isEmpty) {
            TodayEmpty(
                uiState = uiState,
                isPreparing = false,
                onRequestMediaPermission = onRequestMediaPermission,
                onRetryScan = onRetryScan,
                onCloseToYearbook = onCloseToYearbook
            )
        } else {
            TodayAmbientCanvas(
                activePhoto = activeChapterPhoto,
                modifier = Modifier.fillMaxSize()
            )
            VerticalPager(
                state = pagerState,
                flingBehavior = PagerDefaults.flingBehavior(
                    state = pagerState,
                    snapPositionalThreshold = 0.25f
                ),
                key = { pages[it].name },
                modifier = Modifier.fillMaxSize().testTag("today_pager")
            ) { pageIndex ->
                val pageMotionModifier = Modifier.graphicsLayer {
                    if (!motion.reduced) {
                        val distance = pagerState.getOffsetDistanceInPages(pageIndex).absoluteValue.coerceIn(0f, 1f)
                        val scale = lerp(1f, 0.972f, distance)
                        scaleX = scale
                        scaleY = scale
                        alpha = lerp(1f, 0.78f, distance)
                    }
                }
                val nextChapterTitle = pages.getOrNull(pageIndex + 1)?.let { nextPage ->
                    when (nextPage) {
                        TodayPage.NEAR -> stringResource(R.string.today_title_near)
                        TodayPage.REUNION -> stringResource(R.string.today_title_reunion)
                        TodayPage.TIDY -> stringResource(R.string.today_title_tidy)
                        TodayPage.END -> stringResource(R.string.today_end_title)
                    }
                }
                val goToNextPage: (() -> Unit)? = if (pageIndex + 1 in pages.indices) {
                    {
                        haptic.pageFlipSettle()
                        jumpTo(pageIndex + 1)
                    }
                } else null
                when (pages[pageIndex]) {
                    TodayPage.NEAR -> issue.near?.let { near ->
                        NearIssuePage(
                            edition = near,
                            today = today,
                            offsetMap = offsetMap,
                            selectedPhotoInDayMap = selectedPhotoInDayMap,
                            onSelectOffset = ::selectOffset,
                            onSelectPhotoInDay = ::selectPhotoInDay,
                            onOpenMemory = onOpenMemory,
                            onOpenMonth = onOpenMonth,
                            onToggleFavorite = handleToggleFavorite,
                            isVisible = currentPage == TodayPage.NEAR,
                            onPhotoVisible = { currentNearPhotoId = it.id },
                            focusYear = focusNearYear,
                            onFocusYearApplied = { year ->
                                if (focusNearYear == year) focusNearYear = null
                            },
                            onOpenCuratedPhotos = onOpenCuratedPhotos,
                            dateIndexOpen = dateIndexOpen,
                            onDismissDateIndex = { dateIndexOpen = false },
                            zenMode = zenMode,
                            onToggleZenMode = { zenMode = !zenMode },
                            nextTitle = nextChapterTitle,
                            onNext = goToNextPage,
                            modifier = pageMotionModifier.testTag("today_page_near")
                        )
                    }
                    TodayPage.REUNION -> issue.reunion?.let { reunion ->
                        ReunionIssuePage(
                            reunion = reunion,
                            onOpenPhoto = { photo -> onOpenCuratedPhotos(reunion.photos, photo) },
                            onShuffle = {
                                haptic.bookshelfDetent()
                                shuffle += 1
                            },
                            onMute = { key ->
                                preferences.mute(key, System.currentTimeMillis())
                                mutedThemes = preferences.mutedThemes(System.currentTimeMillis())
                                shuffle += 1
                            },
                            onOpenMap = onOpenMap,
                            onActivePhotoChanged = { reunionActivePhoto = it },
                            nextTitle = nextChapterTitle,
                            onNext = goToNextPage,
                            modifier = pageMotionModifier.testTag("today_page_reunion")
                        )
                    }
                    TodayPage.TIDY -> visibleTidy?.let { tidy ->
                        TidyIssuePage(
                            tidy = tidy,
                            selectedIds = selectedTidyIds.toSet(),
                            currentKeepId = frozenKeepId,
                            doneAction = doneAction,
                            doneCount = doneCount,
                            doneBytes = doneBytes,
                            onSelectIds = { selectedTidyIds = it.toList() },
                            onSelectKeep = { newKeepId ->
                                haptic.bookshelfDetent()
                                val previousKeep = frozenKeepId
                                val previousPhoto = previousKeep?.let(photosById::get)
                                frozenKeepId = newKeepId
                                frozenTidyIds = (frozenTidyIds.orEmpty() - newKeepId + listOfNotNull(previousKeep)).distinct()
                                val canTrashPrevious = previousKeep != null && previousPhoto?.isTidyRemovable() == true
                                selectedTidyIds = (
                                    selectedTidyIds - newKeepId +
                                        if (canTrashPrevious) listOf(previousKeep) else emptyList()
                                    ).distinct()
                            },
                            onTrash = { selected ->
                                val safeSelected = selected.filter { it.isTidyRemovable() }
                                if (safeSelected.isNotEmpty()) {
                                    haptic.swipeDeleteConfirm()
                                    preferences.recordTidyAction(today.epochDay())
                                    donePhotoIds = safeSelected.map { it.id }
                                    sawDonePhotosMutated = false
                                    doneCount = safeSelected.size
                                    doneBytes = safeSelected.sumOf { it.fileSizeBytes }
                                    doneAction = "trash"
                                    onTrash(safeSelected)
                                }
                            },
                            onKeep = { keepAll ->
                                haptic.swipeKeepConfirm()
                                preferences.recordTidyAction(today.epochDay())
                                donePhotoIds = keepAll.map { it.id }
                                sawDonePhotosMutated = false
                                doneCount = keepAll.size
                                doneBytes = keepAll.sumOf { it.fileSizeBytes }
                                doneAction = "keep"
                                onKeep(keepAll)
                            },
                            onInspectPhoto = { pool, photo ->
                                inspectPool = pool
                                inspectPhoto = photo
                            },
                            onUndo = onUndoTidy?.let { undo ->
                                {
                                    haptic.undoPulse()
                                    undo()
                                    if (!sawDonePhotosMutated) {
                                        doneAction = null
                                        doneCount = 0
                                        doneBytes = 0L
                                        donePhotoIds = emptyList()
                                    }
                                }
                            },
                            onOpenVault = onOpenVault,
                            onActivePhotoChanged = { tidyActivePhoto = it },
                            nextTitle = nextChapterTitle,
                            onNext = goToNextPage,
                            modifier = pageMotionModifier.testTag("today_page_tidy")
                        )
                    }
                    TodayPage.END -> {
                        val viewedPhotos = remember(viewedIds, photosById) {
                            viewedIds.mapNotNull(photosById::get)
                        }
                        EndIssuePage(
                            uiState = uiState,
                            viewedCount = viewedIds.size,
                            movedCount = doneCount.takeIf { doneAction == "trash" } ?: 0,
                            favoritedCount = favoritedInSessionIds.size,
                            savedBytes = doneBytes.takeIf { doneAction == "trash" } ?: 0L,
                            today = today,
                            viewedPhotos = viewedPhotos,
                            monthlyReadCount = monthlyReadCount.coerceAtLeast(1),
                            onOpenYearbook = onOpenYearbook,
                            onBackToCover = if (pages.size > 1) {
                                {
                                    haptic.pageFlipSettle()
                                    jumpTo(0)
                                }
                            } else null,
                            modifier = pageMotionModifier.testTag("today_page_end")
                        )
                    }
                }
            }

            val chromeInk by animateColorAsState(
                targetValue = if (overPortraitPhoto) OnPhoto else DecoInkOnGround,
                animationSpec = tween(durationMillis = if (motion.reduced) 0 else 200),
                label = "today_masthead_ink"
            )
            val chromeGold by animateColorAsState(
                targetValue = if (overPortraitPhoto) DecoGoldOnPhoto else DecoGold,
                animationSpec = tween(durationMillis = if (motion.reduced) 0 else 200),
                label = "today_masthead_gold"
            )
            val mastheadLabel = when (currentPage) {
                TodayPage.NEAR -> stringResource(R.string.today_title_near)
                TodayPage.REUNION -> stringResource(R.string.today_title_reunion)
                TodayPage.TIDY -> stringResource(R.string.today_title_tidy)
                TodayPage.END -> stringResource(R.string.today_masthead_end)
            }
            val headerContextPhoto = selectedNearPhoto.takeIf { currentPage == TodayPage.NEAR }
            val hasMoreActions = headerContextPhoto != null || onOpenSettings != null
            AnimatedVisibility(
                visible = !zenMode,
                enter = fadeIn(tween(durationMillis = if (motion.reduced) 0 else 200)),
                exit = fadeOut(tween(durationMillis = if (motion.reduced) 0 else 180)),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                TodayStoryHeader(
                    sectionLabel = mastheadLabel,
                    ink = chromeInk,
                    gold = chromeGold,
                    overPhoto = overPortraitPhoto,
                    onCloseToYearbook = onCloseToYearbook?.let { close ->
                        {
                            haptic.bookshelfDetent()
                            close()
                        }
                    },
                    onOpenDateIndex = if (currentPage == TodayPage.NEAR) {
                        {
                            haptic.bookshelfDetent()
                            dateIndexOpen = true
                        }
                    } else null,
                    onToggleZen = if (currentPage == TodayPage.NEAR && selectedNearPhoto != null) {
                        {
                            haptic.bookshelfDetent()
                            zenMode = !zenMode
                        }
                    } else null,
                    onOpenMore = if (hasMoreActions) {
                        {
                            haptic.bookshelfDetent()
                            actionsSheetOpen = true
                        }
                    } else null
                )
            }
            if (actionsSheetOpen && hasMoreActions) {
                TodayActionsSheet(
                    contextPhoto = headerContextPhoto,
                    onOpenYearbookForYear = { year ->
                        actionsSheetOpen = false
                        onOpenYearbookForYear(year)
                    },
                    onOpenGallery = { target ->
                        actionsSheetOpen = false
                        onOpenGallery(target)
                    },
                    onOpenMap = { target ->
                        actionsSheetOpen = false
                        onOpenMap(target)
                    },
                    onOpenSettings = onOpenSettings?.let { openSettings ->
                        {
                            actionsSheetOpen = false
                            openSettings()
                        }
                    },
                    onDismiss = { actionsSheetOpen = false }
                )
            }
        }
    }

    inspectPhoto?.let { activePhoto ->
        val pool = inspectPool.ifEmpty { listOf(activePhoto) }
        val startIdx = pool.indexOfFirst { it.id == activePhoto.id }.coerceAtLeast(0)
        PhotoDetailLightbox(
            photo = activePhoto,
            photos = pool,
            initialIndex = startIdx,
            livePhotoSource = photos,
            onToggleFavorite = handleToggleFavorite,
            onDismiss = {
                inspectPhoto = null
                inspectPool = emptyList()
            }
        )
    }
}

@Composable
private fun TodayStoryHeader(
    sectionLabel: String,
    ink: Color,
    gold: Color,
    overPhoto: Boolean,
    onCloseToYearbook: (() -> Unit)? = null,
    onOpenDateIndex: (() -> Unit)?,
    onToggleZen: (() -> Unit)? = null,
    onOpenMore: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val sealShape = RoundedCornerShape(3.dp)
    val sealBackdrop = if (overPhoto) DecoThemeScrim.copy(alpha = 0.36f) else DecoMat.copy(alpha = 0.84f)
    val sealBorder = gold.copy(alpha = if (overPhoto) 0.50f else 0.42f)
    val hasTwinRight = onToggleZen != null && onOpenMore != null
    val scrimModifier = if (overPhoto) {
        Modifier.background(
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to DecoThemeScrim.copy(alpha = 0.42f),
                    0.65f to DecoThemeScrim.copy(alpha = 0.14f),
                    1.0f to Color.Transparent
                )
            )
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(scrimModifier)
            .statusBarsPadding()
            .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = if (overPhoto) 10.dp else 4.dp)
            .heightIn(min = 48.dp)
            .testTag("today_story_header")
    ) {
        // Left wing: single Art Deco square seal to fold Today back into Yearbook
        if (onCloseToYearbook != null) {
            val closeCd = stringResource(R.string.cd_close_today_to_yearbook)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(48.dp)
                    .clip(sealShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = closeCd,
                        onClick = onCloseToYearbook
                    )
                    .semantics { contentDescription = closeCd }
                    .testTag("today_close_to_yearbook")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(sealShape)
                        .background(sealBackdrop)
                        .border(0.75.dp, sealBorder, sealShape)
                ) {
                    DecoIcon(
                        kind = DecoIconKind.ARROW_BACK,
                        color = ink,
                        iconSize = 16.dp
                    )
                }
            }
        }

        // Center masthead: quiet frameless running title on static pages; light gold-underlined
        // interactive selector on Near page (without redundant date text).
        val dateIndexLabel = stringResource(R.string.today_date_index_title)
        val centerSafeHorizontalPadding = if (hasTwinRight) 98.dp else 56.dp
        if (onOpenDateIndex != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = centerSafeHorizontalPadding)
                    .heightIn(min = 48.dp)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = dateIndexLabel,
                        onClick = onOpenDateIndex
                    )
                    .testTag("today_open_date_index")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .clip(sealShape)
                        .background(if (overPhoto) DecoThemeScrim.copy(alpha = 0.20f) else Color.Transparent)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            Modifier
                                .size(4.5.dp)
                                .rotate(45f)
                                .background(gold)
                        )
                        Text(
                            text = sectionLabel,
                            fontFamily = DecoDataFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 1.2.sp,
                            color = ink,
                            maxLines = 1
                        )
                        DecoIcon(
                            kind = DecoIconKind.CHEVRON_DOWN,
                            color = gold,
                            iconSize = 12.dp
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .width(44.dp)
                            .height(0.75.dp)
                            .background(gold.copy(alpha = if (overPhoto) 0.62f else 0.48f))
                    )
                }
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = centerSafeHorizontalPadding)
            ) {
                Box(
                    Modifier
                        .size(4.dp)
                        .rotate(45f)
                        .background(gold.copy(alpha = 0.78f))
                )
                Text(
                    text = sectionLabel,
                    fontFamily = DecoDataFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.4.sp,
                    color = ink.copy(alpha = 0.84f),
                    maxLines = 1
                )
            }
        }

        // Right wing: unified twin-cell Art Deco bar [⤢ | ···] on Near page,
        // or single symmetrical [···] seal on static chapters.
        if (hasTwinRight) {
            val zenCd = stringResource(R.string.today_zen_enter_cd)
            val moreCd = stringResource(R.string.today_more_cd)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                // Shared 80x32dp gold-framed twin-cell visual bar centered under two 48dp hit zones
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(width = 80.dp, height = 32.dp)
                        .clip(sealShape)
                        .background(sealBackdrop)
                        .border(0.75.dp, sealBorder, sealShape)
                ) {
                    Box(
                        modifier = Modifier
                            .width(0.75.dp)
                            .height(16.dp)
                            .background(gold.copy(alpha = if (overPhoto) 0.44f else 0.36f))
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clickable(role = Role.Button, onClick = onToggleZen!!)
                            .semantics { contentDescription = zenCd }
                            .testTag("today_zen_toggle")
                            .padding(start = 8.dp)
                    ) {
                        DecoIcon(
                            kind = DecoIconKind.EXPAND,
                            color = ink,
                            iconSize = 15.dp
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clickable(role = Role.Button, onClick = onOpenMore!!)
                            .semantics { contentDescription = moreCd }
                            .testTag("today_story_more")
                            .padding(end = 8.dp)
                    ) {
                        DecoIcon(
                            kind = DecoIconKind.MORE_HORIZ,
                            color = ink,
                            iconSize = 16.dp
                        )
                    }
                }
            }
        } else if (onToggleZen != null) {
            val zenCd = stringResource(R.string.today_zen_enter_cd)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(48.dp)
                    .clickable(role = Role.Button, onClick = onToggleZen)
                    .semantics { contentDescription = zenCd }
                    .testTag("today_zen_toggle")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(sealShape)
                        .background(sealBackdrop)
                        .border(0.75.dp, sealBorder, sealShape)
                ) {
                    DecoIcon(
                        kind = DecoIconKind.EXPAND,
                        color = ink,
                        iconSize = 15.dp
                    )
                }
            }
        } else if (onOpenMore != null) {
            val moreCd = stringResource(R.string.today_more_cd)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(48.dp)
                    .clickable(role = Role.Button, onClick = onOpenMore)
                    .semantics { contentDescription = moreCd }
                    .testTag("today_story_more")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(sealShape)
                        .background(sealBackdrop)
                        .border(0.75.dp, sealBorder, sealShape)
                ) {
                    DecoIcon(
                        kind = DecoIconKind.MORE_HORIZ,
                        color = ink,
                        iconSize = 16.dp
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TodayActionsSheet(
    contextPhoto: PhotoItemEntity?,
    onOpenYearbookForYear: (Int) -> Unit,
    onOpenGallery: (PhotoItemEntity) -> Unit,
    onOpenMap: (PhotoItemEntity) -> Unit,
    onOpenSettings: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = DecoGround,
        contentColor = DecoInkOnGround,
        modifier = Modifier.testTag("today_actions_sheet")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            DecoSheetHeading(
                title = stringResource(R.string.today_actions_sheet_title),
                ink = DecoInkOnGround,
                onDismiss = onDismiss
            )
            if (contextPhoto != null) {
                TodayActionSheetRow(
                    icon = DecoIconKind.ALBUM,
                    label = stringResource(R.string.today_open_yearbook_year, contextPhoto.year),
                    onClick = { onOpenYearbookForYear(contextPhoto.year) },
                    modifier = Modifier.testTag("today_story_yearbook")
                )
                TodayActionSheetRow(
                    icon = DecoIconKind.GALLERY,
                    label = stringResource(R.string.today_open_same_day_gallery),
                    onClick = { onOpenGallery(contextPhoto) },
                    modifier = Modifier.testTag("today_action_gallery")
                )
                if ((contextPhoto.latitude != null && contextPhoto.longitude != null) ||
                    !contextPhoto.locationName.isNullOrBlank()
                ) {
                    TodayActionSheetRow(
                        icon = DecoIconKind.LOCATION,
                        label = stringResource(R.string.today_open_photo_footprint),
                        onClick = { onOpenMap(contextPhoto) },
                        modifier = Modifier.testTag("today_action_map")
                    )
                }
            }
            if (onOpenSettings != null) {
                TodayActionSheetRow(
                    icon = DecoIconKind.SETTINGS,
                    label = stringResource(R.string.settings_sheet_title),
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("today_action_settings")
                )
            }
        }
    }
}

@Composable
private fun TodayActionSheetRow(
    icon: DecoIconKind,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rowShape = RoundedCornerShape(3.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(rowShape)
            .background(DecoMat)
            .border(0.75.dp, DecoGold.copy(alpha = 0.28f), rowShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        DecoIcon(
            kind = icon,
            color = DecoGold,
            iconSize = 18.dp
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = DecoType.Action,
            color = DecoInkOnGround,
            modifier = Modifier.weight(1f)
        )
        DecoIcon(
            kind = DecoIconKind.CHEVRON_RIGHT,
            color = DecoGold.copy(alpha = 0.78f),
            iconSize = 14.dp
        )
    }
}

@Composable
private fun TodayEmpty(
    uiState: FlipYearUiState,
    isPreparing: Boolean,
    onRequestMediaPermission: () -> Unit,
    onRetryScan: () -> Unit,
    onCloseToYearbook: (() -> Unit)? = null
) {
    val isLoading = isPreparing || uiState.isLoading
    val scanError = uiState.scanError
    val isPartialPermissionError = scanError?.kind == ScanErrorKind.PERMISSION_PARTIAL
    val hasRetryableError = scanError != null && !isPartialPermissionError
    val title = when {
        uiState.isScanningDevice -> R.string.today_scanning_title
        isLoading -> R.string.today_loading_title
        uiState.mediaAccessLevel == MediaAccessLevel.NONE -> R.string.today_empty_access_title
        hasRetryableError -> R.string.today_scan_failed_title
        uiState.mediaAccessLevel == MediaAccessLevel.PARTIAL -> R.string.today_empty_partial_title
        else -> R.string.today_empty_title
    }
    val detail = when {
        uiState.isScanningDevice -> R.string.today_scanning_detail
        isLoading -> R.string.today_loading_detail
        uiState.mediaAccessLevel == MediaAccessLevel.NONE -> R.string.today_empty_access_detail
        scanError != null && !isPartialPermissionError -> todayScanErrorMessage(scanError.kind)
        uiState.mediaAccessLevel == MediaAccessLevel.PARTIAL -> {
            if (isPartialPermissionError) R.string.scan_error_permission_partial
            else R.string.today_empty_partial_detail
        }
        else -> R.string.today_empty_detail
    }
    Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        if (onCloseToYearbook != null) {
            val closeCd = stringResource(R.string.cd_close_today_to_yearbook)
            val capsuleShape = RoundedCornerShape(3.dp)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 8.dp, top = 4.dp)
                    .size(48.dp)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = closeCd,
                        onClick = onCloseToYearbook
                    )
                    .semantics { contentDescription = closeCd }
                    .testTag("today_close_to_yearbook")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(capsuleShape)
                        .background(DecoMat.copy(alpha = 0.90f))
                        .border(0.75.dp, DecoGold.copy(alpha = 0.42f), capsuleShape)
                ) {
                    DecoIcon(
                        kind = DecoIconKind.ARROW_BACK,
                        color = DecoInkOnGround,
                        iconSize = 16.dp
                    )
                }
            }
        }
        Column(
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp).testTag("today_empty")
        ) {
            if (isLoading || uiState.isScanningDevice) {
                CircularProgressIndicator(
                    modifier = Modifier.padding(bottom = 16.dp).size(24.dp),
                    color = DecoGold,
                    strokeWidth = 2.dp
                )
            }
            Text(
                stringResource(title),
                fontFamily = DecoDisplayFontFamily,
                fontSize = 32.sp,
                lineHeight = 42.sp,
                color = DecoInkOnGround
            )
            Text(
                stringResource(detail),
                style = DecoType.Reading,
                color = DecoInkOnGround.copy(alpha = 0.76f),
                modifier = Modifier.padding(top = 10.dp)
            )
            when {
                uiState.mediaAccessLevel == MediaAccessLevel.NONE -> {
                    TextButton(
                        onClick = onRequestMediaPermission,
                        modifier = Modifier.padding(top = 12.dp).heightIn(min = 48.dp).testTag("today_grant_media")
                    ) {
                        Text(stringResource(R.string.action_grant_media), style = DecoType.Action, color = DecoInkOnGround)
                    }
                }
                uiState.mediaAccessLevel == MediaAccessLevel.PARTIAL -> {
                    TextButton(
                        onClick = onRequestMediaPermission,
                        modifier = Modifier.padding(top = 12.dp).heightIn(min = 48.dp).testTag("today_expand_media_access")
                    ) {
                        Text(stringResource(R.string.gallery_partial_access_expand), style = DecoType.Action, color = DecoInkOnGround)
                    }
                }
                hasRetryableError -> {
                    TextButton(
                        onClick = onRetryScan,
                        modifier = Modifier.padding(top = 12.dp).heightIn(min = 48.dp).testTag("today_retry_scan")
                    ) {
                        Text(stringResource(R.string.action_retry_scan), style = DecoType.Action, color = DecoInkOnGround)
                    }
                }
            }
        }
    }
}

private fun todayScanErrorMessage(kind: ScanErrorKind): Int = when (kind) {
    ScanErrorKind.PERMISSION_NONE -> R.string.scan_error_permission_none
    ScanErrorKind.PERMISSION_PARTIAL -> R.string.scan_error_permission_partial
    ScanErrorKind.IMAGE_QUERY_FAILED -> R.string.scan_error_images
    ScanErrorKind.VIDEO_QUERY_FAILED -> R.string.scan_error_videos
    ScanErrorKind.QUERY_FAILED -> R.string.scan_error_query_failed
    ScanErrorKind.IO_FAILED -> R.string.scan_error_io_failed
    ScanErrorKind.COMPRESSION_RECOVERY_FAILED -> R.string.scan_error_compression_recovery
    ScanErrorKind.TRASH_RECONCILIATION_FAILED -> R.string.scan_error_trash_reconciliation
    ScanErrorKind.UNKNOWN -> R.string.scan_error_unknown
}

@Composable
private fun LightStatusBarIcons(enabled: Boolean) {
    val view = LocalView.current
    val isDark = LocalIsDarkTheme.current
    DisposableEffect(view, enabled, isDark) {
        val controller = (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = !enabled && !isDark
        onDispose { controller?.isAppearanceLightStatusBars = !isDark }
    }
}

/** [numerals] indexes 0..10 with the counting form of two at the end. */
internal fun chineseYearCount(value: Int, numerals: String): String = when {
    value == 2 -> numerals[11].toString()
    value in 0..10 -> numerals[value].toString()
    value in 11..19 -> "${numerals[10]}${numerals[value - 10]}"
    value in 20..99 -> "${numerals[value / 10]}${numerals[10]}" +
        if (value % 10 == 0) "" else numerals[value % 10].toString()
    else -> value.toString()
}
