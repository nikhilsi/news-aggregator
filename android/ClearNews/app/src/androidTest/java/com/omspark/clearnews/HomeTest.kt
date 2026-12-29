package com.omspark.clearnews

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The lists on the Home screen (docs/android-spec.md sections 6 and 7). */
class HomeTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private fun card(name: String) = rule.onNodeWithText("Test story $name", useUnmergedTree = true)

    private fun scrollTo(name: String) = rule.onNode(hasScrollToIndexAction().and(hasStories))
        .performScrollToNode(hasText("Test story $name"))

    /** The story list, not the row of tabs. */
    private val hasStories = androidx.compose.ui.test.SemanticsMatcher("the story list") {
        it.config.contains(androidx.compose.ui.semantics.SemanticsActions.ScrollToIndex) &&
            it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange)
    }

    @Test
    fun aNewTabStartsAtTheTopAndTodayKeepsItsPlace() {
        TestApp.open()
        rule.waitForText("Test story all-1-1")
        scrollTo("all-1-15")
        card("all-1-15").assertIsDisplayed()
        rule.onNodeWithText("Latest").performClick()
        rule.waitForText("Test story latest-1-1")
        card("latest-1-1").assertIsDisplayed()
        rule.onNodeWithText("Today").performClick()
        rule.waitForText("Test story all-1-15")
        card("all-1-15").assertIsDisplayed()
    }

    @Test
    fun scrollingLoadsEveryPage() {
        val api = FakeApi()
        TestApp.open(api)
        rule.waitForText("Test story all-1-1")
        scrollTo("all-1-20")
        rule.waitUntil(5_000) { api.asked.any { it.page == 2 } }
        rule.waitForIdle()
        scrollTo("all-2-20")
        rule.waitUntil(5_000) { api.asked.any { it.page == 3 } }
        rule.waitForIdle()
        scrollTo("all-3-20")
        rule.onNode(hasScrollToIndexAction().and(hasStories)).performScrollToNode(hasText("You're all caught up"))
        assertEquals(listOf(1, 2, 3), api.asked.map { it.page })
    }

    @Test
    fun aFailedPullKeepsTheStoriesAndSaysWhy() {
        val api = FakeApi()
        TestApp.open(api)
        rule.waitForText("Test story all-1-1")
        api.answer = { offline() }
        rule.onNode(hasScrollToIndexAction().and(hasStories)).performTouchInput { swipeDown() }
        rule.waitForText("No internet connection")
        card("all-1-1").assertIsDisplayed()
    }

    @Test
    fun retryAfterAnOfflineStartBringsStoriesAndTabs() {
        val api = FakeApi { offline() }
        api.tabs = { offline() }
        TestApp.open(api)
        rule.waitForText("No internet connection")
        api.answer = { storyPage(it.tab) }
        api.tabs = { TABS }
        rule.onNodeWithText("Retry").performClick()
        rule.waitForText("Test story all-1-1")
        rule.onNodeWithText("Latest").assertIsDisplayed()
    }

    @Test
    fun aPullShowsTheNewStoriesAtTheTop() {
        val api = FakeApi()
        TestApp.open(api)
        rule.waitForText("Test story all-1-1")
        api.answer = { storyPage(it.tab).let { page -> page.copy(articles = List(5) { n -> story("new-$n") } + page.articles) } }
        rule.onNode(hasScrollToIndexAction().and(hasStories)).performTouchInput { swipeDown() }
        rule.waitForText("Test story new-0")
        card("new-0").assertIsDisplayed()
    }

    @Test
    fun searchIsSentOnceAfterAPauseAndClearReturnsToTheTab() {
        val api = FakeApi { storyPage(if (it.search.isEmpty()) it.tab else "found") }
        TestApp.open(api)
        rule.waitForText("Test story all-1-1")
        val typed = System.currentTimeMillis()
        var sent = 0L
        api.answer = {
            sent = System.currentTimeMillis()
            storyPage(if (it.search.isEmpty()) it.tab else "found")
        }
        rule.onNodeWithText("Search articles").performTextInput("mars ")
        rule.waitForText("Test story found-1-1")
        assertTrue("sent after ${sent - typed} ms", sent - typed >= 400)
        assertEquals(listOf("", "mars"), api.asked.filter { it.page == 1 }.map { it.search })
        rule.onNodeWithContentDescription("Clear search").performClick()
        rule.waitForText("Test story all-1-1")
        rule.onNodeWithText("Search articles").assertIsDisplayed()
    }
}
