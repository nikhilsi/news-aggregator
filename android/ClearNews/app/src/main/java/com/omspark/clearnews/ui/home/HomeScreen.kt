package com.omspark.clearnews.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.KeyboardActions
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omspark.clearnews.feed.FeedLoader
import com.omspark.clearnews.feed.FeedState
import com.omspark.clearnews.feed.More
import com.omspark.clearnews.model.ReaderTarget
import com.omspark.clearnews.model.asTarget
import com.omspark.clearnews.ui.common.EmptyContent
import com.omspark.clearnews.ui.common.ErrorContent
import com.omspark.clearnews.ui.common.SkeletonList
import com.omspark.clearnews.ui.common.isShort
import com.omspark.clearnews.ui.common.isWide
import com.omspark.clearnews.ui.common.rememberNow
import com.omspark.clearnews.ui.today.TodayList
import com.omspark.clearnews.viewmodel.HomeViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    home: HomeViewModel,
    onOpen: (ReaderTarget) -> Unit,
    padding: PaddingValues,
) {
    val feed by home.feed.state.collectAsStateWithLifecycle()
    val tabs by home.feed.tabs.collectAsStateWithLifecycle()
    val searchText by home.searchText.collectAsStateWithLifecycle()
    val messages = remember { SnackbarHostState() }
    val places = rememberSaveableStateHolder()
    LaunchedEffect(home) {
        home.feed.messages.collect { messages.showSnackbar(it) }
    }

    // Back goes to Today first; from Today it leaves the app.
    BackHandler(enabled = !feed.isToday || searchText.isNotEmpty(), onBack = home::goToToday)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = padding.calculateBottomPadding())
            .consumeWindowInsets(PaddingValues(bottom = padding.calculateBottomPadding()))
            .imePadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (isShort()) {
                Spacer(Modifier.windowInsetsTopHeight(WindowInsets.safeDrawing))
            } else {
                TopAppBar(
                    title = { Text("ClearNews") },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            }
            SearchField(
                text = searchText,
                onType = home::typeSearch,
                onClear = home::clearSearch,
            )
            if (tabs.isNotEmpty()) {
                CategoryTabs(
                    categories = tabs,
                    selected = feed.tab,
                    onSelect = home::selectTab,
                    modifier = Modifier.windowInsetsPadding(sideInsets),
                )
            }
            val error = feed.error
            when {
                feed.loading -> SkeletonList(modifier = Modifier.windowInsetsPadding(sideInsets))
                error != null -> ErrorContent(message = error, onRetry = home.feed::retry)
                feed.stories.isEmpty() -> EmptyContent()
                // One place per list: a new list starts at the top, and Today comes back where it was left.
                else -> places.SaveableStateProvider(feed.list) {
                    PullToRefreshBox(
                        isRefreshing = feed.pulled,
                        onRefresh = home.feed::pull,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        // Without an edition the first tab shows cards, like the others.
                        val briefAt = feed.briefAt
                        if (briefAt != null) {
                            TodayList(feed.stories, briefAt, onOpen)
                        } else {
                            StoryGrid(feed, home.feed, onOpen)
                        }
                    }
                }
            }
        }
        SnackbarHost(messages, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun SearchField(text: String, onType: (String) -> Unit, onClear: () -> Unit) {
    val focus = LocalFocusManager.current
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
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(sideInsets)
            .padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

@Composable
private fun StoryGrid(feed: FeedState, loader: FeedLoader, onOpen: (ReaderTarget) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val place = rememberLazyGridState()
    val columns = if (isWide()) 2 else 1
    val nearEnd by remember(place) {
        derivedStateOf {
            val info = place.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - NEAR_END * info.maxSpan
        }
    }
    LaunchedEffect(nearEnd, feed.more, feed.reloading) {
        if (nearEnd && feed.more == More.READY) loader.loadNextPage()
    }

    val now by rememberNow()
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = place,
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(sideInsets),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(feed.stories, key = { it.url }) { article ->
            ArticleCard(
                article = article,
                now = now,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onOpen(article.asTarget())
                },
            )
        }
        item(key = "end", span = { GridItemSpan(maxLineSpan) }) { ListEnd(feed.more, onRetry = loader::retryNextPage) }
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

/** Room for the system bars and a camera cutout at the sides, in landscape. */
private val sideInsets: WindowInsets
    @Composable get() = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
