package com.omspark.clearnews.data

import com.omspark.clearnews.BuildConfig
import com.omspark.clearnews.alerts.SignUp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** What the app sends and how each failure reads. The network is replaced inside OkHttp. */
class HttpStoryApiTest {
    private lateinit var sent: Request

    private fun api(answer: (Interceptor.Chain) -> Response) =
        HttpStoryApi(OkHttpClient.Builder().addInterceptor { sent = it.request(); answer(it) }.build())

    private fun answer(code: Int, body: String) = api { chain ->
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_2).code(code).message("")
            .body(body.toResponseBody("application/json".toMediaType())).build()
    }

    private val empty = """{"articles":[],"pagination":{"page":1,"total_pages":1},"complete":true}"""

    private fun failure(api: HttpStoryApi): String = runBlocking {
        try {
            api.stories("all", "", 1)
            fail("expected a failure")
            ""
        } catch (e: StoryApiException) {
            e.message
        }
    }

    @Test
    fun `Today sends no category, and every request names the app`() = runBlocking {
        answer(200, empty).stories("all", "", 1)
        assertEquals("https://getclearnews.com/api/v1/articles?page=1&per_page=20", sent.url.toString())
        assertEquals("ClearNewsAndroid/${BuildConfig.VERSION_NAME}", sent.header("User-Agent"))
    }

    @Test
    fun `a tab, a search and a refresh are sent`() = runBlocking {
        answer(200, empty).stories("ai", "r&d 50%", 2, refresh = true)
        assertEquals("ai", sent.url.queryParameter("category"))
        assertEquals("r&d 50%", sent.url.queryParameter("search"))
        assertEquals("2", sent.url.queryParameter("page"))
        assertEquals("true", sent.url.queryParameter("refresh"))
    }

    @Test
    fun `an article's address reaches the reader whole`() = runBlocking {
        val url = "https://example.com/a?b=1&c=d%20e#f"
        answer(200, """{"status":"failed","url":"x","reason":"error"}""").reader(url)
        assertEquals(url, sent.url.queryParameter("url"))
        assertNull(sent.url.queryParameter("c"))
    }

    @Test
    fun `a sign-up sends the whole state in the server's words`() = runBlocking {
        fun body() = Buffer().also { sent.body!!.writeTo(it) }.readUtf8()
        val api = answer(204, "")
        api.signUp(SignUp("aB3_-phone", "Asia/Kolkata", morning = 6 * 60 + 5, breaking = true))
        assertEquals("POST https://getclearnews.com/api/v1/notifications", "${sent.method} ${sent.url}")
        assertEquals("application/json", sent.body!!.contentType().toString().substringBefore(';'))
        assertEquals("""{"platform":"android","token":"aB3_-phone","tz":"Asia/Kolkata","morning":"06:05","breaking":true}""", body())
        // Off is said, not left out.
        api.signUp(SignUp("aB3_-phone", "UTC", morning = null, breaking = false))
        assertEquals("""{"platform":"android","token":"aB3_-phone","tz":"UTC","morning":null,"breaking":false}""", body())
    }

    @Test
    fun `a sign-up the server refuses is a failure`() = runBlocking {
        for (code in listOf(422, 429, 503)) {
            val refused = runCatching { answer(code, """{"detail":"no"}""").signUp(SignUp("x", "UTC", 420, false)) }
            assertTrue("$code", refused.exceptionOrNull() is StoryApiException)
        }
    }

    @Test
    fun `failures read as on iPhone`() {
        assertEquals("No internet connection", failure(api { throw UnknownHostException("getclearnews.com") }))
        assertEquals(
            "No internet connection",
            failure(api { throw ConnectException("failed to connect: connect failed: ENETUNREACH (Network is unreachable)") }),
        )
        assertEquals("No internet connection", failure(api { throw NoRouteToHostException("No route to host") }))
        assertEquals("Request timed out", failure(api { throw SocketTimeoutException("timeout") }))
        // The limit on a whole request, as OkHttp reports it.
        assertEquals("Request timed out", failure(api { throw InterruptedIOException("timeout") }))
        assertEquals("Network error: reset", failure(api { throw IOException("reset") }))
        assertEquals("Too Many Requests", failure(answer(429, """{"detail":"Too Many Requests"}""")))
        assertEquals("Server error (422)", failure(answer(422, """{"detail":[{"type":"missing"}]}""")))
        assertEquals("Server error (502)", failure(answer(502, "<html>")))
        assertEquals("Failed to process server response", failure(answer(200, "<html>")))
        assertEquals("Failed to process server response", failure(answer(200, """{"articles":[{}]}""")))
    }

    @Test
    fun `canceling stops the request on the network`() = runBlocking {
        val started = CountDownLatch(1)
        val stopped = CountDownLatch(1)
        val api = api { chain ->
            started.countDown()
            while (!chain.call().isCanceled()) Thread.sleep(5)
            stopped.countDown()
            throw IOException("Canceled")
        }
        val load = launch(Dispatchers.IO) { api.stories("all", "", 1) }
        assertTrue(started.await(5, TimeUnit.SECONDS))
        load.cancelAndJoin()
        assertTrue(stopped.await(5, TimeUnit.SECONDS))
    }
}
