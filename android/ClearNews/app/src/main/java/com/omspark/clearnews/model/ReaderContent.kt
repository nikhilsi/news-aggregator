package com.omspark.clearnews.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant

/** The reader's answer for one article. `reason` says why a failed one failed (docs/android-spec.md section 8). */
@Serializable
data class ReaderContent(
    val status: String,
    val url: String,
    val title: String? = null,
    val author: String? = null,
    @SerialName("content_html") val contentHtml: String? = null,
    @SerialName("word_count") val wordCount: Int? = null,
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("source_name") val sourceName: String? = null,
    @SerialName("published_at") @Serializable(with = InstantOrNull::class) val publishedAt: Instant? = null,
    val reason: String? = null,
) {
    val isOk: Boolean get() = status == "ok"
    val isFailed: Boolean get() = status == "failed"

    /** Minutes to read, as the iPhone app counts them: 200 words a minute, rounded down, at least 1. */
    val readMinutes: Int get() = wordCount?.let { maxOf(1, it / 200) } ?: 0
}
