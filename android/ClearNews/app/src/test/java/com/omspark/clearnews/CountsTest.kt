package com.omspark.clearnews

import com.omspark.clearnews.model.ReaderTarget
import com.omspark.clearnews.model.StoryPlace
import com.omspark.clearnews.model.asTarget
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration

/** The six counts (docs/analytics.md). */
class CountsTest {
    private var now = NOON
    private val fake = FakeCounts()
    private var counts = fake.make { now }

    private fun pass(seconds: Long) {
        now += Duration.ofSeconds(seconds)
    }

    private val target = story("one", outlet = "NPR News").copy(topics = listOf("space", "ai"))
        .let { it.asTarget(StoryPlace(StoryPlace.TODAY_LIST, it.mainTopic, 1, "all")) }

    @Test
    fun `a visit from Today to the end`() {
        counts.shown(newVisit = true)
        counts.today()
        pass(5)
        val story = counts.story(target, again = false)
        pass(42)
        story.closed(share = 0.876f, readMinutes = 3)
        pass(3)
        counts.caughtUp()
        counts.tab("space")
        assertEquals(
            listOf(
                "today_open",
                "story_open opened_from=today outlet=NPR News topic=space position=1 tab=today",
                "story_close opened_from=today outlet=NPR News topic=space position=1 tab=today seconds=42 percent=88 read_minutes=3",
                "caught_up taps=2 stories_opened=1 seconds=50",
                "tab_open tab=space",
            ),
            fake.sent,
        )
    }

    @Test
    fun `Today and the end count once a visit`() {
        counts.shown(newVisit = true)
        repeat(2) {
            counts.today()
            counts.caughtUp()
        }
        assertEquals(listOf("today_open", "caught_up taps=0 stories_opened=0 seconds=0"), fake.sent)
        counts.hidden()
        counts.shown(newVisit = true)
        counts.today()
        counts.caughtUp()
        assertEquals(4, fake.sent.size)
    }

    @Test
    fun `time in the background doesn't count`() {
        counts.shown(newVisit = true)
        val story = counts.story(target, again = false)
        pass(10)
        counts.hidden()
        pass(600)
        counts.shown(newVisit = false)
        pass(5)
        story.closed(1f, null)
        counts.caughtUp()
        assertEquals("seconds=15", fake.sent[1].split(" ").single { it.startsWith("seconds") })
        assertEquals("caught_up taps=2 stories_opened=1 seconds=15", fake.sent.last())
    }

    @Test
    fun `closing the app in the middle of a visit doesn't start it over`() {
        counts.shown(newVisit = true)
        counts.today()
        counts.tab("ai")
        pass(20)
        counts.hidden()
        counts = fake.make { now }
        counts.shown(newVisit = false)
        counts.today()
        val story = counts.story(target, again = true)
        pass(1)
        story.closed(0f, null)
        counts.caughtUp()
        assertEquals(listOf("today_open", "tab_open tab=ai"), fake.sent.take(2))
        assertEquals("story_close", fake.sent[2].substringBefore(" "))
        assertEquals("caught_up taps=2 stories_opened=0 seconds=21", fake.sent.last())
        assertEquals(4, fake.sent.size)
    }

    @Test
    fun `an alert's story has only its site`() {
        counts.shown(newVisit = true)
        counts.story(ReaderTarget("https://www.npr.org/2026/secret-words?q=1"), again = false).failed("forbidden")
        assertEquals(listOf("story_open opened_from=alert outlet=npr.org", "story_failed opened_from=alert outlet=npr.org reason=forbidden"), fake.sent)
    }
}
