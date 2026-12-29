package com.omspark.clearnews

import android.content.pm.ActivityInfo
import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.omspark.clearnews.model.ReaderContent
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Screens, back and rotation (docs/android-spec.md sections 3 and 5). */
class NavigationTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private var opened: ActivityScenario<MainActivity>? = null
    private val api = FakeApi().apply {
        reader = { ReaderContent(status = "ok", url = it, contentHtml = "<p>The text of ${it.substringAfterLast('/')}.</p>", wordCount = 200) }
    }

    private val list = SemanticsMatcher("the story list") {
        it.config.contains(SemanticsActions.ScrollToIndex) && it.config.contains(SemanticsProperties.VerticalScrollAxisRange)
    }

    private fun open(): ActivityScenario<MainActivity> = TestApp.open(api).also {
        opened = it
        rule.waitForText("Test story all-1-1")
    }

    private fun back() {
        TestApp.device.pressBack()
        rule.waitForIdle()
    }

    private fun assertBarShows(item: String) = rule.onNode(hasText(item).and(isSelectable())).assertIsSelected()

    @After
    fun close() {
        opened?.close()
    }

    @Test
    fun backFromTheReaderReturnsToTheSamePlace() {
        open()
        rule.onNode(list).performScrollToNode(hasText("Test story all-1-12"))
        rule.onNodeWithText("Test story all-1-12", useUnmergedTree = true).performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Search articles")).fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithContentDescription("Close reader").assertIsDisplayed()
        back()
        rule.onNodeWithText("Test story all-1-12", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(Lifecycle.State.RESUMED, opened!!.state)
    }

    @Test
    fun backFromAnotherTabGoesToTodayThenLeaves() {
        open()
        rule.onNodeWithText("Space").performClick()
        rule.waitForText("Test story space-1-1")
        back()
        rule.waitForText("Test story all-1-1")
        rule.onNodeWithText("Today").assertIsSelected()
        TestApp.device.pressBack()
        TestApp.device.wait(Until.gone(By.pkg(TestApp.context.packageName)), 5_000)
        assertTrue(opened!!.state < Lifecycle.State.STARTED)
    }

    @Test
    fun backFromASearchClearsItAndGoesToToday() {
        api.answer = { storyPage(if (it.search.isEmpty()) it.tab else "found") }
        open()
        rule.onNodeWithText("Search articles").performTextInput("mars")
        rule.waitForText("Test story found-1-1")
        // The first back closes the keyboard, if one is up.
        TestApp.device.pressKeyCode(KeyEvent.KEYCODE_ESCAPE)
        repeat(2) { if (rule.onAllNodes(hasText("mars")).fetchSemanticsNodes().isNotEmpty()) back() }
        rule.waitForText("Test story all-1-1")
        rule.onNodeWithText("Search articles").assertIsDisplayed()
    }

    @Test
    fun theBarAlwaysNamesTheScreen() {
        open()
        assertBarShows("Home")
        rule.onNode(hasText("Settings").and(isSelectable())).performClick()
        assertBarShows("Settings")
        back()
        assertBarShows("Home")
        // Settings opens again after a back, which it once didn't.
        rule.onNode(hasText("Settings").and(isSelectable())).performClick()
        rule.onNodeWithText("Font Size").assertIsDisplayed()
        opened!!.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        rule.waitForIdle()
        rule.onNodeWithText("Font Size").assertExists()
        assertBarShows("Settings")
    }

    @Test
    fun rotationKeepsTheStoryAndTheActivity() {
        open()
        var before = 0
        opened!!.onActivity { before = System.identityHashCode(it) }
        rule.onNodeWithText("Test story all-1-1", useUnmergedTree = true).performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("1 min read", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        opened!!.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        rule.waitForIdle()
        rule.onNodeWithText("Test story all-1-1").assertExists()
        opened!!.onActivity { assertEquals(before, System.identityHashCode(it)) }
        assertEquals(1, api.asked.size)
    }

    @Test
    fun aClosedAppComesBackToTheTabTheSearchAndTheStory() {
        open()
        rule.onNodeWithText("Space").performClick()
        rule.waitForText("Test story space-1-1")
        rule.onNodeWithText("Test story space-1-1", useUnmergedTree = true).performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Search articles")).fetchSemanticsNodes().isEmpty() }
        // Android saves the state and builds the activity again, as after closing the app in the background.
        opened!!.recreate()
        rule.waitForText("Test story space-1-1")
        rule.onNodeWithContentDescription("Close reader").assertIsDisplayed()
        back()
        rule.waitForText("Test story space-1-1")
        rule.onNodeWithText("Space").assertIsSelected()
    }

    @Test
    fun aDoubleTapOpensOneStory() {
        open()
        val card = TestApp.device.findObject(By.text("Test story all-1-1")).visibleCenter
        TestApp.device.click(card.x, card.y)
        TestApp.device.click(card.x, card.y)
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Search articles")).fetchSemanticsNodes().isEmpty() }
        rule.waitForIdle()
        back()
        rule.waitForText("Search articles")
    }
}
