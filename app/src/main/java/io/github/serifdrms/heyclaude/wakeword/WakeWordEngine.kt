// Modified by andreds; see CHANGELOG.md.
package io.github.serifdrms.heyclaude.wakeword

import ai.onnxruntime.OrtEnvironment
import android.content.Context
import android.util.Log
import java.io.DataInputStream
import java.io.FileNotFoundException
import java.security.MessageDigest

class ModelIntegrityException(message: String) : Exception(message)

/**
 * Loads the bundled ONNX models, checks their hashes and wires them into a [WakeWordDetector].
 */
class WakeWordEngine private constructor(
    val detector: WakeWordDetector,
    val phrases: List<String>,
    private val models: List<OnnxModel>,
) : AutoCloseable {

    override fun close() {
        models.forEach { it.close() }
    }

    companion object {
        private const val TAG = "WakeWordEngine"

        /** The bundled model scores non-English voices low. */
        private const val BUNDLED_BOOST = 1.2f

        // Fixed, from simulated speech: higher misses it too often, lower also hears similar sentences.
        private const val COMMAND_THRESHOLD = 0.6f

        // Over music more commands are missed; any lower and similar sentences set them off too often.
        private const val COMMAND_CAR_THRESHOLD = 0.45f

        /**
         * [activeId] picks a trained phrase; anything unknown falls back to the bundled model.
         * [commands] are the trained voice commands in use, by id.
         */
        fun load(context: Context, threshold: Float, activeId: String, commands: Map<String, PersonalModel> = emptyMap()): WakeWordEngine {
            val env = OrtEnvironment.getEnvironment()
            val loaded = mutableListOf<OnnxModel>()
            try {
                val extractor = buildExtractor(context, env, loaded)

                val wakeWords = mutableListOf<WakeWord>()
                val phrases = mutableListOf<String>()
                PersonalStore(context).load(activeId)?.let { personal ->
                    wakeWords += WakeWord(activeId, personal.inputFrames, patience = 1, classify = personal::score)
                    phrases += personal.phrase
                }
                for (spec in ModelCatalog.wakeWords) {
                    if (wakeWords.isNotEmpty()) break
                    val bytes = try {
                        readVerified(context, spec.asset)
                    } catch (e: FileNotFoundException) {
                        Log.w(TAG, "Skipping ${spec.id}: ${spec.asset.path} is not bundled")
                        continue
                    }
                    val model = OnnxModel(env, bytes).also(loaded::add)
                    val frames = model.inputShape[1].toInt()
                    wakeWords += WakeWord(spec.id, frames) { features ->
                        val flat = FloatArray(frames * FeatureExtractor.EMBEDDING_SIZE)
                        features.forEachIndexed { i, row -> row.copyInto(flat, i * FeatureExtractor.EMBEDDING_SIZE) }
                        model.run(flat, longArrayOf(1, frames.toLong(), FeatureExtractor.EMBEDDING_SIZE.toLong()))[0]
                            .times(BUNDLED_BOOST).coerceAtMost(1f)
                    }
                    phrases += spec.phrase
                }
                if (wakeWords.isEmpty()) throw FileNotFoundException("No wake word model is bundled")

                for ((id, command) in commands) {
                    wakeWords += WakeWord(
                        id, command.inputFrames, patience = 1, threshold = COMMAND_THRESHOLD,
                        carThreshold = COMMAND_CAR_THRESHOLD, classify = command::score,
                    )
                }

                val detector = WakeWordDetector(extractor, wakeWords, threshold)
                return WakeWordEngine(detector, phrases, loaded)
            } catch (e: Exception) {
                loaded.forEach { it.close() }
                throw e
            }
        }

        /** Teaches [model] to know its phrase over music, too. Takes some seconds; see [ClassifierTrainer]. */
        fun withMusic(
            context: Context, model: PersonalModel, samples: List<PhraseSample>, reading: ShortArray, onStep: (Float) -> Unit,
        ): PersonalModel = withExtractor(context) { extractor ->
            val background = Background.read(DataInputStream(readVerified(context, ModelCatalog.background).inputStream()))
            model.with(ClassifierTrainer(background, extractor::embed, onStep).train(model, samples, reading))
        }

        /** Runs [block] with the feature models only, for voice training. */
        fun <T> withExtractor(context: Context, block: (FeatureExtractor) -> T): T {
            val loaded = mutableListOf<OnnxModel>()
            try {
                return block(buildExtractor(context, OrtEnvironment.getEnvironment(), loaded))
            } finally {
                loaded.forEach { it.close() }
            }
        }

        private fun buildExtractor(
            context: Context,
            env: OrtEnvironment,
            loaded: MutableList<OnnxModel>,
        ): FeatureExtractor {
            val mel = OnnxModel(env, readVerified(context, ModelCatalog.melSpectrogram)).also(loaded::add)
            val emb = OnnxModel(env, readVerified(context, ModelCatalog.embedding)).also(loaded::add)

            return FeatureExtractor(
                melSpectrogram = { samples ->
                    val out = mel.run(samples, longArrayOf(1, samples.size.toLong()))
                    Array(out.size / FeatureExtractor.MEL_BINS) { frame ->
                        out.copyOfRange(frame * FeatureExtractor.MEL_BINS, (frame + 1) * FeatureExtractor.MEL_BINS)
                    }
                },
                embedding = { window ->
                    val flat = FloatArray(FeatureExtractor.MEL_WINDOW * FeatureExtractor.MEL_BINS)
                    window.forEachIndexed { i, row -> row.copyInto(flat, i * FeatureExtractor.MEL_BINS) }
                    emb.run(
                        flat,
                        longArrayOf(1, FeatureExtractor.MEL_WINDOW.toLong(), FeatureExtractor.MEL_BINS.toLong(), 1),
                    )
                },
            )
        }

        private fun readVerified(context: Context, asset: ModelAsset): ByteArray {
            val bytes = context.assets.open(asset.path).use { it.readBytes() }
            val actual = MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it) }
            if (!actual.equals(asset.sha256, ignoreCase = true)) {
                throw ModelIntegrityException("${asset.path} hash mismatch: $actual")
            }
            return bytes
        }
    }
}
