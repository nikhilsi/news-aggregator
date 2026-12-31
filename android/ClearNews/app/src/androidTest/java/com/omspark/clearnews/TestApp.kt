package com.omspark.clearnews

import android.app.Activity
import android.app.UiAutomation
import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import com.omspark.clearnews.data.StoryApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.time.Instant

/** Opens the app with made-up stories at a fixed time, from a known state. Run on ClearNews's emulators only. */
object TestApp {
    val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    val device: UiDevice by lazy {
        // Without this the test tool turns other accessibility tools off and on, and then the browser hides the text
        // of a page more often.
        Configurator.getInstance().uiAutomationFlags = UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    }
    val app: ClearNewsApplication get() = context.applicationContext as ClearNewsApplication

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** What the app counted since it was opened. */
    var counts = FakeCounts()

    /** The app's time. A test can move it while the app is open. */
    var time: Instant = NOON

    fun open(
        api: StoryApi = FakeApi(),
        topics: List<String> = emptyList(),
        theme: String = "light",
        lastSeen: Instant? = null,
        alerts: FakeAlerts = FakeAlerts(available = false),
        intent: Intent = Intent(context, MainActivity::class.java),
        talkBack: Boolean = false,
        at: Instant = NOON,
    ): ActivityScenario<MainActivity> {
        app.api = api
        time = at
        app.now = { time }
        app.talkBack = { talkBack }
        app.settings.setAppearance(theme)
        app.settings.setReaderFontScale(1f)
        app.settings.setTopics(topics)
        app.visits.lastSeen = lastSeen
        app.visits.base = null
        // Never the real Firebase, whatever this build holds.
        app.alerts = alerts.make(scope) { time }
        counts = FakeCounts()
        app.counts = counts.make { time }
        return ActivityScenario.launch(intent)
    }
}

/** The reader's page, if one is on screen. */
fun Activity.readerPage(): WebView? = window.decorView.findPage()

private fun View.findPage(): WebView? = when (this) {
    is WebView -> this
    is ViewGroup -> (0 until childCount).firstNotNullOfOrNull { getChildAt(it).findPage() }
    else -> null
}

/** Waits until the reader's page for this headline has loaded. Its title works on every Android version. */
fun ComposeTestRule.waitForReaderPage(opened: ActivityScenario<MainActivity>, headline: String, whole: Boolean = true) =
    waitUntil("the page of $headline", 10_000) {
        var loaded = false
        opened.onActivity { a -> loaded = a.readerPage()?.let { it.title == headline && (it.progress == 100 || !whole) && it.contentHeight > 0 } ?: false }
        loaded
    }

@OptIn(ExperimentalTestApi::class)
fun ComposeTestRule.waitForText(text: String) = waitUntilAtLeastOneExists(hasText(text), 5_000)
