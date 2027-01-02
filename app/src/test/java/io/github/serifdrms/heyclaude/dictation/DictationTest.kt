package io.github.serifdrms.heyclaude.dictation

import io.github.serifdrms.heyclaude.dictation.Dictation.Companion.pickLanguage
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DictationTest {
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
