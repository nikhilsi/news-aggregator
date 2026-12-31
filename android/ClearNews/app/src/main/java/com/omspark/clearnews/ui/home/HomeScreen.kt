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
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.lazy.grid.itemsIndexed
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
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusTarget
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
import com.omspark.clearnews.feed.TopicSections
import com.omspark.clearnews.feed.isNew
import com.omspark.clearnews.model.ReaderTarget
import com.omspark.clearnews.model.StoryPlace
import com.omspark.clearnews.model.asTarget
import com.omspark.clearnews.ui.alerts.MorningOffer
import com.omspark.clearnews.ui.common.EmptyContent
import com.omspark.clearnews.ui.common.ErrorContent
import com.omspark.clearnews.ui.common.SkeletonList
import com.omspark.clearnews.ui.common.isShort
import com.omspark.clearnews.ui.common.isWide
import com.omspark.clearnews.ui.common.rememberNow
import com.omspark.clearnews.ui.today.TodayList
import com.omspark.clearnews.viewmodel.HomeViewModel
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    home: HomeViewModel,
    onOpen: (ReaderTarget) -> Unit,
    onEditTopics: () -> Unit,
    padding: PaddingValues,
) {
    val newSince by home.visits.newSince.collectAsStateWithLifecycle()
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
        // Android 8 gives a new screen's focus to the first thing that takes it. Without this strip that is the
        // search field, and the keyboard opens by itself.
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .focusTarget(),
        )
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
                            val topics by home.topics.collectAsStateWithLifecycle()
                            val lists by home.sections.lists.collectAsStateWithLifecycle()
                            val sections = remember(feed.stories, topics, tabs, lists) {
                                if (tabs.isEmpty()) null else TopicSections.sections(feed.stories, topics, tabs, lists)
                            }
                            // Again with each load, so a return visit counts too.
                            LaunchedEffect(feed.loadedAt) { home.counts.today() }
                            TodayList(feed.stories, briefAt, sections, newSince, onOpen, home::selectTab, onEditTopics, home.counts::caughtUp) {
                                MorningOffer(home.alerts, it)
                            }
                        } else {
                            StoryGrid(feed, home.feed, newSince, onOpen)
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
private fun StoryGrid(feed: FeedState, loader: FeedLoader, newSince: Instant?, onOpen: (ReaderTarget) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val place = rememberLazyGridState()
    val columns = if (isWide()) 2 else 1
    val nearEnd by remember(place) {
        derivedStateOf {
            val info = place.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - NEAR_END * info.maxSpan
        }
    }
    // A reload that brings new stories shows them: Compose would hold on to the story that was first before.
    val stories = remember(feed.stories) {
        Snapshot.withoutReadObservation {
            if (place.firstVisibleItemIndex == 0 && place.firstVisibleItemScrollOffset == 0) place.requestScrollToItem(0)
        }
        feed.stories
    }
    LaunchedEffect(nearEnd, feed.more, feed.reloading, feed.stories.size) {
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
        val from = if (feed.search.isEmpty()) StoryPlace.TAB else StoryPlace.SEARCH
        itemsIndexed(stories, key = { _, story -> story.url }) { index, article ->
            ArticleCard(
                article = article,
                now = now,
                isNew = isNew(article.publishedAt, newSince),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onOpen(article.asTarget(StoryPlace(from, article.mainTopic, index + 1, feed.tab)))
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
