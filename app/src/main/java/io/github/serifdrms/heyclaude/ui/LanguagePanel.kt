package io.github.serifdrms.heyclaude.ui

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import java.util.Locale

private class Language(val tag: String, val name: String) {
    val code = tag.substringBefore('-')
}

/** Each language under its own name, so everyone can find theirs. Keep in step with locales_config.xml. */
private val Languages = listOf(
    Language("en", "English"),
    Language("it", "Italiano"),
    Language("es", "Español"),
    Language("fr", "Français"),
    Language("de", "Deutsch"),
    Language("pt-BR", "Português (Brasil)"),
    Language("zh-CN", "简体中文"),
)

/** Older Android versions have no language per app; there the app follows the phone. */
internal val languageChoiceAvailable: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun chosenLanguage(context: Context): Language? {
    val locale = context.getSystemService(LocaleManager::class.java).applicationLocales[0] ?: return null
    return Languages.firstOrNull { it.code == locale.language }
}

/** Back to the phone's own language. */
internal fun resetLanguage(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.getEmptyLocaleList()
}

/** What the app shows when it follows the phone. English stands in for languages it doesn't have. */
private fun systemLanguage(): Language =
    Languages.firstOrNull { it.code == Locale.getDefault().language } ?: Languages.first()

/** The app's language in that language, and whether it follows the phone. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
internal fun currentLanguage(): String {
    val context = LocalContext.current
    val chosen = remember(context) { chosenLanguage(context) }
    return chosen?.name ?: "${systemLanguage().name} · ${stringResource(R.string.language_auto)}"
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
internal fun LanguagePanel() {
    val context = LocalContext.current
    val chosen = remember(context) { chosenLanguage(context) }

    // Android restarts the screen in the new language by itself.
    fun choose(tag: String?) {
        context.getSystemService(LocaleManager::class.java).applicationLocales =
            if (tag == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
    }

    Panel {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            ChoiceRow(
                stringResource(R.string.language_auto),
                stringResource(R.string.language_auto_desc, systemLanguage().name),
                selected = chosen == null,
                onClick = { choose(null) },
                icon = R.drawable.ic_phone,
            )
            Languages.forEach { language ->
                Hairline()
                ChoiceRow(language.name, null, selected = language == chosen, onClick = { choose(language.tag) })
            }
        }
    }
}
