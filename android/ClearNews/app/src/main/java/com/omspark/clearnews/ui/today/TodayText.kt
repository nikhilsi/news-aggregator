package com.omspark.clearnews.ui.today

import com.omspark.clearnews.feed.FeedLoader
import com.omspark.clearnews.util.relativeTime
import java.time.Instant

/** Today's own words, as the iPhone app writes them. */
object TodayText {
    fun count(stories: Int) = if (stories == 1) "1 story" else "$stories stories"

    fun updated(briefAt: Instant, now: Instant) = "updated ${relativeTime(briefAt, now)}"

    /** [clock] writes a time the way the phone does, in 12 or 24 hours. */
    fun nextEdition(briefAt: Instant, now: Instant, clock: (Instant) -> String): String {
        val next = briefAt + FeedLoader.EDITION
        return if (next > now) "The next edition is due around ${clock(next)}." else "The next edition is due shortly."
    }
}
