package io.github.serifdrms.heyclaude.ui

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.serifdrms.heyclaude.R

/** Each language under its own name, so everyone can find theirs. Keep in step with locales_config.xml. */
private val Languages = listOf(
    "en" to "English",
    "it" to "Italiano",
    "es" to "Español",
    "fr" to "Français",
    "de" to "Deutsch",
    "pt-BR" to "Português (Brasil)",
    "zh-CN" to "简体中文",
)

/** Older Android versions have no language per app; there the app follows the phone. */
internal val languageChoiceAvailable: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun chosenLanguage(context: Context): String? {
    val locale = context.getSystemService(LocaleManager::class.java).applicationLocales[0] ?: return null
    return Languages.firstOrNull { (tag, _) -> tag.substringBefore('-') == locale.language }?.first
}

/** Back to the phone's own language. */
internal fun resetLanguage(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.getEmptyLocaleList()
}

/** The app's language in that language, or "Automatic". */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
internal fun currentLanguage(): String {
    val context = LocalContext.current
    val chosen = remember(context) { chosenLanguage(context) }
    return Languages.firstOrNull { it.first == chosen }?.second ?: stringResource(R.string.language_auto)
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
        Column {
            ChoiceRow(stringResource(R.string.language_auto), null, selected = chosen == null, onClick = { choose(null) })
            Languages.forEach { (tag, name) ->
                ChoiceRow(name, null, selected = tag == chosen, onClick = { choose(tag) })
            }
        }
    }
}
