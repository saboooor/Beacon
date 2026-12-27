package com.hilight.studio

import android.annotation.SuppressLint
import android.content.AttributionSource
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Process
import android.os.SystemClock
import androidx.annotation.Keep
import kotlin.system.exitProcess

/**
 * Non-daemon Shizuku UserService. As in LarpDot, route only USAGE_MEDIA to a playback
 * submix while leaving the normal output in place. Never fall back to a microphone input.
 */
@Keep
class ShizukuMusicCapture(context: Context) : IMusicCapture.Stub() {
    private val shell = object : ContextWrapper(context) {
        override fun getPackageName() = "com.android.shell"
        override fun getOpPackageName() = packageName
        override fun getAttributionSource(): AttributionSource =
            AttributionSource.Builder(Process.myUid()).setPackageName(packageName).build()
        override fun getApplicationContext(): Context = this
        override fun getDeviceId() = 0
    }
    private var policy: Any? = null
    private var recorder: AudioRecord? = null
    private var spectrum: PlaybackSpectrum? = null
    private val samples = ShortArray(PlaybackSpectrum.SIZE * 4)
    private var buffered = 0

    @Synchronized
    override fun start(): Boolean {
        release()
        return try {
            val input = openMediaMix()
            recorder = input
            check(input.state == AudioRecord.STATE_INITIALIZED)
            // A platform that ignored the hidden preset must never start a default input.
            check(input.audioSource == MediaRecorder.AudioSource.REMOTE_SUBMIX)
            spectrum = PlaybackSpectrum(input.sampleRate)
            input.startRecording()
            check(input.recordingState == AudioRecord.RECORDSTATE_RECORDING)
            true
        } catch (_: Exception) {
            release()
            false
        }
    }

    @Synchronized
    override fun readBands(): FloatArray? {
        val input = checkNotNull(recorder)
        val count = input.read(samples, buffered, samples.size - buffered, AudioRecord.READ_NON_BLOCKING)
        check(count >= 0)
        buffered += count
        if (buffered < PlaybackSpectrum.SIZE) return null
        // Use the newest complete window, including after a delayed binder call.
        val offset = buffered - PlaybackSpectrum.SIZE
        buffered = 0
        return checkNotNull(spectrum).analyze(samples, offset, SystemClock.elapsedRealtime())
    }

    @Synchronized
    override fun destroy() {
        release()
        exitProcess(0)
    }

    private fun release() {
        runCatching { recorder?.release() }
        recorder = null
        spectrum = null
        buffered = 0
        samples.fill(0)
        val active = policy ?: return
        policy = null
        runCatching {
            AudioManager::class.java.getDeclaredMethod("unregisterAudioPolicyAsyncStatic", active.javaClass)
                .apply { isAccessible = true }.invoke(null, active)
        }
    }

    // A denied AudioRecord must unwind through start() to release any registered policy.
    @Throws(SecurityException::class)
    @SuppressLint("SoonBlockedPrivateApi")
    private fun openMediaMix(): AudioRecord {
        val int = Int::class.javaPrimitiveType
        val ruleType = Class.forName("android.media.audiopolicy.AudioMixingRule")
        val rules = Class.forName("android.media.audiopolicy.AudioMixingRule\$Builder")
        val builder = rules.getConstructor().newInstance()
        val usage = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
        rules.getMethod("addRule", AudioAttributes::class.java, int)
            .invoke(builder, usage, ruleType.getField("RULE_MATCH_ATTRIBUTE_USAGE").getInt(null))
        val rule = rules.getMethod("build").invoke(builder)

        val format = AudioFormat.Builder()
            .setSampleRate(48000)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val mixType = Class.forName("android.media.audiopolicy.AudioMix")
        val mixes = Class.forName("android.media.audiopolicy.AudioMix\$Builder")
        val route = mixes.getConstructor(ruleType).newInstance(rule)
        mixes.getMethod("setFormat", AudioFormat::class.java).invoke(route, format)
        mixes.getMethod("setRouteFlags", int)
            .invoke(route, mixType.getField("ROUTE_FLAG_LOOP_BACK_RENDER").getInt(null))
        val mix = mixes.getMethod("build").invoke(route)

        val policies = Class.forName("android.media.audiopolicy.AudioPolicy\$Builder")
        val policyBuilder = policies.getConstructor(Context::class.java).newInstance(shell)
        policies.getMethod("addMix", mixType).invoke(policyBuilder, mix)
        val active = checkNotNull(policies.getMethod("build").invoke(policyBuilder))
        val registration = AudioManager::class.java.getDeclaredMethod("registerAudioPolicyStatic", active.javaClass)
            .apply { isAccessible = true }.invoke(null, active)
        check(registration == 0)
        policy = active

        val address = mixType.getMethod("getRegistration").invoke(mix) as String
        check(address.isNotBlank())
        val attributes = AudioAttributes.Builder().apply {
            javaClass.getMethod("setInternalCapturePreset", int)
                .invoke(this, MediaRecorder.AudioSource.REMOTE_SUBMIX)
            javaClass.getMethod("addTag", String::class.java).invoke(this, "addr=$address")
        }.build()
        val record = AudioRecord.Builder()
            .setContext(shell)
            .setAudioFormat(AudioFormat.Builder(format).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build())
        AudioRecord.Builder::class.java.getMethod("setAudioAttributes", AudioAttributes::class.java)
            .invoke(record, attributes)
        return record.build()
    }
}
