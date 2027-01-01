package io.github.serifdrms.heyclaude.service

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.util.Log
import io.github.serifdrms.heyclaude.settings.SoundMode
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** The short sound that tells that the phrase was heard: two rising notes, made here rather than read from a file. */
object Chime {

    private const val TAG = "Chime"
    private const val RATE = 44_100
    private const val NOTE_MS = 80
    private const val FADE_MS = 12
    private const val LOUDNESS = 0.6
    private val Notes = listOf(784.0, 1175.0) // G5 and D6.

    /** The phone's own players need a moment to start; over Bluetooth the sound arrives later still. */
    private const val START_MS = 60L

    val lengthMs: Int get() = NOTE_MS * Notes.size

    /** A phone on silent stays silent, except in the car, where nobody looks at the screen. */
    fun isWanted(mode: SoundMode, inCar: Boolean, ringerMode: Int): Boolean = when (mode) {
        SoundMode.OFF -> false
        SoundMode.CAR -> inCar
        SoundMode.ALWAYS -> inCar || ringerMode == AudioManager.RINGER_MODE_NORMAL
    }

    /**
     * Plays it at the volume of music, where the music plays, so in a car through its speakers.
     * Returns when it is over, about a fifth of a second later: call off the main thread.
     */
    fun play() {
        val samples = samples()
        var track: AudioTrack? = null
        try {
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * 2)
                .build()
            track.write(samples, 0, samples.size)
            track.play()
            Thread.sleep(lengthMs + START_MS)
        } catch (e: RuntimeException) {
            Log.w(TAG, "No sound", e) // Never a reason not to open Claude.
        } finally {
            track?.release()
        }
    }

    /** Each note fades in and out, because a sudden start or end clicks. */
    internal fun samples(): ShortArray {
        val perNote = RATE * NOTE_MS / 1000
        val fade = RATE * FADE_MS / 1000
        return ShortArray(perNote * Notes.size) { i ->
            val at = i % perNote
            val volume = min(1.0, min(at, perNote - 1 - at) / fade.toDouble())
            (sin(2 * PI * Notes[i / perNote] * at / RATE) * volume * LOUDNESS * Short.MAX_VALUE).toInt().toShort()
        }
    }
}
