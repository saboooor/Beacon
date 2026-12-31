package com.hilight.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A notification key can outlive the message or even the kind of notification it identified. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class NotificationReplacementTest {
    private val mail = AppRule("com.example.mail", "Mail", stableId = "mail", stayUntilDismissed = true)
    private val code = mail.copy(keyword = "code", stableId = "code")
    private val timed = mail.copy(stayUntilDismissed = false, durationMs = 30_000)

    @Test fun `a silent change of winner drops the old turn without flashing the fallback`() {
        val rig = ListenerRig(code, mail)
        rig.post(1, mail.pkg, "code", 1_000, alertOnce = true)
        assertEquals("code", rig.flashing)
        rig.post(1, mail.pkg, "archived", 2_000, alertOnce = true)
        assertNull(rig.flashing)
        rig.idle(5_000)
        assertNull(rig.flashing)
    }

    @Test fun `a silent update with the same winner keeps its place in rotation`() {
        val rig = ListenerRig(code, mail)
        rig.store.setNotifAlternateIntervalMs(2_000)
        rig.post(1, mail.pkg, "code", 1_000, alertOnce = true)
        rig.post(2, mail.pkg, "plain", 2_000)
        rig.idle(1_500)
        rig.post(1, mail.pkg, "code updated", 3_000, alertOnce = true)
        assertEquals("mail", rig.flashing)
        rig.idle(600)
        assertEquals("code", rig.flashing)
    }

    @Test fun `retiring another key does not restart the current turn`() {
        val chat = mail.copy(pkg = "com.example.chat", stableId = "chat")
        val rig = ListenerRig(code, mail, chat)
        rig.store.setNotifAlternateIntervalMs(2_000)
        rig.post(1, mail.pkg, "code", 1_000, alertOnce = true)
        rig.post(2, mail.pkg, "plain", 2_000)
        rig.post(3, chat.pkg, "hello", 3_000)
        rig.idle(1_500)
        rig.post(1, mail.pkg, "archived", 4_000, alertOnce = true)
        assertEquals("chat", rig.flashing)
        rig.idle(600)
        assertEquals("mail", rig.flashing)
    }

    @Test fun `a new winner takes over directly without an intermediate stop`() {
        val rig = ListenerRig(code, mail)
        rig.post(1, mail.pkg, "code", 1_000)
        fun revision() = Fixtures.bridgeDocument(rig.context).getLong("stateRevision")
        // One push also advances the inactive transport's revision. Measure a normal push first.
        val first = revision()
        rig.store.pushCurrent(arm = false)
        val refreshed = revision()
        assertTrue(refreshed > first)
        rig.post(1, mail.pkg, "archived", 2_000)
        assertEquals("mail", rig.flashing)
        assertEquals(refreshed - first, revision() - refreshed)
    }

    @Test fun `a blocked replacement cannot leave the previous colour in rotation`() {
        val rig = ListenerRig(code, mail.copy(onlyWhenScreenOff = true))
        rig.post(1, mail.pkg, "code", 1_000)
        assertEquals("code", rig.flashing)
        rig.screenOn(true)
        rig.post(1, mail.pkg, "archived", 2_000)
        assertNull(rig.flashing)
        rig.screenOn(false)
        rig.idle(5_000)
        assertNull(rig.flashing)
    }

    @Test fun `an ongoing update stops only the timed alert for that key`() {
        val rig = ListenerRig(timed)
        rig.post(1, mail.pkg, "first", 1_000)
        rig.post(2, mail.pkg, "second", 2_000)
        rig.post(1, mail.pkg, "syncing", 3_000, ongoing = true)
        assertEquals("mail", rig.flashing)
        rig.post(2, mail.pkg, "syncing", 4_000, ongoing = true)
        assertNull(rig.flashing)
    }

    @Test fun `an ongoing update also stops a reminder that has already started`() {
        val rig = ListenerRig(timed.copy(durationMs = 1_000, repeatWhilePending = true, repeatIntervalMs = 5_000))
        rig.post(1, mail.pkg, "first", 1_000)
        rig.idle(5_100)
        assertTrue(rig.alertOwner?.startsWith("reminder:") == true)
        rig.post(1, mail.pkg, "syncing", 2_000, ongoing = true)
        assertNull(rig.alertOwner)
    }

    @Test fun `a call taking over the key can ring without the message returning when answered`() {
        val rig = ListenerRig(mail)
        rig.store.deviceSignals.updateSettings { it.copy(callsEnabled = true) }
        rig.post(1, mail.pkg, "message", 1_000)
        assertEquals("mail", rig.flashing)
        rig.post(1, mail.pkg, "ringing", 2_000, ongoing = true, incomingCall = true)
        assertTrue(rig.alertOwner?.startsWith("call:") == true)
        rig.idle(2_100)
        assertTrue(rig.alertOwner?.startsWith("call:") == true)
        rig.post(1, mail.pkg, "answered", 3_000, ongoing = true)
        assertNull(rig.alertOwner)
        assertNull(rig.flashing)
    }

    @Test fun `switching on call signals while ringing retires the app rule for that same call`() {
        val rig = ListenerRig(mail)
        rig.post(1, mail.pkg, "ringing", 1_000, incomingCall = true)
        assertEquals("mail", rig.flashing)
        rig.store.deviceSignals.updateSettings { it.copy(callsEnabled = true) }
        rig.idle()
        assertTrue(rig.alertOwner?.startsWith("call:") == true)
        rig.store.deviceSignals.updateSettings { it.copy(callsEnabled = false) }
        rig.idle()
        assertNull(rig.alertOwner)
        assertNull(rig.flashing)
    }

    @Test fun `reconnecting during a call does not schedule it as a pending message`() {
        val rig = ListenerRig(timed.copy(repeatWhilePending = true, repeatIntervalMs = 5_000))
        rig.store.deviceSignals.updateSettings { it.copy(callsEnabled = true) }
        rig.post(1, mail.pkg, "ringing", 1_000, incomingCall = true)
        rig.rebind()
        assertTrue(rig.alertOwner?.startsWith("call:") == true)
        rig.store.deviceSignals.updateSettings { it.copy(callsEnabled = false) }
        rig.idle(5_100)
        assertNull(rig.alertOwner)
    }
}
