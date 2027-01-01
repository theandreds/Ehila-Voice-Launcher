package io.github.serifdrms.heyclaude.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.launch.VoiceCommand
import io.github.serifdrms.heyclaude.wakeword.SavedPhrase
import kotlin.math.abs

/** What the app listens for: the phrase that opens Claude, and the voice commands. */
@Composable
internal fun VoicePage(
    phrase: String,
    bundled: String,
    saved: List<SavedPhrase>,
    active: String,
    canTrain: Boolean,
    threshold: Float,
    stops: List<Float>,
    carMode: Boolean,
    onChooseBundled: () -> Unit,
    onChoose: (String) -> Unit,
    onDelete: (String) -> Unit,
    onTrain: () -> Unit,
    onThreshold: (Float) -> Unit,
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
            Hairline()
            Box(Modifier.findable(Option.SENSITIVITY)) {
                SensitivitySlider(threshold, stops, carMode, onThreshold)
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

/** Shown as sensitivity, the reverse of the threshold: further right reacts more easily. */
@Composable
private fun SensitivitySlider(threshold: Float, stops: List<Float>, carMode: Boolean, onChange: (Float) -> Unit) {
    var index by remember(threshold, stops) { mutableIntStateOf(stops.indices.minBy { abs(stops[it] - threshold) }) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
        Label(
            stringResource(R.string.sensitivity_title),
            stringResource(if (carMode) R.string.sensitivity_car else R.string.sensitivity_desc),
            Modifier.padding(bottom = Space.small),
            R.drawable.ic_waves,
        )
        StopSlider(stops.size, index, onChange = { index = it }, onFinished = { onChange(stops[index]) })
        Row {
            Text(
                stringResource(R.string.sensitivity_low),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(R.string.sensitivity_high),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
