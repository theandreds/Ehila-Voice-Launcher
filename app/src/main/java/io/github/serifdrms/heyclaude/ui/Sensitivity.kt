package io.github.serifdrms.heyclaude.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Distance between two levels on the ruler. */
private val LEVEL = 64.dp
private const val TICKS = 8

/** Width of the row of dots below the ruler. */
private val DOTS = 96.dp

/** How far down the middle of the ruler is, and the dot that marks the recommended level. */
private val MIDDLE = 28.dp
private val MARK = 61.dp

/** The ruler with its mark, which stays clear of the needle above, also when it grows, and of the dots below. */
private val RULER = 68.dp

/** The square of the microphone is empty at the bottom; the ruler moves up into it, close to the light. */
private val CLOSER = 28.dp

/** How far a flick carries on, in seconds at the speed of the finger. */
private const val CARRY = 0.16f

/**
 * How easily the app reacts to the phrase, the reverse of the threshold: further right is more
 * easily. A ruler that slides under a fixed needle, holding a little at each level. A dot
 * marks the [recommended] level. Car mode always
 * listens at the last one, so as long as it is on the ruler rests there and can't be moved; the
 * user's own level comes back afterwards.
 */
@Composable
internal fun Sensitivity(
    threshold: Float,
    stops: List<Float>,
    recommended: Float,
    carMode: Boolean,
    reach: Reach,
    modifier: Modifier = Modifier,
    onChange: (Float) -> Unit,
) {
    val ink = MaterialTheme.colorScheme.onBackground
    val (start, end) = lineAccent()
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val level = with(LocalDensity.current) { LEVEL.toPx() }
    val last = stops.lastIndex
    val advised = stops.indices.minBy { abs(stops[it] - recommended) }
    val change by rememberUpdatedState(onChange)

    val target = if (carMode) last else stops.indices.minBy { abs(stops[it] - threshold) }
    var aim by remember { mutableIntStateOf(target) }
    var step by remember { mutableIntStateOf(target) }
    var shown by remember { mutableFloatStateOf(target.toFloat().also { reach.share = it / last }) }
    var raw by remember { mutableFloatStateOf(0f) }
    var held by remember { mutableStateOf(false) }
    val moving = remember { arrayOfNulls<Job>(1) }
    val shake = remember { Animatable(0f) }
    val grip = animateFloatAsState(if (held) 1f else 0f, tween(180), label = "grip")
    val strength = animateFloatAsState(if (carMode) 0.5f else 1f, tween(260), label = "sensitivity")

    fun show(value: Float, felt: Boolean) {
        shown = value
        reach.share = (value / last).coerceIn(0f, 1f)
        val next = value.roundToInt().coerceIn(0, last)
        if (next == step) return
        step = next
        if (!felt) return
        haptics.performHapticFeedback(
            if (next == 0 || next == last) HapticFeedbackType.GestureThresholdActivate else HapticFeedbackType.SegmentTick,
        )
        scope.launch {
            reach.pulse.snapTo(0f)
            reach.pulse.animateTo(1f, tween(520))
        }
    }

    fun settle(to: Int, speed: Float, felt: Boolean) {
        aim = to
        moving[0]?.cancel()
        moving[0] = scope.launch {
            animate(
                shown, to.toFloat(), speed, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
            ) { value, _ -> show(value, felt) }
        }
    }

    fun choose(to: Int, speed: Float = 0f) {
        settle(to, speed, felt = true)
        change(stops[to])
    }

    fun refuse() {
        haptics.performHapticFeedback(HapticFeedbackType.Reject)
        scope.launch { shake.animateTo(0f, spring(dampingRatio = 0.25f, stiffness = Spring.StiffnessMedium), 900f) }
    }

    // Google Maps can switch car mode on while the finger is on the ruler.
    LaunchedEffect(carMode) { held = false }

    // Car mode went on or off, or a backup brought another level.
    LaunchedEffect(target) { if (target != aim) settle(target, 0f, felt = false) }

    val title = stringResource(R.string.sensitivity_title)
    val state = when {
        carMode -> stringResource(R.string.sensitivity_car)
        step == 0 -> stringResource(R.string.sensitivity_low)
        step == last -> stringResource(R.string.sensitivity_high)
        step == advised -> stringResource(R.string.sensitivity_recommended)
        else -> "${step + 1}/${last + 1}"
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .outset(top = CLOSER)
            .fillMaxWidth()
            .clearAndSetSemantics {
                contentDescription = title
                stateDescription = state
                progressBarRangeInfo = ProgressBarRangeInfo(step.toFloat(), 0f..last.toFloat(), last - 1)
                if (carMode) {
                    disabled()
                } else {
                    setProgress {
                        choose(it.roundToInt().coerceIn(0, last))
                        true
                    }
                }
            },
    ) {
        Canvas(
            Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .height(RULER)
                .graphicsLayer {
                    alpha = strength.value
                    translationX = shake.value
                }
                .pointerInput(carMode, stops) {
                    detectTapGestures {
                        val side = it.x - size.width / 2
                        val next = (aim + sign(side).toInt()).coerceIn(0, last)
                        when {
                            abs(side) < level / 3 -> Unit
                            carMode -> refuse()
                            next != aim -> choose(next)
                        }
                    }
                }
                .draggable(
                    rememberDraggableState {
                        if (held) {
                            raw = (raw - it / level).coerceIn(-1.5f, last + 1.5f)
                            show(give(raw, last), felt = true)
                        }
                    },
                    Orientation.Horizontal,
                    onDragStarted = {
                        if (carMode) {
                            refuse()
                        } else {
                            moving[0]?.cancel()
                            raw = shown
                            held = true
                        }
                    },
                    onDragStopped = { velocity ->
                        if (held) {
                            held = false
                            val speed = -velocity / level
                            val to = (raw + speed * CARRY).roundToInt().coerceIn(0, last)
                            choose(to, speed.coerceIn(-20f, 20f))
                        }
                    },
                ),
        ) {
            ruler(shown, last, advised, level, grip.value, start, end, ink)
        }
        Canvas(Modifier.size(DOTS, 6.dp).graphicsLayer { alpha = strength.value }) {
            levels(shown.coerceIn(0f, last.toFloat()), last, start, end, ink)
        }
        // Empty at rest. While the finger is on the ruler it says what the two directions mean, and in
        // car mode why the ruler stays where it is.
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(top = Space.small).widthIn(max = 300.dp).fillMaxWidth()) {
            val style = MaterialTheme.typography.labelMedium
            Text(
                if (carMode) state else "",
                style = style,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { alpha = 1f - grip.value },
            )
            Row(Modifier.graphicsLayer { alpha = grip.value }) {
                Text(stringResource(R.string.sensitivity_low), style = style, modifier = Modifier.weight(1f))
                Text(
                    stringResource(R.string.sensitivity_high),
                    style = style,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** All levels at a glance, since the ruler only shows those near the needle: a dot each, the current one long. */
private fun DrawScope.levels(shown: Float, last: Int, start: Color, end: Color, ink: Color) {
    val dot = size.height
    val long = dot * 3
    val gap = (size.width - dot * last - long) / last
    var x = 0f
    for (i in 0..last) {
        val near = (1f - abs(i - shown)).coerceIn(0f, 1f)
        val width = dot + (long - dot) * near
        val lit = (shown - i + 1f).coerceIn(0f, 1f)
        drawRoundRect(
            lerp(ink.copy(alpha = 0.3f), lerp(start, end, i / last.toFloat()), lit),
            Offset(x, 0f),
            Size(width, dot),
            CornerRadius(dot / 2),
        )
        x += width + gap
    }
}

/** Where the ruler stands for a finger at [raw]: it clings to each level, and gives only a little past the ends. */
internal fun give(raw: Float, last: Int): Float = when {
    raw < 0f -> -0.35f * (1f - exp(raw))
    raw > last -> last + 0.35f * (1f - exp(last - raw))
    else -> {
        val near = raw.roundToInt()
        val off = raw - near
        near + sign(off) * (abs(off) * 2f).pow(2.1f) / 2f
    }
}

/** Marks that rise towards the needle in the middle and fade out at the sides; those already passed are lit. */
private fun DrawScope.ruler(shown: Float, last: Int, advised: Int, level: Float, grip: Float, start: Color, end: Color, ink: Color) {
    val middle = Offset(center.x, MIDDLE.toPx())
    for (i in 0..last * TICKS) {
        val at = i / TICKS.toFloat()
        val x = (at - shown) * level
        val away = abs(x) / (size.width / 2)
        if (away >= 1f) continue
        val main = i % TICKS == 0
        val near = exp(-(x / 26.dp.toPx()).pow(2))
        val fade = (1f - away * away).pow(1.2f)
        val half = ((if (main) 12f else 6f) + near * (5f + 5f * grip)).dp.toPx()
        drawLine(
            if (at <= shown + 0.02f) lerp(start, end, at / last).copy(alpha = fade) else ink.copy(alpha = fade * if (main) 0.6f else 0.34f),
            middle + Offset(x, -half),
            middle + Offset(x, half),
            strokeWidth = ((if (main) 2.6f else 1.6f) + near * 0.5f).dp.toPx(),
            cap = StrokeCap.Round,
        )
        if (i == advised * TICKS) drawCircle(ink.copy(alpha = fade), 2.dp.toPx(), Offset(middle.x + x, MARK.toPx()))
    }
    val needle = Offset(0f, (20f + 5f * grip).dp.toPx())
    softLight(end, 0.45f + 0.3f * grip, middle, needle.y * 1.3f)
    drawLine(ink, middle - needle, middle + needle, strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
}
