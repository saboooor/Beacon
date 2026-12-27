package com.hilight.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationModeTest {
    private val finite = AppRule("chat", "Chat", stopWhenUnlocked = true, repeatWhilePending = true,
        repeatPulseMs = 2_000, repeatIntervalMs = 20_000)

    @Test fun switchingToContinuousClearsOnlyTheIncompatibleReminder() {
        val continuous = finite.withDismissalMode(true)
        assertTrue(continuous.stayUntilDismissed)
        assertFalse(continuous.repeatWhilePending)
        assertTrue(continuous.stopWhenUnlocked)
        assertEquals(finite.copy(repeatWhilePending = false), continuous.withDismissalMode(false))
    }

    @Test fun restoredRulesKeepUnlockGatingAndCannotStartAHiddenReminder() {
        assertEquals(finite, AppRule.fromJson(finite.toPrefsJson()))
        val old = finite.toPrefsJson().put("stayUntilDismissed", true)
        assertEquals(finite.withDismissalMode(true), AppRule.fromJson(old))
    }
}
