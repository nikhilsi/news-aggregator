package com.omspark.clearnews.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.net.toUri

/** The site an address is on, like "npr.org". */
fun siteName(url: String): String =
    url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#').removePrefix("www.")

/** Opens a web address outside the app. Says so when no app can. */
fun openLink(context: Context, url: String) = openLink(context, url.toUri())

fun openLink(context: Context, url: Uri) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, url))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No app on this phone can open that link.", Toast.LENGTH_LONG).show()
    }
}
