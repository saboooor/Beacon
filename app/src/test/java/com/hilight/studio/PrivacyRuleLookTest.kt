package com.hilight.studio

import org.junit.Assert.assertEquals
import org.junit.Test

/** Test on a gradient privacy rule sends both colours, as the card strip shows them. */
class PrivacyRuleLookTest {
    @Test
    fun `the look carries both gradient colours and the timing`() {
        val rule = PrivacyRule.default(PrivacyActivity.CAMERA, "com.example.cam", "Cam").copy(
            pattern = Pattern.GRADIENT, color = 0xFF112233.toInt(), secondColor = 0xFF445566.toInt(),
            speedMs = 1_300, brightness = 0.6f,
        )
        val look = rule.effectiveLook()
        assertEquals(Pattern.GRADIENT, look.pattern)
        assertEquals(0xFF112233.toInt(), look.color)
        assertEquals(0xFF445566.toInt(), look.secondColor)
        assertEquals(1_300, look.speedMs)
        assertEquals(0.6f, look.brightness)
    }
}
