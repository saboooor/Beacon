package com.hilight.studio

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import android.os.IBinder
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

internal enum class MusicStatus {
    IDLE, STARTING, ANDROID, SHIZUKU, SAMPLE,
    AUDIO_PERMISSION, SHIZUKU_PERMISSION, SHIZUKU_STOPPED, UNAVAILABLE, TIMED_OUT,
}

internal fun hasMusicPermission(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

internal interface MusicSource {
    fun read(): FloatArray?
    suspend fun close()
}

private class MusicAccess(val status: MusicStatus) : Exception()

/** Capture and release on the worker. Only the UserService bind and unbind require the main thread. */
internal suspend fun openMusicSource(context: Context, shizuku: Boolean): MusicSource =
    if (shizuku) openShizuku(context) else openAndroid()

@Suppress("DEPRECATION") // Session zero is the public output mix.
private fun openAndroid(): MusicSource {
    val effect = Visualizer(0)
    try {
        // Don't reconfigure an enabled effect shared with another visualizer.
        if (!effect.enabled) {
            check(effect.setCaptureSize(Visualizer.getCaptureSizeRange().last()) == Visualizer.SUCCESS)
            effect.setScalingMode(Visualizer.SCALING_MODE_AS_PLAYED)
            check(effect.setEnabled(true) == Visualizer.SUCCESS)
        }
        val size = effect.captureSize
        val rate = effect.samplingRate / 1000 // Android reports milliHertz.
        check(size in 2..65536 && rate > 0)
        val fft = ByteArray(size)
        val spectrum = MusicSpectrum(size, rate)
        return object : MusicSource {
            override fun read(): FloatArray {
                check(effect.getFft(fft) == Visualizer.SUCCESS)
                return spectrum.fromAndroid(fft, SystemClock.elapsedRealtime())
            }

            override suspend fun close() = effect.release()
        }
    } catch (failure: Throwable) {
        effect.release()
        throw failure
    }
}

private fun checkShizukuAccess() {
    if (!Shizuku.pingBinder()) throw MusicAccess(MusicStatus.SHIZUKU_STOPPED)
    if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
        throw MusicAccess(MusicStatus.SHIZUKU_PERMISSION)
    }
    check(Shizuku.checkRemotePermission("android.permission.MODIFY_AUDIO_ROUTING") ==
        PackageManager.PERMISSION_GRANTED)
}

private suspend fun openShizuku(context: Context): MusicSource {
    checkShizukuAccess()
    val args = Shizuku.UserServiceArgs(ComponentName(context, ShizukuMusicCapture::class.java))
        .processNameSuffix("music").daemon(false).version(2)
    val bound = CompletableDeferred<IMusicCapture>()
    val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            bound.complete(IMusicCapture.Stub.asInterface(service))
        }

        override fun onServiceDisconnected(name: ComponentName) {
            bound.completeExceptionally(IllegalStateException("Shizuku disconnected"))
        }
    }

    suspend fun unbind(): Unit = withContext(NonCancellable) {
        withContext(Dispatchers.Main.immediate) {
            runCatching { Shizuku.unbindUserService(args, connection, true) }
        }
        // A failed removal must not leave an old playback mix competing with the retry.
        // Only address this connection's binder, on the capture worker.
        if (bound.isCompleted && !bound.isCancelled) {
            val remote = bound.await()
            if (remote.asBinder().isBinderAlive) runCatching { remote.destroy() }
        }
    }

    try {
        withContext(Dispatchers.Main.immediate) { Shizuku.bindUserService(args, connection) }
        val source = withTimeoutOrNull(5000) { bound.await() } ?: error("Shizuku bind timed out")
        if (!hasMusicPermission(context)) throw MusicAccess(MusicStatus.AUDIO_PERMISSION)
        check(source.start())
        return object : MusicSource {
            override fun read(): FloatArray? = source.readBands()
            override suspend fun close() = unbind()
        }
    } catch (failure: Throwable) {
        unbind()
        throw failure
    }
}

/**
 * A successful bind can still produce silence. Only a real signal selects a source.
 * A denied or revoked audio grant always ends the session, including the Shizuku path.
 */
internal class MusicCapture(
    private val granted: () -> Boolean,
    private val open: suspend (shizuku: Boolean) -> MusicSource,
    private val now: () -> Long = SystemClock::elapsedRealtime,
    private val pause: suspend (Long) -> Unit = { delay(it) },
    private val fallbackReady: () -> Boolean = { runCatching { checkShizukuAccess() }.isSuccess },
    private val playbackActive: () -> Boolean = { true },
) {
    suspend fun run(
        allowShizuku: Boolean,
        until: Long,
        status: (MusicStatus) -> Unit,
        accept: (FloatArray, Long) -> Unit,
    ): MusicStatus {
        // Same-track progress updates deliberately don't restart capture. Give a previously
        // working stream a few chances to recover without renewing its safety deadline.
        var wasLive = false
        var retryMs = 500L
        while (true) {
            val result = attempt(allowShizuku, until, status = {
                if (it == MusicStatus.ANDROID || it == MusicStatus.SHIZUKU) wasLive = true
                status(it)
            }, accept = accept)
            if (result != MusicStatus.UNAVAILABLE || !wasLive || retryMs > 4_000) return result
            status(MusicStatus.STARTING)
            pause(minOf(retryMs, (until - now()).coerceAtLeast(0L)))
            retryMs *= 2
        }
    }

    private suspend fun attempt(
        allowShizuku: Boolean,
        until: Long,
        status: (MusicStatus) -> Unit,
        accept: (FloatArray, Long) -> Unit,
    ): MusicStatus {
        for (shizuku in listOf(false, true)) {
            if (shizuku && !allowShizuku) break
            currentCoroutineContext().ensureActive()
            if (!granted()) return MusicStatus.AUDIO_PERMISSION
            if (now() >= until) return MusicStatus.TIMED_OUT
            status(MusicStatus.STARTING)
            val input = try {
                open(shizuku)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (missing: MusicAccess) {
                return missing.status
            } catch (_: Exception) {
                continue // Unsupported effect, restricted device or a dead remote service.
            } catch (_: LinkageError) {
                continue // Some builds ship the API without a working native visualizer.
            }
            try {
                var lastSignal = now()
                var nextCheck = lastSignal
                var hadSignal = false
                var buffering = false
                var lastFrame = lastSignal
                var receivedFrame = false
                val live = if (shizuku) MusicStatus.SHIZUKU else MusicStatus.ANDROID
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val at = now()
                    if (at >= until) return MusicStatus.TIMED_OUT
                    if (at >= nextCheck) {
                        if (!granted()) return MusicStatus.AUDIO_PERMISSION
                        // PLAYING and BUFFERING can precede actual output, especially after
                        // locking the screen. Only count startup silence while audio is active.
                        if (!hadSignal) {
                            buffering = !playbackActive()
                            if (buffering) lastSignal = at
                        }
                        nextCheck = at + 500
                    }
                    val bands = try {
                        input.read()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        break
                    } catch (_: LinkageError) {
                        break
                    }
                    currentCoroutineContext().ensureActive()
                    if (bands != null) {
                        if (bands.size != LED_COUNT || bands.any { it !in 0f..1f }) break
                        lastFrame = at
                        receivedFrame = true
                        if (bands.any { it > 0f }) {
                            lastSignal = at
                            if (!hadSignal) status(live)
                            hadSignal = true
                        }
                        accept(bands, at)
                    } else if (receivedFrame && at - lastFrame >= 400) {
                        // The envelope can still be lit after a zero input.
                        receivedFrame = false
                        accept(FloatArray(LED_COUNT), at)
                    }
                    val stalledSince = if (hadSignal) lastFrame else lastSignal
                    if (at - stalledSince >= 2_500) break
                    // The output mix can go silent mid-track when the audio route changes.
                    if (hadSignal && !shizuku && allowShizuku && at - lastSignal >= 5_000) {
                        if (playbackActive() && fallbackReady()) break
                        lastSignal = at
                    }
                    pause(if (!hadSignal && buffering) 200 else 33)
                }
            } finally {
                runCatching { input.close() }
            }
        }
        currentCoroutineContext().ensureActive()
        return if (granted()) MusicStatus.UNAVAILABLE else MusicStatus.AUDIO_PERMISSION
    }
}
