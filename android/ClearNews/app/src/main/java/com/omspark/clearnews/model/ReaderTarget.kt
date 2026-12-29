package com.omspark.clearnews.model

import java.time.Instant

/**
 * What the reader opens, with what is known before its text arrives: a story from a list, another outlet's headline
 * (no photo or date), or only an address from a tapped alert.
 */
data class ReaderTarget(
    val url: String,
    val title: String? = null,
    val outlet: String? = null,
    val imageUrl: String? = null,
    val publishedAt: Instant? = null,
)

fun Article.asTarget() = ReaderTarget(url, title, sourceName, imageUrl, publishedAt)

fun Coverage.asTarget() = ReaderTarget(url, title, sourceName)
