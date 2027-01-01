package io.github.serifdrms.heyclaude.ui

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.launch.LaunchResult
import io.github.serifdrms.heyclaude.launch.VoiceCommand
import io.github.serifdrms.heyclaude.launch.VoiceCommands
import io.github.serifdrms.heyclaude.mayRecord
import io.github.serifdrms.heyclaude.open
import io.github.serifdrms.heyclaude.openStore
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

/** Where the text of a row with an icon begins. */
private val BesideIcon = SettingIconSize + Space.medium

/** One command: a switch, and below it everything the command needs. */
@Composable
internal fun CommandPanel(states: CommandStates, command: VoiceCommand, onTrain: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val texts = command.texts
    val phrase = states.phrase(command)
    val on = states.isOn(command)
    var installed by remember { mutableStateOf(VoiceCommands.isAppInstalled(context, command)) }
    var result by remember { mutableStateOf<LaunchResult?>(null) }
    val ready = states.isReady(command) && installed
    // Begins open if something is missing or was asked for. After that it is up to the user.
    var details by rememberSaveable { mutableStateOf(on && !ready) }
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

    Panel(Modifier.centredOnOpening(command.takeIf { details })) {
        ToggleRow(
            stringResource(texts.title), stringResource(texts.description, phrase ?: stringResource(texts.phrase)),
            on, texts.icon,
        ) {
            states.switch(command, it)
            if (it && !ready) details = true
        }
        if (on && missing.isNotEmpty()) {
            Text(
                stringResource(R.string.command_missing, missing.map { stringResource(it) }.joinToString(", ")),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = BesideIcon),
            )
        }
        AnimatedVisibility(on || details, Modifier.outset(top = TouchReach, bottom = TouchReach)) {
            // Without an icon and lined up with the text above: it belongs to the command, it isn't one.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(start = BesideIcon - Space.medium)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { details = !details }
                    .padding(start = Space.medium, end = Space.small, top = TouchReach, bottom = TouchReach),
            ) {
                Text(
                    stringResource(if (details) R.string.command_less else R.string.command_customise),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(Space.tiny))
                Chevron(details)
            }
        }
        // As far from the edges of the card as the open part of a settings section.
        AnimatedVisibility(details, Modifier.outset(horizontal = Space.medium, bottom = Space.medium)) {
            // Set into the card, so it is clear which command these belong to.
            Column(
                verticalArrangement = Arrangement.spacedBy(Space.large),
                modifier = Modifier
                    .clip(WellShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f))
                    .inset(WellShape)
                    .padding(horizontal = Space.medium, vertical = Space.large),
            ) {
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
