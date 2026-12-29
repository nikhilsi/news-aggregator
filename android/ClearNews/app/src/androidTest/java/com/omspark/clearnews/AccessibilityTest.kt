package com.omspark.clearnews

import android.os.Build
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Google's accessibility checks (tap areas, names, doubled targets) on every screen, light and dark. */
class AccessibilityTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    @Before
    fun needsAndroid14() = assumeTrue(Build.VERSION.SDK_INT >= 34)

    private fun check(theme: String) {
        val screens = Screens(rule)
        val problems = screens.all.keys.mapNotNull { name ->
            runCatching {
                screens.show(name, theme) {
                    rule.enableAccessibilityChecks()
                    rule.onRoot().tryPerformAccessibilityChecks()
                }
            }.exceptionOrNull()?.let { "$name: ${it.message?.take(400)}" }
        }
        check(problems.isEmpty()) { problems.joinToString("\n") }
    }

    @Test
    fun light() = check("light")

    @Test
    fun dark() = check("dark")
}
