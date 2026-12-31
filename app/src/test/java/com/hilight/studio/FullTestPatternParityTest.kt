package com.hilight.studio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every pattern: the in-app preview draws exactly what the renderer sends to the LEDs. */
class FullTestPatternParityTest {
    private val core = com.hilight.core.Renderer()
    private val times = (0L..9000L step 53L) + listOf(33L, 50L, 51L, 60_000L, 3_600_000L, 8_000_000_000L)

    private fun looks(pattern: Pattern): List<Ambient> {
        val base = Ambient(pattern = pattern, color = 0xFF7C4DFF.toInt(), secondColor = 0xFF00E5FF.toInt())
        val perLed = listOf(0xFFFF1744, 0xFFFF6D00, 0xFFFFD600, 0xFF00E676,
            0xFF00E5FF, 0xFF2979FF, 0xFF7C4DFF, 0xFFFFFFFF).map { it.toInt() }
        val out = mutableListOf(base.copy(speedMs = 60, brightness = 0f))
        for (speed in listOf(150, 2500, 8000)) for (brightness in listOf(Ambient.MIN_BRIGHTNESS, 0.7f, 1f)) {
            out += base.copy(speedMs = speed, brightness = brightness)
        }
        when (pattern) {
            Pattern.RAINBOW -> out += listOf(base.copy(rainbowSpread = false), base.copy(rainbowSpread = true))
            Pattern.CUSTOM, Pattern.GRADIENT -> for (rot in listOf(0, 49, 50, 51, 500, 4000)) {
                out += base.copy(perLed = perLed, rotateMs = rot, brightness = 0.4f)
                out += base.copy(perLed = perLed, rotateMs = rot, rotateFade = true)
            }
            Pattern.RANDOM -> for (smooth in listOf(true, false)) for (each in listOf(true, false)) {
                out += base.copy(randomSmooth = smooth, randomPerLed = each, randomIntervalMs = 700, randomSaturation = 0.4f)
            }
            else -> Unit
        }
        return out
    }

    @Test
    fun `every pattern previews exactly what the LEDs show`() {
        // Random colours differ by design. All other previews must match exactly, including alpha.
        for (pattern in Pattern.entries - Pattern.RANDOM) for (look in looks(pattern)) {
            val config = look.toJson()
            val first = if (Renderer.isStatic(pattern, look)) Renderer.frame(pattern, 0, look) else null
            for (time in times) {
                val preview = Renderer.frame(pattern, time, look)
                val device = core.frame(config, time, LED_COUNT)
                if (!device.contentEquals(preview)) assertArrayEquals("$look at $time ms", device, preview)
                if (first != null) assertArrayEquals("Static $pattern changed at $time ms", first, preview)
            }
        }
    }

    @Test
    fun `every look survives the saved-preferences round trip`() {
        for (pattern in Pattern.entries) for (look in looks(pattern)) {
            val expected = look.copy(brightness = look.brightness.coerceAtLeast(Ambient.MIN_BRIGHTNESS))
            assertEquals(expected, Ambient.fromJson(look.toPrefsJson()))
        }
    }

    @Test
    fun `off is always dark and brightness only scales RGB`() {
        for (t in times) assertTrue(Renderer.frame(Pattern.OFF, t, Ambient()).all { it and 0xFFFFFF == 0 })
        val full = core.frame(Ambient(pattern = Pattern.SOLID, color = 0xFFC86432.toInt(), brightness = 1f).toJson(), 0, LED_COUNT)
        val half = core.frame(Ambient(pattern = Pattern.SOLID, color = 0xFFC86432.toInt(), brightness = 0.5f).toJson(), 0, LED_COUNT)
        for (i in 0 until LED_COUNT) for (shift in listOf(16, 8, 0)) {
            val f = (full[i] ushr shift) and 255; val h = (half[i] ushr shift) and 255
            assertTrue("led $i shift $shift: $f vs $h", kotlin.math.abs(f / 2 - h) <= 1)
        }
    }
}
