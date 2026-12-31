package com.omspark.clearnews

import org.junit.Assert.assertEquals
import org.junit.Test

class CountingTest {
    @Test
    fun `nothing is counted in Europe`() {
        val zones = listOf(
            "Europe/Paris", "Europe/London", "Europe/Zurich", "Atlantic/Canary", "Atlantic/Reykjavik", "Asia/Nicosia",
            "America/Martinique", "UTC", "America/Los_Angeles", "Asia/Kolkata", "Atlantic/Bermuda", "Africa/Cairo",
        )
        assertEquals(zones.take(8), zones.filter(::inEurope))
    }
}
