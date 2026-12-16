package com.example.meme30.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.example.meme30.data.Video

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
