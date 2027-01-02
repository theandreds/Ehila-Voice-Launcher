package io.github.serifdrms.heyclaude.dictation

import io.github.serifdrms.heyclaude.dictation.SpokenLanguages.likely
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DictationTest {
    private fun tags(vararg tags: String) = tags.map(Locale::forLanguageTag)

    private fun pickLanguage(wanted: Locale, offered: List<String>) = SpokenLanguages.pick(wanted, offered)

    @Test
    fun offersWhatTheSimAndTheKeyboardKnow() {
        // A phone in English in Italy, with a German keyboard.
        assertEquals(tags("en-US", "it-IT", "de-DE"), likely(tags("en-US"), tags("en-US", "it-IT", "de-DE", "it"), null))
        assertEquals(tags("en-GB", "it-IT"), likely(tags("en"), tags("en-GB", "it-IT"), null))
    }

    @Test
    fun theUsualOneIsAlwaysOffered() {
        val five = tags("it-IT", "fr-FR", "de-DE", "es-ES")
        assertEquals(tags("en-US", "it-IT", "fr-FR", "de-DE"), likely(tags("en-US"), five, null))
        assertEquals(tags("en-US", "it-IT", "fr-FR", "es-ES"), likely(tags("en-US"), five, "es-ES"))
    }

    @Test
    fun prefersTheOwnCountry() {
        assertEquals("pt-BR", pickLanguage(Locale.forLanguageTag("pt-BR"), listOf("en-US", "pt-PT", "pt-BR")))
        assertEquals("it-IT", pickLanguage(Locale.forLanguageTag("it-CH"), listOf("en-US", "it-IT")))
        assertEquals("it-IT", pickLanguage(Locale.forLanguageTag("it"), listOf("it-IT")))
    }

    @Test
    fun knowsMandarinByBothNames() =
        assertEquals("cmn-Hans-CN", pickLanguage(Locale.SIMPLIFIED_CHINESE, listOf("cmn-Hans-CN")))

    @Test
    fun neverTakesAnotherLanguage() = assertNull(pickLanguage(Locale.ITALY, listOf("en-US", "es-ES")))
}
