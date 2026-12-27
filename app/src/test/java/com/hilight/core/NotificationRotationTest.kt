package com.hilight.core

import com.hilight.studio.AppRule
import com.hilight.studio.Pattern
import com.hilight.studio.Store.ActiveNotificationAlert
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Drive the app's actual rotation payloads through the renderer with a controllable clock. */
class NotificationRotationTest {
    private var now = 0L
    private var closes = 0
    private val writes = mutableListOf<Int>()
    private val io = object : LightsBackend.SessionIo {
        override fun open(priority: Int) = true
        override fun close(): Boolean {
            closes++
            return true
        }
        override fun set(ids: IntArray, colors: IntArray): Boolean {
            writes += colors.first() and 0xFFFFFF
            return true
        }
    }
    private val lights = LightsBackend(io, IntArray(8) { it + 1 }, 33, { now }, {})
    private val engine = Engine(lights) { now }

    private fun turn(id: Long, color: Int, pattern: Pattern = Pattern.SOLID, speedMs: Int = 1000): JSONObject {
        val rule = AppRule("test", "Test", pattern = pattern, stayUntilDismissed = true, speedMs = speedMs)
        val alert = ActiveNotificationAlert("key$id", rule, color).alertJson(id, 2000)
        engine.setState(JSONObject().put("enabled", true).put("alert", alert).toString())
        return alert
    }

    private fun tick(time: Long) {
        now = time
        engine.tickForTest(time, time)
    }

    @Test
    fun lateTurnsReplaceThePreviousColourWithoutAReleaseOrBlackWrite() {
        turn(1, 0x00FF00)
        tick(0)
        tick(2000)
        tick(2125) // main thread jitter plus an ADB poll
        turn(2, 0x00FFFF)
        tick(2158)
        tick(4225)
        turn(3, 0x00FF00)
        tick(4258)
        assertEquals(listOf(0x00FF00, 0x00FF00, 0x00FF00, 0x00FFFF, 0x00FFFF, 0x00FF00), writes)
        assertEquals(0, closes)

        engine.setState("""{"enabled":true}""")
        tick(4291)
        assertFalse(lights.isSessionOpen)
        assertEquals(0, writes.last())
    }

    @Test
    fun outgoingBlinkCannotStartAnotherDarkPhaseAfterItsTurn() {
        turn(1, 0x00FF00, Pattern.BLINK, speedMs = 800)
        tick(1967)
        tick(2000) // Blink would turn off exactly when the next notification is due.
        tick(2130)
        turn(2, 0x0000FF)
        tick(2163)
        assertEquals(listOf(0x00FF00, 0x00FF00, 0x00FF00, 0x0000FF), writes)
        assertEquals(0, closes)
    }

    @Test
    fun handoffStartsOnALitFrameButKeepsTheHeartbeatRest() {
        turn(1, 0x00FF00)
        tick(0)
        now = 2000
        turn(2, 0xFF0000, Pattern.HEARTBEAT)
        tick(now)
        assertTrue(writes.last() and 0xFF0000 != 0)
        assertEquals(0, closes)
        tick(2700)
        assertEquals(0, writes.last())
    }

    @Test
    fun blackIncomingPatternNeverBorrowsThePreviousColour() {
        turn(1, 0x00FF00)
        tick(0)
        now = 2000
        turn(2, 0, Pattern.PULSE)
        tick(now)
        assertEquals(0, writes.last())
        assertFalse(lights.isSessionOpen)
    }

    @Test
    fun handoffDoesNotChangeTheStartOrDeadlineOfAFiniteAlert() {
        turn(1, 0x00FF00)
        tick(0)
        now = 500
        engine.setState(
            """{"enabled":true,"alert":{"id":2,"source":"notification","pattern":"pulse",
                "speedMs":1000,"color":255,"durationMs":500}}""",
        )
        tick(now)
        assertEquals(0, writes.last())
        tick(620)
        assertEquals(0x0000FF, writes.last())
        tick(1000)
        assertFalse(lights.isSessionOpen)
    }

    @Test
    fun aLostControllerStillTimesOut() {
        val deadline = turn(1, 0x00FF00).getLong("durationMs")
        assertTrue(deadline in 2001L..4000L)
        tick(0)
        tick(deadline)
        assertFalse(lights.isSessionOpen)
        assertEquals(0, writes.last())
    }
}
