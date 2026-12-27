package com.hilight.studio

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun MusicLookControls(
    look: MusicLook,
    palette: List<Int>?,
    levels: State<Long?>? = null,
    demo: Boolean = false,
    onChange: (MusicLook) -> Unit,
) {
    SectionTitle(stringResource(R.string.music_visualizer))
    SegmentedSelector(
        options = MusicStyle.entries,
        selected = look.style,
        label = {
            stringResource(
                when (it) {
                    MusicStyle.OFF -> R.string.pattern_off
                    MusicStyle.METER -> R.string.music_meter
                    MusicStyle.BANDS -> R.string.music_bands
                    MusicStyle.BASS -> R.string.music_bass
                    MusicStyle.BPM -> R.string.music_bpm
                },
            )
        },
        onSelect = { onChange(look.copy(style = it)) },
    )
    val hint = when (look.style) {
        MusicStyle.OFF -> return
        MusicStyle.METER -> R.string.music_meter_hint
        MusicStyle.BASS -> R.string.music_bass_hint
        MusicStyle.BPM -> R.string.music_bpm_hint
        MusicStyle.BANDS -> R.string.music_bands_hint
    }
    val bands = look.style == MusicStyle.BANDS
    var editing by rememberSaveable(look.style) { mutableStateOf(false) }
    if (!bands) {
        CaptionAction(
            stringResource(hint),
            stringResource(if (editing) R.string.common_close else R.string.music_led_colors),
        ) { editing = !editing }
    } else if (look.bands != MusicLook.defaultBands) {
        CaptionAction(stringResource(hint), stringResource(R.string.music_reset_bands)) {
            onChange(look.copy(bands = MusicLook.defaultBands))
        }
    } else Caption(stringResource(hint))

    if (bands || editing) {
        MusicLedEditor(look, palette, levels, demo, onChange)
    }
    ToggleRow(stringResource(R.string.music_try_shizuku), look.allowShizuku) {
        onChange(look.copy(allowShizuku = it))
    }
    Caption(stringResource(R.string.music_shizuku_hint))
}

private val bandNames = listOf(
    R.string.music_deep_bass, R.string.music_bass, R.string.music_lows, R.string.music_low_mids,
    R.string.music_mids, R.string.music_high_mids, R.string.music_highs, R.string.music_treble,
)

@Composable
private fun MusicLedEditor(
    look: MusicLook,
    palette: List<Int>?,
    levels: State<Long?>?,
    demo: Boolean,
    onChange: (MusicLook) -> Unit,
) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val artwork = palette?.takeIf { it.size == LED_COUNT }
    val album = artwork ?: remember { MediaTracker.fallbackLedColors(0) }
    val colors = look.ledColors(album)
    LedSelector(
        colors, selected, onSelect = { selected = it },
        levels = levels, demo = look.takeIf { demo },
    )
    if (look.style == MusicStyle.BANDS) {
        var choosing by remember { mutableStateOf(false) }
        Box {
            OutlinedButton(onClick = { choosing = true }, modifier = Modifier.fillMaxWidth()) {
                val band = stringResource(bandNames[look.bands[selected]])
                Text(stringResource(R.string.music_assignment, selected + 1, band))
                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                bandNames.forEachIndexed { band, name ->
                    DropdownMenuItem(
                        text = { Text(stringResource(name)) },
                        onClick = {
                            choosing = false
                            onChange(look.copy(bands = look.bands.toMutableList().also { it[selected] = band }))
                        },
                    )
                }
            }
        }
    }

    val source = look.colorSources[selected]
    val label = if (source in album.indices) {
        stringResource(R.string.music_album_color, source + 1)
    } else {
        stringResource(R.string.music_fixed_color, "%06X".format(source and 0xFFFFFF))
    }
    val assignment = stringResource(R.string.music_assignment, selected + 1, label)
    if (look.colorSources != MusicLook.defaultColors) {
        CaptionAction(assignment, stringResource(R.string.music_reset_colors)) {
            onChange(look.copy(colorSources = MusicLook.defaultColors))
        }
    } else Caption(assignment)
    val setSource: (Int) -> Unit = { value ->
        onChange(look.copy(colorSources = look.colorSources.toMutableList().also { it[selected] = value }))
    }

    // Keep the draft stable if the artwork changes while the colour dialog is open.
    var customStart by rememberSaveable { mutableStateOf<Int?>(null) }
    ColourSwatches(
        palette = album,
        selectedIndex = source,
        color = colors[selected],
        name = { stringResource(R.string.music_album_color, it + 1) },
        onSelect = setSource,
        onCustom = { customStart = colors[selected] },
    )
    Caption(stringResource(if (artwork == null) R.string.music_sample_colors_hint else R.string.music_colors_hint))
    customStart?.let { initial ->
        ColorPickerDialog(
            initialColor = initial,
            title = stringResource(R.string.colour_custom),
            onDismiss = { customStart = null },
            onColorSelected = { setSource(it or 0xFF000000.toInt()) },
        )
    }
}

@Composable
internal fun MusicAccessControls(store: Store, sample: Boolean, enabled: Boolean) {
    val context = LocalContext.current
    val status by store.musicVisualizer.status.collectAsStateWithLifecycle()
    val bpm by store.musicVisualizer.bpm.collectAsStateWithLifecycle()
    var notifications by remember { mutableStateOf(hasNotificationAccess(context)) }
    var audio by remember { mutableStateOf(hasMusicPermission(context)) }
    var declined by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        audio = granted
        declined = !granted
        store.refreshMusicPermission()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notifications = hasNotificationAccess(context)
        audio = hasMusicPermission(context)
    }
    when {
        sample && enabled && status == MusicStatus.TIMED_OUT -> CaptionAction(
            stringResource(R.string.music_timed_out),
            stringResource(R.string.shizuku_retry),
            onClick = store::updateMediaOverride,
        )
        sample -> Caption(stringResource(R.string.music_sample))
        !enabled -> Caption(stringResource(R.string.music_sync_required))
        !notifications -> CaptionAction(
            stringResource(R.string.music_notifications),
            stringResource(R.string.setup_open_notif_access),
            onClick = rememberNotificationAccessRequest(),
        )
        !audio || status == MusicStatus.AUDIO_PERMISSION -> CaptionAction(
            stringResource(R.string.music_audio_reason),
            stringResource(if (declined) R.string.music_permissions else R.string.music_allow),
        ) {
            if (declined) {
                val uri = Uri.fromParts("package", context.packageName, null)
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
            } else {
                ask.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        status == MusicStatus.SHIZUKU_PERMISSION -> CaptionAction(
            stringResource(R.string.music_shizuku_permission),
            stringResource(R.string.shizuku_request_access),
            onClick = store.shizuku::requestPermission,
        )
        status == MusicStatus.SHIZUKU_STOPPED || status == MusicStatus.UNAVAILABLE ||
            status == MusicStatus.TIMED_OUT -> CaptionAction(
                stringResource(
                    when (status) {
                        MusicStatus.SHIZUKU_STOPPED -> R.string.music_shizuku_stopped
                        MusicStatus.TIMED_OUT -> R.string.music_timed_out
                        else -> R.string.music_unavailable
                    },
                ),
                stringResource(R.string.shizuku_retry),
                onClick = store::updateMediaOverride,
            )
        else -> Caption(
            stringResource(
                when (status) {
                    MusicStatus.ANDROID -> R.string.music_android_live
                    MusicStatus.SHIZUKU -> R.string.music_shizuku_live
                    MusicStatus.STARTING -> R.string.music_starting
                    else -> R.string.music_waiting
                },
            ),
        )
    }
    if (status == MusicStatus.ANDROID || status == MusicStatus.SHIZUKU) {
        bpm?.let { Caption(stringResource(R.string.music_bpm_live, it)) }
    }
}
