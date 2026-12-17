package com.example.ui.screens

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.PhotoItemEntity
import com.example.ui.PrivateVaultUnlocker
import com.example.ui.components.DecoBackLink
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconControl
import com.example.ui.components.DecoIconKind
import com.example.ui.components.DecoPaperGround
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.PhotoDetailLightbox
import com.example.ui.components.photoTransitionSource
import com.example.ui.screens.issue.DoubleRule
import com.example.ui.screens.issue.EditorialText
import com.example.ui.screens.issue.MonoLine
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoVermInk
import com.example.ui.theme.LocalMotion

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PrivateAlbumScreen(
    photos: List<PhotoItemEntity>,
    onBack: () -> Unit,
    onRestorePhoto: (PhotoItemEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var unlocked by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) unlocked = false
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            (context as? FragmentActivity)?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
    SideEffect {
        val window = (context as? FragmentActivity)?.window
        if (unlocked) window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    var previewPhoto by remember { mutableStateOf<PhotoItemEntity?>(null) }
    var unlockError by remember { mutableStateOf<String?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val motion = LocalMotion.current

    // Prune stale selections when items are restored or locked
    LaunchedEffect(photos, unlocked) {
        if (!unlocked) {
            selectionMode = false
            selectedIds = emptySet()
            previewPhoto = null
        } else {
            val validIds = photos.mapTo(HashSet()) { it.id }
            val pruned = selectedIds.filterTo(HashSet()) { it in validIds }
            if (pruned != selectedIds) selectedIds = pruned
            if (photos.isEmpty()) selectionMode = false
        }
    }

    BackHandler(enabled = selectionMode) {
        selectionMode = false
        selectedIds = emptySet()
    }

    fun triggerUnlock() {
        unlockError = null
        val activity = context as? FragmentActivity
        if (activity == null) {
            unlockError = context.getString(R.string.private_album_unlock_unavailable)
        } else {
            PrivateVaultUnlocker.authenticate(
                activity = activity,
                onUnlocked = {
                    unlockError = null
                    unlocked = true
                },
                onFailed = { reason ->
                    unlockError = reason ?: context.getString(R.string.private_album_unlock_failed)
                }
            )
        }
    }

    DecoPaperGround(modifier = modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = unlocked,
            transitionSpec = {
                motion.depthEnter(0.97f) togetherWith motion.fadeThroughExit()
            },
            label = "private_album_unlock_curtain",
            modifier = Modifier.fillMaxSize()
        ) { isUnlocked ->
            if (!isUnlocked) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        DecoBackLink(
                            parentLabel = stringResource(R.string.action_back),
                            onClick = onBack,
                            testTag = "private_album_back_button"
                        )
                    }

                    // Editorial Vault Seal Card
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = DecoMat.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.58f)),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 24.dp)
                            .widthIn(max = 420.dp)
                            .fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            MonoLine(
                                text = stringResource(R.string.private_album_kicker),
                                color = DecoGold
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(DecoGold.copy(alpha = 0.12f))
                                    .border(1.2.dp, DecoGold.copy(alpha = 0.72f), CircleShape)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(5.dp)
                                        .border(0.75.dp, DecoGold.copy(alpha = 0.32f), CircleShape)
                                )
                                DecoIcon(
                                    kind = DecoIconKind.LOCK,
                                    color = DecoGold,
                                    iconSize = 28.dp
                                )
                            }
                            Text(
                                text = stringResource(R.string.private_album_title),
                                style = EditorialText.disp(26.sp, DecoInkOnGround),
                                textAlign = TextAlign.Center
                            )
                            DoubleRule(
                                modifier = Modifier.fillMaxWidth(0.36f),
                                color = DecoGold.copy(alpha = 0.72f)
                            )
                            Text(
                                text = stringResource(R.string.private_album_locked_body),
                                style = DecoType.Reading,
                                color = DecoInkOnGround.copy(alpha = 0.74f),
                                textAlign = TextAlign.Center
                            )
                            unlockError?.let { message ->
                                Surface(
                                    shape = RoundedCornerShape(3.dp),
                                    color = DecoVermInk.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, DecoVermInk.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = message,
                                        style = DecoType.Meta,
                                        color = DecoVermInk,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                            .testTag("private_album_unlock_error")
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Surface(
                                onClick = ::triggerUnlock,
                                shape = RoundedCornerShape(3.dp),
                                color = DecoGold.copy(alpha = 0.92f),
                                border = BorderStroke(1.dp, DecoGold),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("private_album_unlock_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                                ) {
                                    DecoIcon(DecoIconKind.UNLOCK, DecoGroundDeep, iconSize = 18.dp)
                                    Text(
                                        text = stringResource(R.string.private_album_unlock_action),
                                        style = DecoType.Action,
                                        fontWeight = FontWeight.Bold,
                                        color = DecoGroundDeep
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                    ) {
                        // Editorial Unlocked Top Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            DecoIconControl(
                                kind = if (selectionMode) DecoIconKind.CLOSE else DecoIconKind.ARROW_BACK,
                                contentDescription = stringResource(R.string.action_back),
                                tint = DecoInkOnGround,
                                onClick = {
                                    if (selectionMode) {
                                        selectionMode = false
                                        selectedIds = emptySet()
                                    } else {
                                        onBack()
                                    }
                                },
                                modifier = Modifier.testTag("private_album_back_button")
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (selectionMode) {
                                        stringResource(R.string.private_album_selected_count, selectedIds.size)
                                    } else {
                                        stringResource(R.string.private_album_title)
                                    },
                                    style = EditorialText.disp(20.sp, DecoInkOnGround),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.private_album_count, photos.size),
                                    style = DecoType.Meta,
                                    color = DecoGold.copy(alpha = 0.85f),
                                    maxLines = 1
                                )
                            }
                            if (photos.isNotEmpty()) {
                                TextButton(
                                    onClick = {
                                        if (selectionMode) {
                                            selectionMode = false
                                            selectedIds = emptySet()
                                        } else {
                                            selectionMode = true
                                        }
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("private_album_select_toggle")
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (selectionMode) R.string.private_album_cancel_select
                                            else R.string.private_album_select_mode
                                        ),
                                        style = DecoType.ActionCompact,
                                        color = DecoGold
                                    )
                                }
                            }
                            DecoIconControl(
                                kind = DecoIconKind.LOCK,
                                contentDescription = stringResource(R.string.private_album_lock_now_cd),
                                tint = DecoGold,
                                onClick = {
                                    selectionMode = false
                                    selectedIds = emptySet()
                                    previewPhoto = null
                                    unlocked = false
                                },
                                modifier = Modifier.testTag("private_album_lock_button")
                            )
                        }

                        DoubleRule(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            color = DecoGold.copy(alpha = 0.55f)
                        )

                        if (photos.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .navigationBarsPadding()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.widthIn(max = 360.dp)
                                ) {
                                    DecoIcon(DecoIconKind.LOCK, DecoGold.copy(alpha = 0.55f), iconSize = 32.dp)
                                    Text(
                                        text = stringResource(R.string.private_album_empty_title),
                                        style = DecoType.Heading,
                                        color = DecoInkOnGround,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = stringResource(R.string.private_album_empty_body_updated),
                                        style = DecoType.Reading,
                                        color = DecoInkOnGround.copy(alpha = 0.68f),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        } else {
                            val fontScale = LocalDensity.current.fontScale
                            val minTileSize = if (fontScale >= 1.3f) 150.dp else 104.dp
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minTileSize),
                                contentPadding = PaddingValues(
                                    start = 10.dp,
                                    end = 10.dp,
                                    top = 10.dp,
                                    bottom = (if (selectionMode) 96.dp else 18.dp) + navBarBottom
                                ),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("private_album_grid")
                            ) {
                                items(photos, key = { it.id }) { photo ->
                                    val isSelected = photo.id in selectedIds
                                    val mediaTypeLabel = stringResource(
                                        if (photo.isVideo) R.string.media_filter_videos else R.string.media_filter_photos
                                    )
                                    val mediaDescription = stringResource(
                                        R.string.private_album_media_cd,
                                        mediaTypeLabel,
                                        photo.year,
                                        photo.month,
                                        photo.day,
                                        photo.caption.takeIf { it.isNotBlank() }
                                            ?: stringResource(R.string.private_album_media_no_caption)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .animateItem(placementSpec = motion.settleSpec())
                                            .aspectRatio(1f)
                                            .photoTransitionSource(photo.id)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(DecoGroundDeep)
                                            .then(
                                                if (isSelected) Modifier.border(2.dp, DecoGold, RoundedCornerShape(3.dp))
                                                else Modifier
                                            )
                                            .combinedClickable(
                                                role = Role.Button,
                                                onClick = {
                                                    if (selectionMode) {
                                                        selectedIds = if (isSelected) selectedIds - photo.id else selectedIds + photo.id
                                                    } else {
                                                        previewPhoto = photo
                                                    }
                                                },
                                                onLongClick = {
                                                    selectionMode = true
                                                    selectedIds = selectedIds + photo.id
                                                }
                                            )
                                            .semantics { contentDescription = mediaDescription }
                                            .testTag("private_album_item_${photo.id}")
                                    ) {
                                        PhotoArtwork(
                                            photo = photo,
                                            contentDescription = photo.caption,
                                            modifier = Modifier.fillMaxSize(),
                                            showVideoBadge = true,
                                            showFormatBadge = false
                                        )
                                        if (selectionMode) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(6.dp)
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isSelected) DecoGold else DecoGroundDeep.copy(alpha = 0.62f)
                                                    )
                                                    .border(
                                                        1.2.dp,
                                                        if (isSelected) DecoGold else DecoPaperCream.copy(alpha = 0.8f),
                                                        CircleShape
                                                    )
                                            ) {
                                                if (isSelected) {
                                                    DecoIcon(DecoIconKind.CHECK, DecoGroundDeep, iconSize = 14.dp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Bottom Editorial Batch-Restore Bar in Selection Mode
                    AnimatedVisibility(
                        visible = selectionMode,
                        enter = slideInVertically { it },
                        exit = slideOutVertically { it },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    ) {
                        val allSelected = photos.isNotEmpty() && selectedIds.size == photos.size
                        Surface(
                            color = DecoMat.copy(alpha = 0.96f),
                            border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.48f)),
                            shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                TextButton(
                                    onClick = {
                                        selectedIds = if (allSelected) emptySet() else photos.mapTo(HashSet()) { it.id }
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (allSelected) R.string.private_album_deselect_all
                                            else R.string.private_album_select_all
                                        ),
                                        style = DecoType.ActionCompact,
                                        color = DecoGold
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                Surface(
                                    onClick = {
                                        val targets = photos.filter { it.id in selectedIds }
                                        targets.forEach(onRestorePhoto)
                                        selectedIds = emptySet()
                                        selectionMode = false
                                    },
                                    enabled = selectedIds.isNotEmpty(),
                                    shape = RoundedCornerShape(3.dp),
                                    color = if (selectedIds.isNotEmpty()) DecoGold else DecoGold.copy(alpha = 0.28f),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("private_album_batch_restore_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        DecoIcon(DecoIconKind.UNLOCK, DecoGroundDeep, iconSize = 16.dp)
                                        Text(
                                            text = stringResource(R.string.private_album_restore_batch, selectedIds.size),
                                            style = DecoType.ActionCompact,
                                            fontWeight = FontWeight.Bold,
                                            color = DecoGroundDeep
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

    previewPhoto?.let { photo ->
        val current = photos.firstOrNull { it.id == photo.id }
        if (current == null) {
            previewPhoto = null
        } else {
            PhotoDetailLightbox(
                photo = current,
                photos = photos,
                initialIndex = photos.indexOfFirst { it.id == current.id }.coerceAtLeast(0),
                onRestorePrivate = onRestorePhoto,
                onDismiss = { previewPhoto = null }
            )
        }
    }
}
