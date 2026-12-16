package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.view.WindowManager
import com.example.R
import com.example.data.PhotoItemEntity
import com.example.ui.PrivateVaultUnlocker
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconControl
import com.example.ui.components.DecoIconKind
import com.example.ui.components.DecoIconSize
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.PhotoDetailLightbox
import com.example.ui.components.photoTransitionSource
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoVermInk
import com.example.ui.theme.LocalMotion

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
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val motion = LocalMotion.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DecoGround)
    ) {
        AnimatedContent(
            targetState = unlocked,
            transitionSpec = {
                motion.depthEnter(0.97f) togetherWith motion.fadeThroughExit()
            },
            label = "private_album_unlock_curtain",
            modifier = Modifier.fillMaxSize()
        ) { isUnlocked ->
            if (!isUnlocked) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        modifier = Modifier
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                DecoIcon(
                    kind = DecoIconKind.LOCK,
                    color = DecoGold,
                    iconSize = 38.dp
                )
                Text(
                    text = stringResource(R.string.private_album_title),
                    style = DecoType.Page,
                    color = DecoInkOnGround,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.private_album_locked_body),
                    style = DecoType.Reading,
                    color = DecoInkOnGround.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center
                )
                unlockError?.let { message ->
                    Text(
                        text = message,
                        style = DecoType.Meta,
                        color = DecoVermInk,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("private_album_unlock_error")
                    )
                }
                TextButton(
                    onClick = {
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
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(DecoMat)
                        .testTag("private_album_unlock_button")
                ) {
                    Text(stringResource(R.string.private_album_unlock_action), style = DecoType.Action, color = DecoGold)
                }
                TextButton(
                    onClick = onBack,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("private_album_back_button")
                ) {
                    Text(stringResource(R.string.action_back), style = DecoType.Action, color = DecoInkOnGround)
                }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DecoIconControl(
                        kind = DecoIconKind.ARROW_BACK,
                        contentDescription = stringResource(R.string.action_back),
                        tint = DecoInkOnGround,
                        onClick = onBack,
                        modifier = Modifier.testTag("private_album_back_button")
                    )
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.private_album_title), style = DecoType.Heading, color = DecoInkOnGround)
                        Text(
                            stringResource(R.string.private_album_count, photos.size),
                            style = DecoType.Meta,
                            color = DecoInkOnGround.copy(alpha = 0.68f)
                        )
                    }
                    DecoIcon(kind = DecoIconKind.LOCK, color = DecoGold, iconSize = DecoIconSize.Navigation)
                }
                if (photos.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            stringResource(R.string.private_album_empty_title),
                            style = DecoType.Heading,
                            color = DecoInkOnGround,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            stringResource(R.string.private_album_empty_body),
                            style = DecoType.Reading,
                            color = DecoInkOnGround.copy(alpha = 0.68f),
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    val fontScale = LocalDensity.current.fontScale
                    val minTileSize = if (fontScale >= 1.3f) 180.dp else 104.dp
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minTileSize),
                        contentPadding = PaddingValues(
                            start = 10.dp,
                            end = 10.dp,
                            top = 8.dp,
                            bottom = 16.dp + navBarBottom
                        ),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxSize().testTag("private_album_grid")
                    ) {
                        items(photos, key = { it.id }) { photo ->
                            val mediaTypeLabel = stringResource(
                                if (photo.isVideo) R.string.media_filter_videos else R.string.media_filter_photos
                            )
                            val mediaDescription = stringResource(
                                R.string.private_album_media_cd,
                                mediaTypeLabel,
                                photo.year,
                                photo.month,
                                photo.day,
                                photo.caption?.takeIf { it.isNotBlank() }
                                    ?: stringResource(R.string.private_album_media_no_caption)
                            )
                            val restoreDescription = stringResource(R.string.private_album_restore_cd, mediaTypeLabel)
                            Box(
                                modifier = Modifier
                                    .animateItem(placementSpec = motion.settleSpec())
                                    .aspectRatio(1f)
                                    .photoTransitionSource(photo.id)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(DecoGroundDeep)
                                    .clickable(role = Role.Button) { previewPhoto = photo }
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
                                Surface(
                                    color = DecoMat.copy(alpha = 0.92f),
                                    shape = RoundedCornerShape(2.dp),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(5.dp)
                                    ) {
                                        TextButton(
                                            onClick = { onRestorePhoto(photo) },
                                            modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp)
                                                .semantics { contentDescription = restoreDescription }
                                                .testTag("private_album_restore_${photo.id}")
                                        ) {
                                        Text(
                                            stringResource(R.string.private_album_restore_short),
                                            style = DecoType.Meta,
                                            color = DecoGold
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

    previewPhoto?.let { photo ->
        val current = photos.firstOrNull { it.id == photo.id }
        if (current == null) {
            previewPhoto = null
        } else {
            PhotoDetailLightbox(
                photo = current,
                photos = photos,
                initialIndex = photos.indexOfFirst { it.id == current.id }.coerceAtLeast(0),
                onDismiss = { previewPhoto = null }
            )
        }
    }
}
