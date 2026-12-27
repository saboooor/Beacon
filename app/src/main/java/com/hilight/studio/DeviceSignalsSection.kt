package com.hilight.studio

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt

@Composable
fun DeviceSignalsSection(store: Store) {
    val settings by store.deviceSignals.settings.collectAsStateWithLifecycle()
    val isCharging by store.isCharging.collectAsStateWithLifecycle()
    val batteryLevel by store.batteryLevel.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var hasAccess by remember(ctx) { mutableStateOf(hasNotificationAccess(ctx)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { hasAccess = hasNotificationAccess(ctx) }
    val previewKey by store.previewKey.collectAsStateWithLifecycle()
    val launchPreview = rememberPreviewLauncher(store)
    // Plays the look the real signal would show now, or stops it while it plays.
    val test: @Composable (String, Int, () -> Ambient) -> Unit = { key, durationMs, look ->
        val playing = previewKey == key
        SmallButton(
            stringResource(if (playing) R.string.common_stop else R.string.common_test),
            modifier = Modifier.testTimeLeft(playing),
        ) {
            if (playing) store.stopPreview() else launchPreview(look(), durationMs, key)
        }
    }
    SectionTitle(
        stringResource(R.string.device_signals_title),
        trailing = {
            if (isCharging) {
                LivePill(
                    stringResource(R.string.setup_percent, batteryLevel),
                    ok = true,
                )
            }
        },
    )
    PixelCard {
        Text(stringResource(R.string.device_signals_description), style = MaterialTheme.typography.bodySmall)
        Unfold(
            open = settings.chargingEnabled,
            control = {
                ToggleRow(
                    stringResource(R.string.device_signals_charging), settings.chargingEnabled,
                    trailing = {
                        test(DeviceSignals.OWNER_CHARGING, DeviceSignals.SIGNAL_DURATION_MS) {
                            chargingLook(settings, store.deviceSignals.currentBatteryPercent())
                        }
                    },
                ) {
                    store.deviceSignals.updateSettings { s -> s.copy(chargingEnabled = it) }
                }
            },
        ) {
            ChargingControls(settings, batteryLevel, store.deviceSignals::updateSettings)
            ColorPicker(settings.chargedColor, { color -> store.deviceSignals.updateSettings { it.copy(chargedColor = color) } }, stringResource(R.string.device_signals_charged_color))
            PixelSlider(
                stringResource(R.string.device_signals_charged_level),
                settings.fullPercent.toFloat(),
                CHARGED_LEVEL_RANGE,
                { level ->
                    store.deviceSignals.updateSettings { it.copy(fullPercent = chargedLevelFromSlider(level)) }
                },
                steps = 9,
            ) { stringResource(R.string.common_percent, it.roundToInt()) }
        }
        ToggleRow(
            stringResource(R.string.device_signals_low_battery, LOW_BATTERY_PERCENT), settings.lowBatteryEnabled,
            trailing = {
                test(DeviceSignals.OWNER_LOW_BATTERY, DeviceSignals.LOW_BATTERY_DURATION_MS) { lowBatteryLook }
            },
        ) {
            store.deviceSignals.updateSettings { s -> s.copy(lowBatteryEnabled = it) }
        }
        Unfold(
            open = settings.dndEnabled,
            control = {
                ToggleRow(
                    stringResource(R.string.device_signals_dnd), settings.dndEnabled,
                    trailing = {
                        test(DeviceSignals.OWNER_DND, DeviceSignals.SIGNAL_DURATION_MS) { dndSignalLook(settings) }
                    },
                ) {
                    store.deviceSignals.updateSettings { s -> s.copy(dndEnabled = it) }
                }
            },
        ) {
            Text(stringResource(R.string.device_signals_dnd_description), style = MaterialTheme.typography.bodySmall)
            ColorPicker(settings.dndColor, { color -> store.deviceSignals.updateSettings { it.copy(dndColor = color) } })
        }
        Unfold(
            open = settings.callsEnabled,
            control = {
                ToggleRow(
                    stringResource(R.string.device_signals_calls), settings.callsEnabled,
                    trailing = {
                        test(DeviceSignals.OWNER_CALL, DeviceSignals.CALL_DURATION_MS) { callSignalLook(settings) }
                    },
                ) {
                    store.deviceSignals.updateSettings { s -> s.copy(callsEnabled = it) }
                }
            },
        ) {
            Text(stringResource(R.string.device_signals_calls_description), style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.device_signals_call_style))
            Unfold(
                open = settings.callPattern != Pattern.RAINBOW,
                control = {
                    PatternCarousel(
                        selected = settings.callPattern,
                        options = callPatterns,
                        onSelect = { pattern -> store.deviceSignals.updateSettings { it.copy(callPattern = pattern) } },
                    )
                },
            ) {
                ColorPicker(settings.callColor, { color -> store.deviceSignals.updateSettings { it.copy(callColor = color) } })
            }
        }
        if (settings.needsNotificationAccess(hasAccess)) {
            FilledTonalButton(onClick = rememberNotificationAccessRequest()) {
                ButtonLabel(stringResource(R.string.setup_open_notif_access), maxLines = 2)
            }
        }
    }
}

@Composable
internal fun ChargingControls(
    settings: DeviceSignalSettings,
    batteryLevel: Int,
    update: ((DeviceSignalSettings) -> DeviceSignalSettings) -> Unit,
) {
    // Each override hides only the controls it replaces. Turning it off restores the previous look.
    val gauge = settings.chargingGauge || settings.charging247
    var editingLed by rememberSaveable { mutableIntStateOf(0) }
    ToggleRow(stringResource(R.string.device_signals_charging_247), settings.charging247) {
        update { s -> s.copy(charging247 = it) }
    }
    if (settings.charging247) {
        Caption(stringResource(R.string.device_signals_charging_247_hint))
        ToggleRow(stringResource(R.string.setup_charging_breathe), settings.chargingBreathe) {
            update { s -> s.copy(chargingBreathe = it) }
        }
        Caption(stringResource(R.string.setup_charging_breathe_hint))
    } else {
        ToggleRow(stringResource(R.string.device_signals_gauge), settings.chargingGauge) {
            update { s -> s.copy(chargingGauge = it) }
        }
        Caption(stringResource(if (gauge) R.string.device_signals_gauge_description else R.string.device_signals_charging_description))
    }
    ToggleRow(stringResource(R.string.device_signals_charging_per_led), settings.chargingPerLedEnabled) {
        update { s -> s.copy(chargingPerLedEnabled = it) }
    }
    if (settings.chargingPerLedEnabled) {
        Caption(stringResource(R.string.device_signals_charging_per_led_hint))
        val look = chargingLook(settings, batteryLevel)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            HiLightDiscPreview(look.pattern, look, active = true, modifier = Modifier.size(90.dp))
        }
        LedPaletteEditor(settings.chargingPerLed, editingLed, { editingLed = it }) { colours ->
            update { it.copy(chargingPerLed = colours) }
        }
        FilledTonalButton(
            onClick = { update { it.copy(chargingPerLed = Store.defaultBatteryColors()) } },
            modifier = Modifier.fillMaxWidth(),
        ) { ButtonLabel(stringResource(R.string.setup_charging_reset_colors)) }
        return
    }
    if (!gauge) {
        Text(stringResource(R.string.device_signals_charging_style))
        PatternCarousel(
            selected = settings.chargingPattern,
            options = chargingPatterns,
            onSelect = { pattern -> update { it.copy(chargingPattern = pattern) } },
        )
        if (settings.chargingPattern == Pattern.RAINBOW) return
    }
    Unfold(
        open = !settings.chargingColorByLevel,
        control = {
            ToggleRow(stringResource(R.string.device_signals_charging_by_level), settings.chargingColorByLevel) {
                update { s -> s.copy(chargingColorByLevel = it) }
            }
        },
    ) {
        ColorPicker(
            settings.chargingColor,
            { color -> update { it.copy(chargingColor = color) } },
            stringResource(R.string.device_signals_charging_color),
        )
    }
}
