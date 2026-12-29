package com.omspark.clearnews.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.omspark.clearnews.ClearNewsApplication
import com.omspark.clearnews.data.StoryApiException
import com.omspark.clearnews.model.ReaderContent
import com.omspark.clearnews.ui.navigation.ReaderRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ReaderState {
    data object Loading : ReaderState

    /** The request itself failed: the message and Retry. */
    data class NoAnswer(val message: String) : ReaderState

    /** The server answered, with the article or with a reason it can't show it. */
    data class Answer(val content: ReaderContent) : ReaderState
}

/** One opened story. Each has its own model, so a slow answer can never show under another story. */
class ReaderViewModel(application: Application, saved: SavedStateHandle) : AndroidViewModel(application) {
    private val app = application as ClearNewsApplication

    val target = saved.toRoute<ReaderRoute>().target

    private val _state = MutableStateFlow<ReaderState>(ReaderState.Loading)
    val state: StateFlow<ReaderState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        _state.value = ReaderState.Loading
        viewModelScope.launch {
            _state.value = try {
                ReaderState.Answer(app.api.reader(target.url))
            } catch (e: StoryApiException) {
                ReaderState.NoAnswer(e.message)
            }
        }
    }
}
