package io.github.serifdrms.heyclaude.dictation

import android.Manifest
import android.app.Application
import android.app.KeyguardManager
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.Bundle
import android.os.Looper
import android.speech.SpeechRecognizer
import io.github.serifdrms.heyclaude.launch.VoiceCommand
import io.github.serifdrms.heyclaude.service.ListenerState
import io.github.serifdrms.heyclaude.settings.AppSettings
import io.github.serifdrms.heyclaude.settings.Chat
import io.github.serifdrms.heyclaude.settings.OwnApp
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSpeechRecognizer

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class DictationActivityTest {
    private val context = RuntimeEnvironment.getApplication()
    private val keyguard = shadowOf(context.getSystemService(KeyguardManager::class.java))
    private lateinit var activity: ActivityController<DictationActivity>

    @Before
    fun setUp() {
        shadowOf(context).grantPermissions(Manifest.permission.RECORD_AUDIO)
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        AppSettings(context).setOwnApp(VoiceCommand.OWN_1, OwnApp("com.whatsapp", "WhatsApp", chat = Chat("Marco", "393331234567")))
    }

    @After
    fun tearDown() {
        ListenerState.dictating = false
    }

    private fun open(command: VoiceCommand = VoiceCommand.OWN_1) {
        activity = Robolectric.buildActivity(DictationActivity::class.java, DictationActivity.intent(context, command))
        activity.setup().windowFocusChanged(true)
    }

    private fun recogniser(): ShadowSpeechRecognizer {
        // Nobody says which languages there are, so after a moment it just tries.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        return shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
    }

    private fun words(text: String) =
        Bundle().apply { putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text)) }

    private fun opened(): Intent? = shadowOf(activity.get()).nextStartedActivity

    @Test
    fun handsTheTextToTheChatAndGivesTheMicrophoneBack() {
        open()
        assertTrue(ListenerState.dictating)
        recogniser().apply {
            triggerOnPartialResults(words("Arrivo"))
            triggerOnResults(words("Arrivo tra poco"))
        }
        val chat = opened()
        assertEquals("https://wa.me/393331234567?text=Arrivo%20tra%20poco", chat?.dataString)
        assertEquals("com.whatsapp", chat?.`package`)
        assertTrue(activity.get().isFinishing)
        activity.pause().stop().destroy()
        assertFalse(ListenerState.dictating)
    }

    @Test
    fun usesWhatsAppBusinessWhereItIsTheOnlyOne() {
        AppSettings(context).setOwnApp(VoiceCommand.WHATSAPP, OwnApp("com.whatsapp", "WhatsApp", chat = Chat("Marco", "393331234567")))
        shadowOf(context.packageManager).installPackage(
            PackageInfo().apply {
                packageName = "com.whatsapp.w4b"
                applicationInfo = ApplicationInfo().apply { packageName = "com.whatsapp.w4b" }
            },
        )
        open(VoiceCommand.WHATSAPP)
        recogniser().triggerOnResults(words("Ciao"))
        assertEquals("com.whatsapp.w4b", opened()?.`package`)
    }

    @Test
    fun keepsWhatWasHeardWhenTheRecogniserGivesUp() {
        open()
        recogniser().apply {
            triggerOnPartialResults(words("Arrivo"))
            triggerOnError(SpeechRecognizer.ERROR_NO_MATCH)
        }
        assertEquals("https://wa.me/393331234567?text=Arrivo", opened()?.dataString)
    }

    @Test
    fun staysOpenWhenNothingWasHeard() {
        open()
        recogniser().triggerOnError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
        assertNull(opened())
        assertFalse(activity.get().isFinishing)
    }

    @Test
    fun neverUsesARecogniserOnTheInternet() {
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(false)
        open()
        assertNull(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
        assertNull(opened())
    }

    @Test
    fun waitsForTheUnlock() {
        keyguard.setKeyguardLocked(true)
        open()
        assertFalse(ListenerState.dictating)
        keyguard.setKeyguardLocked(false)
        activity.windowFocusChanged(true)
        assertTrue(ListenerState.dictating)
    }

    @Test
    fun doesNotStartLongAfterTheCommand() {
        keyguard.setKeyguardLocked(true)
        open()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(5))
        keyguard.setKeyguardLocked(false)
        activity.windowFocusChanged(true)
        assertFalse(ListenerState.dictating)
        assertTrue(activity.get().isFinishing)
    }
}
