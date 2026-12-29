package com.omspark.clearnews.ui.reader

import android.graphics.Typeface
import android.text.Spanned
import android.text.style.BulletSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.URLSpan
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.core.text.HtmlCompat
import com.omspark.clearnews.util.openLink

/**
 * The story as the app's own text, for readers who use TalkBack. Android's browser often hides a whole page from it:
 * in 3 or 4 of 10 openings with version 145, and always with Android 8's own (December 2026). Pictures inside the
 * story are left out.
 */
@Composable
fun SpokenStory(html: String, fontScale: Float) {
    val context = LocalContext.current
    val link = MaterialTheme.colorScheme.primary
    val blocks = remember(html, link) {
        storyBlocks(html, TextLinkStyles(SpanStyle(color = link))) { url ->
            val scheme = url.toUri().scheme?.lowercase()
            if (scheme == "http" || scheme == "https") openLink(context, url)
        }
    }
    val body = MaterialTheme.typography.bodyLarge.copy(fontSize = (17 * fontScale).sp, lineHeight = (28 * fontScale).sp)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        for (block in blocks) {
            Text(
                text = block.text,
                style = if (block.isHeading) body.copy(fontWeight = FontWeight.Bold) else body,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = if (block.isHeading) Modifier.semantics { heading() } else Modifier,
            )
        }
    }
}

/** A paragraph, a heading, a line of a list or a row of a table. */
data class StoryBlock(val text: AnnotatedString, val isHeading: Boolean)

fun storyBlocks(html: String, linkStyles: TextLinkStyles, onLink: (String) -> Unit): List<StoryBlock> {
    // Android's reader of HTML knows no tables: a row becomes a line, with commas between its cells.
    val lines = html
        .replace(Regex("</t[dh]>\\s*</tr>", RegexOption.IGNORE_CASE), "<br>")
        .replace(Regex("</t[dh]>", RegexOption.IGNORE_CASE), ", ")
        .replace(Regex("</(caption|figcaption|dt|dd)>", RegexOption.IGNORE_CASE), "<br>")
    val text = HtmlCompat.fromHtml(lines, HtmlCompat.FROM_HTML_MODE_LEGACY)
    val blocks = mutableListOf<StoryBlock>()
    var from = 0
    while (from < text.length) {
        val to = text.indexOf('\n', from).let { if (it < 0) text.length else it }
        block(text, from, to, linkStyles, onLink)?.let(blocks::add)
        from = to + 1
    }
    return blocks
}

private fun block(text: Spanned, from: Int, to: Int, linkStyles: TextLinkStyles, onLink: (String) -> Unit): StoryBlock? {
    // U+FFFC stands for a picture.
    fun empty(at: Int) = text[at].isWhitespace() || text[at] == '\u00A0' || text[at] == '\uFFFC'
    var start = from
    var end = to
    while (start < end && empty(start)) start++
    while (end > start && empty(end - 1)) end--
    if (start == end) return null

    val bold = text.getSpans(start, end, StyleSpan::class.java)
        .any { it.style == Typeface.BOLD && text.getSpanStart(it) <= start && text.getSpanEnd(it) >= end }
    val sized = text.getSpans(start, end, RelativeSizeSpan::class.java).isNotEmpty()
    val annotated = buildAnnotatedString {
        if (text.getSpans(start, end, BulletSpan::class.java).isNotEmpty()) append("• ")
        var at = start
        for (span in text.getSpans(start, end, URLSpan::class.java).sortedBy(text::getSpanStart)) {
            val first = text.getSpanStart(span).coerceAtLeast(at)
            val last = text.getSpanEnd(span).coerceAtMost(end)
            if (last <= first) continue
            append(text.substring(at, first))
            withLink(LinkAnnotation.Url(span.url, linkStyles) { onLink(span.url) }) { append(text.substring(first, last)) }
            at = last
        }
        append(text.substring(at, end))
    }
    return StoryBlock(annotated, isHeading = bold && sized)
}
