package com.omspark.clearnews

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.omspark.clearnews.model.Coverage
import com.omspark.clearnews.model.Pagination
import com.omspark.clearnews.model.ReaderContent
import com.omspark.clearnews.model.StoryPage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The Today screen (docs/android-spec.md section 7). */
class TodayTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val politics = story("budget", outlet = "NPR News").copy(
        topics = listOf("us_politics"),
        coverage = listOf(
            Coverage("Other Outlet", "Another headline about the budget", "https://example.com/other"),
            Coverage("Third Outlet", "A third headline", "https://example.com/third"),
        ),
    )
    private val asksPolitics = story("court").copy(topics = listOf("world", "us_politics"))

    private val opened = mutableListOf<String>()
    private val api = FakeApi {
        if (it.tab == "all") today(politics, asksPolitics, story("rocket")) else storyPage(it.tab)
    }.apply {
        reader = { url ->
            opened += url
            ReaderContent(status = "ok", url = url, contentHtml = "<p>Text.</p>", wordCount = 200)
        }
    }

    private fun today(vararg stories: com.omspark.clearnews.model.Article) =
        StoryPage(stories.toList(), Pagination(1, 1), complete = true, briefAt = NOON.minusSeconds(600))

    private fun open() {
        TestApp.open(api)
        rule.waitForText("Test story budget")
    }

    private val list = SemanticsMatcher("the list") {
        it.config.contains(SemanticsActions.ScrollToIndex) && it.config.contains(SemanticsProperties.VerticalScrollAxisRange)
    }

    @Test
    fun theHeaderCountsTheStoriesAndDatesTheEdition() {
        open()
        rule.onNodeWithText("3 stories", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("updated 10m ago", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("December 28", substring = true, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun theFinishLineGivesTheNextEdition() {
        open()
        rule.onNode(list).performScrollToNode(hasText("You're all caught up."))
        rule.onNodeWithText("The next edition is due around", substring = true, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun marksShowOnlyWhenPoliticsIsTheMainTopic() {
        open()
        assertEquals(1, rule.onAllNodesWithText("NPR", useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals(1, rule.onAllNodesWithText("Fox: not yet", useUnmergedTree = true).fetchSemanticsNodes().size)
        rule.onNodeWithContentDescription("Covered by NPR News", substring = true).assertExists()
        rule.onNodeWithContentDescription("Not covered by Fox News yet", substring = true).assertExists()
    }

    @Test
    fun coverageCountsEveryOutletAndOpensEachHeadline() {
        open()
        rule.onNode(hasStateDescription("Collapsed")).assertTextContains("Covered by 3 outlets").assertHasClickAction().performClick()
        rule.onNode(hasStateDescription("Expanded")).assertIsDisplayed()
        rule.onNodeWithText("Other Outlet · Another headline about the budget").performClick()
        rule.waitUntil(5_000) { opened.isNotEmpty() }
        assertEquals(listOf("https://example.com/other"), opened)
        rule.waitForText("Another headline about the budget")
    }

    @Test
    fun aHeadlineOpensItsStory() {
        open()
        rule.onNodeWithText("Test story rocket", useUnmergedTree = true).performClick()
        rule.waitUntil(5_000) { opened.isNotEmpty() }
        assertEquals(listOf("https://example.com/rocket"), opened)
    }

    @Test
    fun withoutAnEditionTheFirstTabShowsCards() {
        api.answer = { storyPage(it.tab, pages = 1) }
        TestApp.open(api)
        rule.waitForText("Test story all-1-1")
        rule.onNodeWithText("20 stories").assertDoesNotExist()
        rule.onNodeWithText("What happened in all-1-1.", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun aSearchFromTodayShowsCards() {
        open()
        api.answer = { storyPage("found", pages = 1) }
        rule.onNodeWithText("Search articles").performTextInput("found")
        rule.waitForText("Test story found-1-1")
        rule.onNodeWithText("What happened in found-1-1.", useUnmergedTree = true).assertIsDisplayed()
    }
}
