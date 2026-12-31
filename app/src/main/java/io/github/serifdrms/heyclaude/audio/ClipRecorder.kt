package io.github.serifdrms.heyclaude.audio

import android.content.Context
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Hands the microphone to voice training, chunk by chunk. Nothing is written to disk. */
object ClipRecorder {

    /** Listens until [onChunk] returns false. It may take its time; what is said meanwhile waits. */
    suspend fun listen(context: Context, onChunk: (ShortArray) -> Boolean) = withContext(Dispatchers.IO) {
        val queue = LinkedBlockingQueue<ShortArray>()
        val failure = AtomicReference<Throwable?>(null)
        val mic = MicCapture(context, { queue.add(it.copyOf()) }, { failure.set(it) })
        try {
            mic.start()
            do {
                ensureActive()
                val chunk = queue.poll(2, TimeUnit.SECONDS)
                    ?: throw (failure.get() ?: IllegalStateException("No audio from the microphone"))
            } while (onChunk(chunk))
        } finally {
            mic.shutdown()
        }
    }
}
