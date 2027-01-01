package com.hilight.studio

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.launch

/** A button Back commits without samples. Cancellation only rewinds the preview. */
@Composable
private fun rememberBackProgress(
    key: Any?,
    enabled: Boolean,
    onSwipeEdge: (Int) -> Unit = {},
    onBack: () -> Unit,
): State<Float> {
    val progress = remember(key, enabled) { Animatable(0f) }
    val active by rememberUpdatedState(progress)
    val commit by rememberUpdatedState(onBack)
    val scope = rememberCoroutineScope()
    PredictiveBackHandler(enabled = enabled) { events ->
        try {
            events.collect { event ->
                if (active === progress) {
                    if (event.progress > 0f) onSwipeEdge(event.swipeEdge)
                    progress.snapTo(event.progress.coerceIn(0f, 1f))
                }
            }
            // A tap or dialog can supersede the gesture before Android delivers its last event.
            if (active === progress) commit()
        } finally {
            if (progress.value > 0f) scope.launch { progress.animateTo(0f, tween(150)) }
        }
    }
    return progress.asState()
}

/** The enum order matches the tab row. Mirror physical offsets when the row is RTL. */
internal fun <T : Enum<T>> AnimatedContentTransitionScope<T>.tabTransition(
    layoutDirection: LayoutDirection,
): ContentTransform {
    val forward = targetState.ordinal > initialState.ordinal
    val side = if (forward == (layoutDirection == LayoutDirection.Ltr)) 1 else -1
    val motion = spring<IntOffset>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )
    return (slideInHorizontally(motion) { side * it / 6 } + fadeIn())
        .togetherWith(slideOutHorizontally(motion) { -side * it / 6 } + fadeOut())
}

/** Slide the two pages side by side during a gesture, keeping the normal animation for taps. */
@Composable
internal fun <T> PredictiveContent(
    page: T,
    backPage: T,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    transitionSpec: AnimatedContentTransitionScope<T>.() -> ContentTransform = {
        fadeIn(tween(180)) togetherWith fadeOut(tween(120))
    },
    content: @Composable AnimatedContentScope.(T) -> Unit,
) {
    val state = remember { SeekableTransitionState(page) }
    val transition = rememberTransition(state, label = "Page")
    var direction by remember { mutableStateOf<SlideDirection?>(null) }
    val progress by rememberBackProgress(
        key = page,
        enabled = enabled && page != backPage,
        onSwipeEdge = { edge ->
            direction = if (edge == BackEventCompat.EDGE_RIGHT) SlideDirection.Left else SlideDirection.Right
        },
        onBack = onBack,
    )

    LaunchedEffect(page, backPage, progress) {
        when {
            progress > 0f -> state.seekTo(progress * .8f, backPage)
            state.currentState != page -> state.animateTo(page)
            state.targetState != page -> {
                // Rewind a tap interrupted before it settled. animateTo(currentState)
                // can leave the outgoing content mounted in a seekable transition.
                val fraction = state.fraction
                if (direction == null && fraction > 0f) {
                    val target = state.targetState
                    val duration = (240 * fraction).toLong().coerceAtLeast(1)
                    val start = withFrameMillis { it }
                    var elapsed = 0L
                    while (elapsed < duration) {
                        elapsed = withFrameMillis { it } - start
                        state.seekTo(fraction * (1f - elapsed.toFloat() / duration).coerceAtLeast(0f), target)
                    }
                }
                state.snapTo(page)
            }
        }
        if (progress == 0f) direction = null
    }
    transition.AnimatedContent(
        modifier = modifier.clipToBounds(),
        transitionSpec = {
            val slide = direction
            if (slide != null && targetState == backPage) {
                val spec = tween<IntOffset>(260, easing = LinearEasing)
                slideIntoContainer(slide, spec) togetherWith slideOutOfContainer(slide, spec)
            } else {
                transitionSpec()
            }
        },
        content = content,
    )
}
