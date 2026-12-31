package com.omspark.clearnews.data

import com.omspark.clearnews.model.Category
import com.omspark.clearnews.model.ReaderContent
import com.omspark.clearnews.model.StoryPage

/** The server calls the app makes. Every failure is a [StoryApiException] whose message can be shown as it is. */
interface StoryApi {
    suspend fun stories(tab: String, search: String, page: Int, refresh: Boolean = false, perPage: Int = 20): StoryPage

    suspend fun tabs(): List<Category>

    suspend fun reader(url: String): ReaderContent
}

class StoryApiException(override val message: String) : Exception(message) {
    companion object {
        const val TIMED_OUT = "Request timed out"
    }
}
