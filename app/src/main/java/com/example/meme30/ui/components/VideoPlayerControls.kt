package com.example.meme30.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.meme30.R
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun VideoPlayerControls(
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
