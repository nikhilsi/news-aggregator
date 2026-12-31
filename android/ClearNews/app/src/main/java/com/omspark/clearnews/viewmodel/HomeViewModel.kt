package com.omspark.clearnews.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.omspark.clearnews.ClearNewsApplication
import com.omspark.clearnews.feed.FeedLoader
import com.omspark.clearnews.feed.TopicSections
import com.omspark.clearnews.feed.Visits
import com.omspark.clearnews.model.ReaderTarget
import com.omspark.clearnews.model.TODAY
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The Home screen: the lists and the search field. The tab and the search survive Android closing the app. */
class HomeViewModel(application: Application, private val saved: SavedStateHandle) : AndroidViewModel(application) {
    private val app = application as ClearNewsApplication

    val feed = FeedLoader(app.api, viewModelScope, app.now, firstList = saved[LIST])

    val topics = app.settings.topics
    val sections = TopicSections(app.api, viewModelScope, feed, topics)
    val visits = Visits(app.visits, app.now)
    val alerts = app.alerts
    val counts = app.counts

    /** An alert was tapped: Today, with [story] open over it if the alert had one. */
    data class Tap(val story: ReaderTarget?)

    /** For the navigation, which uses it once. */
    private val _tapped = MutableStateFlow<Tap?>(null)
    val tapped: StateFlow<Tap?> = _tapped.asStateFlow()

    /** Only the address counts. Any app can start this one with made-up words, and only web addresses open. */
    fun alertTapped(url: String?) {
        showToday()
        val scheme = url?.substringBefore("://", "")?.lowercase()
        _tapped.value = Tap(if (scheme == "https" || scheme == "http") ReaderTarget(url) else null)
    }

    fun tapUsed() {
        _tapped.value = null
    }

    /** What is in the search field. The search itself is sent after a pause (docs/android-spec.md 6.7). */
    private val _searchText = MutableStateFlow(saved[SEARCH] ?: "")
    val searchText: StateFlow<String> = _searchText.asStateFlow()

    private var typing: Job? = null
    private var shownBefore = false
    private var onScreen: Job? = null

    init {
        feed.open(saved[TAB] ?: TODAY, _searchText.value)
        viewModelScope.launch { feed.state.collect { saved[LIST] = it.list } }
    }

    /**
     * The app came to the front. The first time the lists load by themselves; later ones are the reader coming back
     * (docs/android-spec.md section 6). Kept here and not in the activity, which Android can rebuild in between.
     */
    fun onShown() {
        alerts.look()
        val newVisit = visits.arrive()
        counts.shown(newVisit)
        if (shownBefore) feed.comeBack(newVisit) else if (newVisit) feed.startAtTheTop()
        shownBefore = true
        onScreen?.cancel()
        onScreen = viewModelScope.launch {
            while (true) {
                delay(MINUTE)
                visits.stillHere()
            }
        }
    }

    fun onHidden() {
        onScreen?.cancel()
        visits.stillHere()
        counts.hidden()
    }

    fun selectTab(tab: String) {
        if (tab != feed.state.value.tab) counts.tab(tab)
        show(tab, feed.state.value.search)
    }

    fun typeSearch(text: String) {
        _searchText.value = text
        typing?.cancel()
        if (text.isBlank()) {
            show(feed.state.value.tab, "")
        } else {
            typing = viewModelScope.launch {
                delay(TYPING_PAUSE)
                show(feed.state.value.tab, text.trim())
            }
        }
    }

    fun clearSearch() = typeSearch("")

    /** Back from another tab or a search. */
    fun goToToday() {
        if (feed.state.value.tab != TODAY) counts.tab(TODAY)
        showToday()
    }

    private fun showToday() {
        typing?.cancel()
        _searchText.value = ""
        show(TODAY, "")
    }

    private fun show(tab: String, search: String) {
        saved[TAB] = tab
        saved[SEARCH] = search
        feed.open(tab, search)
    }

    private companion object {
        const val TYPING_PAUSE = 400L
        const val MINUTE = 60_000L
        const val TAB = "tab"
        const val SEARCH = "search"
        const val LIST = "list"
    }
}
