package com.omspark.clearnews.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.omspark.clearnews.model.Category

/** The row of tabs. The chosen one scrolls into view when it was chosen from somewhere else. */
@Composable
fun CategoryTabs(
    categories: List<Category>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val place = rememberLazyListState()
    LaunchedEffect(selected, categories) {
        val index = categories.indexOfFirst { it.id == selected }
        val row = place.layoutInfo
        val inView = row.visibleItemsInfo.any {
            it.index == index && it.offset >= row.viewportStartOffset && it.offset + it.size <= row.viewportEndOffset
        }
        if (index >= 0 && !inView) place.animateScrollToItem(index)
    }

    LazyRow(
        modifier = modifier.selectableGroup(),
        state = place,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(categories, key = { _, it -> it.id }) { _, category ->
            FilterChip(
                selected = category.id == selected,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onSelect(category.id)
                },
                label = { Text(category.name, style = MaterialTheme.typography.labelLarge) },
                // One of the row, not a box to tick, which is what a chip says it is.
                modifier = Modifier.semantics { role = Role.Tab },
            )
        }
    }
}
