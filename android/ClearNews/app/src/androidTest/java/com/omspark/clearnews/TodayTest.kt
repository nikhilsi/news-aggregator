package com.omspark.clearnews

import android.text.format.DateFormat
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.Lifecycle
import com.omspark.clearnews.model.Coverage
import com.omspark.clearnews.model.Pagination
import com.omspark.clearnews.model.ReaderContent
import com.omspark.clearnews.model.StoryPage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.util.Date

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
    fun theRowsKeepTheServersOrder() {
        open()
        val tops = listOf("budget", "court", "rocket").map {
            rule.onNodeWithText("Test story $it", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
        }
        assertEquals(tops.sorted(), tops)
    }

    @Test
    fun theFinishLineGivesTheTimeAsThePhoneWritesIt() {
        open()
        rule.onNode(list).performScrollToNode(hasText("You're all caught up."))
        val next = DateFormat.getTimeFormat(TestApp.context).format(Date.from(NOON.plusSeconds(3000)))
        rule.onNodeWithText("The next edition is due around $next.", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun aPhotoIsNotASecondButton() {
        api.answer = { today(story("photo").copy(imageUrl = "android.resource://${TestApp.context.packageName}/mipmap/ic_launcher_foreground")) }
        TestApp.open(api)
        rule.waitForText("Test story photo")
        rule.waitForIdle()
        // Everything that can be tapped has a name.
        val nameless = SemanticsMatcher("has no name") {
            it.config.getOrNull(SemanticsProperties.Text).isNullOrEmpty() &&
                it.config.getOrNull(SemanticsProperties.ContentDescription).isNullOrEmpty()
        }
        rule.onAllNodes(hasClickAction().and(hasAnyAncestor(list)).and(nameless)).assertCountEquals(0)
    }

    @Test
    fun aNewEditionDoesntCarryTheScreenAway() {
        val stories = List(20) { story("s$it") }
        api.answer = { today(*stories.toTypedArray()) }
        val opened = TestApp.open(api)
        rule.waitForText("Test story s0")
        rule.onNode(list).performScrollToNode(hasText("Test story s4"))
        rule.onNode(list).performTouchInput { swipeUp(startY = centerY, endY = centerY - 300) }
        rule.waitForIdle()
        val first = rule.onAllNodes(hasText("Test story", substring = true)).fetchSemanticsNodes().first().config[SemanticsProperties.Text].first().text
        // The story at the top of the screen moves to the end of the next edition.
        val moved = stories.first { it.title == first }
        api.answer = { today(*(stories - moved + moved).toTypedArray()) }
        TestApp.time = NOON.plusSeconds(4000)
        opened.moveToState(Lifecycle.State.CREATED)
        opened.moveToState(Lifecycle.State.RESUMED)
        rule.waitUntil(5_000) { api.asked.any { it.refresh } }
        rule.waitForIdle()
        rule.onNodeWithText("You're all caught up.").assertDoesNotExist()
        rule.onNodeWithText(first).assertDoesNotExist()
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
        // Behind the keyboard on a small phone.
        rule.onNodeWithText("What happened in found-1-1.", useUnmergedTree = true).assertExists()
    }
}
