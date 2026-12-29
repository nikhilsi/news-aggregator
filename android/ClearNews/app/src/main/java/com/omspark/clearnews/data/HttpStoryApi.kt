package com.omspark.clearnews.data

import com.omspark.clearnews.BuildConfig
import com.omspark.clearnews.model.Category
import com.omspark.clearnews.model.ReaderContent
import com.omspark.clearnews.model.StoryPage
import com.omspark.clearnews.model.TODAY
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.io.InterruptedIOException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * getclearnews.com over HTTP. Canceling the coroutine cancels the request on the network. Answers are not cached:
 * a cached page can be older than one already refreshed, and pages would mix (docs/android-spec.md 6.11).
 */
class HttpStoryApi(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build(),
) : StoryApi {
    override suspend fun stories(tab: String, search: String, page: Int, refresh: Boolean, perPage: Int): StoryPage =
        get(
            url("articles") {
                if (tab != TODAY) addQueryParameter("category", tab)
                if (search.isNotEmpty()) addQueryParameter("search", search)
                addQueryParameter("page", page.toString())
                addQueryParameter("per_page", perPage.toString())
                if (refresh) addQueryParameter("refresh", "true")
            },
        )

    override suspend fun tabs(): List<Category> = get(url("categories"))

    override suspend fun reader(url: String): ReaderContent =
        get(url("articles/reader") { addQueryParameter("url", url) })

    private fun url(path: String, query: HttpUrl.Builder.() -> Unit = {}): HttpUrl =
        "$BASE_URL/api/v1/$path".toHttpUrl().newBuilder().apply(query).build()

    private suspend inline fun <reified T> get(url: HttpUrl): T {
        val (code, body) = fetch(Request.Builder().url(url).header("User-Agent", USER_AGENT).build())
        return withContext(Dispatchers.Default) {
            if (code !in 200..299) {
                val detail = runCatching { json.decodeFromString<ErrorDetail>(body).detail }.getOrNull()
                throw StoryApiException(detail ?: "Server error ($code)")
            }
            try {
                json.decodeFromString<T>(body)
            } catch (_: IllegalArgumentException) {
                throw StoryApiException("Failed to process server response")
            }
        }
    }

    /** The status and the body, read on OkHttp's own thread. */
    private suspend fun fetch(request: Request): Pair<Int, String> = suspendCancellableCoroutine { waiting ->
        val call = client.newCall(request)
        waiting.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onResponse(call: Call, response: Response) {
                try {
                    waiting.resume(response.use { it.code to it.body.string() })
                } catch (e: IOException) {
                    onFailure(call, e)
                }
            }

            override fun onFailure(call: Call, e: IOException) {
                waiting.resumeWithException(
                    StoryApiException(
                        when {
                            e is UnknownHostException || e is NoRouteToHostException || e.isUnreachable() ->
                                "No internet connection"
                            e is InterruptedIOException -> "Request timed out"
                            else -> "Network error: ${e.message}"
                        },
                    ),
                )
            }
        })
    }

    /** Android's word for no network when the server's address is still remembered. */
    private fun Throwable.isUnreachable(): Boolean =
        generateSequence(this) { it.cause }.take(5).any { it.message?.contains("ENETUNREACH") == true }

    /** The server's own message. On a bad request it is a list and not a sentence, so the status shows instead. */
    @Serializable
    private data class ErrorDetail(val detail: String)

    internal companion object {
        /** The server adds fields over time; the app skips the ones it doesn't know. */
        val json = Json { ignoreUnknownKeys = true }

        private const val BASE_URL = "https://getclearnews.com"

        /** Tells the Android app apart in the server's logs. */
        private const val USER_AGENT = "ClearNewsAndroid/${BuildConfig.VERSION_NAME}"
    }
}
