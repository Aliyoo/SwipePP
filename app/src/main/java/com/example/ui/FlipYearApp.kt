package com.example.ui

import com.example.ui.screens.EditorialNavigation
import com.example.ui.domain.monthCleanupStartCard
import com.example.ui.domain.rotateMonthCleanupAt

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.State
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.data.MediaAccessLevel
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.YearbookCoverMode
import com.example.ui.components.AppSettingsSheet
import com.example.ui.components.DecoPosterPanel
import com.example.ui.components.DecoBottomDrawer
import com.example.ui.components.DecoSheetHeading
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconSize
import com.example.ui.components.DecoIconKind
import com.example.ui.components.FullScreenOverlayHost
import com.example.ui.components.FullScreenOverlayLayer
import com.example.ui.components.LocalFullScreenOverlayHost
import com.example.ui.components.OnboardingGestureGuideOverlay
import com.example.ui.components.PhotoTransitionRegistry
import com.example.ui.components.LocalPhotoTransitionRegistry
import com.example.ui.components.TodayAnchorState
import com.example.ui.components.TodayYearbookMorphOverlay
import com.example.ui.components.monthChineseName
import com.example.ui.screens.ArcCleanerScreen
import com.example.ui.screens.BookshelfScreen
import com.example.ui.screens.CleanupWorkbenchScreen
import com.example.ui.screens.EditorialPhotoReader
import com.example.ui.screens.GalleryLaunchRequest
import com.example.ui.screens.issue.IssueContentsScreen
import com.example.ui.screens.issue.MonthFeatureScreen
import com.example.ui.screens.issue.buildIssueContents
import com.example.ui.screens.issue.EditorialCoverHandoff
import com.example.ui.screens.issue.EditorialRoute
import com.example.ui.screens.issue.LocalEditorialCoverHandoff
import com.example.ui.screens.issue.LocalEditorialSharedScope
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.ExperimentalSharedTransitionApi
import com.example.ui.screens.issue.buildMonthFeature
import com.example.ui.screens.FootprintMapScreen
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.MemoryReviewScreen
import com.example.ui.screens.PrivateAlbumScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.screens.TrashVaultScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.DefaultStartTab
import com.example.ui.theme.GalleryGridDensity
import com.example.ui.theme.TimelineSortOrder
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.example.ui.theme.UserPreferences
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.DecoVermInk
import com.example.ui.theme.EditorialSerifFontFamily
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.LocalMotion
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import com.example.ui.theme.ThemePreferences
import kotlin.math.roundToInt
import com.example.ui.theme.YearbookCoverStyle

internal val LocalMediaAccessEpoch = compositionLocalOf { 0L }
val LocalFloatingDockInset = compositionLocalOf { 0.dp }

/** 停靠栏顶缘在窗口坐标系下的实测绝对 Y（px）；未测量时为 NaN。画框等元素以此为锚。 */
val LocalDockTopYPx = compositionLocalOf { Float.NaN }

object FlipYearRoutes {
    const val TODAY = "today"
    const val BOOKSHELF = "bookshelf"
    const val GALLERY = "gallery"
    const val MAP = "footprint_map"
    const val VAULT = "trash_vault"
    const val WORKBENCH = "cleanup_workbench"
    const val PRIVATE_ALBUM = "private_album"
    const val MEMORY_REVIEW = "memory_review?reviewYear={reviewYear}&autoMode={autoMode}&focusPhotoId={focusPhotoId}&launchToken={launchToken}&curatedIds={curatedIds}"
    fun memoryReview(
        year: Int? = null,
        autoMode: MemoryReviewMode? = null,
        focusPhotoId: Long? = null,
        curatedPhotoIds: List<Long> = emptyList(),
        launchToken: Long = 0L
    ): String {
        val params = buildList {
            if (year != null) add("reviewYear=$year")
            if (autoMode != null) add("autoMode=${autoMode.prefKey}")
            if (focusPhotoId != null && focusPhotoId > 0L) add("focusPhotoId=$focusPhotoId")
            if (launchToken != 0L) add("launchToken=$launchToken")
            if (curatedPhotoIds.isNotEmpty()) add("curatedIds=${curatedPhotoIds.distinct().joinToString(",")}")
        }
        return if (params.isEmpty()) "memory_review" else "memory_review?${params.joinToString("&")}"
    }
    const val FLIPBOOK = "flipbook/{year}?chapter={chapter}"
    const val PHOTO_MAP = "footprint_photo/{photoId}"
    const val CLEANER = "arc_cleaner?year={year}&month={month}&day={day}&location={location}&includeReviewed={includeReviewed}&source={source}&custom={custom}&sessionId={sessionId}&monthStartCard={monthStartCard}"

    fun flipbook(year: Int) = "flipbook/$year"
    fun chapter(year: Int, month: Int) = "flipbook/$year?chapter=$month"

    fun cleanerForSpec(spec: CleanerSessionSpec): String =
        "arc_cleaner?year=${spec.year ?: -1}&month=${spec.month ?: -1}&day=${spec.day ?: -1}" +
            "&location=${Uri.encode(spec.locationKey ?: "")}" +
            "&includeReviewed=${spec.includeReviewed}" +
            "&source=${spec.source.routeKey}" +
            "&custom=${spec.isCustom}"

    fun cleanerForSession(spec: CleanerSessionSpec, sessionId: String, monthStartCard: String? = null): String =
        cleanerForSpec(spec) + "&sessionId=${Uri.encode(sessionId)}" +
            (monthStartCard?.let { "&monthStartCard=${Uri.encode(it)}" }.orEmpty())
}

internal val TOP_LEVEL_ROUTE_ORDER = listOf(
    FlipYearRoutes.BOOKSHELF,
    FlipYearRoutes.GALLERY,
    FlipYearRoutes.MAP
)

internal val TOP_LEVEL_ROUTES = TOP_LEVEL_ROUTE_ORDER.toSet()


internal data class TopLevelTab(
    val route: String,
    val labelRes: Int,
    val iconKind: DecoIconKind,
    val testTag: String
)

internal data class CleanerQueueSnapshot(
    val cardKeys: List<String>,
    val photoIds: Set<Long>
)

internal data class CleanerScopeReview(
    val spec: CleanerSessionSpec,
    val queue: List<CleanupCardItem>,
    val snapshot: CleanerQueueSnapshot,
    val missingCustomPhotoIds: Set<Long>,
    val inaccessibleScopeCount: Int,
    val changed: Boolean = false,
    val replaceExisting: Boolean = false,
    val validationFailed: Boolean = false
)

internal data class MonthCleanupNotice(val entryId: String, val month: Int, val message: Int)
internal data class MonthCleanupConflict(
    val request: Pair<CleanerSessionSpec, ActiveCleanerSession>,
    val focusDay: Int?
)

internal data class PendingMonthPosition(val entryId: String, val sessionId: String, val cardKey: String)

internal data class PendingCleanerNavigation(
    val entryId: String,
    val accessEpoch: Long,
    val session: ActiveCleanerSession
)

data class WidgetDestinationRequest(
    val token: Long,
    val destination: String,
    val focusPhotoId: Long? = null,
    val widgetDateKey: Int? = null
)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun FlipYearApp(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    userPreferences: UserPreferences = UserPreferences(themeMode = themeMode),
    onSelectThemeMode: (AppThemeMode) -> Unit = {},
    onSelectDarkGround: (com.example.ui.theme.DarkGround) -> Unit = {},
    onSelectWidgetCornerStyle: (com.example.ui.theme.WidgetCornerStyle) -> Unit = {},
    onSelectTimelineSortOrder: (TimelineSortOrder) -> Unit = {},
    onSelectDefaultStartTab: (DefaultStartTab) -> Unit = {},
    onSelectGalleryGridDensity: (GalleryGridDensity) -> Unit = {},
    onSelectYearbookCoverStyle: (YearbookCoverStyle) -> Unit = {},
    onToggleShakeUndo: (Boolean) -> Unit = {},
    onToggleCleanupStreak: (Boolean) -> Unit = {},
    onToggleSmartTagIndexing: (Boolean) -> Unit = {},
    onToggleOcrTextIndexing: (Boolean) -> Unit = {},
    widgetDestinationRequest: WidgetDestinationRequest? = null,
    onConsumeWidgetDestination: () -> Unit = {},
    viewModel: FlipYearViewModel = viewModel()
) {
    val published by viewModel.uiState.collectAsStateWithLifecycle()
    val access by viewModel.mediaAccessSnapshot.collectAsStateWithLifecycle()
    val uiState = if (published.accessEpoch == access.epoch) published
        else FlipYearUiState(isLoading = true, mediaAccessLevel = access.level)
    val recoveryOperations by viewModel.recoveryOperations.collectAsStateWithLifecycle()
    var showRecoveryDialog by rememberSaveable { mutableStateOf(false) }
    val navController = rememberNavController()
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val lifecycleOwner = LocalLifecycleOwner.current
    var todayFocusPhotoId by rememberSaveable { mutableStateOf<Long?>(null) }

    val startWithTodayOnLaunch = remember { userPreferences.defaultStartTab == DefaultStartTab.TODAY }
    val initialStartDestination = remember {
        if (startWithTodayOnLaunch) FlipYearRoutes.BOOKSHELF else userPreferences.defaultStartTab.route
    }
    var isTodayOpen by rememberSaveable { mutableStateOf(startWithTodayOnLaunch) }
    var suppressTodayMorph by remember { mutableStateOf(false) }
    var isTodayOverlayVisible by remember { mutableStateOf(startWithTodayOnLaunch) }
    val todayAnchorState = remember { TodayAnchorState() }
    val todaySaveableStateHolder = rememberSaveableStateHolder()
    val todayPreferences = remember(context) { TodayPreferences(context) }
    var todayCalendarDay by remember { mutableStateOf(CalendarDay.today()) }
    var todayHasUnread by remember(todayCalendarDay) {
        mutableStateOf(!todayPreferences.hasReadIssue(todayCalendarDay))
    }

    LaunchedEffect(isTodayOpen, isTodayOverlayVisible, todayCalendarDay) {
        todayHasUnread = !todayPreferences.hasReadIssue(todayCalendarDay)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionAndScan(silent = true)
                val freshDay = CalendarDay.today()
                todayCalendarDay = freshDay
                todayHasUnread = !todayPreferences.hasReadIssue(freshDay)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(userPreferences.timelineSortOrder) {
        viewModel.setTimelineSortOrder(userPreferences.timelineSortOrder)
    }
    LaunchedEffect(userPreferences.yearbookCoverStyle) {
        viewModel.setDefaultYearbookCoverStyle(userPreferences.yearbookCoverStyle)
    }

    val onboardingPrefs = remember(context) { ThemePreferences(context) }
    val hasSeenOnboarding by onboardingPrefs.hasSeenOnboardingGuide.collectAsStateWithLifecycle()

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = {
            viewModel.refreshPermissionAndScan(silent = false)
        }
    )

    var preparingVault by remember { mutableStateOf(false) }
    var pendingPurgeOperation by rememberSaveable { mutableStateOf<String?>(null) }
    val vaultScope = rememberCoroutineScope()
    val vaultSelection by viewModel.openVaultSelection.collectAsStateWithLifecycle()

    val systemTrashLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
        onResult = { result ->
            pendingPurgeOperation?.let { viewModel.finishVaultOperation(it, result.resultCode == Activity.RESULT_OK) }
            pendingPurgeOperation = null
        }
    )

    var pendingLegacyPhotoId by rememberSaveable { mutableStateOf<Long?>(null) }
    var pendingLegacyConsentSender by remember { mutableStateOf<android.content.IntentSender?>(null) }

    val legacyDeleteConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
        onResult = { result ->
            val id = pendingPurgeOperation
            pendingPurgeOperation = null
            val photoId = pendingLegacyPhotoId
            pendingLegacyPhotoId = null
            if (id != null && photoId != null) viewModel.onLegacyConsent(id, photoId, result.resultCode == Activity.RESULT_OK) { nextId, next ->
                pendingPurgeOperation = id
                pendingLegacyPhotoId = nextId
                pendingLegacyConsentSender = next
            }
        }
    )

    LaunchedEffect(pendingLegacyConsentSender) {
        val sender = pendingLegacyConsentSender ?: return@LaunchedEffect
        pendingLegacyConsentSender = null
        try {
            legacyDeleteConsentLauncher.launch(IntentSenderRequest.Builder(sender).build())
        } catch (e: Exception) {
            val id = pendingPurgeOperation
            val photoId = pendingLegacyPhotoId
            if (id != null && photoId != null) viewModel.failLegacyVaultConsentLaunch(id, photoId)
            pendingPurgeOperation = null
            pendingLegacyPhotoId = null
        }
    }

    val systemWriteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
        onResult = { result ->
            viewModel.confirmPendingBatchWrite(result.resultCode == Activity.RESULT_OK)
        }
    )

    val systemFavoriteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
        onResult = { result ->
            viewModel.confirmPendingFavoriteConsent(result.resultCode == Activity.RESULT_OK)
        }
    )
    val pendingFavoriteConsent by viewModel.pendingFavoriteConsent.collectAsStateWithLifecycle()
    val pendingPrivateVaultConsent by viewModel.pendingPrivateVaultConsent.collectAsStateWithLifecycle()
    val privateVaultPhotos by viewModel.privateVaultPhotos.collectAsStateWithLifecycle()
    val memoryReviewUndoRounds by viewModel.memoryReviewUndoRounds.collectAsStateWithLifecycle()
    LaunchedEffect(pendingFavoriteConsent) {
        val request = pendingFavoriteConsent ?: return@LaunchedEffect
        systemFavoriteLauncher.launch(IntentSenderRequest.Builder(request.pendingIntent.intentSender).build())
    }

    val privateVaultRemovalLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
        onResult = { result ->
            viewModel.confirmPendingPrivateVaultRemoval(result.resultCode == Activity.RESULT_OK)
        }
    )
    LaunchedEffect(pendingPrivateVaultConsent) {
        val request = pendingPrivateVaultConsent ?: return@LaunchedEffect
        privateVaultRemovalLauncher.launch(IntentSenderRequest.Builder(request.pendingIntent.intentSender).build())
    }

    val launchWriteIfNeeded: (PendingIntent?) -> Unit = { pendingIntent ->
        if (pendingIntent != null) {
            systemWriteLauncher.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
        }
    }

    val previews = remember(access.epoch) { MediaPreviewAvailability() }
    val rescanDeviceMedia = {
        previews.reset()
        viewModel.retryScanDeviceMedia()
    }
    val requestMediaAccess = {
        mediaPermissionLauncher.launch(viewModel.requiredMediaPermissions())
    }

    val openSystemAppSettings = {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)))
    }

    val confirmVaultPurgeTargets: (List<PhotoItemEntity>) -> Unit = { targets ->
        vaultScope.launch {
            if (preparingVault || pendingPurgeOperation != null) return@launch
            preparingVault = true
            val id = try { viewModel.prepareVaultOperation(targets) } finally { preparingVault = false }
            if (id == null) return@launch
            when {
                targets.all { it.isSample } -> viewModel.finishVaultOperation(id, true)
                Build.VERSION.SDK_INT < Build.VERSION_CODES.R -> viewModel.runLegacyVaultOperation(id) { photoId, sender ->
                    pendingLegacyPhotoId = photoId
                    pendingPurgeOperation = id
                    pendingLegacyConsentSender = sender
                }
                else -> {
                    val intent = viewModel.buildSystemDeleteIntentForVault(targets)
                    if (intent == null) viewModel.failVaultOperationBeforeConsent(id)
                    else try {
                        pendingPurgeOperation = id
                        systemTrashLauncher.launch(IntentSenderRequest.Builder(intent.intentSender).build())
                    } catch (e: Exception) {
                        pendingPurgeOperation = null
                        viewModel.failVaultOperationBeforeConsent(id)
                    }
                }
            }
        }
    }

    val tabs = remember {
        listOf(
            TopLevelTab(
                route = FlipYearRoutes.BOOKSHELF,
                labelRes = R.string.nav_bookshelf,
                iconKind = DecoIconKind.ALBUM,
                testTag = "nav_tab_bookshelf"
            ),
            TopLevelTab(
                route = FlipYearRoutes.GALLERY,
                labelRes = R.string.nav_gallery,
                iconKind = DecoIconKind.GALLERY,
                testTag = "nav_tab_gallery"
            ),
            TopLevelTab(
                route = FlipYearRoutes.MAP,
                labelRes = R.string.nav_map,
                iconKind = DecoIconKind.FOOTPRINT,
                testTag = "nav_tab_map"
            )
        )
    }

    val showTopLevelNav = currentRoute in TOP_LEVEL_ROUTES

    var isGallerySelectionMode by remember { mutableStateOf(false) }
    var isTodayZenMode by remember { mutableStateOf(false) }
    LaunchedEffect(currentRoute, isTodayOverlayVisible) {
        if (currentRoute != FlipYearRoutes.GALLERY) {
            isGallerySelectionMode = false
        }
        if (!isTodayOverlayVisible) {
            isTodayZenMode = false
        }
    }

    val openTodayFromBookshelf: () -> Unit = {
        suppressTodayMorph = false
        isTodayOpen = true
    }

    val closeTodayToBookshelf: () -> Unit = {
        suppressTodayMorph = false
        isTodayOpen = false
    }

    val navigateToTab: (String) -> Unit = { route ->
        if (route == FlipYearRoutes.BOOKSHELF && isTodayOpen) {
            suppressTodayMorph = true
            isTodayOpen = false
        }
        if (currentRoute != route) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val openTodayFromAnywhere: () -> Unit = {
        if (currentRoute == FlipYearRoutes.BOOKSHELF) {
            openTodayFromBookshelf()
        } else {
            suppressTodayMorph = true
            isTodayOpen = true
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            navController.navigate(FlipYearRoutes.BOOKSHELF) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val leaveTodayForTab: (String) -> Unit = { route ->
        suppressTodayMorph = true
        isTodayOpen = false
        navigateToTab(route)
    }

    val navigateToTabDiscardingIntermediates: (String) -> Unit = { route ->
        if (route == FlipYearRoutes.BOOKSHELF && isTodayOpen) {
            suppressTodayMorph = true
            isTodayOpen = false
        }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = false
            }
            launchSingleTop = true
            restoreState = false
        }
    }

    // 回收站是资料管理页，不再占据底部主导航；沿当前路径进入，返回时回到原入口。
    val openVault: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        navController.navigate(FlipYearRoutes.VAULT) { launchSingleTop = true }
    }

    val openWorkbench: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        navController.navigate(FlipYearRoutes.WORKBENCH) { launchSingleTop = true }
    }

    var galleryLaunchRequest by remember { mutableStateOf<GalleryLaunchRequest?>(null) }

    val cleanerLaunchScope = rememberCoroutineScope()
    var cleanerSessionConflict by remember {
        mutableStateOf<Pair<CleanerSessionSpec, ActiveCleanerSession>?>(null)
    }
    var cleanerScopeReview by remember { mutableStateOf<CleanerScopeReview?>(null) }
    var monthCleanupNotice by remember { mutableStateOf<MonthCleanupNotice?>(null) }
    var monthCleanupConflict by remember { mutableStateOf<MonthCleanupConflict?>(null) }
    var pendingMonthPosition by remember { mutableStateOf<PendingMonthPosition?>(null) }
    var preparingMonthCleanup by remember { mutableStateOf(false) }
    var pendingCleanerNavigation by remember { mutableStateOf<PendingCleanerNavigation?>(null) }
    val navigationHostView = LocalView.current

    val resumableCleanup = uiState.activeCleanerSession.resumableCleanup()
    val expandContinueCleanup = rememberCleanupResumeExpanded(
        sessionId = resumableCleanup?.sessionId,
        homeVisible = currentRoute == FlipYearRoutes.BOOKSHELF && !isTodayOverlayVisible && hasSeenOnboarding
    )
    var cleanupResumeHint by remember { mutableStateOf<Pair<String, ActiveCleanerSession>?>(null) }
    var showTodaySettingsSheet by remember { mutableStateOf(false) }
    val destinationId = navBackStackEntry?.id
    LaunchedEffect(destinationId, cleanupResumeHint) {
        val hint = cleanupResumeHint ?: return@LaunchedEffect
        if (destinationId == hint.first) delay(CLEANUP_RESUME_PREVIEW_MILLIS)
        cleanupResumeHint = null
    }

    fun openCleanerSession(session: ActiveCleanerSession) {
        val monthStartCard = pendingMonthPosition?.takeIf {
            it.entryId == navController.currentBackStackEntry?.id && it.sessionId == session.sessionId
        }?.cardKey
        pendingMonthPosition = null
        cleanupResumeHint = null
        val spec = session.spec
        if (spec.isCustom) {
            viewModel.setCustomCleanerSession(spec.title, spec.customPhotoIds, spec.includeReviewed)
        }
        viewModel.resetCleanerSessionUndo()
        navController.navigate(FlipYearRoutes.cleanerForSession(spec, session.sessionId, monthStartCard)) { launchSingleTop = true }
    }

    LaunchedEffect(widgetDestinationRequest, uiState.isLoading) {
        val request = widgetDestinationRequest ?: return@LaunchedEffect
        if (uiState.isLoading) return@LaunchedEffect
        onConsumeWidgetDestination()
        when (request.destination) {
            com.example.widget.DecoMemoryWidgetProvider.DESTINATION_ON_THIS_DAY -> {
                val now = java.util.Calendar.getInstance()
                val todayDateKey = DateRangeFilter.encodeDateKey(
                    now.get(java.util.Calendar.YEAR),
                    now.get(java.util.Calendar.MONTH) + 1,
                    now.get(java.util.Calendar.DAY_OF_MONTH)
                )
                val validFocusPhotoId = request.focusPhotoId?.takeIf {
                    request.widgetDateKey == null || request.widgetDateKey == todayDateKey
                }
                todayFocusPhotoId = validFocusPhotoId
                openTodayFromAnywhere()
            }
            com.example.widget.DecoMemoryWidgetProvider.DESTINATION_CONTINUE_CLEANUP -> {
                val activeSession = uiState.activeCleanerSession.resumableCleanup()
                if (activeSession != null) {
                    openCleanerSession(activeSession)
                } else {
                    navigateToTab(FlipYearRoutes.BOOKSHELF)
                }
            }
        }
    }

    fun openCleanerAfterDrawer(session: ActiveCleanerSession) {
        val origin = navController.currentBackStackEntry ?: return
        pendingCleanerNavigation = PendingCleanerNavigation(origin.id, access.epoch, session)
    }

    fun enqueueCalendarCleanup(session: ActiveCleanerSession, cardKey: String?) {
        val entry = navController.currentBackStackEntry ?: return
        pendingMonthPosition = cardKey?.let { PendingMonthPosition(entry.id, session.sessionId, it) }
        // Wait for the focused navigation host and its next frame. Calendar entry
        // does not show a drawer, but still must not race the Activity lifecycle.
        openCleanerAfterDrawer(session)
    }

    LaunchedEffect(pendingCleanerNavigation, destinationId, access.epoch, cleanerScopeReview, cleanerSessionConflict) {
        val pending = pendingCleanerNavigation ?: return@LaunchedEffect
        if (destinationId != pending.entryId || access.epoch != pending.accessEpoch) {
            pendingCleanerNavigation = null
            return@LaunchedEffect
        }
        if (cleanerScopeReview != null || cleanerSessionConflict != null) return@LaunchedEffect
        // A modal sheet has its own window. Open the cleaner only after the sheet
        // is disposed and the navigation host can display its new destination.
        callbackFlow {
            val observer = navigationHostView.viewTreeObserver
            val listener = android.view.ViewTreeObserver.OnWindowFocusChangeListener { focused -> trySend(focused) }
            observer.addOnWindowFocusChangeListener(listener)
            trySend(navigationHostView.hasWindowFocus())
            awaitClose { if (observer.isAlive) observer.removeOnWindowFocusChangeListener(listener) }
        }.first { it }
        withFrameNanos { }
        if (pendingCleanerNavigation == pending) {
            pendingCleanerNavigation = null
            if (navController.currentBackStackEntry?.id == pending.entryId &&
                viewModel.mediaAccessSnapshot.value.epoch == pending.accessEpoch) {
                openCleanerSession(pending.session)
            }
        }
    }

    fun buildCleanerQueue(spec: CleanerSessionSpec, state: FlipYearUiState = uiState): List<CleanupCardItem> {
        val raw = viewModel.buildArcQueue(
            year = spec.year,
            month = spec.month,
            locationName = spec.locationKey,
            includeReviewed = spec.includeReviewed,
            state = state,
            perPhoto = spec.source.perPhoto,
            customPhotoIds = spec.customPhotoIds.takeIf { spec.isCustom }
        )
        return filterCleanupQueueByScope(raw, spec.day, state.mediaFilter)
    }

    fun inaccessibleMediaInScope(spec: CleanerSessionSpec, state: FlipYearUiState = uiState): Int {
        val inaccessibleIds = state.inaccessibleMediaIds
        if (inaccessibleIds.isEmpty()) return 0
        return state.allPhotos.asSequence()
            .filter { it.id in inaccessibleIds }
            .filter { photo ->
                if (spec.isCustom && photo.id !in spec.customPhotoIds) return@filter false
                if (spec.year != null && photo.year != spec.year) return@filter false
                if (spec.month != null && photo.month != spec.month) return@filter false
                if (spec.day != null && photo.day != spec.day) return@filter false
                if (!spec.includeReviewed && photo.photoStatus != PhotoStatus.UNREVIEWED) return@filter false
                if (spec.includeReviewed && photo.photoStatus in setOf(PhotoStatus.TRASHED, PhotoStatus.PURGED)) return@filter false
                when (spec.locationKey) {
                    null -> true
                    UNLOCATED_LOCATION_KEY -> !com.example.ui.domain.LibraryDerivationEngine.hasValidLocation(photo)
                    else -> photo.locationName == spec.locationKey
                }
            }
            .filter { photo -> when (state.mediaFilter) {
                MediaFilter.ALL -> true
                MediaFilter.PHOTOS -> !photo.isVideo
                MediaFilter.VIDEOS -> photo.isVideo
            } }
            .map { it.id }
            .distinct()
            .count()
    }

    fun cleanerQueueSnapshot(queue: List<CleanupCardItem>) = CleanerQueueSnapshot(
        cardKeys = queue.map { it.stableKey },
        photoIds = cleanupQueuePhotoIds(queue)
    )

    fun reviewCleanerScope(
        spec: CleanerSessionSpec,
        changed: Boolean = false,
        replaceExisting: Boolean = false,
        validationFailed: Boolean = false
    ) {
        val queue = buildCleanerQueue(spec)
        val snapshot = cleanerQueueSnapshot(queue)
        val missingCustomIds = if (spec.isCustom) spec.customPhotoIds - snapshot.photoIds else emptySet()
        cleanerScopeReview = CleanerScopeReview(
            spec = spec,
            queue = queue,
            snapshot = snapshot,
            missingCustomPhotoIds = missingCustomIds,
            inaccessibleScopeCount = inaccessibleMediaInScope(spec),
            changed = changed,
            replaceExisting = replaceExisting,
            validationFailed = validationFailed
        )
    }

    fun confirmCleanerScope(review: CleanerScopeReview) {
        cleanerLaunchScope.launch {
            val latestQueue = buildCleanerQueue(review.spec)
            val latestSnapshot = cleanerQueueSnapshot(latestQueue)
            val missingCustomIds = if (review.spec.isCustom) {
                review.spec.customPhotoIds - latestSnapshot.photoIds
            } else {
                emptySet()
            }
            val inaccessibleCount = inaccessibleMediaInScope(review.spec)
            if (latestSnapshot != review.snapshot || missingCustomIds.isNotEmpty() ||
                inaccessibleCount != review.inaccessibleScopeCount || inaccessibleCount > 0) {
                reviewCleanerScope(review.spec, changed = true, replaceExisting = review.replaceExisting)
                return@launch
            }
            if (latestQueue.isEmpty() || !viewModel.validateCleanerQueue(latestQueue, review.spec.source.perPhoto)) {
                reviewCleanerScope(
                    review.spec,
                    changed = true,
                    replaceExisting = review.replaceExisting,
                    validationFailed = true
                )
                return@launch
            }

            val frozenSpec = freezeCleanerSessionSpec(review.spec, latestQueue)
            when (val result = viewModel.prepareCleanerSession(
                spec = frozenSpec,
                initialCardKeys = latestQueue.map { it.stableKey },
                replaceExisting = review.replaceExisting
            )) {
                is CleanerSessionStartResult.Conflict -> {
                    cleanerScopeReview = null
                    cleanerSessionConflict = frozenSpec to result.activeSession
                }
                is CleanerSessionStartResult.Ready -> {
                    cleanerScopeReview = null
                    cleanerSessionConflict = null
                    openCleanerAfterDrawer(result.session)
                }
            }
        }
    }

    fun launchCleanerSession(spec: CleanerSessionSpec, replaceExisting: Boolean = false) {
        reviewCleanerScope(spec, replaceExisting = replaceExisting)
    }

    // A caption opens a child destination. Do not switch tabs, overwrite an existing
    // map camera or mutate the caller's current memory and explicit gallery filters.
    fun editorial(source: CleanerEntrySource) = EditorialNavigation(
        chapter = { target -> navController.navigate(FlipYearRoutes.chapter(target.year, target.month)) },
        footprint = { id -> navController.navigate("footprint_photo/$id") },
        review = { title, ids ->
            if (ids.size >= 2) launchCleanerSession(CleanerSessionSpec(
                title = title, source = source, includeReviewed = true,
                isCustom = true, customPhotoIds = ids
            ))
        },
        keep = { photos -> viewModel.bulkKeepPhotos(photos, false) },
        move = viewModel::keepOnlySimilarPhoto
    )

    // 「放弃旧会话并重新开始」沿用用户刚刚确认过的范围意图：以 replaceExisting 直接重跑
    // 校验与冻结管线，不再弹出第二次「确认整理范围」。若期间媒体真的变化，管线自身会
    // 回退到带 changed 标记的范围确认——那才是需要重新确认的唯一情况。
    fun restartConfirmedCleanerScope(spec: CleanerSessionSpec) {
        cleanerLaunchScope.launch {
            val queue = buildCleanerQueue(spec)
            confirmCleanerScope(
                CleanerScopeReview(
                    spec = spec,
                    queue = queue,
                    snapshot = cleanerQueueSnapshot(queue),
                    missingCustomPhotoIds = if (spec.isCustom) {
                        spec.customPhotoIds - cleanerQueueSnapshot(queue).photoIds
                    } else {
                        emptySet()
                    },
                    inaccessibleScopeCount = inaccessibleMediaInScope(spec),
                    replaceExisting = true
                )
            )
        }
    }

    // A calendar tap has already chosen an unambiguous month. Validate and freeze
    // the same scope as a reviewed start, without an extra confirmation drawer.
    fun openCalendarMonthCleanup(spec: CleanerSessionSpec, focusDay: Int?, replaceSessionId: String? = null) {
        if (preparingMonthCleanup) return
        val month = spec.month ?: return
        val origin = navController.currentBackStackEntry?.id ?: return
        val epoch = viewModel.mediaAccessSnapshot.value.epoch
        val filter = viewModel.uiState.value.mediaFilter
        fun currentEntry() = origin == navController.currentBackStackEntry?.id &&
            epoch == viewModel.mediaAccessSnapshot.value.epoch && filter == viewModel.uiState.value.mediaFilter
        fun showMonthNotice(message: Int) {
            if (origin == navController.currentBackStackEntry?.id) {
                monthCleanupNotice = MonthCleanupNotice(origin, month, message)
            }
        }

        preparingMonthCleanup = true
        monthCleanupNotice = null
        cleanerLaunchScope.launch(Dispatchers.Main.immediate) {
            try {
                val active = viewModel.activeCleanerSessionAtEntry()?.takeIf { it.remainingCount > 0 }
                if (!currentEntry() || (replaceSessionId != null && active?.sessionId != replaceSessionId)) {
                    showMonthNotice(R.string.flipbook_cleanup_changed_retry)
                    return@launch
                }
                val state = viewModel.uiState.value
                if (inaccessibleMediaInScope(spec, state) > 0) {
                    showMonthNotice(R.string.flipbook_cleanup_access_needed)
                    return@launch
                }
                val eligibleMonth = buildCleanerQueue(spec, state)
                if (eligibleMonth.isEmpty()) {
                    showMonthNotice(
                        when {
                            state.isLoading -> R.string.flipbook_cleanup_changed_retry
                            filter != MediaFilter.ALL -> R.string.flipbook_cleanup_filtered_done
                            else -> R.string.flipbook_cleanup_already_done
                        }
                    )
                    return@launch
                }

                val periodMatches = active?.spec?.let {
                    it.source == CleanerEntrySource.FLIPBOOK && it.year == spec.year && it.month == month &&
                        it.day == null && it.locationKey == null && it.includeReviewed == spec.includeReviewed
                } == true
                val savedPending = if (periodMatches && active != null && replaceSessionId == null) {
                    restoreCleanerQueueOrder(active, buildCleanerQueue(active.spec, state))
                } else emptyList()
                val resume = active?.takeIf { savedPending.isNotEmpty() && savedPending.size == it.remainingCount }
                val pending = if (resume == null) eligibleMonth else savedPending

                if (!viewModel.validateCleanerQueue(pending) || !currentEntry()) {
                    showMonthNotice(R.string.flipbook_cleanup_changed_retry)
                    return@launch
                }
                val checkedState = viewModel.uiState.value
                val checkedMonth = buildCleanerQueue(spec, checkedState)
                val checkedPending = if (resume == null) checkedMonth else {
                    restoreCleanerQueueOrder(resume, buildCleanerQueue(resume.spec, checkedState))
                }
                if (inaccessibleMediaInScope(spec, checkedState) > 0 ||
                    cleanerQueueSnapshot(pending) != cleanerQueueSnapshot(checkedPending)
                ) {
                    showMonthNotice(R.string.flipbook_cleanup_changed_retry)
                    return@launch
                }
                val anchor = monthCleanupStartCard(pending, focusDay)
                if (resume != null) {
                    // Preserve original IDs and processed flags. Reposition this visit only.
                    enqueueCalendarCleanup(resume, anchor)
                    return@launch
                }
                val frozen = freezeCleanerSessionSpec(spec, checkedMonth)
                val keys = rotateMonthCleanupAt(checkedMonth.map { it.stableKey }, anchor) { it }
                when (val result = viewModel.prepareCleanerSession(frozen, keys, replaceExisting = replaceSessionId != null)) {
                    is CleanerSessionStartResult.Conflict -> {
                        if (!currentEntry()) return@launch
                        val conflict = spec to result.activeSession
                        monthCleanupConflict = MonthCleanupConflict(conflict, focusDay)
                        cleanerSessionConflict = conflict
                    }
                    is CleanerSessionStartResult.Ready -> {
                        if (!currentEntry()) return@launch
                        enqueueCalendarCleanup(result.session, anchor.takeIf { result.resumedExisting })
                    }
                }
            } finally {
                preparingMonthCleanup = false
            }
        }
    }

    androidx.compose.runtime.key(access.epoch) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            // 画报纸地墨绿作为 App 根底色：转场缝隙/overscroll 不再漏出旧 StudioCanvas 色
            .background(DecoGround)
    ) {
        val useNavigationRail = maxWidth >= 640.dp
        val compactDock = maxWidth < 320.dp || LocalDensity.current.fontScale >= 1.35f
        val dockSlotHeight = if (compactDock) 56.dp else 48.dp
        val dockVisible = showTopLevelNav && !useNavigationRail && !isGallerySelectionMode && !isTodayZenMode
        val floatingDockInset = if (dockVisible) dockSlotHeight + 14.dp else 0.dp
        val fullScreenOverlayHost = remember { FullScreenOverlayHost() }
        val photoTransitionRegistry = remember { PhotoTransitionRegistry() }
        val memoryContinuityController = remember { MemoryContinuityController() }
        val memoryDayTitleTemplate = stringResource(R.string.memory_scope_day_title)
        fun showTodayPhotoContext(photo: PhotoItemEntity) {
            memoryContinuityController.show(
                MemoryContinuityScope(
                    title = memoryDayTitleTemplate.format(photo.year, photo.month, photo.day),
                    year = photo.year,
                    month = photo.month,
                    day = photo.day,
                    focusPhotoId = photo.id,
                    origin = MemoryContextOrigin.TODAY
                )
            )
        }
        val shouldReturnToTodayFromContext =
            (currentRoute == FlipYearRoutes.GALLERY || currentRoute == FlipYearRoutes.MAP) &&
                memoryContinuityController.current?.origin == MemoryContextOrigin.TODAY
        BackHandler(enabled = shouldReturnToTodayFromContext) {
            openTodayFromAnywhere()
        }
        val editorialCoverHandoff = remember { EditorialCoverHandoff() }
        val activePhotosByYear = remember(
            uiState.allAccessiblePhotos,
            uiState.allPhotos,
            uiState.inaccessibleMediaIds,
            uiState.mediaAccessLevel,
            uiState.mediaFilter
        ) {
            uiState.activePhotosForCurrentFilter().groupBy { it.year }
        }
        // 停靠栏顶缘实测 Y（px，窗口坐标系）；由 dock 自身 onGloballyPositioned 回写
        val dockTopYPx = remember { mutableStateOf(Float.NaN) }
        var vaultActionDockHeight by remember(currentRoute) { mutableStateOf(0.dp) }

        CompositionLocalProvider(
            LocalMediaAccessEpoch provides access.epoch,
            LocalMediaPreviewAvailability provides previews,
            LocalFloatingDockInset provides floatingDockInset,
            LocalDockTopYPx provides (if (dockVisible) dockTopYPx.value else Float.NaN),
            LocalFullScreenOverlayHost provides fullScreenOverlayHost,
            LocalPhotoTransitionRegistry provides photoTransitionRegistry,
            LocalMemoryContinuityController provides memoryContinuityController,
            LocalEditorialCoverHandoff provides editorialCoverHandoff
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Full-bleed edge-to-edge content layer (extends completely behind the floating dock)
                Row(modifier = Modifier.fillMaxSize()) {
                    if (showTopLevelNav && useNavigationRail) {
                        NavigationRail(
                            containerColor = DecoGround,
                            modifier = Modifier
                                .fillMaxHeight()
                                .statusBarsPadding()
                        ) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            val railGold = DecoGold
                            val tabLabel = stringResource(tab.labelRes)
                            val railDesc = tabLabel
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        tint = if (selected) DecoGold else DecoInkOnGround.copy(alpha = 0.72f),
                                        decorative = true
                                    )
                                },
                                label = {
                                    Text(
                                        text = tabLabel,
                                        style = DecoType.Navigation)
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = DecoGold,
                                    selectedTextColor = DecoGold,
                                    indicatorColor = Color.Transparent,
                                    unselectedIconColor = DecoInkOnGround.copy(alpha = 0.72f),
                                    unselectedTextColor = DecoInkOnGround.copy(alpha = 0.72f)
                                ),
                                modifier = Modifier
                                    .drawBehind {
                                        // 画报选中态：底边 1dp 金下划线（弃 M3 填充胶囊指示器，同 FloatingGalleryDock 语法）
                                        if (selected) {
                                            val y = size.height - 1.dp.toPx()
                                            drawLine(
                                                color = railGold,
                                                start = Offset(0f, y),
                                                end = Offset(size.width, y),
                                                strokeWidth = 1.dp.toPx()
                                            )
                                        }
                                    }
                                    .semantics {
                                        contentDescription = railDesc
                                        role = Role.Tab
                                        this.selected = selected
                                    }
                                    .testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    val motion = LocalMotion.current
                    // 共享元素：年刊封面 → 目录大封面、目录月小样 → 月特写开篇图，用同一张照片连起来。
                    SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
                    CompositionLocalProvider(LocalEditorialSharedScope provides this) {
                    NavHost(
                        navController = navController,
                        startDestination = initialStartDestination,
                        // 方案「横向=时间，纵深=层级」：标签是同层切换，只做淡入淡出；
                        // 进入更深一层从略小处浮起，退回时被推远。所有时长取自 Motion.kt。
                        enterTransition = {
                            val fromRoute = initialState.destination.route
                            val toRoute = targetState.destination.route
                            val isTabSwitch = fromRoute in TOP_LEVEL_ROUTES && toRoute in TOP_LEVEL_ROUTES
                            when {
                                isTabSwitch -> motion.fadeThroughEnter()
                                // 年鉴→目录→月特写自带共享照片缩放，宿主只做纯柔和淡入，不叠加冲突缩放。
                                toRoute?.startsWith("flipbook") == true -> motion.editorialEnter()
                                toRoute?.startsWith("arc_cleaner") == true -> motion.sheetEnter()
                                else -> motion.depthEnter(initialScale = 0.96f)
                            }
                        },
                        exitTransition = {
                            val fromRoute = initialState.destination.route
                            val toRoute = targetState.destination.route
                            val isTabSwitch = fromRoute in TOP_LEVEL_ROUTES && toRoute in TOP_LEVEL_ROUTES
                            when {
                                isTabSwitch -> motion.fadeThroughExit()
                                toRoute?.startsWith("flipbook") == true -> motion.editorialExit()
                                toRoute?.startsWith("arc_cleaner") == true -> motion.depthExit(targetScale = 0.97f)
                                else -> motion.fadeThroughExit()
                            }
                        },
                        popEnterTransition = {
                            val fromRoute = initialState.destination.route
                            val toRoute = targetState.destination.route
                            val isTabSwitch = fromRoute in TOP_LEVEL_ROUTES && toRoute in TOP_LEVEL_ROUTES
                            when {
                                isTabSwitch -> motion.fadeThroughEnter()
                                fromRoute?.startsWith("flipbook") == true -> motion.editorialEnter()
                                fromRoute?.startsWith("arc_cleaner") == true -> motion.depthEnter(initialScale = 0.97f)
                                else -> motion.fadeThroughEnter()
                            }
                        },
                        popExitTransition = {
                            val fromRoute = initialState.destination.route
                            val toRoute = targetState.destination.route
                            val isTabSwitch = fromRoute in TOP_LEVEL_ROUTES && toRoute in TOP_LEVEL_ROUTES
                            when {
                                isTabSwitch -> motion.fadeThroughExit()
                                fromRoute?.startsWith("flipbook") == true -> motion.editorialExit()
                                fromRoute?.startsWith("arc_cleaner") == true -> motion.sheetExit()
                                else -> motion.fadeThroughExit()
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable(FlipYearRoutes.BOOKSHELF) {
                            EditorialRoute(this) {
                            BookshelfScreen(
                                uiState = uiState,
                                themeMode = themeMode,
                                userPreferences = userPreferences,
                                onSelectThemeMode = onSelectThemeMode,
                                onSelectDarkGround = onSelectDarkGround,
                                onSelectWidgetCornerStyle = onSelectWidgetCornerStyle,
                                onSelectTimelineSortOrder = { order ->
                                    onSelectTimelineSortOrder(order)
                                    viewModel.setTimelineSortOrder(order)
                                },
                                onToggleShakeUndo = onToggleShakeUndo,
                                onToggleCleanupStreak = onToggleCleanupStreak,
                                onToggleSmartTagIndexing = { enabled ->
                                    onToggleSmartTagIndexing(enabled)
                                    viewModel.applySmartTagIndexingEnabled(enabled)
                                },
                                onToggleOcrTextIndexing = { enabled ->
                                    onToggleOcrTextIndexing(enabled)
                                    viewModel.applyOcrTextIndexingEnabled(enabled)
                                },
                                loadPrivacyIndexSnapshot = viewModel::loadPrivacyIndexSnapshot,
                                onClearSmartTagIndex = viewModel::requestClearSmartTagIndexData,
                                onClearOcrTextIndex = viewModel::requestClearPhotoTextIndexData,
                                onOpenPrivateAlbum = { navController.navigate(FlipYearRoutes.PRIVATE_ALBUM) },
                                onSelectDefaultStartTab = onSelectDefaultStartTab,
                                onSelectGalleryGridDensity = onSelectGalleryGridDensity,
                                onSelectYearbookCoverStyle = { style ->
                                    onSelectYearbookCoverStyle(style)
                                    viewModel.setDefaultYearbookCoverStyle(style)
                                },
                                onOpenYearbook = { year ->
                                    navController.navigate(FlipYearRoutes.flipbook(year))
                                },
                                onStartYearCleanup = { year, includeReviewed ->
                                    launchCleanerSession(
                                        CleanerSessionSpec(
                                            title = if (includeReviewed) "重温 ${year}年影集" else "整理 ${year}年影集",
                                            source = CleanerEntrySource.BOOKSHELF,
                                            year = year,
                                            includeReviewed = includeReviewed
                                        )
                                    )
                                },
                                onContinueCleanup = {
                                    resumableCleanup?.let(::openCleanerSession)
                                },
                                expandContinueCleanup = expandContinueCleanup,
                                onOpenVault = {
                                    viewModel.setVaultSessionFilter(null)
                                    openVault()
                                },
                                onReviewYear = { year -> navController.navigate(FlipYearRoutes.memoryReview(year)) },
                                onRequestMediaPermission = requestMediaAccess,
                                onOpenSystemAppSettings = openSystemAppSettings,
                                recoveryCount = recoveryOperations.size,
                                onOpenRecovery = { showRecoveryDialog = true },
                                onRescanDeviceMedia = rescanDeviceMedia,
                                onRetryBackgroundWork = viewModel::retryFailedBackgroundWork,
                                onSelectFilter = viewModel::setMediaFilter,
                                onLoadDemoArchive = viewModel::loadDemoArchive,
                                onRemoveDemoArchive = viewModel::removeDemoArchive,
                                onSaveYearbookCover = viewModel::saveYearbookCover,
                                onResetYearbookCover = viewModel::resetYearbookCoverToSmart,
                                onExportYearbookCollage = viewModel::exportYearbookCollage,
                                onOpenToday = openTodayFromBookshelf,
                                onOpenWorkbench = openWorkbench,
                                todayAnchorState = todayAnchorState,
                                todayHasUnread = todayHasUnread,
                                todayDayOfMonth = todayCalendarDay.day
                            )
                            }
                        }

                        composable(FlipYearRoutes.GALLERY) { galleryEntry ->
                            val activeEntry by navController.currentBackStackEntryAsState()
                            val semanticIndexScope by viewModel.semanticIndexScope.collectAsStateWithLifecycle()
                            GalleryScreen(
                                editorial = editorial(CleanerEntrySource.GALLERY_COMPARE),
                                uiState = uiState,
                                galleryColumns = userPreferences.galleryGridDensity.columns,
                                onRequestMediaPermission = requestMediaAccess,
                                onRetryScanDeviceMedia = viewModel::retryScanDeviceMedia,
                                onRetryFailedBackgroundWork = viewModel::retryFailedBackgroundWork,
                                onTriggerGpsBackfill = { forceRescan ->
                                    viewModel.startFullGpsBackfill(notifyResult = forceRescan, forceRescan = forceRescan)
                                },
                                onSelectBestInBurst = viewModel::selectBestInStack,
                                onKeepBestInBurst = viewModel::keepBestInGalleryBurst,
                                onKeepPhoto = { photo, fav -> viewModel.keepPhoto(photo, fav, fromCleanerSession = false) },
                                onToggleFavorite = viewModel::toggleFavoritePhoto,
                                onSecurePrivatePhoto = viewModel::securePhotoInPrivateVault,
                                onTrashPhoto = { photo -> viewModel.swipeTrashPhoto(photo, fromCleanerSession = false) },
                                onLoadDemoArchive = viewModel::loadDemoArchive,
                                onBulkTrashPhotos = viewModel::bulkTrashPhotos,
                                canActOnSelection = viewModel::canActOnSelection,
                                onBulkKeepPhotos = viewModel::bulkKeepPhotos,
                                onBulkMovePhotos = viewModel::bulkMovePhotos,
                                onBatchCompress = { photos, preset ->
                                    launchWriteIfNeeded(viewModel.requestBatchCompress(photos, preset))
                                },
                                onBatchManualLocation = { photos, name, lat, lon, writeExif ->
                                    launchWriteIfNeeded(
                                        viewModel.requestBatchManualLocation(photos, name, lat, lon, writeExif)
                                    )
                                },
                                onBatchSameDayLocation = { matches, writeExif ->
                                    launchWriteIfNeeded(
                                        viewModel.requestBatchSameDayLocation(matches, writeExif)
                                    )
                                },
                                onGeocodeLocation = viewModel::geocodeLocationQuery,
                                onInferSmartLocations = viewModel::inferSmartLocations,
                                onReverseGeocodeLocation = viewModel::reverseGeocodeCoordinates,
                                semanticIndexScope = semanticIndexScope,
                                semanticIndexRowsRevision = viewModel.semanticIndexRowsRevision,
                                isGalleryActive = activeEntry == galleryEntry,
                                resumableGalleryCleanup = resumableCleanup?.takeIf { session ->
                                    session.spec.source == CleanerEntrySource.GALLERY &&
                                        session.cards.any { it.processed && it.decisionRecorded }
                                },
                                onOpenVault = {
                                    viewModel.setVaultSessionFilter(null)
                                    openVault()
                                },
                                onReturnToToday = openTodayFromAnywhere,
                                onOpenPrivateAlbum = { navController.navigate(FlipYearRoutes.PRIVATE_ALBUM) },
                                onOpenWorkbench = openWorkbench,
                                launchRequest = galleryLaunchRequest,
                                onConsumeLaunchRequest = { galleryLaunchRequest = null },
                                onResumeGalleryCleanup = { session ->
                                    if (resumableCleanup?.sessionId == session.sessionId) openCleanerAfterDrawer(session)
                                },
                                onComputeSemanticSearchResult = viewModel::computeSemanticSearchResult,
                                onContinuePictureIndex = viewModel::requestSmartTagIndexingFromSearch,
                                onGalleryExit = viewModel::onGalleryExit,
                                onSelectionModeChanged = { isGallerySelectionMode = it },
                                onStartCustomCleanup = { sessionTitle, photoIds, includeRev ->
                                    if (photoIds.isNotEmpty()) {
                                        launchCleanerSession(
                                            CleanerSessionSpec(
                                                title = sessionTitle,
                                                source = CleanerEntrySource.GALLERY,
                                                includeReviewed = includeRev,
                                                isCustom = true,
                                                customPhotoIds = photoIds
                                            )
                                        )
                                    }
                                },
                                onStartMonthCleanup = { y, m, includeRev ->
                                    launchCleanerSession(
                                        CleanerSessionSpec(
                                            title = "整理 ${y}年${monthChineseName(m)}",
                                            source = CleanerEntrySource.GALLERY,
                                            year = y,
                                            month = m,
                                            includeReviewed = includeRev
                                        )
                                    )
                                },
                                onResetGlobalMediaFilter = { viewModel.setMediaFilter(MediaFilter.ALL) },
                                onConsumeTreasureGalleryRequest = viewModel::consumeTreasureGalleryRequest,
                                onStartMemoryReview = { navController.navigate(FlipYearRoutes.memoryReview()) },
                                onStartSimilarityIndex = viewModel::startSimilarityIndexRebuild,
                                onCancelSimilarityIndex = viewModel::cancelSimilarityIndex,
                                onClearSimilarityIndex = viewModel::clearSimilarityIndex,
                                onSelectSimilaritySensitivity = viewModel::setSimilaritySensitivity,
                                onKeepOnlySimilarPhoto = viewModel::keepOnlySimilarPhoto
                            )
                        }

                        composable(FlipYearRoutes.WORKBENCH) {
                            CleanupWorkbenchScreen(
                                uiState = uiState,
                                onBack = { navController.popBackStack() },
                                onOpenGalleryFilter = { filter, autoSequential ->
                                    galleryLaunchRequest = GalleryLaunchRequest(
                                        token = System.nanoTime(),
                                        smartFilter = filter,
                                        autoStartSequentialSimilar = autoSequential
                                    )
                                    navController.popBackStack()
                                    navigateToTab(FlipYearRoutes.GALLERY)
                                },
                                onStartSimilarityIndex = { viewModel.startSimilarityIndexRebuild() },
                                onCancelSimilarityIndex = viewModel::cancelSimilarityIndex,
                                onOpenVault = {
                                    viewModel.setVaultSessionFilter(null)
                                    openVault()
                                },
                                onGeocodeLocation = viewModel::geocodeLocationQuery,
                                onInferSmartLocations = viewModel::inferSmartLocations,
                                onReverseGeocodeLocation = viewModel::reverseGeocodeCoordinates,
                                onBatchManualLocation = { photos, name, lat, lon, writeExif ->
                                    launchWriteIfNeeded(
                                        viewModel.requestBatchManualLocation(photos, name, lat, lon, writeExif)
                                    )
                                },
                                onBatchSameDayLocation = { matches, writeExif ->
                                    launchWriteIfNeeded(
                                        viewModel.requestBatchSameDayLocation(matches, writeExif)
                                    )
                                }
                            )
                        }

                        composable(FlipYearRoutes.PRIVATE_ALBUM) {
                            PrivateAlbumScreen(
                                photos = privateVaultPhotos,
                                onBack = { navController.popBackStack() },
                                onRestorePhoto = viewModel::restorePhotoFromPrivateVault
                            )
                        }

                        composable(
                            route = FlipYearRoutes.MEMORY_REVIEW,
                            arguments = listOf(
                                navArgument("reviewYear") { type = NavType.IntType; defaultValue = 0 },
                                navArgument("autoMode") { type = NavType.StringType; defaultValue = "" },
                                navArgument("focusPhotoId") { type = NavType.LongType; defaultValue = -1L },
                                navArgument("launchToken") { type = NavType.LongType; defaultValue = 0L },
                                navArgument("curatedIds") { type = NavType.StringType; defaultValue = "" }
                            )
                        ) { entry ->
                            val autoModeKey = entry.arguments?.getString("autoMode").orEmpty()
                            val autoStartMode = MemoryReviewMode.entries.firstOrNull { it.prefKey == autoModeKey }
                            val autoStartFocusPhotoId = entry.arguments?.getLong("focusPhotoId", -1L)?.takeIf { it > 0L }
                            val autoStartLaunchToken = entry.arguments?.getLong("launchToken", 0L) ?: 0L
                            val curatedPhotoIds = entry.arguments?.getString("curatedIds")
                                .orEmpty()
                                .split(',')
                                .mapNotNull { it.toLongOrNull() }
                            MemoryReviewScreen(
                                uiState = uiState,
                                reviewYear = entry.arguments?.getInt("reviewYear")?.takeIf { it > 0 },
                                autoStartMode = autoStartMode,
                                autoStartFocusPhotoId = autoStartFocusPhotoId,
                                autoStartLaunchToken = autoStartLaunchToken,
                                curatedPhotoIds = curatedPhotoIds,
                                onKeepPhoto = { photo, favorite, roundId, onCompleted ->
                                    viewModel.keepPhoto(
                                        photo = photo,
                                        markFavorite = favorite,
                                        fromCleanerSession = false,
                                        showFeedback = false,
                                        fromMemoryReview = true,
                                        onCompleted = onCompleted,
                                        memoryReviewRoundId = roundId
                                    )
                                },
                                onTrashPhoto = { photo, roundId, onCompleted ->
                                    viewModel.swipeTrashPhoto(photo, fromCleanerSession = false, showFeedback = false, fromMemoryReview = true, onCompleted = onCompleted, memoryReviewRoundId = roundId)
                                },
                                onUndoLastAction = viewModel::undoLastMemoryReviewAction,
                                canActOnMedia = viewModel::canActOnMedia,
                                undoableRoundIds = memoryReviewUndoRounds,
                                onOpenVault = {
                                    viewModel.setVaultSessionFilter(null)
                                    openVault()
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        for (mapRoute in listOf(FlipYearRoutes.MAP, FlipYearRoutes.PHOTO_MAP)) {
                            composable(
                                route = mapRoute,
                                arguments = if (mapRoute == FlipYearRoutes.MAP) emptyList() else
                                    listOf(navArgument("photoId") { type = NavType.LongType })
                            ) { mapEntry ->
                                FootprintMapScreen(
                                    focusPhotoId = mapEntry.arguments?.getLong("photoId")?.takeIf { it > 0 },
                                    uiState = uiState,
                                    onCleanLocation = { spec -> launchCleanerSession(spec) },
                                    onKeepPhoto = { photo, fav -> viewModel.keepPhoto(photo, fav, fromCleanerSession = false) },
                                    onToggleFavorite = viewModel::toggleFavoritePhoto,
                                    onTrashPhoto = { photo -> viewModel.swipeTrashPhoto(photo, fromCleanerSession = false) },
                                    onRequestMediaLocationPermission = requestMediaAccess,
                                    onRetryScanDeviceMedia = viewModel::retryScanDeviceMedia,
                                    onTriggerGpsBackfill = { forceRescan ->
                                        viewModel.startFullGpsBackfill(
                                            notifyResult = forceRescan,
                                            forceRescan = forceRescan
                                        )
                                    },
                                    onBatchManualLocation = { photos, name, lat, lon, writeExif ->
                                        launchWriteIfNeeded(
                                            viewModel.requestBatchManualLocation(photos, name, lat, lon, writeExif)
                                        )
                                    },
                                    onBatchSameDayLocation = { matches, writeExif ->
                                        launchWriteIfNeeded(
                                            viewModel.requestBatchSameDayLocation(matches, writeExif)
                                        )
                                    },
                                    onGeocodeLocation = viewModel::geocodeLocationQuery,
                                    onInferSmartLocations = viewModel::inferSmartLocations,
                                    onReverseGeocodeLocation = viewModel::reverseGeocodeCoordinates,
                                    onMediaFilterChanged = viewModel::setMediaFilter,
                                    onReturnToToday = openTodayFromAnywhere,
                                    onBack = if (mapRoute == FlipYearRoutes.PHOTO_MAP) ({ navController.popBackStack() }) else null
                                )
                            }
                        }

                        composable(FlipYearRoutes.VAULT) {
                            val vaultParentRoute = remember { navController.previousBackStackEntry?.destination?.route }
                            val vaultBackLabel = when {
                                vaultParentRoute == FlipYearRoutes.BOOKSHELF && isTodayOpen -> stringResource(R.string.nav_today)
                                vaultParentRoute == FlipYearRoutes.BOOKSHELF -> stringResource(R.string.back_parent_yearbook)
                                vaultParentRoute == FlipYearRoutes.GALLERY -> stringResource(R.string.back_parent_gallery)
                                vaultParentRoute == FlipYearRoutes.MAP || vaultParentRoute == FlipYearRoutes.PHOTO_MAP ->
                                    stringResource(R.string.back_parent_footprint)
                                vaultParentRoute?.startsWith("flipbook") == true -> stringResource(R.string.back_parent_calendar)
                                vaultParentRoute?.startsWith("arc_cleaner") == true -> stringResource(R.string.back_parent_cleaner)
                                vaultParentRoute?.startsWith("memory_review") == true -> stringResource(R.string.back_parent_memory_review)
                                else -> null
                            }
                            TrashVaultScreen(
                                backLabel = vaultBackLabel,
                                pendingSelectionIds = vaultSelection.mapTo(mutableSetOf()) { it.photoId },
                                uiState = uiState,
                                onRestorePhoto = viewModel::restoreFromVault,
                                canActOnMedia = viewModel::canActOnMedia,
                                onRestoreAll = { targets -> viewModel.restoreAllFromVault(targets) },
                                onConfirmPurgeTargets = confirmVaultPurgeTargets,
                                onClearSessionFilter = { viewModel.setVaultSessionFilter(null) },
                                onBrowseToOrganize = { navigateToTab(FlipYearRoutes.BOOKSHELF) },
                                onBack = { navController.popBackStack() },
                                recoveryCount = recoveryOperations.size,
                                onOpenRecovery = { showRecoveryDialog = true },
                                onActionDockHeightChanged = { vaultActionDockHeight = it }
                            )
                        }

                        composable(
                            route = FlipYearRoutes.FLIPBOOK,
                            arguments = listOf(
                                navArgument("year") { type = NavType.IntType },
                                navArgument("chapter") { type = NavType.IntType; defaultValue = -1 }
                            )
                        ) { entry ->
                            val year = entry.arguments?.getInt("year") ?: 2026
                            val chapterArg = entry.arguments?.getInt("chapter")?.takeIf { it in 1..12 }
                            val yearPhotos = remember(year, activePhotosByYear) {
                                activePhotosByYear[year].orEmpty()
                            }
                            var reading by remember { mutableStateOf<Pair<PhotoItemEntity, List<PhotoItemEntity>>?>(null) }
                            EditorialRoute(this) {
                            Box(Modifier.fillMaxSize()) {
                                if (chapterArg == null) {
                                    val summary = uiState.yearbooks.firstOrNull { it.year == year }
                                    val handedCoverId = editorialCoverHandoff.photoIdFor(year)
                                    val preferredCover = remember(handedCoverId, yearPhotos, summary?.coverPhoto?.id) {
                                        handedCoverId?.let { id -> yearPhotos.firstOrNull { it.id == id } }
                                            ?: summary?.coverPhoto
                                    }
                                    val contents = remember(year, yearPhotos, preferredCover?.id, uiState.timelineSortOrder) {
                                        buildIssueContents(year, yearPhotos, preferredCover, uiState.timelineSortOrder)
                                    }
                                    IssueContentsScreen(
                                        model = contents,
                                        onBack = { navController.popBackStack() },
                                        onOpenMonth = { m -> navController.navigate(FlipYearRoutes.chapter(year, m)) },
                                        onOpenPhoto = { photo, list -> reading = photo to list },
                                        onOpenMemoryReview = { navController.navigate(FlipYearRoutes.memoryReview(year)) },
                                    )
                                } else {
                                    val feature = remember(year, chapterArg, yearPhotos, uiState.timelineSortOrder) {
                                        buildMonthFeature(year, chapterArg, yearPhotos, uiState.timelineSortOrder)
                                    }
                                    val noticeRes = monthCleanupNotice
                                        ?.takeIf { it.entryId == entry.id && it.month == chapterArg }?.message
                                    MonthFeatureScreen(
                                        model = feature,
                                        onBack = {
                                            val prev = navController.previousBackStackEntry
                                            val prevIsContents = prev?.destination?.route == FlipYearRoutes.FLIPBOOK &&
                                                prev.arguments?.getInt("year") == year &&
                                                (prev.arguments?.getInt("chapter") ?: -1) !in 1..12
                                            navController.popBackStack()
                                            if (!prevIsContents) navController.navigate(FlipYearRoutes.flipbook(year))
                                        },
                                        onOpenPhoto = { photo, list -> reading = photo to list },
                                        onStartMonthCleanup = {
                                            openCalendarMonthCleanup(
                                                CleanerSessionSpec(
                                                    title = "整理 ${year}年${monthChineseName(chapterArg)}",
                                                    source = CleanerEntrySource.FLIPBOOK,
                                                    year = year,
                                                    month = chapterArg,
                                                    includeReviewed = false
                                                ),
                                                null
                                            )
                                        },
                                        onTrashSelection = { photos ->
                                            if (viewModel.canActOnSelection(photos, photos.size)) viewModel.bulkTrashPhotos(photos)
                                        },
                                        onKeepSelection = { photos ->
                                            if (viewModel.canActOnSelection(photos, photos.size)) viewModel.bulkKeepPhotos(photos)
                                        },
                                        onFavoriteSelection = { photos ->
                                            if (viewModel.canActOnSelection(photos, photos.size)) viewModel.bulkKeepPhotos(photos, markFavorite = true)
                                        },
                                        canActOnSelection = { photos ->
                                            viewModel.canActOnSelection(photos, photos.size)
                                        },
                                        notice = noticeRes?.let { stringResource(it) },
                                        onSelectMonth = { targetMonth ->
                                            navController.popBackStack()
                                            navController.navigate(FlipYearRoutes.chapter(year, targetMonth))
                                        }
                                    )
                                }
                                reading?.let { (photo, list) ->
                                    EditorialPhotoReader(
                                        photo = photo,
                                        photos = list,
                                        state = uiState,
                                        groups = uiState.similarityGroups,
                                        navigation = editorial(CleanerEntrySource.FLIPBOOK_COMPARE),
                                        onSettled = {},
                                        onDismiss = { reading = null },
                                        onKeep = { p, fav -> viewModel.keepPhoto(p, fav, fromCleanerSession = false) },
                                        onTrash = { p -> viewModel.swipeTrashPhoto(p, fromCleanerSession = false) },
                                        onToggleFavorite = viewModel::toggleFavoritePhoto
                                    )
                                }
                            }
                            }
                        }

                        composable(
                            route = FlipYearRoutes.CLEANER,
                            arguments = listOf(
                                navArgument("year") { type = NavType.IntType; defaultValue = -1 },
                                navArgument("month") { type = NavType.IntType; defaultValue = -1 },
                                navArgument("day") { type = NavType.IntType; defaultValue = -1 },
                                navArgument("location") { type = NavType.StringType; defaultValue = "" },
                                navArgument("includeReviewed") { type = NavType.BoolType; defaultValue = false },
                                navArgument("source") { type = NavType.StringType; defaultValue = CleanerEntrySource.BOOKSHELF.routeKey },
                                navArgument("custom") { type = NavType.BoolType; defaultValue = false },
                                navArgument("sessionId") { type = NavType.StringType; defaultValue = "" },
                                navArgument("monthStartCard") { type = NavType.StringType; defaultValue = "" }
                            )
                        ) { entry ->
                            val yearArg = entry.arguments?.getInt("year")?.takeIf { it > 0 }
                            val monthArg = entry.arguments?.getInt("month")?.takeIf { it in 1..12 }
                            val dayArg = entry.arguments?.getInt("day")?.takeIf { it in 1..31 }
                            val locArg = entry.arguments?.getString("location")?.takeIf { it.isNotBlank() }
                            val includeReviewed = entry.arguments?.getBoolean("includeReviewed") ?: false
                            val entrySource = CleanerEntrySource.fromRouteKey(entry.arguments?.getString("source"))
                            val isCustomSession = entry.arguments?.getBoolean("custom") ?: false
                            val cleanerSessionId = entry.arguments?.getString("sessionId").orEmpty()
                            val visitAnchor = entry.arguments?.getString("monthStartCard")
                                ?.takeIf { it.isNotEmpty() && entrySource == CleanerEntrySource.FLIPBOOK &&
                                    yearArg != null && monthArg != null && dayArg == null }
                            val openedAtMillis = rememberSaveable { System.currentTimeMillis() }
                            val activeCleanerSession = uiState.activeCleanerSession?.takeIf { session ->
                                val entity = session.entity
                                entity.sessionId == cleanerSessionId &&
                                    entity.year == yearArg &&
                                    entity.month == monthArg &&
                                    entity.day == dayArg &&
                                    entity.locationKey == locArg &&
                                    entity.includeReviewed == includeReviewed &&
                                    entity.isCustom == isCustomSession
                            }
                            val persistedCustomSession = activeCleanerSession?.takeIf { it.entity.isCustom }?.let { session ->
                                CustomCleanerSession(
                                    title = session.title,
                                    photoIds = session.entity.customPhotoIds,
                                    includeReviewed = session.entity.includeReviewed
                                )
                            }
                            val customSession = if (isCustomSession) {
                                persistedCustomSession ?: uiState.customCleanerSession
                            } else {
                                null
                            }

                            var haveLoadedMonthSession by rememberSaveable(cleanerSessionId) { mutableStateOf(false) }
                            LaunchedEffect(activeCleanerSession?.sessionId) {
                                if (activeCleanerSession != null) haveLoadedMonthSession = true
                            }
                            val awaitingMonthSession = cleanerSessionId.isNotEmpty() && yearArg != null &&
                                monthArg != null && dayArg == null && entrySource == CleanerEntrySource.FLIPBOOK &&
                                activeCleanerSession == null && (!haveLoadedMonthSession || uiState.isLoading)

                            val rawQueue = remember(
                                yearArg,
                                monthArg,
                                locArg,
                                includeReviewed,
                                customSession,
                                entrySource,
                                uiState.allAccessiblePhotos,
                                uiState.inaccessibleBurstGroupIds,
                                uiState.timelineSortOrder
                            ) {
                                if (isCustomSession && customSession == null) {
                                    emptyList()
                                } else {
                                    viewModel.buildArcQueue(
                                        year = yearArg,
                                        month = monthArg,
                                        locationName = locArg,
                                        includeReviewed = customSession?.includeReviewed ?: includeReviewed,
                                        state = uiState,
                                        perPhoto = entrySource.perPhoto,
                                        customPhotoIds = customSession?.photoIds
                                    )
                                }
                            }
                            val queue = remember(rawQueue, activeCleanerSession?.cards, visitAnchor, awaitingMonthSession) {
                                if (awaitingMonthSession) emptyList() else activeCleanerSession?.let { session ->
                                    val visitOrder = rotateMonthCleanupAt(session.cards, visitAnchor) { it.cardKey }
                                    restoreCleanerQueueOrder(session.copy(cards = visitOrder), rawQueue)
                                } ?: rawQueue
                            }
                            val pendingSessionPhotoIds = remember(
                                activeCleanerSession?.entity,
                                activeCleanerSession?.cards,
                                uiState.allPhotos
                            ) {
                                val session = activeCleanerSession ?: return@remember emptySet()
                                if (!session.entity.isCustom) return@remember emptySet()
                                val pendingKeys = session.cards.filterNot { it.processed }
                                    .mapTo(HashSet()) { it.cardKey }
                                val photosById = uiState.allPhotos.associateBy { it.id }
                                session.entity.customPhotoIds.filterTo(HashSet()) { id ->
                                    val row = photosById[id]
                                    val singleKey = "single_$id"
                                    singleKey in pendingKeys ||
                                        (row?.burstGroupId?.takeUnless { row.isVideo }
                                            ?.let { "burst_$it" in pendingKeys } == true)
                                }
                            }
                            val missingFrozenBurstMember = remember(
                                activeCleanerSession?.entity,
                                activeCleanerSession?.cards,
                                uiState.allPhotos
                            ) {
                                val session = activeCleanerSession ?: return@remember false
                                val hasPendingBurst = session.cards.any {
                                    !it.processed && it.cardKey.startsWith("burst_")
                                }
                                hasPendingBurst && session.entity.customPhotoIds.any { id ->
                                    uiState.allPhotos.none { it.id == id }
                                }
                            }
                            val waitingForMedia = remember(queue, activeCleanerSession?.cards, pendingSessionPhotoIds, missingFrozenBurstMember, awaitingMonthSession) {
                                val availableKeys = queue.mapTo(HashSet()) { it.stableKey }
                                val availableIds = cleanupQueuePhotoIds(queue)
                                awaitingMonthSession || activeCleanerSession?.cards.orEmpty().any { !it.processed && it.cardKey !in availableKeys } ||
                                    pendingSessionPhotoIds.any { it !in availableIds } ||
                                    missingFrozenBurstMember
                            }
                            DisposableEffect(cleanerSessionId) {
                                if (cleanerSessionId.isNotEmpty()) viewModel.bindCleanerSession(cleanerSessionId)
                                onDispose {
                                    if (cleanerSessionId.isNotEmpty()) viewModel.unbindCleanerSession(cleanerSessionId)
                                }
                            }

                            val headerTitle = when {
                                activeCleanerSession != null -> activeCleanerSession.title
                                customSession != null -> customSession.title
                                locArg == UNLOCATED_LOCATION_KEY -> "清理无定位媒体"
                                locArg != null -> "清理足迹 · $locArg"
                                yearArg != null && monthArg != null -> "整理 ${yearArg}年${monthChineseName(monthArg)}"
                                yearArg != null -> if (includeReviewed) "重温 ${yearArg}年影集" else "整理 ${yearArg}年影集"
                                else -> stringResource(R.string.cleaner_generic_title)
                            }

                            // Cover candidates for the completion回流闭环: the treasured
                            // photos of this session's year/month scope, most recent first.
                            val yearCoverCandidates = remember(uiState.allPhotos, yearArg, monthArg) {
                                if (yearArg == null) {
                                    emptyList()
                                } else {
                                    uiState.allPhotos
                                        .filter {
                                            it.isFavorite && !it.isVideo &&
                                                it.photoStatus != PhotoStatus.TRASHED &&
                                                it.year == yearArg && (monthArg == null || it.month == monthArg)
                                        }
                                        .sortedByDescending { it.favoritedAtMillis ?: it.takenAtMillis }
                                        .take(12)
                                }
                            }

                            ArcCleanerScreen(
                                title = headerTitle,
                                monthNumber = monthArg,
                                yearNumber = yearArg,
                                initialFocusDay = dayArg,
                                includeReviewed = includeReviewed,
                                entrySource = entrySource,
                                timelineSortOrder = uiState.timelineSortOrder,
                                shakeUndoEnabled = userPreferences.shakeUndoEnabled,
                                yearCoverCandidates = yearCoverCandidates,
                                onSelectYearbookCover = { photo ->
                                    viewModel.saveYearbookCover(
                                        year = yearArg ?: photo.year,
                                        mode = YearbookCoverMode.SINGLE_CUSTOM,
                                        selectedPhotoIds = listOf(photo.id),
                                        intervalSeconds = 6
                                    )
                                },
                                queue = queue,
                                undoStackDepth = uiState.cleanerSessionUndoDepth,
                                existingAlbums = uiState.galleryIndex.existingAlbums,
                                availableYears = uiState.yearbooks.map { it.year }
                                    .distinct()
                                    .sortedDescending()
                                    .ifEmpty { listOf(java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)) },
                                onBack = {
                                    if (isCustomSession) viewModel.clearCustomCleanerSession()
                                    if (navController.popBackStack() && cleanerSessionId.isNotEmpty()) {
                                        val returningTo = navController.currentBackStackEntry
                                        // The calendar has its own month CTA. Decide where to show
                                        // the hint from the visible destination, not cleaner arguments.
                                        if (!entrySource.perPhoto && returningTo != null && returningTo.destination.route != FlipYearRoutes.BOOKSHELF &&
                                            returningTo.destination.route != FlipYearRoutes.FLIPBOOK) {
                                            cleanerLaunchScope.launch {
                                                val session = viewModel.cleanupPausedAfter(cleanerSessionId, openedAtMillis)
                                                if (session != null && navController.currentBackStackEntry?.id == returningTo.id) {
                                                    cleanupResumeHint = returningTo.id to session
                                                }
                                            }
                                        }
                                    }
                                },
                                onOpenVaultForSession = { sessionTrashedIds ->
                                    if (isCustomSession) viewModel.clearCustomCleanerSession()
                                    viewModel.setVaultSessionFilter(sessionTrashedIds)
                                    openVault()
                                },
                                onOpenTreasureGallery = { year, month ->
                                    if (isCustomSession) viewModel.clearCustomCleanerSession()
                                    viewModel.requestTreasureGalleryView(year, month)
                                    navigateToTabDiscardingIntermediates(FlipYearRoutes.GALLERY)
                                },
                                cleanerMutationRejection = uiState.pendingCleanerMutationRejection,
                                onConsumeCleanerMutationRejection = viewModel::consumeCleanerMutationRejection,
                                cleanerSessionUndoNotice = uiState.pendingCleanerSessionUndoNotice,
                                onConsumeCleanerSessionUndoNotice = viewModel::consumeCleanerSessionUndoNotice,
                                cleanerSessionId = cleanerSessionId,
                                onKeepPhoto = { photo, fav, done ->
                                    viewModel.keepPhoto(photo, fav, fromCleanerSession = true, onCompleted = done)
                                },
                                onToggleFavorite = viewModel::toggleFavoritePhoto,
                                lightboxPhotoStateSource = uiState.allPhotos,
                                restoredSession = activeCleanerSession,
                                canPersistCompletion = !uiState.isLoading && cleanerSessionId.isNotEmpty() && !waitingForMedia,
                                waitingForMedia = waitingForMedia,
                                canActOnMedia = viewModel::canActOnMedia,
                                onSessionDecision = { record ->
                                    if (cleanerSessionId.isNotEmpty()) {
                                        viewModel.recordCleanerSessionDecision(
                                            sessionId = cleanerSessionId,
                                            cardKey = record.cardKey,
                                            keptDelta = record.keptDelta,
                                            favoritedDelta = record.treasuredKeptDelta,
                                            trashedDelta = record.trashedIds.size,
                                            trashedBytesDelta = record.trashedBytes,
                                            trashedPhotoIds = record.trashedIds
                                        )
                                    }
                                },
                                onSessionDecisionRollback = { record ->
                                    if (cleanerSessionId.isNotEmpty()) {
                                        viewModel.rollbackCleanerSessionDecision(
                                            sessionId = cleanerSessionId,
                                            cardKey = record.cardKey,
                                            keptDelta = record.keptDelta,
                                            favoritedDelta = record.treasuredKeptDelta,
                                            trashedDelta = record.trashedIds.size,
                                            trashedBytesDelta = record.trashedBytes,
                                            trashedPhotoIds = record.trashedIds
                                        )
                                    }
                                },
                                onSessionDecisionReplace = { superseded, record ->
                                    if (cleanerSessionId.isNotEmpty()) {
                                        viewModel.replaceCleanerSessionDecision(
                                            sessionId = cleanerSessionId,
                                            supersededCardKey = superseded.cardKey,
                                            supersededKeptDelta = superseded.keptDelta,
                                            supersededFavoritedDelta = superseded.treasuredKeptDelta,
                                            supersededTrashedDelta = superseded.trashedIds.size,
                                            supersededTrashedBytesDelta = superseded.trashedBytes,
                                            supersededTrashedPhotoIds = superseded.trashedIds,
                                            cardKey = record.cardKey,
                                            keptDelta = record.keptDelta,
                                            favoritedDelta = record.treasuredKeptDelta,
                                            trashedDelta = record.trashedIds.size,
                                            trashedBytesDelta = record.trashedBytes,
                                            trashedPhotoIds = record.trashedIds
                                        )
                                    }
                                },
                                onSessionCompleted = {
                                    if (cleanerSessionId.isNotEmpty()) viewModel.completeCleanerSession(cleanerSessionId)
                                },
                                onTrashPhoto = { photo, done ->
                                    viewModel.swipeTrashPhoto(photo, fromCleanerSession = true, onCompleted = done)
                                },
                                onKeepEntireStack = { stack, fav, done ->
                                    viewModel.keepEntireBurstStack(stack, fav, fromCleanerSession = true, onCompleted = done)
                                },
                                onKeepBestInStack = { stack, chosen, done ->
                                    viewModel.keepBestAndTrashStackOthers(stack, chosen, fromCleanerSession = true, onCompleted = done)
                                },
                                onKeepBestInStackSelection = { stack, chosen, targetIds, done ->
                                    viewModel.keepBestAndTrashStackOthers(
                                        stack = stack,
                                        chosenBest = chosen,
                                        explicitTrashIds = targetIds,
                                        fromCleanerSession = true,
                                        onCompleted = done
                                    )
                                },
                                onTrashEntireStack = { stack, done ->
                                    viewModel.trashEntireStack(stack, fromCleanerSession = true, onCompleted = done)
                                },
                                onAssignPhotosToAlbum = { photos, cardKey, albumName, targetYear, targetMonth, done ->
                                    viewModel.assignCleanerPhotosToAlbum(
                                        photos = photos,
                                        cardKey = cardKey,
                                        targetAlbumName = albumName,
                                        targetYear = targetYear,
                                        targetMonth = targetMonth,
                                        onCompleted = done
                                    )
                                },
                                onSelectBestInStack = viewModel::selectBestInStack,
                                onUndoSession = { triggeredByShake ->
                                    viewModel.undoCleanerSessionAction(triggeredByShake = triggeredByShake)
                                }
                            )
                        }
                    }
                    }
                    }

                    // Live Batch Task Progress Pill (compression / EXIF GPS write)
                    androidx.compose.animation.AnimatedVisibility(
                        visible = uiState.batchTaskMessage != null,
                        enter = fadeIn(LocalMotion.current.fadeInSpec()) + slideInVertically(LocalMotion.current.settleSpec()) { -it },
                        exit = fadeOut(LocalMotion.current.fadeOutSpec()) + slideOutVertically(LocalMotion.current.fadeOutSpec()) { -it },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(top = 12.dp, start = 20.dp, end = 20.dp)
                            .testTag("batch_task_progress_pill")
                    ) {
                        uiState.batchTaskMessage?.let { taskMsg ->
                            DecoPosterPanel(
                                radius = 3.dp,
                                shadowElevation = 12.dp,
                                modifier = Modifier.widthIn(min = 220.dp, max = 340.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            color = DecoGold,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = taskMsg,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = DecoInkOnGround,
                                            maxLines = 1
                                        )
                                    }
                                    if (uiState.batchTaskTotal > 0) {
                                        val fraction = (uiState.batchTaskProcessed.toFloat() / uiState.batchTaskTotal.toFloat())
                                            .coerceIn(0f, 1f)
                                        LinearProgressIndicator(
                                            progress = { fraction },
                                            color = DecoGold,
                                            trackColor = DecoGold.copy(alpha = 0.16f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(3.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                        )
                                    }
                                }
                            }
                        }
                    }

                }
                }

                if (showRecoveryDialog) {
                    com.example.ui.components.MediaRecoveryDialog(
                        operations = recoveryOperations,
                        onAcknowledge = viewModel::acknowledgeRecoveryOperation,
                        onDismiss = { showRecoveryDialog = false }
                    )
                }

                cleanerScopeReview?.let { review ->
                    val explicitScopeConditions = buildList {
                        review.spec.year?.let { add("${it}年") }
                        review.spec.month?.let { add("${it}月") }
                        review.spec.day?.let { add("${it}日") }
                        review.spec.locationKey?.let { add(if (it == UNLOCATED_LOCATION_KEY) "未定位" else it) }
                    }
                    val sourceRes = when (review.spec.source) {
                        CleanerEntrySource.BOOKSHELF -> R.string.cleanup_scope_source_bookshelf
                        CleanerEntrySource.GALLERY, CleanerEntrySource.GALLERY_COMPARE -> R.string.cleanup_scope_source_gallery
                        CleanerEntrySource.FLIPBOOK, CleanerEntrySource.FLIPBOOK_COMPARE -> R.string.cleanup_scope_source_flipbook
                        CleanerEntrySource.MAP -> R.string.cleanup_scope_source_map
                    }
                    val accessRes = when (uiState.mediaAccessLevel) {
                        MediaAccessLevel.NONE -> R.string.cleanup_scope_access_none
                        MediaAccessLevel.PARTIAL -> R.string.cleanup_scope_access_partial
                        MediaAccessLevel.FULL -> R.string.cleanup_scope_access_full
                    }
                    val scopeCanConfirm = review.queue.isNotEmpty() &&
                        review.missingCustomPhotoIds.isEmpty() &&
                        review.inaccessibleScopeCount == 0 &&
                        !uiState.isLoading && !uiState.isScanningDevice
                    val dismissScopeReview = { cleanerScopeReview = null }
                    DecoBottomDrawer(
                        onDismiss = dismissScopeReview,
                        modifier = Modifier.testTag("cleanup_scope_review_drawer")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                                .padding(horizontal = 20.dp).padding(bottom = 16.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DecoSheetHeading(
                                stringResource(R.string.cleanup_scope_review_title),
                                DecoInkOnGround,
                                dismissScopeReview
                            )
                            Text(
                                stringResource(
                                    R.string.cleanup_scope_review_source,
                                    stringResource(sourceRes),
                                    review.spec.title
                                ),
                                style = DecoType.Control,
                                color = DecoInkOnGround
                            )
                            if (explicitScopeConditions.isNotEmpty()) {
                                Text(
                                    stringResource(
                                        R.string.cleanup_scope_review_conditions,
                                        explicitScopeConditions.joinToString(" · ")
                                    ),
                                    style = DecoType.Meta,
                                    color = DecoInkOnGround.copy(alpha = 0.78f)
                                )
                            }
                            Text(
                                stringResource(
                                    if (review.spec.source.perPhoto) R.string.caption_review_count
                                    else R.string.cleanup_scope_review_count,
                                    review.snapshot.photoIds.size,
                                    review.snapshot.cardKeys.size
                                ),
                                style = DecoType.Meta,
                                color = DecoInkOnGround.copy(alpha = 0.78f)
                            )
                            Text(
                                stringResource(
                                    R.string.cleanup_scope_review_context,
                                    uiState.mediaFilter.label,
                                    stringResource(accessRes)
                                ),
                                style = DecoType.Meta,
                                color = DecoInkOnGround.copy(alpha = 0.72f)
                            )
                            if (review.changed) {
                                Text(
                                    stringResource(R.string.cleanup_scope_review_changed),
                                    style = DecoType.Meta,
                                    color = DecoVermInk
                                )
                            }
                            if (review.missingCustomPhotoIds.isNotEmpty()) {
                                Text(
                                    stringResource(
                                        R.string.cleanup_scope_review_unavailable,
                                        review.missingCustomPhotoIds.size
                                    ),
                                    style = DecoType.Meta,
                                    color = DecoVermInk
                                )
                            }
                            if (review.inaccessibleScopeCount > 0) {
                                Text(
                                    stringResource(
                                        R.string.cleanup_scope_review_scope_inaccessible,
                                        review.inaccessibleScopeCount
                                    ),
                                    style = DecoType.Meta,
                                    color = DecoVermInk
                                )
                            }
                            if (review.validationFailed) {
                                Text(
                                    stringResource(R.string.cleanup_scope_review_validation_failed),
                                    style = DecoType.Meta,
                                    color = DecoVermInk
                                )
                            }
                            if (uiState.isLoading || uiState.isScanningDevice) {
                                Text(
                                    stringResource(R.string.cleanup_scope_review_waiting),
                                    style = DecoType.Meta,
                                    color = DecoInkOnGround.copy(alpha = 0.72f)
                                )
                            }
                            if (review.queue.isEmpty()) {
                                Text(
                                    stringResource(R.string.cleanup_scope_review_empty),
                                    style = DecoType.Meta,
                                    color = DecoInkOnGround.copy(alpha = 0.72f)
                                )
                            }
                            Surface(
                                onClick = { if (scopeCanConfirm) confirmCleanerScope(review) },
                                enabled = scopeCanConfirm,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .testTag("cleanup_scope_review_confirm"),
                                shape = RoundedCornerShape(3.dp),
                                color = if (scopeCanConfirm) DecoGold else DecoGold.copy(alpha = 0.32f),
                                contentColor = DecoMat
                            ) {
                                Box(
                                    Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        stringResource(R.string.cleanup_scope_review_confirm),
                                        style = DecoType.Control
                                    )
                                }
                            }
                            TextButton(
                                onClick = dismissScopeReview,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .testTag("cleanup_scope_review_cancel")
                            ) {
                                Text(
                                    stringResource(R.string.cleanup_scope_review_cancel),
                                    style = DecoType.Control,
                                    color = DecoInkOnGround
                                )
                            }
                        }
                    }
                }

                cleanerSessionConflict?.let { conflict ->
                    val requestedSpec = conflict.first
                    val activeSession = conflict.second
                    val calendarRequest = monthCleanupConflict?.takeIf { it.request === conflict }
                    val dismissConflict = {
                        cleanerSessionConflict = null
                        monthCleanupConflict = null
                    }
                    DecoBottomDrawer(
                        onDismiss = dismissConflict,
                        modifier = Modifier.testTag("cleanup_conflict_drawer")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                                .padding(horizontal = 20.dp).padding(bottom = 16.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DecoSheetHeading(stringResource(R.string.cleanup_conflict_title), DecoInkOnGround, dismissConflict)
                            Text(
                                stringResource(R.string.cleanup_conflict_remaining, activeSession.title, activeSession.remainingCount),
                                style = DecoType.Control, color = DecoInkOnGround
                            )
                            Surface(
                                onClick = {
                                    dismissConflict()
                                    openCleanerAfterDrawer(activeSession)
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .testTag("cleaner_conflict_continue_button"),
                                shape = RoundedCornerShape(3.dp), color = DecoGold, contentColor = DecoMat
                            ) {
                                Box(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
                                    Text(stringResource(R.string.cleanup_resume_action), style = DecoType.Control)
                                }
                            }
                                TextButton(
                                onClick = {
                                    dismissConflict()
                                    if (calendarRequest != null) {
                                        openCalendarMonthCleanup(requestedSpec, calendarRequest.focusDay, activeSession.sessionId)
                                    } else restartConfirmedCleanerScope(requestedSpec)
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .testTag("cleaner_conflict_restart_button")
                            ) {
                                Text(stringResource(R.string.cleanup_conflict_replace), style = DecoType.Control, color = DecoVermInk)
                            }
                        }
                    }
                }

                // Truly floating pill bar overlaid directly above full-bleed content (zero opaque dock background)
                AnimatedVisibility(
                    visible = dockVisible,
                    enter = LocalMotion.current.chipEnter(),
                    exit = LocalMotion.current.chipExit(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        // 画报底座：导航条区域以 DecoGroundDeep 纯色填充（不再透出滚动内容），
                        // 与 dock 纵向渐变终点无缝衔接为一整块 footer
                        .background(DecoGroundDeep)
                        .navigationBarsPadding()
                ) {
                    FloatingGalleryDock(
                        tabs = tabs,
                        currentRoute = currentRoute,
                        stackLabel = compactDock,
                        slotHeight = dockSlotHeight,
                        onSelectTab = navigateToTab,
                        onTopEdgeMeasured = { dockTopYPx.value = it }
                    )
                }

                // Today editorial issue hosted over Yearbook: opens immediately when DefaultStartTab.TODAY
                // is configured and folds smoothly into the daily-issue seal beside Settings when closed.
                TodayYearbookMorphOverlay(
                    isOpen = isTodayOpen,
                    isHostRouteActive = currentRoute == FlipYearRoutes.BOOKSHELF,
                    suppressNextTransition = suppressTodayMorph,
                    onTransitionSuppressedConsumed = { suppressTodayMorph = false },
                    dayOfMonth = todayCalendarDay.day,
                    showUnreadDot = todayHasUnread,
                    anchorState = todayAnchorState,
                    onMorphVisibilityChanged = { isTodayOverlayVisible = it },
                    modifier = Modifier.zIndex(30f)
                ) {
                    CompositionLocalProvider(
                        LocalFloatingDockInset provides 0.dp,
                        LocalDockTopYPx provides Float.NaN
                    ) {
                        todaySaveableStateHolder.SaveableStateProvider("today_issue_overlay") {
                            TodayScreen(
                                uiState = uiState,
                                onOpenMemory = { photo ->
                                    navController.navigate(
                                        FlipYearRoutes.memoryReview(
                                            autoMode = MemoryReviewMode.ON_THIS_DAY,
                                            focusPhotoId = photo.id,
                                            launchToken = System.currentTimeMillis()
                                        )
                                    )
                                },
                                onOpenReunionPhoto = { photo ->
                                    navController.navigate(
                                        FlipYearRoutes.memoryReview(
                                            autoMode = MemoryReviewMode.RANDOM,
                                            focusPhotoId = photo.id,
                                            launchToken = System.currentTimeMillis()
                                        )
                                    )
                                },
                                onOpenCuratedPhotos = { pool, photo ->
                                    navController.navigate(
                                        FlipYearRoutes.memoryReview(
                                            autoMode = MemoryReviewMode.RANDOM,
                                            focusPhotoId = photo.id,
                                            curatedPhotoIds = pool.map { it.id },
                                            launchToken = System.currentTimeMillis()
                                        )
                                    )
                                },
                                onOpenMonth = { year, month -> navController.navigate(FlipYearRoutes.chapter(year, month)) },
                                onOpenYearbook = closeTodayToBookshelf,
                                onCloseToYearbook = closeTodayToBookshelf,
                                onOpenYearbookForYear = { year -> navController.navigate(FlipYearRoutes.flipbook(year)) },
                                onTrash = viewModel::bulkTrashPhotos,
                                onKeep = { viewModel.bulkKeepPhotos(it) },
                                onRequestMediaPermission = requestMediaAccess,
                                onRetryScan = viewModel::retryScanDeviceMedia,
                                loadImpressions = viewModel::loadTodayImpressions,
                                onRecordImpressions = viewModel::recordTodayImpressions,
                                focusPhotoId = todayFocusPhotoId,
                                onFocusConsumed = { todayFocusPhotoId = null },
                                onOpenVault = {
                                    viewModel.setVaultSessionFilter(null)
                                    openVault()
                                },
                                onUndoTidy = { viewModel.undoLastAction() },
                                onToggleFavorite = { photo, favorite ->
                                    viewModel.toggleFavoritePhoto(photo, favorite)
                                },
                                onOpenSettings = { showTodaySettingsSheet = true },
                                onOpenGallery = { photo ->
                                    showTodayPhotoContext(photo)
                                    leaveTodayForTab(FlipYearRoutes.GALLERY)
                                },
                                onOpenMap = { photo ->
                                    showTodayPhotoContext(photo)
                                    leaveTodayForTab(FlipYearRoutes.MAP)
                                },
                                onZenModeChanged = { isTodayZenMode = it }
                            )
                        }
                    }
                }

                // True full-screen edge-to-edge overlay layer (e.g. PhotoDetailLightbox) inside
                // MainActivity's window so system bars, cutouts, and bottom docks never clip.
                FullScreenOverlayLayer(host = fullScreenOverlayHost)

                // Stage 1.4: Bottom Material 3 Snackbar positioned above the Floating Gallery Dock;
                // while a full-screen lightbox is open, lift it above the detail action rail instead.
                // Each message carries its own bound UndoSnapshot and explicit undo copy (>=4s).
                val isFullScreenOverlayVisible = fullScreenOverlayHost.entries.isNotEmpty()
                val isOnboardingVisible = !hasSeenOnboarding && !uiState.isLoading
                val snackbarBottomPadding = when {
                    isFullScreenOverlayVisible -> 152.dp
                    isTodayOverlayVisible -> 16.dp
                    currentRoute == FlipYearRoutes.VAULT && vaultActionDockHeight > 0.dp ->
                        floatingDockInset + vaultActionDockHeight + 22.dp
                    dockVisible -> floatingDockInset + 2.dp
                    isGallerySelectionMode -> 92.dp
                    else -> 16.dp
                }
                val resumeHint = cleanupResumeHint?.takeIf { it.first == destinationId }?.second
                    ?.takeIf { snapshot -> resumableCleanup?.sessionId == snapshot.sessionId }
                // 审稿台底部是三枚印，后台通知（如智能标签索引完成）不压上去；整理结束后再说。
                val onReviewDesk = currentRoute == FlipYearRoutes.CLEANER
                val regularFeedback = uiState.snackbarMessage?.takeIf {
                    (!isFullScreenOverlayVisible || it.visibleOverMedia) && !(onReviewDesk && !it.visibleOverMedia)
                }
                val resumeFeedback = resumeHint?.takeIf {
                    currentRoute != FlipYearRoutes.FLIPBOOK && regularFeedback == null &&
                        !isFullScreenOverlayVisible && !isGallerySelectionMode && cleanerSessionConflict == null
                }
                AnimatedVisibility(
                    visible = (regularFeedback != null || resumeFeedback != null) &&
                        uiState.batchTaskMessage == null && !isOnboardingVisible,
                    enter = LocalMotion.current.chipEnter(),
                    exit = LocalMotion.current.chipExit(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(start = 16.dp, end = 16.dp, bottom = snackbarBottomPadding)
                        .widthIn(max = 460.dp)
                        .zIndex(101f)
                        .testTag("bottom_feedback_snackbar")
                ) {
                    if (resumeFeedback != null) {
                        Snackbar(
                            modifier = Modifier.testTag("cleanup_resume_hint"),
                            shape = RoundedCornerShape(3.dp),
                            containerColor = DecoMat,
                            contentColor = DecoInkOnGround,
                            action = {
                                TextButton(
                                    onClick = {
                                        resumableCleanup?.let(::openCleanerSession)
                                    },
                                    modifier = Modifier.testTag("cleanup_resume_hint_action")
                                ) {
                                    Text(stringResource(R.string.cleanup_resume_action), style = DecoType.Control, color = DecoGold)
                                }
                            }
                        ) {
                            Text(stringResource(R.string.cleanup_resume_hint, resumeFeedback.remainingCount),
                                style = DecoType.Meta, color = DecoInkOnGround)
                        }
                    }
                    regularFeedback?.let { snack ->
                        Snackbar(
                            shape = RoundedCornerShape(3.dp),
                            containerColor = DecoMat,
                            contentColor = DecoInkOnGround,
                            actionContentColor = DecoVermInk,
                            action = snack.undoSnapshot?.let { boundSnapshot ->
                                {
                                    TextButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            viewModel.undoBySnapshot(boundSnapshot)
                                        },
                                        modifier = Modifier.testTag("banner_undo_button")
                                    ) {
                                        Text(
                                            text = snack.undoLabel ?: stringResource(R.string.action_undo),
                                            style = DecoType.Control,
                                            color = DecoVermInk,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            },
                        ) {
                            Text(
                                text = snack.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = DecoInkOnGround,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clickable { viewModel.dismissBanner() }
                            )
                        }
                    }
                }


                // Stage 4: One-time skippable gesture guide shown once on first launch
                if (isOnboardingVisible) {
                    Box(modifier = Modifier.fillMaxSize().zIndex(110f)) {
                        OnboardingGestureGuideOverlay(
                            onDismiss = { onboardingPrefs.markOnboardingGuideSeen() },
                            onRequestAccess = if (access.level == MediaAccessLevel.NONE) ({
                                onboardingPrefs.markOnboardingGuideSeen()
                                requestMediaAccess()
                            }) else null,
                            onTryDemo = if (access.level == MediaAccessLevel.NONE) ({
                                onboardingPrefs.markOnboardingGuideSeen()
                                viewModel.loadDemoArchive()
                                if (currentRoute != FlipYearRoutes.BOOKSHELF) {
                                    navigateToTabDiscardingIntermediates(FlipYearRoutes.BOOKSHELF)
                                }
                            }) else null
                        )
                    }
                }

                if (showTodaySettingsSheet) {
                    AppSettingsSheet(
                        preferences = userPreferences,
                        mediaAccessLevel = uiState.mediaAccessLevel,
                        totalImageCount = uiState.totalImageCount,
                        totalVideoCount = uiState.totalVideoCount,
                        isScanningDevice = uiState.isScanningDevice,
                        hasSamplePhotos = uiState.hasSamplePhotos,
                        onSelectTimelineSortOrder = { order ->
                            onSelectTimelineSortOrder(order)
                            viewModel.setTimelineSortOrder(order)
                        },
                        onToggleShakeUndo = onToggleShakeUndo,
                        onToggleCleanupStreak = onToggleCleanupStreak,
                        onToggleSmartTagIndexing = { enabled ->
                            onToggleSmartTagIndexing(enabled)
                            viewModel.applySmartTagIndexingEnabled(enabled)
                        },
                        onToggleOcrTextIndexing = { enabled ->
                            onToggleOcrTextIndexing(enabled)
                            viewModel.applyOcrTextIndexingEnabled(enabled)
                        },
                        loadPrivacyIndexSnapshot = viewModel::loadPrivacyIndexSnapshot,
                        onClearSmartTagIndex = viewModel::requestClearSmartTagIndexData,
                        onClearOcrTextIndex = viewModel::requestClearPhotoTextIndexData,
                        onOpenPrivateAlbum = { navController.navigate(FlipYearRoutes.PRIVATE_ALBUM) },
                        onSelectDefaultStartTab = onSelectDefaultStartTab,
                        onSelectGalleryGridDensity = onSelectGalleryGridDensity,
                        onSelectYearbookCoverStyle = { style ->
                            onSelectYearbookCoverStyle(style)
                            viewModel.setDefaultYearbookCoverStyle(style)
                        },
                        onSelectThemeMode = onSelectThemeMode,
                        onSelectDarkGround = onSelectDarkGround,
                        onSelectWidgetCornerStyle = onSelectWidgetCornerStyle,
                        onRescanDeviceMedia = rescanDeviceMedia,
                        onRequestMediaPermission = requestMediaAccess,
                        onRemoveDemoArchive = viewModel::removeDemoArchive,
                        onOpenSystemAppSettings = openSystemAppSettings,
                        onOpenRecovery = { showRecoveryDialog = true },
                        onOpenVault = {
                            viewModel.setVaultSessionFilter(null)
                            openVault()
                        },
                        recoveryCount = recoveryOperations.size,
                        deviceImageCount = uiState.allAccessiblePhotos.count { !it.isSample && !it.isVideo },
                        deviceVideoCount = uiState.allAccessiblePhotos.count { !it.isSample && it.isVideo },
                        onDismiss = { showTodaySettingsSheet = false }
                    )
                }
            }
        }
    }
    }
}
