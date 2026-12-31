package com.omspark.clearnews.ui.story

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.omspark.clearnews.model.Article
import com.omspark.clearnews.model.ReaderTarget
import com.omspark.clearnews.model.StoryPlace
import com.omspark.clearnews.model.asTarget
import com.omspark.clearnews.util.relativeTime
import java.time.Instant

/** One story in Today or in a topic section: headline, outlet and time, marks, other outlets, photo. */
@Composable
fun StoryRow(
    article: Article,
    now: Instant,
    onOpen: (ReaderTarget) -> Unit,
    /** Where the row is, for the counts. */
    place: StoryPlace,
    modifier: Modifier = Modifier,
    number: Int? = null,
    isNew: Boolean = false,
    photo: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    fun open() {
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        onOpen(article.asTarget(place))
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (number != null) {
            Text(
                text = "$number",
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .widthIn(min = with(LocalDensity.current) { 20.sp.toDp() })
                    // The list already reads in order.
                    .clearAndSetSemantics {},
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClickLabel = "Open in reader view", onClick = ::open)
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = article.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    // At the largest text sizes three lines would cut most headlines.
                    maxLines = if (LocalDensity.current.fontScale > 1.3f) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    SmallText(article.sourceName, weight = FontWeight.Medium)
                    article.publishedAt?.let { SmallText(relativeTime(it, now)) }
                    if (isNew) NewMark()
                }
                BalanceMarks(article)
            }
            CoverageList(article, place, onOpen)
        }
        if (photo && article.imageUrl != null) Thumb(article.imageUrl, onClick = ::open)
    }
}

@Composable
fun SmallText(text: String, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.Normal) = Text(
    text = text,
    style = MaterialTheme.typography.bodySmall,
    fontWeight = weight,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = modifier,
)

/** A small square photo. It disappears if it can't load. TalkBack skips it: the headline opens the same story. */
@Composable
private fun Thumb(url: String, onClick: () -> Unit) {
    // Not kept: after a weak connection the photo is tried again the next time the row shows.
    var failed by remember(url) { mutableStateOf(false) }
    if (failed) return
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        onError = { failed = true },
        modifier = Modifier
            .padding(top = 4.dp)
            .size(64.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            // Before clickable, or the photo stays a button without a name.
            .clearAndSetSemantics {}
            .focusProperties { canFocus = false }
            .clickable(onClick = onClick),
    )
}
