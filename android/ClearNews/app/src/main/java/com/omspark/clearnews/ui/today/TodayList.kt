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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.omspark.clearnews.model.Article
import com.omspark.clearnews.model.ReaderTarget
import com.omspark.clearnews.theme.LocalNewsColors
import com.omspark.clearnews.ui.common.rememberNow
import com.omspark.clearnews.ui.story.StoryRow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date

/** A readable column on a tablet, as on the website and the iPad. */
val READING_WIDTH = 700.dp

/**
 * Today: the server's hourly edition as numbered rows, then a finish line. The server picks and orders the
 * stories; every headline is the publisher's own (docs/android-spec.md section 7).
 */
@Composable
fun TodayList(stories: List<Article>, briefAt: Instant, onOpen: (ReaderTarget) -> Unit) {
    val now by rememberNow()
    val column = Modifier
        .widthIn(max = READING_WIDTH)
        .fillMaxWidth()
    LazyColumn(
        state = rememberLazyListState(),
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
        item(key = "header") { Header(stories.size, briefAt, now, column) }
        itemsIndexed(stories, key = { _, story -> story.url }) { index, story ->
            Column(column) {
                HorizontalDivider()
                StoryRow(story, now, onOpen, number = index + 1)
            }
        }
        item(key = "end") { CaughtUp(briefAt, now, column) }
    }
}

@Composable
private fun Header(stories: Int, briefAt: Instant, now: Instant, modifier: Modifier) {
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
                longDate(now),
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
    val clock = remember(context, LocalConfiguration.current) { DateFormat.getTimeFormat(context) }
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
            TodayText.nextEdition(briefAt, now) { clock.format(Date.from(it)) },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(bottom = 24.dp),
        )
    }
}

/** "Monday, December 28", in the phone's language and order. */
@Composable
private fun longDate(now: Instant): String {
    val locale = LocalConfiguration.current.locales[0]
    val format = remember(locale) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEMMMMd"), locale)
    }
    return format.format(now.atZone(ZoneId.systemDefault()))
}
