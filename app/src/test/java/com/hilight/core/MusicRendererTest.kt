package com.hilight.core

import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicRendererTest {
    private var now = 100L
    private var colors = List(8) { 0 }
    private val io = object : LightsBackend.SessionIo {
        override fun open(priority: Int) = true
        override fun close() = true
        override fun set(ids: IntArray, colors: IntArray): Boolean {
            this@MusicRendererTest.colors = colors.map { it and 0xffffff }
            return true
        }
    }
    private val lights = LightsBackend(io, IntArray(8) { it + 1 }, 33, { now }, {})
    private val engine = Engine(lights) { now }

    private fun select(
        id: Long = 11L,
        enabled: Boolean = true,
        source: String = "media",
        dim: Double = 1.0,
        palette: List<Long> = List(8) { 0xffff0000L },
    ) {
        val alert = JSONObject().put("id", id).put("source", source).put("durationMs", 0)
            .put("pattern", "custom").put("visualizer", true)
            .put("colors", JSONArray(palette))
        engine.setState(
            JSONObject().put("enabled", enabled).put("alert", alert).put("ambientTimeoutMs", 1000)
                .put("dim", dim).toString(),
        )
    }

    private fun tick(time: Long = now) {
        now = time
        engine.tickForTest(now, now)
    }

    @Test fun scalesThePaletteBeforeDimmingAndPreservesTheHighByte() {
        select()
        tick()
        assertFalse(lights.isSessionOpen)
        engine.setMusicLevels(11, now, (255L shl 56) or 0x80ff)
        tick(133)
        assertEquals(listOf(0xff0000, 0x800000, 0, 0, 0, 0, 0, 0xff0000), colors)
        select(dim = 0.5)
        tick(166)
        assertTrue((colors[1] shr 16) in 63..64)
        assertTrue((colors.last() shr 16) in 127..128)
    }

    @Test fun ignoresOldWrongAndFuturePacketsThenFailsDarkAndWakesOnFreshLevels() {
        select()
        now = 150
        engine.setMusicLevels(11, now, 255)
        engine.setMusicLevels(11, now - 1, -1)
        engine.setMusicLevels(11, now, -1)
        engine.setMusicLevels(11, now + 1, -1)
        engine.setMusicLevels(12, now, -1)
        tick(549)
        assertEquals(listOf(0xff0000) + List(7) { 0 }, colors)
        tick(550)
        assertFalse(lights.isSessionOpen)
        assertTrue(colors.all { it == 0 })
        engine.setMusicLevels(11, now, -1)
        tick(583)
        assertTrue(lights.isSessionOpen)
        assertTrue(colors.all { it == 0xff0000 })
    }

    @Test fun aGuardAndAnInterveningNotificationCannotReplayOldMusic() {
        select()
        engine.setMusicLevels(11, now, -1)
        tick()
        select(enabled = false)
        tick(140)
        assertFalse(engine.wantsMusicLevels())
        engine.setMusicLevels(11, now, -1)
        now = 180
        select()
        engine.setMusicLevels(11, 140, -1)
        tick()
        assertTrue(colors.all { it == 0 })
        select(id = 12, source = "notification")
        assertFalse(engine.wantsMusicLevels())
        engine.setMusicLevels(12, now, 0)
        tick(220)
        assertTrue(colors.all { it == 0xff0000 })
        select()
        engine.setMusicLevels(11, 219, -1)
        tick()
        assertTrue(colors.all { it == 0 })
    }

    @Test fun livePaletteEditsKeepTheFrameWithoutExtendingTheTimeLimitOrRevivingAClearedLayer() {
        select()
        for (time in 100L..1100L step 100L) {
            now = time
            if (time == 600L) {
                // Edit during a partially lit frame. No new levels arrive until the next tick.
                select(palette = List(8) { if (it == 0) 0xff00ff00L else 0xff0000ffL })
                tick()
                assertEquals(listOf(0x008000, 0x0000ff, 0, 0, 0, 0, 0, 0), colors)
            } else {
                engine.setMusicLevels(11, now, 0xff80)
                tick()
            }
        }
        assertFalse(engine.wantsMusicLevels())
        assertFalse(lights.isSessionOpen)
        engine.setMusicLevels(11, now, -1)
        tick(1200)
        assertTrue(colors.all { it == 0 })
        select(id = 13)
        engine.setState("""{"enabled":true}""")
        engine.setMusicLevels(13, now, -1)
        tick(1250)
        assertFalse(lights.isSessionOpen)
    }

    @Test fun fileBridgeRejectsPartialAndTornPacketsAndAcceptsExactlyOneFreshFrame() {
        select()
        val file = File.createTempFile("music-frame", ".bin")
        try {
            val reader = MusicFrame()
            val packet = MusicFrame().encode(11, now, -1)
            assertEquals(32, packet.size)
            file.writeBytes(packet.copyOf(16))
            reader.read(file, engine)
            file.writeBytes(packet.copyOf().also { it[31] = 0 })
            reader.read(file, engine)
            tick()
            assertFalse(lights.isSessionOpen)
            file.writeBytes(packet)
            reader.read(file, engine)
            tick(133)
            assertTrue(colors.all { it == 0xff0000 })
            now = 500
            reader.read(file, engine)
            tick()
            assertFalse(lights.isSessionOpen)
        } finally {
            file.delete()
        }
    }
}
