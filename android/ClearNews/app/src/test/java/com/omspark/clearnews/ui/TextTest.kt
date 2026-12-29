package com.omspark.clearnews.ui

import com.omspark.clearnews.NOON
import com.omspark.clearnews.ui.today.TodayText
import com.omspark.clearnews.util.relativeTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.Duration
import java.util.Locale
import java.util.TimeZone

/** Words that depend on numbers and times, as the iPhone app writes them. */
class TextTest {
    private val zone = TimeZone.getDefault()
    private val locale = Locale.getDefault()

    @Before
    fun fixed() {
        TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
        // English words whatever the phone speaks.
        Locale.setDefault(Locale.GERMANY)
    }

    @After
    fun restore() {
        TimeZone.setDefault(zone)
        Locale.setDefault(locale)
    }

    private fun ago(age: Duration) = relativeTime(NOON - age, NOON)

    @Test
    fun `how long ago`() {
        assertEquals("just now", ago(Duration.ofSeconds(59)))
        assertEquals("just now", ago(Duration.ofMinutes(-3)))
        assertEquals("1m ago", ago(Duration.ofSeconds(60)))
        assertEquals("59m ago", ago(Duration.ofMinutes(59)))
        assertEquals("1h ago", ago(Duration.ofMinutes(60)))
        assertEquals("23h ago", ago(Duration.ofMinutes(24 * 60 - 1)))
        assertEquals("1d ago", ago(Duration.ofDays(1)))
        assertEquals("6d ago", ago(Duration.ofHours(7 * 24 - 1)))
        assertEquals("Dec 21", ago(Duration.ofDays(7)))
    }

    @Test
    fun `the date is written in English`() {
        assertEquals("Monday, December 28", TodayText.date(NOON))
    }

    @Test
    fun `one story, many stories`() {
        assertEquals("1 story", TodayText.count(1))
        assertEquals("10 stories", TodayText.count(10))
    }

    @Test
    fun `the next edition is an hour after this one, or soon`() {
        val brief = NOON.minusSeconds(600)
        assertEquals("updated 10m ago", TodayText.updated(brief, NOON))
        assertEquals("The next edition is due around 2026-12-28T20:50:00Z.", TodayText.nextEdition(brief, NOON) { "$it" })
        assertEquals("The next edition is due shortly.", TodayText.nextEdition(brief, NOON.plusSeconds(3000)) { "$it" })
    }
}
