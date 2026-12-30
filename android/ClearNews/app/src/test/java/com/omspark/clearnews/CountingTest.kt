package com.omspark.clearnews

import org.junit.Assert.assertEquals
import org.junit.Test

class CountingTest {
    @Test
    fun `nothing is counted in Europe`() {
        val zones = listOf(
            "Europe/Paris", "Europe/London", "Europe/Zurich", "Atlantic/Canary", "Atlantic/Reykjavik", "Asia/Nicosia",
            "America/Los_Angeles", "Asia/Kolkata", "Atlantic/Bermuda", "Africa/Cairo", "UTC",
        )
        assertEquals(zones.take(6), zones.filter(::inEurope))
    }
}
