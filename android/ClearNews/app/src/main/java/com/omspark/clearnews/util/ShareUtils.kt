package com.omspark.clearnews.util

import android.content.Context
import android.content.Intent
import com.omspark.clearnews.model.ReaderTarget
import java.net.URLEncoder
import java.time.Instant

fun shareArticle(context: Context, story: ReaderTarget) {
    val readerUrl = "https://getclearnews.com/article?url=${URLEncoder.encode(story.url, "UTF-8")}"
    val meta = listOfNotNull(
        story.outlet,
        story.publishedAt?.let { relativeTime(it, Instant.now()) },
    ).joinToString(" · ")

    val shareText = listOfNotNull(story.title, meta.ifEmpty { null }, "", readerUrl).joinToString("\n")

    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        putExtra(Intent.EXTRA_TEXT, shareText)
        putExtra(Intent.EXTRA_SUBJECT, story.title)
        type = "text/plain"
    }
    context.startActivity(Intent.createChooser(sendIntent, "Share article"))
}
