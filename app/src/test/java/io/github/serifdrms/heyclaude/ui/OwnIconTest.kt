package io.github.serifdrms.heyclaude.ui

import android.app.Application
import io.github.serifdrms.heyclaude.launch.VoiceCommand
import io.github.serifdrms.heyclaude.launch.VoiceCommands
import io.github.serifdrms.heyclaude.settings.OwnApp
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class OwnIconTest {
    private val context: Application = RuntimeEnvironment.getApplication()

    @Test
    fun everyIconHasANameInEveryLanguage() {
        val files = File("src/main/res").listFiles { _, name -> name.startsWith("values") }.orEmpty()
            .map { File(it, "strings.xml") }.filter { it.exists() && "own_add" in it.readText() }
        assertEquals(7, files.size)
        for (file in files) {
            val names = file.readText().substringAfter("\"own_icon_names\"").substringBefore("</string-array>")
            assertEquals(file.path, OwnIcon.entries.size, names.split("<item>").size - 1)
        }
    }

    @Test
    fun idsAreDifferent() = assertEquals(OwnIcon.entries.size, OwnIcon.entries.map { it.id }.toSet().size)

    @Test
    fun aCommandWithoutARecordingDoesNotCount() {
        VoiceCommands.setOwn(context, VoiceCommand.OWN_1, OwnApp("com.whatsapp", "WhatsApp"))
        val states = CommandStates(context)
        assertTrue(states.own.isEmpty())
        assertEquals(VoiceCommand.OWN_1, states.free)
    }
}
