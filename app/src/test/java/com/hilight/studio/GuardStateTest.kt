package com.hilight.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GuardStateTest {

    private fun GuardState.effects(pct: Int) =
        permissions(quietBrightness(quietEnabled, quietDim, inQuietWindow, pct))

    @Test
    fun `face down gate defaults off and fails closed when enabled`() {
        assertNull(GuardState(faceDown = false).suppression())
        assertEquals(
            Suppression.NOT_FACE_DOWN,
            GuardState(faceDownOnly = true, faceDown = false).suppression(),
        )
        assertNull(GuardState(faceDownOnly = true, faceDown = true).suppression())
    }

    @Test
    fun `screen off explanation keeps its existing priority`() {
        assertEquals(
            Suppression.SCREEN_ON,
            GuardState(
                screenOffOnly = true,
                screenOn = true,
                faceDownOnly = true,
                faceDown = false,
            ).suppression(),
        )
    }

    @Test
    fun `manual preview bypasses only face down gate`() {
        val faceGate = GuardState(faceDownOnly = true, faceDown = false)
        val batteryGate = faceGate.copy(batteryPct = 1)

        assertNull(faceGate.outputSuppression(true, AlertSource.PREVIEW))
        assertEquals(
            Suppression.NOT_FACE_DOWN,
            faceGate.outputSuppression(true, AlertSource.NOTIFICATION),
        )
        assertEquals(
            Suppression.LOW_BATTERY,
            batteryGate.outputSuppression(true, AlertSource.PREVIEW),
        )
        assertNull(faceGate.previewSuppressionReason())
        assertEquals(Suppression.LOW_BATTERY, batteryGate.previewSuppressionReason())
    }

    @Test
    fun `preview warnings cover quiet hours saver and low battery`() {
        assertEquals(
            Suppression.QUIET_HOURS,
            GuardState(quietEnabled = true, inQuietWindow = true).previewSuppressionReason(),
        )
        assertEquals(
            Suppression.POWER_SAVER,
            GuardState(powerSaveMode = true).previewSuppressionReason(),
        )
        assertEquals(
            Suppression.LOW_BATTERY,
            GuardState(batteryPct = 1).previewSuppressionReason(),
        )
        assertNull(
            GuardState(
                quietEnabled = true,
                quietDim = true,
                inQuietWindow = true,
            ).previewSuppressionReason(),
        )
    }

    @Test
    fun `settings suppression reasons route to their owning section`() {
        assertEquals(SettingsSuppressionSection.GLOW, Suppression.SCREEN_ON.settingsSection())
        assertEquals(SettingsSuppressionSection.GLOW, Suppression.NOT_FACE_DOWN.settingsSection())
        assertEquals(SettingsSuppressionSection.PAUSE, Suppression.QUIET_HOURS.settingsSection())
        assertEquals(SettingsSuppressionSection.PAUSE, Suppression.POWER_SAVER.settingsSection())
        assertEquals(SettingsSuppressionSection.PAUSE, Suppression.LOW_BATTERY.settingsSection())
    }

    @Test
    fun `battery saver pauses output even while charging unless opted out`() {
        // Store reports 100 percent while charging, which bypasses the level guard.
        val charging = GuardState(batteryPct = 100, batteryMinPct = 50)
        assertNull(charging.suppression())
        val saver = charging.copy(powerSaveMode = true)
        assertEquals(Suppression.POWER_SAVER, saver.suppression())
        assertNull(saver.copy(saverGuard = false).suppression())
    }

    @Test
    fun `the default threshold only bites in single digits`() {
        // the reported case: 10 or 11 percent off the charger used to go dark at the old 20 default
        assertNull(GuardState(batteryPct = 11).suppression())
        assertNull(GuardState(batteryPct = 10).suppression())
        assertEquals(Suppression.LOW_BATTERY, GuardState(batteryPct = 9).suppression())
    }

    @Test
    fun `a custom threshold is exclusive and can be disabled`() {
        val atLimit = GuardState(batteryPct = 25, batteryMinPct = 25)
        val low = atLimit.copy(batteryPct = 24)
        assertNull(atLimit.suppression())
        assertEquals(Suppression.LOW_BATTERY, low.suppression())
        assertNull(low.copy(batteryGuard = false).suppression())
    }

    @Test
    fun `screen-off-only outranks every power rule`() {
        assertEquals(
            Suppression.SCREEN_ON,
            GuardState(
                screenOffOnly = true,
                screenOn = true,
                powerSaveMode = true,
                batteryPct = 1,
            ).suppression(),
        )
    }

    @Test
    fun `quiet hours silence ambient and alerts unless set to dim`() {
        val quiet = GuardState(quietEnabled = true, inQuietWindow = true)
        assertEquals(Suppression.QUIET_HOURS, quiet.suppression())
        assertNull(quiet.copy(quietDim = true).suppression())
        assertEquals(Suppression.QUIET_HOURS, quiet.copy(powerSaveMode = true).suppression())
    }

    @Test
    fun `the screen-off-only switch darkens the always-on look but not a flash`() {
        val s = GuardState(screenOffOnly = true, screenOn = true)
        assertEquals(Suppression.SCREEN_ON, s.suppression())
        assertNull(s.alertSuppression())
        assertNull(s.outputSuppression(true, AlertSource.NOTIFICATION))
    }

    @Test
    fun `entering and leaving a dim window changes output without a pause`() {
        val day = GuardState(quietEnabled = true, quietDim = true)
        val night = day.copy(inQuietWindow = true)
        assertEquals(true, day.effects(12).ambient)
        assertEquals(true, night.effects(12).ambient)
        assertEquals(1f, day.effects(12).dim, 0f)
        assertEquals(0.12f, night.effects(12).dim, 0f)
        assertEquals(day.effects(12), night.copy(quietEnabled = false).effects(12))
    }

    @Test
    fun `screen-on ambient suppression cannot mask other reasons to suppress an alert`() {
        val screen = GuardState(screenOffOnly = true, screenOn = true)
        val before = screen.effects(10)
        for ((state, reason) in listOf(
            screen.copy(powerSaveMode = true) to Suppression.POWER_SAVER,
            screen.copy(quietEnabled = true, inQuietWindow = true) to Suppression.QUIET_HOURS,
            screen.copy(batteryPct = 2) to Suppression.LOW_BATTERY,
            screen.copy(faceDownOnly = true) to Suppression.NOT_FACE_DOWN,
        )) {
            assertEquals(reason, state.alertSuppression())
            val after = state.effects(10)
            assertEquals(before.ambient, after.ambient)
            assertNotEquals(before.alert, after.alert)
        }
    }

    @Test
    fun `preview guards still change behind a face down gate and normal battery drift is ignored`() {
        val face = GuardState(faceDownOnly = true, faceDown = false, batteryPct = 52)
        assertEquals(face.effects(10), face.copy(batteryPct = 51).effects(10))
        val low = face.copy(batteryPct = 1).effects(10)
        assertEquals(face.effects(10).alert, low.alert)
        assertEquals(false, low.preview)
        assertEquals(Suppression.LOW_BATTERY, face.copy(batteryPct = 1).previewSuppressionReason())
    }
}
