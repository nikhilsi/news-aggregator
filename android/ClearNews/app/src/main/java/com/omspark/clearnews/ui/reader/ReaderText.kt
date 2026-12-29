package com.omspark.clearnews.ui.reader

import com.omspark.clearnews.model.ReaderContent
import com.omspark.clearnews.model.ReaderTarget
import com.omspark.clearnews.util.relativeTime
import java.time.Instant

/** The headline, the outlet and the line under them. What the server's answer knows wins over what the list knew. */
data class ReaderHeader(val title: String?, val outlet: String, val line: String) {
    companion object {
        fun of(target: ReaderTarget, answer: ReaderContent?, now: Instant): ReaderHeader {
            val site = siteName(target.url)
            val outlet = answer?.sourceName ?: target.outlet ?: site
            val parts = listOfNotNull(
                outlet,
                answer?.author,
                (answer?.publishedAt ?: target.publishedAt)?.let { relativeTime(it, now) },
                answer?.readMinutes?.takeIf { it > 0 }?.let { "$it min read" },
            )
            // From a tapped alert only the address is known until the server answers.
            val title = answer?.title ?: target.title ?: site.takeIf { answer != null }
            return ReaderHeader(title, outlet, parts.joinToString(" · "))
        }

        private fun siteName(url: String): String =
            url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#').removePrefix("www.")
    }
}

/** What to say when the reader can't show the story, by the server's reason, as on the iPhone and the website. */
object ReaderFailure {
    fun message(reason: String?, outlet: String) = when (reason) {
        "forbidden" -> "$outlet doesn't allow reader view."
        "timeout" -> "$outlet took too long to respond."
        "video" -> "This is a video, not an article."
        "extraction_empty" -> "We couldn't find the article text on this page."
        else -> "This article couldn't be loaded in reader view."
    }

    fun button(reason: String?, outlet: String) = if (reason == "video") "Watch on $outlet" else "Read on $outlet"
}
