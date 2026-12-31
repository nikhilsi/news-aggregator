package com.omspark.clearnews.ui.today

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.omspark.clearnews.feed.TopicSection
import com.omspark.clearnews.feed.isNew
import com.omspark.clearnews.model.Article
import com.omspark.clearnews.model.ReaderTarget
import com.omspark.clearnews.model.StoryPlace
import com.omspark.clearnews.model.TODAY
import com.omspark.clearnews.theme.LocalNewsColors
import com.omspark.clearnews.ui.common.rememberNow
import com.omspark.clearnews.ui.story.StoryRow
import kotlinx.coroutines.flow.filterNotNull
import java.time.Instant
import java.util.Date

/** A readable column on a tablet, as on the website and the iPad. */
val READING_WIDTH = 700.dp

/**
 * Today: the server's hourly edition as numbered rows, then a finish line. The server picks and orders the
 * stories; every headline is the publisher's own (docs/android-spec.md section 7).
 */
@Composable
fun TodayList(
    stories: List<Article>,
    briefAt: Instant,
    /** Null while the tabs aren't known; the topics then have no names to show. */
    sections: List<TopicSection>?,
    newSince: Instant?,
    onOpen: (ReaderTarget) -> Unit,
    onSeeAll: (String) -> Unit,
    onEditTopics: () -> Unit,
    onCaughtUp: () -> Unit,
    /** The one-time offer of the morning edition. */
    offer: @Composable (Modifier) -> Unit,
) {
    val now by rememberNow()
    val currentOnCaughtUp by rememberUpdatedState(onCaughtUp)
    val column = Modifier
        .widthIn(max = READING_WIDTH)
        .fillMaxWidth()
    val list = rememberLazyListState()
    val finishLine = stories.size + 1
    // Again with each new edition, so a return visit counts too.
    LaunchedEffect(briefAt, finishLine) {
        var first = true
        snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.let { it.index >= finishLine } }
            .filterNotNull()
            .collect { reached ->
                // There from the start, in a list that is scrolled down: the last visit left it there, not this
                // reader. It counts once they have been away from it.
                val leftThere = first && reached && list.canScrollBackward
                first = false
                if (reached && !leftThere) currentOnCaughtUp()
            }
    }
    LazyColumn(
        state = list,
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
        item(key = "header") { Header(stories.size, stories.count { isNew(it.publishedAt, newSince) }, briefAt, now, column) }
        // By position as well: a new edition must not carry the screen along with a story that moved down.
        itemsIndexed(stories, key = { index, story -> "$index ${story.url}" }) { index, story ->
            Column(column) {
                HorizontalDivider()
                val place = StoryPlace(StoryPlace.TODAY_LIST, story.mainTopic, index + 1, TODAY)
                StoryRow(story, now, onOpen, place, number = index + 1, isNew = isNew(story.publishedAt, newSince))
            }
        }
        item(key = "end") { CaughtUp(briefAt, now, column) }
        item(key = "offer") { offer(column) }
        if (sections != null) topicSections(sections, now, newSince, column, onOpen, onSeeAll, onEditTopics)
    }
}

@Composable
private fun Header(stories: Int, fresh: Int, briefAt: Instant, now: Instant, modifier: Modifier) {
    Column(
        modifier = modifier
            .padding(bottom = 12.dp)
            .semantics(mergeDescendants = true) { heading() },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column {
            Text(
                "Today",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                TodayText.date(now),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val colors = MaterialTheme.colorScheme
            Chip(TodayText.count(stories), colors.primaryContainer, colors.onPrimaryContainer, FontWeight.SemiBold)
            Chip(TodayText.updated(briefAt, now), colors.surfaceContainerHighest, colors.onSurface)
            if (fresh > 0) {
                val news = LocalNewsColors.current
                Chip("$fresh new since your last visit", news.newMark, news.onNewMark, FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Chip(text: String, background: Color, color: Color, weight: FontWeight = FontWeight.Normal) = Text(
    text = text,
    style = MaterialTheme.typography.bodySmall,
    fontWeight = weight,
    color = color,
    modifier = Modifier
        .background(background, CircleShape)
        .padding(horizontal = 10.dp, vertical = 4.dp),
)

@Composable
private fun CaughtUp(briefAt: Instant, now: Instant, modifier: Modifier) {
    val context = LocalContext.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.semantics(mergeDescendants = true) {},
    ) {
        HorizontalDivider()
        Text(
            "You're all caught up.",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = LocalNewsColors.current.caughtUp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 24.dp),
        )
        Text(
            // Made each time: the phone's time zone and its 12 or 24 hours can change while the app is open.
            TodayText.nextEdition(briefAt, now) { DateFormat.getTimeFormat(context).format(Date.from(it)) },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(bottom = 24.dp),
        )
    }
}
