package io.github.serifdrms.heyclaude.wakeword

import android.content.Context
import android.util.Log
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

/** [knowsMusic] is false for phrases recorded before version 0.9.0; see [PersonalModel.classifier]. */
class SavedPhrase(val id: String, val phrase: String, val knowsMusic: Boolean)

/**
 * Keeps trained phrases in the app's private storage. Only embeddings are stored, no audio.
 * [folder] separates the phrases that open Claude from commands that do something else.
 */
class PersonalStore(context: Context, folder: String = PHRASES) {

    private val dir = File(context.applicationContext.filesDir, folder)

    fun list(): List<SavedPhrase> =
        dir.listFiles { f -> f.extension == EXTENSION }.orEmpty()
            .sortedBy { it.name }
            .mapNotNull { f ->
                val id = f.nameWithoutExtension
                read(id, PersonalModel::readHead)?.let { (phrase, knowsMusic) -> SavedPhrase(id, phrase, knowsMusic) }
            }

    fun load(id: String): PersonalModel? = read(id, PersonalModel::read)

    /** The phrase saved last, where only one is in use. */
    fun latest(): SavedPhrase? = list().lastOrNull()

    private fun <T> read(id: String, content: (DataInputStream) -> T): T? {
        val file = file(id)
        if (!file.isFile) return null
        return try {
            DataInputStream(file.inputStream().buffered()).use(content)
        } catch (e: Exception) {
            Log.w(TAG, "Could not read phrase $id", e)
            null
        }
    }

    fun save(model: PersonalModel): String {
        dir.mkdirs()
        val id = PREFIX + System.currentTimeMillis()
        DataOutputStream(file(id).outputStream().buffered()).use(model::write)
        return id
    }

    fun readBytes(id: String): ByteArray? = file(id).takeIf { it.isFile }?.readBytes()

    fun writeBytes(id: String, bytes: ByteArray) {
        dir.mkdirs()
        file(id).writeBytes(bytes)
    }

    fun delete(id: String) {
        file(id).delete()
    }

    fun deleteAll() {
        dir.listFiles()?.forEach { it.delete() }
    }

    private fun file(id: String) = File(dir, "$id.$EXTENSION")

    companion object {
        private const val TAG = "PersonalStore"
        const val PHRASES = "phrases"
        private const val EXTENSION = "phrase"
        private const val PREFIX = "personal_"

        /** Ids become file names, so nothing else may pass. */
        fun isValidId(id: String): Boolean = Regex("personal_[0-9]{1,19}").matches(id)

        fun isPersonal(id: String): Boolean = id.startsWith(PREFIX)
    }
}
