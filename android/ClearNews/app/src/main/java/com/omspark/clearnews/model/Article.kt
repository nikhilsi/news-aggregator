package com.omspark.clearnews.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant

/** A story in a list. Field names are the server's (docs/cloudflare-architecture.md section 3). */
@Serializable
data class Article(
    val title: String,
    val summary: String? = null,
    val url: String,
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("source_name") val sourceName: String,
    /** The tab its outlet belongs to. */
    val category: String? = null,
    @SerialName("published_at") @Serializable(with = InstantOrNull::class) val publishedAt: Instant? = null,
    /** The server's labels, main topic first. */
    @Serializable(with = TopicsOrNull::class) val topics: List<String>? = null,
    /** Other outlets' articles about the same story. */
    @Serializable(with = CoverageOrNull::class) val coverage: List<Coverage>? = null,
) {
    /** Mainly about US politics: the stories that get the Fox and NPR marks. */
    val isUsPolitics: Boolean get() = topics?.firstOrNull() == "us_politics"

    /** The main topic, or the tab when the server hasn't labeled it. For the counts. */
    val mainTopic: String? get() = topics?.firstOrNull() ?: category
}

/** Another outlet's headline for the same story. */
@Serializable
data class Coverage(
    @SerialName("source_name") val sourceName: String,
    val title: String,
    val url: String,
)

@Serializable
data class Pagination(
    val page: Int,
    @SerialName("total_pages") val totalPages: Int,
)

/** One page of a tab or a search. */
@Serializable
data class StoryPage(
    val articles: List<Article>,
    val pagination: Pagination,
    /** False only while the server has no feed yet; the list is then empty. */
    val complete: Boolean? = null,
    /** When Today's edition was built. Null on other tabs, in a search, and while the server has no edition. */
    @SerialName("brief_at") @Serializable(with = InstantOrNull::class) val briefAt: Instant? = null,
) {
    val hasNext: Boolean get() = pagination.page < pagination.totalPages
}
