package io.github.serifdrms.heyclaude.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OptionSearchTest {

    private val entries = listOf(
        SearchEntry("vibrate", "Vibrazione", "vibrate buzz"),
        SearchEntry("theme", "Colori", "theme colours tema"),
        SearchEntry("sensitivity", "Sensibilità", "sensitivity threshold soglia"),
    )

    private fun find(query: String) = search(query, entries).map { it.target }

    @Test
    fun findsByTitleWordsAndPartsOfThem() {
        assertEquals(listOf("vibrate"), find("vibra"))
        assertEquals(listOf("theme"), find("tema"))
        assertEquals(listOf("sensitivity"), find("bilita"))
    }

    @Test
    fun ignoresAccentsCapitalsAndOneTypingMistake() {
        assertEquals(listOf("sensitivity"), find("SENSIBILITA"))
        assertEquals(listOf("vibrate"), find("vibrazoine"))
    }

    @Test
    fun everyWordHasToMatch() {
        assertEquals(emptyList<String>(), find("vibrazione tema"))
        assertEquals(emptyList<String>(), find(""))
    }

    @Test
    fun titlesComeBeforeOtherWords() {
        val both = listOf(SearchEntry("words", "Colori", "tema"), SearchEntry("title", "Tema", ""))
        assertEquals("title", search("tema", both).first().target)
    }

    @Test
    fun completesOnlyWhatTheTitleStartsWith() {
        assertEquals("azione", completion("vibr", "Vibrazione"))
        assertNull(completion("azione", "Vibrazione"))
        assertNull(completion("", "Vibrazione"))
    }
}
