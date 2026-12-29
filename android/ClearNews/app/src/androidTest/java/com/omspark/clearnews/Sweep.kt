package com.omspark.clearnews

import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/**
 * A picture of every screen, light and dark, at normal and the largest text, to look through. Only when asked:
 * android/scripts/sweep.sh <folder>
 */
class Sweep {
    @get:Rule
    val rule = createEmptyComposeRule()

    @Test
    fun everyScreen() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("sweep") == "true")
        val out = File(TestApp.context.getExternalFilesDir(null), "sweep").apply { deleteRecursively(); mkdirs() }
        val screens = Screens(rule)
        try {
            for (scale in listOf("1.0", "2.0")) {
                TestApp.device.executeShellCommand("settings put system font_scale $scale")
                for (theme in listOf("light", "dark")) for (name in screens.all.keys) {
                    screens.show(name, theme) {
                        val until = System.currentTimeMillis() + 800
                        rule.waitUntil(5_000) { System.currentTimeMillis() > until }
                        TestApp.device.takeScreenshot(File(out, "$scale-$theme-$name.png"))
                    }
                }
            }
        } finally {
            TestApp.device.executeShellCommand("settings put system font_scale 1.0")
        }
    }
}
