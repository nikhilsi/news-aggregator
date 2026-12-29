package com.omspark.clearnews

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

/** The app opens, and Settings and About can be reached. */
class LaunchTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun opensAndReachesAbout() {
        rule.onNodeWithText("Search articles").assertIsDisplayed()
        rule.onNodeWithText("Settings").performClick()
        rule.onNodeWithText("Font Size").assertIsDisplayed()
        rule.onNodeWithText("About ClearNews").performClick()
        rule.onNodeWithText("Version").assertIsDisplayed()
    }
}
