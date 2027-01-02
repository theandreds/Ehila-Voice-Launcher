package io.github.serifdrms.heyclaude.dictation

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.serifdrms.heyclaude.launch.VoiceCommand
import io.github.serifdrms.heyclaude.launch.VoiceCommands
import io.github.serifdrms.heyclaude.launch.WhatsApp
import io.github.serifdrms.heyclaude.mayRecord
import io.github.serifdrms.heyclaude.service.ListenerService
import io.github.serifdrms.heyclaude.service.ListenerState
import io.github.serifdrms.heyclaude.settings.AppSettings
import io.github.serifdrms.heyclaude.ui.DictationSheet
import io.github.serifdrms.heyclaude.ui.theme.EhilaTheme

/**
 * Takes down a message after the command for it was heard, above whatever is open, and hands it to
 * the chat. On screen on purpose: the user sees what is understood and can call it off. It never
 * shows over the lock screen and starts only once the phone is unlocked.
 */
class DictationActivity : ComponentActivity(), Dictation.Listener {

    private val command by lazy { intent.getStringExtra(EXTRA_COMMAND)?.let(VoiceCommand::of) }
    private val dictation by lazy { Dictation(this, this) }
    private var text by mutableStateOf("")
    private var loudness by mutableFloatStateOf(0f)
    private var problem by mutableStateOf<DictationProblem?>(null)
    private var languages by mutableStateOf(emptyList<String>())
    private var language by mutableStateOf("")
    private var chosen: String? = null
    private var begun = false
    private var created = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val chat = command?.let(AppSettings(this)::ownApp)?.chat
        // Android may bring it back long after; nobody expects it to listen then.
        if (chat == null || !chat.isComplete || savedInstanceState != null) {
            finish()
            return
        }
        chosen = chat.language
        created = SystemClock.elapsedRealtime()
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            EhilaTheme(overlay = true) {
                DictationSheet(
                    name = chat.name,
                    text = text,
                    loudness = { loudness },
                    problem = problem,
                    // Chosen during setup, there is nothing left to ask.
                    languages = if (chat.language == null) languages else emptyList(),
                    language = language,
                    onLanguage = ::speak,
                    onFinish = dictation::finish,
                    onAgain = ::begin,
                    onWithoutText = { openChat("") },
                    onCancel = ::finish,
                )
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || begun || isFinishing || getSystemService(KeyguardManager::class.java).isKeyguardLocked) return
        if (SystemClock.elapsedRealtime() - created > LATEST_START_MS) finish() else begin()
    }

    private fun begin() {
        begun = true
        text = ""
        loudness = 0f
        problem = null
        ListenerState.dictating = true
        ListenerService.recheck(this) // Lets go of the microphone.
        if (mayRecord) dictation.start(chosen) else onProblem(DictationProblem.FAILED)
    }

    /** The one for this person from now on, whether or not this message gets written. */
    private fun speak(language: String) {
        chosen = language
        val settings = AppSettings(this)
        val command = command ?: return
        settings.ownApp(command)?.let { settings.setOwnApp(command, it.copy(chat = it.chat?.copy(language = language))) }
        begin()
    }

    override fun onLanguages(languages: List<String>, current: String) {
        // The others stay within reach after a tap on one.
        if (chosen == null) this.languages = languages
        language = this.languages.firstOrNull { SpokenLanguages.same(it, current) } ?: current
    }

    override fun onText(text: String) {
        this.text = text
    }

    override fun onLoudness(level: Float) {
        loudness = level
    }

    override fun onDone(text: String) {
        this.text = text
        openChat(text)
    }

    override fun onProblem(problem: DictationProblem) {
        loudness = 0f
        this.problem = problem
    }

    private fun openChat(message: String) {
        val command = command ?: return
        val app = VoiceCommands.app(this, command)
        val number = AppSettings(this).ownApp(command)?.chat?.number
        val opened = app != null && number != null && WhatsApp.openChat(this, app, number, message)
        if (opened) finish() else onProblem(DictationProblem.FAILED)
    }

    override fun onStop() {
        super.onStop()
        // Left for something else. Behind the lock screen it hasn't begun yet and waits.
        if (begun && !isChangingConfigurations) finish()
    }

    override fun onDestroy() {
        dictation.stop()
        if (begun) {
            ListenerState.dictating = false
            ListenerService.recheck(this)
        }
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_COMMAND = "command"
        private const val LATEST_START_MS = 30_000L

        /** Carries only the command; who the message is for stays in the settings. */
        fun intent(context: Context, command: VoiceCommand): Intent =
            Intent(context, DictationActivity::class.java).putExtra(EXTRA_COMMAND, command.id)
    }
}
