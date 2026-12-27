package com.hilight.studio

import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicDynamicsTest {
    @Test fun bothCapturePathsFindTheBeatAndUseTheSameTimeBasedFalloff() {
        val size = PlaybackSpectrum.SIZE
        val fft = ByteArray(size)
        val samples = ShortArray(size) { (24_000 * sin(4 * PI * it / size)).toInt().toShort() }
        val silent = ShortArray(size)
        for ((period, retention) in listOf(1000L to 0.60f, 500L to 0.35f, 333L to 0.10f)) {
            val android = MusicSpectrum(size, 48_000)
            val remote = PlaybackSpectrum(48_000)
            val effect = MusicDynamics()
            val playback = MusicDynamics()
            for (beat in 0..8) {
                val start = beat * period
                for (offset in 0 until period step 50) {
                    val at = start + offset
                    fft[4] = if (offset == 0L) 100 else 0
                    effect.update(android.fromAndroid(fft, at), at)
                    playback.update(remote.analyze(if (offset == 0L) samples else silent, 0, at), at)
                    if (beat < 6) continue
                    for (frame in listOf(effect, playback)) {
                        assertEquals((60_000 / period).toInt(), frame.bpm)
                        if (offset == 50L) assertEquals(retention, frame.levels[0], 0.001f)
                        if (offset == 150L) assertEquals(retention, frame.pulse, 0.001f)
                    }
                }
            }
        }
    }

    @Test fun offbeatsAndJitterDoNotDoubleTheTempoAndSilenceOrAStallClearsIt() {
        val clock = MusicDynamics()
        val look = MusicLook.restore("BPM", null)
        val signal = FloatArray(LED_COUNT)
        val random = Random(17)
        var at = 0L
        var flashes = 0
        var lit = false
        while (at < 12_000) {
            signal[0] = if (at % 500 < 80) 1f else 0f
            signal[6] = if (at % 250 < 70) 0.9f else 0f
            clock.update(signal, at)
            val full = look.levels(clock.levels, clock.pulse) == -1L
            if (at >= 6000 && full && !lit) flashes++
            lit = full
            at += random.nextLong(27, 48)
        }
        assertTrue(clock.bpm in 117..123)
        assertEquals(12, flashes)
        signal.fill(0f)
        for (time in at..at + 2000 step 40) {
            clock.update(signal, time)
            assertTrue(clock.pulse < 1f)
        }
        assertNull(clock.bpm)
        for (time in at + 2100..at + 8100 step 50) {
            signal[0] = if ((time - at - 2100) % 750 == 0L) 1f else 0f
            clock.update(signal, time)
        }
        assertEquals(80, clock.bpm)
        clock.update(signal, at + 8500)
        assertNull(clock.bpm)
        assertEquals(0L, look.levels(clock.levels, clock.pulse))
    }

    @Test fun aSustainedToneOrIrregularNoiseCannotDriveAFreeRunningPulse() {
        val clock = MusicDynamics()
        val random = Random(41)
        val signal = FloatArray(LED_COUNT) { 0.7f }
        for (at in 0L..15_000 step 33) {
            if (at > 3000) for (i in signal.indices) signal[i] = random.nextFloat()
            clock.update(signal, at)
            assertNull(clock.bpm)
            assertEquals(0f, clock.pulse)
        }
    }
}
