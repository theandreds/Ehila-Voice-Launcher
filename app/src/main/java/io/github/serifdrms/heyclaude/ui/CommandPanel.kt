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
import androidx.compose.runtime.SideEffect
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
import io.github.serifdrms.heyclaude.open
import io.github.serifdrms.heyclaude.openStore
import io.github.serifdrms.heyclaude.ui.theme.LocalLook
import io.github.serifdrms.heyclaude.settings.OwnApp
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
    AnimatedVisibility(!allowed, enter = unfold, exit = fold) {
        Panel {
            SetupRow(
                R.drawable.ic_layers, R.string.setup_overlay, stringResource(R.string.command_overlay_desc),
                done = allowed, action = R.string.open_settings,
            ) { context.open(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${context.packageName}") }
        }
    }
}

private class Kept {
    var app: OwnApp? = null
    var said = ""
}

/** Where the line runs that the commands hang on, the middle of their icons. */
internal val BranchX = Space.large + SettingIconSize / 2

@Composable
internal fun branchColor(): Color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.35f)

/**
 * One command on the line that comes from the phrase: what to say, and a switch. A tap beside the
 * switch opens everything the command needs. While some of that is missing the switch stays off and
 * opens it too; it goes on by itself once everything is there.
 */
@Composable
internal fun CommandBranch(states: CommandStates, command: VoiceCommand, last: Boolean, canTrain: Boolean, onTrain: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val phrase = states.phrase(command)
    // A removed command keeps its look and its words while it folds away.
    val kept = remember { Kept() }
    val removed = command.isOwn && states.app(command) == null
    val app = if (removed) kept.app else states.app(command)
    val texts = command.textsFor(app)
    val chat = app?.chat
    val name = app?.subject.orEmpty()
    val said = if (removed) kept.said else phrase ?: stringResource(texts.phrase, name)
    SideEffect {
        kept.app = app
        kept.said = said
    }
    var installed by remember { mutableStateOf(VoiceCommands.isAppInstalled(context, command)) }
    var result by remember { mutableStateOf<LaunchResult?>(null) }
    val ready = states.isReady(command) && installed
    val wanted = states.isWanted(command)
    val on = wanted && ready
    // Opens by itself when the switch is tapped while something is missing, or when it was searched for.
    var details by rememberSaveable { mutableStateOf(false) }
    val sought = !command.isOwn && LocalOptionFinder.current.highlighted == command.texts.option
    LaunchedEffect(sought) { if (sought) details = true }
    // What to do next, one thing at a time.
    val next = when {
        command == VoiceCommand.HOME && states.address.isBlank() -> R.string.todo_address
        command == VoiceCommand.WHATSAPP && chat == null -> R.string.whatsapp_todo
        command == VoiceCommand.WHATSAPP && phrase == null && chat?.language == null -> R.string.chat_language_todo
        command == VoiceCommand.WHATSAPP && phrase == null && chat?.translation == null -> R.string.translation_choose
        phrase == null -> R.string.todo_voice
        chat?.isComplete == false -> R.string.chat_todo
        !installed -> R.string.command_no_app
        else -> null
    }
    LifecycleResumeEffect(Unit) {
        installed = VoiceCommands.isAppInstalled(context, command)
        states.refresh(command)
        onPauseOrDispose { }
    }

    val chooseContact = rememberContactChoice {
        states.setChat(command, it)
        result = null
    }
    val title = stringResource(texts.title, name)
    val line = branchColor()
    val scheme = MaterialTheme.colorScheme
    val ink by animateColorAsState(
        if (wanted && !ready) scheme.primary else scheme.onBackground, tween(Pace.CHANGE), label = "command state",
    )
    val haptics = LocalHapticFeedback.current
    Column(
        Modifier
            .centredOnOpening(command.takeIf { details })
            .enter(Entrance.DRAW, command.ordinal + 1)
            .fillMaxWidth()
            .drawBehind {
                // Behind the icon and, open, behind the card on its way to the next command.
                val x = BranchX.toPx()
                val end = if (last) (RowHeight / 2).toPx() else size.height
                drawLine(line, Offset(x, 0f), Offset(x, end), 1.dp.toPx())
            },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .enter(Entrance.SLIDE, command.ordinal + 2)
                .heightIn(min = RowHeight),
        ) {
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
                if (app != null && command.isOwn) OwnCommandIcon(app, on) else CommandIcon(texts.icon, on)
                Spacer(Modifier.width(Space.medium))
                Column(Modifier.weight(1f)) {
                    Text("“$said”", style = MaterialTheme.typography.titleSmall)
                    Swap(stringResource(next ?: texts.brief, name)) {
                        Text(it, style = MaterialTheme.typography.labelMedium, color = ink)
                    }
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
                        if (!ready) details = true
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
                        stringResource(texts.description, said, name),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (command == VoiceCommand.HOME) {
                        HomeAddress(states.address) {
                            states.moveHome(it)
                            result = null
                        }
                    }
                    if (chat != null || command == VoiceCommand.WHATSAPP) {
                        LabelAndAction({
                            Label(
                                chat?.name ?: stringResource(R.string.whatsapp_who),
                                when {
                                    chat == null -> stringResource(R.string.whatsapp_who_desc)
                                    chat.isComplete -> "+" + chat.number
                                    else -> stringResource(R.string.chat_lost)
                                },
                                it,
                                R.drawable.ic_people,
                            )
                        }) { PillButton(stringResource(if (chat?.isComplete == true) R.string.chat_change else R.string.chat_choose), chooseContact, it) }
                    }
                    if (chat != null) {
                        ChatLanguage(chat) { language -> states.setChat(command, chat.speaking(language)) }
                    }
                    if (chat?.language != null) {
                        ChatTranslation(chat, asking = phrase == null) { states.setChat(command, chat.copy(translation = it)) }
                    }
                    if (texts.modes.isNotEmpty()) {
                        Segmented(
                            options = texts.modes.map { (_, mode) -> stringResource(mode) },
                            selected = states.mode(command),
                            onSelect = { states.choose(command, it) },
                            icons = texts.modes.map { (icon, _) -> icon },
                        )
                    }
                    val dated = remember(phrase) { VoiceCommands.isDated(context, command) }
                    LabelAndAction({
                        Label(
                            phrase ?: stringResource(R.string.command_voice),
                            stringResource(
                                when {
                                    phrase == null -> R.string.command_voice_desc
                                    dated -> R.string.phrase_dated
                                    else -> R.string.phrase_personal_desc
                                },
                            ),
                            it,
                            R.drawable.ic_mic,
                        )
                    }) {
                        PillButton(
                            stringResource(if (phrase != null) R.string.command_redo else R.string.train_record),
                            onTrain,
                            it,
                            enabled = canTrain,
                        )
                    }
                    if (app != null && command.isOwn) IconChoice(app) { states.setIcon(command, it) }
                    if (!installed) {
                        LabelAndAction({
                            Label(stringResource(command.texts.app, app?.name.orEmpty()), stringResource(R.string.command_no_app), it, texts.icon)
                        }) {
                            PillButton(
                                stringResource(R.string.open_store),
                                { VoiceCommands.app(context, command)?.let(context::openStore) },
                                it,
                            )
                        }
                    } else if (states.isComplete(command)) {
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
                    Outcome(result?.let { resultText(it, command) })
                    if (command.isOwn) RemoveCommand(said) { states.remove(command) }
                }
            }
        }
    }
}

/** Lit while the command is on. */
@Composable
internal fun CommandIcon(@DrawableRes icon: Int, on: Boolean) = CommandIcon(on) { ink ->
    Icon(painterResource(icon), contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
}

/** The same with any [symbol], drawn in the colour it is given. */
@Composable
internal fun CommandIcon(on: Boolean, symbol: @Composable (ink: Color) -> Unit) {
    val look = LocalLook.current
    val scheme = MaterialTheme.colorScheme
    val fill = animateFloatAsState(if (on) 1f else 0f, tween(Pace.CHANGE), label = "command")
    val ink by animateColorAsState(if (on) look.onAccent else scheme.onSurface, tween(Pace.CHANGE), label = "command ink")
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
    ) { symbol(ink) }
}

internal val RowHeight = 56.dp
