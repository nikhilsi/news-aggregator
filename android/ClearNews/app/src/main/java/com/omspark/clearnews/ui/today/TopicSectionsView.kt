package com.omspark.clearnews.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omspark.clearnews.feed.TopicSection
import com.omspark.clearnews.feed.isNew
import com.omspark.clearnews.model.ReaderTarget
import com.omspark.clearnews.model.StoryPlace
import com.omspark.clearnews.model.TODAY
import com.omspark.clearnews.ui.story.StoryRow
import java.time.Instant

/** "Your topics" below the finish line: a few stories from each topic the reader picked. */
fun LazyListScope.topicSections(
    sections: List<TopicSection>,
    now: Instant,
    newSince: Instant?,
    column: Modifier,
    onOpen: (ReaderTarget) -> Unit,
    onSeeAll: (String) -> Unit,
    onEdit: () -> Unit,
) {
    item(key = "topics") {
        SplitRow(
            modifier = column,
            start = {
                Text(
                    "Your topics",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { heading() },
                )
            },
            end = { TextButton(onClick = onEdit) { Text("Edit topics") } },
        )
    }
    if (sections.isEmpty()) {
        item(key = "no topics") { Quiet("No topics picked. Use Edit topics to add sections here.", column) }
    }
    for (section in sections) {
        item(key = "topic ${section.id}") {
            Column(column.padding(top = 16.dp)) {
                SplitRow(
                    start = {
                        Text(
                            section.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.semantics { heading() },
                        )
                    },
                    end = {
                        TextButton(
                            onClick = { onSeeAll(section.id) },
                            modifier = Modifier.semantics { contentDescription = "See all in ${section.name}" },
                        ) { Text("See all") }
                    },
                )
                HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.onBackground)
            }
        }
        val stories = section.stories
        when {
            section.failed -> item(key = "failed ${section.id}") { Quiet("Could not load ${section.name}.", column) }
            stories == null -> item(key = "loading ${section.id}") { Placeholder(column) }
            stories.isEmpty() -> item(key = "empty ${section.id}") { Quiet("Nothing beyond what Today shows.", column) }
            else -> itemsIndexed(stories, key = { index, story -> "${section.id} $index ${story.url}" }) { index, story ->
                Column(column) {
                    if (index > 0) HorizontalDivider()
                    val place = StoryPlace(StoryPlace.TOPICS, section.id, index + 1, TODAY)
                    StoryRow(story, now, onOpen, place, isNew = isNew(story.publishedAt, newSince), photo = false)
                }
            }
        }
    }
}

/** A title at one side and a button at the other. */
@Composable
private fun SplitRow(modifier: Modifier = Modifier, start: @Composable () -> Unit, end: @Composable () -> Unit) = Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.weight(1f)) { start() }
    end()
}

@Composable
private fun Quiet(text: String, modifier: Modifier) = Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = modifier.padding(vertical = 12.dp),
)

@Composable
private fun Placeholder(modifier: Modifier) = Column(
    modifier
        .padding(vertical = 12.dp)
        .semantics { contentDescription = "Loading" },
    verticalArrangement = Arrangement.spacedBy(16.dp),
) {
    repeat(3) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((share, height) in listOf(0.9f to 14.dp, 0.35f to 10.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth(share)
                        .height(height)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                )
            }
        }
    }
}
