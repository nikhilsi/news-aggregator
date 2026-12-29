package com.omspark.clearnews.util

import android.content.Context
import android.content.Intent
import com.omspark.clearnews.model.Article
import java.net.URLEncoder
import java.time.Instant

fun shareArticle(context: Context, article: Article) {
    val readerUrl = "https://getclearnews.com/article?url=${URLEncoder.encode(article.url, "UTF-8")}"
    val meta = listOfNotNull(
        article.sourceName,
        article.publishedAt?.let { relativeTime(it, Instant.now()) },
    ).joinToString(" · ")

    val shareText = "${article.title}\n$meta\n\n$readerUrl"

    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        putExtra(Intent.EXTRA_TEXT, shareText)
        putExtra(Intent.EXTRA_SUBJECT, article.title)
        type = "text/plain"
    }
    context.startActivity(Intent.createChooser(sendIntent, "Share article"))
}
