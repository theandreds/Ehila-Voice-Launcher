package io.github.serifdrms.heyclaude.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun shortWordsOnlyCountOnTheirOwn() {
        assertEquals(listOf("vibrate"), find("la mi vibrazione"))
        assertEquals(listOf("theme"), find("te"))
    }

    /** What people type who don't know what the option is called, with the texts of the app. */
    @Test
    fun findsWhatPeopleSay() {
        fun strings(folder: String) = Regex("""<string name="(\w+)"[^>]*>(.*?)</string>""")
            .findAll(File("src/main/res/$folder/strings.xml").readText())
            .associate { it.groupValues[1] to it.groupValues[2] }

        val words = strings("values")
        val options = listOf(
            "unheard" to "help_unheard", "sensitivity" to "sensitivity_title", "idle" to "idle_title", "backup" to "group_backup",
            "phrase" to "group_phrase", "training" to "train_title", "locked" to "locked_title", "hours" to "hours_title",
        )
        val said = mapOf(
            "values-it" to mapOf(
                "cambia frase" to "phrase", "non mi sente" to "unheard", "si attiva da solo" to "sensitivity",
                "consuma troppo" to "idle", "copia" to "backup", "nuovo telefono" to "backup", "consuma batteria" to "idle",
            ),
            "values" to mapOf(
                "change phrase" to "phrase", "can't hear me" to "unheard", "opens by itself" to "sensitivity", "new phone" to "backup",
            ),
            "values-es" to mapOf("no me escucha" to "unheard", "cambiar frase" to "phrase", "nuevo teléfono" to "backup"),
            "values-fr" to mapOf("ne m'entend pas" to "unheard", "changer phrase" to "phrase", "nouveau téléphone" to "backup"),
            "values-de" to mapOf("hört mich nicht" to "unheard", "satz ändern" to "phrase", "neues handy" to "backup"),
            "values-pt" to mapOf("não me ouve" to "unheard", "mudar frase" to "phrase", "novo celular" to "backup"),
            "values-zh-rCN" to mapOf("听不到" to "unheard", "新手机" to "backup"),
        )
        for ((folder, queries) in said) {
            val titles = strings(folder)
            val entries = options.map { (id, title) -> SearchEntry(id, titles.getValue(title), words.getValue("words_$id")) }
            for ((query, option) in queries) {
                assertTrue("$folder: $query", option in search(query, entries).take(3).map { it.target })
            }
        }
    }
}
