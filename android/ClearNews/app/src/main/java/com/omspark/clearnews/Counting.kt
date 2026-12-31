package com.omspark.clearnews

import android.content.Context
import android.os.Bundle
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import java.time.ZoneId

/**
 * Turns Google Analytics on (docs/analytics.md). Not in Europe, where an app has to ask the reader first, and not in
 * the test copy. The manifest keeps it off until this has run.
 */
fun startCounting(context: Context) {
    val count = !BuildConfig.DEBUG && !inEurope(ZoneId.systemDefault().id)
    analytics(context)?.setAnalyticsCollectionEnabled(count)
}

/** Sends the six counts (Counts.kt) to Google Analytics. It drops them while it is off. */
class GoogleCounts(private val context: Context) : CountSink {
    override fun send(name: String, facts: Map<String, Any>) {
        val bundle = Bundle()
        for ((key, value) in facts) {
            // Google Analytics keeps numbers only as Long or Double.
            if (value is Int) bundle.putLong(key, value.toLong()) else bundle.putString(key, value.toString())
        }
        analytics(context)?.logEvent(name, bundle)
    }
}

/** A build without Firebase's file has no Analytics either. */
private fun analytics(context: Context): FirebaseAnalytics? =
    if (FirebaseApp.getApps(context).isEmpty()) null else FirebaseAnalytics.getInstance(context)

/**
 * By the phone's time zone, which needs no permission. A little wider than the EU: better one country too many. The
 * website has the same list (web/src/lib/analytics.ts).
 */
internal fun inEurope(timeZone: String): Boolean = timeZone.startsWith("Europe/") || timeZone in EUROPE_ELSEWHERE

/** Places in the EU, Iceland and Norway whose time zones have other names, and the zone that says nothing. */
private val EUROPE_ELSEWHERE = setOf(
    "Atlantic/Azores", "Atlantic/Canary", "Atlantic/Madeira", "Atlantic/Reykjavik",
    "Arctic/Longyearbyen", "Africa/Ceuta", "Asia/Nicosia", "Asia/Famagusta",
    "America/Cayenne", "America/Guadeloupe", "America/Marigot", "America/Martinique",
    "Indian/Mayotte", "Indian/Reunion", "UTC", "Etc/UTC", "GMT",
)
