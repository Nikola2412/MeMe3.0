package com.example.meme30.ui.components

import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.meme30.R
import com.example.meme30.data.Video
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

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
    val playback = rememberVideoPlaybackController(video, playerState)
    val playerPrepared = playback.isPrepared
    val isPlayingState = playback.isPlayingState
    val currentPositionState = playback.currentPositionState
    val durationMs = playback.durationMs
    val videoAspectRatio = playback.videoAspectRatio
    var controlsVisible by remember(video.id) { mutableStateOf(true) }
    val activityWindow = remember(context) { context.findActivity()?.window }
    val attachSurface: (SurfaceTexture) -> Unit = playback::attachSurface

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
        val videoScale = videoWidth / expandedVideoWidth
        val videoOffsetX =
            (expandedWidth - expandedVideoWidth) / 2 +
                    ((120.dp - miniVideoWidth) / 2 -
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
                .background(
                    if (playerState.isFullscreen || fullscreenProgress > 0f) {
                        Color.Black
                    } else {
                        Color.Transparent
                    }
                )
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
                            .wrapContentSize(Alignment.TopStart, unbounded = true)
                            .size(expandedVideoWidth, expandedVideoHeight)
                            .graphicsLayer {
                                scaleX = videoScale
                                scaleY = videoScale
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
                                            playback.detachSurface()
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
                    VideoPlayerControls(
                        isPlayingState = isPlayingState,
                        isPrepared = playerPrepared,
                        currentPositionState = currentPositionState,
                        durationMs = durationMs,
                        isFullscreen = playerState.isFullscreen,
                        onPlayPause = playback::togglePlayback,
                        onSeekStart = playback::beginSeek,
                        onSeek = playback::seekTo,
                        onSeekFinished = playback::finishSeek,
                        onSkip = playback::skip,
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
