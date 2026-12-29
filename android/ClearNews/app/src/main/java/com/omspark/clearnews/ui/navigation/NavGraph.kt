package com.omspark.clearnews.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.omspark.clearnews.model.ReaderTarget
import com.omspark.clearnews.state.AppSettings
import com.omspark.clearnews.ui.home.HomeScreen
import com.omspark.clearnews.ui.reader.ReaderScreen
import com.omspark.clearnews.ui.settings.AboutScreen
import com.omspark.clearnews.ui.settings.SettingsScreen
import com.omspark.clearnews.ui.topics.TopicsScreen
import com.omspark.clearnews.viewmodel.HomeViewModel

/** The two screens with the bar at the bottom. */
enum class MainScreen(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Default.Home),
    SETTINGS("Settings", Icons.Default.Settings),
}

@Composable
fun ClearNewsNavGraph(nav: NavHostController, home: HomeViewModel, settings: AppSettings) {
    fun goTo(screen: MainScreen) = when (screen) {
        MainScreen.HOME -> nav.popBackStack(HomeRoute, inclusive = false)
        MainScreen.SETTINGS -> nav.navigate(SettingsRoute) { launchSingleTop = true }
    }

    val tapped by home.tapped.collectAsStateWithLifecycle()
    LaunchedEffect(tapped) {
        tapped?.let { tap ->
            // Over Today, in place of whatever was open.
            nav.popBackStack(HomeRoute, inclusive = false)
            tap.story?.let { nav.navigate(ReaderRoute(it)) }
            home.tapUsed()
        }
    }

    NavHost(
        navController = nav,
        startDestination = HomeRoute,
        // Shows behind a screen that shrinks under a back swipe; the window itself is white.
        modifier = Modifier.background(MaterialTheme.colorScheme.background),
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
        popEnterTransition = { EnterTransition.None },
        popExitTransition = { ExitTransition.None },
    ) {
        composable<HomeRoute> { entry ->
            MainScaffold(MainScreen.HOME, ::goTo) { padding ->
                HomeScreen(
                    home = home,
                    onOpen = { target: ReaderTarget -> nav.openFrom(entry, ReaderRoute(target)) },
                    onEditTopics = { nav.openFrom(entry, TopicsRoute) },
                    padding = padding,
                )
            }
        }
        composable<TopicsRoute>(
            enterTransition = { slideInHorizontally { it / 4 } + fadeIn() },
            popExitTransition = { slideOutHorizontally { it / 4 } + fadeOut() },
        ) { entry ->
            val tabs by home.feed.tabs.collectAsStateWithLifecycle()
            TopicsScreen(settings, tabs, onBack = { nav.closeFrom(entry) })
        }
        composable<SettingsRoute> { entry ->
            MainScaffold(MainScreen.SETTINGS, ::goTo) { padding ->
                SettingsScreen(
                    settings = settings,
                    alerts = home.alerts,
                    onAbout = { nav.openFrom(entry, AboutRoute) },
                    padding = padding,
                )
            }
        }
        composable<AboutRoute>(
            enterTransition = { slideInHorizontally { it / 4 } + fadeIn() },
            popExitTransition = { slideOutHorizontally { it / 4 } + fadeOut() },
        ) { entry ->
            AboutScreen(onBack = { nav.closeFrom(entry) })
        }
        composable<ReaderRoute>(
            enterTransition = { slideInHorizontally { it / 4 } + fadeIn() },
            popExitTransition = { slideOutHorizontally { it / 4 } + fadeOut() },
        ) { entry ->
            ReaderScreen(settings = settings, onBack = { nav.closeFrom(entry) })
        }
    }
}

/** A main screen with the bar. The highlighted item is the screen itself, so the two can never disagree. */
@Composable
private fun MainScaffold(
    screen: MainScreen,
    onSelect: (MainScreen) -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                for (item in MainScreen.entries) {
                    NavigationBarItem(
                        selected = item == screen,
                        onClick = { if (item != screen) onSelect(item) },
                        icon = { Icon(item.icon, contentDescription = null) },
                        label = { Text(item.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedTextColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                    )
                }
            }
        },
        content = content,
    )
}
