package com.omspark.clearnews.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omspark.clearnews.feed.FeedLoader
import com.omspark.clearnews.feed.FeedState
import com.omspark.clearnews.feed.More
import com.omspark.clearnews.model.Article
import com.omspark.clearnews.ui.common.EmptyContent
import com.omspark.clearnews.ui.common.ErrorContent
import com.omspark.clearnews.ui.common.SkeletonList
import com.omspark.clearnews.util.HapticManager
import com.omspark.clearnews.viewmodel.HomeViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    home: HomeViewModel,
    onOpen: (Article) -> Unit,
    modifier: Modifier = Modifier,
) {
    val feed by home.feed.state.collectAsStateWithLifecycle()
    val tabs by home.feed.tabs.collectAsStateWithLifecycle()
    val searchText by home.searchText.collectAsStateWithLifecycle()
    val messages = remember { SnackbarHostState() }
    val places = rememberSaveableStateHolder()
    LaunchedEffect(home) {
        home.feed.messages.collect { messages.showSnackbar(it) }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text("ClearNews") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
            SearchField(
                text = searchText,
                onType = home::typeSearch,
                onClear = home::clearSearch,
            )
            if (tabs.isNotEmpty()) {
                CategoryTabs(
                    categories = tabs,
                    selectedCategory = feed.tab,
                    onCategorySelected = home::selectTab,
                )
            }
            val error = feed.error
            when {
                feed.loading -> SkeletonList(modifier = Modifier.fillMaxSize())
                error != null -> ErrorContent(message = error, onRetry = home.feed::retry)
                feed.stories.isEmpty() -> EmptyContent()
                // One place per list: a new list starts at the top, and Today comes back where it was left.
                else -> places.SaveableStateProvider(feed.list) {
                    StoryList(feed = feed, loader = home.feed, onOpen = onOpen)
                }
            }
        }
        SnackbarHost(messages, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun SearchField(text: String, onType: (String) -> Unit, onClear: () -> Unit) {
    TextField(
        value = text,
        onValueChange = onType,
        placeholder = { Text("Search articles") },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingIcon = {
            if (text.isNotEmpty()) {
                IconButton(onClick = onClear) {
                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StoryList(feed: FeedState, loader: FeedLoader, onOpen: (Article) -> Unit) {
    val context = LocalContext.current
    val place = rememberLazyListState()
    val nearEnd by remember(place) {
        derivedStateOf {
            val info = place.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - NEAR_END
        }
    }
    LaunchedEffect(nearEnd, feed.more, feed.reloading) {
        if (nearEnd && feed.more == More.READY) loader.loadNextPage()
    }

    PullToRefreshBox(
        isRefreshing = feed.pulled,
        onRefresh = loader::pull,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = place,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(feed.stories, key = { it.url }) { article ->
                ArticleCard(
                    article = article,
                    onClick = {
                        HapticManager.lightTap(context)
                        onOpen(article)
                    },
                )
            }
            item(key = "end") { ListEnd(feed.more, onRetry = loader::retryNextPage) }
        }
    }
}

@Composable
private fun ListEnd(more: More, onRetry: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        when (more) {
            More.READY, More.LOADING -> CircularProgressIndicator()
            More.FAILED -> Button(onClick = onRetry) { Text("Retry") }
            More.END -> Text(
                text = "You're all caught up",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The next page is asked for when this many rows from the end are left. */
private const val NEAR_END = 3
