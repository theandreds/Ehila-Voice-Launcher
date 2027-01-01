package io.github.serifdrms.heyclaude.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.ui.theme.LocalLook

/**
 * The one switch on the home page: a pill like the one of the navigation, filled with the accent
 * while car mode is on. What it does stands below it. All of it reacts to a tap, because it is used
 * in the car.
 */
@Composable
internal fun CarButton(on: Boolean, description: String, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    val look = LocalLook.current
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val fill = animateFloatAsState(if (on) 1f else 0f, tween(Pace.CHANGE), label = "car fill")
    val ink by animateColorAsState(if (on) look.onAccent else scheme.onBackground, tween(Pace.CHANGE), label = "car ink")
    val accent = accentBrush()
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.medium),
        modifier = modifier
            .enter(Entrance.RISE, 3)
            .fillMaxWidth()
            .toggleable(on, source, indication = null, role = Role.Switch) {
                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                onChange(it)
            },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.medium),
            modifier = Modifier
                .pressable(source)
                .drawBehind {
                    softLight(look.accentStart, 0.55f * fill.value, center, size.width * 0.62f)
                }
                .clip(CircleShape)
                .background(scheme.onBackground.copy(alpha = 0.08f))
                .drawBehind {
                    drawRect(accent, alpha = fill.value)
                    drawRect(glossBrush(0f, size.height), alpha = fill.value)
                }
                .border(1.dp, scheme.onBackground.copy(alpha = 0.22f), CircleShape)
                .heightIn(min = 64.dp)
                .padding(start = 24.dp, end = 28.dp),
        ) {
            Icon(painterResource(R.drawable.ic_car), contentDescription = null, tint = ink, modifier = Modifier.size(26.dp))
            Text(stringResource(R.string.car_title), style = MaterialTheme.typography.titleLarge, color = ink)
        }
        Swap(description, alignment = Alignment.TopCenter) {
            Text(
                it,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 320.dp),
            )
        }
    }
}
