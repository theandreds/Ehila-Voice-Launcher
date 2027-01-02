package io.github.serifdrms.heyclaude.dictation

import android.Manifest
import android.app.Application
import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.Bundle
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.telephony.TelephonyManager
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
import org.robolectric.util.ReflectionHelpers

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

    private fun support(installed: List<String>, later: List<String> = emptyList()) {
        val recogniser = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
        val answer = RecognitionSupport.Builder().setInstalledOnDeviceLanguages(installed).setSupportedOnDeviceLanguages(later).build()
        recogniser.triggerSupportResult(answer)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun request() = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer()).lastRecognizerIntent

    /** Italian is heard. The shadow has no trigger of its own for it. */
    private fun detect(result: Int) {
        val shadow = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
        val state = ReflectionHelpers.callInstanceMethod<Any>(shadow, "getState")
        ReflectionHelpers.getField<RecognitionListener>(state, "recognitionListener").onLanguageDetection(
            Bundle().apply {
                putString(SpeechRecognizer.DETECTED_LANGUAGE, "it-IT")
                putInt(SpeechRecognizer.LANGUAGE_SWITCH_RESULT, result)
                putInt(SpeechRecognizer.LANGUAGE_DETECTION_CONFIDENCE_LEVEL, SpeechRecognizer.LANGUAGE_DETECTION_CONFIDENCE_LEVEL_CONFIDENT)
            },
        )
    }

    private fun italianSim() =
        shadowOf(context.getSystemService(TelephonyManager::class.java)).setSimCountryIso("it")

    private fun setLanguage(language: String?) = AppSettings(context).setOwnApp(
        VoiceCommand.OWN_1, OwnApp("com.whatsapp", "WhatsApp", chat = Chat("Marco", "393331234567", language)),
    )

    @Test
    fun followsTheLanguageThatIsSpokenIfNoneWasChosen() {
        italianSim()
        open()
        support(listOf("en-US", "it-IT", "fr-FR"))
        assertEquals("en-US", request().getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertEquals(
            listOf("en-US", "it-IT"),
            request().getStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES),
        )
        detect(SpeechRecognizer.LANGUAGE_SWITCH_RESULT_SUCCEEDED)
        shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer()).triggerOnResults(words("Arrivo"))
        assertEquals("https://wa.me/393331234567?text=Arrivo", opened()?.dataString)
    }

    @Test
    fun keepsToTheLanguageOfThePerson() {
        setLanguage("pt-BR")
        open()
        support(listOf("en-US", "pt-PT", "pt-BR"))
        assertEquals("pt-BR", request().getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertFalse(request().hasExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH))
    }

    @Test
    fun neverTakesAnotherLanguageThanTheChosenOne() {
        setLanguage("it")
        open()
        support(listOf("en-US"))
        assertNull(request())
        assertFalse(activity.get().isFinishing)
    }

    @Test
    fun asksForALanguageThatIsMissing() {
        italianSim()
        open()
        support(listOf("en-US"), later = listOf("it-IT"))
        detect(SpeechRecognizer.LANGUAGE_SWITCH_RESULT_SKIPPED_NO_MODEL)
        assertNull(opened())
        assertFalse(activity.get().isFinishing)
        assertEquals("it-IT", shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer()).latestModelDownloadIntent?.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
    }

    @Test
    fun worksWithARecogniserThatCannotFollowLanguages() {
        italianSim()
        open()
        support(listOf("en-US", "it-IT"))
        shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer()).triggerOnError(SpeechRecognizer.ERROR_CLIENT)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertEquals("en-US", request().getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertFalse(request().hasExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH))
    }

    /** Dictates to somebody whose messages are translated, up to where Claude is in front. */
    private fun dictateForTranslation(): Intent? {
        AppSettings(context).setOwnApp(
            VoiceCommand.OWN_1, OwnApp("com.whatsapp", "WhatsApp", chat = Chat("Marco", "393331234567", "it", "en")),
        )
        open()
        support(listOf("it-IT"))
        shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer()).triggerOnResults(words("Arrivo"))
        return opened().also { activity.windowFocusChanged(false).pause().stop() }
    }

    private fun copy(text: String) {
        val clip = ClipData.newPlainText(null, text)
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        // Android notes the time of day, the shadow the time since the start.
        ReflectionHelpers.callInstanceMethod<Unit>(
            clip.description, "setTimestamp", ReflectionHelpers.ClassParameter.from(Long::class.java, System.currentTimeMillis()),
        )
    }

    private fun comeBack() {
        activity.restart().start().resume().windowFocusChanged(true)
    }

    @Test
    fun handsTheTranslationOfClaudeToTheChat() {
        val asked = dictateForTranslation()
        assertEquals("com.anthropic.claude", asked?.`package`)
        assertTrue(asked?.data?.getQueryParameter("q").orEmpty().endsWith("Arrivo"))
        assertFalse(activity.get().isFinishing)
        assertFalse(ListenerState.dictating)
        copy("On my way")
        comeBack()
        assertEquals("https://wa.me/393331234567?text=On%20my%20way", opened()?.dataString)
        assertTrue(activity.get().isFinishing)
    }

    @Test
    fun neverTakesWhatWasCopiedBefore() {
        copy("my password")
        Thread.sleep(5)
        dictateForTranslation()
        comeBack()
        assertNull(opened())
        assertFalse(activity.get().isFinishing)
    }

    @Test
    fun doesNotWaitForATranslationForever() {
        dictateForTranslation()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(6))
        assertTrue(activity.get().isFinishing)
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
