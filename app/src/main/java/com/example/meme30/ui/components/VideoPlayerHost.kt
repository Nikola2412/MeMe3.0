package com.example.meme30.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.net.toUri
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.meme30.R
import com.example.meme30.data.BackendApi
import com.example.meme30.data.Video
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.io.IOException
import java.util.Locale
import kotlin.math.roundToInt

internal val VIDEO_MINI_PLAYER_HEIGHT = 76.dp
internal val VIDEO_MINI_PLAYER_BOTTOM_MARGIN = 16.dp

internal typealias VideoBackdropContent =
    @Composable (AnimatedVisibilityScope) -> Unit

internal class VideoPlayerState {
    var video by mutableStateOf<Video?>(null)
        private set
    var isMini by mutableStateOf(false)
    var showBackdrop by mutableStateOf(false)
    var backdropContent by mutableStateOf<VideoBackdropContent?>(null)
    var playbackError by mutableStateOf<String?>(null)
    var transitionProgress by mutableFloatStateOf(0f)
    var isFullscreen by mutableStateOf(false)

    fun play(video: Video) {
        val wasMiniPlayer = this.video != null && isMini
        this.video = video
        isMini = false
        isFullscreen = false
        showBackdrop = false
        playbackError = null
        transitionProgress = if (wasMiniPlayer) 1f else 0f
    }

    fun minimize(showBackdrop: Boolean = false) {
        isMini = true
        isFullscreen = false
        this.showBackdrop = showBackdrop
    }

    fun close() {
        video = null
        isMini = false
        isFullscreen = false
        showBackdrop = false
        backdropContent = null
        playbackError = null
        transitionProgress = 0f
    }
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

@Composable
internal fun VideoPlayerHost(
    playerState: VideoPlayerState,
    expanded: Boolean,
    modifier: Modifier = Modifier,
    onCollapse: () -> Unit,
    onExpand: (Video) -> Unit
) {
    val video = playerState.video ?: return
    val context = LocalContext.current
    val mediaPlayer = remember(video.id) { MediaPlayer() }
    var playerPrepared by remember(video.id) { mutableStateOf(false) }
    var playerReleased by remember(video.id) { mutableStateOf(false) }
    val isPlayingState = remember(video.id) { mutableStateOf(false) }
    var durationMs by remember(video.id) { mutableIntStateOf(0) }
    val currentPositionState = remember(video.id) { mutableIntStateOf(0) }
    var isSeeking by remember(video.id) { mutableStateOf(false) }
    var controlsVisible by remember(video.id) { mutableStateOf(true) }
    var videoAspectRatio by remember(video.id) { mutableFloatStateOf(16f / 9f) }
    var outputSurface by remember(video.id) { mutableStateOf<Surface?>(null) }
    val activityWindow = remember(context) { context.findActivity()?.window }
    val attachSurface: (SurfaceTexture) -> Unit = { surfaceTexture ->
        val currentSurface = outputSurface
        if (currentSurface == null || !currentSurface.isValid) {
            outputSurface?.release()
            Surface(surfaceTexture).also { surface ->
                outputSurface = surface
                mediaPlayer.setSurface(surface)
            }
        }
    }

    LaunchedEffect(activityWindow, playerState.isFullscreen) {
        val controller = activityWindow?.let {
            WindowInsetsControllerCompat(it, it.decorView)
        }
        if (playerState.isFullscreen) {
            controller?.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(activityWindow) {
        onDispose {
            activityWindow?.let {
                WindowInsetsControllerCompat(it, it.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    BackHandler(enabled = playerState.isFullscreen) {
        playerState.isFullscreen = false
    }

    DisposableEffect(mediaPlayer, video.id) {
        mediaPlayer.setOnPreparedListener {
            playerPrepared = true
            durationMs = it.duration
            if (it.videoWidth > 0 && it.videoHeight > 0) {
                videoAspectRatio = it.videoWidth.toFloat() / it.videoHeight
            }
            it.start()
            isPlayingState.value = true
        }
        mediaPlayer.setOnCompletionListener {
            currentPositionState.intValue = durationMs
            isPlayingState.value = false
        }
        mediaPlayer.setOnErrorListener { _, _, _ ->
            playerState.playbackError = "Could not play this video."
            true
        }
        try {
            mediaPlayer.setDataSource(
                context,
                BackendApi.videoStreamUrl(video.id).toUri()
            )
            mediaPlayer.prepareAsync()
        } catch (exception: IOException) {
            playerState.playbackError =
                exception.message ?: "Could not play this video."
        } catch (exception: IllegalArgumentException) {
            playerState.playbackError =
                exception.message ?: "Could not play this video."
        }

        onDispose {
            playerReleased = true
            outputSurface?.release()
            outputSurface = null
            mediaPlayer.release()
        }
    }

    LaunchedEffect(mediaPlayer, playerPrepared) {
        if (playerPrepared) {
            while (true) {
                if (!isSeeking) {
                    currentPositionState.intValue = mediaPlayer.currentPosition
                }
                isPlayingState.value = mediaPlayer.isPlaying
                delay(250)
            }
        }
    }

    LaunchedEffect(controlsVisible, playerPrepared, expanded) {
        if (controlsVisible && playerPrepared && expanded) {
            snapshotFlow { isPlayingState.value }.collectLatest { isPlaying ->
                if (isPlaying) {
                    delay(3_000)
                    controlsVisible = false
                }
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val colorScheme = MaterialTheme.colorScheme
        val progressAnimator = remember(video.id) {
            Animatable(playerState.transitionProgress)
        }
        val fullscreenAnimator = remember(video.id) {
            Animatable(if (playerState.isFullscreen) 1f else 0f)
        }
        val fullscreenDragOffsetAnimator = remember(video.id) {
            Animatable(0f)
        }
        var progress by remember(video.id) {
            mutableFloatStateOf(playerState.transitionProgress)
        }
        var fullscreenProgress by remember(video.id) {
            mutableFloatStateOf(if (playerState.isFullscreen) 1f else 0f)
        }
        var fullscreenDragOffsetPx by remember(video.id) {
            mutableFloatStateOf(0f)
        }
        var fullscreenSettleRequest by remember(video.id) { mutableIntStateOf(0) }
        var isDraggingFullscreen by remember(video.id) { mutableStateOf(false) }
        var isDragging by remember(video.id) { mutableStateOf(false) }
        val density = LocalDensity.current
        val travelDistancePx = with(density) {
            (
                    maxHeight - VIDEO_MINI_PLAYER_HEIGHT -
                            VIDEO_MINI_PLAYER_BOTTOM_MARGIN
                    ).toPx().coerceAtLeast(1f)
        }
        val expandedWidth = maxWidth
        val standardExpandedHeight = expandedWidth * (9f / 16f)
        val fullscreenTravelDistancePx = with(density) {
            (maxHeight - standardExpandedHeight).toPx().coerceAtLeast(1f)
        }
        val expandedHeight =
            standardExpandedHeight + (maxHeight - standardExpandedHeight) *
                    fullscreenProgress
        val expandedVideoWidth = minOf(expandedWidth, expandedHeight * videoAspectRatio)
        val expandedVideoHeight = expandedVideoWidth / videoAspectRatio
        val miniVideoWidth = minOf(120.dp, VIDEO_MINI_PLAYER_HEIGHT * videoAspectRatio)
        val miniVideoHeight = miniVideoWidth / videoAspectRatio
        val playerHeight =
            expandedHeight + (VIDEO_MINI_PLAYER_HEIGHT - expandedHeight) * progress
        val fullscreenDragOffset = with(density) {
            fullscreenDragOffsetPx.toDp() * (1f - progress)
        }
        val playerOffset =
            (
                    maxHeight - VIDEO_MINI_PLAYER_HEIGHT -
                            VIDEO_MINI_PLAYER_BOTTOM_MARGIN
                    ) * progress + fullscreenDragOffset
        val playerHorizontalMargin = 8.dp * progress
        val videoWidth =
            expandedVideoWidth + (miniVideoWidth - expandedVideoWidth) * progress
        val videoHeight =
            expandedVideoHeight + (miniVideoHeight - expandedVideoHeight) * progress
        val videoOffsetX =
            (expandedWidth - expandedVideoWidth) / 2 +
                    (8.dp + (120.dp - miniVideoWidth) / 2 -
                            (expandedWidth - expandedVideoWidth) / 2) * progress
        val videoOffsetY =
            (expandedHeight - expandedVideoHeight) / 2 +
                    ((VIDEO_MINI_PLAYER_HEIGHT - miniVideoHeight) / 2 -
                            (expandedHeight - expandedVideoHeight) / 2) * progress
        val playerBackground = lerp(Color.Black, colorScheme.surface, progress)
        val miniControlsAlpha = progress.coerceIn(0f, 1f)

        LaunchedEffect(expanded, isDragging) {
            if (!isDragging) {
                progressAnimator.snapTo(progress)
                progressAnimator.animateTo(
                    targetValue = if (expanded) 0f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessVeryLow
                    )
                ) {
                    progress = if (expanded) value.coerceAtLeast(0f) else value
                    playerState.transitionProgress = progress.coerceIn(0f, 1f)
                }
            }
        }

        LaunchedEffect(
            playerState.isFullscreen,
            fullscreenSettleRequest,
            isDraggingFullscreen
        ) {
            if (!isDraggingFullscreen) {
                fullscreenAnimator.snapTo(fullscreenProgress)
                fullscreenAnimator.animateTo(
                    targetValue = if (playerState.isFullscreen) 1f else 0f,
                    animationSpec = tween(durationMillis = 280)
                ) {
                    fullscreenProgress = value
                }
            }
        }

        LaunchedEffect(isDraggingFullscreen) {
            if (!isDraggingFullscreen) {
                fullscreenDragOffsetAnimator.snapTo(fullscreenDragOffsetPx)
                fullscreenDragOffsetAnimator.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 280)
                ) {
                    fullscreenDragOffsetPx = value
                }
            }
        }

        LaunchedEffect(expanded) {
            if (expanded) controlsVisible = true
        }

        val fullscreenDragModifier =
            if (playerState.isFullscreen) {
                Modifier.pointerInput(video.id, fullscreenTravelDistancePx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial
                        )
                        var totalVerticalDrag = 0f
                        var draggingFullscreen = false
                        var dragStartProgress = fullscreenProgress
                        var dragStartOffsetPx = fullscreenDragOffsetPx
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: break
                            totalVerticalDrag += change.positionChange().y
                            if (
                                !draggingFullscreen &&
                                totalVerticalDrag > viewConfiguration.touchSlop
                            ) {
                                draggingFullscreen = true
                                isDraggingFullscreen = true
                                dragStartProgress = fullscreenProgress
                                dragStartOffsetPx = fullscreenDragOffsetPx
                                controlsVisible = true
                            }
                            if (draggingFullscreen) {
                                change.consume()
                                fullscreenProgress =
                                    (dragStartProgress -
                                            totalVerticalDrag / fullscreenTravelDistancePx)
                                        .coerceIn(0f, 1f)
                                fullscreenDragOffsetPx =
                                    dragStartOffsetPx + totalVerticalDrag
                            }
                            if (!change.pressed) break
                        }
                        if (draggingFullscreen) {
                            if (fullscreenProgress <= 0.5f) {
                                playerState.isFullscreen = false
                            } else {
                                fullscreenSettleRequest++
                            }
                            playerState.showBackdrop = false
                            isDraggingFullscreen = false
                        }
                    }
                }
            } else {
                Modifier
            }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(fullscreenDragModifier)
        ) {
            Box(
                modifier = Modifier
                    .offset(y = playerOffset)
                    .fillMaxWidth()
                    .padding(horizontal = playerHorizontalMargin)
                    .height(playerHeight)
                    .zIndex(2f)
                    .background(playerBackground)
                    .clipToBounds()
                    .border(
                        width = 1.dp,
                        color = colorScheme.outlineVariant.copy(alpha = miniControlsAlpha),
                        shape = RoundedCornerShape(12.dp * progress)
                    )
                    .pointerInput(
                        expanded,
                        video.id,
                        travelDistancePx,
                        playerState.isFullscreen
                    ) {
                        if (playerState.isFullscreen) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(
                                requireUnconsumed = false,
                                pass = PointerEventPass.Initial
                            )
                            var totalVerticalDrag = 0f
                            var draggingTowardOtherState = false
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: break
                                val deltaY = change.positionChange().y
                                totalVerticalDrag += deltaY
                                if (
                                    !draggingTowardOtherState &&
                                    kotlin.math.abs(totalVerticalDrag) >
                                    viewConfiguration.touchSlop
                                ) {
                                    draggingTowardOtherState =
                                        if (expanded) {
                                            totalVerticalDrag > 0
                                        } else {
                                            totalVerticalDrag < 0
                                        }
                                    if (draggingTowardOtherState) {
                                        isDragging = true
                                        playerState.showBackdrop =
                                            expanded &&
                                                    playerState.backdropContent != null
                                    }
                                }
                                if (draggingTowardOtherState) {
                                    change.consume()
                                    progress = (progress + deltaY / travelDistancePx)
                                        .coerceIn(0f, 1f)
                                    playerState.transitionProgress = progress
                                }
                                if (!change.pressed) break
                            }
                            if (draggingTowardOtherState) {
                                val shouldBeMini = progress >= 0.5f
                                if (shouldBeMini && expanded) {
                                    onCollapse()
                                } else if (!shouldBeMini && !expanded) {
                                    onExpand(video)
                                } else {
                                    playerState.showBackdrop = false
                                }
                                isDragging = false
                            }
                        }
                    },
                contentAlignment = Alignment.TopStart
            ) {
                key(video.id) {
                    AndroidView(
                        modifier = Modifier
                            .width(expandedVideoWidth)
                            .height(expandedVideoHeight)
                            .graphicsLayer {
                                scaleX = videoWidth / expandedVideoWidth
                                scaleY = videoHeight / expandedVideoHeight
                                translationX = videoOffsetX.toPx()
                                translationY = videoOffsetY.toPx()
                                transformOrigin = TransformOrigin(0f, 0f)
                            },
                        factory = {
                            TextureView(context).apply {
                                surfaceTextureListener =
                                    object : TextureView.SurfaceTextureListener {
                                        override fun onSurfaceTextureAvailable(
                                            surfaceTexture: SurfaceTexture,
                                            width: Int,
                                            height: Int
                                        ) {
                                            attachSurface(surfaceTexture)
                                        }

                                        override fun onSurfaceTextureSizeChanged(
                                            surfaceTexture: SurfaceTexture,
                                            width: Int,
                                            height: Int
                                        ) = Unit

                                        override fun onSurfaceTextureDestroyed(
                                            surfaceTexture: SurfaceTexture
                                        ): Boolean {
                                            if (!playerReleased) {
                                                mediaPlayer.setSurface(null)
                                            }
                                            outputSurface?.release()
                                            outputSurface = null
                                            return true
                                        }

                                        override fun onSurfaceTextureUpdated(
                                            surfaceTexture: SurfaceTexture
                                        ) = Unit
                                    }
                                surfaceTexture?.let(attachSurface)
                                setOnClickListener {
                                    controlsVisible = !controlsVisible
                                }
                            }
                        },
                        update = { view ->
                            view.surfaceTexture?.let(attachSurface)
                        }
                    )
                }

                if (expanded) {
                    playerState.playbackError?.let {
                        Text(
                            text = it,
                            modifier = Modifier.padding(16.dp),
                            color = Color.White
                        )
                    }
                }

                if (expanded && controlsVisible && progress < 0.995f) {
                    PlayerControls(
                        isPlayingState = isPlayingState,
                        isPrepared = playerPrepared,
                        currentPositionState = currentPositionState,
                        durationMs = durationMs,
                        isFullscreen = playerState.isFullscreen,
                        onPlayPause = {
                            if (playerPrepared) {
                                if (mediaPlayer.isPlaying) {
                                    mediaPlayer.pause()
                                    isPlayingState.value = false
                                } else {
                                    mediaPlayer.start()
                                    isPlayingState.value = true
                                }
                            }
                        },
                        onSeekStart = { isSeeking = true },
                        onSeek = { currentPositionState.intValue = it },
                        onSeekFinished = {
                            if (playerPrepared) {
                                mediaPlayer.seekTo(currentPositionState.intValue)
                            }
                            isSeeking = false
                        },
                        onSkip = { offset ->
                            if (playerPrepared) {
                                val position = (
                                        mediaPlayer.currentPosition + offset
                                        ).coerceIn(0, durationMs)
                                mediaPlayer.seekTo(position)
                                currentPositionState.intValue = position
                            }
                        },
                        onToggleFullscreen = {
                            playerState.isFullscreen = !playerState.isFullscreen
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = (1f - progress).coerceIn(0f, 1f) }
                    )
                }

                if (miniControlsAlpha > 0f) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = miniControlsAlpha }
                            .padding(start = 136.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onExpand(video) }
                        ) {
                            Text(
                                text = video.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = video.creator,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { playerState.close() },
                            modifier = Modifier.padding(start = 4.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.rounded_close_24),
                                contentDescription = "Close video",
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerControls(
    isPlayingState: State<Boolean>,
    isPrepared: Boolean,
    currentPositionState: State<Int>,
    durationMs: Int,
    isFullscreen: Boolean,
    onPlayPause: () -> Unit,
    onSeekStart: () -> Unit,
    onSeek: (Int) -> Unit,
    onSeekFinished: () -> Unit,
    onSkip: (Int) -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPlaying by isPlayingState
    val currentPositionMs by currentPositionState
    val safeDuration = durationMs.coerceAtLeast(1)
    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0f to Color.Black.copy(alpha = 0.3f),
                    0.45f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.8f)
                )
            )
        )
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { onSkip(-10_000) },
                enabled = isPrepared,
                modifier = Modifier
                    .size(52.dp)
                    .background(Color.Black.copy(alpha = 0.38f), CircleShape)
                    .semantics { contentDescription = "Rewind 10 seconds" }
            ) {
                Text(
                    text = "-10",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            IconButton(
                onClick = onPlayPause,
                enabled = isPrepared,
                modifier = Modifier
                    .size(68.dp)
                    .background(Color.White, CircleShape)
                    .semantics {
                        contentDescription = if (isPlaying) "Pause video" else "Play video"
                    }
            ) {
                Icon(
                    painter = painterResource(
                        if (isPlaying) {
                            R.drawable.rounded_pause_24
                        } else {
                            R.drawable.rounded_play_arrow_24
                        }
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = Color.Black
                )
            }
            IconButton(
                onClick = { onSkip(10_000) },
                enabled = isPrepared,
                modifier = Modifier
                    .size(52.dp)
                    .background(Color.Black.copy(alpha = 0.38f), CircleShape)
                    .semantics { contentDescription = "Forward 10 seconds" }
            ) {
                Text(
                    text = "+10",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatVideoTime(currentPositionMs),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall
            )
            Slider(
                value = currentPositionMs
                    .toFloat()
                    .coerceIn(0f, safeDuration.toFloat()),
                onValueChange = {
                    onSeekStart()
                    onSeek(it.roundToInt())
                },
                onValueChangeFinished = onSeekFinished,
                valueRange = 0f..safeDuration.toFloat(),
                enabled = isPrepared && durationMs > 0,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color.White.copy(alpha = 0.35f),
                    disabledThumbColor = Color.White.copy(alpha = 0.5f),
                    disabledActiveTrackColor = Color.White.copy(alpha = 0.5f)
                )
            )
            Text(
                text = formatVideoTime(durationMs),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall
            )
            IconButton(
                onClick = onToggleFullscreen,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .semantics {
                        contentDescription =
                            if (isFullscreen) "Exit fullscreen" else "Enter fullscreen"
                    }
            ) {
                Icon(
                    painter = painterResource(
                        if (isFullscreen) {
                            R.drawable.rounded_fullscreen_exit_24
                        } else {
                            R.drawable.rounded_fullscreen_24
                        }
                    ),
                    contentDescription = null,
                    tint = Color.White
                )
            }
        }
    }
}

private fun formatVideoTime(milliseconds: Int): String {
    val totalSeconds = milliseconds.coerceAtLeast(0) / 1_000
    val seconds = totalSeconds % 60
    val minutes = totalSeconds / 60
    return if (minutes >= 60) {
        String.format(
            Locale.ROOT,
            "%d:%02d:%02d",
            minutes / 60,
            minutes % 60,
            seconds
        )
    } else {
        String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
    }
}
