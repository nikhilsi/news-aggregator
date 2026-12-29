package com.omspark.clearnews

import com.omspark.clearnews.data.StoryApi
import com.omspark.clearnews.data.StoryApiException
import com.omspark.clearnews.model.Article
import com.omspark.clearnews.model.Category
import com.omspark.clearnews.model.Pagination
import com.omspark.clearnews.model.ReaderContent
import com.omspark.clearnews.model.StoryPage
import java.time.Instant

/** One request the app made for stories. */
data class Asked(val tab: String, val search: String, val page: Int, val refresh: Boolean)

/** A server for tests. [answer] decides what each request for stories gets; it may wait or throw. */
class FakeApi(var answer: suspend (Asked) -> StoryPage = { storyPage(it.tab, it.page) }) : StoryApi {
    val asked = mutableListOf<Asked>()
    var tabsAsked = 0
    var tabs: suspend () -> List<Category> = { TABS }
    var reader: suspend (String) -> ReaderContent = { ReaderContent(status = "failed", url = it, reason = "error") }

    override suspend fun stories(tab: String, search: String, page: Int, refresh: Boolean, perPage: Int): StoryPage {
        val request = Asked(tab, search, page, refresh)
        asked += request
        return answer(request)
    }

    override suspend fun tabs(): List<Category> {
        tabsAsked++
        return tabs.invoke()
    }

    override suspend fun reader(url: String): ReaderContent = reader.invoke(url)
}

val TABS = listOf("all" to "Today", "latest" to "Latest", "ai" to "AI", "space" to "Space", "tech" to "Technology")
    .map { (id, name) -> Category(id, name) }

val NOON: Instant = Instant.parse("2026-12-28T20:00:00Z")

fun story(name: String, outlet: String = "Test Outlet", at: Instant? = NOON.minusSeconds(3600)) =
    Article(title = "Test story $name", summary = "What happened in $name.", url = "https://example.com/$name", sourceName = outlet, publishedAt = at)

/** Page [page] of [pages], 20 stories each, named after the tab. */
fun storyPage(tab: String, page: Int = 1, pages: Int = 3, briefAt: Instant? = null, size: Int = 20) = StoryPage(
    articles = List(size) { story("$tab-$page-${it + 1}") },
    pagination = Pagination(page, pages),
    complete = true,
    briefAt = briefAt,
)

fun offline(): Nothing = throw StoryApiException("No internet connection")
