package com.omspark.clearnews

import android.content.pm.ActivityInfo
import android.content.res.Configuration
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
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.omspark.clearnews.model.ReaderContent
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    private fun landscape() {
        opened!!.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        rule.waitUntil("the screen turns", 5_000) {
            var turned = false
            opened!!.onActivity { turned = it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
            turned
        }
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
        // The keyboard stays down: once, Android 8 put the cursor in the search field.
        assertFalse(TestApp.device.executeShellCommand("dumpsys input_method").contains("mInputShown=true"))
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
    fun oneBackFromTheSearchFieldLeavesOrClears() {
        open()
        rule.onNodeWithText("Search articles").performClick()
        rule.waitForIdle()
        // The first closes the keyboard where there is one; the next must do something.
        repeat(2) { if (opened!!.state == Lifecycle.State.RESUMED) TestApp.device.pressBack() }
        TestApp.device.wait(Until.gone(By.pkg(TestApp.context.packageName)), 3_000)
        assertTrue(opened!!.state < Lifecycle.State.STARTED)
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
        landscape()
        rule.onNodeWithText("Font Size").assertExists()
        assertBarShows("Settings")
    }

    @Test
    fun rotationKeepsTheStoryAndTheActivity() {
        open()
        var before = 0
        opened!!.onActivity { before = System.identityHashCode(it) }
        rule.onNodeWithText("Test story all-1-1", useUnmergedTree = true).performClick()
        rule.waitForReaderPage(opened!!, "Test story all-1-1")
        landscape()
        rule.waitForReaderPage(opened!!, "Test story all-1-1")
        opened!!.onActivity { assertEquals(before, System.identityHashCode(it)) }
        assertEquals(1, api.asked.size)
    }

    /** Ends the models too, so everything has to come from what Android saved, as after closing the app. */
    private fun closeAndReopen() {
        opened!!.onActivity { it.viewModelStore.clear() }
        opened!!.recreate()
    }

    @Test
    fun aClosedAppComesBackToTheTabAndTheStory() {
        open()
        rule.onNodeWithText("Space").performClick()
        rule.waitForText("Test story space-1-1")
        rule.onNodeWithText("Test story space-1-1", useUnmergedTree = true).performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Search articles")).fetchSemanticsNodes().isEmpty() }
        val asked = api.asked.size
        closeAndReopen()
        rule.waitUntil(5_000) { api.asked.size > asked }
        rule.waitForReaderPage(opened!!, "Test story space-1-1")
        back()
        rule.waitForText("Test story space-1-1")
        rule.onNodeWithText("Space").assertIsSelected()
    }

    @Test
    fun aClosedAppComesBackToTheSearch() {
        api.answer = { storyPage(if (it.search.isEmpty()) it.tab else "found") }
        open()
        rule.onNodeWithText("Search articles").performTextInput("mars")
        rule.waitForText("Test story found-1-1")
        closeAndReopen()
        rule.waitForText("Test story found-1-1")
        rule.onNodeWithText("mars").assertExists()
        assertEquals("mars", api.asked.last().search)
    }

    @Test
    fun afterAClosedAppEachListHasItsOwnPlace() {
        open()
        rule.onNode(list).performScrollToNode(hasText("Test story all-1-15"))
        rule.onNodeWithText("Latest").performClick()
        rule.waitForText("Test story latest-1-1")
        rule.onNode(list).performScrollToNode(hasText("Test story latest-1-9"))
        rule.onNodeWithText("AI").performClick()
        rule.waitForText("Test story ai-1-1")
        closeAndReopen()
        rule.waitForText("Test story ai-1-1")
        rule.onNodeWithText("Test story ai-1-1", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("Space").performClick()
        rule.waitForText("Test story space-1-1")
        rule.onNodeWithText("Test story space-1-1", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun comingBackReloadsEvenWhenAndroidRebuiltTheScreen() {
        api.answer = { storyPage(it.tab, pages = 1, briefAt = NOON.minusSeconds(600)) }
        open()
        TestApp.time = NOON.plusSeconds(4000)
        opened!!.moveToState(Lifecycle.State.CREATED)
        opened!!.recreate()
        opened!!.moveToState(Lifecycle.State.RESUMED)
        rule.waitUntil(5_000) { api.asked.any { it.refresh } }
    }

    @Test
    fun retryCanBeReachedOnAPhoneOnItsSide() {
        api.answer = { offline() }
        opened = TestApp.open(api)
        rule.waitForText("Retry")
        landscape()
        api.answer = { storyPage(it.tab) }
        rule.onNodeWithText("Retry").performScrollTo().performClick()
        rule.waitForText("Test story all-1-1")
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
