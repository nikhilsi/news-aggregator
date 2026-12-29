package com.omspark.clearnews.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.omspark.clearnews.ui.home.HomeScreen
import com.omspark.clearnews.ui.reader.ReaderScreen
import com.omspark.clearnews.ui.settings.AboutScreen
import com.omspark.clearnews.ui.settings.SettingsScreen
import com.omspark.clearnews.viewmodel.ClearNewsViewModel
import com.omspark.clearnews.viewmodel.HomeViewModel

private data class TabItem(
    val label: String,
    val icon: ImageVector,
    val route: String,
)

private val tabs = listOf(
    TabItem("Home", Icons.Default.Home, "home"),
    TabItem("Settings", Icons.Default.Settings, "settings"),
)

@Composable
fun ClearNewsNavGraph(
    navController: NavHostController,
    viewModel: ClearNewsViewModel,
    home: HomeViewModel,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val selectedArticle by viewModel.selectedArticle.collectAsState()

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                ) {
                    tabs.forEachIndexed { index, tab ->
                        NavigationBarItem(
                            selected = selectedTab == index,
                            onClick = {
                                if (selectedTab != index) {
                                    selectedTab = index
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.startDestinationId) {
                                            saveState = false
                                        }
                                        launchSingleTop = true
                                        restoreState = false
                                    }
                                }
                            },
                            icon = {
                                Icon(tab.icon, contentDescription = tab.label)
                            },
                            label = { Text(tab.label, fontSize = 11.sp) },
                        )
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.background,
        ) { padding ->
            NavHost(
                navController = navController,
                startDestination = "home",
                modifier = Modifier.padding(padding),
            ) {
                composable("home") {
                    HomeScreen(home = home, onOpen = viewModel::openReader)
                }
                composable("settings") {
                    SettingsScreen(
                        viewModel = viewModel,
                        onAboutClick = { navController.navigate("about") },
                    )
                }
                composable("about") {
                    AboutScreen(onBack = { navController.popBackStack() })
                }
            }
        }

        // Reader overlay
        AnimatedVisibility(
            visible = selectedArticle != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
            ) {
                ReaderScreen(viewModel = viewModel)
            }
        }
    }
}
