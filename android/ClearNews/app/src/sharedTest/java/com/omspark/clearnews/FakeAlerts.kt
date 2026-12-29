package com.omspark.clearnews

import com.omspark.clearnews.alerts.AlertKind
import com.omspark.clearnews.alerts.AlertPhone
import com.omspark.clearnews.alerts.AlertPush
import com.omspark.clearnews.alerts.AlertStore
import com.omspark.clearnews.alerts.Alerts
import com.omspark.clearnews.alerts.SignUp
import com.omspark.clearnews.alerts.SignUpApi
import kotlinx.coroutines.CoroutineScope
import java.time.Instant

/** Alerts without Firebase, a server or Android's settings. [log] has every call in order. */
class FakeAlerts(available: Boolean = true) {
    val log = mutableListOf<String>()
    val signUps = mutableListOf<SignUp>()
    val store = Store()
    val phone = Phone()
    val push = Push(available)

    /** What each call does; it may wait or throw. */
    var onRegister: suspend () -> String = { "phone-1" }
    var onUnregister: suspend () -> Unit = {}
    var onSignUp: suspend (SignUp) -> Unit = {}
    var zone = "America/Los_Angeles"

    /** What Firebase tells the app after registering, if not the same address. */
    var reported: String? = null

    lateinit var alerts: Alerts

    fun make(scope: CoroutineScope, now: () -> Instant): Alerts =
        Alerts(store, push, phone, server, scope, now) { zone }.also { alerts = it }

    private val server = SignUpApi {
        log += "server ${it.id} ${it.morning} ${it.breaking}"
        onSignUp(it)
        signUps += it
    }

    inner class Push(override val available: Boolean) : AlertPush {
        override suspend fun register(): String {
            log += "register"
            val id = onRegister()
            // As Firebase does, after every registration.
            alerts.registered(reported ?: id)
            return id
        }

        override suspend fun unregister() {
            log += "unregister"
            onUnregister()
        }
    }

    class Phone : AlertPhone {
        override var allowed = true
        val off = mutableSetOf<AlertKind>()
        var channelsMade = false
        override fun allows(kind: AlertKind) = kind !in off
        override fun makeChannels() {
            channelsMade = true
        }
    }

    class Store : AlertStore {
        override var morning = false
        override var breaking = false
        override var minutes = Alerts.SEVEN
        override var offerDone = false
        override var tried = false
        override var serverId: String? = null
        override var registered = false
        override var leaving = false
        override var sent: String? = null
        override var sentAt: Instant? = null
    }
}
