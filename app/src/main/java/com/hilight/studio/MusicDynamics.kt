package com.hilight.studio

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/** One clock per source. The Android effect and Shizuku return the same eight unsmoothed levels. */
internal class MusicDynamics {
    private val previous = FloatArray(LED_COUNT)
    val levels = FloatArray(LED_COUNT)
    private var lastFrame = -1L
    private var averageRise = 0f
    private val tempo = MusicTempo()
    private var lastPulse = -1L
    val bpm: Int? get() = tempo.period?.let { (60_000f / it).roundToInt() }
    var pulse = 0f
        private set

    fun update(signal: FloatArray, now: Long) {
        var dt = if (lastFrame < 0) 0L else now - lastFrame
        if (dt !in 0L until 400L) {
            // A stalled capture must not extrapolate beats across the gap.
            dt = 0
            previous.fill(0f)
            levels.fill(0f)
            tempo.clear()
            averageRise = 0f
            lastPulse = -1
        }
        lastFrame = now

        // Positive energy changes emphasize attacks over sustained notes. Give kicks more
        // weight than subdivisions in the high bands, without requiring bass for a beat.
        var rise = 0f
        var audible = false
        for (i in signal.indices) {
            val energy = signal[i] * signal[i]
            rise += (energy - previous[i]).coerceAtLeast(0f) * if (i < 2) 1f else 0.25f
            previous[i] = energy
            if (signal[i] > 0f) audible = true
        }
        val strength = if (rise > max(0.15f, averageRise * 2f)) rise else 0f
        averageRise += (rise - averageRise) * (1f - exp(-dt / 600f))
        val attack = tempo.observe(now, strength)
        val period = tempo.period
        val age = now - lastPulse
        if (period == null) {
            lastPulse = -1
        } else if (attack && (lastPulse < 0 || age >= period * 0.8f)) {
            lastPulse = now
        } else if (audible && age in period..(period + 80)) {
            // Bridge a weak hit, but never generate fresh pulses during silence.
            lastPulse += period
        }

        // vc-addon's retention is per 50 ms. Our input cadence varies with the capture route.
        val rate = bpm
        val release = if (rate == null) exp(-dt / 110f) else retention(rate).pow(dt / 50f)
        for (i in levels.indices) {
            val value = max(signal[i], levels[i] * release)
            levels[i] = if (value < 0.025f) 0f else value
        }
        pulse = if (rate == null || lastPulse < 0) 0f else beatLevel(now - lastPulse, rate)
    }

    companion object {
        private fun retention(bpm: Int): Float =
            ((0.85f - bpm.coerceIn(60, 180) / 240f) * 100).roundToInt() / 100f

        // Hold for one ADB / root poll, then decay independently of the sampling interval.
        fun beatLevel(age: Long, bpm: Int): Float =
            retention(bpm).pow((age - 100).coerceAtLeast(0) / 50f)
    }
}

/** Sparse autocorrelation of recent attacks, using elapsed time rather than a fixed frame rate. */
private class MusicTempo {
    private data class Hit(val time: Long, val strength: Float)

    private val hits = ArrayDeque<Hit>()
    private var lastEstimate = -1L
    private var candidate: Long? = null
    var period: Long? = null
        private set

    fun clear() {
        hits.clear()
        candidate = null
        period = null
        lastEstimate = -1
    }

    fun observe(now: Long, strength: Float): Boolean {
        val last = hits.lastOrNull()
        if (last != null && now - last.time > 1500) clear()
        if (strength == 0f) return false
        if (last != null && now - last.time < 135) {
            if (strength <= last.strength) return false
            hits.removeLast()
        }
        while (hits.isNotEmpty() && now - hits.first().time > 6000) hits.removeFirst()
        hits.addLast(Hit(now, strength))
        if (hits.size >= 4 && (lastEstimate < 0 || now - lastEstimate >= 450)) {
            lastEstimate = now
            val next = estimate()
            val current = period
            val pending = candidate
            if (next == null) {
                if (pending == null) period = null
            } else if (current != null && abs(next - current) < current / 10) {
                period = (2 * current + next + 1) / 3
            } else if (pending != null && abs(next - pending) < next / 10) {
                period = next
            }
            candidate = next
        }
        return true
    }

    private fun estimate(): Long? {
        var power = 0f
        for (hit in hits) power += hit.strength * hit.strength
        var best = power * 0.46f
        var result: Long? = null
        // Search 50–200 BPM. Nearby samples contribute to the same peak despite scheduling
        // jitter. Prefer the shorter period when its double scores almost equally well.
        for (lag in 300..1200 step 20) {
            var score = 0f
            var weighted = 0f
            var count = 0
            for (i in 1 until hits.size) {
                val hit = hits[i]
                for (j in i - 1 downTo 0) {
                    val distance = hit.time - hits[j].time
                    if (distance > lag + 65) break
                    val error = abs(distance - lag)
                    if (error >= 65) continue
                    val weight = hit.strength * hits[j].strength * (1f - error * error / 4225f)
                    weighted += weight * distance
                    score += weight
                    count++
                }
            }
            val margin = if (result != null && lag > result * 1.5) 0.12f else 0.02f
            if (count >= 3 && score > best + power * margin) {
                best = score
                result = (weighted / score).roundToInt().coerceIn(300, 1200).toLong()
            }
        }
        return result
    }
}
