package io.github.serifdrms.heyclaude.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.ui.theme.Accent
import io.github.serifdrms.heyclaude.ui.theme.Hsl
import io.github.serifdrms.heyclaude.ui.theme.LookChoice
import io.github.serifdrms.heyclaude.ui.theme.ThemeMode
import io.github.serifdrms.heyclaude.ui.theme.ThemePreset

private const val PER_ROW = 4

/** Light or dark, ready-made themes, and two colours to mix freely. */
@Composable
internal fun LookPanel() {
    val context = LocalContext.current
    val preset = LookChoice.preset(context)
    val custom = LookChoice.custom(context)
    val presets = ThemePreset.entries.filter { it != ThemePreset.PHONE || LookChoice.phoneAvailable }

    Panel {
        Entry(tall = true) {
            Box(Modifier.findable(Option.MODE)) {
                Segmented(
                    options = listOf(
                        stringResource(R.string.mode_system),
                        stringResource(R.string.mode_light),
                        stringResource(R.string.mode_dark),
                    ),
                    selected = LookChoice.mode(context).ordinal,
                    onSelect = { LookChoice.setMode(context, ThemeMode.entries[it]) },
                    icons = listOf(R.drawable.ic_contrast, R.drawable.ic_sun, R.drawable.ic_moon),
                )
            }
        }
        Entry(tall = true) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.findable(Option.THEME)) {
                presets.chunked(PER_ROW).forEach { row ->
                    Row {
                        row.forEachIndexed { index, item ->
                            Swatch(
                                name = stringResource(item.label()),
                                colors = remember(item, custom, context) { LookChoice.accentColors(context, item).toList() },
                                selected = item == preset,
                                modifier = Modifier
                                    .weight(1f)
                                    .enter(Entrance.POP, index),
                            ) { LookChoice.setPreset(context, item) }
                        }
                        repeat(PER_ROW - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            AnimatedVisibility(preset == ThemePreset.CUSTOM) { CustomColors(custom) { LookChoice.setCustom(context, it) } }
        }
    }
}

private fun ThemePreset.label(): Int = when (this) {
    ThemePreset.AMBER -> R.string.theme_amber
    ThemePreset.GREEN -> R.string.theme_green
    ThemePreset.BLUE -> R.string.theme_blue
    ThemePreset.VIOLET -> R.string.theme_violet
    ThemePreset.ROSE -> R.string.theme_rose
    ThemePreset.PHONE -> R.string.theme_phone
    ThemePreset.CUSTOM -> R.string.theme_custom
}

@Composable
private fun Swatch(name: String, colors: List<Color>, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val ring = animateFloatAsState(
        if (selected) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow), label = "swatch",
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .pressable(source)
            .selectable(
                selected = selected, interactionSource = source, indication = null, role = Role.RadioButton,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                onClick()
            }
            .padding(vertical = 4.dp),
    ) {
        Canvas(Modifier.size(52.dp)) {
            val outer = size.minDimension / 2
            val stroke = 2.5.dp.toPx()
            drawCircle(Brush.linearGradient(colors), outer * (0.92f - 0.2f * ring.value))
            drawCircle(
                scheme.onSurface, outer - stroke / 2, style = Stroke(stroke), alpha = ring.value.coerceIn(0f, 1f),
            )
        }
        Text(
            name,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/** Two colours, three sliders each. The app takes them over when a slider is let go. */
@Composable
private fun CustomColors(saved: Accent, onChange: (Accent) -> Unit) {
    var draft by remember(saved) { mutableStateOf(saved) }
    var side by remember { mutableIntStateOf(0) }
    val current = if (side == 0) draft.start else draft.end

    fun change(value: Hsl) {
        draft = if (side == 0) draft.copy(start = value) else draft.copy(end = value)
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Brush.horizontalGradient(listOf(draft.start.color, draft.end.color))),
        )
        Segmented(
            options = listOf(stringResource(R.string.color_first), stringResource(R.string.color_second)),
            selected = side,
            onSelect = { side = it },
        )
        ColorSlider(
            R.string.color_hue, current.hue, 0f..360f, current.color,
            (0..12).map { Color.hsl(it * 30f, current.saturation.coerceAtLeast(0.35f), current.lightness.coerceIn(0.35f, 0.7f)) },
            { change(current.copy(hue = it)) },
        ) { onChange(draft) }
        ColorSlider(
            R.string.color_saturation, current.saturation, 0f..1f, current.color,
            listOf(current.copy(saturation = 0f).color, current.copy(saturation = 1f).color),
            { change(current.copy(saturation = it)) },
        ) { onChange(draft) }
        ColorSlider(
            R.string.color_lightness, current.lightness, 0.15f..0.9f, current.color,
            listOf(0.15f, 0.35f, 0.55f, 0.75f, 0.9f).map { current.copy(lightness = it).color },
            { change(current.copy(lightness = it)) },
        ) { onChange(draft) }
    }
}

@Composable
private fun ColorSlider(
    title: Int,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    color: Color,
    spectrum: List<Color>,
    onValue: (Float) -> Unit,
    onFinished: () -> Unit,
) {
    Column {
        Text(stringResource(title), style = MaterialTheme.typography.labelLarge)
        GradientSlider(
            value = value.coerceIn(range),
            onValueChange = onValue,
            onValueChangeFinished = onFinished,
            valueRange = range,
            spectrum = spectrum,
            knobColor = color,
        )
    }
}
