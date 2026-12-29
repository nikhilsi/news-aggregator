package com.omspark.clearnews.reader

import com.omspark.clearnews.NOON
import com.omspark.clearnews.model.ReaderContent
import com.omspark.clearnews.model.ReaderTarget
import com.omspark.clearnews.ui.reader.PageColors
import com.omspark.clearnews.ui.reader.ReaderFailure
import com.omspark.clearnews.ui.reader.ReaderHeader
import com.omspark.clearnews.ui.reader.ReaderHtml
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The reader's words and its page (docs/android-spec.md section 8). */
class ReaderTest {
    private val target = ReaderTarget(
        "https://www.example.com/story", "The list's headline", "List Outlet", "https://example.com/p.jpg", NOON.minusSeconds(7200),
    )
    private val answer = ReaderContent(
        status = "ok", url = target.url, title = "The page's headline", author = "A. Writer", contentHtml = "<p>Text.</p>",
        wordCount = 1256, sourceName = "Page Outlet", publishedAt = NOON.minusSeconds(3600),
    )
    private val colors = PageColors("#111111", "#e5e5e5", "#9ca3af", "#60a5fa", "#374151", "#1f2937")

    private fun page(header: ReaderHeader = ReaderHeader.of(target, answer, NOON), content: String = "<p>Text.</p>", photo: Boolean = true, scale: Float = 1f) =
        ReaderHtml.page(header, content, photo, colors, scale)

    @Test
    fun `before the answer the list's words show`() {
        val header = ReaderHeader.of(target, null, NOON)
        assertEquals("The list's headline", header.title)
        assertEquals("List Outlet · 2h ago", header.line)
    }

    @Test
    fun `the answer's words win`() {
        val header = ReaderHeader.of(target, answer, NOON)
        assertEquals("The page's headline", header.title)
        assertEquals("Page Outlet · A. Writer · 1h ago · 6 min read", header.line)
    }

    @Test
    fun `an answer that knows little falls back to the list, then to the site`() {
        val bare = ReaderContent(status = "ok", url = target.url, contentHtml = "<p>x</p>")
        assertEquals("The list's headline", ReaderHeader.of(target, bare, NOON).title)
        assertEquals("List Outlet · 2h ago", ReaderHeader.of(target, bare, NOON).line)
        val alert = ReaderTarget("https://www.example.com/story")
        assertNull(ReaderHeader.of(alert, null, NOON).title)
        assertEquals("example.com", ReaderHeader.of(alert, null, NOON).outlet)
        assertEquals("example.com", ReaderHeader.of(alert, bare, NOON).title)
        assertEquals("my_site.example.com", ReaderHeader.of(ReaderTarget("https://my_site.example.com/a|b?q=100%"), null, NOON).outlet)
    }

    @Test
    fun `each reason has its message, and a video its button`() {
        assertEquals("Fox News doesn't allow reader view.", ReaderFailure.message("forbidden", "Fox News"))
        assertEquals("Fox News took too long to respond.", ReaderFailure.message("timeout", "Fox News"))
        assertEquals("This is a video, not an article.", ReaderFailure.message("video", "Fox News"))
        assertEquals("We couldn't find the article text on this page.", ReaderFailure.message("extraction_empty", "Fox News"))
        for (other in listOf("error", null, "new_reason")) {
            assertEquals("This article couldn't be loaded in reader view.", ReaderFailure.message(other, "Fox News"))
            assertEquals("Read on Fox News", ReaderFailure.button(other, "Fox News"))
        }
        assertEquals("Watch on Fox News", ReaderFailure.button("video", "Fox News"))
    }

    @Test
    fun `words from outside can't become markup`() {
        val header = ReaderHeader("<img src=x onerror=alert(1)> & \"q\" 'a'", "O", "<b>O</b>")
        val html = page(header)
        assertFalse(html.contains("<img src=x"))
        assertFalse(html.contains("<b>O</b>"))
        assertTrue(html.contains("<h1>&lt;img src=x onerror=alert(1)&gt; &amp; &quot;q&quot; &#39;a&#39;</h1>"))
    }

    @Test
    fun `the page refuses scripts, frames and forms`() {
        val policy = Regex("Content-Security-Policy\" content=\"([^\"]+)\"").find(page())!!.groupValues[1]
        assertEquals("default-src 'none'; img-src https: data:; style-src 'unsafe-inline'; form-action 'none'; base-uri 'none'", policy)
        assertFalse(page().contains("<script"))
        assertTrue(page().contains("name=\"referrer\" content=\"no-referrer\""))
    }

    @Test
    fun `zoom is allowed, the photo is optional, the colors and size are the app's`() {
        assertFalse(page().contains("maximum-scale"))
        assertTrue(page().contains("<img class=\"top\" src=\"${ReaderHtml.TOP_PHOTO}\" alt=\"\">"))
        assertFalse(page(photo = false).contains("<img class=\"top\""))
        assertTrue(page().contains("background: #111111"))
        assertFalse(page().contains("prefers-color-scheme"))
        assertTrue(page(scale = 1.3f).contains("font-size: 22px; line-height: 1.7"))
    }
}
