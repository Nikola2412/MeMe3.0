
package com.example.meme30

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import com.example.meme30.ui.screens.HomeScreen
import com.example.meme30.ui.screens.HomeScreenState
import com.example.meme30.ui.screens.MemeDetailScreen
import com.example.meme30.ui.screens.MemesScreen
import com.example.meme30.ui.screens.MemesScreenState
import com.example.meme30.ui.screens.SearchScreen
import com.example.meme30.ui.screens.SettingsScreen
import com.example.meme30.ui.screens.UserScreen
import com.example.meme30.ui.screens.VideoDetailScreen

private const val TRANSITION_DURATION = 300

private val NavigationEasing =
    CubicBezierEasing(0.2f, 0f, 0f, 1f)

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

private fun enterPage(
    fromRoute: String?,
    toRoute: String?,
    fallback: EnterTransition
): EnterTransition {
    val from = routeIndex(fromRoute) ?: return fallback
    val to = routeIndex(toRoute) ?: return fallback

    if (from == to) return fallback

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

        val homeScreenState = remember {
            HomeScreenState()
        }

        val memesScreenState = remember {
            MemesScreenState()
        }

        NavHost(
            navController = navController,
            startDestination = Routes.HOME,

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
                HomeScreen(
                    navController = navController,
                    animatedVisibilityScope = this,
                    screenState = homeScreenState,
                    onBottomBarVisibilityChange =
                        onBottomBarVisibilityChange
                )
            }

            composable(Routes.SEARCH) {
                SearchScreen(
                    navController = navController,
                    animatedVisibilityScope = this
                )
            }

            composable(Routes.MEMES) {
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
                    animatedVisibilityScope = this,
                    onBottomBarVisibilityChange =
                        onBottomBarVisibilityChange
                )
            }

            composable(Routes.USER) {
                UserScreen(
                    navController = navController
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onBack = {
                        navController.popBackStack()
                    }
                )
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
                    animatedVisibilityScope = this
                )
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

                    onBack = {
                        navController.popBackStack()
                    }
                )
            }
        }
    }
}
