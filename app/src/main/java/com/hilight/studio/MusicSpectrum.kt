package com.hilight.studio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal enum class MusicStyle { OFF, METER, BANDS, BASS, BPM }

internal data class MusicLook(
    val style: MusicStyle = MusicStyle.OFF,
    /** Zero-based frequency band assigned to each LED, clockwise from the top. */
    val bands: List<Int> = defaultBands,
    val allowShizuku: Boolean = true,
    /** Each light follows an album slot (0..7) or holds a fixed opaque ARGB colour (negative). */
    val colorSources: List<Int> = defaultColors,
) {
    fun ledColors(album: List<Int>): List<Int> =
        if (style == MusicStyle.OFF || colorSources == defaultColors) album
        else colorSources.map { source -> album.getOrNull(source) ?: source }

    fun levels(signal: FloatArray, pulse: Float = 0f): Long {
        if (style == MusicStyle.OFF) return 0
        val meter = if (style == MusicStyle.METER) {
            var sum = 0f
            var peak = 0f
            for (value in signal) {
                sum += value * value
                peak = max(peak, value)
            }
            (0.6f * sqrt(sum / LED_COUNT) + 0.4f * peak) * LED_COUNT
        } else 0f
        var packed = 0L
        for (led in 0 until LED_COUNT) {
            val level = when (style) {
                MusicStyle.METER -> meter - led
                MusicStyle.BANDS -> signal[bands[led]]
                MusicStyle.BASS -> max(signal[0], signal[1])
                MusicStyle.BPM -> pulse
                MusicStyle.OFF -> 0f
            }
            val gain = (255 * level.coerceIn(0f, 1f)).roundToInt()
            packed = packed or (gain.toLong() shl (8 * led))
        }
        return packed
    }

    companion object {
        val defaultBands = List(LED_COUNT) { it }

        val defaultColors = List(LED_COUNT) { it }

        fun restore(style: String?, bands: String?, colors: String? = null): MusicLook {
            val mapping = bands?.takeIf { it.length == LED_COUNT && it.all { ch -> ch in '0'..'7' } }
            val saved = colors?.split(',', limit = LED_COUNT + 1)?.takeIf { it.size == LED_COUNT }
            return MusicLook(
                MusicStyle.entries.find { it.name == style } ?: MusicStyle.OFF,
                mapping?.map { it - '0' } ?: defaultBands,
                colorSources = saved?.mapIndexed { index, text ->
                    text.toIntOrNull()?.takeIf { it in -0x1000000 until LED_COUNT } ?: index
                } ?: defaultColors,
            )
        }
    }
}

/**
 * Both sources feed the same octave bands. Take the strongest bin, so a wide treble band
 * doesn't look louder just because it contains more bins. All arrays are reused per session.
 */
internal class MusicSpectrum(size: Int, sampleRateHz: Int) {
    private val band = IntArray(size / 2) { bin ->
        val hz = bin.toDouble() * sampleRateHz / size
        upperHz.indexOfFirst { hz < it }
    }
    private val energy = FloatArray(LED_COUNT)
    private val peaks = FloatArray(LED_COUNT) { 0.2f }
    private val levels = FloatArray(LED_COUNT)
    private var lastMs = -1L

    /** Android packs DC and Nyquist together in bytes 0 and 1. Both are skipped. */
    fun fromAndroid(fft: ByteArray, nowMs: Long): FloatArray {
        energy.fill(0f)
        for (bin in 1 until band.size) {
            val index = band[bin]
            if (index < 0) break
            val real = fft[bin * 2].toInt()
            val imaginary = fft[bin * 2 + 1].toInt()
            energy[index] = max(energy[index], (real * real + imaginary * imaginary).toFloat())
        }
        return envelope(1f / 128, nowMs)
    }

    fun fromTransform(real: FloatArray, imaginary: FloatArray, nowMs: Long): FloatArray {
        energy.fill(0f)
        for (bin in 1 until band.size) {
            val index = band[bin]
            if (index < 0) break
            energy[index] = max(energy[index], real[bin] * real[bin] + imaginary[bin] * imaginary[bin])
        }
        return envelope(4f / real.size, nowMs) // compensate for the Hann window
    }

    private fun envelope(scale: Float, nowMs: Long): FloatArray {
        val dt = if (lastMs < 0) 0f else (nowMs - lastMs).coerceAtLeast(0).toFloat()
        lastMs = nowMs
        val decay = exp(-dt / 2200f)
        for (i in levels.indices) {
            val amplitude = (sqrt(energy[i]) * scale - 0.005f).coerceAtLeast(0f)
            peaks[i] = max(0.08f, max(amplitude, peaks[i] * decay))
            val level = amplitude / peaks[i]
            levels[i] = if (level < 0.025f) 0f else level
        }
        return levels
    }

    companion object {
        private val upperHz = listOf(100, 200, 400, 800, 1600, 3200, 6400, 16000)
    }
}

/** Only used inside the playback-only Shizuku process. No PCM leaves the process. */
internal class PlaybackSpectrum(sampleRateHz: Int) {
    private val spectrum = MusicSpectrum(SIZE, sampleRateHz)
    private val real = FloatArray(SIZE)
    private val imaginary = FloatArray(SIZE)
    private val window = FloatArray(SIZE) { ((1 - cos(2 * PI * it / (SIZE - 1))) / 65536).toFloat() }
    private val cosine = FloatArray(SIZE / 2) { cos(-2 * PI * it / SIZE).toFloat() }
    private val sine = FloatArray(SIZE / 2) { sin(-2 * PI * it / SIZE).toFloat() }

    /** Window a complete mono block and run an in-place radix-2 FFT. */
    fun analyze(samples: ShortArray, offset: Int, nowMs: Long): FloatArray {
        for (i in 0 until SIZE) {
            real[Integer.reverse(i) ushr (32 - BITS)] = samples[offset + i] * window[i]
        }
        imaginary.fill(0f)
        var half = 1
        while (half < SIZE) {
            val step = SIZE / (2 * half)
            for (start in 0 until SIZE step 2 * half) {
                for (index in 0 until half) {
                    val i = start + index
                    val j = i + half
                    val c = cosine[index * step]
                    val s = sine[index * step]
                    val a = c * real[j] - s * imaginary[j]
                    val b = s * real[j] + c * imaginary[j]
                    real[j] = real[i] - a
                    imaginary[j] = imaginary[i] - b
                    real[i] += a
                    imaginary[i] += b
                }
            }
            half *= 2
        }
        return spectrum.fromTransform(real, imaginary, nowMs)
    }

    companion object {
        private const val BITS = 10
        const val SIZE = 1 shl BITS
    }
}
