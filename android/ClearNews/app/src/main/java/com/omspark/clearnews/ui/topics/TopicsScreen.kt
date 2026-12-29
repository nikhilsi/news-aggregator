package com.omspark.clearnews.ui.topics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omspark.clearnews.feed.TopicSections
import com.omspark.clearnews.model.Category
import com.omspark.clearnews.state.AppSettings
import com.omspark.clearnews.ui.today.READING_WIDTH

/** Which topics show under Today, and their order. Every change is kept at once. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicsScreen(settings: AppSettings, tabs: List<Category>, onBack: () -> Unit) {
    val picked by settings.topics.collectAsStateWithLifecycle()
    val names = tabs.associate { it.id to it.name }
    val chosen = TopicSections.known(picked, tabs)
    val others = TopicSections.available(tabs).filter { it.id !in chosen }

    fun move(index: Int, by: Int) =
        settings.setTopics(chosen.toMutableList().apply { add(index + by, removeAt(index)) })

    val place = rememberLazyListState()

    fun pick(id: String, on: Boolean) {
        // The screen stays where it is. By itself the list would follow its first row to where that row went.
        place.requestScrollToItem(place.firstVisibleItemIndex, place.firstVisibleItemScrollOffset)
        settings.setTopics(if (on) chosen + id else chosen - id)
    }

    val column = Modifier
        .widthIn(max = READING_WIDTH)
        .fillMaxWidth()

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        TopAppBar(
            title = { Text("Edit topics") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
        LazyColumn(
            state = place,
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = WindowInsets.safeDrawing
                .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                .asPaddingValues(),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "about") {
                Text(
                    "Pick the sections shown under Today and their order.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = column.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            // One list, so a row that is ticked moves and stays the same row, with TalkBack's place on it.
            itemsIndexed(chosen + others.map { it.id }, key = { _, id -> id }) { index, id ->
                val name = names.getValue(id)
                val isPicked = index < chosen.size
                Column(column.animateItem()) {
                    if (index == chosen.size && index > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    TopicRow(name, isPicked, onPick = { pick(id, !isPicked) }) {
                        if (isPicked) {
                            IconButton(onClick = { move(index, -1) }, enabled = index > 0) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move $name up")
                            }
                            IconButton(onClick = { move(index, 1) }, enabled = index < chosen.lastIndex) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move $name down")
                            }
                        }
                    }
                }
            }
            item(key = "reset") {
                TextButton(
                    onClick = { settings.setTopics(TopicSections.DEFAULTS) },
                    modifier = Modifier.padding(16.dp),
                ) { Text("Reset to the defaults") }
            }
        }
    }
}

@Composable
private fun TopicRow(
    name: String,
    picked: Boolean,
    onPick: () -> Unit,
    buttons: @Composable () -> Unit,
) = Row(Modifier.padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .weight(1f)
            .toggleable(value = picked, role = Role.Checkbox) { onPick() }
            .heightIn(min = 56.dp)
            .padding(start = 16.dp),
    ) {
        // The whole row is the box to tick.
        Checkbox(checked = picked, onCheckedChange = null)
        Text(
            name,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 16.dp),
        )
    }
    buttons()
}
