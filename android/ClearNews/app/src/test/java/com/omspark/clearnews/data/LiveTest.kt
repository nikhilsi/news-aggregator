package com.omspark.clearnews.data

import com.omspark.clearnews.feed.TopicSections
import com.omspark.clearnews.feed.TopicStories
import com.omspark.clearnews.model.TODAY
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Reads every page of every tab from production with the app's own code. Off unless asked for:
 * ./gradlew testDebugUnitTest --tests '*LiveTest' -Plive=true
 */
class LiveTest {
    @Test
    fun `every tab decodes`() = runBlocking {
        assumeTrue(System.getProperty("live") == "true")
        val api = HttpStoryApi()
        val tabs = api.tabs()
        assertEquals(TODAY, tabs.first().id)
        var stories = 0
        for (group in tabs.chunked(4)) {
            group.map { tab ->
                async {
                    var page = 1
                    do {
                        val answer = api.stories(tab.id, "", page, perPage = 50)
                        for (a in answer.articles) {
                            assertTrue("${tab.id}: ${a.url}", a.title.isNotBlank() && a.url.startsWith("http"))
                            assertTrue("no date: ${a.url}", a.publishedAt != null)
                            assertTrue("no topics or coverage: ${a.url}", a.topics != null && a.coverage != null)
                        }
                        stories += answer.articles.size
                        page++
                    } while (answer.hasNext)
                }
            }.awaitAll()
        }
        println("live: ${tabs.size} tabs, $stories stories")
        assertTrue(stories > 400)
        val today = api.stories(TODAY, "", 1)
        assertTrue("Today has an edition", today.briefAt != null)
        // The sections as the app would show them, to compare with the website's own code (android/scripts/compare-topics.mjs).
        val topics = TopicSections.DEFAULTS
        val lists = topics.associateWith { TopicStories.Loaded(api.stories(it, "", 1, perPage = TopicSections.ASKED).articles) }
        val sections = TopicSections.sections(today.articles, topics, tabs, lists)
        println("sections: " + sections.joinToString("|") { s -> s.id + "=" + s.stories!!.joinToString(",") { it.url } })
        val answer = api.reader(today.articles.first().url)
        assertTrue(answer.isOk || answer.isFailed)
    }
}
