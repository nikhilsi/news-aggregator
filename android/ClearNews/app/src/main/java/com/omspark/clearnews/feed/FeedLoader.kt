package com.omspark.clearnews.feed

import com.omspark.clearnews.data.StoryApi
import com.omspark.clearnews.data.StoryApiException
import com.omspark.clearnews.model.Article
import com.omspark.clearnews.model.Category
import com.omspark.clearnews.model.StoryPage
import com.omspark.clearnews.model.TODAY
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import kotlin.random.Random

/** What the end of the list can do. */
enum class More { READY, LOADING, FAILED, END }

/** Everything the Home screen shows of one tab or search. */
data class FeedState(
    val tab: String = TODAY,
    /** The search that was sent, not what is being typed. */
    val search: String = "",
    val stories: List<Article> = emptyList(),
    /** When Today's edition was built; null everywhere else, and when the server has no edition. */
    val briefAt: Instant? = null,
    /** A first load: placeholders instead of a list. */
    val loading: Boolean = true,
    /** A reload behind the list. */
    val reloading: Boolean = false,
    /** The reload was asked for by a pull, so the indicator shows. */
    val pulled: Boolean = false,
    val more: More = More.END,
    val error: String? = null,
    /** Changes when the list is a new one that starts at the top. */
    val list: Int = 0,
    val loadedAt: Instant? = null,
) {
    /** The first tab without a search. */
    val isToday: Boolean get() = tab == TODAY && search.isEmpty()
}

/**
 * Loads one tab or search at a time: the first page, the next pages, refreshes and retries. The rules are in
 * docs/android-spec.md section 6; the numbers in the comments are its rules. Call it from one thread.
 */
class FeedLoader(
    private val api: StoryApi,
    private val scope: CoroutineScope,
    private val now: () -> Instant = Instant::now,
    /** The first list's number: the one it had before Android closed the app, so its scroll place comes back. */
    private val firstList: Int? = null,
) {
    private val _state = MutableStateFlow(FeedState())
    val state: StateFlow<FeedState> = _state.asStateFlow()

    private val _tabs = MutableStateFlow<List<Category>>(emptyList())
    val tabs: StateFlow<List<Category>> = _tabs.asStateFlow()

    /** Each load of Today that arrived, for the topic sections under it. */
    private val _todayLoads = MutableStateFlow(0)
    val todayLoads: StateFlow<Int> = _todayLoads.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Short messages about a pull that failed; the list stays. One that no screen is watching for is dropped. */
    val messages: Flow<String> = _messages.asSharedFlow()

    private var load: Job? = null
    private var nextPage: Job? = null
    private var tabsLoad: Job? = null
    private var page = 1

    /** Numbers never repeat after Android closes the app, or a new list would open at an old one's place. */
    private var lists = Random.nextInt(1 shl 30)

    /** Today as it was left, with its page, while another tab or a search shows (rule 2). */
    private var keptToday: Pair<FeedState, Int>? = null
    private var visitSinceToday = false

    /** Shows a tab, with an optional search. */
    fun open(tab: String, search: String = "") {
        val shown = _state.value
        if (shown.tab == tab && shown.search == search && load != null) return
        cancelLoads()
        if (shown.isToday && !shown.loading && shown.error == null && shown.stories.isNotEmpty()) {
            keptToday = shown.copy(
                reloading = false,
                pulled = false,
                more = if (shown.more == More.LOADING) More.READY else shown.more,
            ) to page
        }
        val kept = keptToday
        if (tab == TODAY && search.isEmpty() && kept != null) {
            _state.value = kept.first
            page = kept.second
            loadTabs()
            if (todayIsOld()) reload(newVisit = visitSinceToday)
        } else {
            val list = firstList.takeIf { load == null } ?: ++lists
            _state.value = FeedState(tab = tab, search = search, list = list)
            firstLoad()
        }
    }

    /** After an error on a first load. */
    fun retry() {
        cancelLoads()
        tabsLoad?.cancel()
        _state.update { it.copy(loading = true, error = null) }
        firstLoad()
    }

    /** A pull to refresh: the list stays, and a failure is a short message (rule 3). */
    fun pull() {
        tabsLoad?.cancel()
        reload(pulled = true)
    }

    /**
     * The app came back to the front while still running. A new visit reloads what is on screen; Today also reloads
     * when its edition is over an hour old. A failure changes nothing.
     */
    fun comeBack(newVisit: Boolean) {
        val shown = _state.value
        if (newVisit) visitSinceToday = true
        if (shown.loading || shown.reloading) return
        if (shown.isToday) {
            if (todayIsOld()) reload(newVisit = visitSinceToday)
        } else if (newVisit) {
            reload(newVisit = true)
        }
    }

    /** A new visit after Android closed the app: the cards start at the top, not where the last visit left them. */
    fun startAtTheTop() {
        if (!_state.value.isToday) _state.update { it.copy(list = ++lists) }
    }

    /** The end of the list came near. Only [More.READY] asks; after a failure only [retryNextPage] does (rule 4). */
    fun loadNextPage() {
        val shown = _state.value
        if (shown.more != More.READY || shown.loading || shown.reloading) return
        _state.update { it.copy(more = More.LOADING) }
        nextPage = scope.launch {
            try {
                do {
                    val answer = api.stories(shown.tab, shown.search, page + 1)
                    page++
                    val before = _state.value.stories
                    val known = before.mapTo(HashSet()) { it.url }
                    // A page can repeat stories when the feed moved between two requests (rule 5).
                    val added = answer.articles.filter { known.add(it.url) }
                    if (added.isEmpty() && answer.hasNext) continue
                    _state.update {
                        it.copy(stories = before + added, more = if (answer.hasNext) More.READY else More.END)
                    }
                    break
                } while (true)
            } catch (_: StoryApiException) {
                ensureActive()
                _state.update { it.copy(more = More.FAILED) }
            }
        }
    }

    fun retryNextPage() {
        if (_state.value.more != More.FAILED) return
        _state.update { it.copy(more = More.READY) }
        loadNextPage()
    }

    /** A new load turns "loading more" and "reloading" off itself: the request it cancels changes nothing (rule 1). */
    private fun cancelLoads() {
        load?.cancel()
        nextPage?.cancel()
        _state.update {
            it.copy(more = if (it.more == More.LOADING) More.READY else it.more, reloading = false, pulled = false)
        }
    }

    private fun firstLoad() {
        val asked = _state.value
        loadTabs()
        load = scope.launch {
            try {
                var answer = api.stories(asked.tab, asked.search, page = 1)
                if (answer.complete == false) {
                    delay(PARTIAL_WAIT)
                    answer = api.stories(asked.tab, asked.search, page = 1)
                }
                show(answer)
            } catch (e: StoryApiException) {
                // A failure already on its way when the load was canceled belongs to the tab left behind.
                ensureActive()
                _state.update { it.copy(loading = false, error = e.message) }
            }
        }
    }

    /** Cards start at the top again after a new visit. Today with an edition, and a pull, keep their place. */
    private fun reload(pulled: Boolean = false, newVisit: Boolean = false) {
        cancelLoads()
        val asked = _state.value
        if (asked.loading) {
            firstLoad()
            return
        }
        loadTabs()
        _state.update { it.copy(reloading = true, pulled = pulled) }
        load = scope.launch {
            try {
                val answer = api.stories(asked.tab, asked.search, page = 1, refresh = true)
                // Sent only with an empty list, so it must not replace a full one (rule 6).
                if (answer.complete == false) throw StoryApiException("Failed to process server response")
                show(answer, fromTheTop = newVisit && answer.briefAt == null)
            } catch (e: StoryApiException) {
                ensureActive()
                _state.update { it.copy(reloading = false, pulled = false) }
                if (pulled) _messages.tryEmit(e.message)
            }
        }
    }

    private fun show(answer: StoryPage, fromTheTop: Boolean = false) {
        page = 1
        if (fromTheTop) lists++
        _state.update {
            it.copy(
                stories = answer.articles.distinctBy(Article::url),
                briefAt = answer.briefAt,
                loading = false,
                reloading = false,
                pulled = false,
                more = if (answer.hasNext) More.READY else More.END,
                error = null,
                list = if (fromTheTop) lists else it.list,
                loadedAt = now(),
            )
        }
        if (_state.value.isToday) {
            visitSinceToday = false
            _todayLoads.update { it + 1 }
        }
    }

    private fun todayIsOld(): Boolean {
        val today = _state.value
        val since = today.briefAt ?: today.loadedAt ?: return true
        return visitSinceToday || Duration.between(since, now()) > EDITION
    }

    /** The tabs, asked for with every load until they are there (rule 8). */
    private fun loadTabs() {
        if (_tabs.value.isNotEmpty() || tabsLoad?.isActive == true) return
        tabsLoad = scope.launch {
            try {
                _tabs.value = api.tabs()
            } catch (_: StoryApiException) {
                // The stories show without tabs, and the next load asks again.
            }
        }
    }

    companion object {
        /** The server builds a new edition every hour. */
        val EDITION: Duration = Duration.ofHours(1)
        private const val PARTIAL_WAIT = 3_000L
    }
}
