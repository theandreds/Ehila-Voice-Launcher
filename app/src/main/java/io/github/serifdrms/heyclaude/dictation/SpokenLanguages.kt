package io.github.serifdrms.heyclaude.dictation

import android.content.Context
import android.content.res.Resources
import android.icu.util.ULocale
import android.os.LocaleList
import android.telephony.TelephonyManager
import android.view.inputmethod.InputMethodManager
import java.util.Locale

/**
 * The languages somebody may dictate in. The phone's own says little: many people have it in
 * English and write to their friends in another. Nothing here needs a permission.
 */
object SpokenLanguages {
    private const val MOST = 4

    /** The likely ones, each once, beginning with the app's. [usual], a language tag, is always among them. */
    fun of(context: Context, usual: String?): List<Locale> {
        val phone = list(Resources.getSystem().configuration.locales)
        val sim = context.getSystemService(TelephonyManager::class.java)?.simCountryIso
        return likely(list(context.resources.configuration.locales), phone + listOfNotNull(ofCountry(sim)) + keyboards(context), usual)
    }

    /** [app] is the language of the app's texts first, then what else it would take; [others] the rest of what is known. */
    fun likely(app: List<Locale>, others: List<Locale>, usual: String?): List<Locale> {
        val all = (app.take(1) + others + app).filter { it.language.isNotEmpty() }
        val own = usual?.let(Locale::forLanguageTag)
        // With the country if any of them tells it, since English sounds different in India.
        val each = all.distinctBy(::spoken).map { first ->
            first.takeIf { it.country.isNotEmpty() } ?: all.firstOrNull { spoken(it) == spoken(first) && it.country.isNotEmpty() } ?: first
        }
        val shown = each.take(MOST)
        if (own == null || shown.any { spoken(it) == spoken(own) }) return shown
        return each.take(MOST - 1) + own
    }

    /** The language most people speak in [country], such as Italian for "it". */
    fun ofCountry(country: String?): Locale? {
        if (country.isNullOrEmpty()) return null
        val likely = ULocale.addLikelySubtags(ULocale("und_" + country.uppercase()))
        return Locale.Builder().setLanguage(likely.language).setRegion(likely.country).build()
            .takeIf { it.language.isNotEmpty() && it.language != "und" }
    }

    /** The one of [offered] for the language of [wanted], if possible as spoken in its country. */
    fun pick(wanted: Locale, offered: List<String>): String? {
        val same = offered.filter { spoken(Locale.forLanguageTag(it)) == spoken(wanted) }
        return same.firstOrNull { Locale.forLanguageTag(it).country == wanted.country } ?: same.firstOrNull()
    }

    /** What speakers call it themselves. */
    fun name(tag: String): String {
        val locale = Locale.forLanguageTag(tag)
        val plain = if (spoken(locale) == "zh") Locale.CHINESE else locale
        return plain.getDisplayLanguage(plain).replaceFirstChar { it.titlecase(plain) }
    }

    private fun list(locales: LocaleList) = (0 until locales.size()).map(locales::get)

    private fun keyboards(context: Context): List<Locale> = runCatching {
        context.getSystemService(InputMethodManager::class.java).getEnabledInputMethodSubtypeList(null, true)
            .filter { it.mode == "keyboard" && it.languageTag.isNotEmpty() }
            .map { Locale.forLanguageTag(it.languageTag) }
    }.getOrDefault(emptyList())

    // Recognisers say Mandarin, the phone says Chinese.
    private fun spoken(locale: Locale) = if (locale.language == "cmn") "zh" else locale.language
}
