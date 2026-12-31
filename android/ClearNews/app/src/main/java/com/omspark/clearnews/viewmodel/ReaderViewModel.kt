package com.omspark.clearnews.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.toBitmap
import com.omspark.clearnews.ClearNewsApplication
import com.omspark.clearnews.data.StoryApiException
import com.omspark.clearnews.model.ReaderContent
import com.omspark.clearnews.ui.navigation.ReaderRoute
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream

sealed interface ReaderState {
    data object Loading : ReaderState

    /** The request itself failed: the message and Retry. */
    data class NoAnswer(val message: String) : ReaderState

    /** The server answered, with the article or with a reason it can't show it. */
    data class Answer(val content: ReaderContent) : ReaderState
}

/** The photo above the headline, loaded once and shared by the loading view and the page. */
sealed interface ReaderPhoto {
    data object None : ReaderPhoto
    data object Loading : ReaderPhoto
    class Ready(val bitmap: Bitmap) : ReaderPhoto
}

/** One opened story. Each has its own model, so a slow answer can never show under another story. */
class ReaderViewModel(application: Application, private val saved: SavedStateHandle) : AndroidViewModel(application) {
    private val app = application as ClearNewsApplication
    private val images = SingletonImageLoader.get(application)

    val target = saved.toRoute<ReaderRoute>().target

    private val _state = MutableStateFlow<ReaderState>(ReaderState.Loading)
    val state: StateFlow<ReaderState> = _state.asStateFlow()

    private val _photo = MutableStateFlow(if (target.imageUrl == null) ReaderPhoto.None else ReaderPhoto.Loading)
    val photo: StateFlow<ReaderPhoto> = _photo.asStateFlow()

    private var loading: Job? = null

    private val counted = app.counts.story(target, again = saved[COUNTED] ?: false)

    /** How far down the story the reader got, as a share of its length. */
    var seen = 0f

    init {
        saved[COUNTED] = true
        load()
        target.imageUrl?.let { loadPhoto(it) }
    }

    fun load() {
        _state.value = ReaderState.Loading
        loading?.cancel()
        loading = viewModelScope.launch {
            _state.value = try {
                val content = app.api.reader(target.url)
                if (!content.isOk) counted.failed(content.reason ?: "unknown")
                ReaderState.Answer(content)
            } catch (e: StoryApiException) {
                ensureActive()
                counted.failed(if (e.message == StoryApiException.TIMED_OUT) "timeout" else "network")
                ReaderState.NoAnswer(e.message)
            }
        }
    }

    /** The reader closed. A page still waiting for the photo is told there is none, or its thread would wait for ever. */
    override fun onCleared() {
        _photo.compareAndSet(ReaderPhoto.Loading, ReaderPhoto.None)
        val content = (state.value as? ReaderState.Answer)?.content
        counted.closed(seen, content?.readMinutes?.takeIf { it > 0 })
    }

    /** The list's address first, then the server's resized copy. */
    private fun loadPhoto(address: String) {
        viewModelScope.launch {
            _photo.value = photoAt(address) ?: run {
                val copy = state.filterIsInstance<ReaderState.Answer>().first().content.imageUrl
                copy?.takeIf { it != address }?.let { photoAt(it) }
            } ?: ReaderPhoto.None
        }
    }

    private suspend fun photoAt(address: String): ReaderPhoto? {
        // Large enough for a tablet, and never the 8,000 pixels some publishers send.
        val request = ImageRequest.Builder(app)
            .data(address)
            .size(PHOTO_SIZE)
            .precision(Precision.INEXACT) // Never larger than it is.
            .allowHardware(false)
            .build()
        return (images.execute(request) as? SuccessResult)?.let { ReaderPhoto.Ready(it.image.toBitmap()) }
    }

    /**
     * The photo for the web page, or null when there is none. Waits for one that is still loading, so it is called
     * only from the web view's own background thread. It is made from the picture the app has already read: the
     * photo library doesn't always keep a file, for one when a list asks for the same photo at the same moment.
     */
    fun photoBytes(): ByteArray? {
        val ready = runBlocking { photo.first { it != ReaderPhoto.Loading } } as? ReaderPhoto.Ready ?: return null
        val format = when {
            !ready.bitmap.hasAlpha() -> Bitmap.CompressFormat.JPEG
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> Bitmap.CompressFormat.WEBP_LOSSY
            else -> @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
        }
        return ByteArrayOutputStream().also { ready.bitmap.compress(format, 90, it) }.toByteArray()
    }

    private companion object {
        const val PHOTO_SIZE = 1600
        const val COUNTED = "counted"
    }
}
