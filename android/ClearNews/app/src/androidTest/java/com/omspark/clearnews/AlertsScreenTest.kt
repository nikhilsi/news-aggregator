package com.omspark.clearnews

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.omspark.clearnews.alerts.AlertKind
import com.omspark.clearnews.alerts.PhoneSettings
import com.omspark.clearnews.alerts.showAlert
import com.omspark.clearnews.model.Pagination
import com.omspark.clearnews.model.ReaderContent
import com.omspark.clearnews.model.StoryPage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runners.MethodSorters
import java.util.regex.Pattern

/** Alerts on screen, with a stand-in for Firebase: the switches, the offer, and what a tapped alert opens. */
@FixMethodOrder(MethodSorters.NAME_ASCENDING) // The refusal first: once allowed, Android asks no more.
class AlertsScreenTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private var opened: ActivityScenario<MainActivity>? = null
    private val fake = FakeAlerts()
    private val today = story("today")
    private val read = mutableListOf<String>()
    private val api = FakeApi {
        StoryPage(listOf(today), Pagination(1, 1), complete = true, briefAt = NOON.takeIf { _ -> it.tab == "all" })
    }.apply { reader = { read += it; ReaderContent(status = "ok", url = it, title = "What the server says", sourceName = "Its Outlet", contentHtml = "<p>Text.</p>") } }

    private val list = SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)
        .and(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
    private fun switch(name: String) = rule.onNode(hasText(name).and(isToggleable()))
    private fun tap(vararg extras: Pair<String, String>) = Intent(TestApp.context, MainActivity::class.java)
        .apply { extras.forEach { (name, value) -> putExtra(name, value) } }

    private fun open(intent: Intent? = null) {
        opened = if (intent == null) TestApp.open(api, alerts = fake) else TestApp.open(api, alerts = fake, intent = intent)
    }

    private fun openSettings() {
        open()
        rule.waitForText(today.title)
        rule.onNode(hasText("Settings").and(isSelectable())).performClick()
    }

    /** Before Android 13 there is no question. */
    private fun allowIfAsked() {
        if (Build.VERSION.SDK_INT < 33) return
        TestApp.device.wait(Until.findObject(By.res(Pattern.compile(".*permission_allow_button"))), 1_500)?.click()
        TestApp.device.wait(Until.hasObject(By.pkg(TestApp.context.packageName).depth(0)), 3_000)
    }

    @After
    fun close() {
        opened?.close()
    }

    @Test
    fun aRefusalPutsTheSwitchBack() {
        assumeTrue(Build.VERSION.SDK_INT >= 33 && !PhoneSettings(TestApp.context).allowed)
        openSettings()
        switch("Breaking news").performClick()
        TestApp.device.wait(Until.findObject(By.res(Pattern.compile(".*permission_deny_button"))), 5_000).click()
        fake.phone.allowed = false
        rule.waitUntil(5_000) { fake.store.tried }
        switch("Breaking news").assertIsOff()
        assertEquals(emptyList<String>(), fake.log)
    }

    @Test
    fun theSwitchesAndTheTime() {
        openSettings()
        switch("Morning edition").assertIsOff()
        rule.onNodeWithText("Time").assertDoesNotExist()
        switch("Morning edition").performClick()
        allowIfAsked()
        rule.waitForText("Time")
        switch("Morning edition").assertIsOn()
        switch("Breaking news").performClick()
        rule.waitUntil(5_000) { fake.signUps.lastOrNull()?.breaking == true }
        assertEquals(420, fake.signUps.last().morning)
        switch("Morning edition").performClick()
        switch("Breaking news").performClick()
        rule.waitUntil(5_000) { fake.log.last() == "unregister" }
        rule.onNodeWithText("Time").assertDoesNotExist()
    }

    @Test
    fun theOfferTurnsTheMorningEditionOnAndGoesAway() {
        open()
        rule.waitForText(today.title)
        val offer = hasText("Get this every morning at", substring = true)
        rule.onNode(list).performScrollToNode(offer)
        rule.onNodeWithText("Turn on").performClick()
        allowIfAsked()
        rule.waitUntil(5_000) { fake.signUps.lastOrNull()?.morning == 420 }
        rule.onNode(offer).assertDoesNotExist()
    }

    @Test
    fun theOfferCanBeClosed() {
        open()
        rule.waitForText(today.title)
        rule.onNode(list)
            .performScrollToNode(hasContentDescription("Not now"))
        rule.onNodeWithContentDescription("Not now").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Not now").assertDoesNotExist()
        assertEquals(emptyList<String>(), fake.log)
    }

    @Test
    fun aTapOnAClosedAppOpensTheStoryOnce() {
        open(tap("kind" to "breaking", "url" to "https://example.com/alert", "title" to "Made up"))
        // The headline is the server's, never the one in the tap.
        rule.waitForReaderPage(opened!!, "What the server says")
        opened!!.recreate()
        rule.waitForReaderPage(opened!!, "What the server says")
        rule.onNodeWithContentDescription("Close reader").performClick()
        rule.waitForText(today.title)
        opened!!.recreate()
        rule.waitForText(today.title)
        opened!!.onActivity { assertNull(it.readerPage()) }
    }

    @Test
    fun aTapReplacesWhatIsOpen() {
        open()
        rule.waitForText(today.title)
        rule.onNodeWithText("Latest").performClick()
        rule.onNode(hasText("Settings").and(isSelectable())).performClick()
        rule.onNodeWithText("About ClearNews").performScrollTo().performClick()
        opened!!.onActivity { it.startActivity(tap("kind" to "morning", "url" to "https://example.com/alert").setClass(it, MainActivity::class.java)) }
        rule.waitForReaderPage(opened!!, "What the server says")
        rule.onNodeWithContentDescription("Close reader").performClick()
        // Today, not the tab that was open before.
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Today").and(isSelected())).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun aTapWithoutAWebAddressOpensToday() {
        open(tap("kind" to "breaking", "url" to "javascript:alert(1)"))
        rule.waitForText(today.title)
        rule.onNode(hasText("Settings").and(isSelectable())).performClick()
        rule.onNodeWithText("About ClearNews").performScrollTo().performClick()
        opened!!.onActivity { it.startActivity(tap("kind" to "breaking").setClass(it, MainActivity::class.java)) }
        rule.waitForText(today.title)
    }

    @Test
    fun anAppOpenedFromTheRecentAppsDoesNotRepeatATap() {
        open(tap("kind" to "breaking", "url" to "https://example.com/alert").addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))
        rule.waitForText(today.title)
        rule.waitForIdle()
        opened!!.onActivity { assertNull(it.readerPage()) }
    }

    @Test
    fun theAlertOfAnOpenAppReplacesTheLastAndOpensItsStory() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(TestApp.context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        val manager = TestApp.context.getSystemService(NotificationManager::class.java)
        PhoneSettings(TestApp.context).makeChannels()
        open()
        rule.waitForText(today.title)
        showAlert(TestApp.context, AlertKind.BREAKING, "First", "Text", "https://example.com/first")
        showAlert(TestApp.context, AlertKind.BREAKING, "Second", "Text", "https://example.com/second")
        rule.waitUntil(5_000) { manager.activeNotifications.any { it.notification.extras.getString("android.title") == "Second" } }
        val shown = manager.activeNotifications.single { it.notification.channelId == "breaking" }
        // What Android uses when it shows Google's alert itself, so that one never shows twice.
        assertEquals("breaking" to 0, shown.tag to shown.id)
        opened!!.onActivity { shown.notification.contentIntent.send() }
        rule.waitForReaderPage(opened!!, "What the server says")
        assertEquals(listOf("https://example.com/second"), read)
        manager.cancelAll()
    }

    @Test
    fun theChannelsAreMadeWithTheirNames() {
        PhoneSettings(TestApp.context).makeChannels()
        val manager = TestApp.context.getSystemService(NotificationManager::class.java)
        assertEquals(
            listOf("Breaking news", "Morning edition"),
            AlertKind.entries.map { manager.getNotificationChannel(it.id).name.toString() }.sorted(),
        )
    }
}
