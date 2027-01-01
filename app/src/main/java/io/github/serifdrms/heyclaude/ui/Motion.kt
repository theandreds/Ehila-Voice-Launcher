package io.github.serifdrms.heyclaude.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay

// Animated values are read while drawing, not while composing, so frames stay cheap and smooth.

/** The timings all screens share, in milliseconds. What moves or grows uses [settle] instead. */
internal object Pace {
    /** What goes, out of the way of what comes. */
    const val LEAVE = 120

    /** A colour, a text or a symbol that turns into another. */
    const val CHANGE = 260

    /** A whole screen, or all its colours. */
    const val SCREEN = 420
}

/** Glides into place without bouncing visibly. */
internal fun <T> settle(): SpringSpec<T> = spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)

/** Whether the phone's animations are turned off. Waiting for one's turn makes no sense then. */
internal suspend fun withoutMotion(): Boolean = currentCoroutineContext()[MotionDurationScale]?.scaleFactor == 0f

/** One text gives way to the next. */
internal fun fade() = ContentTransform(
    targetContentEnter = fadeIn(tween(Pace.CHANGE, 60)),
    initialContentExit = fadeOut(tween(Pace.LEAVE)),
    sizeTransform = sizeChange(),
)

/** Something done takes the place of what there was to do, with a small bounce. */
internal fun pop() = ContentTransform(
    targetContentEnter = fadeIn(tween(Pace.CHANGE)) +
        scaleIn(spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow), 0.5f),
    initialContentExit = fadeOut(tween(Pace.LEAVE)),
    sizeTransform = sizeChange(),
)

// Without clipping, which would cut off shadows.
private fun sizeChange() = SizeTransform(clip = false) { _, _ -> settle() }

/** Shows [content] for [value] and, when the value changes, lets one turn into the other. */
@Composable
internal fun <T> Swap(
    value: T,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.TopStart,
    change: () -> ContentTransform = ::fade,
    content: @Composable (T) -> Unit,
) {
    AnimatedContent(value, modifier, { change() }, alignment, label = "swap") { content(it) }
}

/** What came of something, below the button that started it. Null until there is something to say. */
@Composable
internal fun Outcome(text: String?, modifier: Modifier = Modifier) {
    // Keeps its text while folding away.
    var last by remember { mutableStateOf("") }
    if (text != null) last = text
    AnimatedVisibility(text != null, enter = unfold, exit = fold) {
        Swap(last, modifier) {
            Text(it, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

/** Fades and lifts an element in; a higher [order] starts a little later. */
@Composable
internal fun Modifier.appear(order: Int): Modifier {
    val shown = remember { Animatable(0f) }
    val revealed = LocalRevealed.current
    LaunchedEffect(revealed) {
        if (!revealed) return@LaunchedEffect
        if (!withoutMotion()) delay(60L * order)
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
    return ContentTransform(
        targetContentEnter = fadeIn(tween(Pace.SCREEN)) +
            slideInHorizontally(tween(Pace.SCREEN, easing = FastOutSlowInEasing)) { direction * it / 5 },
        initialContentExit = fadeOut(tween(200)) +
            slideOutHorizontally(tween(Pace.SCREEN, easing = FastOutSlowInEasing)) { -direction * it / 5 },
        sizeTransform = sizeChange(),
    )
}
