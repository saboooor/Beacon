package com.hilight.studio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlyphPatternsTest {
    private val core = com.hilight.core.Renderer()

    private fun frame(pattern: Pattern, time: Long): IntArray = core.frame(
        Ambient(pattern = pattern, color = 0xFFFFFFFF.toInt(), brightness = 1f, speedMs = 1000).toJson(),
        time, LED_COUNT,
    )

    private fun lit(frame: IntArray) = frame.count { it and 0xFFFFFF != 0 }

    @Test
    fun `meter fills progressively and pulsed patterns include a dark rest`() {
        assertEquals(0, lit(frame(Pattern.METER, 0)))
        assertEquals(4, lit(frame(Pattern.METER, 375)))
        assertEquals(8, lit(frame(Pattern.METER, 750)))
        assertEquals(0, lit(frame(Pattern.METER, 1000)))
        assertEquals(8, lit(frame(Pattern.STROBE, 0)))
        assertEquals(0, lit(frame(Pattern.STROBE, 500)))
        assertTrue(lit(frame(Pattern.HEARTBEAT, 60)) > 0)
        assertEquals(0, lit(frame(Pattern.HEARTBEAT, 650)))
    }

    @Test
    fun `bounce returns to its origin and converge remains symmetric`() {
        assertArrayEquals(frame(Pattern.BOUNCE, 0).reversedArray(), frame(Pattern.BOUNCE, 500))
        assertArrayEquals(frame(Pattern.BOUNCE, 0), frame(Pattern.BOUNCE, 1000))
        for (time in 0L..1000L step 25L) {
            val frame = frame(Pattern.CONVERGE, time)
            assertArrayEquals(frame.reversedArray(), frame)
        }
    }

    @Test
    fun patternEnumResolutionAndRoundTrip() {
        val glyphPatterns = listOf(
            Pattern.METER to "meter",
            Pattern.STROBE to "strobe",
            Pattern.HEARTBEAT to "heartbeat",
            Pattern.BOUNCE to "bounce",
            Pattern.RADAR to "radar",
            Pattern.CONVERGE to "converge",
            Pattern.GLITCH to "glitch",
        )

        for ((pat, key) in glyphPatterns) {
            assertEquals(key, pat.key)
            assertEquals(pat, Pattern.of(key))
            assertTrue(pat.usesSpeed)
            assertTrue(pat.cycleMeaningRes != null)
        }
    }

    @Test
    fun randomPatternProducesAccuratePreviewAndNotRainbow() {
        val rainbowAmbient = Ambient(pattern = Pattern.RAINBOW, speedMs = 1000, rainbowSpread = true)
        val randomAmbient = Ambient(
            pattern = Pattern.RANDOM,
            randomIntervalMs = 500,
            randomPerLed = true,
            randomSmooth = true,
        )

        val rainbowFrame = Renderer.frame(Pattern.RAINBOW, 0L, rainbowAmbient)
        val randomFrame = Renderer.frame(Pattern.RANDOM, 0L, randomAmbient)

        // Ensure random frame is visible and not identical to a rainbow wheel
        assertTrue(lit(randomFrame) > 0)
        var matchesRainbow = true
        for (i in 0 until 8) {
            if (rainbowFrame[i] != randomFrame[i]) {
                matchesRainbow = false
                break
            }
        }
        assertFalse("Random frame should not match rainbow frame", matchesRainbow)

        // Verify randomPerLed = false makes all LEDs uniform
        val uniformRandom = randomAmbient.copy(randomPerLed = false)
        val uniformFrame = Renderer.frame(Pattern.RANDOM, 0L, uniformRandom)
        val firstColor = uniformFrame[0]
        for (i in 1 until 8) {
            assertEquals("All LEDs should share same color when perLed is false", firstColor, uniformFrame[i])
        }

        // Verify randomSmooth fades over the interval
        val frameStart = Renderer.frame(Pattern.RANDOM, 0L, randomAmbient)
        val frameMid = Renderer.frame(Pattern.RANDOM, 250L, randomAmbient)
        val frameEnd = Renderer.frame(Pattern.RANDOM, 500L, randomAmbient)

        var midDiffersFromStart = false
        var midDiffersFromEnd = false
        for (i in 0 until 8) {
            if (frameMid[i] != frameStart[i]) midDiffersFromStart = true
            if (frameMid[i] != frameEnd[i]) midDiffersFromEnd = true
        }
        assertTrue("Midpoint of transition should differ from start", midDiffersFromStart)
        assertTrue("Midpoint of transition should differ from next step", midDiffersFromEnd)
    }
}
