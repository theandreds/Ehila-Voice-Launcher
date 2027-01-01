package io.github.serifdrms.heyclaude.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.launch.VoiceCommand
import io.github.serifdrms.heyclaude.wakeword.SavedPhrase

/** What the app listens for: the phrase that opens Claude, and the voice commands. */
@Composable
internal fun VoicePage(
    phrase: String,
    bundled: String,
    saved: List<SavedPhrase>,
    active: String,
    canTrain: Boolean,
    onChooseBundled: () -> Unit,
    onChoose: (String) -> Unit,
    onDelete: (String) -> Unit,
    onTrain: () -> Unit,
    commands: CommandStates,
    onTrainCommand: (VoiceCommand) -> Unit,
) {
    PageTitle(stringResource(R.string.tab_voice))
    Group(R.string.group_phrase) {
        Panel(Modifier.findable(Option.PHRASE)) {
            ChoiceRow(
                title = bundled,
                description = stringResource(R.string.phrase_bundled_desc),
                selected = saved.none { it.id == active },
                onClick = onChooseBundled,
            )
            saved.forEach { item ->
                key(item.id) {
                    ChoiceRow(
                        title = item.phrase,
                        description = stringResource(R.string.phrase_personal_desc),
                        selected = item.id == active,
                        onClick = { onChoose(item.id) },
                    ) {
                        IconButton(onClick = { onDelete(item.id) }) {
                            Icon(
                                painterResource(R.drawable.ic_delete),
                                contentDescription = stringResource(R.string.phrase_delete, item.phrase),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            // The bundled phrase knows English accents only; training works in any language.
            if (saved.isEmpty() && LocalConfiguration.current.locales[0].language != "en") {
                Label(stringResource(R.string.advice_title), stringResource(R.string.advice_desc), icon = R.drawable.ic_language)
            }
            PillButton(
                stringResource(R.string.train_open),
                onTrain,
                enabled = canTrain,
                icon = R.drawable.ic_mic,
                main = true,
                modifier = Modifier
                    .findable(Option.TRAINING)
                    .fillMaxWidth(),
            )
        }
        Panel {
            Column(verticalArrangement = Arrangement.spacedBy(Space.large), modifier = Modifier.findable(Option.PHRASE_TEST)) {
                PhraseTester(phrase, enabled = canTrain)
            }
        }
    }
    Group(R.string.group_commands) {
        CommandPermission()
        VoiceCommand.entries.forEach { command ->
            Box(Modifier.findable(command.texts.option)) {
                CommandPanel(commands, command) { onTrainCommand(command) }
            }
        }
    }
}
