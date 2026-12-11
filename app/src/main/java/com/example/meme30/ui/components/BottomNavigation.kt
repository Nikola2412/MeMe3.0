
package com.example.meme30.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.example.meme30.R
import com.example.meme30.Screen

private data class NavItem(
    val label: String,
    @param:DrawableRes val icon: Int,
    @param:DrawableRes val selectedIcon: Int,
    val screen: Screen
)

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun BottomNavigation(
    navController: NavHostController,
    isScrollVisible: Boolean
) {
    val items = listOf(
        NavItem(
            label = "Home",
            icon = R.drawable.home_24_rounded_filled,
            selectedIcon = R.drawable.home_24_rounded_filled,
            screen = Screen.Home
        ),
        NavItem(
            label = "Memes",
            icon = R.drawable.rounded_sentiment_satisfied_24,
            selectedIcon = R.drawable.rounded_sentiment_satisfied_24,
            screen = Screen.Memes
        ),
        NavItem(
            label = "User",
            icon = R.drawable.rounded_account_circle_24,
            selectedIcon = R.drawable.rounded_account_circle_24,
            screen = Screen.User
        )
    )

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isImeVisible = WindowInsets.isImeVisible
    val isVisible =
        !isImeVisible && isScrollVisible && items.any { currentRoute == it.screen.route }

    AnimatedVisibility(
        visible = isVisible,
        enter = slideInVertically(
            animationSpec = tween(durationMillis = 250),
            initialOffsetY = { height -> height }
        ) + fadeIn(tween(durationMillis = 250)) +
            expandVertically(
                animationSpec = tween(durationMillis = 250),
                expandFrom = Alignment.Bottom
            ),
        exit = slideOutVertically(
            animationSpec = tween(durationMillis = 250),
            targetOffsetY = { height -> height }
        ) + fadeOut(tween(durationMillis = 250)) +
            shrinkVertically(
                animationSpec = tween(durationMillis = 250),
                shrinkTowards = Alignment.Bottom
            )
    ) {
        NavigationBar(
            modifier = Modifier.navigationBarsPadding(),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            items.forEach { item ->
                val selected = currentRoute == item.screen.route

                val iconScale by animateFloatAsState(
                    targetValue = if (selected) 1.15f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessVeryLow
                    ),
                    label = "iconScale"
                )

                val iconSize by animateDpAsState(
                    targetValue = if (selected) 27.dp else 24.dp,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessVeryLow
                    ),
                    label = "iconSize"
                )

                NavigationBarItem(
                    selected = selected,
                    onClick = {
                        if (!selected) {
                            val returnedToExistingDestination =
                                navController.popBackStack(
                                    route = item.screen.route,
                                    inclusive = false
                                )

                            if (!returnedToExistingDestination) {
                                navController.navigate(item.screen.route) {
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        }
                    },
                    icon = {
                        Icon(
                            painter = painterResource(
                                id = if (selected) {
                                    item.selectedIcon
                                } else {
                                    item.icon
                                }
                            ),
                            contentDescription = item.label
                        )
                    },
                    label = {
                        Text(item.label)
                    },
                    alwaysShowLabel = false
                )
            }
        }
    }
}
