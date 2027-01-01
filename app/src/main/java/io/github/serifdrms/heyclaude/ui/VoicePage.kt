package io.github.serifdrms.heyclaude.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.launch.VoiceCommand
import io.github.serifdrms.heyclaude.settings.OwnApp
import io.github.serifdrms.heyclaude.wakeword.SavedPhrase

/**
 * What the app listens for. The phrase that opens Claude is in the middle of it all; a line leads
 * from there to the voice commands, which matter less.
 */
@Composable
internal fun VoicePage(
    phrase: String,
    bundled: String,
    saved: List<SavedPhrase>,
    active: String,
    canTrain: Boolean,
    loudness: State<Float>,
    onChooseBundled: () -> Unit,
    onChoose: (String) -> Unit,
    onDelete: (String) -> Unit,
    onTrain: () -> Unit,
    commands: CommandStates,
    onTrainCommand: (VoiceCommand, newApp: OwnApp?) -> Unit,
    onSetupChanged: () -> Unit,
) {
    PageTitle(stringResource(R.string.tab_voice))
    PhraseHero(phrase, bundled, saved, active, canTrain, loudness, onChooseBundled, onChoose, onDelete, onTrain, onSetupChanged)
    Column {
        BranchStart()
        VoiceCommand.Included.forEach { command ->
            Box(Modifier.findable(command.texts.option)) {
                CommandBranch(commands, command, last = false, canTrain) { onTrainCommand(command, null) }
            }
        }
        OwnCommands(commands, canTrain, onTrainCommand, onSetupChanged)
    }
    CommandPermission()
}

/** The line from below the phrase over to the commands at the side. */
@Composable
private fun BranchStart() {
    val color = branchColor()
    Canvas(Modifier.enter(Entrance.DRAW).fillMaxWidth().height(28.dp)) {
        val x = BranchX.toPx()
        val turn = 14.dp.toPx()
        val middle = size.height / 2
        val line = Path().apply {
            moveTo(center.x, 0f)
            quadraticTo(center.x, middle, center.x - turn, middle)
            lineTo(x + turn, middle)
            quadraticTo(x, middle, x, size.height)
        }
        drawPath(line, color, style = Stroke(1.dp.toPx()))
    }
}
