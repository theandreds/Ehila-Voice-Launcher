package io.github.serifdrms.heyclaude.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.ui.theme.LocalLook
import kotlin.math.roundToInt

/** The accent as a diagonal gradient, for anything that is filled. */
@Composable
internal fun accentBrush(): Brush {
    val look = LocalLook.current
    return remember(look) { Brush.linearGradient(listOf(look.accentStart, look.accentEnd)) }
}

/** The two ends of the accent for thin lines. On a light page the accent alone is too pale for them. */
@Composable
internal fun lineAccent(): Pair<Color, Color> {
    val look = LocalLook.current
    val ink = MaterialTheme.colorScheme.onBackground
    if (look.background.luminance() < 0.5f) return look.accentStart to look.accentEnd
    return lerp(look.accentStart, ink, 0.3f) to lerp(look.accentStart, ink, 0.1f)
}

/** Slider whose filled part is a gradient, with a white knob that grows while held. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GradientSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    /** Paints the whole bar with these colours instead, as for choosing a hue. */
    spectrum: List<Color>? = null,
    knobColor: Color? = null,
) {
    val look = LocalLook.current
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val dragged by source.collectIsDraggedAsState()
    val grow = animateFloatAsState(
        if (pressed || dragged) 1.18f else 1f,
        spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "knob",
    )
    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        steps = steps,
        interactionSource = source,
        // Taller than the knob, so that it is easy to grab. That isn't a distance to the neighbours.
        modifier = Modifier.outset(top = TouchReach, bottom = TouchReach).then(modifier),
        thumb = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(26.dp)
                    .graphicsLayer {
                        scaleX = grow.value
                        scaleY = grow.value
                    }
                    .shadow(4.dp, CircleShape)
                    .background(Color.White, CircleShape),
            ) {
                Box(
                    Modifier
                        .size(if (knobColor != null) 18.dp else 10.dp)
                        .then(
                            if (knobColor != null) {
                                Modifier.background(knobColor, CircleShape)
                            } else {
                                Modifier.background(accentBrush(), CircleShape)
                            },
                        ),
                )
            }
        },
        track = { state ->
            val range = state.valueRange
            val fraction = (state.value - range.start) / (range.endInclusive - range.start)
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(12.dp),
            ) {
                val radius = CornerRadius(size.height / 2)
                // The knob's centre reaches both ends of this area, so let the bar round off beyond it.
                val over = size.height / 2
                val full = size.width + over * 2
                if (spectrum != null) {
                    drawRoundRect(
                        Brush.horizontalGradient(spectrum, 0f, size.width),
                        Offset(-over, 0f), Size(full, size.height), radius,
                    )
                    return@Canvas
                }
                drawRoundRect(
                    scheme.surfaceContainerHighest, Offset(-over, 0f), Size(full, size.height), radius,
                )
                drawRoundRect(
                    Brush.horizontalGradient(listOf(look.accentStart, look.accentEnd), -over, size.width + over),
                    Offset(-over, 0f),
                    Size(over * 2 + size.width * fraction, size.height),
                    radius,
                )
                if (steps > 0) {
                    for (i in 0..steps + 1) {
                        val at = i / (steps + 1f)
                        drawCircle(
                            if (at <= fraction) look.onAccent.copy(alpha = 0.45f) else scheme.onSurfaceVariant.copy(alpha = 0.6f),
                            radius = 2.dp.toPx(),
                            center = Offset(size.width * at, size.height / 2),
                        )
                    }
                }
            }
        },
    )
}

/** A slider that snaps to [count] evenly spaced stops, with a tick at each. */
@Composable
internal fun StopSlider(
    count: Int,
    index: Int,
    onChange: (Int) -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    GradientSlider(
        value = index.toFloat(),
        onValueChange = {
            val next = it.roundToInt().coerceIn(0, count - 1)
            if (next != index) {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onChange(next)
            }
        },
        onValueChangeFinished = onFinished,
        valueRange = 0f..(count - 1).toFloat(),
        steps = count - 2,
        modifier = modifier,
    )
}

/** Looks only; the row around it handles taps and accessibility. */
@Composable
internal fun GradientSwitch(checked: Boolean) {
    val look = LocalLook.current
    val scheme = MaterialTheme.colorScheme
    val slide = animateFloatAsState(
        if (checked) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow), label = "switch",
    )
    val fill = animateFloatAsState(if (checked) 1f else 0f, tween(260), label = "fill")
    val brush = accentBrush()
    Canvas(Modifier.size(54.dp, 32.dp)) {
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(scheme.surfaceContainerHighest, cornerRadius = radius)
        drawRoundRect(brush, cornerRadius = radius, alpha = fill.value)
        val knob = size.height * (0.3f + 0.08f * slide.value)
        val inset = size.height / 2
        val center = Offset(inset + (size.width - inset * 2) * slide.value, inset)
        drawRoundRect(glossBrush(size.height, 0f), cornerRadius = radius, alpha = 0.7f)
        drawCircle(look.accentStart.copy(alpha = 0.35f * fill.value), knob + 1.5.dp.toPx(), center + Offset(0f, 1.dp.toPx()))
        softLight(Color.Black, 0.5f, center + Offset(0f, 1.5.dp.toPx()), knob * 1.45f)
        drawCircle(scheme.onSurfaceVariant, knob, center, alpha = 1f - fill.value)
        drawCircle(Color.White, knob, center, alpha = fill.value)
    }
}

/** Looks only; the row around it handles taps and accessibility. */
@Composable
internal fun GradientRadio(selected: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val fill = animateFloatAsState(
        if (selected) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow), label = "radio",
    )
    val brush = accentBrush()
    Canvas(Modifier.size(24.dp)) {
        val shown = fill.value.coerceIn(0f, 1f)
        val stroke = 2.dp.toPx()
        drawCircle(scheme.outline, size.minDimension / 2 - stroke / 2, style = Stroke(stroke), alpha = 1f - shown)
        if (fill.value > 0.01f) {
            drawCircle(brush, size.minDimension / 2 * fill.value.coerceAtMost(1.08f), alpha = shown)
            drawCircle(Color.White, size.minDimension * 0.19f * fill.value)
        }
    }
}

/** A pill with a few choices; the highlight slides to the chosen one. */
@Composable
internal fun Segmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    icons: List<Int>? = null,
) {
    val look = LocalLook.current
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val position = animateFloatAsState(
        selected.toFloat(), spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow), label = "segment",
    )
    Row(
        modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(scheme.surfaceContainerHighest)
            .inset(CircleShape)
            .padding(4.dp)
            .drawBehind {
                val cell = size.width / options.size
                val x = cell * position.value
                drawRoundRect(
                    Brush.linearGradient(
                        listOf(look.accentStart, look.accentEnd), Offset(x, 0f), Offset(x + cell, size.height),
                    ),
                    Offset(x, 0f), Size(cell, size.height), CornerRadius(size.height / 2),
                )
                drawRoundRect(
                    glossBrush(0f, size.height), Offset(x, 0f), Size(cell, size.height), CornerRadius(size.height / 2),
                )
            },
    ) {
        options.forEachIndexed { index, text ->
            val color by animateColorAsState(
                if (index == selected) look.onAccent else scheme.onSurfaceVariant, tween(220), label = "segment text",
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .selectable(selected = index == selected, role = Role.RadioButton) {
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onSelect(index)
                    }
                    .padding(vertical = 10.dp),
            ) {
                if (icons != null) {
                    Icon(painterResource(icons[index]), contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.height(Space.tiny))
                }
                Text(text, color = color, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}
