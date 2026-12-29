package com.omspark.clearnews

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.Lifecycle
import com.omspark.clearnews.model.Pagination
import com.omspark.clearnews.model.StoryPage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.Duration

/** Topic sections, Edit topics and the "New" marks on the device (docs/android-spec.md section 9). */
class TopicsTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val api = FakeApi {
        when (it.tab) {
            "all" -> StoryPage(listOf(story("one"), story("two", at = null)), Pagination(1, 1), complete = true, briefAt = NOON.minusSeconds(600))
            "space" -> StoryPage(listOf(story("one")), Pagination(1, 1), complete = true)
            "tech" -> offline()
            else -> storyPage(it.tab)
        }
    }

    private val list = SemanticsMatcher("the list") {
        it.config.contains(SemanticsActions.ScrollToIndex) && it.config.contains(SemanticsProperties.VerticalScrollAxisRange)
    }

    private fun scrollTo(text: String) = rule.onNode(list).performScrollToNode(hasText(text))

    private fun topic(name: String) = rule.onNode(hasText(name).and(isToggleable()))

    private fun open(topics: List<String> = listOf("ai", "space", "tech")) = TestApp.open(api, topics).also {
        rule.waitForText("Test story one")
    }

    @Test
    fun theSectionsShowStoriesNothingMoreAndFailure() {
        open()
        rule.waitUntil(5_000) { api.asked.size == 4 }
        scrollTo("Your topics")
        scrollTo("Test story ai-1-4")
        rule.onNodeWithText("Test story ai-1-5").assertDoesNotExist()
        scrollTo("Nothing beyond what Today shows.")
        scrollTo("Could not load Technology.")
    }

    @Test
    fun seeAllOpensTheTabAndBackReturnsToTheSamePlace() {
        open()
        scrollTo("Could not load Technology.")
        rule.onNodeWithContentDescription("See all in Technology").performClick()
        rule.waitForText("Technology")
        rule.onNodeWithText("Technology").assertIsSelected()
        TestApp.device.pressBack()
        rule.waitForText("Could not load Technology.")
        rule.onNodeWithText("Could not load Technology.").assertIsDisplayed()
    }

    @Test
    fun topicsArePickedMovedAndReset() {
        open(listOf("ai", "space"))
        scrollTo("Your topics")
        rule.onNodeWithText("Edit topics").performClick()
        rule.waitForText("Pick the sections shown under Today and their order.")
        rule.onNodeWithText("Today").assertDoesNotExist()
        rule.onNodeWithText("Latest").assertDoesNotExist()
        rule.onNodeWithContentDescription("Move AI up").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Move AI down").performClick()
        assertEquals(listOf("space", "ai"), TestApp.app.settings.topics.value)
        topic("Technology").assertIsOff().performClick()
        topic("Technology").assertIsOn()
        topic("Space").performClick()
        assertEquals(listOf("ai", "tech"), TestApp.app.settings.topics.value)
        topic("AI").performClick()
        topic("Technology").performClick()
        TestApp.device.pressBack()
        rule.waitForText("Your topics")
        scrollTo("No topics picked. Use Edit topics to add sections here.")
        rule.onNodeWithText("Edit topics").performClick()
        rule.waitForText("Reset to the defaults")
        rule.onNodeWithText("Reset to the defaults").performClick()
        assertEquals(listOf("ai", "physical_ai", "space", "local", "india", "finance"), TestApp.app.settings.topics.value)
    }

    @Test
    fun storiesSinceTheLastVisitAreMarkedAfterTimeAway() {
        val opened = open(listOf("ai"))
        rule.onNodeWithText("New", useUnmergedTree = true).assertDoesNotExist()
        opened.moveToState(Lifecycle.State.CREATED)
        TestApp.time = NOON + Duration.ofMinutes(45)
        val all = api.answer
        api.answer = { asked ->
            if (asked.tab == "all") {
                StoryPage(
                    listOf(story("fresh", at = NOON + Duration.ofMinutes(20)), story("one"), story("two", at = null)),
                    Pagination(1, 1), complete = true, briefAt = NOON + Duration.ofMinutes(40),
                )
            } else {
                all(asked)
            }
        }
        opened.moveToState(Lifecycle.State.RESUMED)
        rule.waitForText("Test story fresh")
        rule.onNodeWithText("1 new since your last visit", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("New", useUnmergedTree = true).assertIsDisplayed()
    }
}
