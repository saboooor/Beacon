package com.hilight.studio

import android.content.Intent
import android.os.PowerManager
import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenLifecycleDecisionTest {

    @Test
    fun `screen off arms and refreshes`() {
        assertEquals(
            ScreenLifecycleAction.ARM_AND_REFRESH,
            screenLifecycleAction(Intent.ACTION_SCREEN_OFF, alertScreenOffGated = false),
        )
    }

    @Test
    fun `waking the screen only cancels screen-off-gated alerts`() {
        assertEquals(ScreenLifecycleAction.REFRESH_ONLY, screenLifecycleAction(Intent.ACTION_SCREEN_ON, false))
        assertEquals(ScreenLifecycleAction.CANCEL_AND_REFRESH, screenLifecycleAction(Intent.ACTION_SCREEN_ON, true))
    }

    @Test
    fun `unlock stops every alert`() {
        assertEquals(
            ScreenLifecycleAction.CANCEL_AND_REFRESH,
            screenLifecycleAction(Intent.ACTION_USER_PRESENT, alertScreenOffGated = false),
        )
        assertEquals(
            ScreenLifecycleAction.CANCEL_AND_REFRESH,
            screenLifecycleAction(Intent.ACTION_USER_PRESENT, alertScreenOffGated = true),
        )
    }

    @Test
    fun `power and missing broadcast actions only refresh the guards`() {
        for (action in listOf(Intent.ACTION_POWER_CONNECTED, PowerManager.ACTION_POWER_SAVE_MODE_CHANGED, null)) {
            assertEquals(ScreenLifecycleAction.REFRESH_ONLY, screenLifecycleAction(action, alertScreenOffGated = true))
        }
    }
}
