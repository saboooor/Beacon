package com.hilight.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargingBatteryIndicatorTest {

    @Test
    fun `batteryGradientColor intermediate leds transition smoothly`() {
        val red = Store.batteryGradientColor(0, 8)
        val yellowGreen = Store.batteryGradientColor(4, 8)
        val green = Store.batteryGradientColor(7, 8)

        assertEquals(Store.BATTERY_COLOR_RED, red)
        assertEquals(Store.BATTERY_COLOR_GREEN, green)
        // Red channel decreases from red towards green, green channel increases
        assertTrue(((red shr 16) and 0xFF) >= ((green shr 16) and 0xFF))
        assertTrue(((green shr 8) and 0xFF) > ((red shr 8) and 0xFF))
        assertTrue(((yellowGreen shr 8) and 0xFF) > ((red shr 8) and 0xFF))
    }

    @Test
    fun `the charging gauge rounds up to whole LEDs with one visible at zero`() {
        val gradient = List(LED_COUNT) { Store.batteryGradientColor(it, LED_COUNT) }
        for ((level, lit) in listOf(0 to 1, 12 to 1, 13 to 2, 50 to 4, 75 to 6, 100 to 8)) {
            val expected = gradient.take(lit) + List(LED_COUNT - lit) { 0 }
            assertEquals("$level%", expected, Store.computeChargingPerLed(level))
        }
    }

    @Test
    fun `computeChargingPerLed with custom colors uses custom colors`() {
        val customColors = List(LED_COUNT) { 0xFF0000FF.toInt() + it }
        val fifty = Store.computeChargingPerLed(50, customColors)
        assertEquals(4, fifty.count { it != 0 })
        assertEquals(customColors[0], fifty[0])
        assertEquals(customColors[3], fifty[3])
        assertEquals(0, fifty[4])
    }
}
