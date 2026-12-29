package com.hilight.studio

import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import com.hilight.core.MusicFrame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import kotlin.math.cos

/** Ignore progress and artwork bitmap churn for the same active palette. */
internal data class MusicTrackKey(
    val player: String?,
    val title: String?,
    val artist: String?,
    val colors: List<Int>,
    val sample: Boolean,
)

internal fun MediaTrackInfo.musicKey(sample: Boolean) = MusicTrackKey(packageName, title, artist, colors, sample)

/** An output plan can select a stream, never an individual audio frame. */
internal data class MusicRequest(
    val id: Long,
    val sample: Boolean,
    val allowShizuku: Boolean,
    val limitMs: Long,
)

internal fun OutputPlan.musicRequest(sample: Boolean, allowShizuku: Boolean): MusicRequest? {
    val layer = intent.alert ?: return null
    if (!rendererEnabled || layer !== inputs.independent || !layer.optBoolean("visualizer") ||
        layer.optString("source") != "media"
    ) return null
    return MusicRequest(
        layer.getLong("id"), sample, allowShizuku,
        if (inputs.safetyGuardsDisabled) 0L else inputs.ambientTimeoutMs.toLong(),
    )
}

/** Only real playback feeding a connected renderer needs frames when the screen is off. */
internal fun needsMusicService(status: MusicStatus, route: Transport?): Boolean =
    route != null && route != Transport.AUTO && when (status) {
        MusicStatus.STARTING, MusicStatus.ANDROID, MusicStatus.SHIZUKU -> true
        else -> false
    }

/** A silent demonstration that exercises the same LED mapping without opening either audio source. */
internal fun sampleBands(timeMs: Long): FloatArray = FloatArray(LED_COUNT) { index ->
    val wave = (0.5 + 0.5 * cos(timeMs * 0.005 - index * 0.9)).toFloat()
    wave * wave
}

internal fun MusicLook.sampleLevels(timeMs: Long): Long {
    // A steady 120 BPM pulse even when the sample is only drawn on screen.
    val pulse = if (style == MusicStyle.BPM) MusicDynamics.beatLevel(timeMs % 500, 120) else 0f
    return levels(sampleBands(timeMs), pulse)
}

/**
 * One capture at a time for the process-wide Store. collectLatest closes the previous source
 * before starting another one, including when a rule temporarily takes the lights.
 */
internal class MusicVisualizer(
    private val context: Context,
    private val look: () -> MusicLook,
    private val transport: StateFlow<Transport?>,
    private val sendBinder: (Long, Long, Long) -> Unit,
    onOutputChanged: (Boolean) -> Unit,
) {
    private val request = MutableStateFlow<MusicRequest?>(null)
    private val _status = MutableStateFlow(MusicStatus.IDLE)
    private val _levels = MutableStateFlow<Long?>(null)
    private val _bpm = MutableStateFlow<Int?>(null)
    val bpm = _bpm.asStateFlow()
    val status = _status.asStateFlow()
    val levels = _levels.asStateFlow()

    init {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        // Android can freeze a bound notification listener while the screen is off. The
        // app still has to deliver fresh levels even when Shizuku owns the audio source.
        scope.launch(Dispatchers.Main.immediate) {
            combine(status, transport, ::needsMusicService).collect(onOutputChanged)
        }
        scope.launch {
            // No capture in the background when neither a renderer nor a live preview can use it.
            combine(request, transport, _levels.subscriptionCount) { next, route, previews ->
                next?.takeIf { route != null || previews > 0 }
            }.distinctUntilChanged().collectLatest { next ->
                _levels.value = null
                // Going idle between two tracks would restart the foreground service.
                if (next == null) {
                    _status.value = MusicStatus.IDLE
                } else {
                    try {
                        run(next)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // A failed output must not kill the collector for the next track.
                        _status.value = MusicStatus.UNAVAILABLE
                    }
                }
            }
        }
    }

    fun select(next: MusicRequest?) {
        request.value = next
    }

    private suspend fun run(active: MusicRequest) {
        val start = SystemClock.elapsedRealtime()
        val until = if (active.limitMs > 0) start + active.limitMs else Long.MAX_VALUE
        val bridge = MusicBridgeWriter(context)
        fun display(gains: Long, at: Long) {
            if (request.value != active) return
            _levels.value = gains
            when (transport.value) {
                Transport.SHIZUKU -> sendBinder(active.id, at, gains)
                Transport.ADB, Transport.ROOT -> bridge.write(active.id, at, gains)
                else -> Unit
            }
        }

        try {
            if (active.sample) {
                _status.value = MusicStatus.SAMPLE
                while (true) {
                    val now = SystemClock.elapsedRealtime()
                    if (now >= until) break
                    display(look().sampleLevels(now - start), now)
                    delay(33)
                }
                _status.value = MusicStatus.TIMED_OUT
            } else {
                lateinit var dynamics: MusicDynamics
                val audio = context.getSystemService(AudioManager::class.java)
                val capture = MusicCapture(
                    granted = { hasMusicPermission(context) },
                    open = { openMusicSource(context, it) },
                    playbackActive = { audio?.isMusicActive != false },
                )
                _status.value = capture.run(active.allowShizuku, until, status = {
                    if (it == MusicStatus.STARTING) {
                        dynamics = MusicDynamics()
                        _levels.value = null
                        _bpm.value = null
                    }
                    _status.value = it
                }) { signal, at ->
                    dynamics.update(signal, at)
                    _bpm.value = dynamics.bpm
                    display(look().levels(dynamics.levels, dynamics.pulse), at)
                }
            }
        } finally {
            bridge.close()
            _levels.value = null
            _bpm.value = null
        }
    }
}

/** ADB and root poll at 100 ms. Overwrite one fixed-size packet instead of the JSON state. */
private class MusicBridgeWriter(private val context: Context) {
    private val packet = MusicFrame()
    private var file: File? = null
    private var output: RandomAccessFile? = null
    private var nextWrite = 0L

    fun write(id: Long, now: Long, levels: Long) {
        if (now < nextWrite) return
        nextWrite = now + 90
        try {
            val dest = output ?: run {
                val path = File(Bridge.deviceDir(context), MusicFrame.FILE_NAME)
                file = path
                RandomAccessFile(path, "rw").also { output = it }
            }
            dest.seek(0L)
            dest.write(packet.encode(id, now, levels))
        } catch (_: IOException) {
            close()
        } catch (_: SecurityException) {
            close()
        }
    }

    fun close() {
        runCatching { output?.close() }
        output = null
        runCatching { file?.delete() }
        file = null
    }
}
