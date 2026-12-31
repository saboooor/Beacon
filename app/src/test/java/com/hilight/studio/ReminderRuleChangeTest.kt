package com.hilight.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A reminder follows the rule its notification matches now. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class ReminderRuleChangeTest {
    private val mail = AppRule("com.example.mail", "Mail", durationMs = 30_000, stableId = "mail")
    private val code = mail.copy(keyword = "code", stableId = "code")
    private val quickReminder = code.copy(durationMs = 1_000, repeatWhilePending = true, repeatIntervalMs = 5_000)
    private val slowReminder = mail.copy(durationMs = 1_000, repeatWhilePending = true, repeatIntervalMs = 60_000)

    @Test fun `an update that moves to another rule takes that rule's own reminder time`() {
        val rig = ListenerRig(quickReminder, slowReminder)
        rig.post(1, mail.pkg, "code 1", 1_000, alertOnce = true)
        assertEquals("code", rig.flashing)
        rig.idle(4_000)
        rig.post(1, mail.pkg, "plain", 2_000, alertOnce = true)
        repeat(20) {
            rig.idle(1_000)
            assertNull("${it + 1} s after the update", rig.flashing)
        }
        var reminded = false
        repeat(50) { rig.idle(1_000); reminded = reminded || rig.flashing == "mail" }
        assertTrue("its own reminder still comes", reminded)
    }

    @Test fun `an update that becomes ongoing gets no reminder`() {
        val rig = ListenerRig(quickReminder)
        rig.post(1, mail.pkg, "code 1", 1_000)
        rig.idle(2_000)
        rig.post(1, mail.pkg, "code 1", 2_000, ongoing = true)
        repeat(20) {
            rig.idle(1_000)
            assertNull(rig.flashing)
        }
    }

    @Test fun `an ongoing update restores the earlier reminder at its original deadline`() {
        val rig = ListenerRig(quickReminder, slowReminder)
        rig.post(1, mail.pkg, "code", 1_000)
        rig.idle(1_500)
        rig.post(2, mail.pkg, "plain", 2_000)
        assertEquals("mail", rig.flashing)
        rig.idle(3_000)
        rig.post(2, mail.pkg, "syncing", 3_000, ongoing = true)
        rig.idle(400)
        assertNull(rig.flashing)
        rig.idle(200)
        assertEquals("code", rig.flashing)
        assertTrue(rig.alertOwner?.startsWith("reminder:") == true)
    }

    @Test fun `an update that stops matching releases one overdue reminder without a burst`() {
        val rig = ListenerRig(quickReminder, slowReminder.copy(keyword = "invoice"))
        rig.post(1, mail.pkg, "code", 1_000)
        rig.idle(1_500)
        rig.post(2, mail.pkg, "invoice", 2_000)
        assertEquals("mail", rig.flashing)
        rig.idle(12_000)
        assertNull(rig.flashing)
        rig.post(2, mail.pkg, "archived", 3_000)
        assertEquals("code", rig.flashing)
        rig.idle(1_500)
        assertNull(rig.flashing)
        rig.idle(3_400)
        assertNull(rig.flashing)
        rig.idle(200)
        assertEquals("code", rig.flashing)
    }

    @Test fun `an alert-once update retiring an older reminder leaves the newest timer alone`() {
        val rig = ListenerRig(quickReminder, slowReminder.copy(keyword = "invoice"))
        rig.post(1, mail.pkg, "invoice", 1_000, alertOnce = true)
        rig.idle(1_500)
        rig.post(2, mail.pkg, "code", 2_000)
        rig.idle(4_500)
        rig.post(1, mail.pkg, "archived", 3_000, alertOnce = true)
        rig.idle(600)
        assertEquals("code", rig.flashing)
    }

    @Test fun `an unrelated dismissal just before a deadline does not delay the pulse`() {
        val rig = ListenerRig(quickReminder)
        rig.post(1, mail.pkg, "code", 1_000)
        rig.post(2, "com.example.other", "news", 2_000)
        rig.idle(4_500)
        rig.dismiss(2)
        rig.idle(400)
        assertNull(rig.flashing)
        rig.idle(200)
        assertEquals("code", rig.flashing)
    }

    @Test fun `editing only the colour keeps the original deadline`() {
        val rig = ListenerRig(quickReminder)
        rig.post(1, mail.pkg, "code", 1_000)
        rig.idle(4_500)
        rig.store.upsertRule(quickReminder.copy(color = 0xFFFF0000.toInt()), replacing = quickReminder)
        rig.idle(600)
        assertEquals("code", rig.flashing)
        assertTrue(rig.alertOwner?.startsWith("reminder:") == true)
    }

    @Test fun `a fallback after disabling a rule starts with its own full interval`() {
        val rig = ListenerRig(quickReminder, slowReminder)
        rig.post(1, mail.pkg, "code", 1_000)
        rig.idle(4_000)
        rig.store.upsertRule(quickReminder.copy(enabled = false), replacing = quickReminder)
        rig.idle(2_100)
        assertNull("the five-second deadline belonged to the disabled rule", rig.flashing)
        rig.idle(57_800)
        assertNull(rig.flashing)
        rig.idle(200)
        assertEquals("mail", rig.flashing)
    }

    @Test fun `lengthening a pulse also applies its longer minimum interval to an existing timer`() {
        val rig = ListenerRig(quickReminder)
        rig.post(1, mail.pkg, "code", 1_000)
        rig.idle(2_000)
        rig.store.upsertRule(quickReminder.copy(repeatPulseMs = 3_000), replacing = quickReminder)
        rig.idle(3_100)
        assertNull(rig.flashing)
        rig.idle(11_800)
        assertNull(rig.flashing)
        rig.idle(200)
        assertEquals("code", rig.flashing)
        rig.idle(2_500)
        assertEquals("code", rig.flashing)
    }

    @Test fun `an edit to an older reminder starts its new timer without promoting it`() {
        val slowCode = quickReminder.copy(repeatIntervalMs = 60_000)
        val rig = ListenerRig(slowCode, slowReminder)
        rig.post(1, mail.pkg, "code", 1_000)
        rig.idle(1_500)
        rig.post(2, mail.pkg, "other", 2_000)
        rig.idle(1_500)
        rig.store.upsertRule(quickReminder, replacing = slowCode)
        rig.idle(5_100)
        assertNull("the newer notification still owns the timer", rig.flashing)
        rig.dismiss(2)
        assertEquals("the edited reminder is already due", "code", rig.flashing)
    }

    @Test fun `a silent change to an older winner does not displace a newer message`() {
        val rig = ListenerRig(quickReminder, slowReminder)
        rig.post(1, mail.pkg, "code", 1_000, alertOnce = true)
        rig.idle(1_500)
        rig.post(2, mail.pkg, "code", 2_000)
        rig.idle(4_500)
        rig.post(1, mail.pkg, "archived", 3_000, alertOnce = true)
        rig.idle(600)
        assertEquals("code", rig.flashing)
    }

    @Test fun `deleting the newest rule releases one overdue reminder immediately`() {
        val rig = ListenerRig(quickReminder, slowReminder)
        rig.post(1, mail.pkg, "code", 1_000)
        rig.idle(1_500)
        rig.post(2, mail.pkg, "other", 2_000)
        rig.idle(12_000)
        rig.store.removeRule(slowReminder)
        rig.idle()
        assertEquals("code", rig.flashing)
        rig.idle(4_900)
        assertNull(rig.flashing)
        rig.idle(200)
        assertEquals("code", rig.flashing)
    }
}
