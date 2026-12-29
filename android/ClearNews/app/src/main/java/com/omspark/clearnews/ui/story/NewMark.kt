package com.omspark.clearnews.ui.story

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omspark.clearnews.theme.LocalNewsColors

/** On a story published since the reader's last visit. */
@Composable
fun NewMark() = Text(
    text = "New",
    style = MaterialTheme.typography.labelSmall,
    fontWeight = FontWeight.Bold,
    color = LocalNewsColors.current.onNewMark,
    modifier = Modifier
        .background(LocalNewsColors.current.newMark, RoundedCornerShape(4.dp))
        .padding(horizontal = 6.dp, vertical = 1.dp),
)
