package io.github.serifdrms.heyclaude.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.wakeword.SavedPhrase

/** What can be open below the phrase. */
private enum class Below { TEST, CHOICE }

/** The wake phrase, in the middle of the page: whose voice it knows, and teaching it the user's own. */
@Composable
internal fun PhraseHero(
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
    onSetupChanged: () -> Unit,
) {
    val trained = saved.any { it.id == active }
    var below by rememberSaveable { mutableStateOf<Below?>(null) }
    // A tap on "Try it" starts right away; the search only leads here.
    var start by remember { mutableStateOf(false) }
    val sought = LocalOptionFinder.current.highlighted
    LaunchedEffect(sought) {
        if (sought == Option.PHRASE_TEST && below != Below.TEST) {
            start = false
            below = Below.TEST
        }
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.large),
        modifier = Modifier
            .findable(Option.PHRASE)
            .centredOnOpening(below)
            .fillMaxWidth(),
    ) {
        VoicePrint(phrase, loudness, Modifier.enter(Entrance.POP))
        Swap(phrase, Modifier.enter(Entrance.RISE, 1), Alignment.Center) {
            Text(it, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Without the microphone the buttons below are off, so this comes before them.
            AnimatedVisibility(!canTrain, enter = unfold, exit = fold) {
                Box(Modifier.padding(bottom = Space.large)) {
                    Panel { MicrophoneRow(R.string.status_error_permission, canTrain, onSetupChanged) }
                }
            }
            PillButton(
                stringResource(if (trained) R.string.train_open_again else R.string.train_open),
                onTrain,
                enabled = canTrain,
                icon = R.drawable.ic_mic,
                main = true,
                modifier = Modifier
                    .findable(Option.TRAINING)
                    .enter(Entrance.RISE, 2),
            )
        }
        if (saved.any { it.id == active && !it.knowsMusic }) {
            Text(
                stringResource(R.string.phrase_dated),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.small, Alignment.CenterHorizontally),
                modifier = Modifier.enter(Entrance.RISE, 3),
            ) {
                HeroLink(R.drawable.ic_waves, stringResource(R.string.test_start), below == Below.TEST, canTrain) {
                    start = true
                    below = Below.TEST.takeIf { below != it }
                }
                HeroLink(R.drawable.ic_chat, stringResource(R.string.phrase_change), below == Below.CHOICE) {
                    below = Below.CHOICE.takeIf { below != it }
                }
            }
            // The distance belongs to what unfolds, so that it grows along with it.
            AnimatedVisibility(below == Below.TEST, enter = unfold, exit = fold) {
                Box(Modifier.padding(top = Space.large)) {
                    Panel(Modifier.findable(Option.PHRASE_TEST)) { PhraseTester(phrase, enabled = canTrain, start = start) }
                }
            }
            AnimatedVisibility(below == Below.CHOICE, enter = unfold, exit = fold) {
                Box(Modifier.padding(top = Space.large)) {
                    Panel { Choice(bundled, saved, active, onChooseBundled, onChoose, onDelete) }
                }
            }
        }
    }
}

@Composable
private fun Choice(
    bundled: String,
    saved: List<SavedPhrase>,
    active: String,
    onChooseBundled: () -> Unit,
    onChoose: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    ChoiceRow(
        title = bundled,
        description = stringResource(R.string.phrase_bundled_desc),
        selected = saved.none { it.id == active },
        onClick = onChooseBundled,
    )
    var leaving by remember { mutableStateOf<SavedPhrase?>(null) }
    leaving?.let { item ->
        ConfirmDialog(
            icon = R.drawable.ic_delete,
            question = stringResource(R.string.phrase_delete_question, item.phrase),
            text = stringResource(R.string.phrase_delete_text),
            confirm = stringResource(R.string.delete),
            dismiss = stringResource(R.string.cancel),
            onConfirm = {
                leaving = null
                onDelete(item.id)
            },
            onDismiss = { leaving = null },
        )
    }
    saved.forEach { item ->
        key(item.id) {
            ChoiceRow(
                title = item.phrase,
                description = stringResource(R.string.phrase_personal_desc),
                selected = item.id == active,
                onClick = { onChoose(item.id) },
            ) {
                IconButton(onClick = { leaving = item }) {
                    Icon(
                        painterResource(R.drawable.ic_delete),
                        contentDescription = stringResource(R.string.phrase_delete, item.phrase),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** A plain name with a small icon, quieter than the button above it. Open, it takes on the accent colour. */
@Composable
private fun HeroLink(@DrawableRes icon: Int, text: String, open: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val ink by animateColorAsState(
        when {
            open -> scheme.primary
            enabled -> scheme.onBackground
            else -> scheme.onBackground.copy(alpha = 0.4f)
        },
        tween(Pace.CHANGE),
        label = "link",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.small),
        modifier = Modifier
            .pressable(source)
            .clip(CircleShape)
            .clickable(
                source,
                ripple(),
                enabled = enabled,
                onClickLabel = stringResource(if (open) R.string.collapse else R.string.expand),
                role = Role.Button,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                onClick()
            }
            .heightIn(min = 48.dp)
            .padding(horizontal = Space.medium),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.titleSmall, color = ink)
    }
}
