package com.omspark.clearnews.feed

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Duration
import java.time.Instant

/** Two moments kept on the phone. Nothing is sent. */
interface VisitStore {
    /** When the app was last on screen. */
    var lastSeen: Instant?

    /** When the visit before this one ended. */
    var base: Instant?
}

/**
 * "New since your last visit", by the website's rules (web/src/lib/visits.ts). A visit starts after 30 minutes away.
 * Stories published after the previous visit ended are new. A quick return keeps the same marks, and a first visit
 * has none.
 */
class Visits(private val store: VisitStore, private val now: () -> Instant) {
    private val _newSince = MutableStateFlow<Instant?>(null)

    /** Stories published after this are new; null on a first visit. */
    val newSince: StateFlow<Instant?> = _newSince.asStateFlow()

    /** The app came on screen. Returns whether a new visit starts. */
    fun arrive(): Boolean {
        val before = store.lastSeen
        val at = now()
        store.lastSeen = at
        if (before == null) return false
        val newVisit = Duration.between(before, at) > AWAY
        if (newVisit) store.base = before
        _newSince.value = store.base
        return newVisit
    }

    /** Called each minute on screen, and on leaving. */
    fun stillHere() {
        store.lastSeen = now()
    }

    private companion object {
        val AWAY: Duration = Duration.ofMinutes(30)
    }
}

fun isNew(publishedAt: Instant?, since: Instant?): Boolean = since != null && publishedAt != null && publishedAt > since
