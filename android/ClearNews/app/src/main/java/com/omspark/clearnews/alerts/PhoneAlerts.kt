package com.omspark.clearnews.alerts

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailabilityLight
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.installations.FirebaseInstallations
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.omspark.clearnews.ClearNewsApplication
import com.omspark.clearnews.MainActivity
import com.omspark.clearnews.R
import kotlinx.coroutines.suspendCancellableCoroutine
import java.time.Instant
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Firebase itself. It registers no phone for alerts before a switch goes on: its automatic start is off in the manifest. */
class FirebasePush(private val context: Context) : AlertPush {
    /** Asked each time: Play services can be away for a moment while they update. */
    override val available: Boolean
        get() = FirebaseApp.getApps(context).isNotEmpty() &&
            GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS

    override suspend fun register(): String {
        FirebaseMessaging.getInstance().register().await()
        return FirebaseInstallations.getInstance().id.await()
    }

    /**
     * The address goes too. After unregistering alone, Google still took messages for it nine minutes later and showed
     * them (Dec 30, 2026). The next registration makes a new one.
     */
    override suspend fun unregister() {
        FirebaseMessaging.getInstance().unregister().await()
        FirebaseInstallations.getInstance().delete().await()
    }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { waiting ->
        addOnCompleteListener { done ->
            val error = done.exception
            if (error == null) waiting.resume(done.result) else waiting.resumeWithException(error)
        }
    }
}

/** What Firebase tells the app. */
class AlertService : FirebaseMessagingService() {
    /** This phone's address, on every registration and when it changes. */
    override fun onRegistered(installationId: String) = (application as ClearNewsApplication).alerts.registered(installationId)

    /** Only while the app is open: otherwise Android shows the alert by itself. The same tag, number and tap. */
    override fun onMessageReceived(message: RemoteMessage) {
        val alert = message.notification ?: return
        val kind = AlertKind.entries.firstOrNull { it.id == message.data["kind"] } ?: return
        showAlert(this, kind, alert.title, alert.body, message.data["url"])
    }
}

fun showAlert(context: Context, kind: AlertKind, title: String?, body: String?, url: String?) {
    val tap = Intent(context, MainActivity::class.java)
        .setAction(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .putExtra("kind", kind.id)
        .putExtra("url", url)
    val notification = NotificationCompat.Builder(context, kind.id)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(context.getColor(R.color.notification))
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setAutoCancel(true)
        .setContentIntent(
            PendingIntent.getActivity(
                context, kind.ordinal, tap, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        .build()
    try {
        NotificationManagerCompat.from(context).notify(kind.id, 0, notification)
    } catch (_: SecurityException) {
        // Notifications were turned off a moment ago.
    }
}

class PhoneSettings(private val context: Context) : AlertPhone {
    private val manager = NotificationManagerCompat.from(context)

    override val allowed: Boolean get() = manager.areNotificationsEnabled()

    override fun allows(kind: AlertKind): Boolean =
        manager.getNotificationChannel(kind.id)?.let { it.importance != NotificationManager.IMPORTANCE_NONE } ?: true

    override fun makeChannels() {
        for (kind in AlertKind.entries) {
            manager.createNotificationChannel(
                NotificationChannel(kind.id, kind.title, NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
    }

    companion object {
        /** Android's settings for the app's notifications, or for one kind. */
        fun open(context: Context, kind: AlertKind? = null) {
            val action = if (kind == null) Settings.ACTION_APP_NOTIFICATION_SETTINGS else Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS
            context.startActivity(
                Intent(action)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .apply { if (kind != null) putExtra(Settings.EXTRA_CHANNEL_ID, kind.id) },
            )
        }
    }
}

/** In a file of its own that Android doesn't back up (res/xml): an address belongs to one phone. */
class PhoneAlertStore(context: Context) : AlertStore {
    private val prefs = context.getSharedPreferences("clearnews_notifications", Context.MODE_PRIVATE)

    override var morning: Boolean
        get() = prefs.getBoolean("morning", false)
        set(value) = prefs.edit { putBoolean("morning", value) }
    override var breaking: Boolean
        get() = prefs.getBoolean("breaking", false)
        set(value) = prefs.edit { putBoolean("breaking", value) }
    override var minutes: Int
        get() = prefs.getInt("minutes", Alerts.SEVEN)
        set(value) = prefs.edit { putInt("minutes", value) }
    override var offerDone: Boolean
        get() = prefs.getBoolean("offerDone", false)
        set(value) = prefs.edit { putBoolean("offerDone", value) }
    override var tried: Boolean
        get() = prefs.getBoolean("tried", false)
        set(value) = prefs.edit { putBoolean("tried", value) }
    override var serverId: String?
        get() = prefs.getString("serverId", null)
        set(value) = prefs.edit { putString("serverId", value) }
    override var registered: Boolean
        get() = prefs.getBoolean("registered", false)
        set(value) = prefs.edit { putBoolean("registered", value) }
    override var leaving: Boolean
        get() = prefs.getBoolean("leaving", false)
        set(value) = prefs.edit { putBoolean("leaving", value) }
    override var sent: String?
        get() = prefs.getString("sent", null)
        set(value) = prefs.edit { putString("sent", value) }
    override var sentAt: Instant?
        get() = prefs.getLong("sentAt", 0).takeIf { it > 0 }?.let(Instant::ofEpochMilli)
        set(value) = prefs.edit { putLong("sentAt", value?.toEpochMilli() ?: 0) }
}
