package com.hilight.studio

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicCaptureTest {
    private var time = 0L
    private var authorized = true
    private val frames = mutableListOf<Long>()
    private val transitions = mutableListOf<MusicStatus>()
    private val events = mutableListOf<String>()
    private val silent = FloatArray(8)
    private val signal = FloatArray(8) { 1f }

    private fun source(name: String, readFrame: () -> FloatArray?): MusicSource {
        events += "open $name"
        return object : MusicSource {
            override fun read() = readFrame()
            override suspend fun close() { events += "close $name" }
        }
    }

    private fun capture(
        allowShizuku: Boolean = true,
        until: Long = 6_000,
        fallback: () -> FloatArray? = { signal },
        fallbackReady: () -> Boolean = { true },
        accept: (FloatArray, Long) -> Unit = { bands, _ -> frames += MusicLook(MusicStyle.BANDS).levels(bands) },
        openAndroid: () -> MusicSource,
    ) = runBlocking {
        MusicCapture(
            granted = { authorized },
            open = { if (it) source("Shizuku", fallback) else openAndroid() },
            now = { time },
            pause = { time += it },
            fallbackReady = fallbackReady,
        ).run(allowShizuku, until, { transitions += it }, accept)
    }

    @Test fun workingAndroidSourceKeepsQuietPassagesAndClosesAtTheDeadline() {
        val result = capture { source("Android") { if (time in 100..4000) silent else signal } }
        assertEquals(MusicStatus.TIMED_OUT, result)
        assertEquals(listOf("open Android", "close Android"), events)
        assertEquals(listOf(MusicStatus.STARTING, MusicStatus.ANDROID), transitions)
        assertTrue(0L in frames)
        assertEquals(-1L, frames.last())
    }

    @Test fun silentAndroidReleasesBeforeShizukuAndASecondSilentSourceStops() {
        val result = capture(fallback = { null }) { source("Android") { silent } }
        assertEquals(MusicStatus.UNAVAILABLE, result)
        assertTrue(time in 5000..5100)
        assertEquals(listOf("open Android", "close Android", "open Shizuku", "close Shizuku"), events)
        assertTrue(transitions.all { it == MusicStatus.STARTING })
        assertTrue(frames.all { it == 0L })
    }

    @Test fun aLostAndroidRouteSwitchesOnlyWhenAnApprovedFallbackIsAvailable() {
        for (ready in listOf(false, true)) {
            time = 0
            events.clear()
            capture(fallbackReady = { ready }) { source("Android") { if (time < 100) signal else silent } }
            assertEquals(ready, "open Shizuku" in events)
            assertEquals(if (ready) MusicStatus.SHIZUKU else MusicStatus.ANDROID, transitions.last())
        }
    }

    @Test fun unsupportedEffectAndMalformedReadsEachFallBackToRealPlaybackOnlyOnce() {
        for (failure in listOf("open", "read", "size", "nonfinite")) {
            time = 0L
            events.clear()
            frames.clear()
            val result = capture(until = 150) {
                if (failure == "open") throw UnsatisfiedLinkError()
                source("Android") {
                    when (failure) {
                        "size" -> FloatArray(7)
                        "nonfinite" -> FloatArray(8) { Float.NaN }
                        else -> error("effect died")
                    }
                }
            }
            assertEquals(MusicStatus.TIMED_OUT, result)
            assertEquals(MusicStatus.SHIZUKU, transitions.last())
            assertEquals(listOf("open Shizuku", "close Shizuku"), events.takeLast(2))
            assertEquals(if (failure == "open") 2 else 4, events.size)
            assertTrue(frames.all { it == -1L })
        }
    }

    @Test fun aMissingAudioGrantNeverOpensEitherSource() {
        authorized = false
        assertEquals(MusicStatus.AUDIO_PERMISSION, capture { source("Android") { signal } })
        assertTrue(events.isEmpty())
    }

    @Test fun losingPermissionWhileBindingOrReadingEndsCaptureWithoutReopening() {
        val result = capture {
            authorized = false
            source("Android") { signal }
        }
        assertEquals(MusicStatus.AUDIO_PERMISSION, result)
        assertEquals(listOf("open Android", "close Android"), events)
        assertTrue(frames.isEmpty())
        authorized = true
        events.clear()
        val fallback = capture(fallback = { authorized = false; signal }) { error("unsupported") }
        assertEquals(MusicStatus.AUDIO_PERMISSION, fallback)
        assertTrue(time in 500..550)
        assertEquals(listOf("open Shizuku", "close Shizuku"), events)
    }

    @Test fun optingOutStopsAfterTheAndroidAttempt() {
        val result = capture(allowShizuku = false) { source("Android") { null } }
        assertEquals(MusicStatus.UNAVAILABLE, result)
        assertEquals(listOf("open Android", "close Android"), events)
        assertFalse(MusicStatus.ANDROID in transitions)
    }

    @Test fun aStalledReaderBlanksTheLastFrameBeforeFallback() {
        val dynamics = MusicDynamics()
        val result = capture(until = 3_000, accept = { bands, at ->
            dynamics.update(bands, at)
            frames += MusicLook(MusicStyle.BANDS).levels(dynamics.levels)
        }) {
            source("Android") { when (time) {
                0L -> signal
                33L -> silent
                else -> null
            } }
        }
        assertEquals(MusicStatus.TIMED_OUT, result)
        assertTrue(frames[1] != 0L)
        assertEquals(listOf(0L, -1L), frames.drop(2).take(2))
        assertEquals(MusicStatus.SHIZUKU, transitions.last())
    }

    @Test fun cancellationAndOutputErrorsCloseTheSourceWithoutEscalatingToShizuku() {
        assertThrows(CancellationException::class.java) {
            capture { source("Android") { throw CancellationException() } }
        }
        assertEquals(listOf("open Android", "close Android"), events)
        events.clear()
        assertThrows(IllegalStateException::class.java) {
            capture(accept = { _, _ -> error("output failed") }) { source("Android") { signal } }
        }
        assertEquals(listOf("open Android", "close Android"), events)
    }
}
