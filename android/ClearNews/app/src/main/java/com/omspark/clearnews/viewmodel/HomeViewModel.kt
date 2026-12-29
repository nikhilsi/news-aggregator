package com.omspark.clearnews.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.omspark.clearnews.ClearNewsApplication
import com.omspark.clearnews.feed.FeedLoader
import com.omspark.clearnews.model.TODAY
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The Home screen: the lists and the search field. */
class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as ClearNewsApplication

    val feed = FeedLoader(app.api, viewModelScope, app.now)

    /** What is in the search field. The search itself is sent after a pause (docs/android-spec.md 6.7). */
    private val _searchText = MutableStateFlow("")
    val searchText: StateFlow<String> = _searchText.asStateFlow()

    private var typing: Job? = null

    init {
        feed.open(TODAY)
    }

    fun selectTab(tab: String) = feed.open(tab, feed.state.value.search)

    fun typeSearch(text: String) {
        _searchText.value = text
        typing?.cancel()
        if (text.isBlank()) {
            feed.open(feed.state.value.tab)
        } else {
            typing = viewModelScope.launch {
                delay(TYPING_PAUSE)
                feed.open(feed.state.value.tab, text.trim())
            }
        }
    }

    fun clearSearch() = typeSearch("")

    private companion object {
        const val TYPING_PAUSE = 400L
    }
}
