package com.hilight.studio

import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicSpectrumTest {
    private val size = PlaybackSpectrum.SIZE
    private val rate = 48_000
    private val fft = ByteArray(size)

    private fun unpack(packed: Long) = List(LED_COUNT) { (packed ushr (it * 8)).toInt() and 255 }

    @Test fun signedRealAndImaginaryBinsMapToEachOctaveAtTheActualSampleRate() {
        listOf(1, 3, 6, 12, 24, 50, 100, 200).forEachIndexed { expected, bin ->
            fft.fill(0)
            fft[2 * bin + expected % 2] = -128
            val bands = MusicSpectrum(size, rate).fromAndroid(fft, 0)
            assertEquals(List(8) { if (it == expected) 1f else 0f }, bands.toList())
        }
        fft.fill(0)
        fft[10] = 100 // Bin 5 is 234 Hz at 48 kHz and 156 Hz at 32 kHz.
        assertEquals(1f, MusicSpectrum(size, rate).fromAndroid(fft, 0)[2])
        assertEquals(1f, MusicSpectrum(size, 32_000).fromAndroid(fft, 0)[1])
    }

    @Test fun dcNyquistAndOutOfRangeBinsAreSilentAndPeaksDecayWithTime() {
        fft[0] = 120
        fft[1] = -120
        fft[800] = 127
        val spectrum = MusicSpectrum(size, rate)
        assertTrue(spectrum.fromAndroid(fft, 0).all { it == 0f })
        fft[6] = 96
        val dynamics = MusicDynamics()
        dynamics.update(spectrum.fromAndroid(fft, 30), 30)
        assertEquals(1f, dynamics.levels[1])
        fft[6] = 0
        dynamics.update(spectrum.fromAndroid(fft, 140), 140)
        assertTrue(dynamics.levels[1] in 0.36f..0.38f)
        dynamics.update(spectrum.fromAndroid(fft, 600), 600)
        assertTrue(dynamics.levels.all { it == 0f })
    }

    @Test fun remotePcmTransformUsesLatestCompleteBlockAndSameFrequencyRanges() {
        val samples = ShortArray(size * 2) { index ->
            val bin = if (index < size) 12 else 100
            (24_000 * sin(2 * PI * bin * index / size)).toInt().toShort()
        }
        val spectrum = PlaybackSpectrum(rate)
        assertEquals(1f, spectrum.analyze(samples, 0, 0)[3])
        val levels = spectrum.analyze(samples, size, 600)
        assertEquals(List(8) { if (it == 6) 1f else 0f }, levels.toList())
        samples.fill(0)
        assertTrue(spectrum.analyze(samples, 0, 1200).all { it == 0f })
    }

    @Test fun meterFillsClockwiseWithAPartialLeadingLedAndBassRejectsTreble() {
        val meter = MusicLook(MusicStyle.METER)
        assertEquals(0L, meter.levels(FloatArray(8)))
        assertEquals(-1L, meter.levels(FloatArray(8) { 1f }))
        assertEquals(
            listOf(255, 255, 255, 128, 0, 0, 0, 0),
            unpack(meter.levels(FloatArray(8) { 3.5f / 8 })),
        )
        val bass = MusicLook(MusicStyle.BASS)
        val signal = FloatArray(8) { if (it < 2) 0f else 1f }
        assertEquals(0L, bass.levels(signal))
        signal[0] = 0.25f
        signal[1] = 0.5f
        assertEquals(List(8) { 128 }, unpack(bass.levels(signal)))
        assertEquals(0L, MusicLook().levels(signal))
    }

    @Test fun albumSlotsFollowNewArtworkAndOpaqueColorsSurviveTrackAndStyleChanges() {
        val blue = 0xFF0000FF.toInt()
        val black = 0xFF000000.toInt()
        val sources = listOf(7, 7, blue, black, 1, 3, 4, 0)
        val look = MusicLook.restore("BANDS", "70123457", sources.joinToString(","))
        val album = List(8) { 0xFF112200.toInt() + it }
        for (art in listOf(album, album.reversed())) {
            val expected = listOf(art[7], art[7], blue, black, art[1], art[3], art[4], art[0])
            for (style in MusicStyle.entries) {
                assertEquals(if (style == MusicStyle.OFF) art else expected, look.copy(style = style).ledColors(art))
            }
        }
        val damaged = MusicLook.restore("BANDS", null, "7,8,wrong,-2147483648,-1,5,6,7")
        assertEquals(listOf(7, 1, 2, 3, -1, 5, 6, 7), damaged.colorSources)
        assertEquals(album, MusicLook.restore("BANDS", null, "7,0").ledColors(album))
    }

    @Test fun customAssignmentsCanRepeatAndCorruptPreferencesCannotIndexOutsideTheSpectrum() {
        val look = MusicLook.restore("BANDS", "70123457")
        val signal = FloatArray(8).also { it[7] = 1f }
        assertEquals(listOf(255, 0, 0, 0, 0, 0, 0, 255), unpack(look.levels(signal)))
        listOf(null, "01", "012345678", "nan34567", "81234567").forEach {
            assertEquals(MusicLook(), MusicLook.restore("unknown", it))
        }
        assertEquals(MusicLook(), MusicLook.restore(null, null))
    }
}
