package com.omspark.clearnews

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.omspark.clearnews.data.HttpStoryApi
import com.omspark.clearnews.model.Article
import com.omspark.clearnews.model.Category
import com.omspark.clearnews.model.Pagination
import com.omspark.clearnews.model.ReaderContent
import com.omspark.clearnews.model.StoryPage
import kotlinx.serialization.Serializable
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.Instant

/**
 * The Google Play screenshots, from stories picked by hand: real ones, without other companies' logos or known faces
 * in their photos. Only when asked: android/scripts/store-shots.sh <stories.json> <folder>
 */
class StoreShots {
    @get:Rule
    val rule = createEmptyComposeRule()

    /** Stories by tab in the server's shape. The reader opens the first story of Space. */
    @Serializable
    private data class Picked(
        val now: String,
        val briefAt: String,
        val lastSeen: String,
        val tabs: Map<String, List<Article>>,
        val reader: ReaderContent,
    )

    private val list = SemanticsMatcher("the list") {
        it.config.contains(SemanticsActions.ScrollToIndex) && it.config.contains(SemanticsProperties.VerticalScrollAxisRange)
    }

    @Test
    fun all() {
        val arguments = InstrumentationRegistry.getArguments()
        assumeTrue(arguments.getString("store") == "true")
        val out = File(TestApp.context.getExternalFilesDir(null), "store").apply { deleteRecursively(); mkdirs() }
        val picked = HttpStoryApi.json.decodeFromString<Picked>(File("/data/local/tmp/store.json").readText())
        val tablet = TestApp.context.resources.configuration.smallestScreenWidthDp >= 600

        fun api() = FakeApi {
            val stories = picked.tabs[it.tab] ?: picked.tabs.getValue("all")
            StoryPage(stories, Pagination(1, 1), complete = true, briefAt = Instant.parse(picked.briefAt).takeIf { _ -> it.tab == "all" })
        }.apply {
            reader = { picked.reader }
            val names = listOf("all" to "Today", "latest" to "Latest", "ai" to "AI", "physical_ai" to "Physical AI", "space" to "Space") +
                listOf("tech" to "Technology", "science" to "Science", "travel" to "Travel")
            tabs = { names.map { (id, name) -> Category(id, name) } }
        }

        fun shot(name: String, theme: String = "light", go: (ActivityScenario<MainActivity>) -> Unit = {}) {
            val alerts = FakeAlerts().apply { store.morning = true; store.breaking = true; store.offerDone = true }
            TestApp.open(
                api(), topics = listOf("science", "space", "travel"), theme = theme,
                lastSeen = Instant.parse(picked.lastSeen), alerts = alerts, at = Instant.parse(picked.now),
            ).use { opened ->
                rule.waitForText(picked.tabs.getValue("all").first().title)
                go(opened)
                // The photos come over the network.
                val until = System.currentTimeMillis() + 3_500
                rule.waitUntil(8_000) { System.currentTimeMillis() > until }
                TestApp.device.takeScreenshot(File(out, "$name.png"))
            }
        }

        val space = picked.tabs.getValue("space").first()
        shot("01-today")
        shot("02-covered-by") { rule.onNodeWithText("Covered by", substring = true).performClick() }
        shot("03-reader") { opened ->
            rule.onNodeWithText("Space").performClick()
            rule.waitForText(space.title)
            rule.onNodeWithText(space.title, useUnmergedTree = true).performClick()
            rule.waitForReaderPage(opened, picked.reader.title ?: space.title, whole = false)
        }
        shot("04-topics") { rule.onNode(list).performScrollToNode(hasText("Edit topics")) }
        shot("05-notifications") { rule.onNode(hasText("Settings").and(isSelectable())).performClick() }
        shot("06-dark", theme = "dark")
        if (tablet) shot("07-cards") { rule.onNodeWithText("Space").performClick() }
    }
}
