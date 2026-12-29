package com.omspark.clearnews.alerts

import com.omspark.clearnews.data.StoryApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** The two kinds of alert. Each is a channel in Android's settings, by its [id]. */
enum class AlertKind(val id: String, val title: String) {
    MORNING("morning", "Morning edition"),
    BREAKING("breaking", "Breaking news"),
}

/** Firebase, or a stand-in for tests. */
interface AlertPush {
    /** False without Google Play services, and in a build made without Firebase's file. The app then offers no alerts. */
    val available: Boolean

    /** Registers this phone and returns its address. Safe to repeat. Throws an [Exception] when it can't. */
    suspend fun register(): String

    suspend fun unregister()
}

/** What Android's settings allow. */
interface AlertPhone {
    /** Notifications for the whole app. */
    val allowed: Boolean

    /** One kind's channel. One that doesn't exist yet counts as allowed. */
    fun allows(kind: AlertKind): Boolean

    fun makeChannels()
}

/** What the server should know of this phone. [morning] is minutes after midnight, or null for off. */
data class SignUp(val id: String, val zone: String, val morning: Int?, val breaking: Boolean)

fun interface SignUpApi {
    /** Throws a [StoryApiException] when the server didn't take it. */
    suspend fun signUp(signUp: SignUp)
}

/** The reader's choices and what was last sent. Kept on the phone and out of its backup. */
interface AlertStore {
    var morning: Boolean
    var breaking: Boolean

    /** When the morning edition comes, in minutes after midnight. */
    var minutes: Int

    /** The one-time offer under Today was answered. */
    var offerDone: Boolean

    /** The reader has tried to turn a switch on, so a word about Android's settings makes sense. */
    var tried: Boolean

    /** The address the server was last given, while it may still have it. */
    var serverId: String?

    /** Firebase may still have this phone. */
    var registered: Boolean

    /** An unregistering was begun and no answer came. Google may have dropped the phone while Firebase thinks not. */
    var leaving: Boolean

    /** What the server last confirmed, and when. */
    var sent: String?
    var sentAt: Instant?
}

/** What the screens show. */
data class AlertState(
    val available: Boolean = false,
    /** On: the reader wants it and Android allows it. */
    val morning: Boolean = false,
    val breaking: Boolean = false,
    val minutes: Int = Alerts.SEVEN,
    val offer: Boolean = false,
    /** Android has notifications off for the whole app. */
    val blocked: Boolean = false,
    /** Kinds the reader turned on here that are off in Android's settings. */
    val blockedKinds: List<AlertKind> = emptyList(),
)

/**
 * The morning edition and breaking news (docs/android-spec.md 11.1, the iPhone's NotificationService.swift). It keeps
 * the server and Firebase in step with the switches. One loop does all the calls, one at a time. A change during a
 * call brings another round after it, so a quick off and on can't leave the phone silent. What fails is tried again
 * the next time the app opens or a switch changes.
 */
class Alerts(
    private val store: AlertStore,
    private val push: AlertPush,
    private val phone: AlertPhone,
    private val server: SignUpApi,
    scope: CoroutineScope,
    private val now: () -> Instant = Instant::now,
    private val zone: () -> String = { ZoneId.systemDefault().id },
) {
    private val _state = MutableStateFlow(read())
    val state: StateFlow<AlertState> = _state.asStateFlow()

    private val changed = Channel<Unit>(Channel.CONFLATED)

    /** The address Firebase last gave this phone, as far as this run of the app knows. */
    @Volatile
    private var address: String? = null

    init {
        scope.launch { for (change in changed) bringInStep() }
    }

    fun set(kind: AlertKind, on: Boolean) {
        when (kind) {
            AlertKind.MORNING -> store.morning = on
            AlertKind.BREAKING -> store.breaking = on
        }
        if (on) {
            store.tried = true
            phone.makeChannels()
            if (kind == AlertKind.MORNING) store.offerDone = true
        }
        look()
    }

    /** Android's own question was answered with no: the switch stays off. */
    fun refused(kind: AlertKind) {
        store.tried = true
        if (kind == AlertKind.MORNING) store.offerDone = true
        set(kind, false)
    }

    fun setTime(minutes: Int) {
        store.minutes = minutes
        look()
    }

    fun dismissOffer() {
        store.offerDone = true
        look()
    }

    /**
     * Firebase says this phone is registered, or has a new address. It says so after every [AlertPush.register] too,
     * so with a switch on only an address not seen before counts. Otherwise each round would start the next.
     */
    fun registered(id: String) {
        store.registered = true
        val known = address == id
        address = id
        // Only the calls, not the screen's state: Firebase says this on a thread of its own.
        if (!known || !(store.morning || store.breaking)) changed.trySend(Unit)
    }

    /** The app came to the front. */
    fun look() {
        _state.value = read()
        changed.trySend(Unit)
    }

    private fun read(): AlertState {
        val allowed = phone.allowed
        fun on(kind: AlertKind, wanted: Boolean) = push.available && wanted && allowed && phone.allows(kind)
        val wanted = listOfNotNull(
            AlertKind.MORNING.takeIf { store.morning },
            AlertKind.BREAKING.takeIf { store.breaking },
        )
        val morning = on(AlertKind.MORNING, store.morning)
        return AlertState(
            available = push.available,
            morning = morning,
            breaking = on(AlertKind.BREAKING, store.breaking),
            minutes = store.minutes,
            offer = push.available && !store.offerDone && !morning,
            blocked = store.tried && !allowed,
            blockedKinds = if (allowed) wanted.filterNot(phone::allows) else emptyList(),
        )
    }

    private suspend fun bringInStep() {
        if (!push.available) return
        val wanted = read()
        if (wanted.morning || wanted.breaking) signUp(wanted) else signOff()
    }

    private suspend fun signUp(wanted: AlertState) {
        // Firebase forgets a registration only when Google confirms that it is gone. Until then registering again
        // would be answered from its memory, and Google would refuse the phone. So the leaving is finished first.
        if (store.leaving && tryPush { unregister() } != null) {
            store.leaving = false
            store.sent = null
        }
        store.registered = true
        val id = tryPush { register() }
        if (id == null) {
            // If Firebase manages after all, it says so in [registered], and that has to count as news.
            address = null
            return
        }
        val signUp = SignUp(id, zone(), wanted.minutes.takeIf { wanted.morning }, wanted.breaking)
        val key = "${signUp.id} ${signUp.zone} ${signUp.morning} ${signUp.breaking}"
        val fresh = store.sentAt?.let { Duration.between(it, now()) < A_DAY } ?: false
        if (store.sent == key && fresh) return
        // Noted before the call: an answer that gets lost may still have reached the server. What it had before no
        // longer counts either, or going back to that would send nothing.
        store.serverId = id
        store.sent = null
        if (send(signUp)) {
            store.sent = key
            store.sentAt = now()
        }
    }

    /**
     * Both off. The server is told with the address it knows, and Firebase forgets the phone whatever the server says:
     * either one is enough to stop the alerts.
     */
    private suspend fun signOff() {
        store.sent = null
        store.serverId?.let { if (send(SignUp(it, zone(), null, false))) store.serverId = null }
        if (store.registered) {
            store.leaving = true
            if (tryPush { unregister() } != null) {
                store.leaving = false
                store.registered = false
            }
        }
        address = null
    }

    private suspend fun send(signUp: SignUp): Boolean = try {
        server.signUp(signUp)
        true
    } catch (_: StoryApiException) {
        false
    }

    /** Null when Firebase failed or didn't answer: a call that hangs must not hold up the switches. */
    private suspend fun <T : Any> tryPush(call: suspend AlertPush.() -> T): T? = withTimeoutOrNull(A_MINUTE) {
        try {
            push.call()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        /** 7:00 in the morning. */
        const val SEVEN = 7 * 60
        private val A_DAY: Duration = Duration.ofHours(24)
        private const val A_MINUTE = 60_000L
    }
}
