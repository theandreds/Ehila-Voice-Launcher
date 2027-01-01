package io.github.serifdrms.heyclaude.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.serifdrms.heyclaude.R

@Composable
internal fun HelpPanel(onGuide: () -> Unit, onTour: () -> Unit, onFind: (Option) -> Unit) {
    Panel {
        Entry { Unheard(onFind) }
        Entry {
            ActionRow(
                R.drawable.ic_list, stringResource(R.string.help_guide), stringResource(R.string.help_guide_desc),
                onClick = onGuide,
            )
        }
        Entry {
            ActionRow(
                R.drawable.ic_compass, stringResource(R.string.help_tour), stringResource(R.string.help_tour_desc),
                onClick = onTour,
            )
        }
    }
}

/** What to try when the phrase isn't heard, the most likely first. Each leads to where it is done. */
@Composable
private fun Unheard(onFind: (Option) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val sought = LocalOptionFinder.current.highlighted == Option.UNHEARD
    LaunchedEffect(sought) { if (sought) open = true }
    Column(Modifier.findable(Option.UNHEARD).centredOnOpening(open.takeIf { it })) {
        ActionRow(
            R.drawable.ic_mic_off, stringResource(R.string.help_unheard), stringResource(R.string.help_unheard_desc),
            onClick = { open = !open },
        ) { Chevron(open) }
        AnimatedVisibility(open, enter = unfold, exit = fold) {
            Column(
                verticalArrangement = Arrangement.spacedBy(Space.large),
                modifier = Modifier.padding(top = Space.large),
            ) {
                Label(
                    "1. " + stringResource(R.string.setup_mic),
                    stringResource(R.string.unheard_mic, stringResource(R.string.status_listening)),
                    icon = R.drawable.ic_mic,
                )
                Attempt(2, Option.PHRASE_TEST, R.drawable.ic_waves, stringResource(R.string.unheard_test), onFind)
                Attempt(3, Option.SENSITIVITY, R.drawable.ic_tune, stringResource(R.string.unheard_sensitivity, stringResource(R.string.sensitivity_high)), onFind)
                Attempt(4, Option.TRAINING, R.drawable.ic_chat, stringResource(R.string.unheard_training), onFind)
                Attempt(5, Option.CAR, R.drawable.ic_car, stringResource(R.string.unheard_car), onFind)
            }
        }
    }
}

@Composable
private fun Attempt(number: Int, option: Option, @DrawableRes icon: Int, text: String, onFind: (Option) -> Unit) {
    ActionRow(icon, "$number. " + stringResource(option.title), text, onClick = { onFind(option) })
}
