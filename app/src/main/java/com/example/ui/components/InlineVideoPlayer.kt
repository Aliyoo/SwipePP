package com.example.ui.components

import com.example.ui.theme.MotionTokens
import android.net.Uri
import android.os.Looper
import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.data.privatevault.PrivateVaultDataSource
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGoldOnPhoto
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoScrimInk
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.SurfaceMuted
import com.example.ui.theme.DecoDataFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Embedded inline Media3 ExoPlayer (TextureView-backed) that works cleanly inside both
 * full-screen Lightbox dialogs and 3D-transformed Arc Cleaner cards without SurfaceView clipping issues.
 * Gracefully renders a live animated preview for bundled demo video placeholders that lack a local URI.
 */
@OptIn(UnstableApi::class)
@Composable
fun InlineVideoPlayer(
    photo: PhotoItemEntity,
    modifier: Modifier = Modifier,
    playWhenReady: Boolean = true,
    initialMuted: Boolean = false,
    initialPositionMs: Long = 0L,
    fillCrop: Boolean = false,
    showFullControls: Boolean = true,
    showChrome: Boolean = true,
    onToggleChrome: (() -> Unit)? = null,
    onOpenFullscreen: (() -> Unit)? = null,
    onFullscreenPlaybackState: ((positionMs: Long, isMuted: Boolean) -> Unit)? = null,
    onPlaybackCheckpoint: ((positionMs: Long, isMuted: Boolean) -> Unit)? = null,
    pauseAfterCompletion: Boolean = false,
    bottomDockOverlay: (@Composable (scrubberContent: @Composable () -> Unit) -> Unit)? = null,
    posterPhoto: PhotoItemEntity = photo,
    cardPlayback: Boolean = false,
    cardInputEnabled: Boolean = true
) {
    val contentUri = photo.contentUri?.takeIf { it.isNotBlank() }

    if (contentUri == null) {
        SampleVideoInlinePreview(
            photo = photo,
            playWhenReady = playWhenReady,
            fillCrop = fillCrop,
            showFullControls = showFullControls,
            showChrome = showChrome,
            onToggleChrome = onToggleChrome,
            onOpenFullscreen = onOpenFullscreen,
            bottomDockOverlay = bottomDockOverlay,
            cardPlayback = cardPlayback,
            cardInputEnabled = cardInputEnabled,
            modifier = modifier
        )
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isPlaying by remember(contentUri) { mutableStateOf(playWhenReady) }
    var wantsPlayback by remember(contentUri) { mutableStateOf(playWhenReady) }
    var isMuted by remember(contentUri) { mutableStateOf(initialMuted) }
    var isBuffering by remember(contentUri) { mutableStateOf(true) }
    var hasRenderedFirstFrame by remember(contentUri) { mutableStateOf(false) }
    var playbackError by remember(contentUri) { mutableStateOf<String?>(null) }
    var positionMs by remember(contentUri) { mutableLongStateOf(0L) }
    var durationMs by remember(contentUri) { mutableLongStateOf(photo.durationMs.coerceAtLeast(1L)) }
    var isScrubbing by remember(contentUri) { mutableStateOf(false) }
    var openingFullscreen by remember(contentUri) { mutableStateOf(false) }
    var scrubFraction by remember(contentUri) { mutableFloatStateOf(0f) }
    val currentPlayWhenReady by rememberUpdatedState(playWhenReady)

    val playerState = remember(contentUri) { mutableStateOf<ExoPlayer?>(null) }
    LaunchedEffect(playerState) {
        var created: ExoPlayer? = null
        try {
            // Composition can be evaluated off the UI thread. Attach and prepare the
            // player on the UI looper, not inside a speculative remember calculation.
            withContext(Dispatchers.Main.immediate) {
                val builder = ExoPlayer.Builder(context).setLooper(Looper.getMainLooper())
                if (contentUri.startsWith("privatevault://")) {
                    builder.setMediaSourceFactory(
                        ProgressiveMediaSource.Factory(PrivateVaultDataSource.Factory(context))
                    )
                }
                val player = builder.build()
                created = player
                player.repeatMode = if (pauseAfterCompletion) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
                player.volume = if (initialMuted) 0f else 1f
                player.setMediaItem(MediaItem.fromUri(Uri.parse(contentUri)), initialPositionMs.coerceAtLeast(0L))
                player.playWhenReady = currentPlayWhenReady
                playerState.value = player
            }
            awaitCancellation()
        } finally {
            withContext(NonCancellable + Dispatchers.Main.immediate) { created?.release() }
        }
    }
    val exoPlayer = playerState.value
    if (exoPlayer == null) {
        PhotoArtwork(
            photo = posterPhoto,
            contentDescription = if (cardPlayback) null else posterPhoto.caption,
            contentScale = if (fillCrop) ContentScale.Crop else ContentScale.Fit,
            showVideoBadge = false,
            containerColor = if (fillCrop && cardPlayback) SurfaceMuted else Color.Transparent,
            modifier = modifier.fillMaxSize()
        )
        return
    }

    // Sync external playWhenReady (e.g. when Arc Cleaner card scrolls in/out of focus)
    LaunchedEffect(exoPlayer, playWhenReady) {
        if (playWhenReady && playbackError != null && exoPlayer.playbackState == Player.STATE_IDLE) {
            exoPlayer.prepare()
        }
        exoPlayer.playWhenReady = playWhenReady
        if (!playWhenReady) {
            exoPlayer.pause()
        }
    }

    LaunchedEffect(exoPlayer, isMuted) {
        exoPlayer.volume = if (isMuted) 0f else 1f
    }

    DisposableEffect(exoPlayer, lifecycleOwner) {
        var lifecyclePauseIntent: Boolean? = null
        var lifecyclePaused = false
        val listener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!lifecyclePaused) {
                    wantsPlayback = playWhenReady
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    playbackError = null
                    val actualDur = exoPlayer.duration
                    if (actualDur > 0L) durationMs = actualDur
                }
                if (state == Player.STATE_ENDED && pauseAfterCompletion && exoPlayer.playWhenReady) {
                    exoPlayer.pause()
                    positionMs = exoPlayer.duration.coerceAtLeast(exoPlayer.currentPosition).coerceAtLeast(0L)
                    isPlaying = false
                }
            }

            override fun onRenderedFirstFrame() {
                hasRenderedFirstFrame = true
                isBuffering = false
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                playbackError = context.getString(R.string.video_decode_error)
            }
        }
        exoPlayer.addListener(listener)

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    if (lifecyclePauseIntent == null) {
                        // Capture the user's playback intent before pause() changes
                        // playWhenReady and onIsPlayingChanged reports false.
                        lifecyclePauseIntent = exoPlayer.playWhenReady
                    }
                    lifecyclePaused = true
                    exoPlayer.pause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    val shouldResume = lifecyclePauseIntent == true && currentPlayWhenReady
                    if (!currentPlayWhenReady) wantsPlayback = false
                    lifecyclePauseIntent = null
                    lifecyclePaused = false
                    if (shouldResume) exoPlayer.play()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        // Register listeners before prepare so a fast clip cannot paint its first
        // frame while the poster is still waiting for an unobserved callback.
        if (exoPlayer.playbackState == Player.STATE_IDLE) exoPlayer.prepare()

        onDispose {
            if (!openingFullscreen) {
                onPlaybackCheckpoint?.invoke(exoPlayer.currentPosition.coerceAtLeast(0L), exoPlayer.volume <= 0f)
            }
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.removeListener(listener)
        }
    }

    // Smooth timeline polling while playing
    LaunchedEffect(exoPlayer, isPlaying, isScrubbing) {
        while (true) {
            if (!isScrubbing) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration.takeIf { it > 0L } ?: durationMs
                positionMs = pos
                durationMs = dur.coerceAtLeast(1L)
            }
            delay(if (isPlaying) 120L else 350L)
        }
    }

    val togglePlayPause: () -> Unit = {
        if (playbackError != null) {
            playbackError = null
            isBuffering = true
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        } else if (if (cardPlayback) exoPlayer.playWhenReady else exoPlayer.isPlaying) {
            exoPlayer.pause()
            isPlaying = false
        } else {
            val replayFromEnd = pauseAfterCompletion && (
                exoPlayer.playbackState == Player.STATE_ENDED ||
                    (durationMs > 1L && positionMs >= durationMs)
                )
            if (replayFromEnd) {
                exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(contentUri)), 0L)
                exoPlayer.prepare()
            }
            exoPlayer.playWhenReady = true
            isPlaying = true
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .testTag("inline_video_player")
    ) {
        // Real TextureView-backed ExoPlayer surface (tap surface lives behind overlay controls)
        Box(
            modifier = if (cardPlayback) Modifier.fillMaxSize() else Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        if (showFullControls && onToggleChrome != null) {
                            onToggleChrome()
                        } else {
                            togglePlayPause()
                        }
                    }
                )
        ) {
            AndroidView(
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.view_inline_video_player, null, false) as PlayerView).apply {
                    player = exoPlayer
                    resizeMode = if (fillCrop) {
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    } else {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                    useController = false
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
                view.resizeMode = if (fillCrop) {
                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                } else {
                    AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
            },
                onRelease = { view ->
                    view.player = null
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Poster frame remains visible until first decoded video frame paints (zero black flash)
        if (!hasRenderedFirstFrame || playbackError != null) {
            PhotoArtwork(
                photo = posterPhoto,
                contentDescription = if (cardPlayback) null else posterPhoto.caption,
                contentScale = if (fillCrop) ContentScale.Crop else ContentScale.Fit,
                showVideoBadge = false,
                downsampleTier = ImageDownsampleTier.HERO_CARD,
                containerColor = if (!fillCrop || showFullControls || !cardPlayback) Color.Transparent else SurfaceMuted,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Buffering spinner（摩登画报：深墨印底 + 金色转轮，压视频暗 scrim 保证可读）
        if (isBuffering && playbackError == null && (if (cardPlayback) wantsPlayback else playWhenReady)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(DecoScrimInk.copy(alpha = 0.72f))
                    .border(1.dp, DecoGold.copy(alpha = 0.55f), CircleShape)
            ) {
                CircularProgressIndicator(
                    color = DecoGold,
                    strokeWidth = 2.4.dp,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Playback error recovery pill（摩登画报朱红小签：朱底 + 纸黄字 + 纸黄受光边）
        if (playbackError != null) {
            Surface(
                shape = RoundedCornerShape(3.dp),
                color = DecoVerm,
                border = BorderStroke(0.9.dp, DecoPaperCream.copy(alpha = 0.25f)),
                modifier = if (cardPlayback) Modifier else Modifier.clickable { togglePlayPause() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DecoIcon(
                        kind = DecoIconKind.REFRESH,
                        color = DecoPaperCream,
                        iconSize = 16.dp,
                        contentDescription = if (cardPlayback) null else stringResource(R.string.video_retry_playback)
                    )
                    Text(
                        text = stringResource(R.string.video_error_retry_text, playbackError.orEmpty()),
                        style = DecoType.Reading,
                        color = DecoPaperCream
                    )
                }
            }
        }

        // Center play cue appears only when the bottom transport is hidden; this avoids duplicate controls.
        AnimatedVisibility(
            visible = !cardPlayback && playbackError == null && !isPlaying && (!showFullControls || !showChrome),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            DecoVideoInkOrb(
                iconKind = if (isPlaying) DecoIconKind.PAUSE else DecoIconKind.PLAY,
                contentDescription = stringResource(if (isPlaying) R.string.video_pause else R.string.cd_play_video),
                onClick = togglePlayPause,
                size = if (showFullControls) 58.dp else 54.dp,
                iconSize = if (showFullControls) 30.dp else 28.dp,
                modifier = Modifier.testTag("inline_video_play_pause")
            )
        }

        if (cardPlayback) {
            ReviewCardPlaybackOverlay(
                playing = wantsPlayback,
                enabled = cardInputEnabled,
                failed = playbackError != null,
                motion = posterPhoto.isLivePhoto,
                mediaDescription = posterPhoto.caption,
                onToggle = togglePlayPause
            )
        }

        if (showFullControls) {
            val scrubberContent: @Composable () -> Unit = {
                if (playbackError == null) {
                    val safeDuration = durationMs.coerceAtLeast(1L)
                    val displayPos = if (isScrubbing) (scrubFraction * safeDuration).toLong() else positionMs
                    val sliderValue = if (isScrubbing) {
                        scrubFraction
                    } else {
                        (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DecoSealChipButton(
                            iconKind = if (isPlaying) DecoIconKind.PAUSE else DecoIconKind.PLAY,
                            contentDescription = stringResource(if (isPlaying) R.string.video_pause else R.string.cd_play_video),
                            onClick = togglePlayPause,
                            modifier = Modifier.testTag("inline_video_dock_play_pause")
                        )

                        Text(
                            text = formatVideoDuration(displayPos),
                            fontFamily = DecoDataFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DecoPaperCream
                        )

                        Slider(
                            value = sliderValue,
                            onValueChange = { fraction ->
                                isScrubbing = true
                                scrubFraction = fraction.coerceIn(0f, 1f)
                            },
                            onValueChangeFinished = {
                                val seekTarget = (scrubFraction * safeDuration).toLong()
                                exoPlayer.seekTo(seekTarget)
                                positionMs = seekTarget
                                isScrubbing = false
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = DecoPaperCream,
                                activeTrackColor = DecoGoldOnPhoto,
                                inactiveTrackColor = DecoPaperCream.copy(alpha = 0.24f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(28.dp)
                                .testTag("inline_video_scrubber")
                        )

                        Text(
                            text = formatVideoDuration(safeDuration),
                            fontFamily = DecoDataFontFamily,
                            fontSize = 12.sp,
                            color = DecoPaperCream.copy(alpha = 0.66f)
                        )

                        DecoSealChipButton(
                            iconKind = if (isMuted) DecoIconKind.VOLUME_OFF else DecoIconKind.VOLUME,
                            contentDescription = stringResource(if (isMuted) R.string.video_unmute else R.string.video_mute),
                            onClick = { isMuted = !isMuted },
                            modifier = Modifier.testTag("inline_video_mute_toggle")
                        )
                    }
                }
            }

            if (bottomDockOverlay != null) {
                Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                    bottomDockOverlay(scrubberContent)
                }
            } else {
                AnimatedVisibility(
                    visible = showChrome && playbackError == null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                ) {
                    DecoDarkTransportPanel(modifier = Modifier.fillMaxWidth()) {
                        scrubberContent()
                    }
                }
            }
        } else {
            // Stage 2: Compact Card-Inline Overlay Controls (Arc Cleaner Card) —
            // no horizontal progress bar inside the card to avoid conflicting with HorizontalPager swipes.
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 深墨时间签（压视频暗 scrim + 金发丝描边 + 纸黄字，可读性红线组合）
                Surface(
                    shape = RoundedCornerShape(3.dp),
                    color = DecoScrimInk.copy(alpha = 0.78f),
                    border = BorderStroke(0.9.dp, DecoGold.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "${formatVideoDuration(positionMs)} / ${formatVideoDuration(durationMs)}",
                        fontFamily = DecoDataFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = DecoPaperCream,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecoVideoInkOrb(
                        iconKind = if (isMuted) DecoIconKind.VOLUME_OFF else DecoIconKind.VOLUME,
                        contentDescription = stringResource(if (isMuted) R.string.video_unmute else R.string.video_mute),
                        onClick = { isMuted = !isMuted },
                        size = 44.dp,
                        iconSize = 18.dp,
                        modifier = Modifier.testTag("card_video_mute_toggle")
                    )

                    if (onOpenFullscreen != null) {
                        DecoVideoInkOrb(
                            iconKind = DecoIconKind.FULLSCREEN,
                            contentDescription = stringResource(R.string.video_fullscreen),
                            onClick = {
                                openingFullscreen = true
                                onFullscreenPlaybackState?.invoke(exoPlayer.currentPosition.coerceAtLeast(0L), exoPlayer.volume <= 0f)
                                exoPlayer.pause()
                                exoPlayer.stop()
                                onOpenFullscreen()
                            },
                            size = 44.dp,
                            iconSize = 18.dp,
                            modifier = Modifier.testTag("card_video_fullscreen_button")
                        )
                    }
                }
            }
        }
    }
}

/**
 * Smooth inline animated cinema preview for bundled sample demo video entries (which have no local MP4 file).
 */
@Composable
private fun SampleVideoInlinePreview(
    photo: PhotoItemEntity,
    playWhenReady: Boolean,
    fillCrop: Boolean,
    showFullControls: Boolean,
    showChrome: Boolean,
    onToggleChrome: (() -> Unit)?,
    onOpenFullscreen: (() -> Unit)?,
    bottomDockOverlay: (@Composable (scrubberContent: @Composable () -> Unit) -> Unit)? = null,
    modifier: Modifier = Modifier,
    cardPlayback: Boolean = false,
    cardInputEnabled: Boolean = true
) {
    var isPlaying by remember(photo.id) { mutableStateOf(playWhenReady) }
    val lifecycleOwner = LocalLifecycleOwner.current
    if (cardPlayback) {
        DisposableEffect(lifecycleOwner, photo.id) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) isPlaying = false
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
    }
    val totalMs = photo.durationMs.coerceAtLeast(12_000L)
    var elapsedMs by remember(photo.id) { mutableLongStateOf(0L) }

    LaunchedEffect(playWhenReady) {
        isPlaying = playWhenReady
    }

    LaunchedEffect(isPlaying, totalMs) {
        while (isPlaying) {
            delay(100L)
            elapsedMs += 100L
            if (elapsedMs >= totalMs) {
                if (cardPlayback) isPlaying = false else elapsedMs %= totalMs
            }
        }
    }

    val kenBurnsScale = if (cardPlayback) {
        val scale by animateFloatAsState(
            targetValue = 1f + 0.06f * (elapsedMs.toFloat() / totalMs).coerceIn(0f, 1f),
            animationSpec = tween(MotionTokens.TAP_MS, easing = LinearEasing),
            label = "review_sample_scale"
        )
        scale
    } else {
        val transition = rememberInfiniteTransition(label = "sample_video_ken_burns")
        val scale by transition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.08f,
            animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing), repeatMode = RepeatMode.Reverse),
            label = "sample_kb_scale"
        )
        if (isPlaying) scale else 1f
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .testTag("inline_video_sample_preview")
    ) {
        PhotoArtwork(
            photo = photo,
            contentDescription = if (cardPlayback) null else photo.caption,
            contentScale = if (fillCrop) ContentScale.Crop else ContentScale.Fit,
            showVideoBadge = false,
            downsampleTier = ImageDownsampleTier.HERO_CARD,
            containerColor = if (!fillCrop || showFullControls) Color.Transparent else SurfaceMuted,
            modifier = Modifier
                .fillMaxSize()
                .then(if (cardPlayback) Modifier else Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        if (showFullControls && onToggleChrome != null) {
                            onToggleChrome()
                        } else {
                            isPlaying = !isPlaying
                        }
                    }
                ))
                .graphicsLayer {
                    scaleX = kenBurnsScale
                    scaleY = kenBurnsScale
                }
        )

        AnimatedVisibility(
            visible = !cardPlayback && !isPlaying && (!showFullControls || !showChrome),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            DecoVideoInkOrb(
                iconKind = if (isPlaying) DecoIconKind.PAUSE else DecoIconKind.PLAY,
                contentDescription = stringResource(if (isPlaying) R.string.video_pause_preview else R.string.video_play_preview),
                onClick = { isPlaying = !isPlaying },
                size = if (showFullControls) 58.dp else 54.dp,
                iconSize = if (showFullControls) 30.dp else 28.dp
            )
        }

            if (cardPlayback) {
            ReviewCardPlaybackOverlay(playing = isPlaying, enabled = cardInputEnabled, mediaDescription = photo.caption) {
                if (!isPlaying && elapsedMs >= totalMs) elapsedMs = 0L
                isPlaying = !isPlaying
            }
        }

    val progress = (elapsedMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)

        if (showFullControls) {
            val sampleScrubberContent: @Composable () -> Unit = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DecoIcon(
                            kind = DecoIconKind.VIDEOCAM,
                            color = DecoGoldOnPhoto,
                            iconSize = 13.dp
                        )
                        Text(
                            text = stringResource(R.string.sample_video_preview_notice),
                            style = MaterialTheme.typography.labelSmall,
                            color = DecoPaperCream.copy(alpha = 0.66f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DecoSealChipButton(
                            iconKind = if (isPlaying) DecoIconKind.PAUSE else DecoIconKind.PLAY,
                            contentDescription = stringResource(if (isPlaying) R.string.video_pause_preview else R.string.video_play_preview),
                            onClick = { isPlaying = !isPlaying }
                        )
                        Text(
                            text = formatVideoDuration(elapsedMs),
                            fontFamily = DecoDataFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DecoPaperCream
                        )
                        Slider(
                            value = progress,
                            onValueChange = { elapsedMs = (it * totalMs).toLong() },
                            colors = SliderDefaults.colors(
                                thumbColor = DecoPaperCream,
                                activeTrackColor = DecoGoldOnPhoto,
                                inactiveTrackColor = DecoPaperCream.copy(alpha = 0.24f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(26.dp)
                        )
                        Text(
                            text = formatVideoDuration(totalMs),
                            fontFamily = DecoDataFontFamily,
                            fontSize = 12.sp,
                            color = DecoPaperCream.copy(alpha = 0.66f)
                        )
                    }
                }
            }

            if (bottomDockOverlay != null) {
                Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                    bottomDockOverlay(sampleScrubberContent)
                }
            } else {
                AnimatedVisibility(
                    visible = showChrome,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                ) {
                    DecoDarkTransportPanel(modifier = Modifier.fillMaxWidth()) {
                        sampleScrubberContent()
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 深墨时间签（压视频暗 scrim + 金发丝描边 + 纸黄字，可读性红线组合）
                Surface(
                    shape = RoundedCornerShape(3.dp),
                    color = DecoScrimInk.copy(alpha = 0.78f),
                    border = BorderStroke(0.9.dp, DecoGold.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "${formatVideoDuration(elapsedMs)} / ${formatVideoDuration(totalMs)}",
                        fontFamily = DecoDataFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = DecoPaperCream,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                if (onOpenFullscreen != null) {
                    DecoVideoInkOrb(
                        iconKind = DecoIconKind.FULLSCREEN,
                        contentDescription = stringResource(R.string.video_fullscreen),
                        onClick = onOpenFullscreen,
                        size = 44.dp,
                        iconSize = 18.dp
                    )
                }
            }
        }
    }
}

// =====================================================================================
// 摩登画报视频 chrome 私有件（deco-app.html 造型语法）：
// 深墨印钮 = 压视频/照片控件的可读性红线组合（DecoScrimInk 暗 scrim 底 + 金描边 + 纸黄图标）；
// 方章控制钮 = 压画报纸面托盘的金描边小方章（3dp 圆角 + 纸地底 + 金图标）。
// 色彩一律走 ui/theme Deco 令牌（日光画廊 / 暗夜暗房双套自适应），不引入硬编码色。
// =====================================================================================

/** 深墨印钮：圆形印章钮，暗 scrim 底 + 金环 + 纸黄图标，压视频时保证可读。 */
// A single accessible hit target, above the TextureView. The play symbol
// is only a visual cue; it never adds a second control or steals drags.
@Composable
private fun ReviewCardPlaybackOverlay(
    playing: Boolean,
    enabled: Boolean,
    failed: Boolean = false,
    motion: Boolean = false,
    mediaDescription: String? = null,
    onToggle: () -> Unit
) {
    val label = stringResource(when {
        failed -> R.string.video_retry_playback
        playing && motion -> R.string.memory_review_pause_motion_photo
        playing -> R.string.video_pause
        motion -> R.string.memory_review_play_motion_photo
        else -> R.string.cd_play_video
    })
    Box(
        modifier = Modifier.fillMaxSize()
            .testTag(if (playing && !failed) "memory_review_inline_pause" else "memory_review_inline_play")
            .semantics { contentDescription = mediaDescription?.takeIf { it.isNotBlank() } ?: label }
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = label,
                onClick = onToggle
            ),
        contentAlignment = Alignment.Center
    ) {
        AnimatedVisibility(visible = !playing && !failed, enter = fadeIn(), exit = fadeOut()) {
            ReviewCardPlayCue()
        }
    }
}

@Composable
internal fun ReviewCardPlayCue() {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(50.dp).clip(CircleShape)
            .background(DecoGroundDeep.copy(alpha = 0.78f))
            .border(1.dp, DecoGold.copy(alpha = 0.85f), CircleShape)
    ) {
        DecoIcon(DecoIconKind.PLAY, DecoPaperCream, iconSize = 25.dp)
    }
}

@Composable
private fun DecoVideoInkOrb(
    iconKind: DecoIconKind,
    contentDescription: String?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    size: Dp,
    iconSize: Dp
) {
    val visualOrb: @Composable (Modifier) -> Unit = { surfaceModifier ->
        Surface(
            shape = CircleShape,
            color = DecoScrimInk.copy(alpha = 0.58f),
            border = BorderStroke(1.dp, DecoGoldOnPhoto.copy(alpha = 0.62f)),
            modifier = surfaceModifier.size(size)
        ) {
            Box(contentAlignment = Alignment.Center) {
                DecoIcon(
                    kind = iconKind,
                    color = DecoPaperCream,
                    iconSize = iconSize,
                    contentDescription = if (onClick == null) contentDescription else null
                )
            }
        }
    }
    if (onClick != null) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics {
                    if (!contentDescription.isNullOrBlank()) {
                        this.contentDescription = contentDescription
                    }
                }
        ) {
            visualOrb(Modifier)
        }
    } else {
        visualOrb(modifier)
    }
}

@Composable
private fun DecoDarkTransportPanel(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(3.dp),
        color = DecoScrimInk.copy(alpha = 0.90f),
        border = BorderStroke(1.dp, DecoGoldOnPhoto.copy(alpha = 0.42f)),
        modifier = modifier
    ) {
        Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
            content()
        }
    }
}

/** 方章控制钮：暗房墨底 + 1dp 亮金描边小方章（3dp 圆角），外框保留 48dp 触控热区。 */
@Composable
private fun DecoSealChipButton(
    iconKind: DecoIconKind,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
    iconSize: Dp = 18.dp
) {
    val gold = DecoGoldOnPhoto
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(3.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                if (!contentDescription.isNullOrBlank()) {
                    this.contentDescription = contentDescription
                }
            }
    ) {
        Surface(
            shape = RoundedCornerShape(3.dp),
            color = DecoScrimInk.copy(alpha = 0.58f),
            border = BorderStroke(1.dp, gold.copy(alpha = 0.72f)),
            modifier = Modifier.size(size)
        ) {
            Box(contentAlignment = Alignment.Center) {
                DecoIcon(
                    kind = iconKind,
                    color = gold,
                    iconSize = iconSize,
                    contentDescription = null
                )
            }
        }
    }
}
