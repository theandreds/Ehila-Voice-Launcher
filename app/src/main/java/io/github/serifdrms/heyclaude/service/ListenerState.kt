// Modified by andreds; see CHANGELOG.md.
package io.github.serifdrms.heyclaude.service

import android.os.SystemClock
import io.github.serifdrms.heyclaude.launch.LaunchResult
import io.github.serifdrms.heyclaude.launch.VoiceCommand
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface ListenerStatus {
    data object Stopped : ListenerStatus

    /** Asked to listen and still loading the models, which takes a moment. */
    data object Starting : ListenerStatus
    data object Listening : ListenerStatus
    data object PausedLocked : ListenerStatus
    data object PausedCooldown : ListenerStatus
    data object PausedMicBusy : ListenerStatus

    /** Outside the hours chosen for listening. */
    data object PausedHours : ListenerStatus

    /** The phone hasn't been used for a while. */
    data object PausedIdle : ListenerStatus
    data class Error(val reason: ErrorReason, val detail: String? = null) : ListenerStatus

    /** Switched on, even if it is pausing at the moment. */
    val isActive: Boolean get() = this != Stopped && this !is Error
}

enum class ErrorReason { MODELS, MICROPHONE, PERMISSION }

/** The last time the phrase was recognised. [result] is null while Claude is being opened. */
data class WakeEvent(
    val timeMillis: Long,
    val score: Float,
    val result: LaunchResult?,
    /** The voice command that was heard, or null if it was the phrase for Claude. */
    val command: VoiceCommand? = null,
)

/** A trial of the phrase: while one is set, recognising it is only noted and Claude stays closed. */
class PhraseTest {
    @Volatile var recognised = false
    @Volatile var peak = 0f
}

/** Shared between the service and the UI; both live in the same process. */
object ListenerState {
    private val _status = MutableStateFlow<ListenerStatus>(ListenerStatus.Stopped)
    val status: StateFlow<ListenerStatus> = _status.asStateFlow()

    /** Loudness of the microphone, 0..1, so the UI can show that it hears something. */
    private val _loudness = MutableStateFlow(0f)
    val loudness: StateFlow<Float> = _loudness.asStateFlow()

    private val _lastEvent = MutableStateFlow<WakeEvent?>(null)
    val lastEvent: StateFlow<WakeEvent?> = _lastEvent.asStateFlow()

    private val _phrases = MutableStateFlow<List<String>>(emptyList())
    val phrases: StateFlow<List<String>> = _phrases.asStateFlow()

    /** Google Maps is navigating, so the car mode is on by itself. */
    private val _driving = MutableStateFlow(false)
    val driving: StateFlow<Boolean> = _driving.asStateFlow()

    @Volatile var test: PhraseTest? = null

    /**
     * Until this moment (elapsedRealtime) a match is ignored. The phrase still scores high for a
     * few chunks after a trial has ended, which used to open Claude.
     */
    @Volatile private var ignoreUntil = 0L

    val ignoresMatches: Boolean get() = test != null || SystemClock.elapsedRealtime() < ignoreUntil

    fun endTest() {
        ignoreUntil = SystemClock.elapsedRealtime() + 3_000
        test = null
    }

    internal fun setStatus(value: ListenerStatus) {
        _status.value = value
        if (value != ListenerStatus.Listening) _loudness.value = 0f
    }

    internal fun setLoudness(value: Float) {
        _loudness.value = value
    }

    internal fun setDriving(value: Boolean) {
        _driving.value = value
    }

    internal fun setLastEvent(value: WakeEvent) {
        _lastEvent.value = value
    }

    internal fun setPhrases(value: List<String>) {
        _phrases.value = value
    }
}
