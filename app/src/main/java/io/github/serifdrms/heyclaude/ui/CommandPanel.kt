package io.github.serifdrms.heyclaude.ui

import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.launch.LaunchResult
import io.github.serifdrms.heyclaude.launch.VoiceCommand
import io.github.serifdrms.heyclaude.launch.VoiceCommands
import io.github.serifdrms.heyclaude.mayRecord
import io.github.serifdrms.heyclaude.open
import io.github.serifdrms.heyclaude.openStore
import io.github.serifdrms.heyclaude.ui.theme.LocalLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One permission for all commands, normally given during setup. Shown only while it is missing. */
@Composable
internal fun CommandPermission() {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(VoiceCommands.mayOpenFromBackground(context)) }
    LifecycleResumeEffect(Unit) {
        allowed = VoiceCommands.mayOpenFromBackground(context)
        onPauseOrDispose { }
    }
    if (allowed) return
    Panel {
        SetupRow(
            R.drawable.ic_layers, R.string.setup_overlay, stringResource(R.string.command_overlay_desc),
            done = false, action = R.string.open_settings,
        ) { context.open(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${context.packageName}") }
    }
}

/** Where the line runs that the commands hang on, the middle of their icons. */
internal val BranchX = Space.large + SettingIconSize / 2

@Composable
internal fun branchColor(): Color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.35f)

/**
 * One command on the line that comes from the phrase: what to say, and a switch. A tap beside the
 * switch opens everything the command needs.
 */
@Composable
internal fun CommandBranch(states: CommandStates, command: VoiceCommand, last: Boolean, onTrain: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val texts = command.texts
    val phrase = states.phrase(command)
    val on = states.isOn(command)
    var installed by remember { mutableStateOf(VoiceCommands.isAppInstalled(context, command)) }
    var result by remember { mutableStateOf<LaunchResult?>(null) }
    val ready = states.isReady(command) && installed
    // Opens by itself when it is switched on while something is missing, or when it was searched for.
    var details by rememberSaveable { mutableStateOf(false) }
    val sought = LocalOptionFinder.current.highlighted == texts.option
    LaunchedEffect(sought) { if (sought) details = true }
    val missing = listOfNotNull(
        R.string.missing_address.takeIf { command == VoiceCommand.HOME && states.address.isBlank() },
        R.string.missing_voice.takeIf { phrase == null },
    )
    LifecycleResumeEffect(Unit) {
        installed = VoiceCommands.isAppInstalled(context, command)
        onPauseOrDispose { }
    }

    val title = stringResource(texts.title)
    val line = branchColor()
    val haptics = LocalHapticFeedback.current
    Column(
        Modifier
            .centredOnOpening(command.takeIf { details })
            .fillMaxWidth()
            .drawBehind {
                // Behind the icon and, open, behind the card on its way to the next command.
                val x = BranchX.toPx()
                val end = if (last) (RowHeight / 2).toPx() else size.height
                drawLine(line, Offset(x, 0f), Offset(x, end), 1.dp.toPx())
            },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = RowHeight)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .clickable(
                        onClickLabel = stringResource(if (details) R.string.command_less else R.string.command_customise),
                        role = Role.Button,
                    ) {
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        details = !details
                    }
                    .padding(start = Space.large, end = Space.small, top = TouchReach, bottom = TouchReach),
            ) {
                CommandIcon(texts.icon, on)
                Spacer(Modifier.width(Space.medium))
                Column(Modifier.weight(1f)) {
                    Text("“${phrase ?: stringResource(texts.phrase)}”", style = MaterialTheme.typography.titleSmall)
                    Text(
                        when {
                            missing.isNotEmpty() ->
                                stringResource(R.string.command_missing, missing.map { stringResource(it) }.joinToString(", "))
                            !installed -> stringResource(R.string.command_no_app)
                            else -> stringResource(texts.brief)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (on && !ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                    )
                }
                Chevron(details)
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(CircleShape)
                    .toggleable(value = on, role = Role.Switch) {
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        states.switch(command, it)
                        if (it && !ready) details = true
                    }
                    .semantics { contentDescription = title }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = Space.small),
            ) { GradientSwitch(on) }
        }
        AnimatedVisibility(details, enter = unfold, exit = fold) {
            Box(Modifier.padding(bottom = Space.small)) {
                Panel {
                    Text(
                        stringResource(texts.description, phrase ?: stringResource(texts.phrase)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (command == VoiceCommand.HOME) {
                        HomeAddress(states.address) {
                            states.moveHome(it)
                            result = null
                        }
                    }
                    Segmented(
                        options = texts.modes.map { (_, name) -> stringResource(name) },
                        selected = states.mode(command),
                        onSelect = { states.choose(command, it) },
                        icons = texts.modes.map { (icon, _) -> icon },
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Label(
                            phrase ?: stringResource(R.string.command_voice),
                            stringResource(if (phrase != null) R.string.phrase_personal_desc else R.string.command_voice_desc),
                            Modifier.weight(1f),
                            R.drawable.ic_mic,
                        )
                        Spacer(Modifier.width(Space.medium))
                        PillButton(
                            stringResource(if (phrase != null) R.string.command_redo else R.string.train_record),
                            onTrain,
                            enabled = context.mayRecord,
                        )
                    }
                    if (!installed) {
                        SetupRow(texts.icon, texts.app, stringResource(R.string.command_no_app), false, R.string.open_store) {
                            command.app?.let(context::openStore)
                        }
                    } else if (command != VoiceCommand.HOME || states.address.isNotBlank()) {
                        PillButton(
                            stringResource(R.string.launch_test_now),
                            {
                                scope.launch {
                                    result = withContext(Dispatchers.IO) {
                                        VoiceCommands.launch(context.applicationContext, command, visible = true)
                                    }
                                }
                            },
                            Modifier.fillMaxWidth(),
                        )
                    }
                    result?.let {
                        Text(
                            resultText(it, command),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

/** Lit while the command is on. */
@Composable
private fun CommandIcon(@DrawableRes icon: Int, on: Boolean) {
    val look = LocalLook.current
    val scheme = MaterialTheme.colorScheme
    val fill = animateFloatAsState(if (on) 1f else 0f, tween(260), label = "command")
    val ink by animateColorAsState(if (on) look.onAccent else scheme.onSurface, tween(260), label = "command ink")
    val accent = accentBrush()
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(SettingIconSize)
            .clip(CircleShape)
            .background(scheme.surfaceContainerHigh)
            .drawBehind {
                drawRect(accent, alpha = fill.value)
                drawRect(glossBrush(0f, size.height), alpha = fill.value)
            }
            .border(1.dp, scheme.onBackground.copy(alpha = 0.25f), CircleShape),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
    }
}

private val RowHeight = 56.dp
