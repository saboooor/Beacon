package com.hilight.studio

import android.content.Intent
import android.service.quicksettings.TileService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HiLightTileTest {
    private fun tileSubtitle(
        connected: Boolean, enabled: Boolean, suppression: Suppression?, status: HelperStatus, pattern: Pattern,
    ): Int {
        val light = mainLight(connected, enabled, suppression != null, status.resting, pattern, status.ambientHeld)
        return tileSubtitle(light, suppression, pattern)
    }

    @Test
    fun `tile preferences and recovery open Setup while normal launches keep the default tab`() {
        assertTrue(opensSetup(TileService.ACTION_QS_TILE_PREFERENCES))
        assertTrue(opensSetup(OPEN_SETUP_ACTION))
        assertFalse(opensSetup(Intent.ACTION_MAIN))
        assertFalse(opensSetup(null))
    }

    @Test
    fun `unusable heartbeat and off state take precedence over guard messages`() {
        val status = HelperStatus(alive = true, rendererReady = false)
        val connected = rendererConnectedForUi(status, lifecycleFenced = false)
        assertEquals(R.string.tile_no_renderer,
            tileSubtitle(connected, true, Suppression.SCREEN_ON, status, Pattern.PULSE))
        assertEquals(R.string.tile_off,
            tileSubtitle(true, false, Suppression.SCREEN_ON, status, Pattern.PULSE))
    }

    @Test
    fun `usable tile explains suppression rest timeout or the selected pattern`() {
        val status = HelperStatus(alive = true)
        assertEquals(Suppression.LOW_BATTERY.shortRes,
            tileSubtitle(true, true, Suppression.LOW_BATTERY, status, Pattern.PULSE))
        assertEquals(R.string.tile_resting,
            tileSubtitle(true, true, null, status.copy(resting = true), Pattern.PULSE))
        assertEquals(R.string.tile_timed_out,
            tileSubtitle(true, true, null, status.copy(ambientHeld = true), Pattern.PULSE))
        assertEquals(Pattern.PULSE.labelRes, tileSubtitle(true, true, null, status, Pattern.PULSE))
    }
}
