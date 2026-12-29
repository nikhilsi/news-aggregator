package com.omspark.clearnews.ui.today

import com.omspark.clearnews.feed.FeedLoader
import com.omspark.clearnews.util.relativeTime
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Today's own words, as the iPhone app writes them. */
object TodayText {
    private val DATE = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US)

    fun count(stories: Int) = if (stories == 1) "1 story" else "$stories stories"

    /** "Monday, December 28". The app speaks English only, so its dates do too. */
    fun date(now: Instant): String = DATE.format(now.atZone(ZoneId.systemDefault()))

    fun updated(briefAt: Instant, now: Instant) = "updated ${relativeTime(briefAt, now)}"

    /** [clock] writes a time the way the phone does, in 12 or 24 hours. */
    fun nextEdition(briefAt: Instant, now: Instant, clock: (Instant) -> String): String {
        val next = briefAt + FeedLoader.EDITION
        return if (next > now) "The next edition is due around ${clock(next)}." else "The next edition is due shortly."
    }
}
