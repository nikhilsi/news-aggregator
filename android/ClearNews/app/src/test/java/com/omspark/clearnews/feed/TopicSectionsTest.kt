package com.omspark.clearnews.feed

import com.omspark.clearnews.FakeApi
import com.omspark.clearnews.NOON
import com.omspark.clearnews.TABS
import com.omspark.clearnews.model.Article
import com.omspark.clearnews.model.Coverage
import com.omspark.clearnews.model.Pagination
import com.omspark.clearnews.model.StoryPage
import com.omspark.clearnews.offline
import com.omspark.clearnews.story
import com.omspark.clearnews.storyPage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The topic sections' rules (docs/android-spec.md section 9, web/src/components/TopicSections.tsx). */
@OptIn(ExperimentalCoroutinesApi::class)
class TopicSectionsTest {
    private val brief = NOON.minusSeconds(600)
    private val api = FakeApi { storyPage(it.tab, pages = 1, briefAt = brief.takeIf { _ -> it.tab == "all" && it.search.isEmpty() }) }
    private val picked = MutableStateFlow(listOf("ai", "space"))

    private fun test(body: suspend TestScope.(FeedLoader, TopicSections) -> Unit) = runTest {
        val feed = FeedLoader(api, backgroundScope, { NOON })
        body(feed, TopicSections(api, backgroundScope, feed, picked))
    }

    private fun lists(vararg of: Pair<String, List<Article>>) = of.associate { (id, stories) -> id to TopicStories.Loaded(stories) }

    private fun sections(today: List<Article>, lists: Map<String, TopicStories>, topics: List<String> = picked.value) =
        TopicSections.sections(today, topics, TABS, lists)

    private fun List<TopicSection>.names() = associate { it.name to it.stories?.map { s -> s.title.removePrefix("Test story ") } }

    private fun Article.alsoAt(vararg names: String) =
        copy(coverage = names.map { Coverage("Other", "Other headline", "https://example.com/$it") })

    // What each section shows

    @Test
    fun `at most four stories, in the reader's order`() {
        val shown = sections(emptyList(), lists("ai" to List(9) { story("a$it") }, "space" to List(2) { story("s$it") }), listOf("space", "ai"))
        assertEquals(listOf("Space", "AI"), shown.map { it.name })
        assertEquals(listOf("a0", "a1", "a2", "a3"), shown.names()["AI"])
    }

    @Test
    fun `a story Today shows is skipped, also under another outlet`() {
        val today = listOf(story("t1").alsoAt("a2"))
        val ai = listOf(story("t1"), story("a2"), story("a3").alsoAt("t1"), story("a4").alsoAt("x"), story("a5"))
        assertEquals(listOf("a4", "a5"), sections(today, lists("ai" to ai, "space" to emptyList())).names()["AI"])
    }

    @Test
    fun `a story an earlier section shows is skipped in the later one`() {
        val shown = sections(emptyList(), lists("ai" to listOf(story("one").alsoAt("two")), "space" to listOf(story("one"), story("two"), story("three"))))
        assertEquals(listOf("three"), shown.names()["Space"])
    }

    @Test
    fun `a story beyond the fourth doesn't count as shown`() {
        val ai = List(6) { story("a$it") }
        assertEquals(listOf("a5"), sections(emptyList(), lists("ai" to ai, "space" to listOf(story("a5")))).names()["Space"])
    }

    @Test
    fun `loading, failed and empty are told apart`() {
        val shown = sections(emptyList(), mapOf("ai" to TopicStories.Failed), listOf("ai", "space"))
        assertTrue(shown[0].failed)
        assertNull(shown[1].stories)
        assertEquals(false, shown[1].failed)
        assertEquals(emptyList<Article>(), sections(listOf(story("x")), lists("ai" to listOf(story("x"))), listOf("ai")).single().stories)
    }

    @Test
    fun `Today, Latest and topics that no longer exist are never sections`() {
        assertEquals(listOf("tech", "ai"), TopicSections.known(listOf("all", "tech", "gone", "latest", "ai", "ai"), TABS))
        assertEquals(listOf("ai", "space", "tech"), TopicSections.available(TABS).map { it.id })
    }

    // When they load

    @Test
    fun `they load after Today, 15 stories each`() = test { feed, sections ->
        val today = CompletableDeferred<StoryPage>()
        api.answer = { if (it.tab == "all") today.await() else storyPage(it.tab) }
        feed.open("all")
        runCurrent()
        assertEquals(listOf("all"), api.asked.map { it.tab })
        today.complete(storyPage("all", pages = 1, briefAt = brief))
        runCurrent()
        assertEquals(listOf("all", "ai", "space"), api.asked.map { it.tab })
        assertEquals(setOf("ai", "space"), sections.lists.value.keys)
        assertEquals(listOf(false, false), api.asked.drop(1).map { it.refresh })
    }

    @Test
    fun `without an edition there are none`() = test { feed, _ ->
        api.answer = { storyPage(it.tab, pages = 1) }
        feed.open("all")
        runCurrent()
        assertEquals(listOf("all"), api.asked.map { it.tab })
    }

    @Test
    fun `every reload of Today reloads them, and old stories stay meanwhile`() = test { feed, sections ->
        feed.open("all")
        runCurrent()
        val before = sections.lists.value
        val slow = CompletableDeferred<StoryPage>()
        api.answer = { if (it.tab == "all") storyPage("all", pages = 1, briefAt = brief) else slow.await() }
        feed.pull()
        runCurrent()
        assertEquals(before, sections.lists.value)
        assertEquals(listOf("ai", "space"), api.asked.takeLast(2).map { it.tab })
        assertTrue(api.asked.takeLast(2).all { it.refresh })
        slow.complete(StoryPage(listOf(story("fresh")), Pagination(1, 1), complete = true))
        runCurrent()
        assertEquals(TopicStories.Loaded(listOf(story("fresh"))), sections.lists.value["ai"])
    }

    @Test
    fun `one that fails doesn't touch the others, nor stories already there`() = test { feed, sections ->
        api.answer = { if (it.tab == "ai") offline() else storyPage(it.tab, pages = 1, briefAt = brief) }
        feed.open("all")
        runCurrent()
        assertEquals(TopicStories.Failed, sections.lists.value["ai"])
        assertTrue(sections.lists.value["space"] is TopicStories.Loaded)
        api.answer = { if (it.tab == "all") storyPage("all", pages = 1, briefAt = brief) else offline() }
        feed.pull()
        runCurrent()
        assertTrue(sections.lists.value["space"] is TopicStories.Loaded)
    }

    @Test
    fun `a newly picked topic loads alone`() = test { feed, sections ->
        feed.open("all")
        runCurrent()
        val before = api.asked.size
        picked.value = listOf("space", "tech", "ai")
        runCurrent()
        assertEquals(listOf("tech"), api.asked.drop(before).map { it.tab })
        assertEquals(setOf("ai", "space", "tech"), sections.lists.value.keys)
    }

    @Test
    fun `other tabs and searches load none`() = test { feed, _ ->
        feed.open("all")
        runCurrent()
        val before = api.asked.size
        feed.open("tech")
        runCurrent()
        feed.pull()
        runCurrent()
        assertEquals(listOf("tech", "tech"), api.asked.drop(before).map { it.tab })
    }

    @Test
    fun `tabs that come while a search shows bring the sections back on Today`() = test { feed, sections ->
        val tabs = CompletableDeferred<Unit>()
        api.tabs = { tabs.await(); TABS }
        feed.open("all")
        runCurrent()
        feed.open("all", "mars")
        runCurrent()
        tabs.complete(Unit)
        runCurrent()
        assertTrue(sections.lists.value.isEmpty())
        feed.open("all")
        runCurrent()
        assertEquals(setOf("ai", "space"), sections.lists.value.keys)
    }

    @Test
    fun `a topic picked again later is loaded again`() = test { feed, _ ->
        feed.open("all")
        runCurrent()
        picked.value = listOf("ai")
        runCurrent()
        val before = api.asked.size
        picked.value = listOf("ai", "space")
        runCurrent()
        assertEquals(listOf("space"), api.asked.drop(before).map { it.tab })
    }

    @Test
    fun `an unfinished answer doesn't empty a section`() = test { feed, sections ->
        feed.open("all")
        runCurrent()
        api.answer = { if (it.tab == "all") storyPage("all", pages = 1, briefAt = brief) else StoryPage(emptyList(), Pagination(1, 1), complete = false) }
        feed.pull()
        runCurrent()
        assertEquals(20, (sections.lists.value["ai"] as TopicStories.Loaded).stories.size)
    }

    @Test
    fun `tabs that come late bring the sections`() = test { feed, sections ->
        val tabs = CompletableDeferred<Unit>()
        api.tabs = { tabs.await(); TABS }
        feed.open("all")
        runCurrent()
        assertEquals(1, api.asked.size)
        tabs.complete(Unit)
        runCurrent()
        assertEquals(setOf("ai", "space"), sections.lists.value.keys)
    }
}
