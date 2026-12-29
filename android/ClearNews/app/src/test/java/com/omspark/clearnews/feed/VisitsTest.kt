package com.omspark.clearnews.feed

import com.omspark.clearnews.NOON
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

/** The rules for "New since your last visit" (docs/android-spec.md section 9, web/src/lib/visits.ts). */
class VisitsTest {
    private var now = NOON
    private val store = object : VisitStore {
        override var lastSeen: Instant? = null
        override var base: Instant? = null
    }

    private fun visits() = Visits(store) { now }

    private fun later(minutes: Long) {
        now += Duration.ofMinutes(minutes)
    }

    @Test
    fun `a first visit marks nothing`() {
        val visits = visits()
        assertFalse(visits.arrive())
        assertNull(visits.newSince.value)
        assertFalse(isNew(NOON, visits.newSince.value))
    }

    @Test
    fun `after 30 minutes away, stories since the last visit ended are new`() {
        visits().arrive()
        later(10)
        visits().stillHere()
        val left = now
        later(31)
        val visits = visits()
        assertTrue(visits.arrive())
        assertEquals(left, visits.newSince.value)
        assertTrue(isNew(left + Duration.ofMinutes(1), visits.newSince.value))
        assertFalse(isNew(left, visits.newSince.value))
        assertFalse(isNew(null, visits.newSince.value))
    }

    @Test
    fun `30 minutes exactly is still the same visit`() {
        visits().arrive()
        later(30)
        assertFalse(visits().arrive())
    }

    @Test
    fun `a quick return keeps the same marks`() {
        visits().arrive()
        val left = now
        later(40)
        visits().arrive()
        later(5)
        visits().stillHere()
        later(20)
        val visits = visits()
        assertFalse(visits.arrive())
        assertEquals(left, visits.newSince.value)
    }

    @Test
    fun `a long time on screen is not time away`() {
        val visits = visits()
        visits.arrive()
        repeat(90) {
            later(1)
            visits.stillHere()
        }
        later(2)
        assertFalse(visits.arrive())
    }

    @Test
    fun `a clock set back starts no visit`() {
        visits().arrive()
        later(-600)
        assertFalse(visits().arrive())
    }
}
