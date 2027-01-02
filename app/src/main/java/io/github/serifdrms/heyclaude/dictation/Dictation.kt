package io.github.serifdrms.heyclaude.dictation

import android.content.Context
import android.content.Intent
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

    /** The text is there, but no translation of it came back. */
    NOT_TRANSLATED,
    FAILED,
}

/**
 * Writes down what is said, once. Only uses the recogniser that works on the phone itself: the
 * ordinary one may send the voice to a server. Without it there is no dictation, see
 * [DictationProblem.UNAVAILABLE]. Everything here runs on the main thread, and nothing is logged
 * but the number of an error.
 */
class Dictation(private val context: Context, private val listener: Listener? = null) {

    interface Listener {
        fun onText(text: String)
        fun onLoudness(level: Float)

        /** What can be dictated in, as language tags, and which of them is being understood now. */
        fun onLanguages(languages: List<String>, current: String)
        fun onDone(text: String)
        fun onProblem(problem: DictationProblem)
    }

    private val main = Handler(Looper.getMainLooper())
    private var recogniser: SpeechRecognizer? = null

    /** One that was asked for a language. Ended right away it might forget the request. */
    private var fetching: SpeechRecognizer? = null
    private var heard = ""
    private var begun = false
    private var languages = emptyList<String>()

    /** Those of [languages] that Android still has to fetch. */
    private var missing = emptyList<String>()
    private var current = ""

    /** Whether Android may go over to another of [languages] when it hears that one. */
    private var follows = false
    private var retried = false

    /**
     * Takes the [chosen] language. Without one it begins with that of the app and, where Android can, goes
     * over to the one it hears.
     */
    fun start(chosen: String?) {
        stop()
        heard = ""
        begun = false
        retried = false
        follows = chosen == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            listener?.onProblem(DictationProblem.UNAVAILABLE)
            return
        }
        val created = try {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } catch (e: UnsupportedOperationException) {
            listener?.onProblem(DictationProblem.UNAVAILABLE)
            return
        }
        recogniser = created
        created.setRecognitionListener(Events(created))
        languages = if (chosen != null) listOf(SpokenLanguages.full(chosen)) else SpokenLanguages.of(context).map(Locale::toLanguageTag)
        val wanted = languages.first()
        missing = emptyList()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Some recognisers never answer, and then it is worth a try.
            main.postDelayed({ begin(created, wanted) }, SUPPORT_ANSWER_MS)
            created.checkRecognitionSupport(request(wanted), context.mainExecutor, Support(created, wanted))
        } else {
            begin(created, wanted)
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
        fetching?.destroy()
        fetching = null
    }

    /**
     * Finds out whether [language] can be dictated in and has Android fetch it if it isn't there yet, so
     * that it is when it's needed. Tells [onAnswer] what stands in the way, or null. End it with [stop].
     */
    fun prepare(language: String, onAnswer: (DictationProblem?) -> Unit) {
        stop()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            return onAnswer(DictationProblem.UNAVAILABLE)
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return onAnswer(null) // Nobody knows before trying.
        val asked = try {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } catch (e: UnsupportedOperationException) {
            return onAnswer(DictationProblem.UNAVAILABLE)
        }
        fetching = asked
        val wanted = SpokenLanguages.full(language)
        val answer = object : RecognitionSupportCallback {
            override fun onSupportResult(support: RecognitionSupport) {
                if (asked !== fetching) return
                val locale = Locale.forLanguageTag(wanted)
                val coming = SpokenLanguages.pick(locale, support.pendingOnDeviceLanguages)
                val later = SpokenLanguages.pick(locale, support.supportedOnDeviceLanguages)
                when {
                    SpokenLanguages.pick(locale, support.installedOnDeviceLanguages) != null -> onAnswer(null)
                    coming != null -> onAnswer(DictationProblem.LANGUAGE_MISSING)
                    later == null -> onAnswer(DictationProblem.UNAVAILABLE)
                    else -> {
                        asked.triggerModelDownload(request(later))
                        onAnswer(DictationProblem.LANGUAGE_MISSING)
                    }
                }
            }

            override fun onError(error: Int) {
                if (asked === fetching) onAnswer(null)
            }
        }
        asked.checkRecognitionSupport(request(wanted), context.mainExecutor, answer)
    }

    private fun begin(on: SpeechRecognizer, language: String) {
        if (begun || on !== recogniser) return
        begun = true
        understand(language)
        listen(on)
    }

    private fun listen(on: SpeechRecognizer) = on.startListening(
        request(current).apply {
            if (!follows || languages.size < 2 || Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return@apply
            putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
            putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, ArrayList(languages))
            putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_BALANCED)
            putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES, ArrayList(languages - missing))
        },
    )

    private fun understand(language: String) {
        current = language
        listener?.onLanguages(languages, language)
    }

    /** Android fetches the language, not this app, which has no internet access. */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun fetch(on: SpeechRecognizer, language: String) {
        understand(language)
        on.cancel()
        on.triggerModelDownload(request(language))
        main.removeCallbacksAndMessages(null)
        recogniser = null
        fetching = on
        listener?.onProblem(DictationProblem.LANGUAGE_MISSING)
    }

    private fun end(problem: DictationProblem) {
        stop()
        listener?.onProblem(problem)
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
    private inner class Support(private val on: SpeechRecognizer, private val wanted: String) : RecognitionSupportCallback {
        override fun onSupportResult(support: RecognitionSupport) {
            if (begun || on !== recogniser) return
            val installed = support.installedOnDeviceLanguages
            val later = support.pendingOnDeviceLanguages + support.supportedOnDeviceLanguages
            val known = languages.map(Locale::forLanguageTag)
            val ready = known.mapNotNull { SpokenLanguages.pick(it, installed) }
            languages = known.mapNotNull { SpokenLanguages.pick(it, installed) ?: SpokenLanguages.pick(it, later) }
            missing = languages - ready.toSet()
            val first = SpokenLanguages.pick(Locale.forLanguageTag(wanted), languages) ?: ready.firstOrNull() ?: languages.firstOrNull()
            when (first) {
                null -> end(DictationProblem.UNAVAILABLE)
                in missing -> fetch(on, first)
                else -> begin(on, first)
            }
        }

        override fun onError(error: Int) = begin(on, wanted)
    }

    private inner class Events(private val on: SpeechRecognizer) : RecognitionListener {
        private fun words(results: Bundle?) =
            results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()

        override fun onPartialResults(partialResults: Bundle?) {
            if (on !== recogniser) return
            heard = words(partialResults).ifEmpty { return }
            listener?.onText(heard)
        }

        override fun onResults(results: Bundle?) {
            if (on === recogniser) done(words(results).ifEmpty { heard })
        }

        @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        override fun onLanguageDetection(results: Bundle) {
            if (on !== recogniser || !follows) return
            val language = results.getString(SpeechRecognizer.DETECTED_LANGUAGE)
                ?.let { SpokenLanguages.pick(Locale.forLanguageTag(it), languages) } ?: return
            val sure = results.getInt(SpeechRecognizer.LANGUAGE_DETECTION_CONFIDENCE_LEVEL) >=
                SpeechRecognizer.LANGUAGE_DETECTION_CONFIDENCE_LEVEL_CONFIDENT
            when (results.getInt(SpeechRecognizer.LANGUAGE_SWITCH_RESULT)) {
                SpeechRecognizer.LANGUAGE_SWITCH_RESULT_SUCCEEDED -> if (language != current) understand(language)
                // What it writes down meanwhile is made up of words of the wrong language.
                SpeechRecognizer.LANGUAGE_SWITCH_RESULT_SKIPPED_NO_MODEL -> if (sure && language in missing) fetch(on, language)
            }
        }

        /** Once more, in case the recogniser is still busy with the last request or can't follow languages. */
        private fun retry(error: Int): Boolean {
            val busy = error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
            val silent = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
            if (retried || silent || heard.isNotEmpty() || !(busy || follows)) return false
            retried = true
            if (!busy) follows = false
            main.postDelayed({ if (on === recogniser) listen(on) }, BUSY_MS)
            return true
        }

        override fun onError(error: Int) {
            if (on !== recogniser || retry(error)) return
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
            listener?.onDone(text)
        }

        override fun onRmsChanged(rmsdB: Float) {
            if (on === recogniser) listener?.onLoudness(((rmsdB + 2f) / 12f).coerceIn(0f, 1f))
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
        private const val BUSY_MS = 400L
        private const val PAUSE_MS = 2_500L
    }
}
