package com.omspark.clearnews.feed

import com.omspark.clearnews.Asked
import com.omspark.clearnews.FakeApi
import com.omspark.clearnews.NOON
import com.omspark.clearnews.TABS
import com.omspark.clearnews.data.StoryApiException
import com.omspark.clearnews.model.Category
import com.omspark.clearnews.model.Pagination
import com.omspark.clearnews.model.StoryPage
import com.omspark.clearnews.offline
import com.omspark.clearnews.story
import com.omspark.clearnews.storyPage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules of docs/android-spec.md section 6, by number. */
@OptIn(ExperimentalCoroutinesApi::class)
class FeedLoaderTest {
    private var now = NOON
    private val api = FakeApi()
    private val brief = NOON.minusSeconds(600)

    private fun test(body: suspend TestScope.(FeedLoader) -> Unit) =
        runTest { body(FeedLoader(api, backgroundScope, { now })) }

    private val FeedLoader.now get() = state.value

    // Rule 1

    @Test
    fun `changing tab while more stories load doesn't stop the new tab at one page`() = test { feed ->
        feed.open("latest")
        runCurrent()
        val slow = CompletableDeferred<StoryPage>()
        api.answer = { if (it.tab == "latest") slow.await() else storyPage(it.tab, it.page) }
        feed.loadNextPage()
        runCurrent()
        assertEquals(More.LOADING, feed.now.more)
        feed.open("ai")
        runCurrent()
        slow.complete(storyPage("latest", 2))
        runCurrent()
        feed.loadNextPage()
        runCurrent()
        assertEquals(40, feed.now.stories.size)
        assertTrue(feed.now.stories.all { it.url.contains("/ai-") })
    }

    @Test
    fun `a refresh while more stories load doesn't block later pages`() = test { feed ->
        feed.open("latest")
        runCurrent()
        val slow = CompletableDeferred<StoryPage>()
        api.answer = { if (it.page == 2 && !slow.isCompleted) slow.await() else storyPage(it.tab, it.page) }
        feed.loadNextPage()
        runCurrent()
        feed.pull()
        slow.complete(storyPage("latest", 2))
        runCurrent()
        assertEquals(20, feed.now.stories.size)
        feed.loadNextPage()
        runCurrent()
        assertEquals(40, feed.now.stories.size)
    }

    @Test
    fun `a pull that fails while more stories load leaves the list able to grow`() = test { feed ->
        feed.open("latest")
        runCurrent()
        val slow = CompletableDeferred<StoryPage>()
        api.answer = { if (it.refresh) offline() else slow.await() }
        feed.loadNextPage()
        runCurrent()
        feed.pull()
        runCurrent()
        api.answer = { storyPage(it.tab, it.page) }
        feed.loadNextPage()
        runCurrent()
        assertEquals(40, feed.now.stories.size)
    }

    @Test
    fun `a late answer for the tab left behind is dropped`() = test { feed ->
        val slow = CompletableDeferred<StoryPage>()
        api.answer = { if (it.tab == "latest") slow.await() else storyPage(it.tab) }
        feed.open("latest")
        runCurrent()
        feed.open("space")
        slow.complete(storyPage("latest"))
        runCurrent()
        assertEquals("space", feed.now.tab)
        assertEquals("https://example.com/space-1-1", feed.now.stories.first().url)
        assertNull(feed.now.error)
    }

    /** The answer failed a moment before the tap: it is on its way to the main thread when the load is canceled. */
    @Test
    fun `a failure in flight doesn't land on the next tab`() = test { feed ->
        val slow = CompletableDeferred<StoryPage>()
        val never = CompletableDeferred<StoryPage>()
        api.answer = { if (it.tab == "latest") slow.await() else never.await() }
        feed.open("latest")
        runCurrent()
        slow.completeExceptionally(StoryApiException("Request timed out"))
        feed.open("ai")
        runCurrent()
        assertNull(feed.now.error)
        assertTrue(feed.now.loading)
    }

    @Test
    fun `a failure in flight doesn't replace Today`() = test { feed ->
        val slow = CompletableDeferred<StoryPage>()
        api.answer = { if (it.tab == "latest") slow.await() else storyPage(it.tab, pages = 1, briefAt = brief) }
        feed.open("all")
        runCurrent()
        feed.open("latest")
        runCurrent()
        slow.completeExceptionally(StoryApiException("Request timed out"))
        feed.open("all")
        runCurrent()
        assertNull(feed.now.error)
        assertEquals(20, feed.now.stories.size)
    }

    @Test
    fun `a next page that fails in flight doesn't mark the next tab`() = test { feed ->
        feed.open("latest")
        runCurrent()
        val slow = CompletableDeferred<StoryPage>()
        api.answer = { if (it.page == 2) slow.await() else storyPage(it.tab, it.page) }
        feed.loadNextPage()
        runCurrent()
        slow.completeExceptionally(StoryApiException("x"))
        feed.open("ai")
        runCurrent()
        assertEquals(More.READY, feed.now.more)
    }

    @Test
    fun `a pull that fails in flight doesn't speak on the next tab`() = test { feed ->
        feed.open("latest")
        runCurrent()
        val slow = CompletableDeferred<StoryPage>()
        api.answer = { if (it.refresh) slow.await() else storyPage(it.tab, it.page) }
        val message = async { feed.messages.first() }
        feed.pull()
        runCurrent()
        slow.completeExceptionally(StoryApiException("x"))
        feed.open("ai")
        runCurrent()
        assertFalse(message.isCompleted)
        message.cancel()
    }

    @Test
    fun `no next page is asked for during a reload`() = test { feed ->
        feed.open("latest")
        runCurrent()
        val slow = CompletableDeferred<StoryPage>()
        api.answer = { slow.await() }
        feed.pull()
        runCurrent()
        feed.loadNextPage()
        runCurrent()
        assertEquals(2, api.asked.size)
    }

    // Rule 2

    @Test
    fun `Today left while it loads more, or reloads, comes back able to do both`() = test { feed ->
        feed.open("all")
        runCurrent()
        val slow = CompletableDeferred<StoryPage>()
        api.answer = { if (it.tab == "all") slow.await() else storyPage(it.tab, it.page) }
        feed.loadNextPage()
        runCurrent()
        feed.open("ai")
        runCurrent()
        feed.open("all")
        runCurrent()
        assertEquals(More.READY, feed.now.more)
        feed.pull()
        runCurrent()
        feed.open("ai")
        runCurrent()
        feed.open("all")
        runCurrent()
        assertFalse(feed.now.pulled)
        assertFalse(feed.now.reloading)
    }

    @Test
    fun `an empty Today is asked for again`() = test { feed ->
        api.answer = { StoryPage(emptyList(), Pagination(1, 1), complete = it.tab != "all") }
        feed.open("all")
        advanceTimeBy(3_100)
        feed.open("ai")
        runCurrent()
        api.answer = { storyPage(it.tab) }
        feed.open("all")
        runCurrent()
        assertEquals(20, feed.now.stories.size)
    }

    @Test
    fun `lists are numbered afresh, and the first can take its old number`() = runTest {
        val before = FeedLoader(api, backgroundScope).also { it.open("ai") }.now.list
        assertNotEquals(before, FeedLoader(api, backgroundScope).also { it.open("latest") }.now.list)
        val back = FeedLoader(api, backgroundScope, firstList = before)
        back.open("ai")
        assertEquals(before, back.now.list)
        runCurrent()
        back.open("latest")
        assertNotEquals(before, back.now.list)
    }

    @Test
    fun `a new tab shows placeholders and is a new list`() = test { feed ->
        feed.open("latest")
        runCurrent()
        val first = feed.now.list
        feed.open("ai")
        assertTrue(feed.now.loading)
        assertTrue(feed.now.stories.isEmpty())
        assertNotEquals(first, feed.now.list)
    }

    @Test
    fun `Today comes back at once, without the network, as the same list`() = test { feed ->
        api.answer = { storyPage(it.tab, it.page, pages = 1, briefAt = brief.takeIf { _ -> it.tab == "all" }) }
        feed.open("all")
        runCurrent()
        val today = feed.now
        api.answer = { offline() }
        feed.open("space")
        runCurrent()
        assertEquals("No internet connection", feed.now.error)
        val before = api.asked.size
        val tabsBefore = api.tabsAsked
        feed.open("all")
        assertEquals(today.stories, feed.now.stories)
        assertEquals(today.list, feed.now.list)
        assertNull(feed.now.error)
        runCurrent()
        assertEquals(before, api.asked.size)
        assertEquals(tabsBefore, api.tabsAsked)
    }

    @Test
    fun `tabs still missing are asked for on the way back to Today`() = test { feed ->
        api.tabs = { offline() }
        feed.open("all")
        runCurrent()
        feed.open("ai")
        runCurrent()
        api.tabs = { TABS }
        feed.open("all")
        runCurrent()
        assertEquals(TABS, feed.tabs.value)
    }

    @Test
    fun `Today keeps the pages it had`() = test { feed ->
        feed.open("all")
        runCurrent()
        feed.loadNextPage()
        runCurrent()
        feed.open("ai")
        runCurrent()
        feed.open("all")
        feed.loadNextPage()
        runCurrent()
        assertEquals(listOf(1, 2, 3), api.asked.filter { it.tab == "all" }.map { it.page })
        assertEquals(60, feed.now.stories.size)
    }

    // Rule 3

    @Test
    fun `a failed pull keeps the list and says why`() = test { feed ->
        feed.open("latest")
        runCurrent()
        api.answer = { offline() }
        val message = async { feed.messages.first() }
        feed.pull()
        assertTrue(feed.now.pulled)
        assertEquals(20, feed.now.stories.size)
        runCurrent()
        assertFalse(feed.now.pulled)
        assertEquals(20, feed.now.stories.size)
        assertNull(feed.now.error)
        assertEquals("No internet connection", message.await())
    }

    @Test
    fun `a pull asks the server for fresh stories`() = test { feed ->
        feed.open("latest")
        runCurrent()
        feed.pull()
        runCurrent()
        assertEquals(listOf(false, true), api.asked.map { it.refresh })
    }

    // Rule 4

    @Test
    fun `after a next page fails, only Retry asks again`() = test { feed ->
        feed.open("latest")
        runCurrent()
        api.answer = { offline() }
        feed.loadNextPage()
        runCurrent()
        assertEquals(More.FAILED, feed.now.more)
        val before = api.asked.size
        repeat(5) {
            feed.loadNextPage()
            runCurrent()
        }
        assertEquals(before, api.asked.size)
        api.answer = { storyPage(it.tab, it.page) }
        feed.retryNextPage()
        runCurrent()
        assertEquals(40, feed.now.stories.size)
        assertEquals(More.READY, feed.now.more)
    }

    @Test
    fun `a page with nothing new asks for the next one`() = test { feed ->
        api.answer = { if (it.page == 2) storyPage(it.tab, 1).copy(pagination = Pagination(2, 3)) else storyPage(it.tab, it.page) }
        feed.open("latest")
        runCurrent()
        feed.loadNextPage()
        runCurrent()
        assertEquals(listOf(1, 2, 3), api.asked.map { it.page })
        assertEquals(40, feed.now.stories.size)
        assertEquals(More.END, feed.now.more)
    }

    // Rule 5

    @Test
    fun `a story that moved to the next page shows once`() = test { feed ->
        api.answer = {
            val page = storyPage(it.tab, it.page, pages = 2)
            if (it.page == 2) page.copy(articles = listOf(story("latest-1-20")) + page.articles) else page
        }
        feed.open("latest")
        runCurrent()
        feed.loadNextPage()
        runCurrent()
        val urls = feed.now.stories.map { it.url }
        assertEquals(40, urls.size)
        assertEquals(urls.distinct(), urls)
    }

    @Test
    fun `a story twice on one page shows once`() = test { feed ->
        api.answer = { storyPage(it.tab, pages = 1).copy(articles = listOf(story("a"), story("a"), story("b"))) }
        feed.open("latest")
        runCurrent()
        assertEquals(2, feed.now.stories.size)
    }

    // Rule 6

    @Test
    fun `a server that has no feed yet is asked again after 3 seconds`() = test { feed ->
        val empty = StoryPage(emptyList(), Pagination(1, 1), complete = false)
        api.answer = { if (api.asked.size == 1) empty else storyPage(it.tab) }
        feed.open("all")
        runCurrent()
        assertTrue(feed.now.loading)
        advanceTimeBy(2_900)
        assertTrue(feed.now.loading)
        advanceTimeBy(200)
        assertFalse(feed.now.loading)
        assertEquals(20, feed.now.stories.size)
    }

    @Test
    fun `an unfinished answer never empties a list on refresh`() = test { feed ->
        feed.open("all")
        runCurrent()
        api.answer = { StoryPage(emptyList(), Pagination(1, 1), complete = false) }
        val message = async { feed.messages.first() }
        feed.pull()
        runCurrent()
        assertEquals(20, feed.now.stories.size)
        assertEquals("Failed to process server response", message.await())
    }

    // Rule 8

    @Test
    fun `tabs missing after an offline start come with Retry`() = test { feed ->
        api.answer = { offline() }
        api.tabs = { offline() }
        feed.open("all")
        runCurrent()
        assertEquals("No internet connection", feed.now.error)
        assertTrue(feed.tabs.value.isEmpty())
        api.answer = { storyPage(it.tab) }
        api.tabs = { TABS }
        feed.retry()
        runCurrent()
        assertEquals(TABS, feed.tabs.value)
        assertEquals(20, feed.now.stories.size)
        assertNull(feed.now.error)
    }

    @Test
    fun `tabs missing are asked for by a pull and a tab change too, then not again`() = test { feed ->
        api.tabs = { offline() }
        feed.open("all")
        runCurrent()
        feed.pull()
        runCurrent()
        assertEquals(2, api.tabsAsked)
        api.tabs = { TABS }
        feed.open("latest")
        runCurrent()
        assertEquals(3, api.tabsAsked)
        feed.pull()
        runCurrent()
        assertEquals(3, api.tabsAsked)
    }

    @Test
    fun `tabs that hang don't stop Retry from asking again`() = test { feed ->
        api.answer = { offline() }
        api.tabs = { CompletableDeferred<List<Category>>().await() }
        feed.open("all")
        runCurrent()
        api.answer = { storyPage(it.tab) }
        api.tabs = { TABS }
        feed.retry()
        runCurrent()
        assertEquals(TABS, feed.tabs.value)
    }

    // Coming back to the app

    @Test
    fun `coming back during a pull leaves the pull alone`() = test { feed ->
        api.answer = { storyPage(it.tab, pages = 1, briefAt = brief) }
        feed.open("all")
        runCurrent()
        val slow = CompletableDeferred<StoryPage>()
        api.answer = { slow.await() }
        feed.pull()
        runCurrent()
        now = brief.plusSeconds(4000)
        feed.comeBack(newVisit = true)
        runCurrent()
        assertTrue(feed.now.pulled)
        assertEquals(2, api.asked.size)
    }

    @Test
    fun `only a new visit moves cards to the top`() = test { feed ->
        feed.open("all")
        runCurrent()
        val list = feed.now.list
        feed.pull()
        runCurrent()
        assertEquals(list, feed.now.list)
        now = NOON.plusSeconds(3700)
        feed.comeBack(newVisit = false)
        runCurrent()
        assertEquals(3, api.asked.size)
        assertEquals(list, feed.now.list)
        feed.comeBack(newVisit = true)
        runCurrent()
        assertNotEquals(list, feed.now.list)
    }

    @Test
    fun `Today with an edition keeps its place on a new visit`() = test { feed ->
        api.answer = { storyPage(it.tab, pages = 1, briefAt = brief) }
        feed.open("all")
        runCurrent()
        val list = feed.now.list
        feed.comeBack(newVisit = true)
        runCurrent()
        assertEquals(2, api.asked.size)
        assertEquals(list, feed.now.list)
    }

    @Test
    fun `Today reloads when its edition is over an hour old`() = test { feed ->
        api.answer = { storyPage(it.tab, pages = 1, briefAt = brief) }
        feed.open("all")
        runCurrent()
        feed.comeBack(newVisit = false)
        runCurrent()
        assertEquals(1, api.asked.size)
        now = brief.plusSeconds(3601)
        feed.comeBack(newVisit = false)
        assertEquals(20, feed.now.stories.size)
        runCurrent()
        assertEquals(Asked("all", "", 1, true), api.asked.last())
    }

    @Test
    fun `a reload on coming back that fails changes nothing and says nothing`() = test { feed ->
        api.answer = { storyPage(it.tab, pages = 1, briefAt = brief) }
        feed.open("all")
        runCurrent()
        val before = feed.now
        api.answer = { offline() }
        val message = async { feed.messages.first() }
        feed.comeBack(newVisit = true)
        runCurrent()
        assertEquals(before, feed.now)
        assertFalse(message.isCompleted)
        message.cancel()
    }

    @Test
    fun `a new visit on another tab reloads it from the top, and Today when it is next opened`() = test { feed ->
        api.answer = { storyPage(it.tab, it.page, briefAt = brief.takeIf { _ -> it.tab == "all" }) }
        feed.open("all")
        runCurrent()
        feed.open("space")
        runCurrent()
        val list = feed.now.list
        feed.comeBack(newVisit = true)
        runCurrent()
        assertEquals(Asked("space", "", 1, true), api.asked.last())
        assertNotEquals(list, feed.now.list)
        feed.open("all")
        assertEquals(20, feed.now.stories.size)
        runCurrent()
        assertEquals(Asked("all", "", 1, true), api.asked.last())
        // Once: the visit is used up.
        val asked = api.asked.size
        feed.open("space")
        runCurrent()
        feed.open("all")
        runCurrent()
        assertEquals(asked + 1, api.asked.size)
    }

    @Test
    fun `a quick return on another tab loads nothing`() = test { feed ->
        feed.open("space")
        runCurrent()
        feed.comeBack(newVisit = false)
        runCurrent()
        assertEquals(1, api.asked.size)
    }

    @Test
    fun `coming back during the first load doesn't load twice`() = test { feed ->
        val slow = CompletableDeferred<StoryPage>()
        api.answer = { slow.await() }
        feed.open("all")
        runCurrent()
        feed.comeBack(newVisit = true)
        runCurrent()
        assertEquals(1, api.asked.size)
    }

    @Test
    fun `a Retry that fails during a silent reload leaves coming back able to reload`() = test { feed ->
        api.answer = { offline() }
        feed.open("all")
        runCurrent()
        val slow = CompletableDeferred<StoryPage>()
        api.answer = { if (it.refresh) slow.await() else offline() }
        feed.comeBack(newVisit = true)
        runCurrent()
        feed.retry()
        runCurrent()
        assertFalse(feed.now.reloading)
        api.answer = { storyPage(it.tab) }
        feed.comeBack(newVisit = true)
        runCurrent()
        assertEquals(20, feed.now.stories.size)
    }

    @Test
    fun `a next page that fails in flight doesn't stop the list after a reload`() = test { feed ->
        feed.open("latest")
        runCurrent()
        val slow = CompletableDeferred<StoryPage>()
        api.answer = { if (it.page == 2) slow.await() else storyPage(it.tab, it.page) }
        feed.loadNextPage()
        runCurrent()
        slow.completeExceptionally(StoryApiException("x"))
        feed.pull()
        runCurrent()
        assertEquals(More.READY, feed.now.more)
    }

    // The search

    @Test
    fun `next pages keep the search that was sent`() = test { feed ->
        feed.open("ai", "robots")
        runCurrent()
        feed.loadNextPage()
        runCurrent()
        assertEquals(listOf("robots", "robots"), api.asked.map { it.search })
    }

    @Test
    fun `each load of Today is counted for the topic sections`() = test { feed ->
        feed.open("all")
        runCurrent()
        feed.open("ai")
        runCurrent()
        assertEquals(1, feed.todayLoads.value)
        feed.open("all")
        feed.pull()
        runCurrent()
        assertEquals(2, feed.todayLoads.value)
    }
}
