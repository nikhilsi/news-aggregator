package com.omspark.clearnews.alerts

import com.omspark.clearnews.FakeAlerts
import com.omspark.clearnews.NOON
import com.omspark.clearnews.data.StoryApiException
import com.omspark.clearnews.offline
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Duration

/** docs/android-spec.md section 11.1. */
@OptIn(ExperimentalCoroutinesApi::class)
class AlertsTest {
    private val fake = FakeAlerts()
    private val log get() = fake.log
    private var time = NOON

    private fun test(fake: FakeAlerts = this.fake, body: TestScope.(Alerts) -> Unit) = runTest {
        val alerts = fake.make(backgroundScope) { time }
        body(alerts)
    }

    private fun TestScope.after(act: () -> Unit) {
        act()
        runCurrent()
    }

    @Test
    fun `nothing is called before a switch goes on`() = test { alerts ->
        after { alerts.look() }
        assertEquals(emptyList<String>(), log)
        assertFalse(fake.phone.channelsMade)
        assertFalse(alerts.state.value.morning || alerts.state.value.breaking || alerts.state.value.blocked)
    }

    @Test
    fun `a switch signs the phone up, and Firebase's own word of it starts no second round`() = test { alerts ->
        after { alerts.set(AlertKind.MORNING, true) }
        assertEquals(listOf("register", "server phone-1 420 false"), log.distinct())
        // Once for the switch, and once for an address not seen before.
        assertEquals(1, log.count { it.startsWith("server") })
        assertTrue(log.count { it == "register" } <= 2)
        assertTrue(fake.phone.channelsMade)
        assertTrue(alerts.state.value.morning)
        assertEquals("America/Los_Angeles", fake.signUps.single().zone)
    }

    @Test
    fun `a server that keeps refusing isn't asked again and again`() = test { alerts ->
        fake.onSignUp = { throw StoryApiException("Server error (503)") }
        after { alerts.set(AlertKind.BREAKING, true) }
        assertTrue(log.count { it.startsWith("server") } <= 2)
    }

    @Test
    fun `every change sends the whole state`() = test { alerts ->
        after { alerts.set(AlertKind.MORNING, true) }
        after { alerts.setTime(6 * 60 + 30) }
        after { alerts.set(AlertKind.BREAKING, true) }
        after { alerts.set(AlertKind.MORNING, false) }
        assertEquals(
            listOf(420 to false, 390 to false, 390 to true, null to true),
            fake.signUps.map { it.morning to it.breaking },
        )
    }

    @Test
    fun `opening the app sends again only after a day or a change`() = test { alerts ->
        after { alerts.set(AlertKind.MORNING, true) }
        time += Duration.ofHours(23)
        after { alerts.look() }
        assertEquals(1, fake.signUps.size)
        fake.zone = "Asia/Kolkata"
        after { alerts.look() }
        assertEquals("Asia/Kolkata", fake.signUps.last().zone)
        time += Duration.ofHours(24)
        after { alerts.look() }
        assertEquals(3, fake.signUps.size)
    }

    @Test
    fun `an opening registers again, which finds a changed address`() = test { alerts ->
        after { alerts.set(AlertKind.MORNING, true) }
        fake.onRegister = { "phone-2" }
        after { alerts.look() }
        assertEquals("phone-2", fake.signUps.last().id)
    }

    @Test
    fun `a new address from Firebase reaches the server`() = test { alerts ->
        after { alerts.set(AlertKind.MORNING, true) }
        fake.onRegister = { "phone-2" }
        after { alerts.registered("phone-2") }
        assertEquals("phone-2", fake.signUps.last().id)
    }

    @Test
    fun `both off tells the server and Firebase, once`() = test { alerts ->
        after { alerts.set(AlertKind.MORNING, true) }
        log.clear()
        after { alerts.set(AlertKind.MORNING, false) }
        assertEquals(listOf("server phone-1 null false", "unregister"), log)
        assertFalse(fake.store.leaving)
        after { alerts.look() }
        assertEquals(2, log.size)
    }

    @Test
    fun `turning off reaches Firebase when the server fails, and both are tried until they work`() = test { alerts ->
        after { alerts.set(AlertKind.MORNING, true) }
        log.clear()
        fake.onSignUp = { offline() }
        fake.onUnregister = { throw IOException() }
        after { alerts.set(AlertKind.MORNING, false) }
        assertEquals(listOf("server phone-1 null false", "unregister"), log)
        fake.onUnregister = {}
        after { alerts.look() }
        assertEquals(listOf("server phone-1 null false", "unregister"), log.drop(2))
        fake.onSignUp = {}
        after { alerts.look() }
        // Firebase is done; only the server was still owed.
        assertEquals(listOf("server phone-1 null false"), log.drop(4))
        after { alerts.look() }
        assertEquals(5, log.size)
    }

    @Test
    fun `off then on during the calls ends signed up`() = test { alerts ->
        after { alerts.set(AlertKind.MORNING, true) }
        val slow = CompletableDeferred<Unit>()
        fake.onUnregister = { slow.await() }
        after { alerts.set(AlertKind.MORNING, false) }
        after { alerts.set(AlertKind.MORNING, true) }
        // Nothing overlaps the call that is running.
        assertEquals("unregister", log.last())
        after { slow.complete(Unit) }
        assertEquals(420, fake.signUps.last().morning)
        assertTrue(log.lastIndexOf("register") > log.lastIndexOf("unregister"))
    }

    @Test
    fun `on then off while registering ends signed off`() = test { alerts ->
        val slow = CompletableDeferred<Unit>()
        fake.onRegister = { slow.await(); "phone-1" }
        after { alerts.set(AlertKind.MORNING, true) }
        after { alerts.set(AlertKind.MORNING, false) }
        after { slow.complete(Unit) }
        assertEquals("unregister", log.last())
        assertNull(fake.signUps.last().morning)
        assertFalse(fake.store.registered)
    }

    @Test
    fun `an answer that got lost still counts as signed up`() = test { alerts ->
        fake.onSignUp = { offline() }
        after { alerts.set(AlertKind.MORNING, true) }
        log.clear()
        after { alerts.set(AlertKind.MORNING, false) }
        assertEquals(listOf("server phone-1 null false", "unregister"), log)
    }

    @Test
    fun `a failed registration is tried at the next opening`() = test { alerts ->
        fake.onRegister = { throw IOException() }
        after { alerts.set(AlertKind.MORNING, true) }
        assertEquals(listOf("register"), log)
        fake.onRegister = { "phone-1" }
        after { alerts.look() }
        assertEquals(1, fake.signUps.size)
    }

    @Test
    fun `an unregistering without an answer is finished before registering again`() = test { alerts ->
        after { alerts.set(AlertKind.MORNING, true) }
        fake.onUnregister = { throw IOException() }
        after { alerts.set(AlertKind.MORNING, false) }
        fake.onUnregister = {}
        log.clear()
        after { alerts.set(AlertKind.MORNING, true) }
        assertEquals(listOf("unregister", "register", "server phone-1 420 false"), log.take(3))
        assertFalse(fake.store.leaving)
    }

    @Test
    fun `an unregistering that keeps failing doesn't stop the signing up, and is tried at each opening`() = test { alerts ->
        after { alerts.set(AlertKind.MORNING, true) }
        fake.onUnregister = { throw IOException() }
        after { alerts.set(AlertKind.MORNING, false) }
        after { alerts.set(AlertKind.MORNING, true) }
        assertEquals(420, fake.signUps.last().morning)
        fake.onUnregister = {}
        val before = fake.signUps.size
        after { alerts.look() }
        // The server hears again too: it may have deleted the phone when Google refused it.
        assertEquals(before + 1, fake.signUps.size)
        assertFalse(fake.store.leaving)
    }

    @Test
    fun `going back to an earlier setting after a lost answer is sent`() = test { alerts ->
        after { alerts.set(AlertKind.BREAKING, true) }
        after { alerts.set(AlertKind.MORNING, true) }
        fake.onSignUp = { offline() }
        after { alerts.set(AlertKind.MORNING, false) }
        fake.onSignUp = {}
        after { alerts.set(AlertKind.MORNING, true) }
        assertEquals("server phone-1 420 true", log.last { it.startsWith("server") })
        assertEquals("server phone-1 null true", log.filter { it.startsWith("server") }.let { it[it.size - 2] })
    }

    @Test
    fun `a registration that comes after its time still signs the phone up`() = test { alerts ->
        after { alerts.set(AlertKind.MORNING, true) }
        after { alerts.set(AlertKind.MORNING, false) }
        fake.onRegister = { awaitCancellation() }
        after { alerts.set(AlertKind.MORNING, true) }
        advanceTimeBy(61_000)
        runCurrent()
        assertNull(fake.signUps.last().morning)
        fake.onRegister = { "phone-1" }
        after { alerts.registered("phone-1") }
        assertEquals(420, fake.signUps.last().morning)
    }

    @Test
    fun `a new time set while Firebase is slow is sent when it answers late`() = test { alerts ->
        after { alerts.set(AlertKind.MORNING, true) }
        fake.onRegister = { awaitCancellation() }
        after { alerts.setTime(8 * 60) }
        advanceTimeBy(61_000)
        runCurrent()
        fake.onRegister = { "phone-1" }
        after { alerts.registered("phone-1") }
        assertEquals(480, fake.signUps.last().morning)
    }

    @Test
    fun `two addresses that differ don't start an endless round`() = test { alerts ->
        fake.reported = "phone-other"
        after { alerts.set(AlertKind.MORNING, true) }
        advanceTimeBy(20_000)
        runCurrent()
        assertTrue("${log.count { it == "register" }} rounds", log.count { it == "register" } <= 3)
    }

    @Test
    fun `a call that hangs doesn't hold up the switches for good`() = test { alerts ->
        fake.onRegister = { awaitCancellation() }
        after { alerts.set(AlertKind.MORNING, true) }
        after { alerts.set(AlertKind.MORNING, false) }
        advanceTimeBy(61_000)
        runCurrent()
        assertEquals("unregister", log.last())
    }

    @Test
    fun `Firebase registering a phone with both switches off is undone`() = test { alerts ->
        after { alerts.registered("phone-9") }
        assertEquals(listOf("unregister"), log)
        // Also an address seen before.
        after { alerts.registered("phone-9") }
        assertEquals(listOf("unregister", "unregister"), log)
    }

    @Test
    fun `turned off in Android's settings counts as off, and on again signs up`() = test { alerts ->
        after { alerts.set(AlertKind.MORNING, true) }
        fake.phone.allowed = false
        after { alerts.look() }
        assertEquals("unregister", log.last())
        assertFalse(alerts.state.value.morning)
        assertTrue(alerts.state.value.blocked)
        fake.phone.allowed = true
        after { alerts.look() }
        assertTrue(alerts.state.value.morning)
        assertEquals(420, fake.signUps.last().morning)
    }

    @Test
    fun `one kind off in Android's settings is off and named`() = test { alerts ->
        after { alerts.set(AlertKind.MORNING, true) }
        after { alerts.set(AlertKind.BREAKING, true) }
        fake.phone.off += AlertKind.BREAKING
        after { alerts.look() }
        assertEquals(listOf(AlertKind.BREAKING), alerts.state.value.blockedKinds)
        assertFalse(alerts.state.value.blocked)
        assertEquals(420 to false, fake.signUps.last().let { it.morning to it.breaking })
    }

    @Test
    fun `a phone that never tried hears nothing about Android's settings`() = test { alerts ->
        fake.phone.allowed = false
        after { alerts.look() }
        assertFalse(alerts.state.value.blocked)
        after { alerts.refused(AlertKind.BREAKING) }
        assertTrue(alerts.state.value.blocked)
        assertFalse(alerts.state.value.breaking)
        assertEquals(emptyList<String>(), log)
    }

    @Test
    fun `the offer shows until it is answered`() = test { alerts ->
        assertTrue(alerts.state.value.offer)
        after { alerts.set(AlertKind.BREAKING, true) }
        assertTrue(alerts.state.value.offer)
        after { alerts.set(AlertKind.MORNING, true) }
        after { alerts.set(AlertKind.MORNING, false) }
        assertFalse(alerts.state.value.offer)
    }

    @Test
    fun `closing the offer or refusing it ends it`() = test { alerts ->
        after { alerts.dismissOffer() }
        assertFalse(alerts.state.value.offer)
        fake.store.offerDone = false
        after { alerts.refused(AlertKind.MORNING) }
        assertFalse(alerts.state.value.offer)
    }

    @Test
    fun `without Firebase nothing is offered or called`() {
        val without = FakeAlerts(available = false)
        test(without) { alerts ->
            after { alerts.look() }
            assertEquals(AlertState(), alerts.state.value)
            assertEquals(emptyList<String>(), without.log)
            // Play services can be away for a moment, while they update. That doesn't sign the phone off.
            without.store.registered = true
            without.store.serverId = "phone-1"
            after { alerts.look() }
            assertEquals(emptyList<String>(), without.log)
        }
    }
}
