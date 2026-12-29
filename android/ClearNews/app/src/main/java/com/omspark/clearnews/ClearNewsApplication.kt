package com.omspark.clearnews

import android.app.Application
import com.omspark.clearnews.data.HttpStoryApi
import com.omspark.clearnews.data.StoryApi
import com.omspark.clearnews.feed.VisitStore
import com.omspark.clearnews.state.AppSettings
import com.omspark.clearnews.state.PhoneVisits
import java.time.Instant

/** Holds the parts every screen shares. UI tests replace [api] and [now] before opening the app. */
class ClearNewsApplication : Application() {
    var api: StoryApi = HttpStoryApi()
    var now: () -> Instant = Instant::now
    val settings by lazy { AppSettings(this) }
    val visits: VisitStore by lazy { PhoneVisits(this) }
}
