package com.hilight.studio

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class ChargingControlsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun changingModesPreservesTheSavedStyleAndPalette() {
        val original = DeviceSignalSettings(
            chargingEnabled = true, chargingPattern = Pattern.COMET, chargingColorByLevel = true,
            chargingPerLed = List(LED_COUNT) { 0xFF2266FF.toInt() }, chargingBreathe = true,
        )
        var settings by mutableStateOf(original)
        compose.setContent {
            MaterialTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    ChargingControls(settings, 42) { change -> settings = change(settings) }
                }
            }
        }

        val continuous = compose.onNodeWithText("Show 24/7 while charging")
        val perLed = compose.onNodeWithText("Per-LED charging colours")
        val style = compose.onNodeWithText("Charging style")
        style.assertExists()
        continuous.performClick()
        style.assertDoesNotExist()
        compose.onNodeWithText("Breathe active LED").assertExists()
        perLed.performClick()
        compose.onNodeWithContentDescription("LED 8").performScrollTo().performClick().assertIsSelected()
        perLed.performScrollTo().performClick()
        continuous.performScrollTo().performClick()
        style.assertExists()
        assertEquals(original, settings)
    }
}
