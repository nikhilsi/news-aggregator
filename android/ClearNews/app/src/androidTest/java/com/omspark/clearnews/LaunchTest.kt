package com.omspark.clearnews

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test

/** The app opens, and Settings and About can be reached. */
class LaunchTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    @Test
    fun opensAndReachesAbout() {
        TestApp.open()
        rule.waitForText("Test story all-1-1")
        rule.onNodeWithText("Settings").performClick()
        rule.onNodeWithText("Font Size").assertIsDisplayed()
        rule.onNodeWithText("About ClearNews").performScrollTo().performClick()
        rule.onNodeWithText("Version").assertIsDisplayed()
    }
}
