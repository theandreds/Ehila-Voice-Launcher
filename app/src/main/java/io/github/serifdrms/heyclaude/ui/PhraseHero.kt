package io.github.serifdrms.heyclaude.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.ui.theme.LocalLook
import io.github.serifdrms.heyclaude.wakeword.SavedPhrase
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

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
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
            Text(phrase, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
            Text(
                stringResource(if (trained) R.string.phrase_personal_desc else R.string.phrase_bundled_desc),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }
        PillButton(
            stringResource(if (trained) R.string.train_open_again else R.string.train_open),
            onTrain,
            enabled = canTrain,
            icon = R.drawable.ic_mic,
            main = true,
            modifier = Modifier.findable(Option.TRAINING),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small, Alignment.CenterHorizontally)) {
            HeroLink(R.drawable.ic_waves, stringResource(R.string.test_start), below == Below.TEST, canTrain) {
                start = true
                below = Below.TEST.takeIf { below != it }
            }
            HeroLink(R.drawable.ic_chat, stringResource(R.string.phrase_change), below == Below.CHOICE) {
                below = Below.CHOICE.takeIf { below != it }
            }
        }
        AnimatedVisibility(below == Below.TEST, enter = unfold, exit = fold) {
            Panel(Modifier.findable(Option.PHRASE_TEST)) { PhraseTester(phrase, enabled = canTrain, start = start) }
        }
        AnimatedVisibility(below == Below.CHOICE, enter = unfold, exit = fold) {
            Panel { Choice(bundled, saved, active, onChooseBundled, onChoose, onDelete) }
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
}

/** A plain name with a small icon, quieter than the button above it. Open, it takes on the accent colour. */
@Composable
private fun HeroLink(@DrawableRes icon: Int, text: String, open: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val ink by animateColorAsState(
        when {
            open -> scheme.primary
            enabled -> scheme.onBackground
            else -> scheme.onBackground.copy(alpha = 0.4f)
        },
        tween(260),
        label = "link",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.small),
        modifier = Modifier
            .clip(CircleShape)
            .clickable(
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

private const val BARS = 41

/** The voice as a print of bars. Each phrase has its own, and it rises with what the microphone hears. */
@Composable
private fun VoicePrint(phrase: String, loudness: State<Float>, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val (start, end) = lineAccent()
    val own = remember(phrase) { (phrase.lowercase().hashCode() and 0xff) / 255f }
    Canvas(modifier.fillMaxWidth().height(112.dp)) {
        softLight(look.accentStart, 0.45f + 0.3f * loudness.value, center, size.width * 0.42f)
        for (i in 0 until BARS) {
            val at = i / (BARS - 1f)
            val x = size.width * (0.06f + 0.88f * at)
            val swell = exp(-((at - 0.5f) * 3.1f).let { it * it })
            val shape = abs(sin(i * (1.7f + 0.4f * own)) * 0.55f + sin(i * 0.73f + own * 6f) * 0.45f)
            val half = (size.height * (0.06f + 0.42f * swell * shape * (0.85f + 0.6f * loudness.value)))
                .coerceAtMost(size.height / 2)
            drawLine(
                lerp(start, end, at).copy(alpha = 0.35f + 0.65f * swell),
                Offset(x, center.y - half),
                Offset(x, center.y + half),
                strokeWidth = 3.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}
