package io.github.serifdrms.heyclaude.dictation

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.annotation.RequiresApi
import java.util.Locale

enum class DictationProblem {
    /** This phone can't write down speech by itself, or not in this language. */
    UNAVAILABLE,

    /** Android has been asked to fetch the language. */
    LANGUAGE_MISSING,
    QUIET,
    FAILED,
}

/**
 * Writes down what is said, once. Only uses the recogniser that works on the phone itself: the
 * ordinary one may send the voice to a server. Without it there is no dictation, see
 * [DictationProblem.UNAVAILABLE]. Everything here runs on the main thread, and nothing is logged
 * but the number of an error.
 */
class Dictation(private val context: Context, private val listener: Listener) {

    interface Listener {
        fun onText(text: String)
        fun onLoudness(level: Float)
        fun onDone(text: String)
        fun onProblem(problem: DictationProblem)
    }

    private val main = Handler(Looper.getMainLooper())
    private var recogniser: SpeechRecognizer? = null
    private var heard = ""
    private var begun = false

    fun start() {
        stop()
        heard = ""
        begun = false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            listener.onProblem(DictationProblem.UNAVAILABLE)
            return
        }
        val created = try {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } catch (e: UnsupportedOperationException) {
            listener.onProblem(DictationProblem.UNAVAILABLE)
            return
        }
        recogniser = created
        created.setRecognitionListener(Events(created))
        val wanted = wantedLanguage(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Some recognisers never answer, and then it is worth a try.
            main.postDelayed({ begin(created, wanted.toLanguageTag()) }, SUPPORT_ANSWER_MS)
            created.checkRecognitionSupport(request(wanted.toLanguageTag()), context.mainExecutor, Support(created, wanted))
        } else {
            begin(created, wanted.toLanguageTag())
        }
    }

    /** Ends the recording now instead of at the next pause; the text still comes through the listener. */
    fun finish() {
        recogniser?.stopListening()
    }

    /** Gives up, without another word to the listener. */
    fun stop() {
        main.removeCallbacksAndMessages(null)
        recogniser?.destroy()
        recogniser = null
    }

    private fun begin(on: SpeechRecognizer, language: String) {
        if (begun || on !== recogniser) return
        begun = true
        on.startListening(request(language))
    }

    private fun end(problem: DictationProblem) {
        stop()
        listener.onProblem(problem)
    }

    private fun request(language: String) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        // Time to think in the middle of a message. Not every recogniser heeds it.
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, PAUSE_MS)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, PAUSE_MS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            putExtra(RecognizerIntent.EXTRA_ENABLE_FORMATTING, RecognizerIntent.FORMATTING_OPTIMIZE_QUALITY)
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private inner class Support(private val on: SpeechRecognizer, private val wanted: Locale) : RecognitionSupportCallback {
        override fun onSupportResult(support: RecognitionSupport) {
            if (begun || on !== recogniser) return
            val ready = pickLanguage(wanted, support.installedOnDeviceLanguages)
            if (ready != null) return begin(on, ready)
            val later = pickLanguage(wanted, support.pendingOnDeviceLanguages + support.supportedOnDeviceLanguages)
            if (later == null) return end(DictationProblem.UNAVAILABLE)
            // Android fetches it, not this app, which has no internet access.
            on.triggerModelDownload(request(later))
            end(DictationProblem.LANGUAGE_MISSING)
        }

        override fun onError(error: Int) = begin(on, wanted.toLanguageTag())
    }

    private inner class Events(private val on: SpeechRecognizer) : RecognitionListener {
        private fun words(results: Bundle?) =
            results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()

        override fun onPartialResults(partialResults: Bundle?) {
            if (on !== recogniser) return
            heard = words(partialResults).ifEmpty { return }
            listener.onText(heard)
        }

        override fun onResults(results: Bundle?) {
            if (on === recogniser) done(words(results).ifEmpty { heard })
        }

        override fun onError(error: Int) {
            if (on !== recogniser) return
            Log.w(TAG, "Dictation ended with error $error")
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> done(heard)
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                    end(DictationProblem.UNAVAILABLE)
                else -> if (heard.isEmpty()) end(DictationProblem.FAILED) else done(heard)
            }
        }

        private fun done(text: String) {
            if (text.isEmpty()) return end(DictationProblem.QUIET)
            stop()
            listener.onDone(text)
        }

        override fun onRmsChanged(rmsdB: Float) {
            if (on === recogniser) listener.onLoudness(((rmsdB + 2f) / 12f).coerceIn(0f, 1f))
        }

        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    companion object {
        private const val TAG = "Dictation"
        private const val SUPPORT_ANSWER_MS = 1_500L
        private const val PAUSE_MS = 2_500L

        /** The language of the app, with the region of the phone if the app's has none. */
        private fun wantedLanguage(context: Context): Locale {
            val app = context.resources.configuration.locales[0]
            if (app.country.isNotEmpty()) return app
            val phone = Resources.getSystem().configuration.locales
            return (0 until phone.size()).map(phone::get).firstOrNull { it.language == app.language } ?: app
        }

        /** The one of [offered] for the language of [wanted], if possible as spoken in its country. */
        fun pickLanguage(wanted: Locale, offered: List<String>): String? {
            val same = offered.filter { spoken(Locale.forLanguageTag(it)) == spoken(wanted) }
            return same.firstOrNull { Locale.forLanguageTag(it).country == wanted.country } ?: same.firstOrNull()
        }

        // Recognisers say Mandarin, the phone says Chinese.
        private fun spoken(locale: Locale) = if (locale.language == "cmn") "zh" else locale.language
    }
}
