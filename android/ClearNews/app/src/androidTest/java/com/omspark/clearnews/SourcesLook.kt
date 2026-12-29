package com.omspark.clearnews

import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import com.omspark.clearnews.data.HttpStoryApi
import com.omspark.clearnews.model.Article
import com.omspark.clearnews.model.Pagination
import com.omspark.clearnews.model.ReaderContent
import com.omspark.clearnews.model.StoryPage
import com.omspark.clearnews.ui.reader.ReaderFailure
import kotlinx.serialization.Serializable
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/**
 * Opens one recorded live story per source and keeps a picture of each, to look at. Off unless a file of stories is
 * on the emulator: /data/local/tmp/sources.json, a list of {"article": …, "reader": …} in the server's shape.
 */
class SourcesLook {
    @get:Rule
    val rule = createEmptyComposeRule()

    @Serializable
    private data class Recorded(val article: Article, val reader: ReaderContent)

    @Test
    fun everySourceShowsItsStoryOrItsReason() {
        val file = File("/data/local/tmp/sources.json")
        assumeTrue(file.canRead())
        val all = HttpStoryApi.json.decodeFromString<List<Recorded>>(file.readText())
        val pictures = File(TestApp.context.getExternalFilesDir(null), "sources").apply { mkdirs() }
        val wrong = mutableListOf<String>()
        val part = InstrumentationRegistry.getArguments().getString("part", "0/1").split('/').map(String::toInt)
        for ((index, item) in all.withIndex().filter { it.index % part[1] == part[0] }) {
            val api = FakeApi { StoryPage(listOf(item.article), Pagination(1, 1), complete = true) }
            api.reader = { item.reader }
            TestApp.open(api).use {
                rule.waitForText(item.article.title)
                rule.onNodeWithText(item.article.title, useUnmergedTree = true).performClick()
                val outlet = item.reader.sourceName ?: item.article.sourceName
                val expected = if (item.reader.isOk) "min read" else ReaderFailure.message(item.reader.reason, outlet)
                runCatching { rule.waitUntil(10_000) { TestApp.device.hasObject(By.textContains(expected)) } }
                    .onFailure { wrong += "${item.article.sourceName}: no \"$expected\"" }
                val until = System.currentTimeMillis() + 900
                rule.waitUntil(5_000) { System.currentTimeMillis() > until }
                TestApp.device.takeScreenshot(File(pictures, "%02d-%s.png".format(index, item.article.sourceName.filter(Char::isLetterOrDigit))))
            }
        }
        check(wrong.isEmpty()) { wrong.joinToString("\n") }
    }
}
