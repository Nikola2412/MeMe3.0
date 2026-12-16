package com.example.meme30.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.meme30.data.BackendApi
import com.example.meme30.data.Video
import com.example.meme30.ui.components.VideoPlayerState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONException
import java.io.IOException

private const val DETAIL_FADE_END_PROGRESS = 0.45f

@Composable
internal fun VideoDetailScreen(
    videoId: String,
    title: String,
    creator: String,
    playerState: VideoPlayerState
) {
    val initialVideo = remember(videoId, title, creator) {
        Video(
            id = videoId,
            title = title,
            channelId = "",
            creator = creator
        )
    }

    LaunchedEffect(videoId, title, creator) {
        if (playerState.video?.id != videoId) {
            playerState.play(initialVideo)
        } else {
            playerState.isMini = false
            playerState.showBackdrop = false
        }
    }

    val currentVideo = playerState.video ?: initialVideo
    var recommendations by remember { mutableStateOf<List<Video>>(emptyList()) }
    var recommendationsLoading by remember { mutableStateOf(true) }
    var recommendationsError by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    val onVideoSelected: (Video) -> Unit = { video ->
        playerState.play(video)
        coroutineScope.launch { listState.animateScrollToItem(0) }
    }

    val selectedVideoId = currentVideo.id
    LaunchedEffect(selectedVideoId) {
        recommendationsLoading = true
        recommendationsError = null
        try {
            recommendations = BackendApi.getVideos()
                .filterNot { it.id == selectedVideoId }
        } catch (exception: IOException) {
            recommendationsError = exception.message ?: "Could not load recommendations."
        } catch (_: JSONException) {
            recommendationsError = "The backend returned invalid video data."
        } catch (exception: CancellationException) {
            throw exception
        } finally {
            if (playerState.video?.id == selectedVideoId) {
                recommendationsLoading = false
            }
        }
    }

    val moreFromCreator = remember(recommendations, currentVideo.creator) {
        recommendations.filter { it.creator == currentVideo.creator }
    }
    if (playerState.isMini) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = (1f - playerState.transitionProgress / DETAIL_FADE_END_PROGRESS)
                        .coerceIn(0f, 1f)
                }
                .background(MaterialTheme.colorScheme.background)
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = (1f - playerState.transitionProgress / DETAIL_FADE_END_PROGRESS)
                        .coerceIn(0f, 1f)
                }
                .background(MaterialTheme.colorScheme.background)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
            item(key = "player-space") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                )
            }

            item(key = "video-info") {
                VideoInfoCard(
                    title = currentVideo.title,
                    creator = currentVideo.creator,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            if (recommendationsLoading) {
                item(key = "recommendations-loading") {
                    Text(
                        text = "Loading more videos…",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (recommendationsError != null) {
                item(key = "recommendations-error") {
                    Text(
                        text = recommendationsError.orEmpty(),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            } else {
                if (moreFromCreator.isNotEmpty()) {
                    item(key = "more-from-creator-heading") {
                        SectionHeading(title = "More from ${currentVideo.creator}")
                    }
                    item(key = "more-from-creator") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(moreFromCreator, key = { it.id }) { video ->
                                VideoRecommendationCard(
                                    video = video,
                                    onClick = { onVideoSelected(video) }
                                )
                                }
                            }
                        }
                    }
                }

                if (recommendations.isNotEmpty()) {
                    item(key = "more-videos-heading") {
                        SectionHeading(title = "More videos")
                    }
                    items(recommendations, key = { it.id }) { video ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            VideoCard(video) { onVideoSelected(video) }
                        }
                    }
                } else {
                    item(key = "no-recommendations") {
                        Text(
                            text = "No more videos yet.",
                            modifier = Modifier.padding(
                                horizontal = 16.dp,
                                vertical = 12.dp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoInfoCard(
    title: String,
    creator: String,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(18.dp)
            ),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .size(44.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = creator.firstOrNull()?.toString() ?: "?",
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    text = creator,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun SectionHeading(title: String) {
    Text(
        text = title,
        modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun VideoRecommendationCard(
    video: Video,
    onClick: () -> Unit
) {
    ElevatedCard(
        onClick = onClick,
        modifier = Modifier
            .width(220.dp)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(16.dp)
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            VideoThumbnail(
                video = video,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(12.dp))
            )
            Text(
                text = video.title,
                modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = video.creator,
                modifier = Modifier.padding(
                    top = 4.dp,
                    start = 4.dp,
                    end = 4.dp,
                    bottom = 4.dp
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
