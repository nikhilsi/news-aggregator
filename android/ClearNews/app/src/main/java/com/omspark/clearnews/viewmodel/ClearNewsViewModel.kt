package com.omspark.clearnews.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.omspark.clearnews.ClearNewsApplication
import com.omspark.clearnews.data.StoryApiException
import com.omspark.clearnews.model.Article
import com.omspark.clearnews.model.ReaderContent
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The open story. Replaced by one model per story when the reader becomes its own screen (step 3). */
class ClearNewsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as ClearNewsApplication
    val settings = app.settings

    private val _selectedArticle = MutableStateFlow<Article?>(null)
    val selectedArticle: StateFlow<Article?> = _selectedArticle.asStateFlow()

    private val _readerContent = MutableStateFlow<ReaderContent?>(null)
    val readerContent: StateFlow<ReaderContent?> = _readerContent.asStateFlow()

    private val _isReaderLoading = MutableStateFlow(false)
    val isReaderLoading: StateFlow<Boolean> = _isReaderLoading.asStateFlow()

    private val _readerError = MutableStateFlow<String?>(null)
    val readerError: StateFlow<String?> = _readerError.asStateFlow()

    private var load: Job? = null

    fun openReader(article: Article) {
        _selectedArticle.value = article
        retryReader()
    }

    fun closeReader() {
        load?.cancel()
        _selectedArticle.value = null
    }

    fun retryReader() {
        val article = _selectedArticle.value ?: return
        load?.cancel()
        _readerContent.value = null
        _readerError.value = null
        _isReaderLoading.value = true
        load = viewModelScope.launch {
            try {
                _readerContent.value = app.api.reader(article.url)
            } catch (e: StoryApiException) {
                _readerError.value = e.message
            }
            _isReaderLoading.value = false
        }
    }
}
