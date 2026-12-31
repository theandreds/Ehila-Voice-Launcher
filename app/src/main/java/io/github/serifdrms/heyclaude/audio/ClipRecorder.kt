package io.github.serifdrms.heyclaude.audio

import android.content.Context
import io.github.serifdrms.heyclaude.wakeword.FeatureExtractor
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Records a short clip into memory for voice training. The clip is never written to disk. */
object ClipRecorder {

    suspend fun record(context: Context, millis: Int, onChunk: (level: Float, elapsedMs: Int) -> Unit): ShortArray =
        withContext(Dispatchers.IO) {
            val size = FeatureExtractor.CHUNK_SAMPLES
            val count = millis / FeatureExtractor.CHUNK_MS
            val queue = LinkedBlockingQueue<ShortArray>()
            val failure = AtomicReference<Throwable?>(null)
            val mic = MicCapture(context, { queue.add(it.copyOf()) }, { failure.set(it) })
            try {
                mic.start()
                val clip = ShortArray(count * size)
                for (i in 0 until count) {
                    ensureActive()
                    val chunk = queue.poll(2, TimeUnit.SECONDS)
                        ?: throw (failure.get() ?: IllegalStateException("No audio from the microphone"))
                    chunk.copyInto(clip, i * size)
                    onChunk(loudness(chunk), (i + 1) * FeatureExtractor.CHUNK_MS)
                }
                clip
            } finally {
                mic.shutdown()
            }
        }
}
