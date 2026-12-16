package com.example.meme30.ui.components

import android.app.Activity
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.PowerManager
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.example.meme30.data.BackendApi
import com.example.meme30.data.Video
import kotlinx.coroutines.delay
import java.io.IOException

@Composable
internal fun rememberVideoPlaybackController(
    video: Video,
    playerState: VideoPlayerState
): VideoPlaybackController {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = activity as? LifecycleOwner
    val controller = remember(video.id) { VideoPlaybackController() }

    DisposableEffect(controller, video.id) {
        controller.prepare(context, video, playerState, lifecycleOwner)
        onDispose { controller.release(context) }
    }

    val isPrepared = controller.isPrepared
    LaunchedEffect(controller, isPrepared) {
        if (isPrepared) controller.monitorPosition()
    }

    return controller
}

internal class VideoPlaybackController {
    val mediaPlayer = MediaPlayer()
    val isPlayingState: MutableState<Boolean> = mutableStateOf(false)
    val currentPositionState: MutableIntState = mutableIntStateOf(0)
    var isPrepared by mutableStateOf(false)
        private set
    var durationMs by mutableIntStateOf(0)
        private set
    var isSeeking by mutableStateOf(false)
        private set
    var videoAspectRatio by mutableFloatStateOf(16f / 9f)
        private set

    private var shouldPlayWhenReady = true
    private var isDeviceLocked = false
    private var isAppInForeground = false
    private var isReleased = false
    private var outputSurface: Surface? = null
    private var registeredReceiver: BroadcastReceiver? = null
    private var lifecycle: Lifecycle? = null
    private var lifecycleObserver: LifecycleEventObserver? = null

    fun prepare(
        context: Context,
        video: Video,
        playerState: VideoPlayerState,
        lifecycleOwner: LifecycleOwner?
    ) {
        val keyguardManager = context.getSystemService(KeyguardManager::class.java)
        val powerManager = context.getSystemService(PowerManager::class.java)
        isDeviceLocked = !powerManager.isInteractive || keyguardManager.isKeyguardLocked
        lifecycle = lifecycleOwner?.lifecycle
        isAppInForeground =
            lifecycle?.currentState?.isAtLeast(Lifecycle.State.STARTED) == true

        mediaPlayer.setOnPreparedListener {
            isPrepared = true
            durationMs = it.duration
            if (it.videoWidth > 0 && it.videoHeight > 0) {
                videoAspectRatio = it.videoWidth.toFloat() / it.videoHeight
            }
            resumeIfReady()
        }
        mediaPlayer.setOnCompletionListener {
            currentPositionState.intValue = durationMs
            isPlayingState.value = false
            shouldPlayWhenReady = false
        }
        mediaPlayer.setOnErrorListener { _, _, _ ->
            playerState.playbackError = "Could not play this video."
            true
        }

        val screenStateReceiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        isDeviceLocked = true
                        pauseForBackground()
                    }

                    Intent.ACTION_SCREEN_ON,
                    Intent.ACTION_USER_PRESENT -> {
                        if (
                            intent.action == Intent.ACTION_USER_PRESENT ||
                            !keyguardManager.isKeyguardLocked
                        ) {
                            isDeviceLocked = false
                            resumeIfReady()
                        }
                    }
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            screenStateReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        registeredReceiver = screenStateReceiver

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    isAppInForeground = true
                    resumeIfReady()
                }

                Lifecycle.Event.ON_STOP -> {
                    isAppInForeground = false
                    pauseForBackground()
                }

                else -> Unit
            }
        }
        lifecycleObserver = observer
        lifecycle?.addObserver(observer)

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
    }

    fun attachSurface(surfaceTexture: SurfaceTexture) {
        if (isReleased || outputSurface?.isValid == true) return
        outputSurface?.release()
        Surface(surfaceTexture).also { surface ->
            outputSurface = surface
            mediaPlayer.setSurface(surface)
        }
    }

    fun detachSurface() {
        if (!isReleased) mediaPlayer.setSurface(null)
        outputSurface?.release()
        outputSurface = null
    }

    fun togglePlayback() {
        if (!isPrepared) return
        if (mediaPlayer.isPlaying) {
            mediaPlayer.pause()
            isPlayingState.value = false
            shouldPlayWhenReady = false
        } else {
            mediaPlayer.start()
            isPlayingState.value = true
            shouldPlayWhenReady = true
        }
    }

    fun beginSeek() {
        isSeeking = true
    }

    fun seekTo(position: Int) {
        currentPositionState.intValue = position
    }

    fun finishSeek() {
        if (isPrepared) mediaPlayer.seekTo(currentPositionState.intValue)
        isSeeking = false
    }

    fun skip(offsetMs: Int) {
        if (!isPrepared) return
        val position = (mediaPlayer.currentPosition + offsetMs).coerceIn(0, durationMs)
        mediaPlayer.seekTo(position)
        currentPositionState.intValue = position
    }

    suspend fun monitorPosition() {
        while (!isReleased) {
            if (!isSeeking) {
                currentPositionState.intValue = mediaPlayer.currentPosition
            }
            isPlayingState.value = mediaPlayer.isPlaying
            delay(250)
        }
    }

    fun release(context: Context) {
        lifecycleObserver?.let { lifecycle?.removeObserver(it) }
        lifecycleObserver = null
        lifecycle = null
        registeredReceiver?.let(context::unregisterReceiver)
        registeredReceiver = null
        isReleased = true
        outputSurface?.release()
        outputSurface = null
        mediaPlayer.release()
    }

    private fun pauseForBackground() {
        if (!mediaPlayer.isPlaying) return
        shouldPlayWhenReady = true
        mediaPlayer.pause()
        isPlayingState.value = false
    }

    private fun resumeIfReady() {
        if (
            shouldPlayWhenReady &&
            isPrepared &&
            !isDeviceLocked &&
            isAppInForeground &&
            !mediaPlayer.isPlaying
        ) {
            mediaPlayer.start()
            isPlayingState.value = true
        }
    }
}

internal tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
