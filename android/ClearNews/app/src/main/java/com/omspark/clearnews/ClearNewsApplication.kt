package com.omspark.clearnews

import android.app.Application
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityManager
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.allowHardware
import coil3.request.crossfade
import com.omspark.clearnews.alerts.Alerts
import com.omspark.clearnews.alerts.FirebasePush
import com.omspark.clearnews.alerts.PhoneAlertStore
import com.omspark.clearnews.alerts.PhoneSettings
import com.omspark.clearnews.data.HttpStoryApi
import com.omspark.clearnews.data.StoryApi
import com.omspark.clearnews.feed.VisitStore
import com.omspark.clearnews.state.AppSettings
import com.omspark.clearnews.state.PhoneVisits
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.time.Instant
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** Holds the parts every screen shares. UI tests replace what is a var before opening the app. */
class ClearNewsApplication : Application(), SingletonImageLoader.Factory {
    private val server = HttpStoryApi()
    var api: StoryApi = server
    var now: () -> Instant = Instant::now
    val settings by lazy { AppSettings(this) }
    private val phoneVisits by lazy { PhoneVisits(this) }
    val visits: VisitStore get() = phoneVisits
    var counts: Counts by lazyVar { Counts(GoogleCounts(this), phoneVisits) { SystemClock.elapsedRealtime() / 1000.0 } }

    /** The calls that keep the server and Firebase in step with the switches outlive any screen. */
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    var alerts: Alerts by lazyVar {
        Alerts(PhoneAlertStore(this), FirebasePush(this), PhoneSettings(this), server, background, { now() })
    }

    /** Whether the reader uses TalkBack, or another tool that reads what is touched. */
    var talkBack: () -> Boolean = { getSystemService(AccessibilityManager::class.java).isTouchExplorationEnabled }

    /** The photo library for the whole app. */
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .crossfade(true)
        // Android 8 crashes on a photo with 16 bits per color when it is decoded straight to graphics memory.
        .allowHardware(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
        .build()

    override fun onCreate() {
        super.onCreate()
        settings.applyToSystem()
        startCounting(this)
    }
}

/** Made when first used, unless something else was put there before. */
private fun <T : Any> lazyVar(make: () -> T) = object : ReadWriteProperty<Any?, T> {
    private var value: T? = null
    override fun getValue(thisRef: Any?, property: KProperty<*>): T = value ?: make().also { value = it }
    override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
        this.value = value
    }
}
