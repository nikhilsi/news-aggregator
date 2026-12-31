package com.omspark.clearnews

import android.content.Intent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import com.omspark.clearnews.model.Coverage
import com.omspark.clearnews.model.Pagination
import com.omspark.clearnews.model.ReaderContent
import com.omspark.clearnews.model.StoryPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Walks the app like a reader and checks every count (docs/analytics.md). The website has the same walk (count-walk.mjs). */
class CountsWalkTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val first = story("one", outlet = "NPR News").copy(
        topics = listOf("space"),
        coverage = listOf(Coverage("Other Outlet", "Another headline", "https://example.com/other")),
    )
    private val stories = listOf(first) + List(9) { story("s$it").copy(category = "tech") }
    private val api = FakeApi {
        if (it.tab == "all" && it.search.isEmpty()) {
            StoryPage(stories, Pagination(1, 1), complete = true, briefAt = NOON.minusSeconds(600))
        } else {
            storyPage(it.search.ifEmpty { it.tab }, pages = 1)
        }
    }.apply {
        reader = { url ->
            if ("s1" in url) offline()
            if ("other" in url) ReaderContent(status = "failed", url = url, reason = "forbidden")
            else ReaderContent(status = "ok", url = url, title = "Page", contentHtml = "<p>${"Words. ".repeat(3000)}</p>", wordCount = 800)
        }
    }

    private val list = SemanticsMatcher("the list") {
        it.config.contains(SemanticsActions.ScrollToIndex) && it.config.contains(SemanticsProperties.VerticalScrollAxisRange)
    }
    private val sent get() = TestApp.counts.sent
    private fun names() = sent.map { it.substringBefore(" ") }

    private fun sees(count: String) = rule.waitUntil("$count, after $sent", 10_000) { sent.any { it.startsWith(count) } }

    private fun close(outlet: String) {
        rule.onNodeWithContentDescription("Close reader").performClick()
        rule.waitUntil("$outlet closed, after $sent", 5_000) { sent.last().startsWith("story_close") && outlet in sent.last() }
    }

    @Test
    fun aVisitFromTodayToTheEnd() {
        val opened = TestApp.open(api)
        rule.waitForText("Test story one")
        sees("today_open")

        rule.onNodeWithText("Test story one", useUnmergedTree = true).performClick()
        rule.waitForReaderPage(opened, "Page")
        TestApp.time = NOON.plusSeconds(30)
        opened.onActivity { it.readerPage()!!.apply { scrollTo(0, 2000) } }
        rule.waitForIdle()
        close("NPR News")
        val percent = Regex("percent=(\\d+)").find(sent.last())!!.groupValues[1].toInt()
        assertTrue("part of a long story, not $percent", percent in 5..95)
        assertEquals("story_open opened_from=today outlet=NPR News topic=space position=1 tab=today", sent[1])
        assertEquals("story_close opened_from=today outlet=NPR News topic=space position=1 tab=today seconds=30 percent=$percent read_minutes=4", sent[2])

        // Another outlet's headline, which its publisher doesn't let us show.
        rule.onNode(hasStateDescription("Collapsed")).performClick()
        rule.onNodeWithText("Other Outlet · Another headline").performClick()
        sees("story_failed")
        close("Other Outlet")
        assertEquals("story_failed opened_from=coverage outlet=Other Outlet topic=space position=1 tab=today reason=forbidden", sent[4])

        rule.onNodeWithText("Test story s1", useUnmergedTree = true).performClick()
        rule.waitUntil(5_000) { sent.count { it.startsWith("story_failed") } == 2 }
        close("Test Outlet")
        assertTrue(sent[sent.size - 2], sent[sent.size - 2].endsWith("topic=tech position=3 tab=today reason=network"))

        rule.onNode(list).performScrollToNode(hasText("You're all caught up."))
        sees("caught_up")

        rule.onNodeWithText("Space").performClick()
        rule.waitForText("Test story space-1-1")
        rule.onNodeWithText("Test story space-1-1", useUnmergedTree = true).performClick()
        rule.waitForReaderPage(opened, "Page")
        close("opened_from=tab outlet=Test Outlet position=1 tab=space")

        rule.onNodeWithText("Search articles").performTextInput("found")
        rule.waitForText("Test story found-1-1")
        rule.onNodeWithText("Test story found-1-1", useUnmergedTree = true).performClick()
        close("opened_from=search")

        val story = listOf("story_open", "story_close")
        val failed = listOf("story_open", "story_failed", "story_close")
        assertEquals(listOf("today_open") + story + failed + failed + "caught_up" + "tab_open" + story + story, names())
        assertEquals("caught_up taps=6 stories_opened=3 seconds=30", sent.single { it.startsWith("caught_up") })
        assertEquals("tab_open tab=space", sent.single { it.startsWith("tab_open") })
    }

    @Test
    fun comingBackToAListLeftAtTheEndIsNotCaughtUp() {
        val opened = TestApp.open(api)
        rule.waitForText("Test story one")
        rule.onNode(list).performScrollToNode(hasText("You're all caught up."))
        sees("caught_up")
        opened.moveToState(Lifecycle.State.CREATED)
        TestApp.time = NOON.plusSeconds(31 * 60)
        api.answer = { StoryPage(stories, Pagination(1, 1), complete = true, briefAt = TestApp.time) }
        opened.moveToState(Lifecycle.State.RESUMED)
        rule.waitUntil("a second Today, after $sent", 5_000) { names().count { it == "today_open" } == 2 }
        rule.waitForIdle()
        assertEquals(listOf("today_open", "caught_up", "today_open"), names())

        rule.onNode(list).performScrollToNode(hasText("Test story one"))
        rule.waitForIdle()
        rule.onNode(list).performScrollToNode(hasText("You're all caught up."))
        rule.waitUntil(5_000) { names().count { it == "caught_up" } == 2 }
        assertEquals("caught_up taps=0 stories_opened=0 seconds=0", sent.last())
    }

    @Test
    fun aTappedAlertCountsAsOne() {
        val alert = Intent(TestApp.context, MainActivity::class.java).putExtra("kind", "breaking").putExtra("url", "https://www.example.com/news?id=1")
        TestApp.open(api, intent = alert)
        sees("story_open")
        assertEquals("story_open opened_from=alert outlet=example.com", sent.first { it.startsWith("story_open") })
        rule.onNodeWithContentDescription("Close reader").performClick()
        rule.waitForText("Test story one")
        sees("today_open")
        assertTrue(sent.toString(), "tab_open" !in names())
    }
}
