package io.github.serifdrms.heyclaude.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.launch.VoiceCommand
import io.github.serifdrms.heyclaude.ui.theme.LocalLook

/** The commands at a glance: a tap switches one, the corner button leads to their settings. */
@Composable
internal fun CommandCard(states: CommandStates, modifier: Modifier, onSettings: (VoiceCommand) -> Unit) {
    Panel(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(stringResource(R.string.group_commands), stringResource(R.string.commands_hint), Modifier.weight(1f))
            IconButton(onClick = { onSettings(VoiceCommand.entries.first()) }) {
                Icon(
                    painterResource(R.drawable.ic_tune),
                    contentDescription = stringResource(R.string.commands_settings),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VoiceCommand.entries.forEachIndexed { index, command ->
                CommandButton(
                    states, command,
                    Modifier
                        .weight(1f)
                        .enter(Entrance.POP, index),
                ) { onSettings(command) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CommandButton(states: CommandStates, command: VoiceCommand, modifier: Modifier, onSettings: () -> Unit) {
    val look = LocalLook.current
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val ready = states.isReady(command)
    val lit = ready && states.isOn(command)
    val tint by animateColorAsState(if (lit) look.onAccent else scheme.onSurfaceVariant, tween(260), label = "command")
    val glow = animateFloatAsState(if (lit) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 300f), label = "command light")
    val state = stringResource(
        when {
            !ready -> R.string.command_prepare
            lit -> R.string.command_on
            else -> R.string.tile_off
        },
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(
                role = if (ready) Role.Switch else Role.Button,
                onLongClickLabel = stringResource(R.string.commands_settings),
                onLongClick = onSettings,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                // Nothing to switch yet: lead to what is missing.
                if (ready) states.switch(command, !lit) else onSettings()
            }
            .semantics { stateDescription = state }
            .padding(vertical = 8.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(56.dp)) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(scheme.surfaceContainerHighest, CircleShape),
            )
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        alpha = glow.value.coerceIn(0f, 1f)
                        scaleX = 0.7f + 0.3f * glow.value
                        scaleY = scaleX
                    }
                    .background(accentBrush(), CircleShape),
            )
            Icon(
                painterResource(command.texts.icon),
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .size(26.dp)
                    .graphicsLayer { alpha = if (ready) 1f else 0.6f },
            )
        }
        Text(stringResource(command.texts.short), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        Text(
            state,
            style = MaterialTheme.typography.labelMedium,
            color = if (lit || !ready) scheme.primary else scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
