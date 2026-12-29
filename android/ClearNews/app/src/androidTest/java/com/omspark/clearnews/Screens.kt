package com.omspark.clearnews

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.omspark.clearnews.alerts.AlertKind
import com.omspark.clearnews.model.Coverage
import com.omspark.clearnews.model.Pagination
import com.omspark.clearnews.model.ReaderContent
import com.omspark.clearnews.model.StoryPage
import java.io.File
import java.time.Duration

/** Every screen of the app with made-up stories, for the accessibility checks and the picture sweep. */
class Screens(private val rule: ComposeTestRule) {
    private val photo by lazy {
        val file = File(TestApp.context.cacheDir, "photo.png")
        InstrumentationRegistry.getInstrumentation().context.assets.open("photo.png").use { from -> file.outputStream().use(from::copyTo) }
        "file://$file"
    }

    private val stories by lazy {
        listOf(
            story("one").copy(
                title = "City council votes to extend the waterfront tram line by two stops",
                imageUrl = photo, topics = listOf("us_politics"), sourceName = "NPR News",
                coverage = listOf(
                    Coverage("Harbor Daily", "Tram line to grow by two stops after long debate", "https://example.com/c1"),
                    Coverage("The Evening Test Gazette", "What the longer tram line means for riders", "https://example.com/c2"),
                ),
            ),
            story("two", at = NOON - Duration.ofHours(30)).copy(title = "Researchers describe a new way to measure deep ocean currents", imageUrl = photo),
            story("three").copy(title = "A short headline"),
            story("four", at = null).copy(title = "The library reopens on Monday with longer hours, a reading garden and a repair workshop", imageUrl = photo),
        )
    }

    private fun api() = FakeApi {
        when {
            it.search == "nothing" -> StoryPage(emptyList(), Pagination(1, 1), complete = true)
            it.tab == "all" && it.search.isEmpty() ->
                StoryPage(stories, Pagination(1, 1), complete = true, briefAt = NOON - Duration.ofMinutes(10))
            it.tab == "tech" -> offline()
            else -> StoryPage(stories.map { s -> s.copy(url = "${s.url}-${it.tab}", coverage = null) }, Pagination(1, 1), complete = true)
        }
    }.apply {
        reader = {
            ReaderContent(
                status = "ok", url = it, title = stories.first().title, author = "Alex Example", sourceName = "NPR News", wordCount = 640,
                contentHtml = "<p>The council approved the plan on Monday after a <a href=\"https://example.com\">long public meeting</a>.</p>" +
                    "<h2>What changes</h2><ul><li>Two new stops by the harbor</li><li>Trams every eight minutes</li></ul>" +
                    "<blockquote>We have waited for this for years, a rider said.</blockquote>" +
                    "<table><caption>Riders a day</caption><tr><th>Year</th><th>Weekday</th><th>Weekend</th></tr><tr><td>2025</td><td>4,100</td><td>2,300</td></tr></table>" +
                    "<p>Work starts in the spring.</p>",
            )
        }
    }

    private val list = SemanticsMatcher("the list") {
        it.config.contains(SemanticsActions.ScrollToIndex) && it.config.contains(SemanticsProperties.VerticalScrollAxisRange)
    }

    private fun tapStory() {
        rule.onNodeWithText(stories.first().title, useUnmergedTree = true).performClick()
    }

    private fun settings() = rule.onNode(hasText("Settings").and(isSelectable())).performClick()

    /** What to do after opening the app to reach each screen. */
    val all: Map<String, (ActivityScenario<MainActivity>, FakeApi) -> Unit> = linkedMapOf(
        "today" to { _, _ -> },
        "offer" to { _, _ -> rule.onNode(list).performScrollToNode(hasText("Get this every morning", substring = true)) },
        "coverage" to { _, _ -> rule.onNodeWithText("Covered by 3 outlets", substring = true).performClick() },
        "topics" to { _, _ -> rule.onNode(list).performScrollToNode(hasText("Could not load Technology.")) },
        "edit-topics" to { _, _ ->
            rule.onNode(list).performScrollToNode(hasText("Edit topics"))
            rule.onNodeWithText("Edit topics").performClick()
            rule.waitForText("Reset to the defaults")
        },
        "cards" to { _, _ ->
            rule.onNodeWithText("Latest").performClick()
            rule.waitUntil(5_000) { rule.onAllNodes(hasText("What happened in one.")).fetchSemanticsNodes().isNotEmpty() }
        },
        "settings" to { _, _ -> settings() },
        // Longer than a phone's screen: seen from its end, so that no row is cut in half there.
        "settings-blocked" to { _, _ ->
            settings()
            rule.onNodeWithText("About ClearNews").performScrollTo()
        },
        "about" to { _, _ ->
            settings()
            rule.onNodeWithText("About ClearNews").performScrollTo().performClick()
            rule.waitForText("Privacy Policy")
        },
        "reader" to { opened, _ ->
            tapStory()
            rule.waitForReaderPage(opened, stories.first().title)
        },
        "reader-loading" to { _, api ->
            api.reader = { kotlinx.coroutines.awaitCancellation() }
            tapStory()
        },
        "reader-blocked" to { _, api ->
            api.reader = { ReaderContent(status = "failed", url = it, reason = "forbidden") }
            tapStory()
            rule.waitForText("NPR News doesn't allow reader view.")
        },
        "offline" to { _, api ->
            api.answer = { offline() }
            rule.onNodeWithText("Latest").performClick()
            rule.waitForText("Retry")
        },
    )

    /** The settings show the time and, once, both lines about Android's settings. The offer shows while the switch is off. */
    private fun alerts(name: String) = FakeAlerts().apply {
        if (name.startsWith("settings")) store.apply { morning = true; breaking = true; tried = true }
        if (name == "settings-blocked") phone.off += AlertKind.BREAKING
    }

    fun <T> show(name: String, theme: String, look: () -> T): T {
        val api = api()
        // As if the reader was last here a day ago, so some stories are new.
        return TestApp.open(api, topics = listOf("ai", "tech"), theme = theme, lastSeen = NOON - Duration.ofHours(24), alerts = alerts(name)).use { opened ->
            rule.waitForText(stories.first().title)
            all.getValue(name)(opened, api)
            rule.waitForIdle()
            look()
        }
    }
}
