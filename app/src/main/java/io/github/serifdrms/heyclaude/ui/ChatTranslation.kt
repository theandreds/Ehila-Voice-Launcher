package io.github.serifdrms.heyclaude.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.dictation.SpokenLanguages
import io.github.serifdrms.heyclaude.settings.Chat
import io.github.serifdrms.heyclaude.translate.ClaudeTranslation

/** Dictated in [language] from now on. There is nothing to translate into the same one, so that is asked again. */
internal fun Chat.speaking(language: String): Chat =
    copy(language = language, translation = translation?.takeIf { it.isEmpty() || !SpokenLanguages.same(it, language) })

/** Whether messages to this person are translated by Claude. While [asking], the list is open until there is an answer. */
@Composable
internal fun ChatTranslation(chat: Chat, asking: Boolean, onPick: (String) -> Unit) {
    val spoken = chat.language ?: return
    val target = chat.languagePair?.second
    val open = asking && chat.translation == null
    var choosing by remember(chat.name, open) { mutableStateOf(open) }
    val state = when {
        open -> R.string.translation_question_desc
        target == null -> R.string.translation_none_desc
        else -> R.string.translation_desc
    }
    Column {
        LabelAndAction({
            val title = target?.let(::nameOf) ?: stringResource(if (open) R.string.translation_question else R.string.translation_none)
            Label(title, stringResource(state), it, R.drawable.ic_line_letters)
        }) {
            if (!open) PillButton(stringResource(if (choosing) R.string.own_icon_done else R.string.chat_change), { choosing = !choosing }, it)
        }
        AnimatedVisibility(choosing, enter = unfold, exit = fold) {
            Box(Modifier.padding(top = Space.large)) {
                TranslationChoices(spoken, chat.translation) {
                    choosing = false
                    onPick(it)
                }
            }
        }
    }
}

/** Not at all, which is the empty answer, or into one of the languages other than [spoken]. */
@Composable
internal fun TranslationChoices(spoken: String, chosen: String?, onPick: (String) -> Unit) {
    val isMore = chosen != null && ClaudeTranslation.MoreLanguages.any { it == chosen }
    var more by remember { mutableStateOf(isMore) }
    @Composable
    fun Choice(tag: String) =
        ChoiceRow(nameOf(tag), null, selected = !chosen.isNullOrEmpty() && SpokenLanguages.same(tag, chosen), onClick = { onPick(tag) })
    Column(verticalArrangement = Arrangement.spacedBy(Space.large)) {
        ChoiceRow(stringResource(R.string.translation_none), null, selected = chosen?.isEmpty() == true, onClick = { onPick("") })
        Languages.filterNot { SpokenLanguages.same(it.tag, spoken) }.forEach {
            Hairline()
            Choice(it.tag)
        }
        AnimatedVisibility(more, enter = unfold, exit = fold) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.large)) {
                ClaudeTranslation.MoreLanguages.filterNot { SpokenLanguages.same(it, spoken) }.forEach {
                    Hairline()
                    Choice(it)
                }
            }
        }
        if (!more) PillButton(stringResource(R.string.translation_more), { more = true }, Modifier.fillMaxWidth())
    }
}
