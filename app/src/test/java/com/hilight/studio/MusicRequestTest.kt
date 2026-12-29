package com.hilight.studio

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicRequestTest {
    private val music = JSONObject().put("id", 42L).put("source", "media").put("visualizer", true)
    private val inputs = OutputInputs(
        master = false, alert = null, alertIsPreview = false, alertSource = null,
        alertUntilElapsed = 0L, foreground = null, guards = GuardState(), priority = 0,
        ambient = Ambient(), ambientTimeoutMs = 30_000, dim = 1f, privacyRules = emptyList(),
        nowElapsed = 1_000L, independent = music,
    )

    @Test fun onlySelectedMediaCanStartAndMasterIsIndependent() {
        fun request(data: OutputInputs) = planOutput(data).musicRequest(sample = false, allowShizuku = true)
        assertEquals(MusicRequest(42L, false, true, 30_000), request(inputs))
        assertNull(request(inputs.copy(independent = null)))
        assertNull(request(inputs.copy(independent = JSONObject().put("source", "media"))))
        assertNull(request(inputs.copy(independent = JSONObject().put("source", "charging").put("visualizer", true))))
        assertNull(request(inputs.copy(alert = JSONObject(), alertUntilElapsed = 2_000)))
        assertNull(request(inputs.copy(master = true, foreground = JSONObject())))
        assertNull(request(inputs.copy(guards = GuardState(screenOffOnly = true, screenOn = true))))
        assertNull(request(inputs.copy(guards = GuardState(powerSaveMode = true))))
        assertEquals(request(inputs), request(inputs.copy(alert = JSONObject(), alertUntilElapsed = 900)))
    }

    @Test fun onlyLiveOutputKeepsTheServiceRunning() {
        assertTrue(needsMusicService(MusicStatus.STARTING, Transport.ADB))
        assertTrue(needsMusicService(MusicStatus.ANDROID, Transport.ROOT))
        assertFalse(needsMusicService(MusicStatus.ANDROID, null)) // On-screen preview only.
        assertFalse(needsMusicService(MusicStatus.SAMPLE, Transport.SHIZUKU))
        assertFalse(needsMusicService(MusicStatus.TIMED_OUT, Transport.SHIZUKU))
        assertFalse(needsMusicService(MusicStatus.UNAVAILABLE, Transport.ADB))
    }

    @Test fun simulationAndSafetyOptionsPropagateToTheWorker() {
        val plan = planOutput(inputs.copy(safetyGuardsDisabled = true))
        assertEquals(MusicRequest(42L, true, false, 0), plan.musicRequest(sample = true, allowShizuku = false))
        val look = MusicLook(MusicStyle.BANDS)
        assertNotEquals(look.sampleLevels(0), look.sampleLevels(300))
        val beat = MusicLook(MusicStyle.BPM)
        assertEquals(-1L, beat.sampleLevels(0))
        assertEquals(0L, beat.sampleLevels(490))
        assertEquals(-1L, beat.sampleLevels(500))
    }

    @Test fun onlyAChangeOfTrackPaletteOrSourceNeedsANewStream() {
        val track = MediaTrackInfo(
            "title", "artist", "player", true, null, List(8) { it }, primaryColor = 0, secondaryColor = 1,
        )
        val key = track.musicKey(false)
        assertEquals(key, track.copy(positionMs = 3_000, lastPositionUpdateTime = 990).musicKey(false))
        assertNotEquals(key, track.musicKey(true))
        assertNotEquals(key, track.copy(title = "next").musicKey(false))
        assertNotEquals(key, track.copy(colors = track.colors.reversed()).musicKey(false))
    }
}
