
package com.example.meme30

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.meme30.ui.components.BottomNavigation
import com.example.meme30.ui.components.LocalNetworkPermissionGate
import com.example.meme30.ui.theme.MeMe30Theme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MeMe30Theme {
                LocalNetworkPermissionGate {
                    val navController = rememberNavController()
                    var isBottomBarVisible by remember { mutableStateOf(true) }
                    val backStackEntry by navController.currentBackStackEntryAsState()
                    val currentRoute = backStackEntry?.destination?.route

                    LaunchedEffect(currentRoute) {
                        if (currentRoute != Routes.HOME && currentRoute != Routes.MEMES) {
                            isBottomBarVisible = true
                        }
                    }

                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        bottomBar = {
                            BottomNavigation(
                                navController = navController,
                                isScrollVisible = isBottomBarVisible
                            )
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .consumeWindowInsets(innerPadding)
                                .navigationBarsPadding()
                        ) {
                            AppNavigation(
                                navController = navController,
                                onBottomBarVisibilityChange = {
                                    isBottomBarVisible = it
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
