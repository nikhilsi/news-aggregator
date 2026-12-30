package com.omspark.clearnews

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import java.time.ZoneId

/**
 * Turns on Google Analytics' automatic counts (docs/android-spec.md section 11.4). Not in Europe, where an app has
 * to ask the reader first, and not in the test copy. The manifest keeps it off until this has run.
 */
fun startCounting(context: Context) {
    // A build without Firebase's file has no Analytics either.
    if (FirebaseApp.getApps(context).isEmpty()) return
    val count = !BuildConfig.DEBUG && !inEurope(ZoneId.systemDefault().id)
    FirebaseAnalytics.getInstance(context).setAnalyticsCollectionEnabled(count)
}

/** By the phone's time zone, which needs no permission. A little wider than the EU: better one country too many. */
internal fun inEurope(timeZone: String): Boolean = timeZone.startsWith("Europe/") || timeZone in EUROPE_ELSEWHERE

/** Places in the EU, Iceland and Norway whose time zones have other names. */
private val EUROPE_ELSEWHERE = setOf(
    "Atlantic/Azores", "Atlantic/Canary", "Atlantic/Madeira", "Atlantic/Reykjavik",
    "Arctic/Longyearbyen", "Africa/Ceuta", "Asia/Nicosia", "Asia/Famagusta",
)
