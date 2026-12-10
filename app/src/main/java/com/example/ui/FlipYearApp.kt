package com.example.ui

import com.example.ui.domain.monthCleanupStartCard
import com.example.ui.domain.rotateMonthCleanupAt

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshotFlow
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
import com.example.ui.screens.gallery.GalleryPrintOrigins
import com.example.ui.screens.gallery.LocalGalleryPrintElement
import com.example.ui.screens.gallery.LocalGalleryPrintOrigins
import com.example.ui.screens.gallery.canShareGalleryPrint
import com.example.data.PhotoStatus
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
import com.example.ui.components.monthChineseName
import com.example.ui.screens.ArcCleanerScreen
import com.example.ui.screens.BookshelfScreen
import com.example.ui.screens.FlipbookScreen
import com.example.ui.screens.FootprintMapScreen
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.MemoryReviewScreen
import com.example.ui.screens.PrivateAlbumScreen
import com.example.ui.screens.TrashVaultScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.DefaultStartTab
import com.example.ui.theme.FlipbookDefaultView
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
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoGroundDeep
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
    const val BOOKSHELF = "bookshelf"
    const val GALLERY = "gallery"
    const val MAP = "footprint_map"
    const val VAULT = "trash_vault"
    const val PRIVATE_ALBUM = "private_album"
    const val MEMORY_REVIEW = "memory_review?reviewYear={reviewYear}"
    fun memoryReview(year: Int? = null) = if (year == null) "memory_review" else "memory_review?reviewYear=$year"
    const val FLIPBOOK = "flipbook/{year}"
    const val CLEANER = "arc_cleaner?year={year}&month={month}&day={day}&location={location}&includeReviewed={includeReviewed}&source={source}&custom={custom}&sessionId={sessionId}&monthStartCard={monthStartCard}"

    fun flipbook(year: Int) = "flipbook/$year"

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

private val TOP_LEVEL_ROUTE_ORDER = listOf(
    FlipYearRoutes.BOOKSHELF,
    FlipYearRoutes.GALLERY,
    FlipYearRoutes.MAP,
    FlipYearRoutes.VAULT
)

private val TOP_LEVEL_ROUTES = TOP_LEVEL_ROUTE_ORDER.toSet()

private fun topLevelRouteIndex(route: String?): Int = TOP_LEVEL_ROUTE_ORDER.indexOf(route)

private data class TopLevelTab(
    val route: String,
    val labelRes: Int,
    val iconKind: DecoIconKind,
    val testTag: String
)

private data class CleanerQueueSnapshot(
    val cardKeys: List<String>,
    val photoIds: Set<Long>
)

private data class CleanerScopeReview(
    val spec: CleanerSessionSpec,
    val queue: List<CleanupCardItem>,
    val snapshot: CleanerQueueSnapshot,
    val missingCustomPhotoIds: Set<Long>,
    val inaccessibleScopeCount: Int,
    val changed: Boolean = false,
    val replaceExisting: Boolean = false,
    val validationFailed: Boolean = false
)

private data class MonthCleanupNotice(val entryId: String, val month: Int, val message: Int)
private data class MonthCleanupConflict(
    val request: Pair<CleanerSessionSpec, ActiveCleanerSession>,
    val focusDay: Int?
)

private data class PendingMonthPosition(val entryId: String, val sessionId: String, val cardKey: String)

private data class PendingCleanerNavigation(
    val entryId: String,
    val accessEpoch: Long,
    val session: ActiveCleanerSession,
    val printPhotoId: Long? = null
)

private data class GalleryPrintFlight(val originEntryId: String, val sessionId: String, val photoId: Long) {
    val key: String get() = "gallery-cleaner-print:$sessionId:$photoId"
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun FlipYearApp(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    userPreferences: UserPreferences = UserPreferences(themeMode = themeMode),
    onSelectThemeMode: (AppThemeMode) -> Unit = {},
    onSelectTimelineSortOrder: (TimelineSortOrder) -> Unit = {},
    onToggleShowEmptyMonths: (Boolean) -> Unit = {},
    onSelectFlipbookDefaultView: (FlipbookDefaultView) -> Unit = {},
    onSelectDefaultStartTab: (DefaultStartTab) -> Unit = {},
    onSelectGalleryGridDensity: (GalleryGridDensity) -> Unit = {},
    onSelectYearbookCoverStyle: (YearbookCoverStyle) -> Unit = {},
    onToggleShakeUndo: (Boolean) -> Unit = {},
    onToggleCleanupStreak: (Boolean) -> Unit = {},
    onToggleSmartTagIndexing: (Boolean) -> Unit = {},
    onToggleOcrTextIndexing: (Boolean) -> Unit = {},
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

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionAndScan(silent = true)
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

    val initialStartDestination = remember { userPreferences.defaultStartTab.route }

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
            ),
            TopLevelTab(
                route = FlipYearRoutes.VAULT,
                labelRes = R.string.nav_vault,
                iconKind = DecoIconKind.VAULT,
                testTag = "nav_tab_vault"
            )
        )
    }

    val showTopLevelNav = currentRoute in TOP_LEVEL_ROUTES

    var isGallerySelectionMode by remember { mutableStateOf(false) }
    LaunchedEffect(currentRoute) {
        if (currentRoute != FlipYearRoutes.GALLERY) {
            isGallerySelectionMode = false
        }
    }

    val navigateToTab: (String) -> Unit = { route ->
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

    val navigateToTabDiscardingIntermediates: (String) -> Unit = { route ->
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = false
            }
            launchSingleTop = true
            restoreState = false
        }
    }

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
    val galleryPrintOrigins = remember(access.epoch) { GalleryPrintOrigins() }
    var galleryPrintFlight by remember(access.epoch) { mutableStateOf<GalleryPrintFlight?>(null) }
    var confirmingGalleryScope by remember { mutableStateOf(false) }

    val resumableCleanup = uiState.activeCleanerSession.resumableCleanup()
    val expandContinueCleanup = rememberCleanupResumeExpanded(
        sessionId = resumableCleanup?.sessionId,
        homeVisible = currentRoute == FlipYearRoutes.BOOKSHELF && hasSeenOnboarding
    )
    var cleanupResumeHint by remember { mutableStateOf<Pair<String, ActiveCleanerSession>?>(null) }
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

    fun openCleanerAfterDrawer(session: ActiveCleanerSession, printPhotoId: Long? = null) {
        val origin = navController.currentBackStackEntry ?: return
        pendingCleanerNavigation = PendingCleanerNavigation(origin.id, access.epoch, session, printPhotoId)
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
        fun originIsCurrent() = pendingCleanerNavigation == pending &&
            navController.currentBackStackEntry?.id == pending.entryId &&
            viewModel.mediaAccessSnapshot.value.epoch == pending.accessEpoch
        if (originIsCurrent()) {
            val motionEnabled = if (android.os.Build.VERSION.SDK_INT >= 26) {
                android.animation.ValueAnimator.areAnimatorsEnabled()
            } else {
                Settings.Global.getFloat(
                    context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f
                ) > 0f
            }
            galleryPrintFlight = pending.printPhotoId
                ?.takeIf { motionEnabled && currentRoute == FlipYearRoutes.GALLERY && galleryPrintOrigins.hasUsablePrint(it) }
                ?.let { GalleryPrintFlight(pending.entryId, pending.session.sessionId, it) }
            // Register the one source before the destination is added. Missing, clipped,
            // unloaded or revoked source images use the plain navigation fade instead.
            if (galleryPrintFlight != null) withFrameNanos { }
            if (originIsCurrent()) {
                pendingCleanerNavigation = null
                openCleanerSession(pending.session)
            } else {
                galleryPrintFlight = null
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
        val fromGallery = review.spec.source == CleanerEntrySource.GALLERY
        if (fromGallery && confirmingGalleryScope) return
        val entryAtConfirm = navController.currentBackStackEntry?.id
        val epochAtConfirm = access.epoch
        fun galleryConfirmationIsCurrent() = !fromGallery ||
            (cleanerScopeReview === review && navController.currentBackStackEntry?.id == entryAtConfirm &&
                viewModel.mediaAccessSnapshot.value.epoch == epochAtConfirm)
        if (fromGallery) confirmingGalleryScope = true
        cleanerLaunchScope.launch {
            try {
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
                val valid = latestQueue.isNotEmpty() && viewModel.validateCleanerQueue(latestQueue)
                if (!galleryConfirmationIsCurrent()) return@launch
                if (!valid) {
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
                        if (!galleryConfirmationIsCurrent()) return@launch
                        cleanerScopeReview = null
                        cleanerSessionConflict = frozenSpec to result.activeSession
                    }
                    is CleanerSessionStartResult.Ready -> {
                        if (!galleryConfirmationIsCurrent()) return@launch
                        val firstCard = if (fromGallery) restoreCleanerQueueOrder(result.session, latestQueue).firstOrNull() else null
                        val matchingPrint = (firstCard as? CleanupCardItem.SinglePhoto)?.photo
                            ?.takeIf { it.canShareGalleryPrint() }?.id
                        cleanerScopeReview = null
                        cleanerSessionConflict = null
                        openCleanerAfterDrawer(result.session, matchingPrint)
                    }
                }
            } finally {
                if (fromGallery) confirmingGalleryScope = false
            }
        }
    }

    fun launchCleanerSession(spec: CleanerSessionSpec, replaceExisting: Boolean = false) {
        reviewCleanerScope(spec, replaceExisting = replaceExisting)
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
        val compactDock = maxWidth < 392.dp || LocalDensity.current.fontScale >= 1.25f
        val dockSlotHeight = if (compactDock) 60.dp else 48.dp
        val dockVisible = showTopLevelNav && !useNavigationRail && !isGallerySelectionMode
        val floatingDockInset = if (dockVisible) dockSlotHeight + 34.dp else 0.dp
        val fullScreenOverlayHost = remember { FullScreenOverlayHost() }
        // 停靠栏顶缘实测 Y（px，窗口坐标系）；由 dock 自身 onGloballyPositioned 回写
        val dockTopYPx = remember { mutableStateOf(Float.NaN) }
        var vaultActionDockHeight by remember(currentRoute) { mutableStateOf(0.dp) }

        CompositionLocalProvider(
            LocalMediaAccessEpoch provides access.epoch,
            LocalMediaPreviewAvailability provides previews,
            LocalFloatingDockInset provides floatingDockInset,
            LocalDockTopYPx provides (if (dockVisible) dockTopYPx.value else Float.NaN),
            LocalFullScreenOverlayHost provides fullScreenOverlayHost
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
                            val railDesc = if (tab.route == FlipYearRoutes.VAULT && uiState.trashedPhotos.isNotEmpty()) {
                                "$tabLabel，${uiState.trashedPhotos.size} 项待清理"
                            } else {
                                tabLabel
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        trashedCount = uiState.trashedPhotos.size,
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
                    SharedTransitionLayout {
                    val printScope = this
                    NavHost(
                        navController = navController,
                        startDestination = initialStartDestination,
                        enterTransition = {
                            val fromRoute = initialState.destination.route
                            val toRoute = targetState.destination.route
                            val isTabSwitch = fromRoute in TOP_LEVEL_ROUTES && toRoute in TOP_LEVEL_ROUTES
                            when {
                                fromRoute == FlipYearRoutes.GALLERY && toRoute == FlipYearRoutes.CLEANER -> fadeIn(animationSpec = tween(200))
                                isTabSwitch -> {
                                    val dir = if (topLevelRouteIndex(toRoute) >= topLevelRouteIndex(fromRoute)) 1 else -1
                                    fadeIn(animationSpec = tween(155, easing = FastOutSlowInEasing)) +
                                        slideInHorizontally(animationSpec = tween(175, easing = FastOutSlowInEasing)) { width ->
                                            dir * (width / 22)
                                        }
                                }
                                toRoute?.startsWith("flipbook") == true -> {
                                    fadeIn(animationSpec = tween(220, easing = FastOutSlowInEasing)) +
                                        scaleIn(
                                            initialScale = 0.93f,
                                            animationSpec = tween(230, easing = FastOutSlowInEasing)
                                        )
                                }
                                toRoute?.startsWith("arc_cleaner") == true -> {
                                    fadeIn(animationSpec = tween(210, easing = FastOutSlowInEasing)) +
                                        slideInVertically(animationSpec = tween(230, easing = FastOutSlowInEasing)) { height ->
                                            height / 14
                                        }
                                }
                                else -> {
                                    fadeIn(animationSpec = tween(190, easing = FastOutSlowInEasing)) +
                                        scaleIn(initialScale = 0.97f, animationSpec = tween(190))
                                }
                            }
                        },
                        exitTransition = {
                            val fromRoute = initialState.destination.route
                            val toRoute = targetState.destination.route
                            val isTabSwitch = fromRoute in TOP_LEVEL_ROUTES && toRoute in TOP_LEVEL_ROUTES
                            when {
                                fromRoute == FlipYearRoutes.GALLERY && toRoute == FlipYearRoutes.CLEANER -> fadeOut(animationSpec = tween(170))
                                isTabSwitch -> {
                                    val dir = if (topLevelRouteIndex(toRoute) >= topLevelRouteIndex(fromRoute)) 1 else -1
                                    fadeOut(animationSpec = tween(105)) +
                                        slideOutHorizontally(animationSpec = tween(135, easing = FastOutSlowInEasing)) { width ->
                                            -dir * (width / 28)
                                        }
                                }
                                toRoute?.startsWith("flipbook") == true -> {
                                    fadeOut(animationSpec = tween(150)) +
                                        scaleOut(targetScale = 1.03f, animationSpec = tween(165))
                                }
                                toRoute?.startsWith("arc_cleaner") == true -> {
                                    fadeOut(animationSpec = tween(145)) +
                                        scaleOut(targetScale = 0.97f, animationSpec = tween(160))
                                }
                                else -> fadeOut(animationSpec = tween(140))
                            }
                        },
                        popEnterTransition = {
                            val fromRoute = initialState.destination.route
                            val toRoute = targetState.destination.route
                            val isTabSwitch = fromRoute in TOP_LEVEL_ROUTES && toRoute in TOP_LEVEL_ROUTES
                            when {
                                fromRoute == FlipYearRoutes.CLEANER && toRoute == FlipYearRoutes.GALLERY -> fadeIn(animationSpec = tween(175))
                                isTabSwitch -> {
                                    val dir = if (topLevelRouteIndex(toRoute) >= topLevelRouteIndex(fromRoute)) 1 else -1
                                    fadeIn(animationSpec = tween(155, easing = FastOutSlowInEasing)) +
                                        slideInHorizontally(animationSpec = tween(175, easing = FastOutSlowInEasing)) { width ->
                                            dir * (width / 22)
                                        }
                                }
                                fromRoute?.startsWith("flipbook") == true -> {
                                    fadeIn(animationSpec = tween(195, easing = FastOutSlowInEasing)) +
                                        scaleIn(initialScale = 1.02f, animationSpec = tween(200, easing = FastOutSlowInEasing))
                                }
                                fromRoute?.startsWith("arc_cleaner") == true -> {
                                    fadeIn(animationSpec = tween(185, easing = FastOutSlowInEasing)) +
                                        scaleIn(initialScale = 0.97f, animationSpec = tween(195, easing = FastOutSlowInEasing))
                                }
                                else -> fadeIn(animationSpec = tween(180))
                            }
                        },
                        popExitTransition = {
                            val fromRoute = initialState.destination.route
                            val toRoute = targetState.destination.route
                            val isTabSwitch = fromRoute in TOP_LEVEL_ROUTES && toRoute in TOP_LEVEL_ROUTES
                            when {
                                fromRoute == FlipYearRoutes.CLEANER && toRoute == FlipYearRoutes.GALLERY -> fadeOut(animationSpec = tween(145))
                                isTabSwitch -> {
                                    val dir = if (topLevelRouteIndex(toRoute) >= topLevelRouteIndex(fromRoute)) 1 else -1
                                    fadeOut(animationSpec = tween(105)) +
                                        slideOutHorizontally(animationSpec = tween(135, easing = FastOutSlowInEasing)) { width ->
                                            -dir * (width / 28)
                                        }
                                }
                                fromRoute?.startsWith("flipbook") == true -> {
                                    fadeOut(animationSpec = tween(160)) +
                                        scaleOut(targetScale = 0.94f, animationSpec = tween(175, easing = FastOutSlowInEasing))
                                }
                                fromRoute?.startsWith("arc_cleaner") == true -> {
                                    fadeOut(animationSpec = tween(155)) +
                                        slideOutVertically(animationSpec = tween(180, easing = FastOutSlowInEasing)) { height ->
                                            height / 12
                                        }
                                }
                                else -> fadeOut(animationSpec = tween(140))
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable(FlipYearRoutes.BOOKSHELF) {
                            BookshelfScreen(
                                uiState = uiState,
                                themeMode = themeMode,
                                userPreferences = userPreferences,
                                onSelectThemeMode = onSelectThemeMode,
                                onSelectTimelineSortOrder = { order ->
                                    onSelectTimelineSortOrder(order)
                                    viewModel.setTimelineSortOrder(order)
                                },
                                onToggleShowEmptyMonths = onToggleShowEmptyMonths,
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
                                onSelectFlipbookDefaultView = onSelectFlipbookDefaultView,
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
                                    navigateToTab(FlipYearRoutes.VAULT)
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
                                onExportYearbookCollage = viewModel::exportYearbookCollage
                            )
                        }

                        composable(FlipYearRoutes.GALLERY) { galleryEntry ->
                            val galleryVisibility = this
                            val galleryPrintElement: @Composable (Long) -> Modifier = { id ->
                                val flight = galleryPrintFlight
                                if (flight != null && flight.originEntryId == galleryEntry.id && flight.photoId == id) {
                                    with(printScope) {
                                        Modifier.sharedElement(
                                            rememberSharedContentState(flight.key),
                                            animatedVisibilityScope = galleryVisibility
                                        )
                                    }
                                } else Modifier
                            }
                            val activeEntry by navController.currentBackStackEntryAsState()
                            val semanticIndexScope by viewModel.semanticIndexScope.collectAsStateWithLifecycle()
                            CompositionLocalProvider(
                                LocalGalleryPrintOrigins provides galleryPrintOrigins,
                                LocalGalleryPrintElement provides galleryPrintElement
                            ) {
                            GalleryScreen(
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
                                semanticIndexScope = semanticIndexScope,
                                semanticIndexRowsRevision = viewModel.semanticIndexRowsRevision,
                                isGalleryActive = activeEntry == galleryEntry,
                                resumableGalleryCleanup = resumableCleanup?.takeIf { session ->
                                    session.spec.source == CleanerEntrySource.GALLERY &&
                                        session.cards.any { it.processed && it.decisionRecorded }
                                },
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
                                onKeepOnlySimilarPhoto = viewModel::keepOnlySimilarPhoto
                            )
                            }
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
                            arguments = listOf(navArgument("reviewYear") { type = NavType.IntType; defaultValue = 0 })
                        ) { entry ->
                            MemoryReviewScreen(
                                uiState = uiState,
                                reviewYear = entry.arguments?.getInt("reviewYear")?.takeIf { it > 0 },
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
                                    navigateToTabDiscardingIntermediates(FlipYearRoutes.VAULT)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(FlipYearRoutes.MAP) {
                            FootprintMapScreen(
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
                                onMediaFilterChanged = viewModel::setMediaFilter
                            )
                        }

                        composable(FlipYearRoutes.VAULT) {
                            TrashVaultScreen(
                                pendingSelectionIds = vaultSelection.mapTo(mutableSetOf()) { it.photoId },
                                uiState = uiState,
                                onRestorePhoto = viewModel::restoreFromVault,
                                canActOnMedia = viewModel::canActOnMedia,
                                onRestoreAll = { targets -> viewModel.restoreAllFromVault(targets) },
                                onConfirmPurgeTargets = confirmVaultPurgeTargets,
                                onClearSessionFilter = { viewModel.setVaultSessionFilter(null) },
                                onBrowseToOrganize = { navigateToTab(FlipYearRoutes.BOOKSHELF) },
                                recoveryCount = recoveryOperations.size,
                                onOpenRecovery = { showRecoveryDialog = true },
                                onActionDockHeightChanged = { vaultActionDockHeight = it }
                            )
                        }

                        composable(
                            route = FlipYearRoutes.FLIPBOOK,
                            arguments = listOf(navArgument("year") { type = NavType.IntType })
                        ) { entry ->
                            val year = entry.arguments?.getInt("year") ?: 2026
                            val pages = remember(
                                year,
                                uiState.allPhotos,
                                uiState.monthStamps,
                                uiState.timelineSortOrder,
                                userPreferences.showEmptyMonths
                            ) {
                                viewModel.getMonthPagesForYear(
                                    year = year,
                                    state = uiState,
                                    showEmptyMonths = userPreferences.showEmptyMonths
                                )
                            }
                            val flipbookAvailableYears = remember(uiState.yearbooks, year) {
                                uiState.yearbooks.map { it.year }
                                    .distinct()
                                    .sortedDescending()
                                    .ifEmpty { listOf(year) }
                            }
                            FlipbookScreen(
                                year = year,
                                monthPages = pages,
                                recentlyStampedMonthKey = uiState.recentlyStampedMonthKey,
                                timelineSortOrder = uiState.timelineSortOrder,
                                showEmptyMonths = userPreferences.showEmptyMonths,
                                defaultShowGalleryMode = userPreferences.flipbookDefaultView == FlipbookDefaultView.GALLERY,
                                galleryColumns = userPreferences.galleryGridDensity.columns,
                                existingAlbums = uiState.galleryIndex.existingAlbums,
                                availableYears = flipbookAvailableYears,
                                locationClusters = uiState.locationClusters,
                                allPhotos = uiState.allPhotos,
                                recommendationFeedback = uiState.recommendationFeedback,
                                recommendationsGenerating = uiState.isIndexingSmartTags &&
                                    (uiState.smartTagRunTotalCount == 0 || uiState.smartTagAttemptedCount < uiState.smartTagRunTotalCount),
                                onBack = { navController.popBackStack() },
                                monthCleanupNotice = monthCleanupNotice?.takeIf { it.entryId == entry.id }
                                    ?.let { it.month to it.message },
                                onStartMonthCleanup = { y, m, includeReviewed, focusDay ->
                                    openCalendarMonthCleanup(
                                        CleanerSessionSpec(
                                            title = "整理 ${y}年${monthChineseName(m)}",
                                            source = CleanerEntrySource.FLIPBOOK,
                                            year = y,
                                            month = m,
                                            includeReviewed = includeReviewed
                                        ),
                                        focusDay
                                    )
                                },
                                onSelectBestInBurst = viewModel::selectBestInStack,
                                onKeepBestInBurst = viewModel::keepBestInGalleryBurst,
                                onKeepPhoto = { photo, fav -> viewModel.keepPhoto(photo, fav, fromCleanerSession = false) },
                                onToggleFavorite = viewModel::toggleFavoritePhoto,
                                onAcceptTreasureRecommendation = viewModel::acceptTreasureRecommendation,
                                onRecommendationNotInterested = viewModel::markRecommendationNotInterested,
                                onUndoRecommendationNotInterested = viewModel::undoRecommendationNotInterested,
                                onTrashPhoto = { photo -> viewModel.swipeTrashPhoto(photo, fromCleanerSession = false) },
                                onBulkTrashPhotos = viewModel::bulkTrashPhotos,
                                canActOnSelection = viewModel::canActOnSelection,
                                inaccessibleMediaIds = uiState.inaccessibleMediaIds,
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
                                onStartMemoryReview = { navController.navigate(FlipYearRoutes.memoryReview(year)) }
                            )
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
                                else -> "整理媒体"
                            }

                            val cleanerVisibility = this
                            ArcCleanerScreen(
                                title = headerTitle,
                                monthNumber = monthArg,
                                yearNumber = yearArg,
                                initialFocusDay = dayArg,
                                includeReviewed = includeReviewed,
                                entrySource = entrySource,
                                timelineSortOrder = uiState.timelineSortOrder,
                                shakeUndoEnabled = userPreferences.shakeUndoEnabled,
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
                                        if (returningTo != null && returningTo.destination.route != FlipYearRoutes.BOOKSHELF &&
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
                                    navigateToTabDiscardingIntermediates(FlipYearRoutes.VAULT)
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
                                galleryPrintModifier = { id ->
                                    val flight = galleryPrintFlight
                                    if (flight != null && flight.sessionId == cleanerSessionId && flight.photoId == id) {
                                        with(printScope) {
                                            val sharedState = rememberSharedContentState(flight.key)
                                            LaunchedEffect(sharedState) {
                                                snapshotFlow { sharedState.isMatchFound }.first { it }
                                                android.util.Log.d("SwipePPGalleryPrint", "Matched Gallery artwork")
                                            }
                                            Modifier.sharedElement(sharedState, animatedVisibilityScope = cleanerVisibility)
                                        }
                                    } else Modifier
                                },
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

                    // Live Batch Task Progress Pill (compression / EXIF GPS write)
                    androidx.compose.animation.AnimatedVisibility(
                        visible = uiState.batchTaskMessage != null,
                        enter = fadeIn() + slideInVertically { -it },
                        exit = fadeOut() + slideOutVertically { -it },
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
                        CleanerEntrySource.GALLERY -> R.string.cleanup_scope_source_gallery
                        CleanerEntrySource.FLIPBOOK -> R.string.cleanup_scope_source_flipbook
                        CleanerEntrySource.MAP -> R.string.cleanup_scope_source_map
                    }
                    val accessRes = when (uiState.mediaAccessLevel) {
                        MediaAccessLevel.NONE -> R.string.cleanup_scope_access_none
                        MediaAccessLevel.PARTIAL -> R.string.cleanup_scope_access_partial
                        MediaAccessLevel.FULL -> R.string.cleanup_scope_access_full
                    }
                    val checkingGallery = review.spec.source == CleanerEntrySource.GALLERY && confirmingGalleryScope
                    val scopeCanConfirm = !checkingGallery && review.queue.isNotEmpty() &&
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
                                style = DecoType.Action,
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
                                    R.string.cleanup_scope_review_count,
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
                                        stringResource(if (checkingGallery) R.string.cleanup_scope_review_checking
                                            else R.string.cleanup_scope_review_confirm),
                                        style = DecoType.Action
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
                                    style = DecoType.Action,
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
                                style = DecoType.Action, color = DecoInkOnGround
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
                                    Text(stringResource(R.string.cleanup_resume_action), style = DecoType.Action)
                                }
                            }
                                TextButton(
                                onClick = {
                                    dismissConflict()
                                    if (calendarRequest != null) {
                                        openCalendarMonthCleanup(requestedSpec, calendarRequest.focusDay, activeSession.sessionId)
                                    } else reviewCleanerScope(requestedSpec, replaceExisting = true)
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .testTag("cleaner_conflict_restart_button")
                            ) {
                                Text(stringResource(R.string.cleanup_conflict_replace), style = DecoType.Action, color = DecoVermInk)
                            }
                        }
                    }
                }

                // Truly floating pill bar overlaid directly above full-bleed content (zero opaque dock background)
                AnimatedVisibility(
                    visible = dockVisible,
                    enter = fadeIn(animationSpec = tween(220)) + slideInVertically(
                        initialOffsetY = { it / 2 },
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ),
                    exit = fadeOut(animationSpec = tween(160)) + slideOutVertically(
                        targetOffsetY = { it / 2 },
                        animationSpec = tween(160)
                    ),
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
                        trashedCount = uiState.trashedPhotos.size,
                        stackLabel = compactDock,
                        slotHeight = dockSlotHeight,
                        onSelectTab = navigateToTab,
                        onTopEdgeMeasured = { dockTopYPx.value = it }
                    )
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
                    currentRoute == FlipYearRoutes.VAULT && vaultActionDockHeight > 0.dp ->
                        floatingDockInset + vaultActionDockHeight + 22.dp
                    dockVisible -> floatingDockInset + 2.dp
                    isGallerySelectionMode -> 92.dp
                    else -> 16.dp
                }
                val resumeHint = cleanupResumeHint?.takeIf { it.first == destinationId }?.second
                    ?.takeIf { snapshot -> resumableCleanup?.sessionId == snapshot.sessionId }
                val regularFeedback = uiState.snackbarMessage?.takeIf { !isFullScreenOverlayVisible || it.visibleOverMedia }
                val resumeFeedback = resumeHint?.takeIf {
                    currentRoute != FlipYearRoutes.FLIPBOOK && regularFeedback == null &&
                        !isFullScreenOverlayVisible && !isGallerySelectionMode && cleanerSessionConflict == null
                }
                AnimatedVisibility(
                    visible = (regularFeedback != null || resumeFeedback != null) &&
                        uiState.batchTaskMessage == null && !isOnboardingVisible,
                    enter = fadeIn(tween(180)) + slideInVertically(initialOffsetY = { it / 2 }),
                    exit = fadeOut(tween(150)) + slideOutVertically(targetOffsetY = { it / 2 }),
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
                                    Text(stringResource(R.string.cleanup_resume_action), style = DecoType.Action, color = DecoGold)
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
                                            style = DecoType.Action,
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
                    OnboardingGestureGuideOverlay(
                        onDismiss = { onboardingPrefs.markOnboardingGuideSeen() },
                        onRequestAccess = if (access.level == MediaAccessLevel.NONE) ({
                            onboardingPrefs.markOnboardingGuideSeen()
                            requestMediaAccess()
                        }) else null,
                        onTryDemo = if (access.level == MediaAccessLevel.NONE) ({
                            onboardingPrefs.markOnboardingGuideSeen()
                            viewModel.loadDemoArchive()
                            if (currentRoute != FlipYearRoutes.BOOKSHELF) navigateToTabDiscardingIntermediates(FlipYearRoutes.BOOKSHELF)
                        }) else null
                    )
                }
            }
        }
    }
    }
}

/**
 * 摩登画报底部导航（deco-app.html:126 DecoNav）：纸地渐变底 + 1dp 金细线，无玻璃胶囊、无缎面药丸。
 * 原型同款纯文字：无图标、等宽槽位，站酷小薇 13sp 字距 1.7sp，选中金下划线 + DecoGold 字标，
 * 未选中 DecoInkOnGround(0.72)。回收站待清理数以朱红计费小签随行。
 * 交互基线不变：乐观路由 visualRoute、临界阻尼 spring、tab.testTag / Role.Tab / selected 语义 / onSelectTab。
 */
@Composable
private fun FloatingGalleryDock(
    tabs: List<TopLevelTab>,
    currentRoute: String?,
    trashedCount: Int,
    stackLabel: Boolean,
    slotHeight: Dp,
    onSelectTab: (String) -> Unit,
    onTopEdgeMeasured: (Float) -> Unit = {}
) {
    if (tabs.isEmpty()) return
    val gold = DecoGold
    val ink = DecoInkOnGround
    val density = LocalDensity.current

    // Optimistic route responds on frame 0 when tapped, staying synced with NavController backstack
    var visualRoute by remember { mutableStateOf(currentRoute) }
    LaunchedEffect(currentRoute) {
        visualRoute = currentRoute
    }

    // Crisp, critically-damped spring shared by gliding gold underline, slot expansion, icon morph, and label reveal
    val dockSpringSpec = remember {
        spring<Float>(
            dampingRatio = 0.88f,
            stiffness = 500f
        )
    }

    val selectedIndex = remember(tabs, visualRoute) {
        tabs.indexOfFirst { it.route == visualRoute }.coerceAtLeast(0)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(listOf(DecoGround, DecoGroundDeep)),
            )
            // 仅顶部金细线：圆角实机上左右边框会被屏幕圆角截断产生割裂
            .drawBehind {
                // 上下金细线：左右开放（圆角屏割裂规避），底边线闭合底座
                drawLine(
                    color = gold.copy(alpha = 0.5f),
                    start = Offset(0f, 0.5.dp.toPx()),
                    end = Offset(size.width, 0.5.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = gold.copy(alpha = 0.5f),
                    start = Offset(0f, size.height - 0.5.dp.toPx()),
                    end = Offset(size.width, size.height - 0.5.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
            }
            // Anchor the footprint frame to the painted surface, not the tab content.
            .onGloballyPositioned { onTopEdgeMeasured(it.positionInRoot().y) }
            .testTag("floating_gallery_dock")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 15.dp, vertical = 12.dp)
        ) {
            val gapDp = 4.dp
            val gapPxFloat = with(density) { gapDp.toPx() }
            val gapPxInt = gapPxFloat.roundToInt()
            val heightPxInt = with(density) { slotHeight.roundToPx() }
            val containerWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            // 原型 DecoNav：纯文字等宽槽位，金下划线滑到选中槽
            val totalWeight = tabs.size.toFloat()
            val availableWidthPx = (containerWidthPx - gapPxFloat * (tabs.size - 1)).coerceAtLeast(1f)
            val unitWidthPx = availableWidthPx / totalWeight
            val targetPillOffsetX = selectedIndex * (unitWidthPx + gapPxFloat)
            val targetPillWidth = unitWidthPx

            val pillOffsetXState = animateFloatAsState(
                targetValue = targetPillOffsetX,
                animationSpec = dockSpringSpec,
                label = "dock_gliding_pill_x"
            )
            val pillWidthState = animateFloatAsState(
                targetValue = targetPillWidth,
                animationSpec = dockSpringSpec,
                label = "dock_gliding_pill_w"
            )

            Layout(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(slotHeight)
                    .drawBehind {
                        // 画报语法：选中槽位仅在底边画 1dp 金下划线（无缎面药丸、无玻璃底）
                        val y = size.height - 0.5.dp.toPx()
                        val currentX = pillOffsetXState.value
                        val currentW = pillWidthState.value
                        drawLine(gold, Offset(currentX, y), Offset(currentX + currentW, y), strokeWidth = 1.dp.toPx())
                    },
                content = {
                    tabs.forEachIndexed { index, tab ->
                        val isSelected = index == selectedIndex
                        val tabLabel = stringResource(tab.labelRes)
                        val tabAccessibilityDesc = if (tab.route == FlipYearRoutes.VAULT && trashedCount > 0) {
                            "$tabLabel，${trashedCount} 项待清理"
                        } else {
                            tabLabel
                        }

                        val interactionSource = remember { MutableInteractionSource() }
                        val pressed by interactionSource.collectIsPressedAsState()
                        val pressScaleState = animateFloatAsState(
                            targetValue = if (pressed) 0.92f else 1f,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "dock_press_scale_${tab.route}"
                        )

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(3.dp))
                                .graphicsLayer {
                                    val s = pressScaleState.value
                                    scaleX = s
                                    scaleY = s
                                }
                                .semantics(mergeDescendants = true) {
                                    contentDescription = tabAccessibilityDesc
                                    role = Role.Tab
                                    this.selected = isSelected
                                }
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    role = Role.Tab
                                ) {
                                    if (visualRoute != tab.route) {
                                        visualRoute = tab.route
                                    }
                                    onSelectTab(tab.route)
                                }
                                .padding(horizontal = if (stackLabel) 2.dp else 6.dp)
                                .testTag(tab.testTag)
                        ) {
                            @Composable fun tabIcon() {
                                Box(contentAlignment = Alignment.Center) {
                                    DecoIcon(
                                        kind = tab.iconKind,
                                        color = if (isSelected) gold else ink.copy(alpha = 0.72f),
                                        selected = isSelected,
                                        iconSize = DecoIconSize.Navigation
                                    )
                                    if (tab.route == FlipYearRoutes.VAULT && trashedCount > 0) {
                                        Box(
                                            modifier = Modifier.align(Alignment.TopEnd)
                                                .size(8.dp)
                                                .background(DecoVerm, RoundedCornerShape(50))
                                        )
                                    }
                                }
                            }
                            @Composable fun tabTitle() {
                                Text(
                                    text = tabLabel,
                                    style = DecoType.Navigation,
                                    color = if (isSelected) gold else ink.copy(alpha = 0.72f),
                                    maxLines = if (stackLabel) 2 else 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                            if (stackLabel) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    tabIcon()
                                    tabTitle()
                                }
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    tabIcon()
                                    tabTitle()
                                }
                            }
                        }
                    }
                }
            ) { measurables, constraints ->
                val count = measurables.size
                if (count == 0) {
                    return@Layout layout(constraints.minWidth, heightPxInt) {}
                }
                val totalWidth = constraints.maxWidth
                val totalGaps = gapPxInt * (count - 1)
                val availWidth = (totalWidth - totalGaps).coerceAtLeast(count)

                // 原型等宽槽位：文字导航不再做选中槽扩张
                val slotWidth = (availWidth / count).coerceAtLeast(1)

                var usedWidth = 0
                val placeables = Array(count) { i ->
                    val slotW = if (i == count - 1) {
                        (availWidth - usedWidth).coerceAtLeast(1)
                    } else {
                        slotWidth
                    }
                    usedWidth += slotW
                    measurables[i].measure(Constraints.fixed(slotW, heightPxInt))
                }

                layout(totalWidth, heightPxInt) {
                    var x = 0
                    for (i in 0 until count) {
                        placeables[i].placeRelative(x, 0)
                        x += placeables[i].width + gapPxInt
                    }
                }
            }
        }
    }
}

/**
 * 宽屏 NavigationRail 图标（不属原型手机版范围，统一画报手绘细线图标）。
 * 回收站待清理数以朱红计数徽随行。
 */
@Composable
private fun TabIconWithBadge(
    tab: TopLevelTab,
    selected: Boolean,
    trashedCount: Int,
    tint: Color,
    decorative: Boolean = false
) {
    val iconDesc = if (decorative) null else stringResource(tab.labelRes)
    val iconModifier = if (iconDesc != null) {
        Modifier.semantics { contentDescription = iconDesc }
    } else {
        Modifier
    }
    val decoIcon: @Composable () -> Unit = {
        DecoIcon(
            kind = tab.iconKind,
            color = tint,
            selected = selected,
            iconSize = DecoIconSize.Navigation,
            modifier = iconModifier
        )
    }
    if (tab.route == FlipYearRoutes.VAULT && trashedCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = DecoVerm,
                    contentColor = DecoPaperCream
                ) {
                    Text(trashedCount.toString())
                }
            }
        ) {
            decoIcon()
        }
    } else {
        decoIcon()
    }
}
