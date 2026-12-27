package com.hilight.studio

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

/** Optional signals, independent of existing app rules and disabled for existing installations. */
data class DeviceSignalSettings(
    val chargingEnabled: Boolean = false,
    val chargingColor: Int = 0xFF2979FF.toInt(),
    val chargedColor: Int = 0xFF00E676.toInt(),
    val fullPercent: Int = 100,
    val chargingGauge: Boolean = false,
    val chargingPerLedEnabled: Boolean = false,
    val chargingPerLed: List<Int> = Store.defaultBatteryColors(),
    val charging247: Boolean = false,
    val chargingBreathe: Boolean = false,
    val dndEnabled: Boolean = false,
    val dndColor: Int = 0xFF7C4DFF.toInt(),
    val callsEnabled: Boolean = false,
    val callColor: Int = 0xFF00E676.toInt(),
)

/** A continuous gauge can run with Live off, but still observes the charging DND policy. */
internal fun DeviceSignalSettings.showContinuousCharging(
    plugged: Boolean,
    respectDnd: Boolean,
    dndBlocked: Boolean,
): Boolean = chargingEnabled && charging247 && plugged && !(respectDnd && dndBlocked)

internal fun chargingSignalLook(settings: DeviceSignalSettings, percent: Int): Ambient {
    if (settings.chargingPerLedEnabled && percent < settings.fullPercent) {
        return Ambient(
            pattern = Pattern.CUSTOM,
            perLed = settings.chargingPerLed,
            speedMs = 600,
        )
    }
    return Ambient(
        pattern = if (percent >= settings.fullPercent) Pattern.SOLID else Pattern.BLINK,
        color = if (percent >= settings.fullPercent) settings.chargedColor else settings.chargingColor,
        speedMs = 600,
    )
}

/** A static, finite bar; the existing renderer handles the normal brightness/duty limits. */
internal fun chargingGaugeLook(settings: DeviceSignalSettings, percent: Int): Ambient {
    val level = percent.coerceIn(0, 100)
    val isFull = level >= settings.fullPercent
    return Ambient(pattern = Pattern.CUSTOM, perLed = List(LED_COUNT) { index ->
        val fraction = (level * LED_COUNT / 100f - index).coerceIn(0f, 1f)
        val baseColor = if (isFull) settings.chargedColor
            else if (settings.chargingPerLedEnabled) settings.chargingPerLed.getOrElse(index) { settings.chargingColor }
            else settings.chargingColor
        fun channel(shift: Int) = (((baseColor ushr shift) and 255) * fraction).toInt()
        (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    })
}

/** First observation primes the controller; reopening the app is not a plug-in event. */
internal class ChargingGaugeEvents {
    private var previousPlugged: Boolean? = null
    private var fullReported = false

    fun observe(plugged: Boolean, percent: Int, fullPercent: Int): Boolean {
        if (percent !in 0..100) return false
        val wasPlugged = previousPlugged
        previousPlugged = plugged
        val full = percent >= fullPercent.coerceIn(1, 100)
        if (wasPlugged == null) {
            fullReported = plugged && full
            return false
        }
        if (!plugged) { fullReported = false; return false }
        val signal = !wasPlugged || (full && !fullReported)
        if (full) fullReported = true
        return signal
    }

    fun reset() { previousPlugged = null; fullReported = false }
}

internal fun dndWasActivated(previous: Int?, current: Int): Boolean =
    previous == NotificationManager.INTERRUPTION_FILTER_ALL && current in listOf(
        NotificationManager.INTERRUPTION_FILTER_PRIORITY,
        NotificationManager.INTERRUPTION_FILTER_ALARMS,
        NotificationManager.INTERRUPTION_FILTER_NONE,
    )

/** Without a listener observation, Respect DND must not become permission to light up. */
internal fun dndBlocksSignals(filter: Int?): Boolean =
    filter != NotificationManager.INTERRUPTION_FILTER_ALL

/** Main-thread controller. The Store callback owns guard checks, arbitration and finite playback. */
class DeviceSignals(
    context: Context,
    private val show: (owner: String, look: Ambient, durationMs: Int) -> Boolean,
    private val cancel: (owner: String) -> Unit,
    private val onStateChanged: () -> Unit = {},
) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("hilight", Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())

    private fun loadChargingPerLed(): List<Int> {
        val raw = prefs.getString("signals.chargingPerLed", prefs.getString("chargingPerLed", null)) ?: return Store.defaultBatteryColors()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.optLong(it).toInt() }
        }.getOrNull()?.takeIf { it.size == LED_COUNT } ?: Store.defaultBatteryColors()
    }

    private val mutableSettings = MutableStateFlow(DeviceSignalSettings(
        chargingEnabled = prefs.getBoolean("signals.chargingEnabled", prefs.getBoolean("chargingIndicator", false)),
        chargingColor = prefs.getInt("signals.chargingColor", 0xFF2979FF.toInt()),
        chargedColor = prefs.getInt("signals.chargedColor", 0xFF00E676.toInt()),
        fullPercent = prefs.getInt("signals.fullPercent", 100).coerceIn(1, 100),
        chargingGauge = prefs.getBoolean("signals.chargingGauge", prefs.getBoolean("chargingIndicator", false)),
        chargingPerLedEnabled = prefs.getBoolean("signals.chargingPerLedEnabled", prefs.contains("chargingPerLed")),
        chargingPerLed = loadChargingPerLed(),
        charging247 = prefs.getBoolean("signals.charging247", prefs.getBoolean("chargingIndicator", false)),
        chargingBreathe = prefs.getBoolean("signals.chargingBreathe", prefs.getBoolean("chargingBreathe", false)),
        dndEnabled = prefs.getBoolean("signals.dndEnabled", false),
        dndColor = prefs.getInt("signals.dndColor", 0xFF7C4DFF.toInt()),
        callsEnabled = prefs.getBoolean("signals.callsEnabled", false),
        callColor = prefs.getInt("signals.callColor", 0xFF00E676.toInt()),
    ))
    val settings: StateFlow<DeviceSignalSettings> = mutableSettings.asStateFlow()
    private var masterEnabled = false
    private var registered = false
    private var plugged = false
    private var batteryPercent = -1
    private val gaugeEvents = ChargingGaugeEvents()
    private var previousFilter: Int? = null
    val inDoNotDisturb: Boolean
        get() = previousFilter == NotificationManager.INTERRUPTION_FILTER_PRIORITY ||
            previousFilter == NotificationManager.INTERRUPTION_FILTER_ALARMS ||
            previousFilter == NotificationManager.INTERRUPTION_FILTER_NONE
    /** Conservatively blocks DND-respecting output until the listener reports DND is off. */
    val shouldSuppressForDnd: Boolean
        get() = dndBlocksSignals(previousFilter)
    private var pulseScheduled = false
    private val pulse = object : Runnable {
        override fun run() {
            pulseScheduled = false
            if (!masterEnabled || !settings.value.chargingEnabled || !plugged || batteryPercent < 0) return
            if (settings.value.chargingGauge || settings.value.charging247) return
            show(OWNER_CHARGING, chargingSignalLook(settings.value, batteryPercent), SIGNAL_DURATION_MS)
            // A normal Handler deliberately does not wake a sleeping device.
            pulseScheduled = true
            handler.postDelayed(this, CHARGING_INTERVAL_MS)
        }
    }
    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_BATTERY_CHANGED) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val wasFull = batteryPercent >= settings.value.fullPercent
            batteryPercent = if (level >= 0 && scale > 0) (level.toLong() * 100 / scale).toInt().coerceIn(0, 100) else -1
            plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            val showGauge = gaugeEvents.observe(plugged, batteryPercent, settings.value.fullPercent)
            if (!plugged || batteryPercent < 0) {
                stopCharging()
                onStateChanged()
            } else if (settings.value.charging247) {
                stopCharging()
                onStateChanged()
            } else if (settings.value.chargingGauge) {
                if (showGauge) show(OWNER_CHARGING, chargingGaugeLook(settings.value, batteryPercent), SIGNAL_DURATION_MS)
            } else if (!pulseScheduled || wasFull != (batteryPercent >= settings.value.fullPercent)) {
                stopCharging()
                pulse.run()
            }
        }
    }

    fun updateSettings(transform: (DeviceSignalSettings) -> DeviceSignalSettings) {
        val old = settings.value
        val proposed = transform(old)
        val next = proposed.copy(
            fullPercent = proposed.fullPercent.coerceIn(1, 100),
            chargingPerLed = if (proposed.chargingPerLed.size == LED_COUNT) proposed.chargingPerLed else Store.defaultBatteryColors(),
        )
        if (old == next) return
        val perLedJson = JSONArray().also { a -> next.chargingPerLed.forEach { a.put(it.toUInt().toLong()) } }.toString()
        prefs.edit()
            .putBoolean("signals.chargingEnabled", next.chargingEnabled)
            .putInt("signals.chargingColor", next.chargingColor)
            .putInt("signals.chargedColor", next.chargedColor)
            .putInt("signals.fullPercent", next.fullPercent)
            .putBoolean("signals.chargingGauge", next.chargingGauge)
            .putBoolean("signals.chargingPerLedEnabled", next.chargingPerLedEnabled)
            .putString("signals.chargingPerLed", perLedJson)
            .putBoolean("signals.charging247", next.charging247)
            .putBoolean("signals.chargingBreathe", next.chargingBreathe)
            .putBoolean("signals.dndEnabled", next.dndEnabled)
            .putInt("signals.dndColor", next.dndColor)
            .putBoolean("signals.callsEnabled", next.callsEnabled)
            .putInt("signals.callColor", next.callColor)
            .apply()
        mutableSettings.value = next
        if (!next.dndEnabled) cancel(OWNER_DND)
        if (!next.callsEnabled) cancel(OWNER_CALL)
        syncBatteryRegistration()
        val chargingSettingsChanged = old.chargingColor != next.chargingColor ||
            old.chargedColor != next.chargedColor ||
            old.fullPercent != next.fullPercent ||
            old.chargingGauge != next.chargingGauge ||
            old.chargingPerLedEnabled != next.chargingPerLedEnabled ||
            old.chargingPerLed != next.chargingPerLed ||
            old.charging247 != next.charging247 ||
            old.chargingBreathe != next.chargingBreathe ||
            old.chargingEnabled != next.chargingEnabled
        if (chargingSettingsChanged) {
            stopCharging()
            onStateChanged()
            if (!next.charging247) {
                if (next.chargingGauge) {
                    if (masterEnabled && next.chargingEnabled && plugged && batteryPercent >= 0) {
                        show(OWNER_CHARGING, chargingGaugeLook(next, batteryPercent), SIGNAL_DURATION_MS)
                    }
                } else pulse.run()
            }
        }
    }

    fun setMasterEnabled(enabled: Boolean) {
        masterEnabled = enabled
        syncBatteryRegistration()
        if (!enabled) {
            cancel(OWNER_DND)
            cancel(OWNER_CALL)
        }
        onStateChanged()
    }

    fun onInterruptionFilterChanged(filter: Int) {
        val activated = dndWasActivated(previousFilter, filter)
        val wasBlocked = shouldSuppressForDnd
        previousFilter = filter
        if (wasBlocked != shouldSuppressForDnd && settings.value.chargingEnabled) onStateChanged()
        if (masterEnabled && settings.value.dndEnabled && activated) {
            show(OWNER_DND, Ambient(pattern = Pattern.PULSE, color = settings.value.dndColor, speedMs = 1000), SIGNAL_DURATION_MS)
        }
    }

    private fun syncBatteryRegistration() {
        val shouldRegister = (masterEnabled || settings.value.charging247) && settings.value.chargingEnabled
        if (shouldRegister && !registered) {
            registered = true
            app.registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), Context.RECEIVER_NOT_EXPORTED)
        } else if (!shouldRegister) {
            if (registered) {
                app.unregisterReceiver(batteryReceiver)
                registered = false
            }
            plugged = false
            batteryPercent = -1
            gaugeEvents.reset()
            stopCharging()
            onStateChanged()
        }
    }

    private fun stopCharging() {
        handler.removeCallbacks(pulse)
        pulseScheduled = false
        cancel(OWNER_CHARGING)
    }

    companion object {
        const val OWNER_CHARGING = "device-signal:charging"
        const val OWNER_DND = "device-signal:dnd"
        const val OWNER_CALL = "device-signal:call"
        const val SIGNAL_DURATION_MS = 2000
        private const val CHARGING_INTERVAL_MS = 15_000L
    }
}
