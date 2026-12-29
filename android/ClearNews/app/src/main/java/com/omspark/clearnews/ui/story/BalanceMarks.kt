package com.omspark.clearnews.ui.story

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.omspark.clearnews.model.Article
import com.omspark.clearnews.theme.LocalNewsColors

/** The two outlets the General tab keeps for balance, one right-leaning and one left-leaning. */
enum class BalanceOutlet(val outlet: String, val short: String) {
    FOX("Fox News", "Fox"),
    NPR("NPR News", "NPR"),
}

/** On stories mainly about US politics: whether Fox News and NPR News covered it. */
@Composable
fun BalanceMarks(article: Article) {
    if (!article.isUsPolitics) return
    val outlets = buildSet {
        add(article.sourceName)
        article.coverage.orEmpty().mapTo(this) { it.sourceName }
    }
    val colors = LocalNewsColors.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for (mark in BalanceOutlet.entries) {
            val covered = mark.outlet in outlets
            val dot = if (mark == BalanceOutlet.FOX) colors.fox else colors.npr
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clearAndSetSemantics {
                    contentDescription =
                        if (covered) "Covered by ${mark.outlet}" else "Not covered by ${mark.outlet} yet"
                },
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .then(
                            if (covered) {
                                Modifier.background(dot, CircleShape)
                            } else {
                                Modifier.border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)
                            },
                        ),
                )
                SmallText(if (covered) mark.short else "${mark.short}: not yet")
            }
        }
    }
}
