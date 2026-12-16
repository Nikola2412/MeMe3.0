
package com.example.meme30

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import com.example.meme30.ui.components.VIDEO_MINI_PLAYER_HEIGHT
import com.example.meme30.ui.components.VideoBackdropContent
import com.example.meme30.ui.components.VideoPlayerHost
import com.example.meme30.ui.components.VideoPlayerState
import com.example.meme30.ui.screens.HomeScreen
import com.example.meme30.ui.screens.HomeScreenState
import com.example.meme30.ui.screens.MemeDetailScreen
import com.example.meme30.ui.screens.MemesScreen
import com.example.meme30.ui.screens.MemesScreenState
import com.example.meme30.ui.screens.SearchScreen
import com.example.meme30.ui.screens.SearchScreenState
import com.example.meme30.ui.screens.SettingsScreen
import com.example.meme30.ui.screens.UserScreen
import com.example.meme30.ui.screens.VideoDetailScreen

private const val TRANSITION_DURATION = 300
private const val VIDEO_TRANSITION_DURATION = 260

private val NavigationEasing =
    CubicBezierEasing(0.2f, 0f, 0f, 1f)

@Composable
private fun BackdropContentProvider(
    playerState: VideoPlayerState,
    route: String,
    currentRoute: String?,
    animatedVisibilityScope: AnimatedVisibilityScope,
    content: @Composable (AnimatedVisibilityScope) -> Unit
) {
    val latestContent = rememberUpdatedState(content)
    val backdropContent: VideoBackdropContent = remember {
        { scope -> latestContent.value(scope) }
    }

    SideEffect {
        if (currentRoute == route) {
            playerState.backdropContent = backdropContent
        }
    }
    content(animatedVisibilityScope)
}

private fun routeIndex(route: String?): Int? =
    when (route?.substringBefore("/")) {
        Routes.HOME -> 0
        Routes.SEARCH -> 1
        Routes.MEMES -> 2
        Routes.USER -> 3
        Routes.SETTINGS -> 4
        Routes.MEME_DETAIL.substringBefore("/") -> 5
        Routes.VIDEO_DETAIL.substringBefore("/") -> 6
        else -> null
    }

private fun isVideoDetailRoute(route: String?): Boolean =
    routeIndex(route) == routeIndex(Routes.VIDEO_DETAIL)

private fun enterPage(
    fromRoute: String?,
    toRoute: String?,
    fallback: EnterTransition
): EnterTransition {
    val from = routeIndex(fromRoute) ?: return fallback
    val to = routeIndex(toRoute) ?: return fallback

    if (from == to) return fallback

    if (isVideoDetailRoute(fromRoute) || isVideoDetailRoute(toRoute)) {
        return fadeIn(
            animationSpec = tween(
                durationMillis = VIDEO_TRANSITION_DURATION,
                easing = NavigationEasing
            )
        )
    }

    return slideInHorizontally(
        animationSpec = tween(
            durationMillis = TRANSITION_DURATION,
            easing = NavigationEasing
        ),
        initialOffsetX = { width ->
            if (to > from) width / 2 else -width / 2
        }
    ) + fadeIn(
        animationSpec = tween(
            durationMillis = TRANSITION_DURATION / 2
        )
    )
}

private fun exitPage(
    fromRoute: String?,
    toRoute: String?,
    fallback: ExitTransition
): ExitTransition {
    val from = routeIndex(fromRoute) ?: return fallback
    val to = routeIndex(toRoute) ?: return fallback

    if (from == to) return fallback

    if (isVideoDetailRoute(fromRoute) || isVideoDetailRoute(toRoute)) {
        return fadeOut(
            animationSpec = tween(
                durationMillis = VIDEO_TRANSITION_DURATION,
                easing = NavigationEasing
            )
        )
    }

    return slideOutHorizontally(
        animationSpec = tween(
            durationMillis = TRANSITION_DURATION,
            easing = NavigationEasing
        ),
        targetOffsetX = { width ->
            if (to > from) -width / 2 else width / 2
        }
    ) + fadeOut(
        animationSpec = tween(
            durationMillis = TRANSITION_DURATION / 2
        )
    )
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AppNavigation(
    navController: NavHostController,
    onBottomBarVisibilityChange: (Boolean) -> Unit
) {
    SharedTransitionLayout(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
    ) {
        val sharedTransitionScope = this
        val videoPlayerState = remember { VideoPlayerState() }
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route
        val isVideoDetail = isVideoDetailRoute(currentRoute)
        val expandedPlayer = isVideoDetail && !videoPlayerState.isMini
        val miniPlayerVisible = videoPlayerState.video != null && !expandedPlayer

        LaunchedEffect(currentRoute, videoPlayerState.video?.id) {
            if (!isVideoDetailRoute(currentRoute) && videoPlayerState.video != null) {
                videoPlayerState.isMini = true
            }
        }

        val homeScreenState = remember {
            HomeScreenState()
        }

        val searchScreenState = remember {
            SearchScreenState()
        }

        val memesScreenState = remember {
            MemesScreenState()
        }

        val collapsePlayer: () -> Unit = {
            videoPlayerState.minimize(showBackdrop = true)
            if (!navController.popBackStack()) {
                navController.navigate(Routes.HOME) {
                    popUpTo(Routes.HOME) {
                        inclusive = false
                    }
                    launchSingleTop = true
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = Routes.HOME,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        bottom = if (miniPlayerVisible) {
                            VIDEO_MINI_PLAYER_HEIGHT
                        } else {
                            0.dp
                        }
                    ),

                // Forward navigation
                enterTransition = {
                    enterPage(
                        initialState.destination.route,
                        targetState.destination.route,
                        EnterTransition.None
                    )
                },

                exitTransition = {
                    exitPage(
                        initialState.destination.route,
                        targetState.destination.route,
                        ExitTransition.None
                    )
                },

                // Regular back navigation
                popEnterTransition = {
                    enterPage(
                        initialState.destination.route,
                        targetState.destination.route,
                        EnterTransition.None
                    )
                },

                popExitTransition = {
                    exitPage(
                        initialState.destination.route,
                        targetState.destination.route,
                        ExitTransition.None
                    )
                },

                // Predictive back navigation
                predictivePopEnterTransition = {
                    enterPage(
                        initialState.destination.route,
                        targetState.destination.route,
                        EnterTransition.None
                    )
                },

                predictivePopExitTransition = {
                    exitPage(
                        initialState.destination.route,
                        targetState.destination.route,
                        ExitTransition.None
                    )
                }
            ) {

                composable(Routes.HOME) {
                    val screenScope = this
                    BackdropContentProvider(
                        playerState = videoPlayerState,
                        route = Routes.HOME,
                        currentRoute = currentRoute,
                        animatedVisibilityScope = screenScope
                    ) { backdropScope ->
                        HomeScreen(
                            navController = navController,
                            animatedVisibilityScope = backdropScope,
                            screenState = homeScreenState,
                            onBottomBarVisibilityChange =
                                onBottomBarVisibilityChange
                        )
                    }
                }

                composable(Routes.SEARCH) {
                    val screenScope = this
                    BackdropContentProvider(
                        playerState = videoPlayerState,
                        route = Routes.SEARCH,
                        currentRoute = currentRoute,
                        animatedVisibilityScope = screenScope
                    ) { backdropScope ->
                        SearchScreen(
                            navController = navController,
                            animatedVisibilityScope = backdropScope,
                            screenState = searchScreenState
                        )
                    }
                }

                composable(Routes.MEMES) {
                    val screenScope = this
                    BackdropContentProvider(
                        playerState = videoPlayerState,
                        route = Routes.MEMES,
                        currentRoute = currentRoute,
                        animatedVisibilityScope = screenScope
                    ) { backdropScope ->
                        MemesScreen(
                            screenState = memesScreenState,
                            onMemeClick = { meme ->
                                if (navController.currentDestination?.route == Routes.MEMES) {
                                    navController.navigate(
                                        Routes.memeDetail(meme)
                                    )
                                }
                            },
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = backdropScope,
                            onBottomBarVisibilityChange =
                                onBottomBarVisibilityChange
                        )
                    }
                }

                composable(Routes.USER) {
                    val screenScope = this
                    BackdropContentProvider(
                        playerState = videoPlayerState,
                        route = Routes.USER,
                        currentRoute = currentRoute,
                        animatedVisibilityScope = screenScope
                    ) { _ ->
                        UserScreen(navController = navController)
                    }
                }

                composable(Routes.SETTINGS) {
                    val screenScope = this
                    BackdropContentProvider(
                        playerState = videoPlayerState,
                        route = Routes.SETTINGS,
                        currentRoute = currentRoute,
                        animatedVisibilityScope = screenScope
                    ) { _ ->
                        SettingsScreen(
                            onBack = {
                                navController.popBackStack()
                            }
                        )
                    }
                }

                composable(
                    route = Routes.MEME_DETAIL,
                    arguments = listOf(
                        navArgument("memeId") {
                            type = NavType.StringType
                        },
                        navArgument("creator") {
                            type = NavType.StringType
                            defaultValue = ""
                        }
                    ),
                    deepLinks = listOf(
                        navDeepLink {
                            uriPattern =
                                "meme30://meme/{memeId}?creator={creator}"
                        }
                    )
                ) { entry ->
                    val screenScope = this
                    BackdropContentProvider(
                        playerState = videoPlayerState,
                        route = Routes.MEME_DETAIL,
                        currentRoute = currentRoute,
                        animatedVisibilityScope = screenScope
                    ) { backdropScope ->
                        MemeDetailScreen(
                            memeId = entry.arguments
                                ?.getString("memeId")
                                .orEmpty(),
                            creator = entry.arguments
                                ?.getString("creator")
                                .orEmpty(),
                            onBack = {
                                navController.popBackStack()
                            },
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = backdropScope
                        )
                    }
                }

                composable(
                    route = Routes.VIDEO_DETAIL,
                    arguments = listOf(
                        navArgument("videoId") {
                            type = NavType.StringType
                        },
                        navArgument("title") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                        navArgument("creator") {
                            type = NavType.StringType
                            defaultValue = ""
                        }
                    )
                ) { entry ->
                    val videoDetailVisibilityScope = this
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (videoPlayerState.showBackdrop) {
                            videoPlayerState.backdropContent?.invoke(
                                videoDetailVisibilityScope
                            )
                        }

                        VideoDetailScreen(
                            videoId = entry.arguments
                                ?.getString("videoId")
                                .orEmpty(),

                            title = entry.arguments
                                ?.getString("title")
                                .orEmpty(),

                            creator = entry.arguments
                                ?.getString("creator")
                                .orEmpty(),

                            playerState = videoPlayerState
                        )
                    }
                }
            }

            if (videoPlayerState.video != null) {
                VideoPlayerHost(
                    playerState = videoPlayerState,
                    expanded = expandedPlayer,
                    modifier = Modifier.fillMaxSize(),
                    onCollapse = { collapsePlayer() },
                    onExpand = { video ->
                        videoPlayerState.isMini = false
                        videoPlayerState.showBackdrop = false
                        if (!isVideoDetailRoute(navController.currentDestination?.route)) {
                            navController.navigate(Routes.videoDetail(video))
                        }
                    }
                )
            }
        }
    }
}
