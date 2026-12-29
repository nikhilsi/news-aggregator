package com.omspark.clearnews.feed

import com.omspark.clearnews.data.StoryApi
import com.omspark.clearnews.data.StoryApiException
import com.omspark.clearnews.model.Article
import com.omspark.clearnews.model.Category
import com.omspark.clearnews.model.LATEST
import com.omspark.clearnews.model.TODAY
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What is known of one topic's stories. */
sealed interface TopicStories {
    data class Loaded(val stories: List<Article>) : TopicStories
    data object Failed : TopicStories
}

/** One section under Today. [stories] is null while it loads, and [failed] says it couldn't. */
data class TopicSection(val id: String, val name: String, val stories: List<Article>?, val failed: Boolean = false)

/**
 * The topic sections under Today (docs/android-spec.md section 9, web/src/components/TopicSections.tsx): a few
 * stories from each topic the reader picked. They load after Today does, and again with every reload of it.
 */
class TopicSections(
    private val api: StoryApi,
    private val scope: CoroutineScope,
    private val feed: FeedLoader,
    topics: StateFlow<List<String>>,
) {
    private val _lists = MutableStateFlow<Map<String, TopicStories>>(emptyMap())
    val lists: StateFlow<Map<String, TopicStories>> = _lists.asStateFlow()

    private val loads = HashMap<String, Job>()

    /** The load of Today these lists belong to. */
    private var loadedWith = 0

    init {
        scope.launch {
            // Without an edition the first tab shows cards, and no sections. Other tabs have none either.
            val shown = feed.state.map { it.briefAt != null }.distinctUntilChanged()
            combine(feed.todayLoads, feed.tabs, topics, shown) { today, tabs, picked, on -> Input(today, tabs, picked, on) }
                .collect { (today, tabs, picked, on) ->
                    if (today == 0 || tabs.isEmpty() || (today != loadedWith && !on)) return@collect
                    val all = today != loadedWith
                    loadedWith = today
                    // A topic picked again later loads again.
                    _lists.update { lists -> lists.filterKeys { it in picked } }
                    for (id in known(picked, tabs)) if (all || id !in _lists.value && loads[id]?.isActive != true) load(id, refresh = today > 1)
                }
        }
    }

    private data class Input(val today: Int, val tabs: List<Category>, val picked: List<String>, val shown: Boolean)

    private fun load(id: String, refresh: Boolean) {
        loads[id]?.cancel()
        loads[id] = scope.launch {
            try {
                val answer = api.stories(id, search = "", page = 1, refresh = refresh, perPage = ASKED)
                // Sent only with an empty list, when the server couldn't read its own.
                if (answer.complete == false) throw StoryApiException("")
                _lists.update { it + (id to TopicStories.Loaded(answer.articles)) }
            } catch (_: StoryApiException) {
                ensureActive()
                // Stories already there stay.
                _lists.update { if (it[id] is TopicStories.Loaded) it else it + (id to TopicStories.Failed) }
            }
        }
    }

    companion object {
        val DEFAULTS = listOf("ai", "physical_ai", "space", "local", "india", "finance")
        const val SHOWN = 4

        /** Enough to fill a section after skipping what Today shows. */
        const val ASKED = 15

        /** The topics that can be picked: every tab but Today and Latest. */
        fun available(tabs: List<Category>): List<Category> = tabs.filter { it.id != TODAY && it.id != LATEST }

        /** The picked topics that still exist, in the reader's order. */
        fun known(picked: List<String>, tabs: List<Category>): List<String> {
            val ids = available(tabs).mapTo(HashSet()) { it.id }
            return picked.filter { it in ids }.distinct()
        }

        /**
         * What each section shows. A story is skipped when Today or an earlier section already has it, or has
         * another outlet's article about it.
         */
        fun sections(
            today: List<Article>,
            picked: List<String>,
            tabs: List<Category>,
            lists: Map<String, TopicStories>,
        ): List<TopicSection> {
            val names = tabs.associate { it.id to it.name }
            val seen = HashSet<String>()
            fun see(story: Article) {
                seen += story.url
                story.coverage?.mapTo(seen) { it.url }
            }
            today.forEach(::see)
            return known(picked, tabs).map { id ->
                val name = names.getValue(id)
                when (val list = lists[id]) {
                    null -> TopicSection(id, name, null)
                    TopicStories.Failed -> TopicSection(id, name, null, failed = true)
                    is TopicStories.Loaded -> {
                        val rows = list.stories
                            .filter { story -> story.url !in seen && story.coverage.orEmpty().none { it.url in seen } }
                            .distinctBy { it.url }
                            .take(SHOWN)
                        rows.forEach(::see)
                        TopicSection(id, name, rows)
                    }
                }
            }
        }
    }
}
