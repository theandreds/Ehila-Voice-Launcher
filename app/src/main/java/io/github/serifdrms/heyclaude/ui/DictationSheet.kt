package io.github.serifdrms.heyclaude.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.dictation.DictationProblem
import io.github.serifdrms.heyclaude.dictation.SpokenLanguages

/**
 * What is understood of a message for [name] while it is spoken, or what stands in the way.
 * [translation] is the language it is being translated into, and null before.
 */
@Composable
internal fun DictationSheet(
    name: String,
    text: String,
    loudness: () -> Float,
    problem: DictationProblem?,
    languages: List<String>,
    language: String,
    onLanguage: (String) -> Unit,
    translation: String?,
    onFinish: () -> Unit,
    onAgain: () -> Unit,
    onOpenChat: () -> Unit,
    onCancel: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(Space.large),
    ) {
        Panel(
            Modifier.widthIn(max = 560.dp).fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Label(
                stringResource(R.string.dictation_title, name),
                if (translation != null) stringResource(R.string.translation_busy, nameOf(translation)) else stringResource(R.string.dictation_desc),
                icon = if (translation != null) R.drawable.ic_line_letters else R.drawable.ic_mic,
            )
            val shown = when (problem) {
                null -> text.ifEmpty { stringResource(R.string.dictation_speak) }
                DictationProblem.UNAVAILABLE -> stringResource(R.string.dictation_unavailable)
                DictationProblem.LANGUAGE_MISSING -> stringResource(R.string.dictation_language)
                DictationProblem.QUIET -> stringResource(R.string.dictation_quiet)
                DictationProblem.NOT_TRANSLATED -> stringResource(R.string.translation_failed)
                DictationProblem.FAILED -> stringResource(R.string.dictation_failed)
            }
            // Not a Swap: the words grow several times a second. The newest ones stay in view.
            Box(Modifier.fillMaxWidth().heightIn(min = 64.dp, max = 240.dp).verticalScroll(rememberScrollState(), reverseScrolling = true)) {
                Text(shown, style = MaterialTheme.typography.titleMedium)
            }
            if (languages.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
                    Text(
                        stringResource(R.string.dictation_languages),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Segmented(
                        options = languages.map(SpokenLanguages::name),
                        selected = languages.indexOf(language).coerceAtLeast(0),
                        onSelect = { if (languages[it] != language || problem != null) onLanguage(languages[it]) },
                    )
                }
            }
            if (problem == null) {
                MeterBar(loudness())
                Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                    PillButton(stringResource(R.string.cancel), onCancel, Modifier.weight(1f))
                    PillButton(stringResource(R.string.dictation_done), onFinish, Modifier.weight(1f), enabled = text.isNotEmpty() && translation == null)
                }
            } else {
                val without = if (problem == DictationProblem.NOT_TRANSLATED) R.string.translation_without else R.string.dictation_without
                PillButton(stringResource(without), onOpenChat, Modifier.fillMaxWidth(), main = true)
                Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                    PillButton(stringResource(R.string.cancel), onCancel, Modifier.weight(1f))
                    PillButton(stringResource(R.string.dictation_again), onAgain, Modifier.weight(1f))
                }
            }
        }
    }
}
