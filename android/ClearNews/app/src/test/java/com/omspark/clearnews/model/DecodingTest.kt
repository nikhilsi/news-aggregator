package com.omspark.clearnews.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The server's answers in their real shape (worker/src/api.ts), with made-up stories. */
class DecodingTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `a list with the newer fields decodes`() {
        val list = json.decodeFromString<ArticleListResponse>(
            """{"articles":[{"title":"Test story","summary":null,"url":"https://example.com/a","image_url":null,
            "source_id":"test","source_name":"Test Outlet","source_type":"rss","category":"tech","sentiment":null,
            "published_at":"2026-12-28T16:53:15Z","topics":["tech"],"coverage":[]}],
            "pagination":{"page":1,"per_page":20,"total":1,"total_pages":1},"complete":true,"brief_at":null}""",
        )
        assertEquals("https://example.com/a", list.articles.single().url)
        assertNull(list.articles.single().summary)
        assertEquals(1, list.pagination.totalPages)
    }

    @Test
    fun `the tabs are a bare array`() {
        val tabs = json.decodeFromString<List<Category>>("""[{"id":"all","name":"Today","source_count":51}]""")
        assertEquals("Today", tabs.single().name)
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
        assertEquals(0, answer.estimatedReadTime)
    }
}
