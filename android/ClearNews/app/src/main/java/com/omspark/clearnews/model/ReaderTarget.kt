package com.omspark.clearnews.model

import kotlinx.serialization.Serializable
import java.time.Instant

/**
 * What the reader opens, with what is known before its text arrives: a story from a list, another outlet's headline
 * (no photo or date), or only an address from a tapped alert.
 */
data class ReaderTarget(
    val url: String,
    val title: String? = null,
    val outlet: String? = null,
    val imageUrl: String? = null,
    val publishedAt: Instant? = null,
    val place: StoryPlace = StoryPlace(StoryPlace.ALERT),
)

/** Where a story was opened from, for the counts (docs/analytics.md). */
@Serializable
data class StoryPlace(
    val openedFrom: String,
    val topic: String? = null,
    /** Its place in the list, from 1. */
    val position: Int? = null,
    val tab: String? = null,
) {
    companion object {
        const val TODAY_LIST = "today"
        const val COVERAGE = "coverage"
        const val TOPICS = "topics"
        const val TAB = "tab"
        const val SEARCH = "search"
        const val ALERT = "alert"
    }
}

fun Article.asTarget(place: StoryPlace) = ReaderTarget(url, title, sourceName, imageUrl, publishedAt, place)

/** Another outlet's headline, under a story at [place]. */
fun Coverage.asTarget(place: StoryPlace) =
    ReaderTarget(url, title, sourceName, place = place.copy(openedFrom = StoryPlace.COVERAGE))
