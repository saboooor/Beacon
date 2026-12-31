package com.hilight.studio

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import kotlin.math.cos
import kotlin.math.sin

/**
 * The device drawn in the Live hero.
 *
 * Google's press renders are copyrighted, so this is a vector reconstruction rather than a bundled
 * image — which also lets the glow be driven by the live pattern maths. The layouts follow the launch
 * hardware: on the Pro and Pro XL, HiLight sits at the right-hand end of the full-width camera bar;
 * on the Pro Fold the bar is a compact block in the top-left corner; the non-Pro Pixel 11 has no
 * HiLight at all.
 */
enum class DeviceProfile(
    /**
     * Marketing name, which is not translated — a Pixel 11 Pro is called that in every language.
     * [labelRes] is set only for the fallback profile, whose label is a phrase rather than a name.
     */
    val label: String,
    @StringRes val labelRes: Int? = null,
    /** width / height of the body */
    val aspect: Float,
    val lensCount: Int,
    val hasHiLight: Boolean,
    val foldStyle: Boolean = false,
    /** body width as a fraction of the canvas — over 1 means the device runs off the sides */
    val zoom: Float = 0.93f,
    /** where the body's left edge sits, as a fraction of the canvas */
    val originX: Float = -1f,
) {
    PRO_XL("Pixel 11 Pro XL", aspect = 0.470f, lensCount = 3, hasHiLight = true),
    PRO("Pixel 11 Pro", aspect = 0.455f, lensCount = 3, hasHiLight = true),
    FOLD(
        "Pixel 11 Pro Fold", aspect = 0.950f, lensCount = 3, hasHiLight = true, foldStyle = true,
        zoom = 1.15f, originX = 0.035f,
    ),
    BASE("Pixel 11", aspect = 0.462f, lensCount = 2, hasHiLight = false),
    GENERIC("this device", labelRes = R.string.device_generic, aspect = 0.465f, lensCount = 3, hasHiLight = true),
    ;

    companion object {
        /** Best-effort match on the marketing name, which is what Build.MODEL carries on Pixels. */
        fun detect(model: String = Build.MODEL): DeviceProfile {
            val m = model.lowercase()
            return when {
                !m.contains("pixel") -> GENERIC
                m.contains("fold") -> FOLD
                m.contains("pro xl") -> PRO_XL
                m.contains("pro") -> PRO
                m.contains("pixel 11") -> BASE
                else -> GENERIC
            }
        }
    }
}

@Composable
fun rememberDeviceProfile(): DeviceProfile = remember { DeviceProfile.detect() }

/**
 * The back of the phone with HiLight lit by the real pattern maths, plus the light it pools onto the
 * surface underneath — which is how the feature is actually seen, face-down.
 *
 * The array reads as one diffused disc rather than eight pinpoints, because the eight LEDs sit behind
 * the flash window; the individual colours still drive the disc, so a chase or a rainbow visibly
 * travels around it.
 */
@Composable
fun DeviceHero(
    pattern: Pattern,
    cfg: Ambient,
    active: Boolean,
    modifier: Modifier = Modifier,
    profile: DeviceProfile = rememberDeviceProfile(),
    heightDp: Int = 190,
    /** False while the LEDs aren't actually animating the look: a still frame, no frame loop. */
    animate: Boolean = true,
) {
    val (onScreen, tracking) = rememberOnScreen()
    val frameState = rememberLedFrame(pattern, cfg, active && profile.hasHiLight && onScreen, animate)
    val bloom by animateFloatAsState(
        targetValue = if (active && profile.hasHiLight) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow),
        label = "bloom",
    )

    // Assembled before the modifier chain because a semantics block is not a composable scope, so
    // stringResource cannot be called inside it.
    val modelName = profile.labelRes?.let { stringResource(it) } ?: profile.label
    val doing = when {
        !profile.hasHiLight -> stringResource(R.string.hero_no_array)
        !active -> stringResource(R.string.hero_array_off)
        else -> stringResource(R.string.hero_showing, stringResource(pattern.labelRes))
    }
    val description = stringResource(R.string.hero_description, modelName, doing)

    Box(
        modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .clip(RoundedCornerShape(26.dp))           // the device is cropped by the card edge
            .then(tracking)
            .semantics { contentDescription = description },
    ) {
        Canvas(Modifier.fillMaxWidth().height(heightDp.dp)) {
            val frame = frameState.value
            drawRect(Stage)
            drawRect(
                brush = Brush.radialGradient(
                    listOf(StageHigh, Stage),
                    center = Offset(size.width / 2f, size.height * 0.30f),
                    radius = size.width * 0.8f,
                ),
            )

            // Only the top of the device is shown, framed on the camera bar the way Google's own
            // close-ups are; the body deliberately runs off the bottom of the card.
            val phoneW = size.width * profile.zoom
            val phoneH = phoneW / profile.aspect
            val left =
                if (profile.originX >= 0f) size.width * profile.originX
                else (size.width - phoneW) / 2f
            val top = size.height * 0.07f
            val corner = phoneW * if (profile.foldStyle) 0.10f else 0.13f

            if (bloom > 0.01f) drawSpill(frame, left, top, phoneW, bloom)
            drawBody(left, top, phoneW, phoneH, corner)

            if (profile.foldStyle) {
                drawFoldCameraBlock(frame, left, top, phoneW, phoneH, bloom)
            } else {
                drawVisorBar(frame, left, top, phoneW, phoneH, profile, bloom)
            }
        }
    }
}

// The device keeps its own graphite palette whatever the wallpaper does: a real Pixel is dark, and the
// LEDs only read as light against a dark body.
private val Stage = Color(0xFF0C0E11)
private val StageHigh = Color(0xFF1A1D22)
private val Body = Color(0xFF23262B)
private val BodyEdge = Color(0xFF3C4045)
private val Visor = Color(0xFF0E1114)
private val Lens = Color(0xFF07090B)
private val LensRing = Color(0xFF4A4F55)

private fun DrawScope.drawBody(left: Float, top: Float, w: Float, h: Float, corner: Float) {
    drawRoundRect(Body, Offset(left, top), Size(w, h), CornerRadius(corner))
    drawRoundRect(
        BodyEdge.copy(alpha = 0.7f),
        Offset(left, top),
        Size(w, h),
        CornerRadius(corner),
        style = Stroke(width = size.height * 0.004f),
    )
    drawRoundRect(
        brush = Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.05f), Color.Transparent),
            start = Offset(left, top),
            end = Offset(left + w, top + h * 0.6f),
        ),
        topLeft = Offset(left, top),
        size = Size(w, h),
        cornerRadius = CornerRadius(corner),
    )
}

/** Pro and Pro XL: full-width pill, three lenses, HiLight at the right-hand end. */
internal fun DrawScope.drawVisorBar(
    frame: IntArray,
    left: Float,
    top: Float,
    phoneW: Float,
    phoneH: Float,
    profile: DeviceProfile,
    bloom: Float,
) {
    val barH = phoneW * 0.245f
    val barTop = top + phoneH * 0.105f
    val inset = phoneW * 0.05f
    val barW = phoneW - inset * 2
    val cy = barTop + barH / 2f

    drawRoundRect(Visor, Offset(left + inset, barTop), Size(barW, barH), CornerRadius(barH / 2))
    drawRoundRect(
        LensRing.copy(alpha = 0.5f),
        Offset(left + inset, barTop),
        Size(barW, barH),
        CornerRadius(barH / 2),
        style = Stroke(width = size.height * 0.003f),
    )

    val lensR = barH * 0.31f
    val positions = if (profile.lensCount >= 3) listOf(0.14f, 0.32f, 0.50f) else listOf(0.18f, 0.40f)
    positions.forEach { fx -> drawLens(left + inset + barW * fx, cy, lensR) }

    // the small square sensor window that sits above the flash on the real bar
    val sensorSize = barH * 0.13f
    drawRoundRect(
        Color(0xFF2A2E33),
        Offset(left + inset + barW * 0.70f - sensorSize / 2, cy - barH * 0.34f),
        Size(sensorSize, sensorSize),
        CornerRadius(sensorSize * 0.25f),
    )

    if (profile.hasHiLight) {
        drawHiLightDisc(frame, Offset(left + inset + barW * 0.80f, cy), barH * 0.335f, bloom)
    } else {
        // non-Pro: plain flash, no array
        drawLens(left + inset + barW * 0.74f, cy, barH * 0.15f)
    }
}

/** Pro Fold: compact camera block in the top-left corner, HiLight inside it. */
internal fun DrawScope.drawFoldCameraBlock(
    frame: IntArray,
    left: Float,
    top: Float,
    phoneW: Float,
    phoneH: Float,
    bloom: Float,
) {
    val blockW = phoneW * 0.40f
    val blockH = phoneW * 0.165f
    val blockLeft = left + phoneW * 0.045f
    val blockTop = top + phoneH * 0.055f
    val cy = blockTop + blockH / 2f

    drawRoundRect(Visor, Offset(blockLeft, blockTop), Size(blockW, blockH), CornerRadius(blockH * 0.42f))
    drawRoundRect(
        LensRing.copy(alpha = 0.5f),
        Offset(blockLeft, blockTop),
        Size(blockW, blockH),
        CornerRadius(blockH * 0.42f),
        style = Stroke(width = size.height * 0.003f),
    )

    // three rear cameras, then the array
    val lensR = blockH * 0.28f
    listOf(0.15f, 0.35f, 0.55f).forEach { fx -> drawLens(blockLeft + blockW * fx, cy, lensR) }
    drawHiLightDisc(frame, Offset(blockLeft + blockW * 0.82f, cy), blockH * 0.30f, bloom)

    // hinge seam, so the silhouette reads as the foldable
    drawRoundRect(
        BodyEdge.copy(alpha = 0.55f),
        Offset(left + phoneW * 0.495f, top + phoneH * 0.02f),
        Size(phoneW * 0.012f, phoneH * 0.96f),
        CornerRadius(phoneW * 0.006f),
    )
}

private fun DrawScope.drawLens(cx: Float, cy: Float, r: Float) {
    drawCircle(Lens, radius = r, center = Offset(cx, cy))
    drawCircle(
        LensRing.copy(alpha = 0.85f),
        radius = r,
        center = Offset(cx, cy),
        style = Stroke(width = size.height * 0.0035f),
    )
    drawCircle(Color(0xFF10131A), radius = r * 0.6f, center = Offset(cx, cy))
    // glass highlight
    drawCircle(
        Color(0xFF3D4A6B).copy(alpha = 0.55f),
        radius = r * 0.2f,
        center = Offset(cx - r * 0.18f, cy - r * 0.2f),
    )
}

/**
 * HiLight itself: eight LEDs behind one flash window.
 *
 * Each LED is placed on a ring inside the window and blurred outward, so the result looks like the
 * single diffused disc on the real hardware while still showing pattern movement around it.
 */
private fun DrawScope.drawHiLightDisc(colors: IntArray, center: Offset, radius: Float, bloom: Float) {
    // the dark window the array shines through
    drawCircle(Color(0xFF05070A), radius = radius * 1.12f, center = center)
    drawCircle(
        LensRing.copy(alpha = 0.5f),
        radius = radius * 1.12f,
        center = center,
        style = Stroke(width = size.height * 0.0025f),
    )

    if (bloom <= 0.01f || colors.isEmpty()) {
        drawCircle(Color(0xFF0C1016), radius = radius, center = center)
        return
    }

    val n = colors.size
    var lumSum = 0f
    var r = 0f
    var g = 0f
    var b = 0f
    for (i in 0 until n) {
        val c = Color(colors[i])
        lumSum += (c.red + c.green + c.blue) / 3f
        r += c.red; g += c.green; b += c.blue
    }
    val avg = Color(r / n, g / n, b / n)
    val lum = lumSum / n

    // The lamp itself: a crisp disc of the blended colour, with each LED's own colour showing through
    // from its position inside the window. Clipped, so the light does not smear across the bar.
    clipPath(Path().apply { addOval(Rect(center = center, radius = radius)) }) {
        drawCircle(avg.copy(alpha = 0.92f * bloom), radius = radius, center = center)
        for (i in 0 until n) {
            val c = Color(colors[i])
            if ((c.red + c.green + c.blue) / 3f <= 0.01f) continue
            val pos = center + ledOffset(i, n, radius * 0.46f)
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(c.copy(alpha = 0.75f * bloom), c.copy(alpha = 0f)),
                    center = pos,
                    radius = radius * 0.85f,
                ),
                radius = radius * 0.85f,
                center = pos,
            )
        }
        // hot centre
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.30f * bloom * lum), Color.Transparent),
                center = center,
                radius = radius * 0.6f,
            ),
            radius = radius * 0.6f,
            center = center,
        )
    }

    // bloom outside the window, kept modest so the disc keeps its edge
    drawCircle(
        brush = Brush.radialGradient(
            listOf(avg.copy(alpha = 0.34f * bloom * lum), Color.Transparent),
            center = center,
            radius = radius * 2.5f,
        ),
        radius = radius * 2.5f,
        center = center,
    )
}

/** Soft pool of colour under the phone. */
private fun DrawScope.drawSpill(colors: IntArray, left: Float, top: Float, phoneW: Float, bloom: Float) {
    var r = 0f
    var g = 0f
    var b = 0f
    colors.forEach {
        val c = Color(it)
        r += c.red; g += c.green; b += c.blue
    }
    val n = colors.size.coerceAtLeast(1)
    val avg = Color(r / n, g / n, b / n)
    val lum = (avg.red + avg.green + avg.blue) / 3f
    if (lum < 0.02f) return
    val center = Offset(left + phoneW / 2f, top + phoneW * 0.22f)
    val radius = phoneW * 1.25f
    drawCircle(
        brush = Brush.radialGradient(
            listOf(avg.copy(alpha = 0.32f * bloom * lum), Color.Transparent),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

// Manual frame loops do not honour Compose's animation scale on their own. Read its observable
// value in composition so changing Remove animations also stops or resumes an open preview.
@Composable
private fun previewMotionEnabled(): Boolean =
    rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor != 0f

/**
 * Drives previews at the hardware's own frame rate using the shared pattern maths, so what is on
 * screen matches what the LEDs are doing.
 */
@Composable
fun rememberLedFrame(
    pattern: Pattern,
    cfg: Ambient,
    active: Boolean = true,
    animate: Boolean = true,
): State<IntArray> {
    val frame = remember { mutableStateOf(DARK_FRAME) }
    val moving = animate && previewMotionEnabled()
    // The frame clock is monotonic and pauses while the app is stopped, so the loop neither runs in
    // the background (C-17) nor sees time step backwards and draw corrupt colours (N-20). Callers
    // read the state while drawing, so each frame redraws without recomposing.
    LaunchedEffect(pattern, cfg, active, moving) {
        if (!active) {
            frame.value = DARK_FRAME
            return@LaunchedEffect
        }
        // Off, solid and stationary gradients or custom looks never change: draw them once.
        if (Renderer.isStatic(pattern, cfg)) {
            frame.value = Renderer.frame(pattern, 0, cfg)
            return@LaunchedEffect
        }
        // Not animating right now (FAIL-7): one representative frame, and no frame loop.
        if (!moving) {
            frame.value = stillFrame(pattern, cfg)
            return@LaunchedEffect
        }
        var start = -1L
        var last = -1L
        while (true) {
            // Let Compose pause infinite previews while settling or restoring a dialog.
            withInfiniteAnimationFrameMillis { now ->
                if (start < 0) start = now
                if (last < 0 || now - last >= PREVIEW_FRAME_MS) {
                    last = now
                    frame.value = Renderer.frame(pattern, now - start, cfg)
                }
            }
        }
    }
    return frame
}

/**
 * Sample a complete cycle with a fixed amount of work. A fixed 100 ms step repeatedly hit
 * the dark start of a 100 ms pulse, and four seconds missed the peak of a slow meter.
 */
internal fun stillFrame(pattern: Pattern, cfg: Ambient): IntArray {
    val spanMs = if (pattern.usesSpeed) cfg.speedMs.coerceAtLeast(60).toLong() else 4_000L
    return (0..STILL_SAMPLE_STEPS).asSequence()
        .map { Renderer.frame(pattern, it * spanMs / STILL_SAMPLE_STEPS, cfg) }
        .maxBy { frame -> frame.sumOf { (it shr 16 and 0xFF) + (it shr 8 and 0xFF) + (it and 0xFF) } }
}

private const val STILL_SAMPLE_STEPS = 40

/** Light.getMinUpdatePeriodMillis(): the hardware's own frame period. */
private const val PREVIEW_FRAME_MS = 33L
private val DARK_FRAME = IntArray(LED_COUNT) { 0xFF000000.toInt() }

/** Tracks whether this layout is on screen, so previews scrolled out of view stop animating. */
@Composable
private fun rememberOnScreen(): Pair<Boolean, Modifier> {
    var onScreen by remember { mutableStateOf(true) }
    return onScreen to Modifier.onGloballyPositioned { onScreen = !it.boundsInWindow().isEmpty }
}

@Composable
private fun ledPreviewLabel(pattern: Pattern, active: Boolean): String = stringResource(
    if (active) R.string.hero_strip_preview else R.string.hero_strip_off,
    stringResource(pattern.labelRes),
)

/** Linear preview on the Style tab, with one dot per addressable LED. */
@Composable
fun LedStrip(
    pattern: Pattern,
    cfg: Ambient,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    heightDp: Int = 40,
) {
    val (onScreen, tracking) = rememberOnScreen()
    val frame = rememberLedFrame(pattern, cfg, active && onScreen)
    val label = ledPreviewLabel(pattern, active)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .then(tracking)
            .semantics { contentDescription = label },
    ) {
        val frame = frame.value
        val n = frame.size
        val gap = size.width / (n * 3.2f)
        val d = (size.width - gap * (n - 1)) / n
        val r = minOf(d, size.height) / 2.6f
        for (i in 0 until n) {
            val c = Color(frame[i])
            val cx = i * (d + gap) + d / 2f
            val cyc = size.height / 2f
            val lum = (c.red + c.green + c.blue) / 3f
            if (lum > 0.02f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(c.copy(alpha = 0.45f * lum), Color.Transparent),
                        center = Offset(cx, cyc),
                        radius = r * 3.4f,
                    ),
                    radius = r * 3.4f,
                    center = Offset(cx, cyc),
                )
            }
            drawCircle(Color.Black.copy(alpha = 0.14f), radius = r * 1.2f, center = Offset(cx, cyc))
            drawCircle(c, radius = r, center = Offset(cx, cyc))
        }
    }
}

// LED 1 sits at twelve o'clock. The drawing and touch targets follow the same physical order.
private fun ledOffset(index: Int, count: Int, radius: Float): Offset {
    val angle = index.toFloat() / count * 2f * Math.PI.toFloat() - Math.PI.toFloat() / 2f
    return Offset(cos(angle) * radius, sin(angle) * radius)
}

private const val LED_ORBIT = 0.61f

private fun DrawScope.drawHiLight8LedRing(
    colors: IntArray,
    center: Offset,
    outerRadius: Float,
    bloom: Float,
) {
    val n = colors.size.coerceAtLeast(LED_COUNT)

    // Outer subtle ambient glow across the module when active
    if (bloom > 0.01f) {
        var totalLum = 0f
        var rSum = 0f
        var gSum = 0f
        var bSum = 0f
        for (i in 0 until minOf(n, colors.size)) {
            val c = Color(colors[i])
            val l = (c.red + c.green + c.blue) / 3f
            totalLum += l
            rSum += c.red * l
            gSum += c.green * l
            bSum += c.blue * l
        }
        if (totalLum > 0.02f) {
            val avgColor = Color(rSum / totalLum, gSum / totalLum, bSum / totalLum)
            val avgLum = (totalLum / n).coerceIn(0f, 1f)
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(avgColor.copy(alpha = 0.28f * bloom * avgLum), Color.Transparent),
                    center = center,
                    radius = outerRadius * 1.35f,
                ),
                radius = outerRadius * 1.35f,
                center = center,
            )
        }
    }

    // 1. Outer camera visor bezel & glass housing
    drawCircle(Color(0xFF0C0F14), radius = outerRadius, center = center)
    drawCircle(
        LensRing.copy(alpha = 0.65f),
        radius = outerRadius,
        center = center,
        style = Stroke(width = maxOf(1.2f, outerRadius * 0.06f)),
    )

    // Subtle recessed ring channel where the 8 LEDs sit
    drawCircle(Color(0xFF13171E), radius = outerRadius * 0.88f, center = center)

    // Center optical sensor hub
    val hubRadius = outerRadius * 0.34f
    drawCircle(Color(0xFF080A0D), radius = hubRadius, center = center)
    drawCircle(
        LensRing.copy(alpha = 0.45f),
        radius = hubRadius,
        center = center,
        style = Stroke(width = maxOf(1.0f, outerRadius * 0.04f)),
    )
    drawCircle(
        Color(0xFF181C23),
        radius = hubRadius * 0.55f,
        center = center,
    )

    // 2. The 8 distinct LEDs
    val ringRadius = outerRadius * LED_ORBIT
    val ledRadius = outerRadius * 0.16f

    for (i in 0 until n) {
        val pos = center + ledOffset(i, n, ringRadius)

        val rawColor = if (i < colors.size) Color(colors[i]) else Color.Black
        val lum = ((rawColor.red + rawColor.green + rawColor.blue) / 3f).coerceIn(0f, 1f)
        val isLit = bloom > 0.01f && lum > 0.02f

        if (isLit) {
            // Radiant glow per LED
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(rawColor.copy(alpha = 0.60f * bloom * lum), Color.Transparent),
                    center = pos,
                    radius = ledRadius * 3.2f,
                ),
                radius = ledRadius * 3.2f,
                center = pos,
            )

            // LED socket
            drawCircle(Color(0xFF0F1217), radius = ledRadius * 1.18f, center = pos)

            // Illuminated LED diode
            drawCircle(
                rawColor.copy(alpha = (0.88f + 0.12f * lum).coerceIn(0f, 1f)),
                radius = ledRadius,
                center = pos,
            )

            // Intense hot specular core
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.75f * bloom * lum), rawColor.copy(alpha = 0f)),
                    center = pos,
                    radius = ledRadius * 0.60f,
                ),
                radius = ledRadius * 0.60f,
                center = pos,
            )

            // Fine illuminated rim
            drawCircle(
                rawColor.copy(alpha = 0.70f * bloom),
                radius = ledRadius,
                center = pos,
                style = Stroke(width = maxOf(1f, ledRadius * 0.22f)),
            )
        } else {
            // Unlit LED diode socket and phosphor
            drawCircle(Color(0xFF0A0C10), radius = ledRadius * 1.18f, center = pos)
            drawCircle(Color(0xFF1A1F27), radius = ledRadius, center = pos)
            drawCircle(
                Color(0xFF2B323E),
                radius = ledRadius,
                center = pos,
                style = Stroke(width = maxOf(1f, ledRadius * 0.20f)),
            )
            // Tiny inactive phosphor core
            drawCircle(Color(0xFF14171E), radius = ledRadius * 0.45f, center = pos)
        }
    }
}

/**
 * Standalone HiLight preview accurately rendering the 8 physical addressable LEDs in a ring
 * with individual emitter diodes, specular highlights, and active bloom.
 */
@Composable
fun HiLightDiscPreview(
    pattern: Pattern,
    cfg: Ambient,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val label = if (active) stringResource(R.string.hero_showing, stringResource(pattern.labelRes))
    else stringResource(R.string.hero_array_off)
    PatternDiscPreview(pattern, cfg, active, modifier, label)
}

/** Keep the pattern name available to TalkBack even when the rule is disabled. */
@Composable
internal fun RuleDiscPreview(look: Ambient, active: Boolean, modifier: Modifier) {
    PatternDiscPreview(look.pattern, look, active, modifier, ledPreviewLabel(look.pattern, active))
}

@Composable
private fun PatternDiscPreview(
    pattern: Pattern,
    cfg: Ambient,
    active: Boolean,
    modifier: Modifier,
    label: String,
) {
    val (onScreen, tracking) = rememberOnScreen()
    val frame = rememberLedFrame(pattern, cfg, active && onScreen)
    val bloom = animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow),
        label = "disc_preview_bloom",
    )
    DiscCanvas(modifier.then(tracking), label, bloom) { frame.value }
}

@Composable
internal fun MusicDiscPreview(
    palette: List<Int>,
    levels: State<Long?>,
    demo: MusicLook?,
    modifier: Modifier,
) {
    val (onScreen, tracking) = rememberOnScreen()
    val frame = rememberDiscFrame(palette, levels, demo, onScreen, showIdlePalette = false)
    DiscCanvas(modifier.then(tracking), stringResource(R.string.music_visualizer), null, frame)
}

@Composable
private fun rememberDiscFrame(
    palette: List<Int>,
    levels: State<Long?>?,
    demo: MusicLook?,
    onScreen: Boolean,
    showIdlePalette: Boolean,
): () -> IntArray {
    val sample = remember { mutableLongStateOf(0L) }
    val moving = previewMotionEnabled()
    LaunchedEffect(onScreen, demo, moving) {
        if (onScreen && demo != null && moving) {
            var last = -1L
            while (true) withInfiniteAnimationFrameMillis { now ->
                if (last < 0 || now - last >= PREVIEW_FRAME_MS) {
                    sample.longValue = demo.sampleLevels(now)
                    last = now
                }
            }
        }
    }
    val colors = remember(palette) { palette.toIntArray() }
    val idle = if (showIdlePalette) colors else DARK_FRAME
    // In reduced motion, only the arrival or loss of a signal matters. Show the eight chosen
    // colours without redrawing for every gain change or synthesising a sample animation.
    val hasLevels by remember(levels) { derivedStateOf { levels?.value != null } }
    // Read the changing state in the draw phase so the surrounding media card stays still.
    return frame@{
        if (!onScreen) return@frame DARK_FRAME
        if (!moving) return@frame if (demo != null || hasLevels) colors else idle
        val gains = if (demo != null) sample.longValue else levels?.value
        if (gains == null) idle else colors.copyOf().also { com.hilight.core.MusicFrame.apply(it, gains) }
    }
}

/** Keep the selected socket visible even when its band is silent or its colour is black. */
@Composable
internal fun LedSelector(
    colours: List<Int>,
    editingLed: Int,
    onSelect: (Int) -> Unit,
    levels: State<Long?>? = null,
    demo: MusicLook? = null,
) {
    val (onScreen, tracking) = rememberOnScreen()
    val frame = rememberDiscFrame(colours, levels, demo, onScreen, showIdlePalette = true)
    val haptics = LocalHapticFeedback.current
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val diameter = minOf(maxWidth, 248.dp)
        val bezel = diameter * 0.46f
        val orbit = bezel * LED_ORBIT
        Box(
            Modifier.size(diameter).then(tracking).selectableGroup().drawBehind {
                drawHiLight8LedRing(frame(), center, bezel.toPx(), bloom = 1f)
                val selected = center + ledOffset(editingLed, LED_COUNT, orbit.toPx())
                val rim = bezel.toPx() * 0.21f
                drawCircle(Color.Black, rim, selected, style = Stroke(5.dp.toPx()))
                drawCircle(Color.White, rim, selected, style = Stroke(2.5.dp.toPx()))
            },
            contentAlignment = Alignment.Center,
        ) {
            repeat(LED_COUNT) { index ->
                val label = stringResource(R.string.style_led_number, index + 1)
                Box(
                    Modifier
                        .absoluteOffset { ledOffset(index, LED_COUNT, orbit.toPx()).round() }
                        .size(48.dp)
                        .clip(CircleShape)
                        .selectable(selected = index == editingLed, role = Role.RadioButton) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSelect(index)
                        }
                        .semantics { contentDescription = label },
                )
            }
        }
    }
}

@Composable
private fun DiscCanvas(modifier: Modifier, label: String, bloom: State<Float>?, frame: () -> IntArray) {
    Canvas(modifier = modifier.semantics { contentDescription = label }) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val outerRadius = minOf(size.width, size.height) * 0.42f
        drawHiLight8LedRing(frame(), center, outerRadius, bloom?.value ?: 1f)
    }
}
