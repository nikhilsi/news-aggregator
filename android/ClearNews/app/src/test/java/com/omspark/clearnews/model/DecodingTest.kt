package com.omspark.clearnews.model

import com.omspark.clearnews.data.HttpStoryApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** The server's answers in their real shape (worker/src/api.ts), with made-up stories. */
class DecodingTest {
    /** The app's own decoder. */
    private val json = HttpStoryApi.json

    private fun list(extra: String, brief: String = "null") = json.decodeFromString<StoryPage>(
        """{"articles":[{"title":"Test story","summary":null,"url":"https://example.com/a","image_url":null,
        "source_id":"test","source_name":"Test Outlet","source_type":"rss","category":"tech","sentiment":null,$extra}],
        "pagination":{"page":1,"per_page":20,"total":21,"total_pages":2},"complete":true,"brief_at":$brief}""",
    )

    @Test
    fun `a full list decodes`() {
        val page = list(
            """"published_at":"2026-12-28T16:53:15Z","topics":["us_politics","world"],
            "coverage":[{"source_name":"Other Outlet","title":"The same story","url":"https://example.com/b"}]""",
            brief = "\"2026-12-29T02:02:57.907Z\"",
        )
        val story = page.articles.single()
        assertEquals(Instant.parse("2026-12-28T16:53:15Z"), story.publishedAt)
        assertTrue(story.isUsPolitics)
        assertEquals("Other Outlet", story.coverage!!.single().sourceName)
        assertEquals(Instant.parse("2026-12-29T02:02:57.907Z"), page.briefAt)
        assertTrue(page.hasNext)
    }

    @Test
    fun `newer fields in a shape the app doesn't know become nothing, and the story stays`() {
        val page = list(
            """"published_at":"yesterday","topics":"world","coverage":[{"outlet":"x"}],"later":{"a":1}""",
            brief = "12",
        )
        val story = page.articles.single()
        assertEquals("Test story", story.title)
        assertNull(story.publishedAt)
        assertNull(story.topics)
        assertNull(story.coverage)
        assertNull(page.briefAt)
        assertFalse(story.isUsPolitics)
    }

    @Test
    fun `newer fields that are missing or null are fine`() {
        assertNull(list(""""published_at":null""").articles.single().topics)
        assertNull(list(""""published_at":null,"topics":null,"coverage":null""").articles.single().coverage)
    }

    @Test
    fun `politics counts only as the main topic`() {
        assertFalse(list(""""topics":["world","us_politics"]""").articles.single().isUsPolitics)
    }

    @Test
    fun `the tabs are a bare array`() {
        val tabs = json.decodeFromString<List<Category>>("""[{"id":"all","name":"Today","source_count":51}]""")
        assertEquals(Category(TODAY, "Today"), tabs.single())
    }

    @Test
    fun `a failed reader answer keeps its reason`() {
        val answer = json.decodeFromString<ReaderContent>(
            """{"status":"failed","url":"https://example.com/a","title":null,"author":null,"content_html":null,
            "word_count":null,"image_url":null,"source_name":null,"published_at":null,
            "extracted_at":"2026-12-29T02:03:01.925Z","reason":"forbidden"}""",
        )
        assertTrue(answer.isFailed)
        assertEquals("forbidden", answer.reason)
        assertEquals(0, answer.readMinutes)
    }

    @Test
    fun `minutes to read round down, and never to zero`() {
        fun minutes(words: Int) = ReaderContent(status = "ok", url = "", wordCount = words).readMinutes
        assertEquals(listOf(1, 1, 6), listOf(60, 399, 1256).map(::minutes))
    }
}
