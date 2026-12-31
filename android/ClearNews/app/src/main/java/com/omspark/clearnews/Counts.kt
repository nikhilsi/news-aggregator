package com.omspark.clearnews

import com.omspark.clearnews.model.ReaderTarget
import com.omspark.clearnews.model.TODAY
import com.omspark.clearnews.util.siteName
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** Takes the counts away: Google Analytics in the app (Counting.kt), a list in the tests. */
fun interface CountSink {
    fun send(name: String, facts: Map<String, Any>)
}

/** This visit so far. */
@Serializable
data class VisitCounts(
    val taps: Int = 0,
    val stories: Int = 0,
    val today: Boolean = false,
    val caughtUp: Boolean = false,
    val seconds: Double = 0.0,
)

/** Kept on the phone, so closing the app in the middle of a visit doesn't start it over. */
interface VisitCountStore {
    var counts: VisitCounts
}

/**
 * Six counts that say whether a reader got caught up without wasted taps. The names and what each one means are in
 * docs/analytics.md, and the website and the iPhone app use the same ones (web/src/lib/analytics.ts).
 */
class Counts(
    private val sink: CountSink,
    private val store: VisitCountStore,
    /** Seconds that only go up, whatever happens to the phone's time. */
    private val clock: () -> Double,
) {
    /** Null until the app has been on screen once. */
    private var known: VisitCounts? = null
    private var visit: VisitCounts
        get() = known ?: VisitCounts()
        set(value) {
            known = value
        }

    /** Since when the app has been on screen; null while it isn't. */
    private var since: Double? = null
    private var before = 0.0

    private fun sinceShown(): Double = since?.let { clock() - it } ?: 0.0

    /** Seconds the app has been on screen since it started. Time in the background doesn't count. */
    private fun onScreen(): Double = before + sinceShown()

    fun shown(newVisit: Boolean) {
        visit = if (newVisit) VisitCounts() else known ?: store.counts
        since = clock()
    }

    fun hidden() {
        visit = visit.copy(seconds = visit.seconds + sinceShown())
        before = onScreen()
        since = null
        store.counts = visit
    }

    private fun tap(name: String, facts: Map<String, Any>) {
        visit = visit.copy(taps = visit.taps + 1)
        sink.send(name, facts)
    }

    /** Today's edition is on the screen. Once a visit. */
    fun today() {
        if (visit.today) return
        visit = visit.copy(today = true)
        sink.send("today_open", emptyMap())
    }

    /** The reader got to "You're all caught up". Once a visit. */
    fun caughtUp() {
        if (visit.caughtUp) return
        visit = visit.copy(caughtUp = true)
        val seconds = (visit.seconds + sinceShown()).roundToInt()
        sink.send("caught_up", mapOf("taps" to visit.taps, "stories_opened" to visit.stories, "seconds" to seconds))
    }

    fun tab(id: String) = tap("tab_open", mapOf("tab" to tabName(id)))

    /** A story opened in the reader. [again] when Android closed the app under it and has now brought it back. */
    fun story(target: ReaderTarget, again: Boolean) = Story(target.facts()).also {
        if (again) return@also
        visit = visit.copy(stories = visit.stories + 1)
        tap("story_open", it.facts)
    }

    inner class Story(val facts: Map<String, Any>) {
        private val from = onScreen()

        /** [reason] is the server's word, or "timeout" or "network" when it gave none. */
        fun failed(reason: String) = sink.send("story_failed", facts + ("reason" to reason))

        /** [share] is how far down the reader got, from 0 to 1. */
        fun closed(share: Float, readMinutes: Int?) = tap(
            "story_close",
            facts + listOfNotNull(
                "seconds" to (onScreen() - from).roundToInt(),
                "percent" to (share * 100).roundToInt(),
                readMinutes?.let { "read_minutes" to it },
            ),
        )
    }
}

/** What is known about an opened story: never its headline or address. */
private fun ReaderTarget.facts(): Map<String, Any> = listOfNotNull(
    "opened_from" to place.openedFrom,
    "outlet" to (outlet ?: siteName(url)),
    place.topic?.let { "topic" to it },
    place.position?.let { "position" to it },
    place.tab?.let { "tab" to tabName(it) },
).toMap()

/** The first tab goes by its name, not its id ("all"). */
private fun tabName(id: String) = if (id == TODAY) "today" else id
