package com.hilight.studio

import android.app.KeyguardManager
import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Unlock ends a reminder even if its notification stays in the shade through a listener rebind. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class ReminderReconnectTest {
    private val mail = AppRule(
        "com.example.mail", "Mail", stableId = "mail", durationMs = 1_000,
        repeatWhilePending = true, repeatIntervalMs = 5_000,
    )

    private fun ListenerRig.unlock() {
        screenOn(true)
        shadowOf(context.getSystemService(KeyguardManager::class.java)).setKeyguardLocked(false)
        context.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT))
        idle()
    }

    @Test fun `locking again and reconnecting cannot revive an acknowledged reminder`() {
        val rig = ListenerRig(mail)
        rig.post(1, mail.pkg, "message", 1_000)
        rig.idle(5_100)
        assertTrue(rig.alertOwner?.startsWith("reminder:") == true)
        rig.unlock()
        assertNull(rig.flashing)
        rig.screenOn(false)
        rig.rebind()
        rig.idle(5_100)
        assertNull(rig.flashing)
    }

    @Test fun `a message first seen while unlocked does not gain a reminder on reconnect`() {
        val rig = ListenerRig(mail)
        rig.unlock()
        rig.post(1, mail.pkg, "message", 1_000)
        rig.screenOn(false)
        rig.rebind()
        rig.idle(5_100)
        assertNull(rig.flashing)
    }

    @Test fun `unlock while disconnected also ends a pending reminder`() {
        val rig = ListenerRig(mail)
        rig.post(1, mail.pkg, "message", 1_000)
        rig.service.onListenerDisconnected()
        rig.unlock()
        rig.screenOn(false)
        rig.service.onListenerConnected()
        rig.idle(5_100)
        assertNull(rig.flashing)
    }

    @Test fun `a still pending message resumes after a full interval with no catch-up pulse`() {
        val rig = ListenerRig(mail)
        rig.post(1, mail.pkg, "message", 1_000)
        rig.idle(4_000)
        rig.service.onListenerDisconnected()
        rig.idle(12_000)
        assertNull(rig.flashing)
        rig.service.onListenerConnected()
        rig.idle()
        assertNull(rig.flashing)
        rig.idle(4_900)
        assertNull(rig.flashing)
        rig.idle(200)
        assertTrue(rig.alertOwner?.startsWith("reminder:") == true)
    }

    @Test fun `a new message on the same key while disconnected can start a reminder`() {
        val rig = ListenerRig(mail)
        rig.post(1, mail.pkg, "first", 1_000)
        rig.unlock()
        rig.screenOn(false)
        rig.service.onListenerDisconnected()
        rig.post(1, mail.pkg, "second", 2_000, notifyListener = false)
        rig.service.onListenerConnected()
        rig.idle()
        assertNull("no immediate replay", rig.flashing)
        rig.idle(5_100)
        assertTrue(rig.alertOwner?.startsWith("reminder:") == true)
    }

    @Test fun `a silent update while disconnected does not revive an acknowledged message`() {
        val rig = ListenerRig(mail)
        rig.post(1, mail.pkg, "first", 1_000, alertOnce = true)
        rig.unlock()
        rig.screenOn(false)
        rig.service.onListenerDisconnected()
        rig.post(1, mail.pkg, "updated", 2_000, alertOnce = true, notifyListener = false)
        rig.service.onListenerConnected()
        rig.idle(5_100)
        assertNull(rig.flashing)
    }

    @Test fun `a late callback after disconnection cannot start a light`() {
        val rig = ListenerRig(mail)
        rig.service.onListenerDisconnected()
        rig.post(1, mail.pkg, "late", 1_000)
        assertNull(rig.flashing)
        rig.idle(5_100)
        assertNull(rig.flashing)
    }

    @Test fun `reconnecting preserves arrival order across a wall clock correction`() {
        val slower = mail.copy(pkg = "com.example.other", stableId = "slow", repeatIntervalMs = 60_000)
        val rig = ListenerRig(mail, slower)
        rig.post(1, slower.pkg, "first", 50_000)
        rig.post(2, mail.pkg, "second", 1_000)
        rig.rebind()
        rig.idle(5_100)
        assertEquals("mail", rig.flashing)
    }
}
