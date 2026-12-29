package com.omspark.clearnews

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.omspark.clearnews.data.StoryApi

/** Opens the app with made-up stories at a fixed time, from a known state. Run on ClearNews's emulators only. */
object TestApp {
    val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    val device: UiDevice get() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    val app: ClearNewsApplication get() = context.applicationContext as ClearNewsApplication

    fun open(api: StoryApi = FakeApi()): ActivityScenario<MainActivity> {
        app.api = api
        app.now = { NOON }
        app.settings.setAppearance("light")
        app.settings.setReaderFontScale(1f)
        return ActivityScenario.launch(Intent(context, MainActivity::class.java))
    }
}

@OptIn(ExperimentalTestApi::class)
fun ComposeTestRule.waitForText(text: String) = waitUntilAtLeastOneExists(hasText(text), 5_000)
