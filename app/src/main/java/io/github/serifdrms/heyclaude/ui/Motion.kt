package io.github.serifdrms.heyclaude.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

// Animated values are read while drawing, not while composing, so frames stay cheap and smooth.

/** Fades and lifts an element in; a higher [order] starts a little later. */
@Composable
internal fun Modifier.appear(order: Int): Modifier {
    val shown = remember { Animatable(0f) }
    val revealed = LocalRevealed.current
    LaunchedEffect(revealed) {
        if (!revealed) return@LaunchedEffect
        delay(60L * order)
        shown.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow))
    }
    return graphicsLayer {
        // The default would cut off the shadow around the element while it fades in.
        compositingStrategy = CompositingStrategy.ModulateAlpha
        alpha = shown.value.coerceIn(0f, 1f)
        translationY = (1f - shown.value) * 28.dp.toPx()
    }
}

/** Shrinks slightly while pressed and springs back. */
@Composable
internal fun Modifier.pressable(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        if (pressed) 0.95f else 1f,
        spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "press",
    )
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/** One screen or step gives way to the next, which comes in from the right when going [forward]. */
internal fun slide(forward: Boolean): ContentTransform {
    val direction = if (forward) 1 else -1
    return (fadeIn(tween(360)) + slideInHorizontally(tween(420, easing = FastOutSlowInEasing)) { direction * it / 5 }) togetherWith
        (fadeOut(tween(200)) + slideOutHorizontally(tween(420, easing = FastOutSlowInEasing)) { -direction * it / 5 })
}
