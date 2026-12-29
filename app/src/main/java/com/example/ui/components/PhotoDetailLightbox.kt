package com.example.ui.components

import com.example.ui.theme.LocalMotion
import com.example.ui.theme.MotionTokens
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.util.lerp
import kotlin.math.absoluteValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.MediaShareAndExifHelper
import com.example.data.MediaType
import com.example.data.MotionPhotoPlaybackResolver
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.sensor.rememberHapticEngine
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoGoldOnPhoto
import com.example.ui.theme.DecoInkDeep
import com.example.ui.theme.isReducedMotionEnabled
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoScrimInk
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.EmeraldKeep
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.SolarAmber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** 灯箱下拉关闭的甩动速度门槛（dp/s）。 */
private const val PULL_DISMISS_FLING_DP_PER_S = 420f

/**
 * Editorial full-screen darkroom photo & video inspection lightbox.
 * Supports left/right paging across the current photo collection, button/back or cancellable
 * pull-down dismissal, pinch/double-tap zoom, favorite toggle, and auto-advancing after triage actions.
 */
@Composable
fun PhotoDetailLightbox(
    photo: PhotoItemEntity,
    onDismiss: () -> Unit,
    onKeep: ((PhotoItemEntity, Boolean) -> Unit)? = null,
    onTrash: ((PhotoItemEntity) -> Unit)? = null,
    onRestore: ((PhotoItemEntity) -> Unit)? = null,
    onSecurePrivate: ((PhotoItemEntity) -> Unit)? = null,
    onRestorePrivate: ((PhotoItemEntity) -> Unit)? = null,
    photos: List<PhotoItemEntity> = listOf(photo),
    initialIndex: Int = 0,
    onToggleFavorite: ((PhotoItemEntity, Boolean) -> Unit)? = null,
    livePhotoSource: List<PhotoItemEntity>? = null,
    onSettledPhoto: ((Long) -> Unit)? = null,
    caption: (@Composable (PhotoItemEntity) -> Unit)? = null,
    nestedNavigation: Boolean = false,
    editorialReading: Boolean = false
) {
    val sourceOwner = LocalLifecycleOwner.current
    val overlayHost = LocalFullScreenOverlayHost.current
    if (overlayHost != null) {
        val entryId = remember { Any() }
        val latestPhoto by rememberUpdatedState(photo)
        val latestPhotos by rememberUpdatedState(photos)
        val latestInitialIndex by rememberUpdatedState(initialIndex)
        val latestOnDismiss by rememberUpdatedState(onDismiss)
        val latestOnKeep by rememberUpdatedState(onKeep)
        val latestOnTrash by rememberUpdatedState(onTrash)
        val latestOnRestore by rememberUpdatedState(onRestore)
        val latestOnSecurePrivate by rememberUpdatedState(onSecurePrivate)
        val latestOnRestorePrivate by rememberUpdatedState(onRestorePrivate)
        val latestOnToggleFavorite by rememberUpdatedState(onToggleFavorite)
        val latestLivePhotoSource by rememberUpdatedState(livePhotoSource)
        val latestCaption by rememberUpdatedState(caption)
        val latestSettled by rememberUpdatedState(onSettledPhoto)
        val latestNestedNavigation by rememberUpdatedState(nestedNavigation)
        val latestEditorialReading by rememberUpdatedState(editorialReading)

        DisposableEffect(overlayHost, entryId) {
            overlayHost.upsert(entryId) {
                PhotoDetailLightboxContent(
                    photo = latestPhoto,
                    photos = latestPhotos,
                    initialIndex = latestInitialIndex,
                    onDismiss = latestOnDismiss,
                    onKeep = latestOnKeep,
                    onTrash = latestOnTrash,
                    onRestore = latestOnRestore,
                    onSecurePrivate = latestOnSecurePrivate,
                    onRestorePrivate = latestOnRestorePrivate,
                    onToggleFavorite = latestOnToggleFavorite,
                    livePhotoSource = latestLivePhotoSource,
                    sourceOwner = sourceOwner,
                    caption = latestCaption,
                    onSettledPhoto = latestSettled,
                    nestedNavigation = latestNestedNavigation,
                    editorialReading = latestEditorialReading
                )
            }
            onDispose {
                overlayHost.remove(entryId)
            }
        }
        return
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val view = LocalView.current
        SideEffect {
            val window = (view as? DialogWindowProvider)?.window
                ?: (view.parent as? DialogWindowProvider)?.window
            window?.let { w ->
                WindowCompat.setDecorFitsSystemWindows(w, false)
                w.setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT
                )
                w.setGravity(Gravity.FILL)
                w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                val lp = w.attributes
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    lp.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    lp.fitInsetsTypes = 0
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    lp.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
                w.attributes = lp
            }
        }

        PhotoDetailLightboxContent(
            photo = photo,
            photos = photos,
            initialIndex = initialIndex,
            onDismiss = onDismiss,
            onKeep = onKeep,
            onTrash = onTrash,
            onRestore = onRestore,
            onSecurePrivate = onSecurePrivate,
            onRestorePrivate = onRestorePrivate,
            onToggleFavorite = onToggleFavorite,
            livePhotoSource = livePhotoSource,
            sourceOwner = sourceOwner,
            caption = caption,
            onSettledPhoto = onSettledPhoto,
            nestedNavigation = nestedNavigation,
            editorialReading = editorialReading
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhotoDetailLightboxContent(
    photo: PhotoItemEntity,
    photos: List<PhotoItemEntity>,
    initialIndex: Int,
    onDismiss: () -> Unit,
    onKeep: ((PhotoItemEntity, Boolean) -> Unit)?,
    onTrash: ((PhotoItemEntity) -> Unit)?,
    onRestore: ((PhotoItemEntity) -> Unit)?,
    onSecurePrivate: ((PhotoItemEntity) -> Unit)?,
    onRestorePrivate: ((PhotoItemEntity) -> Unit)?,
    onToggleFavorite: ((PhotoItemEntity, Boolean) -> Unit)?,
    livePhotoSource: List<PhotoItemEntity>?,
    caption: (@Composable (PhotoItemEntity) -> Unit)?,
    sourceOwner: Any,
    onSettledPhoto: ((Long) -> Unit)?,
    nestedNavigation: Boolean,
    editorialReading: Boolean
) {
    val haptics = rememberHapticEngine()
    val motion = LocalMotion.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val view = LocalView.current
    val transitionRegistry = LocalPhotoTransitionRegistry.current
    val reducedMotion = remember(context) { isReducedMotionEnabled(context) } || motion.reduced
    val revealAnim = remember { Animatable(0f) }
    var isDismissing by remember { mutableStateOf(false) }
    var showExifDrawer by remember { mutableStateOf(false) }
    // Freeze the action sheet to a settled public photo. Never retarget it on paging.
    var actionPhotoId by remember { mutableStateOf<Long?>(null) }
    val shareChooserTitle = stringResource(R.string.lightbox_share_chooser_title)

    LaunchedEffect(Unit) {
        if (reducedMotion) {
            revealAnim.snapTo(1f)
        } else {
            val hasAnchor = transitionRegistry?.boundsFor(PhotoSource(sourceOwner, photo.id)) != null
            revealAnim.animateTo(
                targetValue = 1f,
                animationSpec = if (hasAnchor) motion.heroSpec() else motion.pageInSpec()
            )
        }
    }

    fun requestAnimatedDismiss() {
        if (isDismissing) return
        isDismissing = true
        scope.launch {
            try {
                if (reducedMotion) {
                    revealAnim.snapTo(0f)
                } else {
                    revealAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = motion.pageOutSpec()
                    )
                }
            } finally {
                onDismiss()
            }
        }
    }

    BackHandler(onBack = {
        when {
            actionPhotoId != null -> actionPhotoId = null
            showExifDrawer -> showExifDrawer = false
            else -> requestAnimatedDismiss()
        }
    })

    DisposableEffect(view) {
        val window = (view as? DialogWindowProvider)?.window
            ?: (view.parent as? DialogWindowProvider)?.window
            ?: context.findActivity()?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, it.decorView) }
        val prevLightStatus = controller?.isAppearanceLightStatusBars
        val prevLightNav = controller?.isAppearanceLightNavigationBars
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            if (prevLightStatus != null) {
                controller.isAppearanceLightStatusBars = prevLightStatus
            }
            if (prevLightNav != null) {
                controller.isAppearanceLightNavigationBars = prevLightNav
            }
        }
    }

    val initialList = remember {
        val base = photos.ifEmpty { listOf(photo) }
        if (base.any { it.id == photo.id }) base else listOf(photo)
    }
    val sessionPhotos = remember { mutableStateListOf<PhotoItemEntity>().apply { addAll(initialList) } }
    val photoStateSource = livePhotoSource ?: photos
    // Several callers capture a browsing context once (annual treasures, burst sheets, map
    // clusters). Keep the local session copies aligned with live Room emissions so undo or
    // consent rollback repaints favorite/status controls instead of leaving a stale seal.
    LaunchedEffect(photoStateSource) {
        val sessionIndexById = sessionPhotos.mapIndexed { index, item -> item.id to index }.toMap()
        photoStateSource.forEach { updated ->
            val index = sessionIndexById[updated.id]
            if (index != null && sessionPhotos[index] != updated) {
                sessionPhotos[index] = updated
            }
        }
    }
    val resolvedStartIndex = remember {
        if (initialIndex in initialList.indices && initialList[initialIndex].id == photo.id) {
            initialIndex
        } else {
            initialList.indexOfFirst { it.id == photo.id }.coerceAtLeast(0)
        }
    }

    if (sessionPhotos.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    val pagerState = rememberPagerState(
        initialPage = resolvedStartIndex.coerceIn(0, sessionPhotos.lastIndex),
        pageCount = { sessionPhotos.size }
    )
    val currentIndex = pagerState.currentPage.coerceIn(0, sessionPhotos.lastIndex)
    val currentPhoto = sessionPhotos[currentIndex]
    val settledId = sessionPhotos.getOrNull(pagerState.settledPage)?.id
    LaunchedEffect(settledId) { settledId?.let { onSettledPhoto?.invoke(it) } }
    LaunchedEffect(editorialReading, currentPhoto.id, settledId, pagerState.isScrollInProgress) {
        if (!editorialReading || actionPhotoId != currentPhoto.id ||
            actionPhotoId != settledId || pagerState.isScrollInProgress) actionPhotoId = null
    }

    // Spatial continuity: fly the pager out of the tapped thumbnail's measured window
    // rect, and collapse back into the rect of whichever photo is showing at dismissal.
    // Falls back to the original center scale/fade when no source tile is registered
    // (non-grid entries) or when the system reduced-motion setting is on.
    val openingPhotoId = remember { photo.id }
    var pagerWindowRect by remember { mutableStateOf<Rect?>(null) }
    val lightboxContentDescription = stringResource(
        if (currentPhoto.isVideo) R.string.lightbox_video_preview_cd else R.string.lightbox_photo_preview_cd,
        currentIndex + 1,
        sessionPhotos.size
    )
    val previousPhotoLabel = stringResource(
        if (currentPhoto.isVideo || sessionPhotos.getOrNull(currentIndex - 1)?.isVideo == true) {
            R.string.lightbox_previous_media
        } else {
            R.string.lightbox_previous_photo
        }
    )
    val nextPhotoLabel = stringResource(
        if (currentPhoto.isVideo || sessionPhotos.getOrNull(currentIndex + 1)?.isVideo == true) {
            R.string.lightbox_next_media
        } else {
            R.string.lightbox_next_photo
        }
    )
    val closePreviewLabel = stringResource(R.string.lightbox_close_preview)
    val photoPreviewFallback = stringResource(R.string.lightbox_photo_preview_fallback)

    var scale by remember(currentPhoto.id) { mutableFloatStateOf(1f) }
    var offset by remember(currentPhoto.id) { mutableStateOf(Offset.Zero) }
    var showChrome by remember { mutableStateOf(true) }
    val scaleAnim = remember(currentPhoto.id) { Animatable(1f) }
    val dismissDragY = remember { mutableFloatStateOf(0f) }
    var dismissSettleJob by remember { mutableStateOf<Job?>(null) }
    // 「快速下拉」按 dp/s 判断：px 阈值在高密度屏上太容易触发，在低密度屏上又太难。
    val pullDismissFlingVelocityPx = with(LocalDensity.current) { PULL_DISMISS_FLING_DP_PER_S.dp.toPx() }

    fun removeCurrentOrDismiss() {
        val idx = pagerState.currentPage.coerceIn(0, sessionPhotos.lastIndex)
        sessionPhotos.removeAt(idx)
        if (sessionPhotos.isEmpty()) {
            requestAnimatedDismiss()
        } else {
            val nextIdx = idx.coerceAtMost(sessionPhotos.lastIndex)
            scope.launch { pagerState.scrollToPage(nextIdx) }
        }
    }

    fun advanceOrDismiss() {
        val idx = pagerState.currentPage
        if (idx < sessionPhotos.lastIndex) {
            scope.launch { pagerState.animateScrollToPage(idx + 1) }
        } else {
            requestAnimatedDismiss()
        }
    }

    fun openExif() {
        haptics.undoPulse()
        showExifDrawer = true
    }

    fun canTrash(target: PhotoItemEntity) =
        target.photoStatus != PhotoStatus.TRASHED && onTrash != null

    fun canFavorite(target: PhotoItemEntity) =
        target.photoStatus != PhotoStatus.TRASHED && (onToggleFavorite != null || onKeep != null)

    fun canKeep(target: PhotoItemEntity) =
        target.photoStatus != PhotoStatus.TRASHED && onKeep != null

    fun canSecure(target: PhotoItemEntity) =
        !target.isPrivate && !target.isSample && target.contentUri?.startsWith("content://") == true &&
            onSecurePrivate != null

    fun trash(target: PhotoItemEntity) {
        haptics.swipeDeleteConfirm()
        onTrash?.invoke(target)
        removeCurrentOrDismiss()
    }

    fun favorite(target: PhotoItemEntity) {
        haptics.swipeKeepConfirm()
        if (onToggleFavorite != null) {
            val nextFav = !target.isFavorite
            onToggleFavorite(target, nextFav)
            val idx = sessionPhotos.indexOfFirst { it.id == target.id }
            if (idx >= 0) {
                sessionPhotos[idx] = sessionPhotos[idx].copy(
                    isFavorite = nextFav,
                    favoritedAtMillis = if (nextFav) System.currentTimeMillis() else null,
                    status = PhotoStatus.KEPT.name
                )
            }
        } else if (onKeep != null) {
            onKeep(target, true)
            advanceOrDismiss()
        }
    }

    fun keep(target: PhotoItemEntity) {
        haptics.swipeKeepConfirm()
        onKeep?.invoke(target, false)
        advanceOrDismiss()
    }

    fun secure(target: PhotoItemEntity) {
        haptics.undoPulse()
        onSecurePrivate?.invoke(target)
        removeCurrentOrDismiss()
    }

    fun shareAction(target: PhotoItemEntity): (() -> Unit)? =
        target.contentUri?.takeIf { !target.isSample && it.startsWith("content://") }?.let { uri ->
            {
                haptics.undoPulse()
                val mime = target.mimeType ?: if (target.isVideo) "video/*" else "image/*"
                MediaShareAndExifHelper.launchShareIntent(context, android.net.Uri.parse(uri), mime, shareChooserTitle)
            }
        }

    fun runReaderAction(photoId: Long, action: (PhotoItemEntity) -> Unit) {
        // Recheck the pager at the moment of the click, not just at composition time.
        if (actionPhotoId != photoId) return
        actionPhotoId = null
        if (isDismissing || pagerState.isScrollInProgress ||
            pagerState.currentPage != pagerState.settledPage) return
        sessionPhotos.getOrNull(pagerState.settledPage)
            ?.takeIf { it.id == photoId && !it.isPrivate && it.photoStatus != PhotoStatus.TRASHED }
            ?.let(action)
    }

    fun cancelPullDismissSettle() {
        dismissSettleJob?.cancel()
        dismissSettleJob = null
    }

    fun settlePullDismiss(containerHeightPx: Float, velocityY: Float) {
        val startY = dismissDragY.floatValue
        if (startY <= 0f || containerHeightPx <= 1f) return
        cancelPullDismissSettle()
        val shouldDismiss = startY > containerHeightPx * 0.22f ||
            (startY > containerHeightPx * 0.08f && velocityY > pullDismissFlingVelocityPx)
        dismissSettleJob = scope.launch {
            if (shouldDismiss) {
                if (reducedMotion) {
                    dismissDragY.floatValue = containerHeightPx * 0.55f
                } else {
                    animate(
                        initialValue = startY,
                        targetValue = containerHeightPx * 0.92f,
                        initialVelocity = velocityY,
                        animationSpec = motion.fadeOutSpec()
                    ) { value, _ -> dismissDragY.floatValue = value }
                }
                requestAnimatedDismiss()
            } else {
                animate(
                    initialValue = startY,
                    targetValue = 0f,
                    initialVelocity = velocityY,
                    animationSpec = motion.settleSpec()
                ) { value, _ -> dismissDragY.floatValue = value }
            }
        }
    }

    val renderUnifiedBottomHud: @Composable (targetPhoto: PhotoItemEntity, videoScrubber: (@Composable () -> Unit)?) -> Unit =
        { targetPhoto, videoScrubber ->
            LightboxBottomHud(
                photo = targetPhoto,
                caption = if (targetPhoto.id == settledId && !pagerState.isScrollInProgress && !isDismissing) caption else null,
                footprintChrome = nestedNavigation,
                readerChrome = editorialReading,
                visible = showChrome,
                reducedMotion = editorialReading && reducedMotion,
                zoomScale = if (targetPhoto.id == currentPhoto.id) scale else 1f,
                videoScrubber = videoScrubber,
                onRestore = if (targetPhoto.photoStatus == PhotoStatus.TRASHED && onRestore != null) {
                    {
                        haptics.undoPulse()
                        onRestore(targetPhoto)
                        removeCurrentOrDismiss()
                    }
                } else null,
                onTrash = if (!editorialReading && canTrash(targetPhoto)) ({ trash(targetPhoto) }) else null,
                onFavorite = if (!editorialReading && canFavorite(targetPhoto)) ({ favorite(targetPhoto) }) else null,
                onKeep = if (!editorialReading && canKeep(targetPhoto)) ({ keep(targetPhoto) }) else null,
                onSecurePrivate = if (!editorialReading && canSecure(targetPhoto)) ({ secure(targetPhoto) }) else null,
                onRestorePrivate = if (targetPhoto.isPrivate && onRestorePrivate != null) {
                    {
                        haptics.undoPulse()
                        onRestorePrivate(targetPhoto)
                        removeCurrentOrDismiss()
                    }
                } else null,
                onOpenExif = if (!editorialReading) ::openExif else null,
                onShare = if (!editorialReading) shareAction(targetPhoto) else null
            )
        }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coordinates ->
                // Measured on the untransformed root: the pager's own graphicsLayer
                // transform must never feed back into the flight destination rect.
                val position = coordinates.positionInWindow()
                val size = coordinates.size
                pagerWindowRect = Rect(
                    left = position.x,
                    top = position.y,
                    right = position.x + size.width,
                    bottom = position.y + size.height
                )
            }
            .drawBehind {
                val reveal = revealAnim.value.coerceIn(0f, 1f)
                val viewportHeight = pagerWindowRect?.height?.coerceAtLeast(1f) ?: 1f
                val pullProgress = (dismissDragY.floatValue / viewportHeight).coerceIn(0f, 1f)
                drawRect(DecoScrimInk.copy(alpha = reveal * (1f - pullProgress * 0.55f)))
            }
            .focusable()
            .semantics(mergeDescendants = false) {
                isTraversalGroup = true
                contentDescription = lightboxContentDescription
                customActions = buildList {
                    if (actionPhotoId == null && currentIndex > 0) {
                        add(
                            CustomAccessibilityAction(previousPhotoLabel) {
                                scope.launch { pagerState.animateScrollToPage(currentIndex - 1) }
                                true
                            }
                        )
                    }
                    if (actionPhotoId == null && currentIndex < sessionPhotos.lastIndex) {
                        add(
                            CustomAccessibilityAction(nextPhotoLabel) {
                                scope.launch { pagerState.animateScrollToPage(currentIndex + 1) }
                                true
                            }
                        )
                    }
                    add(
                        CustomAccessibilityAction(closePreviewLabel) {
                            requestAnimatedDismiss()
                            true
                        }
                    )
                }
            }
            .pointerInput(Unit) {}
            .testTag("photo_detail_lightbox")
    ) {
        // Ambient blurred-pigment photo radiance behind sculpted darkroom veil
        BlurredAmbientPhotoBackdrop(
            photo = currentPhoto,
            alpha = 0.56f,
            blurRadius = 36.dp,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val reveal = revealAnim.value.coerceIn(0f, 1f)
                    alpha = reveal
                }
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val reveal = revealAnim.value.coerceIn(0f, 1f)
                    val viewportHeight = pagerWindowRect?.height?.coerceAtLeast(1f) ?: 1f
                    val pullProgress = (dismissDragY.floatValue / viewportHeight).coerceIn(0f, 1f)
                    val fade = reveal * (1f - pullProgress * 0.55f)
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to DecoScrimInk.copy(alpha = 0.56f * fade),
                            0.35f to DecoScrimInk.copy(alpha = 0.42f * fade),
                            0.65f to DecoScrimInk.copy(alpha = 0.42f * fade),
                            1f to DecoScrimInk.copy(alpha = 0.58f * fade)
                        )
                    )
                }
        )

        // HorizontalPager for prev/next photo browsing. At original scale a deliberate downward
        // pull follows the finger; releasing below the threshold springs back instead of closing.
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = scale <= 1.05f && actionPhotoId == null,
            key = { index -> sessionPhotos.getOrNull(index)?.id ?: index.toLong() },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val reveal = revealAnim.value.coerceIn(0f, 1f)
                    val destination = pagerWindowRect
                    val sourcePhotoId = if (isDismissing) currentPhoto.id else openingPhotoId
                    val source = if (reducedMotion) null else transitionRegistry?.boundsFor(PhotoSource(sourceOwner, sourcePhotoId))
                    if (
                        reveal < 0.999f &&
                        source != null && destination != null &&
                        destination.width > 1f && destination.height > 1f &&
                        source.width > 1f && source.height > 1f
                    ) {
                        val left = lerp(source.left, destination.left, reveal)
                        val top = lerp(source.top, destination.top, reveal)
                        val right = lerp(source.right, destination.right, reveal)
                        val bottom = lerp(source.bottom, destination.bottom, reveal)
                        val width = (right - left).coerceAtLeast(1f)
                        val height = (bottom - top).coerceAtLeast(1f)
                        val pullProgress = (dismissDragY.floatValue / destination.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
                        val pullScale = lerp(1f, 0.92f, pullProgress)
                        scaleX = (width / destination.width) * pullScale
                        scaleY = (height / destination.height) * pullScale
                        translationX = (left + width / 2f) - (destination.left + destination.width / 2f)
                        translationY = ((top + height / 2f) - (destination.top + destination.height / 2f)) + dismissDragY.floatValue
                        alpha = lerp(0.35f, 1f, reveal) * (1f - pullProgress * 0.28f)
                    } else {
                        val viewportHeight = destination?.height?.coerceAtLeast(1f) ?: 1f
                        val pullProgress = (dismissDragY.floatValue / viewportHeight).coerceIn(0f, 1f)
                        val pullScale = lerp(1f, 0.92f, pullProgress)
                        val combinedScale = if (reducedMotion || source == null) 1f else lerp(0.93f, 1f, reveal)
                        scaleX = combinedScale * pullScale
                        scaleY = combinedScale * pullScale
                        translationX = 0f
                        translationY = dismissDragY.floatValue
                        alpha = reveal * (1f - pullProgress * 0.28f)
                    }
                }
                .testTag("lightbox_pager")
        ) { pageIndex ->
            val pagePhoto = sessionPhotos.getOrNull(pageIndex) ?: return@HorizontalPager
            val isCurrentPage = pageIndex == pagerState.currentPage

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val absOffset = ((pagerState.currentPage - pageIndex) + pagerState.currentPageOffsetFraction)
                            .absoluteValue
                            .coerceIn(0f, 1f)
                        if (absOffset > 0.002f) {
                            val pageScale = lerp(1f, 0.93f, absOffset)
                            scaleX = pageScale
                            scaleY = pageScale
                            alpha = lerp(1f, 0.68f, absOffset)
                        }
                    }
            ) {
                val livePlaybackUri by produceState<String?>(
                    initialValue = null,
                    pagePhoto.contentUri,
                    pagePhoto.motionVideoUri,
                    pagePhoto.motionPhotoType
                ) {
                    if (!pagePhoto.isLivePhoto) {
                        value = null
                    } else {
                        value = withContext(Dispatchers.IO) {
                            MotionPhotoPlaybackResolver.resolvePlaybackUri(context, pagePhoto)
                        }
                    }
                }
                val liveVideoPhoto = remember(pagePhoto, livePlaybackUri) {
                    livePlaybackUri?.let { uri ->
                        pagePhoto.copy(
                            mediaType = MediaType.VIDEO.name,
                            durationMs = pagePhoto.motionVideoDurationMs,
                            contentUri = uri,
                            mimeType = "video/mp4"
                        )
                    }
                }
                val playableVideoPhoto = if (pagePhoto.isVideo) pagePhoto else liveVideoPhoto
                val pullDismissCoordinates = remember(pagePhoto.id) { mutableStateOf<LayoutCoordinates?>(null) }
                val pullDismissModifier = Modifier.lightboxPullDownDismiss(
                    enabled = { pagerState.currentPage == pageIndex && scale <= 1.02f && actionPhotoId == null },
                    dragY = dismissDragY,
                    coordinates = pullDismissCoordinates,
                    cancelSettle = ::cancelPullDismissSettle,
                    settle = ::settlePullDismiss
                )

                if (playableVideoPhoto != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(pullDismissModifier)
                    ) {
                        InlineVideoPlayer(
                            photo = playableVideoPhoto,
                            playWhenReady = isCurrentPage,
                            initialMuted = false,
                            fillCrop = false,
                            showFullControls = true,
                            showChrome = showChrome,
                            onToggleChrome = { showChrome = !showChrome },
                            pauseAfterCompletion = pagePhoto.isLivePhoto,
                            bottomDockOverlay = { scrubberContent ->
                                renderUnifiedBottomHud(pagePhoto, scrubberContent)
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(pullDismissModifier)
                            // Single-finger drags stay unconsumed at 1x so HorizontalPager can page.
                            .pointerInput(pagePhoto.id) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    var sawMultiTouch = false
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val pressedCount = event.changes.count { it.pressed }
                                        if (pressedCount == 0) break
                                        if (pressedCount >= 2) sawMultiTouch = true

                                        if (isCurrentPage && (sawMultiTouch || scale > 1.02f)) {
                                            val zoom = event.calculateZoom()
                                            val pan = event.calculatePan()
                                            val newScale = (scale * zoom).coerceIn(1f, 4.5f)
                                            scale = newScale
                                            if (newScale > 1.02f) {
                                                val maxShiftX = (size.width * (newScale - 1f)) / 2f
                                                val maxShiftY = (size.height * (newScale - 1f)) / 2f
                                                offset = Offset(
                                                    x = (offset.x + pan.x).coerceIn(-maxShiftX, maxShiftX),
                                                    y = (offset.y + pan.y).coerceIn(-maxShiftY, maxShiftY)
                                                )
                                            } else {
                                                offset = Offset.Zero
                                            }
                                            event.changes.forEach { pointerChange ->
                                                if (pointerChange.positionChanged()) pointerChange.consume()
                                            }
                                        }
                                    }
                                }
                            }
                            .pointerInput(pagePhoto.id) {
                                detectTapGestures(
                                    onTap = { showChrome = !showChrome },
                                    onDoubleTap = { tapOffset ->
                                        if (!isCurrentPage) return@detectTapGestures
                                        scope.launch {
                                            val targetScale = if (scale > 1.4f) 1f else 2.5f
                                            val startScale = scale
                                            val startOffset = offset
                                            val targetOffset = if (targetScale > 1.05f) {
                                                val centerX = size.width / 2f
                                                val centerY = size.height / 2f
                                                val maxShiftX = (size.width * (targetScale - 1f)) / 2f
                                                val maxShiftY = (size.height * (targetScale - 1f)) / 2f
                                                Offset(
                                                    x = ((centerX - tapOffset.x) * (targetScale - 1f)).coerceIn(-maxShiftX, maxShiftX),
                                                    y = ((centerY - tapOffset.y) * (targetScale - 1f)).coerceIn(-maxShiftY, maxShiftY)
                                                )
                                            } else {
                                                Offset.Zero
                                            }
                                            scaleAnim.snapTo(0f)
                                            scaleAnim.animateTo(
                                                targetValue = 1f,
                                                animationSpec = motion.settleSpec()
                                            ) {
                                                val t = value
                                                scale = startScale + (targetScale - startScale) * t
                                                offset = Offset(
                                                    x = startOffset.x + (targetOffset.x - startOffset.x) * t,
                                                    y = startOffset.y + (targetOffset.y - startOffset.y) * t
                                                )
                                            }
                                        }
                                    }
                                )
                            }
                    ) {
                        PhotoArtwork(
                            photo = pagePhoto,
                            contentDescription = pagePhoto.caption.ifBlank { photoPreviewFallback },
                            contentScale = ContentScale.Fit,
                            showVideoBadge = false,
                            downsampleTier = ImageDownsampleTier.LIGHTBOX_FULL,
                            containerColor = Color.Transparent,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    if (isCurrentPage) {
                                        scaleX = scale
                                        scaleY = scale
                                        translationX = offset.x
                                        translationY = offset.y
                                    }
                                }
                        )
                    }

                    Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                        renderUnifiedBottomHud(pagePhoto, null)
                    }
                }
            }
        }

        // Top High-Contrast Darkroom Header Scrim + Controls
        AnimatedVisibility(
            visible = showChrome,
            enter = when {
                editorialReading && reducedMotion -> EnterTransition.None
                reducedMotion -> fadeIn(animationSpec = motion.fadeInSpec())
                else -> fadeIn(animationSpec = motion.fadeInSpec()) +
                    slideInVertically(animationSpec = motion.fadeInSpec()) { -it / 3 }
            },
            exit = when {
                editorialReading && reducedMotion -> ExitTransition.None
                reducedMotion -> fadeOut(animationSpec = motion.fadeOutSpec())
                else -> fadeOut(animationSpec = motion.fadeOutSpec()) +
                    slideOutVertically(animationSpec = motion.fadeOutSpec()) { -it / 3 }
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .graphicsLayer {
                    alpha = revealAnim.value.coerceIn(0f, 1f)
                }
        ) {
            val config = LocalConfiguration.current
            val fontScale = LocalDensity.current.fontScale
            val topBadgeCount = (if (currentPhoto.isFavorite) 1 else 0) +
                (if (currentPhoto.isLivePhoto) 1 else 0) +
                (if (!editorialReading) 1 else 0)
            val stackBadges = config.screenWidthDp <= 380 || fontScale >= 1.25f || topBadgeCount >= 2
            @Composable fun closeControl() {
                if (nestedNavigation) {
                    ObsidianIconOrb(
                        iconKind = DecoIconKind.ARROW_BACK,
                        contentDescription = closePreviewLabel,
                        onClick = { requestAnimatedDismiss() },
                        color = DecoScrimInk.copy(alpha = 0.78f),
                        borderColor = DecoGoldOnPhoto.copy(alpha = 0.60f),
                        shape = RoundedCornerShape(3.dp),
                        iconSize = 20.dp,
                        modifier = Modifier.testTag("lightbox_close_button")
                    )
                } else ObsidianIconOrb(
                    iconKind = DecoIconKind.CLOSE,
                    contentDescription = closePreviewLabel,
                    onClick = { requestAnimatedDismiss() },
                    color = DecoScrimInk.copy(alpha = 0.78f),
                    modifier = Modifier.testTag("lightbox_close_button")
                )
            }
            @Composable fun metadata(modifier: Modifier) {
                Column(
                    horizontalAlignment = Alignment.Start,
                    modifier = modifier.testTag("lightbox_header_metadata")
                ) {
                    Text(
                        text = if (editorialReading) stringResource(
                            R.string.lightbox_reader_position, currentIndex + 1, sessionPhotos.size
                        ) else buildString {
                            append(formatPhotoDateTime(currentPhoto.takenAtMillis))
                            if (sessionPhotos.size > 1) {
                                append(" · ${currentIndex + 1}/${sessionPhotos.size}")
                            }
                        },
                        fontFamily = DecoDataFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.45.sp,
                        color = DecoPaperCream,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val metaLine = buildString {
                        if (currentPhoto.widthPx > 0 && currentPhoto.heightPx > 0) {
                            append("${currentPhoto.widthPx}×${currentPhoto.heightPx} · ")
                        }
                        append(formatStorageSize(currentPhoto.fileSizeBytes))
                        if (currentPhoto.isVideo) {
                            append(" · ${formatVideoDuration(currentPhoto.durationMs)}")
                        }
                    }
                    if (!editorialReading) Text(
                        text = metaLine,
                        fontFamily = DecoDataFontFamily,
                        fontSize = 11.sp,
                        letterSpacing = 0.35.sp,
                        color = DecoPaperCream.copy(alpha = 0.9f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            @Composable fun badges(modifier: Modifier) {
                FlowRow(
                    modifier = modifier,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (currentPhoto.isFavorite) {
                        Surface(
                            shape = RoundedCornerShape(3.dp),
                            color = DecoScrimInk.copy(alpha = 0.78f),
                            border = BorderStroke(1.dp, DecoGoldOnPhoto.copy(alpha = 0.62f)),
                            modifier = Modifier.testTag("lightbox_treasure_status_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                DecoIcon(
                                    kind = DecoIconKind.FAVORITE,
                                    color = DecoGoldOnPhoto,
                                    iconSize = 13.dp
                                )
                                Text(
                                    text = stringResource(R.string.lightbox_treasured_state),
                                    style = DecoType.Meta,
                                    color = DecoGoldOnPhoto
                                )
                            }
                        }
                    }

                    if (currentPhoto.isLivePhoto) {
                        LivePhotoDetailBadge()
                    }

                    // Reader chrome leaves the quality score in the existing Details drawer.
                    if (!editorialReading) Surface(
                        shape = RoundedCornerShape(3.dp),
                        color = DecoScrimInk.copy(alpha = 0.78f),
                        border = BorderStroke(1.dp, DecoGoldOnPhoto.copy(alpha = 0.62f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            DecoIcon(
                                kind = DecoIconKind.STAR,
                                color = DecoGoldOnPhoto,
                                iconSize = 13.dp
                            )
                            Text(
                                text = stringResource(R.string.comparison_quality_label, currentPhoto.qualityScore),
                                fontFamily = DecoDataFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                color = DecoGoldOnPhoto
                            )
                        }
                    }
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to DecoScrimInk.copy(alpha = 0.95f),
                            0.68f to DecoScrimInk.copy(alpha = 0.86f),
                            0.84f to DecoScrimInk.copy(alpha = 0.40f),
                            1f to DecoScrimInk.copy(alpha = 0f)
                        )
                    )
                    .windowInsetsPadding(
                        WindowInsets.statusBars
                            .union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    )
                    .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    closeControl()
                    metadata(Modifier.weight(1f))
                    if (!stackBadges) badges(Modifier)
                    if (editorialReading && !currentPhoto.isPrivate && currentPhoto.photoStatus != PhotoStatus.TRASHED) {
                        if (canFavorite(currentPhoto)) {
                            ObsidianIconOrb(
                                iconKind = DecoIconKind.FAVORITE,
                                contentDescription = stringResource(if (currentPhoto.isFavorite) R.string.lightbox_reader_remove_treasure else R.string.action_favorite),
                                onClick = {
                                    if (!isDismissing && !pagerState.isScrollInProgress && currentPhoto.id == settledId) {
                                        favorite(currentPhoto)
                                    }
                                },
                                tint = if (currentPhoto.isFavorite) DecoGoldOnPhoto else Color.White,
                                color = DecoScrimInk.copy(alpha = 0.78f),
                                borderColor = if (currentPhoto.isFavorite) DecoGoldOnPhoto else DecoGoldOnPhoto.copy(alpha = 0.35f),
                                iconSize = 19.dp,
                                modifier = Modifier.testTag("lightbox_reader_favorite_button")
                            )
                        }
                        ObsidianIconOrb(
                            iconKind = DecoIconKind.MORE_HORIZ,
                            contentDescription = stringResource(R.string.lightbox_reader_actions_title),
                            onClick = {
                                if (!isDismissing && !pagerState.isScrollInProgress &&
                                    currentPhoto.id == settledId && !currentPhoto.isPrivate &&
                                    currentPhoto.photoStatus != PhotoStatus.TRASHED) {
                                    actionPhotoId = currentPhoto.id
                                }
                            },
                            color = DecoScrimInk.copy(alpha = 0.78f),
                            iconSize = 20.dp,
                            modifier = Modifier.testTag("lightbox_reader_actions_button")
                        )
                    }
                }
                if (stackBadges && (!editorialReading || currentPhoto.isFavorite || currentPhoto.isLivePhoto)) {
                    badges(Modifier.align(Alignment.End))
                }
            }
        }
    }

    val actionTarget = currentPhoto.takeIf {
        editorialReading && !isDismissing && !pagerState.isScrollInProgress &&
            it.id == actionPhotoId && it.id == settledId && !it.isPrivate && it.photoStatus != PhotoStatus.TRASHED
    }
    if (actionTarget != null) {
        val id = actionTarget.id
        EditorialPhotoActions(
            isFavorite = actionTarget.isFavorite,
            onDismiss = { actionPhotoId = null },
            onDetails = { runReaderAction(id) { openExif() } },
            onFavorite = if (canFavorite(actionTarget)) ({ runReaderAction(id) { if (canFavorite(it)) favorite(it) } }) else null,
            onKeep = if (canKeep(actionTarget)) ({ runReaderAction(id) { if (canKeep(it)) keep(it) } }) else null,
            onShare = if (shareAction(actionTarget) != null) ({ runReaderAction(id) { shareAction(it)?.invoke() } }) else null,
            onSecure = if (canSecure(actionTarget)) ({ runReaderAction(id) { if (canSecure(it)) secure(it) } }) else null,
            onTrash = if (canTrash(actionTarget)) ({ runReaderAction(id) { if (canTrash(it)) trash(it) } }) else null
        )
    }
    if (showExifDrawer) {
        PhotoExifDetailDrawer(
            photo = currentPhoto,
            onDismiss = { showExifDrawer = false }
        )
    }
}

/**
 * Original-scale pull-to-dismiss shared by still photos and video playback. Horizontal movement
 * remains unconsumed so the pager keeps ownership; once the vertical axis wins, the drag is
 * directly coupled to [dragY] and can still be cancelled by pulling back before release.
 */
private fun Modifier.lightboxPullDownDismiss(
    enabled: () -> Boolean,
    dragY: MutableFloatState,
    coordinates: MutableState<LayoutCoordinates?>,
    cancelSettle: () -> Unit,
    settle: (containerHeightPx: Float, velocityY: Float) -> Unit
): Modifier = this
    .onGloballyPositioned { coordinates.value = it }
    .pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val velocityTracker = VelocityTracker()
        val downRootPosition = coordinates.value?.localToRoot(down.position) ?: down.position
        velocityTracker.addPosition(down.uptimeMillis, downRootPosition)
        var lastMoveUptimeMillis = down.uptimeMillis
        var lastRootPosition = downRootPosition
        var axisLock = 0
        var totalDx = 0f
        var totalDy = 0f
        while (true) {
            val event = awaitPointerEvent()
            val pressedCount = event.changes.count { it.pressed }
            val change = event.changes.firstOrNull { it.id == down.id }
            if (pressedCount == 0 || change == null) {
                if (axisLock == 2 && dragY.floatValue > 0f) {
                    val releaseUptimeMillis = change?.uptimeMillis ?: lastMoveUptimeMillis
                    val velocityY = if (releaseUptimeMillis - lastMoveUptimeMillis > 100L) {
                        0f
                    } else {
                        velocityTracker.calculateVelocity().y
                    }
                    settle(size.height.toFloat(), velocityY)
                }
                break
            }
            if (pressedCount >= 2) {
                axisLock = 1
                if (dragY.floatValue > 0f) dragY.floatValue = 0f
                continue
            }

            val rootPosition = coordinates.value?.localToRoot(change.position) ?: change.position
            if (rootPosition != lastRootPosition) {
                lastMoveUptimeMillis = change.uptimeMillis
                lastRootPosition = rootPosition
            }
            velocityTracker.addPosition(change.uptimeMillis, rootPosition)
            if (!enabled()) {
                axisLock = 1
                continue
            }
            val delta = change.positionChange()
            if (axisLock == 0) {
                totalDx += delta.x
                totalDy += delta.y
                if (totalDx.absoluteValue > viewConfiguration.touchSlop ||
                    totalDy.absoluteValue > viewConfiguration.touchSlop
                ) {
                    axisLock = if (
                        totalDy > 0f && totalDy.absoluteValue > totalDx.absoluteValue * 1.35f
                    ) 2 else 1
                }
            }
            if (axisLock == 2) {
                cancelSettle()
                change.consume()
                dragY.floatValue = (dragY.floatValue + delta.y).coerceIn(0f, size.height * 0.72f)
            }
        }
    }
}

@Composable
private fun LivePhotoDetailBadge() {
    Surface(
        shape = RoundedCornerShape(3.dp),
        color = DecoScrimInk.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, DecoGoldOnPhoto.copy(alpha = 0.62f)),
        modifier = Modifier.testTag("lightbox_live_badge")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            DecoIcon(
                kind = DecoIconKind.LIVE,
                color = DecoGoldOnPhoto,
                iconSize = 12.dp
            )
            Text(
                text = "LIVE",
                fontFamily = DecoDataFontFamily,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.9.sp,
                color = DecoGoldOnPhoto
            )
        }
    }
}

/**
 * Unified, single-layer darkroom bottom HUD that smoothly integrates protective scrim,
 * media caption/location, optional video transport scrubber, and high-contrast triage actions
 * with zero overlapping translucent boxes or shadow-bleed artifacts.
 */
@Composable
private fun LightboxBottomHud(
    photo: PhotoItemEntity,
    caption: (@Composable (PhotoItemEntity) -> Unit)?,
    footprintChrome: Boolean,
    readerChrome: Boolean,
    visible: Boolean,
    reducedMotion: Boolean,
    zoomScale: Float,
    videoScrubber: (@Composable () -> Unit)?,
    onRestore: (() -> Unit)?,
    onTrash: (() -> Unit)?,
    onFavorite: (() -> Unit)?,
    onKeep: (() -> Unit)?,
    onOpenExif: (() -> Unit)? = null,
    onSecurePrivate: (() -> Unit)? = null,
    onRestorePrivate: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null
) {
    val hasActions = onRestore != null || onRestorePrivate != null || onTrash != null || onFavorite != null || onKeep != null
    val motion = LocalMotion.current

    AnimatedVisibility(
        visible = visible,
        enter = if (reducedMotion) EnterTransition.None else fadeIn(animationSpec = motion.fadeInSpec()),
        exit = if (reducedMotion) ExitTransition.None else fadeOut(animationSpec = motion.fadeOutSpec()),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            contentAlignment = Alignment.BottomCenter,
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.20f to DecoScrimInk.copy(alpha = 0.66f),
                        0.55f to DecoScrimInk.copy(alpha = 0.90f),
                        1.0f to DecoScrimInk.copy(alpha = 0.95f)
                    )
                )
                .pointerInput(Unit) {}
                .windowInsetsPadding(
                    WindowInsets.navigationBars
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                )
                .padding(start = 16.dp, end = 16.dp, top = if (readerChrome) 16.dp else 28.dp, bottom = 14.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 540.dp),
                verticalArrangement = Arrangement.spacedBy(if (readerChrome) 4.dp else 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        val hasLocation = !photo.locationName.isNullOrBlank()
                        val hasCaptionLinks = caption != null
                        val editorialTitle = remember(photo.id, photo.caption, photo.locationName, photo.takenAtMillis, hasCaptionLinks) {
                            formatEditorialPhotoTitle(photo, includeDateFallback = !hasCaptionLinks)
                        }
                        if (hasLocation) {
                            val hasCaptionPlaceLink = hasCaptionLinks &&
                                com.example.ui.domain.LibraryDerivationEngine.hasValidLocation(photo)
                            if (hasCaptionPlaceLink) {
                                Text(
                                    text = editorialTitle,
                                    style = if (footprintChrome) DecoType.Place else DecoType.Heading,
                                    color = Color.White,
                                    maxLines = if (footprintChrome) 2 else 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    DecoIcon(
                                        kind = DecoIconKind.LOCATION,
                                        // 压照片暗 scrim：亮香槟金定位印迹（替代旧克莱因蓝 #8FB0FF）
                                        color = DecoGoldOnPhoto,
                                        iconSize = 14.dp
                                    )
                                    Text(
                                        text = photo.locationName.orEmpty(),
                                        style = if (footprintChrome) DecoType.Place else DecoType.Heading,
                                        color = Color.White,
                                        maxLines = if (footprintChrome) 2 else 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (photo.caption.isNotBlank() && (!readerChrome || !isMachineGeneratedFilename(photo.caption))) {
                                    Text(
                                        text = photo.caption,
                                        style = if (isMachineGeneratedFilename(photo.caption)) DecoType.Data else DecoType.Reading,
                                        color = Color.White.copy(alpha = 0.84f),
                                        maxLines = if (readerChrome) 2 else 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else if (editorialTitle.isNotEmpty()) {
                            Text(
                                text = editorialTitle,
                                style = if (footprintChrome) DecoType.Place else DecoType.Heading,
                                color = Color.White,
                                maxLines = if (footprintChrome) 2 else 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val showRawFilename = !readerChrome && photo.caption.isNotBlank() && isMachineGeneratedFilename(photo.caption)
                            if (showRawFilename) {
                                Text(
                                    text = photo.caption,
                                    style = DecoType.Data,
                                    color = Color.White.copy(alpha = 0.80f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (photo.isFavorite) {
                            Text(
                                text = formatTreasurePickupStatus(photo.favoritedAtMillis),
                                style = DecoType.Meta,
                                color = Color.White.copy(alpha = 0.64f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("lightbox_treasure_pickup_status")
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!photo.isVideo && zoomScale > 1.05f) {
                            // 变焦读数印签：画片语法——墨色底 + 金细线方角（替代旧玻璃胶囊 ObsidianGlassPill）
                            Row(
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(DecoScrimInk.copy(alpha = 0.72f))
                                    .border(1.dp, DecoGoldOnPhoto.copy(alpha = 0.55f), RoundedCornerShape(2.dp))
                            ) {
                                Text(
                                    text = String.format(Locale.US, "%.1f×", zoomScale),
                                    fontFamily = DecoDataFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    color = DecoGoldOnPhoto,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (onSecurePrivate != null) {
                            ObsidianIconOrb(
                                iconKind = DecoIconKind.LOCK,
                                contentDescription = stringResource(R.string.private_album_secure_action_cd),
                                onClick = onSecurePrivate,
                                color = DecoScrimInk.copy(alpha = 0.78f),
                                borderColor = DecoGoldOnPhoto.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(3.dp),
                                iconSize = 18.dp,
                                modifier = Modifier.testTag("lightbox_private_secure_button")
                            )
                        }
                        if (onShare != null) {
                            ObsidianIconOrb(
                                iconKind = DecoIconKind.SHARE,
                                contentDescription = stringResource(R.string.lightbox_share_cd),
                                onClick = onShare,
                                color = DecoScrimInk.copy(alpha = 0.78f),
                                borderColor = DecoGoldOnPhoto.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(3.dp),
                                iconSize = 18.dp,
                                modifier = Modifier.testTag("lightbox_share_button")
                            )
                        }
                        if (onOpenExif != null) {
                            ObsidianIconOrb(
                                iconKind = DecoIconKind.INFO,
                                contentDescription = stringResource(R.string.lightbox_exif_cd),
                                onClick = onOpenExif,
                                color = DecoScrimInk.copy(alpha = 0.78f),
                                borderColor = DecoGoldOnPhoto.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(3.dp),
                                iconSize = 18.dp,
                                modifier = Modifier.testTag("lightbox_exif_button")
                            )
                        }
                    }
                }

                caption?.invoke(photo)

                if (videoScrubber != null || hasActions) {
                    // 暗房媒体托盘：深墨底融入阅读 veil，仅用亮金发丝界定边界。
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lightbox_bottom_dock")
                            .clip(RoundedCornerShape(3.dp))
                            .background(DecoScrimInk.copy(alpha = 0.90f))
                            .border(1.dp, DecoGoldOnPhoto.copy(alpha = 0.42f), RoundedCornerShape(3.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (videoScrubber != null) {
                            videoScrubber()
                            if (hasActions) {
                                HorizontalDivider(
                                    thickness = 0.8.dp,
                                    color = DecoGoldOnPhoto.copy(alpha = 0.32f)
                                )
                            }
                        }

                        if (hasActions && footprintChrome) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (onRestore != null) {
                                    FootprintViewerAction(DecoIconKind.RESTORE, stringResource(R.string.action_restore),
                                        onRestore, Modifier.weight(1f).testTag("lightbox_restore_button"))
                                } else {
                                    onTrash?.let {
                                        FootprintViewerAction(DecoIconKind.DELETE,
                                            stringResource(R.string.nav_vault), it,
                                            Modifier.weight(1f).testTag("lightbox_trash_button"),
                                            description = stringResource(R.string.action_trash), danger = true)
                                    }
                                    onFavorite?.let {
                                        FootprintViewerAction(DecoIconKind.FAVORITE,
                                            stringResource(if (photo.isFavorite) R.string.lightbox_treasured_state else R.string.action_favorite),
                                            it, Modifier.weight(1f).testTag("lightbox_favorite_button"),
                                            description = stringResource(if (photo.isFavorite) R.string.lightbox_favorite_remove_cd else R.string.lightbox_favorite_add_cd),
                                            selected = photo.isFavorite)
                                    }
                                    onKeep?.let {
                                        FootprintViewerAction(DecoIconKind.CHECK, stringResource(R.string.action_keep),
                                            it, Modifier.weight(1f).testTag("lightbox_keep_button"))
                                    }
                                }
                            }
                        } else if (hasActions) {
                            // 决断印钮行：与弧形清理同语法（朱红实印/金环小章/金环印钮）
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (onRestore != null) {
                                    // 回收站流内还原：金环印钮（onRestore 仅在 photoStatus==TRASHED 时出现）
                                    DecoSealOrb(
                                        label = stringResource(R.string.action_restore),
                                        orbSize = 64.dp,
                                        tone = DecoOrbTone.GOLD_RING_HALO,
                                        onClick = onRestore,
                                        testTag = "lightbox_restore_button"
                                    )
                                } else if (onRestorePrivate != null) {
                                    val restorePrivateCd = stringResource(R.string.lightbox_restore_private_cd)
                                    Surface(
                                        onClick = onRestorePrivate,
                                        shape = RoundedCornerShape(3.dp),
                                        color = DecoGoldOnPhoto.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, DecoGoldOnPhoto.copy(alpha = 0.72f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .semantics {
                                                contentDescription = restorePrivateCd
                                            }
                                            .testTag("lightbox_restore_private_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                                        ) {
                                            DecoIcon(
                                                kind = DecoIconKind.UNLOCK,
                                                color = DecoGoldOnPhoto,
                                                iconSize = 18.dp
                                            )
                                            Text(
                                                text = stringResource(R.string.private_album_restore_short),
                                                style = DecoType.Action,
                                                color = DecoPaperCream
                                            )
                                        }
                                    }
                                } else {
                                    if (onTrash != null) {
                                        // 入站：朱红实印
                                        DecoSealOrb(
                                            label = stringResource(R.string.lightbox_move_to_trash_stamp),
                                            accessibilityLabel = stringResource(R.string.action_trash),
                                            labelFontSize = 12.sp,
                                            orbSize = 64.dp,
                                            tone = DecoOrbTone.VERM_SOLID,
                                            onClick = onTrash,
                                            testTag = "lightbox_trash_button"
                                        )
                                    }
                                    if (onFavorite != null) {
                                        // 珍藏：金环小章；已珍藏加外圈余辉（原型印钮纯美术字）
                                        DecoSealOrb(
                                            label = stringResource(if (photo.isFavorite) R.string.lightbox_treasured_state else R.string.action_favorite),
                                            orbSize = 54.dp,
                                            tone = if (photo.isFavorite) DecoOrbTone.GOLD_SOLID else DecoOrbTone.GOLD_RING,
                                            onClick = onFavorite,
                                            testTag = "lightbox_favorite_button",
                                            accessibilityLabel = if (photo.isFavorite) {
                                                stringResource(R.string.lightbox_favorite_remove_cd)
                                            } else {
                                                stringResource(R.string.lightbox_favorite_add_cd)
                                            }
                                        )
                                    }
                                    if (onKeep != null) {
                                        // 保留：金环印钮（外圈余辉）
                                        DecoSealOrb(
                                            label = stringResource(R.string.action_keep),
                                            orbSize = 64.dp,
                                            tone = DecoOrbTone.GOLD_RING_HALO,
                                            onClick = onKeep,
                                            testTag = "lightbox_keep_button"
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** In the atlas, use small editorial controls rather than the cleaner's large decision seals. */
@Composable
private fun FootprintViewerAction(
    icon: DecoIconKind,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
    description: String? = null,
    danger: Boolean = false,
    selected: Boolean = false
) {
    val ink = when {
        selected -> DecoInkDeep
        danger -> DecoPaperCream
        else -> DecoPaperCream
    }
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp).then(
            if (description == null) Modifier else Modifier.semantics { contentDescription = description }
        ),
        shape = RoundedCornerShape(3.dp),
        color = when {
            selected -> DecoGoldOnPhoto
            danger -> DecoVerm
            else -> Color.Transparent
        },
        border = BorderStroke(1.dp, DecoGoldOnPhoto.copy(alpha = 0.55f))
    ) {
        Column(Modifier.padding(horizontal = 4.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) {
            DecoIcon(icon, ink, selected = selected, iconSize = DecoIconSize.Field)
            Text(label, style = DecoType.Control, color = ink,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
