package io.github.serifdrms.heyclaude.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.dictation.Dictation
import io.github.serifdrms.heyclaude.dictation.DictationProblem
import io.github.serifdrms.heyclaude.dictation.SpokenLanguages
import io.github.serifdrms.heyclaude.settings.Chat

/** The app's own name for a language where it has one. */
internal fun nameOf(tag: String): String =
    Languages.firstOrNull { SpokenLanguages.same(it.tag, tag) }?.name ?: SpokenLanguages.name(tag)

/** The language for messages to this person. The list is open until there is one. */
@Composable
internal fun ChatLanguage(chat: Chat, onPick: (String) -> Unit) {
    val context = LocalContext.current
    val chosen = chat.language
    var choosing by remember(chat.name) { mutableStateOf(chosen == null) }
    var problem by remember { mutableStateOf<DictationProblem?>(null) }
    DisposableEffect(chosen) {
        // Fetched now if need be, rather than in the middle of the first message.
        val dictation = Dictation(context)
        problem = null
        if (chosen != null) dictation.prepare(chosen) { problem = it }
        onDispose { dictation.stop() }
    }
    val state = when (problem) {
        DictationProblem.LANGUAGE_MISSING -> R.string.dictation_language
        DictationProblem.UNAVAILABLE -> R.string.dictation_unavailable
        else -> R.string.chat_language_desc
    }
    Column {
        LabelAndAction({
            Label(chosen?.let(::nameOf) ?: stringResource(R.string.chat_language), stringResource(state), it, R.drawable.ic_line_letters)
        }) {
            if (chosen != null) {
                PillButton(stringResource(if (choosing) R.string.own_icon_done else R.string.chat_change), { choosing = !choosing }, it)
            }
        }
        AnimatedVisibility(choosing, enter = unfold, exit = fold) {
            Box(Modifier.padding(top = Space.large)) {
                LanguageChoices(chosen) {
                    choosing = false
                    onPick(it)
                }
            }
        }
    }
}

/** All languages of the app, and what else this phone and its keyboard are set to. */
@Composable
internal fun LanguageChoices(chosen: String?, onPick: (String) -> Unit) {
    val context = LocalContext.current
    val tags = remember(context) {
        val more = SpokenLanguages.of(context).map { it.toLanguageTag() }
        Languages.map { it.tag } + more.filter { tag -> Languages.none { SpokenLanguages.same(it.tag, tag) } }
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.large)) {
        tags.forEachIndexed { index, tag ->
            if (index > 0) Hairline()
            ChoiceRow(nameOf(tag), null, selected = chosen != null && SpokenLanguages.same(tag, chosen), onClick = { onPick(tag) })
        }
    }
}
