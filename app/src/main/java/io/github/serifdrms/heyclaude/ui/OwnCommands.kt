package io.github.serifdrms.heyclaude.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.launch.VoiceCommand
import io.github.serifdrms.heyclaude.launch.WhatsApp
import io.github.serifdrms.heyclaude.settings.OwnApp
import java.text.Collator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The user's own commands below the included ones on the same line, and at its end a way to add one. */
@Composable
internal fun OwnCommands(
    states: CommandStates,
    canTrain: Boolean,
    onTrain: (VoiceCommand, newApp: OwnApp?) -> Unit,
    onSetupChanged: () -> Unit,
) {
    // Straight on to the recording, and only once that is saved is there a command.
    fun record(app: OwnApp) {
        states.free?.let { onTrain(it, app) }
    }
    var waiting by remember { mutableStateOf<OwnApp?>(null) }
    val askForMicrophone = rememberPermission(Manifest.permission.RECORD_AUDIO) { granted ->
        onSetupChanged()
        if (granted) waiting?.let(::record)
        waiting = null
    }
    val own = states.own
    val full = own.size == VoiceCommand.Own.size

    Column(Modifier.findable(Option.OWN)) {
        VoiceCommand.Own.forEach { command ->
            AnimatedVisibility(command in own, enter = unfold, exit = fold) {
                CommandBranch(states, command, last = full && command == own.last(), canTrain) { onTrain(command, null) }
            }
        }
        AnimatedVisibility(!full, enter = unfold, exit = fold) {
            AddCommand(order = VoiceCommand.Included.size + own.size) { app ->
                if (canTrain) {
                    record(app)
                } else {
                    waiting = app
                    askForMicrophone()
                }
            }
        }
    }
}

/** Opens in place, like the commands above it, and shows the apps to choose from. [order] is its place on the line. */
@Composable
private fun AddCommand(order: Int, onPick: (OwnApp) -> Unit) {
    val line = branchColor()
    val haptics = LocalHapticFeedback.current
    var choosing by rememberSaveable { mutableStateOf(false) }
    // WhatsApp can do more than open, so there is one more question.
    var whatsApp by remember { mutableStateOf<OwnApp?>(null) }
    val chooseContact = rememberContactChoice { chat -> whatsApp = whatsApp?.copy(chat = chat) }
    Column(
        Modifier
            .centredOnOpening((whatsApp ?: true).takeIf { choosing })
            .enter(Entrance.DRAW, order + 1)
            .fillMaxWidth()
            .drawBehind {
                val x = BranchX.toPx()
                drawLine(line, Offset(x, 0f), Offset(x, (RowHeight / 2).toPx()), 1.dp.toPx())
            },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .enter(Entrance.SLIDE, order + 2)
                .fillMaxWidth()
                .heightIn(min = RowHeight)
                .clip(CircleShape)
                .clickable(role = Role.Button) {
                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    choosing = !choosing
                }
                .padding(horizontal = Space.large, vertical = TouchReach),
        ) {
            CommandIcon(R.drawable.ic_add, on = choosing)
            Spacer(Modifier.width(Space.medium))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.own_add), style = MaterialTheme.typography.titleSmall)
                Swap(stringResource(if (choosing) R.string.own_pick else R.string.own_add_desc)) {
                    Text(it, style = MaterialTheme.typography.labelMedium)
                }
            }
            Chevron(choosing)
        }
        AnimatedVisibility(choosing, enter = unfold, exit = fold) {
            Box(Modifier.padding(bottom = Space.small)) {
                Panel {
                    Swap(whatsApp) { chosen ->
                        if (chosen == null) {
                            Column(verticalArrangement = Arrangement.spacedBy(Space.large)) {
                                AppChoice { app ->
                                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                                    if (WhatsApp.isIt(app.packageName)) whatsApp = app else onPick(app)
                                }
                            }
                        } else if (chosen.chat?.language != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(Space.large)) {
                                Label(stringResource(R.string.translation_question), stringResource(R.string.translation_question_desc), icon = R.drawable.ic_line_letters)
                                TranslationChoices(chosen.chat.language, null) { onPick(chosen.copy(chat = chosen.chat.copy(translation = it))) }
                                PillButton(stringResource(R.string.cancel), { whatsApp = null }, Modifier.fillMaxWidth())
                            }
                        } else if (chosen.chat != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(Space.large)) {
                                Label(stringResource(R.string.chat_language), stringResource(R.string.chat_language_desc), icon = R.drawable.ic_line_letters)
                                LanguageChoices(null) { whatsApp = chosen.copy(chat = chosen.chat.copy(language = it)) }
                                PillButton(stringResource(R.string.cancel), { whatsApp = null }, Modifier.fillMaxWidth())
                            }
                        } else {
                            WhatsAppChoice(chosen, onWrite = chooseContact, onOpen = { onPick(chosen) }, onBack = { whatsApp = null })
                        }
                    }
                }
            }
        }
    }
}

/** Whether the command writes to a person or only opens the app. */
@Composable
private fun WhatsAppChoice(app: OwnApp, onWrite: () -> Unit, onOpen: () -> Unit, onBack: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.large)) {
        Label(stringResource(R.string.chat_question), stringResource(R.string.chat_question_desc), icon = R.drawable.ic_chat)
        PillButton(stringResource(R.string.chat_write), onWrite, Modifier.fillMaxWidth(), main = true, icon = R.drawable.ic_people)
        PillButton(stringResource(R.string.chat_only_open, app.name), onOpen, Modifier.fillMaxWidth())
        PillButton(stringResource(R.string.cancel), onBack, Modifier.fillMaxWidth())
    }
}

@Composable
internal fun RemoveCommand(phrase: String, onRemove: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    PillButton(stringResource(R.string.own_remove), { asking = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_delete)
    if (!asking) return
    ConfirmDialog(
        icon = R.drawable.ic_delete,
        question = stringResource(R.string.own_remove_question, phrase),
        text = stringResource(R.string.own_remove_text),
        confirm = stringResource(R.string.own_remove_confirm),
        dismiss = stringResource(R.string.cancel),
        onConfirm = {
            asking = false
            onRemove()
        },
        onDismiss = { asking = false },
    )
}

/** Every app with an icon of its own, by name. */
@Composable
private fun AppChoice(onPick: (OwnApp) -> Unit) {
    val context = LocalContext.current
    val apps by produceState<List<OwnApp>?>(null) { value = withContext(Dispatchers.IO) { launchableApps(context) } }
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(apps, query) { apps?.filter { it.name.contains(query.trim(), ignoreCase = true) } }

    val label = stringResource(R.string.own_search)
    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text(label) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = label },
    )
    // Always the same height, so that the card doesn't jump while typing.
    Swap(shown != null, Modifier.fillMaxWidth().height(300.dp)) { loaded ->
        LazyColumn(Modifier.fillMaxSize()) {
            if (loaded) {
                items(shown.orEmpty(), key = { it.packageName }) { app -> AppRow(app, Modifier.animateItem()) { onPick(app) } }
            }
            if (loaded && shown?.isEmpty() == true) {
                item { Text(stringResource(R.string.own_none), Modifier.animateItem(), style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

@Composable
private fun AppRow(app: OwnApp, modifier: Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, app) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(app.packageName).toBitmap(ICON_PX, ICON_PX).asImageBitmap() }.getOrNull()
        }
    }
    val faded = animateFloatAsState(if (icon != null) 1f else 0f, tween(Pace.CHANGE), label = "app icon")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = Space.small),
    ) {
        Box(Modifier.size(36.dp).graphicsLayer { alpha = faded.value }) {
            icon?.let { Image(it, contentDescription = null, Modifier.size(36.dp)) }
        }
        Spacer(Modifier.width(Space.medium))
        Text(app.name, style = MaterialTheme.typography.bodyLarge)
    }
}

private const val ICON_PX = 128

private fun launchableApps(context: Context): List<OwnApp> {
    val packages = context.packageManager
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return packages.queryIntentActivities(launcher, 0)
        .map { it.activityInfo.applicationInfo }
        .distinctBy { it.packageName }
        .filter { it.packageName != context.packageName }
        .map { OwnApp(it.packageName, it.loadLabel(packages).toString()) }
        .sortedWith(compareBy(Collator.getInstance()) { it.name })
}
