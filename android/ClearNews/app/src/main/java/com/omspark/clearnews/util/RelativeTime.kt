package com.omspark.clearnews.util

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val shortDate: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)

/** "just now", "5m ago", "2h ago", "3d ago", then "Feb 8", as the iPhone app writes it. */
fun relativeTime(at: Instant, now: Instant): String {
    val minutes = Duration.between(at, now).toMinutes()
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "${minutes}m ago"
        minutes < 24 * 60 -> "${minutes / 60}h ago"
        minutes < 7 * 24 * 60 -> "${minutes / (24 * 60)}d ago"
        else -> shortDate.format(at.atZone(ZoneId.systemDefault()))
    }
}
