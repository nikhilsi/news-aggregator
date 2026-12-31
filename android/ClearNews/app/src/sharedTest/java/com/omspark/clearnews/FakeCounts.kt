package com.omspark.clearnews

import java.time.Instant

/** The counts as a list, one a line: "tab_open tab=space". Nothing goes to Google. */
class FakeCounts : CountSink, VisitCountStore {
    val sent = mutableListOf<String>()
    override var counts = VisitCounts()

    override fun send(name: String, facts: Map<String, Any>) {
        sent += (listOf(name) + facts.map { (key, value) -> "$key=$value" }).joinToString(" ")
    }

    fun make(now: () -> Instant) = Counts(this, this) { now().toEpochMilli() / 1000.0 }
}
