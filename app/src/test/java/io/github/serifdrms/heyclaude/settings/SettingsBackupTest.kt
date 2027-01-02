package io.github.serifdrms.heyclaude.settings

import android.app.Application
import android.net.Uri
import io.github.serifdrms.heyclaude.launch.LaunchMethod
import io.github.serifdrms.heyclaude.launch.VoiceCommand
import io.github.serifdrms.heyclaude.launch.VoiceCommands
import io.github.serifdrms.heyclaude.wakeword.FeatureExtractor
import io.github.serifdrms.heyclaude.wakeword.PersonalModel
import io.github.serifdrms.heyclaude.wakeword.PersonalStore
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The plain Application keeps Shizuku out of it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class SettingsBackupTest {

    private val context = RuntimeEnvironment.getApplication()
    private val settings = AppSettings(context)
    private val phrases = PersonalStore(context)
    private val file = File(context.cacheDir, "test.json")

    private fun phrase(name: String) = PersonalModel(
        name,
        FloatArray(FeatureExtractor.EMBEDDING_SIZE) { it / 100f },
        List(3) { Array(4) { FloatArray(FeatureExtractor.EMBEDDING_SIZE) { it / 50f } } },
        0.3f,
    )

    private fun save(): JSONObject {
        SettingsBackup.write(context, Uri.fromFile(file))
        return JSONObject(file.readText())
    }

    private fun restore(json: JSONObject) {
        file.writeText(json.toString())
        SettingsBackup.read(context, Uri.fromFile(file))
    }

    /** As on a phone where the app was just installed. */
    private fun startOver() {
        settings.reset()
        phrases.deleteAll()
        VoiceCommands.forgetAll(context)
    }

    /** Changes every option that belongs in a backup. */
    private fun changeEverything() {
        settings.autoStart = false
        settings.vibrate = false
        settings.glowMode = GlowMode.HEARD
        settings.soundMode = SoundMode.ALWAYS
        settings.listenWhenLocked = false
        settings.hoursOn = true
        settings.hoursFrom = 22 * 60
        settings.hoursUntil = 6 * 60 + 30
        settings.idlePause = true
        settings.idleMinutes = 30
        settings.carAuto = false
        settings.themeMode = "DARK"
        settings.themeName = "GREEN"
        settings.customColors = "1,2,3,4,5,6"
        settings.launchMethod = LaunchMethod.ASSIST_INTENT
        settings.cooldownSeconds = 5
    }

    private fun assertEverythingChanged() {
        assertFalse(settings.autoStart)
        assertFalse(settings.vibrate)
        assertEquals(GlowMode.HEARD, settings.glowMode)
        assertEquals(SoundMode.ALWAYS, settings.soundMode)
        assertFalse(settings.listenWhenLocked)
        assertTrue(settings.hoursOn)
        assertEquals(22 * 60, settings.hoursFrom)
        assertEquals(6 * 60 + 30, settings.hoursUntil)
        assertTrue(settings.idlePause)
        assertEquals(30, settings.idleMinutes)
        assertFalse(settings.carAuto)
        assertEquals("DARK", settings.themeMode)
        assertEquals("GREEN", settings.themeName)
        assertEquals("1,2,3,4,5,6", settings.customColors)
        assertEquals(LaunchMethod.ASSIST_INTENT, settings.launchMethod)
        assertEquals(5, settings.cooldownSeconds)
    }

    private fun assertDefaults() {
        assertTrue(settings.autoStart)
        assertTrue(settings.vibrate)
        assertEquals(GlowMode.LISTENING, settings.glowMode)
        assertEquals(SoundMode.CAR, settings.soundMode)
        assertTrue(settings.listenWhenLocked)
        assertNull(settings.listeningHours)
        assertEquals(7 * 60, settings.hoursFrom)
        assertEquals(23 * 60, settings.hoursUntil)
        assertFalse(settings.idlePause)
        assertEquals(15, settings.idleMinutes)
        assertTrue(settings.carAuto)
        assertNull(settings.themeMode)
        assertNull(settings.themeName)
        assertNull(settings.customColors)
        assertEquals(LaunchMethod.ASSIST_KEY, settings.launchMethod)
        assertEquals(3, settings.cooldownSeconds)
    }

    @Test
    fun bringsEverySettingToAnotherPhone() {
        changeEverything()
        val backup = save()
        startOver()
        assertDefaults()
        restore(backup)
        assertEverythingChanged()
    }

    @Test
    fun bringsPhrasesAndCommandsToAnotherPhone() {
        val id = phrases.save(phrase("Ciao Claude"))
        settings.activePhrase = id
        settings.threshold = 0.45f
        VoiceCommands.save(context, VoiceCommand.MUSIC, phrase("Metti la musica"))
        settings.setCommandMode(VoiceCommand.MUSIC, 1)
        val bytes = phrases.readBytes(id)
        val backup = save()

        startOver()
        assertNull(phrases.latest())
        restore(backup)

        assertEquals(id, settings.activePhrase)
        assertEquals(0.45f, settings.threshold, 1e-6f)
        assertEquals("Ciao Claude", phrases.load(id)?.phrase)
        assertArrayEquals(bytes, phrases.readBytes(id))
        assertEquals("Metti la musica", VoiceCommands.phrase(context, VoiceCommand.MUSIC))
        assertTrue(settings.isOn(VoiceCommand.MUSIC))
        assertEquals(1, settings.commandMode(VoiceCommand.MUSIC))
        assertFalse(settings.isOn(VoiceCommand.PHONE))
    }

    @Test
    fun bringsBackDefaultsToo() {
        val backup = save()
        changeEverything()
        settings.setOn(VoiceCommand.PHONE, true)
        restore(backup)
        assertDefaults()
        assertFalse(settings.isOn(VoiceCommand.PHONE))
    }

    @Test
    fun replacesTheOldPhraseOfACommand() {
        VoiceCommands.save(context, VoiceCommand.PHONE, phrase("Apri il telefono"))
        val backup = save()
        startOver()
        VoiceCommands.save(context, VoiceCommand.PHONE, phrase("Telefono"))
        restore(backup)
        val saved = VoiceCommands.store(context, VoiceCommand.PHONE).list()
        assertEquals(listOf("Apri il telefono"), saved.map { it.phrase })
    }

    @Test
    fun bringsOwnCommandsToAnotherPhone() {
        VoiceCommands.setOwn(context, VoiceCommand.OWN_2, OwnApp("com.whatsapp", "WhatsApp"))
        VoiceCommands.save(context, VoiceCommand.OWN_2, phrase("Apri WhatsApp"))
        val backup = save()
        startOver()
        assertNull(settings.ownApp(VoiceCommand.OWN_2))

        restore(backup)
        assertEquals(OwnApp("com.whatsapp", "WhatsApp"), settings.ownApp(VoiceCommand.OWN_2))
        assertEquals("Apri WhatsApp", VoiceCommands.phrase(context, VoiceCommand.OWN_2))
        assertEquals(setOf("own2"), VoiceCommands.models(context).keys)
    }

    @Test
    fun theIconOfAnOwnCommandIsPartOfTheBackup() {
        VoiceCommands.save(context, VoiceCommand.OWN_1, phrase("Apri WhatsApp"), OwnApp("com.whatsapp", "WhatsApp", "chat"))
        val backup = save()
        startOver()
        restore(backup)
        assertEquals("chat", settings.ownApp(VoiceCommand.OWN_1)?.icon)
        // The next command in the same place starts with the icon of its own app.
        VoiceCommands.save(context, VoiceCommand.OWN_1, phrase("Apri Telegram"), OwnApp("org.telegram", "Telegram"))
        assertEquals(OwnApp("org.telegram", "Telegram"), settings.ownApp(VoiceCommand.OWN_1))
    }

    private val marco = OwnApp("com.whatsapp", "WhatsApp", chat = Chat("Marco", "393331234567"))

    @Test
    fun aPhoneNumberNeverGoesIntoABackup() {
        VoiceCommands.save(context, VoiceCommand.OWN_1, phrase("Scrivi a Marco"), marco)
        assertEquals(setOf("own1"), VoiceCommands.models(context).keys)
        val backup = save()
        assertFalse("393331234567" in backup.toString())
        startOver()
        restore(backup)
        // Without the number the command is there, but not listened for.
        assertEquals(Chat("Marco", ""), settings.ownApp(VoiceCommand.OWN_1)?.chat)
        assertTrue(VoiceCommands.models(context).isEmpty())
    }

    @Test
    fun whatsAppNeedsAPersonToBeListenedFor() {
        VoiceCommands.save(context, VoiceCommand.WHATSAPP, phrase("Scrivi a Marco"))
        assertTrue(VoiceCommands.models(context).isEmpty())
        settings.setOwnApp(VoiceCommand.WHATSAPP, marco.copy(chat = marco.chat?.copy(language = "it", translation = "en")))
        assertEquals(setOf("whatsapp"), VoiceCommands.models(context).keys)

        val backup = save()
        assertFalse("393331234567" in backup.toString())
        restore(backup)
        assertEquals(Chat("Marco", "", "it", "en"), settings.ownApp(VoiceCommand.WHATSAPP)?.chat)
        assertTrue(VoiceCommands.models(context).isEmpty())
        assertEquals("Scrivi a Marco", VoiceCommands.phrase(context, VoiceCommand.WHATSAPP))

        settings.setOwnApp(VoiceCommand.WHATSAPP, marco)
        settings.reset()
        assertNull(settings.ownApp(VoiceCommand.WHATSAPP))
        assertFalse(context.getSharedPreferences("settings", 0).all.values.contains("393331234567"))
    }

    @Test
    fun aRestoredCommandNeverWritesToSomebodyElse() {
        VoiceCommands.save(context, VoiceCommand.OWN_1, phrase("Scrivi ad Anna"), marco.copy(chat = Chat("Anna", "393337654321")))
        val anna = save()
        VoiceCommands.save(context, VoiceCommand.OWN_1, phrase("Scrivi a Marco"), marco)
        restore(anna)
        assertEquals(Chat("Anna", ""), settings.ownApp(VoiceCommand.OWN_1)?.chat)
    }

    @Test
    fun aBackupFromBeforeThereWereChatsOnlyOpensTheApp() {
        VoiceCommands.save(context, VoiceCommand.OWN_1, phrase("Apri WhatsApp"), marco.copy(chat = null))
        val backup = save()
        backup.getJSONObject("settings").remove("own1_chat")
        VoiceCommands.save(context, VoiceCommand.OWN_1, phrase("Scrivi a Marco"), marco)
        restore(backup)
        assertEquals(marco.copy(chat = null), settings.ownApp(VoiceCommand.OWN_1))
    }

    @Test
    fun resettingForgetsTheNumber() {
        settings.setOwnApp(VoiceCommand.OWN_1, marco)
        settings.reset()
        settings.setOwnApp(VoiceCommand.OWN_1, marco.copy(chat = null))
        assertFalse(context.getSharedPreferences("settings", 0).all.values.contains("393331234567"))
    }

    @Test
    fun aFreedPlaceForgetsWhatWasRecorded() {
        VoiceCommands.setOwn(context, VoiceCommand.OWN_1, OwnApp("com.whatsapp", "WhatsApp"))
        VoiceCommands.save(context, VoiceCommand.OWN_1, phrase("Apri WhatsApp"))
        VoiceCommands.setOwn(context, VoiceCommand.OWN_1, OwnApp("org.telegram", "Telegram"))
        assertNull(VoiceCommands.phrase(context, VoiceCommand.OWN_1))
        assertTrue(VoiceCommands.models(context).isEmpty())
    }

    @Test
    fun ignoresAnAppThatIsNoPackage() {
        val backup = save()
        backup.getJSONObject("settings").put("own1_app", "../nope")
        restore(backup)
        assertNull(settings.ownApp(VoiceCommand.OWN_1))
    }

    @Test
    fun theHomeAddressStaysOnThePhone() {
        settings.homeAddress = "Via Segreta 12, Roma"
        settings.carMode = true
        val backup = save()
        assertFalse("Segreta" in file.readText())
        assertFalse(backup.getJSONObject("settings").has("car_mode"))

        settings.homeAddress = "Via Nuova 3, Milano"
        restore(backup)
        assertEquals("Via Nuova 3, Milano", settings.homeAddress)
    }

    @Test
    fun theCarStaysOnThePhone() {
        settings.carMusic = true
        settings.chooseCar("00:11:22:33:AA:BB", "My secret car")
        val backup = save()
        assertFalse("secret" in file.readText() || "00:11" in file.readText())
        restore(backup)
        assertTrue(settings.carMusic)
        assertEquals("00:11:22:33:AA:BB", settings.carAddress)
        settings.reset()
        assertFalse(settings.carMusic)
        assertNull(settings.carAddress)
    }

    /** Such a file has the old name inside, no commands, and only the settings that were changed. */
    @Test
    fun readsFilesFromBeforeTheNewName() {
        val id = phrases.save(phrase("Ciao Claude"))
        val backup = save().put("kind", "hey-claude-backup")
            .put("settings", JSONObject().put("vibrate", false).put("active_phrase", id))
        backup.remove("commands")
        startOver()
        settings.hoursOn = true
        VoiceCommands.save(context, VoiceCommand.MUSIC, phrase("Metti la musica"))

        restore(backup)
        assertFalse(settings.vibrate)
        assertEquals(id, settings.activePhrase)
        assertEquals("Ciao Claude", phrases.load(id)?.phrase)
        // What the file doesn't know about stays.
        assertTrue(settings.hoursOn)
        assertEquals("Metti la musica", VoiceCommands.phrase(context, VoiceCommand.MUSIC))
    }

    @Test
    fun aDamagedFileChangesNothing() {
        phrases.save(phrase("Ciao Claude"))
        VoiceCommands.save(context, VoiceCommand.MUSIC, phrase("Metti la musica"))
        val good = save().toString()
        fun broken(change: (JSONObject) -> Unit) = JSONObject(good).also(change)
        fun item(id: String, data: String) = JSONArray().put(JSONObject().put("id", id).put("data", data))
        val data = JSONObject(good).getJSONArray("phrases").getJSONObject(0).getString("data")

        startOver()
        changeEverything()
        val files = listOf(
            broken { it.put("kind", "something-else") },
            broken { it.put("version", 99) },
            broken { it.remove("settings") },
            broken { it.remove("phrases") },
            broken { it.put("phrases", item("../../evil", data)) },
            broken { it.put("phrases", item("personal_1", data.take(data.length / 8 * 4))) },
            broken { it.getJSONObject("commands").put("music", item("personal_1", "AAAA")) },
        )
        for (json in files) assertThrows(Exception::class.java) { restore(json) }
        file.writeText(good.take(good.length / 2))
        assertThrows(Exception::class.java) { SettingsBackup.read(context, Uri.fromFile(file)) }

        assertEverythingChanged()
        assertNull(phrases.latest())
        assertNull(VoiceCommands.phrase(context, VoiceCommand.MUSIC))
    }

    @Test
    fun ignoresValuesThatMakeNoSense() {
        val backup = save()
        backup.getJSONObject("settings")
            .put("vibrate", "no")
            .put("listening_hours_from", -5)
            .put("listening_hours_until", 99_999)
            .put("idle_minutes", 7)
            .put("cooldown_seconds", 600)
            .put("threshold_bundled_2", 12.5)
            .put("active_phrase", "../../evil")
            .put("launch_method", "NONSENSE")
        restore(backup)
        assertTrue(settings.vibrate)
        assertEquals(0, settings.hoursFrom)
        assertEquals(24 * 60 - 1, settings.hoursUntil)
        assertTrue(settings.idleMinutes in AppSettings.IDLE_STOPS)
        assertEquals(5, settings.cooldownSeconds)
        assertEquals(0.9f, settings.threshold, 1e-6f)
        assertEquals("hey_claude", settings.activePhrase)
        assertEquals(LaunchMethod.ASSIST_KEY, settings.launchMethod)
    }
}
