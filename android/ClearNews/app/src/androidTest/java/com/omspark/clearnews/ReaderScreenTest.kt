package com.omspark.clearnews

import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Build
import android.webkit.WebView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import com.omspark.clearnews.model.Pagination
import com.omspark.clearnews.model.ReaderContent
import com.omspark.clearnews.model.StoryPage
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** The reader on the device: the page, its place, and what shows when there is none (docs/android-spec.md section 8). */
class ReaderScreenTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private lateinit var opened: ActivityScenario<MainActivity>
    private val device = TestApp.device

    private var story = story("long").copy(imageUrl = null)
    private val api = FakeApi { StoryPage(listOf(story), Pagination(1, 1), complete = true) }

    private val long = (1..80).joinToString("") {
        "<p>Paragraph $it. " + "Some words to fill a few lines of the page on a phone. ".repeat(4) + "</p>"
    }

    private fun answer(html: String) {
        api.reader = { ReaderContent(status = "ok", url = it, title = "Test story long", contentHtml = html, wordCount = 400) }
    }

    private fun open() {
        opened = TestApp.open(api)
        rule.waitForText("Test story long")
        rule.onNodeWithText("Test story long", useUnmergedTree = true).performClick()
    }

    /**
     * The page's text, found through accessibility. Android's browser sometimes hides a whole page from it (that is
     * why TalkBack gets SpokenStory); then the story is opened again.
     */
    private fun waitForPage(text: String) {
        repeat(4) {
            waitForUncoveredPage()
            if (!readable || runCatching { rule.waitUntil(4_000) { device.hasObject(By.textStartsWith(text)) } }.isSuccess) return
            device.pressBack()
            rule.waitForText("Search articles")
            rule.onNodeWithText("Test story long", useUnmergedTree = true).performClick()
        }
        error("never on the page: $text")
    }

    private fun waitForUncoveredPage() {
        rule.waitForReaderPage(opened, "Test story long")
        // The loading view over the page is gone.
        rule.waitUntil("the page uncovered", 5_000) { rule.onAllNodes(hasText("Test story long")).fetchSemanticsNodes().isEmpty() }
    }

    /**
     * Android 8's own browser, from 2017, hides page text from accessibility tools while scripts are off. Phones get a
     * newer one from Google Play. On the emulator the tests that read the text are skipped there.
     */
    private val readable = Build.VERSION.SDK_INT >= 29

    /** Lets the page and the app settle. The rule has to wait too, or Compose's clock stands still. */
    private fun settle(millis: Long) {
        val end = System.currentTimeMillis() + millis
        rule.waitUntil(millis + 5_000) { System.currentTimeMillis() > end }
    }

    private fun <T> onPage(read: (WebView) -> T): T {
        var result: T? = null
        opened.onActivity { result = read(it.readerPage()!!) }
        return result!!
    }

    /** The number of the first paragraph whose start is on screen. */
    private fun paragraph(): Int {
        device.waitForIdle()
        return device.findObjects(By.textStartsWith("Paragraph")).filter { it.visibleBounds.height() > 0 }
            .minBy { it.visibleBounds.top }.text.substringAfter(' ').substringBefore('.').toInt()
    }

    private fun scrollTo(share: Float) {
        onPage { it.scrollTo(0, (it.contentHeight * it.resources.displayMetrics.density * share).toInt()) }
        settle(700)
    }

    private fun turn(orientation: Int) {
        opened.onActivity { it.requestedOrientation = orientation }
        settle(1_500)
    }

    @After
    fun close() {
        if (::opened.isInitialized) opened.close()
    }

    @Test
    fun rotationKeepsTheParagraph() {
        assumeTrue(readable)
        answer(long)
        open()
        waitForPage("Paragraph 1.")
        scrollTo(0.5f)
        val before = paragraph()
        assertTrue("in the middle: $before", before in 30..50)
        turn(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)
        val turned = paragraph()
        assertTrue("$before became $turned", abs(turned - before) <= 1)
        turn(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
        val back = paragraph()
        assertTrue("$before became $back", abs(back - before) <= 1)
    }

    @Test
    fun aClosedAppComesBackToWithinAScreen() {
        answer(long)
        open()
        waitForUncoveredPage()
        scrollTo(0.5f)
        val before = onPage { it.scrollY }
        val screen = onPage { it.height }
        assertTrue("in the middle: $before", before > 3 * screen)
        opened.recreate()
        waitForUncoveredPage()
        settle(700)
        val after = onPage { it.scrollY }
        assertTrue("$before became $after", abs(after - before) < screen)
    }

    @Test
    fun aPageThatDiesIsBuiltAgain() {
        answer(long)
        open()
        waitForPage("Paragraph 1.")
        val first = onPage { System.identityHashCode(it) }
        opened.onActivity { it.readerPage()!!.loadUrl("chrome://crash") }
        rule.waitUntil(8_000) {
            var now = 0
            opened.onActivity { a -> now = a.readerPage()?.let(System::identityHashCode) ?: 0 }
            now != 0 && now != first
        }
        waitForUncoveredPage()
        // A story that ends the page twice is not tried for ever. (Android 8's own browser doesn't report the second.)
        if (!readable) return
        opened.onActivity { it.readerPage()!!.loadUrl("chrome://crash") }
        rule.waitForText("This article couldn't be loaded in reader view.")
    }

    @Test
    fun scriptsInAnArticleDoNothing() {
        assumeTrue(readable)
        answer(
            "<p>Before.</p><script>document.body.innerHTML = 'TAKEN OVER'</script>" +
                "<img src=\"https://example.invalid/x.png\" onerror=\"document.body.innerHTML = 'TAKEN OVER'\">" +
                "<meta http-equiv=\"refresh\" content=\"0;url=https://example.com/\">" +
                "<svg onload=\"document.body.innerHTML = 'TAKEN OVER'\"></svg><p>After.</p>",
        )
        open()
        waitForPage("After.")
        settle(1_500)
        assertFalse(device.hasObject(By.textContains("TAKEN OVER")))
        waitForPage("Before.")
        assertFalse(onPage { it.settings.javaScriptEnabled })
        // The page didn't send the reader anywhere either.
        assertEquals(TestApp.context.packageName, device.currentPackageName)
    }

    @Test
    fun aPhotoThatFailsLeavesNoGap() {
        assumeTrue(readable)
        answer("<p>Paragraph 1. Text.</p>")
        open()
        waitForPage("Paragraph 1.")
        val without = device.findObject(By.textStartsWith("Paragraph 1.")).visibleBounds.top
        opened.close()
        story = story("long").copy(imageUrl = "https://example.invalid/photo.jpg")
        open()
        waitForPage("Paragraph 1.")
        settle(1_500)
        val with = device.findObject(By.textStartsWith("Paragraph 1.")).visibleBounds.top
        assertTrue("$with against $without", abs(with - without) <= 8)
    }

    /** Asked for twice at once, by the card and by the reader: the photo library then keeps no file of it. */
    @Test
    fun theAppsPhotoShowsOnThePage() {
        val photo = File(TestApp.context.cacheDir, "red.png")
        InstrumentationRegistry.getInstrumentation().context.assets.open("red.png").use { from -> photo.outputStream().use(from::copyTo) }
        story = story("long").copy(imageUrl = "file://$photo")
        answer("<p>Paragraph 1. Text.</p>")
        open()
        waitForPage("Paragraph 1.")
        settle(1_500)
        val screen = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        val page = IntArray(2)
        onPage { it.getLocationOnScreen(page) }
        val middle = screen.getPixel(screen.width / 2, page[1] + (100 * TestApp.context.resources.displayMetrics.density).toInt())
        assertTrue("red at the top of the page, not #%08x".format(middle), Color.red(middle) > 180 && Color.green(middle) < 80)
    }

    @Test
    fun theSystemsTextSizeCountsOnce() {
        answer(long)
        open()
        waitForPage("Paragraph 1.")
        assertEquals(100, onPage { it.settings.textZoom })
        opened.close()
        device.executeShellCommand("settings put system font_scale 1.3")
        try {
            open()
            waitForPage("Paragraph 1.")
            assertEquals(130, onPage { it.settings.textZoom })
        } finally {
            device.executeShellCommand("settings put system font_scale 1.0")
        }
    }

    @Test
    fun closingAStoryWhosePhotoStillLoadsLeavesNothingWaiting() {
        // An address that accepts and never answers.
        val silent = java.net.ServerSocket(0)
        story = story("long").copy(imageUrl = "https://127.0.0.1:${silent.localPort}/photo.jpg")
        answer(long)
        open()
        rule.waitForReaderPage(opened, "Test story long", whole = false)
        settle(700)
        device.pressBack()
        rule.waitForText("Search articles")
        settle(1_000)
        val waiting = Thread.getAllStackTraces().filterValues { stack -> stack.any { it.methodName == "photoBytes" } }
        silent.close()
        assertEquals(emptySet<Thread>(), waiting.keys)
    }

    @Test
    fun aFailedRequestSaysWhyAndRetryLoadsTheStory() {
        api.reader = { offline() }
        open()
        rule.waitForText("No internet connection")
        answer("<p>Paragraph 1. Text.</p>")
        rule.onNodeWithText("Retry").performClick()
        waitForPage("Paragraph 1.")
    }

    @Test
    fun withTalkBackTheStoryIsTheAppsOwnText() {
        answer(
            "<p>First <a href=\"https://example.com/more\">a link</a>, then more.</p><h2>A heading</h2>" +
                "<ul><li>One thing</li><li>Another</li></ul><figure><img src=\"https://127.0.0.1/x.jpg\"><figcaption>A caption</figcaption></figure>" +
                "<table><tr><th>Year</th><th>Riders</th></tr><tr><td><p>2025</p></td><td><p>4,100</p></td></tr><tr><td></td><td></td></tr></table>" +
                "<ol><li>Get up<ul><li>early</li></ul></li><li>Go</li></ol><pre>line 1\nline 2</pre><p>Last.</p>",
        )
        opened = TestApp.open(api, talkBack = true)
        rule.waitForText("Test story long")
        rule.onNodeWithText("Test story long", useUnmergedTree = true).performClick()
        rule.waitForText("Last.")
        val text = listOf("First a link, then more.", "A heading", "• One thing", "• Another", "A caption", "Year, Riders", "2025, 4,100", "1. Get up", "• early", "2. Go", "line 1", "line 2", "Last.")
        text.forEach { rule.onNodeWithText(it).assertExists() }
        assertEquals(0, rule.onAllNodes(hasText(", ")).fetchSemanticsNodes().size)
        rule.onNodeWithText("Test story long").assert(isHeading())
        rule.onNodeWithText("A heading").assert(isHeading())
        rule.onNodeWithText("Last.").assert(isHeading().not())
        opened.onActivity { assertNull(it.readerPage()) }
    }

    @Test
    fun aBlockedStorySaysSoAndOffersTheOriginal() {
        api.reader = { ReaderContent(status = "failed", url = it, reason = "forbidden") }
        open()
        rule.waitForText("Test Outlet doesn't allow reader view.")
        rule.onNodeWithText("Read on Test Outlet").assertIsDisplayed()
        rule.onNodeWithText("Original").assertIsDisplayed()
        assertEquals(0, rule.onAllNodes(hasText("Retry")).fetchSemanticsNodes().size)
    }
}
