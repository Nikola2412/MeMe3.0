package com.example.meme30.ui.screens

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.example.meme30.R
import com.example.meme30.Routes
import com.example.meme30.data.BackendApi
import com.example.meme30.data.Video
import kotlinx.coroutines.CancellationException
import org.json.JSONException
import java.io.IOException

private val thumbnailPalettes = listOf(
    listOf(Color(0xFF512DA8), Color(0xFFEC407A)),
    listOf(Color(0xFF00695C), Color(0xFF26A69A)),
    listOf(Color(0xFF1565C0), Color(0xFF42A5F5)),
    listOf(Color(0xFFEF6C00), Color(0xFFFFCA28))
)

internal class HomeScreenState {
    val videos = mutableStateOf<List<Video>>(emptyList())
    val loading = mutableStateOf(true)
    val errorMessage = mutableStateOf<String?>(null)
    val reloadKey = mutableIntStateOf(0)
    val initialLoadComplete = mutableStateOf(false)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HomeScreen(
    navController: NavHostController,
    animatedVisibilityScope: AnimatedVisibilityScope,
    screenState: HomeScreenState,
    onBottomBarVisibilityChange: (Boolean) -> Unit
) {
    var videos by screenState.videos
    var loading by screenState.loading
    var errorMessage by screenState.errorMessage
    var reloadKey by screenState.reloadKey
    var initialLoadComplete by screenState.initialLoadComplete

    LaunchedEffect(reloadKey) {
        if (initialLoadComplete) return@LaunchedEffect
        animatedVisibilityScope.awaitEnterTransition()
        loading = true
        errorMessage = null
        try {
            videos = BackendApi.getVideos()
        } catch (exception: IOException) {
            errorMessage = exception.message ?: "Could not load videos."
        } catch (_: JSONException) {
            errorMessage = "The backend returned invalid video data."
        } catch (exception: CancellationException) {
            throw exception
        } finally {
            loading = false
        }
        initialLoadComplete = true
    }

    val listState = rememberLazyListState()

    val isHeaderCollapsed by remember {
        derivedStateOf {
            listState.lastScrolledForward || !listState.canScrollForward
        }
    }
    val isScrollingDown by remember {
        derivedStateOf { 
            listState.lastScrolledForward 
        }
    }

    LaunchedEffect(isScrollingDown) {
        onBottomBarVisibilityChange(!isScrollingDown)
    }

    val homeHeaderHeight by animateDpAsState(
        targetValue =  if (isHeaderCollapsed) 0.dp else 60.dp,
        label = "homeHeaderHeight",
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessVeryLow
        )
    )


    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        HomeHeader(navController,homeHeaderHeight)

        when {
            loading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                LoadingIndicator()
            }
            errorMessage != null -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = errorMessage.orEmpty(),
                    color = MaterialTheme.colorScheme.error
                )
                Button(
                    onClick = {
                        initialLoadComplete = false
                        reloadKey++
                    },
                    modifier = Modifier.padding(top = 12.dp)
                ) {
                    Text("Try again")
                }
            }
            videos.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text("No videos yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = 8.dp,
                    end = 16.dp,
                    bottom = 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                items(videos, key = { it.id }) { video ->
                    VideoCard(video) {
                        navController.navigate(Routes.videoDetail(video))
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(navController: NavHostController, homeHeaderHeight: Dp) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(homeHeaderHeight)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = stringResource(R.string.app_name),
            modifier = Modifier.padding(start = 9.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.5).sp
        )
        IconButton(onClick = { navController.navigate(Routes.SEARCH) }) {
            Icon(
                painter = painterResource(id = R.drawable.rounded_search_24),
                contentDescription = "Search"
            )
        }
    }
}

@Composable
internal fun VideoCard(video: Video, onClick: () -> Unit) {
    val colors = remember(video.id) {
        thumbnailPalettes[Math.floorMod(video.id.hashCode(), thumbnailPalettes.size)]
    }
    val thumbnailBrush = remember(colors) { Brush.linearGradient(colors) }
    ElevatedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(thumbnailBrush)
            ) {
                Text(
                    text = "▶",
                    modifier = Modifier.align(Alignment.Center),
                    color = Color.White,
                    fontSize = 42.sp
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Surface(
                    modifier = Modifier.size(40.dp),
                    shape = CircleShape,
                    color = colors.first()
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = video.creator.firstOrNull()?.toString() ?: "?",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 11.dp, end = 8.dp)
                ) {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = video.creator,
                        modifier = Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
