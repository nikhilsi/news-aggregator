package com.omspark.clearnews.ui.navigation

import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import com.omspark.clearnews.model.ReaderTarget
import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
data object HomeRoute

@Serializable
data object SettingsRoute

@Serializable
data object AboutRoute

@Serializable
data object TopicsRoute

/** The story's details travel in the route, so the reader survives Android closing the app. */
@Serializable
data class ReaderRoute(
    val url: String,
    val title: String? = null,
    val outlet: String? = null,
    val imageUrl: String? = null,
    val publishedAt: String? = null,
) {
    constructor(target: ReaderTarget) :
        this(target.url, target.title, target.outlet, target.imageUrl, target.publishedAt?.toString())

    val target: ReaderTarget
        get() = ReaderTarget(url, title, outlet, imageUrl, publishedAt?.let(Instant::parse))
}

/** Opens a screen from a tap on [from]. Only while that screen is active, so a double tap opens one screen. */
fun NavController.openFrom(from: NavBackStackEntry, route: Any) {
    if (from.isActive) navigate(route)
}

fun NavController.closeFrom(from: NavBackStackEntry) {
    if (from.isActive) popBackStack()
}

private val NavBackStackEntry.isActive get() = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
