package com.hilight.studio

import android.content.Context
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

val PRESET_COLORS = listOf(
    0xFFFF1744, 0xFFFF6D00, 0xFFFFD600, 0xFF00E676, 0xFF00E5FF,
    0xFF2979FF, 0xFF7C4DFF, 0xFFFF4081, 0xFFFFFFFF, 0xFFFF80AB,
).map { it.toInt() }

private val PRESET_COLOR_NAMES = PRESET_COLORS.zip(
    listOf(
        R.string.colour_red, R.string.colour_orange, R.string.colour_yellow, R.string.colour_green,
        R.string.colour_cyan, R.string.colour_blue, R.string.colour_purple, R.string.colour_pink,
        R.string.colour_white, R.string.colour_light_pink,
    )
).toMap()

/** What TalkBack calls a colour: the name of one of the ten, or "Custom colour". */
@StringRes
internal fun colourNameRes(argb: Int): Int = PRESET_COLOR_NAMES[argb] ?: R.string.colour_custom

internal class PreviewLauncher(
    /** Why the preview can't light, as the message to show, or null when it can. */
    private val blockedReason: () -> String?,
    private val tell: (String) -> Unit,
    private val store: Store,
) {
    /** False when the preview was blocked; the user has been told why. */
    operator fun invoke(
        pattern: Pattern, color: Int, speedMs: Int, brightness: Float, durationMs: Int,
        look: Ambient? = null,
    ): Boolean = launch {
        if (look == null) store.preview(pattern, color, speedMs, brightness, durationMs)
        else store.previewLook(look, durationMs)
    }

    /** Plays a whole [look]. [key] names what started it, for a button that can stop it again. */
    operator fun invoke(look: Ambient, durationMs: Int, key: String): Boolean =
        launch { store.previewLook(look, durationMs, key) }

    private fun launch(play: () -> Unit): Boolean {
        val reason = blockedReason()
        if (reason == null) play() else tell(reason)
        return reason == null
    }
}

/** Launches every in-app preview through one truthful guard check without adding UI controls. */
@Composable
internal fun rememberPreviewLauncher(store: Store): PreviewLauncher {
    val context = LocalContext.current.applicationContext
    val resources = LocalResources.current
    return remember(store, context, resources) {
        PreviewLauncher(
            blockedReason = {
                if (!store.isRendererConnectedForUi(store.status.value)) {
                    resources.getString(R.string.test_not_connected)
                } else {
                    store.previewSuppressionReason()?.let {
                        resources.getString(R.string.test_blocked_by_guard, resources.getString(it.shortRes))
                    }
                }
            },
            tell = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() },
            store = store,
        )
    }
}

/** Never turn a malformed paste or an eight-digit ARGB value into a different RGB colour. */
private fun String.isRgbHex() = length == 6 && all { it in "0123456789abcdefABCDEF" }

@Composable
fun ColorPickerDialog(
    initialColor: Int,
    title: String,
    onDismiss: () -> Unit,
    onColorSelected: (Int) -> Unit,
    appColor: Int? = null,
    appIcon: ImageBitmap? = null,
    isAppColorSelected: Boolean = false,
    onSelectAppColor: (() -> Unit)? = null,
) {
    var chosen by rememberSaveable(initialColor) { mutableIntStateOf(initialColor) }
    var useIcon by rememberSaveable(isAppColorSelected) { mutableStateOf(isAppColorSelected) }
    var hex by rememberSaveable(chosen, stateSaver = BoundedTextSaver) {
        mutableStateOf("%06X".format(chosen and 0xFFFFFF))
    }
    val validHex = hex.isRgbHex()
    val media by Store.get(LocalContext.current).currentMedia.collectAsStateWithLifecycle()
    fun choose(value: Int, icon: Boolean = false) {
        useIcon = icon
        chosen = value
        hex = "%06X".format(value and 0xFFFFFF)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = saveableDialogContent {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ColourControls(chosen, { choose(it) }, stringResource(colourNameRes(chosen)))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ColourSwatch(
                        stringResource(R.string.colour_original), chosen == initialColor && useIcon == isAppColorSelected,
                        { choose(initialColor, isAppColorSelected) }, Modifier.size(48.dp), SolidColor(Color(initialColor)),
                    )
                    OutlinedTextField(
                        value = hex,
                        onValueChange = { text ->
                            val digits = text.trim().removePrefix("#")
                            if (digits.isRgbHex()) choose(0xFF000000.toInt() or digits.toInt(16))
                            else hex = digits
                        },
                        prefix = { Text("#") },
                        label = { Text(stringResource(R.string.colour_hex)) },
                        singleLine = true,
                        isError = !validHex,
                        supportingText = if (validHex) null else {
                            { Text(stringResource(R.string.colour_hex_hint)) }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (appColor != null && onSelectAppColor != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ColourSwatch(
                            stringResource(R.string.rules_app_colour), useIcon, { choose(appColor, true) },
                            Modifier.size(48.dp), SolidColor(Color(appColor)),
                        ) {
                            if (appIcon != null) Image(appIcon, null, Modifier.size(20.dp))
                        }
                        Caption(stringResource(R.string.rules_app_colour))
                    }
                }
                val artwork = media?.colors.orEmpty().distinct()
                if (artwork.isNotEmpty()) {
                    Caption(stringResource(R.string.media_card_title))
                    Row(Modifier.horizontalScroll(rememberScrollState()).selectableGroup()) {
                        artwork.forEach { color ->
                            ColourSwatch(
                                stringResource(colourNameRes(color)), !useIcon && chosen == color, { choose(color) },
                                Modifier.size(48.dp).semantics { stateDescription = "#%06X".format(color and 0xFFFFFF) },
                                SolidColor(Color(color)),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = validHex,
                onClick = {
                    if (useIcon && onSelectAppColor != null) onSelectAppColor() else onColorSelected(chosen)
                    onDismiss()
                },
            ) { ButtonLabel(stringResource(R.string.common_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { ButtonLabel(stringResource(R.string.common_cancel)) }
        },
    )
}

/**
 * Clickable row that displays the current colour and hex value, opening the colour dialog on click.
 */
@Composable
fun ColorPicker(
    color: Int,
    onColor: (Int) -> Unit,
    label: String = stringResource(R.string.widget_colour),
    appColor: Int? = null,
    appIcon: ImageBitmap? = null,
    isAppColorSelected: Boolean = false,
    onSelectAppColor: (() -> Unit)? = null,
) {
    var showDialog by rememberSaveable { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                showDialog = true
            }
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(label, style = MaterialTheme.typography.bodyLarge)
                if (isAppColorSelected || (appColor != null && color == appColor && onSelectAppColor == null)) {
                    Text(
                        stringResource(R.string.rules_app_colour),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Caption(String.format("#%06X", color and 0xFFFFFF))
        }
        Box(
            Modifier
                .size(36.dp)
                .background(Color(color), CircleShape)
                .border(2.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (isAppColorSelected) {
                if (appIcon != null) {
                    Image(
                        bitmap = appIcon,
                        contentDescription = stringResource(R.string.rules_app_colour),
                        modifier = Modifier.size(20.dp),
                    )
                } else if (appColor != null) {
                    val r = (appColor shr 16) and 0xFF
                    val g = (appColor shr 8) and 0xFF
                    val b = appColor and 0xFF
                    val isDark = (0.299 * r + 0.587 * g + 0.114 * b) < 140
                    Icon(
                        Icons.Rounded.Apps,
                        contentDescription = stringResource(R.string.rules_app_colour),
                        modifier = Modifier.size(20.dp),
                        tint = if (isDark) Color.White else Color.Black,
                    )
                }
            }
        }
    }

    if (showDialog) {
        ColorPickerDialog(
            initialColor = color,
            title = label,
            appColor = appColor,
            appIcon = appIcon,
            isAppColorSelected = isAppColorSelected,
            onSelectAppColor = onSelectAppColor,
            onDismiss = { showDialog = false },
            onColorSelected = onColor,
        )
    }
}

/**
 * Ten swatches and a custom one, plus hue / saturation / intensity.
 *
 * The selected swatch grows on a spring and keeps a ring, the way Pixel's wallpaper and theme
 * pickers behave, and the hue track is the gradient itself rather than a tinted bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ColourControls(
    color: Int,
    onColor: (Int) -> Unit,
    // Callers editing a named colour pass their own heading, so this stays a String. The default is
    // read from resources, which a composable default expression is allowed to do.
    label: String = stringResource(R.string.widget_colour),
) {
    // Hue, saturation and value are held here, not re-derived from the 8-bit colour each time:
    // at saturation 0 or full white that colour has no hue left, so the hue jumped to red (C-18).
    val held = rememberSaveable(saver = HeldHsv.Saver) { HeldHsv(color) }
    val hsv = held.sync(color)
    val emit: (Float, Float, Float) -> Unit = { h, s, v -> onColor(held.set(h, s, v)) }
    val emitHue: (Float) -> Unit = { h -> emit(h, saturationForHue(color, hsv[1]), hsv[2]) }
    val hueDrag = rememberSliderDrag()
    val hueInteraction = remember { MutableInteractionSource() }
    var choosingCustom by rememberSaveable { mutableStateOf(false) }
    val hueName = stringResource(R.string.widget_hue)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f).padding(end = 12.dp),
            )
            Box(
                Modifier
                    .size(30.dp)
                    .background(Color(color), CircleShape)
                    .border(2.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            )
        }

        ColourSwatches(
            palette = PRESET_COLORS,
            selectedIndex = PRESET_COLORS.indexOf(color),
            color = color,
            name = { stringResource(colourNameRes(PRESET_COLORS[it])) },
            onSelect = { onColor(PRESET_COLORS[it]) },
            onCustom = { choosingCustom = true },
        )

        // hue: the track is the spectrum, the thumb rides on top
        Box(
            Modifier
                .fillMaxWidth()
                .height(SWATCH_TARGET),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .padding(horizontal = 6.dp)
                    .background(
                        Brush.horizontalGradient(HUES),
                        CircleShape,
                    )
            )
            val shownHue = hueDrag.shown(hsv[0])
            val hueColors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.Transparent,
                inactiveTrackColor = Color.Transparent,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            )
            Slider(
                value = shownHue,
                valueRange = 0f..359f,
                onValueChange = { h -> hueDrag.change(h, emitHue) },
                onValueChangeFinished = { hueDrag.finish(emitHue) },
                modifier = Modifier.semantics {
                    contentDescription = hueName
                    stateDescription = "${shownHue.toInt()}\u00B0"
                },
                interactionSource = hueInteraction,
                colors = hueColors,
                // Outlined, so the white thumb still shows past the ends of the bar in light mode.
                thumb = {
                    SliderDefaults.Thumb(
                        interactionSource = hueInteraction,
                        // Slider measures its touch height from the thumb. Keep the 44 dp
                        // outline and give the thumb a full 48 dp target.
                        modifier = Modifier.padding(vertical = 2.dp).border(2.dp, THUMB_OUTLINE, CircleShape),
                        colors = hueColors,
                        thumbSize = DpSize(8.dp, 44.dp),
                    )
                },
            )
        }

        PixelSlider(stringResource(R.string.widget_saturation), hsv[1], 0f..1f, { s ->
            emit(hsv[0], s, hsv[2])
        }) { stringResource(R.string.widget_percent, (it * 100).toInt()) }
        PixelSlider(stringResource(R.string.widget_intensity), hsv[2], 0.05f..1f, { v ->
            emit(hsv[0], hsv[1], v)
        }) { stringResource(R.string.widget_percent, (it * 100).toInt()) }
    }

    if (choosingCustom) {
        ColourBoxDialog(
            hue = hsv[0],
            saturation = hsv[1],
            preview = { h, s -> Color.hsv(h, s, hsv[2]) },
            onDismiss = { choosingCustom = false },
            onChosen = { h, s ->
                emit(h, s, hsv[2])
                choosingCustom = false
            },
        )
    }
}

/** Dark enough to edge a white thumb on any colour, in light and dark mode alike. */
private val THUMB_OUTLINE = Color.Black.copy(alpha = 0.8f)

/**
 * The saturation a hue change should use. White and grey have no colour for a hue to turn, so the
 * bar seemed dead on them; there it jumps to the full colour.
 */
internal fun saturationForHue(color: Int, saturation: Float): Float {
    val blue = color and 0xFF
    val grey = (color shr 16 and 0xFF) == blue && (color shr 8 and 0xFF) == blue
    return if (grey) 1f else saturation
}

/** Two rows where they fit, wrapping on narrow screens. Album colours can repeat, so select by position. */
@Composable
internal fun ColourSwatches(
    palette: List<Int>,
    selectedIndex: Int,
    color: Int,
    name: @Composable (Int) -> String,
    onSelect: (Int) -> Unit,
    onCustom: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        val capacity = (maxWidth / SWATCH_TARGET).toInt().coerceAtLeast(1)
        val columns = ((palette.size + 1) / 2).coerceIn(1, capacity)
        val customFits = palette.isNotEmpty() && columns < capacity
        val custom: @Composable (Modifier) -> Unit = { modifier ->
            val selected = selectedIndex !in palette.indices
            ColourSwatch(stringResource(R.string.colour_custom), selected, onCustom, modifier, Brush.sweepGradient(HUES)) {
                if (selected) {
                    Box(
                        Modifier
                            .size(20.dp)
                            .background(Color(color), CircleShape)
                            .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(columns.toFloat())) {
                // Keep the custom picker beside the palette when possible. Otherwise let it
                // occupy the next free grid cell without shrinking any of the other targets.
                val slots = if (customFits) palette.indices else 0..palette.size
                slots.chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth(row.size.toFloat() / columns)) {
                        row.forEach { index ->
                            if (index == palette.size) custom(Modifier.weight(1f))
                            else ColourSwatch(
                                name(index), index == selectedIndex, { onSelect(index) }, Modifier.weight(1f),
                                SolidColor(Color(palette[index])),
                            )
                        }
                    }
                }
            }
            if (customFits) custom(Modifier.weight(1f))
        }
    }
}

private val SWATCH_TARGET = 48.dp

/** Every hue once around, red to red. */
private val HUES = (0..6).map { Color(Renderer.hsv(it * 60f)) }

/** A 48 dp radio target around a 34 dp circle (C-19). */
@Composable
private fun ColourSwatch(
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    fill: Brush,
    centre: @Composable () -> Unit = {},
) {
    val haptics = LocalHapticFeedback.current
    val scale = animateFloatAsState(if (selected) 1.16f else 1f, Motion.touch, label = "swatch")
    Box(
        modifier
            .height(SWATCH_TARGET)
            .selectable(selected = selected, role = Role.RadioButton) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            }
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .scaledBy(scale)
                .size(34.dp)
                .background(fill, CircleShape)
                .border(
                    if (selected) 3.dp else 1.dp,
                    if (selected) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) { centre() }
    }
}

/**
 * The colour box: drag to any hue (across) and saturation (up). It has no brightness, because
 * brightness has its own slider; [preview] shows the colour as it will be saved.
 */
@Composable
private fun ColourBoxDialog(
    hue: Float,
    saturation: Float,
    preview: (Float, Float) -> Color,
    onDismiss: () -> Unit,
    onChosen: (Float, Float) -> Unit,
) {
    var picked by rememberSaveable { mutableStateOf(hue to saturation) }
    val (h, s) = picked
    var focused by remember { mutableStateOf(false) }
    val focusColor = MaterialTheme.colorScheme.primary
    // A two-dimensional surface has no single slider value. Offer both axes to TalkBack
    // and the keyboard, updating the same draft as a drag until the user presses OK.
    fun adjust(key: Key): Boolean {
        val (currentHue, currentSaturation) = picked
        val next = when (key) {
            Key.DirectionLeft -> (currentHue - 5f).coerceAtLeast(0f) to currentSaturation
            Key.DirectionRight -> (currentHue + 5f).coerceAtMost(359f) to currentSaturation
            Key.DirectionDown -> currentHue to (currentSaturation - 0.05f).coerceAtLeast(0f)
            Key.DirectionUp -> currentHue to (currentSaturation + 0.05f).coerceAtMost(1f)
            else -> return false
        }
        if (picked == next) return false
        picked = next
        return true
    }
    val actions = buildList {
        if (h > 0f) add(CustomAccessibilityAction(stringResource(R.string.colour_hue_down)) { adjust(Key.DirectionLeft) })
        if (h < 359f) add(CustomAccessibilityAction(stringResource(R.string.colour_hue_up)) { adjust(Key.DirectionRight) })
        if (s > 0f) add(CustomAccessibilityAction(stringResource(R.string.colour_saturation_down)) { adjust(Key.DirectionDown) })
        if (s < 1f) add(CustomAccessibilityAction(stringResource(R.string.colour_saturation_up)) { adjust(Key.DirectionUp) })
    }
    val boxName = stringResource(R.string.widget_hue) + ", " + stringResource(R.string.widget_saturation)
    val boxValue = "${h.toInt()}\u00B0, " + stringResource(R.string.widget_percent, (s * 100).toInt())
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val compact = windowHeight < (if (largeFont()) 360.dp else 280.dp)
    val heading: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.colour_custom), Modifier.weight(1f).padding(end = 12.dp))
            Box(
                Modifier
                    .size(44.dp)
                    .background(preview(h, s), CircleShape)
                    .border(2.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            )
        }
    }
    val surface: @Composable () -> Unit = {
        Box(
            Modifier
                .aspectRatio(1f)
                .semantics {
                    contentDescription = boxName
                    stateDescription = boxValue
                    customActions = actions
                }
                .onFocusChanged { focused = it.isFocused }
                .onKeyEvent { it.type == KeyEventType.KeyDown && adjust(it.key) }
                .focusable()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val pick = { at: Offset ->
                            picked = colourBoxPick(at.x, at.y, size.width.toFloat(), size.height.toFloat())
                        }
                        val down = awaitFirstDown()
                        down.consume()
                        pick(down.position)
                        drag(down.id) { change ->
                            change.consume()
                            pick(change.position)
                        }
                    }
                }
                .drawBehind {
                    val corner = CornerRadius(16.dp.toPx())
                    drawRoundRect(Brush.horizontalGradient(HUES), cornerRadius = corner)
                    drawRoundRect(
                        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0f), Color.White)),
                        cornerRadius = corner,
                    )
                    if (focused) drawRoundRect(focusColor, cornerRadius = corner, style = Stroke(4.dp.toPx()))
                    // Kept whole inside the square, so the ring never leaves it at an edge.
                    val radius = minOf(13.dp.toPx(), size.minDimension / 2f)
                    val at = Offset(
                        (h / 360f * size.width).coerceIn(radius, size.width - radius),
                        ((1f - s) * size.height).coerceIn(radius, size.height - radius),
                    )
                    drawCircle(Color.hsv(h, s, 1f), radius, at)
                    drawCircle(THUMB_OUTLINE, radius, at, style = Stroke(5.dp.toPx()))
                    drawCircle(Color.White, radius, at, style = Stroke(2.dp.toPx()))
                }
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = if (compact) null else heading,
        text = {
            // A tall title can leave only a sliver of the square in landscape or split screen.
            if (compact) Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).padding(end = 12.dp)) { heading() }
                surface()
            } else surface()
        },
        confirmButton = {
            TextButton(onClick = {
                // Untouched, the colour stays exactly as it was, with no rounding.
                if (picked == (hue to saturation)) onDismiss() else onChosen(h, s)
            }) { ButtonLabel(stringResource(R.string.common_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { ButtonLabel(stringResource(R.string.common_cancel)) }
        },
    )
}

/** Hue (0 to 359) and saturation (1 at the top) under a point of the colour box, held inside it. */
internal fun colourBoxPick(x: Float, y: Float, width: Float, height: Float): Pair<Float, Float> =
    (x / width * 360f).coerceIn(0f, 359f) to (1f - y / height).coerceIn(0f, 1f)

/**
 * The picker's HSV, kept across recompositions. A colour that came back from our own [set] keeps
 * the held values; a colour from outside (a swatch, a preset) re-seeds them, keeping the old hue
 * when the new colour has none (grey, white or black).
 */
internal class HeldHsv(color: Int) {
    private var hsv = toHsv(color)
    private var lastColor = color

    fun sync(color: Int): FloatArray {
        if (color != lastColor) {
            val fresh = toHsv(color)
            hsv = if (fresh[1] == 0f || fresh[2] == 0f) floatArrayOf(hsv[0], fresh[1], fresh[2]) else fresh
            lastColor = color
        }
        return hsv
    }

    fun set(h: Float, s: Float, v: Float): Int {
        hsv = floatArrayOf(h, s, v)
        lastColor = android.graphics.Color.HSVToColor(hsv)
        return lastColor
    }

    companion object {
        // At zero saturation RGB loses the hue. Keep the exact slider values, and the RGB they
        // belong to so sync() can still recognise an external swatch or preset on recreation.
        val Saver = listSaver<HeldHsv, Any>(
            save = { listOf(it.lastColor, it.hsv) },
            restore = { saved -> HeldHsv(saved[0] as Int).apply { hsv = saved[1] as FloatArray } },
        )

        private fun toHsv(color: Int) = FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) }
    }
}

/**
 * Eight LED colours from the wallpaper's own Material You scheme, whether or not the app's colours
 * follow it.
 */
fun wallpaperLedColours(context: Context, dark: Boolean): List<Int> {
    val scheme = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    return wallpaperLedColoursFrom(
        listOf(scheme.primary, scheme.secondary, scheme.tertiary)
            .map { android.graphics.Color.valueOf(it.red, it.green, it.blue).toArgb() },
    )
}

/**
 * Walks between the [seeds]' colours so all eight LEDs differ but stay in the wallpaper's family.
 *
 * Saturation and value are pushed up, because scheme tones are pale by design and pale is nearly
 * invisible on an LED. A seed that is close to grey has no hue worth keeping, though: its hue
 * reads as 0, and pushing that to full saturation turned a monochrome theme into eight red LEDs
 * (FAIL-11). Such a seed stays neutral, white at full value, and a walk between a neutral and a
 * coloured seed fades between the two.
 */
internal fun wallpaperLedColoursFrom(seeds: List<Int>): List<Int> {
    val colours = seeds.ifEmpty { listOf(0xFFFFFFFF.toInt()) }
    fun saturationOf(c: Int): Float {
        val max = maxOf(c shr 16 and 0xFF, c shr 8 and 0xFF, c and 0xFF)
        val min = minOf(c shr 16 and 0xFF, c shr 8 and 0xFF, c and 0xFF)
        return if (max == 0) 0f else (max - min).toFloat() / max
    }
    // A colourful scheme's own secondary is pale in the dark theme (#CCC2DC: 0.118) but still has
    // its hue, so the higher bar applies only when no seed clears it: a grey theme.
    val greyTheme = colours.all { saturationOf(it) < GREY_THEME_SATURATION }
    val keys = colours.map { seed ->
        val r = (seed shr 16 and 0xFF) / 255f
        val g = (seed shr 8 and 0xFF) / 255f
        val b = (seed and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val hue = when {
            max == min -> 0f
            max == r -> 60f * (((g - b) / (max - min)) % 6f)
            max == g -> 60f * ((b - r) / (max - min) + 2f)
            else -> 60f * ((r - g) / (max - min) + 4f)
        }.let { if (it < 0f) it + 360f else it }
        // Grey in, white out: only a seed with real colour keeps its hue at full saturation.
        hue to if (greyTheme || saturationOf(seed) < NEUTRAL_SATURATION) 0f else 1f
    }
    return (0 until LED_COUNT).map { i ->
        val t = i.toFloat() / LED_COUNT * keys.size
        val (hueA, satA) = keys[t.toInt().coerceAtMost(keys.lastIndex)]
        val (hueB, satB) = keys[(t.toInt() + 1).coerceAtMost(keys.lastIndex)]
        val f = t - t.toInt()
        // A neutral end has no hue of its own, so the walk keeps the coloured end's.
        val fromHue = if (satA == 0f) hueB else hueA
        val toHue = if (satB == 0f) hueA else hueB
        Renderer.hsv(fromHue + (toHue - fromHue) * f, satA + (satB - satA) * f, 1f)
    }
}

/** A scheme whose seeds are all below this is a grey theme. */
private const val GREY_THEME_SATURATION = 0.12f

/**
 * Below this a single seed has no hue worth keeping, whatever the others are: a near-grey accent
 * (#C8BFBF, 0.045) stays white, the palest real secondary (#CCC2DC, 0.118) keeps its colour.
 */
private const val NEUTRAL_SATURATION = 0.08f
