package com.example.ui.screens

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import com.example.ui.LocalFloatingDockInset
import com.example.ui.ScanErrorKind
import com.example.ui.TodayCurator
import com.example.ui.TodayHistory
import com.example.ui.TodayLine
import com.example.ui.TodayPreferences
import com.example.ui.TodayTidy
import com.example.ui.TidyKind
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.PhotoDetailLightbox
import com.example.ui.isTidyRemovable
import com.example.ui.screens.today.EndIssuePage
import com.example.ui.screens.today.NearIssuePage
import com.example.ui.screens.today.ReunionIssuePage
import com.example.ui.screens.today.TidyIssuePage
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGoldOnPhoto
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoPaperCream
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
            TodayPage.END -> Unit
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

    Box(modifier.fillMaxSize().background(DecoGround).testTag("today_screen")) {
        if (issue == null) {
            TodayEmpty(
                uiState = uiState,
                isPreparing = history == null,
                onRequestMediaPermission = onRequestMediaPermission,
                onRetryScan = onRetryScan
            )
        } else if (issue.isEmpty) {
            TodayEmpty(
                uiState = uiState,
                isPreparing = false,
                onRequestMediaPermission = onRequestMediaPermission,
                onRetryScan = onRetryScan
            )
        } else {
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
                            nextTitle = pages.getOrNull(pageIndex + 1)?.let(::titleResource)
                                ?: R.string.today_end_title,
                            onNext = {
                                haptic.pageFlipSettle()
                                jumpTo((pageIndex + 1).coerceAtMost(pages.lastIndex))
                            },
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
                            nextTitle = pages.getOrNull(pageIndex + 1)?.let(::titleResource)
                                ?: R.string.today_end_title,
                            onNext = {
                                haptic.pageFlipSettle()
                                jumpTo((pageIndex + 1).coerceAtMost(pages.lastIndex))
                            },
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
                            nextTitle = pages.getOrNull(pageIndex + 1)?.let(::titleResource)
                                ?: R.string.today_end_title,
                            onNext = {
                                haptic.pageFlipSettle()
                                jumpTo((pageIndex + 1).coerceAtMost(pages.lastIndex))
                            },
                            modifier = pageMotionModifier.testTag("today_page_tidy")
                        )
                    }
                    TodayPage.END -> {
                        EndIssuePage(
                            uiState = uiState,
                            viewedCount = viewedIds.size,
                            movedCount = doneCount.takeIf { doneAction == "trash" } ?: 0,
                            favoritedCount = favoritedInSessionIds.size,
                            savedBytes = doneBytes.takeIf { doneAction == "trash" } ?: 0L,
                            today = today,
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

            val pageIndex = pages.indexOf(currentPage).coerceAtLeast(0)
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
                TodayPage.NEAR -> stringResource(
                    R.string.today_masthead_issue,
                    stringResource(R.string.today_title_near),
                    today.month,
                    today.day
                )
                TodayPage.REUNION -> stringResource(R.string.today_title_reunion)
                TodayPage.TIDY -> stringResource(R.string.today_title_tidy)
                TodayPage.END -> stringResource(R.string.today_masthead_end)
            }
            TodayStoryHeader(
                sectionLabel = mastheadLabel,
                currentPage = if (pages.isEmpty()) 0 else pageIndex + 1,
                pageCount = pages.size,
                ink = chromeInk,
                gold = chromeGold,
                contextPhoto = selectedNearPhoto.takeIf { currentPage == TodayPage.NEAR },
                onOpenYearbookForYear = onOpenYearbookForYear,
                onOpenGallery = onOpenGallery,
                onOpenMap = onOpenMap,
                onOpenSettings = onOpenSettings,
                modifier = Modifier.align(Alignment.TopCenter)
            )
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
    currentPage: Int,
    pageCount: Int,
    ink: Color,
    gold: Color,
    contextPhoto: PhotoItemEntity?,
    onOpenYearbookForYear: (Int) -> Unit,
    onOpenGallery: (PhotoItemEntity) -> Unit,
    onOpenMap: (PhotoItemEntity) -> Unit,
    onOpenSettings: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 20.dp, end = 12.dp, top = 6.dp, bottom = 4.dp)
            .testTag("today_story_header")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "SwipePP",
                    fontFamily = DecoDisplayFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ink
                )
                Text("·", color = gold, fontSize = 16.sp)
                Text(stringResource(R.string.nav_today), style = DecoType.Action, color = ink)
            }
            Text(
                text = sectionLabel,
                fontFamily = DecoDataFontFamily,
                fontSize = 10.sp,
                letterSpacing = 0.35.sp,
                color = ink.copy(alpha = 0.76f),
                maxLines = 1
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (contextPhoto != null) {
                TextButton(
                    onClick = { onOpenYearbookForYear(contextPhoto.year) },
                    modifier = Modifier.testTag("today_story_yearbook")
                ) {
                    Text(stringResource(R.string.today_open_current_yearbook), style = DecoType.Action, color = ink)
                }
            }
            Text(
                text = if (pageCount > 0) stringResource(R.string.today_story_position, currentPage, pageCount) else "— / —",
                fontFamily = DecoDataFontFamily,
                fontSize = 11.sp,
                color = ink.copy(alpha = 0.88f),
                modifier = Modifier.padding(horizontal = 4.dp).testTag("today_story_position")
            )
            if (contextPhoto != null || onOpenSettings != null) {
                Box {
                    TextButton(onClick = { menuExpanded = true }, modifier = Modifier.testTag("today_story_more")) {
                        Text("更多", style = DecoType.Action, color = ink)
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        if (contextPhoto != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.today_open_same_day_gallery)) },
                                onClick = { menuExpanded = false; onOpenGallery(contextPhoto) }
                            )
                            if (contextPhoto.latitude != null && contextPhoto.longitude != null ||
                                !contextPhoto.locationName.isNullOrBlank()
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.today_open_photo_footprint)) },
                                    onClick = { menuExpanded = false; onOpenMap(contextPhoto) }
                                )
                            }
                        }
                        if (onOpenSettings != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.settings_sheet_title)) },
                            onClick = { menuExpanded = false; onOpenSettings() }
                        )
                        }
                    }
                }
            }
        }
    }
}

private fun titleResource(page: TodayPage): Int = when (page) {
    TodayPage.NEAR -> R.string.today_title_near
    TodayPage.REUNION -> R.string.today_title_reunion
    TodayPage.TIDY -> R.string.today_title_tidy
    TodayPage.END -> R.string.today_end_title
}

@Composable
private fun MastheadBadge(
    label: String,
    ink: Color,
    gold: Color,
    overPhoto: Boolean,
    modifier: Modifier = Modifier
) {
    val badgeShape = RoundedCornerShape(3.dp)
    val backdrop = if (overPhoto) DecoThemeScrim.copy(alpha = 0.48f) else DecoGround.copy(alpha = 0.80f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        modifier = modifier
            .clip(badgeShape)
            .background(backdrop)
            .border(0.75.dp, gold.copy(alpha = if (overPhoto) 0.42f else 0.34f), badgeShape)
            .padding(horizontal = 9.dp, vertical = 5.dp)
            .testTag("today_masthead_label")
    ) {
        Box(
            Modifier
                .size(5.dp)
                .rotate(45f)
                .background(gold)
        )
        Text(
            text = label,
            fontFamily = DecoDataFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.9.sp,
            color = ink
        )
    }
}

@Composable
internal fun IssueLip(nextTitle: Int, onClick: () -> Unit) {
    val dockInset = LocalFloatingDockInset.current
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(4.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = DecoPaperCream,
            contentColor = DecoGround
        ),
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp + dockInset)
            .heightIn(min = 56.dp)
            .testTag("today_issue_lip")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.today_continue_action, stringResource(nextTitle)),
                style = DecoType.Action,
                color = DecoGround,
                maxLines = 1
            )
            DecoIcon(kind = DecoIconKind.ARROW_UP, color = DecoGround, iconSize = 18.dp)
        }
    }
}

@Composable
private fun PositionMarks(
    selected: Int,
    count: Int,
    ink: Color,
    gold: Color,
    overPhoto: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val description = stringResource(R.string.today_page_position_cd, selected + 1, count)
    val badgeShape = RoundedCornerShape(3.dp)
    val backdrop = if (overPhoto) DecoThemeScrim.copy(alpha = 0.48f) else DecoGround.copy(alpha = 0.80f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = 48.dp, height = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .testTag("today_marks")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(badgeShape)
                .background(backdrop)
                .border(0.75.dp, gold.copy(alpha = 0.45f), badgeShape)
                .padding(horizontal = 7.dp, vertical = 4.dp)
        ) {
            Text(
                stringResource(R.string.today_page_position, selected + 1, count),
                fontFamily = DecoDataFontFamily,
                fontSize = 12.sp,
                color = ink
            )
        }
    }
}

@Composable
private fun TodaySettingsButton(
    ink: Color,
    gold: Color,
    overPhoto: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val description = stringResource(R.string.today_settings_cd)
    val badgeShape = RoundedCornerShape(3.dp)
    val backdrop = if (overPhoto) DecoThemeScrim.copy(alpha = 0.48f) else DecoGround.copy(alpha = 0.80f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .testTag("today_settings_button")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(32.dp)
                .clip(badgeShape)
                .background(backdrop)
                .border(0.75.dp, gold.copy(alpha = 0.45f), badgeShape)
        ) {
            DecoIcon(
                kind = DecoIconKind.SETTINGS,
                color = ink,
                iconSize = 16.dp
            )
        }
    }
}

@Composable
private fun TodayEmpty(
    uiState: FlipYearUiState,
    isPreparing: Boolean,
    onRequestMediaPermission: () -> Unit,
    onRetryScan: () -> Unit
) {
    val isLoading = isPreparing || uiState.isLoading
    val isPartialPermissionError = uiState.scanError?.kind == ScanErrorKind.PERMISSION_PARTIAL
    val hasRetryableError = uiState.scanError != null && !isPartialPermissionError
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
        hasRetryableError -> todayScanErrorMessage(uiState.scanError!!.kind)
        uiState.mediaAccessLevel == MediaAccessLevel.PARTIAL -> {
            if (isPartialPermissionError) R.string.scan_error_permission_partial
            else R.string.today_empty_partial_detail
        }
        else -> R.string.today_empty_detail
    }
    Column(
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp).testTag("today_empty")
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
